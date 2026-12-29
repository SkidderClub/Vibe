package dev.vibe.fabric.module;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.vibe.fabric.module.SkyWarsStatsReply.Period;
import dev.vibe.fabric.module.SkyWarsStatsReply.Stats;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Locale;
import org.slf4j.LoggerFactory;

final class SkyWarsStatsCache {
    private static final Gson JSON = new Gson();
    private static final int LIMIT = 4096;
    private static final Entry EMPTY = new Entry(null, null, false, false);

    record Entry(Stats allTime, Stats monthly, boolean hidden, boolean nicked) {
        Stats get(Period period) { return period == Period.ALL_TIME ? allTime : monthly; }
        boolean knows(Period period) { return hidden || nicked || get(period) != null; }
        boolean unseen() { return !hidden && !nicked && allTime == null && monthly == null; }
    }

    private final Path path;
    private final LinkedHashMap<String, Entry> entries = new LinkedHashMap<>();
    private boolean dirty;

    SkyWarsStatsCache(Path path) {
        this.path = path;
        if (!Files.isRegularFile(path)) return;
        try (var reader = Files.newBufferedReader(path)) {
            var root = JsonParser.parseReader(reader).getAsJsonObject();
            for (var item : root.entrySet()) {
                if (!SkyWarsStatsReply.USERNAME.matcher(item.getKey()).matches()) continue;
                try {
                    Entry entry = JSON.fromJson(item.getValue(), Entry.class);
                    if (entry == null || !valid(entry.allTime) || !valid(entry.monthly)) continue;
                    update(item.getKey(), entry);
                } catch (com.google.gson.JsonParseException invalidEntry) {
                    // A single invalid entry cannot discard the rest of the cache.
                }
            }
        } catch (IOException | RuntimeException error) {
            LoggerFactory.getLogger("Vibe").warn("Could not read the SkyWars stats cache", error);
        }
        dirty = false;
    }

    Entry get(String name) { return entries.getOrDefault(key(name), EMPTY); }

    void put(String name, Period period, Stats stats) {
        Entry previous = get(name);
        update(name, period == Period.ALL_TIME ? new Entry(stats, previous.monthly, false, false)
                : new Entry(previous.allTime, stats, false, false));
    }

    void hide(String name) { update(name, new Entry(null, null, true, false)); }

    void markNicked(String name) { update(name, new Entry(null, null, false, true)); }

    private void update(String name, Entry entry) {
        String key = key(name);
        entries.remove(key);
        entries.put(key, entry);
        if (entries.size() > LIMIT) entries.pollFirstEntry();
        dirty = true;
    }

    void save() throws IOException {
        if (!dirty) return;
        var root = new JsonObject();
        entries.forEach((name, entry) -> root.add(name, JSON.toJsonTree(entry)));
        Files.createDirectories(path.getParent());
        Path temp = Files.createTempFile(path.getParent(), "skywars-stats-", ".tmp");
        try {
            try (var writer = Files.newBufferedWriter(temp)) { JSON.toJson(root, writer); }
            try { Files.move(temp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
            catch (AtomicMoveNotSupportedException ignored) { Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING); }
            dirty = false;
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    static String key(String name) { return name.toLowerCase(Locale.ROOT); }
    private static boolean valid(Stats stats) { return stats == null || stats.valid(); }
}
