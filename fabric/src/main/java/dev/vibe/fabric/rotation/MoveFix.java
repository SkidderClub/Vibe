package dev.vibe.fabric.rotation;

import dev.vibe.aiaura.MouseMath;
import dev.vibe.combat.RotationMath;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.JumpLeagueModule;
import dev.vibe.movement.OrbitSteering;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;

/** Shared rotation ownership with native movement and camera state kept independent. */
public final class MoveFix {
    public record Angles(float yaw, float pitch) { }
    private record Request(String owner, int priority, long expires, Angles angles, String correction) { }
    /** A speed of NaN leaves the way back to the general settings. */
    private record Return(String owner, Angles angles, String correction, float speed) { }
    private record ForcedMove(String owner, float forward, float strafe, boolean jump, long expires) { }
    private record MovementFrame(Vec2 vector, float yaw, Vec2 cameraInput) { }

    public static final int FALLBACK_PRIORITY = Integer.MIN_VALUE + 1;

    private static LocalPlayer player;
    private static Request request;
    private static ForcedMove forcedMove;
    private static MovementFrame movementFrame;
    private static Return returning;
    private static Angles previous;
    private static long tick;
    private static int backTicks;

    private MoveFix() { }

    /** Rotation producers refresh their request each tick and release it when they stop. */
    public static boolean request(LocalPlayer source, String owner, int priority, float yaw, float pitch) {
        return request(source, owner, priority, yaw, pitch, null);
    }

    /** A module can pin correction for its own turn and the matching return, without editing global settings. */
    public static boolean request(LocalPlayer source, String owner, int priority, float yaw, float pitch, String correction) {
        if (source == null || source != player || owner == null
                || !Float.isFinite(yaw) || !Float.isFinite(pitch) || source.isPassenger()
                || !VibeFabric.MODULES.guiMove.permitsRotation(Minecraft.getInstance().gui.screen())) return false;
        if (request != null && !request.owner().equals(owner) && request.priority() >= priority) return false;
        Angles current = angles(source);
        request = new Request(owner, priority, tick + 1, new Angles(
                RotationMath.nearest(yaw, current.yaw()), RotationMath.clamp(pitch, -90, 90)), correction);
        returning = null;
        backTicks = 0;
        return true;
    }

    public static boolean requestFallback(LocalPlayer source, String owner, float yaw, float pitch) {
        return request(source, owner, FALLBACK_PRIORITY, yaw, pitch);
    }

    public static boolean hasOtherRotationOwner(String owner) {
        return request != null && !request.owner().equals(owner);
    }

    public static boolean ownsRotation(String owner) {
        return request != null && request.owner().equals(owner);
    }

    public static void discardOwnedState(String owner) {
        boolean ownsRequest = request != null && request.owner().equals(owner);
        boolean ownsReturn = returning != null && returning.owner().equals(owner);
        if (!ownsRequest && !ownsReturn) return;
        request = null;
        returning = null;
        previous = null;
        backTicks = 0;
    }

    public static void release(String owner) { release(owner, Float.NaN); }

    /** @param speed degrees per tick on the way back to the camera, 0 to jump there */
    public static void release(String owner, float speed) {
        if (request != null && request.owner().equals(owner)) {
            // A screen that stops a rotation module must not also turn the player back to the camera.
            returning = !Float.isNaN(speed) || VibeFabric.MODULES.smoothReturn.on() || Minecraft.getInstance().gui.screen() != null
                    ? new Return(owner, request.angles(), request.correction(), speed) : null;
            request = null;
            backTicks = 0;
        }
    }

    public static void setForcedMovement(String owner, float forward, float strafe, boolean jump) {
        if (owner == null) return;
        forcedMove = new ForcedMove(owner, forward, strafe, jump, tick + 1);
    }

    public static void clearForcedMovement(String owner) {
        if (forcedMove != null && forcedMove.owner().equals(owner)) forcedMove = null;
    }

    public static boolean hasForcedMovement() {
        return forcedMove != null && tick <= forcedMove.expires();
    }

    public static boolean ownsForcedMovement(String owner) {
        return forcedMove != null && forcedMove.owner().equals(owner) && tick <= forcedMove.expires();
    }

    public static Vec2 forcedVector() {
        return hasForcedMovement() ? new Vec2(forcedMove.strafe(), forcedMove.forward()) : null;
    }

    public static boolean forcedJump() {
        return hasForcedMovement() && forcedMove.jump();
    }

