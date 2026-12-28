package dev.vibe.movement.parkour;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.function.BooleanSupplier;
import net.minecraft.util.Mth;

/**
 * Finds the keys that take a player through a list of goals. Every candidate is run through the game's own movement,
 * so any mix of jumps, ladders, ice or slime works without knowing the course.
 */
public final class ParkourSolver {
    /** The input holds the yaw the player really has, after any limit on turning. */
    public record Step(ParkourInput input, ParkourState after) { }
    /**
     * The way to the last goal, or as far as it goes when that one can't be reached; the reason is then a short text for the
     * player. Ends has the number of steps after which each goal is reached, or -1 for one that was left out. Brake has the
     * steps that stop the player there. Left is about how many ticks are missing.
     */
    public record Result(List<Step> steps, int[] ends, List<Step> brake, double left, String reason, int searched) {
        /** Whether the way leads to the last goal. */
        public boolean complete() { return ends.length > 0 && ends[ends.length - 1] >= 0; }
        public boolean found() { return complete() && !steps.isEmpty(); }
        /** Where the player is afterwards, or null without any steps. */
        public ParkourState end() { return steps.isEmpty() ? null : steps.getLast().after(); }
    }

    private record Node(ParkourState state, Node parent, ParkourInput input, int length, int ticks, double score) implements Comparable<Node> {
        @Override public int compareTo(Node other) { return Double.compare(score, other.score); }
    }
    /** Without steps, part leads as far as the search got, to a place to stand still. */
    private record Leg(List<Step> steps, List<Step> part, double left, String reason, int searched) {
        Leg(List<Step> steps, String reason, int searched) { this(steps, List.of(), Double.POSITIVE_INFINITY, reason, searched); }
    }
    /**
     * How greedy a search is, how fast it leaves a spot where it doesn't get on, and after how many ticks of progress it settles
     * on what it has. Settling keeps a long course as easy as its parts. Fineness is how far apart two states must be to count as
     * different ones. After leaps states on one spot it tries aimed jumps from there, never when negative.
     */
    private record Style(double weight, double crowd, int settle, double fineness, int leaps) { }

    private static final int TURNS = 16, LIMIT = 4_000_000, AIMS = 24, SHARE = 120;
    /** Run side by side: the first is best on long courses, the greedy one on short ones with dead ends. */
    private static final Style[] STYLES = {new Style(1.5, .1, 40, .16, 40), new Style(3, 3, 0, .16, -1), new Style(3, 3, 0, .16, 100),
            new Style(2, 1, 30, .16, 0), new Style(1.5, .1, 40, .08, 40)};
    /** Every state tries the eight straight headings and takes turns with the ones in between. */
    private static final float[] BETWEEN = {22.5f, 11.25f, 33.75f};
    private static final double PLATE = .7, PROGRESS = 8;
    private static final long MAP_LIMIT = 80_000_000, POLISH = 700_000_000, VISIT = 5_000_000_000L;
    /** States without progress before a search takes back the last part it settled on. */
    private static final int PATIENCE = 40_000;

    private ParkourSolver() { }

    public static Result solve(ParkourPhysics physics, ParkourState from, int goalX, int goalY, int goalZ, BooleanSupplier cancelled) {
        return solve(physics, from, List.of(new ParkourGoal(goalX, goalY, goalZ, false)), cancelled);
    }

    public static Result solve(ParkourPhysics physics, ParkourState from, List<ParkourGoal> goals, BooleanSupplier cancelled) {
        return solve(physics, from, goals, Runtime.getRuntime().availableProcessors() - 1, cancelled);
    }

