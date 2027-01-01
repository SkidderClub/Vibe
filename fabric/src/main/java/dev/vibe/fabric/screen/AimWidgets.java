package dev.vibe.fabric.screen;

import dev.vibe.aiaura.MouseMath;
import dev.vibe.combat.HandAim;
import dev.vibe.combat.HandCurve;
import dev.vibe.combat.HandProfile;
import dev.vibe.fabric.module.HandOptions;
import dev.vibe.fabric.module.Modules.Option;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** The graphs of Killaura's Custom rotations. They show what the settings do, and some can be dragged. */
public final class AimWidgets {
    private static final int[] CURVES = {0xff7f86f5, 0xff21b08c, 0xffe8862c, 0xffe0558c};
    private static final double EXAMPLE_ANGLE = 34;

    private AimWidgets() { }

    private static void field(GuiGraphicsExtractor g, SettingWidget.Frame f, SettingWidget.Look look) {
        LegacyMenuPaint.espBox(g, f.x(), f.y() + 1, f.w(), f.h() - 3, 4, 0, 0, look.field());
    }

    private static void dot(GuiGraphicsExtractor g, double x, double y, float radius, int color) {
        LegacyMenuPaint.espBox(g, (float)x - radius, (float)y - radius, 2 * radius, 2 * radius, radius, 0, 0, color);
    }

    private static void path(GuiGraphicsExtractor g, List<double[]> points, float thickness, int color) {
        for (int i = 1; i < points.size(); i++) {
            double[] a = points.get(i - 1), b = points.get(i);
            HudPrimitives.line(g, (float)a[0], (float)a[1], (float)b[0], (float)b[1], thickness, color);
        }
    }

    /** One filled row or column, finer than a pixel of the menu. */
    private static void strip(GuiGraphicsExtractor g, double x, double y, double w, double h, int color) {
        if (w <= 0 || h <= 0) return;
        g.pose().pushMatrix().translate((float)x, (float)y).scale((float)w, (float)h);
        g.fill(0, 0, 1, 1, color);
        g.pose().popMatrix();
    }

    private static double sensitivity() { return Minecraft.getInstance().options.sensitivity().get(); }

    private static String number(double value) {
        return value >= 100 || Math.rint(value) == value ? Long.toString(Math.round(value)) : String.format(java.util.Locale.ROOT, "%.1f", value);
    }

    /** A whole turn to a target beside you, with how fast the view moves below it. */
    private record Example(List<double[]> path, double[] speed, double duration, double top) {
        private static final int STEPS = 48;

        static Example of(HandProfile profile, long seed) {
            double half = 7, tall = 17, yaw = Math.sqrt(EXAMPLE_ANGLE * EXAMPLE_ANGLE - 64), pitch = -8;
            var turn = HandAim.plan(profile, new Random(seed), (int)seed, new HandAim.Look(0, 0), new HandAim.Look(yaw, pitch),
                    half, tall, 0, 0, MouseMath.step((float)sensitivity()));
            var path = new ArrayList<double[]>();
            double[] speed = new double[STEPS + 1];
            double top = 0;
            for (int i = 0; i <= STEPS; i++) {
                var at = turn.at(turn.duration * i / STEPS, yaw, pitch);
                path.add(new double[]{at.yaw() / yaw, at.pitch() / tall});
                if (i == 0) continue;
                double[] before = path.get(i - 1);
                speed[i] = Math.hypot((path.get(i)[0] - before[0]) * yaw, (path.get(i)[1] - before[1]) * tall) * 1000 * STEPS / turn.duration;
                top = Math.max(top, speed[i]);
            }
            speed[0] = speed[1];
            return new Example(path, speed, turn.duration, top);
        }

        double[] at(double share) {
            double position = Math.clamp(share, 0, 1) * STEPS;
            int i = Math.min(STEPS - 1, (int)position);
            double[] a = path.get(i), b = path.get(i + 1);
            double part = position - i;
            return new double[]{a[0] + (b[0] - a[0]) * part, a[1] + (b[1] - a[1]) * part};
        }
    }

    public static final class Preview implements SettingWidget {
        private final HandOptions hand;
        private HandProfile drawn;
        private double drawnSensitivity;
        private String drawnCurves;
        private final List<Example> examples = new ArrayList<>();
        private long round = -1;

        public Preview(HandOptions hand) { this.hand = hand; }
        @Override public int height() { return 88; }

