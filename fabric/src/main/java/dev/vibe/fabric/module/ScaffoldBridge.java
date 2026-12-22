package dev.vibe.fabric.module;

import dev.vibe.combat.AuraRotation;
import dev.vibe.combat.RotationMath;
import dev.vibe.fabric.rotation.MoveFix;
import dev.vibe.fabric.rotation.MoveFix.Angles;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Legacy's support search, pre-aim and jump phases, using the current world's block shapes. */
final class ScaffoldBridge {
    private static final Direction[] FACES = {Direction.UP, Direction.EAST, Direction.WEST, Direction.SOUTH, Direction.NORTH};
    private final ScaffoldSettings settings;
    private final AuraRotation rotation = new AuraRotation();
    private int height, airTicks, delay = -1, side = 1;
    private float travelOffset;
    private boolean turned, rotating;
    private boolean starting = true;
    private BlockPos support;

    ScaffoldBridge(ScaffoldSettings settings, LocalPlayer player) {
        this.settings = settings;
        height = player.getBlockY() - 1;
    }

    boolean starting() { return starting; }
    int height() { return height; }
    BlockPos support() { return support; }

    private record Face(BlockPos pos, Direction dir, AABB box) {
        boolean visible(Vec3 eyes) {
            return switch (dir) {
                case UP -> eyes.y > box.maxY;
                case EAST -> eyes.x > box.maxX;
                case WEST -> eyes.x < box.minX;
                case SOUTH -> eyes.z > box.maxZ;
                case NORTH -> eyes.z < box.minZ;
                default -> false;
            };
        }

        boolean matches(BlockHitResult hit) {
            return hit.getType() == HitResult.Type.BLOCK && pos.equals(hit.getBlockPos()) && dir == hit.getDirection();
        }

        Angles center(Vec3 eyes) {
            Vec3 point = box.getCenter().add(dir.getStepX() * box.getXsize() / 2,
                    dir.getStepY() * box.getYsize() / 2, dir.getStepZ() * box.getZsize() / 2);
            float[] aim = CombatSupport.rotationsTo(eyes, point);
            return new Angles(aim[0], aim[1]);
        }
    }

    // The nearest support can be several columns behind the player during a Telly jump.
    private Face target(LocalPlayer p, boolean holdHeight) {
        var world = p.level();
        int x = p.getBlockX(), z = p.getBlockZ();
        BlockPos support = null;
        AABB box = null;
        double best = Double.POSITIVE_INFINITY;
        var pos = new BlockPos.MutableBlockPos();
        for (int y = height - 1; y <= height; y++) {
            for (int i = x - 5; i <= x + 5; i++) {
                double dx = p.getX() - Math.clamp(p.getX(), i, i + 1);
                if (dx * dx >= best) continue;
                for (int j = z - 5; j <= z + 5; j++) {
                    double dz = p.getZ() - Math.clamp(p.getZ(), j, j + 1);
                    if (dx * dx + dz * dz >= best) continue;
                    pos.set(i, y, j);
                    if (!world.hasChunkAt(pos)) continue;
                    var state = world.getBlockState(pos);
                    if (state.canBeReplaced() || state.getMenuProvider(world, pos) != null
                            || state.getCollisionShape(world, pos).isEmpty()) continue;
                    var shape = state.getShape(world, pos);
                    if (shape.isEmpty()) continue;
                    AABB bounds = shape.bounds().move(pos);
                    double distance = bounds.distanceToSqr(p.position());
                    if (distance < best) {
                        support = pos.immutable();
                        box = bounds;
                        best = distance;
                    }
                }
            }
        }
        if (support == null) return null;
        Direction face = null;
        best = Double.POSITIVE_INFINITY;
        for (var dir : FACES) {
            if (dir == Direction.UP && (holdHeight || p.onGround())) continue;
            var adjacent = support.relative(dir);
            if (!world.getBlockState(adjacent).canBeReplaced()) continue;
            var space = new AABB(adjacent);
            if (space.intersects(p.getBoundingBox())) continue;
            double distance = space.distanceToSqr(p.position());
            if (distance < best) {
                best = distance;
                face = dir;
            }
        }
        return face == null ? null : new Face(support, face, box);
    }

