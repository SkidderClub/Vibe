package dev.vibe.fabric.screen;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.Shape;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Luna window chrome, controls and taskbar, in scaled GUI coordinates. */
final class XpTheme {
    static final String NAME = "Windows XP";
    static final int PAPER = 0xffece9d8, INK = 0xff121212, BLUE = 0xff0055e5, LINK = 0xff003c99;
    static final int TITLE = 14, BORDER = 2, START = 57, TRAY = 49;
    static final LegacyMenuFont TEXT = LegacyMenuFont.desktop("Tahoma", Font.PLAIN, 8);
    static final LegacyMenuFont BOLD = LegacyMenuFont.desktop("Tahoma", Font.BOLD, 8);
    static final LegacyMenuFont SMALL = LegacyMenuFont.desktop("Tahoma", Font.PLAIN, 7);
    static final LegacyMenuFont MENU = LegacyMenuFont.desktop("Tahoma", Font.PLAIN, 10);
    private static final LegacyMenuFont CAPTION = LegacyMenuFont.desktop("Trebuchet MS", Font.BOLD, 8);
    private static final LegacyMenuFont START_TEXT = LegacyMenuFont.desktop("Trebuchet MS", Font.BOLD | Font.ITALIC, 11);
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("h:mm a", Locale.US);

    private XpTheme() { }

    static void bevel(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean inset) {
        int upper = inset ? 0xff858575 : -1, lower = inset ? -1 : 0xffa3a194;
        g.fill(x, y, x + w, y + 1, upper);
        g.fill(x, y, x + 1, y + h, upper);
        g.fill(x + w - 1, y, x + w, y + h, lower);
        g.fill(x, y + h - 1, x + w, y + h, lower);
    }

    /** Fills in Windows XP pixels, which are half a GUI unit. */
    private static void pixels(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        g.pose().pushMatrix().scale(.5f);
        g.fill(x, y, x + w, y + h, color);
        g.pose().popMatrix();
    }

    private static Shape rounded(float x, float y, float w, float h, float radius) {
        return new RoundRectangle2D.Float(x, y, w, h, 2 * radius, 2 * radius);
    }

    private static void ring(Graphics2D pen, float inset, int w, int h, float radius, float stroke, Color color) {
        pen.setStroke(new BasicStroke(stroke));
        pen.setColor(color);
        float middle = inset + stroke / 2;
        pen.draw(rounded(middle, middle, w - 2 * middle, h - 2 * middle, Math.max(0, radius - middle)));
    }

    static void button(GuiGraphicsExtractor g, int x, int y, int w, int h, String label, boolean hot, boolean active) {
        XpSkin.draw(g, "button" + (hot ? "_hot" : "") + (active ? "_active" : ""), x, y, w, h, 4, -1, (pen, pw, ph) -> {
            pen.setPaint(active ? XpSkin.vertical(0, ph, 0, 0xe3edff, 50, 0xb9cff7, 100, 0x92b3ec)
                    : XpSkin.vertical(0, ph, 0, 0xffffff, 80, 0xefeee7, 92, 0xe2dfd3, 100, 0xd3cec0));
            pen.fill(rounded(0, 0, pw, ph, 4));
            if (hot || active) ring(pen, 1, pw, ph, 4, 2, new Color(hot ? 0xf8b636 : 0x7da2e8));
            ring(pen, 0, pw, ph, 4, 1, new Color(0x003c74));
        });
        TEXT.centered(g, TEXT.fit(label, w - 4), x, y, w, h, INK);
    }

    /** Blue taskbar button for menus. The pointer adds the orange rim of XP buttons. */
    static void menuButton(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean hot, boolean primary, boolean active) {
        String name = "menu_button" + (active ? (primary ? "_primary" : "") + (hot ? "_hot" : "") : "_off");
        XpSkin.draw(g, name, x, y, w, h, 4, -1, (pen, pw, ph) -> {
            pen.setPaint(!active ? new Color(0x274a86)
                    : primary ? XpSkin.vertical(0, ph, 0, 0x8dc0ff, 12, 0x4f98fb, 85, 0x3b84f0, 100, 0x2a66cf)
                    : XpSkin.vertical(0, ph, 0, 0x5b8fe0, 12, 0x3166bf, 85, 0x2a5cb2, 100, 0x1f4a96));
            pen.fill(rounded(0, 0, pw, ph, 5));
            if (hot) ring(pen, 1, pw, ph, 5, 2, new Color(0xf8b636));
            ring(pen, 0, pw, ph, 5, 1, new Color(0x0c2a66));
        });
    }