    public static Result solve(ParkourPhysics physics, ParkourState from, List<ParkourGoal> goals, int threads, BooleanSupplier cancelled) {
        ParkourState state = from.copy();
        physics.settle(state);
        List<Step> steps = new ArrayList<>();
        int[] ends = new int[goals.size()];
        int searched = 0;
        boolean visited = false;
        for (int i = 0; i < ends.length; i++) {
            ParkourGoal goal = goals.get(i);
            long begun = System.nanoTime();
            Leg leg = leg(physics, state, goal, threads, goal.visit() ? () -> cancelled.getAsBoolean() || System.nanoTime() - begun > VISIT : cancelled);
            searched += leg.searched;
            if (leg.steps == null) {
                ends[i] = -1;
                if (goal.visit()) continue;
                // A chest can be somewhere that has no way on.
                if (visited && !cancelled.getAsBoolean()) {
                    Result plain = solve(physics, from, goals.stream().filter(g -> !g.visit()).toList(), threads, cancelled);
                    int at = 0;
                    for (int j = 0; j < ends.length; j++) ends[j] = goals.get(j).visit() ? -1 : plain.ends[at++];
                    return new Result(plain.steps, ends, plain.brake, plain.left, plain.reason, plain.searched + searched);
                }
                steps.addAll(leg.part);
                for (int j = i; j < ends.length; j++) ends[j] = -1;
                return new Result(steps, ends, List.of(), leg.left, leg.reason, searched);
            }
            steps.addAll(leg.steps);
            if (!leg.steps.isEmpty()) state = leg.steps.getLast().after().copy();
            if (goal.visit()) {
                visited = true;
                rest(physics, state, steps);
            }
            ends[i] = steps.size();
        }
        List<Step> brake = brake(physics, state);
        return new Result(steps, ends, brake == null ? List.of() : brake, 0, steps.isEmpty() ? "Already there" : "", searched);
    }

    /** Lets go of the keys until the player stands still. */
    private static void rest(ParkourPhysics physics, ParkourState state, List<Step> steps) {
        while (state.vx != 0 || state.vz != 0) {
            physics.tick(state, STAY);
            steps.add(new Step(STAY, state.copy()));
        }
    }

    /** Whether the player comes to a stop here just by letting go. */
    private static ParkourState still(ParkourPhysics physics, ParkourState s) {
        ParkourState rest = s.copy();
        for (int i = 0; i < 60 && (i == 0 || rest.vx != 0 || rest.vz != 0); i++) if (!physics.tick(rest, STAY) || !rest.ground) return null;
        return rest.vx == 0 && rest.vz == 0 ? rest : null;
    }

    /** The keys that stop the player before the edge, or null when nothing does. */
    private static List<Step> brake(ParkourPhysics physics, ParkourState s) {
        float back = (float)Math.toDegrees(Math.atan2(s.vx, -s.vz));
        for (int ticks = 0; ticks <= 6; ticks++) {
            ParkourState state = s.copy();
            List<Step> steps = new ArrayList<>();
            boolean on = true;
            for (int i = 0; i < ticks && on; i++) {
                on = physics.tick(state, new ParkourInput(true, back, false)) && state.ground;
                steps.add(new Step(new ParkourInput(true, state.yaw, false), state.copy()));
            }
            if (!on || still(physics, state) == null) continue;
            rest(physics, state, steps);
            return steps;
        }
        return null;
    }

    private static final ParkourInput STAY = new ParkourInput(false, 0, false);

    private static Leg leg(ParkourPhysics physics, ParkourState start, ParkourGoal goal, int threads, BooleanSupplier cancelled) {
        Set<ParkourCourse.Block> spots = goal.spots(physics.world());
        if (done(physics, start, goal, spots)) return new Leg(List.of(), "", 0);
        Leg leg = leg(physics, start, goal, spots, false, threads, cancelled);
        // Nothing connects the two with ordinary jumps.
        if (leg.steps == null && leg.searched == 0 && !cancelled.getAsBoolean()) leg = leg(physics, start, goal, spots, true, threads, cancelled);
        if (leg.steps != null || leg.searched > 0 || goal.visit() || goal.rest() || cancelled.getAsBoolean()) return leg;
        // Then at least up to where the jumps end.
        int searched = 0;
        for (ParkourCourse.Block near : ParkourCourse.closest(physics.world(), start, goal, cancelled)) {
            Leg part = leg(physics, start, new ParkourGoal(near.x(), near.y(), near.z(), false, true), threads, cancelled);
            searched += part.searched;
            List<Step> steps = part.steps != null ? new ArrayList<>(part.steps) : part.part;
            if (steps.isEmpty() && !cancelled.getAsBoolean()) continue;
            if (steps.isEmpty()) break;
            rest(physics, steps.getLast().after().copy(), steps);
            ParkourState end = steps.getLast().after();
            double left = 1000 + 10 * ParkourCourse.away(goal, (int)Math.floor(end.x), (int)Math.floor(end.y) - 1, (int)Math.floor(end.z));
            return new Leg(null, steps, left, leg.reason, searched);
        }
        return new Leg(null, leg.reason, searched);
    }

