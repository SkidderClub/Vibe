package dev.vibe.movement.parkour;

import java.util.Arrays;
import java.util.function.BooleanSupplier;

/**
 * Remaining time to the goal for a simplified player, from every place around the course. It knows walls, ceilings
 * and the height of a jump, but not momentum, so it leads the exact search without deciding any movement.
 */
final class ParkourMap {
    static final int UNREACHABLE = Integer.MAX_VALUE;
    /** Three ticks each: the rise and fall of a jump in quarter blocks. */
    private static final int BUNDLE = 3, SHORT = 10, LONG = 17;
    private static final double[] SPEEDS = speeds();
    private static final double[] RISE = rise();
    private static final int[] FALL = falls();
    /** How many quarter blocks slime throws a player up again after a fall of this many phases. */
    private static final int[] BACK = backs();
    /** Quarter blocks below the top of a slime throw, three ticks apart. */
    private static final int[] THROWS = {0, 1, 5, 12, 21, 33, 47, 64, 84};
    private static final int[][] MOVES = moves(5), SLOW = moves(4), NEAR = moves(2);
    private static final double[] SPOTS = {.02, .2, .25, .3, .48};

    private final ParkourWorld world;
    private final int x0, y0, z0, nx, ny, nz, layer, phases, ground, thrown;
    private final char[] cost;
    private final boolean[] free, stand, climb, bounce, above, slide;
    /** Where a player who jumped or stepped off somewhere can be in each phase; saves looking at the empty sky. */
    private final boolean[][] reachable;
    /** Something too thin to fill a place, like a glass pane, that closes the way to the next place in x (1) or z (2). */
    private final byte[] pane;
    private final boolean[] thin;
    private boolean springs, sticky;
    private int horizon;
    private int[][] buckets = new int[128][];
    private final int[] sizes = new int[128];

    /** The bounds are whole blocks. */
    ParkourMap(ParkourWorld world, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        this.world = world;
        x0 = minX; y0 = minY; z0 = minZ;
        nx = (maxX - minX + 1) * 2; ny = (maxY - minY + 1) * 4; nz = (maxZ - minZ + 1) * 2;
        for (int y = minY; y <= maxY && !springs; y++) for (int z = minZ; z <= maxZ && !springs; z++) for (int x = minX; x <= maxX && !springs; x++)
            springs = world.get(x, y, z).bounce() > 0;
        phases = springs ? LONG : SHORT; ground = phases; thrown = phases + 1;
        layer = Math.multiplyExact(Math.multiplyExact(nx, ny), nz);
        cost = new char[Math.multiplyExact(layer, springs ? thrown + THROWS.length : phases + 1)];
        Arrays.fill(cost, Character.MAX_VALUE);
        free = new boolean[layer]; stand = new boolean[layer]; climb = new boolean[layer]; bounce = new boolean[layer]; above = new boolean[springs ? layer : 0]; slide = new boolean[layer];
        pane = new byte[layer]; thin = new boolean[layer];
        classify();
        reachable = new boolean[phases][];
        reach();
    }

    static long states(int sizeX, int sizeY, int sizeZ) { return 16L * sizeX * sizeY * sizeZ * (SHORT + 1); }

