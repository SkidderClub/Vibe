package dev.vibe.fabric.companion;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** A local character controller: loaded block shapes only, no entity AI, inputs or world mutations. */
public final class CompanionFollower {
    /** Farther away than this nobody sees it walk any more. */
    private static final double OUT_OF_SIGHT = 32;
    /** How long it may be stuck or without a way before it is brought back. */
    private static final int LOST = 40;
    private static final double STEP = .6;

    public double x, y, z, previousX, previousY, previousZ;
    public float yaw, previousYaw, headYaw, previousHeadYaw, pitch, previousPitch, limbSwing, walkAmount, previousWalkAmount;
    public boolean active, onGround;
    /** Counts down after a hit, during which it is red and can't be hit again. */
    public int hurt;
    /** How often it had to be brought back. */
    public int teleports;

    private double vx, vy, vz, half = .28, height = 1.72, pace;
    private float heading;
    private double closest;
    private int since, ticks, lost, blocked, impactTicks, planned;
    private boolean knocked, moving;
    private Level world;
    private PathTerrain terrain;
    private WalkPathfinder.Search search;
    /** The block being walked to. Followers sharing an owner never pick the same one. */
    private BlockPos claimed, searchGoal;
    private Vec3 goal;
    private List<Vec3> route = List.of();
    private int cursor;
    private Collection<CompanionFollower> others = List.of();

    public void clear() {
        world = null;
        terrain = null;
        claimed = null;
        active = knocked = moving = false;
        hurt = impactTicks = ticks = 0;
        vx = vy = vz = pace = 0;
        limbSwing = walkAmount = previousWalkAmount = 0;
        forget();
    }

    private void forget() {
        search = null;
        searchGoal = null;
        goal = null;
        route = List.of();
        cursor = lost = blocked = planned = 0;
    }

    public void impact(double motionX, double motionY, double motionZ) {
        if (!active) return;
        vx = motionX;
        vy = motionY;
        vz = motionZ;
        knocked = true;
        impactTicks = 10;
        forget();
    }

