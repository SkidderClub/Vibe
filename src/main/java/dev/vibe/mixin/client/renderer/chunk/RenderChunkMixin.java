package dev.vibe.mixin.client.renderer.chunk;

import dev.vibe.ui.render.ChunkAnimationHooks;
import dev.vibe.ui.render.ChunkAnimationState;
import net.minecraft.client.renderer.chunk.CompiledChunk;
import net.minecraft.client.renderer.chunk.RenderChunk;
import net.minecraft.util.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Was: the RenderChunk half of {@code ChunkAnimationTransformer}.
 *
 * <p>The animation start time used to be carried by an extra interface plus two synthetic
 * accessors injected into the class. Mixin cannot add accessors implicitly, so the field is
 * declared here and the {@link ChunkAnimationState} contract is implemented directly - the
 * hooks only ever call it through that interface.
 */
@Mixin(RenderChunk.class)
public abstract class RenderChunkMixin implements ChunkAnimationState {

    @Shadow
    private BlockPos position;

    @Unique
    private volatile long vibe$animationStart;

    @Override
    public long vibe$getAnimationStart() {
        return vibe$animationStart;
    }

    @Override
    public void vibe$setAnimationStart(long value) {
        vibe$animationStart = value;
    }

    @Inject(method = "setPosition", at = @At("HEAD"))
    private void vibe$resetPosition(BlockPos position, CallbackInfo ci) {
        ChunkAnimationHooks.resetPosition(this, this.position, position);
    }

    @Inject(method = "setCompiledChunk", at = @At("RETURN"))
    private void vibe$compiled(CompiledChunk chunk, CallbackInfo ci) {
        ChunkAnimationHooks.compiled(this, chunk);
    }

    @Inject(method = "deleteGlResources", at = @At("RETURN"))
    private void vibe$discarded(CallbackInfo ci) {
        ChunkAnimationHooks.discarded(this);
    }
}
