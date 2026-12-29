package dev.vibe.fabric.screen;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.time.LocalDateTime;
import java.time.chrono.IsoChronology;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.FormatStyle;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** Rounded channels, the silver bar and the grey lettering of the Wii menu, shared by the menus, the ClickGUI and the HUD. */
public final class Wii {
    static final String NAME = "Wii";
    static final int CYAN = 0xff34beed, INK = 0xff55585e, SOFT = 0xff8a8d94, RIM = 0xffb4b7bc, PAPER = 0xffffffff;
    static final int BLUE = 0xff1b7fe0, SKY = 0xff3fb8e6, GREEN = 0xff2f9a2f, TEAL = 0xff1fa7a0, ORANGE = 0xffe8862e,
            RED = 0xffd8475a, VIOLET = 0xff7a63cf, PINK = 0xffcf5f9f, SLATE = 0xff454b55;
    static final LegacyMenuFont TITLE = face(20), LARGE = face(14), BODY = face(10), SMALL = face(9), TINY = face(8);

    private static final Map<Integer, Integer> COLORS = Map.of(Metro.TEAL, TEAL, Metro.BLUE, SKY, Metro.GREEN, GREEN,
            Metro.PURPLE, PINK, Metro.INDIGO, VIOLET, Metro.ORANGE, ORANGE, Metro.CRIMSON, RED, Metro.NAVY, BLUE, Metro.DARK, SLATE);
    private static final boolean HALF_DAY = DateTimeFormatterBuilder.getLocalizedDateTimePattern(null, FormatStyle.SHORT,
            IsoChronology.INSTANCE, Locale.getDefault()).contains("a");
    private static final DateTimeFormatter CLOCK_12 = DateTimeFormatter.ofPattern("h:mm a", Locale.US), CLOCK_24 = DateTimeFormatter.ofPattern("H:mm"),
            DATE = DateTimeFormatter.ofPattern(HALF_DAY ? "EEE M/d" : "EEE d.M.", Locale.US);
    /** Segments of 0 to 9, from the top clockwise, the middle one last. */
    private static final int[] DIGITS = {0x3f, 0x06, 0x5b, 0x4f, 0x66, 0x6d, 0x7d, 0x07, 0x7f, 0x6f};
    private static final Map<String, Picture> PICTURES = new HashMap<>();
    private static boolean ink;

    private record Picture(int w, int h, int scale, Identifier texture) { }

    private Wii() { }

    private static LegacyMenuFont face(int size) { return LegacyMenuFont.asset("font/nunito-semibold.ttf", size); }

    static boolean on(HudLayout.Element element) { return NAME.equals(element.theme()); }

    /** The channel colour that stands in for one of the Windows 8 tile colours. */
    static int color(int tile) { return COLORS.getOrDefault(tile, tile); }

    // Lettering

    /** Menus print light text everywhere. On the white panels of this look it has to be dark. */
    public static void lettering(Screen screen, Runnable draw) {
        boolean before = ink, lit = MenuMode.enter(screen);
        ink = MenuBackdrops.screenTheme() == Glass.Theme.WIIMENU && (screen.getClass().getName().startsWith("dev.vibe.") || VoiceMenus.active(screen)
                || MenuForms.themed(screen) && MenuForms.form(screen))
                && !(screen instanceof ClickGui || dark(screen));
        try { draw.run(); } finally {
            ink = before;
            MenuMode.set(lit);
        }
    }

    /** Containers, the chat and the HUD editors keep light text, so controls on them stay dark. */
    static boolean dark(Screen screen) {
        return screen instanceof AbstractContainerScreen<?> || screen instanceof ChatScreen || screen instanceof HudEditor
                || screen instanceof PreviewHudEditor || screen instanceof FullHudEditor || screen instanceof HudPresetScreen;
    }

    static void plain(Runnable draw) {
        boolean before = ink, lit = MenuMode.set(false);
        ink = false;
        try { draw.run(); } finally {
            ink = before;
            MenuMode.set(lit);
        }
    }

    public static boolean inked() { return ink || MenuMode.amount() > .5f; }

