package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.vibe.fabric.VibeFabric;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.UvMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(AvatarRenderer.class)
abstract class EspHandMixin {
    @WrapOperation(method = "submitHand", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitModelPart(Lnet/minecraft/client/model/geom/ModelPart;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;IILnet/minecraft/client/renderer/texture/UvMapping;)V"))
    private void vibe$chamsHand(SubmitNodeCollector submits, ModelPart arm, PoseStack pose, RenderType type,
                                int light, int overlay, UvMapping uv, Operation<Void> vanilla) {
        var client = Minecraft.getInstance();
        var esp = VibeFabric.MODULES.players;
        if (client.player == null || !esp.module.active() || !esp.modes.selected("Chams")) {
            vanilla.call(submits, arm, pose, type, light, overlay, uv);
            return;
        }
        String profile = esp.profiles.kind(client.player);
        int color = esp.effects.chams(profile, false).getColor().getArgb();
        int override = esp.profiles.override(profile);
        if (override != 0) color = color & 0xff000000 | override & 0xffffff;
        if (!esp.effects.chams(profile, false).getShowSkin().isEnabled()) {
            var white = net.minecraft.resources.Identifier.fromNamespaceAndPath("vibe", "textures/effect/solid.png");
            type = net.minecraft.client.renderer.rendertype.RenderTypes.entityTranslucentEmissive(white);
        }
        submits.submitModelPart(arm, pose, type, light, overlay, uv, color);
    }
}
