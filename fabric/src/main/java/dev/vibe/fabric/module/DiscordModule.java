package dev.vibe.fabric.module;

import dev.vibe.core.DiscordPresence;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import java.util.Locale;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.TeamColor;

public final class DiscordModule {
    private static final Pattern BEDWARS = Pattern.compile("\\bBED\\s*WARS\\b");
    private static final Pattern SKYWARS = Pattern.compile("\\bSKY\\s*WARS\\b");
    private final Option showServer = Option.toggle("Show Server", false);
    final Module module = Modules.toggle("Discord Rich Presence", "Client", "Show Vibe activity in Discord", true, showServer);

    public void tick(Minecraft client) {
        if (!module.active()) {
            DiscordPresence.disable();
            return;
        }
        DiscordPresence.tick(showServer.on(), () -> details(client), () -> {
            var modules = VibeFabric.MODULES.all;
            return new int[]{(int)modules.stream().filter(Module::active).count(), modules.size()};
        });
    }

    private String details(Minecraft client) {
        if (client.level == null || client.player == null) return "In the menus";
        var board = client.level.getScoreboard();
        var team = board.getPlayersTeam(client.player.getScoreboardName());
        var slot = team == null ? null : team.getColor().map(TeamColor::displaySlot).orElse(null);
        var objective = slot == null ? null : board.getDisplayObjective(slot);
        if (objective == null) objective = board.getDisplayObjective(DisplaySlot.SIDEBAR);
        String title = objective == null ? "" : objective.getDisplayName().getString().toUpperCase(Locale.ROOT);
        String game = BEDWARS.matcher(title).find() ? "Playing BedWars"
                : SKYWARS.matcher(title).find() ? "Playing SkyWars" : "Playing Minecraft";
        if (!showServer.on()) return game;
        if (client.isLocalServer()) return game + " on Singleplayer";
        var server = client.getCurrentServer();
        String host = server == null || server.ip == null ? null : DiscordPresence.visibleHost(server.ip);
        return host == null ? game : game + " on " + host;
    }
}
