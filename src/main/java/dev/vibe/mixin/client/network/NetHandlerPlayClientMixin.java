package dev.vibe.mixin.client.network;

import dev.vibe.module.impl.movement.NoRotateSetModule;
import dev.vibe.module.impl.world.ScaffoldModule;
import dev.vibe.movement.RewoundHooks;
import dev.vibe.network.InboundSafety;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.network.play.server.S2APacketParticles;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Was: the packet half of {@code RavenFeatureTransformer}.
 *
 * <p>Outbound packets are dropped by returning {@code true} from the scaffold hook, inbound
 * position corrections and particle bursts by the inbound safety check. Both are pure vetoes
 * placed before vanilla reads the packet.
 */
@Mixin(NetHandlerPlayClient.class)
public abstract class NetHandlerPlayClientMixin {

    @Inject(method = "addToSendQueue", at = @At("HEAD"), cancellable = true)
    private void vibe$scaffoldPacket(Packet packet, CallbackInfo ci) {
        if (!ScaffoldModule.hypixelPacketHook(packet)) ci.cancel();
    }

    @Inject(method = "handleParticles", at = @At("HEAD"), cancellable = true)
    private void vibe$rejectParticles(S2APacketParticles packet, CallbackInfo ci) {
        if (InboundSafety.reject(packet)) ci.cancel();
    }

    @Inject(method = "handlePlayerPosLook", at = @At("HEAD"), cancellable = true)
    private void vibe$rejectPosLook(S08PacketPlayerPosLook packet, CallbackInfo ci) {
        if (InboundSafety.reject(packet)) ci.cancel();
    }

    // ------------------------------------------------------------------ Rewound correction
    //
    // Was the NetHandlerPlayClient half of RewoundTransformer. PacketThreadUtil hands the packet to
    // the client thread, so the modules observe it after that hop and the rotation lock is released
    // on every way out of the handler.

    @Inject(
            method = "handlePlayerPosLook",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/network/PacketThreadUtil;checkThreadAndEnqueue(Lnet/minecraft/network/Packet;Lnet/minecraft/network/INetHandler;Lnet/minecraft/util/IThreadListener;)V",
                    shift = At.Shift.AFTER),
            require = 0)
    private void vibe$correction(S08PacketPlayerPosLook packet, CallbackInfo ci) {
        NoRotateSetModule.capture();
        RewoundHooks.correction(packet);
    }

    @Inject(method = "handlePlayerPosLook", at = @At("RETURN"))
    private void vibe$correctionRestore(S08PacketPlayerPosLook packet, CallbackInfo ci) {
        NoRotateSetModule.restore();
    }
}
