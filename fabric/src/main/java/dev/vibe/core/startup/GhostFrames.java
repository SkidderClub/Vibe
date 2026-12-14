package dev.vibe.core.startup;

public final class GhostFrames {
    public static final int FRAMES = 15, COLUMNS = 4, CELL = 256;

    private GhostFrames() { }

    public static int frame(long millis, double fps) {
        return (int)Math.floorMod((long)Math.floor(millis * Math.max(1, Math.min(30, fps)) / 1000), (long)FRAMES);
    }
}
