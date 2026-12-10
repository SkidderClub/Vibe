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
import dev.vibe.fabric.module.VisualModules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import org.lwjgl.system.MemoryStack;

/** Uses the depth written by Minecraft's first-person item and hand pass after its dedicated clear. */
public final class HeldGlow {
    private static final Identifier SHADER = Identifier.fromNamespaceAndPath("vibe", "world/held_glow");
    private static final BindGroupLayout PARAMS = BindGroupLayout.builder().withUniform("Glow", UniformType.UNIFORM_BUFFER).build();
    private static final RenderPipeline PIPELINE = RenderPipeline.builder().withLocation(SHADER)
            .withVertexShader("core/screentriangle").withFragmentShader(SHADER)
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0).withBindGroupLayout(PARAMS)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA))
            .withCull(false).withPrimitiveTopology(PrimitiveTopology.TRIANGLES).build();
    private HeldGlow() { }

    public static void draw(RenderTarget main, GpuTextureView handDepth, CameraRenderState camera) {
        Minecraft client = Minecraft.getInstance();
        var v = VibeFabric.MODULES.visuals;
        if (!v.itemGlow.active() || !v.itemGlowHeld.on() || camera.isPanoramicMode || !camera.isFirstPerson
                || client.player == null || client.player.isSpectator() || client.gui.hud.isHidden()
                || client.player.getMainHandItem().isEmpty() && client.player.getOffhandItem().isEmpty()) return;
        int color = switch (v.itemGlowColor.value()) {
            case "Rainbow" -> java.awt.Color.HSBtoRGB((System.nanoTime() % 6_000_000_000L) / 6e9f, .55f, 1f);
            case "Gold" -> 0xffffce72;
            case "Red" -> 0xffff7295;
            default -> VisualModules.tint(v.itemGlowColor.value());
        };
        float strength = v.itemGlowStrength.number() / 100f;
        if (v.itemGlowPulse.on()) strength *= .82f + .18f * (float)Math.sin(System.nanoTime() / 560_000_000.0);
        float radius = v.itemGlowRadius.number();
        int mode = v.itemGlowInside.value().equals("Inner") ? 1 : v.itemGlowInside.value().equals("Both") ? 2 : 0;
        var encoder = RenderSystem.getDevice().createCommandEncoder();
        try (var stack = MemoryStack.stackPush()) {
            var parameters = Std140Builder.onStack(stack, 32).putVec4((color >>> 16 & 255) / 255f, (color >>> 8 & 255) / 255f,
                    (color & 255) / 255f, strength).putVec4(radius / main.width, radius / main.height, mode, 0).get();
            var uniform = encoder.transientMemory().uploadGpu(parameters,
                    RenderSystem.getDevice().getDeviceInfo().limits().minUniformOffsetAlignment(), GpuBuffer.USAGE_UNIFORM);
            try (var pass = encoder.createRenderPass(() -> "Vibe held item glow", RenderPassLayouts.COLOR_ONLY,
                    main.getColorTextureView(), new GpuTextureView[0])) {
                pass.setPipeline(RenderSystem.getCompiledPipeline(PIPELINE, pass.activeSubpass()));
                pass.setUniform("Glow", uniform);
                pass.setUniform("Sampler0", handDepth, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
                pass.draw(3, 1, 0, 0);
            }
        }
    }
}
