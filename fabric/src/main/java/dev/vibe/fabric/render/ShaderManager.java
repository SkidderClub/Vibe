package dev.vibe.fabric.render;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.resources.Identifier;

/** Builds each GUI shader program on first use and reuses it for every later frame. */
public final class ShaderManager {
    private static final Map<String, GuiPipeline> CACHE = new ConcurrentHashMap<>();
    private static final Identifier VANILLA_VERTEX = Identifier.withDefaultNamespace("core/position_tex_color");

    private ShaderManager() { }

    /** A fragment shader behind Minecraft's textured vertex shader. */
    public static GuiPipeline fragment(String name, String fragment, String... defines) {
        return gui(name, VANILLA_VERTEX, fragment, defines);
    }

    /** A Vibe .vsh and .fsh pair. */
    public static GuiPipeline program(String name, String vertex, String fragment, String... defines) {
        return gui(name, id(vertex), fragment, defines);
    }

    private static GuiPipeline gui(String name, Identifier vertex, String fragment, String... defines) {
        return CACHE.computeIfAbsent(name, key -> PipelineWarmup.add(GuiPipeline.of(() -> {
            var builder = RenderPipeline.builder()
                    .withLocation(id(key))
                    .withVertexShader(vertex)
                    .withFragmentShader(id(fragment))
                    .withBindGroupLayout(BindGroupLayouts.PROJECTION)
                    .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                    .withBindGroupLayout(BindGroupLayouts.GLOBALS)
                    // silhouette.glsl reads the row shapes from the second sampler.
                    .withBindGroupLayout(List.of(defines).contains("SILHOUETTE")
                            ? BindGroupLayouts.SAMPLER0_SAMPLER1 : BindGroupLayouts.SAMPLER0)
                    .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
                    .withCull(false)
                    .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
                    .withPrimitiveTopology(PrimitiveTopology.QUADS);
            for (String define : defines) builder.withShaderDefine(define);
            return builder.build();
        })));
    }

    private static Identifier id(String path) { return Identifier.fromNamespaceAndPath("vibe", path); }
}