    /** Resolve the input after GUI and movement modules have supplied their keys. */
    public static void applyMovement(LocalPlayer source, Input sampledKeys) {
        movementFrame = null;
        if (!canCorrect(source)) return;
        float camera = source.getYRot();
        float yaw = requestedMovementYaw(source, camera);
        Input keys = source.input.keyPresses;
        Vec2 vector;
        Vec2 cameraInput = source.input.getMoveVector();
        Vec2 forced = forcedVector();
        if (forced != null) {
            vector = forced;
            cameraInput = rebase(forced, yaw, camera);
            keys = new Input(forced.y > .2f, forced.y < -.2f, forced.x > .2f, forced.x < -.2f,
                    keys.jump() || forcedJump(), keys.shift(), keys.sprint());
        } else {
            Vec2 direction = keyVector(keys);
            if (silent() && camera != yaw) keys = correctedInput(keys, camera, yaw);
            Vec2 corrected = keyVector(keys);
            vector = direction.equals(corrected) && direction.equals(keyVector(sampledKeys))
                    ? source.input.getMoveVector() : corrected.normalized();
        }
        source.input.keyPresses = keys;
        movementFrame = new MovementFrame(vector, yaw, cameraInput);
    }

    public static void tick(Minecraft client) {
        tick++;
        movementFrame = null;
        if (player != client.player || client.level == null || client.player == null || client.player.isPassenger()
                || !VibeFabric.MODULES.guiMove.permitsRotation(client.gui.screen())) {
            player = client.player;
            request = null;
            forcedMove = null;
            returning = null;
            previous = null;
            backTicks = 0;
            return;
        }
        previous = active();
        if (request != null && tick > request.expires()) release(request.owner());
        if (forcedMove != null && tick > forcedMove.expires()) forcedMove = null;
        if (returning == null || client.gui.screen() != null) return;
        boolean ownSpeed = !Float.isNaN(returning.speed());
        if (!ownSpeed && !VibeFabric.MODULES.smoothReturn.on()) { returning = null; return; }
        var limits = VibeFabric.MODULES.returnSpeed;
        float speed = ownSpeed ? returning.speed() : (float)(limits.lower() + ThreadLocalRandom.current().nextDouble() * (limits.upper() - limits.lower()));
        if (speed <= 0) { returning = null; return; }
        float limit = speed * Math.min(1, ++backTicks / 3F);
        float sensitivity = client.options.sensitivity().get().floatValue();
        float step = MouseMath.step(sensitivity);
        Angles from = returning.angles();
        float yaw = MouseMath.angle(from.yaw(), backCounts(RotationMath.difference(player.getYRot(), from.yaw()), limit, step), sensitivity);
        float pitch = MouseMath.pitch(from.pitch(), backCounts(player.getXRot() - from.pitch(), limit, step), sensitivity);
        if (Math.abs(RotationMath.difference(player.getYRot(), yaw)) + Math.abs(player.getXRot() - pitch) >= 1) {
            returning = new Return(returning.owner(), new Angles(yaw, pitch), returning.correction(), returning.speed());
        } else {
            float turn = Math.round((yaw - player.getYRot()) / 360F) * 360F;
            if (turn != 0) {
                player.setYRot(player.getYRot() + turn);
                player.yRotO += turn;
                player.setYHeadRot(player.getYHeadRot() + turn);
                player.yHeadRotO += turn;
                player.yBodyRot += turn;
                player.yBodyRotO += turn;
            }
            returning = null;
        }
    }

    private static int backCounts(float delta, float limit, float step) {
        float move = delta * .3F, least = Math.min(Math.abs(delta), 1.5F);
        if (Math.abs(move) < least) move = Math.signum(delta) * least;
        return Math.round(RotationMath.clamp(move, -limit, limit) / step);
    }

    private static Angles active() {
        if (request != null) return request.angles();
        return returning == null ? null : returning.angles();
    }

    public static Angles angles(LocalPlayer source) {
        Angles angles = source == player && !source.isPassenger() ? active() : null;
        return angles == null ? new Angles(source.getYRot(), source.getXRot()) : angles;
    }

    public static Angles rendered(LocalPlayer source, float partial) {
        if (source != player || source.isPassenger() || !VibeFabric.MODULES.rotateModel.on()) return null;
        Angles now = active();
        if (now == null && previous == null) return null;
        Angles from = previous == null ? new Angles(source.yRotO, source.xRotO) : previous;
        Angles to = now == null ? new Angles(source.getYRot(), source.getXRot()) : now;
        return new Angles(Mth.rotLerp(partial, from.yaw(), to.yaw()), Mth.lerp(partial, from.pitch(), to.pitch()));
    }

