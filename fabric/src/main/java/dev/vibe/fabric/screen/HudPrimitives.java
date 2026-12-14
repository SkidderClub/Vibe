package dev.vibe.fabric.screen;

import net.minecraft.client.gui.GuiGraphicsExtractor;

final class HudPrimitives {
    private HudPrimitives() { }

    static void roundedGradient(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int color, int end) {
        if (w <= 0 || h <= 0) return;
        float radius = Math.min(r + (h % 2) * .5f, Math.min(w, h) * .5f);
        if (color == end) {
            LegacyMenuPaint.espBox(g, x, y, w, h, radius, 0, 0, color);
            return;
        }
        // Rasterize the capsule at physical pixel resolution, including fractional HUD scales.
        float scale = (float)Math.hypot(g.pose().m00(), g.pose().m01()) *
                (float)net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScale();
        int columns = Math.max(1, Math.round(w * scale));
        g.pose().pushMatrix().translate(x, y).scale(w / (float)columns, .0625f);
        for (int i = 0; i < columns; i++) {
            float dx = Math.max(0, radius - (Math.min(i, columns - 1 - i) + .5f) * w / columns);
            int inset = Math.round(16 * (radius - (float)Math.sqrt(Math.max(0, radius * radius - dx * dx))));
            g.fill(i, inset, i + 1, h * 16 - inset, ClickThemeDesign.mix(color, end, (i + .5f) / columns));
        }
        g.pose().popMatrix();
    }

    static void line(GuiGraphicsExtractor graphics, float x, float y, float toX, float toY, int thickness, int color) {
        float dx = toX - x, dy = toY - y;
        int length = (int)Math.ceil(Math.hypot(dx, dy));
        if (length <= 0) return;
        graphics.pose().pushMatrix().translate(x, y).rotate((float)Math.atan2(dy, dx));
        graphics.fill(0, -thickness / 2, length, (thickness + 1) / 2, color);
        graphics.pose().popMatrix();
    }

    static void line(GuiGraphicsExtractor graphics, float x, float y, float toX, float toY, float thickness, int color) {
        float dx = toX - x, dy = toY - y;
        float length = (float)Math.hypot(dx, dy);
        if (length <= 0) return;
        graphics.pose().pushMatrix().translate(x, y).rotate((float)Math.atan2(dy, dx))
                .translate(0, -thickness / 2).scale(length, thickness);
        graphics.fill(0, 0, 1, 1, color);
        graphics.pose().popMatrix();
    }

    static void ring(GuiGraphicsExtractor graphics, int x, int y, int radius, int color) {
        float previousX = x + radius, previousY = y;
        for (int i = 1; i <= 32; i++) {
            double angle = i * Math.PI / 16;
            float nextX = x + radius * (float)Math.cos(angle), nextY = y + radius * (float)Math.sin(angle);
            line(graphics, previousX, previousY, nextX, nextY, 1, color);
            previousX = nextX;
            previousY = nextY;
        }
    }

    static void arrow(GuiGraphicsExtractor graphics, int x, int y, float angle, int color) {
        graphics.pose().pushMatrix().translate(x, y).rotate(angle);
        line(graphics, -3, 3, 0, -4, 1, color);
        line(graphics, 0, -4, 3, 3, 1, color);
        line(graphics, 3, 3, 0, 1, 1, color);
        line(graphics, 0, 1, -3, 3, 1, color);
        graphics.pose().popMatrix();
    }

    static int alpha(int color, float a) { return Math.round((color >>> 24) * Math.clamp(a, 0f, 1f)) << 24 | color & 0x00ffffff; }

    static void surface(GuiGraphicsExtractor graphics, HudLayout.Element element, int x, int y, int w, int h) {
        if (element.theme().equals("None")) return;
        var theme = Glass.Theme.from(element.theme());
        if (theme == Glass.Theme.LAVALAMP || theme == Glass.Theme.LIQUIDGLASS)
            LegacyMenuPaint.hudGlass(graphics, x, y, w, h, 8, Glass.activeAccent(theme), 1,
                    theme == Glass.Theme.LAVALAMP, 31 * (31 * element.name.hashCode() + x) + y);
        else Glass.field(graphics, theme, x, y, w, h, false);
    }
}
