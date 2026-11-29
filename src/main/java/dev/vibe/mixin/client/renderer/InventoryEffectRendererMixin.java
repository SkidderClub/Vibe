package dev.vibe.mixin.client.renderer;

import dev.vibe.hud.ContainerThemes;
import net.minecraft.client.renderer.InventoryEffectRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Was: the potion-panel half of {@code ContainerThemeTransformer}. */
@Mixin(InventoryEffectRenderer.class)
public abstract class InventoryEffectRendererMixin {

    @Inject(method = "updateActivePotionEffects", at = @At("RETURN"))
    private void vibe$updatePotionLayout(CallbackInfo ci) {
        ContainerThemes.updatePotionLayout(this);
    }

    @Inject(method = "drawActivePotionEffects", at = @At("HEAD"), cancellable = true)
    private void vibe$themedPotionPanel(CallbackInfo ci) {
        if (ContainerThemes.potionEffects(this)) ci.cancel();
    }
}
