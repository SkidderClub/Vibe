package dev.vibe.fabric.mixin;

import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.blaze3d.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import dev.vibe.fabric.render.PipelineWarmup;
import net.minecraft.client.renderer.ShaderManager;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PipelineCache.class)
abstract class PipelineCacheMixin {
    @Shadow @Final private ShaderSource shaderSource;

    /** Menu backdrops keep caches with a shader source of their own, which a resource reload cannot compile. */
    @Inject(method = "get(Lcom/mojang/blaze3d/pipeline/PipelineCache$Key;)Lcom/mojang/renderpearl/api/pipeline/CompiledRenderPipeline;",
            at = @At(value = "INVOKE", target = "Ljava/util/Map;put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"))
    private void vibe$missed(PipelineCache.Key key, CallbackInfoReturnable<CompiledRenderPipeline> result) {
        if (shaderSource instanceof ShaderManager.Configs) PipelineWarmup.missed(key);
    }
}
