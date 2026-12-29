package dev.vibe.fabric.module;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.module.SkyWarsStatsReply.Announcement;
import dev.vibe.fabric.module.SkyWarsStatsReply.Period;
import dev.vibe.fabric.module.SkyWarsStatsReply.Stats;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.commands.SuggestionBox;
import net.minecraft.util.Util;
import net.minecraft.world.level.GameType;

public final class StatsCheckerModule {
    private static final long WORLD_SETTLE_MS = 850, RESPONSE_TIMEOUT_MS = 6000, SAVE_DELAY_MS = 750;
    public final Option delay = Option.number("Request Delay (ms)", 1000, 250, 15000, 50);
    public final Option hideChat = Option.toggle("Hide Stats Chat", true);
    public final Option highlight = Option.toggle("Highlight Good Stats", true);
    public final Option goodColor = Option.color("Good Stats Color", "#64E694").when(highlight::on);
    public final Option goodOnly = Option.toggle("Only Good Stats", false);
    public final Option autoTarget = Option.toggle("Auto Target Good Players", false);
    public final Option allTimeKd = Option.decimal("All-time K/D Above", 3, 0, 100, .1);
    public final Option monthlyKd = Option.decimal("Monthly K/D Above", 4, 0, 100, .1);
    public final Option allTimeRank = Option.number("All-time Top Rank", 200, 1, 1000000, 1);
    public final Option monthlyRank = Option.number("Monthly Top Rank", 20, 1, 1000000, 1);
    public final Option allTimeWinRate = Option.decimal("All-time Win % Above", 30, 0, 100, .5);
    public final Option monthlyWinRate = Option.decimal("Monthly Win % Above", 40, 0, 100, .5);
    public final Modules.Module module = Modules.toggle("Stats Checker", "Visual", "Show GommeHD SkyWars stats in player ESP.",
            false, delay, hideChat, highlight, goodColor, goodOnly, autoTarget,
            allTimeKd, monthlyKd, allTimeRank, monthlyRank, allTimeWinRate, monthlyWinRate);

    public record Row(String label, String allTime, String monthly, boolean goodAllTime, boolean goodMonthly) { }
    record Query(String name, Period period) {
        Query key() { return new Query(SkyWarsStatsCache.key(name), period); }
    }

    private record Pending(Query query, SkyWarsStatsReply parser, long sent) { }
    private final Set<Query> checked = new HashSet<>();
    private SkyWarsStatsCache cache;
    private ClientLevel world;
    private ClientPacketListener connection;
    private SuggestionBox tree;
    private Pending pending;
    private boolean skyWars, statsHint, commandAvailable, supported, blocked, sending;
    private long settleUntil, nextAfterManual, lastSent, footerUntil, saveAt;

    public void tick(Minecraft client) {
        long now = Util.getMillis();
        if (saveAt != 0 && now >= saveAt) save();
        syncWorld(client, now);
        if (!module.active() || world == null || connection == null || client.player == null
                || !gomme(connection, skyWars) || blocked) {
            pauseRequests();
            return;
        }
        if (now < settleUntil) {
            VibeFabric.TARGETS.setTemporary(List.of());
            return;
        }
        var commands = connection.commandSuggestions();
        if (commands != tree) {
            tree = commands;
            boolean available = commands != null && commands != SuggestionBox.EMPTY && advertised(connection, "stats");
            if (commandAvailable && !available) statsHint = false;
            commandAvailable = available;
        }
        boolean available = commandAvailable || statsHint;
        if (available && !supported) VibeFabric.LOGGER.info("Stats Checker is ready to request SkyWars stats.");
        supported = available;
        if (!supported) {
            pauseRequests();
            return;
        }
        if (cache == null) cache = new SkyWarsStatsCache(VibeFabric.DIRECTORY.resolve("skywars-stats.json"));
        List<String> players = players(client);
        VibeFabric.TARGETS.setTemporary(players.stream().filter(name -> shouldTarget(cache.get(name))).toList());
        if (pending != null) {
            if (now - pending.sent >= RESPONSE_TIMEOUT_MS) stopRound("no matching SkyWars response");
            return;
        }
        if (now < nextAfterManual || now < footerUntil || lastSent != 0 && now - lastSent < delay.number()) return;
        Query query = nextQuery(players, checked, cache);
        if (query == null) return;
        checked.add(query.key());
        lastSent = now;
        pending = new Pending(query, new SkyWarsStatsReply(query.name, query.period), now);
        sending = true;
        try {
            connection.sendCommand(query.period.command + " " + query.name);
        } finally {
            sending = false;
        }
    }

