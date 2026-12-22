package dev.vibe.fabric.mixin;

import dev.vibe.fabric.VibeFabric;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Connection.class)
abstract class ClientBrandMixin {
    // Both the login handshake and later custom payloads pass through this overload.
    @ModifyVariable(method = "send(Lnet/minecraft/network/protocol/Packet;Lio/netty/channel/ChannelFutureListener;Z)V",
            at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private Packet<?> vibe$clientBrand(Packet<?> packet) {
        if (packet instanceof ServerboundCustomPayloadPacket payload) {
            return VibeFabric.MODULES.client.clientBrand.outgoing(payload);
        }
        return packet;
    }
}