    public static int ink(int color) {
        if (!ink) return MenuMode.ink(color);
        int r = color >> 16 & 255, g = color >> 8 & 255, b = color & 255;
        int high = Math.max(r, Math.max(g, b)), low = Math.min(r, Math.min(g, b));
        float light = (.3f * r + .59f * g + .11f * b) / 255f;
        if (light < .5f) return color;
        // White becomes the darkest grey, softer greys stay a little lighter than it.
        if (high - low < 48) return color & 0xff000000 | ClickThemeDesign.mix(0xff9a9da4, 0xff4b4e54, Math.clamp((light - .5f) / .42f, 0, 1)) & 0xffffff;
        float dim = .44f / light;
        return color & 0xff000000 | (int)(r * dim) << 16 | (int)(g * dim) << 8 | (int)(b * dim);
    }

    // Channels

    static int radius(int w, int h) { return Math.clamp(Math.min(w, h) / 6, 3, 9); }

    /** A coloured channel: lit from the upper left, with fine scan lines and a grey rim. */
    static void channel(GuiGraphicsExtractor g, int x, int y, int w, int h, int color, float opacity) {
        if (w <= 2 || h <= 2 || opacity <= 0) return;
        String name = "channel_" + Integer.toHexString(color);
        XpSkin.draw(g, name, x, y, w, h, 14, HudPrimitives.alpha(0xffffffff, opacity), (pen, pw, ph) -> {
            int r = 2 * radius(w, h);
            var body = new RoundRectangle2D.Float(1, 1, pw - 2, ph - 2, 2 * r, 2 * r);
            pen.setPaint(XpSkin.vertical(0, ph, 0, ClickThemeDesign.mix(color, 0xffffffff, .24f) & 0xffffff, 45, color & 0xffffff,
                    100, ClickThemeDesign.mix(color, 0xff000000, .26f) & 0xffffff));
            pen.fill(body);
            var clip = pen.getClip();
            pen.clip(body);
            pen.setColor(new Color(255, 255, 255, 14));
            for (int row = 0; row < ph; row += 4) pen.fillRect(0, row, pw, 2);
            pen.setClip(clip);
            rim(pen, pw, ph, r, 0xb4b7bc);
        });
    }

    /** An unlit white channel. */
    static void paper(GuiGraphicsExtractor g, int x, int y, int w, int h, float opacity) {
        if (w <= 2 || h <= 2 || opacity <= 0) return;
        XpSkin.draw(g, "paper", x, y, w, h, 14, HudPrimitives.alpha(0xffffffff, opacity), (pen, pw, ph) -> {
            int r = 2 * radius(w, h);
            pen.setPaint(XpSkin.vertical(0, ph, 0, 0xffffff, 55, 0xfdfdfe, 56, 0xf2f3f5, 100, 0xe9ebee));
            pen.fill(new RoundRectangle2D.Float(1, 1, pw - 2, ph - 2, 2 * r, 2 * r));
            rim(pen, pw, ph, r, 0xb4b7bc);
        });
    }

    private static void rim(Graphics2D pen, int w, int h, int r, int color) {
        pen.setStroke(new BasicStroke(2.4f));
        pen.setColor(new Color(color));
        pen.draw(new RoundRectangle2D.Float(1.2f, 1.2f, w - 2.4f, h - 2.4f, 2 * r, 2 * r));
    }

    /** The cyan ring around whatever the pointer is on. */
    static void focus(GuiGraphicsExtractor g, int x, int y, int w, int h, float amount) {
        if (amount < .02f) return;
        int r = radius(w, h);
        LegacyMenuPaint.espBox(g, x - 1.5f, y - 1.5f, w + 3, h + 3, r + 2, 4, 0, HudPrimitives.alpha(0x5534beed, amount));
        LegacyMenuPaint.espBox(g, x, y, w, h, r, 2, 0, HudPrimitives.alpha(CYAN, amount));
    }

    static void hud(GuiGraphicsExtractor g, HudLayout.Element element, int accent, int x, int y, int w, int h, float opacity) {
        channel(g, x, y, w, h, color(Metro.color(element, accent)), opacity * .95f);
    }

    // Controls

