package dev.vibe.fabric.render;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import dev.vibe.ambience.AmbienceSettings;
import dev.vibe.ambience.FireflySwarm;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Vector3f;

/** Legacy's swept-collision swarm and additive sprite and ribbon shader. */
final class LegacyFireflies {
    private static final RenderType SPRITE = glowType(false), TRAIL = glowType(true);
    private final FireflySwarm swarm = new FireflySwarm();

    private static RenderType glowType(boolean trail) {
        String name = trail ? "firefly_trail" : "firefly";
        var blend = new BlendFunction(BlendFactor.SRC_ALPHA, BlendFactor.ONE, BlendFactor.ZERO, BlendFactor.ONE);
        var builder = RenderPipeline.builder().withLocation(Identifier.fromNamespaceAndPath("vibe", "world/" + name))
                .withVertexShader("core/position_tex_color")
                .withFragmentShader(Identifier.fromNamespaceAndPath("vibe", "world/ambience_glow"))
                .withBindGroupLayout(BindGroupLayouts.PROJECTION).withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR).withPrimitiveTopology(PrimitiveTopology.QUADS)
                .withDepthStencilState(new DepthStencilState(DepthStencilState.DEFAULT.depthTest(), false))
                .withCull(false).withColorTargetState(new ColorTargetState(blend));
        if (trail) builder.withShaderDefine("TRAIL");
        return RenderType.create("vibe_" + name, RenderSetup.nonOitBuilder(builder.build()).createRenderSetup());
    }

    void clear() { swarm.clear(); }

    void tick(Minecraft client, AmbienceSettings.Fireflies settings) {
        if (settings.nightOnly.isEnabled() && client.gameRenderer.gameRenderState().levelRenderState.skyRenderState.starBrightness <= .0075f) {
            clear();
            return;
        }
        Entity view = client.getCameraEntity() == null ? client.player : client.getCameraEntity();
        Vec3 center = client.gameRenderer.mainCamera().position();
        if (center.equals(Vec3.ZERO)) center = view.getEyePosition();
        swarm.tick(center.x, center.y - view.getEyeHeight() * .5, center.z, settings, new BlockSpace(client.level, view));
    }

    void submit(LevelSubmitContext context, AmbienceSettings.Fireflies settings) {
        var camera = context.levelState().cameraRenderState;
        if (swarm.flies().isEmpty() || camera.isPanoramicMode) return;
        float partial = camera.cameraEntityPartialTicks;
        Vec3 right = new Vec3(new Vector3f(1, 0, 0).rotate(camera.orientation));
        Vec3 up = new Vec3(new Vector3f(0, 1, 0).rotate(camera.orientation));
        var trails = new ArrayList<Quad>();
        var sprites = new ArrayList<Quad>();
        float glow = Math.round(settings.glow.getFloat() * 64) * 2;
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
        draw(context, trails, TRAIL, glow);
        draw(context, sprites, SPRITE, glow);
    }

    private static void draw(LevelSubmitContext context, List<Quad> quads, RenderType type, float glow) {
        if (quads.isEmpty()) return;
        context.submitNodeCollector().submitCustomGeometry(new PoseStack(), type, (matrix, out) -> {
            for (Quad quad : quads) {
                out.addVertex(matrix, (float)quad.a.x, (float)quad.a.y, (float)quad.a.z).setUv(0, glow).setColor(quad.first);
                out.addVertex(matrix, (float)quad.b.x, (float)quad.b.y, (float)quad.b.z).setUv(1, glow).setColor(quad.first);
                out.addVertex(matrix, (float)quad.c.x, (float)quad.c.y, (float)quad.c.z).setUv(1, glow + 1).setColor(quad.last);
                out.addVertex(matrix, (float)quad.d.x, (float)quad.d.y, (float)quad.d.z).setUv(0, glow + 1).setColor(quad.last);
            }
        });
    }

    private static int alpha(int color, float opacity) {
        return (color & 0x00ffffff) | (Math.round((color >>> 24) * opacity) << 24);
    }

    private record Quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int first, int last) { }

    private record BlockSpace(ClientLevel level, Entity viewer) implements FireflySwarm.Space {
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
