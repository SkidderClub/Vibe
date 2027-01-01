package dev.vibe.fabric.companion;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.imageio.ImageIO;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** A GLB file with a skeleton and named clips. It stands on Y 0, looks along +Z and is measured in metres. */
public final class RiggedModel {
    private static final int GLB = 0x46546C67, JSON = 0x4E4F534A, BIN = 0x004E4942;
    private static final long MAX_BYTES = 64L << 20;
    private static final int MAX_TRIANGLES = 120_000;
    /** Per joint: translation, rotation, scale. */
    static final int POSE = 10;

    /** Convert decoded images on the loader thread, in the byte order NativeImage expects. */
    public record Texture(int width, int height, byte[] rgba) {
        static Texture from(BufferedImage image) {
            int w = image.getWidth(), h = image.getHeight();
            byte[] data = new byte[w * h * 4];
            int[] row = new int[w];
            int index = 0;
            for (int y = 0; y < h; y++) {
                image.getRGB(0, y, w, 1, row, 0, w);
                for (int argb : row) {
                    data[index++] = (byte)(argb >>> 16);
                    data[index++] = (byte)(argb >>> 8);
                    data[index++] = (byte)argb;
                    data[index++] = (byte)(argb >>> 24);
                }
            }
            return new Texture(w, h, data);
        }
    }

    /** Corners of the triangles, three indices each, that share a texture. */
    public record Part(int[] corners, Texture texture, int color, boolean shirt) { }
    /** Corners of the shirt that a print covers, with a picture position for each of them. */
    public record Print(int[] corners, float[] uv, float size) { }
    private record Channel(int node, int at, float[] times, float[] values, boolean step) { }
    public record Clip(String name, float seconds, List<Object> channels) { }

    public final List<Part> parts = new ArrayList<>();
    public final Map<String, Clip> clips = new LinkedHashMap<>();
    /** Skinned for the last pose: x, y, z and the normal of every corner. */
    public float[] skinned;
    public float[] uv;
    public int[] colors;
    public float height, floor;

    private float[] rest;
    private int[] influences;
    private float[] influence;
    private int[] parents, order, joints;
    private boolean[] upper;
    private Matrix4f[] inverse, global;
    private float[] bind;
    private int head = -1, neck = -1;
    /** The top of the head on the standing model, and what moves it. */
    private Vector3f crown;
    private final Matrix4f crownTurn = new Matrix4f();
    private Proportions.Part[] body;
    /** The direction of the bone, to the side and to the front, in the space of the joint. */
    private Vector3f[][] axes;
    private int[] first;

    private JsonObject root;
    private ByteBuffer bin;

    private RiggedModel() { }

    public static RiggedModel load(Path file) throws IOException {
        if (Files.size(file) > MAX_BYTES) throw new IOException("the file is larger than 64 MB");
        return read(Files.readAllBytes(file));
    }

    static RiggedModel bundled(String name) throws IOException {
        try (var in = RiggedModel.class.getResourceAsStream("/assets/vibe/companion/" + name + ".glb")) {
            if (in == null) throw new IOException("it is missing from this copy of Vibe");
            return read(in.readAllBytes());
        }
    }

