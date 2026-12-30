package dev.vibe.gambling;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.textures.FilterMode;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;
import org.joml.Vector3f;

/**
 * Builds knife parts from profile curves. One unit is a hundredth of a block, the blade points to -X
 * and its edge to -Y. A station is {spine x, spine y, edge x, edge y, half thickness}.
 */
final class KnifeMesh {
    /** Surface patterns, one for each quarter of the texture. */
    static final int PLAIN = 0, BRUSHED = 1, KNURLED = 2, CORD = 3;
    /** Paint is how brightly a skin shows on the part, 0 where skins never go. Trim is bare metal a skin may recolor. */
    record Material(int pattern, int color, float metal, float paint, boolean trim) {
        Material(int pattern, int color, float metal) { this(pattern, color, metal, 0, false); }
        Material painted(float level) { return new Material(pattern, color, metal, level, false); }
        Material asTrim() { return new Material(pattern, color, metal, 0, true); }
    }
    /** Light is how much of the sky a corner sees: 1 in the open, less inside a groove. */
    private record Corner(Vector3f at, Vector3f normal, float light) {
        Corner(Vector3f at, Vector3f normal) { this(at, normal, 1); }
    }
    private record Face(Corner a, Corner b, Corner c, Corner d, Material material) { }

    static final int TILE = 256;
    private static final Vector3f LAMP = new Vector3f(-.42f, .72f, .55f).normalize();
    private static Identifier surface;
    private final List<Face> faces = new ArrayList<>();

    private float skinScale = 1, skinX, skinY;
    /** Faces across the length take their first direction from the depth, for parts as wide as they are deep. */
    private boolean wrapped;
    KnifeMesh wrap() { wrapped = true; return this; }

    int size() { return faces.size(); }

    /** Where a finish lies on this mesh. Longer weapons shrink onto the same picture. */
    KnifeMesh skin(float scale, float x, float y) {
        skinScale = scale;
        skinX = x;
        skinY = y;
        return this;
    }

    /**
     * A ground blade: spine, a hollow in the flat, the bevel and a polished edge. Stations may go on with
     * {start of the bevel from spine 0 to edge 1, how thin the spine is ground, depth of the fuller}.
     */
    KnifeMesh blade(Material spine, Material flat, Material bevel, float grind, float[]... stations) {
        spine = spine.painted(.8f);
        flat = flat.painted(.97f);
        Material ground = flat.painted(1.12f), edge = new Material(PLAIN, bevel.color, 1);
        float[][] path = new float[stations.length][];
        for (int i = 0; i < stations.length; i++) {
            path[i] = java.util.Arrays.copyOf(stations[i], 8);
            if (stations[i].length < 6) path[i][5] = grind;
        }
        path = refine(path);
        float[][][] rings = new float[path.length][][];
        for (int row = 0; row < path.length; row++) {
            float g = Math.clamp(path[row][5], .3f, .97f), thin = Math.clamp(path[row][6], 0, 1), hollow = Math.clamp(path[row][7], 0, 1);
            float[][] half = {{0, .55f - .47f * thin, 1}, {.05f, .92f - .74f * thin, 1}, {g * .36f, 1, 1}, {g * .44f, 1, 1 - .25f * hollow},
                    {g * .54f, 1 - .5f * hollow, 1 - .5f * hollow}, {g * .7f, 1 - .5f * hollow, 1 - .4f * hollow}, {g * .8f, 1, 1 - .1f * hollow},
                    {g, 1, 1}, {g + (1 - g) * .8f, .24f, 1}, {1, 0, 1}};
            rings[row] = new float[half.length * 2 - 1][];
            for (int i = 0; i < half.length; i++) {
                rings[row][i] = half[i];
                rings[row][2 * half.length - 2 - i] = new float[]{half[i][0], -half[i][1], half[i][2]};
            }
        }
        Material[] side = {spine, flat, flat, flat, flat, flat, flat, ground, edge};
        var materials = new Material[side.length * 2 + 1];
        for (int i = 0; i < side.length; i++) materials[i] = materials[2 * side.length - 1 - i] = side[i];
        materials[2 * side.length] = spine;
        return loft(path, rings, materials, false);
    }

