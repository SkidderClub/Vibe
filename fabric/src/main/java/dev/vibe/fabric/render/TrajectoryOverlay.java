package dev.vibe.fabric.render;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.TrajectoriesSettings;
import java.awt.Color;
import java.util.ArrayList;
import java.util.Collection;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.Shapes;

final class TrajectoryOverlay {
    private static final TrajectoriesSettings s = VibeFabric.MODULES.visuals.trajectory;

    void draw(Minecraft client, Collection<? extends Collection<Vec3>> trails, float partial) {
        for (var points : trails) {
            if (points.size() < 2) continue;
            float width = Math.max(.8f, s.lineWidth.getFloat() * .7f);
            if (s.glow.isEnabled()) {
                Vec3[] trail = points.toArray(Vec3[]::new);
                int[] colors = new int[trail.length];
                for (int i = 0; i < trail.length; i++) colors[i] = VisualWorld.alpha(s.defaultColor.getArgb(), (i + 1f) / trail.length);
                NanoGlow.path(trail, colors, false, false, width);
            } else {
                Vec3 previous = null;
                int index = 0;
                for (var point : points) {
                    index++;
                    if (previous != null) Gizmos.line(previous, point, VisualWorld.alpha(s.defaultColor.getArgb(),
                            index / (float) points.size()), width);
                    previous = point;
                }
            }
        }
        var player = client.player;
        var world = client.level;
        Launch launch = launch(player);
        if (launch == null) return;
        Flight flight = launch.flight;
        Vec3 pos = player.getEyePosition(partial).add(0, -flight.eyeOffset, 0);
        Vec3 velocity = flight.launchVelocity(player.getViewXRot(partial), player.getViewYRot(partial), launch.speed);
        if (!launch.crossbow && flight != Flight.FIREBALL && s.addsPlayerVelocity()) {
            Vec3 motion = player.getKnownMovement();
            velocity = velocity.add(motion.x, player.onGround() ? 0 : motion.y, motion.z);
        }
        var path = new ArrayList<Vec3>();
        path.add(pos);
        int color = s.defaultColor.getArgb();
        if (s.rainbow.isEnabled()) {
            int rainbow = Color.HSBtoRGB((System.currentTimeMillis() % 3500) / 3500f, .75f, 1);
            color = color & 0xff000000 | rainbow & 0x00ffffff;
        }
        int ticks = Math.min(s.maxTicks.getInt(), launch.lifetime);
        for (int i = 0; i < ticks; i++) {
            BlockPos currentBlock = BlockPos.containing(pos);
            var fluid = world.getFluidState(currentBlock);
            boolean inWater = fluid.is(FluidTags.WATER) && pos.y < currentBlock.getY() + fluid.getHeight(world, currentBlock);
            velocity = flight.beforeMove(velocity, inWater);
            Vec3 next = pos.add(velocity);
            if (!world.hasChunkAt(BlockPos.containing(next)) || next.y < world.getMinY()) break;
            var block = world.clip(new ClipContext(pos, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            Vec3 end = block.getLocation();
            Entity victim = null;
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
                if (victim != null) {
                    color = s.enemyColor.getArgb();
                    if (s.highlightEntities.isEnabled()) Gizmos.cuboid(victim.getBoundingBox(), GizmoStyle.stroke(color, s.lineWidth.getFloat()));
                } else if (s.landingBlock.isEnabled()) {
                    Gizmos.cuboid(block.getBlockPos(), GizmoStyle.stroke(color, s.lineWidth.getFloat()));
                }
                impact(end, face, color);
                break;
            }
            pos = next;
            velocity = flight.afterMove(velocity, inWater);
        }
        if (s.fadeOut.isEnabled()) color = VisualWorld.alpha(color, .94f);
        if (s.glow.isEnabled()) NanoGlow.path(path.toArray(Vec3[]::new), color, false, s.lineWidth.getFloat(), true, true);
        else for (int i = 1; i < path.size(); i++) Gizmos.line(path.get(i - 1), path.get(i), color, s.lineWidth.getFloat());
    }

    private static Launch launch(LocalPlayer player) {
        var stack = player.getMainHandItem();
        if (stack.is(Items.BOW)) {
            int charge = player.isUsingItem() && player.getUsedItemHand() == InteractionHand.MAIN_HAND
                    ? player.getTicksUsingItem() : 20;
            float power = BowItem.getPowerForTime(charge);
            return power >= .1f ? new Launch(Flight.ARROW, power * 3f) : null;
        }
        if (stack.is(Items.CROSSBOW)) {
            var loaded = stack.getOrDefault(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.EMPTY);
            var projectiles = loaded.items();
            if (!projectiles.isEmpty() && projectiles.getFirst().is(Items.FIREWORK_ROCKET)) {
                var fireworks = projectiles.getFirst().get(DataComponents.FIREWORKS);
                int duration = fireworks == null ? 0 : fireworks.flightDuration();
                return new Launch(Flight.ROCKET, 1.6f, true, 10 * (1 + duration) + 6);
            }
            return new Launch(Flight.ARROW, loaded.contains(Items.FIREWORK_ROCKET) ? 1.6f : 3.15f, true, Integer.MAX_VALUE);
        }
        if (stack.is(Items.TRIDENT)) return new Launch(Flight.TRIDENT, 2.5f);
        if (stack.is(Items.FIRE_CHARGE)) return new Launch(Flight.FIREBALL, 1.5f);
        if (stack.is(Items.SNOWBALL) || stack.is(Items.EGG) || stack.is(Items.ENDER_PEARL))
            return new Launch(Flight.THROWABLE, 1.5f);
        if (stack.is(Items.EXPERIENCE_BOTTLE)) return new Launch(Flight.EXPERIENCE, .7f);
        if (stack.is(Items.SPLASH_POTION) || stack.is(Items.LINGERING_POTION)) return new Launch(Flight.POTION, .5f);
        return null;
    }

    private record Launch(Flight flight, float speed, boolean crossbow, int lifetime) {
        Launch(Flight flight, float speed) { this(flight, speed, false, Integer.MAX_VALUE); }
    }

    enum Flight {
        ARROW(.05, 0, .6f, false),
        TRIDENT(.05, 0, .99f, false),
        THROWABLE(.03, 0, .8f, true),
        EXPERIENCE(.07, -20, .8f, true),
        POTION(.05, -20, .8f, true),
        ROCKET(0, 0, 1, false, 1, .15f),
        FIREBALL(0, 0, 1, false, 1, .1f);

        private final double gravity;
        private final float pitchOffset, airDrag, waterDrag, eyeOffset;
        private final boolean gravityBeforeMove;

        Flight(double gravity, float pitchOffset, float waterDrag, boolean gravityBeforeMove) {
            this(gravity, pitchOffset, waterDrag, gravityBeforeMove, .99f, .1f);
        }

        Flight(double gravity, float pitchOffset, float waterDrag, boolean gravityBeforeMove, float airDrag, float eyeOffset) {
            this.gravity = gravity;
            this.pitchOffset = pitchOffset;
            this.airDrag = airDrag;
            this.waterDrag = waterDrag;
            this.eyeOffset = eyeOffset;
            this.gravityBeforeMove = gravityBeforeMove;
        }

        Vec3 launchVelocity(float pitch, float yaw, float speed) {
            float yawRadians = yaw * Mth.DEG_TO_RAD;
            float horizontal = Mth.cos(pitch * Mth.DEG_TO_RAD);
            // Vanilla's throw pitch offset affects only the vertical component.
            double y = -Mth.sin((pitch + pitchOffset) * Mth.DEG_TO_RAD);
            return new Vec3(-Mth.sin(yawRadians) * horizontal, y, Mth.cos(yawRadians) * horizontal).normalize().scale(speed);
        }

        Vec3 beforeMove(Vec3 velocity, boolean inWater) {
            float drag = inWater ? waterDrag : airDrag;
            if (gravityBeforeMove) return velocity.add(0, -gravity, 0).scale(drag);
            return inWater ? velocity.scale(drag) : velocity;
        }

        Vec3 afterMove(Vec3 velocity, boolean inWater) {
            if (gravityBeforeMove) return velocity;
            return (inWater ? velocity : velocity.scale(airDrag)).add(0, -gravity, 0);
        }
    }

    private static void impact(Vec3 point, Direction face, int color) {
        double size = s.impactSize.getDouble();
        int edge = s.impactOutline.isEnabled() ? color : 0;
        int fill = s.impactFill.isEnabled() ? VisualWorld.alpha(color, .25f) : 0;
        float width = s.impactOutlineWidth.getFloat();
        String mode = s.impactMode.getValue();
        if (mode.equals("Cube") || mode.equals("Basic")) {
            double d = mode.equals("Cube") ? size * 2 : size * 4 / 3;
            boolean glow = s.glow.isEnabled();
            if (mode.equals("Cube") || s.landingBox.isEnabled()) {
                var bounds = AABB.ofSize(point, d, d, d);
                if (fill != 0 || !glow)
                    Gizmos.cuboid(bounds, GizmoStyle.strokeAndFill(glow ? 0 : edge, width, fill));
                if (glow && edge != 0)
                    NanoGlow.outline(Shapes.create(bounds), BlockPos.ZERO, edge, edge, width, true);
            }
            if (mode.equals("Basic") && s.landingCross.isEnabled() && edge != 0)
                for (Vec3 axis : new Vec3[]{new Vec3(size, 0, 0), new Vec3(0, size, 0), new Vec3(0, 0, size)}) {
                    var from = point.subtract(axis);
                    var to = point.add(axis);
                    if (glow) NanoGlow.path(new Vec3[]{from, to}, edge, false, width, true, true);
                    else Gizmos.line(from, to, edge, width);
                }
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
        if (edge != 0 && s.glow.isEnabled()) NanoGlow.path(vertices.toArray(Vec3[]::new), edge, true, width, true, true);
        Gizmos.addGizmo((out, alpha) -> {
            Vec3 prev = vertices.getLast();
            for (var v : vertices) {
                if (fill != 0) out.addQuad(center, prev, v, center, fill);
                if (edge != 0 && !s.glow.isEnabled()) out.addLine(prev, v, edge, width);
                prev = v;
            }
        });
    }
}
