package dev.vibe.fabric.mixin;

import dev.vibe.fabric.render.EspRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderer.class)
abstract class EspNameTagMixin {
    @Inject(method = "extractNameTags(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/entity/state/EntityRenderState;FDD)V",
            at = @At("RETURN"))
    private void vibe$hideReplacedName(Entity entity, EntityRenderState state, float partialTick,
                                       double nameDistance, double scoreDistance, CallbackInfo ci) {
        if (state.nameTag != null && entity instanceof Player player
                && EspRenderer.replacesNameTag(Minecraft.getInstance(), player)) state.nameTag = null;
    }
}
