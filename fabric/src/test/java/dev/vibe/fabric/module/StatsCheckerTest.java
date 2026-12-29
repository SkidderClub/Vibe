package dev.vibe.fabric.module;

import dev.vibe.fabric.module.SkyWarsStatsReply.Period;
import dev.vibe.fabric.module.SkyWarsStatsReply.State;
import dev.vibe.fabric.module.SkyWarsStatsReply.Stats;
import dev.vibe.fabric.module.StatsCheckerModule.Query;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class StatsCheckerTest {
    @Rule public final TemporaryFolder folder = new TemporaryFolder();
    private static final String MONTHLY = """
            -= §eStatistiken von §6INVIS_GUARD §7(30 Tage) =-
            Position im Ranking: §e1.521
            Punkte: 4
            Kills: 4
            Deaths: 24
            K/D: 0.17
            Gespielte Spiele: 24
            Gewonnene Spiele: 0
            Siegesquote: 0 %
            -----------------------
            """;
    private static final String NICKED = """
            -= Statistiken von NickedStats (30 Tage) =-
            Position im Ranking: §e-1
            Punkte: 0
            Kills: 0
            Deaths: 0
            K/D: 0
            Gespielte Spiele: 0
            Gewonnene Spiele: 0
            Siegesquote: 0 %
            -----------------------
            """;

    @Test public void decodesColoredMonthlyAndAllTimeCards() {
        var monthly = new SkyWarsStatsReply("invis_guard", Period.MONTHLY);
        assertEquals(new SkyWarsStatsReply.Result(State.COMPLETE, true), monthly.accept(MONTHLY));
        assertEquals(new Stats(1521, .17, 0), monthly.stats());
        var all = new SkyWarsStatsReply("INVIS_GUARD", Period.ALL_TIME);
        String response = MONTHLY.replace("30 Tage", "insgesamt").replace("1.521", "434.450")
                .replace("0.17", "3,25").replace("0 %", "55,5\u00a0%");
        assertEquals(State.COMPLETE, all.accept(response).state());
        assertEquals(new Stats(434450, 3.25, 55.5), all.stats());
    }

    @Test public void recognizesGommeSkyWarsThroughItsRelayAndUsesTheServerCommandHint() {
        String relay = "test.eu-fra.liquidproxy.net:25565";
        assertTrue(StatsCheckerModule.gommeAddress("play.gommehd.net.", false));
        assertFalse(StatsCheckerModule.gommeAddress(relay, false));
        assertTrue(StatsCheckerModule.gommeAddress(relay, true));
        assertFalse(StatsCheckerModule.gommeAddress("liquidproxy.net.example.test", true));
        assertEquals(SkyWarsStatsReply.Announcement.SKYWARS,
                SkyWarsStatsReply.announcement("§9[SkyWars] §7Map: Pirates von GommeHD.net Buildteam"));
        assertEquals(SkyWarsStatsReply.Announcement.STATS_AVAILABLE,
                SkyWarsStatsReply.announcement("[SkyWars] Mit /stats und /level kannst du alle deine Statistiken einsehen"));
        assertEquals(SkyWarsStatsReply.Announcement.NONE,
                SkyWarsStatsReply.announcement("[Lobby] Mit /stats und /level kannst du alle deine Statistiken einsehen"));
    }

    @Test public void correlatesSplitCardsAndPreservesUnrelatedChat() {
        var reply = new SkyWarsStatsReply("INVIS_GUARD", Period.MONTHLY);
        assertEquals(State.UNRELATED, reply.accept(MONTHLY.replace("INVIS_GUARD", "AnotherPlayer")).state());
        assertEquals(State.UNRELATED, reply.accept(MONTHLY.replace("30 Tage", "insgesamt")).state());
        var lines = MONTHLY.lines().toList();
        assertTrue(reply.accept(lines.getFirst()).hide());
        assertFalse(reply.accept("[SkyWars] The round begins!").hide());
        for (String line : lines.subList(1, 8)) assertEquals(State.PART, reply.accept(line).state());
        assertEquals(State.COMPLETE, reply.accept(lines.get(8)).state());
        assertTrue(SkyWarsStatsReply.separator(lines.getLast()));
    }

    @Test public void hiddenAndDifferentFormatsHaveDistinctResults() {
        var hidden = new SkyWarsStatsReply("INVIS_GUARD", Period.ALL_TIME);
        var result = hidden.accept("§9[SkyWars] §cDie Statistiken von diesem Spieler sind versteckt");
        assertEquals(new SkyWarsStatsReply.Result(State.HIDDEN, true), result);
        assertNull(hidden.stats());
        var otherGame = new SkyWarsStatsReply("INVIS_GUARD", Period.MONTHLY);
        assertEquals(State.UNSUPPORTED, otherGame.accept(MONTHLY.replace("Deaths:", "Beds broken:")).state());
        assertNull(otherGame.stats());
        var badValue = new SkyWarsStatsReply("INVIS_GUARD", Period.MONTHLY);
        assertEquals(State.UNSUPPORTED, badValue.accept(MONTHLY.replace("0 %", "101 %")).state());
    }

    @Test public void invalidRankAndZeroStatsMarkNickedInBundledOrSplitReplies() {
        var nicked = new SkyWarsStatsReply("NickedStats", Period.MONTHLY);
        assertEquals(new SkyWarsStatsReply.Result(State.NICKED, true), nicked.accept(NICKED));
        assertNull(nicked.stats());

        var split = new SkyWarsStatsReply("NickedStats", Period.ALL_TIME);
        var lines = NICKED.replace("30 Tage", "insgesamt").lines().toList();
        for (String line : lines.subList(0, 8)) assertEquals(State.PART, split.accept(line).state());
        assertEquals(new SkyWarsStatsReply.Result(State.NICKED, true), split.accept(lines.get(8)));

        var unranked = new SkyWarsStatsReply("NickedStats", Period.MONTHLY);
        assertEquals(State.COMPLETE, unranked.accept(NICKED.replace("Punkte: 0", "Punkte: 100")).state());
        assertEquals(new Stats(0, 0, 0), unranked.stats());
    }

    @Test public void cacheKeepsBothPeriodsAcrossRunsAndHidesPrivateValues() throws Exception {
        var path = folder.getRoot().toPath().resolve("stats.json");
        var cache = new SkyWarsStatsCache(path);
        Stats month = new Stats(2, 7.6, 99), all = new Stats(122, 3, 55);
        cache.put("Example", Period.MONTHLY, month);
        cache.put("EXAMPLE", Period.ALL_TIME, all);
        cache.save();

        var reloaded = new SkyWarsStatsCache(path);
        assertEquals(new SkyWarsStatsCache.Entry(all, month, false, false), reloaded.get("example"));
        reloaded.hide("Example");
        reloaded.save();
        var hidden = new SkyWarsStatsCache(path).get("Example");
        assertTrue(hidden.hidden());
        assertNull(hidden.allTime());
        assertNull(hidden.monthly());
    }

    @Test public void nickedEntriesPersistAndAreTemporaryTargetsEvenWithGoodStatsTargetingOff() throws Exception {
        var path = folder.getRoot().toPath().resolve("stats.json");
        Files.writeString(path, """
                {"old":{"hidden":true},"nick":{"monthly":{"rank":2,"kd":7.6,"winRate":55},"hidden":false}}
                """);
        var cache = new SkyWarsStatsCache(path);
        assertTrue(cache.get("old").hidden());
        assertFalse(cache.get("old").nicked());
        assertTrue(cache.get("nick").knows(Period.MONTHLY));
        cache.markNicked("Nick");
        cache.save();

        var reloaded = new SkyWarsStatsCache(path);
        var entry = reloaded.get("NICK");
        var module = new StatsCheckerModule();
        module.goodOnly.set("On");
        assertTrue(entry.nicked());
        assertTrue(entry.knows(Period.ALL_TIME));
        assertNull(entry.monthly());
        assertEquals("Stats: Nicked", module.rows(entry).getFirst().label());
        assertTrue(module.shouldTarget(entry));
        assertFalse(module.shouldTarget(reloaded.get("old")));

        reloaded.put("Nick", Period.MONTHLY, new Stats(2, 7.6, 55));
        assertFalse(reloaded.get("Nick").nicked());
        assertFalse(module.shouldTarget(reloaded.get("Nick")));
    }

    @Test public void prioritizesMissingPlayersAndPeriodsBeforeRefreshingCachedPlayers() {
        var cache = new SkyWarsStatsCache(folder.getRoot().toPath().resolve("stats.json"));
        Stats stats = new Stats(2, 7.6, 99);
        cache.put("Cached", Period.MONTHLY, stats);
        cache.put("Cached", Period.ALL_TIME, stats);
        cache.put("Partial", Period.MONTHLY, stats);
        cache.hide("Private");
        var players = List.of("Cached", "Partial", "Private", "New");
        Set<Query> checked = new HashSet<>();

        assertNext("New", Period.MONTHLY, players, checked, cache);
        cache.put("New", Period.MONTHLY, stats);
        assertNext("Partial", Period.ALL_TIME, players, checked, cache);
        assertNext("New", Period.ALL_TIME, players, checked, cache);
        assertNext("Cached", Period.MONTHLY, players, checked, cache);
        assertNext("Cached", Period.ALL_TIME, players, checked, cache);
        assertNext("Partial", Period.MONTHLY, players, checked, cache);
    }

    @Test public void goodOnlyKeepsQualifyingValuesAndUsesStrictKdAndWinThresholds() {
        var module = new StatsCheckerModule();
        var exact = new SkyWarsStatsCache.Entry(new Stats(201, 3, 30), new Stats(21, 4, 40), false, false);
        assertTrue(module.hideChat.on());
        assertFalse(module.isGood(exact));
        module.goodOnly.set("On");
        assertTrue(module.rows(exact).isEmpty());

        var entry = new SkyWarsStatsCache.Entry(new Stats(200, 3, 55), new Stats(21, 7.6, 40), false, false);
        assertTrue(module.isGood(entry));
        assertEquals(List.of(
                new StatsCheckerModule.Row("K/D", "", "7.6", false, true),
                new StatsCheckerModule.Row("Rank", "200", "", true, false),
                new StatsCheckerModule.Row("Win%", "55%", "", true, false)), module.rows(entry));
        assertEquals("Stats: Hidden", module.rows(new SkyWarsStatsCache.Entry(null, null, true, false)).getFirst().label());
    }

    private static void assertNext(String player, Period period, List<String> players, Set<Query> checked, SkyWarsStatsCache cache) {
        Query actual = StatsCheckerModule.nextQuery(players, checked, cache);
        assertEquals(new Query(player, period), actual);
        checked.add(actual.key());
    }
}
