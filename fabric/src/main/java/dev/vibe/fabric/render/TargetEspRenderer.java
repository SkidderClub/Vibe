package dev.vibe.fabric.render;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.TargetEspSettings;
import static dev.vibe.fabric.module.TargetEspSettings.*;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.awt.Color;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.gizmos.GizmoPrimitives;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.phys.Vec3;

final class TargetEspRenderer {
    private static final TargetEspSettings SETTINGS = VibeFabric.MODULES.visuals.target;

    private static final int SIGMA_SEGMENTS = 128, SIGMA_STEPS = 14;
    /** Longest trail behind the ring, in blocks. */
    private static final double SIGMA_TRAIL = .6;

    private TargetEspRenderer() {}

    static void draw(Minecraft client, LevelSubmitContext context) {
        float partial = context.levelState().cameraRenderState.cameraEntityPartialTicks;
        var target = VibeFabric.MODULES.combat.currentTarget();
        if (target == null || !target.isAlive() || target.isRemoved() || target.level() != client.level) return;
        Vec3 at = target.getPosition(partial);
        float height = target.getBbHeight();
        long now = System.currentTimeMillis();
        double time = now % 9000L / 1000.0 * SETTINGS.speed.getDouble();
        float width = SETTINGS.lineWidth.getFloat();
        if (SETTINGS.modes.isSelected(SIGMA)) sigma(client, context, at, height, target.getBbWidth(), now / 1000.0 * SETTINGS.speed.getDouble(), width);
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

    /**
     * One ring with a fading trail on the side it came from. Colours blend between vertices, so no steps show.
     * World geometry gets no antialiasing, so every edge fades out over about a pixel instead.
     */
    private static void sigma(Minecraft client, LevelSubmitContext context, Vec3 at, float height, float bodyWidth, double time, float width) {
        Vec3 camera = context.levelState().cameraRenderState.pos;
        double wave = time * 2.1;
        Vec3 center = at.subtract(camera).add(0, .06 + (.5 + .5 * Math.sin(wave)) * Math.max(.2, height - .12), 0);
        // Slows down with the ring, so the trail shrinks away and grows back on the other side at each turn.
        double speed = Math.cos(wave);
        double trail = -Math.signum(speed) * Math.sqrt(Math.abs(speed)) * SIGMA_TRAIL;
        double radius = bodyWidth * .5 + .2;
        double pixel = 2 * Math.tan(Math.toRadians(client.options.fov().get()) / 2) / Math.max(1, client.getWindow().getHeight());
        var points = new SigmaPoint[SIGMA_SEGMENTS + 1];
        for (int i = 0; i <= SIGMA_SEGMENTS; i++) {
            double angle = Math.TAU * i / SIGMA_SEGMENTS;
            Vec3 normal = new Vec3(Math.cos(angle), 0, Math.sin(angle));
            Vec3 point = center.add(normal.scale(radius));
            // Across the line as the camera sees it, so the ring keeps its thickness from every angle.
            Vec3 across = new Vec3(-normal.z, 0, normal.x).cross(point).normalize();
            double facing = Math.abs(normal.dot(new Vec3(point.x, 0, point.z).normalize()));
            points[i] = new SigmaPoint(point, across, pixel * point.length(), Math.min(1, facing / .25),
                    (double)i / SIGMA_SEGMENTS + time * .15);
        }
        context.submitNodeCollector().submitCustomGeometry(new PoseStack(), RenderTypes.debugQuads(), (matrix, out) -> {
            for (int i = 0; i < SIGMA_SEGMENTS; i++) for (int step = 0; step < SIGMA_STEPS; step++) {
                double from = (double)step / SIGMA_STEPS, to = (step + 1.0) / SIGMA_STEPS;
                SigmaPoint a = points[i], b = points[i + 1];
                sigmaVertex(matrix, out, a.at.add(0, trail * from, 0), a.color(sigmaAlpha(from) * a.side));
                sigmaVertex(matrix, out, b.at.add(0, trail * from, 0), b.color(sigmaAlpha(from) * b.side));
                sigmaVertex(matrix, out, b.at.add(0, trail * to, 0), b.color(sigmaAlpha(to) * b.side));
                sigmaVertex(matrix, out, a.at.add(0, trail * to, 0), a.color(sigmaAlpha(to) * a.side));
            }
            for (int i = 0; i < SIGMA_SEGMENTS; i++) for (int band = -2; band < 2; band++) {
                SigmaPoint a = points[i], b = points[i + 1];
                double from = Math.abs(band) == 2 ? 0 : 1, to = band + 1 == 2 ? 0 : 1;
                sigmaVertex(matrix, out, a.edge(band, width), a.color(from));
                sigmaVertex(matrix, out, b.edge(band, width), b.color(from));
                sigmaVertex(matrix, out, b.edge(band + 1, width), b.color(to));
                sigmaVertex(matrix, out, a.edge(band + 1, width), a.color(to));
            }
        });
    }

    /** @param side fades the trail where the ring curves out of view */
    private record SigmaPoint(Vec3 at, Vec3 across, double pixel, double side, double progress) {
        int color(double alpha) { return TargetEspRenderer.color(SIGMA, progress, alpha); }

        /** Band 0 is the middle, 1 the solid part and 2 the soft edge, just in front of the trail. */
        Vec3 edge(int band, float width) {
            double solid = Math.max(width * .003, pixel * .5);
            double offset = switch (Math.abs(band)) { case 0 -> 0; case 1 -> solid; default -> solid + pixel * 1.5; };
            return at.add(across.scale(Math.signum(band) * offset)).scale(.997);
        }
    }

    private static void sigmaVertex(PoseStack.Pose matrix, VertexConsumer out, Vec3 at, int color) {
        out.addVertex(matrix, (float)at.x, (float)at.y, (float)at.z).setColor(color);
    }

    private static double sigmaAlpha(double distance) { return (1 - distance) * (1 - distance) * .8; }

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
