package dev.vibe.gambling;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.Arrays;

/** Draws the weapon models without the GPU, for the pictures in the casino. Every weapon and finish gets its real look. */
public final class WeaponImage {
    private static final int SAMPLES = 3;
    private final int width, height, w, h;
    private final int[] color;
    private final float[] depth;
    private final float focal;

    /** The focal length is in heights of the picture. */
    WeaponImage(int width, int height, float focal) {
        this.width = width;
        this.height = height;
        w = width * SAMPLES;
        h = height * SAMPLES;
        this.focal = focal * h;
        color = new int[w * h];
        depth = new float[w * h];
        Arrays.fill(depth, Float.NEGATIVE_INFINITY);
    }

    /** Where the model starts and ends along its length, its middle and its height. */
    static float[] frame(Weapon weapon) {
        float from, to, middle, tall;
        if (weapon instanceof KnifeType knife) {
            from = knife == KnifeType.M9_BAYONET || knife == KnifeType.TACTICAL ? -53 : -48;
            to = 44;
            middle = knife.motion == KnifeType.KARAMBIT || knife == KnifeType.TALON ? -7.5f : knife == KnifeType.FLIP ? .5f : 0;
            tall = 30;
        } else if (weapon instanceof GloveType) {
            from = -8; to = 8; middle = 0; tall = 9.5f;
        } else {
            float[][] box = {{-29, 16, -5, 30}, {-44, 34, -6, 40}, {-69, 41, -3, 44}, {-58, 40, 0, 40}, {-68, 41, -1, 30}, {-84, 48, 0, 34},
                    {-43, 16, -5, 30}, {-37, 18, -4, 32}, {-52, 34, -6, 40}, {-74, 42, -4, 44}, {-69, 42, -4, 44}, {-51, 38, -3, 40}, {-91, 50, 0, 36}};
            float[] own = box[((GunType)weapon).ordinal()];
            return own;
        }
        return new float[]{from, to, middle, tall};
    }

    /** The parts of a weapon at rest. */
    static void model(Weapon weapon, PoseStack pose, java.util.function.BiConsumer<KnifeMesh, PoseStack> out) {
        if (weapon instanceof KnifeType knife) knife.model().draw(pose, 0, 0, out);
        else if (weapon instanceof GunType gun) gun.model().draw(pose, gun, 0, 0, out);
        else GloveModel.pair((GloveType)weapon, pose, out);
    }

    /** A weapon from the side, turned a little towards the viewer, as ARGB pixels. */
    public static int[] of(Weapon weapon, KnifeSkin skin, int width, int height) {
        var image = new WeaponImage(width, height, 8);
        var pose = new PoseStack();
        float[] frame = frame(weapon);
        float from = frame[0], to = frame[1], middle = frame[2], tall = frame[3];
        float scale = Math.min(.92f * width / height / (to - from), .9f / tall);
        pose.translate(0, 0, -8);
        pose.rotateDegrees(Axis.XP, 9);
        pose.rotateDegrees(Axis.YP, -13);
        pose.rotateDegrees(Axis.ZP, weapon instanceof KnifeType ? -7 : weapon instanceof GunType ? -3 : 0);
        pose.scale(scale, scale, scale);
        pose.translate(-(from + to) / 2, -middle, 0);
        image.draw(weapon, skin, pose, 0, 0, 0, 0);
        return image.pixels();
    }

    void draw(Weapon weapon, KnifeSkin skin, PoseStack pose, float blade, float bite, float slide, float drop) {
        if (weapon instanceof KnifeType knife) knife.model().draw(pose, blade, bite, (mesh, at) -> mesh(mesh, at, skin));
        else if (weapon instanceof GloveType glove) GloveModel.pair(glove, pose, (mesh, at) -> mesh(mesh, at, skin));
        else if (weapon instanceof GunType gun) gun.model().draw(pose, gun, slide, drop, (mesh, at) -> mesh(mesh, at, skin));
    }

    void mesh(KnifeMesh mesh, PoseStack pose, KnifeSkin skin) {
        boolean skinned = skin != KnifeSkin.VANILLA;
        mesh.emit(pose.last(), new Quads(null), 0, skin, skinned, false);
        if (skinned) mesh.emit(pose.last(), new Quads(skin), 0, skin, true, true);
    }

