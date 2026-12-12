package dev.vibe.fabric.mixin;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Ambience;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FogRenderer.class)
abstract class AmbienceFogMixin {
    @Inject(method = "setupFog", at = @At("RETURN"))
    private void vibe$ambienceFog(Camera camera, int chunks, DeltaTracker delta, float darkness, ClientLevel world,
                                  boolean boss, CallbackInfoReturnable<FogData> cir) {
        var visual = VibeFabric.MODULES.visuals;
        var settings = visual.atmosphere;
        if (!visual.ambience.active() || !settings.has(Ambience.FOG) || camera.entity() == null) return;
        if (settings.fog.vanilla.isEnabled() || switch (camera.getFogType()) {
            case WATER, LAVA, POWDER_SNOW -> true;
            default -> false;
        }) return;
        FogData fog = cir.getReturnValue();
        // Distance and tint are applied once, in the depth pass before the hand and HUD.
        fog.environmentalStart = fog.renderDistanceStart = 65536;
        fog.environmentalEnd = fog.renderDistanceEnd = fog.skyEnd = fog.cloudEnd = 131072;
    }
}
