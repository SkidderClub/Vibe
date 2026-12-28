package dev.vibe.fabric.extension;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;

/** Draws a player in place of both the custom and the vanilla model. False leaves the player to those. */
@FunctionalInterface
public interface PlayerModelOverride {
    boolean submitPlayer(PlayerModel vanilla, AvatarRenderState state, PoseStack pose, SubmitNodeCollector submits,
                         int light, int overlay, int tint, int outline);
}
