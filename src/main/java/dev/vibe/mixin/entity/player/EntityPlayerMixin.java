package dev.vibe.mixin.entity.player;

import dev.vibe.module.impl.combat.KeepSprintModule;
import net.minecraft.entity.player.EntityPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Was: {@code KeepSprintTransformer}.
 *
 * <p>Vanilla multiplies the player's motion by 0.6 twice while attacking and then clears the
 * sprint flag. Both constants pass through the slowdown hook, and the sprint reset is routed
 * through the module so it can be vetoed.
 */
@Mixin(EntityPlayer.class)
public abstract class EntityPlayerMixin {

    @ModifyConstant(method = "attackTargetEntityWithCurrentItem", constant = @Constant(doubleValue = 0.6))
    private double vibe$slowdown(double factor) {
        return KeepSprintModule.slowdown(factor, this);
    }

    @Redirect(
            method = "attackTargetEntityWithCurrentItem",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/player/EntityPlayer;setSprinting(Z)V"))
    private void vibe$resetSprint(EntityPlayer self, boolean sprinting) {
        KeepSprintModule.resetSprint(self, sprinting);
    }
}
