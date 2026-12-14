package dev.vibe.fabric.extension;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;

@FunctionalInterface
public interface AvatarLayer {
    void submit(PlayerModel model, AvatarRenderState state, PoseStack pose, SubmitNodeCollector collector, int light, int overlay);
}
