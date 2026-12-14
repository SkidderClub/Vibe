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
    private static final int LIMIT = 32;

    public record Pose(Identifier dimension, Vec3 point, float yaw, float pitch, float roll, double seconds) {
        public String description() {
            return String.format(Locale.ROOT, "%.1f, %.1f, %.1f   ·   %.0f° / %.0f° · %.1fs", point.x, point.y, point.z, yaw, pitch, seconds);
        }
    }

    private CameraRoute() { }

    public static List<Pose> saved() {
        var result = new ArrayList<Pose>();
        String raw = VibeFabric.MODULES.visuals.flight.rigData.getValue();
        if (raw.stripLeading().startsWith("[")) {
            try {
                for (var element : com.google.gson.JsonParser.parseString(raw).getAsJsonArray()) {
                    if (result.size() >= LIMIT) break;
                    var obj = element.getAsJsonObject();
                    var dimension = Identifier.tryParse(obj.get("world").getAsString());
                    Vec3 point = new Vec3(obj.get("x").getAsDouble(), obj.get("y").getAsDouble(), obj.get("z").getAsDouble());
                    float yaw = obj.get("yaw").getAsFloat(), pitch = obj.get("pitch").getAsFloat();
                    float roll = obj.get("roll").getAsFloat();
                    double seconds = obj.get("seconds").getAsDouble();
                    if (dimension != null && isFinite(point) && Float.isFinite(yaw) && Math.abs(pitch) <= 90
                            && Math.abs(roll) <= 180 && seconds >= .1 && seconds <= 120)
                        result.add(new Pose(dimension, point, yaw, pitch, roll, seconds));
                }
            } catch (RuntimeException invalid) { return List.of(); }
            return List.copyOf(result);
        }
        return readPrevious(raw, 3);
    }

    public static String convert(String raw, int seconds) {
        return encode(readPrevious(raw, Math.clamp(seconds, 1, 15)));
    }

    private static List<Pose> readPrevious(String raw, int seconds) {
        var result = new ArrayList<Pose>();
        for (String line : raw.split(";")) {
            if (result.size() == LIMIT) break;
            String[] fields = line.split(",");
            if (fields.length != 6) continue;
            try {
                var dimension = Identifier.tryParse(fields[0]);
                var point = new Vec3(Double.parseDouble(fields[1]), Double.parseDouble(fields[2]), Double.parseDouble(fields[3]));
                float yaw = Float.parseFloat(fields[4]), pitch = Float.parseFloat(fields[5]);
                if (dimension != null && isFinite(point) && Float.isFinite(yaw) && Float.isFinite(pitch))
                    result.add(new Pose(dimension, point, Mth.wrapDegrees(yaw), Math.clamp(pitch, -90, 90), 0, seconds));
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
        if (current.size() == LIMIT) return;
        var camera = client.gameRenderer.mainCamera();
        current.add(new Pose(client.level.dimension().identifier(), camera.position(), camera.yRot(), camera.xRot(), VibeFabric.CAMERA.roll(), 2));
        save(current);
    }

    public static void remove(int index) {
        var poses = new ArrayList<>(saved());
        if (index >= 0 && index < poses.size()) {
            poses.remove(index);
            save(poses);
        }
    }

    public static void move(int index, int delta) {
        var poses = new ArrayList<>(saved());
        if (index + delta < 0 || index + delta >= poses.size()) return;
        java.util.Collections.swap(poses, index, index + delta);
        save(poses);
    }

    public static boolean edit(int index, String value) {
        try {
            String[] fields = value.trim().split("[, ]+");
            if (fields.length != 7) return false;
            double[] v = java.util.Arrays.stream(fields).mapToDouble(Double::parseDouble).toArray();
            if (!java.util.Arrays.stream(v).allMatch(Double::isFinite) || Math.abs(v[0]) > 30000000 || Math.abs(v[2]) > 30000000
                    || Math.abs(v[1]) > 2048 || Math.abs(v[3]) > 360000 || Math.abs(v[4]) > 90 || Math.abs(v[5]) > 180
                    || v[6] < .1 || v[6] > 120) return false;
            var poses = new ArrayList<>(saved());
            poses.set(index, new Pose(poses.get(index).dimension, new Vec3(v[0], v[1], v[2]),
                    (float)v[3], (float)v[4], (float)v[5], v[6]));
            save(poses);
            return true;
        } catch (NumberFormatException invalid) { return false; }
    }

    private static String encode(List<Pose> points) {
        var data = new com.google.gson.JsonArray();
        for (Pose pose : points) {
            var obj = new com.google.gson.JsonObject();
            obj.addProperty("world", pose.dimension.toString());
            obj.addProperty("x", pose.point.x);
            obj.addProperty("y", pose.point.y);
            obj.addProperty("z", pose.point.z);
            obj.addProperty("yaw", pose.yaw);
            obj.addProperty("pitch", pose.pitch);
            obj.addProperty("roll", pose.roll);
            obj.addProperty("seconds", pose.seconds);
            data.add(obj);
        }
        return data.toString();
    }

    private static void save(List<Pose> points) {
        VibeFabric.MODULES.visuals.flight.rigData.setValue(encode(points));
        VibeFabric.saveSettings();
    }

    public static boolean valid(Minecraft client, Pose pose) {
        return client.level != null && client.player != null && client.level.dimension().identifier().equals(pose.dimension)
                && client.player.position().distanceToSqr(pose.point) <= 160 * 160;
    }

    record Frame(Vec3 point, float yaw, float pitch, float roll, double time, double distance) {}

    static List<Frame> frames(List<Pose> poses) {
        if (poses.isEmpty()) return List.of();
        var result = new ArrayList<Frame>();
        var first = poses.getFirst();
        result.add(new Frame(first.point, first.yaw, first.pitch, first.roll, 0, 0));
        double elapsed = 0, distance = 0;
        for (int i = 0; i + 1 < poses.size(); i++) {
            Vec3 a = poses.get(Math.max(0, i - 1)).point;
            Pose b = poses.get(i), c = poses.get(i + 1);
            Vec3 d = poses.get(Math.min(poses.size() - 1, i + 2)).point;
            for (int step = 1; step <= 32; step++) {
                float t = step / 32f;
                Vec3 point = new Vec3(curve(a.x,b.point.x,c.point.x,d.x,t), curve(a.y,b.point.y,c.point.y,d.y,t),
                        curve(a.z,b.point.z,c.point.z,d.z,t));
                distance += result.getLast().point.distanceTo(point);
                result.add(new Frame(point, angle(b.yaw,c.yaw,t), angle(b.pitch,c.pitch,t), angle(b.roll,c.roll,t),
                        elapsed + b.seconds * t, distance));
            }
            elapsed += b.seconds;
        }
        return result;
    }

    private static double curve(double a, double b, double c, double d, double t) {
        return .5 * (2*b + (-a+c)*t + (2*a-5*b+4*c-d)*t*t + (-a+3*b-3*c+d)*t*t*t);
    }

    static float angle(float a, float b, float t) { return a + Mth.wrapDegrees(b - a) * t; }
}
