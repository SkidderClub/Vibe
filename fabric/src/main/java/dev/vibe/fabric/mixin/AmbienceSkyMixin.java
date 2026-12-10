package dev.vibe.fabric.mixin;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.VisualModules;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Mixin(SkyRenderer.class)
abstract class AmbienceSkyMixin {
    @Inject(method = "extractRenderState", at = @At("RETURN"))
    private void vibe$skyTime(ClientLevel level, float partial, Camera camera, SkyRenderState state, CallbackInfo ci) {
        var v = VibeFabric.MODULES.visuals;
        if (!v.ambience.active()) return;
        if (v.ambiTime.on()) {
            float angle = ((v.time.number() - 6000) / 24000f) * 2f * (float)Math.PI;
            state.sunAngle = angle;
            state.moonAngle = angle + (float)Math.PI;
            state.starAngle = angle;
            state.starBrightness = Math.clamp((1 - (float)Math.cos(angle)) * .7f - .35f, 0f, 1f);
        }
        if (v.ambiWeather.on()) state.rainBrightness = v.weather.value().equals("Clear") ? 1f : .45f;
    }

    @ModifyArg(method = "renderSun", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/DynamicGpuData;writeTransform(Lorg/joml/Matrix4f;Lorg/joml/Vector4f;)Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;"), index = 1)
    private Vector4f vibe$sunTint(Vector4f original) {
        var v = VibeFabric.MODULES.visuals;
        return tint(original, v.ambience.active() && v.customSun.on(), v.sunColor.value());
    }

    @ModifyArg(method = "renderMoon", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/DynamicGpuData;writeTransform(Lorg/joml/Matrix4f;Lorg/joml/Vector4f;)Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;"), index = 1)
    private Vector4f vibe$moonTint(Vector4f original) {
        var v = VibeFabric.MODULES.visuals;
        return tint(original, v.ambience.active() && v.customMoon.on(), v.moonColor.value());
    }

    @ModifyArgs(method = "renderSun", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/SkyRenderer;applyCelestialBodyTransform(Lcom/mojang/blaze3d/vertex/PoseStack;FF)Lorg/joml/Matrix4f;"))
    private void vibe$sunSize(Args args) {
        var v = VibeFabric.MODULES.visuals;
        if (v.ambience.active() && v.customSun.on()) args.set(2, (float)args.get(2) * v.sunSize.number() / 100f);
    }

    @ModifyArgs(method = "renderMoon", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/SkyRenderer;applyCelestialBodyTransform(Lcom/mojang/blaze3d/vertex/PoseStack;FF)Lorg/joml/Matrix4f;"))
    private void vibe$moonSize(Args args) {
        var v = VibeFabric.MODULES.visuals;
        if (v.ambience.active() && v.customMoon.on()) args.set(2, (float)args.get(2) * v.moonSize.number() / 100f);
    }

    private static Vector4f tint(Vector4f original, boolean active, String name) {
        if (!active) return original;
        int c = VisualModules.tint(name);
        return new Vector4f((c >>> 16 & 255) / 255f, (c >>> 8 & 255) / 255f, (c & 255) / 255f, original.w);
    }
}