    static void menuPanel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        XpSkin.draw(g, "menu_panel", x, y, w, h, 8, -1, (pen, pw, ph) -> {
            pen.setPaint(XpSkin.vertical(0, 64, 0, 0x2c62b8, 100, 0x17386d));
            pen.fill(rounded(0, 0, pw, ph, 8));
            ring(pen, 3, pw, ph, 8, 1, new Color(0x166aee));
            ring(pen, 0, pw, ph, 8, 3, new Color(0x0855dd));
            ring(pen, 0, pw, ph, 8, 1, new Color(0x001ea0));
        });
    }

    /** Item counts are white, so the slot needs some depth behind them. */
    static void slot(GuiGraphicsExtractor g, int x, int y) {
        g.fill(x - 1, y - 1, x + 17, y + 17, 0xffeef3fc);
        g.fill(x - 1, y - 1, x + 16, y + 16, 0xff5f7cb5);
        g.fillGradient(x, y, x + 16, y + 16, 0xff93aad6, 0xffa9bde3);
    }

    static void check(GuiGraphicsExtractor g, int x, int y, boolean on, boolean hot) {
        XpSkin.draw(g, "check" + (on ? "_on" : "") + (hot ? "_hot" : ""), x, y, 10, 10, 10, -1, (pen, w, h) -> {
            pen.setPaint(XpSkin.gradient(0, 0, w, h, 0, 0xdcdcd7, 60, 0xffffff, 100, 0xffffff));
            pen.fillRect(0, 0, w, h);
            if (hot) ring(pen, 1, w, h, 0, 2, new Color(0xf8b636));
            ring(pen, 0, w, h, 0, 1, new Color(0x1c5180));
            if (!on) return;
            pen.setColor(new Color(0x21a121));
            pen.setStroke(new BasicStroke(3.2f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER));
            pen.drawPolyline(new int[]{5, 9, 16}, new int[]{9, 13, 5}, 3);
        });
    }

    /** The raised arrow at the end of a drop-down list. */
    static void dropButton(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean hot) {
        XpSkin.draw(g, hot ? "drop_hot" : "drop", x, y, w, h, w, -1, (pen, pw, ph) -> {
            pen.setPaint(XpSkin.vertical(0, ph, 0, hot ? 0xf0f6ff : 0xe1eafe, 100, hot ? 0xc3d7fc : 0xaec8f7));
            pen.fill(rounded(0, 0, pw, ph, 3));
            ring(pen, 0, pw, ph, 3, 1, new Color(0xb7caf5));
            pen.setColor(new Color(0x4d6185));
            pen.setStroke(new BasicStroke(3, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER));
            int cx = pw / 2, cy = ph / 2 - 2;
            pen.drawPolyline(new int[]{cx - 5, cx, cx + 5}, new int[]{cy, cy + 5, cy}, 3);
        });
    }

    static void scrollbar(GuiGraphicsExtractor g, int x, int y, int w, int h, int top, int size) {
        g.fill(x, y, x + w, y + h, 0xfff3f3ec);
        pixels(g, 2 * x, 2 * y, 1, 2 * h, 0xffe0dfd3);
        int px = 2 * x, py = 2 * top, pw = 2 * w, ph = 2 * size;
        pixels(g, px + 1, py, pw - 2, ph, 0xff98b0e4);
        pixels(g, px, py + 1, pw, ph - 2, 0xff98b0e4);
        pixels(g, px + 1, py + 1, pw - 2, ph - 2, -1);
        g.pose().pushMatrix().scale(.5f);
        ClickThemeDesign.gradient(g, px + 2, py + 2, pw - 4, ph - 4, 0xffd8e4fe, 0xffb4cbf8);
        g.pose().popMatrix();
        if (ph >= 24) for (int i = -2; i < 2; i++) {
            pixels(g, px + 3, py + ph / 2 + 2 * i, pw - 7, 1, 0xffeef4fe);
            pixels(g, px + 4, py + ph / 2 + 2 * i + 1, pw - 7, 1, 0xff8cb0f8);
        }
    }

    /** The segmented green bar of copy dialogs. */
    static void progress(GuiGraphicsExtractor g, int x, int y, int w, int h, float fraction) {
        XpSkin.draw(g, "progress", x, y, w, h, 3, -1, (pen, pw, ph) -> {
            pen.setPaint(XpSkin.vertical(0, ph, 0, 0xc4c4c0, 35, 0xffffff, 100, 0xffffff));
            pen.fill(rounded(0, 0, pw, ph, 4));
            ring(pen, 0, pw, ph, 4, 1, new Color(0x686868));
        });
        int filled = Math.round((w - 4) * Math.clamp(fraction, 0f, 1f));
        for (int at = 0; at < filled; at += 5) {
            int block = Math.min(4, filled - at), left = x + 2 + at;
            g.fillGradient(left, y + 2, left + block, y + h / 2, 0xffacedad, 0xff2ed336);
            g.fillGradient(left, y + h / 2, left + block, y + h - 2, 0xff2ed336, 0xff7be47f);
        }
    }

    static void title(GuiGraphicsExtractor g, String title, int x, int y, int w, XpIcon icon, boolean browser, boolean maximized) {
        title(g, title, x, y, w, icon, browser, maximized, icon == XpIcon.DISPLAY);
    }

    /** Dialogs only have a close button. */
    private static void title(GuiGraphicsExtractor g, String title, int x, int y, int w, XpIcon icon, boolean browser,
                              boolean maximized, boolean dialog) {
        XpSkin.draw(g, maximized ? "title_flat" : "title", x, y, w, TITLE, 8, -1, (pen, pw, ph) -> {
            pen.setPaint(XpSkin.vertical(0, ph, 0, 0x0058ee, 4, 0x3593ff, 6, 0x288eff, 8, 0x127dff, 10, 0x036ffc, 14, 0x0262ee,
                    20, 0x0057e5, 24, 0x0054e3, 56, 0x0055eb, 66, 0x005bf5, 76, 0x026afe, 86, 0x0062ef, 92, 0x0052d6, 94, 0x0040ab, 100, 0x003092));
            if (maximized) { pen.fillRect(0, 0, pw, ph); return; }
            pen.fill(rounded(0, 0, pw, ph + 16, 8));
            ring(pen, 0, pw, ph + 16, 8, 1, new Color(0x0831d9));
        });
        boolean all = w > 108 && !dialog, close = w >= 48;
        int end = x + w - (browser || all ? 41 : close ? 16 : 4);
        boolean showIcon = browser || CAPTION.width(title) <= end - x - 17 || w > 79;
        if (showIcon) icon.draw(g, x + 3, y + 1, 12);
        int start = x + (showIcon ? 17 : 5);
        String label = CAPTION.fit(title, end - start);
        CAPTION.aligned(g, label, start + .5f, y + 7.5f, 0xff0a1883);
        CAPTION.aligned(g, label, start, y + 7, -1);
        if (!browser) {
            if (all) {
                caption(g, x + w - 39, y + 1, "Minimize", false);
                caption(g, x + w - 26, y + 1, "Maximize", false);
            }
            if (close) caption(g, x + w - 13, y + 1, "Close", false);
        }
    }

    static void caption(GuiGraphicsExtractor g, int x, int y, String name, boolean hot) {
        boolean close = name.equals("Close");
        XpSkin.draw(g, "caption_" + name.toLowerCase(Locale.ROOT) + (hot ? "_hot" : ""), x, y, 12, 12, 12, -1, (pen, w, h) -> {
            pen.translate(1, 1);
            w -= 2;
            h -= 2;
            int[] colors = close ? new int[]{0xcc4600, 0xdc6527, 0xcd7546, 0xffccb2, 0xffffff}
                    : new int[]{0x0054e9, 0x2263d5, 0x4479e4, 0xa3bbec, 0xffffff};
            var shades = new Color[colors.length];
            for (int i = 0; i < colors.length; i++) {
                var color = new Color(colors[i]);
                shades[i] = hot ? new Color(ClickThemeDesign.mix(color.getRGB(), -1, .22f)) : color;
            }
            pen.setPaint(new RadialGradientPaint(w * .9f, h * .9f, w * 1.27f, new float[]{0, .55f, .7f, .9f, 1}, shades));
            pen.fill(rounded(0, 0, w, h, 4));
            ring(pen, 0, w, h, 4, 1.25f, Color.WHITE);
            pen.setColor(Color.WHITE);
            switch (name) {
                case "Minimize" -> pen.fillRect(5, 14, 8, 3);
                case "Maximize" -> frame(pen, 5, 5, 12, 12);
                case "Restore" -> {
                    frame(pen, 8, 4, 10, 9);
                    pen.setPaint(new Color(hot ? 0x5a8ff0 : 0x2f6bdc));
                    pen.fillRect(4, 8, 10, 10);
                    pen.setColor(Color.WHITE);
                    frame(pen, 4, 8, 10, 10);
                }
                default -> {
                    pen.setStroke(new BasicStroke(2.8f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER));
                    pen.drawLine(6, 6, 16, 16);
                    pen.drawLine(16, 6, 6, 16);
                }
            }
        });
    }

    private static void frame(Graphics2D pen, int x, int y, int w, int h) {
        pen.fillRect(x, y, w, 3);
        pen.fillRect(x, y, 1, h);
        pen.fillRect(x + w - 1, y, 1, h);
        pen.fillRect(x, y + h - 1, w, 1);
    }

    /** Side and bottom borders under a title bar, lit from the left. */
    static void border(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        int left = 2 * x, top = 2 * y, right = 2 * (x + w), bottom = 2 * (y + h);
        int[] light = {0xff0831d9, 0xff166aee, 0xff0855dd, 0xff0855dd}, dark = {0xff00138c, 0xff001ea0, 0xff003bda, 0xff0855dd};
        for (int i = 3; i >= 0; i--) pixels(g, left + i, bottom - 1 - i, right - left - 2 * i, 1, dark[i]);
        for (int i = 0; i < 4; i++) {
            pixels(g, left + i, top, 1, bottom - top - i, light[i]);
            pixels(g, right - 1 - i, top, 1, bottom - top - i, dark[i]);
        }
    }

    static void window(GuiGraphicsExtractor g, String name, int x, int y, int width, int height, boolean paper) {
        int w = width + BORDER * 2;
        String label = name.replace("Custom ", "");
        title(g, label, x, y, w, icon(label), false, false);
        border(g, x, y + TITLE, w, height + BORDER);
        g.fill(x + BORDER, y + TITLE, x + BORDER + width, y + TITLE + height, paper ? PAPER : 0xff17386d);
    }

    /** A message box of the given outer size. */
    static void dialog(GuiGraphicsExtractor g, String title, XpIcon icon, int x, int y, int w, int h) {
        title(g, title, x, y, w, icon, false, false, true);
        border(g, x, y + TITLE, w, h - TITLE);
        g.fill(x + BORDER, y + TITLE, x + w - BORDER, y + h - BORDER, PAPER);
    }

    private static XpIcon icon(String name) {
        return switch (name) {
            case "Watermark" -> XpIcon.FLAG;
            case "Coordinates", "Network Graph" -> XpIcon.INTERNET;
            case "Clock", "Match Countdowns", "Session Timeline", "Bar", "Candle" -> XpIcon.CLOCK;
            case "Keystrokes", "CPS", "Keybind List" -> XpIcon.KEYBOARD;
            case "Calculator" -> XpIcon.CALCULATOR;
            case "Health" -> XpIcon.HEART;
            case "Armor" -> XpIcon.SHIELD;
            case "Music", "Now Playing", "Voice Chat" -> XpIcon.SPEAKER;
            case "Motion Graph", "CPS Graph", "Money Graph", "Statistics", "Session Info" -> XpIcon.CHART;
            case "Target HUD", "Stalker", "Tab", "Scoreboard" -> XpIcon.USER;
            case "Chat", "Notifications", "Kill Feed" -> XpIcon.CHAT;
            case "Effects" -> XpIcon.FAVORITES;
            case "Radar" -> XpIcon.SEARCH;
            case "Display Properties" -> XpIcon.DISPLAY;
            case "Inventory", "Item Counter" -> XpIcon.FOLDER_OPEN;
            default -> XpIcon.PAGE;
        };
    }

    static void taskbar(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean hover) {
        XpSkin.draw(g, "taskbar", x, y, w, h, 1, -1, (pen, pw, ph) -> {
            pen.setPaint(XpSkin.vertical(0, ph, 0, 0x1f2f86, 3, 0x3165c4, 6, 0x3682e5, 10, 0x4490e6, 12, 0x3883e5, 15, 0x2b71e0,
                    18, 0x2663da, 20, 0x235bd6, 23, 0x2258d5, 38, 0x2157d6, 54, 0x245ddb, 86, 0x2562df, 89, 0x245fdc, 92, 0x2158d4, 95, 0x1d4ec0, 100, 0x1941a5));
            pen.fillRect(0, 0, pw, ph);
        });
        int tray = x + w - TRAY;
        XpSkin.draw(g, "tray", tray, y, TRAY, h, 3, -1, (pen, pw, ph) -> {
            pen.setPaint(XpSkin.vertical(0, ph, 0, 0x0c59b9, 3, 0x139ee9, 10, 0x18b5f2, 14, 0x139beb, 19, 0x1290e8, 63, 0x0d8dea,
                    81, 0x0d9ff1, 88, 0x0f9eed, 91, 0x119be9, 94, 0x1392e2, 97, 0x137ed7, 100, 0x095bc9));
            pen.fillRect(0, 0, pw, ph);
            pen.setColor(new Color(0x1042af));
            pen.fillRect(0, 0, 1, ph);
            pen.setColor(new Color(0x18bbff));
            pen.fillRect(1, 1, 1, ph - 1);
        });
        int cy = y + h / 2;
        XpIcon.INTERNET.draw(g, tray + 4, cy - 5, 10);
        SMALL.centered(g, CLOCK.format(LocalTime.now()), tray + 14, y, TRAY - 15, h, -1);
        XpSkin.draw(g, hover ? "start_hot" : "start", x, y, START, h, START, -1, (pen, pw, ph) -> {
            // The shade the button throws on the taskbar.
            for (int i = 4; i > 0; i--) {
                pen.setColor(new Color(0, 20, 90, 34));
                pen.fill(startShape(pw - 4 + i, ph));
            }
            int[] stops = {0, 0x2f7d2c, 4, 0x92d08a, 9, 0x74c06c, 18, 0x4aa545, 35, 0x3b9638, 70, 0x3a9a37, 88, 0x3fa33c, 95, 0x2f8a2d, 100, 0x1b5f1b};
            // Each step inward is lighter, which rounds off the bulge.
            for (int i = 0; i < 6; i++) {
                int[] shaded = stops.clone();
                for (int stop = 1; stop < shaded.length; stop += 2) shaded[stop] = ClickThemeDesign.mix(stops[stop], 0x0a460a, (5 - i) * .11f);
                pen.setPaint(XpSkin.vertical(0, ph, shaded));
                pen.fill(startShape(pw - 4 - i, ph));
            }
            if (hover) {
                pen.setColor(new Color(255, 255, 255, 38));
                pen.fill(startShape(pw - 4, ph));
            }
        });
        int flag = Math.min(18, h - 2);
        XpIcon.FLAG.draw(g, x + 4, cy - flag / 2, flag);
        START_TEXT.aligned(g, "start", x + 6 + flag, cy + .5f, 0xff1c5a1c);
        START_TEXT.aligned(g, "start", x + 5.5f + flag, cy, -1);
    }

    /** Flush with the screen on the left, with a bulge on the right. */
    private static Shape startShape(int w, int h) {
        var path = new Path2D.Float();
        path.moveTo(w - 12, 0);
        path.curveTo(w - 3, 0, w, h * .25, w, h * .5);
        path.curveTo(w, h * .78, w - 3, h, w - 8, h);
        path.lineTo(0, h);
        path.lineTo(0, 0);
        path.closePath();
        return path;
    }

    static void task(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean selected) { task(g, x, y, w, h, selected, false); }

    static void task(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean selected, boolean hot) {
        XpSkin.draw(g, selected ? "task_selected" : hot ? "task_hot" : "task", x, y, w, h, 4, -1, (pen, pw, ph) -> {
            var shape = rounded(0, 0, pw, ph, 4);
            pen.setPaint(selected ? XpSkin.vertical(0, ph, 0, 0x163f97, 15, 0x1c4cab, 100, 0x2257bd)
                    : hot ? XpSkin.vertical(0, ph, 0, 0x8dc0ff, 12, 0x62a8ff, 85, 0x4f98fb, 100, 0x3a7ce6)
                    : XpSkin.vertical(0, ph, 0, 0x7db3ff, 12, 0x4a8ffa, 85, 0x3c81f3, 100, 0x2a63cf));
            pen.fill(shape);
            ring(pen, 0, pw, ph, 4, 1, new Color(selected ? 0x0f2f77 : 0x2a5fc9));
        });
    }
}
