/* Copyright (c) 2024. Schizoid. All rights reserved.
 * SPDX-License-Identifier: AGPL-3.0-only
 * Vibe's FogRenderer adapted to the 26.4 render pass API and reversed depth.
 */
package dev.vibe.fabric.render;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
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
import dev.vibe.fabric.module.Ambience;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.function.BooleanSupplier;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryStack;

public final class DepthFog {
    private static final BindGroupLayout PARAMS = BindGroupLayout.builder().withUniform("FogOptions", UniformType.UNIFORM_BUFFER).build();
    private static final RenderPipeline TINT = pipeline("tint"), BLUR = pipeline("blur"), DEPTH = pipeline("depth");
    private static final long ORIGIN = System.nanoTime();
    private static final BooleanSupplier SHADER_PACK = shaderPack();
    public static final DepthFog INSTANCE = new DepthFog();
    private TextureTarget first, second, solid;

    private DepthFog() { }

    /** Iris is optional, and a shader pack replaces the passes that the fog would otherwise be drawn between. */
    private static BooleanSupplier shaderPack() {
        if (!FabricLoader.getInstance().isModLoaded("iris")) return () -> false;
        try {
            var type = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            var inUse = MethodHandles.publicLookup().findVirtual(type, "isShaderPackInUse", MethodType.methodType(boolean.class))
                    .bindTo(type.getMethod("getInstance").invoke(null));
            return () -> {
                try { return (boolean)inUse.invoke(); }
                catch (Throwable error) { throw new IllegalStateException("Could not ask Iris for its shader pack", error); }
            };
        } catch (ReflectiveOperationException error) {
            VibeFabric.LOGGER.warn("Could not read the Iris API", error);
            return () -> false;
        }
    }

    /** Fog goes behind transparent surfaces, so that snow, particles and glass in front of it stay sharp. */
    public static boolean layered() {
        return active() && !SHADER_PACK.getAsBoolean();
    }

    /** First half of the layered fog, drawn once the solid world is finished. */
    public void solid(RenderTarget main, CameraRenderState state) {
        if (!draw(main, state, 0, main.getDepthTextureView())) return;
        if (solid == null || solid.width != main.width || solid.height != main.height) {
            if (solid != null) solid.destroyBuffers();
            solid = new TextureTarget("Vibe fog solid depth", main.width, main.height, null, main.getDepthTexture().getFormat());
        }
        solid.copyDepthFrom(main);
    }

    /** Second half: only transparent surfaces that are themselves far away, such as distant water and clouds. */
    public void transparent(RenderTarget main, CameraRenderState state, @Nullable GpuTextureView nearest) {
        if (nearest != null) draw(main, state, 2, nearest);
        else if (solid != null) draw(main, state, 1, solid.getDepthTextureView());
    }

    /** All of the fog at once, for shader packs. */
    public void whole(RenderTarget main, CameraRenderState state) {
        if (!layered()) draw(main, state, 0, main.getDepthTextureView());
    }

    private static RenderPipeline pipeline(String name) {
        boolean depth = name.equals("depth");
        return PipelineWarmup.add(RenderPipeline.builder().withLocation(Identifier.fromNamespaceAndPath("vibe", "world/fog_" + name))
                .withVertexShader("core/screentriangle").withFragmentShader(Identifier.fromNamespaceAndPath("vibe", "world/fog_" + name))
                .withBindGroupLayout(name.equals("blur") ? BindGroupLayouts.SAMPLER0 : BindGroupLayouts.SAMPLER0_SAMPLER1_SAMPLER2)
                .withBindGroupLayout(PARAMS)
                .withColorTargetState(depth ? new ColorTargetState(BlendFunction.TRANSLUCENT) : ColorTargetState.DEFAULT)
                .withCull(false).withPrimitiveTopology(PrimitiveTopology.TRIANGLES).build());
    }

    public static boolean active() {
        var visual = VibeFabric.MODULES.visuals;
        var fog = visual.atmosphere.fog;
        return visual.ambience.active() && visual.atmosphere.has(Ambience.FOG)
                && fog.opacity.getInt() != 0 && (fog.blur.isEnabled() || !fog.tint.is("Scene"));
    }

