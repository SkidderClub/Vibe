package dev.vibe.fabric.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(AvatarRenderer.class)
public interface AvatarPoseAccess {
    @Invoker("setupRotations")
    void vibe$setupRotations(AvatarRenderState state, PoseStack pose, float bodyYaw, float scale);

    @Invoker("scale")
    void vibe$scale(AvatarRenderState state, PoseStack pose);
}
