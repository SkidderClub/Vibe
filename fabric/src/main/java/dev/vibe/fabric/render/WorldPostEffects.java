package dev.vibe.fabric.render;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.VisualModules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.system.MemoryStack;

public final class WorldPostEffects {
    private static final VisualModules OPTIONS = VibeFabric.MODULES.visuals;
    private static final Identifier GRADE = Identifier.fromNamespaceAndPath("vibe", "world/grade");
    private static final BindGroupLayout PARAMS = BindGroupLayout.builder().withUniform("Grade", UniformType.UNIFORM_BUFFER).build();
    private static final RenderPipeline PIPELINE = RenderPipeline.builder().withLocation(GRADE)
            .withVertexShader("core/screentriangle").withFragmentShader(GRADE)
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER1).withBindGroupLayout(PARAMS)
            .withColorTargetState(ColorTargetState.DEFAULT).withCull(false).withPrimitiveTopology(PrimitiveTopology.TRIANGLES).build();
    private TextureTarget input, history;
    private ClientLevel world;
    private long previousFrame;
    private Vec3 previousCamera;
    private boolean historyReady;

    public void draw(RenderTarget main) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || !OPTIONS.saturation.active() && !OPTIONS.motionBlur.active()) {
            close();
            return;
        }
        if (input == null || input.width != main.width || input.height != main.height || world != client.level) {
            close();
            world = client.level;
            var format = main.getColorTexture().getFormat();
            input = new TextureTarget("Vibe world color", main.width, main.height, format, null);
        }
        if (OPTIONS.motionBlur.active() && history == null)
            history = new TextureTarget("Vibe world history", main.width, main.height, main.getColorTexture().getFormat(), null);
        else if (!OPTIONS.motionBlur.active() && history != null) {
            history.destroyBuffers();
            history = null;
            historyReady = false;
        }
        long time = System.nanoTime();
        Vec3 camera = client.gameRenderer.mainCamera().position();
        float blur = 0f;
        if (historyReady && previousCamera != null && previousCamera.distanceToSqr(camera) < 16
                && time - previousFrame < 200_000_000L) {
            float strength = OPTIONS.blurStrength.number() / 100f;
            blur = (float)Math.pow(strength, Math.max(.35, (time - previousFrame) / 16_666_667.0));
        }
        previousFrame = time;
        previousCamera = camera;
        input.copyColorFrom(main);
        try (var stack = MemoryStack.stackPush()) {
            var encoder = RenderSystem.getDevice().createCommandEncoder();
            float saturation = OPTIONS.saturation.active() ? OPTIONS.saturationStrength.number() / 100f : 1f;
            float contrast = OPTIONS.saturation.active() ? OPTIONS.contrast.number() / 100f : 1f;
            float exposure = OPTIONS.saturation.active() ? OPTIONS.exposure.number() / 100f : 1f;
            var parameters = Std140Builder.onStack(stack, 16).putVec4(saturation, contrast, exposure, blur).get();
            var uniform = encoder.transientMemory().uploadGpu(parameters,
                    RenderSystem.getDevice().getDeviceInfo().limits().minUniformOffsetAlignment(), GpuBuffer.USAGE_UNIFORM);
            var sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
            try (var pass = encoder.createRenderPass(() -> "Vibe world color grade", RenderPassLayouts.COLOR_ONLY,
                    main.getColorTextureView(), new GpuTextureView[0])) {
                pass.setPipeline(RenderSystem.getCompiledPipeline(PIPELINE, pass.activeSubpass()));
                pass.setUniform("Grade", uniform);
                pass.setUniform("Sampler0", input.getColorTextureView(), sampler);
                pass.setUniform("Sampler1", blur > 0 ? history.getColorTextureView() : input.getColorTextureView(), sampler);
                pass.draw(3, 1, 0, 0);
            }
        }
        if (history != null) {
            history.copyColorFrom(main);
            historyReady = true;
        }
    }

    public void close() {
        if (input != null) input.destroyBuffers();
        if (history != null) history.destroyBuffers();
        input = history = null;
        world = null;
        historyReady = false;
        previousFrame = 0;
        previousCamera = null;
    }
}
