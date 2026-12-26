package dev.vibe.fabric.screen;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Small glossy icons shared by the browser, taskbar and window title bars. */
enum XpIcon {
    BROWSER, FLAG, BACK, NEXT, HOME, FAVORITES, SEARCH, FOLDER, FOLDER_OPEN, PAGE, INTERNET, REFRESH,
    CLOCK, KEYBOARD, CALCULATOR, HEART, SHIELD, SPEAKER, CHART, USER, CHAT, DISPLAY,
    GRASS, GEAR, POWER, INFO, ENABLED, DISABLED;

    void draw(GuiGraphicsExtractor g, int x, int y, int size) { draw(g, x, y, size, -1); }

    void draw(GuiGraphicsExtractor g, int x, int y, int size, int tint) {
        XpSkin.draw(g, "icon_" + name().toLowerCase(Locale.ROOT), x, y, size, size, size, tint, (pen, w, h) -> {
            pen.scale(w / 48d, h / 48d);
            paint(pen);
        });
    }

    private static void gradient(Graphics2D g, int top, int bottom, int y, int end) {
        g.setPaint(new GradientPaint(0, y, new Color(top), 6, end, new Color(bottom)));
    }

    private static void polygon(Graphics2D g, int border, int... points) {
        Polygon p = new Polygon();
        for (int i = 0; i < points.length; i += 2) p.addPoint(points[i], points[i+1]);
        g.fill(p);
        g.setColor(new Color(border));
        g.draw(p);
    }

