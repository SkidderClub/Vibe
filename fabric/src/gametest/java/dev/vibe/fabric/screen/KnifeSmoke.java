package dev.vibe.fabric.screen;

import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.AnimationSettings;
import dev.vibe.fabric.module.SettingKeys;
import dev.vibe.fabric.render.GunType;
import dev.vibe.fabric.render.GunView;
import dev.vibe.fabric.render.KnifeSkin;
import dev.vibe.fabric.render.KnifeType;
import dev.vibe.fabric.render.KnifeView;
import dev.vibe.game.slots.WeaponCase;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.CameraType;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.SwingAnimation;

public final class KnifeSmoke {
    private KnifeSmoke() { }

    public static void verify(ClientGameTestContext context) {
        var visuals = VibeFabric.MODULES.visuals;
        var settings = visuals.animation;
        try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
            var server = session.getServer();
            server.runCommand("difficulty peaceful");
            server.runCommand("gamemode survival @p");
            server.runCommand("time set noon");
            server.runCommand("item replace entity @p hotbar.0 with minecraft:diamond_sword");
            server.runCommand("item replace entity @p hotbar.1 with minecraft:iron_pickaxe");
            context.runOnClient(c -> {
                c.options.setCameraType(CameraType.FIRST_PERSON);
                c.player.setMainArm(HumanoidArm.RIGHT);
                VibeFabric.HUD.elements.forEach(element -> element.shown.set("Off"));
                c.player.getInventory().setSelectedSlot(0);
                visuals.animations.enabled().set("On");
                settings.itemStyles.get("Swords").setValue(AnimationSettings.COUNTER_STRIKE);
                SettingKeys.set(new SettingKeys.Target(settings.inspect, null), InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_J));
            });
            session.getConnection().waitForChunksRender();
            context.waitTicks(30);
            context.runOnClient(c -> {
                c.gui.toastManager().clear();
                c.gui.hud.getChat().clearMessages(false);
            });
            if (Boolean.getBoolean("vibe.knifeSkins")) {
                skins(context, settings);
                return;
            }
            String only = System.getProperty("vibe.knifeOnly", "");
            if (!only.isEmpty() && settings.gun.getModes().contains(only)) {
                guns(context, server, settings, only);
                return;
            }
            for (String knife : settings.knife.getModes()) {
                if (!only.isEmpty() && !only.equals(knife)) continue;
                String name = "knife-" + knife.toLowerCase(java.util.Locale.ROOT).replace(' ', '-');
                context.runOnClient(c -> settings.knife.setValue(knife.equals("Butterfly") ? "Talon" : "Butterfly"));
                context.waitTicks(2);
                context.runOnClient(c -> settings.knife.setValue(knife));
                strip(context, name + "-draw", 5, 3);
                context.waitTicks(12);
                context.takeScreenshot(name + "-ready");
                for (int variant = 0; variant < (knife.equals("Butterfly") ? 2 : 1); variant++) {
                    context.getInput().pressKey(InputConstants.KEY_J);
                    context.waitTicks(3);
                    context.runOnClient(c -> { if (!KnifeView.inspecting()) throw new AssertionError(knife + " did not inspect"); });
                    strip(context, name + "-inspect" + variant, variant == 0 ? 20 : 24, 4);
                    context.waitTicks(30);
                    context.runOnClient(c -> {
                        if (KnifeView.inspecting()) throw new AssertionError(knife + " inspect did not end");
                    });
                }
            }
            // The same key stops the animation half way.
            context.getInput().pressKey(InputConstants.KEY_J);
            context.waitTicks(12);
            context.getInput().pressKey(InputConstants.KEY_J);
            context.waitTicks(3);
            context.runOnClient(c -> {
                if (KnifeView.inspecting()) throw new AssertionError("Second press did not stop the inspect");
                if (!c.player.getMainHandItem().is(Items.DIAMOND_SWORD) || c.player.isUsingItem() || c.player.isSwinging())
                    throw new AssertionError("Inspect changed the actual item or used it");
                settings.knife.setValue("Butterfly");
            });
            context.waitTicks(24);
            context.getInput().pressKey(InputConstants.KEY_J);
            context.waitTicks(8);
            for (int cut = 0; cut < 2; cut++) {
                context.runOnClient(c -> c.player.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true));
                strip(context, "knife-cut" + cut, 5, 1);
            }
            context.runOnClient(c -> {
                if (KnifeView.inspecting()) throw new AssertionError("A slash did not interrupt the inspect");
            });
            strip(context, "knife-recover", 5, 2);
            context.getInput().holdKey(options -> options.keyUse);
            context.waitTicks(5);
            context.takeScreenshot("knife-stab");
            context.getInput().releaseKey(options -> options.keyUse);
            context.runOnClient(c -> c.player.setMainArm(HumanoidArm.LEFT));
            context.waitTicks(10);
            context.takeScreenshot("knife-left");
            context.getInput().pressKey(InputConstants.KEY_J);
            context.waitTicks(20);
            context.takeScreenshot("knife-left-inspect");
            context.runOnClient(c -> {
                c.player.setMainArm(HumanoidArm.RIGHT);
                c.player.getInventory().setSelectedSlot(1);
            });
            context.waitTicks(10);
            context.runOnClient(c -> {
                if (!settings.styleFor(c.player.getMainHandItem()).equals("Vanilla")) throw new AssertionError("Sword mode leaked");
                if (KnifeView.inspecting()) throw new AssertionError("Inspect stayed on without a knife");
            });
            context.getInput().pressKey(InputConstants.KEY_J);
            context.waitTicks(3);
            context.runOnClient(c -> { if (KnifeView.inspecting()) throw new AssertionError("Inspect turned on for a pickaxe"); });
            context.takeScreenshot("knife-tool");
            server.runCommand("item replace entity @p weapon.offhand with minecraft:shield");
            context.runOnClient(c -> c.player.getInventory().setSelectedSlot(0));
            context.waitTicks(24);
            context.takeScreenshot("knife-shield");
            context.runOnClient(c -> visuals.animations.enabled().set("Off"));
            context.waitTicks(6);
            context.takeScreenshot("knife-disabled");
            context.runOnClient(c -> visuals.animations.enabled().set("On"));
            guns(context, server, settings, "");
        }
    }

    /** A bow as each gun: draw it, aim, shoot, inspect. The arrow and the item stay the game's own. */
    private static void guns(ClientGameTestContext context, net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext server, AnimationSettings settings, String only) {
        server.runCommand("item replace entity @p weapon.offhand with minecraft:air");
        server.runCommand("item replace entity @p hotbar.0 with minecraft:bow");
        server.runCommand("item replace entity @p inventory.0 with minecraft:arrow 64");
        context.runOnClient(c -> {
            settings.itemTypes.setValue(java.util.Set.of("Swords", "Bow"));
            settings.itemStyles.get("Bow").setValue(AnimationSettings.COUNTER_STRIKE);
            settings.offerSkins(WeaponCase.everything());
            c.player.getInventory().setSelectedSlot(0);
        });
        int skin = 3;
        for (String gun : settings.gun.getModes()) {
            if (!only.isEmpty() && !only.equals(gun)) continue;
            String name = "gun-" + gun.toLowerCase(java.util.Locale.ROOT).replace(' ', '-');
            int paint = skin += 2;
            context.runOnClient(c -> {
                settings.skinSetting(GunType.of(gun)).setValue("Vanilla");
                settings.gun.setValue(gun);
            });
            context.waitTicks(2);
            strip(context, name + "-draw", 5, 4);
            context.waitTicks(12);
            context.takeScreenshot(name + "-ready");
            int shots = context.computeOnClient(c -> GunView.shots());
            context.getInput().holdKey(options -> options.keyUse);
            context.waitTicks(25);
            context.takeScreenshot(name + "-aim");
            context.getInput().releaseKey(options -> options.keyUse);
            context.waitFor(c -> GunView.shots() > shots, 20);
            strip(context, name + "-fire", 5, 1);
            context.waitTicks(22);
            context.runOnClient(c -> {
                if (GunView.shots() != shots + 1) throw new AssertionError(gun + " did not fire once");
                if (!c.player.getMainHandItem().is(Items.BOW)) throw new AssertionError("The bow changed");
                settings.skinSetting(GunType.of(gun)).setValue(KnifeSkin.values()[paint].label());
            });
            context.getInput().pressKey(InputConstants.KEY_J);
            context.waitTicks(3);
            context.runOnClient(c -> { if (!GunView.inspecting() || KnifeView.inspecting()) throw new AssertionError(gun + " did not inspect"); });
            strip(context, name + "-inspect", 20, 4);
            context.waitTicks(20);
            context.runOnClient(c -> { if (GunView.inspecting()) throw new AssertionError(gun + " inspect did not end"); });
        }
        context.runOnClient(c -> c.player.setMainArm(HumanoidArm.LEFT));
        context.waitTicks(6);
        context.takeScreenshot("gun-left");
        context.runOnClient(c -> c.player.setMainArm(HumanoidArm.RIGHT));
    }

    /** Every skin on one knife, held up in its inspect, then a few on the other models. */
    private static void skins(ClientGameTestContext context, AnimationSettings settings) {
        context.runOnClient(c -> settings.offerSkins(WeaponCase.everything()));
        for (var skin : KnifeSkin.values()) show(context, settings, KnifeType.SKELETON, skin);
        for (var knife : KnifeType.values()) for (int k = 0; k < 3; k++)
            show(context, settings, knife, KnifeSkin.values()[1 + (knife.ordinal() * 3 + k) % (KnifeSkin.values().length - 1)]);
    }

    private static void show(ClientGameTestContext context, AnimationSettings settings, KnifeType knife, KnifeSkin skin) {
        context.runOnClient(c -> {
            settings.knife.setValue(knife == KnifeType.TALON ? "Butterfly" : "Talon");
            settings.skinSetting(knife).setValue(skin.label());
            settings.butterflyInspect.setValue("Classic");
        });
        context.waitTicks(2);
        context.runOnClient(c -> settings.knife.setValue(knife.label()));
        context.waitTicks(22);
        context.runOnClient(c -> KnifeView.inspect());
        context.waitTicks(knife == KnifeType.SKELETON ? 34 : 22);
        context.takeScreenshot("skin-" + (knife.label() + "-" + skin.label()).toLowerCase(java.util.Locale.ROOT).replace(' ', '-'));
    }

    private static void strip(ClientGameTestContext context, String name, int frames, int step) {
        for (int i = 0; i < frames; i++) {
            context.takeScreenshot(name + "-" + (char)('a' + i));
            context.waitTicks(step);
        }
    }
}
