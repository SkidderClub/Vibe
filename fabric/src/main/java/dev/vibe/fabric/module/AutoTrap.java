package dev.vibe.fabric.module;

import dev.vibe.combat.RotationMath;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.rotation.MoveFix;
import dev.vibe.inventory.ItemSwitching;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Native placement actions, scoped hotbar selection and shared rotation ownership. */
public final class AutoTrap {
    private static final String OWNER = "autotrap";
    public final Option modes = Option.multi("Modes", List.of("Lava", "Cobweb"), List.of("Cobweb"));
    public final Option noRotation = Option.toggle("No Rotation", false);
    public final Option predictMovement = Option.toggle("Movement Prediction", false);
    public final Option piercing = Option.toggle("Piercing", false).when(() -> !noRotation.on());
    public final Option startDelay = Option.range("Start Delay (ms)", 0, 100, 0, 2000, 5);
    public final Option placeDelay = Option.range("Place Delay (ms)", 250, 400, 0, 3000, 5);
    public final Option rotationSpeed = Option.range("Rotation Speed", 45, 70, 1, 180, 1).when(() -> !noRotation.on());
    public final Option pickup = Option.toggle("Pick Up Lava", true).when(() -> modes.selected("Lava"));
    public final Option pickupDelay = Option.range("Pickup Delay (ms)", 700, 1000, 0, 10000, 25)
            .when(() -> modes.selected("Lava") && pickup.on());
    public final ItemSwitching switching;
    public final Module module;
    private ClientLevel world;
    private Player target;
    private long readyAt, nextPlace, pickupAt;
    private BlockPos lava;

    public AutoTrap() {
        var options = new ArrayList<Option>(List.of(modes, noRotation, predictMovement, piercing, startDelay, placeDelay, rotationSpeed));
        switching = new ItemSwitching(s -> options.add(Option.legacy(s)), "Silent");
        options.addAll(List.of(pickup, pickupDelay));
        module = Modules.toggle("Autotrap", "World", "Place cobwebs or lava at the player you are looking at", false,
                options.toArray(Option[]::new));
    }