        @Override public void draw(GuiGraphicsExtractor g, Frame f, Look look) {
            long now = System.nanoTime() / 1_000_000L;
            // A new turn every few seconds shows how much the settings vary.
            long next = now / 2600;
            var profile = hand.profile();
            String curves = hand.points.value();
            boolean changed = drawn == null || !curves.equals(drawnCurves) || drawnSensitivity != sensitivity()
                    || !profile.point().equals(drawn.point()) || !profile.mouse().equals(drawn.mouse()) || !profile.overshoot().equals(drawn.overshoot())
                    || !shape(profile).equals(shape(drawn));
            if (changed || next != round) {
                drawn = profile;
                drawnCurves = curves;
                drawnSensitivity = sensitivity();
                round = next;
                examples.clear();
                for (long i = 0; i < 3; i++) examples.add(Example.of(profile, next + i));
            }
            field(g, f, look);
            var example = examples.getFirst();
            float left = f.x() + 10, graphW = f.w() - 20, boxW = graphW * .16f, goalX = left + graphW - boxW / 2 - 4;
            float boxTop = f.y() + 6, boxH = f.h() * .47f, startX = left + graphW * .3f, bottom = f.y() + f.h() - 17;
            double wide = goalX - startX, middle = boxTop + boxH * .42, tall = boxH / 2;
            LegacyMenuPaint.espBox(g, goalX - boxW / 2, boxTop, boxW, boxH, 2, 0, 0, ClickThemeDesign.alpha(look.accent(), 54));
            LegacyMenuPaint.espBox(g, goalX - boxW / 2, boxTop, boxW, boxH, 2, .8f, 0, look.accent());
            for (int i = examples.size() - 1; i >= 0; i--) {
                var points = new ArrayList<double[]>();
                for (double[] p : examples.get(i).path) points.add(screen(p, startX, wide, middle, tall, f));
                path(g, points, i == 0 ? 1.3f : .8f, i == 0 ? look.accent() : look.line());
                if (i == 0) for (double t = 0; t < example.duration; t += 50)
                    dot(g, screen(example.at(t / example.duration), startX, wide, middle, tall, f)[0],
                            screen(example.at(t / example.duration), startX, wide, middle, tall, f)[1], 1.1f, look.text());
            }
            double progress = Math.min(1, now % 2600 / Math.max(700, example.duration * 2));
            double[] hand = screen(example.at(progress), startX, wide, middle, tall, f);
            dot(g, hand[0], hand[1], 2.4f, look.text());

            float speedTop = boxTop + boxH + 5, speedH = bottom - speedTop;
            g.fill((int)left, (int)bottom, (int)(left + graphW), (int)bottom + 1, look.line());
            float speedW = graphW * .55f;
            var outline = new ArrayList<double[]>();
            for (int i = 0; i <= Example.STEPS; i++) {
                double h = speedH * example.speed[i] / Math.max(1, example.top);
                double x = left + speedW * i / Example.STEPS;
                outline.add(new double[]{x, bottom - h});
                if (i < Example.STEPS) strip(g, x, bottom - h, speedW / Example.STEPS, h, ClickThemeDesign.alpha(look.accent(), 90));
            }
            path(g, outline, 1, look.accent());
            dot(g, left + speedW * progress, bottom, 1.8f, look.text());
            float text = f.y() + f.h() - 9;
            var face = look.face();
            String angle = Math.round(EXAMPLE_ANGLE) + "°";
            String time = Math.round(example.duration) + " ms", top = Math.round(example.top) + "°/s";
            boolean narrow = 2 * Math.max(face.width(angle), face.width(top)) + face.width(time) + 8 > graphW;
            if (!narrow) face.aligned(g, angle, left, text, look.text());
            face.aligned(g, time, narrow ? left : left + (graphW - face.width(time)) / 2, text, look.muted());
            face.aligned(g, top, left + graphW - face.width(top), text, look.muted());
        }

        private static List<Object> shape(HandProfile p) {
            var s = p.shape();
            return List.of(s.curves().size(), s.choice(), s.mirror(), s.pitch(), s.bend(), s.side());
        }

        private static double[] screen(double[] p, double startX, double wide, double middle, double tall, Frame f) {
            return new double[]{Math.clamp(startX + p[0] * wide, f.x() + 2, f.x() + f.w() - 2),
                    Math.clamp(middle + (p[1] + 8 / 17.0) * tall, f.y() + 3, f.y() + f.h() - 20)};
        }

        @Override public Drag press(Frame frame, double x, double y) { return null; }
    }

    /** Six settings around a circle. Each point can be dragged along its own spoke. */
    public static final class Radar implements SettingWidget {
        private final List<Option> options;
        private final List<String> names;

        public Radar(List<Option> options, List<String> names) {
            this.options = options;
            this.names = names;
        }

