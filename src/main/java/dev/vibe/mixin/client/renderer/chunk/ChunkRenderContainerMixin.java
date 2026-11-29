package dev.vibe.mixin.client.renderer.chunk;

import dev.vibe.ui.render.ChunkAnimationHooks;
import net.minecraft.client.renderer.ChunkRenderContainer;
import net.minecraft.client.renderer.chunk.RenderChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Was: the ChunkRenderContainer half of {@code ChunkAnimationTransformer}. */
@Mixin(ChunkRenderContainer.class)
public abstract class ChunkRenderContainerMixin {

    @Inject(method = "preRenderChunk", at = @At("RETURN"))
    private void vibe$applyAnimation(RenderChunk chunk, CallbackInfo ci) {
        ChunkAnimationHooks.apply(chunk);
    }
}
