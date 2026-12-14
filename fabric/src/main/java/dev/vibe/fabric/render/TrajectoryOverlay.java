package dev.vibe.fabric.render;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.TrajectoriesSettings;
import java.awt.Color;
import java.util.ArrayList;
import java.util.Collection;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;

final class TrajectoryOverlay {
    private static final TrajectoriesSettings s = VibeFabric.MODULES.visuals.trajectory;

    void draw(Minecraft client, Collection<? extends Collection<Vec3>> trails, float partial) {
        for (var points : trails) {
            Vec3 last = null;
            int index = 0;
            for (var point : points) {
                index++;
                if (last != null) Gizmos.line(last, point, VisualWorld.alpha(s.defaultColor.getArgb(),
                        index / (float)points.size()), Math.max(.8f, s.lineWidth.getFloat() * .7f));
                last = point;
            }
        }
        var player = client.player;
        var world = client.level;
        var stack = player.getMainHandItem();
        double speed, gravity;
        if (stack.is(Items.BOW)) {
            double t = player.isUsingItem() ? (player.getTicksUsingItem() + partial) / 20d : 1;
            speed = Math.min(1, (t*t + 2*t)/3) * 3;
            gravity = .05;
        } else if (stack.is(Items.SNOWBALL) || stack.is(Items.EGG) || stack.is(Items.ENDER_PEARL)) {
            speed = 1.5; gravity = .03;
        } else if (stack.is(Items.EXPERIENCE_BOTTLE)) {
            speed = .7; gravity = .07;
        } else if (stack.is(Items.SPLASH_POTION) || stack.is(Items.LINGERING_POTION)) {
            speed = .5; gravity = .05;
        } else if (stack.is(Items.TRIDENT) || stack.is(Items.CROSSBOW)) {
            speed = stack.is(Items.TRIDENT) ? 2.5 : 3.15; gravity = .05;
        } else return;
        double yaw = Math.toRadians(player.getYRot());
        Vec3 pos = player.getEyePosition(partial).add(-Math.cos(yaw)*.16, -.1, -Math.sin(yaw)*.16);
        Vec3 velocity = player.getViewVector(partial).scale(speed);
        if (s.addPlayerVelocity.isEnabled()) velocity = velocity.add(player.getDeltaMovement());
        var path = new ArrayList<Vec3>();
        path.add(pos);
        int color = s.defaultColor.getArgb();
        for (int i = 0; i < s.maxTicks.getInt(); i++) {
            Vec3 next = pos.add(velocity);
            if (!world.hasChunkAt(BlockPos.containing(next)) || next.y < world.getMinY()) break;
            var block = world.clip(new ClipContext(pos, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            Vec3 end = block.getLocation();
            net.minecraft.world.entity.Entity victim = null;
            for (var entity : world.getEntities(player, new AABB(pos, end).inflate(.25), e -> e.isPickable() && !e.isSpectator())) {
                var hit = entity.getBoundingBox().inflate(.25).clip(pos, end);
                if (hit.isPresent() && hit.get().distanceToSqr(pos) < end.distanceToSqr(pos)) {
                    victim = entity;
                    end = hit.get();
                }
            }
            path.add(end);
            if (victim != null || block.getType() == HitResult.Type.BLOCK) {
                Direction face = victim == null ? block.getDirection() : Direction.getApproximateNearest(velocity.scale(-1));
                color = victim != null ? s.enemyColor.getArgb() : face.getAxis() == Direction.Axis.Y
                        ? s.groundColor.getArgb() : s.wallColor.getArgb();
                if (victim != null && s.highlightEntities.isEnabled()) Gizmos.cuboid(victim.getBoundingBox(), GizmoStyle.stroke(color, s.lineWidth.getFloat()));
                if (victim == null && s.landingBlock.isEnabled()) Gizmos.cuboid(block.getBlockPos(), GizmoStyle.stroke(color, s.lineWidth.getFloat()));
                impact(end, face);
                break;
            }
            pos = next;
            velocity = velocity.scale(.99).add(0, -gravity, 0);
        }
        if (s.rainbow.isEnabled()) color = Color.HSBtoRGB((System.currentTimeMillis() % 3500) / 3500f, .75f, 1);
        if (s.fadeOut.isEnabled()) color = VisualWorld.alpha(color, .94f);
        for (int i = 1; i < path.size(); i++) Gizmos.line(path.get(i-1), path.get(i), color, s.lineWidth.getFloat());
    }

    private static void impact(Vec3 point, Direction face) {
        double size = s.impactSize.getDouble();
        int edge = s.impactOutline.isEnabled() ? s.impactOutlineColor.getArgb() : 0;
        int fill = s.impactFill.isEnabled() ? s.impactFillColor.getArgb() : 0;
        float width = s.impactOutlineWidth.getFloat();
        String mode = s.impactMode.getValue();
        if (mode.equals("Cube") || mode.equals("Basic")) {
            double d = mode.equals("Cube") ? size * 2 : size * 4 / 3;
            if (mode.equals("Cube") || s.landingBox.isEnabled())
                Gizmos.cuboid(AABB.ofSize(point, d, d, d), GizmoStyle.strokeAndFill(edge, width, fill));
            if (mode.equals("Basic") && s.landingCross.isEnabled() && edge != 0)
                for (Vec3 v : new Vec3[]{new Vec3(size,0,0), new Vec3(0,size,0), new Vec3(0,0,size)})
                    Gizmos.line(point.subtract(v), point.add(v), edge, width);
            return;
        }
        Vec3 normal = new Vec3(face.getStepX(), face.getStepY(), face.getStepZ());
        Vec3 a = face.getAxis() == Direction.Axis.X ? new Vec3(0,0,1) : new Vec3(1,0,0);
        Vec3 b = normal.cross(a), center = point.add(normal.scale(.005));
        double[][] coords;
        if (mode.equals("Square")) coords = new double[][]{{-1,-1},{1,-1},{1,1},{-1,1}};
        else if (mode.equals("Cross")) {
            double w = .24;
            coords = new double[][]{{-w,-1},{w,-1},{w,-w},{1,-w},{1,w},{w,w},{w,1},{-w,1},{-w,w},{-1,w},{-1,-w},{-w,-w}};
        } else {
            coords = new double[48][2];
            double radius = mode.equals("Dot") ? .22 : 1;
            for (int i = 0; i < coords.length; i++) {
                double angle = Math.TAU * i / coords.length;
                coords[i][0] = Math.cos(angle) * radius;
                coords[i][1] = Math.sin(angle) * radius;
            }
        }
        var vertices = new ArrayList<Vec3>();
        for (var v : coords) vertices.add(center.add(a.scale(v[0]*size)).add(b.scale(v[1]*size)));
        Gizmos.addGizmo((out, alpha) -> {
            Vec3 prev = vertices.getLast();
            for (var v : vertices) {
                if (fill != 0) out.addQuad(center, prev, v, center, fill);
                if (edge != 0) out.addLine(prev, v, edge, width);
                prev = v;
            }
        });
    }
}