    public static Angles raycast(LocalPlayer source) {
        return source == player && !source.isPassenger() && VibeFabric.MODULES.rotationRaycast.on() ? active() : null;
    }

    public static boolean permitsSprint(LocalPlayer source) {
        if (source != player || !correction().equals("Prevent Backwards Sprinting")) return true;
        Angles angles = active();
        Vec2 input = source.input.getMoveVector();
        if (angles == null || input.equals(Vec2.ZERO)) return true;
        float movement = (float)Math.toDegrees(Math.atan2(input.y, input.x)) - 90 + source.getYRot();
        return Math.abs(RotationMath.difference(angles.yaw(), movement)) <= 45;
    }

    private static boolean canCorrect(LocalPlayer source) {
        return source == player && !source.isPassenger() && (!VibeFabric.CAMERA.flying() || drives());
    }

    /** Jump League walks the player by itself, also while the camera is flying somewhere else. */
    private static boolean drives() { return request != null && request.owner().equals(JumpLeagueModule.OWNER); }

    private static String correction() {
        String override = request != null ? request.correction() : returning != null ? returning.correction() : null;
        return override == null ? VibeFabric.MODULES.correction.value() : override;
    }

    private static boolean silent() {
        return "Silent".equals(correction());
    }

    private static float requestedMovementYaw(LocalPlayer source, float camera) {
        if (hasForcedMovement() || silent() || "Strict".equals(correction()))
            return angles(source).yaw();
        return camera;
    }

    public static float movementYaw(LocalPlayer source, float camera) {
        if (!canCorrect(source)) return camera;
        return movementFrame == null ? requestedMovementYaw(source, camera) : movementFrame.yaw();
    }

    public static Vec2 resolvedVector(LocalPlayer source, Vec2 original) {
        return canCorrect(source) && movementFrame != null ? movementFrame.vector() : original;
    }

    /** Input captured before rotation correction, for modules that set world velocity themselves. */
    public static Vec2 cameraInput(LocalPlayer source, Vec2 original) {
        return canCorrect(source) && movementFrame != null ? movementFrame.cameraInput() : original;
    }

    public static boolean forwardImpulse(LocalPlayer source, boolean original) {
        return canCorrect(source) && movementFrame != null ? movementFrame.vector().y > 1e-5f : original;
    }

    /** Camera-space movement for callers such as ledge prediction. */
    public static Vec2 movement(LocalPlayer source, Vec2 original) {
        if (!canCorrect(source)) return original;
        float camera = source.getYRot(), yaw = movementYaw(source, camera);
        Vec2 vector = resolvedVector(source, original);
        if (movementFrame == null) {
            if (hasForcedMovement()) vector = forcedVector();
            else if (silent() && camera != yaw) vector = closestKeys(original, camera, yaw).normalized();
        }
        return rebase(vector, yaw, camera);
    }

    static Input correctedInput(Input input, float camera, float requested) {
        Vec2 intent = keyVector(input);
        if (camera == requested || intent.equals(Vec2.ZERO)) return input;
        Vec2 keys = closestKeys(intent, camera, requested);
        return new Input(keys.y > 0, keys.y < 0, keys.x > 0, keys.x < 0,
                input.jump(), input.shift(), input.sprint());
    }

    private static Vec2 keyVector(Input input) {
        return new Vec2((input.left() ? 1 : 0) - (input.right() ? 1 : 0),
                (input.forward() ? 1 : 0) - (input.backward() ? 1 : 0));
    }

    static Vec2 closestKeys(Vec2 input, float fromYaw, float toYaw) {
        if (input.equals(Vec2.ZERO)) return input;
        Vec2 world = rebase(input, fromYaw, 0);
        // Modern Minecraft normalizes diagonal input. Compare headings of
        // normalized candidates so diagonals and cardinal keys are weighted equally.
        float[] keys = OrbitSteering.keys(world.x, world.y, toYaw);
        return new Vec2(keys[1], keys[0]);
    }

    /** Convert a movement vector between two yaw frames without changing its magnitude. */
    static Vec2 rebase(Vec2 input, float fromYaw, float toYaw) {
        if (fromYaw == toYaw || input.equals(Vec2.ZERO)) return input;
        double heading = Math.toRadians(fromYaw);
        double x = input.x * Math.cos(heading) - input.y * Math.sin(heading);
        double z = input.x * Math.sin(heading) + input.y * Math.cos(heading);
        float[] keys = OrbitSteering.analogKeys(x, z, toYaw);
        return new Vec2(keys[1], keys[0]);
    }
}
