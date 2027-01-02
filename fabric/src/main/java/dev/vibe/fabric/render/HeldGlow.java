package dev.vibe.fabric.render;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.ItemGlowSettings;
import dev.vibe.fabric.mixin.GuiBlitAccess;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.pipeline.variant.GuiRenderPipelineVariant;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import org.lwjgl.system.MemoryStack;

/** Legacy Gaussian mask blur and screen blend using the 26.4 render pass API. */
public final class HeldGlow {
    private static final BindGroupLayout PARAMS = BindGroupLayout.builder().withUniform("Glow", UniformType.UNIFORM_BUFFER).build();
    private static final ColorTargetState SCREEN = new ColorTargetState(new BlendFunction(
            BlendFactor.ONE, BlendFactor.ONE_MINUS_SRC_COLOR, BlendFactor.ZERO, BlendFactor.ONE));
    private static final RenderPipeline BLUR = pipeline("item_glow_blur", false, ColorTargetState.DEFAULT);
    private static final RenderPipeline WORLD = pipeline("item_glow_composite", true, SCREEN);
    private static final RenderPipeline PHONE = pipeline("item_glow_phone", true, ColorTargetState.DEFAULT);
    private static final GuiPipeline PHONE_BLEND = GuiPipeline.of(new GuiRenderPipelineVariant("vibe_phone_glow", true, SCREEN));
    private static final Blur HELD_BLUR = new Blur();
    private static final Blur PHONE_BLUR = new Blur();
    private static TextureTarget phone;

    private HeldGlow() { }

    private static RenderPipeline pipeline(String name, boolean composite, ColorTargetState blend) {
        return PipelineWarmup.add(RenderPipeline.builder().withLocation(Identifier.fromNamespaceAndPath("vibe", "world/" + name))
                .withVertexShader("core/screentriangle")
                .withFragmentShader(Identifier.fromNamespaceAndPath("vibe", composite ? "world/held_glow" : "world/item_glow_blur"))
                .withBindGroupLayout(composite ? BindGroupLayouts.SAMPLER0_SAMPLER1 : BindGroupLayouts.SAMPLER0)
                .withBindGroupLayout(PARAMS).withColorTargetState(blend).withCull(false)
                .withPrimitiveTopology(PrimitiveTopology.TRIANGLES).build());
    }

    public static void draw(RenderTarget main, GpuTextureView handDepth, CameraRenderState camera) {
        Minecraft client = Minecraft.getInstance();
        var glow = VibeFabric.MODULES.visuals.glow;
        if (!glow.active() || !glow.held.on() || camera.isPanoramicMode || !camera.isFirstPerson
                || handDepth == null || client.player == null || client.player.isSpectator() || client.gui.hud.isHidden()
                || !glow.emptyHand.on() && client.player.getMainHandItem().isEmpty() && client.player.getOffhandItem().isEmpty()) {
            HELD_BLUR.close();
            return;
        }
        float radius = glow.radius.number() * (float)dev.vibe.fabric.screen.MenuScale.hud();
        render(glow, HELD_BLUR, WORLD, main, handDepth, radius, 0, 1, false);
    }

