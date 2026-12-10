package dev.vibe.fabric.mixin;

import dev.vibe.fabric.VibeFabric;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Mixin(Camera.class)
abstract class CameraVisualsMixin {
    @Shadow private boolean detached;
    @Shadow private float yRot;
    @Shadow private float xRot;
    @Shadow private Vec3 position;
    @Shadow protected abstract void setRotation(float yaw, float pitch);
    @Shadow protected abstract void setPosition(Vec3 position);

    @Inject(method = "alignWithEntity", at = @At("RETURN"))
    private void vibe$cameraPosition(float partial, CallbackInfo ci) {
        var transform = VibeFabric.CAMERA.update(Minecraft.getInstance(), partial, position, yRot, xRot, detached);
        if (transform == null) return;
        setPosition(transform.position());
        setRotation(transform.yaw(), transform.pitch());
        detached = transform.detached();
    }
    @Inject(method = "calculateFov", at = @At("RETURN"), cancellable = true)
    private void vibe$worldFov(float partial, CallbackInfoReturnable<Float> cir) {
        var visual = VibeFabric.MODULES.visuals;
        if (Minecraft.getInstance().player != null && visual.fovChanger.active()) cir.setReturnValue((float)visual.fov.number());
    }

    @ModifyArgs(method = "setupPerspective", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/Projection;setupPerspective(FFFFF)V"))
    private void vibe$worldAspect(Args args) {
        var visual = VibeFabric.MODULES.visuals;
        if (Minecraft.getInstance().player != null && visual.aspectRatio.active()) args.set(3, (float)args.get(4) * visual.aspect());
    }
}
