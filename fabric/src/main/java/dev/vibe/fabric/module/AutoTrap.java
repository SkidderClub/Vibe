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
    public final Option piercing = Option.toggle("Piercing", false);
    public final Option startDelay = Option.range("Start Delay (ms)", 0, 100, 0, 2000, 5);
    public final Option placeDelay = Option.range("Place Delay (ms)", 250, 400, 0, 3000, 5);
    public final Option rotationSpeed = Option.range("Rotation Speed", 45, 70, 1, 180, 1);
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
        var options = new ArrayList<Option>(List.of(modes, piercing, startDelay, placeDelay, rotationSpeed));
        switching = new ItemSwitching(s -> options.add(Option.legacy(s)), "Silent");
        options.addAll(List.of(pickup, pickupDelay));
        module = Modules.toggle("Autotrap", "World", "Place cobwebs or lava at the player you are looking at", false,
                options.toArray(Option[]::new));
    }

    public void tick(Minecraft client) {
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
                var hit = visible(client, Vec3.atCenterOf(lava), ClipContext.Fluid.SOURCE_ONLY);
                if (bucket >= 0 && hit != null && hit.getBlockPos().equals(lava) && aim(player, hit.getLocation())) {
                    if (use(client, bucket, hit, true)) lava = null;
                    pickupAt = now + sample(placeDelay);
                } else MoveFix.release(OWNER);
                return;
            }
        } else lava = null;
        BlockPos destination = null;
        Player selected = null;
        if (piercing.on() && client.hitResult instanceof EntityHitResult entity && entity.getEntity() instanceof Player other) {
            selected = other;
            destination = BlockPos.containing(other.getX(), other.getBoundingBox().minY + .05, other.getZ());
        } else if (client.hitResult instanceof BlockHitResult block && block.getType() == HitResult.Type.BLOCK) {
            destination = block.getBlockPos().relative(block.getDirection());
            AABB cell = new AABB(destination).inflate(.05);
            for (Player other : world.players()) if (other != player && other.getBoundingBox().intersects(cell)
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
        BlockHitResult hit = support(client, destination, bucket);
        if (hit == null || !piercing.on() && intersectsTarget(player, selected, hit.getLocation())) {
            MoveFix.release(OWNER);
            return;
        }
        if (!aim(player, hit.getLocation())) return;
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

    private static BlockHitResult visible(Minecraft client, Vec3 point, ClipContext.Fluid fluids) {
        var player = client.player;
        Vec3 eyes = player.getEyePosition(), delta = point.subtract(eyes);
        if (delta.lengthSqr() > Math.pow(player.blockInteractionRange(), 2)) return null;
        var hit = client.level.clip(new ClipContext(eyes, point.add(delta.normalize().scale(.015)),
                ClipContext.Block.OUTLINE, fluids, player));
        return hit.getType() == HitResult.Type.BLOCK ? hit : null;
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