    public void tick(Minecraft client) {
        boolean manual = noRotation.on();
        if (manual) MoveFix.discardOwnedState(OWNER);
        if (world != client.level || !module.active()) reset(client.level);
        if (!module.active() || !MovementSupport.controlling(client) || client.gameMode == null
                || client.player.isUsingItem() || client.gameMode.isDestroying() || client.options.keyUse.isDown()) {
            target = null;
            MoveFix.release(OWNER);
            return;
        }
        LocalPlayer player = client.player;
        long now = System.nanoTime() / 1_000_000;
        // Leaving a source behind must not lock all subsequent trap actions.
        if (lava != null && player.getEyePosition().distanceToSqr(Vec3.atCenterOf(lava))
                > Math.pow(player.blockInteractionRange(), 2)) lava = null;
        if (lava != null && pickup.on() && modes.selected("Lava")) {
            if (now < pickupAt) { MoveFix.release(OWNER); return; }
            var fluid = world.getFluidState(lava);
            if (!fluid.is(FluidTags.LAVA) || !fluid.isSource()) lava = null;
            else {
                int bucket = slot(player, false, true);
                var hit = manual ? look(player, world, ClipContext.Fluid.SOURCE_ONLY)
                        : visible(client, Vec3.atCenterOf(lava), ClipContext.Fluid.SOURCE_ONLY);
                boolean aimedAtSource = hit != null && hit.getBlockPos().equals(lava);
                if (bucket >= 0 && aimedAtSource && (manual || aim(player, hit.getLocation()))) {
                    if (use(client, bucket, hit, true)) lava = null;
                    pickupAt = now + sample(placeDelay);
                } else MoveFix.release(OWNER);
                if (!manual || aimedAtSource) return;
            }
        } else lava = null;
        BlockPos destination = null;
        Player selected = null;
        BlockHitResult lookedAt = null;
        if (!manual && piercing.on() && client.hitResult instanceof EntityHitResult entity && entity.getEntity() instanceof Player other) {
            selected = other;
            destination = BlockPos.containing(other.getX(), other.getBoundingBox().minY + .05, other.getZ());
            if (predictMovement.on()) {
                AABB projected = predictedBounds(other);
                BlockPos ahead = BlockPos.containing(projected.getCenter().x, projected.minY + .05, projected.getCenter().z);
                if (world.getBlockState(ahead).canBeReplaced() && world.getFluidState(ahead).isEmpty()
                        && !player.getBoundingBox().intersects(new AABB(ahead))) destination = ahead;
            }
        } else if (client.hitResult instanceof BlockHitResult block && block.getType() == HitResult.Type.BLOCK) {
            lookedAt = block;
            destination = block.getBlockPos().relative(block.getDirection());
            AABB cell = new AABB(destination).inflate(.05);
            for (Player other : world.players()) if (other != player && (other.getBoundingBox().intersects(cell)
                    || predictMovement.on() && predictedBounds(other).intersects(cell))
                    && VibeFabric.MODULES.targets.canTarget(other)) { selected = other; break; }
        }
        if (selected == null || !VibeFabric.MODULES.targets.canTarget(selected) || selected == player
                || destination == null || !world.getBlockState(destination).canBeReplaced()
                || !world.getFluidState(destination).isEmpty() || player.getBoundingBox().intersects(new AABB(destination))) {
            target = null;
            MoveFix.release(OWNER);
            return;
        }
        if (target != selected) { target = selected; readyAt = now + sample(startDelay); }
        if (now < readyAt || now < nextPlace) { MoveFix.release(OWNER); return; }
        // A web is preferred when both materials are selected and available.
        int web = modes.selected("Cobweb") ? slot(player, true, false) : -1;
        boolean bucket = web < 0;
        int slot = bucket && modes.selected("Lava") ? slot(player, false, false) : web;
        if (slot < 0) { MoveFix.release(OWNER); return; }
        BlockHitResult hit = manual ? manualSupport(player, lookedAt, world) : support(client, destination, bucket);
        if (hit == null || !manual && !piercing.on() && intersectsTarget(player, selected, hit.getLocation())) {
            MoveFix.release(OWNER);
            return;
        }
        if (!manual && !aim(player, hit.getLocation())) return;
        if (use(client, slot, hit, bucket) && bucket && pickup.on()) {
            lava = destination.immutable();
            pickupAt = now + sample(pickupDelay);
        }
        nextPlace = now + sample(placeDelay);
    }

    private boolean aim(LocalPlayer player, Vec3 point) {
        float[] wanted = CombatSupport.rotationsTo(player.getEyePosition(), point);
        var current = MoveFix.angles(player);
        float speed = (float)(rotationSpeed.lower() + Math.random() * (rotationSpeed.upper() - rotationSpeed.lower()));
        float dy = RotationMath.difference(wanted[0], current.yaw()), dp = wanted[1] - current.pitch();
        if (!MoveFix.request(player, OWNER, 34, current.yaw() + RotationMath.clamp(dy, -speed, speed),
                current.pitch() + RotationMath.clamp(dp, -speed, speed))) return false;
        return Math.abs(dy) <= speed && Math.abs(dp) <= speed;
    }

    private static int slot(LocalPlayer player, boolean web, boolean empty) {
        for (int i = 0; i < 9; i++) if (player.getInventory().getItem(i).is(web ? Items.COBWEB : empty ? Items.BUCKET : Items.LAVA_BUCKET)) return i;
        return -1;
    }

    private static boolean intersectsTarget(LocalPlayer self, Player target, Vec3 point) {
        return target.getBoundingBox().clip(self.getEyePosition(), point).isPresent();
    }

    private AABB predictedBounds(Player other) {
        var bounds = other.getBoundingBox();
        if (!other.onGround() || other.isPassenger() || other.isInWater() || other.isInLava()) return bounds;
        // Use the actually observed horizontal step and let it decay without assuming further input.
        Vec3 step = new Vec3(other.getX() - other.xo, 0, other.getZ() - other.zo);
        double speed = step.horizontalDistance();
        if (speed < .025 || speed > .65) return bounds;
        for (int tick = 0; tick < 3; tick++) {
            step = step.scale(.546);
            Vec3 allowed = net.minecraft.world.entity.Entity.collideBoundingBox(other, step, bounds, world, List.of());
            bounds = bounds.move(allowed);
            if (allowed.horizontalDistanceSqr() < 1e-5) break;
        }
        return bounds;
    }

