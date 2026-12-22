package dev.vibe.fabric.render;

import dev.vibe.fabric.VibeFabric;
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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class VisualWorld {
    private static final VisualModules OPTIONS = VibeFabric.MODULES.visuals;
    private static final int TRAIL_LIMIT = 80;
    private final NearbyShapes shapes = new NearbyShapes();
    private final BaseFinder baseFinder = new BaseFinder(VibeFabric.MODULES.baseFinder);
    BaseFinder baseFinder() { return baseFinder; }
    private final BlockPalette palette = new BlockPalette();
    private final LinkedHashMap<BlockPos, Change> changes = new LinkedHashMap<>();
    private final Map<Integer, ArrayDeque<Vec3>> trails = new HashMap<>();
    private final Map<Integer, TntPrediction> detonations = new HashMap<>();
    private ClientLevel world;
    private final BedOverlay beds = new BedOverlay();
    private final PathOverlay path = new PathOverlay();
    private final BlockDebris debris = new BlockDebris();
    private List<Vec3> movement = List.of();
    private final TrajectoryOverlay projectile = new TrajectoryOverlay();

    public void tick(Minecraft client) {
        if (world != client.level) {
            world = client.level;
            shapes.clear();
            trails.clear();
            changes.clear();
            detonations.clear();
            movement = List.of();
            beds.clear();
            path.clear();
            debris.clear();
        }
        baseFinder.tick(client);
        if (world == null || client.player == null) return;
        shapes.tick(world, client.player.blockPosition(), OPTIONS);
        changes.values().removeIf(change -> millis() - change.time > OPTIONS.changeLife.number());
        beds.tick(client);
        if (OPTIONS.tntEsp.active() || OPTIONS.trajectories.active() && OPTIONS.trajectory.entityTrail.isEnabled()) trackEntities(client);
        else {
            trails.clear();
            detonations.clear();
        }
        movement = OPTIONS.movementPredictor.active() ? simulatePlayer(client) : List.of();
        path.tick(client);
        debris.tick(world);
    }

    private void trackEntities(Minecraft client) {
        var seenTrails = new java.util.HashSet<Integer>();
        var seenTnt = new java.util.HashSet<Integer>();
        for (Entity entity : world.entitiesForRendering()) {
            if (!entity.isAlive() || entity.distanceToSqr(client.player) > 96 * 96) continue;
            if (entity instanceof Projectile && OPTIONS.trajectories.active() && OPTIONS.trajectory.entityTrail.isEnabled() && seenTrails.size() < 32) {
                seenTrails.add(entity.getId());
                var trail = trails.computeIfAbsent(entity.getId(), id -> new ArrayDeque<>());
                if (trail.isEmpty() || trail.getLast().distanceToSqr(entity.getBoundingBox().getCenter()) > .001) trail.addLast(entity.getBoundingBox().getCenter());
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
        if (world != level || before == after) return;
        beds.changed(pos, before, after);
        if (before.getBlock() == after.getBlock()) return;
        baseFinder.changed(level, pos, before, after);
        var client = Minecraft.getInstance();
        if (client.player == null || pos.distSqr(client.player.blockPosition()) > 42 * 42) return;
        if (OPTIONS.blockChange.active()) {
            changes.remove(pos);
            changes.put(pos.immutable(), new Change(millis(), !after.isAir()));
            while (changes.size() > 144) changes.pollFirstEntry();
        }
    }

    public boolean destroy(ClientLevel level, BlockPos pos, BlockState state) {
        var player = Minecraft.getInstance().player;
        return world == level && OPTIONS.blockDebris.active() && player != null && !state.isAir()
                && !(state.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock)
                && player.distanceToSqr(Vec3.atCenterOf(pos)) <= 1024 && debris.queue(pos, state);
    }

    public void submit(LevelSubmitContext context) {
        var client = Minecraft.getInstance();
        if (client.player == null || client.level == null || world != client.level) return;
        var defender = VibeFabric.MODULES.world.bed;
        var scaffold = VibeFabric.MODULES.world.scaffoldAndBlockIn.preview();
        if (!(scaffold != null || OPTIONS.blockOverlay.module.active() || OPTIONS.bedEsp.module.active() || defender.bedDefender.active() || OPTIONS.blocks.active()
                || OPTIONS.collisions.active() || OPTIONS.blockChange.active() || OPTIONS.tntEsp.active()
                || OPTIONS.targetEsp.active() || OPTIONS.trajectories.active() || OPTIONS.movementPredictor.active()
                || OPTIONS.blockDebris.active() || OPTIONS.path.active() || OPTIONS.breakProgress.active()
                || VibeFabric.MODULES.baseFinder.module.active() || VibeFabric.MODULES.builder.module.active())) return;
        try (var collector = context.levelRenderer().collectPerFrameRenderThreadGizmos()) {
            if (scaffold != null) scaffold.draw(context.levelState().cameraRenderState.pos);
            if (OPTIONS.blockOverlay.module.active() && client.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK)
                BlockOverlay.draw(client, hit.getBlockPos(), OPTIONS.blockOverlay);
            if (OPTIONS.bedEsp.module.active()) beds.draw(client);
            baseFinder.draw(client);
            VibeFabric.MODULES.builder.render(client);
            if (defender.bedDefender.active()) BedDefensePreview.world(context, defender.defensePreview(client.level));
            if (OPTIONS.blocks.active()) {
                var rules = palette.rules(OPTIONS.blockStyles.value());
                var paint = OPTIONS.blockEsp;
                var defaults = BlockPalette.defaults(paint);
                var camera = client.gameRenderer.mainCamera();
                Vec3 origin = camera.position().add(new Vec3(new org.joml.Vector3f(0, 0, -0.15f).rotate(camera.rotation())));
                boolean exposedOnly = OPTIONS.blockExposed.on();
                for (var shape : shapes.blocks()) {
                    if (exposedOnly && !NearbyShapes.exposedToAir(world, shape.pos())) continue;
                    var rule = rules.getOrDefault(shape.id(), defaults);
                    int base = OPTIONS.blockNatural.on() ? BlockPalette.natural(shape.id(), shape.color()) : paint.color(0);
                    var edge = rule.outline();
                    var fill = rule.fill();
                    if (edge.enabled() || fill.enabled()) {
                        var style = !edge.enabled() ? GizmoStyle.fill(fill.argb(base))
                                : !fill.enabled() ? GizmoStyle.stroke(edge.argb(base), rule.width())
                                : GizmoStyle.strokeAndFill(edge.argb(base), rule.width(), fill.argb(base));
                        draw(Gizmos.cuboid(shape.bounds(), style), paint);
                    }
                    if (rule.tracer().enabled() && shape.center() != null)
                        draw(Gizmos.line(origin, shape.center(), rule.tracer().argb(base), rule.width()), paint);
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
            if (OPTIONS.targetEsp.active()) TargetEspRenderer.draw(client, context.levelState().cameraRenderState.cameraEntityPartialTicks);
            if (OPTIONS.breakProgress.active()) mining(client);
            if (OPTIONS.trajectories.active()) projectile.draw(client, trails.values(),
                    context.levelState().cameraRenderState.cameraEntityPartialTicks);
            if (OPTIONS.movementPredictor.active()) polyline(movement, OPTIONS.prediction, true);
            if (OPTIONS.path.active()) path.draw();
            if (OPTIONS.blockDebris.active()) debris.draw(context);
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

    private void mining(Minecraft client) {
        var attempt = MiningVisuals.active(client);
        if (attempt == null || attempt.progress() <= 0) return;
        var settings = OPTIONS.breaking;
        var pos = attempt.pos();
        float value = attempt.progress();
        boolean bed = VibeFabric.MODULES.world.bed.breakProgress(client) >= 0;
        if (!(bed ? settings.showBedAura : settings.showManual).isEnabled()) return;
        String label = switch (settings.mode.getValue()) {
            case "Decimal" -> Double.toString(Math.round(value * 100) / 100d);
            case "Second" -> {
                float strength = world.getBlockState(pos).getDestroyProgress(client.player, world, pos);
                double seconds = strength > 0 ? Math.round((1 - value) / strength / 2) / 10d : 0;
                yield seconds == 0 ? "0" : seconds + "s";
            }
            default -> (int)(100 * value) + "%";
        };
        int color = settings.fadeIn.isEnabled() ? (Math.clamp((int)(255 * value), 10, 255) << 24) | 0xffffff : -1;
        // The gizmo renderer divides its scale by 16 before drawing the font.
        float scale = 16 * .02266667f * settings.textScale.getFloat() / 100;
        Gizmos.billboardText(label, Vec3.atCenterOf(pos), TextGizmo.Style.forColorAndCentered(color)
                .withScale(scale)).setAlwaysOnTop();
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
