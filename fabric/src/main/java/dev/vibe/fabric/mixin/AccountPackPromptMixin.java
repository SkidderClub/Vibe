package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.vibe.account.AccountPackCache;
import dev.vibe.account.FabricAccounts;
import it.unimi.dsi.fastutil.booleans.BooleanConsumer;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ManageServerScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerData.ServerPackStatus;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

final class AccountPackPromptMixin {
    @Mixin(targets = "net.minecraft.client.gui.screens.ConnectScreen$1")
    abstract static class Connect {
        @WrapOperation(method = "run", at = @At(value = "INVOKE",
                target = "Lnet/minecraft/client/multiplayer/ServerData;getResourcePackStatus()Lnet/minecraft/client/multiplayer/ServerData$ServerPackStatus;"))
        private ServerPackStatus vibe$configurePackManagerForAccount(ServerData server, Operation<ServerPackStatus> vanilla) {
            if (server.isRealm()) return vanilla.call(server);
            return AccountPackCache.preference(FabricAccounts.directory(), Minecraft.getInstance().getUser().getProfileId(), server.ip);
        }
    }

    @Mixin(ClientCommonPacketListenerImpl.class)
    abstract static class PacketListener {
        @WrapOperation(method = "handleResourcePackPush", at = @At(value = "INVOKE",
                target = "Lnet/minecraft/client/multiplayer/ServerData;getResourcePackStatus()Lnet/minecraft/client/multiplayer/ServerData$ServerPackStatus;"))
        private ServerPackStatus vibe$readPackChoiceForAccount(ServerData server, Operation<ServerPackStatus> vanilla) {
            if (server.isRealm()) return vanilla.call(server);
            return AccountPackCache.preference(FabricAccounts.directory(), Minecraft.getInstance().getUser().getProfileId(), server.ip);
        }
    }

    @Mixin(targets = "net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl$PackConfirmScreen")
    abstract static class Confirm {
        @WrapOperation(method = "lambda$new$0", at = @At(value = "INVOKE",
                target = "Lnet/minecraft/client/multiplayer/ServerData;setResourcePackStatus(Lnet/minecraft/client/multiplayer/ServerData$ServerPackStatus;)V"))
        private static void vibe$savePackChoiceForAccount(ServerData server, ServerPackStatus status, Operation<Void> vanilla) {
            if (server.isRealm()) {
                vanilla.call(server, status);
            } else {
                AccountPackCache.setPreference(FabricAccounts.directory(), Minecraft.getInstance().getUser().getProfileId(),
                        server.ip, status);
            }
        }

        @WrapWithCondition(method = "lambda$new$0", at = @At(value = "INVOKE",
                target = "Lnet/minecraft/client/multiplayer/ServerList;saveSingleServer(Lnet/minecraft/client/multiplayer/ServerData;)V"))
        private static boolean vibe$skipSharedPackChoice(ServerData server) {
            return server.isRealm();
        }
    }

    @Mixin(ManageServerScreen.class)
    abstract static class Edit {
        @Shadow @Final private ServerData serverData;
        @Unique private UUID vibe$profileId;
        @Unique private ServerPackStatus vibe$originalStatus;

        @Inject(method = "<init>", at = @At("TAIL"))
        private void vibe$loadPackChoiceIntoDraft(Screen parent, Component title, BooleanConsumer onDone,
                                                 ServerData draft, CallbackInfo callback) {
            vibe$profileId = Minecraft.getInstance().getUser().getProfileId();
            if (!draft.isRealm()) {
                vibe$originalStatus = AccountPackCache.preference(FabricAccounts.directory(), vibe$profileId, draft.ip);
                draft.setResourcePackStatus(vibe$originalStatus);
            }
        }

        @Inject(method = "onAdd", at = @At(value = "INVOKE",
                target = "Lit/unimi/dsi/fastutil/booleans/BooleanConsumer;accept(Z)V"))
        private void vibe$savePackChoiceFromDraft(CallbackInfo callback) {
            if (serverData.isRealm()) return;

            var status = serverData.getResourcePackStatus();
            // Renaming or changing an address alone should not copy a pack decision to a different server.
            if (status != vibe$originalStatus) {
                AccountPackCache.setPreference(FabricAccounts.directory(), vibe$profileId, serverData.ip, status);
            }
            serverData.setResourcePackStatus(ServerPackStatus.PROMPT);
        }
    }
}
