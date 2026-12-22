package dev.vibe.fabric.screen;

import dev.vibe.fabric.module.Modules.Option;
import java.awt.Color;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** HSV square and separate hue and alpha sliders from the Legacy HUD editor. */
final class HudColorPicker {
    private static final int SQUARE = 60, TRACK = 8, HUE_Y = SQUARE + 6, ALPHA_Y = HUE_Y + 14;
    final Option option;
    private final int x, y, width;
    private final float[] hsv;
    private int alpha;
    private int dragging;

    HudColorPicker(Option option, int x, int y, int width) {
        this.option = option;
        this.x = x;
        this.y = y;
        this.width = width;
        int color = option.argb();
        hsv = Color.RGBtoHSB(color >> 16 & 255, color >> 8 & 255, color & 255, null);
        alpha = color >>> 24;
    }

    void draw(GuiGraphicsExtractor graphics) {
        draw(graphics, false);
    }

    void draw(GuiGraphicsExtractor graphics, boolean skeet) {
        if (skeet) {
            graphics.fill(x - 8, y - 25, x + width + 8, y + ALPHA_Y + 17, 0xff161616);
            SkeetToolPaint.border(graphics, x - 8, y - 25, width + 16, ALPHA_Y + 42, 0xff35363c);
        } else {
            Glass.round(graphics, x - 8, y - 25, width + 16, ALPHA_Y + 42, 8, 0xf1172331);
            Glass.field(graphics, MenuBackdrops.screenTheme(), x - 8, y - 25, width + 16, ALPHA_Y + 42, true);
        }
        ClickThemeDesign.left(graphics, LegacyMenuFont.SMALL, option.label(), x, y - 22, width, 18, Glass.TEXT);
        drawInline(graphics);
    }

    void drawInline(GuiGraphicsExtractor graphics) {
        for (int i = 0; i < width; i++) {
            float ratio = i / (float)(width - 1);
            int px = x + i;
            graphics.fillGradient(px, y, px + 1, y + SQUARE, Color.HSBtoRGB(hsv[0], ratio, 1), 0xff000000);
            graphics.fill(px, y + HUE_Y, px + 1, y + HUE_Y + TRACK, Color.HSBtoRGB(ratio, 1, 1));
            int overlay = (Math.round(ratio * 255) << 24) | (option.argb() & 0xFFFFFF);
            for (int row = 0; row < TRACK; row += 4) {
                int checker = ((i / 4 + row / 4) & 1) == 0 ? 0xffd5d5d5 : 0xff6a6a6a;
                graphics.fill(px, y + ALPHA_Y + row, px + 1, y + ALPHA_Y + row + 4, checker);
            }
            graphics.fill(px, y + ALPHA_Y, px + 1, y + ALPHA_Y + TRACK, overlay);
        }
        int sx = x + Math.round(hsv[1] * (width - 1)), sy = y + Math.round((1 - hsv[2]) * (SQUARE - 1));
        Glass.round(graphics, sx - 3, sy - 3, 7, 7, 3, 0xff000000);
        Glass.round(graphics, sx - 2, sy - 2, 5, 5, 2, 0xffffffff);
        marker(graphics, y + HUE_Y, hsv[0]);
        marker(graphics, y + ALPHA_Y, alpha / 255f);
    }

    private void marker(GuiGraphicsExtractor graphics, int y, float fraction) {
        int at = x + Math.round(fraction * (width - 1));
        graphics.fill(at - 2, y - 2, at + 3, y + TRACK + 2, 0xff111111);
        graphics.fill(at - 1, y - 1, at + 2, y + TRACK + 1, 0xffffffff);
    }

    boolean click(double mouseX, double mouseY) {
        if (mouseX < x - 8 || mouseX > x + width + 8 || mouseY < y - 25 || mouseY > y + ALPHA_Y + 17) return false;
        clickInline(mouseX, mouseY);
        return true;
    }

    boolean clickInline(double mouseX, double mouseY) {
        if (mouseX < x || mouseX >= x + width || mouseY < y || mouseY > y + ALPHA_Y + TRACK + 2) return false;
        if (mouseX >= x && mouseX < x + width) {
            double vertical = mouseY - y;
            if (vertical >= 0 && vertical < SQUARE) dragging = 1;
            else if (vertical >= HUE_Y - 2 && vertical < HUE_Y + TRACK + 2) dragging = 2;
            else if (vertical >= ALPHA_Y - 2 && vertical < ALPHA_Y + TRACK + 2) dragging = 3;
            drag(mouseX, mouseY);
        }
        return dragging != 0;
    }

    void drag(double mouseX, double mouseY) {
        if (dragging == 0) return;
        float fraction = (float)Math.clamp((mouseX - x) / (width - 1), 0, 1);
        switch (dragging) {
            case 1 -> { hsv[1] = fraction; hsv[2] = 1 - (float)Math.clamp((mouseY - y) / (SQUARE - 1), 0, 1); }
            case 2 -> hsv[0] = Math.min(fraction, .99999f);
            case 3 -> alpha = Math.round(fraction * 255);
        }
        option.setArgb((alpha << 24) | (Color.HSBtoRGB(hsv[0], hsv[1], hsv[2]) & 0xFFFFFF));
    }

    void release() { dragging = 0; }
}
