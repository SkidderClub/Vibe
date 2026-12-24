package dev.vibe.fabric.module;

import dev.vibe.combat.RotationMath;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.mixin.LocalPlayerRotationAccess;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.rotation.MoveFix;
import dev.vibe.inventory.ItemSwitching;
import dev.vibe.movement.OrbitSteering;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Harvests ripe crops, replants them and walks between them with silent rotations. */
public final class AutoFarmModule {
    private static final String OWNER = "auto_farm";
    private static final int SCAN_BLOCKS = 4000, SCAN_HEIGHT = 4, DROP_RANGE = 16, HOLD_TICKS = 40;

    public final Option crops = Option.multi("Crops", FarmCrop.LABELS, FarmCrop.DEFAULTS);
    public final Option harvest = Option.toggle("Harvest", true);
    public final Option replant = Option.toggle("Replant", true);
    public final Option fillSoil = Option.toggle("Plant Empty Farmland", true).when(replant::on);
    public final Option range = Option.decimal("Range", 4.5, 1, 6, .1);
    public final Option rotationSpeed = Option.number("Rotation Speed", 45, 1, 180, 1);
    public final Option breakDelay = Option.range("Break Delay (ms)", 50, 100, 0, 2000, 10);
    public final Option plantDelay = Option.range("Plant Delay (ms)", 50, 100, 0, 2000, 10);
    public final Option raycast = Option.toggle("Raycast", true);
    public final Option pathfinding = Option.toggle("Pathfinding", true);
    public final Option pathRange = Option.number("Path Range", 24, 4, 64, 1).when(pathfinding::on);
    public final Option collect = Option.toggle("Collect Drops", true).when(pathfinding::on);
    public final Option sprint = Option.toggle("Sprint", false).when(pathfinding::on);
    public final Option autoJump = Option.toggle("Auto Jump", true).when(pathfinding::on);
    public final Option showPath = Option.toggle("Show Path", true).when(pathfinding::on);
    public final Option stopFull = Option.toggle("Pause When Full", true);
    public final ItemSwitching switching;
    public final Module module;

    private enum Kind { PLANT, PICK, BREAK }
    private record Job(Kind kind, FarmCrop crop, BlockPos cell, Direction facing) { }
    private record Aim(Job job, BlockHitResult hit) { }

    /** Cells harvested here, with the crop and cocoa direction to restore. */
    private final Map<BlockPos, Job> harvested = new HashMap<>();
    private final Map<BlockPos, Long> recent = new HashMap<>();
    private final Map<BlockPos, Long> unreachable = new HashMap<>();
    private LocalPlayer owner;
    private ClientLevel world;
    private Aim pending;
    private BlockPos mining;
    /** The selected item stays held between actions. Switching back each time would flicker through the hotbar. */
    private HotbarSwitches.Lease held;
    private int idleTicks;
    private long nextBreak, nextPlant;

    private BlockPos goal;
    private ItemEntity drop;
    private FarmPath path;
    private boolean walking;
    private int ring, column;
    private Vec3 progress = Vec3.ZERO;
    private int progressTick;

    public AutoFarmModule() {
        var options = new ArrayList<>(List.of(crops, harvest, replant, fillSoil, range, rotationSpeed, breakDelay, plantDelay, raycast,
                pathfinding, pathRange, collect, sprint, autoJump, showPath, stopFull));
        switching = new ItemSwitching(setting -> options.add(Option.legacy(setting)), "Silent");
        module = Modules.toggle("Auto Farm", "SMP", "Harvests ripe crops, replants them and walks between them", false,
                options.toArray(Option[]::new));
    }

    /** Vanilla stops block breaking whenever the attack key is up. */
    public boolean ownsMining(Minecraft client) {
        return module.active() && mining != null && client.level == world && !client.options.keyAttack.isDown();
    }