    boolean canTower(LocalPlayer p) {
        return towerTarget(p) != null;
    }

    private Face towerTarget(LocalPlayer p) {
        if (p.onGround()) return null;
        var destination = BlockPos.containing(p.getX(), Math.floor(p.getBoundingBox().minY) - 1, p.getZ());
        var support = destination.below();
        var world = p.level();
        if (!world.hasChunkAt(support) || !world.getBlockState(destination).canBeReplaced()
                || p.getBoundingBox().intersects(new AABB(destination))) return null;
        var state = world.getBlockState(support);
        if (state.canBeReplaced() || state.getMenuProvider(world, support) != null
                || state.getCollisionShape(world, support).isEmpty()) return null;
        var shape = state.getShape(world, support);
        return shape.isEmpty() ? null : new Face(support, Direction.UP, shape.bounds().move(support));
    }

    BlockHitResult update(Minecraft client, LocalPlayer p, String owner, boolean tower) {
        boolean telly = settings.mode.is("Telly") && !tower;
        var keys = client.options;
        boolean hold = !tower && settings.holdHeight(keys.keyJump.isDown());
        if (!hold) height = p.getBlockY() - 1;
        var target = tower ? towerTarget(p) : target(p, hold);
        support = target == null ? null : target.pos;
        var current = MoveFix.angles(p);
        if (!rotating || !MoveFix.ownsRotation(owner) || Math.abs(RotationMath.difference(rotation.getYaw(), current.yaw())) > .01f
                || Math.abs(rotation.getPitch() - current.pitch()) > .01f) rotation.reset(current.yaw(), current.pitch());

        int forward = (keys.keyUp.isDown() ? 1 : 0) - (keys.keyDown.isDown() ? 1 : 0);
        int right = (keys.keyRight.isDown() ? 1 : 0) - (keys.keyLeft.isDown() ? 1 : 0);
        boolean moving = forward != 0 || right != 0;
        if (moving) travelOffset = (float)Math.toDegrees(Math.atan2(right, forward));
        float travel = p.getYRot() + travelOffset;
        boolean placing = true;
        Angles aim;
        boolean accelerate = !telly && settings.rotationMode.is("Acceleration");
        var range = accelerate ? settings.rotationAcceleration : settings.rotationSpeed;
        var random = ThreadLocalRandom.current();
        float speed = range.getMinFloat() + random.nextFloat() * (range.getMaxFloat() - range.getMinFloat());
        if (!telly || p.onGround()) {
            airTicks = 0;
            turned = false;
            delay = -1;
        }
        if (tower) {
            // A jump only leaves a few ticks with enough clearance over the new block.
            // Bridge turn speed and acceleration must not spend that window aiming.
            var down = trace(p, current.yaw(), 90);
            aim = target == null || target.matches(down)
                    ? new Angles(current.yaw(), 90) : target.center(p.getEyePosition());
            rotation.reset(aim.yaw(), aim.pitch());
        } else if (telly) {
            if (delay < 0) delay = random.nextInt(settings.tellyTicks.getMinInt(), settings.tellyTicks.getMaxInt() + 1);
            if (!p.onGround()) airTicks++;
            boolean gap = !p.onGround() && gapUntilLanding(p);
            if (gap && (!moving || airTicks >= delay)) turned = true;
            placing = turned && gap;
            speed = random.nextFloat(140, 180);
            if (!placing) aim = new Angles(p.getYRot(), current.pitch());
            else if (target != null && target.visible(p.getEyePosition())) aim = target.center(p.getEyePosition());
            else aim = new Angles(travel + 180, 80);
        } else {
            aim = bridgeAim(p, target, travel, current);
        }
        if (starting && settings.startOptions.isSelected("Faster Rotate")) speed *= settings.startRotateSpeed.getFloat();
        if (!tower) rotation.advance(aim.yaw(), aim.pitch(), speed, accelerate, keys.sensitivity().get().floatValue());
        String correction = !telly && !settings.movementFix.isEnabled() ? "Off" : null;
        rotating = MoveFix.request(p, owner, 35, rotation.getYaw(), rotation.getPitch(), correction);
        if (!rotating) return null;
        if (Math.abs(RotationMath.difference(rotation.getYaw(), aim.yaw())) < 5 && rotation.getPitch() >= 55)
            starting = false;

        // Only use a real reachable hit after the speed-limited turn. Never build on top while bridging.
        if (!placing || target == null) return null;
        var hit = trace(p, rotation.getYaw(), rotation.getPitch());
        if (hit.getType() != HitResult.Type.BLOCK || !target.pos.equals(hit.getBlockPos())
                || tower && hit.getDirection() != Direction.UP
                || hit.getDirection() == Direction.DOWN || hit.getDirection() == Direction.UP && target.dir != Direction.UP)
            return null;
        var destination = hit.getBlockPos().relative(hit.getDirection());
        if (p.getBoundingBox().intersects(new AABB(destination)) || !p.level().getBlockState(destination).canBeReplaced()) return null;
        return hit;
    }

