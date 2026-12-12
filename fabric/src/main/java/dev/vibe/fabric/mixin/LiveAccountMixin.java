package dev.vibe.fabric.mixin;

import com.mojang.authlib.minecraft.UserApiService;
import com.mojang.authlib.services.ProfileResult;
import com.mojang.authlib.services.signaling.MinecraftServicesSignalingService;
import com.mojang.realmsclient.client.RealmsClient;
import com.mojang.realmsclient.gui.RealmsDataFetcher;
import dev.vibe.account.LiveAccountSession;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import net.minecraft.client.gui.screens.social.PlayerSocialManager;
import net.minecraft.client.gui.screens.social.RemoteFriendListUpdateHandler;
import net.minecraft.client.multiplayer.ProfileKeyPairManager;
import net.minecraft.client.multiplayer.chat.report.ReportEnvironment;
import net.minecraft.client.multiplayer.chat.report.ReportingContext;
import net.minecraft.client.telemetry.ClientTelemetryManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(Minecraft.class)
abstract class LiveAccountMixin implements LiveAccountSession {
    @Shadow @Final @Mutable private User user;
    @Shadow @Final @Mutable private UserApiService userApiService;
    @Shadow @Final @Mutable private CompletableFuture<ProfileResult> profileFuture;
    @Shadow @Final @Mutable private CompletableFuture<UserApiService.UserProperties> userPropertiesFuture;
    @Shadow @Final @Mutable private ProfileKeyPairManager profileKeyPairManager;
    @Shadow @Final @Mutable private PlayerSocialManager playerSocialManager;
    @Shadow @Final @Mutable private RemoteFriendListUpdateHandler remoteFriendListUpdateHandler;
    @Shadow @Final @Mutable private MinecraftServicesSignalingService signalingClient;
    @Shadow @Final @Mutable private ClientTelemetryManager telemetryManager;
    @Shadow @Final @Mutable private RealmsDataFetcher realmsDataFetcher;
    @Shadow private ReportingContext reportingContext;

    @Override public void vibe$useSession(Prepared session) {
        Minecraft client = (Minecraft)(Object)this;
        if (!client.isSameThread() || client.level != null || client.getConnection() != null) {
            throw new IllegalStateException("Leave the world before changing accounts.");
        }
        var discovery = session.discovery() == null
                ? com.mojang.authlib.services.MinecraftServicesDiscoveryService.createOffline(
                        client.getProxy(), net.minecraft.SharedConstants.getCurrentVersion().id())
                : session.discovery();
        var friends = discovery.createFriendsService(session.user().getAccessToken());
        var updates = new RemoteFriendListUpdateHandler(friends, client);
        var social = new PlayerSocialManager(client, session.service(), friends, updates);
        var signaling = session.discovery() == null ? null : discovery.createSignalingService(session.user().getAccessToken());
        var keys = ProfileKeyPairManager.create(session.service(), session.user(), client.gameDirectory.toPath());
        var reporting = ReportingContext.create(ReportEnvironment.local(), session.service());

        if (signalingClient != null) {
            playerSocialManager.getPresenceHandler().sendOfflinePresence();
            signalingClient.close();
        }
        remoteFriendListUpdateHandler.close();
        telemetryManager.close();
        user = session.user();
        userApiService = session.service();
        profileFuture = CompletableFuture.completedFuture(session.profile());
        userPropertiesFuture = CompletableFuture.completedFuture(session.properties());
        profileKeyPairManager = keys;
        reportingContext = reporting;
        telemetryManager = new ClientTelemetryManager(client, session.service(), user);
        remoteFriendListUpdateHandler = updates;
        playerSocialManager = social;
        signalingClient = signaling;
        RealmsAccountAccess.vibe$setClient(null);
        RealmsAccountAccess.Availability.vibe$setResult(null);
        realmsDataFetcher = new RealmsDataFetcher(RealmsClient.getOrCreate(client));
        if (social.isFriendListEnabled()) updates.start();
        if (signaling != null) {
            signaling.addPresenceListener(social.getPresenceHandler()::updatePresenceWith);
            signaling.addFriendsListener(update -> updates.applyFriendUpdate(update.updateType(), update.friendDto()));
            signaling.start();
        }
        client.updateTitle();
    }
}
