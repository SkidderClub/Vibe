package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.vibe.fabric.rotation.MoveFix;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntity.class)
abstract class MoveFixJumpMixin {
    // jumpFromGround takes max(power, velocity.y), so an earlier .41 velocity alone is lost.
    @ModifyExpressionValue(method = "jumpFromGround", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;getJumpPower()F"))
    private float vibe$towerPower(float vanilla) {
        return (Object)this instanceof LocalPlayer player
                ? dev.vibe.fabric.VibeFabric.MODULES.world.scaffoldAndBlockIn.jumpPower(player, vanilla) : vanilla;
    }

    @ModifyExpressionValue(method = "jumpFromGround", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;getYRot()F"))
    private float vibe$sprintJumpYaw(float original) {
        return (Object)this instanceof LocalPlayer player ? MoveFix.movementYaw(player, original) : original;
    }
}
