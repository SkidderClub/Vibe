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

public final class Glass {
    public enum Theme {
        LAVALAMP(0xa2172e3e, 0xa9182e40, 0xff62e3ee, 7),
        VIBE(0xf210121f, 0xff1c1f32, 0xff9d86ff, 7),
        SKEET(0xff141414, 0xff222222, 0xffa3cc63, 1),
        WURST(0xe9242527, 0xf63a3b3e, 0xffffa43a, 2),
        FUTURISTIC(0xf7161027, 0xf52c1d3e, 0xffae62ed, 5),
        NEVERLOSE(0xf609101c, 0xff15243b, 0xff50a7ff, 5),
        AUGUSTUS(0xf523222b, 0xff332d43, 0xffae93ff, 7),
        LATEST(0xf2262626, 0xff2d2d2d, 0xff2f9ee6, 7),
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
        METRO(0xf71d1d1d, 0xff2b2b2b, 0xff2d7fe0, 0),
        XP(0xffece9d8, 0xff193b75, 0xff316ac5, 1),
        /** Windows XP for menus, whose labels are light. */
        LUNA(0xff17386d, 0xff102b57, 0xff8fbcff, 3),
        /** The HUD side of the Wii look, whose editors print light text. */
        WII(0xf23a4049, 0xff4b525d, Wii.CYAN, 8),
        WIIMENU(0xffeff0f2, 0xffffffff, 0xff1f9fd2, 8),
        LIQUIDGLASS(0xb11e3747, 0xb4223e50, 0xff8ad9f8, 8),
        MINIMALISTIC(0xde171d26, 0xea27313c, 0xffc7d7e4, 4);

        public final int canvas, control, accent, radius;
        Theme(int canvas, int control, int accent, int radius) {
            this.canvas = canvas;
            this.control = control;
            this.accent = accent;
            this.radius = radius;
        }

        public static Theme from(String value) {
            if (Metro.NAME.equals(value)) return METRO;
            if (XpTheme.NAME.equals(value)) return XP;
            if ("Augustus Latest".equals(value)) return LATEST;
            return "N an o".equals(value) ? NANO : valueOf(value.toUpperCase(java.util.Locale.ROOT));
        }
    }

    public static final int TEXT = 0xffedf6fa;
    public static final int MUTED = 0xffa7bdc8;

    /** One face per GUI scale, each rasterized at that scale so its pixels are not resampled. */
    private static final FontDescription[] MENU_FONTS = java.util.stream.IntStream.rangeClosed(1, 6)
            .mapToObj(scale -> new FontDescription.Resource(Identifier.fromNamespaceAndPath("vibe", "menu_" + scale)))
            .toArray(FontDescription[]::new);

    private Glass() { }

    /** Offset that puts the seven pixel capitals of Minecraft's own font in the middle of a row. */
    public static int capTop(int height) { return Math.max(0, (height - 7) / 2); }

    /** Vibe surface: dark ink with a fine rim that runs from violet to cyan. A custom accent keeps a plain rim. */
    public static void vibe(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int radius, int fill, int accent, int rim) {
        round(graphics, x, y, w, h, radius, fill);
        if (rim > 0) LegacyMenuPaint.outlineGradient(graphics, x + .5f, y + .5f, w - 1, h - 1, Math.max(0, radius - .5f), 1,
                alpha(accent, rim), alpha(accent == Theme.VIBE.accent ? 0xff4fd6e6 : accent, rim));
    }

    public static int activeAccent(Theme theme) {
        if (theme == Theme.LAVALAMP) return MenuBackdrops.lavaAccent();
        if (theme != Theme.BREEZE) return theme.accent;
        return dev.vibe.ui.clickgui.BreezePalette.from(dev.vibe.fabric.VibeFabric.MODULES.breezePalette.value()).accent;
    }

