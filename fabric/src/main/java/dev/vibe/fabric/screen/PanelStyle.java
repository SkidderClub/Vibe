package dev.vibe.fabric.screen;

import static dev.vibe.fabric.screen.ClickThemeDesign.mix;
import static dev.vibe.fabric.screen.LegacyMenuPaint.espBox;

import dev.vibe.fabric.module.Modules.Option;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Proportions are relative to the 216 px reference panel, independent of Minecraft GUI scale. */
abstract class PanelStyle {
    static final int TEXT = 0xfffafaff, SOFT = 0xffb8b8c2, MUTED = 0xff93939f;
    private static final Map<Integer, LegacyMenuFont> FONTS = new HashMap<>();
    private static final LegacyMenuFont REGULAR = LegacyMenuFont.asset("codex/Inter-Regular.ttf", 18);
    final LegacyMenuFont title, body, small, caption;
    final int accent, iconTint, row, header, pad, panelWidth;
    final float scale;

    PanelStyle(int width, int color, float rowHeight, float headerHeight, float padding, float heading, float label, float detail) {
        accent = color;
        iconTint = mix(accent, TEXT, .35f);
        panelWidth = width;
        scale = width / 216f;
        row = px(rowHeight);
        header = px(headerHeight);
        pad = px(padding);
        title = font(-heading);
        body = font(label);
        small = font(detail);
        caption = font(12);
    }

    int px(float size) { return Math.max(1, Math.round(size * scale)); }

    private LegacyMenuFont font(float size) {
        return FONTS.computeIfAbsent(Math.round(size * scale * 4),
                n -> (n < 0 ? LegacyMenuFont.SERVER : REGULAR).pixelAligned(Math.abs(n) * .25f));
    }

    static void box(GuiGraphicsExtractor g, float x, float y, float w, float h, float radius, int color) {
        espBox(g, x, y, w, h, radius, 0, 0, color);
    }

    static String categoryIcon(String category) {
        String symbol = ClickThemeDesign.symbol(category);
        return symbol == null ? category.toLowerCase(java.util.Locale.ROOT) : symbol;
    }

    static void categoryIcon(GuiGraphicsExtractor g, String category, float cx, float cy, int size, int tint) {
        icon(g, categoryIcon(category), cx, cy, size, tint);
    }

    final ModuleHint.Look hint(int surface, float radius, int end) {
        return new ModuleHint.Look(title, small, caption, scale, radius * scale, surface, iconTint, end, TEXT, SOFT);
    }

    static void icon(GuiGraphicsExtractor g, String name, float cx, float cy, int size, int tint) {
        String sheet = switch (name) {
            case "smp", "crystal", "hud", "tools", "themes", "close" -> "codex";
            default -> "nano";
        };
        SvgIconTextures.centered(g, sheet, name, cx, cy, size, ClickThemeDesign.symbolTint(name, tint));
    }

    abstract ModuleHint.Look hint();
    abstract void surface(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean focus);
    abstract void heading(GuiGraphicsExtractor g, String name, String icon, int x, int y, boolean closed, boolean hot);
    abstract void module(GuiGraphicsExtractor g, int x, int y, int w, String name, String key,
                         boolean settings, boolean expanded, boolean hot, float on);
    abstract void setting(GuiGraphicsExtractor g, Option option, int x, int y, int w, int h,
                          boolean expanded, boolean hot, float on);
}
