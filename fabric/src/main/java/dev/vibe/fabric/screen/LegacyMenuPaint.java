package dev.vibe.fabric.screen;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.resources.Identifier;

final class LegacyMenuPaint {
    private static final Identifier QUAD = Identifier.fromNamespaceAndPath("vibe", "branding/ghost-static.png");
    private static final Identifier SHADER = Identifier.fromNamespaceAndPath("vibe", "menu/glass");
    private static final GuiPipeline GLASS = GuiPipeline.of(() -> RenderPipeline.builder()
            .withLocation(SHADER)
            .withVertexShader("core/position_tex_color")
            .withFragmentShader(SHADER)
            .withBindGroupLayout(BindGroupLayouts.PROJECTION)
            .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
            .withBindGroupLayout(BindGroupLayouts.GLOBALS)
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withCull(false)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build());

    private LegacyMenuPaint() { }

    static void glass(GuiGraphicsExtractor graphics, int x, int y, int w, int h,
                      int accent, boolean window, float emphasis) {
        if (w <= 1 || h <= 1) return;
        int scale = Math.clamp((int)Minecraft.getInstance().getWindow().getGuiScale(), 1, 15);
        int state = scale | (window ? 16 : 0) | (Math.round(Math.clamp(emphasis, 0f, 1f) * 7) << 5);
        // The untextured quad uses normalized UVs to reconstruct physical dimensions in the fragment shader.
        graphics.blit(GLASS, QUAD, x, y, 0, 0, w, h, w, h, w, h, (state << 24) | (accent & 0x00ffffff));
    }
}
