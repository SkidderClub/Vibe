package dev.vibe.fabric.mixin;

import dev.vibe.fabric.rotation.MoveFix;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AvatarRenderer.class)
abstract class MoveFixAvatarMixin {
    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V",
            at = @At("RETURN"))
    private void vibe$modelAngles(Avatar entity, AvatarRenderState state, float partial, CallbackInfo ci) {
        if (!(entity instanceof LocalPlayer player)) return;
        var angles = MoveFix.rendered(player, partial);
        if (angles == null) return;
        state.bodyRot = angles.yaw();
        state.yRot = 0;
        state.xRot = angles.pitch();
    }
}