    private void paint(Graphics2D g) {
        g.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        switch (this) {
            case BROWSER -> {
                Area e = new Area(new Ellipse2D.Float(7, 5, 39, 37));
                e.subtract(new Area(new Ellipse2D.Float(18, 13, 16, 20)));
                e.subtract(new Area(new Rectangle2D.Float(26, 22, 21, 6)));
                e.add(new Area(new Rectangle2D.Float(15, 20, 30, 5)));
                gradient(g, 0xbfefff, 0x0061b0, 5, 25);
                g.fill(e);
                g.setColor(new Color(0x003677));
                g.draw(e);
                g.setClip(e);
                gradient(g, 0x0053b1, 0x6eedff, 23, 42);
                g.fillOval(14, 26, 22, 15);
                g.setClip(null);
                var orbit = new Path2D.Float();
                orbit.moveTo(46, 11);
                orbit.curveTo(50,-15, 1,20, 4,41);
                orbit.curveTo(5,49, 16,45, 23,41);
                orbit.curveTo(13,45, 5,45, 9,35);
                orbit.curveTo(17,17, 47,-7, 46,11);
                gradient(g, 0xffae00, 0xfff99a, 4, 33);
                g.fill(orbit);
                g.setColor(new Color(0xfaa514));
                g.setStroke(new BasicStroke(.8f));
                g.draw(orbit);
            }
            case FLAG -> {
                pane(g, 0, 0, 0xffa585, 0xe23a08);
                pane(g, 1, 0, 0xc9ea6d, 0x5ea30d);
                pane(g, 0, 1, 0xa3cdff, 0x1f55cf);
                pane(g, 1, 1, 0xffe98a, 0xfbae05);
            }
            case BACK, NEXT, REFRESH -> {
                gradient(g, 0xc3fa82, 0x188326, 4, 38);
                g.fillOval(2, 2, 44, 44);
                g.setColor(new Color(0x358238));
                g.drawOval(2, 2, 44, 44);
                if (this == NEXT) { g.translate(48, 0); g.scale(-1, 1); }
                g.setColor(Color.WHITE);
                if (this == REFRESH) {
                    g.setStroke(new BasicStroke(5));
                    g.drawArc(12, 12, 24, 24, 60, 300);
                    g.fillPolygon(new int[]{21,36,32}, new int[]{20,20,7}, 3);
                } else g.fillPolygon(new int[]{9,24,24,38,38,24,24}, new int[]{24,10,19,19,29,29,38}, 7);
            }
            case HOME -> {
                gradient(g, 0xffffe8, 0xf3b24e, 17, 42);
                polygon(g, 0x95502c, 8,23,24,7,40,23,40,43,8,43);
                gradient(g, 0xff9951, 0xb62709, 6, 25);
                polygon(g, 0x9a3618, 2,22,24,3,46,22,42,27,24,12,6,27);
                g.setColor(new Color(0x20539c));
                g.fillRect(19, 27, 11, 16);
            }
            case FAVORITES -> {
                gradient(g, 0xffff9a, 0xff9900, 3, 42);
                polygon(g, 0xd78000, 24,2,31,16,46,18,35,29,38,45,24,37,10,45,13,29,2,18,18,16);
            }
            case SEARCH -> {
                g.setStroke(new BasicStroke(7, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.setColor(new Color(0x154590));
                g.drawLine(18, 28, 5, 43);
                gradient(g, 0xffffff, 0x66b7ee, 3, 30);
                g.fillOval(12, 3, 31, 31);
                g.setStroke(new BasicStroke(3));
                g.setColor(new Color(0x6a685c));
                g.drawOval(12, 3, 31, 31);
            }
            case FOLDER -> {
                gradient(g, 0xfbd76a, 0xd99413, 6, 40);
                polygon(g, 0xb37911, 3,41,3,8,17,8,21,13,44,13,44,41);
                gradient(g, 0xfff8c4, 0xf5c24a, 17, 41);
                polygon(g, 0xc38516, 3,41,3,18,44,18,44,41);
            }
            case FOLDER_OPEN -> {
                gradient(g, 0xffee8e, 0xd99413, 6, 40);
                polygon(g, 0xb37911, 3,40,3,7,18,7,22,12,41,12,41,40);
                gradient(g, 0xfff6b6, 0xf3bb39, 16, 40);
                polygon(g, 0xc38516, 3,40,8,17,46,17,40,40);
            }
            case CLOCK -> {
                gradient(g, 0x9fc6ff, 0x1c4fae, 3, 45);
                g.fillOval(3, 3, 42, 42);
                gradient(g, 0xffffff, 0xdbe8fb, 8, 40);
                g.fillOval(8, 8, 32, 32);
                g.setStroke(new BasicStroke(3.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.setColor(new Color(0x15316b));
                g.drawPolyline(new int[]{24, 24, 32}, new int[]{13, 25, 29}, 3);
            }
            case KEYBOARD -> {
                gradient(g, 0xffffff, 0xb9b6a4, 12, 38);
                g.fillRoundRect(2, 12, 44, 26, 6, 6);
                g.setColor(new Color(0x6d6b5e));
                g.drawRoundRect(2, 12, 44, 26, 6, 6);
                g.setColor(new Color(0x4f6ea5));
                for (int row = 0; row < 2; row++) for (int col = 0; col < 5; col++) g.fillRect(7 + col * 7, 17 + row * 7, 5, 4);
                g.fillRect(13, 31, 22, 4);
            }
            case CALCULATOR -> {
                gradient(g, 0xe9f0fb, 0x8ea6cf, 3, 45);
                g.fillRoundRect(8, 3, 32, 42, 6, 6);
                g.setColor(new Color(0x3a5488));
                g.drawRoundRect(8, 3, 32, 42, 6, 6);
                g.setColor(new Color(0xd6f0b5));
                g.fillRect(13, 8, 22, 9);
                for (int i = 0; i < 9; i++) {
                    g.setColor(new Color(i == 2 ? 0xd8431b : 0x2f4c86));
                    g.fillRect(13 + i % 3 * 8, 21 + i / 3 * 7, 6, 5);
                }
            }
            case HEART -> {
                var p = new Path2D.Float();
                p.moveTo(24, 43);
                p.curveTo(-8, 21, 8, -4, 24, 12);
                p.curveTo(40, -4, 56, 21, 24, 43);
                gradient(g, 0xff8d77, 0xc20d0d, 5, 42);
                g.fill(p);
                g.setColor(new Color(0x7d0808));
                g.draw(p);
            }
            case SHIELD -> {
                var p = new Path2D.Float();
                p.moveTo(24, 3);
                p.quadTo(33, 9, 43, 9);
                p.quadTo(44, 34, 24, 45);
                p.quadTo(4, 34, 5, 9);
                p.quadTo(15, 9, 24, 3);
                gradient(g, 0x9fd0ff, 0x1a4fb4, 3, 45);
                g.fill(p);
                g.setColor(new Color(0x12367e));
                g.draw(p);
            }
            case SPEAKER -> {
                gradient(g, 0xffffff, 0x9a998c, 6, 42);
                polygon(g, 0x55544a, 4,17,13,17,26,6,26,42,13,31,4,31);
                g.setStroke(new BasicStroke(3.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.setColor(new Color(0x2c62c4));
                g.drawArc(20, 15, 16, 18, -55, 110);
                g.drawArc(16, 8, 28, 32, -55, 110);
            }
            case CHART -> {
                gradient(g, 0xffffff, 0xd2e2fa, 4, 44);
                polygon(g, 0x476388, 4,4,44,4,44,44,4,44);
                int[] bars = {0xe23a08, 0x5ea30d, 0x1f55cf}, tops = {24, 12, 18};
                for (int i = 0; i < bars.length; i++) {
                    g.setColor(new Color(bars[i]));
                    g.fillRect(10 + i * 10, tops[i], 8, 39 - tops[i]);
                }
            }
            case USER -> {
                gradient(g, 0x9ed56f, 0x2f7d1c, 26, 46);
                g.fillRoundRect(6, 27, 36, 26, 24, 24);
                gradient(g, 0xffe4c4, 0xe6a56b, 4, 28);
                g.fillOval(13, 4, 22, 24);
                g.setColor(new Color(0x7a4a22));
                g.drawOval(13, 4, 22, 24);
            }
            case CHAT -> {
                gradient(g, 0xffffff, 0xaed0fb, 5, 40);
                polygon(g, 0x2d5aa8, 4,6,44,6,44,33,24,33,13,43,14,33,4,33);
                for (int i = 14; i <= 26; i += 6) g.drawLine(11, i, 37, i);
            }
            case DISPLAY -> {
                gradient(g, 0xf4f2e6, 0xaaa892, 4, 44);
                polygon(g, 0x55544a, 3,5,45,5,45,36,30,36,33,44,15,44,18,36,3,36);
                gradient(g, 0x8cc4ff, 0x1c55c6, 9, 32);
                g.fillRect(8, 10, 32, 21);
            }
            case GRASS -> {
                gradient(g, 0xb4e86a, 0x5fae2c, 3, 24);
                polygon(g, 0x3c7a1c, 24,2,45,13,24,24,3,13);
                gradient(g, 0xa9784a, 0x7a4f2b, 13, 46);
                polygon(g, 0x51321a, 3,13,24,24,24,46,3,35);
                gradient(g, 0x86582f, 0x57371c, 13, 46);
                polygon(g, 0x51321a, 24,24,45,13,45,35,24,46);
                g.setColor(new Color(0x62ad30));
                g.fillPolygon(new int[]{3,24,24,19,15,11,7,3}, new int[]{13,24,31,26,27,21,22,18}, 8);
                g.setColor(new Color(0x4b8f22));
                g.fillPolygon(new int[]{24,45,45,41,36,32,28,24}, new int[]{24,13,19,18,25,23,29,30}, 8);
            }
            case GEAR -> {
                var gear = new Area(new Ellipse2D.Float(9, 9, 30, 30));
                for (int i = 0; i < 8; i++) {
                    var turn = java.awt.geom.AffineTransform.getRotateInstance(i * Math.PI / 4, 24, 24);
                    gear.add(new Area(turn.createTransformedShape(new Rectangle2D.Float(19.5f, 2, 9, 12))));
                }
                gear.subtract(new Area(new Ellipse2D.Float(17, 17, 14, 14)));
                gradient(g, 0xf2f5fb, 0x7f92b8, 3, 45);
                g.fill(gear);
                g.setColor(new Color(0x3d4f78));
                g.draw(gear);
            }
            case POWER -> {
                gradient(g, 0xff9a78, 0xc42a0c, 3, 45);
                g.fillRoundRect(2, 2, 44, 44, 12, 12);
                g.setColor(Color.WHITE);
                g.setStroke(new BasicStroke(2.5f));
                g.drawRoundRect(2, 2, 44, 44, 12, 12);
                g.setStroke(new BasicStroke(5, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.drawArc(12, 13, 24, 24, 125, 290);
                g.drawLine(24, 9, 24, 23);
            }
            case INFO -> {
                gradient(g, 0xffffff, 0xc3d6f5, 3, 42);
                g.fillOval(3, 2, 42, 39);
                g.fillPolygon(new int[]{26, 38, 38}, new int[]{38, 46, 32}, 3);
                g.setColor(new Color(0x7d93b8));
                g.drawArc(3, 2, 42, 39, -28, 326);
                g.drawPolyline(new int[]{27, 38, 38}, new int[]{41, 46, 34}, 3);
                g.setColor(new Color(0x1d4fc4));
                g.fillOval(21, 8, 7, 7);
                g.fillRect(19, 17, 8, 3);
                g.fillRect(22, 17, 5, 16);
                g.fillRect(18, 31, 13, 3);
            }
            case ENABLED, DISABLED -> {
                boolean on = this == ENABLED;
                gradient(g, on ? 0x9be27a : 0xff9a80, on ? 0x1f8a1c : 0xc4200c, 3, 45);
                g.fillOval(3, 3, 42, 42);
                g.setColor(new Color(on ? 0x146312 : 0x8a1305));
                g.drawOval(3, 3, 42, 42);
                g.setColor(Color.WHITE);
                g.setStroke(new BasicStroke(6, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                if (on) g.drawPolyline(new int[]{14, 21, 34}, new int[]{25, 32, 16}, 3);
                else {
                    g.drawLine(16, 16, 32, 32);
                    g.drawLine(32, 16, 16, 32);
                }
            }
            case PAGE -> {
                gradient(g, 0xffffff, 0xbcdcff, 14, 45);
                polygon(g, 0x476388, 7,45,7,3,31,3,41,13,41,45);
                g.drawLine(30, 4, 30, 14);
                g.drawLine(30, 14, 40, 14);
                for (int i = 19; i <= 36; i += 5) g.drawLine(13, i, 34, i);
            }
            case INTERNET -> {
                gradient(g, 0x8cfaff, 0x1556d5, 4, 38);
                g.fillOval(3, 3, 42, 42);
                g.setColor(new Color(0x165ca1));
                g.drawOval(3, 3, 42, 42);
                g.setColor(new Color(0x89d043));
                g.fillPolygon(new int[]{8,20,23,14,16,8}, new int[]{14,6,12,21,25,22}, 6);
                g.fillPolygon(new int[]{17,26,30,20}, new int[]{23,24,29,40}, 4);
                g.fillPolygon(new int[]{31,38,44,37,30,26}, new int[]{7,10,20,24,21,15}, 6);
            }
        }
    }

    /** One quarter of the waving flag. Its rows lean left and its columns follow a single wave. */
    private static void pane(Graphics2D g, int column, int row, int light, int dark) {
        double left = column * .52, right = left + .48, top = row * .53, bottom = top + .47;
        var p = new Path2D.Double();
        for (int i = 0; i <= 12; i++) flagPoint(p, left + (right - left) * i / 12, top, i == 0);
        for (int i = 12; i >= 0; i--) flagPoint(p, left + (right - left) * i / 12, bottom, false);
        p.closePath();
        var bounds = p.getBounds2D();
        g.setPaint(XpSkin.gradient((float)bounds.getMinX(), (float)bounds.getMinY(),
                (float)bounds.getMaxX(), (float)bounds.getMaxY(), 0, light, 55, dark, 100, dark));
        g.fill(p);
    }

    private static void flagPoint(Path2D p, double u, double v, boolean first) {
        double x = 9 + u * 38 - v * 8, y = 8 + v * 33 - 4.6 * Math.sin(u * 2 * Math.PI);
        if (first) p.moveTo(x, y);
        else p.lineTo(x, y);
    }
}
