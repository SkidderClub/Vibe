package dev.vibe.combat;

import java.util.List;
import java.util.Random;

/** Everything that Killaura's Custom rotations can be told. Shares and chances run from 0 to 1, times are milliseconds. */
public record HandProfile(Point point, Shape shape, Mouse mouse, Tracking tracking, Overshoot overshoot, Hand hand) {
    public record Span(double min, double max) {
        double pick(Random random) { return min + random.nextDouble() * (max - min); }
    }

    public record Point(double best, double nearest, double center, double height, double margin, double spread, Span hold, double lead) { }

    /** @param choice "Random", "In Order" or "Blend"
     *  @param pitch  "Same", "Opposite", "Opposite Mix" or "Random"
     *  @param side   "Random", "Left" or "Right" */
    public record Shape(List<HandCurve> curves, String choice, double mirror, String pitch, double bend, String side) { }

    public record Mouse(double dpi, double weight, double friction, Span speed, double error) {
        /** How far the mouse moves on the pad. A step is the smallest turn that the game's sensitivity allows. */
        public double centimetres(double degrees, double step) { return degrees / step / dpi * 2.54; }

        /** The hand speeds up for half of the way and slows down for the other half. */
        public double milliseconds(double degrees, double step, double handSpeed) {
            double push = handSpeed * 1.6 / ((.7 + weight / 350) * (1 + friction * 100 / 300));
            return Math.clamp(2000 * Math.sqrt(centimetres(degrees, step) / push), 30, 1500);
        }
    }

    public record Tracking(double accuracy, Span slipDistance, Span slipTime, double follow, double followDelay, Span reaction,
                           double freeZone, Span correction, double magnet, double jumpCalm, double hitFocus) { }

    public record Overshoot(double chance, Span amount, Span back, double minAngle, boolean stayOnHitbox) { }

    public record Hand(double wander, double wanderSpeed, double shake, double earlyClick, Span earlyClickTime) { }
}
