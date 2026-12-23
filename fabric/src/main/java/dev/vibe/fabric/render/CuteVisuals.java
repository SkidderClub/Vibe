package dev.vibe.fabric.render;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.mixin.DestroyProgressAccess;
import dev.vibe.fabric.module.CuteSettings;
import dev.vibe.ui.VisualPalette;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.lwjgl.system.MemoryStack;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.ARGB;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.phys.Vec3;

/** Legacy particle model, emitted as world-space primitives on Fabric. */
final class CuteVisuals {
    private static final CuteSettings S = VibeFabric.MODULES.visuals.particles;
    private static final int HEART = 0, DOT = 1, BED_BURST = 2;
    private static final double[] RAINBOW_RED = {.85D, .60D, .50D, .50D, 1.00D, 1.00D, 1.00D};
    private static final double[] RAINBOW_GREEN = {.50D, .50D, .75D, 1.00D, .90D, .60D, .40D};
    private static final double[] RAINBOW_BLUE = {1.00D, 1.00D, 1.00D, .65D, .50D, .40D, .50D};
    private static final double[] BED_RED = {1.00D, 1.00D, 1.00D, .50D, .50D, .60D, .85D};
    private static final double[] BED_GREEN = {.40D, .60D, .90D, 1.00D, .75D, .50D, .50D};
    private static final double[] BED_BLUE = {.50D, .40D, .50D, .65D, 1.00D, 1.00D, 1.00D};
    private static final double[] DOT_COLOR = {1, .45, .73};
    private static final double[][] HEART_PALETTE = {{1.0D, .5D, .8D}, {1.0D, .3D, .6D}, {.9D, .4D, .9D}};
    // Every shape uses fixed angles, so its unit outline is computed once with the exact
    // expressions of the drawing code; scaling a stored value gives the same vertex.
    private static final double[][] HEART_X = new double[31][], HEART_Y = new double[31][];
    private static final double[] OCTAGON_COS = new double[9], OCTAGON_SIN = new double[9];
    private static final double[] STAR_COS = new double[9], STAR_SIN = new double[9];
    private static final double[] ARC_COS = new double[31], ARC_SIN = new double[31];

    static {
        for (int segments : new int[] {20, 30}) {
            HEART_X[segments] = new double[segments + 1];
            HEART_Y[segments] = new double[segments + 1];
            for (int i = 0; i <= segments; i++) {
                double t = i / (double) segments * Math.PI * 2.0D;
                HEART_X[segments][i] = 16.0D * Math.pow(Math.sin(t), 3.0D);
                HEART_Y[segments][i] = 13.0D * Math.cos(t) - 5.0D * Math.cos(2.0D * t) - 2.0D * Math.cos(3.0D * t) - Math.cos(4.0D * t);
            }
        }
        for (int i = 0; i <= 8; i++) { double angle = i * Math.PI * 2.0D / 8.0D; OCTAGON_COS[i] = Math.cos(angle); OCTAGON_SIN[i] = Math.sin(angle); }
        for (int i = 0; i <= 8; i++) { double angle = i * Math.PI / 4.0D - Math.PI / 2.0D; STAR_COS[i] = Math.cos(angle); STAR_SIN[i] = Math.sin(angle); }
        for (int segment = 0; segment <= 30; segment++) {
            double angle = segment / 30.0D * Math.PI * 1.0D;
            ARC_COS[segment] = Math.cos(angle); ARC_SIN[segment] = Math.sin(angle);
        }
    }

    private static final double[] DIAMOND_X = {0, 8, 0, -8, 0}, DIAMOND_Y = {14, 0, -14, 0, 14};
    private final Random random = new Random();
    private final List<Particle> particles = new ArrayList<>();
    private final List<Rainbow> rainbows = new ArrayList<>();
    private int nextParticleIndex;
    private long lastHeart, lastDot, watchedSince;
    private Vec3 previous;
    private BlockPos watchedBed;

    void clear() {
        particles.clear();
        rainbows.clear();
        watchedBed = null;
        previous = null;
        lastHeart = lastDot = nextParticleIndex = 0;
    }

    void watch(BlockPos pos, long now) {
        watchedBed = pos.immutable();
        watchedSince = now;
    }

