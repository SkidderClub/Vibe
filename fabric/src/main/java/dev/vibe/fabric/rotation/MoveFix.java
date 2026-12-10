package dev.vibe.fabric.rotation;

import dev.vibe.combat.RotationMath;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.movement.OrbitSteering;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;

/** Shared rotation ownership with native movement and camera state kept independent. */
public final class MoveFix {
    public record Angles(float yaw, float pitch) { }
    private record Request(String owner, int priority, long expires, Angles angles) { }

    private static LocalPlayer player;
    private static Request request;
    private static Angles returning;
    private static long tick;

    private MoveFix() { }

    /** Rotation producers refresh their request each tick and release it when they stop. */
    public static boolean request(LocalPlayer source, String owner, int priority, float yaw, float pitch) {
        if (source == null || source != player || owner == null || !VibeFabric.MODULES.moveFix.active()
                || !Float.isFinite(yaw) || !Float.isFinite(pitch) || source.isPassenger()) return false;
        if (request != null && !request.owner().equals(owner) && request.priority() >= priority) return false;
        Angles current = angles(source);
        request = new Request(owner, priority, tick + 1, new Angles(
                RotationMath.nearest(yaw, current.yaw()), RotationMath.clamp(pitch, -90, 90)));
        returning = null;
        return true;
    }

    public static void release(String owner) {
        if (request != null && request.owner().equals(owner)) {
            returning = VibeFabric.MODULES.smoothReturn.on() ? request.angles() : null;
            request = null;
        }
    }

    public static void tick(Minecraft client) {
        tick++;
        if (player != client.player || client.level == null || client.player == null || client.player.isPassenger() || !VibeFabric.MODULES.moveFix.active()) {
            player = client.player;
            request = null;
            returning = null;
            return;
        }
        if (request != null && tick > request.expires()) release(request.owner());
        if (returning == null) return;
        float speed = VibeFabric.MODULES.returnSpeed.number();
        float yaw = RotationMath.difference(player.getYRot(), returning.yaw());
        float pitch = player.getXRot() - returning.pitch();
        returning = Math.abs(yaw) <= speed && Math.abs(pitch) <= speed ? null : new Angles(
                returning.yaw() + RotationMath.clamp(yaw, -speed, speed),
                returning.pitch() + RotationMath.clamp(pitch, -speed, speed));
    }

    public static Angles angles(LocalPlayer source) {
        if (source == player && VibeFabric.MODULES.moveFix.active() && !source.isPassenger()) {
            if (request != null) return request.angles();
            if (returning != null) return returning;
        }
        return new Angles(source.getYRot(), source.getXRot());
    }

    public static Vec2 movement(LocalPlayer source, Vec2 input) {
        float camera = source.getYRot(), requested = angles(source).yaw();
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

    private static Vec2 closestKeys(Vec2 input, float fromYaw, float toYaw) {
        double heading = Math.toRadians(fromYaw);
        double x = input.x * Math.cos(heading) - input.y * Math.sin(heading);
        double z = input.x * Math.sin(heading) + input.y * Math.cos(heading);
        float[] keys = OrbitSteering.keys(x, z, toYaw);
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
