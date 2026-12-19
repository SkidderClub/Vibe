package dev.vibe.fabric.module;

import com.mojang.authlib.GameProfile;
import dev.vibe.fabric.VibeFabric;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.network.protocol.game.ClientboundAnimatePacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ClientboundSetHealthPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateAttributesPacket;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.Vec3;

public final class FlagDetectorSmoke {
    private FlagDetectorSmoke() { }

    public static void verify(ClientGameTestContext context) {
        try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
            context.waitFor(c -> c.player != null && c.level != null && c.gui.screen() == null, 300);
            RemotePlayer[] opponent = new RemotePlayer[1];
            context.runOnClient(c -> {
                var modules = VibeFabric.MODULES.client;
                modules.flagModes.set("Setback,Damage,Velocity,Reach");
                modules.flagDetector.enabled().set("On");
                var remote = new RemotePlayer(c.level, new GameProfile(UUID.randomUUID(), "FlagTest"));
                remote.setId(264099);
                remote.setPos(c.player.getX(), c.player.getY(), c.player.getZ() + 2);
                remote.setOnGround(true);
                ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
                sword.enchant(c.level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SHARPNESS), 5);
                remote.setItemSlot(EquipmentSlot.MAINHAND, sword);
                c.level.addEntity(remote);
                opponent[0] = remote;
            });
            context.waitTicks(10);
            context.runOnClient(c -> {
                var source = c.player.damageSources().playerAttack(opponent[0]);
                var normal = CombatFlagMonitor.limits(c.player, opponent[0], source, 0, 0, false);
                var sprint = CombatFlagMonitor.limits(c.player, opponent[0], source, 0, 0, true);
                if (Math.abs(normal.damage() - 10) > .05 || Math.abs(normal.criticalDamage() - 13.5) > .05
                        || sprint.horizontal() <= normal.horizontal()) throw new AssertionError("Incorrect enchanted melee limits: " + normal);
                var sword = opponent[0].getMainHandItem().copy();
                sword.enchant(c.level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.KNOCKBACK), 2);
                opponent[0].setItemSlot(EquipmentSlot.MAINHAND, sword);
                var armor = c.player.getAttribute(Attributes.ARMOR);
                var toughness = c.player.getAttribute(Attributes.ARMOR_TOUGHNESS);
                var resistance = c.player.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
                double oldArmor = armor.getBaseValue(), oldToughness = toughness.getBaseValue(), oldResistance = resistance.getBaseValue();
                armor.setBaseValue(20);
                toughness.setBaseValue(8);
                resistance.setBaseValue(.4);
                c.player.setDeltaMovement(Vec3.ZERO);
                var protectedHit = CombatFlagMonitor.limits(c.player, opponent[0], source, 0, 0, false);
                if (Math.abs(protectedHit.damage() - 3) > .05 || Math.abs(protectedHit.horizontal() - .72) > .05)
                    throw new AssertionError("Armor or knockback resistance was not applied: " + protectedHit);
                armor.setBaseValue(oldArmor);
                toughness.setBaseValue(oldToughness);
                resistance.setBaseValue(oldResistance);
                var unenchantedKnockback = new ItemStack(Items.DIAMOND_SWORD);
                unenchantedKnockback.enchant(c.level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SHARPNESS), 5);
                opponent[0].setItemSlot(EquipmentSlot.MAINHAND, unenchantedKnockback);
                hit(c, opponent[0], 10, new Vec3(0, .4, -.4));
            });
            context.waitTicks(6);
            context.runOnClient(c -> {
                var modules = VibeFabric.MODULES.client;
                if (modules.flagCount("Damage") != 0 || modules.flagCount("Velocity") != 0)
                    throw new AssertionError("A vanilla-strength hit was incorrectly flagged");
                c.player.setHealth(20);
                c.player.setDeltaMovement(Vec3.ZERO);
                c.getConnection().handleDamageEvent(new ClientboundDamageEventPacket(c.player, c.player.damageSources().playerAttack(opponent[0])));
                c.getConnection().handleAnimate(new ClientboundAnimatePacket(c.player, ClientboundAnimatePacket.CRITICAL_HIT));
                c.getConnection().handleSetHealth(new ClientboundSetHealthPacket(6.5f, 20, 5));
            });
            context.waitTicks(6);
            context.runOnClient(c -> {
                if (VibeFabric.MODULES.client.flagCount("Damage") != 0) throw new AssertionError("Legitimate critical hit was flagged");
                hit(c, opponent[0], 18, new Vec3(0, .8, -1.6));
                reach(c, 4.25);
            });
            context.waitTicks(7);
            context.runOnClient(c -> {
                var modules = VibeFabric.MODULES.client;
                if (modules.flagCount("Damage") != 1 || modules.flagCount("Velocity") != 1 || modules.flagCount("Reach") != 1)
                    throw new AssertionError("Expected one damage, velocity and reach flag: " + modules.flagCount("Damage") + "/"
                            + modules.flagCount("Velocity") + "/" + modules.flagCount("Reach"));
                reach(c, 4.25);
            });
            context.waitTicks(5);
            context.runOnClient(c -> {
                if (VibeFabric.MODULES.client.flagCount("Reach") != 1) throw new AssertionError("Reach counter repeated unchanged value");
                reach(c, 3);
                c.player.setHealth(20);
                c.player.setDeltaMovement(Vec3.ZERO);
                c.gui.setScreen(new net.minecraft.client.gui.screens.ChatScreen("", false));
            });
            context.waitTicks(5);
            context.takeScreenshot("vibe-flag-detector-counters");
            context.runOnClient(c -> {
                VibeFabric.MODULES.client.flagDetector.enabled().set("Off");
                c.gui.screen().onClose();
                opponent[0].discard();
            });
        }
    }

    private static void hit(Minecraft c, RemotePlayer attacker, float damage, Vec3 velocity) {
        c.player.setHealth(20);
        c.player.setDeltaMovement(Vec3.ZERO);
        var source = c.player.damageSources().playerAttack(attacker);
        c.getConnection().handleDamageEvent(new ClientboundDamageEventPacket(c.player, source));
        c.getConnection().handleSetEntityMotion(new ClientboundSetEntityMotionPacket(c.player.getId(), velocity));
        c.getConnection().handleSetHealth(new ClientboundSetHealthPacket(20 - damage, 20, 5));
    }

    private static void reach(Minecraft c, double value) {
        var attribute = new AttributeInstance(Attributes.ENTITY_INTERACTION_RANGE, ignored -> { });
        attribute.setBaseValue(value);
        c.getConnection().handleUpdateAttributes(new ClientboundUpdateAttributesPacket(c.player.getId(), List.of(attribute)));
    }
}