    public void prepare(Minecraft client) {
        pending = null;
        walking = false;
        LocalPlayer player = client.player;
        if (!module.active() || player == null || owner != player || world != client.level) {
            reset(client);
            if (!module.active() || player == null) return;
            owner = player;
            world = client.level;
        }
        if (!canAct(client) || MoveFix.hasOtherRotationOwner(OWNER)) {
            stopMining(client);
            releaseItem();
            MoveFix.release(OWNER);
            return;
        }
        long now = System.nanoTime();
        recent.values().removeIf(until -> until <= now);
        unreachable.values().removeIf(until -> until <= now);
        harvested.keySet().removeIf(cell -> world.hasChunkAt(cell) && !recent.containsKey(cell)
                && !world.getBlockState(cell).canBeReplaced());

        boolean full = stopFull.on() && player.getInventory().getFreeSlot() < 0;
        Aim aim = nearest(player, !full);
        if (aim == null || mining != null && !aim.job().cell().equals(mining)) stopMining(client);
        // A short pause can just mean the server hasn't confirmed the last crop yet. Collecting drops needs no item.
        idleTicks = aim == null && (goal == null || drop != null) ? idleTicks + 1 : 0;
        if (idleTicks > HOLD_TICKS) releaseItem();
        if (aim != null) {
            float[] wanted = CombatSupport.rotationsTo(player.getEyePosition(), aim.hit().getLocation());
            if (rotate(player, wanted[0], wanted[1])) pending = aim;
            // Stay in place while there is work in reach.
            path = null;
            goal = null;
            drop = null;
            return;
        }
        if (!pathfinding.on() || full || !navigate(client, player, now)) MoveFix.release(OWNER);
    }

    /** Click during input handling, using the rotation from the previous movement packet. */
    public void input(Minecraft client) {
        Aim aim = pending;
        pending = null;
        LocalPlayer player = client.player;
        if (aim == null || player != owner || client.level != world || !MoveFix.ownsRotation(OWNER) || !canAct(client)) return;
        Job job = aim.job();
        long now = System.nanoTime();
        if (now < (job.kind() == Kind.PLANT ? nextPlant : nextBreak) && !job.cell().equals(mining)) return;
        BlockHitResult hit = clicked(player, aim);
        if (hit == null || !stillWanted(player, job)) return;

        if (job.kind() == Kind.BREAK) {
            harvest(client, player, job, hit, now);
            return;
        }
        boolean plant = job.kind() == Kind.PLANT;
        if (!hold(client, player, slotFor(player, job))) return;
        InteractionHand hand = plant && !player.getInventory().getItem(heldSlot(player)).is(job.crop().seed())
                ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        boolean used = perform(() -> NativeInput.withSentRotation(player, () -> NativeInput.use(client, player, hand, hit)));
        // Give the server time to confirm. A refused cell is retried after nearby work.
        recent.put(job.cell(), now + 1_000_000_000L);
        if (used && plant) harvested.remove(job.cell());
        if (plant) nextPlant = now + InventoryAutomationModules.sample(plantDelay) * 1_000_000L;
        else nextBreak = now + InventoryAutomationModules.sample(breakDelay) * 1_000_000L;
    }

    private void harvest(Minecraft client, LocalPlayer player, Job job, BlockHitResult hit, long now) {
        BlockState before = world.getBlockState(job.cell());
        if (!hold(client, player, slotFor(player, job))) return;
        boolean clicked = perform(() -> NativeInput.mine(client, hit));
        if (!clicked) return;
        mining = job.cell();
        if (world.getBlockState(job.cell()).is(before.getBlock())) return;
        stopMining(client);
        BlockPos root = job.cell();
        if (job.crop().replanted()) harvested.put(root, new Job(Kind.PLANT, job.crop(), root, job.facing()));
        nextBreak = now + InventoryAutomationModules.sample(breakDelay) * 1_000_000L;
    }

    /** The block the server will see under the crosshair, or null while the aim is still turning. */
    private BlockHitResult clicked(LocalPlayer player, Aim aim) {
        var sent = (LocalPlayerRotationAccess)player;
        float yaw = sent.vibe$lastSentYaw(), pitch = sent.vibe$lastSentPitch();
        Vec3 eyes = player.getEyePosition();
        double reach = reach(player);
        if (!raycast.on()) {
            float[] wanted = CombatSupport.rotationsTo(eyes, aim.hit().getLocation());
            boolean facing = Math.abs(RotationMath.difference(wanted[0], yaw)) <= 5 && Math.abs(wanted[1] - pitch) <= 5;
            return facing && aim.hit().getLocation().distanceToSqr(eyes) <= reach * reach ? aim.hit() : null;
        }
        var hit = trace(player, eyes, eyes.add(Vec3.directionFromRotation(pitch, yaw).scale(reach)));
        return accepts(aim.job(), hit) ? hit : null;
    }

