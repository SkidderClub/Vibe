package dev.vibe.fabric.render;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.path.PathPlanner;
import dev.vibe.movement.WalkPathfinder;
import dev.vibe.fabric.module.PathSettings;
import dev.vibe.path.PathRoute;
import dev.vibe.fabric.companion.WorldWalkTerrain;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.GizmoProperties;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class PathOverlay {
    private static final PathSettings S = VibeFabric.MODULES.visuals.navigation;
    private LivingEntity target;
    private PathPlanner search;
    private PathRoute route = PathRoute.EMPTY;
    private Terrain terrain;
    private BlockPos start, goal;
    private long nextSearch, nextOptimize, started;
    private boolean complete;

    void clear() {
        target = null;
        terrain = null;
        search = null;
        route = PathRoute.EMPTY;
        nextSearch = nextOptimize = 0;
    }

    private LivingEntity select(Minecraft client) {
        var modules = VibeFabric.MODULES;
        var roles = modules.hypixel;
        boolean murderer = S.murderLines.isSelected(S.TO_MURDERER);
        boolean bows = S.murderLines.isSelected(S.TO_BOW_HOLDERS);
        boolean murder = roles.usesMurderMysteryPathTargets(murderer, bows);
        double best = S.range.getDouble() * S.range.getDouble();
        if (!murder && S.targetMode.is("Combat Target")) {
            var enemy = modules.combat.currentTarget();
            return enemy != null && enemy.isAlive() && enemy.distanceToSqr(client.player) <= best ? enemy : null;
        }
        LivingEntity nearest = null;
        for (var entity : client.level.entitiesForRendering()) {
            if (!(entity instanceof LivingEntity living) || living == client.player || !living.isAlive()) continue;
            double distance = living.distanceToSqr(client.player);
            if (distance > S.range.getDouble() * S.range.getDouble()) continue;
            if (murder) {
                if (!(living instanceof Player p) || !roles.isMurderMysteryPathTarget(p, murderer, bows)) continue;
            } else if (!S.targetMode.is("Nearest Target")) {
                if (!(living instanceof Player p)) continue;
                if (S.targetMode.is("Priority Target") && !VibeFabric.TARGETS.isPriority(p.getGameProfile().name())) continue;
            }
            if (!modules.targets.canTarget(living)) continue;
            if (living == target) distance *= .85;
            if (distance <= best) {
                best = distance;
                nearest = living;
            }
        }
        return nearest;
    }

    void tick(Minecraft client) {
        if (!VibeFabric.MODULES.visuals.path.active()) { clear(); return; }
        var chosen = select(client);
        if (target != chosen) { clear(); target = chosen; }
        if (target == null) return;
        long now = System.nanoTime();
        var feet = client.player.blockPosition();
        var destination = target.blockPosition();
        if (search != null && (start.distSqr(feet) > 16 || goal.distSqr(destination) > 9)) search = null;
        if (search == null) {
            if (now < nextSearch) return;
            terrain = new Terrain(new WorldWalkTerrain(client.level, client.player, true));
            start = terrain.ground(feet);
            goal = terrain.ground(destination);
            if (start == null || goal == null) { route = PathRoute.EMPTY; return; }
            boolean optimize = now >= nextOptimize;
            if (optimize) nextOptimize = now + S.optimizeInterval.getInt() * 1_000_000L;
            search = new PathPlanner(terrain, start, goal, S.range.getInt(), S.searchBudget.getInt(), 24,
                    S.jumps.isEnabled(), S.drop.getInt(), S.diagonals.isEnabled(),
                    S.reuse.isEnabled() ? route.nodes : null, optimize, S.stability.getDouble() / 100);
            started = now;
        }
        search.advance(S.nodesPerTick.getInt(), System.nanoTime() + (long)(S.timeBudget.getDouble() * 1e6));
        if (search.isDone() || now - started >= 1_000_000_000L) {
            route = PathRoute.build(start, search.path(), terrain.world, search.reachedGoal());
            complete = route.complete;
            search = null;
            nextSearch = now + S.updateInterval.getInt() * 1_000_000L;
        }
    }

    private record Terrain(WorldWalkTerrain world) implements WalkPathfinder.Terrain {
        BlockPos ground(BlockPos pos) {
            for (int i = 0; i <= 4; i++) if (canStand(pos.below(i))) return pos.below(i);
            return null;
        }
        public boolean isSwimming(BlockPos pos) { return world.isSwimming(pos); }
        public boolean canStand(BlockPos pos) { return world.canStand(pos); }
        public boolean canMove(BlockPos from, BlockPos to) { return world.canMove(from, to); }
    }

    private static void layer(GizmoProperties line) {
        if (S.throughWalls.isEnabled()) line.setAlwaysOnTop();
    }

    void draw() {
        if (target == null || route.points.size() < 2 || !complete && !S.partial.isEnabled()) return;
        var team = target.getTeam();
        int rgb = team == null ? 0 : team.getColor().map(color -> color.rgb()).orElse(0);
        int color = complete ? S.color.resolve(rgb, target.hurtTime > 0) : S.partialColor.getArgb();
        int end = complete && S.gradient.isEnabled() ? S.endColor.resolve(rgb, target.hurtTime > 0) : color;
        double dash = S.dashLength.getDouble(), distance = 0;
        float width = S.lineWidth.getFloat();
        Vec3 previous = null;
        for (int i = 0; i < route.points.size(); i++) {
            Vec3 point = route.points.get(i).add(0, S.heightOffset.getDouble(), 0);
            if (previous != null) {
                double length = previous.distanceTo(point);
                int ink = VisualWorld.blend(color, end, (i - 1f) / Math.max(1, route.points.size() - 2));
                if (S.lineStyle.is("Solid")) layer(Gizmos.line(previous, point, ink, width));
                else {
                    for (double offset = -(distance % (2 * dash)); offset < length; offset += 2 * dash) {
                        if (offset + dash <= 0) continue;
                        layer(Gizmos.line(previous.lerp(point, Math.max(0, offset / length)),
                                previous.lerp(point, Math.min(1, (offset + dash) / length)), ink, width));
                    }
                }
                distance += length;
            }
            previous = point;
        }
        if (S.endpoint.isEnabled()) {
            double r = S.endpointSize.getDouble();
            layer(Gizmos.cuboid(new AABB(previous.add(-r, 0, -r),
                    previous.add(r, S.endpointStyle.is("Box") ? 2 * r : .002, r)), GizmoStyle.stroke(end, width)));
        }
    }
}