    /** A rounded handle with closed ends. */
    KnifeMesh grip(Material material, float squareness, float[]... stations) {
        int count = 16;
        float[][] ring = new float[count][];
        Material[] materials = new Material[count];
        for (int i = 0; i < count; i++) {
            double angle = i * 2 * Math.PI / count;
            ring[i] = new float[]{.5f - .5f * power(Math.cos(angle), squareness), power(Math.sin(angle), squareness)};
            materials[i] = material;
        }
        float[][] path = refine(stations);
        float[][][] rings = new float[path.length][][];
        java.util.Arrays.fill(rings, ring);
        return loft(path, rings, materials, true);
    }

    private static float power(double value, float exponent) {
        return (float)(Math.signum(value) * Math.pow(Math.abs(value), exponent));
    }

    private KnifeMesh loft(float[][] path, float[][][] rings, Material[] materials, boolean round) {
        int rows = path.length, count = rings[0].length;
        var points = new Vector3f[rows][count];
        var centers = new Vector3f[rows];
        for (int row = 0; row < rows; row++) {
            float[] s = path[row];
            centers[row] = new Vector3f((s[0] + s[2]) / 2, (s[1] + s[3]) / 2, 0);
            for (int i = 0; i < count; i++) {
                float[] at = rings[row][i];
                points[row][i] = new Vector3f(s[0] + (s[2] - s[0]) * at[0], s[1] + (s[3] - s[1]) * at[0], s[4] * at[1]);
            }
        }
        var flat = new Vector3f[rows - 1][count];
        for (int row = 0; row < rows - 1; row++) for (int i = 0; i < count; i++) {
            int j = (i + 1) % count;
            var normal = new Vector3f(points[row + 1][j]).sub(points[row][i])
                    .cross(new Vector3f(points[row + 1][i]).sub(points[row][j]));
            var out = new Vector3f(points[row][i]).add(points[row][j]).add(points[row + 1][i]).add(points[row + 1][j])
                    .mul(.25f).sub(new Vector3f(centers[row]).add(centers[row + 1]).mul(.5f));
            if (normal.dot(out) < 0) normal.negate();
            // Unnormalized, so tiny faces next to a point barely bend their neighbours.
            flat[row][i] = normal;
        }
        for (int row = 0; row < rows - 1; row++) for (int i = 0; i < count; i++) {
            int j = (i + 1) % count;
            faces.add(new Face(corner(points, flat, rings, row, i, i, -1, round), corner(points, flat, rings, row + 1, i, i, -1, round),
                    corner(points, flat, rings, row + 1, j, i, 1, round), corner(points, flat, rings, row, j, i, 1, round), materials[i]));
        }
        for (int row : new int[]{0, rows - 1}) {
            var normal = new Vector3f(centers[row]).sub(centers[row == 0 ? 1 : row - 1]);
            if (normal.lengthSquared() < 1e-6f) continue;
            normal.normalize();
            var center = new Corner(centers[row], normal);
            for (int i = 0; i < count; i++) {
                var next = new Corner(points[row][(i + 1) % count], normal);
                faces.add(new Face(center, new Corner(points[row][i], normal), next, next, materials[0]));
            }
        }
        return this;
    }

    private static Corner corner(Vector3f[][] points, Vector3f[][] flat, float[][][] rings, int row, int point, int strip, int beside, boolean round) {
        var normal = new Vector3f();
        int count = flat[0].length, other = (strip + beside + count) % count;
        for (int r = Math.max(0, row - 1); r <= Math.min(flat.length - 1, row); r++) {
            normal.add(flat[r][strip]);
            if (round) normal.add(flat[r][other]);
        }
        return new Corner(points[row][point], normal.lengthSquared() < 1e-9f ? normal.set(0, 0, 1) : normal.normalize(),
                rings[row][point].length > 2 ? rings[row][point][2] : 1);
    }

