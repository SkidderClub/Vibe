package dev.vibe.fabric.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.ProgressScreen;
import net.minecraft.client.gui.screens.Screen;

/** The animation while a world or server loads. Every menu theme has its own. */
public final class LoadingView {
    private static final int HEIGHT = 156, ART = 48;
    private static final long OPENING = 850_000_000L;
    private static float shown;
    private static long last, opened;
    private static boolean loading;

    private LoadingView() { }

    /** Screens that keep the menu look although a world may exist already. */
    static boolean covers(Screen screen) {
        return screen instanceof LevelLoadingScreen || screen instanceof ConnectScreen || screen instanceof ProgressScreen
                || screen instanceof GenericMessageScreen;
    }

    private static int width(int screen) { return Math.min(290, screen - 24); }
    private static int top(int height, boolean action) { return Math.max(4, (height - HEIGHT - (action ? 26 : 0)) / 2); }

    /** Puts the cancel button into the card. */
    public static void place(AbstractWidget button, int width, int height) {
        int w = Math.min(150, width(width) - 28);
        button.setRectangle(w, 20, (width - w) / 2, top(height, true) + HEIGHT - 8);
    }

    /** The world or server that is being opened. */
    public static String destination() {
        var client = Minecraft.getInstance();
        if (client.getSingleplayerServer() != null) return client.getSingleplayerServer().getWorldData().getLevelName();
        return client.getCurrentServer() == null ? "" : client.getCurrentServer().name;
    }

    /** A negative progress is unknown and only shows that something is happening. */
    public static void draw(GuiGraphicsExtractor g, int width, int height, String title, String detail, float progress, boolean action) {
        long now = System.nanoTime();
        float seconds = last == 0 ? 1 : (now - last) / 1e9f;
        last = now;
        boolean known = progress >= 0;
        // Loading comes in jumps. A new load starts from the beginning.
        if (seconds > .5f || !known || progress < shown - .5f) shown = Math.max(0, progress);
        else shown += (Math.clamp(progress, 0, 1) - shown) * (1 - (float)Math.exp(-seconds * 9));
        double time = now / 1e9;
        var theme = MenuBackdrops.screenTheme();
        int w = width(width), h = HEIGHT + (action ? 26 : 0), x = (width - w) / 2, y = top(height, action);
        float cx = width / 2f, cy = y + ART;
        String percent = known ? Math.round(shown * 100) + "%" : "";
        String below = detail.isEmpty() ? percent : percent.isEmpty() ? detail : detail + "  ·  " + percent;
        int accent = Glass.activeAccent(theme);

        if (theme == Glass.Theme.LUNA) {
            desktop(g, x, y, w, h, title, below, known, time);
            return;
        }
        if (theme != Glass.Theme.METRO) Glass.panel(g, theme, x, y, w, h);
        LegacyMenuFont heading = LegacyMenuFont.BOLD, small = LegacyMenuFont.SMALL;
        switch (theme) {
            case LAVALAMP -> {
                float level = known ? shown : .36f + .10f * (float)Math.sin(time * 1.3);
                LegacyMenuPaint.worldLamp(g, cx, cy, 31, level, (float)(time % 64), accent);
                HudGhosts.logo(g, Math.round(cx) - 13, Math.round(cy - 13 + (float)Math.sin(time * 2.1) * 2), 26);
            }
            case METRO -> {
                dots(g, cx, cy, time);
                heading = Metro.LARGE;
            }
            case WIIMENU -> {
                pulse(g, cx, cy, time);
                heading = Wii.LARGE;
                small = Wii.SMALL;
                if (known) Wii.bar(g, x + 28, y + 134, w - 56, 7, shown, Wii.CYAN);
            }
            case SKEET -> {
                bars(g, cx, cy, time, accent);
                int left = x + 20, room = w - 40, fill = Math.round((room - 2) * shown);
                g.fill(left, y + 134, left + room, y + 140, 0xff0c0c0c);
                if (known) g.fillGradient(left + 1, y + 135, left + 1 + fill, y + 139, accent, ClickThemeDesign.mix(accent, 0xff000000, .4f));
                else {
                    int size = room / 4, at = Math.round((float)(.5 - .5 * Math.cos(time * 2.4)) * (room - 2 - size));
                    g.fillGradient(left + 1 + at, y + 135, left + 1 + at + size, y + 139, accent, ClickThemeDesign.mix(accent, 0xff000000, .4f));
                }
            }
            default -> {
                LegacyMenuPaint.progressArc(g, cx, cy, 25, 4, 1, false, Glass.alpha(accent, 40));
                g.pose().pushMatrix().translate(cx, cy).rotate(known ? 0 : (float)(time * 4 % (2 * Math.PI)));
                LegacyMenuPaint.progressArc(g, 0, 0, 25, 4, known ? Math.max(.01f, shown) : .28f, false, accent);
                g.pose().popMatrix();
                HudGhosts.logo(g, Math.round(cx) - 12, Math.round(cy) - 12, 24);
            }
        }
        boolean bar = theme == Glass.Theme.WIIMENU && known || theme == Glass.Theme.SKEET;
        int textY = y + (bar ? 92 : 98);
        heading.centered(g, heading.fit(title, w - 24), x, textY, w, 18, Glass.TEXT);
        small.centered(g, small.fit(below, w - 24), x, textY + 19, w, 14, theme == Glass.Theme.METRO ? 0xffd0d0d0 : Glass.MUTED);
    }

