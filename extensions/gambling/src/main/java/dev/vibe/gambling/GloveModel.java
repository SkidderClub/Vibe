package dev.vibe.gambling;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.vibe.gambling.KnifeMesh.Material;
import java.util.function.BiConsumer;

/**
 * Gloves over the end of the player's blocky arm, in pixels of the player model: Y runs down to the knuckles at 10,
 * -X is the back of a right hand and -Z its thumb.
 */
final class GloveModel {
    private static final Material CLOTH = new Material(KnifeMesh.KNURLED, 0xff555c68, .12f).painted(1), LEATHER = new Material(KnifeMesh.PLAIN, 0xff6b4a34, .25f).painted(.95f);
    private static final Material BLACK = new Material(KnifeMesh.KNURLED, 0xff23262c, .12f), GRIP = new Material(KnifeMesh.PLAIN, 0xff2d3138, .2f), SEAM = new Material(KnifeMesh.PLAIN, 0xff14161a, .1f);
    private static final Material PLATE = new Material(KnifeMesh.PLAIN, 0xff3c424c, .6f).asTrim(), STEEL = new Material(KnifeMesh.BRUSHED, 0xffc0c8d2, 1).asTrim();
    private static final Material WHITE = new Material(KnifeMesh.PLAIN, 0xffe6e8ea, .15f), RED = new Material(KnifeMesh.PLAIN, 0xffc2392f, .2f), BAND = new Material(KnifeMesh.CORD, 0xffc9bda4, .05f).painted(.95f);

    private GloveModel() { }

    static void draw(GloveType type, boolean right, boolean slim, PoseStack pose, BiConsumer<KnifeMesh, PoseStack> out) {
        pose.pushPose();
        try {
            float side = right ? 1 : -1;
            // A slim arm is three pixels wide and keeps its inner edge.
            pose.scale(1 / 16f, 1 / 16f, 1 / 16f);
            pose.translate(-side * (slim ? .5f : 1), 0, 0);
            pose.scale(side * (slim ? .8f : 1), 1, 1);
            if (Hands.holding) pose.rotateDegrees(Axis.YP, 90);
            out.accept(type.mesh(), pose);
        } finally { pose.popPose(); }
    }

    /** Both gloves next to each other for a picture, in the space where the camera looks along -Z. */
    static void pair(GloveType type, PoseStack pose, BiConsumer<KnifeMesh, PoseStack> out) {
        for (int side : new int[]{-1, 1}) {
            pose.pushPose();
            pose.translate(side * 3.7f, side * .35f, side * -.6f);
            // Backs of the hands to the viewer, knuckles up, thumbs towards each other.
            pose.rotateDegrees(Axis.ZP, side * -9);
            pose.rotateDegrees(Axis.XP, 14);
            pose.rotateDegrees(Axis.YP, side < 0 ? 68 : 112);
            pose.scale(1, 1, side);
            pose.translate(0, -7.4f, 0);
            out.accept(type.mesh(), pose);
            pose.popPose();
        }
    }

    private static float[] p(float x, float y) { return new float[]{x, y}; }

    private static KnifeMesh box(KnifeMesh mesh, Material material, float x0, float y0, float z0, float x1, float y1, float z1, float bevel) {
        return mesh.slab(material, (z0 + z1) / 2, (z1 - z0) / 2, bevel, p(x0, y0), p(x1, y0), p(x1, y1), p(x0, y1));
    }

    /** A sleeve around the whole arm. */
    private static KnifeMesh band(KnifeMesh mesh, Material material, float from, float to, float grow, float bevel) {
        return box(mesh, material, -2 - grow, from, -2 - grow, 2 + grow, to, 2 + grow, bevel);
    }

    /** Four fingers curled over the end, parted by dark seams, and the thumb across the front. */
    private static KnifeMesh fingers(KnifeMesh mesh, Material material, Material thumb) {
        for (int i = 0; i < 4; i++) box(mesh, material, -2.62f, 8.5f, -2.42f + i * 1.24f, 2.62f, 10.62f, -1.3f + i * 1.24f, .22f);
        return box(mesh, thumb, -1.5f, 7, -2.85f, 1.9f, 8.3f, -2.2f, .2f);
    }