    /** Catmull-Rom between the stations, so a handful of measurements still gives a smooth outline. */
    private static float[][] refine(float[][] stations) {
        if (stations.length < 3) return stations;
        int steps = 7, width = stations[0].length, segments = stations.length - 1;
        var result = new float[segments * steps + 1][];
        for (int i = 0; i < segments; i++) for (int step = 0; step < steps; step++) {
            float t = step / (float)steps;
            float[] a = stations[Math.max(0, i - 1)], b = stations[i], c = stations[i + 1], d = stations[Math.min(segments, i + 2)];
            float[] at = new float[width];
            for (int k = 0; k < width; k++)
                at[k] = .5f * (2 * b[k] + (c[k] - a[k]) * t + (2 * a[k] - 5 * b[k] + 4 * c[k] - d[k]) * t * t
                        + (3 * b[k] - a[k] - 3 * c[k] + d[k]) * t * t * t);
            at[4] = Math.max(.01f, at[4]);
            result[i * steps + step] = at;
        }
        result[result.length - 1] = stations[segments];
        return result;
    }

    /** A box between two corners with chamfered long edges. */
    KnifeMesh plate(Material material, float x0, float y0, float z0, float x1, float y1, float z1) {
        float bevel = Math.min(.22f, Math.min(y1 - y0, z1 - z0) * .3f);
        float[][] ring = {{y0 + bevel,z0},{y1 - bevel,z0},{y1,z0 + bevel},{y1,z1 - bevel},{y1 - bevel,z1},{y0 + bevel,z1},{y0,z1 - bevel},{y0,z0 + bevel}};
        for (int i = 0; i < 8; i++) {
            float[] p = ring[i], q = ring[(i + 1) % 8];
            var normal = new Vector3f(0, p[1] - q[1], q[0] - p[0]).normalize();
            if (normal.y * (p[0] + q[0] - y0 - y1) + normal.z * (p[1] + q[1] - z0 - z1) < 0) normal.negate();
            faces.add(new Face(new Corner(new Vector3f(x0, p[0], p[1]), normal), new Corner(new Vector3f(x1, p[0], p[1]), normal),
                    new Corner(new Vector3f(x1, q[0], q[1]), normal), new Corner(new Vector3f(x0, q[0], q[1]), normal), material));
        }
        for (float x : new float[]{x0, x1}) {
            var normal = new Vector3f(x == x0 ? -1 : 1, 0, 0);
            var center = new Corner(new Vector3f(x, (y0 + y1) / 2, (z0 + z1) / 2), normal);
            for (int i = 0; i < 8; i++) {
                var next = new Corner(new Vector3f(x, ring[(i + 1) % 8][0], ring[(i + 1) % 8][1]), normal);
                faces.add(new Face(center, new Corner(new Vector3f(x, ring[i][0], ring[i][1]), normal), next, next, material));
            }
        }
        return this;
    }

    /** The same plate on both sides of the knife. */
    KnifeMesh sides(Material material, float x0, float y0, float x1, float y1, float inner, float outer) {
        return plate(material, x0, y0, inner, x1, y1, outer).plate(material, x0, y0, -outer, x1, y1, -inner);
    }

    /** A domed pin going through the knife. */
    KnifeMesh pin(Material material, float x, float y, float radius, float half) {
        int count = 14;
        for (int side : new int[]{-1, 1}) {
            var top = new Corner(new Vector3f(x, y, side * (half + .14f)), new Vector3f(0, 0, side));
            for (int i = 0; i < count; i++) {
                float a = (float)(i * 2 * Math.PI / count), b = (float)((i + 1) * 2 * Math.PI / count);
                var p = rim(x, y, radius, side * half, a, side * .8f);
                var q = rim(x, y, radius, side * half, b, side * .8f);
                faces.add(new Face(top, p, q, q, material));
                faces.add(new Face(rim(x, y, radius, side * half, a, 0), rim(x, y, radius, side * half, b, 0),
                        rim(x, y, radius, 0, b, 0), rim(x, y, radius, 0, a, 0), material));
            }
        }
        return this;
    }