        @Override public int height() { return 104; }
        private static float radius(Frame f) { return Math.max(12, Math.min(f.h() / 2f - 16, f.w() / 2f - 24)); }
        private static double spokeX(int i) { return Math.sin(i * Math.PI / 3); }
        private static double spokeY(int i) { return -Math.cos(i * Math.PI / 3); }
        private double share(int i) {
            var o = options.get(i);
            return (o.decimal() - o.minimum()) / (o.maximum() - o.minimum());
        }

        @Override public void draw(GuiGraphicsExtractor g, Frame f, Look look) {
            field(g, f, look);
            float cx = f.x() + f.w() / 2f, cy = f.y() + f.h() / 2f - .5f, r = radius(f);
            for (float ring : new float[]{1, .66f, .33f})
                LegacyMenuPaint.espBox(g, cx - r * ring, cy - r * ring, 2 * r * ring, 2 * r * ring, r * ring, .6f, 0, look.line());
            for (int i = 0; i < 72; i++) {
                double a = i * Math.PI / 36, x = Math.sin(a), y = Math.cos(a);
                float end = r + (i % 3 == 0 ? 3.5f : 2);
                HudPrimitives.line(g, (float)(cx + x * (r + 1)), (float)(cy + y * (r + 1)), (float)(cx + x * end), (float)(cy + y * end), .5f, look.line());
            }
            double[][] knots = new double[6][];
            for (int i = 0; i < 6; i++) {
                HudPrimitives.line(g, cx, cy, (float)(cx + spokeX(i) * r), (float)(cy + spokeY(i) * r), .5f, look.line());
                knots[i] = new double[]{cx + spokeX(i) * r * share(i), cy + spokeY(i) * r * share(i)};
            }
            var outline = new ArrayList<double[]>();
            for (int i = 0; i < 6; i++) for (int part = 0; part < 8; part++)
                outline.add(spline(knots[(i + 5) % 6], knots[i], knots[(i + 1) % 6], knots[(i + 2) % 6], part / 8.0));
            outline.add(outline.getFirst());
            double step = .5;
            for (double y = cy - r - 4; y < cy + r + 4; y += step) {
                var crossings = new ArrayList<Double>();
                for (int i = 1; i < outline.size(); i++) {
                    double[] a = outline.get(i - 1), b = outline.get(i);
                    if (a[1] <= y != b[1] <= y) crossings.add(a[0] + (b[0] - a[0]) * (y - a[1]) / (b[1] - a[1]));
                }
                crossings.sort(null);
                for (int i = 0; i + 1 < crossings.size(); i += 2)
                    strip(g, crossings.get(i), y, crossings.get(i + 1) - crossings.get(i), step, ClickThemeDesign.alpha(look.accent(), 105));
            }
            path(g, outline, 1.1f, look.accent());
            for (double[] knot : knots) dot(g, knot[0], knot[1], 2.3f, look.text());

            var face = look.face();
            float pad = 5, top = f.y() + (f.w() < 130 ? 17 : 9), low = f.y() + f.h() - (f.w() < 130 ? 28 : 21), right = f.x() + f.w() - pad;
            single(g, face, 0, cx, f.y() + 8, look);
            single(g, face, 3, cx, f.y() + f.h() - 9, look);
            pair(g, face, 1, right, top + 4, true, look);
            pair(g, face, 2, right, low - 1, true, look);
            pair(g, face, 4, f.x() + pad, low - 1, false, look);
            pair(g, face, 5, f.x() + pad, top + 4, false, look);
        }

        private void single(GuiGraphicsExtractor g, LegacyMenuFont face, int i, float cx, float y, Look look) {
            String value = Long.toString(Math.round(options.get(i).decimal()));
            float name = face.width(names.get(i)), x = cx - (name + 4 + face.width(value)) / 2;
            face.aligned(g, names.get(i), x, y, look.muted());
            face.aligned(g, value, x + name + 4, y, look.text());
        }

        private void pair(GuiGraphicsExtractor g, LegacyMenuFont face, int i, float x, float y, boolean right, Look look) {
            String value = Long.toString(Math.round(options.get(i).decimal()));
            face.aligned(g, names.get(i), right ? x - face.width(names.get(i)) : x, y, look.muted());
            face.aligned(g, value, right ? x - face.width(value) : x, y + 10, look.text());
        }

