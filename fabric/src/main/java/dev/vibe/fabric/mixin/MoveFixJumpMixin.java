package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.rotation.MoveFix;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntity.class)
abstract class MoveFixJumpMixin {
    @ModifyExpressionValue(method = "jumpFromGround", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;getYRot()F"))
    private float vibe$sprintJumpYaw(float original) {
        if (!((Object)this instanceof LocalPlayer player)) return original;
        if (MoveFix.hasForcedMovement()) return MoveFix.angles(player).yaw();
        return switch (VibeFabric.MODULES.correction.value()) {
            case "Direct", "Silent" -> MoveFix.angles(player).yaw();
            default -> original;
        };
    }
}