    void broken(BlockPos pos, long now) {
        if (!pos.equals(watchedBed) || Minecraft.getInstance().player == null) return;
        watchedBed = null;
        if (now - watchedSince <= 5000) onBedBroken(pos, now);
    }

    void tick(Minecraft client, long now) {
        if (client.gameMode != null && client.gameMode.isDestroying()) {
            var pos = ((DestroyProgressAccess) client.gameMode).vibe$destroyBlockPos();
            if (client.level.getBlockState(pos).getBlock() instanceof BedBlock) watch(pos, now);
            else watchedBed = null;
        } else if (watchedBed != null) {
            if (!(client.level.getBlockState(watchedBed).getBlock() instanceof BedBlock)) broken(watchedBed, now);
            else watchedBed = null;
        }
        particles.removeIf(p -> now - p.born > p.lifetime || switch (p.type) {
            case HEART -> !S.hearts.isEnabled();
            case DOT -> !S.dots.isEnabled();
            default -> !S.bedBurst.isEnabled();
        });
        rainbows.removeIf(bow -> !S.rainbow.isEnabled() || now - bow.born > S.rainbowDuration.getInt());
        if (!S.onlyMoving.isEnabled() || client.player.getDeltaMovement().horizontalDistanceSqr() > .0009) {
            if (S.hearts.isEnabled() && now - lastHeart >= S.heartsRate.getInt()) {
                spawnTrail(HEART, now, S.heartsLifetime.getInt());
                lastHeart = now;
            }
            if (previous != null && S.dots.isEnabled() && now - lastDot >= S.dotsRate.getInt()) {
                spawnTrail(DOT, now, S.dotsLifetime.getInt());
                lastDot = now;
            }
        }
        previous = client.player.position();
    }

    private void spawnTrail(int type, long now, int lifetime) {
        var player = Minecraft.getInstance().player;
        if (type == HEART) {
            double angle = random.nextDouble() * Math.PI * 2.0D;
            double radius = random.nextDouble() * 1.5D;
            particles.add(new Particle(type, player.getX() + Math.cos(angle) * radius,
                    player.getY() + .5D + random.nextDouble() * .5D,
                    player.getZ() + Math.sin(angle) * radius, 0.0D, 0.0D, 0.0D,
                    (float) (.15D * (.6D + random.nextDouble() * .8D)), random.nextInt(3),
                    random.nextDouble() * 360.0D, random.nextDouble() * 30.0D - 15.0D, nextParticleIndex++, now, lifetime));
            trimParticles(type, 50);
        } else {
            particles.add(new Particle(type, previous.x + (random.nextDouble() - .5D) * .9D,
                    previous.y + .3D + random.nextDouble() * 1.2D,
                    previous.z + (random.nextDouble() - .5D) * .9D,
                    (random.nextDouble() - .5D) * .3D, (.3D + random.nextDouble() * .7D) * .3D,
                    (random.nextDouble() - .5D) * .3D, (float) (.04D * (.5D + random.nextDouble())),
                    random.nextInt(4), 0.0D, 0.0D, nextParticleIndex++, now, lifetime));
            trimParticles(type, 100);
        }
    }