    private static Corner rim(float x, float y, float radius, float z, float angle, float lift) {
        float cos = (float)Math.cos(angle), sin = (float)Math.sin(angle);
        return new Corner(new Vector3f(x + radius * cos, y + radius * sin, z), new Vector3f(cos, sin, lift).normalize());
    }

    /** A finger ring. The tube is flattened towards the sides of the knife. */
    KnifeMesh ring(Material material, float x, float y, float radius, float tube, float half) {
        int around = 28, across = 10;
        var grid = new Corner[around][across];
        for (int i = 0; i < around; i++) for (int j = 0; j < across; j++) {
            double a = i * 2 * Math.PI / around, b = j * 2 * Math.PI / across;
            float r = radius + tube * (float)Math.cos(b);
            grid[i][j] = new Corner(new Vector3f(x + r * (float)Math.cos(a), y + r * (float)Math.sin(a), half * (float)Math.sin(b)),
                    new Vector3f((float)(Math.cos(a) * Math.cos(b) / tube), (float)(Math.sin(a) * Math.cos(b) / tube), (float)Math.sin(b) / half).normalize());
        }
        for (int i = 0; i < around; i++) for (int j = 0; j < across; j++) {
            int k = (i + 1) % around, l = (j + 1) % across;
            faces.add(new Face(grid[i][j], grid[k][j], grid[k][l], grid[i][l], material));
        }
        return this;
    }

    /** A flat part cut along an outline of {x, y} points, with chamfered rims on both sides. */
    KnifeMesh slab(Material material, float z, float half, float bevel, float[]... outline) {
        int count = outline.length;
        float area = 0;
        for (int i = 0; i < count; i++) {
            float[] a = outline[i], b = outline[(i + 1) % count];
            area += a[0] * b[1] - b[0] * a[1];
        }
        float[][] rim = new float[count][];
        for (int i = 0; i < count; i++) rim[i] = outline[area > 0 ? i : count - 1 - i];
        var out = new Vector3f[count];
        for (int i = 0; i < count; i++) {
            float[] a = rim[i], b = rim[(i + 1) % count];
            out[i] = new Vector3f(b[1] - a[1], a[0] - b[0], 0).normalize();
        }
        float[][] inner = new float[count][];
        for (int i = 0; i < count; i++) {
            Vector3f before = out[(i + count - 1) % count], after = out[i];
            float reach = bevel / Math.max(.35f, 1 + before.dot(after));
            inner[i] = new float[]{rim[i][0] - (before.x + after.x) * reach, rim[i][1] - (before.y + after.y) * reach};
        }
        for (int i = 0; i < count; i++) {
            int j = (i + 1) % count;
            // Curved outlines are shaded smoothly, real corners stay sharp.
            Vector3f a = soft(out[i], out[(i + count - 1) % count]), b = soft(out[i], out[j]);
            faces.add(new Face(new Corner(new Vector3f(rim[i][0], rim[i][1], z - half + bevel), a), new Corner(new Vector3f(rim[i][0], rim[i][1], z + half - bevel), a),
                    new Corner(new Vector3f(rim[j][0], rim[j][1], z + half - bevel), b), new Corner(new Vector3f(rim[j][0], rim[j][1], z - half + bevel), b), material));
            for (int side : new int[]{-1, 1}) {
                Vector3f na = new Vector3f(a).add(0, 0, side).normalize(), nb = new Vector3f(b).add(0, 0, side).normalize();
                faces.add(new Face(new Corner(new Vector3f(rim[i][0], rim[i][1], z + side * (half - bevel)), na), new Corner(new Vector3f(inner[i][0], inner[i][1], z + side * half), na),
                        new Corner(new Vector3f(inner[j][0], inner[j][1], z + side * half), nb), new Corner(new Vector3f(rim[j][0], rim[j][1], z + side * (half - bevel)), nb), material));
            }
        }
        for (int[] ear : triangles(inner)) for (int side : new int[]{-1, 1}) {
            var normal = new Vector3f(0, 0, side);
            Corner[] c = new Corner[3];
            for (int i = 0; i < 3; i++) c[i] = new Corner(new Vector3f(inner[ear[i]][0], inner[ear[i]][1], z + side * half), normal);
            faces.add(new Face(c[0], c[1], c[2], c[2], material));
        }
        return this;
    }

