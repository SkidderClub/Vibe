package dev.vibe.fabric.screen;

/** Retargets from the current value, including when a setting changes during an animation. */
final class HudTween {
    private float from, value, target;
    private long started;
    private boolean initialized;

    float update(float requested, long now, float duration, String easing) {
        if (!initialized) snap(requested);
        if (requested != target) {
            from = value;
            target = requested;
            started = now;
        }
        float progress = duration <= 0 ? 1 : Math.clamp((now - started) / duration, 0, 1);
        progress = switch (easing) {
            case "Smoothstep" -> progress * progress * (3 - 2 * progress);
            case "Cubic" -> 1 - (1 - progress) * (1 - progress) * (1 - progress);
            default -> progress;
        };
        value = from + (target - from) * progress;
        return value;
    }

    void snap(float value) {
        this.value = from = target = value;
        initialized = true;
    }
}
