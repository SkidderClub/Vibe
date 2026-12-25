package dev.vibe.fabric.module;

import java.util.function.DoubleSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ServerExplosion;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Estimate vanilla crystal and respawn anchor explosions against the client's current world and player state. */
final class CrystalBlast {
    private static final double DIAMETER = 12, ANCHOR_DIAMETER = 10;

    private CrystalBlast() { }

    static double damage(Player player, Vec3 center) {
        return damage(player, player.position().distanceTo(center), DIAMETER, () -> ServerExplosion.getSeenPercent(center, player));
    }

    /** Crystal damage as if one block were already mined. */
    static double damageWithout(Player player, Vec3 center, BlockPos removed) {
        return damage(player, player.position().distanceTo(center), DIAMETER, () -> seenPast(player, center, removed));
    }

    /** The anchor is removed before it explodes, so it never shields anyone from its own blast. */
    static double anchorDamage(Player player, BlockPos anchor) {
        Vec3 center = Vec3.atCenterOf(anchor);
        return damage(player, player.position().distanceTo(center), ANCHOR_DIAMETER, () -> seenPast(player, center, anchor));
    }

    /** Cheap upper bound for skipping positions before the exposure rays. */
    static double anchorDamageLimit(Player player, BlockPos anchor) {
        return damage(player, player.position().distanceTo(Vec3.atCenterOf(anchor)), ANCHOR_DIAMETER, () -> 1);
    }

    /** ServerExplosion.getSeenPercent, ignoring one block. */
    private static double seenPast(Player player, Vec3 center, BlockPos ignored) {
        var box = player.getBoundingBox();
        double stepX = 1 / (box.getXsize() * 2 + 1), stepY = 1 / (box.getYsize() * 2 + 1), stepZ = 1 / (box.getZsize() * 2 + 1);
        double offsetX = (1 - Math.floor(1 / stepX) * stepX) / 2, offsetZ = (1 - Math.floor(1 / stepZ) * stepZ) / 2;
        int seen = 0, total = 0;
        for (double x = 0; x <= 1; x += stepX) for (double y = 0; y <= 1; y += stepY) for (double z = 0; z <= 1; z += stepZ) {
            Vec3 from = new Vec3(Mth.lerp(x, box.minX, box.maxX) + offsetX, Mth.lerp(y, box.minY, box.maxY),
                    Mth.lerp(z, box.minZ, box.maxZ) + offsetZ);
            var hit = player.level().clip(new ClipContext(from, center, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            if (hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(ignored) && clearBehind(player, from, center, ignored)) seen++;
            total++;
        }
        return total == 0 ? 0 : seen / (double)total;
    }

    private static boolean clearBehind(Player player, Vec3 from, Vec3 center, BlockPos ignored) {
        var exit = new AABB(ignored).clip(center, from).orElse(null);
        // An empty result means the blast starts inside the ignored block.
        if (exit == null || exit.distanceToSqr(center) < 1e-6) return true;
        var hit = player.level().clip(new ClipContext(exit.add(center.subtract(from).normalize().scale(.001)), center,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        return hit.getType() == HitResult.Type.MISS;
    }

    private static double damage(Player player, double distance, double diameter, DoubleSupplier exposure) {
        if (player.getAbilities().invulnerable || distance > diameter) return 0;
        double impact = (1 - distance / diameter) * exposure.getAsDouble();
        float raw = (float)((impact * impact + impact) * 3.5 * diameter + 1);
        raw = switch (player.level().getDifficulty()) {
            case PEACEFUL -> 0;
            case EASY -> Math.min(raw / 2 + 1, raw);
            case HARD -> raw * 1.5f;
            default -> raw;
        };
        var source = player.damageSources().explosion(null, player);
        float damage = CombatRules.getDamageAfterAbsorb(player, raw, source, player.getArmorValue(),
                (float)player.getAttributeValue(Attributes.ARMOR_TOUGHNESS));
        var resistance = player.getEffect(MobEffects.RESISTANCE);
        if (resistance != null) damage *= Math.max(0, 1 - .2f * (resistance.getAmplifier() + 1));
        var registry = player.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        var protection = registry.get(Enchantments.PROTECTION).orElse(null);
        var blastProtection = registry.get(Enchantments.BLAST_PROTECTION).orElse(null);
        int points = 0;
        for (var slot : EquipmentSlot.VALUES) {
            var item = player.getItemBySlot(slot);
            if (item.isEmpty()) continue;
            if (protection != null) points += EnchantmentHelper.getItemEnchantmentLevel(protection, item);
            if (blastProtection != null) points += 2 * EnchantmentHelper.getItemEnchantmentLevel(blastProtection, item);
        }
        return CombatRules.getDamageAfterMagicAbsorb(damage, points);
    }
}
