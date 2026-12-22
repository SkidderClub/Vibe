package dev.vibe.fabric.render;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.phys.Vec3;

/** Draw the bridge as a single translucent volume, without a glowing grid between blocks. */
public record ScaffoldPreview(List<BlockPos> blocks, int color, float fill, boolean glow) {
    private static final Direction[] SIDES = Direction.values();
    private static final Direction.Axis[] AXES = Direction.Axis.values();
    private static final double EPS = 1e-8;
    private record Edge(BlockPos start, Direction along) { }
    record Interval(double start, double end) { }
    private record Face(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color) { }

    public ScaffoldPreview {
        blocks = List.copyOf(blocks);
    }

    public void draw(Vec3 eye) {
        var cells = new HashSet<>(blocks);
        cells.remove(BlockPos.containing(eye));
        var perimeter = new HashSet<Edge>();
        var faces = new ArrayList<Face>();
        for (var p : cells) {
            for (var side : SIDES) {
                var axis = side.getAxis();
                double distance = axis.choose(eye.x - p.getX(), eye.y - p.getY(), eye.z - p.getZ());
                boolean positive = side.getAxisDirection() == Direction.AxisDirection.POSITIVE;
                if ((positive ? distance <= 1 : distance >= 0) || cells.contains(p.relative(side))) continue;
                var a = positive ? p.relative(side) : p;
                var u = axis == Direction.Axis.X ? Direction.UP : Direction.EAST;
                var v = axis == Direction.Axis.Z ? Direction.UP : Direction.SOUTH;
                var b = a.relative(u);
                var c = b.relative(v);
                var d = a.relative(v);
                // Edges shared by two camera-facing quads are internal to the silhouette.
                toggle(perimeter, a, u);
                toggle(perimeter, b, v);
                toggle(perimeter, d, u);
                toggle(perimeter, a, v);
                if (fill > 0) {
                    float shade = switch (axis) { case Y -> 1f; case X -> .68f; case Z -> .82f; };
                    faces.add(new Face(Vec3.atLowerCornerOf(a), Vec3.atLowerCornerOf(b),
                            Vec3.atLowerCornerOf(c), Vec3.atLowerCornerOf(d), VisualWorld.alpha(color, fill * shade)));
                }
            }
        }
        if (!faces.isEmpty()) Gizmos.addGizmo((out, opacity) -> {
            for (var face : faces) out.addQuad(face.a, face.b, face.c, face.d, face.color);
        });
        var points = new ArrayList<Vec3>(perimeter.size() * 2);
        for (var edge : perimeter) silhouette(eye, edge, cells, points);
        NanoGlow.segments(points, color, 2, glow);
    }

    private static void toggle(Set<Edge> edges, BlockPos start, Direction along) {
        var edge = new Edge(start, along);
        if (!edges.add(edge)) edges.remove(edge);
    }

    // At a bend even a perimeter edge can cross the interior of another block
    // in the camera view. Subtract those intervals before applying the bloom.
    private static void silhouette(Vec3 eye, Edge edge, Set<BlockPos> cells, List<Vec3> points) {
        var a = Vec3.atLowerCornerOf(edge.start);
        var b = Vec3.atLowerCornerOf(edge.start.relative(edge.along));
        var ray = a.subtract(eye);
        var hidden = new ArrayList<Interval>();
        for (var cell : cells) {
            var interval = overlap(eye, ray, edge.along.getAxis(), cell);
            if (interval == null) continue;
            if (interval.start <= EPS && interval.end >= 1 - EPS) return;
            hidden.add(interval);
        }
        hidden.sort(Comparator.comparingDouble(Interval::start));
        double from = 0;
        for (var interval : hidden) {
            if (interval.start > from + EPS) {
                points.add(a.lerp(b, from));
                points.add(a.lerp(b, interval.start));
            }
            from = Math.max(from, interval.end);
        }
        if (from < 1 - EPS) {
            points.add(a.lerp(b, from));
            points.add(b);
        }
    }

    static Interval overlap(Vec3 eye, Vec3 ray, Direction.Axis along, BlockPos cell) {
        // All rays through this unit edge share two coordinates. Intersect
        // those slabs first, then project the remaining slab onto the edge.
        double near = 0, far = Double.POSITIVE_INFINITY;
        for (var axis : AXES) {
            if (axis == along) continue;
            double min = cell.get(axis) - eye.get(axis);
            double delta = ray.get(axis);
            if (Math.abs(delta) < EPS) {
                if (min >= 0 || min + 1 <= 0) return null;
                continue;
            }
            double lo = min / delta, hi = (min + 1) / delta;
            near = Math.max(near, Math.min(lo, hi));
            far = Math.min(far, Math.max(lo, hi));
            if (near + EPS >= far) return null;
        }
        double min = cell.get(along) - eye.get(along);
        double start = min / (min < 0 ? near : far) - ray.get(along);
        double end = (min + 1) / (min + 1 > 0 ? near : far) - ray.get(along);
        return start < 1 - EPS && end > EPS ? new Interval(start, end) : null;
    }
}
