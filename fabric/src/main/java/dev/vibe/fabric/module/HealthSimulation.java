package dev.vibe.fabric.module;

import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.game.ClientboundLevelEventPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityEvent;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownSplashPotion;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Client-side estimate only. Never writes entity data or treats a swing as proof of damage. */
public final class HealthSimulation {
    private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private final Modules.Option enabled;
    private ClientLevel world;
    private final Map<Player, Estimate> players = new IdentityHashMap<>();
    private int tick;

    HealthSimulation(Modules.Option enabled) { this.enabled = enabled; }

    static final class Estimate {
        float hp, extra, max, observedExtra;
        int damageAt = -100, pendingAt = -100, lastUse = -100, hurt;
        int magicAt = -100;
        float magicDamage;
        int strengthUntil, strength, weaknessUntil, weakness;
        int regenUntil, regenLevel, regenNext, absorptionUntil, resistanceUntil, resistance, fireUntil;
        int remaining, age, landedAt = -100;
        double lastY, drop, landedDrop;
        ItemStack used;
        Strike pending;
        boolean dead;

        Estimate(float max, float extra, double y) {
            hp = this.max = max;
            this.extra = observedExtra = extra;
            lastY = y;
        }

        void hit(float damage) {
            if (!Float.isFinite(damage) || damage <= 0 || dead) return;
            float absorbed = Math.min(extra, damage);
            extra -= absorbed;
            hp = Math.max(0, hp - (damage - absorbed));
        }

        void heal(float amount) {
            if (!dead) hp = Math.min(max, hp + amount);
        }

        void grantHearts(float hearts, int until) {
            if (extra <= hearts) {
                extra = hearts;
                absorptionUntil = until;
            }
        }

        void regenerate(int now, int level, int duration) {
            if (now < regenUntil && level < regenLevel) return;
            if (now >= regenUntil || level != regenLevel) regenNext = now + interval(level);
            regenUntil = now + duration;
            regenLevel = level;
        }

        private static int interval(int level) { return Math.max(1, 50 >> Math.clamp(level - 1, 0, 6)); }

        void advance(int now) {
            if (absorptionUntil > 0 && now >= absorptionUntil) { extra = 0; absorptionUntil = 0; }
            if (now <= regenUntil && now >= regenNext && regenLevel > 0) {
                heal(1);
                regenNext = now + interval(regenLevel);
            }
        }
    }

    private Estimate track(Player p) {
        if (!enabled.on() || p == null || p == Minecraft.getInstance().player || p.isRemoved()) return null;
        if (world != p.level()) {
            players.clear();
            world = Minecraft.getInstance().level;
            if (p.level() != world) return null;
        }
        // Players first seen mid-fight have no observable starting balance. Assume full hearts.
        return players.computeIfAbsent(p, player -> new Estimate(player.getMaxHealth(), player.getAbsorptionAmount(), player.getY()));
    }

    float health(LivingEntity e) {
        var state = e instanceof Player p ? track(p) : null;
        return state == null ? e.getHealth() : state.hp;
    }

    float absorption(Player p) {
        var state = track(p);
        return state == null ? p.getAbsorptionAmount() : state.extra;
    }

    public void tick(Minecraft client) {
        if (!enabled.on() || client.level == null || client.player == null || client.level != world) {
            players.clear();
            world = client.level;
            if (!enabled.on() || world == null || client.player == null) return;
        }
        if (client.isPaused()) return;
        tick++;
        players.keySet().removeIf(p -> p.isRemoved() || world.getEntity(p.getId()) != p);
        for (Player p : world.players()) {
            var s = track(p);
            if (s == null) continue;
            if (p.isDeadOrDying()) { s.dead = true; s.hp = s.extra = 0; continue; }
            if (s.dead || p.tickCount < s.age) {
                players.remove(p);
                s = track(p);
            }
            s.age = p.tickCount;
            s.max = p.getMaxHealth();
            s.hp = Math.min(s.hp, s.max);
            if (p.isInWater() || p.onClimbable() || p.isFallFlying() || p.hasEffect(MobEffects.SLOW_FALLING)) s.drop = 0;
            else s.drop = Math.max(0, s.drop + s.lastY - p.getY());
            if (p.onGround() && s.drop > 0) {
                s.landedDrop = s.drop;
                s.landedAt = tick;
                s.drop = 0;
            }
            s.lastY = p.getY();
            // Compatibility fallback for servers which send only a hurt animation.
            if (p.hurtTime > s.hurt && tick - s.damageAt > 2 && tick - s.pendingAt <= 10 && s.pending != null)
                damage(p, client.player.damageSources().playerAttack(client.player));
            s.hurt = p.hurtTime;
            if (p.isUsingItem()) {
                var stack = p.getUseItem();
                if (s.used == null || !s.used.is(stack.getItem())) s.used = stack.copy();
                s.remaining = p.getUseItemRemainingTicks();
            } else if (s.used != null) {
                if (s.remaining <= 2) consume(s);
                s.used = null;
            }
            var regen = p.getEffect(MobEffects.REGENERATION);
            if (regen != null) s.regenerate(tick, regen.getAmplifier() + 1, regen.getDuration());
            var absorption = p.getEffect(MobEffects.ABSORPTION);
            // Only a new grant can replenish simulated hearts. Stale metadata must not undo damage.
            float observed = p.getAbsorptionAmount();
            if (observed > s.observedExtra) s.extra = Math.max(s.extra, observed);
            else if (observed == 0 && s.observedExtra > 0) s.extra = 0;
            s.observedExtra = observed;
            if (absorption != null && s.absorptionUntil == 0) {
                s.absorptionUntil = tick + absorption.getDuration();
                if (observed == 0) s.extra = 4 * (absorption.getAmplifier() + 1);
            }
            s.advance(tick);
        }
    }

