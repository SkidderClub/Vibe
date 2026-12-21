package dev.vibe.fabric.screen;

import dev.vibe.fabric.module.Modules.Option;
import java.awt.Color;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Hue on the outer ring, pure hue, black and white at the triangle's three vertices. */
final class PhantomWheel {
    private final Option option;
    private final int x, y, side;
    private final float radius, cx, cy;
    private final float[] hsv;
    private int alpha;

    PhantomWheel(int x, int y, int side, Option option) {
        this.option = option;
        this.x = x;
        this.y = y;
        this.side = side;
        radius = side * (option.hasOpacity() ? .45f : .5f);
        cx = x + radius;
        cy = y + side * .5f;
        int argb = option.argb();
        alpha = argb >>> 24;
        hsv = Color.RGBtoHSB(argb >> 16 & 255, argb >> 8 & 255, argb & 255, null);
    }

    int control(double mx, double my) {
        if (option.hasOpacity() && mx >= x + 2 * radius) return 3;
        return Math.hypot(mx - cx, my - cy) > radius * .72 ? 2 : 1;
    }

    void sample(double mx, double my, int part) {
        float u = (float)(mx - cx) / radius, v = (float)(my - cy) / radius;
        if (part == 2) hsv[0] = (float)((1 + Math.atan2(v, u) / (Math.PI * 2)) % 1);
        else if (part == 3) alpha = (int)Math.round(255 * Math.clamp(1 - (my - y) / (side - 1), 0, 1));
        else {
            float pure = Math.clamp((.34f - v) / 1.02f, 0, 1);
            float white = Math.clamp((1 - pure + u / .588897f) * .5f, 0, 1 - pure);
            hsv[2] = pure + white;
            hsv[1] = hsv[2] == 0 ? 0 : pure / hsv[2];
        }
        option.setArgb(alpha << 24 | Color.HSBtoRGB(hsv[0], hsv[1], hsv[2]) & 0xffffff);
    }

    void draw(GuiGraphicsExtractor g) {
        g.fill(0, 0, g.guiWidth(), g.guiHeight(), 0x99000000);
        PanelStyle.box(g, x, y, side, side, 1, 0xff000000);
        LegacyMenuPaint.phantom(g, x, cy - radius, radius * 2, radius * 2,
                Color.HSBtoRGB(hsv[0], 1, 1), 0, true);
        float pure = hsv[1] * hsv[2], white = hsv[2] - pure, black = 1 - hsv[2];
        marker(g, (white - black) * .588897f, .34f - 1.02f * pure);
        double angle = hsv[0] * Math.PI * 2;
        marker(g, (float)Math.cos(angle) * .835f, (float)Math.sin(angle) * .835f);
        if (option.hasOpacity()) {
            int x1 = Math.round(x + radius * 2);
            g.fillGradient(x1, y, x + side, y + side, option.argb() | 0xff000000, 0xff101010);
            int pos = y + Math.round((side - 1) * (1 - alpha / 255f));
            g.fill(x1, pos, x + side, pos + 1, 0xffffffff);
        }
    }

    private void marker(GuiGraphicsExtractor g, float u, float v) {
        float r = radius * .048f;
        float left = cx + radius * u - r, top = cy + radius * v - r;
        LegacyMenuPaint.espBox(g, left, top, r * 2, r * 2, r, r * .8f, 0, 0xff111111);
        LegacyMenuPaint.espBox(g, left, top, r * 2, r * 2, r, r * .4f, 0, 0xffffffff);
    }
}
