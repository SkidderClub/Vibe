package dev.vibe.fabric.module;

import dev.vibe.combat.RotationMath;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.command.FabricCommands;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.rotation.MoveFix;
import dev.vibe.inventory.ItemSwitching;
import dev.vibe.movement.OrbitSteering;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Clears every block between two marked corners from the top down and walks to the ones out of reach. */
public final class AreaMinerModule {
    private static final String OWNER = "area_miner";
    private static final int MAX_SIDE = 64, SCAN_BLOCKS = 8192, MARK_RANGE = 64, MAX_FALL = 3;
    /** A block that keeps coming back is protected by the server. */
    private static final int RETRIES = 3;

    public final Option range = Option.decimal("Range", 4.5, 1, 6, .1);
    public final Option rotationSpeed = Option.number("Rotation Speed", 45, 1, 180, 1);
    public final Option silentAim = Option.toggle("Silent Aim", true);
    /** Added to the short pause vanilla makes between blocks while the attack key is held. */
    public final Option breakDelay = Option.range("Extra Break Delay (ms)", 0, 0, 0, 2000, 10);
    public final Option pathfinding = Option.toggle("Pathfinding", true);
    public final Option autoJump = Option.toggle("Auto Jump", true).when(pathfinding::on);
    public final Option requireTool = Option.toggle("Require Correct Tool", true);
    public final Option keepContainers = Option.toggle("Keep Containers", true);
    public final Option avoidLava = Option.toggle("Avoid Lava", true);
    public final Option safeFloor = Option.toggle("Avoid Falls", true);
    public final Option pauseFull = Option.toggle("Pause When Full", true);
    public final Option showArea = Option.toggle("Show Area", true);
    public final Option color = Option.color("Area Color", "#59DEEF").when(showArea::on);
    public final ItemSwitching switching;
    public final Module module;

    private final BlockMiner miner;
    private LocalPlayer owner;
    private ClientLevel world;
    /** The corners belong to one world and are never saved, so another server can't be dug up by accident. */
    private ClientLevel markedIn;
    private BlockPos first, second;
    private boolean swallowClick, announcedFull;

    private BlockPos pending, target;
    private FarmPath path;
    private boolean walking;
    private Vec3 progress = Vec3.ZERO;
    private int progressTick;
    private long nextBreak;

    private final Set<BlockPos> skipped = new HashSet<>();
    private final Map<BlockPos, Integer> mined = new HashMap<>();
    /** Layers are cleared one by one until something can't be reached. Then any reachable block will do. */
    private boolean anyLayer;
    /** Whether the hotbar has a tool for each block, checked once per tick. */
    private final Map<BlockState, Boolean> tools = new HashMap<>();
    private int minedThisPass;
    private int scanLayer, scanColumn;
    private boolean scanFromTop;
    private BlockPos scanBest;

    public AreaMinerModule() {
        var options = new ArrayList<>(List.of(range, rotationSpeed, silentAim, breakDelay, pathfinding, autoJump, requireTool,
                keepContainers, avoidLava, safeFloor, pauseFull, showArea, color));
        switching = new ItemSwitching(setting -> options.add(Option.legacy(setting)), "Silent");
        miner = new BlockMiner(switching);
        module = Modules.toggle("Area Miner", "SMP", "Digs out everything between two corners you click", false,
                options.toArray(Option[]::new));
    }

    public boolean ownsMining(Minecraft client) { return module.active() && miner.ownsMining(client); }

    // Marking

    private boolean marked() { return first != null && second != null; }

    private boolean marking(Minecraft client) {
        return module.active() && !marked() && client.player != null && client.player == owner && client.gui.screen() == null;
    }

    /** Uses the attack click for the next corner. */
    public boolean markCorner(Minecraft client) {
        if (!marking(client)) return false;
        swallowClick = true;
        BlockPos pos = lookedAt(client);
        if (pos != null) setCorner(client, first == null, pos);
        return true;
    }

    /** The click that marks a corner must not start breaking it. */
    public boolean blocksAttack(Minecraft client) {
        if (!client.options.keyAttack.isDown()) swallowClick = false;
        return swallowClick || marking(client);
    }

