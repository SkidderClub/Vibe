package dev.vibe.fabric.module;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.Holder;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.KineticWeapon;
import net.minecraft.world.item.enchantment.ConditionalEffect;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.effects.EnchantmentValueEffect;
import net.minecraft.world.item.enchantment.effects.AllOf;
import net.minecraft.world.item.enchantment.effects.RemoveBinomial;
import net.minecraft.world.phys.Vec3;

/** Observes server-authoritative health, motion, and attributes without changing them. */
public final class CombatFlagMonitor {
    private static final int SETTLE_TICKS = 3;
    private static final double DAMAGE_TOLERANCE = .5, HORIZONTAL_TOLERANCE = .12, VERTICAL_TOLERANCE = .10;
    private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private final ClientModules owner;
    private final Map<Player, Opponent> opponents = new IdentityHashMap<>();
    private final ArrayList<Hit> pending = new ArrayList<>();
    private LocalPlayer player;
    private net.minecraft.client.multiplayer.ClientLevel world;
    private int tick, lastDamageTick = -100, unrelatedDamageTick = -100;
    private float initialHealth, lowestHealth;
    private boolean includeAbsorption;
    private double reportedReach = 3;

    CombatFlagMonitor(ClientModules owner) { this.owner = owner; }

    private static final class Opponent {
        double lastY, fall, recentFall, speed;
        int airborneAt = -100, sprintAt = -100, landingAt = -100, samples;

        Opponent(Player player) { lastY = player.getY(); }

        void observe(Player p, int tick) {
            samples++;
            if (!p.onGround()) {
                airborneAt = tick;
                fall = Math.max(0, fall + lastY - p.getY());
            } else if (fall > 0) {
                recentFall = fall;
                landingAt = tick;
                fall = 0;
            }
            if (p.isInWater() || p.onClimbable() || p.isFallFlying()) fall = 0;
            lastY = p.getY();
            if (p.isSprinting()) sprintAt = tick;
            speed = Math.max(p.getKnownSpeed().length(), p.position().subtract(p.xo, p.yo, p.zo).length());
        }
    }

    record Limits(double damage, double criticalDamage, double horizontal, double vertical) { }

    private static final class Hit {
        final String attacker;
        final Limits limits;
        final int tick;
        boolean criticalPossible;
        Vec3 motion;

        Hit(String attacker, Limits limits, int tick, boolean criticalPossible) {
            this.attacker = attacker;
            this.limits = limits;
            this.tick = tick;
            this.criticalPossible = criticalPossible;
        }

        double expectedDamage() { return criticalPossible ? limits.criticalDamage : limits.damage; }
    }

    public void tick(Minecraft client) {
        if (client.player != player || client.level != world || client.player == null || !owner.flagDetector.active()) {
            player = client.player;
            world = client.level;
            opponents.clear();
            pending.clear();
            tick = 0;
            lastDamageTick = unrelatedDamageTick = -100;
            reportedReach = 3;
            if (player == null || !owner.flagDetector.active()) return;
        }
        if (client.level == null) return;
        tick++;
        observeReach(client);

        if (!owner.flagMode("Damage") && !owner.flagMode("Velocity")) {
            pending.clear();
            opponents.clear();
            return;
        }
        opponents.keySet().removeIf(p -> p.isRemoved() || p.level() != client.level);
        for (Player p : client.level.players()) if (p != player)
            opponents.computeIfAbsent(p, Opponent::new).observe(p, tick);

        if (pending.isEmpty()) return;
        recordHealth();
        if (tick - lastDamageTick < SETTLE_TICKS && tick - pending.getFirst().tick < 10) return;
        double expected = pending.stream().mapToDouble(Hit::expectedDamage).sum();
        double observed = Math.max(0, initialHealth - lowestHealth);
        if (owner.flagMode("Damage") && exceedsDamage(observed, expected)) {
            String attacker = pending.size() == 1 ? pending.getFirst().attacker : pending.size() + " melee hits";
            owner.reportFlag(client, "Damage", String.format(Locale.ROOT, "%s: %.2f HP received (expected at most %.2f)", attacker, observed, expected));
        }
        if (owner.flagMode("Velocity")) for (Hit hit : pending) {
            if (hit.motion == null || !exceedsVelocity(hit.motion, hit.limits)) continue;
            owner.reportFlag(client, "Velocity", String.format(Locale.ROOT,
                    "%s: horizontal %.3f / %.3f, vertical %.3f / %.3f blocks/tick", hit.attacker,
                    hit.motion.horizontalDistance(), hit.limits.horizontal, Math.abs(hit.motion.y), hit.limits.vertical));
        }
        pending.clear();
    }