    private Aim nearest(LocalPlayer player, boolean mayHarvest) {
        Vec3 eyes = player.getEyePosition();
        double reach = reach(player);
        int radius = (int)Math.ceil(reach);
        BlockPos origin = BlockPos.containing(eyes);
        var jobs = new ArrayList<Job>();
        for (BlockPos cell : BlockPos.betweenClosed(origin.offset(-radius, -radius, -radius), origin.offset(radius, radius, radius))) {
            if (eyes.distanceToSqr(Vec3.atCenterOf(cell)) > (reach + 1) * (reach + 1) || recent.containsKey(cell)) continue;
            Job job = job(player, cell);
            if (job == null || job.kind() != Kind.PLANT && !mayHarvest) continue;
            // Finish a block that is already breaking.
            if (cell.equals(mining)) {
                Aim aim = aim(player, job, eyes, reach);
                if (aim != null) return aim;
            }
            jobs.add(job);
        }
        // Finish everything the held item can do before switching to another one.
        int current = heldSlot(player);
        jobs.sort(Comparator.<Job>comparingInt(job -> slotFor(player, job) == current ? 0 : 1).thenComparingDouble(job -> eyes.distanceToSqr(Vec3.atCenterOf(job.cell()))
                - (job.kind() == Kind.PLANT ? 4 : 0)));
        for (int i = 0; i < Math.min(jobs.size(), 40); i++) {
            Aim aim = aim(player, jobs.get(i), eyes, reach);
            if (aim != null) return aim;
        }
        return null;
    }

    /** What should happen to this cell now, or null when there is nothing to do. */
    private Job job(LocalPlayer player, BlockPos cell) {
        BlockState state = world.getBlockState(cell);
        if (harvest.on()) {
            FarmCrop ripe = FarmCrop.ripe(world, cell, state);
            if (ripe != null && crops.selected(ripe.label)) {
                // Both pitcher plant halves break together and the lower one marks the soil.
                if (ripe == FarmCrop.PITCHER_PLANTS && world.getBlockState(cell.below()).is(Blocks.PITCHER_CROP)) return null;
                return new Job(ripe.picked() ? Kind.PICK : Kind.BREAK, ripe, cell.immutable(),
                        state.is(Blocks.COCOA) ? state.getValue(CocoaBlock.FACING) : null);
            }
        }
        if (!replant.on() || !state.canBeReplaced() || !state.getFluidState().isEmpty()) return null;
        Job remembered = harvested.get(cell);
        if (remembered != null) return plantable(player, remembered) ? remembered : null;
        if (!fillSoil.on() || !(world.getBlockState(cell.below()).getBlock() instanceof FarmlandBlock)) return null;
        // Continue the row next to an empty spot before falling back to the first crop with seeds.
        for (Direction side : Direction.Plane.HORIZONTAL) {
            for (FarmCrop crop : FarmCrop.values()) {
                if (!crop.onFarmland() || !world.getBlockState(cell.relative(side)).is(crop.planted())) continue;
                var job = new Job(Kind.PLANT, crop, cell.immutable(), null);
                if (plantable(player, job)) return job;
            }
        }
        for (FarmCrop crop : FarmCrop.values()) {
            if (!crop.onFarmland()) continue;
            var job = new Job(Kind.PLANT, crop, cell.immutable(), null);
            if (plantable(player, job)) return job;
        }
        return null;
    }

    private boolean plantable(LocalPlayer player, Job job) {
        if (!crops.selected(job.crop().label) || seedSlot(player, job.crop()) < 0) return false;
        BlockState planted = job.crop().planted().defaultBlockState();
        if (job.facing() != null) planted = planted.setValue(CocoaBlock.FACING, job.facing());
        return planted.canSurvive(world, job.cell());
    }

