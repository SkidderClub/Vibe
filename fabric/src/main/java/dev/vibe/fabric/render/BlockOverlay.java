package dev.vibe.fabric.render;

import dev.vibe.fabric.mixin.DestroyProgressAccess;
import dev.vibe.fabric.module.BlockOverlaySettings;
import java.awt.Color;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoPrimitives;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class BlockOverlay {
    private static final int[][] EDGES = {
            {0, 1}, {0, 2}, {0, 4}, {1, 3}, {1, 5}, {2, 3}, {2, 6}, {4, 5}, {4, 6}, {3, 7}, {5, 7}, {6, 7}
    };
    private static final int[][] FACES = {
            {0, 2, 3, 1}, {4, 5, 7, 6}, {0, 4, 6, 2}, {1, 3, 7, 5}, {0, 1, 5, 4}, {2, 6, 7, 3}
    };

    private BlockOverlay() { }

    static void draw(Minecraft client, BlockPos pos, BlockOverlaySettings settings) {
        var shape = client.level.getBlockState(pos).getShape(client.level, pos);
        if (shape.isEmpty()) return;
        var access = (DestroyProgressAccess)client.gameMode;
        float progress = access != null && client.gameMode.isDestroying() && pos.equals(access.vibe$destroyBlockPos())
                ? Math.clamp(access.vibe$progress(), 0f, 1f) : 0;
        var boxes = shape.toAabbs();
        long now = System.currentTimeMillis();
        var layer = Gizmos.addGizmo((out, opacity) -> {
            if (settings.fill.isEnabled()) for (var box : boxes) fill(out, box.move(pos).inflate(.001), settings, progress, now);
            if (settings.outline.isEnabled() && !settings.glow.isEnabled()) outline(out, shape, pos, settings, now);
        });
        if (settings.throughWalls.isEnabled()) layer.setAlwaysOnTop();
        if (settings.glow.isEnabled()) {
            NanoGlow.outline(shape, pos, color(settings, true, 0, now), color(settings, true, 1, now),
                    settings.outlineWidth.getFloat(), !settings.throughWalls.isEnabled());
        }
    }

    private static void outline(GizmoPrimitives out, net.minecraft.world.phys.shapes.VoxelShape shape, BlockPos pos, BlockOverlaySettings s, long now) {
        int count = s.outlineMode.is("Static") ? 1 : 16;
        int[] colors = new int[count];
        for (int i = 0; i < count; i++) colors[i] = color(s, true, (i + .5f) / count, now);
        shape.forAllEdges((x, y, z, u, v, w) -> {
            Vec3 from = new Vec3(x + pos.getX(), y + pos.getY(), z + pos.getZ());
            Vec3 to = new Vec3(u + pos.getX(), v + pos.getY(), w + pos.getZ());
            Vec3 previous = from;
            boolean reverse = ((x >= .5 ? 1 : 0) + (y >= .5 ? 1 : 0) + (z >= .5 ? 1 : 0)) % 2 == 1;
            for (int i = 0; i < count; i++) {
                Vec3 next = from.lerp(to, (i + 1.0) / count);
                out.addLine(previous, next, colors[reverse ? count - 1 - i : i], s.outlineWidth.getFloat());
                previous = next;
            }
        });
    }

    private static void fill(GizmoPrimitives out, AABB box, BlockOverlaySettings s, float progress, long now) {
        if (progress <= .001f) {
            faces(out, box, s, now, .33f);
        } else if (s.breakAnimation.is("Inward Fill")) {
            double depth = Math.max(.008, progress * .5);
            for (int side = 0; side < 6; side++) {
                double low = side % 2 == 0 ? 0 : 1 - depth;
                double high = low + depth;
                AABB sheet = switch (side / 2) {
                    case 0 -> section(box, low, 0, 0, high, 1, 1);
                    case 1 -> section(box, 0, low, 0, 1, high, 1);
                    default -> section(box, 0, 0, low, 1, 1, high);
                };
                faces(out, sheet, s, now + 37L * side, .28f + progress * .64f);
            }
        } else if (s.breakAnimation.is("Dissolve")) {
            for (int x = 0; x < 4; x++) for (int z = 0; z < 4; z++) {
                if (progress + .2f < (x + z) / 6f) continue;
                AABB tile = section(box, x * .25, .002, z * .25, x * .25 + .244, .998, z * .25 + .244);
                faces(out, tile, s, now + x * 29L + z * 41L, .42f * (1 - progress * .35f));
            }
        } else {
            faces(out, box, s, now, .18f + progress * .3f);
            for (int i = 0; i < 3; i++) {
                float phase = (now % 900 / 900f + i / 3f) % 1;
                Vec3[] points = corners(box.inflate(.005 + phase * .10 * (.35 + progress)));
                int tint = VisualWorld.alpha(color(s, false, phase, now), (1 - phase) * .7f);
                for (int[] edge : EDGES) out.addLine(points[edge[0]], points[edge[1]], tint, 1);
            }
        }
    }

    private static AABB section(AABB box, double x, double y, double z, double u, double v, double w) {
        return new AABB(box.minX + box.getXsize() * x, box.minY + box.getYsize() * y, box.minZ + box.getZsize() * z,
                box.minX + box.getXsize() * u, box.minY + box.getYsize() * v, box.minZ + box.getZsize() * w);
    }

    private static Vec3[] corners(AABB box) {
        Vec3[] result = new Vec3[8];
        for (int i = 0; i < 8; i++) result[i] = new Vec3((i & 1) == 0 ? box.minX : box.maxX,
                (i & 2) == 0 ? box.minY : box.maxY, (i & 4) == 0 ? box.minZ : box.maxZ);
        return result;
    }

    private static void faces(GizmoPrimitives out, AABB box, BlockOverlaySettings s, long now, float strength) {
        Vec3[] points = corners(box);
        int first = VisualWorld.alpha(color(s, false, 0, now), strength);
        int second = VisualWorld.alpha(color(s, false, 1, now), strength);
        // A gizmo has one color per quad. Scale the grid to the actual face so
        // narrow mining sheets and dissolve tiles don't emit a full block's grid.
        for (int[] face : FACES) {
            Vec3 a = points[face[0]], b = points[face[1]], c = points[face[2]], d = points[face[3]];
            if (first == second) {
                out.addQuad(a, b, c, d, first);
                continue;
            }
            int columns = Math.clamp((int)Math.round(a.distanceTo(b) * 6), 1, 6);
            int rows = Math.clamp((int)Math.round(a.distanceTo(d) * 6), 1, 6);
            boolean reverse = (Integer.bitCount(face[0]) & 1) != 0;
            Vec3 left = a, right = d;
            for (int i = 0; i < columns; i++) {
                double end = (i + 1.0) / columns;
                Vec3 nextLeft = a.lerp(b, end), nextRight = d.lerp(c, end);
                Vec3 previous = left, next = nextLeft;
                float t = (i + .5f) / columns;
                for (int j = 0; j < rows; j++) {
                    double v = (j + 1.0) / rows;
                    float across = (j + .5f) / rows;
                    float phase = t + across - 2 * t * across;
                    Vec3 lower = left.lerp(right, v), lowerNext = nextLeft.lerp(nextRight, v);
                    out.addQuad(previous, next, lowerNext, lower,
                            VisualWorld.blend(first, second, reverse ? 1 - phase : phase));
                    previous = lower;
                    next = lowerNext;
                }
                left = nextLeft;
                right = nextRight;
            }
        }
    }

    private static int color(BlockOverlaySettings s, boolean edge, float phase, long now) {
        int primary = (edge ? s.outlinePrimary : s.fillPrimary).getArgb();
        int secondary = (edge ? s.outlineSecondary : s.fillSecondary).getArgb();
        double time = now / 1200.0 * s.animationSpeed.getDouble();
        return switch ((edge ? s.outlineMode : s.fillMode).getValue()) {
            case "Rainbow" -> (primary & 0xff000000) | (Color.HSBtoRGB((float)((.48 + time * .1 + phase * .36) % 1), .82f, 1) & 0xffffff);
            case "Fade" -> VisualWorld.blend(primary, secondary, (float)((1 - Math.cos(time + phase * Math.PI)) * .5));
            default -> primary;
        };
    }
}
