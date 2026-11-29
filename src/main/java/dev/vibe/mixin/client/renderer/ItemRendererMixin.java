package dev.vibe.mixin.client.renderer;

import dev.vibe.ui.render.NovolineAnimations;
import net.minecraft.client.renderer.ItemRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Was: {@code NovolineAnimationTransformer}.
 *
 * <p>Only the two private block-pose transforms are replaced; the native model, glint and
 * lighting paths still run, which is why these are guards rather than redirects.
 */
@Mixin(ItemRenderer.class)
public abstract class ItemRendererMixin {

    @Inject(method = "transformFirstPersonItem", at = @At("HEAD"), cancellable = true)
    private void vibe$novolineTransform(float equipProgress, float swingProgress, CallbackInfo ci) {
        if (NovolineAnimations.transform(equipProgress, swingProgress)) ci.cancel();
    }

    @Inject(method = "doBlockTransformations", at = @At("HEAD"), cancellable = true)
    private void vibe$novolineBlock(CallbackInfo ci) {
        if (NovolineAnimations.active()) ci.cancel();
    }
}
