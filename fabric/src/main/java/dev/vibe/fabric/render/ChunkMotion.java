package dev.vibe.fabric.render;

import dev.vibe.fabric.VibeFabric;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.SectionPos;

public final class ChunkMotion {
    private static final Long2LongOpenHashMap STARTS = new Long2LongOpenHashMap();
    private static ClientLevel world;
    private static long now, enabledAt;
    private static boolean active;
    private ChunkMotion() { }

    public static void frame() {
        var client = Minecraft.getInstance();
        boolean running = client.level != null && VibeFabric.MODULES.visuals.chunkAnimation.active();
        now = System.nanoTime();
        if (world != client.level || active != running) {
            STARTS.clear();
            enabledAt = now;
            world = client.level;
            active = running;
        }
    }

    public static float progress(int x, int y, int z) {
        if (!active) return 1f;
        long key = SectionPos.asLong(x >> 4, y >> 4, z >> 4);
        long began = STARTS.get(key);
        if (began == -1) return 1f;
        long duration = VibeFabric.MODULES.visuals.chunkDuration.number() * 1_000_000L;
        if (began == 0) {
            if (STARTS.size() >= 49152) return 1f;
            if (now - enabledAt < 120_000_000L) { STARTS.put(key, -1); return 1f; }
            STARTS.put(key, now);
            return 0f;
        }
        float t = (now - began) / (float)duration;
        if (t >= 1f) { STARTS.put(key, -1); return 1f; }
        float remaining = 1 - Math.clamp(t, 0, 1);
        return 1 - remaining * remaining * remaining;
    }
}
