package dev.vibe.fabric.render;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import dev.vibe.ambience.AmbienceSettings;
import dev.vibe.ambience.FireflySwarm;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryStack;

/** Legacy's swept-collision swarm and additive sprite and ribbon shader. */
final class LegacyFireflies {
    private static final int CAPACITY = 128;
    private static final RenderPipeline GLOW = ImpactRenderer.pipeline("ambience_glow",
            new ColorTargetState(new BlendFunction(BlendFactor.SRC_ALPHA, BlendFactor.ONE, BlendFactor.ZERO, BlendFactor.ONE)));
    private final FireflySwarm swarm = new FireflySwarm();

    void clear() { swarm.clear(); }
    boolean visible() { return !swarm.flies().isEmpty(); }

    void tick(Minecraft client, AmbienceSettings.Fireflies settings) {
        if (settings.nightOnly.isEnabled() && client.gameRenderer.gameRenderState().levelRenderState.skyRenderState.starBrightness <= .0075f) {
            clear();
            return;
        }
        Entity view = client.getCameraEntity() == null ? client.player : client.getCameraEntity();
        var camera = client.gameRenderer.mainCamera();
        Vec3 center = camera.position();
        if (center.equals(Vec3.ZERO)) center = view.getEyePosition();
        var space = new BlockSpace(client.level, view, center, new Vec3(camera.forwardVector()));
        swarm.tick(center.x, center.y - view.getEyeHeight() * .5, center.z, settings, space);
    }

    void render(RenderTarget main, CameraRenderState camera, AmbienceSettings.Fireflies settings) {
        if (swarm.flies().isEmpty() || camera.isPanoramicMode || !main.hasDepth()) return;
        float partial = camera.cameraEntityPartialTicks;
        Vec3 right = new Vec3(new Vector3f(1, 0, 0).rotate(camera.orientation));
        Vec3 up = new Vec3(new Vector3f(0, 1, 0).rotate(camera.orientation));
        var trails = new ArrayList<Quad>();
        var sprites = new ArrayList<Quad>();
        float glow = settings.glow.getFloat();
        int length = Math.min(FireflySwarm.HISTORY - 1, Math.round(settings.trail.getFloat() * 20));
        for (FireflySwarm.Fly fly : swarm.flies()) {
            float opacity = fly.visibility(partial);
            if (opacity <= 0) continue;
            Vec3 point = new Vec3(fly.previousX + (fly.x - fly.previousX) * partial,
                    fly.previousY + (fly.y - fly.previousY) * partial,
                    fly.previousZ + (fly.z - fly.previousZ) * partial).subtract(camera.pos);
            Vec3 a = point;
            int samples = Math.min(length, fly.samples - 1);
            for (int i = 0; i < samples; i++) {
                int idx = fly.sample(i + 1);
                Vec3 b = new Vec3(fly.trailX[idx], fly.trailY[idx], fly.trailZ[idx]).subtract(camera.pos);
                Vec3 offset = b.subtract(a).cross(a.add(b)).normalize().scale(settings.size.getDouble() * 2.3);
                if (offset.lengthSqr() > 0) {
                    float near = 1 - i / (float)samples, far = 1 - (i + 1) / (float)samples;
                    int color = settings.trailColor.getArgb();
                    trails.add(new Quad(a.subtract(offset), a.add(offset), b.add(offset), b.subtract(offset),
                            alpha(color, opacity * near * near * .6f), alpha(color, opacity * far * far * .6f)));
                }
                a = b;
            }
            float pulse = (float)(.6 + .4 * Math.pow(Math.sin((fly.age + partial) * .065 + fly.seed), 2));
            double size = settings.size.getDouble() * 5;
            Vec3 x = right.scale(size), y = up.scale(size);
            int color = alpha(settings.color.getArgb(), opacity * pulse);
            sprites.add(new Quad(point.subtract(x).subtract(y), point.add(x).subtract(y),
                    point.add(x).add(y), point.subtract(x).add(y), color, color));
        }
        draw(main, camera, trails, true, glow);
        draw(main, camera, sprites, false, glow);
    }

    private static void draw(RenderTarget main, CameraRenderState camera, List<Quad> quads, boolean trail, float glow) {
        var transform = WorldProjection.view(camera);
        var depth = main.getDepthTextureView();
        for (int start = 0; start < quads.size(); start += CAPACITY) {
            int count = Math.min(CAPACITY, quads.size() - start);
            try (var stack = MemoryStack.stackPush()) {
                var data = Std140Builder.onStack(stack, 80 + CAPACITY * 96)
                        .putMat4f(transform).putVec4(glow, trail ? 1 : 0, 0, 0);
                for (int i = 0; i < count; i++) {
                    var q = quads.get(start + i);
                    point(data, q.a); point(data, q.b); point(data, q.c); point(data, q.d);
                    color(data, q.first); color(data, q.last);
                }
                for (int i = count * 6; i < CAPACITY * 6; i++) data.putVec4(0, 0, 0, 0);
                ImpactRenderer.draw(main, GLOW, depth, depth, data, count * 6);
            }
        }
    }

    private static void point(Std140Builder data, Vec3 point) {
        data.putVec4((float)point.x, (float)point.y, (float)point.z, 1);
    }

    private static void color(Std140Builder data, int color) {
        data.putVec4((color >> 16 & 255) / 255f, (color >> 8 & 255) / 255f, (color & 255) / 255f, (color >>> 24) / 255f);
    }

    private static int alpha(int color, float opacity) {
        return (color & 0x00ffffff) | (Math.round((color >>> 24) * opacity) << 24);
    }

    private record Quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int first, int last) { }

    private record BlockSpace(ClientLevel level, Entity viewer, Vec3 eye, Vec3 direction) implements FireflySwarm.Space {
        @Override public boolean inView(double x, double y, double z) {
            // Keep a margin outside the view so turns do not reveal sudden holes.
            Vec3 offset = new Vec3(x - eye.x, y - eye.y, z - eye.z);
            return offset.lengthSqr() < 4 || offset.dot(direction) > offset.length() * .28;
        }

        @Override public boolean available(double x, double y, double z) {
            var pos = BlockPos.containing(x, y, z);
            return !level.isOutsideBuildHeight(pos) && level.hasChunkAt(pos) && level.getFluidState(pos).isEmpty();
        }

        @Override public boolean loaded(AABB box) {
            return level.hasChunksAt(BlockPos.containing(box.minX - 1, box.minY, box.minZ - 1),
                    BlockPos.containing(box.maxX + 1, box.maxY, box.maxZ + 1));
        }

        @Override public List<VoxelShape> collisions(AABB bounds) {
            if (!loaded(bounds)) return List.of();
            var shapes = new ArrayList<VoxelShape>();
            level.getBlockCollisions(viewer, bounds).forEach(shapes::add);
            return shapes;
        }
    }
}
