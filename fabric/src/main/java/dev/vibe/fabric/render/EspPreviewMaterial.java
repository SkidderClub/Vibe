package dev.vibe.fabric.render;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.resources.Identifier;

public final class EspPreviewMaterial {
    private static final Identifier SHADER = Identifier.fromNamespaceAndPath("vibe", "menu/esp_preview");
    private static final long START = System.nanoTime();
    public static final GuiPipeline SHADER_PREVIEW = GuiPipeline.of(() -> RenderPipeline.builder()
            .withLocation(SHADER)
            .withVertexShader("core/position_tex_color")
            .withFragmentShader(SHADER)
            .withBindGroupLayout(BindGroupLayouts.PROJECTION)
            .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER1)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA))
            .withCull(false)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build());

    private EspPreviewMaterial() { }

    public static int vertexColor(int mask) {
        int frame = (int)(((System.nanoTime() - START) / 16_666_667L) & 0xffff);
        return (mask & 0x00ff00ff) | (frame & 0xff00) << 16 | (frame & 255) << 8;
    }
}