    public static BlockPos lookedAt(Minecraft client) {
        Vec3 eyes = client.player.getEyePosition();
        var hit = client.level.clip(new ClipContext(eyes, eyes.add(client.player.getLookAngle().scale(MARK_RANGE)),
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, client.player));
        return hit.getType() == HitResult.Type.BLOCK ? hit.getBlockPos().immutable() : null;
    }

    public void setCorner(Minecraft client, boolean one, BlockPos pos) {
        if (markedIn != client.level) clear();
        BlockPos other = one ? second : first;
        if (other != null && (Math.abs(other.getX() - pos.getX()) >= MAX_SIDE || Math.abs(other.getY() - pos.getY()) >= MAX_SIDE
                || Math.abs(other.getZ() - pos.getZ()) >= MAX_SIDE)) {
            FabricCommands.say("Each side can be at most " + MAX_SIDE + " blocks long.");
            return;
        }
        markedIn = client.level;
        if (one) first = pos.immutable();
        else second = pos.immutable();
        restart(client);
        if (!marked()) FabricCommands.say("Corner " + (one ? 1 : 2) + ": " + pos.toShortString());
        else {
            var size = second.subtract(first);
            FabricCommands.say("Area: " + (Math.abs(size.getX()) + 1) + " x " + (Math.abs(size.getY()) + 1) + " x "
                    + (Math.abs(size.getZ()) + 1));
        }
    }

    public void clear() {
        restart(Minecraft.getInstance());
        first = second = null;
        markedIn = null;
    }

    private BlockPos low() { return BlockPos.min(first, second); }
    private BlockPos high() { return BlockPos.max(first, second); }

    // Mining

    public void prepare(Minecraft client) {
        pending = null;
        walking = false;
        tools.clear();
        LocalPlayer player = client.player;
        if (markedIn != null && client.level != markedIn) clear();
        if (!module.active()) {
            if (owner != null) {
                restart(client);
                owner = null;
                world = null;
                if (!marked()) first = second = null;
            }
            return;
        }
        // Never carry on by itself after a restart, a death or a world change.
        if (player == null || !player.isAlive() || owner != null && (owner != player || world != client.level)) {
            restart(client);
            owner = null;
            turnOff();
            return;
        }
        if (owner == null) {
            owner = player;
            world = client.level;
            FabricCommands.say(marked() ? "Continuing the marked area. Use .area clear to mark another one."
                    : first == null && second == null ? "Click two corners to mark the area." : "Click the other corner.");
        }
        if (!marked()) return;
        boolean full = pauseFull.on() && player.getInventory().getFreeSlot() < 0;
        if (full && !announcedFull) FabricCommands.say("Area Miner is waiting because your inventory is full.");
        announcedFull = full;
        if (full || !canAct(client) || MoveFix.hasOtherRotationOwner(OWNER)) {
            pause(client);
            return;
        }
        if (target != null && !wanted(player, target)) {
            target = null;
            path = null;
        }
        if (target == null && !scan(player)) {
            if (module.active()) MoveFix.release(OWNER);
            return;
        }
        BlockHitResult aim = nearest(player);
        if (aim == null || miner.mining() != null && !aim.getBlockPos().equals(miner.mining())) miner.stop(client);
        if (aim != null) {
            path = null;
            float[] wanted = CombatSupport.rotationsTo(player.getEyePosition(), aim.getLocation());
            if (rotate(player, wanted[0], wanted[1])) pending = aim.getBlockPos();
            return;
        }
        if (!pathfinding.on()) skipTarget(player);
        if (target == null || !navigate(client, player)) MoveFix.release(OWNER);
    }

