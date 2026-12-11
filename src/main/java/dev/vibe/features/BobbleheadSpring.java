package dev.vibe.features;

/** Cosmetic head pose shared across Minecraft versions. */
public final class BobbleheadSpring {
    private float lastYaw, lastY, roll, pitch, rollVelocity, pitchVelocity;

    public void start(float yaw, float velocityY) {
        lastYaw = yaw;
        lastY = velocityY;
        roll = pitch = rollVelocity = pitchVelocity = 0;
    }

    public void tick(float yaw, float velocityY, float damping) {
        float turn = (yaw - lastYaw) % 360F;
        if (turn >= 180F) turn -= 360F;
        if (turn < -180F) turn += 360F;
        lastYaw = yaw;
        rollVelocity += clamp(-turn * .006F, .2F);
        pitchVelocity += clamp((lastY - velocityY) * .18F, .12F);
        lastY = velocityY;
        rollVelocity = (rollVelocity - roll * .22F) * damping;
        pitchVelocity = (pitchVelocity - pitch * .22F) * damping;
        roll = clamp(roll + rollVelocity, .4F);
        pitch = clamp(pitch + pitchVelocity, .3F);
    }

    private static float clamp(float value, float limit) { return Math.max(-limit, Math.min(limit, value)); }
    public float roll(float strength) { return roll * strength; }
    public float pitch(float strength) { return pitch * strength; }
}