    public static void buttonFace(GuiGraphicsExtractor graphics, Font font, Theme theme, int x, int y, int width, int height,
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
                LegacyMenuFont.BODY.aligned(graphics, value, x + 12 + inset, y + height / 2f - 6.5f, color);
                LegacyMenuFont.SMALL.aligned(graphics, subtitle, x + 12 + inset, y + height / 2f + 7.5f, MUTED);
            }
            return;
        }
        if (theme == Theme.WIIMENU) {
            Wii.button(graphics, x, y, width, height, primary, active ? hover : 0, active);
            int color = active ? Wii.INK : 0xffa9adb3;
            var face = Wii.BODY;
            // A low button has no room for a second line.
            if (detail.isEmpty() || height < 21) face.centered(graphics, face.fit(label, width - inset - 8), x + inset, y, width - inset, height, color);
            else {
                face.aligned(graphics, face.fit(label, width - 24 - inset), x + 12 + inset, y + height / 2f - 5.5f, color);
                Wii.SMALL.aligned(graphics, Wii.SMALL.fit(detail, width - 24 - inset), x + 12 + inset, y + height / 2f + 5.5f, Wii.SOFT);
            }
            return;
        }
        if (theme == Theme.METRO) {
            Metro.button(graphics, x, y, width, height, primary, active ? hover : 0, active);
            int color = active ? TEXT : MUTED;
            var face = LegacyMenuFont.SMALL;
            // A low button has no room for a second line.
            if (detail.isEmpty() || height < 21) face.centered(graphics, face.fit(label, width - inset - 8), x + inset, y, width - inset, height, color);
            else {
                face.aligned(graphics, face.fit(label, width - 24 - inset), x + 12 + inset, y + height / 2f - 5.5f, color);
                LegacyMenuFont.COMPACT.aligned(graphics, LegacyMenuFont.COMPACT.fit(detail, width - 24 - inset), x + 12 + inset, y + height / 2f + 5.5f, 0xffc8c8c8);
            }
            return;
        }
        if (theme == Theme.LUNA) {
            XpTheme.menuButton(graphics, x, y, width, height, hover > .5f, primary, active);
            int color = active ? 0xffffffff : 0xff93a8cc;
            if (detail.isEmpty()) XpTheme.MENU.centered(graphics, XpTheme.MENU.fit(label, width - inset - 6), x + inset, y, width - inset, height, color);
            else {
                XpTheme.MENU.aligned(graphics, XpTheme.MENU.fit(label, width - 24 - inset), x + 12 + inset, y + height / 2f - 5.5f, color);
                XpTheme.TEXT.aligned(graphics, XpTheme.TEXT.fit(detail, width - 24 - inset), x + 12 + inset, y + height / 2f + 5.5f, 0xffd6e4ff);
            }
            return;
        }
        int accent = active ? (primary ? 160 : 62) + (int)(hover * 80) : 26;
        if (theme == Theme.VIBE) vibe(graphics, x, y, width, height, theme.radius,
                ClickThemeDesign.mix(theme.control, base, active ? Math.max(primary ? .3f : 0, hover * .24f) : 0), base, accent);
        else {
            round(graphics, x, y, width, height, theme.radius, alpha(base, accent));
            round(graphics, x + 1, y + 1, width - 2, height - 2, theme.radius - 1, MenuMode.surface(theme.control));
        }
        if (theme == Theme.LAVALAMP || theme == Theme.LIQUIDGLASS) {
            graphics.fillGradient(x + 4, y + height / 3, x + width - 4, y + height - 2,
                    alpha(base, 0), alpha(base, 36 + (int)(hover * 110)));
            graphics.fillGradient(x + 5, y + 2, x + width - 5, y + Math.max(6, height / 3), 0x33ffffff, 0x00ffffff);
            if (hover > .1f && width > 30) {
                graphics.fillGradient(x + 6, y + height - 5, x + width - 6, y + height - 2,
                        alpha(base, 0), alpha(base, (int)(hover * 95)));
            }
        }
        var face = LegacyMenuFont.MENU;
        if (detail.isEmpty()) face.centered(graphics, face.fit(label, width - inset - 8), x + inset, y, width - inset, height, active ? TEXT : MUTED);
        else {
            face.aligned(graphics, face.fit(label, width - 24 - inset), x + 12 + inset, y + height / 2f - 5.5f, active ? TEXT : MUTED);
            face.aligned(graphics, face.fit(detail, width - 24 - inset), x + 12 + inset, y + height / 2f + 5.5f, MUTED);
        }
    }

    public static Component label(String value) {
        int scale = Math.clamp((int)Minecraft.getInstance().getWindow().getGuiScale(), 1, MENU_FONTS.length);
        return Component.literal(value).withStyle(style -> style.withFont(MENU_FONTS[scale - 1]));
    }

    public static Component fit(Font font, String value, int width) {
        Component text = label(value);
        if (font.width(text) <= width) return text;
        return label(font.substrByWidth(text, Math.max(0, width - font.width(label("…")))).getString(value.length()) + "…");
    }

    public static void text(GuiGraphicsExtractor graphics, String value, int x, int y, int color) {
        LegacyMenuFont.SMALL.draw(graphics, value, x, y, color);
    }

    public static void field(GuiGraphicsExtractor graphics, Theme theme, int x, int y, int width, int height, boolean focused) {
        if (theme == Theme.LAVALAMP) {
            LegacyMenuPaint.glass(graphics, x, y, width, height, activeAccent(theme), false, focused ? .65f : 0f);
            return;
        }
        if (theme == Theme.VIBE) {
            vibe(graphics, x, y, width, height, theme.radius, theme.control, theme.accent, focused ? 210 : 70);
            return;
        }
        if (theme == Theme.WIIMENU) {
            Wii.field(graphics, x, y, width, height, focused);
            return;
        }
        if (theme == Theme.METRO) {
            graphics.fill(x, y, x + width, y + height, theme.control);
            Metro.border(graphics, x, y, width, height, focused ? theme.accent : 0x50ffffff);
            return;
        }
        if (theme == Theme.LUNA) {
            graphics.fill(x, y, x + width, y + height, focused ? 0xfff8b636 : 0xff5f86c4);
            graphics.fill(x + 1, y + 1, x + width - 1, y + height - 1, theme.control);
            return;
        }
        round(graphics, x, y, width, height, theme.radius, alpha(activeAccent(theme), focused ? 180 : 85));
        round(graphics, x + 1, y + 1, width - 2, height - 2, theme.radius - 1, MenuMode.surface(theme.control));
    }

    /** A row or button face in the menu theme; accent only tints the lava look's highlight. */
    public static void surface(GuiGraphicsExtractor graphics, int x, int y, int width, int height, int accent, boolean primary, float hover) {
        Theme theme = MenuBackdrops.screenTheme();
        if (theme == Theme.LAVALAMP) LegacyMenuPaint.glass(graphics, x, y, width, height, accent, primary, hover);
        else field(graphics, theme, x, y, width, height, primary || hover > .5f);
    }

    /** Floating window in the current look. Lava keeps its live glass. */
    public static void window(GuiGraphicsExtractor graphics, int x, int y, int width, int height, int radius, float opacity, int seed) {
        Theme theme = MenuBackdrops.screenTheme();
        if (theme == Theme.LAVALAMP) LegacyMenuPaint.hudGlass(graphics, x, y, width, height, radius, MenuBackdrops.lavaAccent(), opacity, true, seed);
        else panel(graphics, theme, x, y, width, height);
    }

    public static void panel(GuiGraphicsExtractor graphics, Theme theme, int x, int y, int width, int height) {
        if (theme == Theme.LAVALAMP) {
            LegacyMenuPaint.glass(graphics, x, y, width, height, activeAccent(theme), true, 0);
            return;
        }
        if (theme == Theme.VIBE) {
            for (int i = 4; i > 0; i--) round(graphics, x - i, y - i + 2, width + 2 * i, height + 2 * i, 10 + i, 0x14000000);
            vibe(graphics, x, y, width, height, 10, theme.canvas, theme.accent, 150);
            return;
        }
        if (theme == Theme.WIIMENU) {
            Wii.panel(graphics, x, y, width, height);
            return;
        }
        if (theme == Theme.METRO) {
            graphics.fill(x, y, x + width, y + height, theme.canvas);
            graphics.fill(x, y, x + width, y + 2, theme.accent);
            return;
        }
        if (theme == Theme.LUNA) {
            XpTheme.menuPanel(graphics, x, y, width, height);
            return;
        }
        round(graphics, x, y, width, height, theme.radius, alpha(activeAccent(theme), 92));
        round(graphics, x + 1, y + 1, width - 2, height - 2, theme.radius - 1, MenuMode.surface(theme.canvas));
        if (theme == Theme.SKEET) {
            graphics.fillGradient(x + 2, y + 2, x + width / 2, y + 3, 0xff64bcc8, 0xffab7db3);
            graphics.fillGradient(x + width / 2, y + 2, x + width - 2, y + 3, 0xffab7db3, 0xffb7ce72);
        }
    }

    public static void round(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int r, int color) {
        // Themes with a radius of one use square corners.
        if (r <= 1 && !(w == h && r * 2 >= w && w > 1)) graphics.fill(x, y, x + w, y + h, color);
        else LegacyMenuPaint.espBox(graphics, x, y, w, h, Math.min(r, Math.min(w, h) * .5f), 0, 0, color);
    }

    public static void roundOutline(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int radius, float thickness, int color) {
        if (w <= 0 || h <= 0) return;
        // The shader centres its stroke on the edge. Move it inside the bounds.
        float stroke = Math.clamp(Math.round(thickness * 4) / 4f, .25f, Math.min(w, h) * .5f);
        LegacyMenuPaint.espBox(graphics, x + stroke / 2, y + stroke / 2, w - stroke, h - stroke,
                Math.max(0, Math.min(radius, Math.min(w, h) * .5f) - stroke / 2), stroke, 0, color);
    }

    public static int alpha(int color, int alpha) { return (color & 0x00ffffff) | (alpha << 24); }

    public static class Control extends AbstractButton {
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
            paint(graphics, getX(), getY(), width, height);
        }

        final void paint(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
            long now = System.nanoTime();
            float frame = Math.min(.05f, (now - previousFrame) / 1e9f);
            previousFrame = now;
            hover += ((active && (isHovered() || isFocused()) ? 1 : 0) - hover) * (float)(1 - Math.exp(-frame * 22));
            String label = title == null ? getMessage().getString() : title;
            if (compactFace != null && theme == Theme.LAVALAMP && detail.isEmpty()) {
                LegacyMenuPaint.glass(graphics, x, y, width, height, activeAccent(theme), false,
                        active ? Math.max(emphasis ? .28f : 0f, hover) : 0f);
                compactFace.centered(graphics, compactFace.fit(label, width - 5), x, y, width, height, active ? TEXT : MUTED);
            } else buttonFace(graphics, Minecraft.getInstance().font, theme, x, y, width, height,
                    label, detail, inset, hover, emphasis, active);
        }

        @Override protected void updateWidgetNarration(NarrationElementOutput output) { defaultButtonNarrationText(output); }
    }
}
