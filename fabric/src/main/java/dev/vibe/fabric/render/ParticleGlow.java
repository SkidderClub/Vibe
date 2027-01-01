package dev.vibe.fabric.render;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.vibe.fabric.VibeFabric;
import java.util.ArrayList;
import java.util.List;
import java.util.WeakHashMap;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.SpriteContents;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryStack;

/** Halos in the colors of the particles. They join the N an o layer, where the brightest one wins instead of adding up to white. */
public final class ParticleGlow {
    private static final RenderPipeline HALO = ImpactRenderer.pipeline("particle_glow", new ColorTargetState(BlendFunction.MAX));
    private static final int CAPACITY = 240, LIMIT = 4800;
    private static final List<Halo> halos = new ArrayList<>();
    /** The average color of a sprite, since most particles are drawn without a tint of their own. */
    private static final WeakHashMap<SpriteContents, float[]> colors = new WeakHashMap<>();

    private record Halo(double x, double y, double z, float size, float r, float g, float b, float a) { }

    /** Implemented by every sprite. */
    public interface Pixels { NativeImage vibe$pixels(); }

    private ParticleGlow() { }

    public static boolean active() { return VibeFabric.MODULES.visuals.particleModifier.glowing(); }
    static boolean isEmpty() { return halos.isEmpty(); }
    public static void begin() { halos.clear(); }

    public static void add(double x, double y, double z, float size, SpriteContents sprite, float r, float g, float b, float alpha) {
        if (halos.size() >= LIMIT || size <= 0 || alpha <= 0) return;
        float[] tone = colors.get(sprite);
        if (tone == null) {
            // While resources reload, particles can still hold sprites of the old atlas, whose pixels are already freed.
            if (((Pixels)(Object)sprite).vibe$pixels().isClosed()) return;
            colors.put(sprite, tone = tone(sprite));
        }
        r *= tone[0];
        g *= tone[1];
        b *= tone[2];
        // Dark colors are lifted until they shine.
        float brightest = Math.max(.001f, Math.max(r, Math.max(g, b)));
        float lift = Math.max(1, .85f / brightest);
        float strength = Math.min(1, alpha) * Math.min(1, .35f + brightest);
        halos.add(new Halo(x, y, z, size, Math.min(1, r * lift), Math.min(1, g * lift), Math.min(1, b * lift), strength));
    }

    private static float[] tone(SpriteContents sprite) {
        var image = ((Pixels)(Object)sprite).vibe$pixels();
        double r = 0, g = 0, b = 0, weight = 0;
        for (int y = 0; y < Math.min(image.getHeight(), sprite.height()); y++)
            for (int x = 0; x < Math.min(image.getWidth(), sprite.width()); x++) {
                int color = image.getPixel(x, y), a = color >>> 24;
                r += (color >> 16 & 255) * a;
                g += (color >> 8 & 255) * a;
                b += (color & 255) * a;
                weight += a * 255;
            }
        return weight == 0 ? new float[]{1, 1, 1} : new float[]{(float)(r / weight), (float)(g / weight), (float)(b / weight)};
    }

    static void draw(RenderTarget layer, GpuTextureView depth, CameraRenderState camera) {
        var right = new Vector3f(1, 0, 0).rotate(camera.orientation);
        var up = new Vector3f(0, 1, 0).rotate(camera.orientation);
        var transform = WorldProjection.view(camera);
        for (int start = 0; start < halos.size(); start += CAPACITY) {
            int count = Math.min(CAPACITY, halos.size() - start);
            try (var stack = MemoryStack.stackPush()) {
                var data = Std140Builder.onStack(stack, 96 + CAPACITY * 32).putMat4f(transform)
                        .putVec4(right.x, right.y, right.z, 0).putVec4(up.x, up.y, up.z, 0);
                for (int i = 0; i < count; i++) {
                    var halo = halos.get(start + i);
                    data.putVec4((float)(halo.x - camera.pos.x), (float)(halo.y - camera.pos.y), (float)(halo.z - camera.pos.z), halo.size * 3.4f)
                            .putVec4(halo.r, halo.g, halo.b, halo.a);
                }
                for (int i = count; i < CAPACITY; i++) data.putVec4(0, 0, 0, 0).putVec4(0, 0, 0, 0);
                ImpactRenderer.draw(layer, HALO, depth, depth, data, count * 6);
            }
        }
    }
}
