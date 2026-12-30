package dev.vibe.gambling;

import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.SettingKeys;
import dev.vibe.game.slots.WeaponCase;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.CameraType;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.SwingAnimation;

public final class KnifeSmoke {
    private KnifeSmoke() { }

    public static void verify(ClientGameTestContext context) {
        var models = VibeFabric.MODULES.all.stream().filter(module -> module.legacyName().equals("CustomModelRenderer")).findFirst().orElseThrow();
        var settings = WeaponSettings.INSTANCE;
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
                settings.equip(new WeaponCase.Item(KnifeType.BUTTERFLY, KnifeSkin.VANILLA));
                if (!settings.active()) throw new AssertionError("CustomModelRenderer does not show the knives");
                settings.offerSkins(WeaponCase.everything());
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
            if (only.equals("Gloves")) {
                gloves(context, server, settings);
                return;
            }
            if (!only.isEmpty() && settings.gun.getModes().contains(only)) {
                guns(context, server, settings, only);
                return;
            }
            for (String knife : settings.knife.getModes()) {
                if (knife.equals("Vanilla") || !only.isEmpty() && !only.equals(knife)) continue;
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
                if (settings.replaces(c.player.getMainHandItem())) throw new AssertionError("Sword mode leaked");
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
            context.runOnClient(c -> models.enabled().set("Off"));
            context.waitTicks(6);
            context.takeScreenshot("knife-disabled");
            context.runOnClient(c -> models.enabled().set("On"));
            guns(context, server, settings, "");
            gloves(context, server, settings);
        }
    }

    /** A bow as each gun: draw it, aim, shoot, inspect. The arrow and the item stay the game's own. */
    private static void guns(ClientGameTestContext context, net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext server, WeaponSettings settings, String only) {
        server.runCommand("item replace entity @p weapon.offhand with minecraft:air");
        server.runCommand("item replace entity @p hotbar.0 with minecraft:bow");
        server.runCommand("item replace entity @p inventory.0 with minecraft:arrow 64");
        context.runOnClient(c -> {
            settings.gun.setValue("Rifle");
            settings.offerSkins(WeaponCase.everything());
            c.player.getInventory().setSelectedSlot(0);
        });
        int skin = 3;
        for (String gun : settings.gun.getModes()) {
            if (gun.equals("Vanilla") || !only.isEmpty() && !only.equals(gun)) continue;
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
                settings.skinSetting(GunType.of(gun)).setValue(finish(GunType.of(gun), paint).label());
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

    /** One of the finishes that can be won for this weapon. */
    private static KnifeSkin finish(Weapon weapon, int index) {
        var skins = WeaponCase.of(weapon).skins();
        return skins.get(index % skins.size());
    }

    /** Every glove on the bare hand, with a knife and with a gun, then from outside. */
    private static void gloves(ClientGameTestContext context, net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext server, WeaponSettings settings) {
        server.runCommand("item replace entity @p hotbar.0 with minecraft:diamond_sword");
        server.runCommand("item replace entity @p hotbar.1 with minecraft:air");
        server.runCommand("item replace entity @p hotbar.2 with minecraft:bow");
        int index = 0;
        for (var glove : GloveType.values()) {
            var item = new WeaponCase.Item(glove, index % 2 == 0 ? KnifeSkin.VANILLA : finish(glove, index * 3 + 1));
            String name = "glove-" + glove.name().toLowerCase(java.util.Locale.ROOT);
            index++;
            for (int slot = 0; slot < 3; slot++) {
                int selected = slot;
                context.runOnClient(c -> {
                    settings.equip(item);
                    c.player.getInventory().setSelectedSlot(selected);
                });
                context.waitTicks(24);
                context.takeScreenshot(name + "-" + List.of("knife", "bare", "gun").get(slot));
            }
        }
        context.runOnClient(c -> c.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        context.waitTicks(5);
        context.takeScreenshot("glove-outside");
        context.runOnClient(c -> {
            c.options.setCameraType(CameraType.FIRST_PERSON);
            c.gui.setScreen(settings.openInventory(null));
        });
        context.waitTicks(40);
        context.takeScreenshot("inventory");
        context.runOnClient(c -> {
            // Take the Operator from the loadout and open it large.
            for (double[] at : new double[][]{{.13, .58}, {.82, .915}}) {
                var event = new net.minecraft.client.input.MouseButtonEvent(c.gui.screen().width * at[0], c.gui.screen().height * at[1], new net.minecraft.client.input.MouseButtonInfo(1, 0));
                c.gui.screen().mouseClicked(event, false);
                c.gui.screen().mouseReleased(event);
            }
        });
        context.waitTicks(10);
        context.takeScreenshot("inventory-inspect");
        context.runOnClient(c -> c.gui.setScreen(null));
    }

    /** Every skin on one knife, held up in its inspect, then a few on the other models. */
    private static void skins(ClientGameTestContext context, WeaponSettings settings) {
        context.runOnClient(c -> settings.offerSkins(WeaponCase.everything()));
        for (var skin : WeaponCase.WEAPONS.skins()) show(context, settings, KnifeType.SKELETON, skin);
        for (var knife : KnifeType.values()) for (int k = 0; k < 3; k++)
            show(context, settings, knife, finish(knife, knife.ordinal() * 3 + k));
    }

    private static void show(ClientGameTestContext context, WeaponSettings settings, KnifeType knife, KnifeSkin skin) {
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
