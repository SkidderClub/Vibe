package dev.vibe.fabric.mixin;

import dev.vibe.fabric.VibeFabric;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.client.renderer.state.LightmapRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LightmapRenderStateExtractor.class)
abstract class LightmapMixin {
    @Inject(method = "extract", at = @At("TAIL"))
    private void vibe$brighten(LightmapRenderState state, float partialTick, CallbackInfo callback) {
        if (state.needsUpdate && VibeFabric.MODULES.fullbright.active()) {
            float strength = VibeFabric.MODULES.lightStrength.number() / 100f;
            if (strength > state.nightVisionEffectIntensity) {
                state.nightVisionEffectIntensity = strength;
                state.nightVisionColor = LightmapRenderStateExtractor.WHITE;
            }
        }
    }
}
