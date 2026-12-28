package dev.vibe.movement.parkour;

import java.util.Arrays;

/**
 * Remaining time to the goal for a simplified player, from every place around the course. It knows walls, ceilings
 * and the height of a jump, but not momentum, so it leads the exact search without deciding any movement.
 */
final class ParkourMap {
    static final int UNREACHABLE = Integer.MAX_VALUE;
    /** Three ticks each: the rise and fall of a jump in quarter blocks. */
    private static final int[] FALL = {4, 1, -1, -4, -6, -9, -11, -13, -15, -17};
    private static final int GROUND = FALL.length, LAYERS = GROUND + 1, BUNDLE = 3;
    private static final int[][] MOVES = moves(5), NEAR = moves(2);
    private static final double[] SPEEDS = speeds();
    private static final double[] RISE = rise();

    private final ParkourWorld world;
    private final int x0, y0, z0, nx, ny, nz, layer;
    private final char[] cost;
    private final boolean[] free, stand, climb, bounce;
    private int[][] buckets = new int[128][];
    private final int[] sizes = new int[128];

    /** The bounds are whole blocks. */
    ParkourMap(ParkourWorld world, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        this.world = world;
        x0 = minX; y0 = minY; z0 = minZ;
        nx = (maxX - minX + 1) * 2; ny = (maxY - minY + 1) * 4; nz = (maxZ - minZ + 1) * 2;
        layer = Math.multiplyExact(Math.multiplyExact(nx, ny), nz);
        cost = new char[Math.multiplyExact(layer, LAYERS)];
        Arrays.fill(cost, Character.MAX_VALUE);
        free = new boolean[layer]; stand = new boolean[layer]; climb = new boolean[layer]; bounce = new boolean[layer];
        classify();
    }

    static long states(int sizeX, int sizeY, int sizeZ) { return 16L * sizeX * sizeY * sizeZ * LAYERS; }