    private void onBedBroken(BlockPos pos, long now) {
        var player = Minecraft.getInstance().player;
        if (S.bedSound.isEnabled()) {
            player.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.0F, 1.5F);
            player.playSound(SoundEvents.PLAYER_LEVELUP, .5F, 2.0F);
        }
        if (S.bedBurst.isEnabled()) {
            for (int index = 0; index < S.burstCount.getInt(); index++) {
                double theta = random.nextDouble() * Math.PI * 2.0D;
                double phi = random.nextDouble() * Math.PI * .67D - Math.PI / 6.0D;
                double speed = (0.8D + random.nextDouble() * 1.2D) * S.burstSpeed.getDouble();
                double horizontal = Math.cos(phi);
                particles.add(new Particle(BED_BURST, pos.getX() + .5D, pos.getY() + .45D, pos.getZ() + .5D,
                        horizontal * Math.cos(theta) * speed, Math.sin(phi) * speed + 1.0D, horizontal * Math.sin(theta) * speed,
                        (float) (S.burstSize.getDouble() * (.6D + random.nextDouble() * .8D)), bedVariant(),
                        0.0D, 0.0D, nextParticleIndex++, now, S.burstLifetime.getInt()));
            }
            trimParticles(BED_BURST, 200);
        }
        if (S.rainbow.isEnabled()) {
            float yaw = (float) Math.toDegrees(Math.atan2(player.getX() - pos.getX() - .5D,
                    player.getZ() - pos.getZ() - .5D));
            rainbows.add(new Rainbow(pos.getX() + .5D, pos.getY() + .55D, pos.getZ() + .5D, yaw, now));
            while (rainbows.size() > 5) rainbows.remove(0);
        }
    }

    private int bedVariant() { int roll = random.nextInt(5); return roll < 2 ? 0 : roll - 1; }
    private void trimParticles(int type, int maximum) {
        int count = 0;
        for (Particle particle : particles) if (particle.type == type) count++;
        while (count > maximum) {
            for (Iterator<Particle> iterator = particles.iterator(); iterator.hasNext();) {
                if (iterator.next().type == type) { iterator.remove(); count--; break; }
            }
        }
    }

    private record Particle(int type, double x, double y, double z, double velocityX, double velocityY,
                            double velocityZ, float size, int variant, double rotationY, double rotationZ,
                            int index, long born, long lifetime) {}
    private record Rainbow(double x, double y, double z, float yaw, long born) {}

    boolean visible() { return !particles.isEmpty() || !rainbows.isEmpty(); }

    void draw(RenderTarget main, CameraRenderState camera, long now) {
        if (!visible() || camera.isPanoramicMode || !main.hasDepth()) return;
        var scene = new Paint(true);
        var burst = new Paint(false);
        for (Particle p : particles) particle(p.type == BED_BURST ? burst : scene, camera.pos, now, p);
        for (Rainbow bow : rainbows) rainbow(burst, now, bow);
        scene.draw(main, camera);
        burst.draw(main, camera);
    }

    private static final class Paint {
        private static final int CAPACITY = 128;
        private static final com.mojang.blaze3d.pipeline.RenderPipeline FILL = ImpactRenderer.pipeline("cute_fill",
                new ColorTargetState(BlendFunction.TRANSLUCENT));
        private record Triangle(Vec3 a, Vec3 b, Vec3 c, int color) { }
        private record Line(Vec3 a, Vec3 b, int color) { }
        private final boolean depth;
        private final List<Triangle> triangles = new ArrayList<>();
        private final LinkedHashMap<Float, List<Line>> lines = new LinkedHashMap<>();

        Paint(boolean depth) { this.depth = depth; }

        void addLine(Vec3 a, Vec3 b, int color, float width) {
            lines.computeIfAbsent(width, unused -> new ArrayList<>()).add(new Line(a, b, color));
        }

        void addTriangleFan(Vec3[] vertices, int color) {
            for (int i = 2; i < vertices.length; i++) triangles.add(new Triangle(vertices[0], vertices[i - 1], vertices[i], color));
        }

        void draw(RenderTarget main, CameraRenderState camera) {
            var projection = WorldProjection.view(camera);
            var depthTexture = main.getDepthTextureView();
            for (int first = 0; first < triangles.size(); first += CAPACITY) {
                int count = Math.min(CAPACITY, triangles.size() - first);
                try (var stack = MemoryStack.stackPush()) {
                    var data = Std140Builder.onStack(stack, 80 + CAPACITY * 64)
                            .putMat4f(projection).putVec4(depth ? 1 : 0, 0, 0, 0);
                    for (int i = 0; i < count; i++) {
                        var triangle = triangles.get(first + i);
                        putPoint(data, triangle.a.subtract(camera.pos));
                        putPoint(data, triangle.b.subtract(camera.pos));
                        putPoint(data, triangle.c.subtract(camera.pos));
                        int argb = triangle.color;
                        data.putVec4((argb >> 16 & 255) / 255f, (argb >> 8 & 255) / 255f, (argb & 255) / 255f, (argb >>> 24) / 255f);
                    }
                    for (int i = count * 4; i < CAPACITY * 4; i++) data.putVec4(0, 0, 0, 0);
                    ImpactRenderer.draw(main, FILL, depthTexture, depthTexture, data, count * 3);
                }
            }
            lines.forEach((width, segments) -> {
                for (int first = 0; first < segments.size(); first += 128) {
                    int count = Math.min(128, segments.size() - first);
                    Vec3[] points = new Vec3[count * 2];
                    int[] colors = new int[points.length];
                    for (int i = 0; i < count; i++) {
                        var line = segments.get(first + i);
                        points[i * 2] = line.a;
                        points[i * 2 + 1] = line.b;
                        colors[i * 2] = colors[i * 2 + 1] = line.color;
                    }
                    NanoGlow.segments(points, colors, width, S.glow.isEnabled(), depth);
                }
            });
        }

        private static void putPoint(Std140Builder data, Vec3 point) {
            data.putVec4((float) point.x, (float) point.y, (float) point.z, 1);
        }
    }

    private static int palette(double red, double green, double blue, float phase) {
        if (S.colorPreset.is("Love")) return ARGB.color(255, (int)Math.round(red * 255),
                (int)Math.round(green * 255), (int)Math.round(blue * 255));
        int a = VisualPalette.primary(S.colorPreset.getValue(), S.primaryColor.getArgb());
        int b = VisualPalette.secondary(S.colorPreset.getValue(), a, S.secondaryColor.getArgb());
        return VisualWorld.blend(a, b, phase);
    }

    private static void particle(Paint out, Vec3 camera, long now, Particle p) {
        long age = now - p.born;
        if (age <= 0 || age >= p.lifetime) return;
        double t = (double)age / p.lifetime, seconds = age / 1000.0;
        boolean dot = p.type == DOT, burst = p.type == BED_BURST;
        double decay = burst ? .3 : dot ? .5 : .4;
        double fade = Math.min(1, Math.min(t * 10, (1 - t) / decay));
        double size = p.size * (dot ? 1 : burst ? fade : Math.min(1, Math.min(t * 10, (1 - t) * 5)));
        int tint;
        if (burst) {
            int k = Math.floorMod(p.index, 7);
            tint = palette(BED_RED[k], BED_GREEN[k], BED_BLUE[k], k / 6f);
        } else {
            double[] rgb = dot ? DOT_COLOR : HEART_PALETTE[p.variant];
            tint = palette(rgb[0], rgb[1], rgb[2], p.variant / (dot ? 3f : 2f));
            fade *= S.opacity.getFloat() / 100;
            if (dot && S.pulse.isEnabled()) fade *= .5 + .5 * Math.sin(age * .01 * (3 + p.variant * 1.5) + p.index * 2.7);
        }
        if (fade < .02) return;
        int color = ARGB.multiplyAlpha(tint, (float)fade);
        double sway = burst ? .05 : dot ? .15 : .1;
        double x = p.x + seconds * p.velocityX + sway * Math.sin(dot ? seconds * 1.5 + p.index * 1.3 : age * .002 + p.index * 1.7);
        double y = p.y + seconds * p.velocityY + (burst ? -1.5 * seconds * seconds : dot ? 0 : t * 1.5);
        double z = p.z + seconds * p.velocityZ + sway * Math.cos(dot ? seconds * 1.2 + p.index * 2.1 : age * .0015 + p.index * 2.3);
        double yaw = Math.atan2(camera.x - x, camera.z - z);
        if (burst) yaw += Math.PI;
        if (p.type == HEART) yaw += Math.toRadians(age * .1 + p.rotationY);
        double roll = Math.toRadians(burst ? seconds * 40 + p.index * 60 : p.rotationZ);
        Vec3 right = new Vec3(Math.cos(yaw), 0, -Math.sin(yaw));
        Vec3 u = right.scale(Math.cos(roll)).add(0, Math.sin(roll), 0);
        Vec3 v = right.scale(-Math.sin(roll)).add(0, Math.cos(roll), 0);
        Vec3 center = new Vec3(x, y, z);
        if (dot) {
            shape(out, center, u, v, OCTAGON_COS, OCTAGON_SIN, size, color, 0);
            if (S.glow.isEnabled()) shape(out, center, u, v, OCTAGON_COS, OCTAGON_SIN, size, color, 1.4f);
            return;
        }
        int variant = burst ? p.variant : 0, segments = burst ? 20 : 30;
        float width = burst ? S.rainbowLineWidth.getFloat() : 4;
        for (int layer = S.glow.isEnabled() || variant == 2 ? 0 : burst ? 2 : 3; layer >= 0; layer--) {
            double scale = size * (1 + layer * (!burst ? .08 : variant == 2 ? .15 : .1));
            int ink = ARGB.multiplyAlpha(color, layer == 0 ? .9f : (burst ? .25f : .3f) / layer);
            switch (variant) {
                case 0 -> shape(out, center, u, v, HEART_X[segments], HEART_Y[segments], scale / 16, ink, width);
                case 1 -> shape(out, center, u, v, STAR_COS, STAR_SIN, scale / 16, ink, width);
                case 2 -> {
                    shape(out, center, u, v, OCTAGON_COS, OCTAGON_SIN, scale / 2, ink, 0);
                    if (S.glow.isEnabled()) shape(out, center, u, v, OCTAGON_COS, OCTAGON_SIN, scale / 2, ink, 2);
                }
                case 3 -> shape(out, center, u, v, DIAMOND_X, DIAMOND_Y, scale / 16, ink, width);
            }
        }
    }

    private static void shape(Paint out, Vec3 center, Vec3 u, Vec3 v, double[] x, double[] y,
                              double size, int color, float width) {
        Vec3[] fan = width == 0 ? new Vec3[x.length + 1] : null;
        if (fan != null) fan[0] = center;
        Vec3 last = null;
        for (int i = 0; i < x.length; i++) {
            double scale = x == STAR_COS ? size * (i % 2 == 0 ? 12 : 5) : size;
            Vec3 point = center.add((u.x * x[i] + v.x * y[i]) * scale,
                    (u.y * x[i] + v.y * y[i]) * scale, (u.z * x[i] + v.z * y[i]) * scale);
            if (fan != null) fan[i + 1] = point;
            else if (last != null) out.addLine(last, point, color, width);
            last = point;
        }
        if (fan != null) out.addTriangleFan(fan, color);
    }

    private static void rainbow(Paint out, long now, Rainbow bow) {
        double t = (now - bow.born) / S.rainbowDuration.getDouble();
        if (t <= 0 || t >= 1) return;
        float alpha = (float)Math.min(1, Math.min(t / .15, (1 - t) / .4));
        double arc = t < .2 ? Math.pow(t / .2, 2) : 1;
        Vec3 center = new Vec3(bow.x, bow.y, bow.z);
        double yaw = Math.toRadians(bow.yaw);
        Vec3 right = new Vec3(Math.cos(yaw), 0, -Math.sin(yaw));
        float width = S.rainbowLineWidth.getFloat();
        for (int k = 0; k < 7; k++) {
            int color = palette(RAINBOW_RED[k], RAINBOW_GREEN[k], RAINBOW_BLUE[k], k / 6f);
            double radius = 3 + (k - 3) * .15;
            Vec3 last = center.add(right.scale(radius));
            for (int i = 1; i <= 30; i++) {
                double angle = i * Math.PI * arc / 30;
                double x = arc == 1 ? ARC_COS[i] : Math.cos(angle);
                double y = arc == 1 ? ARC_SIN[i] : Math.sin(angle);
                Vec3 point = center.add(right.scale(x * radius)).add(0, y * radius, 0);
                if (!S.glow.isEnabled()) {
                    out.addLine(last, point, ARGB.multiplyAlpha(color, alpha * .15f), width + 3);
                    out.addLine(last, point, ARGB.multiplyAlpha(color, alpha * .30f), width + 1.5f);
                }
                out.addLine(last, point, ARGB.multiplyAlpha(color, alpha * .85f), width);
                last = point;
            }
        }
        if (arc <= .5) return;
        int sparkle = ARGB.multiplyAlpha(palette(1, 1, .8, .5f), alpha * .7f);
        for (int end = 0; end < 2; end++) {
            double angle = end * Math.PI * arc;
            Vec3 anchor = center.add(right.scale(3 * Math.cos(angle))).add(0, 3 * Math.sin(angle), 0);
            for (int i = 0; i < 4; i++) {
                double ray = now * .003 + i * Math.PI / 2;
                out.addLine(anchor, anchor.add(right.scale(.15 * Math.cos(ray))).add(0, .15 * Math.sin(ray), 0), sparkle, width);
            }
        }
    }
}