    public void observeReach(Minecraft client) {
        if (!owner.flagMode("Reach")) { reportedReach = 3; return; }
        if (player == null || client.player != player) return;
        // Read the synchronized attribute directly, bypassing Vibe's local Reach hook.
        double reach = player.getAttributeValue(Attributes.ENTITY_INTERACTION_RANGE);
        if (Math.abs(reach - reportedReach) <= 1e-5) return;
        reportedReach = reach;
        if (Math.abs(reach - 3) > 1e-5)
            owner.reportFlag(client, "Reach", String.format(Locale.ROOT, "Server reach %.3f (expected 3.000)", reach));
    }

    public void damage(Minecraft client, DamageSource source) {
        if (client.player == null || player != client.player || tick < 5
                || !owner.flagMode("Damage") && !owner.flagMode("Velocity")) return;
        if (!(source.getEntity() instanceof Player attacker) || source.getDirectEntity() != attacker || attacker == player
                || !(source.is(DamageTypes.PLAYER_ATTACK) || source.is(DamageTypes.MACE_SMASH) || source.is(DamageTypes.SPEAR))) {
            // Environmental, projectile and explosion damage must not be assigned to an adjacent melee hit.
            pending.clear();
            unrelatedDamageTick = tick;
            return;
        }
        if (tick - unrelatedDamageTick <= SETTLE_TICKS) return;
        if (pending.isEmpty()) {
            var absorption = player.getEffect(MobEffects.ABSORPTION);
            includeAbsorption = absorption == null || absorption.getDuration() > SETTLE_TICKS + 1;
            initialHealth = lowestHealth = health();
        }
        else recordHealth();
        var state = opponents.get(attacker);
        boolean criticalPossible = state == null || state.samples < 3 || !attacker.onGround() || tick - state.airborneAt <= 3;
        boolean sprintPossible = state == null || state.samples < 3 || attacker.isSprinting() || tick - state.sprintAt <= 3;
        double fall = Math.max(attacker.fallDistance, state == null ? 0 : Math.max(state.fall,
                tick - state.landingAt <= 3 ? state.recentFall : 0));
        double speed = state == null ? attacker.getKnownSpeed().length() : Math.max(state.speed, attacker.getKnownSpeed().length());
        Limits limits = limits(player, attacker, source, fall, speed, sprintPossible);
        pending.add(new Hit(attacker.getGameProfile().name(), limits, tick, criticalPossible));
        lastDamageTick = tick;
    }

    public void critical(Minecraft client, int entityId) {
        if (client.player == player && player != null && entityId == player.getId() && !pending.isEmpty()
                && tick - lastDamageTick <= SETTLE_TICKS) pending.getLast().criticalPossible = true;
    }

    public void motion(Minecraft client, int entityId, Vec3 motion) {
        if (!owner.flagMode("Velocity") || client.player != player || player == null || entityId != player.getId()
                || pending.isEmpty()) return;
        Hit hit = pending.getLast();
        if (hit.motion == null && tick - hit.tick <= 2) hit.motion = motion;
    }

    public void recordHealth() {
        if (player != null && !pending.isEmpty()) lowestHealth = Math.min(lowestHealth, health());
    }

    private float health() { return player.getHealth() + (includeAbsorption ? player.getAbsorptionAmount() : 0); }

    static boolean exceedsDamage(double observed, double expected) { return observed > expected + DAMAGE_TOLERANCE; }

    static boolean exceedsVelocity(Vec3 observed, Limits expected) {
        return observed.horizontalDistance() > expected.horizontal + HORIZONTAL_TOLERANCE
                || Math.abs(observed.y) > expected.vertical + VERTICAL_TOLERANCE;
    }