    public static void phone(GuiGraphicsExtractor graphics, GpuTextureView frame, int x, int y, int w, int h) {
        var glow = VibeFabric.MODULES.visuals.glow;
        if (!glow.active() || !glow.phone.on()) {
            closePhone();
            return;
        }
        // The source phone texture has twice the logical resolution of its GUI quad.
        double scale = Math.hypot(graphics.pose().m00(), graphics.pose().m01());
        if (scale < .0001) return;
        float radius = (float)(Math.ceil(glow.radius.number() / scale * 4) / 4);
        int padding = (int)Math.ceil(radius * 1.25f + 4);
        int width = (w + 2 * padding) * 2, height = (h + 2 * padding) * 2;
        if (phone == null || phone.width != width || phone.height != height) {
            if (phone != null) phone.destroyBuffers();
            phone = new TextureTarget("Vibe Phone glow", width, height, GpuFormat.RGBA8_UNORM, null);
        }
        float pixelScale = (float)(scale * Minecraft.getInstance().getWindow().getGuiScale() / 2);
        render(glow, PHONE_BLUR, PHONE, phone, frame, radius * 2, padding * 2, pixelScale, true);
        // Composite over the original frame for the inner effects.
        graphics.nextStratum();
        ((GuiBlitAccess)graphics).vibe$blit(PHONE_BLEND, phone.getColorTextureView(),
                RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR), x - padding, y - padding,
                x + w + padding, y + h + padding, 0, 1, 1, 0, 0xffffffff);
    }

    private static void render(ItemGlowSettings glow, Blur blur, RenderPipeline pipeline, RenderTarget target,
                               GpuTextureView mask, float radius, int padding, float pixelScale, boolean phoneMask) {
        int width = target.width, height = target.height;
        blur.resize(glow, width, height, radius, pixelScale);
        float sx = width / (float)(width - 2 * padding), sy = height / (float)(height - 2 * padding);
        float ox = -padding / (float)(width - 2 * padding), oy = -padding / (float)(height - 2 * padding);
        int source = phoneMask ? 2 : 0;
        FilterMode maskFilter = phoneMask ? FilterMode.LINEAR : FilterMode.NEAREST;
        try (var stack = MemoryStack.stackPush()) {
            pass(BLUR, blur.horizontal, mask, null, maskFilter,
                    Std140Builder.onStack(stack, 32).putVec4(radius / (6 * width), 0, source, .25f / blur.horizontal.height)
                            .putVec4(sx, sy, ox, oy));
            pass(BLUR, blur.vertical, blur.horizontal.getColorTextureView(), null, FilterMode.LINEAR,
                    Std140Builder.onStack(stack, 32).putVec4(0, radius / (6 * height), 1, 0)
                            .putVec4(1, 1, 0, 0));
            double time = glow.seconds();
            var options = Std140Builder.onStack(stack, 80);
            color(options, glow.colorAt(time, 0));
            color(options, glow.colorAt(time, 1));
            options.putVec4(glow.strength(time), (float)glow.falloff.decimal(), (float)glow.innerGlow.decimal(), glow.innerModeIndex())
                    .putVec4(glow.innerPhase(time), (float)glow.innerWidth.decimal(), source, 0)
                    .putVec4(sx, sy, ox, oy);
            pass(pipeline, target, mask, blur.vertical.getColorTextureView(), maskFilter, options);
        }
    }

    private static void color(Std140Builder options, int color) {
        options.putVec4((color >> 16 & 255) / 255f, (color >> 8 & 255) / 255f, (color & 255) / 255f, (color >>> 24) / 255f);
    }

    private static void pass(RenderPipeline pipeline, RenderTarget target, GpuTextureView source, GpuTextureView halo,
                             FilterMode filter, Std140Builder settings) {
        var device = RenderSystem.getDevice();
        var encoder = device.createCommandEncoder();
        var uniform = encoder.transientMemory().uploadGpu(settings.get(),
                device.getDeviceInfo().limits().minUniformOffsetAlignment(), GpuBuffer.USAGE_UNIFORM);
        try (var pass = encoder.createRenderPass(() -> "Vibe ItemGlow", RenderPassLayouts.COLOR_ONLY,
                target.getColorTextureView(), new GpuTextureView[0])) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline, pass.activeSubpass()));
            pass.setUniform("Glow", uniform);
            pass.setUniform("Sampler0", source, RenderSystem.getSamplerCache().getClampToEdge(filter));
            if (halo != null)
                pass.setUniform("Sampler1", halo, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
            pass.draw(3, 1, 0, 0);
        }
    }

    public static void closePhone() {
        PHONE_BLUR.close();
        if (phone != null) phone.destroyBuffers();
        phone = null;
    }

    public static void close() {
        HELD_BLUR.close();
        closePhone();
    }

    private static final class Blur {
        private TextureTarget horizontal, vertical;

        private void resize(ItemGlowSettings glow, int width, int height, float radius, float pixelScale) {
            float divisor = Math.max(glow.downsample() / pixelScale, Math.max(width, height) / (float)glow.blurLimit());
            divisor = Math.max(divisor, radius / glow.support());
            int w = Math.max(1, Math.round(width / divisor)), h = Math.max(1, Math.round(height / divisor));
            if (horizontal != null && horizontal.width == w && horizontal.height == h) return;
            close();
            horizontal = new TextureTarget("Vibe ItemGlow horizontal", w, h, GpuFormat.RGBA8_UNORM, null);
            vertical = new TextureTarget("Vibe ItemGlow vertical", w, h, GpuFormat.RGBA8_UNORM, null);
        }

        private void close() {
            if (horizontal != null) horizontal.destroyBuffers();
            if (vertical != null) vertical.destroyBuffers();
            horizontal = vertical = null;
        }
    }
}
