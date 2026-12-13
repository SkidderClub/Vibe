package dev.vibe.fabric.render;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Ambience;
import dev.vibe.fabric.module.CosmeticSettings;
import dev.vibe.fabric.module.VisualModules;
import java.awt.Color;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gizmos.GizmoPrimitives;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class WorldDecorations {
    private static final VisualModules OPTIONS = VibeFabric.MODULES.visuals;
    private static final Ambience ATMOSPHERE = OPTIONS.atmosphere;
    private static final CosmeticSettings EFFECTS = OPTIONS.effects;
    private final CuteVisuals cute = new CuteVisuals();
    private final ArrayDeque<Mark> trail = new ArrayDeque<>(), jumps = new ArrayDeque<>(), steps = new ArrayDeque<>();
    private final ArrayDeque<LandingDust> dust = new ArrayDeque<>();
    private final List<Firefly> flies = new ArrayList<>();
    private ClientLevel world;
    private Vec3 lastFootprint, lastPosition;
    private boolean grounded, leftFoot;
    private long lastJump, lastDust, nextMeteor;
    private double fallSpeed;
    private Meteor meteor;

    public void tick(Minecraft client) {
        ATMOSPHERE.tick(client.level, OPTIONS.ambience.active());
        if (world != client.level) {
            clear();
            world = client.level;
        }
        if (world == null || client.player == null) {
            clear();
            return;
        }
        long now = millis();
        var player = client.player;
        Vec3 pos = player.position();
        if (lastPosition == null) grounded = player.onGround();
        if (OPTIONS.cosmetics.active()) {
            if (EFFECTS.active("Trail")) {
                Vec3 point = pos.add(0, .08, 0);
                if (trail.isEmpty() || trail.getLast().pos.distanceToSqr(point) > .0016)
                    add(trail, new Mark(point, now, 0), 128);
                long age = (long)(EFFECTS.trailLength.getDouble() * 1000);
                while (!trail.isEmpty() && now - trail.getFirst().time > age) trail.removeFirst();
            } else trail.clear();
            if (EFFECTS.active("Jump Circle")) {
                if (grounded && !player.onGround() && player.getDeltaMovement().y > .05 && now - lastJump >= 110) {
                    add(jumps, new Mark(pos.add(0, .03, 0), now, 0), 40);
                    lastJump = now;
                }
                jumps.removeIf(mark -> now - mark.time > EFFECTS.jumpDuration.getInt());
            } else jumps.clear();
            if (!EFFECTS.active("Footprints")) {
                steps.clear();
                lastFootprint = null;
            } else if (player.onGround() && (lastFootprint == null || lastFootprint.distanceToSqr(pos) > .16)) {
                Vec3 direction = Vec3.directionFromRotation(0, player.getYRot());
                var side = new Vec3(direction.z, 0, -direction.x);
                Vec3 foot = pos.add(side.scale(leftFoot ? .13 : -.13));
                var hit = world.clip(new ClipContext(foot.add(0, .06, 0), foot.add(0, -.5, 0),
                        ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
                if (hit.getType() == HitResult.Type.BLOCK && hit.getDirection() == Direction.UP) {
                    add(steps, new Mark(hit.getLocation().add(0, .006, 0), now, player.getYRot()), EFFECTS.limit.getInt());
                    leftFoot = !leftFoot;
                    lastFootprint = pos;
                }
            }
            while (!steps.isEmpty() && (now - steps.getFirst().time > EFFECTS.lifetime.getInt()
                    || steps.size() > EFFECTS.limit.getInt())) steps.removeFirst();
            if (!EFFECTS.active("Landing Dust")) clearDust();
            else {
                if (!grounded && player.onGround() && fallSpeed > .18 && now - lastDust >= EFFECTS.dust.delay.getInt()) {
                    var block = BlockPos.containing(pos.add(0, -.02, 0));
                    var state = world.getBlockState(block);
                    if (!state.isAir() && state.getFluidState().isEmpty()) {
                        spawnDust(client, pos.add(0, .15, 0), block, state);
                        lastDust = now;
                    }
                }
                dust.removeIf(bit -> !bit.isAlive());
                while (dust.size() > EFFECTS.dust.limit.getInt()) dust.removeFirst().remove();
            }
            fallSpeed = player.onGround() ? 0 : Math.max(fallSpeed, -player.getDeltaMovement().y);
        } else {
            trail.clear();
            jumps.clear();
            steps.clear();
            clearDust();
            lastFootprint = null;
            fallSpeed = 0;
        }
        if (OPTIONS.cute.active()) cute.tick(client, now);
        else cute.clear();
        updateSky(client, now);
        grounded = player.onGround();
        lastPosition = pos;
    }

    private void updateSky(Minecraft client, long now) {
        if (!OPTIONS.ambience.active()) {
            flies.clear();
            meteor = null;
            nextMeteor = 0;
            return;
        }
        var anchor = client.player.position();
        if (ATMOSPHERE.has(Ambience.FIREFLIES)) {
            var random = world.getRandom();
            var settings = ATMOSPHERE.fireflies;
            double radius = settings.radius.getDouble();
            flies.removeIf(fly -> fly.anchor.distanceToSqr(anchor) > radius * radius);
            int count = settings.count.getInt();
            while (flies.size() > count) flies.removeLast();
            int attempt = 0;
            while (attempt++ < 10 && flies.size() < count) {
                Vec3 at = anchor.add((random.nextDouble() - .5) * radius * 2, random.nextDouble() * 5 - .5,
                        (random.nextDouble() - .5) * radius * 2);
                if (at.distanceToSqr(anchor) < radius * radius && world.getBlockState(BlockPos.containing(at)).isAir())
                    flies.add(new Firefly(at, at, random.nextDouble() * 20));
            }
            for (Firefly fly : flies) {
                double t = now * settings.speed.getDouble() / 1250.0 + fly.seed;
                Vec3 dest = fly.anchor.add(Math.sin(t * .81) * .96, Math.sin(t * .52) * .52, Math.cos(t * .74) * .96);
                Vec3 offset = dest.subtract(fly.position);
                if (offset.lengthSqr() > .36) dest = fly.position.add(offset.normalize().scale(.6));
                var hit = world.clip(new ClipContext(fly.position, dest, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, client.player));
                if (hit.getType() == HitResult.Type.MISS) {
                    fly.position = dest;
                    fly.tail.addLast(dest);
                    while (fly.tail.size() > Math.round(settings.trail.getFloat() * 6)) fly.tail.removeFirst();
                }
            }
        } else flies.clear();
        if (ATMOSPHERE.has(Ambience.STARS) && now >= nextMeteor) {
            var random = world.getRandom();
            nextMeteor = now + (long)(ATMOSPHERE.stars.interval.getDouble() * (750 + random.nextDouble() * 500));
            Vec3 start = anchor.add((random.nextDouble() - .5) * 115, 44 + random.nextDouble() * 24,
                    (random.nextDouble() - .5) * 115);
            meteor = new Meteor(start, new Vec3(random.nextBoolean() ? 23 : -23, -10, random.nextDouble() * 13 - 6), now);
        } else if (!ATMOSPHERE.has(Ambience.STARS)) {
            meteor = null;
            nextMeteor = 0;
        }
    }

    private void clearDust() {
        while (!dust.isEmpty()) dust.removeFirst().remove();
    }

    private void spawnDust(Minecraft client, Vec3 pos, BlockPos block, BlockState material) {
        double strength = Math.clamp(fallSpeed * 2, .3, 3);
        int count = Math.min(EFFECTS.dust.count.getInt(), EFFECTS.dust.limit.getInt());
        for (int i = 0; i < count; i++) {
            var bit = new LandingDust(world, pos, block, material, strength, EFFECTS.dust);
            if (!world.noCollision(bit.bounds())) continue;
            dust.addLast(bit);
            client.particleEngine.add(bit);
        }
    }

    public void watchBreak(BlockPos pos) {
        if (OPTIONS.cute.active() && world != null && world.getBlockState(pos).getBlock() instanceof BedBlock)
            cute.watch(pos, millis());
    }

    public void changed(ClientLevel level, BlockPos pos, BlockState before, BlockState after) {
        if (level == world && OPTIONS.cute.active() && before.getBlock() instanceof BedBlock
                && !(after.getBlock() instanceof BedBlock)) cute.broken(pos, millis());
    }

    public void submit(LevelSubmitContext context) {
        var client = Minecraft.getInstance();
        if (client.level != world || client.player == null || !(OPTIONS.cosmetics.active() || OPTIONS.cute.active() || OPTIONS.ambience.active())) return;
        long now = millis();
        try (var collector = context.levelRenderer().collectPerFrameRenderThreadGizmos()) {
            if (OPTIONS.cosmetics.active()) cosmetics(context, client, now);
            if (OPTIONS.cute.active()) cute.draw(context.levelState().cameraRenderState.pos, now);
            if (OPTIONS.ambience.active()) sky(context, client, now);
        }
    }

    private void cosmetics(LevelSubmitContext context, Minecraft client, long now) {
        float partial = context.levelState().cameraRenderState.cameraEntityPartialTicks;
        boolean third = !client.options.getCameraType().isFirstPerson() || VibeFabric.CAMERA.flying();
        Vec3 player = client.player.getPosition(partial);
        Gizmos.addGizmo((out, opacity) -> {
            if (EFFECTS.active("China Hat") && (third || !EFFECTS.hatOnlyThirdPerson.isEnabled()))
                hat(out, client, player, partial, now);
            if (third || !EFFECTS.trailOnlyThirdPerson.isEnabled()) drawTrail(out, now);
            if (third || !EFFECTS.jumpOnlyThirdPerson.isEnabled())
                for (Mark mark : jumps) jump(out, mark, now);
            var aura = VibeFabric.MODULES.combat.killAura;
            if (EFFECTS.active("Killaura Circle") && aura.module.active() && (third || !EFFECTS.auraOnlyThirdPerson.isEnabled())) {
                double radius = client.player.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ENTITY_INTERACTION_RANGE)
                        + aura.reach.upper();
                Vec3 center = player.add(0, EFFECTS.auraHeight.getDouble(), 0);
                int detail = EFFECTS.auraDetail.getInt();
                Vec3 previous = center.add(radius, 0, 0);
                for (int i = 1; i <= detail; i++) {
                    float t = i / (float)detail;
                    float alpha = EFFECTS.auraFade.isEnabled() ? .35f + .65f * (float)Math.sin(t * Math.PI) : 1;
                    Vec3 next = polar(center, radius, t * Math.TAU);
                    out.addLine(previous, next, color(t, alpha, now), EFFECTS.auraWidth.getFloat());
                    previous = next;
                }
            }
            for (Mark mark : steps) {
                var f = Vec3.directionFromRotation(0, mark.yaw);
                var right = new Vec3(f.z, 0, -f.x);
                float fade = Math.max(0, 1 - (now - mark.time) / EFFECTS.lifetime.getFloat());
                int tint = VisualWorld.alpha(EFFECTS.footprintColor.getArgb(), fade * fade);
                print(out, mark.pos, f, right, .02, .14, .055, tint);
                print(out, mark.pos, f, right, -.11, -.015, .04, tint);
            }
        });
        if (!dust.isEmpty() && (EFFECTS.dust.glow.isEnabled() || EFFECTS.dust.throughWalls.isEnabled())) {
            var layer = Gizmos.addGizmo((out, opacity) -> {
                for (LandingDust bit : dust) bit.drawGlow(out, partial);
            });
            if (EFFECTS.dust.throughWalls.isEnabled()) layer.setAlwaysOnTop();
        }
    }

    private static void print(GizmoPrimitives out, Vec3 pos, Vec3 forward, Vec3 side, double a, double b, double width, int color) {
        Vec3 from = pos.add(forward.scale(a)), to = pos.add(forward.scale(b)), offset = side.scale(width);
        out.addQuad(from.subtract(offset), from.add(offset), to.add(offset), to.subtract(offset), color);
    }

    private void drawTrail(GizmoPrimitives out, long now) {
        if (trail.size() < 2) return;
        Mark previous = null;
        int index = 0;
        float width = EFFECTS.trailWidth.getFloat();
        Vec3 offset = new Vec3(width * .012, 0, width * .012);
        for (Mark mark : trail) {
            float alpha = EFFECTS.trailFade.isEnabled() ? (index + 1f) / trail.size() : 1;
            int color = color(index++ / (float)trail.size(), alpha, now);
            if (EFFECTS.trailMode.is("Dots")) out.addPoint(mark.pos, color, Math.max(1, width));
            else if (previous != null) {
                out.addLine(previous.pos, mark.pos, color, Math.max(.5f, width));
                if (EFFECTS.trailMode.is("Ribbon"))
                    out.addQuad(previous.pos.subtract(offset), previous.pos.add(offset), mark.pos.add(offset), mark.pos.subtract(offset), color);
            }
            previous = mark;
        }
    }

    private static void jump(GizmoPrimitives out, Mark mark, long now) {
        float t = Math.clamp((now - mark.time) / EFFECTS.jumpDuration.getFloat(), 0, 1);
        float smooth = t * t * (3 - 2 * t);
        float alpha = EFFECTS.jumpFade.isEnabled() ? 1 - smooth : 1;
        if (alpha <= .002f) return;
        String mode = EFFECTS.jumpMode.getValue();
        boolean spiral = mode.equals("Spiral");
        double radius = EFFECTS.jumpRadius.getDouble() * (mode.equals("Ring") ? 1 : .4 + smooth * .9);
        double rise = mode.equals("Pulse") || spiral ? smooth * .38 : 0;
        Vec3 center = mark.pos.add(0, rise, 0);
        int detail = EFFECTS.jumpDetail.getInt();
        var points = new Vec3[detail + 2];
        points[0] = center;
        for (int i = 0; i <= detail; i++) {
            double angle = Math.TAU * i / detail;
            double r = switch (mode) {
                case "Star" -> radius * (i % 2 == 0 ? 1 : .43);
                case "Flower" -> radius * (.7 + .3 * Math.sin(angle * 4));
                case "Spiral" -> radius * i / detail;
                default -> radius;
            };
            points[i + 1] = polar(center, r, angle + (spiral ? rise * 7 : 0));
            if (i > 0) out.addLine(points[i], points[i + 1], color(i / (float)detail, alpha, now), EFFECTS.jumpLineWidth.getFloat());
        }
        if (EFFECTS.jumpFill.isEnabled() && !spiral && !mode.equals("Star"))
            out.addTriangleFan(points, color(.25f, alpha * .17f, now));
        if (mode.equals("Flower")) for (int petal = 0; petal < 4; petal++) {
            Vec3 previous = center;
            for (int i = 1; i <= detail / 2; i++) {
                double angle = Math.TAU * i / detail;
                Vec3 next = polar(center, radius * Math.sin(angle), angle + petal * Math.PI / 2);
                out.addLine(previous, next, color(i / (float)detail, alpha, now), EFFECTS.jumpLineWidth.getFloat());
                previous = next;
            }
        }
    }

    private static Vec3 polar(Vec3 center, double radius, double angle) {
        return center.add(Math.cos(angle) * radius, 0, Math.sin(angle) * radius);
    }

    private static void hat(GizmoPrimitives out, Minecraft client, Vec3 player, float partial, long now) {
        float pitch = EFFECTS.followHeadPitch.isEnabled() ? client.player.getViewXRot(partial) : 0;
        float yaw = client.player.getViewYRot(partial);
        Vec3 front = Vec3.directionFromRotation(pitch, yaw), flat = Vec3.directionFromRotation(0, yaw);
        Vec3 right = new Vec3(flat.z, 0, -flat.x), up = front.cross(right).normalize();
        double pivot = 1.5078125 * .9375;
        if (client.player.isCrouching()) pivot -= .125 + (.2 + 1.0 / 16) * .9375;
        if (client.player.isSwimming() || client.player.isFallFlying()) pivot = client.player.getEyeHeight() - .21;
        Vec3 head = player.add(0, pivot, 0);
        Vec3 rim = head.add(up.scale(9.1 / 16 * .9375)), peak = rim.add(up.scale(EFFECTS.hatHeight.getDouble() * .9375));
        double radius = EFFECTS.hatRadius.getDouble() * .9375;
        int detail = EFFECTS.hatSegments.getInt();
        Vec3 previous = right.scale(radius);
        for (int i = 1; i <= detail; i++) {
            double angle = i * Math.TAU / detail;
            Vec3 next = right.scale(Math.cos(angle) * radius).add(front.scale(Math.sin(angle) * radius));
            int shade = color(i / (float)detail, 1, now);
            if (EFFECTS.hatFill.isEnabled()) out.addQuad(peak.add(previous.scale(.012)), rim.add(previous),
                    rim.add(next), peak.add(next.scale(.012)), shade);
            if (EFFECTS.hatOutline.isEnabled()) out.addLine(rim.add(previous), rim.add(next), shade, 1.4f);
            previous = next;
        }
    }

    private static int color(float phase, float opacity, long now) {
        int value = EFFECTS.rainbow.isEnabled()
                ? Color.HSBtoRGB((float)((now / 3500.0 * EFFECTS.rainbowSpeed.getDouble() + phase) % 1), .8f, 1)
                : VisualWorld.blend(EFFECTS.primaryColor.getArgb(), EFFECTS.secondaryColor.getArgb(),
                        .5f - .5f * (float)Math.cos(phase * Math.TAU));
        return VisualWorld.alpha(value, opacity * EFFECTS.opacity.getFloat());
    }

    private void sky(LevelSubmitContext context, Minecraft client, long now) {
        if (!OPTIONS.ambience.active()) return;
        boolean night = context.levelState().skyRenderState.starBrightness > .12;
        var fire = ATMOSPHERE.fireflies;
        if (ATMOSPHERE.has(Ambience.FIREFLIES) && (night || !fire.nightOnly.isEnabled())) for (Firefly fly : flies) {
            float glow = (float)(.45 + .55 * Math.pow(.5 + .5 * Math.sin(now / 320.0 + fly.seed), 1.6));
            float size = fire.size.getFloat() * 65f;
            Vec3 p = null;
            int index = 0;
            for (Vec3 tail : fly.tail) {
                if (p != null) Gizmos.line(p, tail, ambienceAlpha(fire.trailColor.getArgb(), glow * .30f * index / fly.tail.size()), Math.max(1, size * .4f));
                p = tail;
                index++;
            }
            int color = fire.color.getArgb();
            Gizmos.point(fly.position, ambienceAlpha(color, glow), size * (.75f + glow * .25f));
            if (fire.glow.getFloat() > 0) Gizmos.point(fly.position, ambienceAlpha(color, glow * .28f * fire.glow.getFloat()), size * 2.8f);
        }
        var stars = ATMOSPHERE.stars;
        if (ATMOSPHERE.has(Ambience.STARS) && meteor != null && (night || !stars.nightOnly.isEnabled())) {
            float t = (now - meteor.time) * stars.speed.getFloat() / 1550f;
            if (t >= 0 && t < 1) {
                Vec3 head = meteor.origin.add(meteor.direction.scale(t));
                float a = (float)Math.sin(t * Math.PI);
                Vec3 step = meteor.direction.normalize().scale(stars.length.getDouble() / 10);
                float width = Math.max(.5f, stars.width.getFloat() * 18);
                int color = stars.color.getArgb();
                for (int i = 0; i < 10; i++) {
                    var first = head.subtract(step.scale(i));
                    var end = head.subtract(step.scale(i + 1));
                    float fade = a * (1 - i / 10f);
                    if (stars.glow.getFloat() > 0)
                        Gizmos.line(first, end, ambienceAlpha(color, fade * .19f * stars.glow.getFloat()), width * 2.8f);
                    Gizmos.line(first, end, ambienceAlpha(color, fade), width * (1 - i * .055f));
                }
            }
        }
        var aurora = ATMOSPHERE.aurora;
        if (ATMOSPHERE.has(Ambience.AURORA) && (night || !aurora.nightOnly.isEnabled())) {
            Vec3 p = context.levelState().cameraRenderState.pos;
            Vec3 anchor = new Vec3(Math.floor(p.x / 96) * 96, p.y + 35 * aurora.height.getDouble(), Math.floor(p.z / 96) * 96);
            float direction = (float)Math.toRadians(aurora.direction.getDouble());
            int segments = switch (aurora.quality.getValue()) { case "Low" -> 16; case "High" -> 48; default -> 28; };
            double strip = 2.25 * aurora.height.getDouble();
            for (int run = 0; run < 3; run++) {
                Vec3 prev = null;
                for (int i = 0; i <= segments; i++) {
                    double along = i * 28.0 / segments;
                    double stage = now * aurora.speed.getDouble() / 1630.0 + along * .25 + run * .66;
                    var edge = anchor.add(new Vec3(-56 + along * 4, Math.cos(stage * .63) * 3,
                            -77 + run * 7 + Math.sin(stage) * 8).yRot(direction));
                    if (prev != null) for (int band = 0; band < 5; band++) {
                        int tint = band <= 2 ? aurora.lower.getArgb() : aurora.upper.getArgb();
                        float strength = (1 - band / 5f) * .17f * aurora.brightness.getFloat() * (float)(.65 + .35 * Math.sin(stage));
                        Gizmos.rect(prev.add(0, band * strip, 0), edge.add(0, band * strip, 0), edge.add(0, (band + 1) * strip, 0),
                                prev.add(0, (band + 1) * strip, 0), GizmoStyle.fill(ambienceAlpha(tint, strength)));
                    }
                    prev = edge;
                }
            }
        }
        if (ATMOSPHERE.has(Ambience.SHINE) && !client.options.getCameraType().isFirstPerson()) {
            var shine = ATMOSPHERE.shine;
            int color = shine.color.getArgb();
            var at = client.player.position().add(0, client.player.getBbHeight() + .24, 0);
            if (shine.halo.isEnabled()) {
                var radius = shine.haloRadius.getFloat();
                var tint = shine.haloColor.getArgb();
                Gizmos.circle(at, radius, GizmoStyle.stroke(tint, 2f));
                Gizmos.circle(at, radius, GizmoStyle.stroke(ambienceAlpha(tint, .22f * shine.haloGlow.getFloat()), 7f));
            }
            for (int i = 0; i < 15; i++) {
                double angle = now / 2400.0 + i * 2.39996;
                double radius = (.36 + .05 * i) * shine.radius.getDouble() / 10;
                var point = at.add(Math.cos(angle) * radius, Math.sin(angle * 2) * .62 - .6, Math.sin(angle) * radius);
                Gizmos.point(point, ambienceAlpha(color, .48f * shine.brightness.getFloat()), 3f);
                Gizmos.point(point, ambienceAlpha(color, .15f * shine.brightness.getFloat()), 7f);
            }
        }
    }

    private static int ambienceAlpha(int color, float fade) {
        return VisualWorld.alpha(color, Math.clamp(fade * (color >>> 24) / 255f, 0, 1));
    }

    private void clear() {
        trail.clear();
        jumps.clear();
        steps.clear();
        cute.clear();
        clearDust();
        flies.clear();
        lastFootprint = lastPosition = null;
        lastJump = lastDust = nextMeteor = 0;
        fallSpeed = 0;
        leftFoot = false;
        meteor = null;
    }

    private static void add(ArrayDeque<Mark> list, Mark mark, int limit) {
        list.addLast(mark);
        while (list.size() > limit) list.removeFirst();
    }

    private static long millis() { return System.nanoTime() / 1_000_000L; }

    private record Mark(Vec3 pos, long time, float yaw) { }
    private record Meteor(Vec3 origin, Vec3 direction, long time) { }
    private static final class Firefly {
        final Vec3 anchor;
        final double seed;
        Vec3 position;
        final ArrayDeque<Vec3> tail = new ArrayDeque<>();
        Firefly(Vec3 anchor, Vec3 position, double seed) { this.anchor = anchor; this.position = position; this.seed = seed; }
    }
}
