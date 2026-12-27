package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** Light and dark mode of the main menu. Every panel, button and text fades with the same value. */
final class MenuMode {
    private static final long DURATION = 380_000_000L;
    private static float from, target = -1;
    private static long changed;
    private static boolean lit;

    private MenuMode() { }

    static boolean light() { return VibeFabric.MODULES.menuAppearance.value().equals("Light"); }

    static void toggle() {
        VibeFabric.MODULES.menuAppearance.set(light() ? "Dark" : "Light");
        progress();
        VibeFabric.saveSettings();
    }

    /** 0 is dark, 1 is light. */
    static float progress() {
        float wanted = light() ? 1 : 0;
        long now = System.nanoTime();
        if (target < 0) from = target = wanted;
        float t = Math.clamp((now - changed) / (float)DURATION, 0f, 1f);
        float value = from + (target - from) * t * t * (3 - 2 * t);
        if (wanted != target) {
            from = value;
            target = wanted;
            changed = now;
        }
        return value;
    }

    /** Looks with a white side. The others are light or dark by design. */
    static boolean supports(Glass.Theme theme) {
        return theme == Glass.Theme.LAVALAMP || theme == Glass.Theme.MINIMALISTIC || theme == Glass.Theme.SKEET;
    }

    private static boolean covers(Screen screen) {
        return Minecraft.getInstance().level == null && supports(MenuBackdrops.theme())
                && (screen instanceof VibeHome || screen instanceof AccountsScreen || screen instanceof BackgroundGallery
                || screen instanceof TypefaceScreen || screen instanceof MenuThemeScreen || screen instanceof MenuThemeEditor
                || screen instanceof MenuThemeEditor.ColorScreen || screen instanceof VibeMultiplayer || screen instanceof VibeWorlds
                || screen instanceof VibeLanguages || screen instanceof MenuDocumentScreen || screen instanceof SkycronGenScreen);
    }

    static boolean enter(Screen screen) {
        boolean before = lit;
        lit = covers(screen);
        return before;
    }

    static boolean set(boolean value) {
        boolean before = lit;
        lit = value;
        return before;
    }

    /** How light the control being drawn is. */
    static float amount() { return lit ? progress() : 0; }

    /** A dark surface colour in the current mode. */
    static int surface(int color) {
        float amount = amount();
        return amount == 0 ? color : ClickThemeDesign.mix(color, color & 0xff000000 | 0xf1f4f9, amount);
    }

    static int ink(int color) {
        float amount = amount();
        if (amount == 0) return color;
        int r = color >> 16 & 255, g = color >> 8 & 255, b = color & 255;
        int high = Math.max(r, Math.max(g, b)), low = Math.min(r, Math.min(g, b));
        float light = (.3f * r + .59f * g + .11f * b) / 255f;
        if (light < .4f) return color;
        int dark;
        if (high - low < 48) dark = ClickThemeDesign.mix(0xff78838f, 0xff17202b, Math.clamp((light - .45f) / .45f, 0f, 1f));
        else {
            float dim = .4f / light;
            dark = 0xff000000 | (int)(r * dim) << 16 | (int)(g * dim) << 8 | (int)(b * dim);
        }
        return color & 0xff000000 | ClickThemeDesign.mix(color | 0xff000000, dark, amount) & 0xffffff;
    }

    /** Dark text shadows fade out with the light mode. */
    static int shadow(int color) { return Glass.alpha(color, Math.round((color >>> 24) * (1 - amount()))); }

    static final class Toggle extends Glass.Control {
        Toggle(Glass.Theme theme, int x, int y, int size) {
            super(theme, x, y, size, size, "Light mode", false, MenuMode::toggle);
            title("");
        }

        @Override protected void extractContents(net.minecraft.client.gui.GuiGraphicsExtractor graphics) {
            super.extractContents(graphics);
            float progress = progress();
            LegacyMenuPaint.dayNight(graphics, getX() + width / 2f, getY() + height / 2f, Math.min(width, height) * .36f, progress,
                    ClickThemeDesign.mix(0xffdbe6ff, 0xfff29a1a, progress));
        }
    }
}