    /** Mine during input handling, using the rotation from the previous movement packet. */
    public void input(Minecraft client) {
        BlockPos block = pending;
        pending = null;
        LocalPlayer player = client.player;
        if (block == null || player != owner || client.level != world || !MoveFix.ownsRotation(OWNER) || !canAct(client)
                || !wanted(player, block)) return;
        long now = System.nanoTime();
        if (now < nextBreak && !block.equals(miner.mining())) return;
        boolean falling = world.getBlockState(block).getBlock() instanceof FallingBlock;
        if (!miner.mine(client, player, block, reach(player))) return;
        minedThisPass++;
        // Sand and gravel refill the same cell from above.
        if (!falling && mined.merge(block, 1, Integer::sum) >= RETRIES) skipped.add(block);
        nextBreak = now + InventoryAutomationModules.sample(breakDelay) * 1_000_000L;
    }

    /** Looks for the next block over several ticks. True once a target is known. */
    private boolean scan(LocalPlayer player) {
        BlockPos low = low(), high = high();
        int width = high.getX() - low.getX() + 1, depth = high.getZ() - low.getZ() + 1;
        for (int budget = SCAN_BLOCKS; budget > 0; budget--) {
            if (scanColumn >= width * depth) {
                scanColumn = 0;
                if (scanBest == null || anyLayer) scanLayer--;
                if (scanBest != null && (!anyLayer || scanLayer < low.getY())) {
                    target = scanBest;
                    scanBest = null;
                    scanFromTop = anyLayer;
                    if (anyLayer) scanLayer = high.getY();
                    return true;
                }
            }
            if (scanLayer < low.getY()) {
                boolean complete = scanFromTop;
                scanLayer = high.getY();
                scanFromTop = true;
                // Blocks may have fallen into finished layers, so only a full pass counts.
                if (!complete) continue;
                if (skipped.isEmpty() || minedThisPass == 0) {
                    finish();
                    return false;
                }
                // Digging has opened new ways, so try the skipped blocks again.
                skipped.removeIf(pos -> mined.getOrDefault(pos, 0) < RETRIES);
                minedThisPass = 0;
                continue;
            }
            var cell = new BlockPos(low.getX() + scanColumn % width, scanLayer, low.getZ() + scanColumn / width);
            scanColumn++;
            if (wanted(player, cell) && (scanBest == null || distance(player, cell) < distance(player, scanBest))) scanBest = cell;
        }
        return false;
    }

    private static double distance(LocalPlayer player, BlockPos pos) { return player.getEyePosition().distanceToSqr(Vec3.atCenterOf(pos)); }

    private boolean inside(BlockPos pos) {
        BlockPos low = low(), high = high();
        return pos.getX() >= low.getX() && pos.getX() <= high.getX() && pos.getY() >= low.getY() && pos.getY() <= high.getY()
                && pos.getZ() >= low.getZ() && pos.getZ() <= high.getZ();
    }

    private boolean wanted(LocalPlayer player, BlockPos pos) { return inside(pos) && !skipped.contains(pos) && allowed(player, pos); }

    private boolean allowed(LocalPlayer player, BlockPos pos) {
        if (!world.hasChunkAt(pos)) return false;
        BlockState state = world.getBlockState(pos);
        if (state.isAir() || state.getShape(world, pos).isEmpty() || state.getDestroySpeed(world, pos) < 0) return false;
        if (keepContainers.on() && state.getMenuProvider(world, pos) != null) return false;
        if (avoidLava.on()) for (Direction side : Direction.values())
            if (side != Direction.DOWN && world.getFluidState(pos.relative(side)).is(FluidTags.LAVA)) return false;
        return !requireTool.on() || tools.computeIfAbsent(state, key -> miner.hasTool(player, key));
    }

