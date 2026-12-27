package dev.vibe.fabric.screen;

import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.SettingKeys;
import java.util.ArrayList;
import java.util.Locale;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;

/** A middle click on a setting binds it in every ClickGUI theme, and the key then changes it in the game. */
public final class SettingKeySmoke {
    private SettingKeySmoke() { }

    public static void verify(ClientGameTestContext context) {
        var modules = VibeFabric.MODULES;
        context.runOnClient(c -> c.getWindow().setWindowed(1760, 960));
        context.waitFor(c -> c.getWindow().getWidth() >= 1600, 100);
        try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
            context.waitFor(c -> c.player != null && c.gui.screen() == null, 300);
            var missing = new ArrayList<String>();
            String only = System.getProperty("vibe.settingKeyTheme", "");
            for (String theme : modules.theme.choices()) {
                if (!only.isEmpty() && !only.equals(theme)) continue;
                String file = "keys-" + theme.toLowerCase(Locale.ROOT).replace(' ', '-');
                context.runOnClient(c -> {
                    modules.theme.set(theme);
                    c.gui.setScreen(new ClickGui(null));
                });
                context.waitTicks(8);
                boolean found = context.computeOnClient(SettingKeySmoke::scan);
                for (int button : new int[]{3, 1}) {
                    if (found) break;
                    // The scan left some module waiting for its key, which would take the next click.
                    context.runOnClient(c -> c.gui.setScreen(new ClickGui(null)));
                    context.waitTicks(8);
                    context.runOnClient(c -> openSettings(c, button));
                    context.waitTicks(14);
                    found = context.computeOnClient(SettingKeySmoke::scan);
                }
                context.waitTicks(3);
                context.takeScreenshot(file + (found ? "-capture" : "-missing"));
                if (!found) {
                    missing.add(theme);
                    continue;
                }
                context.runOnClient(c -> {
                    var target = SettingKeys.capturing();
                    var screen = c.gui.screen();
                    screen.keyPressed(new KeyEvent(InputConstants.KEY_K, 0, 0, false));
                    if (SettingKeys.capturing() != null || SettingKeys.key(target.option(), target.choice()).getValue() != InputConstants.KEY_K)
                        throw new AssertionError(theme + " did not bind " + target);
                });
                context.waitTicks(3);
                context.takeScreenshot(file + "-bound");
                // The key works outside the menu, and Escape in the menu takes it away again.
                String[] before = new String[1];
                context.runOnClient(c -> {
                    c.gui.setScreen(null);
                    before[0] = target().option().value();
                });
                context.waitTicks(2);
                context.getInput().pressKey(InputConstants.KEY_K);
                context.waitTicks(3);
                context.runOnClient(c -> {
                    var target = target();
                    if (target.option().value().equals(before[0])) throw new AssertionError(theme + ": the key did not change " + target.option().label());
                    target.option().set(before[0]);
                    SettingKeys.set(target, InputConstants.UNKNOWN);
                });
            }
            if (!missing.isEmpty()) throw new AssertionError("No setting could be bound in " + missing);
        }
    }

    private static SettingKeys.Target target() {
        return SettingKeys.bound(VibeFabric.MODULES).stream().filter(bound -> bound.key().getValue() == InputConstants.KEY_K).findFirst().orElseThrow().target();
    }

    /** Middle clicks its way over the menu until a visible setting asks for a key. */
    private static boolean scan(Minecraft c) {
        var screen = c.gui.screen();
        // A click raises a Wurst window, so start inside the settings that open over the second panel.
        boolean windows = VibeFabric.MODULES.theme.value().equals("Wurst");
        for (int y = windows ? 38 : 6; y < screen.height; y += 5) for (int x = windows ? 126 : 6; x < screen.width; x += 14) {
            var at = new MouseButtonEvent(x, y, new MouseButtonInfo(InputConstants.MOUSE_BUTTON_MIDDLE, 0));
            screen.mouseClicked(at, false);
            screen.mouseReleased(at);
            var target = SettingKeys.capturing();
            if (target != null && !target.option().action() && target.option().visible()) return true;
        }
        return false;
    }

    private static void openSettings(Minecraft c, int button) {
        var buttons = c.gui.screen().children().stream().filter(AbstractButton.class::isInstance).map(AbstractButton.class::cast).toList();
        for (var module : VibeFabric.MODULES.all) {
            if (module.enabled() == null || module.options().stream().noneMatch(option -> SettingKeys.bindable(option, null) && option.visible())) continue;
            for (var row : buttons) {
                if (!row.getMessage().getString().equalsIgnoreCase(module.name())) continue;
                var at = new MouseButtonEvent(row.getX() + Math.min(24, row.getWidth() / 2.0), row.getY() + row.getHeight() / 2.0,
                        new MouseButtonInfo(button == 3 ? InputConstants.MOUSE_BUTTON_RIGHT : InputConstants.MOUSE_BUTTON_LEFT, 0));
                c.gui.screen().mouseClicked(at, false);
                if (c.gui.screen() != null) c.gui.screen().mouseReleased(at);
                return;
            }
        }
    }
}
