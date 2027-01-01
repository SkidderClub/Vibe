package dev.vibe.combat;

import java.util.List;
import java.util.Random;
import org.junit.Test;
import static org.junit.Assert.*;

public class HandAimTest {
    private static final double STEP = .15;
    private static HandProfile.Span span(double a, double b) { return new HandProfile.Span(a, b); }

    /** Shaken, slipping and overshooting: the values that Killaura starts with. */
    private static HandProfile loose() {
        return new HandProfile(new HandProfile.Point(.806, .59, .75, .65, .15, .52, span(400, 723), .8),
                new HandProfile.Shape(HandCurve.parse(HandCurve.DEFAULTS), "Random", 0, "Opposite Mix", .2, "Random"),
                new HandProfile.Mouse(1459, 161, .341, span(180, 249), .697),
                new HandProfile.Tracking(.6, span(.2, .9), span(60, 600), .44, 20, span(10, 40), .37, span(90, 180), .41, .37, .63),
                new HandProfile.Overshoot(.282, span(.282, .301), span(247, 303), 55.9, true),
                new HandProfile.Hand(1, .777, .621, .2, span(60, 300)));
    }

    private static HandProfile steady(double center, double nearest, double height, double follow, double magnet) {
        return new HandProfile(new HandProfile.Point(0, nearest, center, height, 0, 0, span(400, 400), 0),
                new HandProfile.Shape(HandCurve.parse(HandCurve.DEFAULTS).subList(0, 1), "In Order", 0, "Same", 0, "Random"),
                new HandProfile.Mouse(1459, 161, .341, span(200, 200), 0),
                new HandProfile.Tracking(1, span(0, 0), span(60, 60), follow, 0, span(0, 0), 1, span(100, 100), magnet, 0, 0),
                new HandProfile.Overshoot(0, span(0, 0), span(100, 100), 0, true), new HandProfile.Hand(0, 0, 0, 0, span(0, 0)));
    }

    private static HandAim.Scene scene(double x, double z, double moveX) {
        return new HandAim.Scene(0, 1.62, 0, x - .3, 0, z - .3, x + .3, 1.8, z + .3, moveX, 0, 0, false);
    }

    private static boolean onBox(HandAim aim, double x, double z) {
        double yaw = Math.toRadians(aim.yaw()), pitch = Math.toRadians(aim.pitch());
        double dx = -Math.sin(yaw) * Math.cos(pitch), dy = -Math.sin(pitch), dz = Math.cos(yaw) * Math.cos(pitch);
        double low = 0, high = 10;
        double[][] axes = {{0, dx, x - .3, x + .3}, {1.62, dy, 0, 1.8}, {0, dz, z - .3, z + .3}};
        for (double[] a : axes) {
            double near = (a[2] - a[0]) / a[1], far = (a[3] - a[0]) / a[1];
            low = Math.max(low, Math.min(near, far));
            high = Math.min(high, Math.max(near, far));
        }
        return low <= high;
    }

    @Test public void curvesKeepTheirEndsAndNeverTurnBack() {
        for (var curve : HandCurve.parse(HandCurve.DEFAULTS)) {
            assertEquals(0, curve.at(0), 0);
            assertEquals(1, curve.at(1), 0);
            assertEquals(curve.py(1), curve.at(curve.px(1)), 1e-9);
            assertEquals(curve.py(2), curve.at(curve.px(2)), 1e-9);
            for (int i = 1; i <= 200; i++) assertTrue(curve.at(i / 200.0) >= curve.at((i - 1) / 200.0) - 1e-9);
        }
        var moved = HandCurve.parse(HandCurve.DEFAULTS).getFirst().move(1, 5, 2);
        assertTrue(moved.px(1) < moved.px(2));
        assertEquals(1, moved.py(1), 0);
        String saved = HandCurve.format(HandCurve.parse(HandCurve.DEFAULTS));
        assertEquals(saved, HandCurve.format(HandCurve.parse(saved)));
        assertEquals(saved, HandCurve.format(HandCurve.parse("broken;1,2;NaN,0,0,0;")));
        assertEquals(4, HandCurve.parse("").size());
    }

    @Test public void aSteadyHandReachesTheChosenHeightAndStops() {
        var aim = new HandAim(new Random(1));
        aim.reset(0, 0);
        for (int i = 0; i < 20; i++) aim.advance(steady(1, 0, .65, 1, 0), "a", scene(3, 0, 0), (x, y, z) -> true, STEP, 50, false);
        assertEquals(-90, aim.yaw(), 1e-6);
        assertEquals(Math.toDegrees(Math.atan((1.62 - 1.8 * .65) / 3)), aim.pitch(), 1e-6);
    }

    @Test public void nearestStaysAtEyeHeight() {
        var aim = new HandAim(new Random(1));
        aim.reset(0, 30);
        for (int i = 0; i < 20; i++) aim.advance(steady(0, 1, .2, 1, 0), "a", scene(0, 3, 0), (x, y, z) -> true, STEP, 50, false);
        assertEquals(0, aim.pitch(), 1e-6);
    }

    @Test public void turnsCrossTheBackWithoutSpinningAround() {
        var aim = new HandAim(new Random(4));
        aim.reset(170, 0);
        for (int i = 0; i < 20; i++) {
            aim.advance(steady(1, 0, .9, 1, 0), "a", scene(.3, -3, 0), (x, y, z) -> true, STEP, 50, false);
            assertTrue(aim.yaw() >= 169.9 && aim.yaw() < 190);
        }
        assertEquals(185.7, aim.yaw(), .1);
    }