    /** The knockback a player would take from this hit. */
    public void struckBy(Player player) {
        hurt = 10;
        double yaw = Math.toRadians(player.getYRot());
        double dx = player.getX() - x, dz = player.getZ() - z;
        if (dx * dx + dz * dz < .0001) { dx = Math.sin(yaw) * .01; dz = -Math.cos(yaw) * .01; }
        double amount = .4 / Math.hypot(dx, dz);
        int bonus = player.isSprinting() ? 1 : 0;
        var knockback = player.level().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).get(Enchantments.KNOCKBACK);
        if (knockback.isPresent()) bonus += player.getMainHandItem().getEnchantments().getLevel(knockback.get());
        impact(vx * .5 - dx * amount - Math.sin(yaw) * bonus * .5, Math.min(.4, vy * .5 + .4) + (bonus > 0 ? .1 : 0),
                vz * .5 - dz * amount + Math.cos(yaw) * bonus * .5);
    }

    public AABB bounds() { return box(x, y, z); }
    public Vec3 position() { return new Vec3(x, y, z); }
    /** Without a way to where it wants to be. */
    public boolean stranded() { return lost > LOST / 2; }

    /** Appears where another one was, for a companion that takes its place. */
    public void copy(CompanionFollower other) {
        clear();
        world = other.world;
        active = other.active;
        x = previousX = other.x;
        y = previousY = other.y;
        z = previousZ = other.z;
        yaw = previousYaw = headYaw = previousHeadYaw = heading = other.yaw;
    }

    /**
     * @param side blocks to the player's right, seen in the direction of travel; negative is left
     * @param foe what to run up to instead of the player, or null
     */
    public void tick(Level next, Player player, double distance, double side, double speed, double width, double tall,
                     Collection<CompanionFollower> group, Entity foe) {
        others = group;
        if (next == null || player == null) { clear(); return; }
        if (world != next) {
            clear();
            world = next;
            heading = player.getYRot();
        }
        half = width / 2;
        height = tall;
        ticks++;
        if (hurt > 0) hurt--;
        double pdx = player.getX() - player.xo, pdz = player.getZ() - player.zo, travelled = Math.hypot(pdx, pdz);
        pace += (Math.min(travelled, 2) - pace) * .3;
        // Looking back must not move the follow anchor around the player. Only travel changes it.
        if (travelled > .02) heading = angle(heading, (float)Math.toDegrees(Math.atan2(-pdx, pdz)), 12);
        double a = Math.toRadians(heading);
        Vec3 ideal = new Vec3(player.getX() + Math.sin(a) * distance - Math.cos(a) * side, player.getY(),
                player.getZ() - Math.cos(a) * distance - Math.sin(a) * side);
        if (active && !loaded(bounds())) active = false;
        if (active && !collisions(bounds()).isEmpty()) free();
        boolean flying = player.getAbilities().flying || player.isFallFlying();
        if (!active || distanceTo(player.getX(), player.getY(), player.getZ()) > OUT_OF_SIGHT || lost > LOST && foe == null && !knocked) {
            if (!placed(player, ideal, flying)) return;
        }
        previousX = x;
        previousY = y;
        previousZ = z;
        previousYaw = yaw;
        previousHeadYaw = headYaw;
        previousPitch = pitch;
        previousWalkAmount = walkAmount;
        double surface = surface();
        if (knocked) {
            // Native player order: move first, then gravity and drag. Navigation waits for landing.
            // Ice would carry it off for many blocks, so the ground is never smoother than slime.
            double drag = onGround ? Math.min(.8, world.getBlockState(BlockPos.containing(x, y - .01, z)).getBlock().getFriction()) * .91 : .91;
            move(vx, vy, vz);
            if (surface > y) { vx *= .8; vz *= .8; vy = vy * .8 - .02; }
            else { vx *= drag; vz *= drag; vy = (vy - .08) * .98; }
            if (--impactTicks <= 0 && (onGround || surface > y)) { knocked = false; moving = true; }
            swing();
            return;
        }
        var aim = foe == null ? player : foe;
        double toPlayer = Math.hypot(x - player.getX(), z - player.getZ());
        if (flying && foe == null) {
            hover(player, ideal);
            swing();
            look(player, toPlayer);
            return;
        }
        // It rests anywhere near the player instead of circling to a fixed spot.
        if (foe != null || toPlayer > distance + Math.abs(side) + 1.2 || toPlayer < .7 || Math.abs(player.getY() - y) > 1.6 && player.onGround()) moving = true;
        if (moving && (ticks % 5 == 0 || goal == null)) plan(aim, foe == null ? ideal : beside(player, foe), foe != null);
        if (search != null) {
            search.advance(160, System.nanoTime() + 900_000);
            if (search.isDone()) {
                var points = new ArrayList<Vec3>();
                for (BlockPos p : search.path()) points.add(centre(p));
                if (search.reachedGoal() && goal != null && !points.isEmpty()) points.set(points.size() - 1, goal);
                route = points;
                cursor = 0;
                search = null;
                shorten();
            }
        }
        while (cursor < route.size() && passed(cursor)) cursor++;
        boolean walking = moving && cursor < route.size();
        Vec3 target = walking ? route.get(cursor) : position();
        double dx = target.x - x, dz = target.z - z, length = Math.hypot(dx, dz);
        double left = goal == null ? 0 : distanceTo(goal.x, goal.y, goal.z);
        double velocity = 0;
        if (walking && length > 1e-4) {
            // Keeps up with any way of moving: a little faster than the player for as long as it is behind.
            double wanted = foe == null ? pace * 1.05 + Math.max(0, toPlayer - distance) * .06 : .3 + left * .02;
            velocity = Math.clamp(wanted, .12, Math.max(Math.clamp(toPlayer * .05, .36, .7), Math.min(1.1, pace * 1.6))) * speed;
            // No step past the last point, or it would turn around and come back.
            if (cursor == route.size() - 1) velocity = Math.min(velocity, Math.max(.03, length * .6));
        }
        double grip = onGround ? .5 : .3;
        vx += ((length < 1e-4 ? 0 : dx / length * velocity) - vx) * grip;
        vz += ((length < 1e-4 ? 0 : dz / length * velocity) - vz) * grip;
        for (CompanionFollower other : others) {
            if (other == this || !other.active || Math.abs(other.y - y) > 1.5) continue;
            double ox = x - other.x, oz = z - other.z, gap = Math.hypot(ox, oz);
            if (gap >= .8) continue;
            // Two companions on the exact same point still need a direction to part in.
            if (gap < .001) { ox = other.hashCode() < hashCode() ? 1 : -1; oz = 0; gap = 1; }
            double push = .09 * (1 - Math.min(gap, .8) / .8) + .02;
            vx += ox / gap * push;
            vz += oz / gap * push;
        }
        double rise = target.y - y;
        if (surface > y) vy = Math.clamp((surface - Math.min(.4, height * .5) - y) * .25, -.12, rise > .3 ? .3 : .16);
        else if (onGround && walking && (rise > STEP && length < 1.2 + velocity * 3 || blocked > 3)) { vy = .42; blocked = 0; }
        else vy = Math.max(-1.6, (vy - .08) * .98);
        // Out of the water it needs a push to get over the edge.
        if (surface > y && walking && rise > .3 && length < 1.3 && blocked > 0) vy = .3;
        double wishX = vx, wishZ = vz;
        move(vx, vy, vz);
        double moved = Math.hypot(x - previousX, z - previousZ);
        blocked = walking && moved < Math.hypot(wishX, wishZ) * .3 ? blocked + 1 : 0;
        if (moving && goal != null) {
            if (left < .5 || !walking && left < 1.2) {
                moving = false;
                lost = 0;
            } else {
                if (left < closest - .3) { closest = left; since = 0; }
                // Standing around, or walking to and fro without getting any closer.
                if (moved < .02 || ++since > 160) lost++;
                else lost = Math.max(0, lost - 1);
            }
        } else if (moving && player.onGround()) lost++;
        if (y < world.getMinY() - 16) active = false;
        if (moved > .03) yaw = angle(yaw, (float)Math.toDegrees(Math.atan2(-(x - previousX), z - previousZ)), 18);
        else yaw = angle(yaw, foe == null ? heading : facing(foe), foe == null ? 5 : 18);
        look(aim, Math.hypot(x - aim.getX(), z - aim.getZ()));
        swing();
    }

    private void swing() {
        double moved = Math.hypot(x - previousX, z - previousZ);
        walkAmount += (Math.min(1, (float)moved * 4) - walkAmount) * .4F;
        limbSwing += walkAmount * .75F;
    }

    private float facing(Entity at) { return (float)Math.toDegrees(Math.atan2(-(at.getX() - x), at.getZ() - z)); }

    private void look(Entity at, double flat) {
        headYaw = angle(headYaw, yaw + Math.clamp(Mth.wrapDegrees(facing(at) - yaw), -65, 65), 10);
        pitch += (Math.clamp((float)-Math.toDegrees(Math.atan2(at.getEyeY() - .2 - y - height * .85, Math.max(.4, flat))), -30, 30) - pitch) * .2F;
    }

    private void hover(Player player, Vec3 ideal) {
        forget();
        moving = true;
        double reach = Math.max(.35, pace * 1.5);
        var way = bounds().expandTowards(ideal.x - x, player.getY() - y, ideal.z - z);
        if (loaded(way) && collisions(way).isEmpty()) {
            vx += (Math.clamp((ideal.x - x) * .5, -reach, reach) - vx) * .4;
            vz += (Math.clamp((ideal.z - z) * .5, -reach, reach) - vz) * .4;
        } else lost++;
        vy = Math.clamp((player.getY() - y) * .25, -Math.max(.3, reach), Math.max(.3, reach));
        move(vx, vy, vz);
        double moved = Math.hypot(x - previousX, z - previousZ);
        yaw = angle(yaw, moved > .03 ? (float)Math.toDegrees(Math.atan2(-(x - previousX), z - previousZ)) : heading, moved > .03 ? 18 : 5);
    }

    /** Chooses where to stand and how to get there. */
    private void plan(Entity around, Vec3 ideal, boolean close) {
        terrain = new PathTerrain(world, half, height);
        BlockPos block = claimed = goal(around, ideal, close);
        if (block == null) return;
        Vec3 next = exact(block, ideal);
        boolean same = goal != null && goal.distanceToSqr(next) < .25 && cursor < route.size();
        if (goal == null || goal.distanceToSqr(next) > 1) { closest = Double.POSITIVE_INFINITY; since = 0; }
        goal = next;
        if (same && ticks - planned < 20 && blocked == 0) { shorten(); return; }
        planned = ticks;
        if (straight(position(), next)) {
            route = List.of(next);
            cursor = 0;
            search = null;
            return;
        }
        if (!onGround && surface() <= y) return;
        var start = terrain.grounded(BlockPos.containing(x, y + .05, z));
        if (start == null) start = nearest();
        if (start == null || search != null && block.equals(searchGoal)) return;
        search = new WalkPathfinder.Search(terrain, start, block, 20, 2400, 12, true, 3, true);
        searchGoal = block;
    }

    /** On an edge the block under the middle can be air, so one next to it carries. */
    private BlockPos nearest() {
        BlockPos best = null;
        double score = 2;
        for (int xx = -1; xx <= 1; xx++) for (int zz = -1; zz <= 1; zz++) {
            var p = terrain.grounded(BlockPos.containing(x, y + .05, z).offset(xx, 0, zz));
            if (p == null) continue;
            double value = centre(p).distanceToSqr(x, y, z);
            if (value < score) { score = value; best = p; }
        }
        return best;
    }

    private Vec3 centre(BlockPos p) { return new Vec3(p.getX() + .5, terrain.standingY(p), p.getZ() + .5); }

    /** The wanted point itself if it lies on the chosen block, away from the edges. */
    private Vec3 exact(BlockPos block, Vec3 ideal) {
        var at = centre(block);
        if (block.getX() != Mth.floor(ideal.x) || block.getZ() != Mth.floor(ideal.z)) return at;
        var point = new Vec3(Math.clamp(ideal.x, at.x - .2, at.x + .2), at.y, Math.clamp(ideal.z, at.z - .2, at.z + .2));
        return collisions(box(point.x, point.y, point.z)).isEmpty() ? point : at;
    }

    /** Leaves out corners of the route that it can walk past. */
    private void shorten() {
        if (terrain == null || search != null) return;
        for (int i = Math.min(route.size() - 1, cursor + 8); i > cursor; i--) if (straight(position(), route.get(i))) { cursor = i; return; }
    }

    private boolean passed(int index) {
        var point = route.get(index);
        double dx = point.x - x, dz = point.z - z;
        if (Math.abs(point.y - y) > .7) return false;
        boolean last = index == route.size() - 1;
        if (dx * dx + dz * dz < (last ? .01 : .09)) return true;
        if (last || dx * dx + dz * dz > 1) return false;
        var after = route.get(index + 1);
        return dx * (after.x - point.x) + dz * (after.z - point.z) < 0;
    }

    /** Whether nothing but steps lies between two points and there is ground all the way. */
    private boolean straight(Vec3 from, Vec3 to) {
        double dx = to.x - from.x, dz = to.z - from.z, length = Math.hypot(dx, dz), at = from.y;
        if (length > 14 || Math.abs(to.y - from.y) > 3) return false;
        int steps = Math.max(1, (int)Math.ceil(length / .4));
        for (int i = 1; i <= steps; i++) {
            double px = from.x + dx * i / steps, pz = from.z + dz * i / steps, best = Double.NaN;
            for (int up = 1; up >= -1; up--) {
                var p = BlockPos.containing(px, at + .05 + up, pz);
                if (!terrain.canStand(p)) continue;
                double top = terrain.standingY(p);
                if (Math.abs(top - at) <= STEP && (Double.isNaN(best) || Math.abs(top - at) < Math.abs(best - at))) best = top;
            }
            if (Double.isNaN(best) || !collisions(box(px, best, pz)).isEmpty() && !collisions(box(px, Math.max(best, at), pz)).isEmpty()) return false;
            at = best;
        }
        return Math.abs(at - to.y) < STEP;
    }

    /** Next to an opponent, out of the line in which the player looks at and hits it. */
    private Vec3 beside(Player player, Entity foe) {
        double dx = foe.getX() - player.getX(), dz = foe.getZ() - player.getZ(), length = Math.max(.01, Math.hypot(dx, dz)), reach = foe.getBbWidth() / 2 + half + .6;
        dx /= length;
        dz /= length;
        double side = (x - foe.getX()) * -dz + (z - foe.getZ()) * dx < 0 ? -1 : 1;
        return new Vec3(foe.getX() + (-dz * side * .95 + dx * .3) * reach, foe.getY(), foe.getZ() + (dx * side * .95 + dz * .3) * reach);
    }

    private BlockPos goal(Entity around, Vec3 ideal, boolean close) {
        var base = BlockPos.containing(ideal.x, ideal.y + .05, ideal.z);
        BlockPos best = null;
        double score = Double.POSITIVE_INFINITY;
        // Usually the same floor. Somebody on a pillar or in the air is waited for further down.
        for (int pass = 0; pass < 2 && best == null; pass++) {
            for (int xx = -2; xx <= 2; xx++) for (int zz = -2; zz <= 2; zz++) for (int yy = pass == 0 ? 1 : -3; yy >= (pass == 0 ? -2 : -14); yy--) {
                if (pass == 1 && Math.abs(xx) + Math.abs(zz) > 1) continue;
                var p = base.offset(xx, yy, zz);
                double px = p.getX() + .5, pz = p.getZ() + .5;
                double value = sq(px - ideal.x) + sq(pz - ideal.z);
                if (value >= score || sq(px - around.getX()) + sq(pz - around.getZ()) < (close ? .5 : .64) || taken(p) || !terrain.canStand(p)) continue;
                value += sq(terrain.standingY(p) - around.getY()) * 2;
                if (value < score && !visible(around, new Vec3(px, terrain.standingY(p) + height * .8, pz))) value += 6;
                if (value < score) { score = value; best = p; }
            }
        }
        return best;
    }

    /** Behind a wall may be a long way round. */
    private boolean visible(Entity from, Vec3 point) {
        return world.clip(new ClipContext(from.getEyePosition(), point, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, from)).getType() == HitResult.Type.MISS;
    }

    private boolean taken(BlockPos p) {
        for (CompanionFollower other : others) if (other != this && other.active && p.equals(other.claimed)) return true;
        return false;
    }

    /** Somebody built into it. The next free place above is enough. */
    private void free() {
        for (double up = .125; up <= 2; up += .125) if (collisions(box(x, y + up, z)).isEmpty()) {
            y += up;
            vy = 0;
            return;
        }
        active = false;
    }

    /** Brings it next to the player. False while there is no room for it. */
    private boolean placed(Player player, Vec3 ideal, boolean flying) {
        terrain = new PathTerrain(world, half, height);
        var p = goal(player, ideal, false);
        Vec3 at = p == null ? null : centre(p);
        if (flying || at == null && !active && player.onGround()) {
            // Flight has no ground nearby.
            var clear = box(ideal.x, player.getY(), ideal.z);
            at = loaded(clear) && collisions(clear).isEmpty() ? new Vec3(ideal.x, player.getY(), ideal.z) : at;
        }
        if (at == null) {
            // Nobody sees it anyway, and it comes back as soon as there is a place.
            lost = 0;
            if (!active || distanceTo(player.getX(), player.getY(), player.getZ()) > OUT_OF_SIGHT) { active = false; return false; }
            return true;
        }
        if (active) teleports++;
        forget();
        claimed = p;
        x = at.x;
        y = at.y;
        z = at.z;
        yaw = headYaw = heading;
        pitch = 0;
        vx = vy = vz = 0;
        knocked = moving = false;
        impactTicks = 0;
        active = true;
        return true;
    }

    private double distanceTo(double px, double py, double pz) { return Math.sqrt(sq(x - px) + sq(y - py) + sq(z - pz)); }

    /** The height of the water it is in, or below its feet if it is dry. */
    private double surface() {
        double top = Double.NEGATIVE_INFINITY;
        for (int up = 0; up <= 3; up++) {
            var pos = BlockPos.containing(x, y + up, z);
            if (!world.hasChunkAt(pos)) break;
            var fluid = world.getFluidState(pos);
            if (!fluid.is(FluidTags.WATER)) break;
            top = pos.getY() + fluid.getHeight(world, pos);
        }
        // Wading does not lift it.
        return top - y < Math.min(.4, height * .5) && onGround ? Double.NEGATIVE_INFINITY : top;
    }

    private AABB box(double x, double y, double z) { return new AABB(x - half, y + .00001, z - half, x + half, y + height, z + half); }

    private boolean loaded(AABB box) {
        for (double xx : new double[]{box.minX - 1, box.maxX + 1}) for (double zz : new double[]{box.minZ - 1, box.maxZ + 1})
            if (!world.hasChunkAt(BlockPos.containing(xx, box.minY, zz))) return false;
        return true;
    }

    private List<AABB> collisions(AABB box) {
        if (!loaded(box)) return List.of(box);
        List<AABB> result = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY - 1, box.minZ), BlockPos.containing(box.maxX, box.maxY, box.maxZ))) {
            var state = world.getBlockState(p);
            if (state.isAir()) continue;
            for (AABB shape : state.getCollisionShape(world, p).toAabbs()) {
                AABB block = shape.move(p);
                if (block.intersects(box)) result.add(block);
            }
        }
        return result;
    }

    private void move(double dx, double dy, double dz) {
        AABB start = box(x, y, z);
        if (!loaded(start.expandTowards(dx, dy, dz))) { vx = vy = vz = 0; return; }
        var blocks = collisions(start.expandTowards(dx, dy, dz));
        double yy = clip(blocks, start, dy, Direction.Axis.Y);
        AABB box = start.move(0, yy, 0);
        double xx = clip(blocks, box, dx, Direction.Axis.X);
        double zz = clip(blocks, box.move(xx, 0, 0), dz, Direction.Axis.Z);
        if ((xx != dx || zz != dz) && (onGround || dy < 0 && yy != dy)) {
            var steps = collisions(start.expandTowards(dx, STEP, dz));
            double up = clip(steps, start, STEP, Direction.Axis.Y);
            AABB raised = start.move(0, up, 0);
            double sx = clip(steps, raised, dx, Direction.Axis.X);
            raised = raised.move(sx, 0, 0);
            double sz = clip(steps, raised, dz, Direction.Axis.Z);
            raised = raised.move(0, 0, sz);
            double down = clip(steps, raised, -up, Direction.Axis.Y);
            if (sx * sx + sz * sz > xx * xx + zz * zz) { xx = sx; zz = sz; yy = up + down; }
        }
        x += xx;
        y += yy;
        z += zz;
        onGround = dy < 0 && yy != dy;
        if (yy != dy) vy = 0;
        if (xx != dx) vx = 0;
        if (zz != dz) vz = 0;
    }

    private static double clip(List<AABB> blocks, AABB body, double delta, Direction.Axis axis) {
        var a = axis == Direction.Axis.X ? Direction.Axis.Y : Direction.Axis.X;
        var b = axis == Direction.Axis.Z ? Direction.Axis.Y : Direction.Axis.Z;
        for (AABB block : blocks) {
            if (delta == 0) return 0;
            if (body.max(a) <= block.min(a) || body.min(a) >= block.max(a) || body.max(b) <= block.min(b) || body.min(b) >= block.max(b)) continue;
            if (delta > 0 && body.max(axis) <= block.min(axis)) delta = Math.min(delta, block.min(axis) - body.max(axis));
            else if (delta < 0 && body.min(axis) >= block.max(axis)) delta = Math.max(delta, block.max(axis) - body.min(axis));
        }
        return delta;
    }

    private static double sq(double v) { return v * v; }
    private static float angle(float a, float b, float speed) { return a + Math.clamp(Mth.wrapDegrees(b - a), -speed, speed); }
}
