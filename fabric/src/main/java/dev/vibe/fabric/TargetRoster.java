package dev.vibe.fabric;

import com.google.gson.Gson;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.NavigableMap;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;

/** Priority combat targets persisted independently of profiles, mirroring Legacy TargetManager. */
public final class TargetRoster {
    private record FileData(List<String> targets) { }

    private static final Gson JSON = new Gson();
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]{1,16}");
    private final NavigableMap<String, String> entries = new TreeMap<>(Comparator.naturalOrder());
    private Set<String> temporary = Set.of();
    private final Path path;

    TargetRoster(Path directory) { path = directory.resolve("targets.json"); }

    void load() {
        if (!Files.isRegularFile(path)) return;
        try (var reader = Files.newBufferedReader(path)) {
            var root = JsonParser.parseReader(reader);
            if (!root.isJsonObject()) return;
            var array = root.getAsJsonObject().getAsJsonArray("targets");
            if (array == null) return;
            for (var item : array) {
                if (!item.isJsonPrimitive() || !item.getAsJsonPrimitive().isString()) continue;
                String name = item.getAsString().strip();
                if (NAME.matcher(name).matches()) entries.putIfAbsent(key(name), name);
            }
        } catch (IOException | RuntimeException error) {
            VibeFabric.LOGGER.warn("Could not load Vibe priority targets", error);
        }
    }

    public List<String> list() { return List.copyOf(entries.values()); }
    public boolean isPriority(String name) {
        if (name == null) return false;
        String lookup = key(name);
        return entries.containsKey(lookup) || temporary.contains(lookup);
    }

    public void setTemporary(Collection<String> names) {
        temporary = names.isEmpty() ? Set.of()
                : names.stream().map(TargetRoster::key).collect(java.util.stream.Collectors.toUnmodifiableSet());
    }

    public boolean add(String input) {
        if (input == null) return false;
        String name = input.strip();
        if (!NAME.matcher(name).matches() || entries.containsKey(key(name))) return false;
        var updated = new TreeMap<>(entries);
        updated.put(key(name), name);
        return save(updated);
    }

    public boolean remove(String input) {
        if (input == null) return false;
        String lookup = key(input.strip());
        if (!entries.containsKey(lookup)) return false;
        var updated = new TreeMap<>(entries);
        updated.remove(lookup);
        return save(updated);
    }

    private boolean save(NavigableMap<String, String> updated) {
        try {
            Files.createDirectories(path.getParent());
            Path temp = Files.createTempFile(path.getParent(), "targets-", ".json");
            try {
                try (var writer = Files.newBufferedWriter(temp)) {
                    JSON.toJson(new FileData(List.copyOf(updated.values())), writer);
                }
                try { Files.move(temp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
                catch (AtomicMoveNotSupportedException ignored) { Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING); }
                entries.clear();
                entries.putAll(updated);
                return true;
            } finally { Files.deleteIfExists(temp); }
        } catch (IOException error) {
            VibeFabric.LOGGER.warn("Could not save Vibe priority targets", error);
            return false;
        }
    }

    private static String key(String name) { return name.toLowerCase(Locale.ROOT); }
}
