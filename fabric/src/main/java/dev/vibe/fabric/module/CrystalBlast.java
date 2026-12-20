package dev.vibe.fabric.module;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.ServerExplosion;
import net.minecraft.world.phys.Vec3;

/** Estimate a vanilla end crystal explosion against the client's current world and player state. */
final class CrystalBlast {
    private static final double DIAMETER = 12;

    private CrystalBlast() { }

    static double damage(Player player, Vec3 center) {
        if (player.getAbilities().invulnerable) return 0;
        double distance = player.position().distanceTo(center);
        if (distance > DIAMETER) return 0;
        double impact = (1 - distance / DIAMETER) * ServerExplosion.getSeenPercent(center, player);
        float raw = (float)((impact * impact + impact) * 3.5 * DIAMETER + 1);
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