    static RiggedModel read(byte[] bytes) throws IOException {
        var model = new RiggedModel();
        try {
            model.parse(ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN));
        } catch (RuntimeException error) {
            throw new IOException("the file is damaged or uses something Vibe can't read", error);
        }
        model.root = null;
        model.bin = null;
        return model;
    }

    private void parse(ByteBuffer data) throws IOException {
        if (data.remaining() < 20 || data.getInt() != GLB) throw new IOException("it is not a GLB file");
        if (data.getInt() != 2) throw new IOException("it is not glTF 2.0");
        data.getInt();
        while (data.remaining() >= 8) {
            int length = data.getInt(), type = data.getInt();
            var chunk = data.slice(data.position(), length).order(ByteOrder.LITTLE_ENDIAN);
            data.position(data.position() + length);
            if (type == JSON) {
                byte[] text = new byte[length];
                chunk.get(text);
                root = JsonParser.parseString(new String(text, StandardCharsets.UTF_8)).getAsJsonObject();
            } else if (type == BIN) bin = chunk;
        }
        if (root == null || bin == null) throw new IOException("it is not a GLB file");
        if (array(root, "skins").isEmpty()) throw new IOException("it has no skeleton, so it can't be animated");
        nodes();
        meshes();
        clips();
        body = new Proportions.Part[parents.length];
        for (int i = 0; i < body.length; i++) body[i] = Proportions.Part.of(name(i));
        apply(rest.clone(), 0, 0);
        bounds();
        axes();
    }

    private void nodes() throws IOException {
        var nodes = array(root, "nodes");
        int count = nodes.size();
        rest = new float[count * POSE];
        parents = new int[count];
        global = new Matrix4f[count];
        Arrays.fill(parents, -1);
        for (int i = 0; i < count; i++) {
            var node = nodes.get(i).getAsJsonObject();
            global[i] = new Matrix4f();
            float[] move = floats(node, "translation", 0, 0, 0), turn = floats(node, "rotation", 0, 0, 0, 1), size = floats(node, "scale", 1, 1, 1);
            if (node.has("matrix")) {
                var matrix = new Matrix4f().set(floats(node, "matrix"));
                var t = matrix.getTranslation(new Vector3f());
                var s = matrix.getScale(new Vector3f());
                var q = matrix.getNormalizedRotation(new Quaternionf());
                move = new float[]{t.x, t.y, t.z};
                size = new float[]{s.x, s.y, s.z};
                turn = new float[]{q.x, q.y, q.z, q.w};
            }
            System.arraycopy(move, 0, rest, i * POSE, 3);
            System.arraycopy(turn, 0, rest, i * POSE + 3, 4);
            System.arraycopy(size, 0, rest, i * POSE + 7, 3);
            for (var child : array(node, "children")) parents[child.getAsInt()] = i;
        }
        // Parents first, which also finds loops.
        order = new int[count];
        boolean[] done = new boolean[count];
        int filled = 0;
        for (int round = 0; round < count && filled < count; round++) for (int i = 0; i < count; i++)
            if (!done[i] && (parents[i] < 0 || done[parents[i]])) { done[i] = true; order[filled++] = i; }
        if (filled < count) throw new IOException("its skeleton is damaged");
        var skin = root.getAsJsonArray("skins").get(0).getAsJsonObject();
        var list = array(skin, "joints");
        joints = new int[list.size()];
        inverse = new Matrix4f[joints.length];
        float[] matrices = skin.has("inverseBindMatrices") ? accessor(skin.get("inverseBindMatrices").getAsInt(), 16) : null;
        for (int i = 0; i < joints.length; i++) {
            joints[i] = list.get(i).getAsInt();
            inverse[i] = matrices == null ? new Matrix4f() : new Matrix4f().set(matrices, i * 16);
            String name = name(joints[i]);
            if (head < 0 && name.contains("head")) head = joints[i];
            if (neck < 0 && name.contains("neck")) neck = joints[i];
        }
        // Everything over the hips may gesture while the legs keep walking.
        int spine = -1;
        for (int node : order) if (spine < 0 && (name(node).contains("spine") || name(node).contains("chest"))) spine = node;
        upper = new boolean[count];
        for (int node : order) upper[node] = spine < 0 || node == spine || parents[node] >= 0 && upper[parents[node]];
    }

    /** Reads the directions of all bones from the standing model. */
    private void axes() {
        axes = new Vector3f[parents.length][];
        first = new int[parents.length];
        Arrays.fill(first, -1);
        for (int node : order) {
            // The next joint of the same limb or of the torso, not a shoulder on the chest or a leg on the hips.
            int parent = parents[node];
            if (parent < 0 || first[parent] >= 0) continue;
            boolean side = switch (body[parent]) {
                case CHEST, SPINE, HIPS -> switch (body[node]) { case HEAD, NECK, CHEST, SPINE -> false; default -> true; };
                default -> false;
            };
            if (!side) first[parent] = node;
        }
        var turn = new Quaternionf();
        for (int node = 0; node < axes.length; node++) {
            global[node].getNormalizedRotation(turn).invert();
            var front = turn.transform(new Vector3f(0, 0, 1));
            var along = first[node] < 0 ? turn.transform(new Vector3f(0, 1, 0))
                    : new Vector3f(rest[first[node] * POSE], rest[first[node] * POSE + 1], rest[first[node] * POSE + 2]);
            if (along.length() < 1e-5f) along = turn.transform(new Vector3f(0, 1, 0));
            along.normalize();
            front.sub(new Vector3f(along).mul(front.dot(along)));
            if (front.length() < .1f) front = turn.transform(new Vector3f(0, 1, 0)).sub(new Vector3f(along).mul(turn.transform(new Vector3f(0, 1, 0)).dot(along)));
            front.normalize();
            axes[node] = new Vector3f[]{along, new Vector3f(along).cross(front), front};
        }
    }

    public boolean hasShirt() { return parts.stream().anyMatch(Part::shirt); }

    /** The square on the chest or the back of the shirt, measured on the standing model. Null without a shirt. */
    public Print print(boolean back) {
        var arms = new boolean[colors.length];
        float left = Float.MAX_VALUE, right = -Float.MAX_VALUE, low = Float.MAX_VALUE, high = -Float.MAX_VALUE;
        for (var part : parts) if (part.shirt) for (int v : part.corners) {
            float sleeve = 0;
            for (int k = v * 4; k < v * 4 + 4; k++) switch (body[joints[influences[k]]]) {
                case SHOULDER, ARM, FOREARM, HAND -> sleeve += influence[k];
                default -> { }
            }
            if (arms[v] = sleeve > .5f) continue;
            float x = bind[v * 6], y = bind[v * 6 + 1];
            left = Math.min(left, x);
            right = Math.max(right, x);
            low = Math.min(low, y);
            high = Math.max(high, y);
        }
        if (!(right > left) || !(high > low)) return null;
        float size = Math.min((right - left) * .64f, (high - low) * .7f);
        float x0 = (left + right - size) / 2, top = high - (high - low) * .17f;
        var corners = new ArrayList<Integer>();
        for (var part : parts) if (part.shirt) for (int c = 0; c + 2 < part.corners.length; c += 3) {
            float facing = 0;
            boolean inside = false, sleeve = false;
            for (int k = 0; k < 3; k++) {
                int v = part.corners[c + k];
                float x = bind[v * 6], y = bind[v * 6 + 1];
                facing += bind[v * 6 + 5];
                inside |= x > x0 && x < x0 + size && y < top && y > top - size;
                sleeve |= arms[v];
            }
            if (!sleeve && inside && (back ? facing < -.3f : facing > .3f)) for (int k = 0; k < 3; k++) corners.add(part.corners[c + k]);
        }
        if (corners.isEmpty()) return null;
        int[] out = corners.stream().mapToInt(Integer::intValue).toArray();
        float[] at = new float[out.length * 2];
        for (int i = 0; i < out.length; i++) {
            float u = (bind[out[i] * 6] - x0) / size;
            at[i * 2] = back ? 1 - u : u;
            at[i * 2 + 1] = (top - bind[out[i] * 6 + 1]) / size;
        }
        return new Print(out, at, size);
    }

    private static void stretch(Vector3f[] axes, float length, float width, float depth, Vector3f value) {
        float a = value.dot(axes[0]) * length, b = value.dot(axes[1]) * width, c = value.dot(axes[2]) * depth;
        value.set(axes[0]).mul(a).add(axes[1].x * b, axes[1].y * b, axes[1].z * b).add(axes[2].x * c, axes[2].y * c, axes[2].z * c);
    }

    private String name(int node) {
        var data = root.getAsJsonArray("nodes").get(node).getAsJsonObject();
        return data.has("name") ? data.get("name").getAsString().toLowerCase(Locale.ROOT) : "";
    }

    private void meshes() throws IOException {
        var points = new ArrayList<float[][]>();
        var images = new Texture[array(root, "images").size()];
        int total = 0, triangles = 0;
        for (var element : array(root, "nodes")) {
            var node = element.getAsJsonObject();
            if (!node.has("mesh") || !node.has("skin") || node.get("skin").getAsInt() != 0) continue;
            for (var item : array(root.getAsJsonArray("meshes").get(node.get("mesh").getAsInt()).getAsJsonObject(), "primitives")) {
                var primitive = item.getAsJsonObject();
                var attributes = primitive.getAsJsonObject("attributes");
                if (primitive.has("mode") && primitive.get("mode").getAsInt() != 4 || !attributes.has("JOINTS_0") || !attributes.has("WEIGHTS_0")) continue;
                float[] at = accessor(attributes.get("POSITION").getAsInt(), 3);
                int count = at.length / 3;
                float[] normals = attributes.has("NORMAL") ? accessor(attributes.get("NORMAL").getAsInt(), 3) : up(count);
                float[] uvs = attributes.has("TEXCOORD_0") ? accessor(attributes.get("TEXCOORD_0").getAsInt(), 2) : new float[count * 2];
                float[] tint = null;
                int channels = 0;
                if (attributes.has("COLOR_0")) {
                    int index = attributes.get("COLOR_0").getAsInt();
                    channels = root.getAsJsonArray("accessors").get(index).getAsJsonObject().get("type").getAsString().equals("VEC4") ? 4 : 3;
                    tint = accessor(index, channels);
                }
                int[] corners;
                if (primitive.has("indices")) {
                    float[] indices = accessor(primitive.get("indices").getAsInt(), 1);
                    corners = new int[indices.length / 3 * 3];
                    for (int i = 0; i < corners.length; i++) {
                        int index = (int)indices[i];
                        if (index < 0 || index >= count) throw new IOException("its triangles are damaged");
                        corners[i] = total + index;
                    }
                } else {
                    corners = new int[count / 3 * 3];
                    for (int i = 0; i < corners.length; i++) corners[i] = total + i;
                }
                if ((triangles += corners.length / 3) > MAX_TRIANGLES) throw new IOException("it has more than " + MAX_TRIANGLES + " triangles");
                float[] packed = new float[count];
                for (int i = 0; i < count; i++) packed[i] = Float.intBitsToFloat(tint == null ? -1
                        : 0xff000000 | channel(tint[i * channels]) << 16 | channel(tint[i * channels + 1]) << 8 | channel(tint[i * channels + 2]));
                points.add(new float[][]{at, normals, uvs, packed, accessor(attributes.get("JOINTS_0").getAsInt(), 4), accessor(attributes.get("WEIGHTS_0").getAsInt(), 4)});
                parts.add(part(primitive, corners, images));
                total += count;
            }
        }
        if (parts.isEmpty()) throw new IOException("it has no mesh on its skeleton");
        bind = new float[total * 6];
        skinned = new float[total * 6];
        uv = new float[total * 2];
        colors = new int[total];
        influences = new int[total * 4];
        influence = new float[total * 4];
        int start = 0;
        for (var data : points) {
            int count = data[0].length / 3;
            System.arraycopy(data[2], 0, uv, start * 2, count * 2);
            for (int i = 0; i < count; i++) {
                System.arraycopy(data[0], i * 3, bind, (start + i) * 6, 3);
                System.arraycopy(data[1], i * 3, bind, (start + i) * 6 + 3, 3);
                colors[start + i] = Float.floatToRawIntBits(data[3][i]);
                float sum = 0;
                for (int k = 0; k < 4; k++) sum += data[5][i * 4 + k];
                for (int k = 0; k < 4; k++) {
                    int joint = (int)data[4][i * 4 + k];
                    float weight = sum > 0 ? data[5][i * 4 + k] / sum : k == 0 ? 1 : 0;
                    if (joint < 0 || joint >= joints.length) { joint = 0; weight = 0; }
                    influences[(start + i) * 4 + k] = joint;
                    influence[(start + i) * 4 + k] = weight;
                }
            }
            start += count;
        }
    }

    private Part part(JsonObject primitive, int[] corners, Texture[] images) throws IOException {
        Texture texture = null;
        int color = -1;
        boolean shirt = false;
        if (primitive.has("material")) {
            var material = root.getAsJsonArray("materials").get(primitive.get("material").getAsInt()).getAsJsonObject();
            String name = material.has("name") ? material.get("name").getAsString().toLowerCase(Locale.ROOT) : "";
            shirt = name.contains("shirt") || name.contains("hoodie") || name.contains("jersey");
            if (material.has("pbrMetallicRoughness")) {
                var pbr = material.getAsJsonObject("pbrMetallicRoughness");
                float[] base = floats(pbr, "baseColorFactor", 1, 1, 1, 1);
                color = 0xff000000 | channel(base[0]) << 16 | channel(base[1]) << 8 | channel(base[2]);
                if (pbr.has("baseColorTexture")) {
                    var source = root.getAsJsonArray("textures").get(pbr.getAsJsonObject("baseColorTexture").get("index").getAsInt()).getAsJsonObject();
                    if (!source.has("source")) throw new IOException("its textures are not PNG or JPEG");
                    int index = source.get("source").getAsInt();
                    if (images[index] == null) images[index] = image(index);
                    texture = images[index];
                }
            }
        }
        return new Part(corners, texture, color, shirt);
    }

    private Texture image(int index) throws IOException {
        var data = root.getAsJsonArray("images").get(index).getAsJsonObject();
        if (!data.has("bufferView")) throw new IOException("its textures are not inside the file");
        var view = root.getAsJsonArray("bufferViews").get(data.get("bufferView").getAsInt()).getAsJsonObject();
        byte[] bytes = new byte[view.get("byteLength").getAsInt()];
        bin.get(integer(view, "byteOffset", 0), bytes);
        var image = ImageIO.read(new ByteArrayInputStream(bytes));
        if (image == null) throw new IOException("its textures are not PNG or JPEG");
        if (image.getWidth() > 4096 || image.getHeight() > 4096) throw new IOException("its textures are larger than 4096 pixels");
        return Texture.from(image);
    }

    private void clips() throws IOException {
        for (var element : array(root, "animations")) {
            var animation = element.getAsJsonObject();
            var samplers = array(animation, "samplers");
            var channels = new ArrayList<Object>();
            float end = 0;
            for (var item : array(animation, "channels")) {
                var channel = item.getAsJsonObject();
                var target = channel.getAsJsonObject("target");
                int at = switch (target.get("path").getAsString()) { case "translation" -> 0; case "rotation" -> 3; case "scale" -> 7; default -> -1; };
                if (at < 0 || !target.has("node")) continue;
                int size = at == 3 ? 4 : 3;
                var sampler = samplers.get(channel.get("sampler").getAsInt()).getAsJsonObject();
                String curve = sampler.has("interpolation") ? sampler.get("interpolation").getAsString() : "LINEAR";
                float[] times = accessor(sampler.get("input").getAsInt(), 1), values = accessor(sampler.get("output").getAsInt(), size);
                if (curve.equals("CUBICSPLINE")) {
                    // Between the tangents of every key lies its value.
                    float[] keys = new float[times.length * size];
                    for (int i = 0; i < times.length; i++) System.arraycopy(values, (i * 3 + 1) * size, keys, i * size, size);
                    values = keys;
                }
                if (times.length == 0 || values.length < times.length * size) throw new IOException("its animations are damaged");
                end = Math.max(end, times[times.length - 1]);
                channels.add(new Channel(target.get("node").getAsInt(), at, times, values, curve.equals("STEP")));
            }
            String name = animation.has("name") ? animation.get("name").getAsString() : "Clip " + clips.size();
            if (!channels.isEmpty()) clips.putIfAbsent(name.toLowerCase(Locale.ROOT), new Clip(name, Math.max(end, .001f), channels));
        }
    }

    /** The first clip with one of these words in its name. */
    public Clip clip(String... words) {
        for (String word : words) {
            if (clips.containsKey(word)) return clips.get(word);
            for (var entry : clips.entrySet()) if (entry.getKey().contains(word)) return entry.getValue();
        }
        return null;
    }

    public float[] rest() { return rest.clone(); }

    public float[] sample(Clip clip, float seconds, boolean loop) {
        float[] pose = rest.clone();
        if (clip == null) return pose;
        float time = loop ? seconds - (float)Math.floor(seconds / clip.seconds) * clip.seconds : Math.clamp(seconds, 0, clip.seconds);
        for (var entry : clip.channels) {
            var channel = (Channel)entry;
            int size = channel.at == 3 ? 4 : 3, to = channel.node * POSE + channel.at, last = channel.times.length - 1;
            int next = Arrays.binarySearch(channel.times, time);
            if (next < 0) next = -next - 1;
            int before = Math.max(0, Math.min(last, next) - 1);
            next = Math.min(last, next);
            if (next == 0) before = 0;
            float span = channel.times[next] - channel.times[before];
            float part = span <= 0 ? 1 : channel.step ? time >= channel.times[next] ? 1 : 0 : Math.clamp((time - channel.times[before]) / span, 0, 1);
            mix(channel.values, before * size, channel.values, next * size, part, pose, to, size);
        }
        return pose;
    }

    private static void mix(float[] a, int from, float[] b, int next, float part, float[] out, int to, int size) {
        float sign = 1;
        if (size == 4) {
            float dot = 0;
            for (int i = 0; i < 4; i++) dot += a[from + i] * b[next + i];
            if (dot < 0) sign = -1;
        }
        float length = 0;
        for (int i = 0; i < size; i++) {
            float value = a[from + i] * (1 - part) + b[next + i] * sign * part;
            out[to + i] = value;
            length += value * value;
        }
        if (size == 4 && length > 0) {
            length = (float)Math.sqrt(length);
            for (int i = 0; i < 4; i++) out[to + i] /= length;
        }
    }

    /** Moves a pose towards another one, for the whole body or only above the hips. */
    public void blend(float[] pose, float[] other, float amount, boolean upperOnly) {
        if (amount <= 0) return;
        for (int i = 0; i < parents.length; i++) {
            if (upperOnly && !upper[i]) continue;
            int at = i * POSE;
            mix(pose, at, other, at, amount, pose, at, 3);
            mix(pose, at + 3, other, at + 3, amount, pose, at + 3, 4);
            mix(pose, at + 7, other, at + 7, amount, pose, at + 7, 3);
        }
    }

    public void apply(float[] pose, float headYaw, float headPitch) { apply(pose, headYaw, headPitch, Proportions.NONE); }

    private float lowestFoot() {
        float low = Float.MAX_VALUE;
        for (int joint : joints) if (body[joint] == Proportions.Part.FOOT) low = Math.min(low, global[joint].m31());
        return low;
    }

    /** Skins the mesh. The head turns by the angles in degrees, of which the neck takes a part. */
    public void apply(float[] pose, float headYaw, float headPitch, Proportions shape) {
        boolean shaped = !shape.equals(Proportions.NONE);
        float lift = 0;
        if (shaped) {
            // Longer legs raise the body, so the feet keep the height they have in the clip.
            place(pose, headYaw, headPitch, Proportions.NONE);
            lift = lowestFoot();
        }
        place(pose, headYaw, headPitch, shape);
        if (shaped) lift = lift == Float.MAX_VALUE ? 0 : lift - lowestFoot();
        skin(shape, shaped, lift);
    }

    private void place(float[] pose, float headYaw, float headPitch, Proportions shape) {
        boolean shaped = shape != Proportions.NONE;
        var move = new Vector3f();
        var turn = new Quaternionf();
        var local = new Matrix4f();
        var pivot = new Vector3f();
        for (int node : order) {
            int at = node * POSE;
            turn.set(pose[at + 3], pose[at + 4], pose[at + 5], pose[at + 6]);
            move.set(pose[at], pose[at + 1], pose[at + 2]);
            int parent = parents[node];
            if (shaped && parent >= 0 && body[parent] != Proportions.Part.OTHER) {
                var part = body[parent];
                stretch(axes[parent], shape.length(part), shape.width(part), shape.depth(part), move);
            }
            local.translationRotateScale(move.x, move.y, move.z, turn.x, turn.y, turn.z, turn.w, pose[at + 7], pose[at + 8], pose[at + 9]);
            if (parents[node] < 0) global[node].set(local);
            else global[parents[node]].mul(local, global[node]);
            if (shaped && body[node] == Proportions.Part.ARM && (parent < 0 || body[parent] != Proportions.Part.ARM)) {
                global[node].getTranslation(pivot);
                // Only as far as the arm hangs: a raised one has room already.
                float spread = shape.spread() * (pivot.x < 0 ? -1 : 1);
                local.translation(pivot).rotateZ((float)Math.toRadians(spread)).translate(-pivot.x, -pivot.y, -pivot.z);
                local.mul(global[node], global[node]);
            }
            float share = node == head ? neck < 0 ? 1 : .65f : node == neck ? head < 0 ? 1 : .35f : 0;
            if (share > 0 && (headYaw != 0 || headPitch != 0)) {
                global[node].getTranslation(pivot);
                local.translation(pivot).rotateY((float)Math.toRadians(headYaw * share)).rotateX((float)Math.toRadians(headPitch * share)).translate(-pivot.x, -pivot.y, -pivot.z);
                local.mul(global[node], global[node]);
            }
        }
    }

    private void skin(Proportions shape, boolean shaped, float lift) {
        var local = new Matrix4f();
        var size = new Matrix4f();
        var column = new Vector3f();
        float[] m = new float[joints.length * 12];
        for (int i = 0; i < joints.length; i++) {
            int node = joints[i];
            var part = body[node];
            if (shaped && part != Proportions.Part.OTHER) {
                // The size of a part is its own: children only move with it.
                size.identity();
                float length = shape.length(part), width = shape.width(part), depth = shape.depth(part);
                for (int k = 0; k < 3; k++) {
                    column.set(k == 0 ? 1 : 0, k == 1 ? 1 : 0, k == 2 ? 1 : 0);
                    stretch(axes[node], length, width, depth, column);
                    size.setColumn(k, new org.joml.Vector4f(column, 0));
                }
                float forward = shape.forward(part) * height;
                size.setTranslation(axes[node][2].x * forward, axes[node][2].y * forward, axes[node][2].z * forward);
                global[node].mul(size, local).mul(inverse[i]);
                local.m31(local.m31() + lift);
            } else {
                global[node].mul(inverse[i], local);
                local.m31(local.m31() + lift);
            }
            if (node == head) crownTurn.set(local);
            int at = i * 12;
            m[at] = local.m00(); m[at + 1] = local.m10(); m[at + 2] = local.m20(); m[at + 3] = local.m30();
            m[at + 4] = local.m01(); m[at + 5] = local.m11(); m[at + 6] = local.m21(); m[at + 7] = local.m31();
            m[at + 8] = local.m02(); m[at + 9] = local.m12(); m[at + 10] = local.m22(); m[at + 11] = local.m32();
        }
        float[] w = new float[12];
        for (int i = 0; i < colors.length; i++) {
            Arrays.fill(w, 0);
            for (int k = i * 4; k < i * 4 + 4; k++) {
                float weight = influence[k];
                if (weight == 0) continue;
                int from = influences[k] * 12;
                for (int j = 0; j < 12; j++) w[j] += m[from + j] * weight;
            }
            int at = i * 6;
            float x = bind[at], y = bind[at + 1], z = bind[at + 2], nx = bind[at + 3], ny = bind[at + 4], nz = bind[at + 5];
            skinned[at] = w[0] * x + w[1] * y + w[2] * z + w[3];
            skinned[at + 1] = w[4] * x + w[5] * y + w[6] * z + w[7];
            skinned[at + 2] = w[8] * x + w[9] * y + w[10] * z + w[11];
            float a = w[0] * nx + w[1] * ny + w[2] * nz, b = w[4] * nx + w[5] * ny + w[6] * nz, c = w[8] * nx + w[9] * ny + w[10] * nz;
            float length = (float)Math.sqrt(a * a + b * b + c * c);
            if (length < 1e-6f) { b = length = 1; a = c = 0; }
            skinned[at + 3] = a / length;
            skinned[at + 4] = b / length;
            skinned[at + 5] = c / length;
        }
    }

    /** Where a hat goes in the pose that was applied last, with the directions up and to the front. False without a head. */
    public boolean crown(Vector3f point, Vector3f up, Vector3f front) {
        if (head < 0) return false;
        if (crown == null) {
            int joint = 0;
            while (joints[joint] != head) joint++;
            float top = -Float.MAX_VALUE, left = Float.MAX_VALUE, right = -Float.MAX_VALUE, back = Float.MAX_VALUE, face = -Float.MAX_VALUE;
            for (int i = 0; i < colors.length; i++) {
                float weight = 0;
                for (int k = i * 4; k < i * 4 + 4; k++) if (influences[k] == joint) weight += influence[k];
                if (weight < .6f) continue;
                float x = bind[i * 6], y = bind[i * 6 + 1], z = bind[i * 6 + 2];
                top = Math.max(top, y);
                left = Math.min(left, x);
                right = Math.max(right, x);
                back = Math.min(back, z);
                face = Math.max(face, z);
            }
            if (top == -Float.MAX_VALUE) return false;
            crown = new Vector3f((left + right) / 2, top, (back + face) / 2);
        }
        crownTurn.transformPosition(crown, point);
        crownTurn.transformDirection(up.set(0, 1, 0)).normalize();
        crownTurn.transformDirection(front.set(0, 0, 1)).normalize();
        return true;
    }

    private void bounds() throws IOException {
        float low = Float.MAX_VALUE, high = -Float.MAX_VALUE;
        for (int i = 1; i < skinned.length; i += 6) { low = Math.min(low, skinned[i]); high = Math.max(high, skinned[i]); }
        if (!(high - low > 1e-4f) || !Float.isFinite(high - low)) throw new IOException("it has no height");
        floor = low;
        height = high - low;
    }

    private float[] accessor(int index, int size) throws IOException {
        var accessor = root.getAsJsonArray("accessors").get(index).getAsJsonObject();
        if (accessor.has("sparse") || !accessor.has("bufferView")) throw new IOException("it is compressed. Export it without compression");
        var view = root.getAsJsonArray("bufferViews").get(accessor.get("bufferView").getAsInt()).getAsJsonObject();
        int type = accessor.get("componentType").getAsInt(), count = accessor.get("count").getAsInt();
        int width = switch (type) { case 5120, 5121 -> 1; case 5122, 5123 -> 2; case 5125, 5126 -> 4; default -> throw new IOException("its data is damaged"); };
        boolean normal = accessor.has("normalized") && accessor.get("normalized").getAsBoolean();
        int stride = integer(view, "byteStride", width * size), start = integer(view, "byteOffset", 0) + integer(accessor, "byteOffset", 0);
        if (count < 0 || (long)count * size * width > bin.capacity()) throw new IOException("its data is damaged");
        float[] out = new float[count * size];
        for (int i = 0; i < count; i++) for (int k = 0; k < size; k++) {
            int at = start + i * stride + k * width;
            float value = switch (type) {
                case 5120 -> normal ? Math.max(-1, bin.get(at) / 127f) : bin.get(at);
                case 5121 -> (bin.get(at) & 255) / (normal ? 255f : 1);
                case 5122 -> normal ? Math.max(-1, bin.getShort(at) / 32767f) : bin.getShort(at);
                case 5123 -> (bin.getShort(at) & 65535) / (normal ? 65535f : 1);
                case 5125 -> Integer.toUnsignedLong(bin.getInt(at));
                default -> bin.getFloat(at);
            };
            if (!Float.isFinite(value)) throw new IOException("its data is damaged");
            out[i * size + k] = value;
        }
        return out;
    }

    private static float[] up(int count) {
        float[] out = new float[count * 3];
        for (int i = 1; i < out.length; i += 3) out[i] = 1;
        return out;
    }
    /** Colors in glTF are linear. */
    private static int channel(float value) {
        return Math.clamp(Math.round((float)Math.pow(Math.clamp(value, 0, 1), 1 / 2.2) * 255), 0, 255);
    }
    private static JsonArray array(JsonObject from, String key) { return from.has(key) ? from.getAsJsonArray(key) : new JsonArray(); }
    private static int integer(JsonObject from, String key, int fallback) { return from.has(key) ? from.get(key).getAsInt() : fallback; }
    private static float[] floats(JsonObject from, String key, float... fallback) {
        if (!from.has(key)) return fallback;
        var list = from.getAsJsonArray(key);
        float[] out = new float[list.size()];
        for (int i = 0; i < out.length; i++) out[i] = list.get(i).getAsFloat();
        return out;
    }
}