    private static Leg leg(ParkourPhysics physics, ParkourState start, ParkourGoal goal, Set<ParkourCourse.Block> spots, boolean far, int threads, BooleanSupplier cancelled) {
        ParkourCourse.Area area = ParkourCourse.area(physics.world(), start, spots, far, cancelled);
        if (area == null) return new Leg(null, "The emerald block is out of reach", 0);
        if (ParkourMap.states(area.maxX() - area.minX() + 1, area.maxY() - area.minY() + 1, area.maxZ() - area.minZ() + 1) > MAP_LIMIT)
            return new Leg(null, "The course is too large", 0);
        ParkourMap map = new ParkourMap(physics.world(), area.minX(), area.minY(), area.minZ(), area.maxX(), area.maxY(), area.maxZ());
        map.solve(start, spots, cancelled);
        if (cancelled.getAsBoolean()) return new Leg(null, "Stopped", 0);
        if (map.remaining(start) == Double.POSITIVE_INFINITY) return new Leg(null, "No way to the emerald block", 0);

        Race race = new Race(cancelled, map.remaining(start) - PROGRESS);
        int count = Math.clamp(threads, 1, STYLES.length);
        Search[] searches = new Search[count];
        Thread[] helpers = new Thread[count];
        for (int i = 0; i < count; i++) {
            Search search = searches[i] = new Search(physics.copy(), map, goal, spots, STYLES[i], race);
            if (i == 0) continue;
            helpers[i] = Thread.ofPlatform().daemon().name("Vibe parkour search " + i).priority(Thread.currentThread().getPriority())
                    .start(() -> search.run(start));
        }
        searches[0].run(start);
        boolean interrupted = false;
        for (int i = 1; i < count; i++) {
            try { helpers[i].join(); } catch (InterruptedException e) { interrupted = true; }
        }
        if (interrupted) Thread.currentThread().interrupt();
        int searched = 0;
        for (Search search : searches) searched += search.count;
        Node end = race.best;
        // One search alone still gets its turn with the other styles.
        for (int i = count; end == null && i < STYLES.length && !race.over(); i++) {
            Search search = new Search(physics, map, goal, spots, STYLES[i], race);
            search.run(start);
            searched += search.count;
            end = race.best;
        }
        if (end != null) return new Leg(replay(physics, start, end), "", searched);
        List<Step> part = new ArrayList<>();
        if (race.furthest != null) {
            part = replay(physics, start, race.furthest);
            rest(physics, part.getLast().after().copy(), part);
        }
        return new Leg(null, part, race.left, cancelled.getAsBoolean() ? "Stopped" : "No jump sequence found", searched);
    }

    private static boolean done(ParkourPhysics physics, ParkourState s, ParkourGoal goal, Set<ParkourCourse.Block> spots) {
        if (!s.ground || !s.supported || !spots.contains(new ParkourCourse.Block(s.supportX, s.supportY, s.supportZ))) return false;
        // Far enough in from the edge to press the plate on the block, and slow enough to stay there if need be.
        if (!goal.visit() && !goal.rest())
            return Math.abs(s.x - goal.x() - .5) <= PLATE && Math.abs(s.z - goal.z() - .5) <= PLATE && brake(physics, s) != null;
        // The player lets go of the keys here and must not slide off, or out of reach.
        ParkourState rest = still(physics, s);
        return rest != null && (goal.rest() || goal.sees(physics.world(), rest.x, rest.y + 1.62, rest.z));
    }

    private static List<Step> replay(ParkourPhysics physics, ParkourState start, Node end) {
        List<Node> nodes = new ArrayList<>();
        for (Node n = end; n.parent != null; n = n.parent) nodes.add(n);
        Collections.reverse(nodes);
        List<Step> steps = new ArrayList<>();
        ParkourState state = start.copy();
        for (Node n : nodes) for (int i = 0; i < n.length; i++) {
            ParkourInput input = i == 0 ? n.input : hold(n.input, state);
            physics.tick(state, input);
            steps.add(new Step(new ParkourInput(input.forward(), state.yaw, input.jump()), state.copy()));
        }
        return steps;
    }

    /** Jump is a tap: holding it would block the next jump for ten ticks. Only in water it keeps the player up. */
    private static ParkourInput hold(ParkourInput input, ParkourState s) {
        return input.jump() && !s.wet ? new ParkourInput(input.forward(), input.yaw(), false) : input;
    }

