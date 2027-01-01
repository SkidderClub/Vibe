package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.vibe.fabric.VibeFabric;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Mixin(Camera.class)
abstract class CameraVisualsMixin {
    @Shadow private Entity entity;
    @Shadow private boolean detached;
    @Shadow private float yRot;
    @Shadow private float xRot;
    @Shadow private float eyeHeight;
    @Shadow private float eyeHeightOld;
    @Shadow private Vec3 position;
    @Shadow protected abstract void setRotation(float yaw, float pitch);
    @Shadow protected abstract void setPosition(Vec3 position);
    @Unique private boolean vibe$wasCrouching;

    @Inject(method = "alignWithEntity", at = @At("HEAD"))
    private void vibe$fastSneak(float partial, CallbackInfo ci) {
        var player = Minecraft.getInstance().player;
        if (player == null || entity != player) {
            vibe$wasCrouching = false;
            return;
        }
        Pose pose = player.getPose();
        boolean crouching = pose == Pose.CROUCHING;
        if (VibeFabric.MODULES.visuals.fastSneak.active()
                && (crouching || vibe$wasCrouching && pose == Pose.STANDING)) {
            eyeHeight = eyeHeightOld = player.getEyeHeight();
        }
        vibe$wasCrouching = crouching;
    }

    @ModifyExpressionValue(method = "alignWithEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getViewYRot(F)F"))
    private float vibe$lockedYaw(float yaw, float partial) {
        return entity == Minecraft.getInstance().player ? VibeFabric.MODULES.combat.killAura.viewYaw(yaw, partial) : yaw;
    }

    @ModifyExpressionValue(method = "alignWithEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getViewXRot(F)F"))
    private float vibe$lockedPitch(float pitch, float partial) {
        return entity == Minecraft.getInstance().player ? VibeFabric.MODULES.combat.killAura.viewPitch(pitch, partial) : pitch;
    }

    @Inject(method = "alignWithEntity", at = @At("RETURN"))
    private void vibe$cameraPosition(float partial, CallbackInfo ci) {
        var transform = VibeFabric.CAMERA.update(Minecraft.getInstance(), partial, position, yRot, xRot,
                Mth.lerp(partial, eyeHeightOld, eyeHeight));
        if (transform == null) return;
        setPosition(transform.position());
        setRotation(transform.yaw(), transform.pitch());
        if (VibeFabric.CAMERA.flying()) ((Camera)(Object)this).rotation().rotateZ((float)Math.toRadians(-VibeFabric.CAMERA.roll()));
        detached = transform.detached();
    }

    /** From inside a solid block nothing would count as visible, so the free camera gets the spectator's exception. */
    @ModifyExpressionValue(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;isSpectator()Z"))
    private boolean vibe$seeFromInsideBlocks(boolean spectator) { return spectator || VibeFabric.CAMERA.flying(); }

    @ModifyExpressionValue(method = "calculateFov", at = @At(value = "INVOKE", target = "Ljava/lang/Integer;intValue()I"))
    private int vibe$worldFov(int vanilla) {
        var visual = VibeFabric.MODULES.visuals;
        if (VibeFabric.CAMERA.drone()) return visual.flight.fov.getInt();
        return Minecraft.getInstance().player != null && visual.fovChanger.active() ? visual.fov.number() : vanilla;
    }

    @ModifyExpressionValue(method = "calculateFov", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;lerp(FFF)F"))
    private float vibe$dynamicFov(float modifier) {
        return VibeFabric.MODULES.noFov.active() ? 1f : modifier;
    }

    @ModifyArgs(method = "setupPerspective", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/Projection;setupPerspective(FFFFF)V"))
    private void vibe$worldAspect(Args args) {
        var visual = VibeFabric.MODULES.visuals;
        if (Minecraft.getInstance().player != null && visual.aspectRatio.active()) args.set(3, (float)args.get(4) * visual.aspect());
    }
}