    /** The same slab on both sides of the weapon. */
    KnifeMesh slabs(Material material, float inside, float outside, float bevel, float[]... outline) {
        float half = (outside - inside) / 2;
        return slab(material, inside + half, half, bevel, outline).slab(material, -inside - half, half, bevel, outline);
    }

    private static Vector3f soft(Vector3f face, Vector3f neighbour) {
        return face.dot(neighbour) > .8f ? new Vector3f(face).add(neighbour).normalize() : face;
    }

    /** Ear clipping for a counterclockwise outline. */
    private static List<int[]> triangles(float[][] outline) {
        var left = new ArrayList<Integer>();
        for (int i = 0; i < outline.length; i++) left.add(i);
        var result = new ArrayList<int[]>();
        while (left.size() > 2) {
            int found = -1;
            for (int i = 0; i < left.size() && found < 0; i++) {
                float[] a = outline[left.get((i + left.size() - 1) % left.size())], b = outline[left.get(i)], c = outline[left.get((i + 1) % left.size())];
                if (cross(a, b, c) <= 0) continue;
                boolean free = true;
                for (int other : left) {
                    float[] p = outline[other];
                    if (p != a && p != b && p != c && cross(a, b, p) >= 0 && cross(b, c, p) >= 0 && cross(c, a, p) >= 0) free = false;
                }
                if (free) found = i;
            }
            if (found < 0) found = 0;
            int size = left.size();
            result.add(new int[]{left.get((found + size - 1) % size), left.get(found), left.get((found + 1) % size)});
            left.remove(found);
        }
        return result;
    }

