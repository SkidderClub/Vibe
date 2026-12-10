package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.vibe.fabric.VibeFabric;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(FirstPersonHandsAndItemsRenderer.class)
abstract class HandAnimationMixin {
    @WrapOperation(method = "submitArmWithItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/item/ItemStackRenderState;submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;III)V"))
    private void vibe$handStyle(ItemStackRenderState itemState, PoseStack pose, SubmitNodeCollector submits, int light,
                                 int overlay, int outline, Operation<Void> draw, PlayerRenderState player,
                                 FirstPersonHandsAndItemsRenderState hands, float partial, float bodyPitch,
                                 InteractionHand hand, float swing, ItemStack stack) {
        var v = VibeFabric.MODULES.visuals;
        if (!v.animations.active() || v.animationStyle.value().equals("Vanilla")
                || !stack.is(ItemTags.SWORDS) || !Minecraft.getInstance().options.keyUse.isDown()) {
            draw.call(itemState, pose, submits, light, overlay, outline);
            return;
        }
        float side = hand == InteractionHand.MAIN_HAND ? 1f : -1f;
        var local = Minecraft.getInstance().player;
        if (local != null && local.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT) side = -side;
        float s = (float)Math.sin(Math.sqrt(Math.clamp(swing, 0f, 1f)) * Math.PI);
        float spin = System.nanoTime() % 1_500_000_000L / 1_500_000_000f * 360f;
        pose.pushPose();
        try {
            pose.translate(-side * .26, .12, -.08);
            switch (v.animationStyle.value()) {
                case "Reverse" -> {
                    pose.rotate(Axis.YP, (float)Math.toRadians(-43 * side));
                    pose.rotate(Axis.ZP, (float)Math.toRadians(-62 * side + 15 * s));
                }
                case "Spin" -> pose.rotate(Axis.ZP, (float)Math.toRadians(spin * side));
                case "Reverse Spin" -> pose.rotate(Axis.ZP, (float)Math.toRadians(-spin * side));
                case "Orbit" -> {
                    pose.translate(Math.cos(spin * Math.PI / 180) * .17, Math.sin(spin * Math.PI / 180) * .17, 0);
                    pose.rotate(Axis.YP, (float)Math.toRadians(spin));
                }
                case "Swank" -> {
                    pose.translate(side * s * .13, -s * .1, 0);
                    pose.rotate(Axis.XP, (float)Math.toRadians(-28 - 55 * s));
                }
                case "Slide" -> pose.translate(-.25 * s * side, -.2 * s, .23 * s);
                case "Sigma" -> {
                    pose.rotate(Axis.YP, (float)Math.toRadians(54 * side));
                    pose.rotate(Axis.XP, (float)Math.toRadians(-65 * s - 19));
                    pose.rotate(Axis.ZP, (float)Math.toRadians(30 * side));
                }
                case "Exhibition" -> {
                    pose.rotate(Axis.YP, (float)Math.toRadians(50 * side));
                    pose.rotate(Axis.ZP, (float)Math.toRadians(75 * side));
                    pose.rotate(Axis.XP, (float)Math.toRadians(-22 - s * 35));
                }
                case "Diablo" -> {
                    pose.rotate(Axis.XP, (float)Math.toRadians(-48 - s * 30));
                    pose.rotate(Axis.ZP, (float)Math.toRadians(54 * side));
                }
                case "ExihiDiablo" -> {
                    pose.translate(-.08 * side, .03, -.08);
                    pose.rotate(Axis.YP, (float)Math.toRadians(48 * side));
                    pose.rotate(Axis.ZP, (float)Math.toRadians(51 * side));
                    pose.rotate(Axis.XP, (float)Math.toRadians(-50 * s));
                }
                default -> {
                    pose.rotate(Axis.YP, (float)Math.toRadians(55 * side));
                    pose.rotate(Axis.XP, (float)Math.toRadians(-52 - 22 * s));
                    pose.rotate(Axis.ZP, (float)Math.toRadians(34 * side));
                }
            }
            pose.translate(v.handOffsetX.number() / 100f * side, v.handOffsetY.number() / 100f, v.handOffsetZ.number() / 100f);
            draw.call(itemState, pose, submits, light, overlay, outline);
        } finally { pose.popPose(); }
    }
}