    private static int[][] moves(int limit) {
        var list = new java.util.ArrayList<int[]>();
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) if (x * x + z * z <= limit) list.add(new int[]{x, z});
        return list.toArray(int[][]::new);
    }

    private static double[] speeds() {
        double[] v = new double[LONG * BUNDLE];
        double speed = .42;
        for (int i = 0; i < v.length; i++) { v[i] = speed; speed = (speed - .08) * .98; }
        return v;
    }

    private static double[] rise() {
        double[] r = new double[SPEEDS.length + 1];
        for (int i = 0; i < SPEEDS.length; i++) r[i + 1] = r[i] + SPEEDS[i];
        return r;
    }

    private static int[] falls() {
        int[] falls = new int[LONG];
        for (int i = 0; i < LONG; i++) falls[i] = (int)Math.round((RISE[(i + 1) * BUNDLE] - RISE[i * BUNDLE]) * 4);
        return falls;
    }

    private static int[] backs() {
        int[] backs = new int[LONG];
        for (int i = 0; i < LONG; i++) {
            double up = 0;
            for (double v = (-SPEEDS[i * BUNDLE + BUNDLE - 1] - .08) * .98; v > 0; v = (v - .08) * .98) up += v;
            backs[i] = (int)Math.ceil(up * 4) + 1;
        }
        return backs;
    }

    private int at(int x, int y, int z) { return (y * nz + z) * nx + x; }
    private boolean within(int x, int y, int z) { return x >= 0 && y >= 0 && z >= 0 && x < nx && y < ny && z < nz; }

    /** Tries a grid of spots in every half block: free when a whole body fits on one, a stand when it also has footing there. */
    private void classify() {
        int[] taken = new int[layer], footing = new int[layer], sides = new int[layer];
        for (int by = y0 - 1; by < y0 + ny / 4 + 2; by++) for (int bz = z0 - 1; bz <= z0 + nz / 2; bz++) for (int bx = x0 - 1; bx <= x0 + nx / 2; bx++) {
            ParkourCell cell = world.get(bx, by, bz);
            if (cell == ParkourCell.AIR) continue;
            sticky |= cell.jump() < 1;
            // Beside honey a falling player slides down slowly.
            if (cell.honey()) for (int y = (by - y0) * 4 - 7; y <= (by - y0) * 4 + 3; y++) for (int i = 0; i < 2; i++) for (int side = -1; side <= 2; side += 3) {
                int x = (bx - x0) * 2, z = (bz - z0) * 2;
                if (within(x + side, y, z + i)) slide[at(x + side, y, z + i)] = true;
                if (within(x + i, y, z + side)) slide[at(x + i, y, z + side)] = true;
            }
            if (cell.holds()) for (int i = 0; i < 16; i++) {
                if (!cell.climbable() && (i >> 2) / 4. >= cell.water().height()) break;
                int x = (bx - x0) * 2 + (i & 1), y = (by - y0) * 4 + (i >> 2), z = (bz - z0) * 2 + (i >> 1 & 1);
                if (within(x, y, z)) climb[at(x, y, z)] = true;
            }
            if (cell.deadly()) box(bx, by, bz, bx + 1, by + 1, bz + 1, taken, null, sides, false);
            double[] b = cell.boxes();
            for (int i = 0; i < b.length; i += 6)
                box(bx + b[i], by + b[i + 1], bz + b[i + 2], bx + b[i + 3], by + b[i + 4], bz + b[i + 5], taken, footing, sides, world.bounce(bx, by, bz) > 0);
        }
        int all = (1 << SPOTS.length * SPOTS.length) - 1;
        for (int i = 0; i < layer; i++) {
            free[i] = taken[i] != all;
            slide[i] &= free[i];
            stand[i] = free[i] && (climb[i] || slide[i] || (footing[i] & ~taken[i]) != 0);
            slide[i] &= !climb[i] && (footing[i] & ~taken[i]) == 0;
        }
        int side = (1 << SPOTS.length) - 1;
        for (int y = 0; y < ny; y++) for (int z = 0; z < nz; z++) for (int x = 0; x < nx; x++) {
            int i = at(x, y, z);
            if (sides[i] == 0 || !free[i]) continue;
            if (x + 1 < nx && (sides[i] & side) == side && free[i + 1]) pane[i] |= 1;
            if (z + 1 < nz && sides[i] >> SPOTS.length == side && free[i + nx]) pane[i] |= 2;
            if (pane[i] == 0) continue;
            for (int tz = Math.max(0, z - 2); tz <= Math.min(nz - 1, z + 2); tz++) for (int tx = Math.max(0, x - 2); tx <= Math.min(nx - 1, x + 2); tx++) thin[at(tx, y, tz)] = true;
        }
    }

    private void box(double ax, double ay, double az, double bx, double by, double bz, int[] taken, int[] footing, int[] sides, boolean spring) {
        int low = (int)Math.floor((ay - 1.8 - y0) * 4 + 1e-6) + 1, top = (int)Math.round((by - y0) * 4);
        int fz = Math.max(0, (int)Math.floor((az - .3 - z0) * 2)), tz = Math.min(nz - 1, (int)Math.floor((bz + .3 - z0) * 2));
        int fx = Math.max(0, (int)Math.floor((ax - .3 - x0) * 2)), tx = Math.min(nx - 1, (int)Math.floor((bx + .3 - x0) * 2));
        for (int z = fz; z <= tz; z++) for (int x = fx; x <= tx; x++) {
            int spots = 0;
            for (int i = 0; i < SPOTS.length; i++) {
                double cz = z0 + z / 2.0 + SPOTS[i];
                if (az >= cz + .299 || bz <= cz - .299) continue;
                for (int j = 0; j < SPOTS.length; j++) {
                    double cx = x0 + x / 2.0 + SPOTS[j];
                    if (ax < cx + .299 && bx > cx - .299) spots |= 1 << i * SPOTS.length + j;
                }
            }
            // The same for the borders to the next places.
            int edges = 0;
            double ex = x0 + (x + 1) / 2.0, ez = z0 + (z + 1) / 2.0;
            for (int i = 0; i < SPOTS.length; i++) {
                double cz = z0 + z / 2.0 + SPOTS[i], cx = x0 + x / 2.0 + SPOTS[i];
                if (ax < ex + .299 && bx > ex - .299 && az < cz + .299 && bz > cz - .299) edges |= 1 << i;
                if (az < ez + .299 && bz > ez - .299 && ax < cx + .299 && bx > cx - .299) edges |= 1 << SPOTS.length + i;
            }
            if (edges != 0) for (int y = Math.max(0, low); y < Math.min(ny, top); y++) sides[at(x, y, z)] |= edges;
            if (spots == 0) continue;
            for (int y = Math.max(0, low); y < Math.min(ny, top); y++) taken[at(x, y, z)] |= spots;
            if (footing == null || top < 0 || top >= ny) continue;
            footing[at(x, top, z)] |= spots;
            if (spring) bounce[at(x, top, z)] = true;
        }
    }

    private void reach() {
        int far = THROWS.length * 2;
        if (springs) for (int bz = 0; bz < nz; bz += 2) for (int bx = 0; bx < nx; bx += 2) for (int y = 0; y < ny; y++)
            if (bounce[at(bx, y, bz)] && stand[at(bx, y, bz)])
                fill(above, bx - far, bx + far, y, y + THROWS[THROWS.length - 1], bz - far, bz + far, true);
        boolean[] from = stand;
        for (int kind = 0; kind < phases; kind++) {
            boolean[] now = new boolean[layer];
            if (kind == 0) System.arraycopy(stand, 0, now, 0, layer);
            else {
                shift(from, now, FALL[kind - 1]);
                // Honey only lets a player jump half as fast.
                if (kind == 1 && sticky) for (int up = 0; up < 3; up++) shift(stand, now, up);
                if (kind == 2) {
                    shift(stand, now, 0);
                    for (int cut = 0; cut < 4; cut++) shift(stand, now, cut);
                    shift(reachable[1], now, 0);
                    // The top of a throw can be anywhere above slime.
                    if (springs) for (int i = 0; i < layer; i++) now[i] |= above[i] && free[i];
                }
                if (kind == phases - 1) for (int y = ny - 1 + FALL[kind]; y >= 0; y--) shift(now, now, FALL[kind], y);
            }
            reachable[kind] = from = now;
        }
    }

    private void shift(boolean[] from, boolean[] to, int dy) {
        for (int y = 0; y < ny; y++) shift(from, to, dy, y);
    }

    /** Spreads one height by two half blocks to every side, and up or down. */
    private void shift(boolean[] from, boolean[] to, int dy, int y) {
        int source = y - dy;
        if (source < 0 || source >= ny) return;
        int base = y * nz * nx, other = source * nz * nx;
        for (int z = 0; z < nz; z++) for (int x = 0; x < nx; x++) {
            if (!from[other + z * nx + x]) continue;
            for (int tz = Math.max(0, z - 2); tz <= Math.min(nz - 1, z + 2); tz++)
                for (int tx = Math.max(0, x - 2); tx <= Math.min(nx - 1, x + 2); tx++) {
                    int i = base + tz * nx + tx;
                    if (free[i]) to[i] = true;
                }
        }
    }

    private void fill(boolean[] grid, int fx, int tx, int fy, int ty, int fz, int tz, boolean value) {
        for (int y = Math.max(0, fy); y <= Math.min(ny - 1, ty); y++) for (int z = Math.max(0, fz); z <= Math.min(nz - 1, tz); z++)
            for (int x = Math.max(0, fx); x <= Math.min(nx - 1, tx); x++) grid[at(x, y, z)] = value;
    }

    /** Walks the time back from the goal blocks. */
    void solve(ParkourState start, Iterable<ParkourCourse.Block> goals, BooleanSupplier cancelled) {
        for (ParkourCourse.Block goal : goals) {
            int gx = (goal.x() - x0) * 2, gz = (goal.z() - z0) * 2;
            int gy = (int)Math.round((goal.y() + world.get(goal.x(), goal.y(), goal.z()).top() - y0) * 4);
            for (int x = gx - 1; x <= gx + 2; x++) for (int z = gz - 1; z <= gz + 2; z++) {
                boolean edge = x < gx || x > gx + 1 || z < gz || z > gz + 1;
                if (within(x, gy, z) && free[at(x, gy, z)]) offer(ground, x, gy, z, edge ? 2 : 0);
            }
        }
        int empty = 0;
        horizon = Character.MAX_VALUE - 1;
        for (int time = 0; empty < buckets.length && time <= horizon; time++) {
            int slot = time & buckets.length - 1;
            if (sizes[slot] == 0) { empty++; continue; }
            empty = 0;
            if (cancelled.getAsBoolean()) return;
            for (int i = 0; i < sizes[slot]; i++) {
                int state = buckets[slot][i];
                if (cost[state] == time) back(state / layer, state % layer, time);
            }
            sizes[slot] = 0;
            // Places much farther away than the start are never worth a visit.
            if ((time & 15) == 0 && horizon == Character.MAX_VALUE - 1 && remaining(start) != Double.POSITIVE_INFINITY) horizon = time + time / 2 + 80;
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
        if (kind == ground) {
            for (int[] m : MOVES) for (int dy = -2; dy <= 2; dy++) from(ground, x, y, z, m, dy, time + BUNDLE, true);
            if (climb[cell]) for (int dy = -1; dy <= 1; dy += 2) if (within(x, y + dy, z) && stand[at(x, y + dy, z)] )
                offer(ground, x, y + dy, z, time + 2);
            if (within(x, y + 1, z) && slide[at(x, y + 1, z)]) offer(ground, x, y + 1, z, time + 2);
            for (int phase = 1; phase < phases; phase++) land(phase, x, y, z, time + BUNDLE);
            return;
        }
        if (kind >= thrown) {
            int step = kind - thrown + 1, top = y + THROWS[step - 1];
            if (step == THROWS.length) return;
            int next = top - THROWS[step];
            // Slime gives back most of the height a player fell from, and no more.
            for (int at = y; at > next && at >= 0; at--) {
                int spring = at(x, at, z);
                if (!free[spring]) break;
                if (stand[spring] && bounce[spring]) for (int phase = 3; phase < phases; phase++)
                    if (phase == phases - 1 || BACK[phase] + 4 >= top - at) land(phase, x, at, z, time + 1);
            }
            for (int[] m : MOVES) {
                int px = x - m[0], pz = z - m[1];
                if (within(px, next, pz) && above[at(px, next, pz)] && free[at(px, next, pz)] && free[at(px, y, pz)]) offer(kind + 1, px, next, pz, time + BUNDLE);
            }
            return;
        }
        if (kind == 0 && stand[cell] && !slide[cell]) offer(ground, x, y, z, time + 1);
        if (kind == 2) {
            for (int[] m : NEAR) from(ground, x, y, z, m, 0, time + 1, false);
            for (int cut = 0; cut < 4; cut++) for (int[] m : MOVES) from(0, x, y, z, m, -cut, time + BUNDLE, false);
            for (int[] m : MOVES) from(1, x, y, z, m, 0, time + BUNDLE, false);
            if (springs && above[cell]) offer(thrown, x, y, z, time + 1);
        }
        for (int[] m : kind > 4 && (kind & 1) == 1 ? SLOW : MOVES) {
            if (kind > 0) from(kind - 1, x, y, z, m, -FALL[kind - 1], time + BUNDLE, false);
            if (kind == phases - 1) from(kind, x, y, z, m, -FALL[kind], time + BUNDLE, false);
        }
    }

    private void land(int phase, int x, int y, int z, int time) {
        boolean climbs = climb[at(x, y, z)] || slide[at(x, y, z)];
        int highest = climbs ? 0 : -FALL[phase];
        for (int up = climbs || phase == 2 ? 0 : 1; up <= Math.max(highest, 0); up++)
            for (int[] m : NEAR) from(phase, x, y, z, m, up, time, false);
    }

    private void from(int kind, int x, int y, int z, int[] move, int dy, int time, boolean grounded) {
        int px = x - move[0], py = y + dy, pz = z - move[1];
        if (!within(px, py, pz)) return;
        int cell = at(px, py, pz);
        if (kind == ground ? !stand[cell] : !reachable[kind][cell]) return;
        if (Math.abs(move[0]) > 1 || Math.abs(move[1]) > 1) {
            int cx = x - move[0] / 2, cz = z - move[1] / 2;
            if (!free[at(cx, Math.max(y, py), cz)]) return;
        }
        else if (move[0] != 0 && move[1] != 0) {
            // No slipping between two blocks that touch at a corner.
            int high = Math.max(y, py);
            if (!free[at(px, high, z)] && !free[at(x, high, pz)]) return;
        }
        if ((thin[at(x, y, z)] || thin[at(x, py, z)]) && !(free[at(x, py, z)] && passes(x, z, px, pz, py)) && !(free[at(px, y, pz)] && passes(x, z, px, pz, y))) return;
        // A fall may not pass through a floor.
        for (int h = y + 1; h < py; h++) if (!free[at(x, h, z)]) return;
        offer(kind, px, py, pz, time);
    }

    /** Whether no thin wall lies between two places that are at most two apart. */
    private boolean passes(int x, int z, int px, int pz, int y) {
        if (x == px && z == pz) return true;
        if (x != px) {
            int step = Integer.signum(px - x);
            if ((pane[at(Math.min(x, x + step), y, z)] & 1) == 0 && free[at(x + step, y, z)] && passes(x + step, z, px, pz, y)) return true;
        }
        if (z == pz) return false;
        int step = Integer.signum(pz - z);
        return (pane[at(x, y, Math.min(z, z + step))] & 2) == 0 && free[at(x, y, z + step)] && passes(x, z + step, px, pz, y);
    }

    /** Ticks to the goal from an exact state, or infinity when it can no longer get there. */
    double remaining(ParkourState s) {
        double best = Double.POSITIVE_INFINITY;
        // Slime throws the player up in the same tick in which they land.
        if (s.ground) {
            best = look(ground, s.x, s.y, s.z);
            if (s.vy <= .2) return best;
        } else if (climb(s)) best = look(ground, s.x, s.y, s.z);
        int tick = 0;
        while (tick < SPEEDS.length - 1 && SPEEDS[tick] > s.vy + .04) tick++;
        if (s.vy > .46) {
            // Thrown up by slime: judged from the top of the flight.
            double v = s.vy, y = s.y; int up = 0;
            while (v > 0) { y += v; v = (v - .08) * .98; up++; }
            return Math.min(best, up + look(2, s.x + s.vx * up * .8, y, s.z + s.vz * up * .8));
        }
        // A long fall goes on in the last phase.
        int rest = (BUNDLE - tick % BUNDLE) % BUNDLE, phase = Math.min(phases - 1, (tick + rest) / BUNDLE);
        double y = s.y + RISE[tick + rest] - RISE[tick];
        double ahead = look(phase, s.x + s.vx * rest, y, s.z + s.vz * rest) + rest;
        // It can land before the next step of the map.
        if (rest > 0 && s.vy < 0) ahead = Math.min(ahead, Math.min(look(ground, s.x + s.vx, s.y + s.vy, s.z + s.vz) + 1, look(phase - 1, s.x, s.y, s.z)));
        return Math.min(best, ahead);
    }

    /** Ticks to the goal from the top of a block. */
    double from(int x, int y, int z) {
        ParkourCell cell = world.get(x, y, z);
        double top = y + (cell.climbable() ? .5 : cell.top()), rest = look(ground, x + .5, top, z + .5);
        if (world.bounce(x, y, z) > 0) for (int phase = 3; phase < phases; phase++) rest = Math.min(rest, look(phase, x + .5, top + .25, z + .5));
        return rest;
    }

    boolean climb(ParkourState s) {
        int x = (int)Math.floor((s.x - x0) * 2), y = (int)Math.floor((s.y - y0) * 4), z = (int)Math.floor((s.z - z0) * 2);
        return within(x, y, z) && (climb[at(x, y, z)] || slide[at(x, y, z)] && s.vy < 0);
    }

    private double look(int kind, double px, double py, double pz) {
        double gx = (px - x0) * 2 - .5, gy = (py - y0) * 4, gz = (pz - z0) * 2 - .5;
        int cx = (int)Math.round(gx), cz = (int)Math.round(gz), low = (int)Math.floor(gy + .01), high = (int)Math.ceil(gy - .01);
        double best = Double.POSITIVE_INFINITY;
        for (int y = low; y <= high; y++) for (int z = cz - 1; z <= cz + 1; z++) for (int x = cx - 1; x <= cx + 1; x++) {
            if (!within(x, y, z) || x != cx && z != cz && within(cx, y, cz) && !free[at(cx, y, z)] && !free[at(x, y, cz)]) continue;
            if (within(cx, y, cz) && thin[at(cx, y, cz)] && free[at(cx, y, cz)] && !passes(cx, cz, x, z, y)) continue;
            char time = cost[kind * layer + at(x, y, z)];
            if (time == Character.MAX_VALUE) continue;
            best = Math.min(best, time + Math.sqrt((gx - x) * (gx - x) + (gz - z) * (gz - z)) * 1.5);
        }
        return best;
    }
}
