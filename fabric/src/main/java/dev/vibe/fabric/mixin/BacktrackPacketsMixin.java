package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.vibe.fabric.VibeFabric;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.PacketListener;
import net.minecraft.network.protocol.Packet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "net.minecraft.network.PacketProcessor$ListenerAndPacket")
abstract class BacktrackPacketsMixin {
    @WrapOperation(method = "handle", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/protocol/Packet;handle(Lnet/minecraft/network/PacketListener;)V"))
    private void vibe$delayIncoming(Packet<?> packet, PacketListener listener, Operation<Void> apply) {
        if (listener instanceof ClientPacketListener play && VibeFabric.MODULES.combat.backtrack.enqueue(
                Minecraft.getInstance(), play, packet, () -> {
                    if (!play.shouldHandleMessage(packet)) return;
                    try {
                        apply.call(packet, play);
                    } catch (Exception error) {
                        play.onPacketError(packet, error);
                    }
                })) return;
        apply.call(packet, listener);
    }
}
