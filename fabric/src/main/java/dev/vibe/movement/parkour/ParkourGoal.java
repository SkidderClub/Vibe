package dev.vibe.movement.parkour;

import java.util.HashSet;
import java.util.Set;

/** A block to step on, with rest one to stand still on, or with visit one to stand still next to, close enough to use it. */
public record ParkourGoal(int x, int y, int z, boolean visit, boolean rest, boolean plate) {
    public ParkourGoal(int x, int y, int z, boolean visit, boolean rest) { this(x, y, z, visit, rest, false); }
    public ParkourGoal(int x, int y, int z, boolean visit) { this(x, y, z, visit, false); }

    private static final double REACH = 3.8, EYES = 1.62;

    /** Keep the player's centre inside the block on plates, even for a diagonal approach. */
    public boolean insideLanding(double px, double pz) {
        double radius = plate ? .42 : .7;
        return Math.abs(px - x - .5) <= radius && Math.abs(pz - z - .5) <= radius;
    }

    /** Every block the player may end up on. */
    Set<ParkourCourse.Block> spots(ParkourWorld world) {
        if (!visit) return Set.of(new ParkourCourse.Block(x, y, z));
        Set<ParkourCourse.Block> spots = new HashSet<>();
        for (int bx = x - 4; bx <= x + 4; bx++) for (int by = y - 5; by <= y + 2; by++) for (int bz = z - 4; bz <= z + 4; bz++) {
            if (!ParkourCourse.usable(world, bx, by, bz) || world.get(bx, by, bz).climbable()) continue;
            if (sees(world, bx + .5, by + world.get(bx, by, bz).top() + EYES, bz + .5)) spots.add(new ParkourCourse.Block(bx, by, bz));
        }
        return spots;
    }

    /** Whether the block can be used from these eyes. */
    boolean sees(ParkourWorld world, double ex, double ey, double ez) {
        double dx = x + .5 - ex, dy = y + .44 - ey, dz = z + .5 - ez, length = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (length > REACH) return false;
        int steps = (int)Math.ceil(length * 20);
        for (int i = 0; i <= steps; i++) {
            double t = (double)i / steps, px = ex + dx * t, py = ey + dy * t, pz = ez + dz * t;
            int bx = (int)Math.floor(px), by = (int)Math.floor(py), bz = (int)Math.floor(pz);
            if (bx == x && by == y && bz == z) return true;
            // Fences and plants have outlines that differ from what they stop, so any block in between counts.
            if (world.get(bx, by, bz) != ParkourCell.AIR) return false;
        }
        return true;
    }
}
