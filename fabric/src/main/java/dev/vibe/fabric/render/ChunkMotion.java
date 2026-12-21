package dev.vibe.fabric.render;

import dev.vibe.fabric.VibeFabric;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Util;

/** Snapshot Legacy's terrain settings once per frame for every render layer. */
public final class ChunkMotion {
    private static ClientLevel world;
    private static long now, enabledAt;
    private static int mode;
    private static float inverseDuration = 1f / 600, distance = 16;
    private ChunkMotion() {}

    public static void frame() {
        var client = Minecraft.getInstance();
        var visuals = VibeFabric.MODULES.visuals;
        boolean running = client.level != null && visuals.chunkAnimation.active();
        now = Util.getMillis();
        if (world != client.level || running != (mode != 0)) {
            enabledAt = now;
            world = client.level;
        }
        mode = running ? switch (visuals.chunkMode.value()) {
            case "Drop" -> 2;
            case "Slide" -> 3;
            case "Grow" -> 4;
            default -> 1;
        } : 0;
        inverseDuration = 1f / visuals.chunkDuration.number();
        distance = visuals.chunkDistance.number();
    }

    public static int mode() { return mode; }
    public static float inverseDuration() { return inverseDuration; }
    public static float distance() { return distance; }
    public static float enabledMillis() { return Math.max(0, now - enabledAt); }

    public static float visibility(float original, long uploadedAt) {
        if (mode == 0) return original;
        if (uploadedAt <= 0 || uploadedAt < enabledAt) return 1f;
        float remaining = 1 - Math.clamp((now - uploadedAt) * inverseDuration, 0, 1);
        remaining = remaining * remaining * remaining;
        if (remaining <= 0) return 1f;
        // Encode into the terrain shader's visibility slot, which is otherwise 0..1.
        return -(mode * 64 + distance + remaining * .5f);
    }
}
