package dev.vibe.fabric.extension;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/** Replaces swords and player models. Both submit methods return false to keep the vanilla model. */
public interface CustomModelRenderer {
    /** The model for this sword in this view, passed back to {@link #submitSword}. Negative keeps the vanilla sword. */
    int swordSlot(ItemDisplayContext context, ItemStack stack, ItemOwner owner);

    boolean submitSword(int slot, PoseStack pose, SubmitNodeCollector submits, int light, int overlay, boolean foil);

    boolean submitPlayer(PlayerModel vanilla, AvatarRenderState state, PoseStack pose, SubmitNodeCollector submits,
                         int light, int overlay, int tint, int outline);
}
