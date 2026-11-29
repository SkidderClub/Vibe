package dev.vibe.mixin.entity;

import dev.vibe.movement.AdjustJesus;
import dev.vibe.movement.LadderClimb;
import dev.vibe.movement.RewoundHooks;
import dev.vibe.module.impl.combat.VelocityModule;
import dev.vibe.module.impl.world.ScaffoldModule;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.EntityLivingBase;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Was: {@code LadderClimbTransformer} and the jumping half of {@code AdjustTransformer}.
 *
 * <p>Widens vanilla's existing {@code isCollidedHorizontally && isOnLadder} check in
 * {@code moveEntityWithHeading} so the jump key also starts a ladder climb. The 0.2 upward
 * impulse, its timing and W-climbing all stay vanilla: only the boolean that vanilla feeds into
 * its own check is replaced.
 *
 * <p>{@code moveEntityWithHeading} reads {@code isCollidedHorizontally} three times - the ladder
 * branch first, then the vine/water branches below - so the redirect is pinned to ordinal 0.
 * The target owner is {@code EntityLivingBase} because that is the owner javac emits for
 * {@code this.isCollidedHorizontally}; the field itself is declared in {@code Entity}.
 */
@Mixin(EntityLivingBase.class)
public abstract class EntityLivingBaseMixin {

    @Redirect(
            method = "moveEntityWithHeading",
            at = @At(
                    value = "FIELD",
                    target = "Lnet/minecraft/entity/EntityLivingBase;isCollidedHorizontally:Z",
                    opcode = Opcodes.GETFIELD,
                    ordinal = 0))
    private boolean vibe$climbLadderWithJumpKey(EntityLivingBase self) {
        return LadderClimb.climbing(self.isCollidedHorizontally, self);
    }

    /** The Adjust family cancels the native jump impulse without touching the jump key. */
    @Inject(method = "jump", at = @At("HEAD"), cancellable = true)
    private void vibe$cancelJump(CallbackInfo ci) {
        if (AdjustJesus.cancelJump(this)) ci.cancel();
    }

    @Shadow
    protected abstract float getJumpUpwardsMotion();

    /** Tower/scaffold modes replace the upward impulse before vanilla applies it. */
    @Redirect(
            method = "jump",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/EntityLivingBase;getJumpUpwardsMotion()F"))
    private float vibe$jumpMotion(EntityLivingBase self) {
        return ScaffoldModule.jumpMotionHook(this.getJumpUpwardsMotion(), self);
    }

    /**
     * Was the {@code EntityPlayerSP.moveEntity} override in {@code RewoundTransformer}.
     *
     * <p>The transformer added an override that rewrote the three displacement arguments and
     * delegated to {@code super}, so every move issued by the player went through it. Mixin cannot
     * add a method to a class, so the same substitution happens at the three call sites in
     * {@code moveEntityWithHeading} - the only place the player's per-tick motion is moved.
     *
     * <p>{@code @ModifyVariable} cannot be used here: Mixin 0.7.11 numbers args-only locals by
     * argument position, not by JVM slot, so a {@code (DDD)} target would load and store the
     * second slot of each double.
     */
    @Redirect(
            method = "moveEntityWithHeading",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/entity/EntityLivingBase;moveEntity(DDD)V"))
    private void vibe$rewoundMove(EntityLivingBase self, double x, double y, double z) {
        RewoundHooks.prepareMove(self, x, y, z);
        self.moveEntity(RewoundHooks.pendingAxis(0, x), RewoundHooks.pendingAxis(1, y),
                RewoundHooks.pendingAxis(2, z));
    }

    /**
     * Was the Intave branch of {@code VelocityModule}: the transformer swapped the super call in
     * {@code EntityPlayerSP.onUpdate} for a guarded one, which skips the whole living-base update.
     * Cancelling here is that same skip, and every other entity short-circuits before the lookup.
     */
    @Inject(method = "onUpdate", at = @At("HEAD"), cancellable = true)
    private void vibe$freezeUpdate(CallbackInfo ci) {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft != null && ((Object) this) == minecraft.thePlayer && VelocityModule.freezeUpdateHook(this)) ci.cancel();
    }
}
