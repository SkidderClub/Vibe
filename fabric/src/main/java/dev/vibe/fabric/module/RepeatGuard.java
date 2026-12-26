package dev.vibe.fabric.module;

import java.util.HashMap;
import java.util.Map;

/** Counts identical actions, so one the server keeps undoing cannot block the actions behind it. */
final class RepeatGuard<K> {
    private static final long FORGET_MS = 5000;

    private record Attempt(int count, long at) {}
    private final Map<K, Attempt> attempts = new HashMap<>();

    /** How often this action ran recently. */
    int count(K action, long now) {
        attempts.values().removeIf(attempt -> now - attempt.at > FORGET_MS);
        var attempt = attempts.get(action);
        return attempt == null ? 0 : attempt.count;
    }

    void record(K action, long now) { attempts.put(action, new Attempt(count(action, now) + 1, now)); }
    void clear() { attempts.clear(); }
}
