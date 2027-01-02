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
import dev.vibe.ui.render.MotionBlurCurve;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.system.MemoryStack;

public final class WorldPostEffects {
    private static final VisualModules OPTIONS = VibeFabric.MODULES.visuals;
    private static final Identifier GRADE = Identifier.fromNamespaceAndPath("vibe", "world/grade");
    private static final BindGroupLayout PARAMS = BindGroupLayout.builder().withUniform("Grade", UniformType.UNIFORM_BUFFER).build();
    private static final RenderPipeline PIPELINE = PipelineWarmup.add(RenderPipeline.builder().withLocation(GRADE)
            .withVertexShader("core/screentriangle").withFragmentShader(GRADE)
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER1).withBindGroupLayout(PARAMS)
            .withColorTargetState(ColorTargetState.DEFAULT).withCull(false).withPrimitiveTopology(PrimitiveTopology.TRIANGLES).build());
    private TextureTarget input, history;
    private ClientLevel world;
    private long previousFrame;
    private Vec3 previousCamera;
    private Entity previousView;
    private float previousYaw, previousPitch;

    public void draw(RenderTarget main) {
        Minecraft client = Minecraft.getInstance();
        var camera = client.gameRenderer.mainCamera();
        boolean saturationActive = OPTIONS.saturation.active();
        boolean blurActive = OPTIONS.motionBlur.active() && OPTIONS.blurStrength.decimal() > 0
                && client.gui.screen() == null && !client.isPaused() && camera.entity() != null;
        if (client.level == null || !saturationActive && !blurActive) {
            close();
            return;
        }
        if (input == null || input.width != main.width || input.height != main.height || world != client.level) {
            close();
            world = client.level;
            var format = main.getColorTexture().getFormat();
            input = new TextureTarget("Vibe world color", main.width, main.height, format, null);
        }
        if (blurActive && history == null)
            history = new TextureTarget("Vibe world history", main.width, main.height, main.getColorTexture().getFormat(), null);
        else if (!blurActive && history != null) {
            history.destroyBuffers();
            history = null;
            resetHistory();
        }
        float blur = 0f;
        if (blurActive) {
            long time = System.nanoTime();
            Vec3 position = camera.position();
            float yaw = camera.yRot(), pitch = camera.xRot();
            double elapsed = (time - previousFrame) / 1e9;
            float yawDelta = Math.abs(Mth.wrapDegrees(yaw - previousYaw));
            boolean cut = previousCamera == null || previousView != camera.entity() || elapsed > .25
                    || previousCamera.distanceToSqr(position) > 64 || yawDelta > 100;
            float rotation = yawDelta + Math.abs(pitch - previousPitch);
            if (!cut && (!OPTIONS.blurTurningOnly.on() || rotation >= OPTIONS.blurTurnThreshold.decimal())) {
                blur = MotionBlurCurve.historyWeight(OPTIONS.blurStrength.decimal(), elapsed);
            }
            previousFrame = time;
            previousCamera = position;
            previousView = camera.entity();
            previousYaw = yaw;
            previousPitch = pitch;
        }
        float saturation = saturationActive ? (float)OPTIONS.saturationStrength.decimal() : 1f;
        if (saturation == 1f && blur == 0f) {
            if (history != null) history.copyColorFrom(main);
            return;
        }
        input.copyColorFrom(main);
        try (var stack = MemoryStack.stackPush()) {
            var encoder = RenderSystem.getDevice().createCommandEncoder();
            var parameters = Std140Builder.onStack(stack, 16).putVec4(saturation, blur, 0, 0).get();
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
        if (history != null) history.copyColorFrom(main);
    }

    public void close() {
        if (input != null) input.destroyBuffers();
        if (history != null) history.destroyBuffers();
        input = history = null;
        world = null;
        resetHistory();
    }

    private void resetHistory() {
        previousFrame = 0;
        previousCamera = null;
        previousView = null;
    }
}
