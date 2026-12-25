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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/** Keeps a ring of obsidian around the blocks the player's feet touch. */
public final class SurroundModule {
    private static final String OWNER = "surround";
    /** Above the auras, so protection comes before the next attack. */
    private static final int PRIORITY = 33;
    private static final int CENTER_LIMIT = 20;

    public final Option placeDelay = Option.number("Place Delay (ticks)", 1, 0, 20, 1);
    public final Option rotate = Option.toggle("Rotate", true);
    public final Option silentAim = Option.toggle("Silent Aim", true).when(rotate::on);
    public final Option smoothAim = Option.toggle("Smooth Aim", true).when(rotate::on);
    public final Option aimSpeed = Option.number("Aim Speed", 90, 1, 180, 1).when(() -> rotate.on() && smoothAim.on());
    public final Option blocksPerTick = Option.number("Blocks Per Tick", 1, 1, 8, 1).when(() -> !rotate.on());
    public final Option raycast = Option.toggle("Raycast", true);
    public final Option center = Option.toggle("Center", true);
    public final Option support = Option.toggle("Support Blocks", true);
    public final Option crying = Option.toggle("Use Crying Obsidian", false);
    public final Option breakCrystals = Option.toggle("Break Crystals", true);
    public final Option maxCrystalDamage = Option.decimal("Max Crystal Damage", 8, 1, 20, .5).when(breakCrystals::on);
    public final Option standingStill = Option.toggle("Only Standing Still", true);
    public final Option requireHeld = Option.toggle("Require Held", false);
    public final Option disableOnJump = Option.toggle("Disable On Jump", true);
    public final Option disableWhenDone = Option.toggle("Disable When Done", false);
    public final ItemSwitching switching;
    public final Module module;

    /** Either a block to place through hit, or a crystal that is in the way. */
    private record Plan(BlockPos cell, BlockHitResult hit, EndCrystal crystal, Vec3 aim) { }

    private LocalPlayer actor;
    private ClientLevel world;
    private Plan pending;
    private int nextPlace, nextBreak, centering;

    public SurroundModule() {
        var options = new ArrayList<>(List.of(placeDelay, rotate, silentAim, smoothAim, aimSpeed, blocksPerTick, raycast,
                center, support, crying, breakCrystals, maxCrystalDamage, standingStill, requireHeld, disableOnJump, disableWhenDone));
        switching = new ItemSwitching(setting -> options.add(Option.legacy(setting)), "Silent");
        module = Modules.toggle("Surround", "Crystal PVP", "Surrounds your feet with obsidian",
                false, options.toArray(Option[]::new));
        module.enabled().onChange(value -> { if (!module.active()) reset(); });
    }

    public void prepare(Minecraft client) {
        pending = null;
        if (!module.active() || client.player == null || client.level == null) {
            reset();
            return;
        }
        LocalPlayer player = client.player;
        if (actor != player || world != client.level) {
            boolean moved = actor != null;
            reset();
            actor = player;
            world = client.level;
            // A ring belongs to one place. Don't start another one after a respawn or world change.
            if (moved && disableOnJump.on()) {
                turnOff();
                return;
            }
        }
        if (disableOnJump.on() && MovementSupport.controlling(client) && client.options.keyJump.isDown()) {
            turnOff();
            return;
        }
        if (!canAct(client)) {
            idle();
            return;
        }
        if (center(client, player)) {
            MoveFix.release(OWNER);
            return;
        }
        Set<BlockPos> ring = ring(player);
        if (disableWhenDone.on() && ring.stream().allMatch(this::filled)) {
            turnOff();
            return;
        }
        Plan plan = plan(player, ring);
        if (plan == null) {
            MoveFix.release(OWNER);
            return;
        }
        if (!rotate.on() && plan.crystal() == null) {
            MoveFix.release(OWNER);
            pending = plan;
            return;
        }
        var angles = MoveFix.angles(player);
        var wanted = CombatSupport.rotationsTo(player.getEyePosition(), plan.aim());
        float speed = smoothAim.on() ? aimSpeed.number() : 180;
        float yaw = angles.yaw() + Math.clamp(RotationMath.difference(wanted[0], angles.yaw()), -speed, speed);
        float pitch = angles.pitch() + Math.clamp(wanted[1] - angles.pitch(), -speed, speed);
        if (!MoveFix.request(player, OWNER, PRIORITY, yaw, pitch)) return;
        if (!silentAim.on()) {
            player.setYRot(yaw);
            player.setXRot(pitch);
        }
        pending = plan;
    }