    static Limits limits(LocalPlayer victim, Player attacker, DamageSource source, double fall, double speed, boolean sprint) {
        ItemStack weapon = source.getWeaponItem();
        if (weapon == null || weapon.isEmpty()) weapon = attacker.getMainHandItem();
        if (source.is(DamageTypes.SPEAR) && attacker.isUsingItem() && attacker.getUseItem().has(DataComponents.KINETIC_WEAPON))
            weapon = attacker.getUseItem();
        // Remote attack attributes are not always sent by the server; reconstruct equipment and visible effects.
        double attack = equipmentAttribute(attacker, Attributes.ATTACK_DAMAGE, weapon);
        float base = (float)Math.max(0, Math.max(attack, attacker.getAttributeValue(Attributes.ATTACK_DAMAGE)));
        float enchanted = enchantValue(weapon, EnchantmentEffectComponents.DAMAGE, base, true, victim, source);
        float bonus = Math.max(0, enchanted - base);

        boolean unknownSmash = source.is(DamageTypes.MACE_SMASH) && fall < 1.5;
        if (weapon.is(Items.MACE) && fall >= 1.5) {
            // A smash's real fall distance is server-side. Only estimate when the fall was observed.
            float perBlock = enchantValue(weapon, EnchantmentEffectComponents.SMASH_DAMAGE_PER_FALLEN_BLOCK, 0, true, victim, source);
            double drop = fall + 1;
            base += (float)(4 * Math.min(drop, 3) + 2 * Math.clamp(drop - 3, 0, 5) + Math.max(0, drop - 8) + drop * perBlock);
        }
        var kinetic = weapon.get(DataComponents.KINETIC_WEAPON);
        if (source.is(DamageTypes.SPEAR) && kinetic != null) {
            double relative = Math.max(speed * 20, KineticWeapon.getMotion(attacker).length()) + KineticWeapon.getMotion(victim).length() + 2;
            base = Math.max(base, (float)(attacker.getAttributeBaseValue(Attributes.ATTACK_DAMAGE) + Math.floor(relative * kinetic.damageMultiplier())));
        }
        if (attacker.isAutoSpinAttack()) base = Math.max(base, 9); // Riptide contact damage is independent of swing charge.

        float armorEffectiveness = enchantValue(weapon, EnchantmentEffectComponents.ARMOR_EFFECTIVENESS, 1, false, victim, source);
        double normal = mitigate(victim, source, base + bonus, armorEffectiveness);
        double critical = mitigate(victim, source, base * 1.5f + bonus, armorEffectiveness);
        if (unknownSmash) normal = critical = Double.POSITIVE_INFINITY;

        float knockback = (float)Math.max(attacker.getAttributeValue(Attributes.ATTACK_KNOCKBACK),
                equipmentAttribute(attacker, Attributes.ATTACK_KNOCKBACK, weapon));
        knockback = enchantValue(weapon, EnchantmentEffectComponents.KNOCKBACK, knockback, true, victim, source);
        double resistance = Math.clamp(victim.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 0, 1);
        Vec3 before = victim.getDeltaMovement();
        double extra = Math.max(0, knockback / 2.0 + (sprint ? .5 : 0));
        double horizontal = horizontalLimit(before.horizontalDistance(), resistance, extra, source.is(DamageTypeTags.NO_KNOCKBACK));
        double vertical = Math.max(.4, Math.abs(before.y));
        // Movement from vehicles, fluid and flying cannot be isolated from one motion packet.
        if (victim.isPassenger() || victim.isInWater() || victim.isInLava() || victim.isFallFlying()
                || victim.getAbilities().flying || attacker.isAutoSpinAttack()) {
            horizontal = vertical = Double.POSITIVE_INFINITY;
        }
        return new Limits(normal, critical, horizontal, vertical);
    }

    static double horizontalLimit(double previous, double resistance, double extra, boolean noDefault) {
        if (resistance >= 1) return previous;
        double base = noDefault ? previous : previous / 2 + .4 * (1 - resistance);
        return Math.max(previous, Math.max(base, extra > 0 ? base / 2 + extra * (1 - resistance) : base));
    }

