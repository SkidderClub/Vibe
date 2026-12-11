package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.vibe.fabric.VibeFabric;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.client.renderer.state.level.WeatherRenderState;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WeatherEffectRenderer.class)
abstract class AmbienceWeatherMixin {
    @ModifyExpressionValue(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;getRainLevel(F)F"))
    private float vibe$weatherIntensity(float original) {
        if (dev.vibe.fabric.easter.FabricEasterEggs.INSTANCE.christmas()) return 1f;
        var v = VibeFabric.MODULES.visuals;
        return !v.ambience.active() || !v.ambiWeather.on() ? original : v.weather.value().equals("Clear") ? 0f : .8f;
    }

    @ModifyExpressionValue(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;getPrecipitationAt(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/biome/Biome$Precipitation;"))
    private Biome.Precipitation vibe$christmasSnow(Biome.Precipitation original) {
        return dev.vibe.fabric.easter.FabricEasterEggs.INSTANCE.christmas() ? Biome.Precipitation.SNOW : original;
    }

    @Inject(method = "extractRenderState", at = @At("RETURN"))
    private void vibe$weatherType(ClientLevel client, float partial, Vec3 camera, WeatherRenderState weather, CallbackInfo ci) {
        if (dev.vibe.fabric.easter.FabricEasterEggs.INSTANCE.christmas()) return;
        var v = VibeFabric.MODULES.visuals;
        if (!v.ambience.active() || !v.ambiWeather.on()) return;
        if (v.weather.value().equals("Snow")) {
            weather.snowColumns.addAll(weather.rainColumns);
            weather.rainColumns.clear();
        } else if (v.weather.value().equals("Rain")) {
            weather.rainColumns.addAll(weather.snowColumns);
            weather.snowColumns.clear();
        }
    }
}
