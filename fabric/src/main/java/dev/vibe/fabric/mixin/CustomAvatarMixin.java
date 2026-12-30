package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.vibe.fabric.VibeFabric;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.UvMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntityRenderer.class)
abstract class CustomAvatarMixin {
    @WrapOperation(method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitModel(Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;IIILnet/minecraft/client/renderer/texture/UvMapping;I)V"))
    private void vibe$avatarModel(SubmitNodeCollector collector, Model<?> model, Object state, PoseStack pose, RenderType type,
                                   int light, int overlay, int tint, UvMapping uv, int outline, Operation<Void> draw) {
        if (model instanceof PlayerModel body && state instanceof AvatarRenderState statePlayer)
            VibeFabric.EXTENSIONS.queryService(dev.vibe.fabric.extension.AvatarLayer.class, layer -> {
                layer.submit(body, statePlayer, pose, collector, light, overlay);
                return true;
            }, false);
        if (model instanceof PlayerModel body && state instanceof AvatarRenderState own && !own.isInvisible && !own.isSpectator
                && net.minecraft.client.Minecraft.getInstance().player != null && own.id == net.minecraft.client.Minecraft.getInstance().player.getId())
            VibeFabric.EXTENSIONS.queryService(dev.vibe.fabric.extension.WeaponCollection.class, weapons -> {
                weapons.submitGloves(body, own, pose, collector, light);
                return true;
            }, false);
        if (!(model instanceof PlayerModel player) || !(state instanceof AvatarRenderState avatar)
                || dev.vibe.fabric.easter.FabricEasterEggs.INSTANCE.replacesPlayerModel(net.minecraft.client.Minecraft.getInstance(), avatar.id)
                || !VibeFabric.EXTENSIONS.queryService(dev.vibe.fabric.extension.PlayerModelOverride.class,
                        models -> models.submitPlayer(player, avatar, pose, collector, light, overlay, tint, outline), false)
                && !VibeFabric.EXTENSIONS.queryService(dev.vibe.fabric.extension.CustomModelRenderer.class,
                        models -> models.submitPlayer(player, avatar, pose, collector, light, overlay, tint, outline), false))
            draw.call(collector, model, state, pose, type, light, overlay, tint, uv, outline);
    }
}
