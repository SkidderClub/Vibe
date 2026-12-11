package dev.vibe.hud;

import java.time.ZonedDateTime;
import net.minecraft.client.gui.FontRenderer;

public final class ClockRenderer {
    private ClockRenderer() { }

    public static String time(ClockSettings options, ZonedDateTime now) { return ClockFace.time(options, now); }
    public static String date(ZonedDateTime now) { return ClockFace.date(now); }
    public static int height(ClockSettings options) { return ClockFace.height(options); }

    public static void draw(ClockSettings options, FontRenderer font, int x, int y, ZonedDateTime now) {
        draw(options, font, x, y, now, false);
    }

    public static void draw(ClockSettings options, FontRenderer font, int x, int y, ZonedDateTime now, boolean transparent) {
        ClockFace.draw(options, new ClockFace.Painter() {
            @Override public void circle(float x, float y, float diameter, int color) {
                HudShapes.round(x, y, diameter, diameter, diameter / 2, color);
            }

            @Override public void line(float x, float y, float toX, float toY, float width, int color) {
                HudShapes.line(x, y, toX, toY, width, color);
            }

            @Override public void text(String text, float centerX, float top, int color, boolean shadow) {
                font.drawString(text, centerX - font.getStringWidth(text) / 2F, top, color, shadow);
            }

            @Override public int textHeight() { return font.FONT_HEIGHT; }
        }, x, y, now, transparent);
    }
}
