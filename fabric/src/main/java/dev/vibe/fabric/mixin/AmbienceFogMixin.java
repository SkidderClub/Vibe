package dev.vibe.fabric.mixin;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.VisualModules;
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
        var settings = VibeFabric.MODULES.visuals;
        if (!settings.ambience.active() || !settings.fog.on() || camera.entity() == null) return;
        FogData fog = cir.getReturnValue();
        int rgb = settings.fogPalette.value().equals("Love")
                ? java.awt.Color.HSBtoRGB((System.nanoTime() % 9_000_000_000L) / 9e9f, .34f, 1f)
                : settings.fogPalette.value().equals("Fade") ? blend(settings.fogColor.value(), settings.fogEndColor.value())
                : VisualModules.tint(settings.fogColor.value());
        float a = settings.fogTint.number() / 100f;
        fog.color.x += ((rgb >>> 16 & 255) / 255f - fog.color.x) * a;
        fog.color.y += ((rgb >>> 8 & 255) / 255f - fog.color.y) * a;
        fog.color.z += ((rgb & 255) / 255f - fog.color.z) * a;
        float range = settings.fogRange.number();
        fog.environmentalStart = range * .36f;
        fog.environmentalEnd = range;
        fog.skyEnd = Math.min(fog.skyEnd, range * 1.65f);
    }

    private static int blend(String first, String second) {
        int a = VisualModules.tint(first), b = VisualModules.tint(second);
        double p = .5 + .5 * Math.sin(System.nanoTime() / 2.2e9);
        int red = (int)Math.round((a >>> 16 & 255) * (1 - p) + (b >>> 16 & 255) * p);
        int green = (int)Math.round((a >>> 8 & 255) * (1 - p) + (b >>> 8 & 255) * p);
        int blue = (int)Math.round((a & 255) * (1 - p) + (b & 255) * p);
        return (red << 16) | (green << 8) | blue;
    }
}
