package dev.vibe.fabric.render;

import dev.vibe.fabric.VibeFabric;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

public final class CameraRoute {
    private static final int LIMIT = 18;

    public record Pose(Identifier dimension, Vec3 point, float yaw, float pitch) {
        public String description() {
            return String.format(Locale.ROOT, "%.1f, %.1f, %.1f   ·   %.0f° / %.0f°", point.x, point.y, point.z, yaw, pitch);
        }
    }

    private CameraRoute() { }

    public static List<Pose> saved() {
        var result = new ArrayList<Pose>();
        for (String line : VibeFabric.MODULES.visuals.cameraRoute.value().split(";")) {
            if (result.size() == LIMIT) break;
            String[] fields = line.split(",");
            if (fields.length != 6) continue;
            try {
                var dimension = Identifier.tryParse(fields[0]);
                var point = new Vec3(Double.parseDouble(fields[1]), Double.parseDouble(fields[2]), Double.parseDouble(fields[3]));
                float yaw = Float.parseFloat(fields[4]), pitch = Float.parseFloat(fields[5]);
                if (dimension != null && isFinite(point) && Float.isFinite(yaw) && Float.isFinite(pitch))
                    result.add(new Pose(dimension, point, Mth.wrapDegrees(yaw), Math.clamp(pitch, -90, 90)));
            } catch (NumberFormatException ignored) { }
        }
        return List.copyOf(result);
    }

    private static boolean isFinite(Vec3 point) {
        return Double.isFinite(point.x) && Double.isFinite(point.y) && Double.isFinite(point.z);
    }

    public static void add(Minecraft client) {
        if (client.level == null || client.player == null) return;
        var current = new ArrayList<>(saved());
        if (current.size() == LIMIT) current.removeFirst();
        var camera = client.gameRenderer.mainCamera();
        current.add(new Pose(client.level.dimension().identifier(), camera.position(), camera.yRot(), camera.xRot()));
        save(current);
    }

    public static void remove(int index) {
        var poses = new ArrayList<>(saved());
        if (index >= 0 && index < poses.size()) {
            poses.remove(index);
            save(poses);
        }
    }

    private static void save(List<Pose> points) {
        var data = new StringBuilder();
        for (Pose pose : points) {
            if (!data.isEmpty()) data.append(';');
            data.append(pose.dimension).append(',').append(pose.point.x).append(',').append(pose.point.y)
                    .append(',').append(pose.point.z).append(',').append(pose.yaw).append(',').append(pose.pitch);
        }
        VibeFabric.MODULES.visuals.cameraRoute.set(data.toString());
        VibeFabric.saveSettings();
    }

    public static boolean valid(Minecraft client, Pose pose) {
        return client.level != null && client.player != null && client.level.dimension().identifier().equals(pose.dimension)
                && client.player.position().distanceToSqr(pose.point) <= 160 * 160;
    }

    static Pose interpolate(Pose a, Pose b, float t) {
        float eased = t * t * (3 - 2 * t);
        return new Pose(a.dimension, a.point.lerp(b.point, eased),
                a.yaw + Mth.wrapDegrees(b.yaw - a.yaw) * eased, Mth.lerp(eased, a.pitch, b.pitch));
    }
}
