package dev.vibe.fabric.render;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.TargetEspSettings;
import static dev.vibe.fabric.module.TargetEspSettings.*;
import java.awt.Color;
import net.minecraft.client.Minecraft;
import net.minecraft.gizmos.GizmoPrimitives;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.phys.Vec3;

final class TargetEspRenderer {
    private static final TargetEspSettings SETTINGS = VibeFabric.MODULES.visuals.target;

    private TargetEspRenderer() {}

    static void draw(Minecraft client, float partial) {
        var target = VibeFabric.MODULES.combat.currentTarget();
        if (target == null || !target.isAlive() || target.isRemoved() || target.level() != client.level) return;
        Vec3 at = target.getPosition(partial);
        float height = target.getBbHeight();
        long now = System.currentTimeMillis();
        double time = now % 9000L / 1000.0 * SETTINGS.speed.getDouble();
        float width = SETTINGS.lineWidth.getFloat();
        Gizmos.addGizmo((out, opacity) -> {
            if (SETTINGS.modes.isSelected(CIRCLE)) ring(out, CIRCLE, at.add(0, .04, 0), .72, 0, 0, 1, width, 72);
            if (SETTINGS.modes.isSelected(HELIX)) {
                Vec3 previous = polar(at, .58, time * 2.6);
                for (int i = 1; i <= 96; i++) {
                    double t = i / 96.0;
                    Vec3 next = polar(at.add(0, t * height, 0), .58, Math.PI * 6 * t + time * 2.6);
                    out.addLine(previous, next, color(HELIX, t + time * .08, .20 + t * .80), width);
                    previous = next;
                }
            }
            if (SETTINGS.modes.isSelected(SIMS)) sims(out, at.add(0, height + .34 + Math.sin(time * 2.2) * .07, 0), time, width);
            if (SETTINGS.modes.isSelected(SIGMA)) sigma(out, at, height, time, width);
            if (SETTINGS.modes.isSelected(TIRE)) {
                for (int i = 0; i < 12; i++) {
                    double theta = Math.TAU * i / 12;
                    Vec3 center = at.add(0, height * .55 + Math.sin(theta) * .13, 0);
                    ring(out, TIRE, center, .6 + .13 * Math.cos(theta), Math.toRadians(time * 28), i * .04, .824, width, 32);
                }
            }
            if (SETTINGS.modes.isSelected(TRACER)) {
                Vec3 middle = at.add(0, height * .5, 0);
                var camera = client.gameRenderer.mainCamera();
                Vec3 start = camera.position().add(Vec3.directionFromRotation(camera.xRot(), camera.yRot()).scale(.12));
                out.addLine(start, middle, SETTINGS.getPrimaryColor(TRACER).getArgb(), width);
                out.addLine(middle, at.add(0, height, 0), SETTINGS.getSecondaryColor(TRACER).getArgb(), width);
            }
            if (SETTINGS.modes.isSelected(HIZZY)) {
                double h = .10 + (.5 + .5 * Math.sin(time * 2)) * Math.max(.1, height - .2);
                Vec3 center = at.add(0, h, 0);
                double radius = Math.max(.35, target.getBbWidth());
                int tint = Color.HSBtoRGB(now % 4200L / 4200f, .88f, 1);
                var fan = new Vec3[66];
                fan[0] = center;
                for (int i = 0; i <= 64; i++) {
                    fan[i + 1] = polar(center, radius, Math.TAU * i / 64);
                    if (i > 0) out.addLine(fan[i], fan[i + 1], tint, Math.max(3, width * 1.5f));
                }
                out.addTriangleFan(fan, tint);
            }
        });
        if (SETTINGS.modes.isSelected(DIABLO)) {
            Gizmos.addGizmo((out, opacity) -> {
                long period = Math.max(1, (int)height) * 1000L;
                double travel = 1 - Math.abs(1 - 2.0 * (now % period) / period);
                Vec3 center = at.add(0, period / 1000.0 * travel * 3 - 1, 0);
                for (int i = 0; i + 1 < 45; i += 2)
                    out.addLine(polar(center, 2, Math.TAU * i / 45), polar(center, 2, Math.TAU * (i + 1) / 45),
                            VisualWorld.blend(SETTINGS.getPrimaryColor(DIABLO).getArgb(), SETTINGS.getSecondaryColor(DIABLO).getArgb(), i / 45f), 12.75f);
            }).setAlwaysOnTop();
        }
    }