    /** What the searches of one leg share: the best route so far and when to stop looking for a faster one. */
    private static final class Race {
        private final BooleanSupplier cancelled;
        private final long begun = System.nanoTime();
        private volatile Node best;
        private volatile long deadline;
        /** The state closest to the goal from which the player can wait, and the ticks still missing there. */
        private Node furthest;
        private volatile double left;

        Race(BooleanSupplier cancelled, double left) { this.cancelled = cancelled; this.left = left; }

        synchronized void reached(Node node, double rest) {
            if (rest >= left) return;
            left = rest;
            furthest = node;
        }

        synchronized void finish(Node end) {
            if (best != null && best.ticks <= end.ticks) return;
            if (best == null) deadline = System.nanoTime() + Math.min(POLISH, 100_000_000 + System.nanoTime() - begun);
            best = end;
        }

        boolean over() { return cancelled.getAsBoolean() || best != null && System.nanoTime() > deadline; }
    }

    /** The top of a block to land on, with its middle and its edges. */
    private record Aim(ParkourCourse.Block block, boolean climb, double x, double y, double z, double minX, double minZ, double maxX, double maxZ) { }

    private static final class Search {
        private final ParkourPhysics physics;
        private final ParkourMap map;
        private final ParkourGoal goal;
        private final Set<ParkourCourse.Block> spots;
        private final Style style;
        private final Race race;
        private PriorityQueue<Node> open = new PriorityQueue<>();
        /** What was left to try before each part that the search settled on. */
        private final ArrayDeque<PriorityQueue<Node>> parked = new ArrayDeque<>();
        private double settled;
        private int since;
        private final LongOpenHashSet seen = new LongOpenHashSet();
        /** How many states each spot already has, so that one hard jump cannot eat the whole search. */
        private final Long2IntOpenHashMap crowd = new Long2IntOpenHashMap();
        /** What each block leads to, and the states that already tried it. */
        private final Map<ParkourCourse.Block, List<Aim>> aims = new HashMap<>();
        private final LongOpenHashSet leapt = new LongOpenHashSet();
        /** Ticks tried in aimed jumps. */
        private long spent;
        int count;

        Search(ParkourPhysics physics, ParkourMap map, ParkourGoal goal, Set<ParkourCourse.Block> spots, Style style, Race race) {
            this.physics = physics; this.map = map; this.goal = goal; this.spots = spots; this.style = style; this.race = race;
        }

        void run(ParkourState start) {
            open.add(new Node(start.copy(), null, null, 0, 0, 0));
            settled = map.remaining(start);
            while (count < LIMIT) {
                if (!parked.isEmpty() && (open.isEmpty() || count - since > PATIENCE)) {
                    open.addAll(parked.pop());
                    since = count;
                }
                if (open.isEmpty() || (count & 63) == 0 && race.over()) return;
                Node node = open.poll();
                if (style.settle > 0 && node.state.ground) settle(node);
                expand(node);
            }
        }

        private void settle(Node node) {
            double rest = map.remaining(node.state);
            if (rest > settled - style.settle) return;
            settled = rest;
            since = count;
            parked.push(open);
            open = new PriorityQueue<>();
        }

        private void expand(Node node) {
            ParkourState s = node.state;
            Node best = race.best;
            if (best != null && node.ticks + map.remaining(s) * .7 >= best.ticks) return;
            count++;
            if (best == null && s.ground && node.parent != null) {
                double rest = map.remaining(s);
                if (rest < race.left - 1 && still(physics, s) != null) race.reached(node, rest);
            }
            float offset = BETWEEN[count % 3];
            // Steering matters less in a long fall or a throw.
            int hold = s.ground ? 2 : Math.abs(s.vy) > .6 ? 6 : 3;
            boolean fast = s.ground && s.vx * s.vx + s.vz * s.vz > .01;
            attempt(node, STAY, 2);
            if (s.ground && style.leaps >= 0 && crowd.get(place(s)) >= style.leaps) leap(node);
            for (int i = 0; i < TURNS; i++) {
                float yaw = -180 + (i >> 1) * 45 + (i & 1) * offset;
                attempt(node, new ParkourInput(true, yaw, false), hold);
                if (fast) attempt(node, new ParkourInput(true, yaw, false), 1);
                if (s.ground || s.wet) attempt(node, new ParkourInput(true, yaw, true), 3);
            }
            if (s.ground || s.wet) attempt(node, new ParkourInput(false, 0, true), 3);
        }