    /** Returns true only for associated automatic responses that should be hidden from chat. */
    public boolean hideResponse(Minecraft client, String message) {
        long now = Util.getMillis();
        syncWorld(client, now);
        if (connection != null && world != null) {
            Announcement announcement = SkyWarsStatsReply.announcement(message);
            if (announcement != Announcement.NONE) skyWars = true;
            // Some translated connections omit the command node. The server announces /stats in the round.
            if (announcement == Announcement.STATS_AVAILABLE) statsHint = true;
        }
        if (!showing()) return false;
        if (now < footerUntil && SkyWarsStatsReply.separator(message)) {
            footerUntil = 0;
            return hideChat.on();
        }
        if (pending == null) return false;
        var reply = pending.parser.accept(message);
        switch (reply.state()) {
            case COMPLETE -> {
                cache.put(pending.query.name, pending.query.period, pending.parser.stats());
                received(now);
            }
            case HIDDEN, NICKED -> {
                String name = pending.query.name;
                if (reply.state() == SkyWarsStatsReply.State.NICKED) cache.markNicked(name);
                else cache.hide(name);
                for (Period period : Period.values()) checked.add(new Query(name, period).key());
                received(now);
            }
            case UNSUPPORTED -> stopRound("unrecognized SkyWars stats format");
            default -> { }
        }
        return reply.hide() && hideChat.on();
    }

    public void manualCommand(String command) {
        if (!showing() || sending) return;
        String verb = command.stripLeading().split("\\s+", 2)[0];
        if (!verb.equalsIgnoreCase("stats") && !verb.equalsIgnoreCase("statsall")) return;
        pending = null;
        footerUntil = 0;
        nextAfterManual = Util.getMillis() + RESPONSE_TIMEOUT_MS;
    }

    private void received(long now) {
        pending = null;
        footerUntil = now + 250;
        if (saveAt == 0) saveAt = now + SAVE_DELAY_MS;
    }

    private void syncWorld(Minecraft client, long now) {
        var current = client.getConnection();
        if (client.level == world && current == connection) return;
        world = client.level;
        connection = current;
        tree = null;
        pending = null;
        checked.clear();
        skyWars = statsHint = commandAvailable = supported = blocked = false;
        settleUntil = now + WORLD_SETTLE_MS;
        nextAfterManual = footerUntil = 0;
        VibeFabric.TARGETS.setTemporary(List.of());
    }

    private void pauseRequests() {
        pending = null;
        footerUntil = 0;
        VibeFabric.TARGETS.setTemporary(List.of());
    }

    private void stopRound(String reason) {
        blocked = true;
        pauseRequests();
        VibeFabric.LOGGER.info("Stats Checker paused for this world because there was {}.", reason);
    }

    public void save() {
        saveAt = 0;
        if (cache == null) return;
        try {
            cache.save();
        } catch (IOException error) {
            VibeFabric.LOGGER.warn("Could not save the SkyWars stats cache", error);
            saveAt = Util.getMillis() + 10000;
        }
    }

    public boolean showing() { return module.active() && supported && !blocked && cache != null; }

    public List<Row> rows(String name) { return showing() ? rows(cache.get(name)) : List.of(); }

    public List<Row> preview() {
        return module.active()
                ? rows(new SkyWarsStatsCache.Entry(new Stats(122, 3.2, 55), new Stats(2, 7.6, 99), false, false))
                : List.of();
    }

    List<Row> rows(SkyWarsStatsCache.Entry entry) {
        if (entry.hidden()) return List.of(new Row("Stats: Hidden", "", "", false, false));
        if (entry.nicked()) return List.of(new Row("Stats: Nicked", "", "", false, false));
        if (entry.allTime() == null && entry.monthly() == null) return List.of();
        var rows = new ArrayList<Row>(3);
        Stats all = entry.allTime(), month = entry.monthly();
        addRow(rows, "K/D", all == null ? "" : format(all.kd(), true), month == null ? "" : format(month.kd(), true),
                goodKd(all, allTimeKd), goodKd(month, monthlyKd));
        addRow(rows, "Rank", rank(all), rank(month), goodRank(all, allTimeRank), goodRank(month, monthlyRank));
        addRow(rows, "Win%", all == null ? "" : format(all.winRate(), false) + "%", month == null ? "" : format(month.winRate(), false) + "%",
                goodWin(all, allTimeWinRate), goodWin(month, monthlyWinRate));
        return rows;
    }

