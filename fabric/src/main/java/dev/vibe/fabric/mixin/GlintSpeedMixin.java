package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.vibe.fabric.VibeFabric;
import net.minecraft.client.renderer.rendertype.TextureTransform;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(TextureTransform.class)
abstract class GlintSpeedMixin {
    @ModifyExpressionValue(method = "setupGlintTexturing", at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/renderer/state/OptionsRenderState;glintSpeed:D"))
    private static double vibe$glintSpeed(double original) {
        var visual = VibeFabric.MODULES.visuals;
        return visual.glint.active() ? visual.glintSpeed.number() / 100.0 : original;
    }
}
