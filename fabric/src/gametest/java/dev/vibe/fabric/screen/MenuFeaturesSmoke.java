package dev.vibe.fabric.screen;

import static dev.vibe.fabric.screen.NanoThemeSmoke.click;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.ui.menu.FabricMenuThemes;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.EditBox;

/** Light mode, and the transition between menu themes. */
public final class MenuFeaturesSmoke {
    private MenuFeaturesSmoke() { }

    public static void verify(ClientGameTestContext context) {
        var m = VibeFabric.MODULES;
        context.runOnClient(c -> c.gui.setScreen(new VibeHome()));
        shot(context, "home-small");
        context.runOnClient(c -> c.getWindow().setWindowed(1440, 810));
        context.waitFor(c -> c.getWindow().getWidth() >= 1440, 100);
        context.runOnClient(c -> c.gui.setScreen(new VibeHome()));
        shot(context, "home-dark");
        context.runOnClient(c -> {
            var labels = c.gui.screen().children().stream().filter(AbstractButton.class::isInstance)
                    .map(child -> ((AbstractButton)child).getMessage().getString()).toList();
            check(!labels.contains("Gallery") && !labels.contains("Font"), "Gallery or Font is still in the main menu");
            click(c, "Light mode", 1);
        });
        context.waitTicks(12);
        for (int i = 0; i < 3; i++) {
            double part = .2 + i * .25;
            context.runOnClient(c -> rewind(MenuMode.class, "changed", part * .38));
            context.takeScreenshot("menu-fade-" + i);
        }
        shot(context, "home-light");
        context.runOnClient(c -> {
            check(m.menuAppearance.value().equals("Light"), "The button did not switch to light mode");
            click(c, "Alt Manager", 1);
        });
        shot(context, "accounts-light");
        context.runOnClient(c -> {
            c.gui.setScreen(new VibeHome());
            click(c, "Light mode", 1);
            check(m.menuAppearance.value().equals("Dark"), "The button did not switch back to dark mode");
            click(c, "Themes", 1);
        });
        context.waitTicks(20);

        // Every kind of change: shader to shader, shader to plain, plain to plain and plain to shader.
        for (String name : List.of(FabricMenuThemes.automatic("galaxy.frag").name, FabricMenuThemes.automatic("retrowave.frag").name,
                "Skeet", Metro.NAME, Wii.NAME, XpTheme.NAME, FabricMenuThemes.automatic("bluefog.frag").name)) {
            context.runOnClient(c -> search(c).setValue(name));
            context.waitTicks(3);
            context.runOnClient(c -> {
                rewind(MenuBackdrops.class, "revealed", 5);
                click(c, name, 1);
                check(MenuBackdrops.selected().name.equals(name), name + " was not selected");
            });
            context.waitTick();
            check(context.computeOnClient(c -> running()), "Selecting " + name + " has no transition");
            for (int i = 0; i < 3; i++) {
                double part = .25 + i * .22;
                context.runOnClient(c -> rewind(MenuBackdrops.class, "revealed", part * .85));
                context.takeScreenshot("menu-theme-" + name.replace(' ', '-') + "-" + i);
            }
            context.waitTicks(25);
        }
        shot(context, "theme-done");
        context.runOnClient(c -> c.gui.setScreen(new VibeHome()));
        shot(context, "home-new-theme");
        VibeFabric.LOGGER.info("Probe menu features passed");
    }

    private static EditBox search(Minecraft c) {
        return c.gui.screen().children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).findFirst().orElseThrow();
    }

    private static boolean running() {
        try {
            var start = MenuBackdrops.class.getDeclaredField("revealed");
            start.setAccessible(true);
            return System.nanoTime() - start.getLong(null) < 3_000_000_000L;
        } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }

    /** Puts a running animation back to the given second, since a screenshot takes longer than most of them. */
    private static void rewind(Class<?> owner, String field, double seconds) {
        try {
            var start = owner.getDeclaredField(field);
            start.setAccessible(true);
            start.setLong(null, System.nanoTime() - (long)(seconds * 1e9));
        } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }

    private static void check(boolean passed, String message) { if (!passed) throw new AssertionError(message); }

    private static void shot(ClientGameTestContext context, String name) {
        context.waitTicks(14);
        context.takeScreenshot("menu-" + name);
    }
}
