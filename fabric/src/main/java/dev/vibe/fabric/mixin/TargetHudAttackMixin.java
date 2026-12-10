package dev.vibe.fabric.mixin;

import dev.vibe.fabric.VibeFabric;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MultiPlayerGameMode.class)
abstract class TargetHudAttackMixin {
    @Inject(method = "attack", at = @At("HEAD"))
    private void vibe$recordOutgoingAttack(Player player, Entity entity, CallbackInfo ci) {
        var client = Minecraft.getInstance();
        if (player != client.player || player.isSpectator()) return;
        if (entity instanceof Player target) VibeFabric.HUD.recordAttack(client, target);
        if (entity instanceof net.minecraft.world.entity.LivingEntity living) VibeFabric.VISUAL_FEEDBACK.attack(living);
    }
}
