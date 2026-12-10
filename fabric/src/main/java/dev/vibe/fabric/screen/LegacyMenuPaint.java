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
    private static final GuiPipeline GLASS = GuiPipeline.of(() -> pipeline(false));
    private static final GuiPipeline FROSTED = GuiPipeline.of(() -> pipeline(true));

    private static RenderPipeline pipeline(boolean frosted) {
        var builder = RenderPipeline.builder()
            .withLocation(frosted ? Identifier.fromNamespaceAndPath("vibe", "menu/glass_frosted") : SHADER)
            .withVertexShader("core/position_tex_color")
            .withFragmentShader(SHADER)
            .withBindGroupLayout(BindGroupLayouts.PROJECTION)
            .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
            .withBindGroupLayout(BindGroupLayouts.GLOBALS)
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withCull(false)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
            .withPrimitiveTopology(PrimitiveTopology.QUADS);
        if (frosted) builder.withShaderDefine("FROSTED");
        return builder.build();
    }

    private LegacyMenuPaint() { }

    static void glass(GuiGraphicsExtractor graphics, int x, int y, int w, int h,
                      int accent, boolean window, float emphasis) {
        if (w <= 1 || h <= 1) return;
        var rect = window ? MenuCompositor.beginWindow(graphics, x, y, w, h) : null;
        if (rect != null) {
            x = rect.x();
            y = rect.y();
            w = rect.width();
            h = rect.height();
        }
        int scale = Math.clamp((int)Minecraft.getInstance().getWindow().getGuiScale(), 1, 15);
        int state = scale | (window ? 16 : 0) | (Math.round(Math.clamp(emphasis, 0f, 1f) * 7) << 5);
        int color = (state << 24) | (accent & 0x00ffffff);
        if (MenuCompositor.inside()) MenuCompositor.placeGlass(graphics, FROSTED, x, y, w, h, color);
        else graphics.blit(GLASS, QUAD, x, y, 0, 0, w, h, w, h, w, h, color);
        if (rect != null) MenuCompositor.endWindow(graphics);
    }
}