        private static double[] spline(double[] a, double[] b, double[] c, double[] d, double t) {
            double[] result = new double[2];
            for (int i = 0; i < 2; i++) {
                // Half of Catmull-Rom's tension, so a low value between two high ones stays a dent.
                double in = (c[i] - a[i]) * .28, out = (d[i] - b[i]) * .28, t2 = t * t, t3 = t2 * t;
                result[i] = (2 * t3 - 3 * t2 + 1) * b[i] + (t3 - 2 * t2 + t) * in + (3 * t2 - 2 * t3) * c[i] + (t3 - t2) * out;
            }
            return result;
        }

        @Override public Drag press(Frame f, double x, double y) {
            float cx = f.x() + f.w() / 2f, cy = f.y() + f.h() / 2f - .5f, r = radius(f);
            int spoke = -1;
            double nearest = 9;
            for (int i = 0; i < 6; i++) {
                double distance = Math.hypot(x - cx - spokeX(i) * r * share(i), y - cy - spokeY(i) * r * share(i));
                if (distance < nearest) {
                    nearest = distance;
                    spoke = i;
                }
            }
            if (spoke < 0) return null;
            int i = spoke;
            return (toX, toY) -> options.get(i).slide(((toX - cx) * spokeX(i) + (toY - cy) * spokeY(i)) / r);
        }
    }

    /** The curves with two points each to drag, and buttons that pick, add and remove them. */
    public static final class Curves implements SettingWidget {
        private final Option points, count;
        private int selected;

        public Curves(Option points, Option count) {
            this.points = points;
            this.count = count;
        }

        @Override public int height() { return 106; }
        private int used() { return count.number(); }
        private static Frame plot(Frame f) { return new Frame(f.x() + 8, f.y() + 22, f.w() - 16, f.h() - 32); }
        /** The curves, then minus and plus. */
        private static Frame button(Frame f, int i) {
            int w = (f.w() - 10) / 6;
            return new Frame(f.x() + 5 + i * w, f.y() + 5, w - 2, 12);
        }

        @Override public void draw(GuiGraphicsExtractor g, Frame f, Look look) {
            field(g, f, look);
            int used = used();
            selected = Math.min(selected, used - 1);
            for (int i = 0; i < 6; i++) {
                if (i >= used && i < 4) continue;
                Frame b = button(f, i);
                boolean usable = i < 4 || (i == 4 ? used > 1 : used < 4), hot = usable && b.has(g.mouseX(), g.mouseY());
                LegacyMenuPaint.espBox(g, b.x(), b.y(), b.w(), b.h(), 4, 0, 0, i == selected ? CURVES[i] : hot ? look.line() : look.field());
                float middle = b.y() + b.h() / 2f;
                if (i < 4) look.face().centered(g, Integer.toString(i + 1), b.x(), b.y(), b.w(), b.h(), i == selected ? 0xffffffff : CURVES[i]);
                else {
                    int color = usable ? look.text() : look.line();
                    float cx = b.x() + b.w() / 2f;
                    HudPrimitives.line(g, cx - 2.5f, middle, cx + 2.5f, middle, 1, color);
                    if (i == 5) HudPrimitives.line(g, cx, middle - 2.5f, cx, middle + 2.5f, 1, color);
                }
            }
            Frame p = plot(f);
            for (int i = 0; i <= 4; i++) {
                strip(g, p.x() + p.w() * i / 4.0, p.y(), .5, p.h(), look.line());
                strip(g, p.x(), p.y() + p.h() * i / 4.0, p.w(), .5, look.line());
            }
            var curves = HandCurve.parse(points.value());
            for (int n = 0; n <= used; n++) {
                int i = n == used ? selected : n;
                if (n < used && i == selected) continue;
                var line = new ArrayList<double[]>();
                for (int s = 0; s <= 40; s++) line.add(new double[]{p.x() + p.w() * s / 40.0, p.y() + p.h() * (1 - curves.get(i).at(s / 40.0))});
                path(g, line, i == selected ? 1.5f : .9f, i == selected ? CURVES[i] : ClickThemeDesign.alpha(CURVES[i], 190));
            }
            var curve = curves.get(selected);
            dot(g, p.x(), p.y() + p.h(), 2, look.muted());
            dot(g, p.x() + p.w(), p.y(), 2, look.muted());
            for (int i = 1; i <= 2; i++) {
                double x = p.x() + p.w() * curve.px(i), y = p.y() + p.h() * (1 - curve.py(i));
                dot(g, x, y, 3.4f, CURVES[selected]);
                dot(g, x, y, 2.6f, 0xffffffff);
            }
        }