    /** Click during input handling, using the rotation from the previous movement packet. */
    public void input(Minecraft client) {
        Plan plan = pending;
        pending = null;
        LocalPlayer player = client.player;
        if (plan == null || actor != player || !canAct(client)) return;
        if (plan.crystal() != null) {
            breakCrystal(client, player, plan.crystal());
            return;
        }
        if (player.tickCount < nextPlace) return;
        int placed = 0;
        if (rotate.on()) {
            if (!MoveFix.ownsRotation(OWNER)) return;
            var hit = aimedHit(player, plan);
            if (hit != null && place(client, player, plan.cell(), hit)) placed++;
        } else {
            // Each block can support the next one, so look for a fresh face after every click.
            for (Plan next = plan; next != null && next.crystal() == null && placed < blocksPerTick.number();
                    next = plan(player, ring(player))) {
                if (!place(client, player, next.cell(), next.hit())) break;
                placed++;
            }
        }
        if (placed > 0) nextPlace = player.tickCount + Math.max(1, placeDelay.number());
    }

    /** The face the server sees the player looking at, or null while the aim is still on its way. */
    private BlockHitResult aimedHit(LocalPlayer player, Plan plan) {
        var sent = (LocalPlayerRotationAccess)player;
        Vec3 eyes = player.getEyePosition();
        if (raycast.on()) {
            var look = Vec3.directionFromRotation(sent.vibe$lastSentPitch(), sent.vibe$lastSentYaw());
            var hit = world.clip(new ClipContext(eyes, eyes.add(look.scale(player.blockInteractionRange())),
                    ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
            return hit.getType() == HitResult.Type.BLOCK && placesAt(player, hit, plan.cell())
                    && !opensMenu(player, hit.getBlockPos()) ? hit : null;
        }
        var wanted = CombatSupport.rotationsTo(eyes, plan.aim());
        return Math.abs(RotationMath.difference(wanted[0], sent.vibe$lastSentYaw())) < 3
                && Math.abs(wanted[1] - sent.vibe$lastSentPitch()) < 3 ? plan.hit() : null;
    }

    private boolean place(Minecraft client, LocalPlayer player, BlockPos cell, BlockHitResult hit) {
        if (!canPlaceAt(cell)) return false;
        for (InteractionHand hand : InteractionHand.values()) {
            if (!usable(player.getItemInHand(hand))) continue;
            if (hand == InteractionHand.MAIN_HAND
                    && HotbarSwitches.selectedSlot(client) != player.getInventory().getSelectedSlot()) return false;
            return click(client, player, hand, hit);
        }
        try (var lease = HotbarSwitches.acquire(client, switching, hotbarSlot(player))) {
            return lease != null && lease.perform(() -> click(client, player, InteractionHand.MAIN_HAND, hit));
        }
    }

    private boolean click(Minecraft client, LocalPlayer player, InteractionHand hand, BlockHitResult hit) {
        return NativeInput.withSentRotation(player, () -> NativeInput.use(client, player, hand, hit));
    }

    private Plan plan(LocalPlayer player, Set<BlockPos> ring) {
        boolean stocked = hasBlock(player);
        Plan best = null;
        double bestTurn = Double.POSITIVE_INFINITY;
        for (BlockPos cell : ring) {
            if (filled(cell)) continue;
            Plan plan = breakCrystals.on() ? crystalIn(player, cell) : null;
            if (plan != null) return plan;
            if (!stocked) continue;
            plan = placement(player, cell);
            // Without a floor there's nothing to click, so build the floor block first.
            if (plan == null && support.on() && !hasNeighbour(cell)) plan = placement(player, cell.below());
            if (plan == null) continue;
            double turn = turn(player, plan.aim());
            if (turn >= bestTurn) continue;
            bestTurn = turn;
            best = plan;
        }
        return best;
    }

    private static double turn(LocalPlayer player, Vec3 point) {
        var angles = MoveFix.angles(player);
        var wanted = CombatSupport.rotationsTo(player.getEyePosition(), point);
        return Math.abs(RotationMath.difference(wanted[0], angles.yaw())) + Math.abs(wanted[1] - angles.pitch());
    }

    private Plan placement(LocalPlayer player, BlockPos cell) {
        if (!canPlaceAt(cell)) return null;
        // Grass and similar plants are replaced by clicking the plant itself.
        if (!world.getBlockState(cell).getShape(world, cell).isEmpty()) {
            for (Direction side : Direction.values()) {
                var hit = face(player, cell, side, cell);
                if (hit != null) return new Plan(cell, hit, null, hit.getLocation());
            }
        }
        for (Direction side : Direction.values()) {
            BlockPos against = cell.relative(side.getOpposite());
            if (world.getBlockState(against).canBeReplaced() || opensMenu(player, against)) continue;
            var hit = face(player, against, side, cell);
            if (hit != null) return new Plan(cell, hit, null, hit.getLocation());
        }
        return null;
    }

    private boolean hasNeighbour(BlockPos cell) {
        for (Direction side : Direction.values()) if (!world.getBlockState(cell.relative(side)).canBeReplaced()) return true;
        return false;
    }

    private BlockHitResult face(LocalPlayer player, BlockPos block, Direction side, BlockPos cell) {
        var shape = world.getBlockState(block).getShape(world, block);
        if (shape.isEmpty()) return null;
        AABB box = shape.bounds();
        Vec3 normal = Vec3.atLowerCornerOf(side.getUnitVec3i());
        Vec3 point = Vec3.atLowerCornerOf(block).add(box.getCenter())
                .add(normal.x * box.getXsize() / 2, normal.y * box.getYsize() / 2, normal.z * box.getZsize() / 2);
        Vec3 eyes = player.getEyePosition();
        double reach = player.blockInteractionRange();
        if (eyes.distanceToSqr(point) > reach * reach) return null;
        var hit = raycast.on()
                ? world.clip(new ClipContext(eyes, point.subtract(normal.scale(.01)), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player))
                : new BlockHitResult(point, side, block.immutable(), false);
        return hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(block) && placesAt(player, hit, cell) ? hit : null;
    }

    /** Ask the game where the block would end up instead of guessing from the clicked face. */
    private boolean placesAt(LocalPlayer player, BlockHitResult hit, BlockPos cell) {
        var context = new BlockPlaceContext(player, InteractionHand.MAIN_HAND, new ItemStack(Items.OBSIDIAN), hit);
        return context.canPlace() && context.getClickedPos().equals(cell);
    }

    private boolean opensMenu(LocalPlayer player, BlockPos pos) {
        if (player.isSecondaryUseActive()) return false;
        var state = world.getBlockState(pos);
        return state.getMenuProvider(world, pos) != null || state.getBlock() instanceof BedBlock
                || state.getBlock() instanceof RespawnAnchorBlock;
    }

    private boolean canPlaceAt(BlockPos pos) {
        return !world.isOutsideBuildHeight(pos) && world.getWorldBorder().isWithinBounds(pos)
                && world.getBlockState(pos).canBeReplaced()
                && world.isUnobstructed(Blocks.OBSIDIAN.defaultBlockState(), pos, CollisionContext.empty());
    }

    private boolean filled(BlockPos pos) { return !world.getBlockState(pos).canBeReplaced(); }

    /** Every cell beside the one to four cells under the player's hitbox. */
    static Set<BlockPos> ring(Player player) {
        var feet = footprint(player);
        var ring = new LinkedHashSet<BlockPos>();
        for (BlockPos cell : feet) for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockPos next = cell.relative(side);
            if (!feet.contains(next)) ring.add(next);
        }
        return ring;
    }

    static Set<BlockPos> footprint(Player player) {
        AABB box = player.getBoundingBox().deflate(1e-4);
        // Soul sand, chests and other low blocks hold the feet just below the next cell.
        int y = Mth.floor(player.getY() + .2);
        var cells = new LinkedHashSet<BlockPos>();
        for (int x = Mth.floor(box.minX); x <= Mth.floor(box.maxX); x++)
            for (int z = Mth.floor(box.minZ); z <= Mth.floor(box.maxZ); z++) cells.add(new BlockPos(x, y, z));
        return cells;
    }

    /** Walk into the middle of the current block so four blocks are enough. True while walking. */
    private boolean center(Minecraft client, LocalPlayer player) {
        boolean centered = footprint(player).size() == 1;
        if (!center.on() || centered || moving(client) || centering >= CENTER_LIMIT
                || MoveFix.hasForcedMovement() && !MoveFix.ownsForcedMovement(OWNER)) {
            MoveFix.clearForcedMovement(OWNER);
            if (centered || moving(client)) centering = 0;
            return false;
        }
        centering++;
        double x = Mth.floor(player.getX()) + .5 - player.getX(), z = Mth.floor(player.getZ()) + .5 - player.getZ();
        float[] move = OrbitSteering.keys(x, z, MoveFix.angles(player).yaw());
        float scale = move[0] != 0 && move[1] != 0 ? (float)Math.sqrt(.5) : 1;
        MoveFix.setForcedMovement(OWNER, move[0] * scale, move[1] * scale, false);
        return true;
    }

    private static boolean moving(Minecraft client) {
        var keys = client.options;
        return keys.keyUp.isDown() || keys.keyDown.isDown() || keys.keyLeft.isDown() || keys.keyRight.isDown();
    }

    private Plan crystalIn(LocalPlayer player, BlockPos cell) {
        if (player.tickCount < nextBreak || player.hasEffect(MobEffects.WEAKNESS)) return null;
        Vec3 eyes = player.getEyePosition();
        for (EndCrystal crystal : world.getEntitiesOfClass(EndCrystal.class, new AABB(cell))) {
            if (!crystal.isAlive() || !safe(player, crystal)
                    || CombatSupport.distanceToBox(player, crystal) > entityReach(player)) continue;
            AABB box = crystal.getBoundingBox();
            Vec3 aim = new Vec3(Math.clamp(eyes.x, box.minX + .02, box.maxX - .02),
                    Math.clamp(eyes.y, box.minY + .02, box.maxY - .02),
                    Math.clamp(eyes.z, box.minZ + .02, box.maxZ - .02));
            if (CombatSupport.hasLineOfSight(world, player, aim)) return new Plan(cell, null, crystal, aim);
        }
        return null;
    }

    private boolean safe(LocalPlayer player, EndCrystal crystal) {
        double damage = CrystalBlast.damage(player, crystal.position());
        return damage <= maxCrystalDamage.decimal() && damage < player.getHealth() + player.getAbsorptionAmount();
    }

    private void breakCrystal(Minecraft client, LocalPlayer player, EndCrystal crystal) {
        if (!MoveFix.ownsRotation(OWNER) || !crystal.isAlive() || !safe(player, crystal)
                || HotbarSwitches.selectedSlot(client) != player.getInventory().getSelectedSlot()) return;
        var sent = (LocalPlayerRotationAccess)player;
        Vec3 eyes = player.getEyePosition();
        Vec3 end = eyes.add(Vec3.directionFromRotation(sent.vibe$lastSentPitch(), sent.vibe$lastSentYaw()).scale(entityReach(player)));
        var block = world.clip(new ClipContext(eyes, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        var hit = ProjectileUtil.getEntityHitResult(player, eyes, end, new AABB(eyes, end).inflate(1),
                entity -> entity.isPickable() && !entity.isSpectator(), eyes.distanceToSqr(block.getLocation()));
        if (hit == null || hit.getEntity() != crystal || !CrystalAuraModule.hit(client, player, hit)) return;
        // Give the server time to remove the crystal before trying again.
        nextBreak = player.tickCount + 4;
    }

    private static double entityReach(LocalPlayer player) { return player.getAttributeValue(Attributes.ENTITY_INTERACTION_RANGE); }

    private boolean hasBlock(LocalPlayer player) {
        return usable(player.getMainHandItem()) || usable(player.getOffhandItem()) || !requireHeld.on() && hotbarSlot(player) >= 0;
    }

    private boolean usable(ItemStack stack) {
        return stack.is(Items.OBSIDIAN) || crying.on() && stack.is(Items.CRYING_OBSIDIAN);
    }

    private int hotbarSlot(LocalPlayer player) {
        int slot = slotOf(player, Items.OBSIDIAN);
        return slot < 0 && crying.on() ? slotOf(player, Items.CRYING_OBSIDIAN) : slot;
    }

    private static int slotOf(LocalPlayer player, Item item) {
        for (int i = 0; i < 9; i++) if (player.getInventory().getItem(i).is(item)) return i;
        return -1;
    }

    private boolean canAct(Minecraft client) {
        return module.active() && client.level != null && client.gameMode != null && MovementSupport.controlling(client)
                && !client.player.isSpectator() && !client.player.isUsingItem() && client.getCameraEntity() == client.player
                && client.player.onGround() && !(standingStill.on() && moving(client))
                && !client.gameMode.isDestroying() && !VibeFabric.MODULES.combat.shieldBreaker.busy();
    }

    /** True while the ring has a gap that can be closed now. Modules that mine let it finish first. */
    boolean wantsTurn(Minecraft client) {
        LocalPlayer player = client.player;
        return module.active() && player != null && player == actor && client.level == world && player.onGround()
                && !(standingStill.on() && moving(client)) && plan(player, ring(player)) != null;
    }

    private void turnOff() {
        module.enabled().set("Off");
        VibeFabric.saveSettings();
    }

    private void idle() {
        MoveFix.release(OWNER);
        MoveFix.clearForcedMovement(OWNER);
        centering = 0;
    }

    private void reset() {
        idle();
        actor = null;
        world = null;
        pending = null;
        nextPlace = nextBreak = 0;
    }
}
