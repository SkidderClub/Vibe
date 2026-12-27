package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;

/** The reworked ClickGUI themes: panel order, Breeze's themes page and the written settings of Augustus. */
public final class ClickThemesSmoke {
    private ClickThemesSmoke() { }

    public static void verify(ClientGameTestContext context) {
        var modules = VibeFabric.MODULES;
        context.runOnClient(c -> c.getWindow().setWindowed(1760, 960));
        context.waitFor(c -> c.getWindow().getWidth() >= 1600, 100);
        try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
            context.waitFor(c -> c.player != null && c.gui.screen() == null, 300);
            session.getServer().runCommand("time set day");
            context.runOnClient(c -> {
                modules.sprint.enabled().set("On");
                modules.keepSprint.enabled().set("On");
                modules.noBob.enabled().set("On");
            });
            var velocity = modules.all.stream().filter(module -> module.name().equals("Velocity")).findFirst().orElseThrow();
            String aura = modules.combat.killAura.module.name();
            for (String theme : modules.theme.choices()) {
                String file = "themes-" + theme.toLowerCase(java.util.Locale.ROOT).replace(' ', '-');
                open(context, theme);
                context.takeScreenshot(file);
                if (theme.equals("Codex") || theme.startsWith("Windows") || theme.equals("Wii") || theme.equals("N an o") || theme.equals("Phantom")
                        || theme.equals("Lavalamp") || theme.equals("Futuristic")) continue;
                context.runOnClient(c -> click(c, theme.equals("Augustus Latest") ? "Velocity" : visibleModule(c, aura), theme.equals("Augustus Latest") ? 1 : 3));
                context.waitTicks(12);
                context.takeScreenshot(file + "-settings");
            }

            open(context, "Wurst");
            context.runOnClient(c -> {
                // Lay the settings window over the next category. Its rows have to win every click there.
                var title = c.gui.screen().children().stream().filter(AbstractButton.class::isInstance).map(AbstractButton.class::cast)
                        .filter(item -> item.getMessage().getString().equals(aura)).max(java.util.Comparator.comparingInt(AbstractButton::getX)).orElseThrow();
                var gui = c.gui.screen();
                double x = title.getX() + 20, y = title.getY() + 5;
                gui.mouseClicked(mouse(x, y, 1), false);
                gui.mouseDragged(mouse(x + 60, y + 25, 1), 60, 25);
                gui.mouseReleased(mouse(x + 60, y + 25, 1));
                var before = modules.all.stream().filter(module -> module.enabled() != null).map(module -> module.enabled().value()).toList();
                for (int row = 30; row < 150; row += 13) for (int column = 2; column < 20; column += 9) {
                    var at = mouse(title.getX() + 60 + column, title.getY() + 25 + row, 1);
                    gui.mouseClicked(at, false);
                }
                if (!before.equals(modules.all.stream().filter(module -> module.enabled() != null).map(module -> module.enabled().value()).toList()))
                    throw new AssertionError("A click on the settings window reached the panel behind it");
            });
            context.waitTicks(4);
            context.takeScreenshot("themes-wurst-overlap");
            context.runOnClient(c -> click(c, "Combat", 1));
            context.waitTicks(3);

            open(context, "Breeze");
            context.runOnClient(c -> click(c, "Themes", 1));
            context.waitTicks(4);
            context.takeScreenshot("themes-breeze-page");
            for (String palette : new String[]{"Hello Kitty", "Leaf", "Flarial"}) {
                context.runOnClient(c -> {
                    modules.breezePalette.set(palette);
                    c.gui.setScreen(new ClickGui(null));
                });
                context.waitTicks(4);
                context.takeScreenshot("themes-breeze-" + palette.replace(' ', '-').toLowerCase(java.util.Locale.ROOT));
            }
            context.runOnClient(c -> {
                click(c, "Bookmark Default", 1);
                click(c, "Bookmarked", 1);
                click(c, "Default", 1);
                if (!modules.breezePalette.value().equals("Default") || !modules.breezeBookmarks.value().equals("Default"))
                    throw new AssertionError("Breeze's themes page did not pick or bookmark a theme");
            });

            open(context, "Augustus");
            context.runOnClient(c -> {
                boolean lock = modules.combat.killAura.lockView.on();
                click(c, aura, 3);
                click(c, "Reset", 1);
                if (modules.combat.killAura.lockView.on() && !lock) throw new AssertionError("Reset turned a setting on");
            });

            open(context, "Augustus Latest");
            context.runOnClient(c -> { click(c, "Velocity", 1); click(c, "Modes", 1); });
            context.waitTicks(4);
            context.takeScreenshot("themes-augustus-latest-group");
            context.runOnClient(c -> { click(c, "Modes", 1); click(c, "More", 1); });
            context.waitTicks(4);
            context.takeScreenshot("themes-augustus-latest-more");
            context.runOnClient(c -> {
                click(c, "Hide in Array List", 1);
                if (modules.arrayVisible(velocity)) throw new AssertionError("The menu did not hide the module");
                modules.toggleArrayVisibility(velocity);
                click(c, "Minimize", 1);
            });
            context.waitTicks(3);
            context.takeScreenshot("themes-augustus-latest-minimized");
            context.runOnClient(c -> { click(c, "Minimize", 1); modules.theme.set("Adjust"); c.gui.setScreen(new ClickGui(null)); });
            context.waitTicks(3);
            var at = new double[2];
            context.runOnClient(c -> {
                var row = button(c, "Sprint");
                double scale = c.getWindow().getGuiScale();
                at[0] = (row.getX() + 20) * scale;
                at[1] = (row.getY() + 5) * scale;
            });
            context.getInput().setCursorPos(at[0], at[1]);
            context.waitTicks(3);
            context.takeScreenshot("themes-adjust-eye");
            context.runOnClient(c -> {
                var row = button(c, "Sprint");
                var eye = c.gui.screen().children().stream().filter(AbstractButton.class::isInstance).map(AbstractButton.class::cast)
                        .filter(item -> item.getMessage().getString().equals("Show in Array List") && item.getY() == row.getY()
                                && item.getX() > row.getX() && item.getX() < row.getX() + row.getWidth()).findFirst().orElseThrow();
                var at2 = mouse(eye.getX() + eye.getWidth() / 2.0, eye.getY() + eye.getHeight() / 2.0, 1);
                c.gui.screen().mouseClicked(at2, false);
                c.gui.screen().mouseReleased(at2);
                if (modules.arrayVisible(modules.sprint)) throw new AssertionError("The eye did not hide the module");
            });
            context.waitTicks(3);
            context.takeScreenshot("themes-adjust-eye-off");
            context.runOnClient(c -> modules.toggleArrayVisibility(modules.sprint));
        }
    }

    private static void open(ClientGameTestContext context, String theme) {
        context.runOnClient(c -> {
            VibeFabric.MODULES.theme.set(theme);
            c.gui.setScreen(new ClickGui(null));
        });
        context.waitTicks(8);
    }

    /** The module, or the first one on screen that has a few settings when its list is too long. */
    private static String visibleModule(Minecraft c, String wanted) {
        var names = c.gui.screen().children().stream().filter(AbstractButton.class::isInstance).map(AbstractButton.class::cast)
                .map(item -> item.getMessage().getString().toLowerCase(java.util.Locale.ROOT)).toList();
        if (names.contains(wanted.toLowerCase(java.util.Locale.ROOT))) return wanted;
        return VibeFabric.MODULES.all.stream().filter(module -> module.options().size() > 3 && names.contains(module.name().toLowerCase(java.util.Locale.ROOT)))
                .findFirst().orElseThrow().name();
    }

    private static AbstractButton button(Minecraft c, String name) {
        return c.gui.screen().children().stream().filter(AbstractButton.class::isInstance).map(AbstractButton.class::cast)
                .filter(item -> item.getMessage().getString().equalsIgnoreCase(name)).findFirst()
                .orElseThrow(() -> new AssertionError("Missing ClickGUI control " + name));
    }

    private static void click(Minecraft c, String name, int button) {
        var item = button(c, name);
        var at = mouse(item.getX() + Math.min(8, item.getWidth() / 2.0), item.getY() + item.getHeight() / 2.0, button);
        if (!c.gui.screen().mouseClicked(at, false)) throw new AssertionError("Click ignored by " + name);
        if (c.gui.screen() != null) c.gui.screen().mouseReleased(at);
    }

    private static MouseButtonEvent mouse(double x, double y, int button) { return new MouseButtonEvent(x, y, new MouseButtonInfo(button, 0)); }
}