    private boolean stillWanted(LocalPlayer player, Job job) {
        Job current = job(player, job.cell());
        return current != null && current.kind() == job.kind() && current.crop() == job.crop();
    }

    private Aim aim(LocalPlayer player, Job job, Vec3 eyes, double reach) {
        BlockPos block = target(job);
        var shape = world.getBlockState(block).getShape(world, block);
        if (shape.isEmpty()) return null;
        AABB box = shape.bounds().move(block);
        var points = new ArrayList<Vec3>();
        Direction side;
        if (job.kind() == Kind.PLANT) {
            side = job.facing() == null ? Direction.UP : job.facing().getOpposite();
            Vec3 face = box.getCenter().add(side.getStepX() * box.getXsize() * .499, side.getStepY() * box.getYsize() * .499,
                    side.getStepZ() * box.getZsize() * .499);
            points.add(face);
            for (double a : new double[]{-.3, .3}) for (double b : new double[]{-.3, .3})
                points.add(side.getAxis() == Direction.Axis.Y ? face.add(a, 0, b)
                        : side.getAxis() == Direction.Axis.X ? face.add(0, a, b) : face.add(a, b, 0));
        } else {
            Vec3 center = box.getCenter();
            points.add(center);
            points.add(center.add(0, box.getYsize() * .45, 0));
            side = Direction.getApproximateNearest(eyes.subtract(center));
        }
        for (Vec3 point : points) {
            if (point.distanceToSqr(eyes) > reach * reach) continue;
            if (!raycast.on()) return new Aim(job, new BlockHitResult(point, side, block, false));
            var hit = trace(player, eyes, point.add(point.subtract(eyes).normalize().scale(.02)));
            if (accepts(job, hit)) return new Aim(job, hit);
        }
        return null;
    }

    /** Seeds are placed by clicking the soil, and cocoa by clicking its log. */
    private static BlockPos target(Job job) {
        if (job.kind() != Kind.PLANT) return job.cell();
        return job.facing() == null ? job.cell().below() : job.cell().relative(job.facing());
    }

    private boolean accepts(Job job, BlockHitResult hit) {
        if (hit.getType() != HitResult.Type.BLOCK) return false;
        if (job.kind() != Kind.PLANT) return hit.getBlockPos().equals(job.cell())
                || job.crop() == FarmCrop.PITCHER_PLANTS && hit.getBlockPos().equals(job.cell().above())
                && world.getBlockState(job.cell().above()).is(Blocks.PITCHER_CROP);
        Direction side = job.facing() == null ? Direction.UP : job.facing().getOpposite();
        return hit.getBlockPos().equals(target(job)) && hit.getDirection() == side;
    }

