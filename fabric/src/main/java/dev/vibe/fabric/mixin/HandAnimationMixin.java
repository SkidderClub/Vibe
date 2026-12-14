package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.vibe.fabric.VibeFabric;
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
            boolean sword = stack.is(ItemTags.SWORDS);
            boolean using = local != null && (local.isUsingItem() && local.getUsedItemHand() == hand
                    || sword && client.options.keyUse.isDown());
            if (!visual.animations.active() || style.blockingStyle.is("Vanilla") || !using || hands.isScoping
                    || !selected(style.itemTypes, stack) || !sword && !style.simpleStyle() && !style.blockingStyle.is("Slide")) {
                draw.call(player, hands, partial, bodyPitch, hand, swing, stack, equip, pose, submits, light);
                return;
            }
            boolean main = hand == InteractionHand.MAIN_HAND;
            float side = main == (local.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT) ? 1 : -1;
            pose.pushPose();
            try {
                var poses = new dev.vibe.fabric.render.HandPoses(style, pose, side, swing, local.isShiftKeyDown());
                if (style.simpleStyle() || !sword) {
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

    private static boolean selected(dev.vibe.setting.MultiSelectSetting items, ItemStack stack) {
        if (stack.is(ItemTags.SWORDS)) return items.isSelected("Swords");
        if (stack.is(net.minecraft.world.item.Items.BOW)) return items.isSelected("Bow");
        if (stack.is(net.minecraft.world.item.Items.POTION)) return items.isSelected("Potions") || items.isSelected("Consumables");
        if (stack.has(net.minecraft.core.component.DataComponents.FOOD)) return items.isSelected("Food") || items.isSelected("Consumables");
        return items.isSelected("Other");
    }
}
