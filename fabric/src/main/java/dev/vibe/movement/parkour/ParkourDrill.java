package dev.vibe.movement.parkour;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;

/**
 * Practises one hard jump: keeps a few keys and headings, changes them a little again and again and keeps what comes
 * closer to the next block. Finds the longest jumps and slime throws, which a grid of states passes over.
 */
final class ParkourDrill {
    private static final int SEGMENTS = 14, TICKS = 160, TIRED = 5000, AIMS = 14, FALL = 30, ENOUGH = 3;
    private static final byte RUN = 0, JUMP = 1, STAND = 2;

    /** Keys to hold one after another. The last ones stay down until the player lands. */
    private static final class Keys {
        final float[] yaw = new float[SEGMENTS];
        final int[] length = new int[SEGMENTS];
        final byte[] kind = new byte[SEGMENTS];
        int count;

        void set(Keys other) {
            count = other.count;
            System.arraycopy(other.yaw, 0, yaw, 0, count);
            System.arraycopy(other.length, 0, length, 0, count);
            System.arraycopy(other.kind, 0, kind, 0, count);
        }

        void insert(int at, float heading, int ticks, byte what) {
            for (int i = count++; i > at; i--) { yaw[i] = yaw[i - 1]; length[i] = length[i - 1]; kind[i] = kind[i - 1]; }
            yaw[at] = heading; length[at] = ticks; kind[at] = what;
        }

        void remove(int at) {
            count--;
            for (int i = at; i < count; i++) { yaw[i] = yaw[i + 1]; length[i] = length[i + 1]; kind[i] = kind[i + 1]; }
        }
    }

    private final ParkourPhysics physics;
    private final ParkourMap map;
    private final ParkourSolver.Search search;
    private final ParkourSolver.Race race;
    private final SplittableRandom random;
    private final Map<ParkourCourse.Block, Double> known = new HashMap<>();
    /** How often each block was landed on. After a few times it teaches nothing new. */
    private final Map<ParkourCourse.Block, Integer> landings = new HashMap<>();
    private final Keys current = new Keys(), trial = new Keys();
    /** After how many ticks the last try landed, or 0, and whether that was the goal. */
    private int landed;
    private boolean finished;
    private ParkourCourse.Block target;

    ParkourDrill(ParkourPhysics physics, ParkourMap map, ParkourSolver.Search search, ParkourSolver.Race race, long seed) {
        this.physics = physics; this.map = map; this.search = search; this.race = race;
        random = new SplittableRandom(seed);
    }

    /** Works on one jump for a moment. False when nobody is stuck. */
    boolean practise() {
        List<ParkourSolver.Node> places = race.stuck();
        if (places.isEmpty() || race.best() != null) return false;
        practise(places.get(places.size() == 1 || random.nextInt(3) > 0 ? 0 : random.nextInt(places.size())));
        return true;
    }

    private double from(ParkourCourse.Block block) { return known.computeIfAbsent(block, b -> map.from(b.x(), b.y(), b.z())); }

    private void practise(ParkourSolver.Node node) {
        ParkourSolver.Node place = ParkourSolver.stop(physics, node);
        if (place == null || !place.state().supported) return;
        ParkourState start = place.state();
        List<ParkourSolver.Aim> aims = search.next(new ParkourCourse.Block(start.supportX, start.supportY, start.supportZ));
        random(start, aims);
        trial.set(current);
        double now = play(start, trial, null);
        for (int tries = 0, tired = 0; landed == 0; tries++) {
            if ((tries & 63) == 0 && race.over() || tired++ > TIRED) return;
            trial.set(current);
            change(trial);
            double score = play(start, trial, null);
            if (landed > 0) break;
            if (score < now - 1e-9) tired = 0;
            if (score <= now || random.nextDouble() < Math.exp((now - score) * 4) * .1) { now = score; current.set(trial); }
        }
        ParkourSolver.Node[] end = {place};
        int ticks = landed;
        play(start, trial, end);
        if (landed != ticks) return;
        landings.merge(target, 1, Integer::sum);
        race.found(end[0], finished, ParkourSolver.stop(physics, end[0]) != null, map.remaining(end[0].state()));
    }

    private void random(ParkourState start, List<ParkourSolver.Aim> aims) {
        float ahead = random.nextFloat() * 360 - 180;
        if (!aims.isEmpty()) {
            ParkourSolver.Aim aim = aims.get(random.nextInt(Math.min(aims.size(), 6)));
            ahead = (float)Math.toDegrees(Math.atan2(start.x - aim.x(), aim.z() - start.z));
        }
        current.count = 0;
        if (random.nextInt(4) > 0) current.insert(current.count, ahead + 180 + noise(40), 1 + random.nextInt(12), random.nextInt(4) == 0 ? JUMP : RUN);
        if (random.nextBoolean()) current.insert(current.count, 0, 1 + random.nextInt(6), STAND);
        if (random.nextBoolean()) current.insert(current.count, ahead + noise(40), 1 + random.nextInt(12), random.nextBoolean() ? JUMP : RUN);
        current.insert(current.count, ahead + noise(20), 1 + random.nextInt(10), RUN);
        current.insert(current.count, ahead + noise(20), 2 + random.nextInt(8), JUMP);
        current.insert(current.count, ahead + noise(20), 4 + random.nextInt(8), RUN);
    }

