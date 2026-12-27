package dev.vibe.fabric.screen;

import static dev.vibe.fabric.screen.NanoThemeSmoke.button;
import static dev.vibe.fabric.screen.NanoThemeSmoke.click;

import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.ui.menu.FabricMenuThemes;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.DirectJoinServerScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;

/** Light mode, typeface, gallery, account card, server groups, Direct Connect and the ClickGUI key. */
public final class MenuFeaturesSmoke {
    private MenuFeaturesSmoke() { }

    public static void verify(ClientGameTestContext context) {
        var m = VibeFabric.MODULES;
        context.runOnClient(c -> {
            check(m.menuTypeface.value().equals("Roboto"), "New users should start with Roboto, not " + m.menuTypeface.value());
            var session = VibeFabric.DIRECTORY.resolve("session.json");
            try {
                VibeFabric.saveSettings();
                var saved = com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(session)).getAsJsonObject();
                saved.getAsJsonObject("menu").remove("Typeface");
                java.nio.file.Files.writeString(session, saved.toString());
                var config = VibeFabric.class.getDeclaredField("CONFIG");
                config.setAccessible(true);
                ((dev.vibe.fabric.ClientSettings)config.get(null)).load(m);
                check(m.menuTypeface.value().equals("Segoe UI"), "Settings from an older version lost their font");
            } catch (java.io.IOException | ReflectiveOperationException error) { throw new AssertionError(error); }
            m.menuTypeface.set("Roboto");
            c.gui.setScreen(new VibeHome());
        });
        shot(context, "home-small");
        context.runOnClient(c -> c.getWindow().setWindowed(1440, 810));
        context.waitFor(c -> c.getWindow().getWidth() >= 1440, 100);
        context.runOnClient(c -> c.gui.setScreen(new VibeHome()));
        shot(context, "home-dark");
        context.runOnClient(c -> click(c, "Light mode", 1));
        context.waitTicks(12);
        for (int i = 0; i < 4; i++) {
            double part = i * .2;
            context.runOnClient(c -> rewind(MenuMode.class, "changed", part * .38));
            context.takeScreenshot("home-fade-" + i);
        }
        shot(context, "home-light");

        context.runOnClient(c -> click(c, "Alt Manager", 1));
        for (int i = 0; i < 4; i++) { context.waitTick(); context.takeScreenshot("accounts-open-" + i); }
        shot(context, "accounts-light");
        context.runOnClient(c -> {
            var home = VibeHome.area(c.gui.screen().width, c.gui.screen().height);
            for (var child : c.gui.screen().children()) if (child instanceof net.minecraft.client.gui.components.AbstractWidget w && w.getWidth() > 0)
                check(w.getX() >= home.x() && w.getRight() <= home.x() + home.width() && w.getY() >= home.y() && w.getBottom() <= home.y() + home.height(),
                        "The account manager leaves the main panel: " + w.getMessage().getString());
            m.menuAppearance.set("Dark");
        });
        shot(context, "accounts-dark");
        context.runOnClient(c -> {
            click(c, "Back", 1);
            check(c.gui.screen() instanceof VibeHome, "Back should return to the main menu");
        });
        context.waitTicks(2);
        context.takeScreenshot("accounts-closing");
        context.waitTicks(10);

