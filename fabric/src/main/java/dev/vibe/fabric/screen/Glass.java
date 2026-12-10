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
        LAVALAMP(0xdf0b1d2b, 0xee142d3b, 0xff62e3ee, 7),
        VIBE(0xf6111929, 0xf0222e45, 0xff9ca7ff, 6),
        SKEET(0xff141414, 0xff222222, 0xffa3cc63, 1),
        WURST(0xe9242527, 0xf63a3b3e, 0xffffa43a, 2);

        final int canvas, control, accent, radius;
        Theme(int canvas, int control, int accent, int radius) {
            this.canvas = canvas;
            this.control = control;
            this.accent = accent;
            this.radius = radius;
        }

        static Theme from(String value) { return valueOf(value.toUpperCase(java.util.Locale.ROOT)); }
    }

    static final int TEXT = 0xffedf6fa;
    static final int MUTED = 0xffa7bdc8;
    private static final long EPOCH = System.nanoTime();
    private static final FontDescription MENU_FONT = new FontDescription.Resource(Identifier.fromNamespaceAndPath("vibe", "menu"));

    private Glass() { }

    static Component label(String value) { return Component.literal(value).withStyle(style -> style.withFont(MENU_FONT)); }

    static Component fit(Font font, String value, int width) {
        Component text = label(value);
        if (font.width(text) <= width) return text;
        return label(font.substrByWidth(text, Math.max(0, width - font.width(label("…")))).getString(value.length()) + "…");
    }

    static void text(GuiGraphicsExtractor graphics, Font font, String value, int x, int y, int color) {
        graphics.text(font, label(value), x, y, color, false);
    }

    static void field(GuiGraphicsExtractor graphics, Theme theme, int x, int y, int width, int height, boolean focused) {
        round(graphics, x, y, width, height, theme.radius, alpha(theme.accent, focused ? 180 : 85));
        round(graphics, x + 1, y + 1, width - 2, height - 2, theme.radius - 1, theme.control);
    }

    static void panel(GuiGraphicsExtractor graphics, Theme theme, int x, int y, int width, int height) {
        round(graphics, x, y, width, height, theme.radius, alpha(theme.accent, 92));
        round(graphics, x + 1, y + 1, width - 2, height - 2, theme.radius - 1, theme.canvas);
        if (theme != Theme.LAVALAMP) return;
        graphics.enableScissor(x + 4, y + 4, x + width - 4, y + height - 4);
        double time = (System.nanoTime() - EPOCH) / 1e9;
        graphics.fillGradient(x + 2, y + height * 3 / 4, x + width - 2, y + height,
                alpha(theme.accent, 0), alpha(theme.accent, 78));
        for (int i = 0; i < 5; i++) {
            double phase = ((time / (7 + i) + .21 * i) % 1);
            int center = x + (int)(width * (.14 + i * .175 + .06 * Math.sin(time + i)));
            int rise = y + height - (int)(phase * height);
            int radius = 4 + i % 3 * 3 + (int)(3 * Math.sin(Math.PI * phase));
            int opacity = (int)(53 * Math.sin(Math.PI * phase));
            oval(graphics, center, rise, radius + 7, radius + 9, alpha(theme.accent, opacity / 7));
            oval(graphics, center, rise, radius + 4, radius + 6, alpha(theme.accent, opacity / 4));
            oval(graphics, center, rise, radius, radius + 2, alpha(theme.accent, opacity));
        }
        graphics.disableScissor();
    }

    private static void oval(GuiGraphicsExtractor graphics, int x, int y, int radiusX, int radiusY, int color) {
        var pose = graphics.pose();
        pose.pushMatrix().translate(x, y).scale(.5f);
        radiusX *= 2;
        radiusY *= 2;
        for (int dy = -radiusY + 1; dy < radiusY; dy++) {
            int dx = (int)(radiusX * Math.sqrt(1 - (double)dy * dy / (radiusY * radiusY)));
            graphics.fill(-dx, dy, dx + 1, dy + 1, color);
        }
        pose.popMatrix();
    }

    private static void round(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int r, int color) {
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

    private static int alpha(int color, int alpha) { return (color & 0x00ffffff) | (alpha << 24); }

    static final class Control extends AbstractButton {
        private final Runnable action;
        private final Theme theme;
        private final boolean emphasis;
        private float hover;
        private long previousFrame = System.nanoTime();

        Control(Theme theme, int x, int y, int width, int height, String label, boolean emphasis, Runnable action) {
            super(x, y, width, height, Component.literal(label));
            this.theme = theme;
            this.action = action;
            this.emphasis = emphasis;
        }

        void shown(boolean shown) { visible = shown; }

        @Override public void onPress(InputWithModifiers input) { action.run(); }

        @Override protected void extractContents(GuiGraphicsExtractor graphics) {
            long now = System.nanoTime();
            float frame = Math.min(.05f, (now - previousFrame) / 1e9f);
            previousFrame = now;
            hover += ((active && (isHovered() || isFocused()) ? 1 : 0) - hover) * (float)(1 - Math.exp(-frame * 22));
            int x = getX(), y = getY();
            int accent = active ? (emphasis ? 160 : 62) + (int)(hover * 80) : 26;
            round(graphics, x, y, width, height, theme.radius, alpha(theme.accent, accent));
            round(graphics, x + 1, y + 1, width - 2, height - 2, theme.radius - 1, theme.control);
            if (theme == Theme.LAVALAMP) {
                graphics.fillGradient(x + 4, y + height / 3, x + width - 4, y + height - 2,
                        alpha(theme.accent, 0), alpha(theme.accent, 28 + (int)(hover * 60)));
            }
            var font = Minecraft.getInstance().font;
            Component value = fit(font, getMessage().getString(), width - 8);
            graphics.text(font, value, x + (width - font.width(value)) / 2, y + (height - 8) / 2, active ? TEXT : MUTED, false);
        }

        @Override protected void updateWidgetNarration(NarrationElementOutput output) { defaultButtonNarrationText(output); }
    }
}