    private static int[][] moves(int limit) {
        var list = new java.util.ArrayList<int[]>();
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) if (x * x + z * z <= limit) list.add(new int[]{x, z});
        return list.toArray(int[][]::new);
    }

    private static double[] speeds() {
        double[] v = new double[FALL.length * BUNDLE];
        double speed = .42;
        for (int i = 0; i < v.length; i++) { v[i] = speed; speed = (speed - .08) * .98; }
        return v;
    }

    private static double[] rise() {
        double[] r = new double[SPEEDS.length + 1];
        for (int i = 0; i < SPEEDS.length; i++) r[i + 1] = r[i] + SPEEDS[i];
        return r;
    }

    private int at(int x, int y, int z) { return (y * nz + z) * nx + x; }
    private boolean within(int x, int y, int z) { return x >= 0 && y >= 0 && z >= 0 && x < nx && y < ny && z < nz; }

    private void classify() {
        Arrays.fill(free, true);
        for (int by = y0 - 1; by < y0 + ny / 4 + 2; by++) for (int bz = z0 - 1; bz <= z0 + nz / 2; bz++) for (int bx = x0 - 1; bx <= x0 + nx / 2; bx++) {
            ParkourCell cell = world.get(bx, by, bz);
            if (cell == ParkourCell.AIR) continue;
            if (cell.climbable()) fill(climb, (bx - x0) * 2, (bx - x0) * 2 + 1, (by - y0) * 4, (by - y0) * 4 + 3, (bz - z0) * 2, (bz - z0) * 2 + 1, true);
            if (cell.deadly()) block(bx, by, bz, bx + 1, by + 1, bz + 1);
            for (int i = 0; i < cell.boxes().length; i += 6) {
                double[] b = cell.boxes();
                block(bx + b[i], by + b[i + 1], bz + b[i + 2], bx + b[i + 3], by + b[i + 4], bz + b[i + 5]);
                int top = (int)Math.round((by + b[i + 4] - y0) * 4);
                int fx = (int)Math.floor((bx + b[i] - .29 - x0) * 2), tx = (int)Math.floor((bx + b[i + 3] + .29 - x0) * 2);
                int fz = (int)Math.floor((bz + b[i + 2] - .29 - z0) * 2), tz = (int)Math.floor((bz + b[i + 5] + .29 - z0) * 2);
                fill(stand, fx, tx, top, top, fz, tz, true);
                if (cell.bounce() > 0) fill(bounce, fx, tx, top, top, fz, tz, true);
            }
        }
        for (int i = 0; i < layer; i++) stand[i] = (stand[i] || climb[i]) && free[i];
    }

    /** Marks where the middle of the body cannot be: 1.8 blocks tall, a finger wide. */
    private void block(double ax, double ay, double az, double bx, double by, double bz) {
        int fx = (int)Math.ceil((ax - .05 - x0) * 2 - .5), tx = (int)Math.floor((bx + .05 - x0) * 2 - .5);
        int fz = (int)Math.ceil((az - .05 - z0) * 2 - .5), tz = (int)Math.floor((bz + .05 - z0) * 2 - .5);
        int fy = (int)Math.floor((ay - 1.8 - y0) * 4 + 1e-6) + 1, ty = (int)Math.round((by - y0) * 4) - 1;
        fill(free, fx, tx, fy, ty, fz, tz, false);
    }

    private void fill(boolean[] grid, int fx, int tx, int fy, int ty, int fz, int tz, boolean value) {
        for (int y = Math.max(0, fy); y <= Math.min(ny - 1, ty); y++) for (int z = Math.max(0, fz); z <= Math.min(nz - 1, tz); z++)
            for (int x = Math.max(0, fx); x <= Math.min(nx - 1, tx); x++) grid[at(x, y, z)] = value;
    }

    /** Walks the time back from the goal block. False when nothing leads there. */
    void solve(int goalX, int goalY, int goalZ, java.util.function.BooleanSupplier cancelled) {
        ParkourCell goal = world.get(goalX, goalY, goalZ);
        int gy = (int)Math.round((goalY + goal.top() - y0) * 4);
        for (int x = (goalX - x0) * 2 - 1; x <= (goalX - x0) * 2 + 2; x++) for (int z = (goalZ - z0) * 2 - 1; z <= (goalZ - z0) * 2 + 2; z++) {
            boolean corner = (x < (goalX - x0) * 2 || x > (goalX - x0) * 2 + 1) || (z < (goalZ - z0) * 2 || z > (goalZ - z0) * 2 + 1);
            if (within(x, gy, z) && free[at(x, gy, z)]) offer(GROUND, x, gy, z, corner ? 2 : 0);
        }
        int empty = 0;
        for (int time = 0; empty < buckets.length; time++) {
            int slot = time & buckets.length - 1;
            if (sizes[slot] == 0) { empty++; continue; }
            empty = 0;
            if (cancelled.getAsBoolean()) return;
            for (int i = 0; i < sizes[slot]; i++) {
                int state = buckets[slot][i];
                if (cost[state] == time) back(state / layer, state % layer, time);
            }
            sizes[slot] = 0;
        }
        buckets = null;
    }

    private void offer(int kind, int x, int y, int z, int time) {
        int state = kind * layer + at(x, y, z);
        if (time >= cost[state] || time >= Character.MAX_VALUE) return;
        cost[state] = (char)time;
        int slot = time & buckets.length - 1;
        if (buckets[slot] == null) buckets[slot] = new int[256];
        if (sizes[slot] == buckets[slot].length) buckets[slot] = Arrays.copyOf(buckets[slot], sizes[slot] * 2);
        buckets[slot][sizes[slot]++] = state;
    }

    /** Offers every state that can turn into this one. */
    private void back(int kind, int cell, int time) {
        int x = cell % nx, z = cell / nx % nz, y = cell / nx / nz;
        if (kind == GROUND) {
            for (int[] m : MOVES) for (int dy = -2; dy <= 2; dy++) from(GROUND, x, y, z, m, dy, time + BUNDLE, true);
            if (climb[cell]) for (int dy = -1; dy <= 1; dy += 2) if (within(x, y + dy, z) && stand[at(x, y + dy, z)] )
                offer(GROUND, x, y + dy, z, time + 2);
            for (int phase = 1; phase < FALL.length; phase++) {
                int highest = climb[cell] ? 0 : -FALL[phase];
                for (int up = climb[cell] ? 0 : phase == 2 ? 0 : 1; up <= Math.max(highest, 0); up++)
                    for (int[] m : NEAR) from(phase, x, y, z, m, up, time + BUNDLE, false);
            }
            return;
        }
        if (kind == 0 && stand[cell]) offer(GROUND, x, y, z, time + 1);
        if (kind == 2) {
            for (int[] m : NEAR) from(GROUND, x, y, z, m, 0, time + 1, false);
            for (int cut = 0; cut < 4; cut++) for (int[] m : MOVES) from(0, x, y, z, m, -cut, time + BUNDLE, false);
            for (int up = 1; up <= 32 && y - up >= 0; up++) if (bounce[at(x, y - up, z)] && stand[at(x, y - up, z)]) offer(GROUND, x, y - up, z, time + up * 2);
        }
        for (int[] m : MOVES) {
            if (kind > 0) from(kind - 1, x, y, z, m, -FALL[kind - 1], time + BUNDLE, false);
            if (kind == FALL.length - 1) from(kind, x, y, z, m, -FALL[kind], time + BUNDLE, false);
        }
    }

    private void from(int kind, int x, int y, int z, int[] move, int dy, int time, boolean grounded) {
        int px = x - move[0], py = y + dy, pz = z - move[1];
        if (!within(px, py, pz)) return;
        int cell = at(px, py, pz);
        if (!free[cell] || kind == GROUND && !stand[cell]) return;
        if (Math.abs(move[0]) > 1 || Math.abs(move[1]) > 1) {
            int cx = x - move[0] / 2, cz = z - move[1] / 2;
            if (!free[at(cx, Math.max(y, py), cz)]) return;
        }
        // A fall may not pass through a floor.
        for (int h = y + 1; h < py; h++) if (!free[at(x, h, z)]) return;
        offer(kind, px, py, pz, time);
    }

    /** Ticks to the goal from an exact state, or infinity when it can no longer get there. */
    double remaining(ParkourState s) {
        if (s.ground) return look(GROUND, s.x, s.y, s.z);
        double best = Double.POSITIVE_INFINITY;
        if (climb(s)) best = look(GROUND, s.x, s.y, s.z);
        int tick = 0;
        while (tick < SPEEDS.length - 1 && SPEEDS[tick] > s.vy + .04) tick++;
        if (s.vy > .46) {
            // Thrown up by slime: judged from the top of the flight.
            double v = s.vy, y = s.y; int up = 0;
            while (v > 0) { y += v; v = (v - .08) * .98; up++; }
            return Math.min(best, up + look(2, s.x + s.vx * up * .8, y, s.z + s.vz * up * .8));
        }
        int phase = tick / BUNDLE, rest = (BUNDLE - tick % BUNDLE) % BUNDLE;
        if (rest > 0) phase = Math.min(FALL.length - 1, phase + 1);
        double y = s.y + RISE[tick + rest] - RISE[tick];
        double ahead = look(phase, s.x + s.vx * rest, y, s.z + s.vz * rest) + rest;
        // It can land before the next step of the map.
        if (rest > 0 && s.vy < 0) ahead = Math.min(ahead, Math.min(look(GROUND, s.x + s.vx, s.y + s.vy, s.z + s.vz) + 1, look(phase - 1, s.x, s.y, s.z)));
        return Math.min(best, ahead);
    }

    private boolean climb(ParkourState s) {
        int x = (int)Math.floor((s.x - x0) * 2), y = (int)Math.floor((s.y - y0) * 4), z = (int)Math.floor((s.z - z0) * 2);
        return within(x, y, z) && climb[at(x, y, z)];
    }

    private double look(int kind, double px, double py, double pz) {
        double gx = (px - x0) * 2 - .5, gy = (py - y0) * 4, gz = (pz - z0) * 2 - .5;
        int cx = (int)Math.round(gx), cz = (int)Math.round(gz), low = (int)Math.floor(gy + .01), high = (int)Math.ceil(gy - .01);
        double best = Double.POSITIVE_INFINITY;
        for (int y = low; y <= high; y++) for (int z = cz - 1; z <= cz + 1; z++) for (int x = cx - 1; x <= cx + 1; x++) {
            if (!within(x, y, z)) continue;
            char time = cost[kind * layer + at(x, y, z)];
            if (time == Character.MAX_VALUE) continue;
            best = Math.min(best, time + Math.sqrt((gx - x) * (gx - x) + (gz - z) * (gz - z)) * 1.5);
        }
        return best;
    }
}
