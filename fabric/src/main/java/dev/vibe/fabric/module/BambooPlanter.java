package dev.vibe.fabric.module;

import dev.vibe.combat.RotationMath;
import dev.vibe.fabric.mixin.LocalPlayerRotationAccess;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.rotation.MoveFix;
import dev.vibe.inventory.ItemSwitching;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Plants separate bamboo shoots on nearby soil using vanilla item placement. */
public final class BambooPlanter {
    private static final String OWNER = "bamboo-planter";
    private record Site(BlockPos soil, BlockHitResult hit) { }
    public final Option rotationSpeed = Option.number("Rotation Speed", 35, 1, 180, 1);
    public final Option delay = Option.number("Delay (ms)", 150, 0, 2000, 25);
    public final Option raycast = Option.toggle("Raycast", true);
    public final Modules.Module module = Modules.toggle("Bamboo Planter", "SMP",
            "Plant bamboo on suitable blocks within normal reach", false, rotationSpeed, delay, raycast);

    private final ItemSwitching switching = new ItemSwitching(ignored -> { }, "Basic");
    private final Map<BlockPos, Long> recentAttempts = new HashMap<>();
    private LocalPlayer owner;
    private ClientLevel world;
    private long nextPlace;
    private Site pending;

    public void prepare(Minecraft client) {
        pending = null;
        LocalPlayer player = client.player;
        if (!module.active() || owner != player || world != client.level) {
            owner = player;
            world = client.level;
            nextPlace = 0;
            recentAttempts.clear();
        }
        long now = System.nanoTime();
        if (!canPlantNow(client) || now < nextPlace || MoveFix.hasOtherRotationOwner(OWNER)
                || bambooHand(player) == null && bambooSlot(player) < 0) {
            MoveFix.release(OWNER);
            return;
        }
        recentAttempts.values().removeIf(until -> until <= now);
        Site site = nearest(player, world, raycast.on());
        if (site == null) {
            MoveFix.release(OWNER);
            return;
        }

        float[] wanted = CombatSupport.rotationsTo(player.getEyePosition(), site.hit().getLocation());
        var current = MoveFix.angles(player);
        float dy = RotationMath.difference(wanted[0], current.yaw()), dp = wanted[1] - current.pitch();
        float speed = rotationSpeed.number();
        boolean accepted = MoveFix.requestFallback(player, OWNER, current.yaw() + Math.clamp(dy, -speed, speed),
                current.pitch() + Math.clamp(dp, -speed, speed));
        if (accepted && Math.abs(dy) <= speed && Math.abs(dp) <= speed) pending = site;
    }

    public void place(Minecraft client) {
        Site site = pending;
        pending = null;
        if (site == null || !MoveFix.ownsRotation(OWNER) || !canPlantNow(client)
                || client.player != owner || client.level != world) return;
        LocalPlayer player = client.player;
        var rotation = MoveFix.angles(player);
        var sent = (LocalPlayerRotationAccess)player;
        float yaw = sent.vibe$lastSentYaw(), pitch = sent.vibe$lastSentPitch();
        if (Math.abs(RotationMath.difference(rotation.yaw(), yaw)) > .1f || Math.abs(rotation.pitch() - pitch) > .1f) return;

        BlockPos soil = site.soil();
        if (!canPlant(world, soil, soil.above())) return;
        BlockHitResult target = site.hit();
        Vec3 from = player.getEyePosition();
        double reach = player.blockInteractionRange();
        if (raycast.on()) {
            Vec3 to = from.add(Vec3.directionFromRotation(pitch, yaw).scale(reach));
            BlockHitResult hit = trace(player, world, from, to);
            if (!hitsSite(hit, soil)) return;
            target = hit;
        } else if (target.getLocation().distanceToSqr(from) > reach * reach) return;

        InteractionHand hand = bambooHand(player);
        if (hand != null) {
            plant(client, player, hand, target);
        } else {
            try (var lease = HotbarSwitches.acquire(client, switching, bambooSlot(player))) {
                if (lease == null) return;
                BlockHitResult hit = target;
                lease.perform(() -> plant(client, player, InteractionHand.MAIN_HAND, hit));
            }
        }
        long now = System.nanoTime();
        nextPlace = now + delay.number() * 1_000_000L;
        // Give the server time to confirm a placement. Skip a refused cell while trying nearby soil.
        recentAttempts.put(soil, now + 1_000_000_000L);
    }

