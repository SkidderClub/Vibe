package dev.vibe.fabric.render;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import dev.vibe.ambience.AmbienceSettings.Celestial;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/** Legacy's additive corona followed by the translucent body, in Minecraft's sky pass. */
public final class CelestialSky {
    private static final Identifier SHADER = Identifier.fromNamespaceAndPath("vibe", "world/celestial");
    private static final RenderPipeline HALO = pipeline(true), DISC = pipeline(false);
    private static final long ORIGIN = System.nanoTime();

    private CelestialSky() { }

    private static RenderPipeline pipeline(boolean halo) {
        var builder = RenderPipeline.builder()
                .withLocation(Identifier.fromNamespaceAndPath("vibe", halo ? "world/celestial_halo" : "world/celestial_disc"))
                .withVertexShader(SHADER).withFragmentShader(SHADER)
                .withBindGroupLayout(BindGroupLayouts.PROJECTION)
                .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                .withColorTargetState(new ColorTargetState(halo ? BlendFunction.ADDITIVE : BlendFunction.TRANSLUCENT))
                .withCull(false).withPrimitiveTopology(PrimitiveTopology.TRIANGLES);
        if (halo) builder.withShaderDefine("CORONA");
        return PipelineWarmup.add(builder.build());
    }

    public static void draw(RenderPass pass, Matrix4f transform, Celestial body, int phase, float visibility) {
        int base = body.color.getArgb(), halo = body.glowColor.getArgb();
        float alpha = visibility * (base >>> 24) / 255f;
        if (alpha <= 0) return;
        var color = new Vector4f((base >>> 16 & 255) / 255f, (base >>> 8 & 255) / 255f, (base & 255) / 255f, alpha);
        var glow = new Vector3f((halo >>> 16 & 255) / 255f, (halo >>> 8 & 255) / 255f, (halo & 255) / 255f);
        // No texture is sampled. Use the spare texture matrix for the shader's scalar inputs.
        float strength = body.glow.getFloat() * (halo >>> 24) / 255f;
        var parameters = new Matrix4f().zero()
                .m00(phase).m01((System.nanoTime() - ORIGIN) / 1e9f)
                .m02(body.brightness.getFloat()).m03(strength).m10(body.softness.getFloat());
        var data = RenderSystem.getDynamicUniforms().writeTransform(transform, color, glow, parameters);
        if (strength > 0) render(pass, HALO, data);
        render(pass, DISC, data);
    }

    private static void render(RenderPass pass, RenderPipeline pipeline, com.mojang.renderpearl.api.buffers.GpuBufferSlice data) {
        pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline, pass.activeSubpass()));
        RenderSystem.bindDefaultUniforms(pass);
        pass.setUniform("DynamicTransforms", data);
        pass.draw(6, 1, 0, 0);
    }
}
