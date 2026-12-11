package dev.vibe.fabric.render;

import dev.vibe.camera.PerspectiveTransition;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.VisualModules;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class CameraControls {
    private static final VisualModules OPTIONS = VibeFabric.MODULES.visuals;
    private ClientLevel world;
    private Vec3 position = Vec3.ZERO, previous = Vec3.ZERO;
    private float yaw, pitch;
    private boolean flying, looking, reviewing;
    private Entity lookPlayer;
    private Entity perspectivePlayer;
    private final PerspectiveTransition perspective = new PerspectiveTransition();
    private long playbackStarted;
    private java.util.List<CameraRoute.Pose> route = java.util.List.of();
    private final java.util.ArrayDeque<Vec3> trail = new java.util.ArrayDeque<>();

    public void tick(Minecraft client) {
        if (world != client.level) {
            world = client.level;
            flying = looking = reviewing = false;
            perspectivePlayer = null;
            trail.clear();
            stopPath();
        }
        var player = client.player;
        if (lookPlayer != null && player != lookPlayer) {
            OPTIONS.freeLook.enabled().set("Off");
            lookPlayer = null;
        }
        if (world == null || player == null) return;
        var review = client.gui.screen() instanceof dev.vibe.fabric.screen.WorldTools.DeathReview shown ? shown : null;
        reviewing = review != null && player.isDeadOrDying();
        boolean wantFly = reviewing || OPTIONS.freecam.active() && player.isAlive();
        if (OPTIONS.freeLook.active() && client.gui.screen() == null && !client.mouseHandler.isMouseGrabbed()) {
            OPTIONS.freeLook.enabled().set("Off");
        }
        if (OPTIONS.freeLook.active() && lookPlayer == null) {
            lookPlayer = player;
            if (!wantFly) {
                yaw = player.getYRot();
                pitch = player.getXRot();
            }
        } else if (!OPTIONS.freeLook.active()) {
            lookPlayer = null;
        }
        boolean wantLook = !wantFly && lookPlayer == player && client.gui.screen() == null
                && client.mouseHandler.isMouseGrabbed();
        if (wantFly && !flying || wantLook && !looking) {
            position = previous = client.gameRenderer.mainCamera().position();
            if (position.distanceToSqr(player.getEyePosition()) > 60) position = previous = player.getEyePosition();
            yaw = player.getYRot();
            pitch = player.getXRot();
            trail.clear();
        }
        flying = wantFly;
        looking = wantLook;
        if (!flying) { stopPath(); return; }
        previous = position;
        if (!route.isEmpty()) {
            playTick(client);
            if (OPTIONS.droneTrail.on()) recordTrail();
            return;
        }
        if (client.gui.screen() != null && review == null) return;
        float forward = (client.options.keyUp.isDown() ? 1 : 0) - (client.options.keyDown.isDown() ? 1 : 0);
        float strafe = (client.options.keyLeft.isDown() ? 1 : 0) - (client.options.keyRight.isDown() ? 1 : 0);
        float lift = (client.options.keyJump.isDown() ? 1 : 0) - (client.options.keyShift.isDown() ? 1 : 0);
        if (reviewing) {
            Vec3 keys = review.movement();
            forward = (float)keys.z;
            strafe = (float)keys.x;
            lift = (float)keys.y;
        }
        float out = (float)Math.toRadians(yaw);
        Vec3 delta = new Vec3(-Math.sin(out) * forward + Math.cos(out) * strafe, lift,
                Math.cos(out) * forward + Math.sin(out) * strafe);
        double speed = OPTIONS.freecamSpeed.number() / 20.0 * (client.options.keySprint.isDown() ? 2 : 1);
        Vec3 dest = position.add(delta.normalize().scale(speed));
        if (dest.distanceToSqr(player.position()) > 160 * 160) return;
        position = OPTIONS.freecamCollision.on() ? limit(client, position, dest) : dest;
        if (OPTIONS.droneTrail.on()) recordTrail();
        else trail.clear();
    }

    public boolean play(Minecraft client, java.util.List<CameraRoute.Pose> points) {
        if (points.isEmpty() || points.stream().anyMatch(pose -> !CameraRoute.valid(client, pose))) return false;
        world = client.level;
        flying = true;
        OPTIONS.freecam.enabled().set("On");
        var first = points.getFirst();
        position = previous = first.point();
        yaw = first.yaw();
        pitch = first.pitch();
        route = points.size() > 1 ? java.util.List.copyOf(points) : java.util.List.of();
        playbackStarted = System.nanoTime();
        trail.clear();
        return true;
    }

    public void stopPath() { route = java.util.List.of(); }

    private void playTick(Minecraft client) {
        double advance = (System.nanoTime() - playbackStarted) / (OPTIONS.cameraSegment.number() * 1e9);
        int part = Math.min(route.size() - 2, (int)advance);
        float blend = (float)Math.min(1, advance - part);
        CameraRoute.Pose pose = CameraRoute.interpolate(route.get(part), route.get(part + 1), blend);
        position = OPTIONS.freecamCollision.on() ? limit(client, position, pose.point()) : pose.point();
        yaw = pose.yaw();
        pitch = pose.pitch();
        if (part == route.size() - 2 && blend >= 1) stopPath();
    }

    private void recordTrail() {
        if (trail.isEmpty() || trail.getLast().distanceToSqr(position) > .04) trail.addLast(position);
        while (trail.size() > 44) trail.removeFirst();
    }

    public boolean flying() { return flying; }

    public boolean turn(double x, double y) {
        if (!flying && !looking) return false;
        yaw = Mth.wrapDegrees(yaw + (float)x * .15f);
        pitch = Math.clamp(pitch + (float)y * .15f, -90f, 90f);
        return true;
    }

    public Transform update(Minecraft client, float partial, Vec3 nativePos, float nativeYaw, float nativePitch, float eyeHeight) {
        var player = client.player;
        if (player == null || client.getCameraEntity() != player) {
            perspectivePlayer = null;
            return null;
        }
        var type = client.options.getCameraType();
        if (flying) {
            perspectivePlayer = null;
            Vec3 from = previous.lerp(position, partial);
            float a = yaw, b = pitch;
            if (!reviewing && !type.isFirstPerson()) {
                Vec3 look = Vec3.directionFromRotation(pitch, yaw);
                from = limit(client, from, type.isMirrored() ? from.add(look.scale(2.4)) : from.subtract(look.scale(2.4)));
                if (type.isMirrored()) { a += 180; b = -b; }
            }
            return new Transform(from, a, b, true);
        }
        Vec3 eyes = player.getPosition(partial).add(0, eyeHeight, 0);
        if (looking) {
            perspectivePlayer = null;
            float a = yaw, b = pitch;
            Vec3 from = eyes;
            if (!reviewing && !type.isFirstPerson()) {
                Vec3 look = Vec3.directionFromRotation(pitch, yaw);
                from = limit(client, eyes, type.isMirrored() ? eyes.add(look.scale(4)) : eyes.subtract(look.scale(4)));
                if (type.isMirrored()) { a += 180; b = -b; }
            }
            return new Transform(from, a, b, !type.isFirstPerson());
        }

        int view = perspectiveMode(type);
        if (!OPTIONS.smoothF5.active() || player.isSleeping()) {
            perspectivePlayer = null;
            return null;
        }
        if (perspectivePlayer != player) {
            perspectivePlayer = player;
            perspective.reset(view);
        }
        if (!perspective.update(view, System.nanoTime(), OPTIONS.f5Speed.decimal(), OPTIONS.f5Ease.value(),
                OPTIONS.f5Direction.value())) return null;
        if (type.isFirstPerson()) eyes = nativePos;
        float playerYaw = nativeYaw - (type.isMirrored() ? 180 : 0), playerPitch = type.isMirrored() ? -nativePitch : nativePitch;
        double[] frame = perspective.frame(playerYaw, playerPitch);
        Vec3 offset = new Vec3(frame[0], frame[1], frame[2]);
        double distance = perspective.distance(), fraction = 1;
        if (distance > .001) {
            for (int corner = 0; corner < 8; corner++) {
                Vec3 ray = eyes.add((corner & 1) == 0 ? -.1 : .1, (corner & 2) == 0 ? -.1 : .1,
                        (corner & 4) == 0 ? -.1 : .1);
                var hit = client.level.clip(new ClipContext(ray, ray.add(offset), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player));
                if (hit.getType() != HitResult.Type.MISS) {
                    fraction = Math.min(fraction, Math.max(0, (hit.getLocation().distanceTo(ray) - .15) / distance));
                }
            }
        }
        float cameraYaw = (float)Math.toDegrees(Math.atan2(-frame[3], frame[5]));
        float cameraPitch = (float)-Math.toDegrees(Math.asin(Math.clamp(frame[4], -1, 1)));
        return new Transform(eyes.add(offset.scale(fraction)), cameraYaw, cameraPitch, distance > .3);
    }

    public void submit(LevelSubmitContext context) {
        Minecraft client = Minecraft.getInstance();
        if (!flying || client.options.getCameraType().isFirstPerson() || !OPTIONS.droneModel.on() && !OPTIONS.droneTrail.on()) return;
        Vec3 at = previous.lerp(position, context.levelState().cameraRenderState.cameraEntityPartialTicks);
        int color = 0xff81d8f6;
        try (var collector = context.levelRenderer().collectPerFrameRenderThreadGizmos()) {
            if (OPTIONS.droneTrail.on()) {
                Vec3 before = null;
                int index = 0, ink = VisualModules.tint(OPTIONS.droneColor.value());
                for (Vec3 point : trail) {
                    if (before != null) {
                        float a = index / (float)trail.size();
                        Gizmos.line(before, point, VisualWorld.alpha(ink, .24f * a), 4f);
                        Gizmos.line(before, point, VisualWorld.alpha(ink, a), 1.5f);
                    }
                    before = point;
                    index++;
                }
            }
            if (!OPTIONS.droneModel.on()) return;
            Gizmos.cuboid(new net.minecraft.world.phys.AABB(at.add(-.2, -.09, -.12), at.add(.2, .08, .12)),
                    GizmoStyle.strokeAndFill(color, 2, 0x7d26384c));
            for (float dx : new float[]{-.29f, .29f}) for (float dz : new float[]{-.21f, .21f}) {
                Vec3 motor = at.add(dx, .02, dz);
                Gizmos.line(at, motor, color, 2f);
                Gizmos.circle(motor, .12f, GizmoStyle.stroke(0x9a8bffdf, 1.5f));
            }
        }
    }

    private static Vec3 limit(Minecraft client, Vec3 start, Vec3 end) {
        if (end.distanceToSqr(start) < .001) return end;
        var hit = client.level.clip(new ClipContext(start, end, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, client.player));
        return hit.getType() == HitResult.Type.MISS ? end : hit.getLocation().add(start.subtract(end).normalize().scale(.15));
    }

    private static int perspectiveMode(CameraType type) {
        return type.isFirstPerson() ? 0 : type.isMirrored() ? 2 : 1;
    }

    public Vec3 position() { return position; }
    public float yaw() { return yaw; }

    public record Transform(Vec3 position, float yaw, float pitch, boolean detached) { }
}