    static KnifeMesh create(GloveType type) {
        var mesh = new KnifeMesh().skin(5, 0, -42).wrap();
        switch (type) {
            case SPORT -> {
                band(mesh, CLOTH, 5.6f, 10.4f, .42f, .4f);
                fingers(mesh, CLOTH, BLACK);
                band(mesh, BLACK, 4.6f, 6, .62f, .25f);
                band(mesh, WHITE, 5.15f, 5.45f, .68f, .06f);
                // A panel on the back of the hand between two light stripes.
                box(mesh, BLACK, -2.66f, 6.5f, -1.5f, -2.3f, 8.4f, 1.5f, .1f);
                for (float z : new float[]{-1.75f, 1.45f}) box(mesh, WHITE, -2.72f, 6.3f, z, -2.3f, 8.6f, z + .3f, .05f);
            }
            case DRIVER -> {
                band(mesh, LEATHER, 5.8f, 10.4f, .4f, .45f);
                fingers(mesh, LEATHER, LEATHER);
                band(mesh, GRIP, 5.2f, 6.1f, .55f, .2f);
                // Knuckle holes and a buttoned strap.
                for (int i = 0; i < 4; i++) box(mesh, SEAM, -2.74f, 8.7f, -2.12f + i * 1.24f, -2.5f, 9.3f, -1.6f + i * 1.24f, .06f);
                box(mesh, SEAM, -2.5f, 6.4f, -1, -2.3f, 7.7f, 1, .05f);
                box(mesh, LEATHER, -2.75f, 5.35f, -.55f, -2.3f, 6.6f, .55f, .1f);
                box(mesh, STEEL, -2.9f, 6.05f, -.22f, -2.6f, 6.45f, .22f, .08f);
            }
            case WRAPS -> {
                for (int i = 0; i < 9; i++) band(mesh, BAND, 4.3f + i * .62f, 5 + i * .62f, i % 2 == 0 ? .36f : .46f, .14f);
                for (int i = 0; i < 4; i++) box(mesh, BAND, -2.6f, 9, -2.36f + i * 1.22f, 2.6f, 10.55f, -1.32f + i * 1.22f, .2f);
                // Loose turns across the back of the hand and one between the thumb and the fingers.
                mesh.slab(BAND, 0, 2.62f, .1f, p(-2.6f, 6.1f), p(-2.6f, 7), p(2.6f, 8.6f), p(2.6f, 7.7f));
                mesh.slab(BAND, 0, 2.54f, .1f, p(-2.54f, 8.4f), p(-2.54f, 7.7f), p(2.54f, 5.7f), p(2.54f, 6.4f));
                box(mesh, BAND, -1.5f, 7.1f, -2.8f, 1.7f, 8.2f, -2.2f, .16f);
            }
            case MOTO -> {
                band(mesh, CLOTH, 5.4f, 10.4f, .42f, .35f);
                fingers(mesh, LEATHER, BLACK);
                band(mesh, GRIP, 3.9f, 5.8f, .72f, .3f);
                band(mesh, STEEL, 4.7f, 5, .78f, .06f);
                // Hard shells over the knuckles, with a vent in the plate behind them.
                for (int i = 0; i < 4; i++) box(mesh, PLATE, -3.15f, 8.35f, -2.3f + i * 1.24f, -2.4f, 9.75f, -1.42f + i * 1.24f, .28f);
                box(mesh, PLATE, -3, 6.1f, -1.75f, -2.3f, 8, 1.75f, .3f);
                for (int i = 0; i < 3; i++) box(mesh, SEAM, -3.05f, 6.5f, -1.1f + i * .85f, -2.8f, 7.6f, -.75f + i * .85f, .04f);
            }
            case SPECIALIST -> {
                band(mesh, CLOTH, 5.3f, 10.4f, .4f, .35f);
                fingers(mesh, BLACK, CLOTH);
                band(mesh, BLACK, 4.2f, 5.7f, .56f, .25f);
                // Cut fingertips, foam pads and a pull strap.
                for (int i = 0; i < 4; i++) box(mesh, RED, -2.68f, 8.35f, -2.36f + i * 1.24f, 2.68f, 8.6f, -1.36f + i * 1.24f, .05f);
                for (int i = 0; i < 2; i++) box(mesh, GRIP, -2.85f, 6.1f + i * 1.1f, -1.7f, -2.3f, 7 + i * 1.1f, 1.7f, .2f);
                box(mesh, RED, -2.8f, 4.6f, -1.4f, -2.4f, 5.2f, 2.8f, .08f);
            }
            case BLOODHOUND -> {
                band(mesh, LEATHER, 5.5f, 10.4f, .42f, .4f);
                fingers(mesh, GRIP, LEATHER);
                band(mesh, LEATHER, 4, 5.7f, .66f, .3f);
                band(mesh, SEAM, 5.5f, 5.75f, .7f, .05f);
                // Studs in rows, and a spike over every knuckle.
                for (int i = 0; i < 4; i++) {
                    float z = -1.86f + i * 1.24f;
                    mesh.turned(STEEL, 0, 0, 9.2f, z, p(-3.5f, 0), p(-2.55f, .42f), p(-2.4f, .5f));
                    for (int row = 0; row < 2; row++) mesh.turned(STEEL, 0, 0, 6.4f + row * 1.1f, z, p(-2.75f, 0), p(-2.68f, .22f), p(-2.4f, .28f));
                }
                for (int i = 0; i < 4; i++) mesh.turned(STEEL, 0, 0, 4.85f, -1.86f + i * 1.24f, p(-2.95f, 0), p(-2.88f, .22f), p(-2.6f, .28f));
            }
        }
        return mesh;
    }
}
