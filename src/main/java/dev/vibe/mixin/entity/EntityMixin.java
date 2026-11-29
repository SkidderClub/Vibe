package dev.vibe.mixin.entity;

import dev.vibe.module.impl.movement.MoveFixModule;
import dev.vibe.movement.RewoundHooks;
import net.minecraft.entity.Entity;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Was: the {@code Entity} half of {@code MoveFixTransformer} and the ride-freeze half of
 * {@code VelocityModule}'s Intave branch.
 *
 * <p>{@code getLook} reads the four rotation fields twice each (the exact-tick branch and the
 * interpolated branch), so every site is redirected; {@code moveFlying} angles the strafe vector
 * by {@code rotationYaw} twice. Both hooks return the vanilla value unless the local player is
 * being faked, so non-player entities pass through untouched.
 */
@Mixin(value = Entity.class, priority = 1500)
public abstract class EntityMixin {

    // ---------------------------------------------------------------- getLook

    @Redirect(
            method = "getLook(F)Lnet/minecraft/util/Vec3;",
            at = @At(
                    value = "FIELD",
                    opcode = Opcodes.GETFIELD,
                    target = "Lnet/minecraft/entity/Entity;rotationYaw:F",
                    ordinal = 0))
    private float vibe$lookYaw0(Entity self) {
        return MoveFixModule.lookYawHook(self, self.rotationYaw);
    }

    @Redirect(
            method = "getLook(F)Lnet/minecraft/util/Vec3;",
            at = @At(
                    value = "FIELD",
                    opcode = Opcodes.GETFIELD,
                    target = "Lnet/minecraft/entity/Entity;rotationYaw:F",
                    ordinal = 1))
    private float vibe$lookYaw1(Entity self) {
        return MoveFixModule.lookYawHook(self, self.rotationYaw);
    }

    @Redirect(
            method = "getLook(F)Lnet/minecraft/util/Vec3;",
            at = @At(
                    value = "FIELD",
                    opcode = Opcodes.GETFIELD,
                    target = "Lnet/minecraft/entity/Entity;rotationPitch:F",
                    ordinal = 0))
    private float vibe$lookPitch0(Entity self) {
        return MoveFixModule.lookPitchHook(self, self.rotationPitch);
    }

    @Redirect(
            method = "getLook(F)Lnet/minecraft/util/Vec3;",
            at = @At(
                    value = "FIELD",
                    opcode = Opcodes.GETFIELD,
                    target = "Lnet/minecraft/entity/Entity;rotationPitch:F",
                    ordinal = 1))
    private float vibe$lookPitch1(Entity self) {
        return MoveFixModule.lookPitchHook(self, self.rotationPitch);
    }

    @Redirect(
            method = "getLook(F)Lnet/minecraft/util/Vec3;",
            at = @At(
                    value = "FIELD",
                    opcode = Opcodes.GETFIELD,
                    target = "Lnet/minecraft/entity/Entity;prevRotationYaw:F"))
    private float vibe$lookPrevYaw(Entity self) {
        return MoveFixModule.lookYawHook(self, self.prevRotationYaw);
    }

    @Redirect(
            method = "getLook(F)Lnet/minecraft/util/Vec3;",
            at = @At(
                    value = "FIELD",
                    opcode = Opcodes.GETFIELD,
                    target = "Lnet/minecraft/entity/Entity;prevRotationPitch:F"))
    private float vibe$lookPrevPitch(Entity self) {
        return MoveFixModule.lookPitchHook(self, self.prevRotationPitch);
    }

    // ---------------------------------------------------------------- moveFlying

    @Redirect(
            method = "moveFlying(FFF)V",
            at = @At(
                    value = "FIELD",
                    opcode = Opcodes.GETFIELD,
                    target = "Lnet/minecraft/entity/Entity;rotationYaw:F",
                    ordinal = 0))
    private float vibe$moveYawSin(Entity self) {
        return MoveFixModule.movementYawHook(self, self.rotationYaw);
    }

    @Redirect(
            method = "moveFlying(FFF)V",
            at = @At(
                    value = "FIELD",
                    opcode = Opcodes.GETFIELD,
                    target = "Lnet/minecraft/entity/Entity;rotationYaw:F",
                    ordinal = 1))
    private float vibe$moveYawCos(Entity self) {
        return MoveFixModule.movementYawHook(self, self.rotationYaw);
    }

    // ---------------------------------------------------------------- Intave freeze

    /*
     * The freeze hook lives on EntityLivingBase.onUpdate, not here: the transformer replaced the
     * super call inside EntityPlayerSP.onUpdate, which skips the whole living-base update rather
     * than only Entity's half.
     */

    // ---------------------------------------------------------------- Rewound movement
    //
    // Was the step-height half of RewoundTransformer's Entity.moveEntity rewrite. The displacement
    // substitution that the transformer put in an EntityPlayerSP override lives in
    // EntityLivingBaseMixin, at the call sites in moveEntityWithHeading.

    @Shadow
    protected float stepHeight;

    @Inject(method = "moveEntity(DDD)V", at = @At("RETURN"))
    private void vibe$rewoundAfter(double x, double y, double z, CallbackInfo ci) {
        RewoundHooks.afterMove(this, RewoundHooks.takePendingMove());
    }

    /** The pre-step and post-step heights drive Rewound's rewind distance. */
    @Redirect(
            method = "moveEntity(DDD)V",
            at = @At(
                    value = "FIELD",
                    opcode = Opcodes.GETFIELD,
                    target = "Lnet/minecraft/entity/Entity;stepHeight:F",
                    ordinal = 0))
    private float vibe$preStepHeight(Entity self) {
        return RewoundHooks.preStepHeight(self, self.stepHeight);
    }

    @Redirect(
            method = "moveEntity(DDD)V",
            at = @At(
                    value = "FIELD",
                    opcode = Opcodes.GETFIELD,
                    target = "Lnet/minecraft/entity/Entity;stepHeight:F",
                    ordinal = 1))
    private float vibe$stepHeight(Entity self) {
        return RewoundHooks.stepHeight(self, self.stepHeight);
    }

    /** The third step box is the one vanilla commits when the step was accepted. */
    @Inject(
            method = "moveEntity(DDD)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/entity/Entity;setEntityBoundingBox(Lnet/minecraft/util/AxisAlignedBB;)V",
                    ordinal = 7,
                    shift = At.Shift.AFTER))
    private void vibe$postStep(double x, double y, double z, CallbackInfo ci) {
        RewoundHooks.postStep(this);
    }

    /** The final box is the fourth one; the position reset right after it confirms the step. */
    @Inject(
            method = "moveEntity(DDD)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/entity/Entity;resetPositionToBB()V",
                    ordinal = 1,
                    shift = At.Shift.BEFORE))
    private void vibe$confirmStep(double x, double y, double z, CallbackInfo ci) {
        RewoundHooks.confirmAdjustStep(this);
    }
}
