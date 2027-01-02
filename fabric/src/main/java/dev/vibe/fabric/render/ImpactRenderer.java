package dev.vibe.fabric.render;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.vibe.fabric.VibeFabric;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.system.MemoryStack;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.joml.Matrix4f;

/** Render the Legacy hit materials before the first-person hand can clear world depth. */
final class ImpactRenderer {
    private static final BindGroupLayout PARAMS = BindGroupLayout.builder().withUniform("Impact", UniformType.UNIFORM_BUFFER).build();
    private static final RenderPipeline TORUS = pipeline("hit_torus", false), GHOST = pipeline("hit_ghost", true);
    private static final RenderPipeline SKELETON = pipeline("skeleton", true);

    static void skeleton(RenderTarget main, Std140Builder data, int count) {
        draw(main, SKELETON, main.getDepthTextureView(), main.getDepthTextureView(), data, count);
    }

    private static final RenderPipeline SPRITE = sprites(false), HALO = sprites(true);
    private static final Identifier GLOW_ID = Identifier.fromNamespaceAndPath("vibe", "world/hit_glow");
    private static final RenderPipeline GLOW = PipelineWarmup.add(RenderPipeline.builder().withLocation(GLOW_ID)
            .withVertexShader("core/screentriangle").withFragmentShader(GLOW_ID)
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA))
            .withCull(false).withPrimitiveTopology(PrimitiveTopology.TRIANGLES).build());
    private static final dev.vibe.fabric.module.HitmarkerSettings S = VibeFabric.MODULES.visuals.hit;
    private TextureTarget scene, mask;
    private net.minecraft.client.renderer.texture.TextureResources lettering;
    private final java.util.List<Sprite> batch = new java.util.ArrayList<>();

    private static RenderPipeline sprites(boolean additive) {
        var id = Identifier.fromNamespaceAndPath("vibe", "world/hit_sprite");
        return PipelineWarmup.add(RenderPipeline.builder().withLocation(additive ? Identifier.fromNamespaceAndPath("vibe", "world/hit_halo") : id)
                .withVertexShader(id).withFragmentShader(id)
                .withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER1).withBindGroupLayout(PARAMS)
                .withColorTargetState(new ColorTargetState(additive ? BlendFunction.ADDITIVE : BlendFunction.TRANSLUCENT))
                .withCull(false).withPrimitiveTopology(PrimitiveTopology.TRIANGLES).build());
    }

    private static net.minecraft.client.renderer.texture.TextureResources atlas() {
        int resolution = 4;
        int width = 160 * resolution, height = 40 * HitmarkerEffects.WORDS.length * resolution;
        var image = new java.awt.image.BufferedImage(width, height, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        var g = image.createGraphics();
        try {
            g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(java.awt.RenderingHints.KEY_FRACTIONALMETRICS, java.awt.RenderingHints.VALUE_FRACTIONALMETRICS_ON);
            g.scale(resolution, resolution);
            var font = new java.awt.Font(java.awt.Font.SANS_SERIF, java.awt.Font.BOLD | java.awt.Font.ITALIC, 28);
            for (int i = 0; i < HitmarkerEffects.WORDS.length; i++) {
                var outline = font.createGlyphVector(g.getFontRenderContext(), HitmarkerEffects.WORDS[i]).getOutline();
                var bounds = outline.getBounds2D();
                double x = 80 - bounds.getCenterX(), y = i * 40 + 20 - bounds.getCenterY();
                g.translate(x, y);
                g.setColor(java.awt.Color.BLACK);
                g.setStroke(new java.awt.BasicStroke(3));
                g.draw(outline);
                g.setColor(java.awt.Color.WHITE);
                g.fill(outline);
                g.translate(-x, -y);
            }
        } finally { g.dispose(); }
        try (var pixels = new com.mojang.blaze3d.platform.NativeImage(width, height, true)) {
            for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) pixels.setPixel(x, y, image.getRGB(x, y));
            return net.minecraft.client.renderer.texture.TextureResources.from2dImage(() -> "Vibe comic words", pixels);
        }
    }

    private record Sprite(Vec3 position, float width, float height, float angle, int glyph, boolean walls, int color) {}

    void sprite(Vec3 at, float width, float height, float angle, int glyph, boolean walls, int color) {
        batch.add(new Sprite(at, width, height, angle, glyph, walls, color));
    }

    void flush(RenderTarget main, CameraRenderState camera, boolean additive) {
        if (batch.isEmpty()) return;
        if (lettering == null) lettering = atlas();
        for (int start = 0; start < batch.size(); start += 128) {
            int count = Math.min(128, batch.size() - start);
            try (var stack = MemoryStack.stackPush()) {
                var data = Std140Builder.onStack(stack, 128 + 128 * 48)
                        .putMat4f(WorldProjection.projection(camera)).putMat4f(camera.viewRotationMatrix);
                for (int i = 0; i < count; i++) {
                    var item = batch.get(start + i);
                    Vec3 d = item.position.subtract(camera.pos);
                    int c = item.color;
                    data.putVec4((float)d.x, (float)d.y, (float)d.z, item.width)
                            .putVec4(item.angle, item.height, item.glyph, item.walls ? 1 : 0)
                            .putVec4((c >> 16 & 255) / 255f, (c >> 8 & 255) / 255f, (c & 255) / 255f, (c >>> 24) / 255f);
                }
                for (int i = count * 3; i < 384; i++) data.putVec4(0, 0, 0, 0);
                draw(main, additive ? HALO : SPRITE, lettering.textureView(), main.getDepthTextureView(), data, count * 6);
            }
        }
        batch.clear();
    }

    private static RenderPipeline pipeline(String name, boolean blend) {
        return pipeline(name, blend ? new ColorTargetState(BlendFunction.TRANSLUCENT) : ColorTargetState.DEFAULT);
    }

    static RenderPipeline pipeline(String name, ColorTargetState target) {
        var id = Identifier.fromNamespaceAndPath("vibe", "world/" + name);
        return pipeline(id, id, target);
    }

    static RenderPipeline pipeline(Identifier location, Identifier shader, ColorTargetState target) {
        return PipelineWarmup.add(RenderPipeline.builder().withLocation(location).withVertexShader(shader).withFragmentShader(shader)
                .withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER1).withBindGroupLayout(PARAMS)
                .withColorTargetState(target)
                .withCull(false).withPrimitiveTopology(PrimitiveTopology.TRIANGLES).build());
    }

    static TextureTarget target(TextureTarget old, RenderTarget main) {
        var format = main.getColorTexture().getFormat();
        if (old != null && old.width == main.width && old.height == main.height && old.getColorTexture().getFormat() == format) return old;
        if (old != null) old.destroyBuffers();
        return new TextureTarget("Vibe hit material", main.width, main.height, format, null);
    }

    void begin(RenderTarget main, boolean rings, boolean glow) {
        if (rings && !S.nanoTorus()) {
            scene = target(scene, main);
            scene.copyColorFrom(main);
        } else if (scene != null) { scene.destroyBuffers(); scene = null; }
        if (glow) {
            mask = target(mask, main);
            RenderSystem.getDevice().createCommandEncoder().clearColorTexture(mask.getColorTexture(), new org.joml.Vector4f());
        } else if (mask != null) { mask.destroyBuffers(); mask = null; }
    }

    void close() {
        if (lettering != null) lettering.close();
        lettering = null;
        batch.clear();
        if (scene != null) scene.destroyBuffers();
        if (mask != null) mask.destroyBuffers();
        scene = mask = null;
    }

    private static Matrix4f view(CameraRenderState camera, Vec3 point) {
        var delta = point.subtract(camera.pos);
        return new Matrix4f(camera.viewRotationMatrix).translate((float)delta.x, (float)delta.y, (float)delta.z);
    }

    void torus(RenderTarget main, CameraRenderState camera, Vec3 point, Vec3 look, float age) {
        var view = view(camera, point).rotateY((float)Math.atan2(look.x, look.z))
                .rotateX((float)-Math.atan2(look.y, Math.hypot(look.x, look.z)));
        // Both styles use the centerline of the original expanding torus.
        float remaining = 1 - age;
        float radius = (.6f + 2 * (1 - remaining * remaining * remaining)) * S.torusScale.getFloat();
        if (S.nanoTorus()) {
            NanoGlow.ring(view.scale(radius), VisualWorld.alpha(S.torusColor.getArgb(), 1 - age * age * age),
                    S.torusWidth.getFloat(), S.torusGlowRadius.getFloat(), S.torusGlowStrength.getFloat(), S.torusDepth.isEnabled());
            return;
        }
        try (var stack = MemoryStack.stackPush()) {
            var params = Std140Builder.onStack(stack, 144).putMat4f(WorldProjection.projection(camera)).putMat4f(view)
                    .putVec4(radius, .4f * (1 - age * age * age) * S.torusScale.getFloat(),
                            S.torusNoise.getFloat() / 100, S.torusDepth.isEnabled() ? 1 : 0);
            draw(main, TORUS, scene.getColorTextureView(), main.getDepthTextureView(), params, 10 * 30 * 6);
        }
    }

    void ghost(RenderTarget main, CameraRenderState camera, Frozen frozen, int color, float opacity) {
        var skin = Minecraft.getInstance().getTextureManager().getTexture(frozen.texture).textureView();
        var view = view(camera, frozen.origin);
        for (int pass = 0; pass <= (mask == null ? 0 : 1); pass++) {
            for (int start = 0; start < frozen.vertices.length; start += 288 * 8) {
                try (var stack = MemoryStack.stackPush()) {
                    int floats = Math.min(288 * 8, frozen.vertices.length - start);
                    var data = Std140Builder.onStack(stack, 176 + 288 * 32).putMat4f(WorldProjection.projection(camera)).putMat4f(view)
                            .putVec4((color >> 16 & 255) / 255f, (color >> 8 & 255) / 255f, (color & 255) / 255f, opacity)
                            .putVec4(S.hologramSkin.isEnabled() ? S.hologramSkinOpacity.getFloat() / 100 : 0,
                                    S.hologramGlowStrength.getFloat(), S.hologramBrightness.isEnabled() ? 1 : 0, pass)
                            .putVec4(S.hologramThroughWalls.isEnabled() ? 1 : 0, 1, 0, 0);
                    for (int i = 0; i < 288 * 8; i += 4) {
                        int k = start + i;
                        if (i < floats) data.putVec4(frozen.vertices[k], frozen.vertices[k+1], frozen.vertices[k+2], frozen.vertices[k+3]);
                        else data.putVec4(0, 0, 0, 0);
                    }
                    draw(pass == 0 ? main : mask, GHOST, skin, main.getDepthTextureView(), data, floats / 32 * 6);
                }
            }
        }
    }

    void finish(RenderTarget main) {
        if (mask != null) draw(main, GLOW, mask.getColorTextureView(), null, null, 3);
    }

    static void draw(RenderTarget dest, RenderPipeline pipeline, GpuTextureView color, GpuTextureView depth,
                             Std140Builder data, int count) {
        var device = RenderSystem.getDevice();
        var encoder = device.createCommandEncoder();
        var uniform = data == null ? null : encoder.transientMemory().uploadGpu(data.get(),
                device.getDeviceInfo().limits().minUniformOffsetAlignment(), GpuBuffer.USAGE_UNIFORM);
        try (var pass = encoder.createRenderPass(() -> "Vibe hitmarker", RenderPassLayouts.COLOR_ONLY,
                dest.getColorTextureView(), new GpuTextureView[0])) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline, pass.activeSubpass()));
            if (uniform != null) pass.setUniform("Impact", uniform);
            pass.setUniform("Sampler0", color, RenderSystem.getSamplerCache().getClampToEdge(
                    pipeline == GHOST || color == depth ? FilterMode.NEAREST : FilterMode.LINEAR));
            if (depth != null) pass.setUniform("Sampler1", depth, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
            pass.draw(count, 1, 0, 0);
        }
    }

    record Frozen(Vec3 origin, Identifier texture, float[] vertices) {}

    static Frozen freeze(SkeletalRenderer.AvatarPose pose) {
        var capture = new Capture();
        pose.model().setupAnim(pose.state());
        pose.model().renderToBuffer(pose.transform(), capture, 0, 0, -1);
        return new Frozen(pose.origin(), pose.state().skin.body().texturePath(),
                java.util.Arrays.copyOf(capture.data, capture.offset + 8));
    }

    private static final class Capture implements VertexConsumer {
        float[] data = new float[288 * 8];
        int offset = -8;
        public VertexConsumer addVertex(float x, float y, float z) {
            offset += 8;
            if (offset >= data.length) data = java.util.Arrays.copyOf(data, data.length * 2);
            data[offset] = x; data[offset+1] = y; data[offset+2] = z;
            return this;
        }
        public VertexConsumer setNormal(float x, float y, float z) {
            data[offset+4] = x; data[offset+5] = y; data[offset+6] = z;
            return this;
        }
        public VertexConsumer setUv(float u, float v) { data[offset+3] = u; data[offset+7] = v; return this; }
        public VertexConsumer setUv1(int u, int v) { return this; }
        public VertexConsumer setUv2(int u, int v) { return this; }
        public VertexConsumer setUv3(float u, float v) { return this; }
        public VertexConsumer setColor(int color) { return this; }
        public VertexConsumer setColor(int r, int g, int b, int a) { return this; }
        public VertexConsumer setLineWidth(float width) { return this; }
    }
}
