package dev.vibe.fabric.screen;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Text for custom HUD surfaces. Minecraft components retain their native font and styling. */
final class HudTypography {
    private static final LegacyMenuFont FONT = LegacyMenuFont.COMPACT;

    private HudTypography() { }

    static int width(String message) { return (int)Math.ceil(FONT.width(message)); }

    static void draw(GuiGraphicsExtractor graphics, String message, int x, int y, int color) {
        FONT.draw(graphics, message, x, y, color);
    }

    static void fit(GuiGraphicsExtractor graphics, String message, int x, int y, int width, int color) {
        draw(graphics, FONT.fit(message, width), x, y, color);
    }

    static void center(GuiGraphicsExtractor graphics, String message, int x, int top, int width, int height, int color) {
        FONT.centered(graphics, FONT.fit(message, width), x, top, width, height, color);
    }
}
