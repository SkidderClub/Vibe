package dev.vibe.fabric.mixin;

import dev.vibe.fabric.VibeFabric;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.screens.inventory.EffectsInInventory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The HUD's Effects element replaces both vanilla effect lists. */
@Mixin(Hud.class)
abstract class VanillaEffectsMixin {
    @Inject(method = "extractEffects", at = @At("HEAD"), cancellable = true)
    private void vibe$hideEffects(CallbackInfo ci) { if (VibeFabric.HUD.showsEffects()) ci.cancel(); }
}

@Mixin(EffectsInInventory.class)
abstract class InventoryEffectsMixin {
    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void vibe$hideEffects(CallbackInfo ci) { if (VibeFabric.HUD.showsEffects()) ci.cancel(); }
}
