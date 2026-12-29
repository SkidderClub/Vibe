package dev.vibe.fabric.screen;

import java.time.LocalDate;
import java.time.Month;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Snow on the menu backgrounds from 1 December to 15 January. */
final class MenuSnow {
    private static final int AREA = 5200;

    private MenuSnow() { }

    static boolean season(LocalDate date) {
        return date.getMonth() == Month.DECEMBER || date.getMonth() == Month.JANUARY && date.getDayOfMonth() <= 15;
    }

    static void draw(GuiGraphicsExtractor graphics) {
        if (!MenuBackdrops.outside() || !season(LocalDate.now())) return;
        draw(graphics, graphics.guiWidth(), graphics.guiHeight(), System.nanoTime() / 1e9);
    }

    /** Every flake follows a fixed path, so the snow needs no state and keeps falling from one menu to the next. */
    private static void draw(GuiGraphicsExtractor graphics, int width, int height, double time) {
        var theme = MenuBackdrops.theme();
        // White does not show on a light background.
        float light = theme == Glass.Theme.WIIMENU ? 1 : MenuMode.supports(theme) ? MenuMode.progress() : 0;
        int tint = ClickThemeDesign.mix(0xffffffff, 0xff7fa3cc, light) & 0xffffff;
        int count = Math.clamp(width * height / AREA, 30, 160);
        for (int i = 0; i < count; i++) {
            // Near flakes are larger, brighter and faster.
            float depth = seed(i, 1);
            depth *= depth;
            float radius = 1 + 2.6f * depth;
            double fall = seed(i, 2) + time * (9 + 20 * depth) / (height + 24.0);
            float down = (float)(fall - Math.floor(fall));
            int round = (int)(long)Math.floor(fall) & 1023;
            double sway = Math.sin(time * (.35 + .5 * seed(i, 3)) + seed(i, 4) * 6.283) * (5 + 9 * depth);
            float x = (float)(seed(i, 5 + round) * (width + 20) - 10 + sway), y = down * (height + 24) - 12;
            int alpha = Math.round((70 + 135 * depth) * Math.min(1, (1 - down) * 8));
            LegacyMenuPaint.particle(graphics, depth > .16f ? "Snowflake" : "Balls", x, y, radius,
                    (float)((time * (.02 + .05 * seed(i, 6)) + seed(i, 7)) % 1), 0, alpha << 24 | tint);
        }
    }

    private static float seed(int flake, int salt) {
        int value = flake * 0x9E3779B9 ^ salt * 0x85EBCA6B;
        value = (value ^ value >>> 15) * 0x2C1B3C6D;
        value = (value ^ value >>> 12) * 0x297A2D39;
        return ((value ^ value >>> 15) >>> 8) / (float)(1 << 24);
    }
}
