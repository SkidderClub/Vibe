package dev.vibe.fabric.screen;

import net.minecraft.client.gui.GuiGraphicsExtractor;

final class HudPrimitives {
    private HudPrimitives() { }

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
        if (!element.theme().equals("None")) Glass.field(graphics, Glass.Theme.from(element.theme()), x, y, w, h, false);
    }
}
