package dev.vibe.fabric.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.extension.WeaponCollection;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.HumanoidArm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AvatarRenderer.class)
abstract class GloveMixin {
    @Inject(method = "submitHand", at = @At("TAIL"))
    private void vibe$glove(PoseStack pose, SubmitNodeCollector submits, int light, Identifier skin, ModelPart arm, boolean sleeve, CallbackInfo info) {
        VibeFabric.EXTENSIONS.queryService(WeaponCollection.class, weapons -> {
            var player = net.minecraft.client.Minecraft.getInstance().player;
            if (player == null) return false;
            pose.pushPose();
            try {
                arm.translateAndRotate(pose);
                boolean slim = player.getSkin().model() == net.minecraft.world.entity.player.PlayerModelType.SLIM;
                // The right shoulder is on the negative side of the model.
                weapons.submitGlove(arm.x < 0 ? HumanoidArm.RIGHT : HumanoidArm.LEFT, slim, pose, submits, light);
            } finally { pose.popPose(); }
            return true;
        }, false);
    }
}
