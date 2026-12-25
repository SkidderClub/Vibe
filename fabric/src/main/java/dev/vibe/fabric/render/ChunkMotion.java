package dev.vibe.fabric.render;

import dev.vibe.fabric.VibeFabric;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Util;

/** Snapshot Legacy's terrain settings once per frame for every render layer. */
public final class ChunkMotion {
    private static ClientLevel world;
    private static long now, enabledAt;
    private static int mode;
    private static float inverseDuration = 1f / 600, distance = 16;
    private static LocalPlayer spawned;
    private static boolean settling;
    private static int spawnX, spawnZ;
    private ChunkMotion() {}

    public static void frame() {
        var client = Minecraft.getInstance();
        var visuals = VibeFabric.MODULES.visuals;
        trackSpawn();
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

    /** The server can still move a new player while the loading screen is up, so the chunk is final once it closes. */
    private static void trackSpawn() {
        var client = Minecraft.getInstance();
        if (client.player == null) return;
        if (client.player != spawned) {
            spawned = client.player;
            settling = true;
        }
        if (!settling) return;
        spawnX = client.player.chunkPosition().x();
        spawnZ = client.player.chunkPosition().z();
        settling = client.gui.screen() instanceof LevelLoadingScreen;
    }

    /** The chunk the player spawned in and the four that share a side with it stay in place. */
    public static boolean still(int chunkX, int chunkZ) {
        trackSpawn();
        return spawned != null && Math.abs(chunkX - spawnX) + Math.abs(chunkZ - spawnZ) <= 1;
    }

    public static float visibility(float original, long uploadedAt, long section) {
        if (mode == 0) return original;
        if (uploadedAt <= 0 || uploadedAt < enabledAt || still(SectionPos.x(section), SectionPos.z(section))) return 1f;
        float remaining = 1 - Math.clamp((now - uploadedAt) * inverseDuration, 0, 1);
        remaining = remaining * remaining * remaining;
        if (remaining <= 0) return 1f;
        // Encode into the terrain shader's visibility slot, which is otherwise 0..1.
        return -(mode * 64 + distance + remaining * .5f);
    }
}
