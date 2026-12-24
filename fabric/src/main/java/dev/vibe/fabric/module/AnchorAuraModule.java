package dev.vibe.fabric.module;

import dev.vibe.combat.RotationMath;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.mixin.LocalPlayerRotationAccess;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.rotation.MoveFix;
import dev.vibe.inventory.ItemSwitching;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/** Places, charges and detonates respawn anchors with normal use clicks and Vibe's rotation owner. */
public final class AnchorAuraModule {
    private static final String OWNER = "anchor_aura";
    private static final int PRIORITY = 21;

    public final Option range = Option.decimal("Range", 4.5, 1, 6, .1);
    public final Option glowstone = Option.range("Glowstone", 1, 1, 1, RespawnAnchorBlock.MAX_CHARGES, 1);
    public final Option placeDelay = Option.number("Place Delay (ticks)", 1, 0, 20, 1);
    public final Option chargeDelay = Option.number("Charge Delay (ticks)", 1, 0, 20, 1);
    public final Option detonateDelay = Option.number("Detonate Delay (ticks)", 1, 0, 20, 1);
    public final Option silentAim = Option.toggle("Silent Aim", true);
    public final Option smoothAim = Option.toggle("Smooth Aim", true);
    public final Option aimSpeed = Option.number("Aim Speed", 45, 1, 180, 1).when(smoothAim::on);
    public final Option minDamage = Option.decimal("Min Target Damage", 5, 1, 20, .5);
    public final Option maxSelfDamage = Option.decimal("Max Self Damage", 10, 1, 20, .5);
    public final Option antiSuicide = Option.toggle("Anti-Suicide", true);
    public final Option requireHeld = Option.toggle("Require Held", false);
    public final ItemSwitching switching;
    public final Module module;

    private enum Step { PLACE, CHARGE, DETONATE }
    /** clicked is the block under the crosshair; anchor is where the explosion happens. */
    private record Plan(Step step, Player target, BlockPos anchor, BlockHitResult hit) { }

    private final Map<BlockPos, Integer> charges = new HashMap<>();
    private final Map<BlockPos, Integer> waiting = new HashMap<>();
    private LocalPlayer actor;
    private ClientLevel world;
    private Plan pending;
    private int nextAction;

    public AnchorAuraModule() {
        var options = new ArrayList<>(List.of(range, glowstone, placeDelay, chargeDelay, detonateDelay, silentAim, smoothAim,
                aimSpeed, minDamage, maxSelfDamage, antiSuicide, requireHeld));
        switching = new ItemSwitching(setting -> options.add(Option.legacy(setting)), "Silent");
        module = Modules.toggle("Anchor Aura", "Crystal PVP", "Places, charges and detonates respawn anchors near eligible players",
                false, options.toArray(Option[]::new));
        module.enabled().onChange(value -> { if (!module.active()) reset(); });
    }

