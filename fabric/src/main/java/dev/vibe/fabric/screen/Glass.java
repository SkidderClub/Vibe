package dev.vibe.fabric.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;

final class Glass {
    enum Theme {
        LAVALAMP(0xa2172e3e, 0xa9182e40, 0xff62e3ee, 7),
        VIBE(0xf6111929, 0xf0222e45, 0xff9ca7ff, 6),
        SKEET(0xff141414, 0xff222222, 0xffa3cc63, 1),
        WURST(0xe9242527, 0xf63a3b3e, 0xffffa43a, 2),
        FUTURISTIC(0xf7161027, 0xf52c1d3e, 0xffae62ed, 5),
        NEVERLOSE(0xf609101c, 0xff15243b, 0xff50a7ff, 5),
        AUGUSTUS(0xf523222b, 0xff332d43, 0xffae93ff, 7),
        XANAX(0xf523151c, 0xff38222d, 0xffff73ad, 4),
        PACKETV3(0xef111725, 0xfa253047, 0xff44c7ec, 3),
        NOVOLINE(0xe81c1a21, 0xf728262d, 0xff8a76fa, 1),
        SUIZIDEX(0xed17181b, 0xf52c2c32, 0xffed5366, 1),
        BREEZE(0xf312151e, 0xf62b303a, 0xffccaaff, 9),
        DIABLO(0xef251821, 0xf533202c, 0xffed627e, 3),
        ADJUST(0xf4191d27, 0xf530394d, 0xff879fff, 5),
        FAN(0xf31c2031, 0xfa30344a, 0xff798be7, 6),
        CODEX(0xff1a1b29, 0xff252639, 0xffb5c3ff, 6),
        NANO(0xe41b1b22, 0xff303038, 0xff0cf4f7, 6),
        PHANTOM(0xff020203, 0xff141217, 0xff5522b7, 2),
        LIQUIDGLASS(0xb11e3747, 0xb4223e50, 0xff8ad9f8, 8),
        MINIMALISTIC(0xde171d26, 0xea27313c, 0xffc7d7e4, 4);

        final int canvas, control, accent, radius;
        Theme(int canvas, int control, int accent, int radius) {
            this.canvas = canvas;
            this.control = control;
            this.accent = accent;
            this.radius = radius;
        }

        static Theme from(String value) {
            return "N an o".equals(value) ? NANO : valueOf(value.toUpperCase(java.util.Locale.ROOT));
        }
    }

    static final int TEXT = 0xffedf6fa;
    static final int MUTED = 0xffa7bdc8;

    private static final FontDescription MENU_FONT = new FontDescription.Resource(Identifier.fromNamespaceAndPath("vibe", "menu"));

    private Glass() { }

    static int activeAccent(Theme theme) {
        if (theme == Theme.LAVALAMP) return MenuBackdrops.lavaAccent();
        if (theme != Theme.BREEZE) return theme.accent;
        return dev.vibe.ui.clickgui.BreezePalette.from(dev.vibe.fabric.VibeFabric.MODULES.breezePalette.value()).accent;
    }