        /** Runs straight at each block that could be next, jumps as late as possible and steers to a spot on it. */
        private void leap(Node node) {
            ParkourState s = node.state;
            if (!s.supported || spent > count * SHARE || !leapt.add(key(s))) return;
            double top = Double.POSITIVE_INFINITY;
            if (s.vy > .3) {
                top = s.y + .05;
                for (double v = Math.max(s.vy, .42); v > 0; v = (v - .08) * .98) top += v;
            }
            int tried = 0;
            for (Aim aim : aims.computeIfAbsent(new ParkourCourse.Block(s.supportX, s.supportY, s.supportZ), this::aims)) {
                if (aim.y > top) continue;
                if (tried++ == AIMS) break;
                // The middle of the block, or else just its edge.
                for (double margin = 0; margin <= 1; margin++) {
                    double ax = margin == 0 ? aim.x : Math.clamp(s.x, aim.minX - .22, aim.maxX + .22);
                    double az = margin == 0 ? aim.z : Math.clamp(s.z, aim.minZ - .22, aim.maxZ + .22);
                    boolean landed = s.vy > .3 && fly(node, aim, ax, az, 0, false);
                    int edge = edge(s, ax, az);
                    landed |= fly(node, aim, ax, az, edge, false) || fly(node, aim, ax, az, Math.max(0, edge - 1), false);
                    if (edge > 6) landed |= fly(node, aim, ax, az, 0, true);
                    if (landed) break;
                }
            }
        }

        /** How many ticks the player can run this way before the jump has to come. */
        private int edge(ParkourState from, double ax, double az) {
            ParkourState s = from.copy();
            spent += 12;
            for (int i = 0; i < 24; i++) if (!physics.tick(s, new ParkourInput(true, yaw(s, ax, az), false)) || !s.ground) return i;
            return 24;
        }

        private static float yaw(ParkourState s, double ax, double az) { return (float)Math.toDegrees(Math.atan2(s.x - ax, az - s.z)); }

        /** Hops first, for more speed, when asked to. */
        private boolean fly(Node node, Aim aim, double ax, double az, int jump, boolean hop) {
            ParkourState s = node.state.copy();
            Node last = node;
            boolean gone = false;
            for (int i = 0; i < 90; i++, spent++) {
                ParkourInput input;
                if (!gone) {
                    if (hop && i > 0 && s.ground) { hop = false; jump = i + edge(s, ax, az); }
                    input = new ParkourInput(true, yaw(s, ax, az), i == jump);
                    gone = i == jump && !hop;
                } else input = steer(s, aim, ax, az);
                if (!physics.tick(s, input) || s.y < aim.y - 1.3 && s.vy < 0) return false;
                last = new Node(s.copy(), last, input, 1, last.ticks + 1, 0);
                boolean ground = s.ground || aim.climb && map.climb(s) && Math.abs(s.y - aim.y) < 1;
                if (!ground) continue;
                boolean there = aim.climb ? map.climb(s) : s.supported && s.supportX == aim.block.x() && s.supportY == aim.block.y() && s.supportZ == aim.block.z();
                if (!there && !gone) continue;
                if (done(physics, s, goal, spots)) { race.finish(last); return true; }
                double rest = remaining(s);
                // Another block is as good, as long as it leads on.
                if (rest == Double.POSITIVE_INFINITY || !there && (!s.supported || rest > map.remaining(node.state) - PROGRESS)) return false;
                if (seen.add(key(s))) open.add(new Node(last.state, last.parent, input, 1, last.ticks, last.ticks + rest * style.weight + crowd.addTo(place(s), 1) * style.crowd));
                return there;
            }
            return false;
        }

        /** Presses towards the spot, lets go or pushes back, whichever lands closest to it. */
        private ParkourInput steer(ParkourState s, Aim aim, double ax, double az) {
            int ticks = 0;
            for (double y = s.y, v = s.vy; ticks < 80 && (v > 0 || y > aim.y); ticks++) { y += v; v = (v - .08) * .98; }
            double slide = (1 - Math.pow(.91, ticks)) / .09, left = ticks <= 1 ? 1 : (1 - Math.pow(.91, ticks - 1)) / .09;
            double dx = ax - s.x - s.vx * slide, dz = az - s.z - s.vz * slide, off = Math.sqrt(dx * dx + dz * dz);
            if (off < .0255 * left * .5) return STAY;
            return new ParkourInput(true, (float)Math.toDegrees(Math.atan2(-dx, dz)), false);
        }

