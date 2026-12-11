package dev.vibe.ui.render;

public final class MotionBlurCurve {
    private MotionBlurCurve() { }

    /** Preserve the same amount of history per second at different frame rates. */
    public static float historyWeight(double strength, double seconds) {
        return strength <= 0 ? 0 : (float)Math.pow(Math.min(.95, strength), Math.max(.001, Math.min(.25, seconds)) * 60);
    }
}
