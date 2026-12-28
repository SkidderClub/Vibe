package dev.vibe.movement.parkour;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

/** Finds which blocks belong to the course: the platforms between the player and the goal. */
final class ParkourCourse {
    record Block(int x, int y, int z) { }
    record Area(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) { }

    private ParkourCourse() { }

    static Area area(ParkourWorld world, ParkourState start, Block goal, BooleanSupplier cancelled) {
        Map<Block, Integer> out = spread(world, floor(world, start), goal, false, cancelled);
        Integer length = out.get(goal);
        if (length == null) return null;
        Map<Block, Integer> back = spread(world, List.of(goal), null, true, cancelled);
        int limit = length + 4, minX = goal.x, minY = goal.y, minZ = goal.z, maxX = minX, maxY = minY, maxZ = minZ;
        for (var entry : out.entrySet()) {
            Integer rest = back.get(entry.getKey());
            if (rest == null || entry.getValue() + rest > limit) continue;
            Block b = entry.getKey();
            minX = Math.min(minX, b.x); minY = Math.min(minY, b.y); minZ = Math.min(minZ, b.z);
            maxX = Math.max(maxX, b.x); maxY = Math.max(maxY, b.y); maxZ = Math.max(maxZ, b.z);
        }
        return new Area(minX - 2, minY - 1, minZ - 2, maxX + 2, maxY + 4, maxZ + 2);
    }

    private static List<Block> floor(ParkourWorld world, ParkourState s) {
        List<Block> list = new ArrayList<>();
        int x = (int)Math.floor(s.x), y = (int)Math.floor(s.y + .01), z = (int)Math.floor(s.z);
        for (int dy = 0; dy >= -2 && list.isEmpty(); dy--) for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++)
            if (usable(world, x + dx, y + dy, z + dz)) list.add(new Block(x + dx, y + dy, z + dz));
        return list;
    }

    /** Counts jumps, not ticks. Steps are generous; the exact search sorts out the impossible ones. */
    private static Map<Block, Integer> spread(ParkourWorld world, List<Block> from, Block until, boolean reverse, BooleanSupplier cancelled) {
        Map<Block, Integer> seen = new HashMap<>();
        ArrayDeque<Block> open = new ArrayDeque<>(from);
        for (Block b : from) seen.put(b, 0);
        int end = Integer.MAX_VALUE;
        while (!open.isEmpty() && !cancelled.getAsBoolean()) {
            Block b = open.poll();
            int jumps = seen.get(b) + 1;
            if (jumps > end) break;
            boolean spring = world.get(b.x, b.y, b.z).bounce() > 0;
            for (int dx = -5; dx <= 5; dx++) for (int dz = -5; dz <= 5; dz++) for (int dy = -12; dy <= (reverse || spring ? 8 : 2); dy++) {
                if (dx * dx + dz * dz > (dy >= 0 ? 25 : dy > -4 ? 34 : 50)) continue;
                Block to = reverse ? new Block(b.x - dx, b.y - dy, b.z - dz) : new Block(b.x + dx, b.y + dy, b.z + dz);
                if (reverse && dy > 2 && world.get(to.x, to.y, to.z).bounce() == 0) continue;
                if (seen.containsKey(to) || !usable(world, to.x, to.y, to.z)) continue;
                seen.put(to, jumps);
                open.add(to);
                if (to.equals(until)) end = jumps + 4;
            }
        }
        return seen;
    }

    private static boolean usable(ParkourWorld world, int x, int y, int z) {
        ParkourCell cell = world.get(x, y, z);
        if (cell.climbable()) return true;
        if (cell.empty() || cell.deadly()) return false;
        ParkourCell above = world.get(x, y + 1, z);
        return above.empty() || above.top() < .9 || cell.top() < .6;
    }
}