    private boolean draw(RenderTarget main, CameraRenderState state, int layer, GpuTextureView other) {
        var fog = VibeFabric.MODULES.visuals.atmosphere.fog;
        var client = Minecraft.getInstance();
        if (!active() || client.level == null || !main.hasDepth()) {
            close();
            return false;
        }
        if (first == null || first.width != main.width || first.height != main.height
                || first.getColorTexture().getFormat() != main.getColorTexture().getFormat()) {
            close();
            first = new TextureTarget("Vibe fog", main.width, main.height, main.getColorTexture().getFormat(), null);
        }
        var camera = client.gameRenderer.mainCamera();
        int a = fog.primaryColor(), b = fog.secondaryColor();
        float speed = fog.twoTone() ? fog.fadeSpeed.getFloat() : fog.speed.getFloat();
        float tint = fog.tint.is("Scene") ? 0 : fog.tintOpacity.getFloat() / 100;
        try (var stack = MemoryStack.stackPush()) {
            pass(TINT, first, main, main.getDepthTextureView(), other, Std140Builder.onStack(stack, 80)
                    .putVec4((a >>> 16 & 255) / 255f, (a >>> 8 & 255) / 255f, (a & 255) / 255f, tint)
                    .putVec4((b >>> 16 & 255) / 255f, (b >>> 8 & 255) / 255f, (b & 255) / 255f, fog.tint.is("Love") ? 1 : fog.twoTone() && a != b ? 2 : 0)
                    .putVec4(fog.saturation.getFloat() / 100, fog.brightness.getFloat() / 100, camera.yRot(), camera.xRot())
                    .putVec4((System.nanoTime() - ORIGIN) / 1e9f * speed, layer, fog.sky.isEnabled() ? 1 : 0, 0)
                    .putVec4(Camera.PROJECTION_Z_NEAR, state.depthFar, fog.start.getFloat(), fog.endDistance()));
            RenderTarget source = first;
            if (fog.blur.isEnabled()) {
                if (second == null) second = new TextureTarget("Vibe fog blur", main.width, main.height, main.getColorTexture().getFormat(), null);
                boolean gaussian = fog.method.is("Gaussian");
                int strength = fog.strength.getInt(), count = gaussian ? 2 : Math.min(8, 1 + strength / 3);
                for (int i = 0; i < count; i++) {
                    var dest = source == first ? second : first;
                    float size = gaussian ? strength : (i + 1f) * strength / count;
                    pass(BLUR, dest, source, null, null, Std140Builder.onStack(stack, 16)
                            .putVec4(1f / main.width, 1f / main.height, size, gaussian ? i + 1 : 0));
                    source = dest;
                }
            } else if (second != null) {
                second.destroyBuffers();
                second = null;
            }
            // Only the color attachment is bound here. World depth is read-only.
            pass(DEPTH, main, source, main.getDepthTextureView(), other, Std140Builder.onStack(stack, 32)
                    .putVec4(Camera.PROJECTION_Z_NEAR, state.depthFar, fog.start.getFloat(), fog.endDistance())
                    .putVec4(fog.opacity.getFloat() / 100, fog.sky.isEnabled() ? 1 : 0, layer, 0));
        }
        return true;
    }

    private static void pass(RenderPipeline pipeline, RenderTarget destination, RenderTarget source,
                             GpuTextureView depth, GpuTextureView other, Std140Builder options) {
        var device = RenderSystem.getDevice();
        var encoder = device.createCommandEncoder();
        var uniform = encoder.transientMemory().uploadGpu(options.get(), device.getDeviceInfo().limits().minUniformOffsetAlignment(),
                GpuBuffer.USAGE_UNIFORM);
        try (var pass = encoder.createRenderPass(() -> "Vibe depth fog", RenderPassLayouts.COLOR_ONLY,
                destination.getColorTextureView(), new GpuTextureView[0])) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline, pass.activeSubpass()));
            pass.setUniform("FogOptions", uniform);
            pass.setUniform("Sampler0", source.getColorTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
            if (depth != null) {
                var nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
                pass.setUniform("Sampler1", depth, nearest);
                pass.setUniform("Sampler2", other, nearest);
            }
            pass.draw(3, 1, 0, 0);
        }
    }

    public void close() {
        if (first != null) first.destroyBuffers();
        if (second != null) second.destroyBuffers();
        if (solid != null) solid.destroyBuffers();
        first = second = solid = null;
    }
}