    /** White pill with a cyan rim, like Yes and No in the Wii settings. */
    static void button(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean primary, float hover, boolean active) {
        String name = "pill" + (primary ? "_primary" : "") + (active ? "" : "_off");
        XpSkin.draw(g, name, x, y, w, h, 14, -1, (pen, pw, ph) -> {
            int r = Math.min(ph / 2, 24);
            var body = new RoundRectangle2D.Float(1.5f, 1.5f, pw - 3, ph - 3, 2 * r, 2 * r);
            pen.setPaint(!active ? new Color(0xeceded) : primary ? XpSkin.vertical(0, ph, 0, 0xffffff, 50, 0xdff4fd, 100, 0xb9e6f8)
                    : XpSkin.vertical(0, ph, 0, 0xffffff, 55, 0xfafbfc, 100, 0xe4e7eb));
            pen.fill(body);
            pen.setStroke(new BasicStroke(3));
            pen.setColor(new Color(active ? 0x34beed : 0xc9ccd0));
            pen.draw(body);
        });
        if (hover > .02f) LegacyMenuPaint.espBox(g, x - 1, y - 1, w + 2, h + 2, Math.min(h / 2, 12) + 1, 3, 0, HudPrimitives.alpha(0x8834beed, hover));
    }

    static void field(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean focused) {
        int r = Math.min(h / 2, 6);
        Glass.round(g, x, y, w, h, r, 0xfffbfcfd);
        Glass.roundOutline(g, x, y, w, h, r, focused ? 1.75f : 1, focused ? CYAN : 0xffc3c7cc);
    }

