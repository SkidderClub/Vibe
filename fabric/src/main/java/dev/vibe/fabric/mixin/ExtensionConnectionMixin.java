package dev.vibe.fabric.mixin;

import dev.vibe.fabric.VibeFabric;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Connection.class)
abstract class ExtensionConnectionMixin {
    @Shadow public abstract PacketFlow getReceiving();

    @Inject(method = "channelActive", at = @At("TAIL"))
    private void vibe$extensionConnection(ChannelHandlerContext context, CallbackInfo ci) {
        if (getReceiving() == PacketFlow.CLIENTBOUND)
            VibeFabric.EXTENSIONS.connectionOpened((Connection)(Object)this, context.channel());
    }
}