    public void event(Player p, byte event) {
        var s = track(p);
        if (s == null) return;
        if (event == EntityEvent.USE_ITEM_COMPLETE) consume(s);
        if (event == EntityEvent.PROTECTED_FROM_DEATH) {
            s.dead = false;
            s.hp = 1;
            s.extra = 0;
            s.grantHearts(8, tick + 100);
            s.regenerate(tick, 2, 900);
            s.fireUntil = tick + 800;
        }
        if (event == EntityEvent.DEATH) { s.hp = s.extra = 0; s.dead = true; }
    }

    private void consume(Estimate s) {
        if (s.used == null || tick - s.lastUse < 3) return;
        s.lastUse = tick;
        var stack = s.used;
        if (stack.is(Items.GOLDEN_APPLE) || stack.is(Items.ENCHANTED_GOLDEN_APPLE)) {
            boolean enchanted = stack.is(Items.ENCHANTED_GOLDEN_APPLE);
            s.grantHearts(enchanted ? 16 : 4, tick + 2400);
            s.regenerate(tick, 2, enchanted ? 400 : 100);
            if (enchanted) {
                s.fireUntil = s.resistanceUntil = tick + 6000;
                s.resistance = 1;
            }
        } else if (stack.is(Items.POTION)) {
            potion(s, stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY), 1);
        } else if (stack.is(Items.MILK_BUCKET)) {
            s.regenUntil = s.resistanceUntil = s.fireUntil = s.absorptionUntil = 0;
            s.strengthUntil = s.weaknessUntil = 0;
            s.extra = 0;
        }
    }

    private void potion(Estimate s, PotionContents contents, float strength) {
        for (var effect : contents.getAllEffects()) {
            int level = effect.getAmplifier() + 1, duration = Math.round(effect.getDuration() * strength);
            if (effect.is(MobEffects.INSTANT_HEALTH)) s.heal(Math.round((4 << Math.min(8, level - 1)) * strength));
            if (effect.is(MobEffects.INSTANT_DAMAGE)) {
                s.magicAt = tick;
                s.magicDamage = Math.round((6 << Math.min(8, level - 1)) * strength);
            }
            if (effect.is(MobEffects.STRENGTH)) { s.strengthUntil = tick + duration; s.strength = level; }
            if (effect.is(MobEffects.WEAKNESS)) { s.weaknessUntil = tick + duration; s.weakness = level; }
            if (effect.is(MobEffects.REGENERATION)) s.regenerate(tick, level, duration);
            if (effect.is(MobEffects.RESISTANCE)) { s.resistance = level; s.resistanceUntil = tick + duration; }
            if (effect.is(MobEffects.FIRE_RESISTANCE)) s.fireUntil = tick + duration;
            if (effect.is(MobEffects.ABSORPTION)) s.grantHearts(4 * level, tick + duration);
        }
    }

    public void splash(ClientboundLevelEventPacket event) {
        if (!enabled.on() || world == null || event.getType() != LevelEvent.PARTICLES_INSTANT_POTION_SPLASH
                && event.getType() != LevelEvent.PARTICLES_SPELL_POTION_SPLASH) return;
        Vec3 center = Vec3.atCenterOf(event.getPos());
        PotionContents contents = null;
        double nearest = 9;
        for (var bottle : world.getEntitiesOfClass(ThrownSplashPotion.class, new AABB(event.getPos()).inflate(3))) {
            var data = bottle.getItem().get(DataComponents.POTION_CONTENTS);
            if (data == null || data.getColor() != event.getData() || bottle.distanceToSqr(center) >= nearest) continue;
            nearest = bottle.distanceToSqr(center);
            contents = data;
        }
        for (Player p : world.players()) {
            double d = p.position().distanceTo(center);
            if (d >= 4 || p == Minecraft.getInstance().player) continue;
            var s = track(p);
            if (s == null) continue;
            float strength = d < 1 ? 1 : (float)(1 - d / 4);
            if (contents != null) potion(s, contents, strength);
            else if (event.getData() == MobEffects.INSTANT_DAMAGE.value().getColor()) {
                s.magicAt = tick;
                s.magicDamage = Math.round(6 * strength);
            }
            else if (event.getData() == MobEffects.INSTANT_HEALTH.value().getColor()) s.heal(Math.round(4 * strength));
        }
    }

    private record Strike(float damage, int breach) {}

    public void attack(Player self, Player victim) {
        var s = track(victim);
        if (s == null) return;
        s.pending = strike(self, self.getAttackStrengthScale(.5f));
        s.pendingAt = tick;
    }

    private static int enchant(LivingEntity e, ItemStack stack, ResourceKey<Enchantment> key) {
        if (stack == null || stack.isEmpty() || stack.getEnchantments().isEmpty()) return 0;
        var enchantment = e.level().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).get(key);
        return enchantment.isEmpty() ? 0 : stack.getEnchantments().getLevel(enchantment.get());
    }

    private static int effect(LivingEntity e, Holder<MobEffect> type) {
        var current = e.getEffect(type);
        return current == null ? 0 : current.getAmplifier() + 1;
    }

    static float melee(float attack, float charge, int sharpness, boolean critical) {
        float base = attack * (.2f + .8f * charge * charge);
        float bonus = sharpness == 0 ? 0 : (.5f + sharpness * .5f) * charge;
        return base * (critical ? 1.5f : 1) + bonus;
    }

    private Strike strike(Player attacker, float charge) {
        var weapon = attacker.getMainHandItem();
        float attack = (float)attacker.getAttributeValue(Attributes.ATTACK_DAMAGE);
        var state = players.get(attacker);
        if (attacker != Minecraft.getInstance().player) {
            int strength = Math.max(effect(attacker, MobEffects.STRENGTH),
                    state != null && state.strengthUntil > tick ? state.strength : 0);
            int weakness = Math.max(effect(attacker, MobEffects.WEAKNESS),
                    state != null && state.weaknessUntil > tick ? state.weakness : 0);
            attack = (float)weapon.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY)
                    .compute(Attributes.ATTACK_DAMAGE, 1, EquipmentSlot.MAINHAND)
                    + 3 * strength - 4 * weakness;
        }
        double fall = Math.max(attacker.fallDistance, state == null ? 0 : state.drop);
        boolean critical = charge > .9f && fall > 0 && !attacker.onGround() && !attacker.onClimbable()
                && !attacker.isSprinting() && !attacker.isInWater() && !attacker.isPassenger() && !attacker.hasEffect(MobEffects.BLINDNESS);
        float amount = melee(Math.max(0, attack), charge, enchant(attacker, weapon, Enchantments.SHARPNESS), critical);
        if (weapon.is(Items.MACE) && fall > 1.5 && !attacker.isFallFlying()) {
            amount += (float)(4 * Math.min(fall, 3) + 2 * Math.clamp(fall - 3, 0, 5) + Math.max(0, fall - 8)
                    + .5 * fall * enchant(attacker, weapon, Enchantments.DENSITY));
        }
        return new Strike(amount, enchant(attacker, weapon, Enchantments.BREACH));
    }

    static float mitigate(float raw, float armor, float toughness, int breach, int resistance, int protection) {
        float points = Math.clamp(armor - raw / (2 + toughness / 4), Math.min(20, armor * .2f), 20);
        float afterArmor = raw * (1 - points / 25 * Math.max(0, 1 - .15f * breach));
        return afterArmor * Math.max(0, 1 - .2f * resistance) * (1 - Math.clamp(protection, 0, 20) / 25f);
    }

    public void damage(Player victim, DamageSource source) {
        var s = track(victim);
        if (s == null) return;
        float raw;
        int breach = 0;
        if (source.is(DamageTypes.PLAYER_ATTACK) || source.is(DamageTypes.MACE_SMASH) || source.is(DamageTypes.SPEAR)) {
            if (source.getEntity() == Minecraft.getInstance().player && s.pending != null && tick - s.pendingAt <= 10) {
                raw = s.pending.damage;
                breach = s.pending.breach;
                s.pending = null;
            } else if (source.getEntity() instanceof Player attacker) {
                var strike = strike(attacker, 1);
                raw = strike.damage;
                breach = strike.breach;
            } else raw = 1;
        } else if (source.is(DamageTypes.TRIDENT)) raw = 8;
        else if (source.getDirectEntity() instanceof AbstractArrow arrow) {
            int power = enchant(victim, arrow.getWeaponItem(), Enchantments.POWER);
            raw = (float)Math.ceil(arrow.getDeltaMovement().length() * (power > 0 ? 2.5 + .5 * power : 2));
            if (arrow.isCritArrow()) raw += raw * .25f + .5f;
        } else if (source.is(DamageTypes.ENDER_PEARL)) raw = 5;
        else if (source.is(DamageTypeTags.IS_FALL)) {
            double drop = Math.max(victim.fallDistance, Math.max(s.drop, tick - s.landedAt <= 4 ? s.landedDrop : 0));
            double safe = victim.getAttributeValue(Attributes.SAFE_FALL_DISTANCE) + effect(victim, MobEffects.JUMP_BOOST);
            raw = (float)Math.max(1, Math.ceil((drop - safe) * victim.getAttributeValue(Attributes.FALL_DAMAGE_MULTIPLIER)));
        } else if (source.is(DamageTypes.INDIRECT_MAGIC) || source.is(DamageTypes.MAGIC)) {
            // Damage notifications can arrive before the particle event. Read the projectile while it exists.
            if (source.getDirectEntity() instanceof ThrownSplashPotion potion) {
                var contents = potion.getItem().getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
                for (var effect : contents.getAllEffects()) if (effect.is(MobEffects.INSTANT_DAMAGE)) {
                    double distance = victim.distanceTo(potion);
                    s.magicDamage = Math.round((6 << Math.clamp(effect.getAmplifier(), 0, 8))
                            * (distance < 1 ? 1f : Math.max(0, 1 - (float)distance / 4)));
                    s.magicAt = tick;
                }
            }
            raw = tick - s.magicAt <= 2 ? s.magicDamage : source.is(DamageTypes.INDIRECT_MAGIC) ? 6 : 1;
            s.magicAt = -100;
        }
        else if (source.is(DamageTypes.LAVA)) raw = 4;
        else if (source.is(DamageTypes.DROWN) || source.is(DamageTypes.THORNS)) raw = 2;
        else if (source.is(DamageTypes.LIGHTNING_BOLT)) raw = 5;
        else if (source.is(DamageTypes.SONIC_BOOM)) raw = 10;
        else if (source.is(DamageTypes.FIREBALL)) raw = 6;
        else if (source.is(DamageTypeTags.IS_EXPLOSION)) {
            var origin = source.getSourcePosition();
            double exposure = origin == null ? .5 : Math.clamp(1 - victim.position().distanceTo(origin) / 8, 0, 1);
            raw = (float)Math.floor(28 * (exposure * exposure + exposure) + 1);
        } else if (source.getEntity() instanceof LivingEntity mob && mob.getAttributes().hasAttribute(Attributes.ATTACK_DAMAGE))
            raw = (float)mob.getAttributeValue(Attributes.ATTACK_DAMAGE);
        else raw = 1;

        s.damageAt = tick;
        boolean fire = source.is(DamageTypeTags.IS_FIRE);
        if (fire && (tick < s.fireUntil || victim.hasEffect(MobEffects.FIRE_RESISTANCE))) return;
        int protection = 0;
        if (!source.is(DamageTypeTags.BYPASSES_ENCHANTMENTS) && !source.is(DamageTypeTags.BYPASSES_EFFECTS)) {
            for (var slot : ARMOR) {
                var piece = victim.getItemBySlot(slot);
                protection += enchant(victim, piece, Enchantments.PROTECTION);
                if (fire) protection += 2 * enchant(victim, piece, Enchantments.FIRE_PROTECTION);
                if (source.is(DamageTypeTags.IS_PROJECTILE)) protection += 2 * enchant(victim, piece, Enchantments.PROJECTILE_PROTECTION);
                if (source.is(DamageTypeTags.IS_EXPLOSION)) protection += 2 * enchant(victim, piece, Enchantments.BLAST_PROTECTION);
                if (source.is(DamageTypeTags.IS_FALL)) protection += 3 * enchant(victim, piece, Enchantments.FEATHER_FALLING);
            }
        }
        int resistance = source.is(DamageTypeTags.BYPASSES_RESISTANCE) || source.is(DamageTypeTags.BYPASSES_EFFECTS)
                ? 0 : Math.max(effect(victim, MobEffects.RESISTANCE), tick < s.resistanceUntil ? s.resistance : 0);
        float armor = source.is(DamageTypeTags.BYPASSES_ARMOR) ? 0 : victim.getArmorValue();
        s.hit(mitigate(raw, armor, (float)victim.getAttributeValue(Attributes.ARMOR_TOUGHNESS), breach, resistance, protection));
    }
}
