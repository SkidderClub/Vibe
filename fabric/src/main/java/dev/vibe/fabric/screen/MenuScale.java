package dev.vibe.fabric.screen;

import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/** Vibe's own screens use a scale chosen from the window size. The GUI scale option only affects the game's screens and HUD. */
public final class MenuScale {
    private MenuScale() { }

    /** The scale the window should use while this screen is open. */
    public static int of(Screen screen) {
        return screen != null && screen.getClass().getName().startsWith("dev.vibe.") ? menu() : hud();
    }

    private static int menu() {
        Window window = window();
        int fitting = Math.min(window.getWidth() / 960, window.getHeight() / 540);
        // calculateScale lowers this again where a window has no room for 320x240.
        return window.calculateScale(Math.max(2, fitting), false);
    }

    /** The scale from the player's own GUI scale option, which the HUD always uses. */
    public static int hud() {
        Minecraft client = Minecraft.getInstance();
        return Math.max(1, client.getWindow().calculateScale(client.options.guiScale().get(), client.isEnforceUnicode()));
    }

    public static int hudWidth() { return Math.ceilDiv(window().getWidth(), hud()); }
    public static int hudHeight() { return Math.ceilDiv(window().getHeight(), hud()); }

    /** Size of one HUD unit in the units of the open screen. */
    static float hudRatio() { return hud() / (float)window().getGuiScale(); }

    /** Size of one unit of Vibe's own menus in the units of the open screen. */
    static float menuRatio() { return menu() / (float)window().getGuiScale(); }

    /** Width of the window in the units of Vibe's own menus. */
    static int menuWidth() { return window().getWidth() / menu(); }

    public static void apply(Screen screen) {
        int scale = of(screen);
        if (window().getGuiScale() != scale) window().setGuiScale(scale);
    }

    /** Keeps the HUD at its own size behind a screen that uses another scale. */
    public static void extractHud(GuiGraphicsExtractor graphics, Runnable draw) {
        ContainerScale.extract(graphics, hudRatio(), draw);
    }

    private static Window window() { return Minecraft.getInstance().getWindow(); }
}
