package dev.vibe.fabric.render;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.PriorityQueue;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class VisualRoute {
    private VisualRoute() { }

    public static List<Vec3> find(ClientLevel world, Player player, BlockPos goal, int range, boolean partial) {
        return find(world, player, goal, range, partial, false);
    }

    public static List<Vec3> find(ClientLevel world, Player player, BlockPos goal, int range, boolean partial, boolean exact) {
        var start = player.blockPosition();
        var nodes = new PriorityQueue<Node>(Comparator.comparingDouble(n -> n.cost + estimate(n.pos, goal)));
        var costs = new HashMap<BlockPos, Double>();
        Node best = new Node(start, 0, null);
        costs.put(start, 0d);
        nodes.add(best);
        boolean done = false;
        int visits = 0;
        while (!nodes.isEmpty() && visits++ < 950) {
            Node n = nodes.poll();
            if (n.cost > costs.getOrDefault(n.pos, Double.MAX_VALUE)) continue;
            if (estimate(n.pos, goal) < estimate(best.pos, goal)) best = n;
            if (exact ? n.pos.equals(goal) : n.pos.distSqr(goal) < 2.1) { best = n; done = true; break; }
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                BlockPos across = n.pos.relative(direction);
                for (int offset : new int[]{0, 1, -1, -2, -3}) {
                    BlockPos next = across.offset(0, offset, 0);
                    if (next.distSqr(start) > range * range || !standable(world, player, next)) continue;
                    if (offset > 0 && !room(world, player, n.pos.above())) continue;
                    if (offset < 0 && !room(world, player, across)) continue;
                    double cost = n.cost + 1 + .4 * Math.abs(offset);
                    if (cost < costs.getOrDefault(next, Double.MAX_VALUE)) {
                        costs.put(next, cost);
                        nodes.add(new Node(next, cost, n));
                    }
                    break;
                }
            }
        }
        if (!done && !partial || best.previous == null) return List.of();
        List<Vec3> path = new ArrayList<>();
        for (Node node = best; node != null; node = node.previous)
            path.add(Vec3.atBottomCenterOf(node.pos).add(0, .07, 0));
        Collections.reverse(path);
        path.set(0, player.position().add(0, .07, 0));
        return List.copyOf(path);
    }

    private static boolean standable(ClientLevel world, Player player, BlockPos p) {
        if (world.getChunkSource().getChunk(p.getX() >> 4, p.getZ() >> 4, ChunkStatus.FULL, false) == null) return false;
        var below = p.below();
        if (world.getBlockState(below).getCollisionShape(world, below).isEmpty()) return false;
        return room(world, player, p);
    }

    private static boolean room(ClientLevel world, Player player, BlockPos p) {
        double x = p.getX() + .5, y = p.getY() + .01, z = p.getZ() + .5, r = Math.min(.46, player.getBbWidth() * .5);
        var box = new AABB(x - r, y, z - r, x + r, y + player.getBbHeight() - .01, z + r);
        return world.noBlockCollision(player, box);
    }

    private static double estimate(BlockPos a, BlockPos b) {
        return Math.abs(a.getX() - b.getX()) + Math.abs(a.getZ() - b.getZ()) + .7 * Math.abs(a.getY() - b.getY());
    }

    private record Node(BlockPos pos, double cost, Node previous) { }
}
