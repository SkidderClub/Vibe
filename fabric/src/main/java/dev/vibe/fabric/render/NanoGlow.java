package dev.vibe.fabric.render;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryStack;

/** Round-ended strokes, composited once so adjacent segments don't overbrighten their joins. */
public final class NanoGlow {
    private static final RenderPipeline STROKE = ImpactRenderer.pipeline("nano_stroke", new ColorTargetState(BlendFunction.MAX));
    private static final RenderPipeline SOLID = ImpactRenderer.pipeline(Identifier.fromNamespaceAndPath("vibe", "world/nano_solid"),
            Identifier.fromNamespaceAndPath("vibe", "world/nano_stroke"),
            new ColorTargetState(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA));
    private static final Identifier BLIT = Identifier.fromNamespaceAndPath("vibe", "world/nano_composite");
    private static final RenderPipeline COMPOSITE = PipelineWarmup.add(RenderPipeline.builder().withLocation(BLIT)
            .withVertexShader("core/screentriangle").withFragmentShader(BLIT)
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA))
            .withCull(false).withPrimitiveTopology(PrimitiveTopology.TRIANGLES).build());
    private static final int CAPACITY = 256;
    private static final Vec3[] CIRCLE = new Vec3[192];
    private static final List<Stroke> strokes = new ArrayList<>();
    private static TextureTarget layer;

    static {
        for (int i = 0; i < CIRCLE.length; i++) {
            double angle = Math.TAU * i / CIRCLE.length;
            CIRCLE[i] = new Vec3(Math.cos(angle), Math.sin(angle), 0);
        }
    }

    private NanoGlow() {}

    private enum Pattern { PATH, DOTS, PAIRS }
    private record Stroke(Vec3[] points, int[] colors, Matrix4f view, boolean loop, Pattern pattern,
                          float width, float radius, float strength, float brightness, boolean depth) {}

    public static void begin() { strokes.clear(); }

    static void ring(Matrix4f view, int color, float width, float radius, float strength, boolean depth) {
        int[] colors = new int[CIRCLE.length];
        Arrays.fill(colors, color);
        strokes.add(new Stroke(CIRCLE, colors, view, true, Pattern.PATH, width, radius, strength, .55f, depth));
    }

    public static void path(Vec3[] points, int[] colors, boolean loop, boolean dots, float width) {
        queue(points, colors, loop, dots ? Pattern.DOTS : Pattern.PATH, width, 14, .75f, .55f, true);
    }

    static void path(Vec3[] points, int color, boolean loop, float width, boolean glow, boolean depth) {
        if (points.length < 2) return;
        int[] colors = new int[points.length];
        Arrays.fill(colors, color);
        queue(points, colors, loop, Pattern.PATH, width, glow ? 14 : 1, glow ? .75f : 0, glow ? .55f : 0, depth);
    }

    static void segments(Vec3[] points, int[] colors, float width, boolean glow, boolean depth) {
        if (points.length == 0) return;
        queue(points, colors, false, Pattern.PAIRS, width, glow ? 14 : 1, glow ? .75f : 0, glow ? .55f : 0, depth);
    }

    public static void dashed(Vec3[] points, int[] colors, float width) {
        queue(points, colors, false, Pattern.PAIRS, width, 14, .75f, .55f, true);
    }

    static void lines(Vec3[] points, int[] colors, float width, boolean depth) {
        queue(points, colors, false, Pattern.PAIRS, width, 1, 0, 0, depth);
    }

    static void segments(List<Vec3> points, int color, float width, boolean glow) {
        for (int first = 0; first < points.size(); first += CAPACITY) {
            var batch = points.subList(first, Math.min(points.size(), first + CAPACITY)).toArray(Vec3[]::new);
            int[] colors = new int[batch.length];
            Arrays.fill(colors, color);
            if (glow) dashed(batch, colors, width);
            else lines(batch, colors, width, true);
        }
    }

    static void outline(VoxelShape shape, BlockPos origin, int start, int end, float width, boolean depth) {
        var points = new ArrayList<Vec3>();
        var colors = new ArrayList<Integer>();
        shape.forAllEdges((x, y, z, u, v, w) -> {
            points.add(new Vec3(origin.getX() + x, origin.getY() + y, origin.getZ() + z));
            points.add(new Vec3(origin.getX() + u, origin.getY() + v, origin.getZ() + w));
            boolean reverse = ((x >= .5 ? 1 : 0) + (y >= .5 ? 1 : 0) + (z >= .5 ? 1 : 0)) % 2 == 1;
            colors.add(reverse ? end : start);
            colors.add(reverse ? start : end);
        });
        for (int first = 0; first < points.size(); first += CAPACITY) {
            int last = Math.min(points.size(), first + CAPACITY);
            Vec3[] batch = points.subList(first, last).toArray(Vec3[]::new);
            int[] colorsBatch = new int[batch.length];
            for (int i = 0; i < batch.length; i++) colorsBatch[i] = colors.get(first + i);
            queue(batch, colorsBatch, false, Pattern.PAIRS, width, 14, .75f, .55f, depth);
        }
    }

    private static void queue(Vec3[] points, int[] colors, boolean loop, Pattern pattern,
                              float width, float radius, float strength, float brightness, boolean depth) {
        if (points.length > CAPACITY || points.length != colors.length) throw new IllegalArgumentException("Invalid glow path");
        strokes.add(new Stroke(points, colors, null, loop, pattern, width, radius, strength, brightness, depth));
    }

    /** Trace the visible outline of a convex model, including its apex when seen from the side. */
    static void cone(Vec3[] rim, int[] colors, Vec3 peak, CameraRenderState camera, float width) {
        var matrix = WorldProjection.view(camera);
        var projected = new ArrayList<ProjectedPoint>(rim.length + 1);
        for (int i = 0; i <= rim.length; i++) {
            Vec3 point = i == rim.length ? peak : rim[i];
            Vec3 relative = point.subtract(camera.pos);
            Vector4f clip = matrix.transform(new Vector4f((float)relative.x, (float)relative.y, (float)relative.z, 1));
            if (clip.w <= .001f) return;
            projected.add(new ProjectedPoint(point, i == rim.length ? 0 : colors[i], clip.x / clip.w, clip.y / clip.w));
        }
        projected.sort(java.util.Comparator.comparingDouble(ProjectedPoint::x).thenComparingDouble(ProjectedPoint::y));
        var hull = new ArrayList<ProjectedPoint>();
        for (var point : projected) appendHull(hull, point, 0);
        int lower = hull.size();
        for (int i = projected.size() - 2; i >= 0; i--) appendHull(hull, projected.get(i), lower - 1);
        if (hull.size() < 3) return;
        hull.removeLast();
        for (int i = 0; i < hull.size(); i++) {
            if (hull.get(i).world != peak) continue;
            var left = hull.get(Math.floorMod(i - 1, hull.size()));
            var right = hull.get((i + 1) % hull.size());
            // Each cone flank carries the color of its own rim. A shared apex
            // color would tint one entire side away from the adjacent fill.
            dashed(new Vec3[]{left.world, peak, peak, right.world},
                    new int[]{left.color, left.color, right.color, right.color}, width);
            return;
        }
    }

    private record ProjectedPoint(Vec3 world, int color, float x, float y) {}

    private static void appendHull(ArrayList<ProjectedPoint> hull, ProjectedPoint point, int floor) {
        while (hull.size() >= floor + 2) {
            var a = hull.get(hull.size() - 2);
            var b = hull.getLast();
            if ((b.x - a.x) * (point.y - a.y) - (b.y - a.y) * (point.x - a.x) > 0) break;
            hull.removeLast();
        }
        hull.add(point);
    }

    public static void render(RenderTarget main, CameraRenderState camera) {
        boolean halos = !ParticleGlow.isEmpty() && ParticleGlow.active();
        if (strokes.isEmpty() && !halos || !main.hasDepth()) {
            close();
            return;
        }
        boolean glowing = halos || strokes.stream().anyMatch(stroke -> stroke.strength > 0);
        if (glowing) {
            layer = ImpactRenderer.target(layer, main);
            // JOML's no-arg Vector4f starts with w=1. The mask must start transparent.
            RenderSystem.getDevice().createCommandEncoder().clearColorTexture(layer.getColorTexture(), new Vector4f(0f));
        }
        var depth = main.getDepthTextureView();
        var world = WorldProjection.view(camera);
        if (halos) ParticleGlow.draw(layer, depth, camera);
        for (var stroke : strokes) try (var stack = MemoryStack.stackPush()) {
            int n = stroke.points.length;
            // Torus points are in local space. Cosmetic paths are already in world space.
            var transform = stroke.view == null ? world : new Matrix4f(WorldProjection.projection(camera)).mul(stroke.view);
            var origin = stroke.view == null ? camera.pos : Vec3.ZERO;
            var data = Std140Builder.onStack(stack, 112 + CAPACITY * 32).putMat4f(transform)
                    .putVec4(main.width, main.height, stroke.width * .5f, stroke.radius)
                    .putVec4(stroke.strength, stroke.depth ? 1 : 0, stroke.pattern.ordinal(), n)
                    .putVec4(stroke.brightness, 0, 0, 0);
            for (int i = 0; i < n; i++) {
                var p = stroke.points[i];
                int c = stroke.colors[i];
                data.putVec4((float)(p.x - origin.x), (float)(p.y - origin.y), (float)(p.z - origin.z), 1)
                        .putVec4((c >> 16 & 255) / 255f, (c >> 8 & 255) / 255f, (c & 255) / 255f, (c >>> 24) / 255f);
            }
            for (int i = n; i < CAPACITY; i++) data.putVec4(0,0,0,0).putVec4(0,0,0,0);
            int segments = switch (stroke.pattern) {
                case PATH -> stroke.loop ? n : n - 1;
                case DOTS -> n;
                case PAIRS -> n / 2;
            };
            boolean solid = stroke.strength == 0;
            ImpactRenderer.draw(solid ? main : layer, solid ? SOLID : STROKE, depth, depth, data, segments * 6);
        }
        if (glowing) ImpactRenderer.draw(main, COMPOSITE, layer.getColorTextureView(), null, null, 3);
    }

    public static void close() {
        strokes.clear();
        if (layer != null) layer.destroyBuffers();
        layer = null;
    }
}
