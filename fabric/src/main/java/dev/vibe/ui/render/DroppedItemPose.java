package dev.vibe.ui.render;

/** The original dropped-item tumble, with a frame-rate-independent settle toward flat. */
public final class DroppedItemPose {
    private float pitch;
    private long previousFrame;

    public float pitch(boolean grounded, double airAngle, double settlingSpeed, long now) {
        if (previousFrame == 0) pitch = grounded ? 90 : (float)airAngle;
        if (grounded) {
            double elapsed = Math.min(.1, (now - previousFrame) / 1e9);
            float blend = 1 - (float)Math.exp(-elapsed * settlingSpeed);
            float target = 90 + 360 * Math.round((pitch - 90) / 360);
            pitch += (target - pitch) * blend;
        } else {
            pitch = (float)airAngle;
        }
        previousFrame = now;
        return pitch;
    }
}
