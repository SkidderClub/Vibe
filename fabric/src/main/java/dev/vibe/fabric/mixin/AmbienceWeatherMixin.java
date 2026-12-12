package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Ambience;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(WeatherEffectRenderer.class)
abstract class AmbienceWeatherMixin {
    @ModifyExpressionValue(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;getRainLevel(F)F"))
    private float vibe$weatherIntensity(float original) {
        if (dev.vibe.fabric.easter.FabricEasterEggs.INSTANCE.christmas()) return 1f;
        var v = VibeFabric.MODULES.visuals;
        return !v.ambience.active() || !v.atmosphere.has(Ambience.WEATHER) ? original : v.atmosphere.rainStrength();
    }

    @ModifyExpressionValue(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;getPrecipitationAt(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/biome/Biome$Precipitation;"))
    private Biome.Precipitation vibe$christmasSnow(Biome.Precipitation original) {
        if (dev.vibe.fabric.easter.FabricEasterEggs.INSTANCE.christmas()) return Biome.Precipitation.SNOW;
        var v = VibeFabric.MODULES.visuals;
        if (!v.ambience.active() || !v.atmosphere.has(Ambience.WEATHER)) return original;
        return v.atmosphere.weather.value().equals("Snow") ? Biome.Precipitation.SNOW : Biome.Precipitation.RAIN;
    }
}