    static boolean supports(LocalPlayer p, double x, int y, double z) {
        var pos = BlockPos.containing(x, y, z);
        var shape = p.level().getBlockState(pos).getCollisionShape(p.level(), pos);
        if (shape.isEmpty()) return false;
        var bounds = shape.bounds().move(pos);
        return x >= bounds.minX && x <= bounds.maxX && z >= bounds.minZ && z <= bounds.maxZ;
    }

    private boolean gapUntilLanding(LocalPlayer p) {
        double x = p.getX(), y = p.getY(), z = p.getZ();
        var v = p.getDeltaMovement();
        double vy = v.y;
        for (int tick = 0; tick < 40; tick++) {
            if (!supports(p, x, height, z)) return true;
            if (tick > 0 && y <= height + 1) break;
            x += v.x;
            z += v.z;
            y += vy;
            vy = (vy - p.getGravity()) * .98;
        }
        return false;
    }

    static boolean diagonal(float yaw, float tolerance) {
        return Math.abs(Math.abs(yaw % 90f) - 45f) < tolerance;
    }

    private Angles bridgeAim(LocalPlayer p, Face face, float travel, Angles current) {
        boolean snapped = settings.rotations.is("GodBridge");
        float back = travel + 180;
        float[] candidates;
        if (p.hurtTime > 0) candidates = new float[]{current.yaw()};
        else if (diagonal(travel, 22.5f)) candidates = snapped ? new float[]{back, back + 45, back - 45} : new float[]{back};
        else if (snapped || settings.sideways.isEnabled()) {
            if (face != null) {
                double angle = Math.toRadians(travel);
                double lateral = (p.getX() - face.pos.getX() - .5) * -Math.cos(angle)
                        + (p.getZ() - face.pos.getZ() - .5) * -Math.sin(angle);
                if (Math.abs(lateral) > .26) side = lateral > 0 ? 1 : -1;
            }
            candidates = new float[]{back + side * 45, back - side * 45};
        } else candidates = new float[]{back};
        if (snapped && p.hurtTime <= 0) {
            for (int i = 0; i < candidates.length; i++) candidates[i] = Math.round(candidates[i] / 45) * 45;
        }
        float base = candidates[0];
        if (face != null && face.visible(p.getEyePosition())) {
            if (settings.lessMicro.isEnabled() && Math.abs(RotationMath.difference(current.yaw(), base)) <= 60
                    && face.matches(trace(p, current.yaw(), current.pitch()))) return current;
            for (int i = 0; i < candidates.length; i++) {
                float pitch = hitPitch(p, face, candidates[i], current.pitch());
                if (Float.isNaN(pitch)) continue;
                if (i == 1 && candidates.length == 2) side = -side;
                return new Angles(candidates[i], pitch);
            }
            if (!snapped) {
                for (int offset = 2; offset <= 90; offset += 2) {
                    for (int sign = -1; sign <= 1; sign += 2) {
                        float yaw = base + sign * offset;
                        float pitch = hitPitch(p, face, yaw, current.pitch());
                        if (Float.isNaN(pitch)) continue;
                        // Move two steps inside the visible interval to leave room for mouse rounding.
                        for (int extra = 2; extra <= 4 && offset + extra <= 90; extra += 2) {
                            float next = hitPitch(p, face, yaw + sign * 2, pitch);
                            if (Float.isNaN(next)) break;
                            pitch = next;
                            yaw += sign * 2;
                        }
                        return new Angles(yaw, pitch);
                    }
                }
            }
        }
        return new Angles(base, Math.clamp(current.pitch(), 75, 85));
    }