    /** The round of dots that Windows 8 shows. */
    private static void dots(GuiGraphicsExtractor g, float cx, float cy, double time) {
        for (int i = 0; i < 6; i++) {
            double t = (time - i * .13) % 4.4 / 4.4;
            if (t < 0 || t > .82) continue;
            // Two turns: every dot hurries over the top and lingers at the bottom.
            double run = t / .82 * 2, turn = Math.floor(run), part = run - turn;
            double angle = (turn + part - .5 + .62 * (.5 - part) * -1 * (1 - Math.pow(Math.abs(2 * part - 1), 2))) * 2 * Math.PI;
            float alpha = (float)Math.min(1, Math.min(t, .82 - t) * 16);
            dot(g, cx + (float)Math.sin(angle) * 24, cy - (float)Math.cos(angle) * 24, 2.6f, Math.round(255 * alpha) << 24 | 0xffffff);
        }
    }

    /** A blue light that runs around, like the disc slot of the Wii. */
    private static void pulse(GuiGraphicsExtractor g, float cx, float cy, double time) {
        for (int i = 0; i < 12; i++) {
            double angle = i / 12.0 * 2 * Math.PI;
            float lit = (float)Math.pow(.5 + .5 * Math.cos(angle - time * 3.4), 3);
            float x = cx + (float)Math.sin(angle) * 25, y = cy - (float)Math.cos(angle) * 25;
            if (lit > .05f) dot(g, x, y, 5.5f, Math.round(70 * lit) << 24 | Wii.CYAN & 0xffffff);
            dot(g, x, y, 2.4f + 1.2f * lit, ClickThemeDesign.mix(0xffd3d6da, Wii.CYAN, lit));
        }
        HudGhosts.logo(g, Math.round(cx) - 12, Math.round(cy) - 12, 24);
    }

    private static void bars(GuiGraphicsExtractor g, float cx, float cy, double time, int accent) {
        int left = Math.round(cx) - 26, bottom = Math.round(cy) + 20;
        for (int i = 0; i < 7; i++) {
            int size = 6 + Math.round((float)(.5 + .5 * Math.sin(time * 4 - i * .7)) * 32);
            g.fillGradient(left + i * 8, bottom - size, left + i * 8 + 4, bottom, accent, ClickThemeDesign.mix(accent, 0xff101010, .65f));
        }
    }

    /** A Windows XP copy dialog. Without a known progress three blocks wander through the bar as they do at boot. */
    private static void desktop(GuiGraphicsExtractor g, int x, int y, int w, int h, String title, String below, boolean known, double time) {
        XpTheme.dialog(g, title, XpIcon.INTERNET, x, y, w, h);
        XpTheme.border(g, x, y + XpTheme.TITLE, w, h - XpTheme.TITLE);
        XpIcon.FOLDER_OPEN.draw(g, x + 28, y + 40, 30);
        XpIcon.DISPLAY.draw(g, x + w - 58, y + 40, 30);
        // Pages fly from the folder to the computer.
        for (int i = 0; i < 3; i++) {
            float t = (float)((time * .55 + i / 3.0) % 1), px = x + 58 + t * (w - 128), py = y + 48 - (float)Math.sin(t * Math.PI) * 18;
            g.pose().pushMatrix().translate(px, py);
            XpIcon.PAGE.draw(g, 0, 0, 14);
            g.pose().popMatrix();
        }
        XpTheme.MENU.draw(g, XpTheme.MENU.fit(title, w - 40), x + 20, y + 84, XpTheme.INK);
        int left = x + 20, top = y + 102, room = w - 40;
        XpTheme.progress(g, left, top, room, 13, known ? shown : 0);
        if (!known) {
            g.enableScissor(left + 2, top + 1, left + room - 2, top + 12);
            int at = left - 18 + (int)(time * 90 % (room + 20)) / 5 * 5;
            for (int i = 0; i < 3; i++) {
                g.fillGradient(at + i * 5, top + 2, at + i * 5 + 4, top + 6, 0xffacedad, 0xff2ed336);
                g.fillGradient(at + i * 5, top + 6, at + i * 5 + 4, top + 11, 0xff2ed336, 0xff7be47f);
            }
            g.disableScissor();
        }
        XpTheme.TEXT.draw(g, XpTheme.TEXT.fit(below, w - 40), x + 20, y + 122, XpTheme.INK);
    }

    private static void dot(GuiGraphicsExtractor g, float x, float y, float radius, int color) {
        LegacyMenuPaint.espBox(g, x - radius, y - radius, 2 * radius, 2 * radius, radius, 0, 0, color);
    }

    /** Opens the menu background over the finished world. Runs once per frame on top of everything. */
    public static void open(GuiGraphicsExtractor graphics) {
        var client = Minecraft.getInstance();
        long now = System.nanoTime();
        if (client.gui.screen() instanceof LevelLoadingScreen) {
            loading = true;
            opened = 0;
            return;
        }
        boolean first = loading;
        if (loading) {
            loading = false;
            opened = client.level != null && client.gui.screen() == null ? now : 0;
        }
        if (opened == 0) return;
        float t = (now - opened) / (float)OPENING;
        if (t >= 1 || client.level == null) opened = 0;
        MenuBackdrops.open(graphics, Math.min(t, 1), first);
    }
}