        context.runOnClient(c -> {
            long start = System.nanoTime();
            click(c, "Font", 1);
            VibeFabric.LOGGER.info("Probe opening the font page took {} ms", (System.nanoTime() - start) / 1e6);
        });
        shot(context, "font");
        for (String name : new String[]{"Inter", "Nunito", "Segoe UI"}) {
            context.runOnClient(c -> {
                click(c, name, 1);
                check(m.menuTypeface.value().equals(name), "Typeface " + name + " was not applied");
            });
            shot(context, "font-" + name.charAt(0));
        }
        context.runOnClient(c -> {
            click(c, "Roboto", 1);
            click(c, "Back", 1);
            click(c, "Gallery", 1);
            check(c.gui.screen().children().stream().noneMatch(w -> w instanceof net.minecraft.client.gui.components.AbstractButton b
                    && b.getMessage().getString().equals("Apply")), "The gallery still has an Apply button");
        });
        shot(context, "gallery");
        String before = context.computeOnClient(c -> MenuBackdrops.selected().shader);
        context.waitTicks(30);
        context.runOnClient(c -> { for (int i = 0; i < 3; i++) click(c, "›", 1); });
        for (int i = 0; i < 4; i++) {
            double part = i * .22;
            context.runOnClient(c -> rewind(MenuBackdrops.class, "revealed", part * .85));
            context.takeScreenshot("gallery-change-" + i);
        }
        context.waitTicks(30);
        shot(context, "gallery-next");
        context.runOnClient(c -> {
            click(c, "Back", 1);
            check(FabricMenuThemes.active() != null && !FabricMenuThemes.active().shader.equals(before), "Going back did not keep the background");
        });
        shot(context, "home-new-background");
        context.runOnClient(c -> c.gui.setScreen(new MenuThemeScreen(c.gui.screen())));
        shot(context, "themes-dark");
        context.runOnClient(c -> m.menuAppearance.set("Light"));
        shot(context, "themes-light");

        context.runOnClient(c -> {
            var list = new ServerList(c);
            list.load();
            list.add(new ServerData("BlocksMC old", "premium.blocksmc.com", ServerData.Type.OTHER), false);
            list.add(new ServerData("Survival", "127.0.0.1:1", ServerData.Type.OTHER), false);
            list.save();
        });
        context.waitTicks(5);
        context.runOnClient(c -> c.gui.setScreen(new VibeMultiplayer(new VibeHome())));
        shot(context, "servers-light");
        context.runOnClient(c -> {
            var servers = ((VibeMultiplayer)c.gui.screen()).getServers();
            boolean gomme = false, blocks = false;
            for (int i = 0; i < servers.size(); i++) {
                check(!servers.get(i).ip.equals("premium.blocksmc.com"), "The premium address is still saved");
                gomme |= servers.get(i).ip.equals("gommehd.net");
                blocks |= servers.get(i).ip.equals("blocksmc.com");
            }
            check(gomme && blocks, "GommeHD or BlocksMC is missing");
            click(c, "Minigames", 1);
        });
        shot(context, "servers-minigames");

        context.runOnClient(c -> {
            c.gui.setScreen(direct());
            address(c).setValue("play.example.org:25570");
            // A crash or a replaced options.txt loses Minecraft's own copy.
            c.options.lastMpIp = "";
            c.gui.setScreen(new VibeHome());
            c.options.lastMpIp = "";
            c.gui.setScreen(direct());
            check(address(c).getValue().equals("play.example.org:25570"), "Direct Connect forgot the address: " + address(c).getValue());
            address(c).setValue("");
            c.gui.setScreen(new VibeHome());
            c.gui.setScreen(direct());
            check(address(c).getValue().equals("play.example.org:25570"), "An emptied field replaced the address");
            for (String theme : new String[]{"Minimalistic", "Skeet"}) check(MenuMode.supports(Glass.Theme.from(theme)), theme);
            m.menuAppearance.set("Dark");
        });

