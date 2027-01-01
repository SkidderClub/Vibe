package dev.vibe.combat;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** How far a turn has come at each moment. Runs from 0;0 to 1;1 through two free points without overshooting them. */
public final class HandCurve {
    public static final int COUNT = 4;
    public static final String DEFAULTS = "0.47,0.54,0.7,0.9;0.25,0.5,0.45,0.86;0.4,0.17,0.7,0.58;0.25,0.5,0.6,0.76";
    private static final double GAP = .05;
    private final double[] x, y, slope = new double[4];

    public HandCurve(double x1, double y1, double x2, double y2) {
        x1 = Math.clamp(x1, GAP, 1 - 2 * GAP);
        x2 = Math.clamp(x2, x1 + GAP, 1 - GAP);
        x = new double[]{0, x1, x2, 1};
        y = new double[]{0, Math.clamp(y1, 0, 1), Math.clamp(y2, 0, 1), 1};
        double[] rise = new double[3];
        for (int i = 0; i < 3; i++) rise[i] = (y[i + 1] - y[i]) / (x[i + 1] - x[i]);
        // Fritsch and Butland's weights keep the curve monotone between its points.
        for (int i = 1; i < 3; i++) {
            if (rise[i - 1] * rise[i] <= 0) continue;
            double before = x[i] - x[i - 1], after = x[i + 1] - x[i], sum = 3 * (before + after);
            slope[i] = sum / ((2 * after + before) / rise[i - 1] + (after + 2 * before) / rise[i]);
        }
        slope[0] = end(rise[0], slope[1]);
        slope[3] = end(rise[2], slope[2]);
    }

    private static double end(double rise, double next) { return Math.clamp((3 * rise - next) / 2, Math.min(0, 3 * rise), Math.max(0, 3 * rise)); }

    public double px(int point) { return x[point]; }
    public double py(int point) { return y[point]; }

    /** Point 1 or 2 moved somewhere else. */
    public HandCurve move(int point, double toX, double toY) {
        if (point == 1) return new HandCurve(Math.min(toX, x[2] - GAP), toY, x[2], y[2]);
        return new HandCurve(x[1], y[1], Math.max(toX, x[1] + GAP), toY);
    }

    public double at(double t) {
        if (t <= 0) return 0;
        if (t >= 1) return 1;
        int i = t < x[1] ? 0 : t < x[2] ? 1 : 2;
        double w = x[i + 1] - x[i], u = (t - x[i]) / w, v = 1 - u;
        return v * v * (1 + 2 * u) * y[i] + u * v * v * w * slope[i] + u * u * (3 - 2 * u) * y[i + 1] - u * u * v * w * slope[i + 1];
    }

    public static List<HandCurve> parse(String text) {
        var result = new ArrayList<HandCurve>();
        for (String part : (text + ";" + DEFAULTS).split(";")) {
            if (result.size() == COUNT) break;
            HandCurve curve = one(part);
            if (curve == null) curve = one(DEFAULTS.split(";")[result.size()]);
            result.add(curve);
        }
        return result;
    }

    private static HandCurve one(String text) {
        String[] values = text.split(",");
        if (values.length != 4) return null;
        double[] parsed = new double[4];
        try {
            for (int i = 0; i < 4; i++) if (!Double.isFinite(parsed[i] = Double.parseDouble(values[i]))) return null;
        } catch (NumberFormatException invalid) { return null; }
        return new HandCurve(parsed[0], parsed[1], parsed[2], parsed[3]);
    }

    public static String format(List<HandCurve> curves) {
        return String.join(";", curves.stream().map(c -> String.format(Locale.ROOT, "%.3f,%.3f,%.3f,%.3f", c.x[1], c.y[1], c.x[2], c.y[2])).toList());
    }
}
