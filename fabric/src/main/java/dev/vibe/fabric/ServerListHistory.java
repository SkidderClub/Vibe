package dev.vibe.fabric;

import dev.vibe.server.ServerJoinHistory;
import dev.vibe.server.ServerJoinTracker;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;

/** Tracks outcomes of actual connections, using the Legacy per-account history file. */
public final class ServerListHistory {
    private final ServerJoinTracker tracker;
    private Destination destination;

    public record Destination(ServerAddress address, ServerData data) { }

    ServerListHistory(Path directory) {
        tracker = new ServerJoinTracker(new ServerJoinHistory(directory.resolve("server-results.json")));
    }

    public void begin(Minecraft client, ServerAddress address, ServerData data) {
        tracker.begin(account(client), data == null ? address.toString() : data.ip);
        destination = data != null && data.isRealm() ? null : new Destination(address,
                data == null ? new ServerData(address.toString(), address.toString(), ServerData.Type.OTHER) : data);
    }

    public Destination disconnected(String reason) {
        tracker.disconnected(tracker.active(), reason, System.currentTimeMillis());
        Destination disconnected = destination;
        destination = null;
        return disconnected;
    }

    void tick(Minecraft client) {
        long attempt = tracker.active();
        if (attempt == 0) return;
        if (client.level != null && client.player != null && !client.hasSingleplayerServer())
            tracker.ready(attempt, System.currentTimeMillis());
        else if (client.hasSingleplayerServer() || (client.level == null && (client.gui.screen() instanceof JoinMultiplayerScreen
                || client.gui.screen() instanceof TitleScreen))) {
            tracker.cancel();
            destination = null;
        }
    }

    public ServerJoinHistory.Result result(Minecraft client, ServerData server) {
        return tracker.get(account(client), server.ip);
    }

    private static String account(Minecraft client) {
        var profile = client.getGameProfile();
        return ServerJoinHistory.accountKey(profile.id().toString(), profile.name());
    }
}
