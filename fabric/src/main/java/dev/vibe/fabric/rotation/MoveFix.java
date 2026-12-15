package dev.vibe.fabric.rotation;

import dev.vibe.aiaura.MouseMath;
import dev.vibe.combat.RotationMath;
import dev.vibe.fabric.VibeFabric;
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
    private record Request(String owner, int priority, long expires, Angles angles) { }
    private record Return(String owner, Angles angles) { }
    private record ForcedMove(String owner, float forward, float strafe, boolean jump, long expires) { }

    public static final int FALLBACK_PRIORITY = Integer.MIN_VALUE + 1;

    private static LocalPlayer player;
    private static Request request;
    private static ForcedMove forcedMove;
    private static Return returning;
    private static Angles previous;
    private static long tick;
    private static int backTicks;

    private MoveFix() { }

    /** Rotation producers refresh their request each tick and release it when they stop. */
    public static boolean request(LocalPlayer source, String owner, int priority, float yaw, float pitch) {
        if (source == null || source != player || owner == null
                || !Float.isFinite(yaw) || !Float.isFinite(pitch) || source.isPassenger()
                || !VibeFabric.MODULES.guiMove.permitsRotation(Minecraft.getInstance().gui.screen())) return false;
        if (request != null && !request.owner().equals(owner) && request.priority() >= priority) return false;
        Angles current = angles(source);
        request = new Request(owner, priority, tick + 1, new Angles(
                RotationMath.nearest(yaw, current.yaw()), RotationMath.clamp(pitch, -90, 90)));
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

    public static void discardOwnedState(String owner) {
        boolean ownsRequest = request != null && request.owner().equals(owner);
        boolean ownsReturn = returning != null && returning.owner().equals(owner);
        if (!ownsRequest && !ownsReturn) return;
        request = null;
        returning = null;
        previous = null;
        backTicks = 0;
    }

    public static void release(String owner) {
        if (request != null && request.owner().equals(owner)) {
            returning = VibeFabric.MODULES.smoothReturn.on() ? new Return(owner, request.angles()) : null;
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

    public static void applyForcedKeys(LocalPlayer source) {
        Vec2 v = forcedVector();
        if (v == null || source != player || VibeFabric.CAMERA.flying()) return;
        Input old = source.input.keyPresses;
        source.input.keyPresses = new Input(v.y > .2f, v.y < -.2f, v.x > .2f, v.x < -.2f,
                old.jump() || forcedJump(), old.shift(), old.sprint());
    }

    public static void tick(Minecraft client) {
        tick++;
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
        if (returning == null) return;
        if (!VibeFabric.MODULES.smoothReturn.on()) { returning = null; return; }
        var limits = VibeFabric.MODULES.returnSpeed;
        float speed = (float)(limits.lower() + ThreadLocalRandom.current().nextDouble() * (limits.upper() - limits.lower()));
        if (speed <= 0) { returning = null; return; }
        float limit = speed * Math.min(1, ++backTicks / 3F);
        float sensitivity = client.options.sensitivity().get().floatValue();
        float step = MouseMath.step(sensitivity);
        Angles from = returning.angles();
        float yaw = MouseMath.angle(from.yaw(), backCounts(RotationMath.difference(player.getYRot(), from.yaw()), limit, step), sensitivity);
        float pitch = MouseMath.pitch(from.pitch(), backCounts(player.getXRot() - from.pitch(), limit, step), sensitivity);
        if (Math.abs(RotationMath.difference(player.getYRot(), yaw)) + Math.abs(player.getXRot() - pitch) >= 1) {
            returning = new Return(returning.owner(), new Angles(yaw, pitch));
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
        if (source != player || !VibeFabric.MODULES.correction.value().equals("Prevent Backwards Sprinting")) return true;
        Angles angles = active();
        Vec2 input = source.input.getMoveVector();
        if (angles == null || input.equals(Vec2.ZERO)) return true;
        float movement = (float)Math.toDegrees(Math.atan2(input.y, input.x)) - 90 + source.getYRot();
        return Math.abs(RotationMath.difference(angles.yaw(), movement)) <= 45;
    }

    public static Vec2 movement(LocalPlayer source, Vec2 input) {
        float camera = source.getYRot(), requested = angles(source).yaw();
        // Forced vectors are already in the requested yaw frame.
        if (source == player && hasForcedMovement() && !VibeFabric.CAMERA.flying())
            return rebase(forcedVector(), requested, camera);
        if (camera == requested || input.equals(Vec2.ZERO)) return input;
        return switch (VibeFabric.MODULES.correction.value()) {
            case "Direct" -> rebase(input, requested, camera);
            case "Silent" -> {
                Vec2 corrected = closestKeys(input, camera, requested);
                float scale = (float)(Math.hypot(input.x, input.y) / Math.hypot(corrected.x, corrected.y));
                yield rebase(new Vec2(corrected.x * scale, corrected.y * scale), requested, camera);
            }
            default -> input;
        };
    }

    public static Input input(LocalPlayer source, Input original) {
        if (source == player && hasForcedMovement()) return original;
        float camera = source.getYRot(), requested = angles(source).yaw();
        if (camera == requested || !"Silent".equals(VibeFabric.MODULES.correction.value())) return original;
        return correctedInput(original, camera, requested);
    }

    static Input correctedInput(Input input, float camera, float requested) {
        Vec2 intent = new Vec2((input.left() ? 1 : 0) - (input.right() ? 1 : 0),
                (input.forward() ? 1 : 0) - (input.backward() ? 1 : 0));
        if (intent.equals(Vec2.ZERO)) return input;
        Vec2 keys = closestKeys(intent, camera, requested);
        return new Input(keys.y > 0, keys.y < 0, keys.x > 0, keys.x < 0,
                input.jump(), input.shift(), input.sprint());
    }

    static Vec2 closestKeys(Vec2 input, float fromYaw, float toYaw) {
        // Legacy compares nine equally spaced key pairs at the input scale.
        // In the requested yaw frame that is nearest-grid rounding per axis.
        float scale = Math.max(Math.abs(input.x), Math.abs(input.y));
        if (scale == 0) return Vec2.ZERO;
        Vec2 local = rebase(input, fromYaw, toYaw);
        return new Vec2(key(local.x, scale), key(local.y, scale));
    }

    private static int key(float component, float scale) {
        return component < -scale * .5f ? -1 : component > scale * .5f ? 1 : 0;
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