    int[] pixels() {
        int[] result = new int[width * height];
        for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) {
            int a = 0, r = 0, g = 0, b = 0;
            for (int sy = 0; sy < SAMPLES; sy++) for (int sx = 0; sx < SAMPLES; sx++) {
                int c = color[(y * SAMPLES + sy) * w + x * SAMPLES + sx];
                if (c == 0) continue;
                a++;
                r += c >> 16 & 255;
                g += c >> 8 & 255;
                b += c & 255;
            }
            if (a > 0) result[y * width + x] = a * 255 / (SAMPLES * SAMPLES) << 24 | r / a << 16 | g / a << 8 | b / a;
        }
        return result;
    }

    /** Collects four corners at a time and fills them. */
    private final class Quads implements VertexConsumer {
        private final KnifeSkin skin;
        /** Per corner: screen x and y, one over depth, u, v and the shaded color. */
        private final float[][] corners = new float[4][8];
        private int count;

        Quads(KnifeSkin skin) { this.skin = skin; }

        @Override public VertexConsumer addVertex(float x, float y, float z) {
            float near = 1 / Math.max(.01f, -z);
            float[] corner = corners[count];
            corner[0] = w / 2f + x * near * focal;
            corner[1] = h / 2f - y * near * focal;
            corner[2] = near;
            return this;
        }
        @Override public VertexConsumer setColor(int argb) {
            for (int i = 0; i < 3; i++) corners[count][5 + i] = argb >> 16 - 8 * i & 255;
            return this;
        }
        @Override public VertexConsumer setColor(int r, int g, int b, int a) { return setColor(a << 24 | r << 16 | g << 8 | b); }
        @Override public VertexConsumer setUv(float u, float v) {
            corners[count][3] = u;
            corners[count][4] = v;
            return this;
        }
        @Override public VertexConsumer setUv1(int u, int v) { return this; }
        @Override public VertexConsumer setUv2(int u, int v) { return this; }
        @Override public VertexConsumer setUv3(float u, float v) { return this; }
        @Override public VertexConsumer setLineWidth(float width) { return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) {
            float light = Math.min(1, .5f + .45f * Math.max(0, .82f * y + .55f * z) + .2f * Math.max(0, z));
            for (int i = 5; i < 8; i++) corners[count][i] *= light;
            if (++count == 4) {
                triangle(corners[0], corners[1], corners[2]);
                triangle(corners[0], corners[2], corners[3]);
                count = 0;
            }
            return this;
        }

        private void triangle(float[] a, float[] b, float[] c) {
            float area = (b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0]);
            if (Math.abs(area) < 1e-6f) return;
            int left = (int)Math.max(0, Math.min(a[0], Math.min(b[0], c[0]))), right = (int)Math.min(w - 1, Math.max(a[0], Math.max(b[0], c[0])));
            int top = (int)Math.max(0, Math.min(a[1], Math.min(b[1], c[1]))), bottom = (int)Math.min(h - 1, Math.max(a[1], Math.max(b[1], c[1])));
            for (int y = top; y <= bottom; y++) for (int x = left; x <= right; x++) {
                float px = x + .5f, py = y + .5f;
                float k = ((b[0] - px) * (c[1] - py) - (b[1] - py) * (c[0] - px)) / area, l = ((c[0] - px) * (a[1] - py) - (c[1] - py) * (a[0] - px)) / area, m = 1 - k - l;
                if (k < 0 || l < 0 || m < 0) continue;
                float near = k * a[2] + l * b[2] + m * c[2];
                int at = y * w + x;
                if (near <= depth[at]) continue;
                depth[at] = near;
                float ka = k * a[2] / near, lb = l * b[2] / near, mc = 1 - ka - lb;
                int texel = texel(ka * a[3] + lb * b[3] + mc * c[3], ka * a[4] + lb * b[4] + mc * c[4]), result = 0xff;
                for (int i = 0; i < 3; i++)
                    result = result << 8 | Math.clamp(Math.round((ka * a[5 + i] + lb * b[5 + i] + mc * c[5 + i]) * (texel >> 16 - 8 * i & 255) / 255), 0, 255);
                color[at] = result;
            }
        }

        private int texel(float u, float v) {
            if (skin != null) return skin.color(u * 100 - 50, v * 50 - 30);
            int x = Math.clamp((int)(u * 2 * KnifeMesh.TILE), 0, 2 * KnifeMesh.TILE - 1), y = Math.clamp((int)(v * 2 * KnifeMesh.TILE), 0, 2 * KnifeMesh.TILE - 1);
            int level = Math.clamp(Math.round(255 * KnifeMesh.pattern(x / KnifeMesh.TILE + y / KnifeMesh.TILE * 2, x % KnifeMesh.TILE, y % KnifeMesh.TILE)), 0, 255);
            return level * 0x10101;
        }
    }
}
