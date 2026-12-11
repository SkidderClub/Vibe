package dev.vibe.fabric.mixin;

import dev.vibe.fabric.VibeFabric;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.TransferState;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.DisconnectionDetails;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

final class ServerJoinHistoryMixin {
    @Mixin(ConnectScreen.class)
    abstract static class Connecting {
        @Inject(method = "startConnecting", at = @At("HEAD"), cancellable = true)
        private static void vibe$interceptMiniblox(net.minecraft.client.gui.screens.Screen parent, Minecraft client,
                                                   ServerAddress address, ServerData data, boolean quickPlay,
                                                   TransferState transfer, CallbackInfo callback) {
            if (dev.vibe.fabric.miniblox.FabricMiniblox.isMiniblox(data, address)) {
                client.gui.setScreen(new dev.vibe.fabric.screen.MinibloxConnectScreen(parent));
                callback.cancel();
            }
        }

        @Inject(method = "connect", at = @At("HEAD"))
        private void vibe$recordAttempt(Minecraft client, ServerAddress address, ServerData data,
                                        TransferState transfer, CallbackInfo callback) {
            VibeFabric.SERVER_HISTORY.begin(client, address, data);
        }
    }

    @Mixin(DisconnectedScreen.class)
    abstract static class Disconnected {
        @Shadow @Final private DisconnectionDetails details;

        @Inject(method = "init", at = @At("HEAD"))
        private void vibe$recordFailure(CallbackInfo callback) {
            VibeFabric.SERVER_HISTORY.disconnected(details.reason().getString());
        }
    }
}
