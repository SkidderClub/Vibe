package dev.vibe.fabric.mixin;

import dev.vibe.fabric.VibeFabric;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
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
        var level = Minecraft.getInstance().level;
        if (level != null && VibeFabric.MODULES.targets.simulateHealth.on() && level.getEntity(event.entityId()) instanceof Player p)
            VibeFabric.MODULES.targets.simulation.damage(p, event.getSource(level));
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
