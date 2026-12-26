package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import java.util.ArrayList;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractButton;

/** The HUD preset picker with its live preview, and the card beside a hovered module. */
public final class HudPresetSmoke {
    private HudPresetSmoke() { }

    public static void verify(ClientGameTestContext context) {
        try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
            context.runOnClient(c -> c.getWindow().setWindowed(1920, 1080));
            context.waitFor(c -> c.player != null && c.getWindow().getWidth() >= 1600 && c.gui.screen() == null, 300);
            var modules = VibeFabric.MODULES;
            for (var module : java.util.List.of(modules.sprint, modules.fullbright, modules.combat.leftClicker.module))
                context.runOnClient(c -> module.enabled().set("On"));
            context.runOnClient(c -> {
                c.getWindow().setWindowed(854, 480);
                c.options.guiScale().set(2);
            });
            context.waitFor(c -> c.getWindow().getWidth() == 854, 100);
            String untouched = context.computeOnClient(c -> {
                c.gui.setScreen(new HudPresetScreen(null));
                return VibeFabric.HUD.toJson().toString();
            });
            context.waitTicks(20);
            context.takeScreenshot("hud-preset-list");
            context.runOnClient(c -> {
                if (!untouched.equals(VibeFabric.HUD.toJson().toString())) throw new AssertionError("The pictures changed the player's HUD");
                c.gui.screen().onClose();
                c.getWindow().setWindowed(1920, 1080);
            });
            context.waitFor(c -> c.getWindow().getWidth() >= 1600, 100);
            for (int scale : new int[]{2, 1}) {
                context.runOnClient(c -> {
                    c.options.guiScale().set(scale);
                    c.gui.setScreen(new HudPresetScreen(null));
                });
                for (var preset : HudPresets.values()) {
                    String before = context.computeOnClient(c -> VibeFabric.HUD.toJson().toString());
                    press(context, preset.title);
                    context.waitTicks(6);
                    context.takeScreenshot("hud-preset-" + preset.title.toLowerCase(java.util.Locale.ROOT).replace(' ', '-') + "-" + scale);
                    if (preset != HudPresets.VIBE) context.runOnClient(c -> separate(preset));
                    if (preset == HudPresets.PVP) press(context, "Apply");
                    else context.runOnClient(c -> {
                        VibeFabric.endHudPreview(false);
                        if (!before.equals(VibeFabric.HUD.toJson().toString()) && scale == 2 && preset.ordinal() == 0)
                            throw new AssertionError("The preview changed the player's HUD");
                        c.gui.setScreen(new HudPresetScreen(null));
                    });
                }
                context.runOnClient(c -> {
                    if (!VibeFabric.HUD.keystrokes.element.enabled() || VibeFabric.HUD.radar.element.enabled())
                        throw new AssertionError("Apply did not keep the picked HUD");
                    c.gui.screen().onClose();
                });
                context.waitTicks(6);
                context.takeScreenshot("hud-preset-in-game-" + scale);
            }
            context.runOnClient(c -> c.options.guiScale().set(2));
            for (String theme : new String[]{"Phantom", "N an o", "Lavalamp", "Skeet", "NEVERLOSE", "SuizideX", "Dropdown"}) {
                boolean offered = context.computeOnClient(c -> {
                    if (!modules.theme.choices().contains(theme)) return false;
                    modules.theme.set(theme);
                    c.gui.setScreen(new ClickGui(null));
                    return true;
                });
                if (!offered) continue;
                context.waitTicks(20);
                double[] at = context.computeOnClient(c -> {
                    double ratio = c.getWindow().getGuiScale();
                    var names = new java.util.HashSet<String>();
                    for (var module : modules.all) names.add(module.name().toLowerCase(java.util.Locale.ROOT).replace(" ", ""));
                    for (String wanted : theme.equals("Phantom") ? new String[]{"hudeditor", ""} : new String[]{"killaura", "leftclicker", ""})
                        for (var child : c.gui.screen().children()) {
                            if (!(child instanceof AbstractButton b) || !b.isVisible()) continue;
                            String name = b.getMessage().getString().toLowerCase(java.util.Locale.ROOT).replaceAll(" |\\[.*", "");
                            if (wanted.isEmpty() ? names.contains(name) : name.equals(wanted))
                                return new double[]{(b.getX() + b.getWidth() * .4) * ratio, (b.getY() + b.getHeight() * .5) * ratio};
                        }
                    return null;
                });
                if (at == null) {
                    VibeFabric.LOGGER.warn("No module row to hover in {}", theme);
                    continue;
                }
                context.getInput().setCursorPos(at[0], at[1]);
                long shown = System.nanoTime() + 900_000_000L;
                context.waitFor(c -> System.nanoTime() > shown, 200);
                context.takeScreenshot("module-hint-" + theme.toLowerCase(java.util.Locale.ROOT).replace(' ', '-'));
                context.getInput().setCursorPos(2, 2);
                context.runOnClient(c -> c.gui.setScreen(null));
            }
        }
    }

    private static void separate(HudPresets preset) {
        int w = HudEditor.hudWidth(), h = HudEditor.hudHeight();
        var seen = new ArrayList<HudLayout.Element>();
        for (var element : VibeFabric.HUD.elements) {
            // Container colours have a place in the editor but not on the HUD.
            if (!element.enabled() || element == VibeFabric.HUD.containers.element) continue;
            for (var other : seen)
                // The hotbar's area includes the space for the item name, where the hearts belong.
                if (!(element == VibeFabric.HUD.health && other == VibeFabric.HUD.hotbar)
                        && element.x(w) < other.x(w) + other.width() && other.x(w) < element.x(w) + element.width()
                        && element.y(h) < other.y(h) + other.height() && other.y(h) < element.y(h) + element.height())
                    throw new AssertionError(preset + " at " + w + "x" + h + ": " + element.name + " covers " + other.name);
            seen.add(element);
        }
    }

    private static void press(ClientGameTestContext context, String label) {
        context.runOnClient(c -> NanoThemeSmoke.click(c, label, 1));
    }
}
