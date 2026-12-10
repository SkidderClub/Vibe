package dev.vibe.fabric.render;

import dev.vibe.fabric.VibeFabric;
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
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.TextGizmo;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class WorldDecorations {
    private static final VisualModules OPTIONS = VibeFabric.MODULES.visuals;
    private static final double STEP = 2 * Math.PI / 26;
    private final ArrayDeque<Mark> trail = new ArrayDeque<>(), jumps = new ArrayDeque<>(), steps = new ArrayDeque<>(),
            hearts = new ArrayDeque<>(), bedBursts = new ArrayDeque<>();
    private final ArrayDeque<Dust> dust = new ArrayDeque<>();
    private final List<Firefly> flies = new ArrayList<>();
    private ClientLevel world;
    private Vec3 lastFootprint, lastPosition;
    private boolean grounded, leftFoot;
    private long nextHeart, nextMeteor;
    private Meteor meteor;

    public void tick(Minecraft client) {
        if (world != client.level) {
            clear();
            world = client.level;
        }
        if (world == null || client.player == null) return;
        long now = millis();
        var player = client.player;
        Vec3 pos = player.position();
        boolean moved = lastPosition != null && lastPosition.distanceToSqr(pos) > .003 && lastPosition.distanceToSqr(pos) < 9;
        if (lastPosition == null) grounded = player.onGround();
        if (OPTIONS.cosmetics.active()) {
            if (OPTIONS.cosmeticTrail.on() && moved) add(trail, new Mark(pos.add(0, .35, 0), now, 0), 64);
            if (grounded && !player.onGround() && player.getDeltaMovement().y > .18 && OPTIONS.cosmeticJump.on())
                add(jumps, new Mark(pos.add(0, .04, 0), now, 0), 6);
            if (player.onGround() && moved && OPTIONS.cosmeticFoot.on()
                    && (lastFootprint == null || lastFootprint.distanceToSqr(pos) >= .31)) {
                Vec3 direction = Vec3.directionFromRotation(0, player.getYRot());
                var side = new Vec3(direction.z, 0, -direction.x);
                Vec3 foot = pos.add(side.scale(leftFoot ? .11 : -.11));
                var hit = world.clip(new ClipContext(foot.add(0, .25, 0), foot.add(0, -.32, 0),
                        ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
                if (hit.getType() == HitResult.Type.BLOCK && hit.getDirection() == Direction.UP) {
                    add(steps, new Mark(hit.getLocation().add(0, .012, 0), now, player.getYRot()), 36);
                    leftFoot = !leftFoot;
                    lastFootprint = pos;
                }
            }
            if (!grounded && player.onGround() && OPTIONS.cosmeticDust.on() && lastPosition != null
                    && lastPosition.y - pos.y > .075) {
                var block = BlockPos.containing(pos.add(0, -.06, 0));
                var state = world.getBlockState(block);
                int color = state.getMapColor(world, block).col;
                spawn(pos.add(0, .09, 0), now, 13, color == 0 ? 0xffaaa6a0 : 0xff000000 | color);
            }
        } else {
            trail.clear();
            jumps.clear();
            steps.clear();
            dust.clear();
        }
        if (OPTIONS.cute.active() && moved && OPTIONS.cuteHearts.on() && now >= nextHeart) {
            nextHeart = now + 175;
            add(hearts, new Mark(pos.add(0, .43, 0), now, 0), 16);
        }
        if (!OPTIONS.cute.active()) {
            hearts.clear();
            bedBursts.clear();
        }
        trail.removeIf(mark -> now - mark.time > 2200);
        jumps.removeIf(mark -> now - mark.time > 1000);
        steps.removeIf(mark -> now - mark.time > 3900);
        hearts.removeIf(mark -> now - mark.time > 1500);
        bedBursts.removeIf(mark -> now - mark.time > 1300);
        updateDust(client, now);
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
        if (OPTIONS.fireflies.on()) {
            var random = world.getRandom();
            flies.removeIf(fly -> fly.anchor.distanceToSqr(anchor) > 20 * 20);
            int count = OPTIONS.fireflyCount.number();
            while (flies.size() > count) flies.removeLast();
            int attempt = 0;
            while (attempt++ < 10 && flies.size() < count) {
                Vec3 at = anchor.add((random.nextDouble() - .5) * 29, random.nextDouble() * 5 - .5,
                        (random.nextDouble() - .5) * 29);
                if (world.getBlockState(BlockPos.containing(at)).isAir())
                    flies.add(new Firefly(at, at, random.nextDouble() * 20));
            }
            for (Firefly fly : flies) {
                double t = now / 1250.0 + fly.seed;
                Vec3 dest = fly.anchor.add(Math.sin(t * .81) * .96, Math.sin(t * .52) * .52, Math.cos(t * .74) * .96);
                Vec3 offset = dest.subtract(fly.position);
                if (offset.lengthSqr() > .36) dest = fly.position.add(offset.normalize().scale(.6));
                var hit = world.clip(new ClipContext(fly.position, dest, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, client.player));
                if (hit.getType() == HitResult.Type.MISS) {
                    fly.position = dest;
                    fly.tail.addLast(dest);
                    while (fly.tail.size() > 5) fly.tail.removeFirst();
                }
            }
        } else flies.clear();
        if (OPTIONS.shootingStars.on() && now >= nextMeteor) {
            var random = world.getRandom();
            nextMeteor = now + (int)(2500 + random.nextDouble() * 6000);
            Vec3 start = anchor.add((random.nextDouble() - .5) * 115, 44 + random.nextDouble() * 24,
                    (random.nextDouble() - .5) * 115);
            meteor = new Meteor(start, new Vec3(random.nextBoolean() ? 23 : -23, -10, random.nextDouble() * 13 - 6), now);
        } else if (!OPTIONS.shootingStars.on()) meteor = null;
    }

    private void updateDust(Minecraft client, long now) {
        dust.removeIf(bit -> now - bit.born >= 760);
        for (Dust bit : dust) {
            Vec3 end = bit.pos.add(bit.velocity);
            var hit = world.clip(new ClipContext(bit.pos, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, client.player));
            if (hit.getType() == HitResult.Type.BLOCK) {
                Direction normal = hit.getDirection();
                Vec3 n = new Vec3(normal.getStepX(), normal.getStepY(), normal.getStepZ());
                bit.pos = hit.getLocation().add(n.scale(.009));
                bit.velocity = bit.velocity.subtract(n.scale(1.63 * bit.velocity.dot(n))).scale(.80);
            } else {
                bit.pos = end;
                bit.velocity = bit.velocity.scale(.93).add(0, -.040, 0);
            }
        }
    }

    private void spawn(Vec3 pos, long time, int count, int color) {
        var random = world.getRandom();
        for (int i = 0; i < count; i++) {
            double theta = random.nextDouble() * Math.PI * 2, speed = .05 + random.nextDouble() * .18;
            dust.addLast(new Dust(pos, new Vec3(Math.sin(theta) * speed, .12 + random.nextDouble() * .17, Math.cos(theta) * speed), time, color));
        }
        while (dust.size() > 36) dust.removeFirst();
    }

    public void changed(ClientLevel level, BlockPos pos, BlockState before, BlockState after) {
        if (level != world || !OPTIONS.cute.active() || !OPTIONS.cuteBed.on() || !(before.getBlock() instanceof BedBlock)
                || after.getBlock() instanceof BedBlock || lastPosition == null || lastPosition.distanceToSqr(Vec3.atCenterOf(pos)) > 9 * 9) return;
        Vec3 at = Vec3.atCenterOf(pos);
        if (!bedBursts.isEmpty() && bedBursts.getLast().pos.distanceToSqr(at) < 4 && millis() - bedBursts.getLast().time < 100) return;
        add(bedBursts, new Mark(at, millis(), 0), 5);
    }

    public void submit(LevelSubmitContext context) {
        var client = Minecraft.getInstance();
        if (client.level != world || client.player == null || !(OPTIONS.cosmetics.active() || OPTIONS.cute.active() || OPTIONS.ambience.active())) return;
        long now = millis();
        try (var collector = context.levelRenderer().collectPerFrameRenderThreadGizmos()) {
            if (OPTIONS.cosmetics.active()) cosmetics(context, client, now);
            if (OPTIONS.cute.active()) cute(now);
            if (OPTIONS.ambience.active()) sky(context, client, now);
        }
    }

    private void cosmetics(LevelSubmitContext context, Minecraft client, long now) {
        int base = VisualModules.tint(OPTIONS.cosmeticColor.value());
        float partial = context.levelState().cameraRenderState.cameraEntityPartialTicks;
        boolean third = !client.options.getCameraType().isFirstPerson() || VibeFabric.CAMERA.flying();
        Vec3 player = client.player.getPosition(partial);
        if (OPTIONS.cosmeticHat.on() && third) hat(client, player, base);
        if (OPTIONS.cosmeticTrail.on()) {
            Mark previous = null;
            for (Mark mark : trail) {
                if (previous != null) {
                    int color = OPTIONS.cosmeticRainbow.on() ? gradient(mark.time, 4400) : base;
                    Gizmos.line(previous.pos, mark.pos, VisualWorld.alpha(color, 1 - (now - mark.time) / 2200f), 1.8f);
                }
                previous = mark;
            }
        }
        if (OPTIONS.cosmeticJump.on()) for (Mark mark : jumps) {
            float t = (now - mark.time) / 1000f;
            Gizmos.circle(mark.pos, .18f + t * 1.45f, GizmoStyle.stroke(VisualWorld.alpha(base, 1 - t), 2f));
            Gizmos.circle(mark.pos, .12f + t * 1.2f, GizmoStyle.stroke(VisualWorld.alpha(base, .54f * (1 - t)), 1.2f));
        }
        if (OPTIONS.cosmeticFoot.on()) for (Mark mark : steps) {
            var f = Vec3.directionFromRotation(0, mark.yaw);
            var right = new Vec3(f.z, 0, -f.x);
            var toe = mark.pos.add(f.scale(.12));
            var heel = mark.pos.subtract(f.scale(.10));
            int color = VisualWorld.alpha(base, .46f * (1 - (now - mark.time) / 3900f));
            Gizmos.rect(heel.add(right.scale(.05)), heel.subtract(right.scale(.05)),
                    toe.subtract(right.scale(.06)), toe.add(right.scale(.06)), GizmoStyle.fill(color));
        }
        if (OPTIONS.cosmeticDust.on()) for (Dust bit : dust)
            Gizmos.point(bit.pos, VisualWorld.alpha(bit.color, 1 - (now - bit.born) / 760f), 2.8f);
        if (OPTIONS.cosmeticTargetRing.on()) for (var target : client.level.players()) if (VibeFabric.HUD.recentTarget(target)) {
            Gizmos.circle(target.getPosition(partial).add(0, .04, 0), .54f, GizmoStyle.stroke(base, 2));
            break;
        }
    }

    private static void hat(Minecraft client, Vec3 player, int color) {
        float pitch = OPTIONS.cosmeticHatPitch.on() ? client.player.getXRot() : 0;
        var front = Vec3.directionFromRotation(pitch, client.player.getYRot());
        var flat = Vec3.directionFromRotation(0, client.player.getYRot());
        var right = new Vec3(flat.z, 0, -flat.x);
        var up = front.cross(right).normalize();
        Vec3 head = player.add(0, client.player.getEyeHeight() - .08, 0);
        Vec3 rim = head.add(up.scale(.30)), peak = head.add(up.scale(.51));
        for (int i = 0; i < 26; i++) {
            double a = i * STEP, b = a + STEP;
            var first = rim.add(right.scale(Math.cos(a) * .53)).add(front.scale(Math.sin(a) * .53));
            var next = rim.add(right.scale(Math.cos(b) * .53)).add(front.scale(Math.sin(b) * .53));
            int shade = OPTIONS.cosmeticRainbow.on() ? gradient(millis() + i * 120, 4200) : color;
            Gizmos.rect(peak, first, next, peak, GizmoStyle.fill(VisualWorld.alpha(shade, .29f)));
            Gizmos.line(first, next, shade, 1.35f);
        }
    }

    private void cute(long now) {
        for (Mark heart : hearts) {
            float t = (now - heart.time) / 1500f;
            int color = OPTIONS.cuteColor.value().equals("Love") ? gradient(heart.time, 4800) : VisualModules.tint(OPTIONS.cuteColor.value());
            Gizmos.billboardText("♥", heart.pos.add(Math.sin(t * 4) * .22, t * 1.3, 0),
                    TextGizmo.Style.forColorAndCentered(VisualWorld.alpha(color, 1 - t)));
        }
        for (Mark burst : bedBursts) {
            float t = (now - burst.time) / 1300f;
            Gizmos.circle(burst.pos.add(0, .18 + .6 * t, 0), .22f + 2.1f * t,
                    GizmoStyle.stroke(VisualWorld.alpha(gradient(burst.time, 4200), 1 - t), 2.1f));
            for (int i = 0; i < 18; i++) {
                double a = i * Math.PI * 2 / 18 + t * 1.1;
                Vec3 p = burst.pos.add(Math.cos(a) * t * 1.5, Math.max(-.1, 4 * t * (1 - t)), Math.sin(a) * t * 1.5);
                Gizmos.point(p, VisualWorld.alpha(gradient(burst.time + i * 125, 4200), 1 - t), 4f);
            }
        }
    }

    private void sky(LevelSubmitContext context, Minecraft client, long now) {
        int color = VisualModules.tint(OPTIONS.skyColor.value());
        if (OPTIONS.fireflies.on()) for (Firefly fly : flies) {
            float glow = (float)(.45 + .55 * Math.pow(.5 + .5 * Math.sin(now / 320.0 + fly.seed), 1.6));
            Vec3 p = null;
            int index = 0;
            for (Vec3 tail : fly.tail) {
                if (p != null) Gizmos.line(p, tail, VisualWorld.alpha(color, glow * .30f * index / fly.tail.size()), 1.25f);
                p = tail;
                index++;
            }
            Gizmos.point(fly.position, VisualWorld.alpha(color, glow), 2 + glow * 2);
            Gizmos.point(fly.position, VisualWorld.alpha(color, glow * .22f), 7 + glow * 3);
        }
        boolean night = context.levelState().skyRenderState.starBrightness > .12;
        if (OPTIONS.shootingStars.on() && meteor != null && night) {
            float t = (now - meteor.time) / 1550f;
            if (t >= 0 && t < 1) {
                Vec3 head = meteor.origin.add(meteor.direction.scale(t));
                float a = (float)Math.sin(t * Math.PI);
                for (int i = 0; i < 10; i++) {
                    var first = head.subtract(meteor.direction.scale(i * .025));
                    var end = head.subtract(meteor.direction.scale((i + 1) * .025));
                    Gizmos.line(first, end, VisualWorld.alpha(0xffc7e9fd, a * (1 - i / 10f)), 2.2f - i * .12f);
                }
            }
        }
        if (OPTIONS.aurora.on() && night) {
            // Fixed east-west curtain, sampled in strips with a transparent upper edge.
            Vec3 p = context.levelState().cameraRenderState.pos;
            double anchorX = Math.floor(p.x / 96) * 96;
            double anchorZ = Math.floor(p.z / 96) * 96 - 77;
            for (int run = 0; run < 3; run++) {
                Vec3 prev = null;
                for (int i = 0; i <= 28; i++) {
                    double stage = now / 4650.0 + i * .25 + run * .66;
                    var edge = new Vec3(anchorX - 40 + i * 4, p.y + 35 + Math.cos(stage * .63) * 3,
                            anchorZ + run * 7 + Math.sin(stage) * 8);
                    if (prev != null) for (int band = 0; band < 5; band++) {
                        int tint = band <= 2 ? color : 0xffaa8fff;
                        float strength = (1 - band / 5f) * .092f * (float)(.65 + .35 * Math.sin(stage));
                        Gizmos.rect(prev.add(0, band * 2.25, 0), edge.add(0, band * 2.25, 0), edge.add(0, (band + 1) * 2.25, 0),
                                prev.add(0, (band + 1) * 2.25, 0), GizmoStyle.fill(VisualWorld.alpha(tint, strength)));
                    }
                    prev = edge;
                }
            }
        }
        if (OPTIONS.shine.on() && !client.options.getCameraType().isFirstPerson()) {
            var at = client.player.position().add(0, client.player.getBbHeight() + .24, 0);
            Gizmos.circle(at, .34f, GizmoStyle.stroke(color, 2.7f));
            for (int i = 0; i < 15; i++) {
                double angle = now / 2400.0 + i * 2.39996;
                var point = at.add(Math.cos(angle) * (.36 + .05 * i), Math.sin(angle * 2) * .62 - .6, Math.sin(angle) * (.36 + .05 * i));
                Gizmos.point(point, VisualWorld.alpha(color, .76f), 3f);
                Gizmos.point(point, VisualWorld.alpha(color, .24f), 7f);
            }
        }
    }

    private void clear() {
        trail.clear();
        jumps.clear();
        steps.clear();
        hearts.clear();
        bedBursts.clear();
        dust.clear();
        flies.clear();
        lastFootprint = lastPosition = null;
        nextMeteor = nextHeart = 0;
        meteor = null;
    }

    private static void add(ArrayDeque<Mark> list, Mark mark, int limit) {
        list.addLast(mark);
        while (list.size() > limit) list.removeFirst();
    }

    private static int gradient(long time, int period) { return Color.HSBtoRGB(Math.floorMod(time, period) / (float)period, .53f, 1f); }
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
    private static final class Dust {
        Vec3 pos, velocity;
        final long born;
        final int color;
        Dust(Vec3 pos, Vec3 velocity, long born, int color) {
            this.pos = pos; this.velocity = velocity; this.born = born; this.color = color;
        }
    }
}
