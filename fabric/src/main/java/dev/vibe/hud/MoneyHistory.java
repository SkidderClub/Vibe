package dev.vibe.hud;

import java.util.ArrayDeque;
import java.util.Iterator;

/** The balance over time. Only changes are stored, the value stays the same in between. */
public final class MoneyHistory {
    private static final int LIMIT = 4096;
    private record Point(long time, double value) { }
    private final ArrayDeque<Point> points = new ArrayDeque<>();

    public void reset() { points.clear(); }
    public boolean isEmpty() { return points.isEmpty(); }
    public double latest() { return points.isEmpty() ? Double.NaN : points.getLast().value; }
    public long since() { return points.isEmpty() ? 0 : points.getFirst().time; }

    public void add(long time, double value) {
        if (!points.isEmpty() && points.getLast().value == value) return;
        points.addLast(new Point(time, value));
        if (points.size() > LIMIT) points.removeFirst();
    }

    /** The balance at evenly spaced times. Times before the first reading are NaN. */
    public double[] sample(long from, long to, int count) {
        double[] out = new double[count];
        Iterator<Point> next = points.iterator();
        Point ahead = next.hasNext() ? next.next() : null;
        double value = Double.NaN;
        for (int i = 0; i < count; i++) {
            long time = count == 1 ? to : from + (to - from) * i / (count - 1);
            while (ahead != null && ahead.time <= time) {
                value = ahead.value;
                ahead = next.hasNext() ? next.next() : null;
            }
            out[i] = value;
        }
        return out;
    }
}
