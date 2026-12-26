package dev.vibe.fabric.screen;

import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.AnimationSettings;
import dev.vibe.fabric.render.KnifeView;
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
        var inspect = visuals.knifeInspect;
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
                if (!VibeFabric.bindableModules().contains(inspect)) throw new AssertionError("Knife Inspect has no key");
                VibeFabric.setModuleKey(inspect, InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_J));
            });
            session.getConnection().waitForChunksRender();
            context.waitTicks(30);
            context.runOnClient(c -> {
                c.gui.toastManager().clear();
                c.gui.hud.getChat().clearMessages(false);
            });
            if (Boolean.getBoolean("vibe.knifeSkins")) {
                skins(context, settings, inspect);
                return;
            }
            String only = System.getProperty("vibe.knifeOnly", "");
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
                    strip(context, name + "-inspect" + variant, variant == 0 ? 15 : 24, 4);
                    context.waitTicks(30);
                    context.runOnClient(c -> {
                        if (KnifeView.inspecting() || inspect.active()) throw new AssertionError(knife + " inspect did not end");
                    });
                }
            }
            // The same key stops the animation half way.
            context.getInput().pressKey(InputConstants.KEY_J);
            context.waitTicks(12);
            context.getInput().pressKey(InputConstants.KEY_J);
            context.waitTicks(3);
            context.runOnClient(c -> {
                if (KnifeView.inspecting() || inspect.active()) throw new AssertionError("Second press did not stop the inspect");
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
                if (KnifeView.inspecting() || inspect.active()) throw new AssertionError("A slash did not interrupt the inspect");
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
                if (inspect.active()) throw new AssertionError("Inspect stayed on without a knife");
            });
            context.getInput().pressKey(InputConstants.KEY_J);
            context.waitTicks(3);
            context.runOnClient(c -> { if (inspect.active()) throw new AssertionError("Inspect turned on for a pickaxe"); });
            context.takeScreenshot("knife-tool");
            server.runCommand("item replace entity @p weapon.offhand with minecraft:shield");
            context.runOnClient(c -> c.player.getInventory().setSelectedSlot(0));
            context.waitTicks(24);
            context.takeScreenshot("knife-shield");
            context.runOnClient(c -> visuals.animations.enabled().set("Off"));
            context.waitTicks(6);
            context.takeScreenshot("knife-disabled");
        }
    }

    /** Every skin on one knife, held up in its inspect, then a few on the other models. */
    private static void skins(ClientGameTestContext context, AnimationSettings settings, dev.vibe.fabric.module.Modules.Module inspect) {
        context.runOnClient(c -> settings.offerSkins(dev.vibe.game.slots.KnifeCaseTable.skins().stream().map(Enum::name).toList()));
        var knives = settings.knife.getModes();
        for (String skin : settings.knifeSkin.getModes()) show(context, settings, inspect, "Skeleton", skin);
        for (int i = 0; i < knives.size(); i++) for (int k = 0; k < 3; k++)
            show(context, settings, inspect, knives.get(i), settings.knifeSkin.getModes().get(1 + (i * 3 + k) % (settings.knifeSkin.getModes().size() - 1)));
    }

    private static void show(ClientGameTestContext context, AnimationSettings settings, dev.vibe.fabric.module.Modules.Module inspect, String knife, String skin) {
        context.runOnClient(c -> {
            inspect.enabled().set("Off");
            settings.knife.setValue(knife);
            settings.knifeSkin.setValue(skin);
            settings.butterflyInspect.setValue("Flourish");
        });
        context.waitTicks(24);
        context.runOnClient(c -> inspect.enabled().set("On"));
        context.waitTicks(knife.equals("Butterfly") ? 56 : knife.equals("Skeleton") ? 31 : 13);
        context.takeScreenshot("skin-" + (knife + "-" + skin).toLowerCase(java.util.Locale.ROOT).replace(' ', '-'));
    }

    private static void strip(ClientGameTestContext context, String name, int frames, int step) {
        for (int i = 0; i < frames; i++) {
            context.takeScreenshot(name + "-" + (char)('a' + i));
            context.waitTicks(step);
        }
    }
}
