package dev.vibe.fabric.mixin;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Ambience;
import dev.vibe.fabric.render.AuroraSky;
import dev.vibe.fabric.render.CelestialSky;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.commands.RenderPass;
import net.minecraft.world.level.MoonPhase;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SkyRenderer.class)
abstract class AmbienceSkyMixin {
    @Inject(method = "extractRenderState", at = @At("RETURN"))
    private void vibe$skyTime(ClientLevel level, float partial, Camera camera, SkyRenderState state, CallbackInfo ci) {
        var v = VibeFabric.MODULES.visuals;
        if (!v.ambience.active()) return;
        var a = v.atmosphere;
        if (a.timeActive()) {
            double fraction = Math.floorMod(a.ticks() - 6000, 24000L) / 24000.0;
            double eased = fraction + ((.5 - Math.cos(fraction * Math.PI) / 2) - fraction) / 3;
            float angle = (float)(eased * 2 * Math.PI);
            state.sunAngle = angle;
            state.moonAngle = angle + (float)Math.PI;
            state.starAngle = angle;
            state.starBrightness = Math.clamp((1 - (float)Math.cos(angle)) * .7f - .35f, 0f, 1f);
        }
        if (a.has(Ambience.WEATHER)) state.rainBrightness = 1 - a.rainStrength();
    }

    @Shadow private Matrix4f applyCelestialBodyTransform(PoseStack pose, float distance, float radius) {
        throw new AssertionError();
    }

    @Inject(method = "renderSunMoonAndStars", at = @At("RETURN"))
    private void vibe$aurora(RenderPass pass, PoseStack pose, float sunAngle, float moonAngle, float starAngle,
            MoonPhase phase, float rainBrightness, float starBrightness, CallbackInfo ci) {
        var v = VibeFabric.MODULES.visuals;
        if (!v.ambience.active() || !v.atmosphere.has(Ambience.AURORA)) return;
        var aurora = v.atmosphere.aurora;
        // Fade in with the stars instead of appearing from one tick to the next.
        float night = aurora.nightOnly.isEnabled() ? Math.clamp((starBrightness - .05f) / .3f, 0f, 1f) : 1;
        AuroraSky.draw(pass, aurora, night * rainBrightness);
    }

    @Inject(method = "renderSun", at = @At("HEAD"), cancellable = true)
    private void vibe$sun(RenderPass pass, float visibility, PoseStack pose, CallbackInfo ci) {
        var v = VibeFabric.MODULES.visuals;
        if (!v.ambience.active() || !v.atmosphere.has(Ambience.SUN)) return;
        var sun = v.atmosphere.sun;
        CelestialSky.draw(pass, applyCelestialBodyTransform(pose, 100, 40 * sun.size.getFloat()), sun, -1, visibility);
        ci.cancel();
    }

    @Inject(method = "renderMoon", at = @At("HEAD"), cancellable = true)
    private void vibe$moon(RenderPass pass, MoonPhase phase, float visibility, PoseStack pose, CallbackInfo ci) {
        var v = VibeFabric.MODULES.visuals;
        if (!v.ambience.active() || !v.atmosphere.has(Ambience.MOON)) return;
        var moon = v.atmosphere.moon;
        int index = switch (moon.phase.getValue()) {
            case "Full" -> 0;
            case "Half" -> 2;
            case "Crescent" -> 3;
            default -> phase.index();
        };
        CelestialSky.draw(pass, applyCelestialBodyTransform(pose, 100, 32 * moon.size.getFloat()), moon, index, visibility);
        ci.cancel();
    }
}
