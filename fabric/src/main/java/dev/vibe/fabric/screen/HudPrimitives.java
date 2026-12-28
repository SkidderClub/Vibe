package dev.vibe.fabric.screen;

import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class HudPrimitives {
    private HudPrimitives() { }

    public static void roundedGradient(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int color, int end) {
        if (w <= 0 || h <= 0) return;
        float radius = Math.min(r + (h % 2) * .5f, Math.min(w, h) * .5f);
        LegacyMenuPaint.roundedGradient(g, x, y, w, h, radius, color, end);
    }

    public static void line(GuiGraphicsExtractor graphics, float x, float y, float toX, float toY, int thickness, int color) {
        float dx = toX - x, dy = toY - y;
        int length = (int)Math.ceil(Math.hypot(dx, dy));
        if (length <= 0) return;
        graphics.pose().pushMatrix().translate(x, y).rotate((float)Math.atan2(dy, dx));
        graphics.fill(0, -thickness / 2, length, (thickness + 1) / 2, color);
        graphics.pose().popMatrix();
    }

    public static void line(GuiGraphicsExtractor graphics, float x, float y, float toX, float toY, float thickness, int color) {
        float dx = toX - x, dy = toY - y;
        float length = (float)Math.hypot(dx, dy);
        if (length <= 0) return;
        graphics.pose().pushMatrix().translate(x, y).rotate((float)Math.atan2(dy, dx))
                .translate(0, -thickness / 2).scale(length, thickness);
        graphics.fill(0, 0, 1, 1, color);
        graphics.pose().popMatrix();
    }

    public static void ring(GuiGraphicsExtractor graphics, int x, int y, int radius, int color) {
        LegacyMenuPaint.espBox(graphics, x - radius, y - radius, 2 * radius, 2 * radius, radius, 1, 0, color);
    }

    public static void arrow(GuiGraphicsExtractor graphics, int x, int y, float angle, int color) {
        graphics.pose().pushMatrix().translate(x, y).rotate(angle);
        line(graphics, -3, 3, 0, -4, 1, color);
        line(graphics, 0, -4, 3, 3, 1, color);
        line(graphics, 3, 3, 0, 1, 1, color);
        line(graphics, 0, 1, -3, 3, 1, color);
        graphics.pose().popMatrix();
    }

    public static int alpha(int color, float a) { return Math.round((color >>> 24) * Math.clamp(a, 0f, 1f)) << 24 | color & 0x00ffffff; }

    public static void surface(GuiGraphicsExtractor graphics, HudLayout.Element element, int x, int y, int w, int h) {
        if (element.xp() || element.theme().equals("None")) return;
        if (Metro.on(element)) {
            Metro.hud(graphics, element, dev.vibe.fabric.VibeFabric.HUD.general.accent(element, Metro.DEFAULT_ACCENT), x, y, w, h, 1);
            return;
        }
        var theme = Glass.Theme.from(element.theme());
        var general = dev.vibe.fabric.VibeFabric.HUD.general;
        int accent = general.accent(element, Glass.activeAccent(theme));
        if (theme == Glass.Theme.LAVALAMP || theme == Glass.Theme.LIQUIDGLASS)
            LegacyMenuPaint.hudGlass(graphics, x, y, w, h, general.radius(element, 8), accent, 1,
                    theme == Glass.Theme.LAVALAMP, 31 * (31 * element.name.hashCode() + x) + y);
        else {
            int radius = general.radius(element, theme.radius);
            if (theme == Glass.Theme.VIBE) {
                Glass.vibe(graphics, x, y, w, h, radius, general.background(element, 0xcc10121f), accent, general.border(element) ? 130 : 0);
                return;
            }
            if (general.border(element)) Glass.round(graphics, x, y, w, h, radius, Glass.alpha(accent, 85));
            Glass.round(graphics, x + 1, y + 1, w - 2, h - 2, Math.max(0, radius - 1), general.background(element, theme.control));
        }
    }

    /**
     * Centres the visible letters of Minecraft's own font on a point. Its width ends with an empty column,
     * and its seven pixel capitals need half a unit in an even row, so the result lands on whole screen pixels.
     */
    public static void centered(GuiGraphicsExtractor g, net.minecraft.client.gui.Font font, String text, float x, float y, int color, boolean shadow) {
        var pose = g.pose().pushMatrix();
        shift(g, x - (font.width(text) - 1) / 2f, y - 3.5f);
        g.text(font, text, 0, 0, color, shadow);
        pose.popMatrix();
    }

    /** Moves the pose, ending on a whole screen pixel. */
    public static void shift(GuiGraphicsExtractor g, float x, float y) {
        var pose = g.pose().translate(x, y);
        float pixels = net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScale();
        pose.m20 = Math.round(pose.m20() * pixels) / pixels;
        pose.m21 = Math.round(pose.m21() * pixels) / pixels;
    }
}
