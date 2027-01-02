package dev.vibe.fabric.render;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.state.gui.BlitRenderState;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/** Uses the selected item's rendered alpha, so the outline also follows custom models. */
public final class HotbarItemGlow {
    private static final Identifier SHADER = Identifier.fromNamespaceAndPath("vibe", "menu/hotbar_nano");
    private static final GuiPipeline PIPELINE = PipelineWarmup.add(GuiPipeline.of(() -> RenderPipeline.builder()
            .withLocation(SHADER).withVertexShader(SHADER).withFragmentShader(SHADER)
            .withBindGroupLayout(BindGroupLayouts.PROJECTION).withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA))
            .withCull(false).withVertexBinding(0, DefaultVertexFormat.ENTITY).withPrimitiveTopology(PrimitiveTopology.QUADS).build()));
    private static final ThreadLocal<Integer> TINT = new ThreadLocal<>();
    private static final int PAD = 5;

    private HotbarItemGlow() { }

    public interface Marked { int vibe$hotbarGlow(); }

    public static int tint() {
        var tint = TINT.get();
        return tint == null ? 0 : tint;
    }

    public static void item(GuiGraphicsExtractor graphics, ItemStack stack, int x, int y, int color) {
        TINT.set(color);
        try { graphics.item(stack, x, y); }
        finally { TINT.remove(); }
    }

    public static void extract(GuiRenderState state, BlitRenderState item, int color) {
        if ((color >>> 24) == 0) return;
        var bounds = new ScreenRectangle(item.x0() - PAD, item.y0() - PAD,
                item.x1() - item.x0() + 2 * PAD, item.y1() - item.y0() + 2 * PAD).transformMaxBounds(item.pose());
        var scissor = item.scissorArea();
        if (scissor != null) bounds = bounds.intersection(scissor);
        if (bounds != null) state.addGlyphToCurrentLayer(new Halo(item, bounds, color));
    }

    private record Halo(BlitRenderState item, ScreenRectangle bounds, int color) implements GuiElementRenderState {
        @Override public GuiPipeline pipeline() { return PIPELINE; }
        @Override public TextureSetup textureSetup() { return item.textureSetup(); }
        @Override public ScreenRectangle scissorArea() { return item.scissorArea(); }

        @Override public void buildVertices(VertexConsumer out) {
            var texture = item.textureSetup().texure0();
            int tw = texture.getWidth(0), th = texture.getHeight(0);
            int x0 = Math.round(item.u0() * tw), x1 = Math.round(item.u1() * tw);
            int y0 = Math.round(item.v0() * th), y1 = Math.round(item.v1() * th);
            int width = Math.max(1, item.x1() - item.x0()), height = Math.max(1, item.y1() - item.y0());
            for (int i = 0; i < 4; i++) {
                boolean right = i >= 2, bottom = i == 1 || i == 2;
                float px = right ? item.x1() + PAD : item.x0() - PAD;
                float py = bottom ? item.y1() + PAD : item.y0() - PAD;
                float u = right ? 1f + PAD / (float) width : -PAD / (float) width;
                float v = bottom ? 1f + PAD / (float) height : -PAD / (float) height;
                out.addVertexWith2DPose(item.pose(), px, py).setColor(color).setUv(u, v)
                        .setUv1(x0, y0).setUv2(x1, y1).setNormal(0, 0, 1);
            }
        }
    }
}
