package dev.vibe.fabric.mixin;

import dev.vibe.fabric.VibeFabric;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.network.protocol.game.ClientboundAnimatePacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSetHealthPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateAttributesPacket;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.network.protocol.game.ClientboundLevelEventPacket;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
abstract class HealthEventsMixin {
    @Inject(method = "handleDamageEvent", at = @At("RETURN"))
    private void vibe$damage(ClientboundDamageEventPacket event, CallbackInfo ci) {
        var client = Minecraft.getInstance();
        var level = client.level;
        if (level != null && client.player != null && event.entityId() == client.player.getId())
            VibeFabric.MODULES.client.flagMonitor.damage(client, event.getSource(level));
        if (level != null && VibeFabric.MODULES.targets.simulateHealth.on() && level.getEntity(event.entityId()) instanceof Player p)
            VibeFabric.MODULES.targets.simulation.damage(p, event.getSource(level));
    }

    @Inject(method = "handleAnimate", at = @At("RETURN"))
    private void vibe$critical(ClientboundAnimatePacket event, CallbackInfo ci) {
        if (event.getAction() == ClientboundAnimatePacket.CRITICAL_HIT)
            VibeFabric.MODULES.client.flagMonitor.critical(Minecraft.getInstance(), event.getId());
    }

    @Inject(method = "handleSetHealth", at = @At("RETURN"))
    private void vibe$flagHealth(ClientboundSetHealthPacket event, CallbackInfo ci) {
        VibeFabric.MODULES.client.flagMonitor.recordHealth();
    }

    @Inject(method = "handleSetEntityData", at = @At("RETURN"))
    private void vibe$flagAbsorption(ClientboundSetEntityDataPacket event, CallbackInfo ci) {
        var player = Minecraft.getInstance().player;
        if (player != null && event.id() == player.getId()) VibeFabric.MODULES.client.flagMonitor.recordHealth();
    }

    @Inject(method = "handleUpdateAttributes", at = @At("RETURN"))
    private void vibe$flagReach(ClientboundUpdateAttributesPacket event, CallbackInfo ci) {
        var client = Minecraft.getInstance();
        if (client.player != null && event.getEntityId() == client.player.getId())
            VibeFabric.MODULES.client.flagMonitor.observeReach(client);
    }

    @Inject(method = "handleEntityEvent", at = @At("RETURN"))
    private void vibe$event(ClientboundEntityEventPacket event, CallbackInfo ci) {
        var level = Minecraft.getInstance().level;
        if (level != null && VibeFabric.MODULES.targets.simulateHealth.on() && event.getEntity(level) instanceof Player p)
            VibeFabric.MODULES.targets.simulation.event(p, event.getEventId());
    }

    @Inject(method = "handleLevelEvent", at = @At("RETURN"))
    private void vibe$splash(ClientboundLevelEventPacket event, CallbackInfo ci) {
        if (VibeFabric.MODULES.targets.simulateHealth.on()) VibeFabric.MODULES.targets.simulation.splash(event);
    }
}
