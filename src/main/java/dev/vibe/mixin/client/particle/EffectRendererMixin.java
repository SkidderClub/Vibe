package dev.vibe.mixin.client.particle;

import dev.vibe.module.impl.visual.BlockDebrisModule;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.particle.EffectRenderer;
import net.minecraft.util.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Was: {@code BlockDebrisTransformer}. The hook runs before any particle is spawned. */
@Mixin(EffectRenderer.class)
public abstract class EffectRendererMixin {

    @Inject(method = "addBlockDestroyEffects(Lnet/minecraft/util/BlockPos;Lnet/minecraft/block/state/IBlockState;)V", at = @At("HEAD"), cancellable = true)
    private void vibe$blockDebris(BlockPos pos, IBlockState state, CallbackInfo ci) {
        if (BlockDebrisModule.destroyHook(pos, state)) ci.cancel();
    }
}
