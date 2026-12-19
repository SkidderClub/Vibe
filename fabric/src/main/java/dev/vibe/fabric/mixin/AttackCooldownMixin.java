package dev.vibe.fabric.mixin;

import dev.vibe.fabric.VibeFabric;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

final class AttackCooldownMixin {
    @Mixin(ClientCommonPacketListenerImpl.class)
    abstract static class Outgoing {
        @Inject(method = "send", at = @At("TAIL"))
        private void vibe$attackClock(Packet<?> packet, CallbackInfo ci) {
            if ((Object)this instanceof ClientPacketListener connection) {
                VibeFabric.MODULES.combat.leftClicker.outgoing(Minecraft.getInstance(), connection, packet);
            }
        }
    }

    @Mixin(ClientPacketListener.class)
    abstract static class Respawn {
        @Inject(method = "handleRespawn", at = @At("RETURN"))
        private void vibe$resetAttackClock(ClientboundRespawnPacket packet, CallbackInfo ci) {
            VibeFabric.MODULES.combat.leftClicker.resetCooldown(Minecraft.getInstance());
        }
    }
}