        try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
            context.waitFor(c -> c.player != null && c.gui.screen() == null, 300);
            var key = context.computeOnClient(c -> java.util.Arrays.stream(c.options.keyMappings)
                    .filter(k -> k.getName().equals("key.vibe.clickgui")).findFirst().orElseThrow());
            for (int code : new int[]{InputConstants.KEY_RSHIFT, InputConstants.KEY_G}) {
                context.runOnClient(c -> {
                    key.setKey(InputConstants.Type.KEYBOARD.getOrCreate(code));
                    KeyMapping.resetMapping();
                });
                context.getInput().pressKey(code);
                context.waitTicks(3);
                context.runOnClient(c -> {
                    check(c.gui.screen() instanceof ClickGui, "The key no longer opens the ClickGUI");
                    c.gui.setScreen(new ChatScreen("", false));
                });
                context.waitTicks(3);
                context.getInput().pressKey(code);
                context.waitTicks(3);
                context.runOnClient(c -> check(c.gui.screen() instanceof ChatScreen, "The ClickGUI key acted in the chat"));
                context.getInput().holdKey(code);
                context.waitTicks(2);
                context.runOnClient(c -> {
                    c.gui.setScreen(null);
                    // What an operating system key repeat does after the chat closed.
                    KeyMapping.click(InputConstants.Type.KEYBOARD.getOrCreate(code));
                });
                context.waitTicks(3);
                context.runOnClient(c -> check(c.gui.screen() == null, "A key held in the chat opened the ClickGUI afterwards"));
                context.getInput().releaseKey(code);
                context.waitTicks(3);
                context.getInput().pressKey(code);
                context.waitTicks(3);
                context.runOnClient(c -> {
                    check(c.gui.screen() instanceof ClickGui, "The key stayed blocked after the chat");
                    c.gui.setScreen(null);
                });
                context.waitTicks(2);
            }
            nameTags(context);
        }
        VibeFabric.LOGGER.info("Probe menu features passed");
    }

    /** A name that moves by fractions of a pixel keeps the same letters. */
    private static void nameTags(ClientGameTestContext context) {
        var size = new EspLabels.Size();
        float first = size.pick(2.12f, 2_000_000_000L);
        for (int i = 0; i < 40; i++)
            check(size.pick(2.12f + .06f * (float)Math.sin(i), 2_000_000_001L + i) == first, "The name changes its size with every frame");
        check(size.pick(2.6f, 2_000_000_100L) > first, "The name no longer grows when a player comes closer");

        var id = java.util.UUID.nameUUIDFromBytes("Runner".getBytes());
        context.runOnClient(c -> {
            VibeFabric.MODULES.players.modes.set("2D");
            VibeFabric.MODULES.players.module.enabled().set("On");
            c.player.setXRot(0);
            var runner = new net.minecraft.client.player.RemotePlayer(c.level, new com.mojang.authlib.GameProfile(id, "Runner"));
            runner.setId(-4242);
            c.level.addEntity(runner);
        });
        for (int i = 0; i < 6; i++) {
            double shift = i * .021;
            context.runOnClient(c -> {
                var look = c.player.getLookAngle();
                var side = new net.minecraft.world.phys.Vec3(-look.z, 0, look.x);
                var runner = c.level.getEntity(-4242);
                var at = c.player.position().add(look.scale(6)).add(side.scale(shift));
                runner.snapTo(at.x, at.y, at.z);
                runner.setOldPosAndRot();
            });
            context.waitTick();
            context.takeScreenshot("menu-nametag-" + i);
        }
    }

    /** Puts a running animation back to the given second, since a screenshot takes longer than most of them. */
    private static void rewind(Class<?> owner, String field, double seconds) {
        try {
            var start = owner.getDeclaredField(field);
            start.setAccessible(true);
            start.setLong(null, System.nanoTime() - (long)(seconds * 1e9));
        } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }

    private static DirectJoinServerScreen direct() {
        return new DirectJoinServerScreen(new VibeHome(), accepted -> { }, new ServerData("Direct", "", ServerData.Type.OTHER));
    }

    private static EditBox address(Minecraft c) {
        return c.gui.screen().children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).findFirst().orElseThrow();
    }

    private static void check(boolean passed, String message) { if (!passed) throw new AssertionError(message); }

    private static void shot(ClientGameTestContext context, String name) {
        context.waitTicks(14);
        context.takeScreenshot("menu-" + name);
    }
}
