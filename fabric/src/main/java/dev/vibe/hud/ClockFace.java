package dev.vibe.hud;

import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Clock drawing shared by the Legacy and Fabric HUDs. */
public final class ClockFace {
    private ClockFace() { }

    public interface Painter {
        void circle(float x, float y, float diameter, int color);
        void line(float x, float y, float toX, float toY, float width, int color);
        void text(String text, float centerX, float top, int color, boolean shadow);
        int textHeight();
    }

    public static String time(ClockSettings s, ZonedDateTime now) {
        return now.format(DateTimeFormatter.ofPattern(s.twelveHour.isEnabled()
                ? (s.seconds.isEnabled() ? "h:mm:ss a" : "h:mm a")
                : (s.seconds.isEnabled() ? "HH:mm:ss" : "HH:mm"), Locale.ROOT));
    }

    public static String date(ZonedDateTime now) {
        return now.format(DateTimeFormatter.ofPattern("EEE, d MMM", Locale.getDefault()));
    }

    public static int height(ClockSettings s) {
        return s.diameter.getInt() + (s.digital.isEnabled() ? 15 : 0) + (s.date.isEnabled() ? 13 : 0);
    }

    public static void draw(ClockSettings s, Painter p, int x, int y, ZonedDateTime now, boolean transparent) {
        int d = s.diameter.getInt();
        float cx = x + d / 2F, cy = y + d / 2F, r = d / 2F;
        if (!transparent) {
            p.circle(x - 2, y + 1, d + 4, s.shadow.getArgb());
            p.circle(x - 1, y - 1, d + 2, s.rim.getArgb());
            p.circle(x, y, d, s.face.getArgb());
        }
        for (int i = 0; i < 60; i++) {
            double a = i * Math.PI / 30;
            boolean hour = i % 5 == 0;
            float out = r - 5, in = out - (hour ? 5 : 2);
            p.line(cx + (float)Math.sin(a) * in, cy - (float)Math.cos(a) * in,
                    cx + (float)Math.sin(a) * out, cy - (float)Math.cos(a) * out,
                    hour ? 1.4F : .6F, hour ? s.marks.getArgb() : s.minorMarks.getArgb());
        }
        if (s.numbers.isEnabled()) for (int n : new int[]{12, 3, 6, 9}) {
            double a = n * Math.PI / 6;
            float nr = r - 17;
            p.text(Integer.toString(n), cx + (float)Math.sin(a) * nr,
                    cy - (float)Math.cos(a) * nr - p.textHeight() / 2F, s.numerals.getArgb(), false);
        }
        double seconds = now.getSecond() + (s.smooth.isEnabled() ? now.getNano() / 1e9 : 0);
        double minutes = now.getMinute() + seconds / 60, hours = now.getHour() % 12 + minutes / 60;
        hand(p, cx, cy, r * .45F, hours * Math.PI / 6, 2.8F, s.hands.getArgb());
        hand(p, cx, cy, r * .67F, minutes * Math.PI / 30, 1.9F, s.minuteHand.getArgb());
        if (s.seconds.isEnabled()) {
            double angle = seconds * Math.PI / 30;
            p.line(cx - (float)Math.sin(angle) * r * .13F, cy + (float)Math.cos(angle) * r * .13F,
                    cx + (float)Math.sin(angle) * r * .76F, cy - (float)Math.cos(angle) * r * .76F,
                    .85F, s.secondHand.getArgb());
        }
        p.circle(cx - 2.3F, cy - 2.3F, 4.6F, s.hub.getArgb());
        int below = y + d + 5;
        if (s.digital.isEnabled()) { p.text(time(s, now), cx, below, s.text.getArgb(), true); below += 13; }
        if (s.date.isEnabled()) p.text(date(now), cx, below, s.dateText.getArgb(), true);
    }

    private static void hand(Painter p, float x, float y, float length, double angle, float width, int color) {
        p.line(x, y, x + (float)Math.sin(angle) * length, y - (float)Math.cos(angle) * length, width, color);
    }
}
