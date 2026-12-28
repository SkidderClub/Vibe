package dev.vibe.movement.parkour;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.PriorityQueue;
import java.util.function.BooleanSupplier;

/**
 * Finds the keys that take a player to a goal block. Every candidate is run through the game's own movement,
 * so any mix of jumps, ladders, ice or slime works without knowing the course.
 */
public final class ParkourSolver {
    public record Step(ParkourInput input, ParkourState after) { }
    /** Steps are empty when no route was found; the reason is then a short text for the player. */
    public record Result(List<Step> steps, String reason, int searched) {
        public boolean found() { return !steps.isEmpty(); }
    }

    private record Node(ParkourState state, Node parent, ParkourInput input, int length, int ticks, double score) implements Comparable<Node> {
        @Override public int compareTo(Node other) { return Double.compare(score, other.score); }
    }

    private static final int TURNS = 16, LIMIT = 1_500_000;
    private static final double[] FINENESS = {.16, .08, .04};
    private static final long MAP_LIMIT = 60_000_000;

    private ParkourSolver() { }

    public static Result solve(ParkourPhysics physics, ParkourState from, int goalX, int goalY, int goalZ, BooleanSupplier cancelled) {
        ParkourState start = from.copy();
        physics.settle(start);
        var goal = new ParkourCourse.Block(goalX, goalY, goalZ);
        ParkourCourse.Area area = ParkourCourse.area(physics.world(), start, goal, cancelled);
        if (area == null) return failed("The emerald block is out of reach", 0);
        if (ParkourMap.states(area.maxX() - area.minX() + 1, area.maxY() - area.minY() + 1, area.maxZ() - area.minZ() + 1) > MAP_LIMIT)
            return failed("The course is too large", 0);
        ParkourMap map = new ParkourMap(physics.world(), area.minX(), area.minY(), area.minZ(), area.maxX(), area.maxY(), area.maxZ());
        map.solve(goalX, goalY, goalZ, cancelled);
        if (map.remaining(start) == Double.POSITIVE_INFINITY) return failed("No way to the emerald block", 0);
        int searched = 0;
        for (double fineness : FINENESS) {
            Search search = new Search(physics, map, goal, fineness);
            Node end = search.run(start, cancelled);
            searched += search.count;
            if (cancelled.getAsBoolean()) return failed("Stopped", searched);
            if (end != null) return new Result(replay(physics, start, end), "", searched);
        }
        return failed("No jump sequence found", searched);
    }

    private static Result failed(String reason, int searched) { return new Result(List.of(), reason, searched); }

    private static List<Step> replay(ParkourPhysics physics, ParkourState start, Node end) {
        List<Node> nodes = new ArrayList<>();
        for (Node n = end; n.parent != null; n = n.parent) nodes.add(n);
        Collections.reverse(nodes);
        List<Step> steps = new ArrayList<>();
        ParkourState state = start.copy();
        for (Node n : nodes) for (int i = 0; i < n.length; i++) {
            ParkourInput input = i == 0 ? n.input : hold(n.input);
            physics.tick(state, input);
            steps.add(new Step(input, state.copy()));
        }
        return steps;
    }

    /** Jump is a tap: holding it would block the next jump for ten ticks. On ladders it stays down. */
    private static ParkourInput hold(ParkourInput input) {
        return input.jump() ? new ParkourInput(input.forward(), input.yaw(), false) : input;
    }

    private static final class Search {
        private final ParkourPhysics physics;
        private final ParkourMap map;
        private final ParkourCourse.Block goal;
        private final double fineness;
        private final PriorityQueue<Node> open = new PriorityQueue<>();
        private final LongOpenHashSet seen = new LongOpenHashSet();
        private Node end;
        int count;

        Search(ParkourPhysics physics, ParkourMap map, ParkourCourse.Block goal, double fineness) {
            this.physics = physics; this.map = map; this.goal = goal; this.fineness = fineness;
        }

        Node run(ParkourState start, BooleanSupplier cancelled) {
            open.add(new Node(start.copy(), null, null, 0, 0, 0));
            while (end == null && !open.isEmpty() && count < LIMIT) {
                Node node = open.poll();
                if ((count & 255) == 0 && cancelled.getAsBoolean()) return null;
                expand(node);
            }
            return end;
        }

        private void expand(Node node) {
            ParkourState s = node.state;
            count++;
            float offset = (count & 1) * 180f / TURNS;
            int hold = s.ground ? 2 : 3;
            boolean fast = s.ground && s.vx * s.vx + s.vz * s.vz > .01;
            attempt(node, new ParkourInput(false, 0, false), 2);
            for (int i = 0; i < TURNS && end == null; i++) {
                float yaw = -180 + offset + i * 360f / TURNS;
                attempt(node, new ParkourInput(true, yaw, false), hold);
                if (fast) attempt(node, new ParkourInput(true, yaw, false), 1);
                if (s.ground) attempt(node, new ParkourInput(true, yaw, true), 3);
            }
            if (s.ground && end == null) attempt(node, new ParkourInput(false, 0, true), 3);
        }

        private void attempt(Node node, ParkourInput input, int length) {
            ParkourState s = node.state.copy();
            boolean air = !s.ground;
            int ticks = 0;
            while (ticks < length) {
                if (!physics.tick(s, ticks == 0 ? input : hold(input))) return;
                ticks++;
                if (s.ground == air) break;
            }
            boolean done = s.ground && s.supported && s.supportX == goal.x() && s.supportY == goal.y() && s.supportZ == goal.z();
            double rest = done ? 0 : map.remaining(s);
            if (rest == Double.POSITIVE_INFINITY || !done && !seen.add(key(s))) return;
            Node next = new Node(s, node, input, ticks, node.ticks + ticks, node.ticks + ticks + rest * 2);
            if (done) end = next; else open.add(next);
        }

        private long key(ParkourState s) {
            double speed = fineness * .5;
            long k = (long)Math.floor(s.x / fineness);
            k = k * 1000003 + (long)Math.floor(s.z / fineness);
            k = k * 1000003 + (long)Math.floor(s.y / (fineness * .5));
            k = k * 1000003 + Math.round(s.vx / speed);
            k = k * 1000003 + Math.round(s.vz / speed);
            k = k * 1000003 + Math.round(s.vy / speed);
            return k * 4 + (s.ground ? 1 : 0) + (s.sprinting ? 2 : 0);
        }
    }
}
