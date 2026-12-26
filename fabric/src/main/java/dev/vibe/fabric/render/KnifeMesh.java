package dev.vibe.fabric.render;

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
    private record Corner(Vector3f at, Vector3f normal) { }
    private record Face(Corner a, Corner b, Corner c, Corner d, Material material) { }

    private static final int TILE = 256;
    private static final Vector3f LAMP = new Vector3f(-.42f, .72f, .55f).normalize();
    private static Identifier surface;
    private final List<Face> faces = new ArrayList<>();

    int size() { return faces.size(); }

    /** A ground blade: flat spine, flats down to the grind line, then a polished bevel to the edge. */
    KnifeMesh blade(Material spine, Material flat, Material bevel, float grind, float[]... stations) {
        spine = spine.painted(.8f);
        flat = flat.painted(.95f);
        bevel = bevel.painted(1.15f);
        float[][] ring = {{0,.5f},{.05f,.9f},{grind,1},{1,0},{grind,-1},{.05f,-.9f},{0,-.5f}};
        return loft(ring, new Material[]{spine, flat, bevel, bevel, flat, spine, spine}, false, stations);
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
        return loft(ring, materials, true, stations);
    }

    private static float power(double value, float exponent) {
        return (float)(Math.signum(value) * Math.pow(Math.abs(value), exponent));
    }

    private KnifeMesh loft(float[][] ring, Material[] materials, boolean round, float[]... stations) {
        float[][] path = refine(stations);
        int rows = path.length, count = ring.length;
        var points = new Vector3f[rows][count];
        var centers = new Vector3f[rows];
        for (int row = 0; row < rows; row++) {
            float[] s = path[row];
            centers[row] = new Vector3f((s[0] + s[2]) / 2, (s[1] + s[3]) / 2, 0);
            for (int i = 0; i < count; i++)
                points[row][i] = new Vector3f(s[0] + (s[2] - s[0]) * ring[i][0], s[1] + (s[3] - s[1]) * ring[i][0], s[4] * ring[i][1]);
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
            faces.add(new Face(corner(points, flat, row, i, i, -1, round), corner(points, flat, row + 1, i, i, -1, round),
                    corner(points, flat, row + 1, j, i, 1, round), corner(points, flat, row, j, i, 1, round), materials[i]));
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

    private static Corner corner(Vector3f[][] points, Vector3f[][] flat, int row, int point, int strip, int beside, boolean round) {
        var normal = new Vector3f();
        int count = flat[0].length, other = (strip + beside + count) % count;
        for (int r = Math.max(0, row - 1); r <= Math.min(flat.length - 1, row); r++) {
            normal.add(flat[r][strip]);
            if (round) normal.add(flat[r][other]);
        }
        return new Corner(points[row][point], normal.lengthSquared() < 1e-9f ? normal.set(0, 0, 1) : normal.normalize());
    }

    /** Catmull-Rom between the stations, so a handful of measurements still gives a smooth outline. */
    private static float[][] refine(float[][] stations) {
        if (stations.length < 3) return stations;
        int steps = 4, segments = stations.length - 1;
        var result = new float[segments * steps + 1][];
        for (int i = 0; i < segments; i++) for (int step = 0; step < steps; step++) {
            float t = step / (float)steps;
            float[] a = stations[Math.max(0, i - 1)], b = stations[i], c = stations[i + 1], d = stations[Math.min(segments, i + 2)];
            float[] at = new float[5];
            for (int k = 0; k < 5; k++)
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

    void submit(PoseStack pose, SubmitNodeCollector collector, int light, KnifeSkin skin) {
        if (surface == null) surface = texture();
        var paint = skin.texture();
        submit(pose, collector, light, skin, surface, paint != null, false);
        if (paint != null) submit(pose, collector, light, skin, paint, true, true);
    }

    private void submit(PoseStack pose, SubmitNodeCollector collector, int light, KnifeSkin skin, Identifier texture,
                        boolean skinned, boolean painted) {
        if (painted && faces.stream().noneMatch(face -> face.material.paint > 0)) return;
        collector.submitCustomGeometry(pose, RenderTypes.entityCutout(texture, false), (matrix, out) -> {
            Vector3f normal = new Vector3f(), at = new Vector3f();
            for (Face face : faces) {
                var material = face.material;
                if (skinned && material.paint > 0 != painted) continue;
                int color = painted ? gray(material.paint) : skinned && material.trim && skin.trim != 0 ? skin.trim : material.color;
                // Level above one brightens the ground edge of a painted blade.
                float gain = painted ? Math.max(1, material.paint) : 1, metal = painted ? skin.metal : material.metal;
                for (var corner : new Corner[]{face.a, face.b, face.c, face.d})
                    vertex(out, matrix, corner, material.pattern, color, metal, gain, painted, light, normal, at);
            }
        });
    }

    private static void vertex(VertexConsumer out, PoseStack.Pose matrix, Corner corner, int pattern, int color, float metal, float gain,
                               boolean painted, int light, Vector3f normal, Vector3f at) {
        matrix.transformNormal(corner.normal, normal);
        matrix.pose().transformPosition(corner.at, at);
        float u = Math.clamp((corner.at.x + 50) / 100, .01f, .99f), v = Math.clamp((corner.at.y + 50) / 100, .01f, .99f);
        out.addVertex(at.x, at.y, at.z).setColor(shade(color, metal, gain, normal, at))
                .setUv(painted ? KnifeSkin.u(corner.at.x) : (pattern % 2 + u) / 2, painted ? KnifeSkin.v(corner.at.y) : (pattern / 2 + v) / 2)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(normal.x, normal.y, normal.z);
    }

    /** The entity shader has no reflections. Bake a bright sky, a dark horizon and one lamp into the vertices. */
    static int shade(int color, float metal, float gain, Vector3f normal, Vector3f at) {
        float length = Math.max(.001f, at.length());
        float vx = -at.x / length, vy = -at.y / length, vz = -at.z / length;
        float facing = normal.x * vx + normal.y * vy + normal.z * vz;
        float rx = 2 * facing * normal.x - vx, ry = 2 * facing * normal.y - vy, rz = 2 * facing * normal.z - vz;
        float sky = Math.clamp((ry + .45f) / 1.25f, 0, 1);
        sky = sky * sky * (3 - 2 * sky);
        float lamp = Math.max(0, rx * LAMP.x + ry * LAMP.y + rz * LAMP.z);
        lamp *= lamp * lamp;
        lamp *= lamp * lamp;
        float level = gain * (1 + metal * (.78f + .62f * sky - 1));
        float glare = 170 * metal * lamp;
        return 0xff000000 | channel(color >> 16, level, glare) << 16 | channel(color >> 8, level, glare) << 8
                | channel(color, level, glare);
    }

    private static int channel(int value, float level, float glare) {
        return Math.clamp(Math.round((value & 255) * level + glare), 0, 255);
    }

    private static Identifier texture() {
        var id = Identifier.fromNamespaceAndPath("vibe", "model/knife_surface");
        var random = new java.util.Random(26);
        float[] streaks = new float[TILE];
        for (int i = 0; i < TILE; i++) streaks[i] = .86f + .14f * random.nextFloat();
        try (NativeImage image = new NativeImage(TILE * 2, TILE * 2, false)) {
            for (int y = 0; y < TILE; y++) for (int x = 0; x < TILE; x++) {
                image.setPixel(x, y, -1);
                // Fine vertical grinding marks that waver a little along the blade.
                float brushed = streaks[(x + y / 23) % TILE] * .7f + streaks[(x * 3 + 41) % TILE] * .3f;
                image.setPixel(TILE + x, y, gray(brushed));
                boolean diamond = (x + y) % 6 < 2 || Math.floorMod(x - y, 6) < 2;
                image.setPixel(x, TILE + y, gray(diamond ? .7f : 1));
                int row = Math.floorMod(x * 2 + y, 14);
                float cord = .55f + .45f * (float)Math.sin(row * Math.PI / 13);
                image.setPixel(TILE + x, TILE + y, gray(cord * (Math.floorMod(x - y * 2, 5) == 0 ? .84f : 1)));
            }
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
