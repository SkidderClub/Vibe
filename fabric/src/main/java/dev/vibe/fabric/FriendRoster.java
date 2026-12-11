package dev.vibe.fabric;

import com.google.gson.Gson;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.regex.Pattern;

/** Stores the same roster format as Legacy, independently of client profiles. */
public final class FriendRoster {
    public record Friend(String name, String alias, long added, String cosmeticPreset) { }
    private record FileData(List<Friend> friends) { }

    private static final Gson JSON = new Gson();
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]{1,16}");
    private final NavigableMap<String, Friend> entries = new TreeMap<>(Comparator.naturalOrder());
    private final Path path;
    private long revision;

    FriendRoster(Path directory) { path = directory.resolve("friends.json"); }

    void load() {
        if (!Files.isRegularFile(path)) return;
        try (var reader = Files.newBufferedReader(path)) {
            var data = JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("friends");
            if (data == null) return;
            for (var item : data) {
                if (!item.isJsonObject()) continue;
                var friend = JSON.fromJson(item, Friend.class);
                if (friend.name() == null || !NAME.matcher(friend.name()).matches()) continue;
                String alias = friend.alias() == null || friend.alias().isBlank() ? friend.name() : friend.alias();
                entries.putIfAbsent(key(friend.name()), new Friend(friend.name(), alias, friend.added(), friend.cosmeticPreset()));
            }
        } catch (IOException | RuntimeException error) {
            VibeFabric.LOGGER.warn("Could not load Vibe friends", error);
        }
    }

    public Friend find(String name) { return entries.get(key(name)); }
    public List<Friend> list() { return List.copyOf(entries.values()); }
    public long revision() { return revision; }

    public void add(String input, String alias) throws IOException {
        String name = input.strip();
        if (!NAME.matcher(name).matches()) throw new IllegalArgumentException("Enter a Minecraft username (1–16 characters).");
        if (find(name) != null) throw new IllegalArgumentException("This player is already in your friends list.");
        var updated = new TreeMap<>(entries);
        updated.put(key(name), new Friend(name, alias(name, alias), System.currentTimeMillis(), ""));
        save(updated);
    }

    public void rename(Friend friend, String alias) throws IOException {
        var updated = new TreeMap<>(entries);
        updated.put(key(friend.name()), new Friend(friend.name(), alias(friend.name(), alias), friend.added(), friend.cosmeticPreset()));
        save(updated);
    }

    public void setCosmeticPreset(String name, String preset) throws IOException {
        Friend friend = find(name);
        if (friend == null) throw new IllegalArgumentException("The selected friend is no longer saved.");
        String value = preset == null ? "" : preset.strip();
        if (value.equals(friend.cosmeticPreset())) return;
        var updated = new TreeMap<>(entries);
        updated.put(key(name), new Friend(friend.name(), friend.alias(), friend.added(), value));
        save(updated);
    }

    public void remove(Friend friend) throws IOException {
        var updated = new TreeMap<>(entries);
        updated.remove(key(friend.name()));
        save(updated);
    }

    private void save(NavigableMap<String, Friend> updated) throws IOException {
        Files.createDirectories(path.getParent());
        Path temp = Files.createTempFile(path.getParent(), "friends-", ".json");
        try {
            try (var writer = Files.newBufferedWriter(temp)) { JSON.toJson(new FileData(List.copyOf(updated.values())), writer); }
            try { Files.move(temp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
            catch (AtomicMoveNotSupportedException ignored) { Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING); }
            entries.clear();
            entries.putAll(updated);
            revision++;
        } finally { Files.deleteIfExists(temp); }
    }

    private static String alias(String name, String input) {
        String clean = input.strip();
        if (clean.isEmpty()) return name;
        if (!NAME.matcher(clean).matches()) throw new IllegalArgumentException("An alias can use 1–16 letters, numbers or underscores.");
        return clean;
    }

    private static String key(String name) { return name.toLowerCase(Locale.ROOT); }
}
