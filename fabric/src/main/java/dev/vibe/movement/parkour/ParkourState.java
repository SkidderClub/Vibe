package dev.vibe.movement.parkour;

/** Everything about the player that decides where the next tick ends. */
public final class ParkourState {
    public double x, y, z, vx, vy, vz;
    public boolean ground, sprinting, blocked;
    /** Whether the last step ended in water. */
    boolean wet;
    public int jumpDelay;
    /** Where the last step was headed; only matters when turning is limited. */
    public float yaw;
    /** The block the player stands on, as Minecraft picks it when several are below the feet. */
    boolean supported;
    int supportX, supportY, supportZ;

    public ParkourState() { }

    public ParkourState(double x, double y, double z) {
        this.x = x; this.y = y; this.z = z;
        ground = true;
    }

    public ParkourState copy() {
        ParkourState s = new ParkourState();
        s.x = x; s.y = y; s.z = z; s.vx = vx; s.vy = vy; s.vz = vz;
        s.ground = ground; s.sprinting = sprinting; s.blocked = blocked; s.jumpDelay = jumpDelay; s.yaw = yaw;
        s.wet = wet; s.supported = supported; s.supportX = supportX; s.supportY = supportY; s.supportZ = supportZ;
        return s;
    }

    public double distance(double px, double py, double pz) {
        return Math.sqrt((x - px) * (x - px) + (y - py) * (y - py) + (z - pz) * (z - pz));
    }
}
