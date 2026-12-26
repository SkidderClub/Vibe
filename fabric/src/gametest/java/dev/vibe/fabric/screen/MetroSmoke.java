package dev.vibe.fabric.screen;

import static dev.vibe.fabric.screen.NanoThemeSmoke.button;
import static dev.vibe.fabric.screen.NanoThemeSmoke.click;
import static dev.vibe.fabric.screen.NanoThemeSmoke.mouse;

import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.VibeFabric;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/** The Windows 8 or Wii look of the main menu, the ClickGUI and every HUD element. */
public final class MetroSmoke {
    private static String prefix;

    private MetroSmoke() { }

    public static void verify(ClientGameTestContext context, String look) {
        boolean wii = look.equals("Wii");
        prefix = wii ? "wii" : "metro";
        var m = VibeFabric.MODULES;
        context.runOnClient(c -> {
            m.menuStyle.set(look);
            m.theme.set(look);
            c.gui.setScreen(new VibeHome());
        });
        shot(context, prefix + "-menu-small");
        context.runOnClient(c -> c.getWindow().setWindowed(1440, 810));
        context.waitFor(c -> c.getWindow().getWidth() >= 1440, 100);
        context.runOnClient(c -> c.gui.setScreen(new VibeHome()));
        shot(context, prefix + "-menu");
        context.runOnClient(c -> click(c, "Changelog", 1));
        shot(context, prefix + "-menu-changelog");
        for (var screen : new java.util.LinkedHashMap<String, java.util.function.Supplier<Screen>>() {{
            put("themes", () -> new MenuThemeScreen(new VibeHome()));
            put("accounts", () -> new AccountsScreen(new VibeHome()));
            put("servers", () -> new VibeMultiplayer(new VibeHome()));
            put("tools", () -> new ToolScreen.Index(new VibeHome()));
        }}.entrySet()) {
            context.runOnClient(c -> c.gui.setScreen(screen.getValue().get()));
            shot(context, prefix + "-" + screen.getKey());
        }
        context.runOnClient(c -> c.gui.setScreen(new ClickGui(null)));
        shot(context, prefix + "-clickgui");
        try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
            context.waitFor(c -> c.player != null && c.gui.screen() == null, 300);
            session.getServer().runCommand("time set 6000");
            context.runOnClient(c -> c.gui.setScreen(new ClickGui(null)));
            context.waitTicks(30);
            context.runOnClient(c -> {
                boolean before = m.sprint.active();
                find(c, m.sprint.name());
                click(c, m.sprint.name(), 1);
                if (m.sprint.active() == before) throw new AssertionError("A left click did not toggle the module");
                if (!m.sprint.active()) click(c, m.sprint.name(), 1);
                key(c, InputConstants.KEY_ESCAPE);
                click(c, m.combat.killAura.module.name(), 3);
                button(c, "Back");
            });
            shot(context, prefix + "-settings");
            context.runOnClient(c -> slider(c, m));
            context.runOnClient(c -> {
                var gui = (ClickGui)c.gui.screen();
                for (int i = 0; i < 6; i++) gui.mouseScrolled(gui.width - 20, gui.height / 2.0, 0, -1);
            });
            shot(context, prefix + "-settings-scrolled");
            context.runOnClient(c -> {
                key(c, InputConstants.KEY_ESCAPE);
                if (c.gui.screen().children().stream().anyMatch(w -> w instanceof net.minecraft.client.gui.components.AbstractButton b
                        && b.getMessage().getString().equals("Back"))) throw new AssertionError("Escape did not close the settings");
                var gui = c.gui.screen();
                for (int i = 0; i < 8; i++) gui.mouseScrolled(40, gui.height / 2.0, 0, -1);
            });
            shot(context, prefix + "-clickgui-scrolled");
            context.runOnClient(c -> {
                find(c, "sp");
            });
            shot(context, prefix + "-search");
            context.runOnClient(c -> {
                key(c, InputConstants.KEY_ESCAPE);
                find(c, m.clickGui.name());
                click(c, m.clickGui.name(), 3);
            });
            shot(context, prefix + "-settings-client");
            context.runOnClient(c -> {
                String label = "Start Screen Color";
                if (wii) {
                    // This look has no colour of its own, so any module with one will do.
                    var module = m.all.stream().filter(entry -> entry != m.clickGui && entry.enabled() != null
                            && entry.options().stream().anyMatch(o -> o.color() && o.visible())).findFirst().orElseThrow();
                    label = module.options().stream().filter(o -> o.color() && o.visible()).findFirst().orElseThrow().label();
                    key(c, InputConstants.KEY_ESCAPE);
                    key(c, InputConstants.KEY_ESCAPE);
                    find(c, module.name());
                    click(c, module.name(), 3);
                }
                String color = label;
                var gui = (ClickGui)c.gui.screen();
                for (int i = 0; i < 40 && gui.children().stream().noneMatch(w -> w instanceof net.minecraft.client.gui.components.AbstractButton b
                        && b.getMessage().getString().equals(color) && b.getY() + 40 < gui.height); i++)
                    gui.mouseScrolled(gui.width - 20, gui.height / 2.0, 0, -1);
                click(c, color, 1);
            });
            shot(context, prefix + "-picker");
            context.runOnClient(c -> {
                var gui = (ClickGui)c.gui.screen();
                gui.mouseClicked(mouse(4, gui.height - 40, 1), false);
                gui.showThemes();
            });
            shot(context, prefix + "-clickgui-themes");
            context.runOnClient(c -> c.gui.setScreen(null));

            context.runOnClient(c -> {
                VibeFabric.HUD.general.theme.set(look);
                c.gui.setScreen(HudEditor.create(null));
            });
            shot(context, prefix + "-hud-editor");
            for (int page : new int[]{0, 1, 2}) {
                context.runOnClient(c -> {
                    c.options.guiScale().set(2);
                    VibeFabric.HUD.general.theme.set(look);
                    c.gui.setScreen(new Gallery(page));
                });
                shot(context, prefix + "-hud-" + page);
            }
            context.runOnClient(c -> {
                for (var element : VibeFabric.HUD.elements)
                    if (element.style.choices().contains("Lavalamp") && !element.theme().equals(look))
                        throw new AssertionError(element.name + " does not follow the Windows 8 theme");
                c.options.guiScale().set(2);
                VibeFabric.HUD.fromJson((wii ? HudPresets.WII : HudPresets.WINDOWS).profile().getAsJsonObject("hud"));
                VibeFabric.HUD.radar.element.shown.set("On");
                VibeFabric.HUD.radar.options().stream().filter(o -> o.label().equals("Radar View")).findFirst().orElseThrow().set("Map");
                c.gui.setScreen(null);
                m.sprint.enabled().set("Off");
                m.fullbright.enabled().set("Off");
            });
            context.waitTicks(40);
            context.runOnClient(c -> {
                m.sprint.enabled().set("On");
                m.fullbright.enabled().set("On");
                VibeFabric.HUD.notifyToggle(m.sprint.name(), true);
                VibeFabric.HUD.notifyToggle(m.fullbright.name(), false);
                VibeFabric.HUD.notice("smoke", "Profile saved", "Your settings were written to disk");
            });
            context.waitTicks(14);
            context.takeScreenshot(prefix + "-in-game");
            context.runOnClient(c -> c.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(c.player)));
            shot(context, prefix + "-inventory");
            context.runOnClient(c -> c.gui.setScreen(null));
        }
    }

    private static void slider(Minecraft c, dev.vibe.fabric.module.Modules m) {
        var option = m.combat.killAura.module.options().stream().filter(o -> o.numeric() && o.visible() && !o.ranged()).findFirst().orElseThrow();
        var gui = (ClickGui)c.gui.screen();
        for (int i = 0; i < 80; i++) {
            var hit = gui.children().stream().filter(net.minecraft.client.gui.components.AbstractButton.class::isInstance)
                    .map(net.minecraft.client.gui.components.AbstractButton.class::cast)
                    .filter(b -> b.getMessage().getString().equals(option.label()) && b.getY() > 44 && b.getY() + b.getHeight() < gui.height - 8).findFirst();
            if (hit.isEmpty()) {
                gui.mouseScrolled(gui.width - 20, gui.height / 2.0, 0, -1);
                continue;
            }
            var b = hit.get();
            double y = b.getY() + 22;
            gui.mouseClicked(mouse(b.getX() + 2, y, 1), false);
            double low = option.decimal();
            var end = mouse(b.getX() + b.getWidth() - 2, y, 1);
            gui.mouseDragged(end, b.getWidth() - 4, 0);
            gui.mouseReleased(end);
            if (option.decimal() <= low) throw new AssertionError("Dragging did not move " + option.label());
            return;
        }
        throw new AssertionError("Could not reach " + option.label());
    }

    /** Typing anywhere starts the search. */
    private static void find(Minecraft c, String text) {
        text.codePoints().forEach(letter -> c.gui.screen().charTyped(new net.minecraft.client.input.CharacterEvent(letter)));
    }

    private static void key(Minecraft c, int key) { c.gui.screen().keyPressed(new KeyEvent(key, 0, 0, false)); }

    private static void shot(ClientGameTestContext context, String name) {
        context.waitTicks(22);
        context.takeScreenshot(name);
    }

    /** Every element with its preview content, sorted into columns. */
    private static final class Gallery extends Screen {
        private final int page;

        Gallery(int page) {
            super(Component.literal("HUD gallery"));
            this.page = page;
        }

        @Override public void extractBackground(GuiGraphicsExtractor graphics) { }

        @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
            // The gallery shows the HUD as in the game, without the dark lettering of the Wii menus.
            Wii.plain(() -> elements(graphics));
        }

        private void elements(GuiGraphicsExtractor graphics) {
            var hud = VibeFabric.HUD;
            hud.watermark.measure(minecraft, width, true);
            hud.array.measure(font, width, height, true);
            hud.effects.measure(minecraft, height, true);
            hud.measureBasics(minecraft, width, height, true);
            hud.blockCounter.measure(minecraft, true);
            hud.measureIsland(minecraft, width, height, true);
            hud.customTab.measurePreview(minecraft, width, height);
            hud.customHotbar.measurePreview(minecraft);
            hud.customHealth.measurePreview();
            graphics.fill(0, 0, width, height, 0xff8a9aa8);
            int x = 6, y = 8 - page * (height - 60), column = 0;
            var elements = new java.util.ArrayList<>(hud.elements);
            elements.sort(java.util.Comparator.comparingInt(e -> -e.height()));
            for (var element : elements) {
                if (element.name.equals("Ghosts")) continue;
                if (x + element.width() > width - 4) {
                    x = 6;
                    y += column + 14;
                    column = 0;
                }
                element.draw(graphics, x, y, true, 1);
                x += element.width() + 8;
                column = Math.max(column, element.height());
            }
        }
    }
}
