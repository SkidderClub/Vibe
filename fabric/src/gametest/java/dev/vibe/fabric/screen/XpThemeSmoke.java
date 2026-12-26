package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;

public final class XpThemeSmoke {
    private XpThemeSmoke() { }

    public static void verify(ClientGameTestContext context) {
        var modules = VibeFabric.MODULES;
        mainMenu(context);
        context.runOnClient(c -> {
            modules.theme.set("Skeet");
            c.gui.setScreen(new ClickGui(c.gui.screen()));
            click(c, "Skeet");
            click(c, "Windows XP");
            if (!modules.theme.value().equals("Windows XP")) throw new AssertionError("XP theme not selected");
        });
        context.waitTicks(4);
        context.takeScreenshot("xp-compact");
        context.runOnClient(c -> c.getWindow().setWindowed(1360, 900));
        context.waitFor(c -> c.getWindow().getWidth() >= 1300, 100);
        context.waitTicks(6);
        context.runOnClient(c -> {
            click(c, "SMP");
            click(c, "Bamboo Planter");
            click(c, "Enabled");
            if (!modules.bambooPlanter.module.active()) throw new AssertionError("XP module enable failed");
            click(c, "Toggle Bamboo Planter");
            if (modules.bambooPlanter.module.active()) throw new AssertionError("XP module toggle failed");
            click(c, "Favorite");
            click(c, "Favorites");
            click(c, "Bamboo Planter");
            click(c, "Back");
            click(c, "Minimize");
            click(c, "Vibe - Internet Explorer");
            click(c, "Maximize");
            click(c, "Visual");
            click(c, "Search");
            if (!(c.gui.screen().getFocused() instanceof EditBox)) throw new AssertionError("Search toolbar focus");
            search(c, "Ambience");
            click(c, "Ambience");
            click(c, "Go");
        });
        context.waitTicks(4);
        context.takeScreenshot("xp-search");
        context.runOnClient(c -> {
            click(c, "SMP");
            click(c, "Block ESP");
            click(c, "Outline");
            click(c, "Both");
            if (!modules.visuals.blockEsp.style.value().equals("Both")) throw new AssertionError("Mode change failed");
            click(c, "Restore");
        });
        context.waitTicks(5);
        context.takeScreenshot("xp-browser");
        context.runOnClient(c -> click(c, "Themes"));
        context.waitTicks(3);
        context.takeScreenshot("xp-themes");
        context.runOnClient(c -> {
            click(c, "Close");
            click(c, "Themes");
            click(c, "Skeet");
            c.gui.screen().onClose();
        });
        try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
            var server = session.getServer();
            server.runCommand("difficulty peaceful");
            server.runCommand("gamemode survival @p");
            server.runCommand("time set noon");
            var items = List.of("diamond_sword", "bow", "golden_apple", "diamond_pickaxe", "torch", "emerald", "ender_pearl", "stone", "diamond_axe");
            for (int i = 0; i < items.size(); i++)
                server.runCommand("item replace entity @p hotbar." + i + " with minecraft:" + items.get(i));
            server.runCommand("item replace entity @p weapon.offhand with minecraft:shield");
            server.runCommand("give @p apple 8");
            server.runCommand("give @p iron_ingot 5");
            server.runCommand("give @p crafting_table");
            server.runCommand("give @p oak_log 32");
            context.runOnClient(c -> {
                c.options.guiScale().set(2);
                c.resizeGui();
                var hud = VibeFabric.HUD;
                hud.general.theme.set("Windows XP");
                var shown = List.of("Custom Hotbar", "Custom Health", "Coordinates", "Watermark", "Inventory", "Clock", "Keystrokes", "Array List", "Radar", "Target HUD");
                for (var element : hud.elements) element.shown.set(shown.contains(element.name) ? "On" : "Off");
                hud.radar.element.moveTo(512, 200, 680, 450);
                hud.keystrokes.element.moveTo(9, 174, 680, 450);
                if (!hud.hotbar.xp()) throw new AssertionError("Global XP style did not reach the hotbar");
            });
            session.getConnection().waitForChunksRender();
            context.waitTicks(20);
            context.runOnClient(c -> {
                c.gui.toastManager().clear();
                c.gui.hud.getChat().clearMessages(false);
            });
            context.waitTicks(3);
            context.takeScreenshot("xp-hud");
            for (int scale : new int[]{1, 3}) {
                context.runOnClient(c -> {
                    c.options.guiScale().set(scale);
                    c.resizeGui();
                });
                context.waitTicks(4);
                context.takeScreenshot("xp-hud-scale" + scale);
            }
            context.runOnClient(c -> {
                c.options.guiScale().set(2);
                c.resizeGui();
            });
            context.waitTicks(4);
            context.runOnClient(c -> {
                var hud = VibeFabric.HUD;
                var coordinates = hud.elements.stream().filter(e -> e.name.equals("Coordinates")).findFirst().orElseThrow();
                if (hud.watermark.element.y(450) + hud.watermark.element.height() > coordinates.y(450))
                    throw new AssertionError("XP title bar overlaps coordinates");
                c.options.guiScale().set(3);
                c.resizeGui();
                hud.hotbar.scale.set("200");
            });
            context.waitTicks(6);
            context.runOnClient(c -> {
                var hud = VibeFabric.HUD;
                if (Math.abs(hud.hotbar.width() - MenuScale.hudWidth()) > 1)
                    throw new AssertionError("XP taskbar does not fit the screen");
                c.options.guiScale().set(2);
                c.resizeGui();
                hud.hotbar.scale.set("100");
                hud.containers.element.shown.set("On");
                c.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(c.player));
            });
            context.waitTicks(6);
            context.takeScreenshot("xp-inventory");
            context.runOnClient(c -> {
                c.gui.screen().onClose();
                for (var element : VibeFabric.HUD.elements)
                    element.shown.set(List.of("Target HUD", "Custom Hotbar", "Watermark").contains(element.name) ? "On" : "Off");
                c.gui.setScreen(HudEditor.create(null));
            });
            context.waitTicks(10);
            context.takeScreenshot("xp-target");
            context.runOnClient(c -> {
                c.gui.screen().onClose();
                for (var element : VibeFabric.HUD.elements) element.shown.set("On");
                c.gui.setScreen(HudEditor.create(null));
            });
            context.waitTicks(10);
            context.takeScreenshot("xp-editor");
            context.runOnClient(c -> c.gui.screen().onClose());
            context.runOnClient(c -> {
                VibeFabric.HUD.fromJson(HudPresets.WINDOWS_XP.profile().getAsJsonObject("hud"));
                for (String line : List.of("Welcome to Vibe", "Press start to open the tools"))
                    c.gui.hud.getChat().addClientSystemMessage(net.minecraft.network.chat.Component.literal(line));
            });
            context.waitTicks(10);
            context.takeScreenshot("xp-preset");
            context.runOnClient(c -> {
                VibeFabric.HUD.notifyToggle("Scaffold", true);
                VibeFabric.HUD.notifyToggle("NoHurtCam", false);
                VibeFabric.HUD.notice("xp", "AutoSeller", "Sold 64 oak logs for 128 coins");
            });
            context.waitTicks(1);
            context.takeScreenshot("xp-notifications-rising");
            context.waitTicks(12);
            context.takeScreenshot("xp-notifications");
        }
    }

    private static void mainMenu(ClientGameTestContext context) {
        var previous = context.computeOnClient(c -> MenuBackdrops.selected());
        context.runOnClient(c -> {
            c.gui.setScreen(new VibeHome());
            click(c, "Themes");
            c.gui.screen().children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast)
                    .findFirst().orElseThrow().setValue("Windows");
            click(c, "Windows XP");
        });
        context.waitTicks(4);
        context.takeScreenshot("xp-menu-themes");
        context.runOnClient(c -> {
            c.gui.screen().onClose();
            if (MenuBackdrops.theme() != Glass.Theme.LUNA) throw new AssertionError("XP main menu not selected");
        });
        context.waitTicks(4);
        context.takeScreenshot("xp-menu-small");
        int width = context.computeOnClient(c -> c.getWindow().getWidth()), height = context.computeOnClient(c -> c.getWindow().getHeight());
        context.runOnClient(c -> c.getWindow().setWindowed(1600, 900));
        context.waitFor(c -> c.getWindow().getWidth() >= 1500, 100);
        context.waitTicks(6);
        context.takeScreenshot("xp-menu");
        context.runOnClient(c -> click(c, "Changelog"));
        context.waitTicks(10);
        context.takeScreenshot("xp-menu-changelog");
        context.runOnClient(c -> {
            click(c, "Close");
            click(c, "Start");
            if (c.gui.screen().children().stream().anyMatch(w -> w instanceof AbstractButton b && b.isActive() && b.getMessage().getString().equals("Quit")))
                throw new AssertionError("The start menu stayed open");
        });
        context.waitTicks(10);
        context.takeScreenshot("xp-menu-desktop");
        for (String name : List.of("Singleplayer", "Multiplayer", "Alt Manager", "Mods", "Language")) {
            context.runOnClient(c -> {
                c.options.skipMultiplayerWarning = true;
                c.gui.setScreen(new VibeHome());
                click(c, name);
                if (c.gui.screen() instanceof VibeHome) throw new AssertionError(name + " did not open");
            });
            context.waitTicks(8);
            context.takeScreenshot("xp-menu-" + name.toLowerCase(java.util.Locale.ROOT).replace(' ', '-'));
        }
        context.runOnClient(c -> {
            try { dev.vibe.ui.menu.FabricMenuThemes.activate(previous); }
            catch (java.io.IOException error) { throw new java.io.UncheckedIOException(error); }
            c.gui.setScreen(new VibeHome());
            c.getWindow().setWindowed(width, height);
        });
        context.waitFor(c -> c.getWindow().getWidth() == width, 100);
        context.waitTicks(4);
    }

    private static void search(Minecraft c, String text) {
        c.gui.screen().children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast)
                .filter(box -> box.getMessage().getString().equals("Find a module")).findFirst().orElseThrow().setValue(text);
    }

    private static void click(Minecraft c, String label) {
        var screen = c.gui.screen();
        var button = screen.children().stream().filter(AbstractButton.class::isInstance).map(AbstractButton.class::cast)
                .filter(b -> b.getMessage().getString().equals(label)).findFirst()
                .orElseThrow(() -> new AssertionError("Missing button " + label));
        var event = new MouseButtonEvent(button.getX() + button.getWidth() / 2., button.getY() + button.getHeight() / 2., new MouseButtonInfo(1, 0));
        if (!screen.mouseClicked(event, false)) throw new AssertionError("Unresponsive button " + label);
        screen.mouseReleased(event);
    }
}