    /** Mostly small, sometimes large. */
    private float noise(double size) { return (float)(random.nextGaussian() * size); }

    private void change(Keys keys) {
        for (int n = 1 + random.nextInt(3); n > 0; n--) {
            int at = random.nextInt(keys.count);
            switch (random.nextInt(12)) {
                case 0, 1, 2, 3 -> keys.yaw[at] += noise(random.nextInt(3) == 0 ? 30 : random.nextBoolean() ? 6 : 1.5);
                case 4, 5, 6 -> keys.length[at] = Math.clamp(keys.length[at] + (random.nextBoolean() ? 1 : -1) * (1 + (random.nextInt(4) == 0 ? random.nextInt(6) : 0)), 1, 40);
                case 7 -> keys.kind[at] = (byte)random.nextInt(3);
                case 8, 9 -> {
                    if (keys.count == SEGMENTS) break;
                    int cut = random.nextInt(keys.length[at] + 1);
                    if (cut == 0) keys.insert(at, keys.yaw[at] + noise(20), 1 + random.nextInt(4), (byte)random.nextInt(3));
                    else { keys.insert(at, keys.yaw[at] + noise(10), cut, keys.kind[at]); keys.length[at + 1] = Math.max(1, keys.length[at + 1] - cut); }
                }
                case 10 -> { if (keys.count > 2) keys.remove(at); }
                default -> {
                    // The border between two parts moves, the rest stays in time.
                    if (at + 1 == keys.count) break;
                    int by = random.nextBoolean() ? 1 : -1;
                    if (keys.length[at] + by < 1 || keys.length[at + 1] - by < 1) break;
                    keys.length[at] += by; keys.length[at + 1] -= by;
                }
            }
        }
    }

    /** Plays the keys and tells how far away they end, in ticks. With an end it also writes the steps down. */
    private double play(ParkourState start, Keys keys, ParkourSolver.Node[] end) {
        landed = 0; finished = false;
        ParkourState s = start.copy();
        ParkourCourse.Block on = new ParkourCourse.Block(s.supportX, s.supportY, s.supportZ);
        double here = from(on), best = here, goal = here - ParkourSolver.PROGRESS;
        List<ParkourSolver.Aim> aims = null;
        boolean air = false;
        int part = 0, left = keys.length[0];
        for (int tick = 1; tick <= TICKS; tick++) {
            while (left == 0 && part < keys.count - 1) left = keys.length[++part];
            if (left > 0) left--;
            else if (!air) return best;
            byte kind = keys.kind[part];
            ParkourInput input = new ParkourInput(kind != STAND, keys.yaw[part], kind == JUMP);
            double was = s.y, speed = s.vy;
            if (!physics.tick(s, input)) return best;
            if (end != null) end[0] = new ParkourSolver.Node(s.copy(), end[0], input, 1, end[0].ticks() + 1, 0);
            if (s.ground) {
                if (!s.supported) return best;
                if (on.x() != s.supportX || on.y() != s.supportY || on.z() != s.supportZ) {
                    on = new ParkourCourse.Block(s.supportX, s.supportY, s.supportZ);
                    here = from(on);
                    if (here == Double.POSITIVE_INFINITY) return best;
                    if (fresh(on)) best = Math.min(best, here);
                }
                if (search.done(physics, s)) { landed = tick; finished = true; return 0; }
                if (here < goal && s.vy <= .2 && fresh(on)) { landed = tick; target = on; return here; }
                air = false;
                continue;
            }
            if (!air) {
                air = true;
                aims = search.next(on);
            }
            if (s.y < start.y - FALL) return best;
            for (int i = 0, count = Math.min(AIMS, aims.size()); i < count; i++) {
                ParkourSolver.Aim aim = aims.get(i);
                if (!fresh(aim.block())) { if (count < aims.size()) count++; continue; }
                double miss;
                if (aim.climb()) {
                    if (s.y < aim.block().y() || s.y >= aim.block().y() + 1) continue;
                    miss = off(aim, s, 0);
                    if (miss == 0 && map.climb(s) && from(aim.block()) < goal) { landed = tick; target = aim.block(); return from(aim.block()); }
                } else if (was >= aim.y() && s.y < aim.y()) miss = off(aim, s, .3);
                else if (speed > 0 && s.vy <= 0 && s.y < aim.y()) miss = off(aim, s, .3) + 3 * (aim.y() - s.y) + .5;
                else continue;
                double rest = from(aim.block());
                best = Math.min(best, here - (here - rest) * .9 * Math.exp(-.6 * miss));
            }
        }
        return best;
    }

    private boolean fresh(ParkourCourse.Block block) { return landings.getOrDefault(block, 0) < ENOUGH; }

    private static double off(ParkourSolver.Aim aim, ParkourState s, double over) {
        double x = Math.max(0, Math.max(aim.minX() - over - s.x, s.x - aim.maxX() - over)), z = Math.max(0, Math.max(aim.minZ() - over - s.z, s.z - aim.maxZ() - over));
        return Math.sqrt(x * x + z * z);
    }
}
