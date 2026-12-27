package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.AnimationSettings;
import dev.vibe.fabric.render.GunView;
import dev.vibe.fabric.render.KnifeView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(FirstPersonHandsAndItemsRenderer.class)
abstract class HandAnimationMixin {
    @com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod(method = "submitArmWithItem")
    private void vibe$handStyle(PlayerRenderState player, FirstPersonHandsAndItemsRenderState hands,
            float partial, float bodyPitch, InteractionHand hand, float swing, ItemStack stack, float equip,
            PoseStack pose, SubmitNodeCollector submits, int light, Operation<Void> draw) {
        var client = Minecraft.getInstance();
        var local = client.player;
        var visual = VibeFabric.MODULES.visuals;
        var style = visual.animation;
        boolean scaled = visual.animations.active() && !stack.isEmpty() && style.itemScale.getFloat() != 1 && !hands.isScoping;
        if (scaled) {
            pose.pushPose();
            float size = style.itemScale.getFloat();
            pose.translate(0, -.45, -.7);
            pose.scale(size, size, size);
            pose.translate(0, .45, .7);
        }
        try {
            String animation = style.styleFor(stack);
            boolean sword = stack.is(ItemTags.SWORDS);
            if (visual.animations.active() && AnimationSettings.COUNTER_STRIKE.equals(animation)
                    && !hands.isScoping && local != null && player.avatarRenderState != null) {
                if (style.gunFor(stack)) GunView.submit(player.avatarRenderState, hands, hand, pose, submits, light, partial, style);
                else KnifeView.submit(player.avatarRenderState, hands, hand, pose, submits, light, partial, style);
                return;
            }
            boolean using = local != null && (local.isUsingItem() && local.getUsedItemHand() == hand
                    || sword && client.options.keyUse.isDown()
                    || !sword && swing > 0);
            if (!visual.animations.active() || animation.equals("Vanilla") || !using || hands.isScoping) {
                draw.call(player, hands, partial, bodyPitch, hand, swing, stack, equip, pose, submits, light);
                return;
            }
            boolean main = hand == InteractionHand.MAIN_HAND;
            float side = main == (local.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT) ? 1 : -1;
            pose.pushPose();
            try {
                var poses = new dev.vibe.fabric.render.HandPoses(style, animation, pose, side, swing, local.isShiftKeyDown());
                if (dev.vibe.fabric.module.AnimationSettings.simpleStyle(animation) || !sword && animation.equals("Slide")) {
                    poses.simple();
                    draw.call(player, hands, partial, bodyPitch, hand, swing, stack, equip, pose, submits, light);
                } else {
                    poses.apply(equip);
                    var state = main ? hands.mainHandRenderState : hands.offHandRenderState;
                    state.submit(pose, submits, light, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, 0);
                }
            } finally { pose.popPose(); }
        } finally { if (scaled) pose.popPose(); }
    }

}