    private static double equipmentAttribute(Player p, Holder<Attribute> attribute, ItemStack weapon) {
        // Use the same modifier ordering and attribute bounds as Minecraft instead of adding item damage by hand.
        var estimate = new AttributeInstance(attribute, ignored -> { });
        estimate.setBaseValue(p.getAttributeBaseValue(attribute));
        var observed = p.getAttribute(attribute);
        if (observed != null) observed.getModifiers().forEach(estimate::addOrUpdateTransientModifier);
        for (EquipmentSlot slot : EquipmentSlot.VALUES) {
            ItemStack item = slot == EquipmentSlot.MAINHAND ? weapon : p.getItemBySlot(slot);
            item.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY).forEach(slot, (key, modifier) -> {
                if (key.equals(attribute)) estimate.addOrUpdateTransientModifier(modifier);
            });
        }
        for (var effect : p.getActiveEffects()) effect.getEffect().value().createModifiers(effect.getAmplifier(), (key, modifier) -> {
            if (key.equals(attribute)) estimate.addOrUpdateTransientModifier(modifier);
        });
        return estimate.getValue();
    }

    private static double mitigate(LocalPlayer victim, DamageSource source, float raw, float armorEffectiveness) {
        double damage = Math.max(0, raw);
        if (!source.is(DamageTypeTags.BYPASSES_ARMOR)) {
            double armor = victim.getArmorValue(), toughness = victim.getAttributeValue(Attributes.ARMOR_TOUGHNESS);
            double points = Math.clamp(armor - damage / (2 + toughness / 4), Math.min(20, armor * .2), 20);
            damage *= 1 - points / 25 * Math.clamp(armorEffectiveness, 0, 1);
        }
        if (!source.is(DamageTypeTags.BYPASSES_EFFECTS)) {
            var resistance = victim.getEffect(MobEffects.RESISTANCE);
            if (resistance != null && !source.is(DamageTypeTags.BYPASSES_RESISTANCE))
                damage *= Math.max(0, 1 - .2 * (resistance.getAmplifier() + 1));
            if (!source.is(DamageTypeTags.BYPASSES_ENCHANTMENTS)) {
                float protection = 0;
                for (EquipmentSlot slot : ARMOR)
                    protection = enchantValue(victim.getItemBySlot(slot), EnchantmentEffectComponents.DAMAGE_PROTECTION, protection, false, victim, source);
                damage *= 1 - Math.clamp(protection, 0, 20) / 25.0;
            }
        }
        // Blocking and invulnerability can only reduce the upper bound; their exact server timing is unavailable.
        return damage;
    }

    private static float enchantValue(ItemStack item, DataComponentType<java.util.List<ConditionalEffect<EnchantmentValueEffect>>> component,
                                      float value, boolean upper, Player victim, DamageSource source) {
        for (var entry : item.getEnchantments().entrySet()) {
            var enchantment = entry.getKey();
            if (component == EnchantmentEffectComponents.DAMAGE && (
                    enchantment.is(Enchantments.SMITE) && !victim.getType().builtInRegistryHolder().is(EntityTypeTags.SENSITIVE_TO_SMITE)
                    || enchantment.is(Enchantments.BANE_OF_ARTHROPODS) && !victim.getType().builtInRegistryHolder().is(EntityTypeTags.SENSITIVE_TO_BANE_OF_ARTHROPODS)
                    || enchantment.is(Enchantments.IMPALING) && !victim.getType().builtInRegistryHolder().is(EntityTypeTags.SENSITIVE_TO_IMPALING))) continue;
            boolean knownProtection = component == EnchantmentEffectComponents.DAMAGE_PROTECTION;
            if (knownProtection && (enchantment.is(Enchantments.FIRE_PROTECTION) && !source.is(DamageTypeTags.IS_FIRE)
                    || enchantment.is(Enchantments.BLAST_PROTECTION) && !source.is(DamageTypeTags.IS_EXPLOSION)
                    || enchantment.is(Enchantments.PROJECTILE_PROTECTION) && !source.is(DamageTypeTags.IS_PROJECTILE)
                    || enchantment.is(Enchantments.FEATHER_FALLING) && !source.is(DamageTypeTags.IS_FALL))) continue;
            boolean vanillaProtection = knownProtection && (enchantment.is(Enchantments.PROTECTION) || enchantment.is(Enchantments.FIRE_PROTECTION)
                    || enchantment.is(Enchantments.BLAST_PROTECTION) || enchantment.is(Enchantments.PROJECTILE_PROTECTION) || enchantment.is(Enchantments.FEATHER_FALLING));
            for (var effect : enchantment.value().getEffects(component)) {
                float modified = bound(effect.effect(), entry.getIntValue(), value, upper);
                value = effect.requirements().isEmpty() || vanillaProtection ? modified : upper ? Math.max(value, modified) : Math.min(value, modified);
            }
        }
        return value;
    }

    private static float bound(EnchantmentValueEffect effect, int level, float value, boolean upper) {
        if (effect instanceof RemoveBinomial) return upper ? value : 0;
        if (effect instanceof AllOf.ValueEffects all) {
            for (var child : all.effects()) value = bound(child, level, value, upper);
            return value;
        }
        return effect.process(level, RandomSource.create(0), value);
    }
}