        private List<Aim> aims(ParkourCourse.Block from) {
            record Found(Aim aim, double rest) { }
            List<Found> found = new ArrayList<>();
            ParkourWorld world = physics.world();
            double here = map.from(from.x(), from.y(), from.z());
            boolean spring = world.bounce(from.x(), from.y(), from.z()) > 0;
            int range = 9;
            for (int dy = -24; dy <= (spring ? 14 : 1); dy++) for (int dx = -range; dx <= range; dx++) for (int dz = -range; dz <= range; dz++) {
                int x = from.x() + dx, y = from.y() + dy, z = from.z() + dz;
                if (Math.abs(dx) <= 1 && Math.abs(dz) <= 1 && dy >= -1 || !spring && !ParkourCourse.reaches(dx, dy, dz) || !ParkourCourse.usable(world, x, y, z) || world.get(x, y, z).water() != null || world.get(x, y + 1, z).covers()) continue;
                double rest = map.from(x, y, z);
                if (rest >= here) continue;
                ParkourCell cell = world.get(x, y, z);
                double minX = 1, minZ = 1, maxX = 0, maxZ = 0;
                double[] b = cell.boxes();
                for (int i = 0; i < b.length; i += 6) if (b[i + 4] == cell.top()) {
                    minX = Math.min(minX, b[i]); minZ = Math.min(minZ, b[i + 2]); maxX = Math.max(maxX, b[i + 3]); maxZ = Math.max(maxZ, b[i + 5]);
                }
                boolean climb = cell.climbable();
                if (climb) { minX = minZ = .35; maxX = maxZ = .65; }
                found.add(new Found(new Aim(new ParkourCourse.Block(x, y, z), climb, x + (minX + maxX) / 2, y + (climb ? .3 : cell.top()), z + (minZ + maxZ) / 2,
                        x + minX, z + minZ, x + maxX, z + maxZ), rest));
            }
            found.sort(Comparator.comparingDouble(Found::rest));
            return found.stream().map(Found::aim).toList();
        }

        /** On slime the map's own time counts: a real throw first goes on above where it leads, which looks like a step back. */
        private double remaining(ParkourState s) {
            double rest = map.remaining(s);
            return s.ground && s.supported && s.vy > .2 ? Math.min(rest, map.from(s.supportX, s.supportY, s.supportZ)) : rest;
        }

        private void attempt(Node node, ParkourInput input, int length) {
            ParkourState s = node.state.copy();
            boolean air = !s.ground;
            int ticks = 0;
            while (ticks < length) {
                if (!physics.tick(s, ticks == 0 ? input : hold(input, s))) return;
                ticks++;
                if (s.ground == air) break;
            }
            if (done(physics, s, goal, spots)) {
                race.finish(new Node(s, node, input, ticks, node.ticks + ticks, 0));
                return;
            }
            double rest = remaining(s);
            if (rest == Double.POSITIVE_INFINITY || !seen.add(key(s))) return;
            open.add(new Node(s, node, input, ticks, node.ticks + ticks,
                    node.ticks + ticks + rest * style.weight + crowd.addTo(place(s), 1) * style.crowd));
        }

        private static long place(ParkourState s) {
            long k = (long)Math.floor(s.x * 2);
            k = k * 1000003 + (long)Math.floor(s.z * 2);
            return (k * 1000003 + (long)Math.floor(s.y * 2)) * 2 + (s.ground ? 1 : 0);
        }

        private long key(ParkourState s) {
            double fine = style.fineness, speed = fine * .5;
            long k = (long)Math.floor(s.x / fine);
            k = k * 1000003 + (long)Math.floor(s.z / fine);
            k = k * 1000003 + (long)Math.floor(s.y / speed);
            k = k * 1000003 + Math.round(s.vx / speed);
            k = k * 1000003 + Math.round(s.vz / speed);
            k = k * 1000003 + Math.round(s.vy / speed);
            if (physics.turnsSlowly()) k = k * 1000003 + Math.round(Mth.wrapDegrees(s.yaw) / 45);
            if (s.wet) k ^= 0x5bd1e995L << 20;
            return k * 4 + (s.ground ? 1 : 0) + (s.sprinting ? 2 : 0);
        }
    }
}
