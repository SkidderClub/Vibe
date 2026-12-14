package dev.vibe.fabric.render;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.hitmarker.HitParticleSettings;
import java.awt.Color;
import java.util.ArrayDeque;
import java.util.concurrent.ThreadLocalRandom;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

final class BlockDebris {
    private static final HitParticleSettings settings = VibeFabric.MODULES.visuals.debris.particles;
    private final ArrayDeque<Particle> particles = new ArrayDeque<>();
    private record Pending(BlockPos pos, BlockState state, int retries) {}
    private final ArrayDeque<Pending> pending = new ArrayDeque<>();
    private long last;

    boolean queue(BlockPos pos, BlockState state) {
        if (pending.size() >= 128) return false;
        pending.add(new Pending(pos.immutable(), state, 4));
        return true;
    }

    void clear() {
        particles.clear();
        pending.clear();
        last = 0;
    }

    private void emit(BlockPos pos, BlockState state) {
        long now = System.nanoTime() / 1_000_000;
        if (now - last < settings.delay.getInt()) return;
        last = now;
        var random = ThreadLocalRandom.current();
        for (int i = 0; i < settings.count.getInt(); i++) {
            double angle = random.nextDouble() * Math.TAU;
            double speed = settings.speed.getDouble() * random.nextDouble(.3, 1) * .075;
            Vec3 velocity = new Vec3(Math.cos(angle) * speed, settings.lift.getDouble() * random.nextDouble(.03, .075),
                    Math.sin(angle) * speed);
            Vec3 start = Vec3.atCenterOf(pos).add(random.nextDouble(-.3, .3), .2, random.nextDouble(-.3, .3));
            particles.add(new Particle(start, velocity, settings.size.getFloat() * random.nextFloat(.75f, 1.25f),
                    now, settings.lifetime.getInt() * random.nextDouble(.8, 1.15), random.nextFloat(), state));
        }
        while (particles.size() > settings.limit.getInt()) particles.removeFirst();
    }

    void tick(ClientLevel level) {
        if (!VibeFabric.MODULES.visuals.blockDebris.active()) { clear(); return; }
        long now = System.nanoTime() / 1_000_000;
        for (int i = pending.size(); i > 0; i--) {
            Pending effect = pending.removeFirst();
            if (!level.hasChunkAt(effect.pos)) continue;
            if (level.getBlockState(effect.pos).getBlock() != effect.state.getBlock()) emit(effect.pos, effect.state);
            else if (effect.retries > 1) pending.add(new Pending(effect.pos, effect.state, effect.retries - 1));
        }
        particles.removeIf(p -> now - p.time >= p.life || !level.hasChunkAt(BlockPos.containing(p.at)));
        while (particles.size() > settings.limit.getInt()) particles.removeFirst();
        for (Particle p : particles) {
            Vec3 velocity = p.velocity.add(0, -settings.gravity.getDouble() / 400, 0);
            Vec3 delta = Entity.collideBoundingBox(CollisionContext.empty(), velocity,
                    AABB.ofSize(p.at, 2 * p.size, 2 * p.size, 2 * p.size), level, java.util.List.of());
            p.previous = p.at;
            p.at = p.at.add(delta);
            double bounce = settings.bounce.getDouble();
            double friction = delta.y != velocity.y && velocity.y < 0 ? 1 - settings.friction.getDouble() : 1;
            p.velocity = new Vec3(velocity.x * friction * (delta.x == velocity.x ? 1 : -bounce),
                    velocity.y * (delta.y == velocity.y ? 1 : -bounce),
                    velocity.z * friction * (delta.z == velocity.z ? 1 : -bounce))
                    .scale(Math.exp(-settings.drag.getDouble() * .05));
        }
    }

    void draw(LevelSubmitContext context) {
        var p = settings;
        var client = Minecraft.getInstance();
        var camera = context.levelState().cameraRenderState;
        var pose = context.poseStack();
        long now = System.nanoTime() / 1_000_000;
        for (Particle part : particles) {
            float age = progress(now, part.time, part.life);
            int color = switch (p.colorMode.getValue()) {
                case "Fade" -> VisualWorld.blend(p.color.getArgb(), p.endColor.getArgb(), age);
                case "Rainbow" -> Color.HSBtoRGB((part.seed + age * .3f) % 1, .65f, 1);
                default -> p.color.getArgb();
            };
            float remaining = Math.min(1, (1 - age) / .4f);
            float opacity = fade(1 - remaining, p.fade.isEnabled(), p.easing.getValue());
            Vec3 at = part.previous.lerp(part.at, camera.cameraEntityPartialTicks);
            if (p.glow.isEnabled()) {
                var glow = Gizmos.point(at, VisualWorld.alpha(color, opacity * p.glowStrength.getFloat() * .19f),
                        part.size * 70 * p.glowRadius.getFloat());
                if (p.throughWalls.isEnabled()) glow.setAlwaysOnTop();
            }
            if (p.throughWalls.isEnabled()) Gizmos.point(at, VisualWorld.alpha(color, opacity), part.size * 70).setAlwaysOnTop();
            var sprite = client.getModelManager().getBlockStateModelSet().getParticleMaterial(part.state).sprite();
            float size = part.size;
            float u = part.seed * .75f, v = (1 - part.seed) * .75f;
            int tint = VisualWorld.alpha(VisualWorld.blend(0xffffffff, color, .35f), opacity);
            pose.pushPose();
            try {
                pose.translate(at.subtract(camera.pos));
                pose.rotate(client.gameRenderer.mainCamera().rotation());
                pose.rotate(com.mojang.math.Axis.ZP, part.seed * 6 + age * 5);
                context.submitNodeCollector().submitCustomGeometry(pose, RenderTypes.entityTranslucent(sprite.atlasLocation(), false),
                        (matrix, out) -> {
                            for (int corner = 0; corner < 4; corner++) {
                                boolean right = corner == 1 || corner == 2, top = corner >= 2;
                                out.addVertex(matrix, right ? size : -size, top ? size : -size, 0)
                                        .setColor(tint).setUv(sprite.getU(u + (right ? .25f : 0)), sprite.getV(v + (top ? 0 : .25f)))
                                        .setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY)
                                        .setLight(0xf000f0).setNormal(matrix, 0, 0, 1);
                            }
                        });
            } finally { pose.popPose(); }
        }
    }

    private static float progress(long now, long start, double lifetime) {
        return (float)Math.clamp((now - start) / lifetime, 0, 1);
    }

    private static float fade(float t, boolean on, String easing) {
        if (!on) return 1;
        return switch (easing) {
            case "Ease In" -> 1 - t * t;
            case "Ease Out" -> (1 - t) * (1 - t);
            case "Smooth" -> 1 - t * t * (3 - 2 * t);
            default -> 1 - t;
        };
    }

    private static final class Particle {
        Vec3 at, previous, velocity;
        final float size, seed;
        final BlockState state;
        final long time;
        final double life;

        Particle(Vec3 at, Vec3 velocity, float size, long time, double life, float seed, BlockState state) {
            this.state = state;
            this.at = this.previous = at;
            this.velocity = velocity;
            this.size = size;
            this.time = time;
            this.life = life;
            this.seed = seed;
        }
    }
}
