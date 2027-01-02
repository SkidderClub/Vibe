package dev.vibe.fabric.render;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import dev.vibe.ambience.AmbienceSettings.Aurora;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/** Polar lights over the whole sky, drawn behind clouds and terrain in Minecraft's sky pass. */
public final class AuroraSky {
    private static final Identifier SHADER = Identifier.fromNamespaceAndPath("vibe", "world/aurora");
    private static final RenderPipeline PIPELINE = PipelineWarmup.add(RenderPipeline.builder()
            .withLocation(SHADER).withVertexShader(SHADER).withFragmentShader(SHADER)
            .withBindGroupLayout(BindGroupLayouts.PROJECTION)
            .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
            .withColorTargetState(new ColorTargetState(BlendFunction.ADDITIVE))
            .withCull(false).withPrimitiveTopology(PrimitiveTopology.TRIANGLES).build());
    private static long previous = System.nanoTime();
    private static double clock;

    private AuroraSky() { }

    public static void draw(RenderPass pass, Aurora aurora, float visibility) {
        // The clock is accumulated, so changing the speed does not make the curtains jump.
        long now = System.nanoTime();
        clock = (clock + Math.min(.25, (now - previous) / 1e9) * aurora.speed.getDouble()) % 20000;
        previous = now;
        int lower = aurora.lower.getArgb(), upper = aurora.upper.getArgb();
        float brightness = visibility * aurora.brightness.getFloat();
        if (brightness <= 0) return;
        int steps = switch (aurora.quality.getValue()) { case "Low" -> 18; case "High" -> 56; default -> 32; };
        var color = new Vector4f((lower >>> 16 & 255) / 255f, (lower >>> 8 & 255) / 255f, (lower & 255) / 255f, (lower >>> 24) / 255f);
        var top = new Vector3f((upper >>> 16 & 255) / 255f, (upper >>> 8 & 255) / 255f, (upper & 255) / 255f);
        // No texture is sampled. The spare texture matrix carries the shader's scalar inputs.
        var parameters = new Matrix4f().zero()
                .m00((float)clock).m01(brightness).m02(aurora.height.getFloat())
                .m03((float)Math.toRadians(aurora.direction.getDouble()))
                .m10(steps).m11((upper >>> 24) / 255f);
        var data = RenderSystem.getDynamicUniforms().writeTransform(RenderSystem.getModelViewMatrixCopy(), color, top, parameters);
        pass.setPipeline(RenderSystem.getCompiledPipeline(PIPELINE, pass.activeSubpass()));
        RenderSystem.bindDefaultUniforms(pass);
        pass.setUniform("DynamicTransforms", data);
        pass.draw(3, 1, 0, 0);
    }
}
