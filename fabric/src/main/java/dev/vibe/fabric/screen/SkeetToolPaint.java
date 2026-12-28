package dev.vibe.fabric.screen;

import dev.vibe.language.LanguageManager;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** The flat surfaces and accent line from Legacy's SkeetEditorStyle. */
public final class SkeetToolPaint {
    public static final int TEXT = 0xffe8e8eb, MUTED = 0xff9a9ba1;
    private static final int BORDER = 0xff292a31;

    private SkeetToolPaint() { }

    public static void window(GuiGraphicsExtractor graphics, Font font, int x, int y, int w, int h, String title, String detail) {
        graphics.fill(x - 1, y - 6, x + w + 1, y + h + 1, 0xff090909);
        graphics.fill(x, y - 5, x + w, y + h, 0xff161616);
        border(graphics, x, y - 5, w, h + 5, BORDER);
        for (int i = 1; i < w - 1; i += 3)
            graphics.fill(x + i, y - 4, x + Math.min(w - 1, i + 3), y - 2, accent(i / (float)w));
        graphics.fill(x + 1, y + 20, x + w - 1, y + 21, BORDER);
        String header = LanguageManager.translate(title);
        String note = font.plainSubstrByWidth(LanguageManager.translate(detail), Math.max(0, w - 26 - font.width(header)));
        graphics.text(font, header, x + 9, y + 4, TEXT, true);
        graphics.text(font, note, x + w - 9 - font.width(note), y + 4, MUTED, true);
    }

    public static void panel(GuiGraphicsExtractor graphics, Font font, int x, int y, int w, int h, String caption) {
        graphics.fill(x, y, x + w, y + h, 0xff101011);
        border(graphics, x, y, w, h, BORDER);
        if (caption == null) return;
        graphics.fill(x + 1, y + 1, x + w - 1, y + 15, 0xff131314);
        graphics.fill(x + 1, y + 15, x + w - 1, y + 16, 0xff202126);
        graphics.text(font, LanguageManager.translate(caption), x + 7, y + 5, MUTED, true);
    }

    public static void row(GuiGraphicsExtractor graphics, int x, int y, int w, int h, boolean active, boolean hovered) {
        graphics.fill(x, y, x + w, y + h, active ? 0xff252329 : hovered ? 0xff1a1a1d : 0xff0c0c0d);
        border(graphics, x, y, w, h, active ? accent(.18F) : 0xff1d1e22);
    }

    public static void border(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int color) {
        graphics.fill(x, y, x + w, y + 1, color);
        graphics.fill(x, y + h - 1, x + w, y + h, color);
        graphics.fill(x, y + 1, x + 1, y + h - 1, color);
        graphics.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
    }

    public static int accent(float phase) {
        return ClickThemeDesign.mix(0xffb14dff, 0xff48d6c5,
                (float)((Math.sin(System.currentTimeMillis() / 950.0 + phase) + 1) * .5));
    }
}