    private boolean canPlantNow(Minecraft client) {
        return module.active() && MovementSupport.controlling(client) && !client.player.isSpectator()
                && client.gameMode != null && client.getCameraEntity() == client.player
                && !client.gameMode.isDestroying() && !client.player.isUsingItem() && !client.player.isHandsBusy()
                && !client.options.keyAttack.isDown() && !client.options.keyUse.isDown();
    }

    private Site nearest(LocalPlayer player, ClientLevel level, boolean requireRaycast) {
        Vec3 eye = player.getEyePosition();
        double reach = player.blockInteractionRange(), best = reach * reach;
        int radius = (int)Math.ceil(reach);
        BlockPos origin = BlockPos.containing(eye);
        Site target = null;
        for (BlockPos soil : BlockPos.betweenClosed(origin.offset(-radius, -radius - 1, -radius),
                origin.offset(radius, 0, radius))) {
            BlockPos crop = soil.above();
            if (level.isOutsideBuildHeight(crop) || !level.hasChunkAt(soil) || recentAttempts.containsKey(soil)
                    || !canPlant(level, soil, crop)) continue;
            var shape = level.getBlockState(soil).getShape(level, soil);
            if (shape.isEmpty()) continue;
            Vec3 point = Vec3.atBottomCenterOf(soil).add(0, shape.max(Direction.Axis.Y), 0);
            double distance = point.distanceToSqr(eye);
            if (distance > best || point.y >= eye.y) continue;
            BlockHitResult hit = requireRaycast
                    ? trace(player, level, eye, point.add(point.subtract(eye).normalize().scale(.01)))
                    : new BlockHitResult(point, Direction.UP, soil.immutable(), false);
            if (!hitsSite(hit, soil)) continue;
            target = new Site(soil.immutable(), hit);
            best = hit.getLocation().distanceToSqr(eye);
        }
        return target;
    }

    private static boolean canPlant(ClientLevel level, BlockPos soil, BlockPos crop) {
        var support = level.getBlockState(soil);
        return !support.is(Blocks.BAMBOO) && !support.is(Blocks.BAMBOO_SAPLING)
                && level.getWorldBorder().isWithinBounds(crop)
                && level.getBlockState(crop).canBeReplaced() && level.getFluidState(crop).isEmpty()
                && Blocks.BAMBOO_SAPLING.defaultBlockState().canSurvive(level, crop);
    }

    private static BlockHitResult trace(LocalPlayer player, ClientLevel level, Vec3 from, Vec3 to) {
        return level.clip(new ClipContext(from, to, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
    }

    private static boolean hitsSite(BlockHitResult hit, BlockPos soil) {
        return hit.getType() == HitResult.Type.BLOCK && (hit.getBlockPos().equals(soil.above())
                || hit.getDirection() == Direction.UP && hit.getBlockPos().equals(soil));
    }

    private static int bambooSlot(LocalPlayer player) {
        for (int i = 0; i < 9; i++) if (player.getInventory().getItem(i).is(Items.BAMBOO)) return i;
        return -1;
    }

    private static InteractionHand bambooHand(LocalPlayer player) {
        if (player.getMainHandItem().is(Items.BAMBOO)) return InteractionHand.MAIN_HAND;
        return player.getOffhandItem().is(Items.BAMBOO) ? InteractionHand.OFF_HAND : null;
    }

    private static InteractionResult plant(Minecraft client, LocalPlayer player, InteractionHand hand, BlockHitResult hit) {
        var result = client.gameMode.useItemOn(player, hand, hit);
        if (result instanceof InteractionResult.Success success && success.swingSource() == InteractionResult.SwingSource.PREDICTED)
            player.swing(hand, SwingAnimation.DEFAULT, false);
        return result;
    }
}
