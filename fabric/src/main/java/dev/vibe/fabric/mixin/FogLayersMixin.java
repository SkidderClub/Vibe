package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.vibe.fabric.render.DepthFog;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.joml.Vector4fc;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Draws the Ambience fog between the solid world and everything transparent in front of it. */
@Mixin(LevelRenderer.class)
abstract class FogLayersMixin {
    @Shadow @Final private GameRenderer gameRenderer;
    @Shadow @Final private LevelTargetBundle targets;
    @Shadow @Final private LevelRenderState levelRenderState;

    @WrapOperation(method = "lambda$addMainPass$0", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;executeClassicTransparency(Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender;Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender$ImprovedFogTextures;Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;Lcom/mojang/renderpearl/api/commands/RenderPass;Z)V"))
    private void vibe$fogBehindTransparency(LevelRenderer renderer, ChunkSectionsToRender chunks, ChunkSectionsToRender.ImprovedFogTextures textures,
                                            FeatureRenderDispatcher.PreparedFrame features, RenderPass pass, boolean waterMask, Operation<Void> draw) {
        if (!DepthFog.layered()) {
            draw.call(renderer, chunks, textures, features, pass, waterMask);
            return;
        }
        var main = gameRenderer.mainRenderTarget();
        var camera = levelRenderState.cameraRenderState;
        // The fog reads the depth this pass is writing. Closing a pass twice is allowed.
        pass.close();
        DepthFog.INSTANCE.solid(main, camera);
        try (var next = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Vibe transparency",
                RenderPassLayouts.COLOR_DEPTH, main.getColorTextureView(), Optional.empty(), main.getDepthTextureView(), OptionalDouble.empty())) {
            RenderSystem.bindDefaultUniforms(next);
            next.setUniform("WaterMaskSampler", targets.waterMask.get().getColorTextureView(),
                    RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
            draw.call(renderer, chunks, textures, features, next, waterMask);
        }
        DepthFog.INSTANCE.transparent(main, camera, null);
    }

    @WrapOperation(method = "lambda$addMainPass$0", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;executeOit(Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender;Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;Z)V"))
    private void vibe$fogBehindImprovedTransparency(LevelRenderer renderer, ChunkSectionsToRender chunks,
                                                    FeatureRenderDispatcher.PreparedFrame features, boolean waterMask, Operation<Void> draw) {
        boolean layered = DepthFog.layered();
        var main = gameRenderer.mainRenderTarget();
        if (layered) DepthFog.INSTANCE.solid(main, levelRenderState.cameraRenderState);
        draw.call(renderer, chunks, features, waterMask);
        if (layered) DepthFog.INSTANCE.transparent(main, levelRenderState.cameraRenderState, targets.depthBounds.get().getColorTextureView());
    }

    /** Improved transparency writes no depth of its own, so the fog needs the bounds that are normally thrown away. */
    @WrapOperation(method = "executeOit", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lcom/mojang/renderpearl/api/commands/RenderPassDescriptor$Builder;withAttachmentDontStore(Lcom/mojang/renderpearl/api/textures/GpuTextureView;Lorg/joml/Vector4fc;)Lcom/mojang/renderpearl/api/textures/GpuTextureView;"))
    private GpuTextureView vibe$keepDepthBounds(RenderPassDescriptor.Builder builder, GpuTextureView view, Vector4fc clear, Operation<GpuTextureView> dontStore) {
        return DepthFog.layered() ? builder.withAttachment(view, clear) : dontStore.call(builder, view, clear);
    }
}
