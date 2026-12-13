package dev.vibe.fabric.render;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.mixin.DestroyProgressAccess;
import dev.vibe.fabric.module.VisualModules;
import dev.vibe.fabric.module.BlockPalette;
import dev.vibe.fabric.module.VisualModules.Paint;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gizmos.GizmoProperties;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.TextGizmo;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class VisualWorld {
    private static final VisualModules OPTIONS = VibeFabric.MODULES.visuals;
    private static final int TRAIL_LIMIT = 48;
    private final NearbyShapes shapes = new NearbyShapes();
    private final BlockPalette palette = new BlockPalette();
    private final LinkedHashMap<BlockPos, Change> changes = new LinkedHashMap<>();
    private final Map<Integer, ArrayDeque<Vec3>> trails = new HashMap<>();
    private final Map<Integer, TntPrediction> detonations = new HashMap<>();
    private ClientLevel world;
    private List<BlockPos> beds = List.of();
    private int bedRefresh, pathRefresh;
    private List<Vec3> route = List.of(), movement = List.of(), projectile = List.of();

    public void tick(Minecraft client) {
        if (world != client.level) {
            world = client.level;
            shapes.clear();
            trails.clear();
            changes.clear();
            detonations.clear();
            route = movement = projectile = List.of();
            beds = List.of();
            bedRefresh = pathRefresh = 0;
        }
        if (world == null || client.player == null) return;
        shapes.tick(world, client.player.blockPosition(), OPTIONS);
        changes.values().removeIf(change -> millis() - change.time > OPTIONS.changeLife.number());
        if (!OPTIONS.bedEsp.module.active()) {
            bedRefresh = 0;
            beds = List.of();
        } else if (bedRefresh-- <= 0) {
            beds = beds(world, client.player.blockPosition());
            bedRefresh = 24;
        }
        if (OPTIONS.tntEsp.active() || OPTIONS.trajectories.active() && OPTIONS.trajectoryTrails.on()) trackEntities(client);
        else {
            trails.clear();
            detonations.clear();
        }
        projectile = OPTIONS.trajectories.active() && OPTIONS.trajectoryHeld.on() ? simulateProjectile(client.player) : List.of();
        movement = OPTIONS.movementPredictor.active() ? simulatePlayer(client) : List.of();
        if (OPTIONS.path.active()) {
            if (pathRefresh-- <= 0) {
                Player target = nearestPlayer(client, OPTIONS.pathRange.number());
                route = target == null ? List.of() : VisualRoute.find(world, client.player, target.blockPosition(),
                        OPTIONS.pathRange.number(), OPTIONS.pathPartial.on());
                pathRefresh = 5;
            }
        } else {
            route = List.of();
            pathRefresh = 0;
        }
    }

    private void trackEntities(Minecraft client) {
        var seenTrails = new java.util.HashSet<Integer>();
        var seenTnt = new java.util.HashSet<Integer>();
        for (Entity entity : world.entitiesForRendering()) {
            if (!entity.isAlive() || entity.distanceToSqr(client.player) > 96 * 96) continue;
            if (entity instanceof Projectile && OPTIONS.trajectories.active() && OPTIONS.trajectoryTrails.on() && seenTrails.size() < 32) {
                seenTrails.add(entity.getId());
                var trail = trails.computeIfAbsent(entity.getId(), id -> new ArrayDeque<>());
                if (trail.isEmpty() || trail.getLast().distanceToSqr(entity.position()) > .001) trail.addLast(entity.position());
                while (trail.size() > TRAIL_LIMIT) trail.removeFirst();
            }
            if (entity instanceof PrimedTnt tnt && OPTIONS.tntEsp.active() && seenTnt.size() < 32) {
                seenTnt.add(tnt.getId());
                var current = detonations.get(tnt.getId());
                if (current == null || (current.sampleFuse - tnt.getFuse()) >= 4
                        || tnt.getFuse() > current.sampleFuse || current.predicted != OPTIONS.tntPredict.on()) {
                    Vec3 position = OPTIONS.tntPredict.on() ? predictTnt(tnt) : tnt.position();
                    current = new TntPrediction(position, tnt.getFuse(), tnt.getFuse(), OPTIONS.tntPredict.on());
                }
                detonations.put(tnt.getId(), new TntPrediction(current.predicted ? current.position : tnt.position(),
                        tnt.getFuse(), current.sampleFuse, current.predicted));
            }
        }
        trails.keySet().retainAll(seenTrails);
        detonations.keySet().retainAll(seenTnt);
    }

    public void changed(ClientLevel level, BlockPos pos, BlockState before, BlockState after) {
        if (world != level || before == after || before.getBlock() == after.getBlock()) return;
        var client = Minecraft.getInstance();
        if (client.player == null || pos.distSqr(client.player.blockPosition()) > 42 * 42) return;
        if (OPTIONS.blockChange.active()) {
            changes.remove(pos);
            changes.put(pos.immutable(), new Change(millis(), !after.isAir()));
            while (changes.size() > 144) changes.pollFirstEntry();
        }
        if (OPTIONS.blockDebris.active() && after.isAir() && !before.isAir() && !before.getCollisionShape(level, pos).isEmpty()) {
            var particle = new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, before);
            var random = level.getRandom();
            for (int i = 0; i < OPTIONS.debrisCount.number(); i++) {
                double x = pos.getX() + .2 + random.nextDouble() * .6, y = pos.getY() + .24 + random.nextDouble() * .5;
                double z = pos.getZ() + .2 + random.nextDouble() * .6;
                level.addParticle(particle, x, y, z, (random.nextDouble() - .5) * .55, .1 + random.nextDouble() * .24,
                        (random.nextDouble() - .5) * .55);
            }
        }
    }

    public void submit(LevelSubmitContext context) {
        var client = Minecraft.getInstance();
        if (client.player == null || client.level == null || world != client.level) return;
        if (!(OPTIONS.blockOverlay.module.active() || OPTIONS.bedEsp.module.active() || OPTIONS.blocks.active()
                || OPTIONS.collisions.active() || OPTIONS.blockChange.active() || OPTIONS.tntEsp.active()
                || OPTIONS.targetEsp.active() || OPTIONS.trajectories.active() || OPTIONS.movementPredictor.active()
                || OPTIONS.path.active() || OPTIONS.breakProgress.active())) return;
        try (var collector = context.levelRenderer().collectPerFrameRenderThreadGizmos()) {
            if (OPTIONS.blockOverlay.module.active() && client.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK)
                BlockOverlay.draw(client, hit.getBlockPos(), OPTIONS.blockOverlay);
            if (OPTIONS.bedEsp.module.active()) for (BlockPos pos : beds) {
                if (world.getBlockState(pos).getBlock() instanceof BedBlock) blockShape(pos, OPTIONS.bedEsp);
            }
            if (OPTIONS.blocks.active()) {
                var rules = palette.rules(OPTIONS.blockStyles.value());
                for (var shape : shapes.blocks()) {
                    var rule = rules.get(shape.id());
                    int color = OPTIONS.blockNatural.on() && shape.color() != 0 ? 0xff000000 | shape.color() : OPTIONS.blockEsp.color(0);
                    var style = rule == null ? style(OPTIONS.blockEsp, color)
                            : GizmoStyle.strokeAndFill(rule.strokeColor(shape.color()), rule.width(), rule.fillColor(shape.color()));
                    draw(Gizmos.cuboid(shape.bounds(), style), OPTIONS.blockEsp);
                }
            }
            if (OPTIONS.collisions.active()) {
                double range = OPTIONS.collisionRange.number();
                for (var shape : shapes.collision()) {
                    double distance = Math.sqrt(shape.bounds().getCenter().distanceToSqr(client.player.position()));
                    if (distance > range + 2) continue;
                    float a = OPTIONS.collisionFade.on() ? (float)Math.clamp(1.25 - distance / (range + 2), .1, 1) : 1f;
                    int color = alpha(OPTIONS.collision.color(distance / 100), a);
                    if (OPTIONS.collisionMinimal.on()) minimal(shape, color);
                    else draw(Gizmos.cuboid(shape.bounds(), style(OPTIONS.collision, color)), OPTIONS.collision);
                }
            }
            if (OPTIONS.blockChange.active()) for (var entry : changes.entrySet()) {
                var state = entry.getValue();
                float a = Math.clamp(1 - (millis() - state.time) / (float)OPTIONS.changeLife.number(), 0, 1);
                int color = alpha(state.placed ? OPTIONS.change.color(0) : 0xffff6789, a);
                draw(Gizmos.cuboid(entry.getKey(), style(OPTIONS.change, color)), OPTIONS.change);
            }
            if (OPTIONS.tntEsp.active()) for (TntPrediction tnt : detonations.values()) renderTnt(tnt);
            if (OPTIONS.targetEsp.active()) for (Player player : world.players()) {
                if (player != client.player && player.isAlive() && VibeFabric.HUD.recentTarget(player)) {
                    var partial = context.levelState().cameraRenderState.cameraEntityPartialTicks;
                    renderTarget(player, partial);
                    break;
                }
            }
            if (OPTIONS.breakProgress.active() && client.gameMode != null && client.gameMode.isDestroying()
                    && client.hitResult instanceof BlockHitResult hit) {
                float value = ((DestroyProgressAccess)client.gameMode).vibe$progress();
                if (value > 0) Gizmos.billboardText(Math.round(value * 100) + "%", Vec3.atCenterOf(hit.getBlockPos()).add(0, .68, 0),
                        TextGizmo.Style.forColor(VisualModules.tint(OPTIONS.breakColor.value())));
            }
            if (OPTIONS.trajectories.active()) {
                for (var points : trails.values()) polyline(points, OPTIONS.trajectory, false);
                polyline(projectile, OPTIONS.trajectory, true);
            }
            if (OPTIONS.movementPredictor.active()) polyline(movement, OPTIONS.prediction, true);
            if (OPTIONS.path.active()) polyline(route, OPTIONS.route, true);
        }
    }

    private static void minimal(NearbyShapes.Shape sample, int color) {
        AABB box = sample.bounds().inflate(.001);
        double x0 = box.minX, x1 = box.maxX, y0 = box.minY, y1 = box.maxY, z0 = box.minZ, z1 = box.maxZ;
        Paint options = OPTIONS.collision;
        boolean w = sample.exposed(Direction.WEST), e = sample.exposed(Direction.EAST);
        boolean n = sample.exposed(Direction.NORTH), s = sample.exposed(Direction.SOUTH);
        boolean u = sample.exposed(Direction.UP), d = sample.exposed(Direction.DOWN);
        if (w && n) edge(x0, y0, z0, x0, y1, z0, options, color);
        if (w && s) edge(x0, y0, z1, x0, y1, z1, options, color);
        if (e && n) edge(x1, y0, z0, x1, y1, z0, options, color);
        if (e && s) edge(x1, y0, z1, x1, y1, z1, options, color);
        if (u && w) edge(x0, y1, z0, x0, y1, z1, options, color);
        if (u && e) edge(x1, y1, z0, x1, y1, z1, options, color);
        if (u && n) edge(x0, y1, z0, x1, y1, z0, options, color);
        if (u && s) edge(x0, y1, z1, x1, y1, z1, options, color);
        if (d && w) edge(x0, y0, z0, x0, y0, z1, options, color);
        if (d && e) edge(x1, y0, z0, x1, y0, z1, options, color);
        if (d && n) edge(x0, y0, z0, x1, y0, z0, options, color);
        if (d && s) edge(x0, y0, z1, x1, y0, z1, options, color);
    }

    private static void edge(double x, double y, double z, double xx, double yy, double zz, Paint p, int color) {
        draw(Gizmos.line(new Vec3(x, y, z), new Vec3(xx, yy, zz), color, p.width.number()), p);
    }

    private void blockShape(BlockPos pos, Paint paint) {
        var shape = world.getBlockState(pos).getShape(world, pos);
        for (AABB box : shape.toAabbs()) draw(Gizmos.cuboid(box.move(pos).inflate(.002), style(paint, paint.color(0))), paint);
    }

    private static void renderTarget(Player target, float partial) {
        var p = OPTIONS.targeting;
        Vec3 at = target.getPosition(partial);
        float radius = target.getBbWidth() * .75f;
        int color = p.color(0);
        switch (OPTIONS.targetStyle.value()) {
            case "Box" -> draw(Gizmos.cuboid(target.getBoundingBox().move(at.subtract(target.position())), style(p, color)), p);
            case "Diablo" -> {
                double wave = .5 + .5 * Math.sin(millis() / 360.0);
                draw(Gizmos.circle(at.add(0, wave * target.getBbHeight(), 0), radius + .07f, style(p, color)), p);
                draw(Gizmos.circle(at.add(0, wave * target.getBbHeight() - .06, 0), radius + .1f, GizmoStyle.stroke(alpha(color, .45f), 1)), p);
            }
            default -> draw(Gizmos.circle(at.add(0, .06, 0), radius + .1f, style(p, color)), p);
        }
    }

    private static void renderTnt(TntPrediction tnt) {
        Paint p = OPTIONS.tnt;
        Vec3 center = tnt.position.add(0, .05, 0);
        float radius = OPTIONS.tntRadius.number();
        int color = tnt.fuse <= 20 ? 0xffff583d : p.color(0);
        for (int ring = 1; ring <= 4; ring++) {
            float ratio = ring / 4f;
            int tint = alpha(color, ring == 4 ? .8f : .28f);
            draw(Gizmos.circle(center, radius * ratio, GizmoStyle.stroke(tint, ring == 4 ? p.width.number() : 1)), p);
        }
        for (int i = 0; i < 12; i++) {
            double theta = Math.PI * i / 6;
            Vec3 edge = center.add(Math.cos(theta) * radius, 0, Math.sin(theta) * radius);
            draw(Gizmos.line(center, edge, alpha(color, .20f), 1), p);
        }
        draw(Gizmos.circle(center.add(0, 1.15, 0), radius * .95f, GizmoStyle.stroke(alpha(color, .3f), 1)), p);
        draw(Gizmos.billboardText(String.format(java.util.Locale.ROOT, "%.1fs", Math.max(0, tnt.fuse) / 20f),
                center.add(0, .8, 0), TextGizmo.Style.forColor(color)), p);
    }

    private Vec3 predictTnt(PrimedTnt tnt) {
        Vec3 pos = tnt.position(), velocity = tnt.getDeltaMovement();
        AABB bounds = tnt.getBoundingBox();
        for (int i = 0; i < Math.min(100, tnt.getFuse()); i++) {
            velocity = velocity.add(0, -.04, 0);
            Vec3 allowed = Entity.collideBoundingBox(tnt, velocity, bounds, world, List.of());
            boolean ground = velocity.y < 0 && velocity.y != allowed.y;
            pos = pos.add(allowed);
            bounds = bounds.move(allowed);
            velocity = ground ? velocity.multiply(.686, -.49, .686) : velocity.scale(.98);
            if (ground && velocity.lengthSqr() < .003) break;
        }
        return pos;
    }

    private List<Vec3> simulateProjectile(Player player) {
        var stack = player.getMainHandItem();
        double speed, gravity;
        if (stack.is(Items.BOW)) {
            if (!player.isUsingItem()) return List.of();
            float t = Math.min(1f, player.getTicksUsingItem() / 20f);
            speed = Math.min(1f, (t * t + 2 * t) / 3) * 3;
            if (speed < .3) return List.of();
            gravity = .05;
        } else if (stack.is(Items.SNOWBALL) || stack.is(Items.EGG) || stack.is(Items.ENDER_PEARL)) {
            speed = 1.5;
            gravity = .03;
        } else if (stack.is(Items.TRIDENT) || stack.is(Items.CROSSBOW)) {
            speed = stack.is(Items.TRIDENT) ? 2.5 : 3.15;
            gravity = .05;
        } else return List.of();
        Vec3 pos = player.getEyePosition().add(0, -.1, 0), velocity = player.getLookAngle().scale(speed);
        List<Vec3> points = new ArrayList<>();
        points.add(pos);
        for (int i = 0; i < OPTIONS.trajectorySteps.number(); i++) {
            Vec3 next = pos.add(velocity);
            var hit = world.clip(new ClipContext(pos, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            points.add(hit.getLocation());
            if (hit.getType() != HitResult.Type.MISS || !loaded(next)) break;
            pos = next;
            velocity = velocity.scale(.99).add(0, -gravity, 0);
        }
        return List.copyOf(points);
    }

    private List<Vec3> simulatePlayer(Minecraft client) {
        var player = client.player;
        var input = player.input.getMoveVector();
        boolean jump = client.options.keyJump.isDown(), sprint = player.isSprinting();
        boolean water = player.isInWater(), ground = player.onGround();
        Vec3 pos = player.position(), velocity = player.getDeltaMovement();
        AABB bounds = player.getBoundingBox();
        double yaw = Math.toRadians(player.getYRot());
        Vec3 wish = new Vec3(input.x * Math.cos(yaw) - input.y * Math.sin(yaw), 0,
                input.y * Math.cos(yaw) + input.x * Math.sin(yaw));
        List<Vec3> points = new ArrayList<>();
        points.add(pos.add(0, .045, 0));
        for (int i = 0; i < OPTIONS.predictTicks.number(); i++) {
            double accel = water ? .025 : ground ? sprint ? .13 : .1 : .023;
            velocity = velocity.add(wish.scale(accel));
            if (jump && ground && !water) velocity = new Vec3(velocity.x, .42, velocity.z);
            if (jump && water) velocity = velocity.add(0, .04, 0);
            Vec3 allowed = Entity.collideBoundingBox(player, velocity, bounds, world, List.of());
            ground = velocity.y < 0 && allowed.y != velocity.y;
            pos = pos.add(allowed);
            bounds = bounds.move(allowed);
            points.add(pos.add(0, .045, 0));
            if (pos.y < world.getMinY() || !loaded(pos)) break;
            double drag = water ? .8 : ground ? .546 : .91;
            double vertical = allowed.y == velocity.y ? velocity.y : 0;
            velocity = new Vec3(allowed.x * drag, (vertical - (water ? .02 : .08)) * .98, allowed.z * drag);
        }
        return List.copyOf(points);
    }

    private boolean loaded(Vec3 pos) {
        var block = BlockPos.containing(pos);
        return world.getChunkSource().getChunk(block.getX() >> 4, block.getZ() >> 4, ChunkStatus.FULL, false) != null;
    }

    private static List<BlockPos> beds(ClientLevel world, BlockPos center) {
        List<BlockPos> beds = new ArrayList<>();
        int cx = center.getX() >> 4, cz = center.getZ() >> 4;
        for (int x = cx - 4; x <= cx + 4; x++) for (int z = cz - 4; z <= cz + 4; z++) {
            var chunk = world.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false);
            if (chunk != null) chunk.findBlocks(state -> state.getBlock() instanceof BedBlock, (pos, state) -> {
                if (pos.distSqr(center) < 70 * 70) beds.add(pos.immutable());
            });
        }
        return List.copyOf(beds);
    }

    private static Player nearestPlayer(Minecraft client, int max) {
        Player nearest = null;
        double distance = max * max;
        var hypixel = VibeFabric.MODULES.hypixel;
        boolean murderer = OPTIONS.pathMurderLines.selected("To murderer");
        boolean bowHolders = OPTIONS.pathMurderLines.selected("To bow holders as murderer");
        boolean useMurderRoles = hypixel.usesMurderMysteryPathTargets(murderer, bowHolders);
        for (Player p : client.level.players()) if (p != client.player && p.isAlive() && !p.isSpectator()) {
            if (useMurderRoles && !hypixel.isMurderMysteryPathTarget(p, murderer, bowHolders)) continue;
            double candidate = p.distanceToSqr(client.player);
            if (candidate < distance) { distance = candidate; nearest = p; }
        }
        return nearest;
    }

    private static void polyline(Iterable<Vec3> points, Paint paint, boolean end) {
        Vec3 prior = null;
        int i = 0;
        for (Vec3 current : points) {
            if (prior != null) draw(Gizmos.line(prior, current, paint.color(i++ * .018), paint.width.number()), paint);
            prior = current;
        }
        if (end && prior != null) draw(Gizmos.point(prior, paint.color(i * .018), 3f), paint);
    }

    static GizmoStyle style(Paint paint, int color) {
        int fill = alpha(color, paint.opacity.number() / 100f);
        return switch (paint.style.value()) {
            case "Fill" -> GizmoStyle.fill(fill);
            case "Both" -> GizmoStyle.strokeAndFill(color, paint.width.number(), fill);
            default -> GizmoStyle.stroke(color, paint.width.number());
        };
    }

    static int blend(int first, int second, float amount) {
        int result = 0;
        for (int shift = 0; shift <= 24; shift += 8) {
            int a = first >>> shift & 255, b = second >>> shift & 255;
            result |= (int)(a + (b - a) * amount) << shift;
        }
        return result;
    }

    static int alpha(int c, float a) { return Math.round((c >>> 24) * Math.clamp(a, 0f, 1f)) << 24 | c & 0x00ffffff; }

    private static void draw(GizmoProperties properties, Paint paint) {
        if (paint.throughWalls.on()) properties.setAlwaysOnTop();
    }

    private static long millis() { return System.nanoTime() / 1_000_000L; }
    private record Change(long time, boolean placed) { }
    private record TntPrediction(Vec3 position, int fuse, int sampleFuse, boolean predicted) { }
}