    private static float cross(float[] a, float[] b, float[] c) {
        return (b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0]);
    }

    /** A turned part around an axis (0 along the weapon, 1 upright, 2 across) with {position, radius} profile points. */
    KnifeMesh turned(Material material, int axis, float x, float y, float z, float[]... profile) {
        int count = 20;
        for (int row = 0; row < profile.length - 1; row++) {
            float[] a = profile[row], b = profile[row + 1];
            float along = a[1] - b[1], out = b[0] - a[0], length = (float)Math.hypot(along, out);
            if (length < 1e-4f) continue;
            for (int i = 0; i < count; i++) {
                double p = i * 2 * Math.PI / count, q = (i + 1) * 2 * Math.PI / count;
                faces.add(new Face(turn(axis, x, y, z, a, p, along / length, out / length), turn(axis, x, y, z, b, p, along / length, out / length),
                        turn(axis, x, y, z, b, q, along / length, out / length), turn(axis, x, y, z, a, q, along / length, out / length), material));
            }
        }
        for (int end : new int[]{0, profile.length - 1}) {
            if (profile[end][1] <= 0) continue;
            float way = end == 0 ? -1 : 1;
            var center = turn(axis, x, y, z, new float[]{profile[end][0], 0}, 0, way, 0);
            for (int i = 0; i < count; i++) {
                double p = i * 2 * Math.PI / count, q = (i + 1) * 2 * Math.PI / count;
                var next = turn(axis, x, y, z, profile[end], q, way, 0);
                faces.add(new Face(center, turn(axis, x, y, z, profile[end], p, way, 0), next, next, material));
            }
        }
        return this;
    }

    private static Corner turn(int axis, float x, float y, float z, float[] at, double angle, float along, float out) {
        float cos = (float)Math.cos(angle), sin = (float)Math.sin(angle), r = at[1];
        return switch (axis) {
            case 0 -> new Corner(new Vector3f(x + at[0], y + r * cos, z + r * sin), new Vector3f(along, out * cos, out * sin));
            case 1 -> new Corner(new Vector3f(x + r * cos, y + at[0], z + r * sin), new Vector3f(out * cos, along, out * sin));
            default -> new Corner(new Vector3f(x + r * cos, y + r * sin, z + at[0]), new Vector3f(out * cos, out * sin, along));
        };
    }

    /** A bent strip of metal through {x, y} points, such as a trigger guard. */
    KnifeMesh strip(Material material, float half, float thick, float[]... points) {
        int count = points.length;
        var side = new Vector3f[count];
        for (int i = 0; i < count; i++) {
            float[] a = points[Math.max(0, i - 1)], b = points[Math.min(count - 1, i + 1)];
            side[i] = new Vector3f(a[1] - b[1], b[0] - a[0], 0).normalize();
        }
        for (int i = 0; i < count - 1; i++) for (int way : new int[]{-1, 1}) {
            faces.add(new Face(edge(points[i], side[i], way * thick, -half, side[i], way), edge(points[i], side[i], way * thick, half, side[i], way),
                    edge(points[i + 1], side[i + 1], way * thick, half, side[i + 1], way), edge(points[i + 1], side[i + 1], way * thick, -half, side[i + 1], way), material));
            var flat = new Vector3f(0, 0, 1);
            faces.add(new Face(edge(points[i], side[i], -thick, way * half, flat, way), edge(points[i], side[i], thick, way * half, flat, way),
                    edge(points[i + 1], side[i + 1], thick, way * half, flat, way), edge(points[i + 1], side[i + 1], -thick, way * half, flat, way), material));
        }
        return this;
    }

    private static Corner edge(float[] at, Vector3f side, float offset, float z, Vector3f normal, int way) {
        return new Corner(new Vector3f(at[0] + side.x * offset, at[1] + side.y * offset, z), new Vector3f(normal).mul(way));
    }

    void submit(PoseStack pose, SubmitNodeCollector collector, int light, KnifeSkin skin) {
        if (surface == null) surface = texture();
        var paint = skin.texture();
        collector.submitCustomGeometry(pose, RenderTypes.entityCutout(surface, false),
                (matrix, out) -> emit(matrix, out, light, skin, paint != null, false));
        if (paint != null && painted()) collector.submitCustomGeometry(pose, RenderTypes.entityCutout(paint, false),
                (matrix, out) -> emit(matrix, out, light, skin, true, true));
    }

    boolean painted() { return faces.stream().anyMatch(face -> face.material.paint > 0); }

    /** One of the two passes: the bare parts on the surface texture, then the painted ones on the finish. */
    void emit(PoseStack.Pose matrix, VertexConsumer out, int light, KnifeSkin skin, boolean skinned, boolean painted) {
        Vector3f normal = new Vector3f(), at = new Vector3f();
        for (Face face : faces) {
            var material = face.material;
            if (skinned && material.paint > 0 != painted) continue;
            int color = painted ? gray(material.paint) : skinned && material.trim && skin.trim != 0 ? skin.trim : material.color;
            // Level above one brightens the ground edge of a painted blade.
            float gain = painted ? Math.max(1, material.paint) : 1, metal = painted ? skin.metal : material.metal;
            vertex(out, matrix, face.a, material.pattern, color, metal, gain, painted, light, normal, at);
            vertex(out, matrix, face.b, material.pattern, color, metal, gain, painted, light, normal, at);
            vertex(out, matrix, face.c, material.pattern, color, metal, gain, painted, light, normal, at);
            vertex(out, matrix, face.d, material.pattern, color, metal, gain, painted, light, normal, at);
        }
    }

    private void vertex(VertexConsumer out, PoseStack.Pose matrix, Corner corner, int pattern, int color, float metal, float gain,
                        boolean painted, int light, Vector3f normal, Vector3f at) {
        matrix.transformNormal(corner.normal, normal);
        matrix.pose().transformPosition(corner.at, at);
        // Tops and bottoms take their second direction from across the weapon.
        float x = (corner.at.x + (wrapped ? Math.abs(corner.normal.x) * corner.at.z : 0)) * skinScale + skinX, y = (corner.at.y + Math.abs(corner.normal.y) * corner.at.z) * skinScale + skinY;
        float u = Math.clamp((x + 50) / 100, .01f, .99f), v = Math.clamp((y + 50) / 100, .01f, .99f);
        out.addVertex(at.x, at.y, at.z).setColor(shade(color, metal, gain * corner.light, normal, at))
                .setUv(painted ? KnifeSkin.u(x) : (pattern % 2 + u) / 2, painted ? KnifeSkin.v(y) : (pattern / 2 + v) / 2)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(normal.x, normal.y, normal.z);
    }

    /** The entity shader has no reflections. Bake a sky, a dark horizon, warm ground and one lamp into the vertices. */
    static int shade(int color, float metal, float gain, Vector3f normal, Vector3f at) {
        float length = Math.max(.001f, at.length());
        float vx = -at.x / length, vy = -at.y / length, vz = -at.z / length;
        float facing = normal.x * vx + normal.y * vy + normal.z * vz;
        float rx = 2 * facing * normal.x - vx, ry = 2 * facing * normal.y - vy, rz = 2 * facing * normal.z - vz;
        float sky = ramp(-.12f, .85f, ry), ground = ramp(-.02f, -.7f, ry), panel = ramp(.12f, .02f, Math.abs(ry - .42f - .25f * rx));
        float rim = 1 - Math.clamp(Math.abs(facing), 0, 1);
        rim *= rim * rim;
        float lamp = Math.max(0, rx * LAMP.x + ry * LAMP.y + rz * LAMP.z);
        lamp *= lamp * lamp;
        lamp *= lamp * lamp;
        float glare = metal * gain * (165 * lamp + 26 * panel + 30 * rim);
        float base = .60f + .30f * panel;
        float red = base + .62f * sky + .10f * ground, green = base + .68f * sky + .07f * ground, blue = base + .80f * sky;
        return 0xff000000 | channel(color >> 16, gain * (1 + metal * (red - 1)), glare) << 16
                | channel(color >> 8, gain * (1 + metal * (green - 1)), glare) << 8 | channel(color, gain * (1 + metal * (blue - 1)), glare);
    }

    private static float ramp(float from, float to, float value) {
        float t = Math.clamp((value - from) / (to - from), 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static int channel(int value, float level, float glare) {
        return Math.clamp(Math.round((value & 255) * level + glare), 0, 255);
    }

    /** Brightness of a surface pattern at a texel of its quarter. */
    static float pattern(int pattern, int x, int y) {
        return switch (pattern) {
            // Fine vertical grinding marks that waver a little along the blade.
            case BRUSHED -> STREAKS[(x + y / 23) % TILE] * .7f + STREAKS[(x * 3 + 41) % TILE] * .3f;
            case KNURLED -> (x + y) % 6 < 2 || Math.floorMod(x - y, 6) < 2 ? .7f : 1;
            case CORD -> (.55f + .45f * (float)Math.sin(Math.floorMod(x * 2 + y, 14) * Math.PI / 13)) * (Math.floorMod(x - y * 2, 5) == 0 ? .84f : 1);
            default -> 1;
        };
    }

    private static final float[] STREAKS = streaks();
    private static float[] streaks() {
        var random = new java.util.Random(26);
        float[] streaks = new float[TILE];
        for (int i = 0; i < TILE; i++) streaks[i] = .88f + .12f * random.nextFloat();
        return streaks;
    }

    private static Identifier texture() {
        var id = Identifier.fromNamespaceAndPath("vibe", "model/knife_surface");
        try (NativeImage image = new NativeImage(TILE * 2, TILE * 2, false)) {
            for (int y = 0; y < TILE * 2; y++) for (int x = 0; x < TILE * 2; x++)
                image.setPixel(x, y, gray(pattern(x / TILE + y / TILE * 2, x % TILE, y % TILE)));
            var sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
            var texture = TextureResources.from2dImage(id::toString, image, sampler);
            Minecraft.getInstance().getTextureManager().registerProvider(id, new ExternalTextureProvider(texture));
        }
        return id;
    }

    private static int gray(float level) {
        int value = Math.clamp(Math.round(level * 255), 0, 255);
        return 0xff000000 | value * 0x10101;
    }
}
