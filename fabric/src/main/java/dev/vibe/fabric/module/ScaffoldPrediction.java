package dev.vibe.fabric.module;

import dev.vibe.fabric.rotation.MoveFix;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

/** A read-only projection of continued movement over a hypothetical full-block floor. */
final class ScaffoldPrediction {
    enum Cell { SPACE, SOLID, STOP }

    record Motion(Vec3 feet, Vec3 velocity, double yaw, boolean moving, boolean sprinting,
                  boolean grounded, double jump, double gravity) { }

    private final Function<BlockPos, Cell> terrain;
    private final List<BlockPos> path = new ArrayList<>();
    private final int available;
    private int steps;

    private ScaffoldPrediction(int length, int available, Function<BlockPos, Cell> terrain) {
        this.terrain = terrain;
        this.available = available;
        this.steps = length;
    }

    static List<BlockPos> predict(Minecraft client, ScaffoldSettings settings, int height, BlockPos support,
                                  boolean holdHeight, float jump, int available) {
        var player = client.player;
        var world = client.level;
        var keys = client.options;
        var input = new Vec2((keys.keyLeft.isDown() ? 1 : 0) - (keys.keyRight.isDown() ? 1 : 0),
                (keys.keyUp.isDown() ? 1 : 0) - (keys.keyDown.isDown() ? 1 : 0));
        var move = MoveFix.movement(player, input);
        boolean moving = move.lengthSquared() > 0;
        float yaw = player.getYRot() - (float)Math.toDegrees(Math.atan2(move.x, move.y));
        boolean rising = !holdHeight && (keys.keyJump.isDown() || moving && settings.autoJump())
                && !player.getAbilities().flying && !player.isInWater() && !player.isInLava() && !player.onClimbable();
        if (!moving && !rising) return List.of();
        if (moving && !settings.predictionPaths.isSelected(ScaffoldBridge.diagonal(yaw, 22.5f) ? "Diagonal" : "Straight"))
            return List.of();
        if (rising && !settings.predictionPaths.isSelected("Upward")) return List.of();
        var motion = new Motion(player.position(), player.getDeltaMovement(), yaw, moving,
                player.isSprinting() || settings.sprint.is("Always"), player.onGround(),
                rising ? jump : 0, player.getGravity());
        return trace(motion, height, support, settings.predictionLength.getInt(), available, pos -> {
            if (world.isOutsideBuildHeight(pos) || !world.hasChunkAt(pos)
                    || !world.getWorldBorder().isWithinBounds(pos)) return Cell.STOP;
            var state = world.getBlockState(pos);
            if (state.canBeReplaced()) return Cell.SPACE;
            return state.getCollisionShape(world, pos).isEmpty() ? Cell.STOP : Cell.SOLID;
        });
    }

    static List<BlockPos> trace(Motion m, int height, BlockPos support, int length, int available,
                                Function<BlockPos, Cell> terrain) {
        if (available <= 0 || length <= 0) return List.of();
        var prediction = new ScaffoldPrediction(length, available, terrain);
        var floor = BlockPos.containing(m.feet.x, height, m.feet.z);
        if (prediction.connect(floor, support)) prediction.walk(m, floor);
        return prediction.path;
    }

    // While airborne the bridge can be several cells behind the player. Include
    // the missing supports first so those placements also consume the budget.
    private boolean connect(BlockPos floor, BlockPos support) {
        var cell = terrain.apply(floor);
        if (cell != Cell.SPACE) return cell == Cell.SOLID;
        if (support == null) {
            if (terrain.apply(floor.below()) == Cell.SOLID) return visit(floor);
            for (var side : Direction.Plane.HORIZONTAL) {
                if (terrain.apply(floor.relative(side)) == Cell.SOLID) return visit(floor);
            }
            return false;
        }
        while (!support.equals(floor)) {
            int dx = floor.getX() - support.getX(), dz = floor.getZ() - support.getZ();
            if (dx == 0 && dz == 0) support = support.above();
            else if (Math.abs(dx) >= Math.abs(dz)) support = support.offset(Integer.signum(dx), 0, 0);
            else support = support.offset(0, 0, Integer.signum(dz));
            if (!visit(support)) return false;
        }
        return true;
    }

    private void walk(Motion m, BlockPos floor) {
        // Walk grid boundaries in travel order. At a corner take both faces in
        // succession, never a diagonal-only contact that couldn't support a block.
        double radians = Math.toRadians(m.yaw);
        double dx = -Math.sin(radians), dz = Math.cos(radians);
        int sx = dx > 0 ? 1 : -1, sz = dz > 0 ? 1 : -1;
        double stepX = Math.abs(dx) < 1e-7 ? Double.POSITIVE_INFINITY : 1 / Math.abs(dx);
        double stepZ = Math.abs(dz) < 1e-7 ? Double.POSITIVE_INFINITY : 1 / Math.abs(dz);
        double crossX = Double.isInfinite(stepX) ? stepX : Math.abs(floor.getX() + (sx > 0 ? 1 : 0) - m.feet.x) * stepX;
        double crossZ = Double.isInfinite(stepZ) ? stepZ : Math.abs(floor.getZ() + (sz > 0 ? 1 : 0) - m.feet.z) * stepZ;
        double travel = 0, speed = Math.max(0, m.velocity.x * dx + m.velocity.z * dz);
        double y = m.feet.y, vy = m.velocity.y;
        boolean ground = m.grounded;
        int maxTicks = steps * 20;
        for (int tick = 0; tick < maxTicks; tick++) {
            if (ground && m.jump > 0) {
                vy = m.jump;
                if (m.sprinting) speed += .2;
            }
            if (m.moving) {
                speed += (ground ? .098 : .0196) * (m.sprinting ? 1.3 : 1);
                travel += speed;
                speed *= ground ? .546 : .91;
                while (Math.min(crossX, crossZ) <= travel) {
                    if (crossX <= crossZ + 1e-7) {
                        floor = floor.offset(sx, 0, 0);
                        crossX += stepX;
                    } else {
                        floor = floor.offset(0, 0, sz);
                        crossZ += stepZ;
                    }
                    if (!visit(floor)) return;
                }
            }
            if (m.jump <= 0) {
                if (!m.moving) break;
                continue;
            }
            y += vy;
            vy = (vy - m.gravity) * .98;
            // A new floor is possible only once the player's feet have cleared it.
            if (y >= floor.getY() + 2) {
                floor = floor.above();
                if (!visit(floor)) return;
            }
            ground = y <= floor.getY() + 1;
            if (ground) y = floor.getY() + 1;
        }
    }

    // Crossing existing ground uses lookahead distance but no hotbar blocks.
    private boolean visit(BlockPos pos) {
        var cell = terrain.apply(pos);
        if (cell == Cell.STOP || terrain.apply(pos.above()) != Cell.SPACE || terrain.apply(pos.above(2)) != Cell.SPACE)
            return false;
        if (cell == Cell.SPACE) path.add(pos);
        return --steps > 0 && path.size() < available;
    }
}