    private static BlockHitResult trace(LocalPlayer p, float yaw, float pitch) {
        var eyes = p.getEyePosition();
        var end = eyes.add(Vec3.directionFromRotation(pitch, yaw).scale(p.blockInteractionRange()));
        return p.level().clip(new ClipContext(eyes, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, p));
    }

    /** Intersect the horizontal ray with the support first, then test the middle of the
     * reachable quarter-degree pitch range. Only the final candidate needs a world trace. */
    private static float hitPitch(LocalPlayer p, Face face, float yaw, float current) {
        var eyes = p.getEyePosition();
        var box = face.box;
        double angle = Math.toRadians(yaw);
        double x = -Math.sin(angle), z = Math.cos(angle);
        double reach = p.blockInteractionRange();
        double near = 0, far = reach;
        Direction entry = Direction.UP;
        if (Math.abs(x) < 1e-8) {
            if (eyes.x < box.minX || eyes.x > box.maxX) return Float.NaN;
        } else {
            double a = (box.minX - eyes.x) / x, b = (box.maxX - eyes.x) / x;
            if (Math.min(a, b) > near) {
                near = Math.min(a, b);
                entry = x > 0 ? Direction.WEST : Direction.EAST;
            }
            far = Math.min(far, Math.max(a, b));
        }
        if (Math.abs(z) < 1e-8) {
            if (eyes.z < box.minZ || eyes.z > box.maxZ) return Float.NaN;
        } else {
            double a = (box.minZ - eyes.z) / z, b = (box.maxZ - eyes.z) / z;
            if (Math.min(a, b) > near) {
                near = Math.min(a, b);
                entry = z > 0 ? Direction.NORTH : Direction.SOUTH;
            }
            far = Math.min(far, Math.max(a, b));
        }
        if (far < near || face.dir != Direction.UP && face.dir != entry) return Float.NaN;
        double top = eyes.y - box.maxY;
        if (top > reach || near > reach) return Float.NaN;
        double min, max;
        if (face.dir == Direction.UP) {
            min = Math.atan2(top, Math.min(far, Math.sqrt(reach * reach - top * top)));
            max = Math.atan2(top, near);
        } else {
            min = Math.atan2(top, near);
            max = Math.atan2(Math.min(eyes.y - box.minY, Math.sqrt(reach * reach - near * near)), near);
        }
        double low = Math.max(55, Math.toDegrees(min)), high = Math.toDegrees(max);
        if (current >= low && current <= high && face.matches(trace(p, yaw, current))) return current;
        double first = Math.ceil(low * 4), last = Math.floor(high * 4);
        if (last < first) return Float.NaN;
        float mid = (float)((first + last) / 8);
        return face.matches(trace(p, yaw, mid)) ? mid : Float.NaN;
    }
}
