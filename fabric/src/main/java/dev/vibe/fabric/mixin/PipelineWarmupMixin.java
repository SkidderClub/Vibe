package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.pipeline.PipelineBuilder;
import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.blaze3d.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import dev.vibe.fabric.render.PipelineWarmup;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.minecraft.client.renderer.ShaderManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(ShaderManager.class)
abstract class PipelineWarmupMixin {
    @ModifyReturnValue(method = "compilePipelines", at = @At("RETURN"))
    private static CompletableFuture<List<CompiledRenderPipeline>> vibe$prepare(CompletableFuture<List<CompiledRenderPipeline>> vanilla,
            @Local(argsOnly = true) PipelineBuilder builder, @Local(argsOnly = true) ShaderSource source,
            @Local(argsOnly = true) List<PipelineCache.Key> keys, @Local(argsOnly = true, ordinal = 0) Executor workers,
            @Local(argsOnly = true, ordinal = 1) Executor renderThread) {
        return vanilla.thenCombine(PipelineWarmup.prepare(builder, source, keys, workers, renderThread), (compiled, done) -> compiled);
    }

    @ModifyArg(method = "apply(Lcom/mojang/blaze3d/pipeline/PipelineBuilder;Lnet/minecraft/client/renderer/ShaderManager$PendingResults;)V",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderSystem;setCurrentPipelineCache(Lcom/mojang/blaze3d/pipeline/PipelineCache;)Lcom/mojang/blaze3d/pipeline/PipelineCache;"))
    private PipelineCache vibe$install(PipelineCache cache) {
        PipelineWarmup.install(cache);
        return cache;
    }
}