    private BlockHitResult trace(LocalPlayer player, Vec3 from, Vec3 to) {
        return world.clip(new ClipContext(from, to, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
    }

    private boolean rotate(LocalPlayer player, float yaw, float pitch) {
        var current = MoveFix.angles(player);
        float speed = rotationSpeed.number();
        return MoveFix.requestFallback(player, OWNER,
                current.yaw() + Math.clamp(RotationMath.difference(yaw, current.yaw()), -speed, speed),
                current.pitch() + Math.clamp(pitch - current.pitch(), -speed, speed));
    }

    /** True while this module is steering the player. */
    private boolean navigate(Minecraft client, LocalPlayer player, long now) {
        var keys = client.options;
        boolean manual = keys.keyUp.isDown() || keys.keyDown.isDown() || keys.keyLeft.isDown() || keys.keyRight.isDown()
                || keys.keyJump.isDown() || keys.keyShift.isDown();
        if (manual || MoveFix.hasForcedMovement() && !MoveFix.ownsForcedMovement(OWNER)) {
            path = null;
            return false;
        }
        if (drop != null && !collectable(player, drop) || drop == null && goal != null && job(player, goal) == null) clearGoal();
        if (goal == null && !findGoal(player)) return false;
        if (path == null) {
            path = new FarmPath(world, player, goal, pathRange.number(), autoJump.on());
            progress = player.position();
            progressTick = player.tickCount;
        }
        if (!path.ready()) return false;
        Vec3 point = path.waypoint();
        if (point == null || player.tickCount - progressTick > 40) {
            boolean stuck = point != null && player.position().distanceToSqr(progress) < .5 * .5;
            if (point == null || stuck) {
                unreachable.put(goal, now + 10_000_000_000L);
                clearGoal();
                return false;
            }
            progress = player.position();
            progressTick = player.tickCount;
        }
        double x = point.x - player.getX(), z = point.z - player.getZ();
        if (!rotate(player, (float)Math.toDegrees(Math.atan2(z, x)) - 90, 15)) return false;
        float[] move = OrbitSteering.keys(x, z, MoveFix.angles(player).yaw());
        float scale = move[0] != 0 && move[1] != 0 ? (float)Math.sqrt(.5) : 1;
        double rise = point.y - player.getY();
        boolean jump = player.isInWater() || autoJump.on() && player.onGround() && rise > player.maxUpStep() + .05
                && x * x + z * z < 1.5 * 1.5;
        MoveFix.setForcedMovement(OWNER, move[0] * scale, move[1] * scale, jump);
        walking = true;
        return true;
    }

    private boolean findGoal(LocalPlayer player) {
        if (collect.on()) {
            double best = Double.POSITIVE_INFINITY;
            double limit = Math.min(DROP_RANGE, pathRange.number());
            for (ItemEntity item : world.getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(limit, 3, limit))) {
                double distance = player.distanceToSqr(item);
                if (distance >= best || !collectable(player, item) || unreachable.containsKey(cell(item))) continue;
                best = distance;
                drop = item;
            }
            if (drop != null) {
                goal = cell(drop);
                return true;
            }
        }
        // Rings grow outwards from the player, so the first match is close to the nearest crop.
        BlockPos origin = FarmPath.feet(player);
        int budget = SCAN_BLOCKS;
        while (budget > 0) {
            int side = ring * 2, length = Math.max(1, side * 4);
            if (column >= length) {
                column = 0;
                if (++ring > pathRange.number()) {
                    ring = 0;
                    return false;
                }
                continue;
            }
            int along = side == 0 ? 0 : column % side, edge = side == 0 ? 0 : column / side;
            column++;
            int dx = switch (edge) { case 0 -> -ring + along; case 1 -> ring; case 2 -> ring - along; default -> -ring; };
            int dz = switch (edge) { case 0 -> -ring; case 1 -> -ring + along; case 2 -> ring; default -> ring - along; };
            if (!world.hasChunkAt(origin.offset(dx, 0, dz))) { budget--; continue; }
            for (int dy = -SCAN_HEIGHT; dy <= SCAN_HEIGHT; dy++, budget--) {
                BlockPos cell = origin.offset(dx, dy, dz);
                if (unreachable.containsKey(cell) || recent.containsKey(cell) || job(player, cell) == null) continue;
                goal = cell;
                ring = column = 0;
                return true;
            }
        }
        return false;
    }

    /** Items on farmland lie slightly below the cell they should be walked to. */
    private static BlockPos cell(ItemEntity item) { return BlockPos.containing(item.getX(), item.getY() + .2, item.getZ()); }

    private boolean collectable(LocalPlayer player, ItemEntity item) {
        if (!item.isAlive() || !item.onGround() || item.level() != player.level()) return false;
        for (FarmCrop crop : FarmCrop.values()) if (crops.selected(crop.label) && crop.drops(item.getItem())) return true;
        return false;
    }

    private void clearGoal() {
        goal = null;
        drop = null;
        path = null;
        ring = column = 0;
    }

    /** Hold sprint through the normal input sample. Vanilla still decides whether sprinting can start. */
    public void moveInput(LocalPlayer player) {
        if (!walking || player != owner || !sprint.on() || !MoveFix.ownsForcedMovement(OWNER)) return;
        Input keys = player.input.keyPresses;
        player.input.keyPresses = new Input(keys.forward(), keys.backward(), keys.left(), keys.right(), keys.jump(), keys.shift(), true);
    }

    public void render() {
        if (!module.active() || !walking || !showPath.on() || path == null || owner == null) return;
        Vec3 from = owner.position().add(0, .07, 0);
        for (Vec3 point : path.remaining()) {
            Vec3 to = point.add(0, .07, 0);
            Gizmos.line(from, to, 0xDD7BE495, 2.2f);
            from = to;
        }
    }

    private int heldSlot(LocalPlayer player) {
        return held != null && held.valid() ? held.slot() : player.getInventory().getSelectedSlot();
    }

    /** The held slot whenever it can do the job, so switches only happen when they are needed. */
    private int slotFor(LocalPlayer player, Job job) {
        return switch (job.kind()) {
            case PLANT -> seedSlot(player, job.crop());
            // Bone meal in the hand would fertilise a berry bush instead of picking it.
            case PICK -> slotWhere(player, stack -> !stack.is(Items.BONE_MEAL));
            case BREAK -> toolSlot(player, world.getBlockState(job.cell()));
        };
    }

    private int seedSlot(LocalPlayer player, FarmCrop crop) {
        int slot = slotWhere(player, stack -> stack.is(crop.seed()));
        return slot < 0 && player.getOffhandItem().is(crop.seed()) ? heldSlot(player) : slot;
    }

    private int slotWhere(LocalPlayer player, Predicate<ItemStack> wanted) {
        int current = heldSlot(player);
        if (wanted.test(player.getInventory().getItem(current))) return current;
        for (int i = 0; i < 9; i++) if (wanted.test(player.getInventory().getItem(i))) return i;
        return -1;
    }

    private int toolSlot(LocalPlayer player, BlockState state) {
        // Spears stab instead of breaking the block.
        int current = slotWhere(player, stack -> !stack.has(DataComponents.PIERCING_WEAPON));
        if (state.getDestroySpeed(world, BlockPos.ZERO) == 0) return current;
        int best = VibeFabric.MODULES.world.autoToolAndWater.bestToolForBlock(player, state);
        var inventory = player.getInventory();
        return best < 0 || inventory.getItem(best).has(DataComponents.PIERCING_WEAPON) || current >= 0
                && inventory.getItem(best).getDestroySpeed(state) <= inventory.getItem(current).getDestroySpeed(state) ? current : best;
    }

    /** Keeps or changes the held slot. False while another module owns the hotbar. */
    private boolean hold(Minecraft client, LocalPlayer player, int slot) {
        if (slot < 0) return false;
        if (held != null && held.valid() && held.slot() == slot) return true;
        releaseItem();
        if (slot == player.getInventory().getSelectedSlot()) return HotbarSwitches.selectedSlot(client) == slot;
        held = HotbarSwitches.acquire(client, switching, slot);
        return held != null;
    }

    private boolean perform(BooleanSupplier action) {
        return held == null ? action.getAsBoolean() : held.perform(action::getAsBoolean);
    }

    private void releaseItem() {
        if (held == null) return;
        held.close();
        held = null;
    }

    private double reach(LocalPlayer player) { return Math.min(range.decimal(), player.blockInteractionRange()); }

    private boolean canAct(Minecraft client) {
        var modules = VibeFabric.MODULES;
        return module.active() && MovementSupport.controlling(client) && !client.player.isSpectator()
                && client.gameMode != null && client.getCameraEntity() == client.player
                && !client.player.isUsingItem() && !client.player.isHandsBusy() && !client.player.isSecondaryUseActive()
                && !client.options.keyAttack.isDown() && !client.options.keyUse.isDown()
                && (mining != null || !client.gameMode.isDestroying())
                && !modules.world.bed.ownsMining(client) && !modules.builder.ownsMining(client)
                && !modules.world.scaffoldAndBlockIn.scaffold.active()
                && !modules.combat.shieldBreaker.busy() && !modules.combat.auraHasTarget();
    }

    private void stopMining(Minecraft client) {
        if (mining != null && client.gameMode != null && client.player != null && !client.options.keyAttack.isDown())
            client.gameMode.stopDestroyBlock();
        mining = null;
    }

    private void reset(Minecraft client) {
        if (owner == null) return;
        stopMining(client);
        releaseItem();
        idleTicks = 0;
        MoveFix.release(OWNER);
        MoveFix.clearForcedMovement(OWNER);
        harvested.clear();
        recent.clear();
        unreachable.clear();
        clearGoal();
        nextBreak = nextPlant = 0;
        owner = null;
        world = null;
    }
}
