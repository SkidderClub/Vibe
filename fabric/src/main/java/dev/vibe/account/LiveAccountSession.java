package dev.vibe.account;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.exceptions.AuthenticationException;
import com.mojang.authlib.minecraft.UserApiService;
import com.mojang.authlib.services.MinecraftServicesDiscoveryService;
import com.mojang.authlib.services.ProfileResult;
import java.io.IOException;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;

/** Account data verified off the render thread before replacing the active client session. */
public interface LiveAccountSession {
    void vibe$useSession(Prepared session);

    record Prepared(User user, UserApiService service, UserApiService.UserProperties properties,
                    ProfileResult profile, MinecraftServicesDiscoveryService discovery) { }

    static Prepared prepare(Minecraft client, User user) throws IOException {
        if (user.getAccessToken().equals("0") || user.getAccessToken().isBlank()
                || user == FabricAccounts.launcherUser() && client.isOfflineDeveloperMode()) {
            return new Prepared(user, UserApiService.OFFLINE, UserApiService.OFFLINE_PROPERTIES,
                    new ProfileResult(new GameProfile(user.getProfileId(), user.getName())), null);
        }
        var discovery = MinecraftServicesDiscoveryService.create(client.getProxy(), SharedConstants.getCurrentVersion().id());
        var service = discovery.createUserApiService(user.getAccessToken());
        try {
            var properties = service.fetchProperties();
            var profile = client.services().sessionService().fetchProfile(user.getProfileId(), true);
            if (profile == null) throw new IOException("Minecraft did not return this user's profile.");
            return new Prepared(user, service, properties, profile, discovery);
        } catch (AuthenticationException error) {
            throw new IOException("Minecraft could not verify this session.", error);
        }
    }
}
