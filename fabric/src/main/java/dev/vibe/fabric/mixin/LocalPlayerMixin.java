package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.vibe.fabric.rotation.MoveFix;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LocalPlayer.class)
abstract class LocalPlayerMixin {
    @ModifyExpressionValue(method = "sendPosition", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;getYRot()F"))
    private float vibe$sendYaw(float original) {
        return MoveFix.angles((LocalPlayer) (Object) this).yaw();
    }

    @ModifyExpressionValue(method = "sendPosition", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;getXRot()F"))
    private float vibe$sendPitch(float original) {
        return MoveFix.angles((LocalPlayer) (Object) this).pitch();
    }

    @ModifyExpressionValue(method = "applyInput", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/ClientInput;getMoveVector()Lnet/minecraft/world/phys/Vec2;"))
    private Vec2 vibe$moveInRequestedDirection(Vec2 original) {
        return MoveFix.movement((LocalPlayer) (Object) this, original);
    }
    @ModifyExpressionValue(method = "sendChanges", at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/player/ClientInput;keyPresses:Lnet/minecraft/world/entity/player/Input;"))
    private Input vibe$correctSentMovement(Input original) {
        return MoveFix.input((LocalPlayer) (Object) this, original);
    }
}