        @Override public Drag press(Frame f, double x, double y) {
            int used = used();
            for (int i = 0; i < 6; i++) if (button(f, i).has(x, y)) {
                if (i < used) selected = i;
                else if (i == 4 && used > 1) remove();
                else if (i == 5 && used < 4) {
                    count.set(Integer.toString(used + 1));
                    selected = used;
                } else return null;
                return (toX, toY) -> { };
            }
            Frame p = plot(f);
            selected = Math.min(selected, used - 1);
            var curve = HandCurve.parse(points.value()).get(selected);
            int point = 0;
            double nearest = 10;
            for (int i = 1; i <= 2; i++) {
                double distance = Math.hypot(x - p.x() - p.w() * curve.px(i), y - p.y() - p.h() * (1 - curve.py(i)));
                if (distance < nearest) {
                    nearest = distance;
                    point = i;
                }
            }
            if (point == 0) return null;
            int moved = point, at = selected;
            return (toX, toY) -> {
                var curves = new ArrayList<>(HandCurve.parse(points.value()));
                curves.set(at, curves.get(at).move(moved, (toX - p.x()) / p.w(), 1 - (toY - p.y()) / p.h()));
                points.set(HandCurve.format(curves));
            };
        }

        /** Takes the selected curve out. It moves behind the others, where adding brings it back. */
        private void remove() {
            var curves = new ArrayList<>(HandCurve.parse(points.value()));
            curves.add(curves.remove(selected));
            points.set(HandCurve.format(curves));
            count.set(Integer.toString(used() - 1));
            selected = Math.min(selected, used() - 1);
        }
    }

    /** What the hand does for a turn of 90 degrees with the sensitivity of the game. */
    public static final class Mouse implements SettingWidget {
        private final HandOptions hand;

        public Mouse(HandOptions hand) { this.hand = hand; }
        @Override public int height() { return 74; }

        @Override public void draw(GuiGraphicsExtractor g, Frame f, Look look) {
            field(g, f, look);
            var profile = hand.profile();
            var mouse = profile.mouse();
            double step = MouseMath.step((float)sensitivity());
            double way = mouse.centimetres(90, step);
            double time = mouse.milliseconds(90, step, (mouse.speed().min() + mouse.speed().max()) / 2);
            double steepest = 0;
            var curve = profile.shape().curves().getFirst();
            for (int i = 0; i < 40; i++) steepest = Math.max(steepest, (curve.at((i + 1) / 40.0) - curve.at(i / 40.0)) * 40);
            Frame pad = new Frame(f.x() + 4, f.y() + 5, f.w() - 8, f.h() - 35);
            LegacyMenuPaint.espBox(g, pad.x(), pad.y(), pad.w(), pad.h(), 3, 0, 0, look.field());
            for (int x = pad.x() + 12; x < pad.x() + pad.w() - 6; x += 14)
                for (int y = pad.y() + 7; y < pad.y() + pad.h() - 3; y += 12) dot(g, x, y, .6f, look.line());
            // The mouse goes over the pad and back at the pace of the settings. The whole pad is 25 cm wide.
            double cycle = time * 2 + 1400, now = System.nanoTime() / 1e6 % cycle;
            double share = now < time ? curve.at(now / time) : now < time + 700 ? 1 : now < 2 * time + 700 ? 1 - curve.at((now - time - 700) / time) : 0;
            double run = (pad.w() - 24) * Math.clamp(way / 25, .05, 1);
            float mx = (float)(pad.x() + 6 + run * share), my = pad.y() + pad.h() / 2f;
            LegacyMenuPaint.espBox(g, mx, my - 8, 11, 16, 5.5f, 0, 0, look.field());
            LegacyMenuPaint.espBox(g, mx, my - 8, 11, 16, 5.5f, .9f, 0, look.text());
            LegacyMenuPaint.espBox(g, mx + 4.6f, my - 5, 1.8f, 4, .9f, 0, 0, look.accent());

            column(g, look, f, 0, number(way) + " cm", "for 90°", "90°");
            column(g, look, f, 1, Math.round(time) + " ms", "turn time", "turn");
            column(g, look, f, 2, Math.round(90 * steepest * 1000 / time) + "°/s", "top speed", "top");
        }

        private static void column(GuiGraphicsExtractor g, Look look, Frame f, int i, String value, String name, String brief) {
            float w = f.w() / 3f, x = f.x() + i * w;
            int y = f.y() + f.h() - 27;
            look.face().aligned(g, value, x + (w - look.face().width(value)) / 2, y + 5, look.text());
            String fit = look.face().width(name) + 4 <= w ? name : brief;
            look.face().aligned(g, fit, x + (w - look.face().width(fit)) / 2, y + 16, look.muted());
        }

        @Override public Drag press(Frame frame, double x, double y) { return null; }
    }
}