    boolean isGood(SkyWarsStatsCache.Entry entry) {
        Stats all = entry.allTime(), month = entry.monthly();
        return !entry.hidden() && (goodKd(all, allTimeKd) || goodKd(month, monthlyKd)
                || goodRank(all, allTimeRank) || goodRank(month, monthlyRank)
                || goodWin(all, allTimeWinRate) || goodWin(month, monthlyWinRate));
    }

    boolean shouldTarget(SkyWarsStatsCache.Entry entry) {
        return entry.nicked() || autoTarget.on() && isGood(entry);
    }

    private void addRow(List<Row> rows, String label, String all, String month, boolean goodAll, boolean goodMonth) {
        if (goodOnly.on()) {
            if (!goodAll) all = "";
            if (!goodMonth) month = "";
        }
        if (!all.isEmpty() || !month.isEmpty()) rows.add(new Row(label, all, month, goodAll, goodMonth));
    }

    private static boolean goodKd(Stats stats, Option limit) { return stats != null && stats.kd() > limit.decimal(); }
    private static boolean goodWin(Stats stats, Option limit) { return stats != null && stats.winRate() > limit.decimal(); }
    private static boolean goodRank(Stats stats, Option limit) {
        return stats != null && stats.rank() > 0 && stats.rank() <= limit.number();
    }

    private static String rank(Stats stats) {
        return stats == null ? "" : stats.rank() == 0 ? "—" : Integer.toString(stats.rank());
    }

    private static String format(double value, boolean keepDecimal) {
        String text = String.format(Locale.ROOT, "%.2f", value);
        if (!keepDecimal && text.endsWith(".00")) return text.substring(0, text.length() - 3);
        return text.endsWith("0") ? text.substring(0, text.length() - 1) : text;
    }

    static Query nextQuery(List<String> players, Set<Query> checked, SkyWarsStatsCache cache) {
        Query missingPeriod = null, refresh = null;
        for (String player : players) {
            var entry = cache.get(player);
            for (Period period : Period.values()) {
                var query = new Query(player, period);
                if (checked.contains(query.key())) continue;
                if (entry.unseen()) return query;
                if (!entry.knows(period)) {
                    if (missingPeriod == null) missingPeriod = query;
                } else if (refresh == null) refresh = query;
            }
        }
        return missingPeriod == null ? refresh : missingPeriod;
    }

    private static List<String> players(Minecraft client) {
        var names = new LinkedHashMap<String, String>();
        String self = client.player.getGameProfile().name();
        for (var player : client.level.players()) if (!player.isSpectator())
            include(names, self, player.getGameProfile().name());
        for (var info : client.getConnection().getListedOnlinePlayers()) if (info.getGameMode() != GameType.SPECTATOR)
            include(names, self, info.getProfile().name());
        return List.copyOf(names.values());
    }

    private static void include(LinkedHashMap<String, String> players, String self, String candidate) {
        if (!candidate.equalsIgnoreCase(self) && SkyWarsStatsReply.USERNAME.matcher(candidate).matches()) {
            players.putIfAbsent(SkyWarsStatsCache.key(candidate), candidate);
        }
    }

    private static boolean advertised(ClientPacketListener connection, String command) {
        var nodes = connection.commandSuggestions().parse(command, connection.getSuggestionsProvider())
                .parseResults().getContext().getNodes();
        return !nodes.isEmpty() && nodes.getFirst().getNode().getName().equals(command);
    }

    private static boolean gomme(ClientPacketListener connection, boolean skyWars) {
        var server = connection.getServerData();
        return server != null && gommeAddress(server.ip, skyWars);
    }

    static boolean gommeAddress(String address, boolean skyWars) {
        String host = ServerAddress.parseString(address).getHost().toLowerCase(Locale.ROOT);
        if (host.endsWith(".")) host = host.substring(0, host.length() - 1);
        return host.equals("gommehd.net") || host.endsWith(".gommehd.net")
                || skyWars && (host.equals("liquidproxy.net") || host.endsWith(".liquidproxy.net"));
    }
}
