package dev.vibe.fabric.extension;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

/** A choice of the Animations module that draws the first-person hand and its item itself. */
public interface HeldStyle {
    /** As it appears in the item's list. */
    String name();

    /** The item groups of the Animations module that offer this style. */
    List<String> items();

    void submit(ItemStack stack, AvatarRenderState avatar, FirstPersonHandsAndItemsRenderState hands, InteractionHand hand,
                PoseStack pose, SubmitNodeCollector submits, int light, float partial);
}
