package dev.vibe.fabric.screen;

import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleUnaryOperator;

/** Graph coordinates and bounded adaptive tessellation, independent of GUI scale. */
final class CalcGraph {
    record Segment(double x1, double y1, double x2, double y2) { }
    double centerX, centerY, units = .05;
    static String expression(String text) {
        return text.strip().replaceFirst("(?i)^\\s*(?:y|[a-z]\\(x\\))\\s*=", "")
                .replace("²", "^2").replace("³", "^3")
                .replaceAll("(?i)(?<=[0-9)])(?=x\\b|pi\\b|\\(|[a-z]+\\()", "*")
                .replaceAll("(?i)\\bx(?=\\()", "x*");
    }
    double worldX(double pixel, int width) { return centerX + (pixel - width * .5) * units; }
    double worldY(double pixel, int height) { return centerY - (pixel - height * .5) * units; }
    double pixelX(double x, int width) { return width * .5 + (x - centerX) / units; }
    double pixelY(double y, int height) { return height * .5 - (y - centerY) / units; }
    void pan(double dx, double dy) { centerX -= dx * units; centerY += dy * units; }
    void reset() { centerX = centerY = 0; units = .05; }
    void zoom(double factor, double px, double py, int width, int height) {
        double anchorX = worldX(px, width), anchorY = worldY(py, height);
        units = Math.clamp(units * factor, 1e-7, 1e7);
        centerX = anchorX - (px - width * .5) * units;
        centerY = anchorY + (py - height * .5) * units;
    }
    double gridStep() {
        double raw = units * 60, power = Math.pow(10, Math.floor(Math.log10(raw))), fraction = raw / power;
        return power * (fraction < 1.5 ? 1 : fraction < 3.5 ? 2 : fraction < 7.5 ? 5 : 10);
    }

    List<Segment> sample(DoubleUnaryOperator function, int width, int height) {
        var output = new ArrayList<Segment>();
        double previous = value(function, worldX(0, width));
        for (int x = 0; x < width; x += 4) {
            int end = Math.min(width, x + 4);
            double next = value(function, worldX(end, width));
            subdivide(function, x, previous, end, next, width, height, 0, output);
            previous = next;
        }
        return List.copyOf(output);
    }

    private void subdivide(DoubleUnaryOperator fn, double x1, double a, double x2, double b,
                           int w, int h, int depth, List<Segment> out) {
        if (out.size() >= 12000) return;
        double midX = (x1 + x2) * .5, mid = value(fn, worldX(midX, w));
        boolean finite = Double.isFinite(a) && Double.isFinite(b) && Double.isFinite(mid);
        double error = finite ? Math.abs(mid - (a + b) * .5) / units : Double.POSITIVE_INFINITY;
        if (depth < 8 && (!finite || error > .35)) {
            if (!Double.isFinite(a) && !Double.isFinite(b) && !Double.isFinite(mid) && depth >= 3) return;
            subdivide(fn, x1, a, midX, mid, w, h, depth + 1, out);
            subdivide(fn, midX, mid, x2, b, w, h, depth + 1, out);
        } else if (finite && error < 2) {
            double y1 = pixelY(a, h), y2 = pixelY(b, h);
            if (Math.max(y1, y2) < 0 || Math.min(y1, y2) > h) return;
            // Clip the line before rendering: poles must never become a line across the viewport.
            double t0 = 0, t1 = 1, delta = y2 - y1;
            if (Math.abs(delta) > 1e-12) {
                double enter = (0 - y1) / delta, exit = (h - y1) / delta;
                t0 = Math.max(0, Math.min(enter, exit));
                t1 = Math.min(1, Math.max(enter, exit));
            }
            if (t0 <= t1) out.add(new Segment(x1 + (x2 - x1) * t0, y1 + delta * t0,
                    x1 + (x2 - x1) * t1, y1 + delta * t1));
        }
    }

    static double value(DoubleUnaryOperator fn, double x) {
        try { return fn.applyAsDouble(x); }
        catch (ArithmeticException | IllegalArgumentException invalid) { return Double.NaN; }
    }
}