    public void prepare(Minecraft client) {
        pending = null;
        if (!canAct(client)) {
            reset();
            return;
        }
        LocalPlayer player = client.player;
        if (actor != player || world != client.level) {
            reset();
            actor = player;
            world = client.level;
        }
        if (MoveFix.hasOtherRotationOwner(OWNER)) return;
        waiting.values().removeIf(until -> until <= player.tickCount);
        charges.keySet().removeIf(pos -> !world.getBlockState(pos).is(Blocks.RESPAWN_ANCHOR) && !waiting.containsKey(pos));

        Player target = findTarget(player);
        Plan plan = target == null ? null : plan(player, target);
        if (plan == null) {
            MoveFix.release(OWNER);
            return;
        }
        var angles = MoveFix.angles(player);
        var wanted = CombatSupport.rotationsTo(player.getEyePosition(), plan.hit().getLocation());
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
        if (plan == null || actor != player || !MoveFix.ownsRotation(OWNER) || !canAct(client)
                || player.tickCount < nextAction || !validTarget(player, plan.target())) return;
        var sent = (LocalPlayerRotationAccess)player;
        var eyes = player.getEyePosition();
        var look = Vec3.directionFromRotation(sent.vibe$lastSentPitch(), sent.vibe$lastSentYaw());
        var hit = world.clip(new ClipContext(eyes, eyes.add(look.scale(reach(player))),
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        if (hit.getType() != HitResult.Type.BLOCK || !hit.getBlockPos().equals(plan.hit().getBlockPos())) return;
        // Damage can change between aiming and clicking as either player moves.
        if (score(player, plan.target(), plan.anchor(), 0) <= 0) return;

        switch (plan.step()) {
            case PLACE -> {
                if (hit.getDirection() != plan.hit().getDirection() || !canPlaceAt(plan.anchor())) return;
                if (!click(client, player, hit, handFor(player, Items.RESPAWN_ANCHOR), hotbarSlot(player, Items.RESPAWN_ANCHOR))) return;
                nextAction = player.tickCount + Math.max(1, chargeDelay.number());
            }
            case CHARGE -> {
                if (!world.getBlockState(plan.anchor()).is(Blocks.RESPAWN_ANCHOR)) return;
                if (!click(client, player, hit, handFor(player, Items.GLOWSTONE), hotbarSlot(player, Items.GLOWSTONE))) return;
                var state = world.getBlockState(plan.anchor());
                boolean ready = state.is(Blocks.RESPAWN_ANCHOR)
                        && state.getValue(RespawnAnchorBlock.CHARGE) >= wantedCharge(player, plan.anchor());
                nextAction = player.tickCount + Math.max(1, (ready ? detonateDelay : chargeDelay).number());
            }
            case DETONATE -> {
                int slot = detonatorSlot(player);
                if (slot < 0) return;
                var hand = slot == player.getInventory().getSelectedSlot() ? InteractionHand.MAIN_HAND : null;
                if (!click(client, player, hit, hand, slot)) return;
                // The server removes the anchor. Don't click it again while that update is on its way.
                var info = client.getConnection() == null ? null : client.getConnection().getPlayerInfo(player.getUUID());
                waiting.put(plan.anchor(), player.tickCount + Math.max(6, info == null ? 6 : (info.getLatency() + 49) / 50 + 4));
                charges.remove(plan.anchor());
                nextAction = player.tickCount + Math.max(1, placeDelay.number());
            }
        }
    }

    private boolean click(Minecraft client, LocalPlayer player, BlockHitResult hit, InteractionHand hand, int slot) {
        if (hand != null) {
            if (hand == InteractionHand.MAIN_HAND
                    && HotbarSwitches.selectedSlot(client) != player.getInventory().getSelectedSlot()) return false;
            return NativeInput.withSentRotation(player, () -> NativeInput.use(client, player, hand, hit));
        }
        try (var lease = HotbarSwitches.acquire(client, switching, slot)) {
            return lease != null && lease.perform(() -> NativeInput.withSentRotation(player,
                    () -> NativeInput.use(client, player, InteractionHand.MAIN_HAND, hit)));
        }
    }

    private Plan plan(LocalPlayer player, Player target) {
        boolean fuel = has(player, Items.GLOWSTONE);
        double reach = reach(player);
        int radius = (int)Math.ceil(reach);
        var eyes = player.getEyePosition();
        var origin = BlockPos.containing(eyes);
        Plan existing = null, placement = null;
        double bestExisting = 0, bestPlacement = 0;
        boolean mayPlace = fuel && (handFor(player, Items.RESPAWN_ANCHOR) != null
                || !requireHeld.on() && hotbarSlot(player, Items.RESPAWN_ANCHOR) >= 0);
        for (BlockPos cursor : BlockPos.betweenClosed(origin.offset(-radius, -radius, -radius), origin.offset(radius, radius, radius))) {
            if (eyes.distanceToSqr(Vec3.atCenterOf(cursor)) > (reach + 1.2) * (reach + 1.2)) continue;
            var state = world.getBlockState(cursor);
            if (state.is(Blocks.RESPAWN_ANCHOR)) {
                if (waiting.containsKey(cursor)) continue;
                double score = score(player, target, cursor, bestExisting);
                if (score <= bestExisting) continue;
                int charge = state.getValue(RespawnAnchorBlock.CHARGE);
                // Running out of glowstone shouldn't leave a loaded anchor standing.
                boolean ready = charge >= wantedCharge(player, cursor) || !fuel && charge > 0;
                if (!ready && !fuel || ready && detonatorSlot(player) < 0) continue;
                var hit = visibleFace(player, cursor, null, reach);
                if (hit == null) continue;
                bestExisting = score;
                existing = new Plan(ready ? Step.DETONATE : Step.CHARGE, target, cursor.immutable(), hit);
            } else if (existing == null && mayPlace && canPlaceAt(cursor)) {
                double score = score(player, target, cursor, bestPlacement);
                if (score <= bestPlacement) continue;
                var hit = placementFace(player, cursor, reach);
                if (hit == null) continue;
                bestPlacement = score;
                placement = new Plan(Step.PLACE, target, cursor.immutable(), hit);
            }
        }
        return existing != null ? existing : placement;
    }

    /** Pick one amount within the slider's range for each anchor and keep it until the anchor explodes. */
    private int wantedCharge(LocalPlayer player, BlockPos pos) {
        // An offhand glowstone would charge the anchor instead of detonating it, unless it's already full.
        if (player.getOffhandItem().is(Items.GLOWSTONE)) return RespawnAnchorBlock.MAX_CHARGES;
        int low = (int)Math.round(glowstone.lower()), high = (int)Math.round(glowstone.upper());
        Integer chosen = charges.get(pos);
        if (chosen == null || chosen < low || chosen > high) {
            chosen = ThreadLocalRandom.current().nextInt(low, high + 1);
            charges.put(pos.immutable(), chosen);
        }
        return chosen;
    }

    private boolean canPlaceAt(BlockPos pos) {
        if (waiting.containsKey(pos) || !world.getBlockState(pos).canBeReplaced() || !world.getWorldBorder().isWithinBounds(pos)) return false;
        return world.isUnobstructed(Blocks.RESPAWN_ANCHOR.defaultBlockState(), pos, CollisionContext.empty());
    }

    private BlockHitResult placementFace(LocalPlayer player, BlockPos cell, double reach) {
        for (Direction side : Direction.values()) {
            BlockPos support = cell.relative(side.getOpposite());
            var state = world.getBlockState(support);
            // Clicking an interactive block would use it instead of placing the anchor.
            if (state.canBeReplaced() || state.is(Blocks.RESPAWN_ANCHOR) || state.getBlock() instanceof BedBlock
                    || state.getMenuProvider(world, support) != null || !state.isFaceSturdy(world, support, side)) continue;
            var hit = visibleFace(player, support, side, reach);
            if (hit != null) return hit;
        }
        return null;
    }

    private BlockHitResult visibleFace(LocalPlayer player, BlockPos block, Direction wanted, double reach) {
        Vec3 eyes = player.getEyePosition();
        for (Direction side : wanted == null ? Direction.values() : new Direction[]{wanted}) {
            Vec3 face = Vec3.atCenterOf(block).add(Vec3.atLowerCornerOf(side.getUnitVec3i()).scale(.499));
            if (eyes.distanceToSqr(face) > reach * reach) continue;
            var hit = world.clip(new ClipContext(eyes, face, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
            if (hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(block)
                    && (wanted == null || hit.getDirection() == wanted)) return hit;
        }
        return null;
    }

    private double score(LocalPlayer player, Player target, BlockPos anchor, double best) {
        double health = target.getHealth() + target.getAbsorptionAmount();
        double needed = Math.min(minDamage.decimal(), health);
        double limit = CrystalBlast.anchorDamageLimit(target, anchor);
        if (limit < needed || Math.min(limit, health) <= best) return 0;
        double damage = CrystalBlast.anchorDamage(target, anchor);
        if (damage < needed) return 0;
        double self = CrystalBlast.anchorDamage(player, anchor);
        if (self > maxSelfDamage.decimal()
                || antiSuicide.on() && self >= player.getHealth() + player.getAbsorptionAmount()) return 0;
        return Math.max(.01, Math.min(damage, health) - self * .5);
    }

    private Player findTarget(LocalPlayer player) {
        Player nearest = null;
        double best = Double.POSITIVE_INFINITY;
        for (Player candidate : world.players()) {
            if (!validTarget(player, candidate)) continue;
            double distance = player.distanceToSqr(candidate);
            if (distance < best) {
                best = distance;
                nearest = candidate;
            }
        }
        return nearest;
    }

    private boolean validTarget(LocalPlayer player, Player target) {
        double limit = range.decimal() + 2;
        return !target.isCreative() && !target.isSpectator() && player.distanceToSqr(target) <= limit * limit
                && VibeFabric.MODULES.targets.canTarget(target);
    }

    /** Any item except glowstone makes a charged anchor react to the click. */
    private static int detonatorSlot(LocalPlayer player) {
        int selected = player.getInventory().getSelectedSlot();
        if (!player.getInventory().getItem(selected).is(Items.GLOWSTONE)) return selected;
        for (int i = 0; i < 9; i++) if (!player.getInventory().getItem(i).is(Items.GLOWSTONE)) return i;
        return -1;
    }

    private static boolean has(LocalPlayer player, Item item) {
        return handFor(player, item) != null || hotbarSlot(player, item) >= 0;
    }

    private static int hotbarSlot(LocalPlayer player, Item item) {
        for (int i = 0; i < 9; i++) if (player.getInventory().getItem(i).is(item)) return i;
        return -1;
    }

    private static InteractionHand handFor(LocalPlayer player, Item item) {
        if (player.getMainHandItem().is(item)) return InteractionHand.MAIN_HAND;
        return player.getOffhandItem().is(item) ? InteractionHand.OFF_HAND : null;
    }

    private double reach(LocalPlayer player) { return Math.min(range.decimal(), player.blockInteractionRange()); }

    private boolean canAct(Minecraft client) {
        return module.active() && client.level != null && client.gameMode != null && MovementSupport.controlling(client)
                && !client.player.isSpectator() && !client.player.isUsingItem() && client.getCameraEntity() == client.player
                // Sneaking places blocks against an anchor instead of using it.
                && !client.player.isSecondaryUseActive()
                && !client.gameMode.isDestroying() && !VibeFabric.MODULES.combat.shieldBreaker.busy()
                && !VibeFabric.MODULES.combat.auraHasTarget()
                // Where anchors work they set the spawn point and never explode.
                && !client.level.environmentAttributes().getValue(EnvironmentAttributes.RESPAWN_ANCHOR_WORKS, client.player.blockPosition());
    }

    private void reset() {
        MoveFix.release(OWNER);
        actor = null;
        world = null;
        pending = null;
        nextAction = 0;
        charges.clear();
        waiting.clear();
    }
}
