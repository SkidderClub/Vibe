package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.vibe.fabric.VibeFabric;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundKeepAlivePacket;
import net.minecraft.network.protocol.common.ClientboundPingPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerAbilitiesPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

final class DisablerMixin {
    @Mixin(ClientCommonPacketListenerImpl.class)
    abstract static class Common {
        @WrapMethod(method = "handleKeepAlive")
        private void vibe$delayKeepAlive(ClientboundKeepAlivePacket packet, Operation<Void> vanilla) {
            if (!VibeFabric.MODULES.client.disablerLogic.delay(Minecraft.getInstance(), this, () -> vanilla.call(packet))) vanilla.call(packet);
        }

        @WrapMethod(method = "handlePing")
        private void vibe$delayPing(ClientboundPingPacket packet, Operation<Void> vanilla) {
            if (!VibeFabric.MODULES.client.disablerLogic.delay(Minecraft.getInstance(), this, () -> vanilla.call(packet))) vanilla.call(packet);
        }

        @WrapMethod(method = "send")
        private void vibe$outgoing(Packet<?> packet, Operation<Void> vanilla) {
            var client = Minecraft.getInstance();
            if (!VibeFabric.MODULES.client.chatterPhase.allowOutgoing(packet)) return;
            if (!VibeFabric.MODULES.movement.fly.allowOutgoing(packet)) return;
            if (VibeFabric.MODULES.client.disablerLogic.outgoing(client, this, packet))
                vanilla.call(VibeFabric.MODULES.movement.fly.outgoing(client, packet));
        }
    }

    @Mixin(ClientPacketListener.class)
    abstract static class Game {
        @Inject(method = {"handleLogin", "handleRespawn", "handleMovePlayer", "handleAddEntity",
                "handleExplosion", "handlePlayerAbilities", "handleHurtAnimation", "handleDamageEvent", "handleEntityEvent",
                "handleSetEntityMotion"}, at = @At("HEAD"))
        private void vibe$rewoundFlight(@org.spongepowered.asm.mixin.injection.Coerce Packet<?> packet, CallbackInfo ci) {
            VibeFabric.MODULES.movement.fly.rewound.incoming(packet);
            if (Minecraft.getInstance().isSameThread() && (packet instanceof ClientboundPlayerPositionPacket
                    || packet instanceof net.minecraft.network.protocol.game.ClientboundLoginPacket
                    || packet instanceof net.minecraft.network.protocol.game.ClientboundRespawnPacket))
                VibeFabric.MODULES.client.chatterPhase.stop(false);
            if (Minecraft.getInstance().isSameThread() && packet instanceof ClientboundPlayerPositionPacket)
                VibeFabric.MODULES.movement.speed.correction();
        }
        @Inject(method = "handlePlayerAbilities", at = @At("RETURN"))
        private void vibe$flightAbilities(ClientboundPlayerAbilitiesPacket packet, CallbackInfo ci) {
            VibeFabric.MODULES.movement.fly.serverAbilities(Minecraft.getInstance().player, packet);
        }

        @WrapMethod(method = "handleMovePlayer")
        private void vibe$flushBeforeCorrection(ClientboundPlayerPositionPacket packet, Operation<Void> vanilla) {
            var client = Minecraft.getInstance();
            if (client.isSameThread()) VibeFabric.MODULES.client.disablerLogic.flush(client, true);
            vanilla.call(packet);
        }
    }
}
