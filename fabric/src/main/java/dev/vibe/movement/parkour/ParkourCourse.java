package dev.vibe.movement.parkour;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;

/** Finds which blocks belong to the course: the platforms between the player and the goal. */
final class ParkourCourse {
    record Block(int x, int y, int z) { }
    record Area(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) { }

    private static final int DROP = 24;
    /** The square of how wide a gap one jump crosses, by the blocks it goes down: usually, and with the best run-up there is. */
    private static final double[] REACH = reach(3.6), FAR = reach(4.5);

    private ParkourCourse() { }

    /** The square of the gap between two blocks for a player who stands as far over both edges as possible. */
    private static double gap(int dx, int dz) {
        double x = Math.max(0, Math.abs(dx) - 1.6), z = Math.max(0, Math.abs(dz) - 1.6);
        return x * x + z * z;
    }

    private static double[] reach(double flat) {
        double[] squares = new double[DROP + 1];
        double y = 0, v = .42;
        int ticks = 0;
        for (int drop = 0; drop <= DROP; drop++) {
            while (v > 0 || y > -drop) { y += v; v = (v - .08) * .98; ticks++; }
            double far = Math.min(7.4, flat + (ticks - 12) * .3);
            squares[drop] = far * far;
        }
        return squares;
    }

    /** Whether the best jump there is could get this far. */
    static boolean reaches(int dx, int dy, int dz) { return gap(dx, dz) <= FAR[Math.max(0, -dy)] + (dy < 0 ? 2 : 0); }

    /** The space between the start and the goals, or null when no jumps connect them. Far also counts the longest jumps. */
    static Area area(ParkourWorld world, ParkourState start, Set<Block> goals, boolean far, BooleanSupplier cancelled) {
        double[] reach = far ? FAR : REACH;
        Map<Block, Integer> out = spread(world, floor(world, start), goals, reach, false, cancelled);
        List<Block> reached = new ArrayList<>();
        int length = Integer.MAX_VALUE;
        for (Block goal : goals) if (out.containsKey(goal)) { reached.add(goal); length = Math.min(length, out.get(goal)); }
        if (reached.isEmpty()) return null;
        Map<Block, Integer> back = spread(world, reached, Set.of(), reach, true, cancelled);
        Block one = reached.getFirst();
        int limit = length + 4 + (far ? length / 2 : 0), minX = one.x, minY = one.y, minZ = one.z, maxX = minX, maxY = minY, maxZ = minZ;
        for (var entry : out.entrySet()) {
            Integer rest = back.get(entry.getKey());
            if (rest == null || entry.getValue() + rest > limit) continue;
            Block b = entry.getKey();
            minX = Math.min(minX, b.x); minY = Math.min(minY, b.y); minZ = Math.min(minZ, b.z);
            maxX = Math.max(maxX, b.x); maxY = Math.max(maxY, b.y); maxZ = Math.max(maxZ, b.z);
        }
        return new Area(minX - 2, minY - 1, minZ - 2, maxX + 2, maxY + 4, maxZ + 2);
    }

    /** Blocks that ordinary jumps may lead to when none reaches the goal, the closest to it first and each a few blocks further back. */
    static List<Block> closest(ParkourWorld world, ParkourState start, ParkourGoal goal, BooleanSupplier cancelled) {
        double limit = away(goal, (int)Math.floor(start.x), (int)Math.floor(start.y) - 1, (int)Math.floor(start.z)) - 3;
        List<Block> all = new ArrayList<>(spread(world, floor(world, start), Set.of(), REACH, false, cancelled).keySet());
        all.sort(Comparator.comparingDouble(b -> away(goal, b.x, b.y, b.z)));
        List<Block> picked = new ArrayList<>();
        double last = Double.NEGATIVE_INFINITY;
        for (Block b : all) {
            double away = away(goal, b.x, b.y, b.z);
            if (away > limit) break;
            if (away < last + 1.5 || world.get(b.x, b.y, b.z).holds()) continue;
            picked.add(b);
            last = away;
        }
        return picked;
    }

    static double away(ParkourGoal goal, int x, int y, int z) {
        return Math.hypot(goal.x() - x, goal.z() - z) + Math.abs(goal.y() - y) * .5;
    }

    private static List<Block> floor(ParkourWorld world, ParkourState s) {
        List<Block> list = new ArrayList<>();
        int x = (int)Math.floor(s.x), y = (int)Math.floor(s.y + .01), z = (int)Math.floor(s.z);
        for (int dy = 0; dy >= -2 && list.isEmpty(); dy--) for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++)
            if (usable(world, x + dx, y + dy, z + dz)) list.add(new Block(x + dx, y + dy, z + dz));
        return list;
    }

    /** Counts jumps, not ticks. Steps are generous; the exact search sorts out the impossible ones. */
    private static Map<Block, Integer> spread(ParkourWorld world, List<Block> from, Set<Block> until, double[] reach, boolean reverse, BooleanSupplier cancelled) {
        Map<Block, Integer> seen = new HashMap<>();
        ArrayDeque<Block> open = new ArrayDeque<>(from);
        for (Block b : from) seen.put(b, 0);
        int end = Integer.MAX_VALUE;
        while (!open.isEmpty() && !cancelled.getAsBoolean()) {
            Block b = open.poll();
            int jumps = seen.get(b) + 1;
            if (jumps > end) break;
            boolean spring = world.bounce(b.x, b.y, b.z) > 0;
            for (int dy = -DROP; dy <= (reverse || spring ? 14 : 2); dy++) for (int dx = -9; dx <= 9; dx++) for (int dz = -9; dz <= 9; dz++) {
                double gap = gap(dx, dz);
                if (gap > (spring || reverse ? reach[DROP] : reach[Math.max(0, -dy)])) continue;
                Block to = reverse ? new Block(b.x - dx, b.y - dy, b.z - dz) : new Block(b.x + dx, b.y + dy, b.z + dz);
                if (reverse && (dy > 2 || gap > reach[Math.max(0, -dy)]) && world.bounce(to.x, to.y, to.z) == 0) continue;
                if (seen.containsKey(to) || !usable(world, to.x, to.y, to.z)) continue;
                seen.put(to, jumps);
                open.add(to);
                if (until.contains(to)) end = Math.min(end, jumps + 4 + (reach == FAR ? jumps / 2 : 0));
            }
        }
        return seen;
    }

    static boolean usable(ParkourWorld world, int x, int y, int z) {
        ParkourCell cell = world.get(x, y, z);
        if (cell.deadly()) return false;
        // The side of honey holds a player too.
        if (cell.holds() || cell.honey()) return true;
        if (cell.empty()) return false;
        ParkourCell above = world.get(x, y + 1, z);
        return above.top() < .9 || cell.top() < .6 || !covers(above);
    }

    /** Whether a block leaves no room to stand beside it, as a fence post would. */
    private static boolean covers(ParkourCell cell) {
        double[] b = cell.boxes();
        for (int i = 0; i < b.length; i += 6)
            if (b[i + 4] >= .9 && b[i] < .1 && b[i + 2] < .1 && b[i + 3] > .9 && b[i + 5] > .9) return true;
        return false;
    }
}
