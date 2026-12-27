package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;

/** The Minigames group of the server browser. */
final class MinigameServers {
    record Entry(String name, String address, String domain) { }
    static final List<Entry> LISTED = List.of(new Entry("GommeHD", "gommehd.net", "gommehd.net"),
            new Entry("BlocksMC", "blocksmc.com", "blocksmc.com"));
    private static final List<String> OTHERS = List.of("hypixel.net", "cubecraft.net", "miniblox.io");
    private static final Path ADDED = VibeFabric.DIRECTORY.resolve("minigame-servers");

    private MinigameServers() { }

    static boolean contains(ServerData server) {
        if (server == null || server.ip == null) return false;
        String host = host(server.ip);
        return LISTED.stream().anyMatch(entry -> under(host, entry.domain)) || OTHERS.stream().anyMatch(domain -> under(host, domain));
    }

    private static String host(String address) {
        String host = address.strip().toLowerCase(Locale.ROOT);
        int port = host.indexOf(':');
        if (port >= 0) host = host.substring(0, port);
        return host.endsWith(".") ? host.substring(0, host.length() - 1) : host;
    }

    private static boolean under(String host, String domain) { return host.equals(domain) || host.endsWith("." + domain); }

    /** Adds the listed servers once, so a deleted one stays deleted. Saved premium.blocksmc.com entries get the current address. */
    static boolean prepare(ServerList servers) {
        if (servers == null) return false;
        boolean changed = false;
        for (int i = 0; i < servers.size(); i++) {
            var server = servers.get(i);
            if (server.ip != null && host(server.ip).equals("premium.blocksmc.com")) {
                server.ip = "blocksmc.com";
                changed = true;
            }
        }
        if (!Files.exists(ADDED)) {
            for (Entry entry : LISTED) {
                boolean present = false;
                for (int i = 0; i < servers.size(); i++)
                    present |= servers.get(i).ip != null && under(host(servers.get(i).ip), entry.domain);
                if (present) continue;
                servers.add(new ServerData(entry.name, entry.address, ServerData.Type.OTHER), false);
                changed = true;
            }
            try {
                Files.createDirectories(ADDED.getParent());
                Files.writeString(ADDED, "1");
            } catch (IOException error) { VibeFabric.LOGGER.warn("Could not remember the added servers", error); }
        }
        if (changed) servers.save();
        return changed;
    }
}