    @Test public void followingCopiesTheMovementOfTheTarget() {
        for (double follow : new double[]{0, 1}) {
            var aim = new HandAim(new Random(1));
            aim.reset(0, 0);
            double x = 0;
            for (int i = 0; i < 20; i++) aim.advance(steady(1, 0, .9, follow, 0), "a", scene(0, 3, 0), (a, b, c) -> true, STEP, 50, false);
            double before = aim.yaw();
            x = .1;
            aim.advance(steady(1, 0, .9, follow, 0), "a", scene(x, 3, .1), (a, b, c) -> true, STEP, 50, false);
            assertEquals(follow * -Math.toDegrees(Math.atan(.1 / 3)), aim.yaw() - before, 1e-6);
        }
    }

    @Test public void theDefaultsStayMostlyOnAStrafingTarget() {
        int on = 0, all = 0;
        for (int seed = 0; seed < 40; seed++) {
            var aim = new HandAim(new Random(seed));
            aim.reset(120, 10);
            double x = 0, last = 0;
            for (int i = 0; i < 200; i++) {
                x = Math.sin(i * .15);
                aim.advance(loose(), "a", scene(x, 2.8, x - last), (a, b, c) -> true, STEP, 50, true);
                last = x;
                assertTrue(Double.isFinite(aim.yaw()) && Math.abs(aim.pitch()) <= 90);
                if (i < 15) continue;
                all++;
                if (onBox(aim, x, 2.8)) on++;
            }
        }
        System.out.println("Custom defaults on target: " + 100 * on / all + "%");
        assertTrue("On target in " + on + " of " + all, on > all * .75);
    }

    /** Measured in recordings of the aim that Custom is modelled on: the speed changes by about .35 degrees per tick in calm moments. */
    @Test public void theDefaultsMoveCalmly() {
        var changes = new java.util.ArrayList<Double>();
        for (int seed = 0; seed < 40; seed++) {
            var aim = new HandAim(new Random(seed));
            aim.reset(0, 10);
            double[] yaw = new double[4];
            for (int i = 0; i < 200; i++) {
                double x = Math.sin(i * .12), last = Math.sin((i - 1) * .12);
                aim.advance(loose(), "a", scene(x, 3, x - last), (a, b, c) -> true, STEP, 50, i % 10 > 7);
                System.arraycopy(yaw, 1, yaw, 0, 3);
                yaw[3] = aim.yaw();
                if (i > 20) changes.add(Math.abs(yaw[3] - 2 * yaw[2] + yaw[1]));
            }
        }
        changes.sort(null);
        double middle = changes.get(changes.size() / 2);
        assertTrue("Changes by " + middle, middle < .6);
    }

    @Test public void turnsStartAndEndGently() {
        for (int seed = 0; seed < 50; seed++) {
            var turn = HandAim.plan(loose(), new Random(seed), seed, new HandAim.Look(0, 0), new HandAim.Look(40, 0), 6, 16, 0, 0, STEP);
            double end = turn.at(turn.duration, 40, 0).yaw();
            assertTrue(Math.abs(turn.at(turn.duration * .05, 40, 0).yaw()) < .05 * end);
            assertTrue(Math.abs(end - turn.at(turn.duration * .95, 40, 0).yaw()) < .05 * end);
        }
    }

    @Test public void overshootingStaysOnTheHitboxWhenAsked() {
        for (int seed = 0; seed < 200; seed++) {
            var profile = new HandProfile(loose().point(), loose().shape(), loose().mouse(), loose().tracking(),
                    new HandProfile.Overshoot(1, span(1, 1), span(100, 100), 0, true), loose().hand());
            var turn = HandAim.plan(profile, new Random(seed), 0, new HandAim.Look(0, 0), new HandAim.Look(80, 0), 6, 16, 2, 0, STEP);
            var end = turn.at(turn.duration, 80, 0);
            assertTrue(end.yaw() - 80 + 2 <= 5.41 && end.yaw() - 80 + 2 >= -5.41);
            assertTrue(Math.abs(end.pitch()) <= 14.41);
        }
    }

    @Test public void heavierMiceTakeLonger() {
        var light = new HandProfile.Mouse(800, 60, .2, span(100, 100), 0);
        var heavy = new HandProfile.Mouse(800, 250, .2, span(100, 100), 0);
        assertTrue(heavy.milliseconds(90, STEP, 100) > light.milliseconds(90, STEP, 100));
        assertTrue(light.milliseconds(90, STEP, 300) < light.milliseconds(90, STEP, 100));
        assertEquals(1.905, light.centimetres(90, STEP), .001);
    }

    @Test public void earlyClicksComeOncePerTarget() {
        var base = loose();
        var profile = new HandProfile(base.point(), base.shape(), base.mouse(), base.tracking(), base.overshoot(), new HandProfile.Hand(0, 0, 0, 1, span(500, 500)));
        var aim = new HandAim(new Random(3));
        aim.reset(0, 0);
        int clicks = 0;
        for (int i = 0; i < 40; i++) {
            aim.advance(profile, "a", scene(-3, 0, 0), (a, b, c) -> true, STEP / 20, 50, false);
            if (aim.takeEarlyClick()) clicks++;
        }
        assertEquals(1, clicks);
    }
}