    private static void sigma(GizmoPrimitives out, Vec3 at, float height, double time, float width) {
        double lead = (.5 + .5 * Math.sin(time * 2.1)) * Math.max(.25, height - .05);
        for (int i = 19; i >= 0; i--) {
            double tail = i / 20.0;
            double y = lead - tail * .72;
            if (y < .02) continue;
            double radius = .66 + Math.sin(time * 3 - tail * 4.2) * .055 + tail * .05;
            ring(out, SIGMA, at.add(0, y, 0), radius, time * .32, tail * .28,
                    (1 - tail) * (1 - tail) * .78, width, 72);
        }
        for (int i = 0; i < 72; i++) {
            double angle = Math.TAU * i / 72 + time * .32;
            double next = angle + Math.TAU / 72;
            for (int j = 0; j < 5; j++) {
                out.addQuad(sigmaPoint(at, lead, time, angle, j / 5.0), sigmaPoint(at, lead, time, next, j / 5.0),
                        sigmaPoint(at, lead, time, next, (j + 1) / 5.0), sigmaPoint(at, lead, time, angle, (j + 1) / 5.0),
                        color(SIGMA, i / 72.0 + j * .04, (.44 - j * .082)));
            }
        }
    }

    private static Vec3 sigmaPoint(Vec3 at, double lead, double time, double angle, double t) {
        double radius = .66 + t * .07 + Math.sin(angle * 3 + time * 4) * .035;
        return polar(at.add(0, lead + (Math.max(.02, lead - .78) - lead) * t, 0), radius, angle);
    }

    private static void sims(GizmoPrimitives out, Vec3 at, double time, float width) {
        Vec3 top = at.add(0, .46, 0), bottom = at.add(0, -.22, 0), waist = at.add(0, .08, 0);
        int edge = SETTINGS.getPrimaryColor(SIMS).getArgb();
        int fill = color(SIMS, .15, .73);
        double angle = Math.toRadians(time * 72);
        for (int i = 0; i < 4; i++) {
            Vec3 a = polar(waist, .2, angle + i * Math.PI / 2);
            Vec3 b = polar(waist, .2, angle + (i + 1) * Math.PI / 2);
            out.addTriangleFan(new Vec3[]{top, a, b}, fill);
            out.addTriangleFan(new Vec3[]{bottom, b, a}, fill);
            out.addLine(a, b, edge, width);
            out.addLine(a, top, edge, width);
            out.addLine(a, bottom, edge, width);
        }
        out.addPoint(waist, 0xffe5fff0, 3);
    }

    private static void ring(GizmoPrimitives out, String mode, Vec3 at, double radius, double angle,
                             double phase, double alpha, float width, int steps) {
        Vec3 last = polar(at, radius, angle);
        for (int i = 1; i <= steps; i++) {
            Vec3 point = polar(at, radius, angle + Math.TAU * i / steps);
            out.addLine(last, point, color(mode, phase + (i - .5) / steps, alpha), width);
            last = point;
        }
    }

    private static Vec3 polar(Vec3 origin, double radius, double angle) {
        return origin.add(Math.cos(angle) * radius, 0, Math.sin(angle) * radius);
    }

    private static int color(String mode, double progress, double alpha) {
        float wave = (float)(.5 + .5 * Math.sin(progress * Math.TAU));
        var a = SETTINGS.getPrimaryColor(mode);
        var b = SETTINGS.getSecondaryColor(mode);
        return VisualWorld.alpha(VisualWorld.blend(a.getArgb(), b.getArgb(), wave), (float)alpha);
    }
}