    static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        for (int i = 3; i > 0; i--) Glass.round(g, x - i, y - i + 1, w + 2 * i, h + 2 * i, 10 + i, 0x0c30353c);
        Glass.round(g, x, y, w, h, 10, 0xffeff0f2);
        Glass.roundOutline(g, x, y, w, h, 10, 1.75f, CYAN);
    }

    /** Pale slots, a little deeper than the panel, so white item counts stay readable. */
    static void slot(GuiGraphicsExtractor g, int x, int y, int size) {
        Glass.round(g, x, y, size, size, 3, 0xffaeb5be);
        Glass.round(g, x + 1, y + 1, size - 2, size - 2, 2, 0xffc6ccd3);
    }

    /** The silver bar rises out of the lower screen edge and carries the slots. */
    static void hotbar(GuiGraphicsExtractor g, int y, int w, int h) {
        int side = 34, below = 10;
        picture(g, "hotbar", -side, y - 2, w + 2 * side, h + below, -1, (pen, pw, ph) -> {
            float shoulder = 2 * side;
            var edge = new Path2D.Float();
            edge.moveTo(0, ph);
            edge.curveTo(shoulder * .55f, ph, shoulder * .4f, 3, shoulder, 3);
            edge.lineTo(pw - shoulder, 3);
            edge.curveTo(pw - shoulder * .4f, 3, pw - shoulder * .55f, ph, pw, ph);
            pen.setPaint(XpSkin.vertical(0, ph, 0, 0xdfe1e6, 100, 0xc3c6ce));
            pen.fill(edge);
            pen.setStroke(new BasicStroke(3));
            pen.setColor(new Color(CYAN));
            pen.draw(edge);
        });
    }

    static void toggle(GuiGraphicsExtractor g, int x, int y, int w, int h, float on) {
        Glass.round(g, x, y, w, h, h / 2, ClickThemeDesign.mix(0xffc9ccd1, CYAN, on));
        int left = x + Math.round((w - h) * on);
        LegacyMenuPaint.espBox(g, left + 1, y + 1, h - 2, h - 2, h / 2f - 1, 0, 0, 0xffffffff);
    }

    /** A lit bar in a rounded groove. */
    static void bar(GuiGraphicsExtractor g, int x, int y, int w, int h, float amount, int color) {
        int r = Math.max(2, h / 2);
        Glass.round(g, x, y, w, h, r, 0xffd3d6da);
        int fill = Math.round(w * Math.clamp(amount, 0f, 1f));
        if (fill < 1) return;
        Glass.round(g, x, y, fill, h, r, color);
        if (h > 4 && fill > 2 * r) Glass.round(g, x + 2, y + 1, fill - 4, Math.max(1, h / 3), 1, 0x60ffffff);
    }

    // The menu itself

    /** Draws a bitmap that covers a fixed spot. A new size replaces the old bitmap. */
    private static void picture(GuiGraphicsExtractor g, String name, int x, int y, int w, int h, int tint, XpSkin.Painter painter) {
        if (w <= 0 || h <= 0) return;
        float projected = (float)Math.hypot(g.pose().m00(), g.pose().m01());
        int scale = Math.clamp(Math.round((float)Minecraft.getInstance().getWindow().getGuiScale() * Math.max(1f, projected)), 1, 8);
        var old = PICTURES.get(name);
        if (old == null || old.w != w || old.h != h || old.scale != scale) {
            if (old != null) Minecraft.getInstance().getTextureManager().release(old.texture);
            var image = new java.awt.image.BufferedImage(w * scale, h * scale, java.awt.image.BufferedImage.TYPE_INT_ARGB);
            var pen = image.createGraphics();
            pen.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
            pen.setRenderingHint(java.awt.RenderingHints.KEY_STROKE_CONTROL, java.awt.RenderingHints.VALUE_STROKE_PURE);
            pen.scale(scale / 2d, scale / 2d);
            painter.paint(pen, w * 2, h * 2);
            pen.dispose();
            old = new Picture(w, h, scale, XpSkin.upload("wii_" + name, image));
            PICTURES.put(name, old);
        }
        g.blit(GuiPipeline.TEXTURED, old.texture, x, y, 0, 0, w, h, w * scale, h * scale, w * scale, h * scale, tint);
    }

    /** Pale grey with the fine horizontal lines of the channel screen. */
    static void background(GuiGraphicsExtractor g, int width, int height, float opacity) {
        g.fillGradient(0, 0, width, height, HudPrimitives.alpha(0xffe4e6e9, opacity), HudPrimitives.alpha(0xfff1f2f4, opacity));
        int line = HudPrimitives.alpha(0x60ffffff, opacity);
        for (int y = 0; y < height; y += 4) g.fill(0, y, width, y + 2, line);
    }

    /** Small copy of the channel screen for the theme list. */
    static void thumbnail(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        Glass.round(g, x, y, w, h, 3, 0xffeceef1);
        int bar = Math.max(4, h / 4), cw = (w - 10) / 4, ch = Math.max(3, (h - bar - 8) / 2);
        int[] colors = {0, SKY, VIOLET, ORANGE, GREEN, 0, BLUE, RED};
        for (int i = 0; i < 8; i++) {
            int cx = x + 5 + i % 4 * cw, cy = y + 4 + i / 4 * (ch + 1);
            Glass.round(g, cx, cy, cw - 2, ch - 1, 2, RIM);
            Glass.round(g, cx + 1, cy + 1, cw - 4, ch - 3, 2, colors[i] == 0 ? PAPER : colors[i]);
        }
        Glass.round(g, x, y + h - bar, w, bar, 2, 0xffc8cad1);
        g.fill(x, y + h - bar, x + w, y + h - bar + 1, CYAN);
    }

    /** Height of the silver bar at the sides. In the middle its edge dips and leaves room for the clock. */
    static int barHeight(int height) { return Math.clamp(height * 27 / 100, 62, 130); }

    static void bar(GuiGraphicsExtractor g, String name, int width, int height, int h) {
        picture(g, name, 0, height - h, width, h, -1, Wii::silver);
    }

    private static void silver(Graphics2D pen, int w, int h) {
        var edge = edge(w, h);
        var body = new Path2D.Float(edge);
        body.lineTo(w, h);
        body.lineTo(0, h);
        body.closePath();
        pen.setPaint(XpSkin.vertical(0, h, 0, 0xb9bcc3, 14, 0xc6c8cf, 55, 0xcfd0d8, 100, 0xd4d5dd));
        pen.fill(body);
        pen.setStroke(new BasicStroke(9));
        pen.setColor(new Color(60, 64, 74, 26));
        pen.translate(0, 7);
        pen.draw(edge);
        pen.translate(0, -7);
        pen.setStroke(new BasicStroke(Math.max(3f, h / 62f)));
        pen.setColor(new Color(CYAN));
        pen.draw(edge);
    }

    private static Path2D.Float edge(int w, int h) {
        float top = 4, low = h * .4f, from = w * .16f, to = w * .34f, middle = (from + to) / 2;
        var edge = new Path2D.Float();
        edge.moveTo(-10, top);
        edge.lineTo(from, top);
        edge.curveTo(middle, top, middle, low, to, low);
        edge.lineTo(w - to, low);
        edge.curveTo(w - middle, low, w - middle, top, w - from, top);
        edge.lineTo(w + 10, top);
        return edge;
    }

    /** The colon blinks with the seconds, as on the console. */
    static void clock(GuiGraphicsExtractor g, float centerX, float centerY, float h, int color) {
        lcd(g, LocalDateTime.now().format(HALF_DAY ? CLOCK_12 : CLOCK_24), centerX, centerY, h, color);
    }

    /** Digits of a pocket calculator. Letters such as PM follow in the small print. */
    static void lcd(GuiGraphicsExtractor g, String time, float centerX, float centerY, float h, int color) {
        float w = h * .56f, step = w + h * .2f, gap = h * .3f;
        var face = h > 24 ? LARGE : h > 14 ? BODY : TINY;
        int letters = 0;
        while (letters < time.length() && !Character.isLetter(time.charAt(letters))) letters++;
        String digits = time.substring(0, letters).strip(), half = time.substring(letters);
        float total = half.isEmpty() ? -h * .2f : face.width(half) + h * .05f;
        for (int i = 0; i < digits.length(); i++) total += Character.isDigit(digits.charAt(i)) ? step : gap;
        float x = centerX - total / 2, y = centerY - h / 2;
        boolean colon = System.currentTimeMillis() / 1000 % 2 == 0;
        for (int i = 0; i < digits.length(); i++) {
            char at = digits.charAt(i);
            if (Character.isDigit(at)) {
                digit(g, at - '0', x, y, h, color);
                x += step;
            } else {
                if (colon) for (float dot : new float[]{.28f, .62f}) box(g, x - h * .02f, y + h * dot, h * .11f, h * .11f, color);
                x += gap;
            }
        }
        if (!half.isEmpty()) face.aligned(g, half, x + h * .05f, y + h * .8f, color);
    }

    private static void digit(GuiGraphicsExtractor g, int digit, float x, float y, float h, int color) {
        float w = h * .56f, t = h * .115f, gap = t * .3f, arm = (h - t) / 2;
        int on = DIGITS[digit];
        if ((on & 1) != 0) box(g, x + t / 2 + gap, y, w - t - 2 * gap, t, color);
        if ((on & 2) != 0) box(g, x + w - t, y + t / 2 + gap, t, arm - 2 * gap, color);
        if ((on & 4) != 0) box(g, x + w - t, y + t / 2 + arm + gap, t, arm - 2 * gap, color);
        if ((on & 8) != 0) box(g, x + t / 2 + gap, y + h - t, w - t - 2 * gap, t, color);
        if ((on & 16) != 0) box(g, x, y + t / 2 + arm + gap, t, arm - 2 * gap, color);
        if ((on & 32) != 0) box(g, x, y + t / 2 + gap, t, arm - 2 * gap, color);
        if ((on & 64) != 0) box(g, x + t / 2 + gap, y + arm, w - t - 2 * gap, t, color);
    }

    private static void box(GuiGraphicsExtractor g, float x, float y, float w, float h, int color) {
        LegacyMenuPaint.espBox(g, x, y, w, h, Math.min(w, h) * .3f, 0, 0, color);
    }

    static String date() { return LocalDateTime.now().format(DATE); }

    /** The round glass buttons in the corners. */
    static void orb(GuiGraphicsExtractor g, int x, int y, int size, float hover) {
        XpSkin.draw(g, "orb", x, y, size, size, size, -1, (pen, w, h) -> {
            pen.setPaint(new Color(70, 74, 84, 34));
            pen.fill(new Ellipse2D.Float(3, 5, w - 4, h - 6));
            pen.setPaint(XpSkin.vertical(0, h, 0, 0xfdfdfd, 45, 0xe3e4e8, 50, 0xd6d8dd, 100, 0xeff0f2));
            pen.fill(new Ellipse2D.Float(3, 3, w - 8, h - 8));
            pen.setStroke(new BasicStroke(Math.max(3, w / 32f)));
            pen.setColor(new Color(CYAN));
            pen.draw(new Ellipse2D.Float(3, 3, w - 8, h - 8));
        });
        if (hover > .02f) LegacyMenuPaint.espBox(g, x, y, size - 1, size - 1, (size - 1) / 2f, 4, 0, HudPrimitives.alpha(0x9034beed, hover));
    }

    /** The blue arrows that turn the page. */
    static void arrow(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean left, boolean hot) {
        XpSkin.draw(g, "arrow" + (left ? "_left" : "") + (hot ? "_hot" : ""), x, y, w, h, w, -1, (pen, pw, ph) -> {
            if (left) {
                pen.translate(pw, 0);
                pen.scale(-1, 1);
            }
            var shape = new Path2D.Float();
            shape.moveTo(3, 3);
            shape.lineTo(pw - 4, ph / 2f);
            shape.lineTo(3, ph - 3);
            shape.quadTo(pw * .28f, ph / 2f, 3, 3);
            shape.closePath();
            pen.setPaint(XpSkin.vertical(0, ph, 0, 0xe6f8ff, 100, hot ? 0x34beed : 0x8fd8f4));
            pen.fill(shape);
            pen.setStroke(new BasicStroke(3, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            pen.setColor(new Color(0x1f9fd2));
            pen.draw(shape);
        });
    }

    /** Name bubble under the channel the pointer is on. */
    static void bubble(GuiGraphicsExtractor g, String text, float centerX, int y, int width) {
        int w = (int)Math.ceil(BODY.width(text)) + 22, x = Math.clamp(Math.round(centerX - w / 2f), 4, Math.max(4, width - w - 4));
        Glass.round(g, x, y + 1, w, 18, 9, 0x30303840);
        Glass.round(g, x, y, w, 18, 9, 0xffffffff);
        Glass.roundOutline(g, x, y, w, 18, 9, 1.5f, CYAN);
        BODY.centered(g, text, x, y, w, 18, INK);
    }

    static float ease(float value, boolean on, long frame) {
        return value + ((on ? 1 : 0) - value) * (float)(1 - Math.exp(-Math.min(.05, (System.nanoTime() - frame) / 1e9) * 18));
    }

    /** A channel with a picture in the middle and its name below. A colour of zero leaves it white. */
    static class Channel extends AbstractButton {
        final String icon;
        final int color;
        private final Runnable action;
        float hover;
        private long frame = System.nanoTime();

        Channel(int x, int y, int w, int h, String label, String icon, int color, Runnable action) {
            super(x, y, w, h, Component.literal(label));
            this.icon = icon;
            this.color = color;
            this.action = action;
        }

        @Override public void onPress(InputWithModifiers input) { action.run(); }
        @Override protected void updateWidgetNarration(NarrationElementOutput output) { defaultButtonNarrationText(output); }

        @Override protected void extractContents(GuiGraphicsExtractor g) {
            hover = ease(hover, active && (isHovered() || isFocused()), frame);
            frame = System.nanoTime();
            int x = getX(), y = getY();
            plain(() -> {
                if (color == 0 || !active) paper(g, x, y, width, height, 1);
                else channel(g, x, y, width, height, color, 1);
                content(g, x, y);
            });
            focus(g, x, y, width, height, hover);
        }

        void content(GuiGraphicsExtractor g, int x, int y) {
            int tint = color == 0 || !active ? SKY : 0xffffffff;
            Metro.icon(g, icon, x + width / 2f, y + height * .4f, Math.round(height * .42f), tint);
            name(g, x, y, tint);
        }

        void name(GuiGraphicsExtractor g, int x, int y, int tint) {
            String text = getMessage().getString();
            int room = width - 10;
            var face = height > 60 && LARGE.width(text) <= room ? LARGE : BODY.width(text) <= room ? BODY : TINY;
            face.centered(g, face.fit(text, room), x + 5, y + height * .7f, room, height * .22f, tint);
        }
    }

    /** A round corner button. */
    static final class Orb extends AbstractButton {
        private final String icon, text;
        private final Runnable action;
        private float hover;
        private long frame = System.nanoTime();

        Orb(int x, int y, int size, String label, String icon, String text, Runnable action) {
            super(x, y, size, size, Component.literal(label));
            this.icon = icon;
            this.text = text;
            this.action = action;
        }

        @Override public void onPress(InputWithModifiers input) { action.run(); }
        @Override protected void updateWidgetNarration(NarrationElementOutput output) { defaultButtonNarrationText(output); }

        @Override protected void extractContents(GuiGraphicsExtractor g) {
            hover = ease(hover, isHovered() || isFocused(), frame);
            frame = System.nanoTime();
            orb(g, getX(), getY(), width, hover);
            float cx = getX() + width / 2f - .5f, cy = getY() + height / 2f - .5f;
            if (icon.isEmpty()) (width > 44 ? LARGE : BODY).centered(g, text, getX(), getY(), width - 1, height - 1, SOFT);
            else {
                Metro.icon(g, icon, cx, cy - (text.isEmpty() ? 0 : height * .08f), Math.round(width * .46f), SOFT);
                if (!text.isEmpty()) TINY.centered(g, text, getX(), getY() + height * .66f, width - 1, height * .2f, SOFT);
            }
        }
    }
}
