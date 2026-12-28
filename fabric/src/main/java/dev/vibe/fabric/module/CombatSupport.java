package dev.vibe.fabric.module;

import dev.vibe.combat.RotationMath;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.mixin.AttackStrengthAccess;
import dev.vibe.fabric.module.Modules.Option;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Shared 26.4 combat helpers for item filtering, aim points, ray checks, and distance math. */
public final class CombatSupport {
    private CombatSupport() { }

    public static boolean attackChargeReady(LocalPlayer player, double threshold) {
        int ticks = ((AttackStrengthAccess)player).vibe$attackTicks();
        return ticks >= threshold * player.getCurrentItemAttackStrengthDelay();
    }

    public static boolean hasCurrentAttackTarget(Minecraft client, Entity target) {
        LocalPlayer player = client.player;
        if (player == null || client.getCameraEntity() != player || !target.isAlive() || !target.isPickable()) return false;
        HitResult current = player.raycastHitResult(1, player);
        if (!(current instanceof EntityHitResult hit) || hit.getEntity() != target) return false;
        double reach = player.getAttributeValue(Attributes.ENTITY_INTERACTION_RANGE);
        return player.getEyePosition().distanceToSqr(hit.getLocation()) <= reach * reach;
    }

    public static boolean matchesItemFilter(ItemStack stack, Option filter) {
        if (stack == null || stack.isEmpty()) return false;
        if (filter.selected("Swords") && stack.is(ItemTags.SWORDS)) return true;
        if (filter.selected("Axes") && stack.is(ItemTags.AXES)) return true;
        if (filter.selected("Pickaxes") && stack.is(ItemTags.PICKAXES)) return true;
        if (filter.selected("Shovels") && stack.is(ItemTags.SHOVELS)) return true;
        if (filter.selected("Hoes") && stack.is(ItemTags.HOES)) return true;
        if (filter.selected("Tools") && (stack.is(ItemTags.PICKAXES) || stack.is(ItemTags.SHOVELS))) return true;
        return filter.selected("Bows") && stack.getItem() instanceof BowItem;
    }

    public static double distanceToBox(LocalPlayer player, Entity target) {
        return distanceToBoxFrom(player.getEyePosition(), target.getBoundingBox());
    }

    public static double distanceToBoxFrom(Vec3 point, AABB box) {
        double cx = Math.max(box.minX, Math.min(point.x, box.maxX));
        double cy = Math.max(box.minY, Math.min(point.y, box.maxY));
        double cz = Math.max(box.minZ, Math.min(point.z, box.maxZ));
        return Math.sqrt((point.x - cx) * (point.x - cx) + (point.y - cy) * (point.y - cy) + (point.z - cz) * (point.z - cz));
    }

    public static float[] rotationsTo(Vec3 eyes, Vec3 target) {
        double dx = target.x - eyes.x;
        double dy = target.y - eyes.y;
        double dz = target.z - eyes.z;
        double horiz = Math.hypot(dx, dz);
        float yaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90f;
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, horiz));
        return new float[]{yaw, RotationMath.clamp(pitch, -90f, 90f)};
    }

    public static Vec3 aimPoint(LocalPlayer player, LivingEntity target, boolean closestYaw, boolean closestPitch) {
        Vec3 eyes = player.getEyePosition();
        AABB box = target.getBoundingBox();
        double x = closestYaw ? clamp(eyes.x, box.minX, box.maxX) : (box.minX + box.maxX) * 0.5;
        double z = closestYaw ? clamp(eyes.z, box.minZ, box.maxZ) : (box.minZ + box.maxZ) * 0.5;
        double y = closestPitch ? clamp(eyes.y, box.minY + 0.1, box.maxY - 0.1) : box.minY + (box.maxY - box.minY) * 0.6;
        return new Vec3(x, y, z);
    }

    public static boolean hasLineOfSight(ClientLevel level, LocalPlayer player, Vec3 target) {
        Vec3 eyes = player.getEyePosition();
        HitResult hit = level.clip(new ClipContext(eyes, target, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        return hit.getType() == HitResult.Type.MISS;
    }

    public static boolean rayHitsEntity(LocalPlayer player, Entity target, float yaw, float pitch, double range) {
        Vec3 eyes = player.getEyePosition();
        Vec3 end = eyes.add(Vec3.directionFromRotation(pitch, yaw).scale(range));
        AABB box = target.getBoundingBox().inflate(0.1);
        return box.contains(eyes) || box.clip(eyes, end).isPresent();
    }

    public static LivingEntity nearestTarget(Minecraft client, double range) {
        if (client.player == null || client.level == null) return null;
        LivingEntity best = null;
        double bestDist = range * range;
        for (Entity e : client.level.entitiesForRendering()) {
            if (e instanceof LivingEntity living && VibeFabric.MODULES.targets.canTarget(living)) {
                double d = client.player.distanceToSqr(living);
                if (d < bestDist) {
                    bestDist = d;
                    best = living;
                }
            }
        }
        return best;
    }

    public static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