    static void buttonFace(GuiGraphicsExtractor graphics, Font font, Theme theme, int x, int y, int width, int height,
                           String label, String detail, int inset, float hover, boolean primary, boolean active) {
        int base = activeAccent(theme);
        if (theme == Theme.LAVALAMP) {
            LegacyMenuPaint.glass(graphics, x, y, width, height, base,
                    false, active ? Math.max(primary ? .28f : 0f, hover) : 0f);
            int color = active ? 0xfff2f3f5 : MUTED;
            String value = LegacyMenuFont.BODY.fit(label, width - Math.min(14, width / 4) - inset);
            if (detail.isEmpty()) LegacyMenuFont.BODY.centered(graphics, value, x + inset, y, width - inset, height, color);
            else {
                String subtitle = LegacyMenuFont.SMALL.fit(detail, width - 24 - inset);
                float body = LegacyMenuFont.BODY.height(value), small = LegacyMenuFont.SMALL.height(subtitle);
                float top = y + (height - body - small - 6) / 2;
                LegacyMenuFont.BODY.draw(graphics, value, x + 12 + inset, top, color);
                LegacyMenuFont.SMALL.draw(graphics, subtitle, x + 12 + inset, top + body + 6, MUTED);
            }
            return;
        }
        int accent = active ? (primary ? 160 : 62) + (int)(hover * 80) : 26;
        round(graphics, x, y, width, height, theme.radius, alpha(base, accent));
        round(graphics, x + 1, y + 1, width - 2, height - 2, theme.radius - 1, theme.control);
        if (theme == Theme.LAVALAMP || theme == Theme.LIQUIDGLASS) {
            graphics.fillGradient(x + 4, y + height / 3, x + width - 4, y + height - 2,
                    alpha(base, 0), alpha(base, 36 + (int)(hover * 110)));
            graphics.fillGradient(x + 5, y + 2, x + width - 5, y + Math.max(6, height / 3), 0x33ffffff, 0x00ffffff);
            if (hover > .1f && width > 30) {
                graphics.fillGradient(x + 6, y + height - 5, x + width - 6, y + height - 2,
                        alpha(base, 0), alpha(base, (int)(hover * 95)));
            }
        }
        Component value = fit(font, label, width - 8);
        if (detail.isEmpty()) {
            value = fit(font, label, width - inset - 8);
            graphics.text(font, value, x + inset + (width - inset - font.width(value)) / 2, y + (height - 8) / 2,
                    active ? TEXT : MUTED, false);
        } else {
            graphics.text(font, value, x + 12 + inset, y + (height - 17) / 2, active ? TEXT : MUTED, false);
            graphics.text(font, fit(font, detail, width - 24 - inset), x + 12 + inset, y + (height - 17) / 2 + 11, MUTED, false);
        }
    }

    static Component label(String value) { return Component.literal(value).withStyle(style -> style.withFont(MENU_FONT)); }

    static Component fit(Font font, String value, int width) {
        Component text = label(value);
        if (font.width(text) <= width) return text;
        return label(font.substrByWidth(text, Math.max(0, width - font.width(label("…")))).getString(value.length()) + "…");
    }

    static void text(GuiGraphicsExtractor graphics, String value, int x, int y, int color) {
        LegacyMenuFont.SMALL.draw(graphics, value, x, y, color);
    }

    static void field(GuiGraphicsExtractor graphics, Theme theme, int x, int y, int width, int height, boolean focused) {
        if (theme == Theme.LAVALAMP) {
            LegacyMenuPaint.glass(graphics, x, y, width, height, activeAccent(theme), false, focused ? .65f : 0f);
            return;
        }
        round(graphics, x, y, width, height, theme.radius, alpha(activeAccent(theme), focused ? 180 : 85));
        round(graphics, x + 1, y + 1, width - 2, height - 2, theme.radius - 1, theme.control);
    }

    static void panel(GuiGraphicsExtractor graphics, Theme theme, int x, int y, int width, int height) {
        if (theme == Theme.LAVALAMP) {
            LegacyMenuPaint.glass(graphics, x, y, width, height, activeAccent(theme), true, 0);
            return;
        }
        round(graphics, x, y, width, height, theme.radius, alpha(activeAccent(theme), 92));
        round(graphics, x + 1, y + 1, width - 2, height - 2, theme.radius - 1, theme.canvas);
        if (theme == Theme.SKEET) {
            graphics.fillGradient(x + 2, y + 2, x + width / 2, y + 3, 0xff64bcc8, 0xffab7db3);
            graphics.fillGradient(x + width / 2, y + 2, x + width - 2, y + 3, 0xffab7db3, 0xffb7ce72);
        }
    }