    private static BlockHitResult visible(Minecraft client, Vec3 point, ClipContext.Fluid fluids) {
        var player = client.player;
        Vec3 eyes = player.getEyePosition(), delta = point.subtract(eyes);
        if (delta.lengthSqr() > Math.pow(player.blockInteractionRange(), 2)) return null;
        var hit = client.level.clip(new ClipContext(eyes, point.add(delta.normalize().scale(.015)),
                ClipContext.Block.OUTLINE, fluids, player));
        return hit.getType() == HitResult.Type.BLOCK ? hit : null;
    }

    private static BlockHitResult look(LocalPlayer player, ClientLevel world, ClipContext.Fluid fluids) {
        Vec3 eyes = player.getEyePosition();
        Vec3 direction = Vec3.directionFromRotation(player.getXRot(), player.getYRot());
        var hit = world.clip(new ClipContext(eyes, eyes.add(direction.scale(player.blockInteractionRange())),
                ClipContext.Block.OUTLINE, fluids, player));
        return hit.getType() == HitResult.Type.BLOCK ? hit : null;
    }

    private static BlockHitResult manualSupport(LocalPlayer player, BlockHitResult crosshair, ClientLevel world) {
        if (crosshair == null || crosshair.getDirection() == Direction.DOWN
                || world.getBlockState(crosshair.getBlockPos()).canBeReplaced()) return null;
        // Confirm the current camera still hits the same face when a tick runs between rendered frames.
        var hit = look(player, world, ClipContext.Fluid.NONE);
        return hit != null && hit.getBlockPos().equals(crosshair.getBlockPos())
                && hit.getDirection() == crosshair.getDirection() ? hit : null;
    }

    private static BlockHitResult support(Minecraft client, BlockPos destination, boolean lava) {
        for (Direction side : Direction.values()) {
            if (lava && side != Direction.DOWN) continue;
            BlockPos neighbor = destination.relative(side);
            if (client.level.getBlockState(neighbor).canBeReplaced()) continue;
            Vec3 point = Vec3.atCenterOf(destination).add(side.getStepX() * .5, side.getStepY() * .5, side.getStepZ() * .5);
            var hit = visible(client, point, ClipContext.Fluid.NONE);
            if (hit != null && hit.getBlockPos().equals(neighbor) && hit.getDirection() == side.getOpposite()) return hit;
        }
        return null;
    }

    private boolean use(Minecraft client, int slot, BlockHitResult hit, boolean bucket) {
        try (var lease = HotbarSwitches.acquire(client, switching, slot)) {
            if (lease == null || !lease.valid()) return false;
            var player = client.player;
            InteractionResult result = lease.perform(() -> {
                if (!bucket) return client.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, hit);
                if (noRotation.on()) return client.gameMode.useItem(player, InteractionHand.MAIN_HAND);
                float yaw = player.getYRot(), pitch = player.getXRot();
                var angles = MoveFix.angles(player);
                try {
                    player.setYRot(angles.yaw());
                    player.setXRot(angles.pitch());
                    return client.gameMode.useItem(player, InteractionHand.MAIN_HAND);
                } finally { player.setYRot(yaw); player.setXRot(pitch); }
            });
            if (result.consumesAction()) player.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
            return result.consumesAction();
        }
    }

    private void reset(ClientLevel level) {
        world = level;
        target = null;
        lava = null;
        nextPlace = readyAt = pickupAt = 0;
        MoveFix.release(OWNER);
    }

    private static long sample(Option range) {
        long lo = Math.round(range.lower()), hi = Math.round(range.upper());
        return hi <= lo ? lo : ThreadLocalRandom.current().nextLong(lo, hi + 1);
    }
}