    private BlockHitResult nearest(LocalPlayer player) {
        double reach = reach(player);
        BlockPos current = miner.mining();
        // Finish a block that is already breaking.
        if (current != null && wanted(player, current)) {
            var hit = BlockMiner.aim(world, player, current, reach);
            if (hit != null) return hit;
        }
        Vec3 eyes = player.getEyePosition();
        BlockPos origin = BlockPos.containing(eyes);
        int radius = (int)Math.ceil(reach);
        var feet = new HashSet<BlockPos>();
        for (BlockPos cell : SurroundModule.footprint(player)) feet.add(cell.below());
        record Candidate(BlockPos pos, double cost) { }
        var candidates = new ArrayList<Candidate>();
        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-radius, -radius, -radius), origin.offset(radius, radius, radius))) {
            if (!anyLayer && pos.getY() != target.getY()) continue;
            double distance = eyes.distanceToSqr(Vec3.atCenterOf(pos));
            if (distance > (reach + 1) * (reach + 1) || !wanted(player, pos) || !exposed(pos)) continue;
            boolean floor = feet.contains(pos);
            if (floor && safeFloor.on() && !landing(pos)) continue;
            // Upper blocks first, and the block being stood on last.
            candidates.add(new Candidate(pos.immutable(), distance - pos.getY() * 100 + (floor ? 100_000 : 0)));
        }
        candidates.sort(java.util.Comparator.comparingDouble(Candidate::cost));
        for (int i = 0; i < Math.min(candidates.size(), 40); i++) {
            var hit = BlockMiner.aim(world, player, candidates.get(i).pos(), reach);
            if (hit != null) return hit;
        }
        return null;
    }

    private boolean exposed(BlockPos pos) {
        for (Direction side : Direction.values()) {
            BlockPos next = pos.relative(side);
            if (!world.getBlockState(next).isCollisionShapeFullBlock(world, next)) return true;
        }
        return false;
    }

    /** Something solid and harmless to land on once this floor block is gone. */
    private boolean landing(BlockPos floor) {
        for (int drop = 1; drop <= MAX_FALL; drop++) {
            BlockPos pos = floor.below(drop);
            if (world.getFluidState(pos).is(FluidTags.LAVA)) return false;
            if (!world.getBlockState(pos).getCollisionShape(world, pos).isEmpty()) return true;
        }
        return false;
    }

    // Walking

    /** True while this module is steering the player. */
    private boolean navigate(Minecraft client, LocalPlayer player) {
        var keys = client.options;
        boolean manual = keys.keyUp.isDown() || keys.keyDown.isDown() || keys.keyLeft.isDown() || keys.keyRight.isDown()
                || keys.keyJump.isDown() || keys.keyShift.isDown();
        if (manual || MoveFix.hasForcedMovement() && !MoveFix.ownsForcedMovement(OWNER)) {
            path = null;
            return false;
        }
        if (path == null) {
            // Standing on top of the block works for open layers. Otherwise the route ends as close as it can get.
            BlockPos goal = target.above();
            int range = Math.max(Math.abs(goal.getX() - player.getBlockX()), Math.abs(goal.getZ() - player.getBlockZ())) + 12;
            path = new FarmPath(world, player, goal, range, autoJump.on());
            progress = player.position();
            progressTick = player.tickCount;
        }
        if (!path.ready()) return false;
        Vec3 point = path.waypoint();
        if (point == null) {
            // Let the player come to rest first, since the last step can still bring the block into reach.
            if (player.getDeltaMovement().horizontalDistanceSqr() < 1e-4 && player.onGround()) skipTarget(player);
            return false;
        }
        if (player.tickCount - progressTick > 40) {
            if (player.position().distanceToSqr(progress) < .5 * .5) {
                skipTarget(player);
                return false;
            }
            progress = player.position();
            progressTick = player.tickCount;
        }
        double x = point.x - player.getX(), z = point.z - player.getZ();
        if (!rotate(player, (float)Math.toDegrees(Math.atan2(z, x)) - 90, 15)) return false;
        float[] move = OrbitSteering.keys(x, z, MoveFix.angles(player).yaw());
        float scale = move[0] != 0 && move[1] != 0 ? (float)Math.sqrt(.5) : 1;
        boolean jump = player.isInWater() || autoJump.on() && player.onGround()
                && point.y - player.getY() > player.maxUpStep() + .05 && x * x + z * z < 1.5 * 1.5;
        MoveFix.setForcedMovement(OWNER, move[0] * scale, move[1] * scale, jump);
        walking = true;
        return true;
    }

    private void skipTarget(LocalPlayer player) {
        if (target == null) return;
        skipped.add(target);
        // Nothing this far above the head can be reached from the ground, so don't try each block.
        if (anyLayer && target.getY() > player.getEyeY() + reach(player)) {
            BlockPos low = low(), high = high();
            for (BlockPos pos : BlockPos.betweenClosed(low.atY(target.getY()), high)) skipped.add(pos.immutable());
        }
        anyLayer = true;
        target = null;
        path = null;
        scanLayer = high().getY();
        scanColumn = 0;
        scanBest = null;
        scanFromTop = true;
    }

    private boolean rotate(LocalPlayer player, float yaw, float pitch) {
        var current = MoveFix.angles(player);
        float speed = rotationSpeed.number();
        float nextYaw = current.yaw() + Math.clamp(RotationMath.difference(yaw, current.yaw()), -speed, speed);
        float nextPitch = current.pitch() + Math.clamp(pitch - current.pitch(), -speed, speed);
        if (!MoveFix.requestFallback(player, OWNER, nextYaw, nextPitch)) return false;
        if (!silentAim.on()) {
            player.setYRot(nextYaw);
            player.setXRot(nextPitch);
        }
        return true;
    }

    private double reach(LocalPlayer player) { return Math.min(range.decimal(), player.blockInteractionRange()); }

    private boolean canAct(Minecraft client) {
        var modules = VibeFabric.MODULES;
        return module.active() && MovementSupport.controlling(client) && !client.player.isSpectator()
                && client.gameMode != null && client.getCameraEntity() == client.player
                && !client.player.isUsingItem() && !client.player.isHandsBusy()
                && !client.options.keyAttack.isDown() && !client.options.keyUse.isDown()
                && (miner.mining() != null || !client.gameMode.isDestroying())
                && !modules.world.scaffoldAndBlockIn.scaffold.active()
                && !modules.combat.shieldBreaker.busy() && !modules.combat.auraHasTarget();
    }

    private void finish() {
        BlockPos low = low(), high = high();
        int left = 0;
        for (BlockPos pos : BlockPos.betweenClosed(low, high))
            if (!world.getBlockState(pos).getShape(world, pos).isEmpty()) left++;
        FabricCommands.say(left == 0 ? "Area Miner finished." : "Area Miner finished. " + left + (left == 1 ? " block is" : " blocks are") + " left.");
        clear();
        turnOff();
    }

    private void turnOff() {
        module.enabled().set("Off");
        VibeFabric.saveSettings();
    }

    private void pause(Minecraft client) {
        miner.stop(client);
        miner.releaseItem();
        MoveFix.release(OWNER);
        MoveFix.clearForcedMovement(OWNER);
        path = null;
    }

    /** Forget all progress but keep the corners. */
    private void restart(Minecraft client) {
        pause(client);
        pending = target = scanBest = null;
        skipped.clear();
        mined.clear();
        anyLayer = announcedFull = false;
        minedThisPass = scanColumn = 0;
        nextBreak = 0;
        scanLayer = marked() ? high().getY() : 0;
        scanFromTop = true;
    }

    public void render(Minecraft client) {
        if (!module.active() || !showArea.on() || client.player == null || client.player != owner) return;
        int argb = color.argb(), fill = argb & 0xffffff | 0x20000000;
        BlockPos from = first == null ? second : first, to = marked() ? second : lookedAt(client);
        if (from == null) from = to;
        if (from == null) return;
        if (to == null) to = from;
        Gizmos.cuboid(AABB.encapsulatingFullBlocks(from, to).inflate(.003), GizmoStyle.strokeAndFill(argb, 2, fill)).setAlwaysOnTop();
        if (target != null && marked()) Gizmos.cuboid(miner.mining() == null ? target : miner.mining(), GizmoStyle.stroke(0xffffffff, 2));
        if (!walking || path == null) return;
        Vec3 last = client.player.position().add(0, .07, 0);
        for (Vec3 point : path.remaining()) {
            Vec3 next = point.add(0, .07, 0);
            Gizmos.line(last, next, argb, 2);
            last = next;
        }
    }
}