    static void round(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int r, int color) {
        if (w == h && r * 2 >= w && w > 1) {
            LegacyMenuPaint.espBox(graphics, x, y, w, h, w * .5f, 0, 0, color);
            return;
        }
        if (r <= 1) {
            graphics.fill(x, y, x + w, y + h, color);
            return;
        }
        int radius = Math.min(r, Math.min(w, h) / 2);
        graphics.fill(x, y + radius, x + w, y + h - radius, color);
        var pose = graphics.pose();
        pose.pushMatrix().translate(x, y).scale(.5f);
        radius *= 2;
        w *= 2;
        h *= 2;
        for (int row = 0; row < radius; row++) {
            int inset = radius - (int)Math.sqrt(radius * radius - (radius - row - .5) * (radius - row - .5));
            graphics.fill(inset, row, w - inset, row + 1, color);
            graphics.fill(inset, h - row - 1, w - inset, h - row, color);
        }
        pose.popMatrix();
    }

    static void roundOutline(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int radius, float thickness, int color) {
        if (w <= 0 || h <= 0) return;
        int halfPixels = Math.clamp(Math.round(thickness * 2), 1, Math.min(w, h));
        int r = Math.clamp(radius * 2, 0, Math.min(w, h));
        int width = w * 2, height = h * 2;
        graphics.pose().pushMatrix().translate(x, y).scale(.5f);
        try {
            for (int row = 0; row < height; row++) {
                int edge = Math.min(row, height - 1 - row);
                int outer = cornerInset(r, edge);
                if (edge < halfPixels) {
                    graphics.fill(outer, row, width - outer, row + 1, color);
                    continue;
                }
                int inner = halfPixels + cornerInset(Math.max(0, r - halfPixels), edge - halfPixels);
                if (inner > outer) {
                    graphics.fill(outer, row, inner, row + 1, color);
                    graphics.fill(width - inner, row, width - outer, row + 1, color);
                }
            }
        } finally { graphics.pose().popMatrix(); }
    }

    private static int cornerInset(int radius, int row) {
        double d = radius - row - .5;
        return d <= 0 ? 0 : radius - (int)Math.sqrt(radius * radius - d * d);
    }

    private static int alpha(int color, int alpha) { return (color & 0x00ffffff) | (alpha << 24); }

    static final class Control extends AbstractButton {
        private final Runnable action;
        private final Theme theme;
        private final boolean emphasis;
        private float hover;
        private String detail = "";
        private int inset;
        private String title;
        private LegacyMenuFont compactFace;
        private long previousFrame = System.nanoTime();

        Control(Theme theme, int x, int y, int width, int height, String label, boolean emphasis, Runnable action) {
            super(x, y, width, height, Component.literal(label));
            this.theme = theme;
            this.action = action;
            this.emphasis = emphasis;
        }

        Control title(String title) { this.title = title; return this; }
        Control font(LegacyMenuFont font) { compactFace = font; return this; }

        void shown(boolean shown) { visible = shown; }
        Control detail(String detail, int inset) { this.detail = detail; this.inset = inset; return this; }

        @Override public void onPress(InputWithModifiers input) { action.run(); }

        @Override protected void extractContents(GuiGraphicsExtractor graphics) {
            long now = System.nanoTime();
            float frame = Math.min(.05f, (now - previousFrame) / 1e9f);
            previousFrame = now;
            hover += ((active && (isHovered() || isFocused()) ? 1 : 0) - hover) * (float)(1 - Math.exp(-frame * 22));
            String label = title == null ? getMessage().getString() : title;
            if (compactFace != null && theme == Theme.LAVALAMP && detail.isEmpty()) {
                LegacyMenuPaint.glass(graphics, getX(), getY(), width, height, activeAccent(theme), false,
                        active ? Math.max(emphasis ? .28f : 0f, hover) : 0f);
                compactFace.centered(graphics, compactFace.fit(label, width - 5), getX(), getY(), width, height, active ? TEXT : MUTED);
            } else buttonFace(graphics, Minecraft.getInstance().font, theme, getX(), getY(), width, height,
                    label, detail, inset, hover, emphasis, active);
        }

        @Override protected void updateWidgetNarration(NarrationElementOutput output) { defaultButtonNarrationText(output); }
    }
}
