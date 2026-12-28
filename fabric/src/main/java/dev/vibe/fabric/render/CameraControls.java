package dev.vibe.fabric.render;

import dev.vibe.camera.PerspectiveTransition;
import dev.vibe.camera.FpvFlight;
import dev.vibe.fabric.module.FreecamSettings;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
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
    private Vec3 position = Vec3.ZERO;
    private float yaw, pitch;
    private boolean flying, looking, reviewing, basic;
    private Vec3 drift = Vec3.ZERO;
    private Entity lookPlayer;
    private Entity perspectivePlayer;
    private final PerspectiveTransition perspective = new PerspectiveTransition();
    private static final FreecamSettings S = OPTIONS.flight;
    private final FpvFlight flight = new FpvFlight();
    private double elapsed;
    private int segment;
    private long lastFrame;
    private java.util.List<CameraRoute.Frame> route = java.util.List.of(), preview = java.util.List.of();
    private String previewData = "";
    private record Trail(Vec3 point, long born) {}
    private final java.util.ArrayDeque<Trail> trail = new java.util.ArrayDeque<>();

    private Vec3 collide(Vec3 start, Vec3 delta) {
        return Entity.collideBoundingBox(CollisionContext.empty(), delta, AABB.ofSize(start, .4, .2, .4), world, java.util.List.of());
    }

    private final FpvFlight.Movement collisions = new FpvFlight.Movement() {
        public boolean supports(FpvFlight drone) {
            return collide(new Vec3(drone.x, drone.y, drone.z), new Vec3(0, -.002, 0)).y > -.002;
        }
        public void move(FpvFlight drone, double x, double y, double z) {
            Vec3 delta = collide(new Vec3(drone.x, drone.y, drone.z), new Vec3(x, y, z));
            drone.x += delta.x;
            drone.y += delta.y;
            drone.z += delta.z;
            if (delta.x != x) drone.impact(-Math.signum(x), 0, 0);
            if (delta.y != y) drone.impact(0, -Math.signum(y), 0);
            if (delta.z != z) drone.impact(0, 0, -Math.signum(z));
        }
    };

    public void tick(Minecraft client) {
        if (world != client.level) {
            world = client.level;
            previewData = "";
            preview = java.util.List.of();
            flying = looking = reviewing = false;
            perspectivePlayer = null;
            trail.clear();
            stopPath();
        }
        if (S.openRig.isEnabled()) {
            S.openRig.setEnabled(false);
            client.gui.setScreen(new dev.vibe.fabric.screen.ToolScreen.Rig(client.gui.screen()));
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
        // An opened screen keeps the current view instead of turning it back to the player's direction.
        boolean wantLook = !wantFly && lookPlayer == player
                && (client.gui.screen() == null ? client.mouseHandler.isMouseGrabbed() : looking);
        if (wantFly && !flying || wantLook && !looking) {
            position = client.gameRenderer.mainCamera().position();
            if (position.distanceToSqr(player.getEyePosition()) > 60) position = player.getEyePosition();
            yaw = player.getYRot();
            pitch = player.getXRot();
            basic = S.camera.is("Basic");
            if (wantFly && basic) startBehind(client);
            drift = Vec3.ZERO;
            flight.reset(position.x, position.y, position.z, yaw);
            lastFrame = System.nanoTime();
            trail.clear();
        }
        flying = wantFly;
        looking = wantLook;
        if (!flying) { stopPath(); return; }
        if (S.cameraRig.isEnabled() && S.rigPreview.isEnabled()) {
            if (!previewData.equals(S.rigData.getValue())) {
                previewData = S.rigData.getValue();
                var points = CameraRoute.saved();
                preview = points.stream().allMatch(p -> CameraRoute.valid(client, p)) ? CameraRoute.frames(points) : java.util.List.of();
            }
        } else {
            preview = java.util.List.of();
            previewData = "";
        }
    }

    /** Basic starts at the third person view, also when the game is in first person. */
    private void startBehind(Minecraft client) {
        var camera = client.gameRenderer.mainCamera();
        if (position == camera.position()) {
            yaw = camera.yRot();
            pitch = camera.xRot();
        }
        if (client.options.getCameraType().isFirstPerson())
            position = limit(client, position, position.subtract(Vec3.directionFromRotation(pitch, yaw).scale(4)));
        if (S.collisions.isEnabled()) {
            // A view right against a wall overlaps it, and a camera that starts inside a block is never stopped by it.
            Vec3 eyes = client.player.getEyePosition();
            position = eyes.add(collide(eyes, position.subtract(eyes)));
        }
    }

    private void moveBasic(double dt, float forward, float left, float lift) {
        double angle = Math.toRadians(yaw), sin = Math.sin(angle), cos = Math.cos(angle);
        Vec3 wanted = new Vec3(left * cos - forward * sin, lift, forward * cos + left * sin);
        if (wanted.lengthSqr() > 1) wanted = wanted.normalize();
        drift = drift.lerp(wanted.scale(S.cameraSpeed.getDouble()), 1 - Math.exp(-12 * dt));
        Vec3 step = drift.scale(dt);
        position = position.add(S.collisions.isEnabled() ? collide(position, step) : step);
    }

    private void frame(Minecraft client) {
        long now = System.nanoTime();
        double dt = Math.clamp((now - lastFrame) * 1e-9, 0, .05);
        lastFrame = now;
        var review = client.gui.screen() instanceof dev.vibe.fabric.screen.WorldTools.DeathReview view ? view : null;
        if (client.isPaused() || client.gui.screen() != null && review == null) return;
        if (!S.cameraRig.isEnabled()) stopPath();
        if (basic != S.camera.is("Basic")) {
            basic = !basic;
            drift = Vec3.ZERO;
            trail.clear();
            flight.reset(position.x, position.y, position.z, yaw);
        }
        if (!route.isEmpty()) {
            playTick(dt);
        } else {
            float forward = (client.options.keyUp.isDown() ? 1 : 0) - (client.options.keyDown.isDown() ? 1 : 0);
            float strafe = (client.options.keyLeft.isDown() ? 1 : 0) - (client.options.keyRight.isDown() ? 1 : 0);
            float lift = (client.options.keyJump.isDown() ? 1 : 0) - (client.options.keyShift.isDown() ? 1 : 0);
            if (review != null) {
                Vec3 keys = review.movement();
                forward = (float)keys.z;
                strafe = (float)keys.x;
                lift = (float)keys.y;
            }
            if (basic) {
                moveBasic(dt, forward, strafe, lift);
                return;
            }
            flight.step(dt, forward, -strafe, lift, S.flightMode.is("Angle"), S.rates.getDouble(), S.maxTilt.getDouble(),
                    S.thrust.getDouble(), S.drag.getDouble(), S.collisions.isEnabled() ? collisions : null);
        }
        position = new Vec3(flight.x, flight.y, flight.z);
        double tilt = route.isEmpty() ? S.cameraTilt.getDouble() : 0;
        yaw = (float)flight.cameraYaw(tilt);
        pitch = (float)flight.cameraPitch(tilt);
        if (basic || !S.droneTrail.isEnabled()) trail.clear();
        else {
            if (trail.isEmpty() || trail.getLast().point.distanceToSqr(position) > .0025) trail.addLast(new Trail(position, now));
            while (!trail.isEmpty() && (trail.size() > 256 || now - trail.getFirst().born > S.trailLifetime.getDouble() * 1e9))
                trail.removeFirst();
        }
    }

    public boolean play(Minecraft client, java.util.List<CameraRoute.Pose> points) {
        if (points.isEmpty() || points.stream().anyMatch(pose -> !CameraRoute.valid(client, pose))) return false;
        world = client.level;
        flying = true;
        OPTIONS.freecam.enabled().set("On");
        var first = points.getFirst();
        position = first.point();
        yaw = first.yaw();
        pitch = first.pitch();
        S.cameraRig.setEnabled(true);
        basic = S.camera.is("Basic");
        drift = Vec3.ZERO;
        flight.reset(position.x, position.y, position.z, yaw);
        flight.pose(position.x, position.y, position.z, yaw, pitch, first.roll());
        route = points.size() > 1 ? CameraRoute.frames(points) : java.util.List.of();
        elapsed = 0;
        segment = 0;
        lastFrame = System.nanoTime();
        trail.clear();
        return true;
    }

    public void stopPath() { route = java.util.List.of(); }

    private void playTick(double dt) {
        boolean fixed = S.rigMode.is("Fixed Speed");
        elapsed += dt;
        double value = fixed ? elapsed * S.rigSpeed.getDouble() : elapsed;
        while (segment + 2 < route.size()) {
            var next = route.get(segment + 1);
            if ((fixed ? next.distance() : next.time()) > value) break;
            segment++;
        }
        var a = route.get(segment);
        var b = route.get(segment + 1);
        double start = fixed ? a.distance() : a.time(), end = fixed ? b.distance() : b.time();
        float t = end == start ? 1 : (float)Math.clamp((value - start) / (end - start), 0, 1);
        Vec3 point = a.point().lerp(b.point(), t);
        Vec3 delta = point.subtract(position);
        if (S.rigCollision.isEnabled() && (!world.hasChunkAt(net.minecraft.core.BlockPos.containing(point))
                || collide(position, delta).distanceToSqr(delta) > 1e-8)) {
            stopPath();
            return;
        }
        flight.pose(point.x, point.y, point.z, CameraRoute.angle(a.yaw(), b.yaw(), t),
                CameraRoute.angle(a.pitch(), b.pitch(), t), CameraRoute.angle(a.roll(), b.roll(), t));
        if (segment + 2 == route.size() && t == 1) stopPath();
    }

    public float roll() { return drone() || flying && !route.isEmpty() ? (float)flight.roll() : 0; }

    public void droneHud(net.minecraft.client.gui.GuiGraphicsExtractor graphics) {
        if (!drone() || !S.droneHud.isEnabled()) return;
        new FreecamHud(graphics).draw(flight, S.flightMode.getValue(), S.cameraTilt.getDouble(),
                S.fov.getDouble(), S.collisions.isEnabled(), graphics.guiWidth(), graphics.guiHeight());
    }

    public boolean flying() { return flying; }
    /** Flying in Drone mode, with its own lens, HUD and model. */
    public boolean drone() { return flying && !basic; }

    public boolean turn(double x, double y) {
        if (!flying && !looking) return false;
        if (flying && !(basic && route.isEmpty())) {
            if (route.isEmpty()) flight.look(x * .15, y * .15, S.flightMode.is("Angle"));
            return true;
        }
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
            frame(client);
            Vec3 from = position;
            float a = yaw, b = pitch;
            if (!reviewing && !basic && !type.isFirstPerson()) {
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
        if (!flying) return;
        Vec3 at = position;
        int color = 0xff81d8f6;
        try (var collector = context.levelRenderer().collectPerFrameRenderThreadGizmos()) {
            for (int i = 1; i < preview.size(); i++) {
                Gizmos.line(preview.get(i - 1).point(), preview.get(i).point(), color, 1.5f);
            }
            if (basic || client.options.getCameraType().isFirstPerson()) return;
            Vec3 before = null;
            int index = 0;
            for (Trail sample : trail) {
                Vec3 point = sample.point;
                if (before != null) {
                    float t = (float)((System.nanoTime() * 2e-7 * S.speed.getDouble() + index * .018) % 1);
                    int ink = S.primary.getArgb();
                    if (S.mode.is("Rainbow")) ink = (ink & 0xff000000) | (java.awt.Color.HSBtoRGB(t, .65f, 1) & 0xffffff);
                    if (S.mode.is("Fade")) ink = VisualWorld.blend(ink, S.secondary.getArgb(), (float)(.5 - .5 * Math.cos(t * Math.TAU)));
                    float alpha = index / (float)trail.size();
                    if (S.fade.isEnabled()) alpha *= (float)Math.clamp((128 - point.distanceTo(at)) / 44.8, 0, 1);
                    if (S.glow.isEnabled()) Gizmos.line(before, point, VisualWorld.alpha(ink, .24f * alpha), S.width.getFloat() * 3);
                    Gizmos.line(before, point, VisualWorld.alpha(ink, alpha), S.width.getFloat());
                }
                before = point;
                index++;
            }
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
