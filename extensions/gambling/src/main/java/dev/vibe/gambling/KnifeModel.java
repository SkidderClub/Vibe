package dev.vibe.gambling;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.vibe.gambling.KnifeMesh.Material;
import net.minecraft.client.renderer.SubmitNodeCollector;

/** Own low-poly takes on the knife shapes. The handle holds still, the blade and a second handle can hinge on it. */
record KnifeModel(KnifeMesh body, KnifeMesh blade, float hingeY, KnifeMesh bite, float biteY) {
    private static final Material STEEL = new Material(KnifeMesh.BRUSHED, 0xffc3cedc, 1), EDGE = new Material(KnifeMesh.PLAIN, 0xfff4f8fc, 1);
    private static final Material DARK_STEEL = new Material(KnifeMesh.BRUSHED, 0xff7f8a9a, 1).asTrim(), GUNMETAL = new Material(KnifeMesh.PLAIN, 0xff596274, .9f).asTrim();
    private static final Material GROOVE = new Material(KnifeMesh.PLAIN, 0xff424a58, .6f).painted(.45f), GOLD = new Material(KnifeMesh.PLAIN, 0xfff0ba50, 1);
    private static final Material BRASS = new Material(KnifeMesh.PLAIN, 0xffc79a4e, 1), RUBBER = new Material(KnifeMesh.KNURLED, 0xff3b4048, .25f);
    private static final Material OLIVE = new Material(KnifeMesh.KNURLED, 0xff566046, .2f), WOOD = new Material(KnifeMesh.BRUSHED, 0xff96562e, .3f);
    private static final Material HOLE = new Material(KnifeMesh.PLAIN, 0xff14171c, .1f);
    private static final Material TAN = new Material(KnifeMesh.KNURLED, 0xffa88a5e, .2f), CORD = new Material(KnifeMesh.CORD, 0xff6d7350, .1f);

    static KnifeModel create(KnifeType type) {
        return switch (type) {
            case BUTTERFLY -> butterfly();
            case KARAMBIT -> karambit();
            case M9_BAYONET -> bayonet();
            case FLIP -> flip();
            case HUNTSMAN -> huntsman();
            case TALON -> talon();
            case SKELETON -> skeleton();
            default -> ValorantModels.knife(type);
        };
    }

    void draw(PoseStack pose, float bladeAngle, float biteAngle, java.util.function.BiConsumer<KnifeMesh, PoseStack> out) {
        out.accept(body, pose);
        if (blade == null) return;
        pose.pushPose();
        try {
            pose.translate(0, hingeY, 0);
            pose.rotateDegrees(Axis.ZP, bladeAngle);
            out.accept(blade, pose);
            if (bite != null) {
                // The second handle is pinned to the blade, so it travels along with it.
                pose.translate(0, biteY, 0);
                pose.rotateDegrees(Axis.ZP, biteAngle - bladeAngle);
                out.accept(bite, pose);
            }
        } finally { pose.popPose(); }
    }

    private static float[] p(float x, float y) { return new float[]{x, y}; }

    /** Thumb grooves along a spine. */
    static void jimping(KnifeMesh mesh, float from, float y, float slope, int count, float half) {
        for (int i = 0; i < count; i++) {
            float x = from - i * 1.05f, top = y + slope * i;
            mesh.slab(DARK_STEEL, 0, half, .08f, p(x, top - .5f), p(x, top + .3f), p(x - .3f, top + .5f), p(x - .6f, top + .3f), p(x - .6f, top - .5f));
        }
    }

    private static KnifeModel butterfly() {
        var blade = new KnifeMesh().blade(DARK_STEEL, STEEL, EDGE, .56f, new float[][]{
                {2.4f,.5f,2.4f,-4.9f,.52f,.95f,0,0}, {-3.4f,.7f,-3.4f,-5.1f,.55f,.95f,0,0}, {-6,1.1f,-6,-5.3f,.56f,.7f,0,0}, {-9,1.7f,-9,-5.7f,.56f,.56f,0,1},
                {-20,2.2f,-20,-6.3f,.54f,.54f,0,1}, {-28,2.1f,-28,-6.2f,.47f,.52f,.15f,1}, {-31.5f,1.7f,-31.5f,-6,.43f,.5f,.6f,0}, {-37,.1f,-36.6f,-5.2f,.3f,.48f,1,0}, {-43.6f,-3,-43.6f,-3.1f,.03f,.5f,1,0}});
        blade.pin(GOLD, -5.4f, -2.2f, .75f, .56f).pin(EDGE, -5.4f, -2.2f, .35f, .66f);
        return new KnifeModel(channel(1), blade, 2.2f, channel(-1), -4.4f);
    }

    /** A skeletonized channel handle around its own pivot. The outer wall is on the given side. */
    private static KnifeMesh channel(int outer) {
        var mesh = new KnifeMesh();
        float base = outer > 0 ? 2.2f : 0;
        for (float y : new float[]{-1.95f, .95f}) {
            mesh.sides(GUNMETAL, -1.8f, base + y, 43, base + y + 1, .84f, 1.5f);
            mesh.sides(GOLD, -1.2f, base + (y < 0 ? -2.08f : 1.45f), 42.4f, base + (y < 0 ? -1.45f : 2.08f), .6f, .84f);
        }
        float[][] bars = {{-1.8f,2.4f},{9,10.8f},{17,18.8f},{25,26.8f},{33,34.8f},{39.8f,43}};
        for (float[] bar : bars) mesh.sides(GUNMETAL, bar[0], base - 1.2f, bar[1], base + 1.2f, .84f, 1.48f);
        float wall = outer > 0 ? base + 1.4f : base - 1.85f;
        mesh.plate(GUNMETAL, 6, wall, -.84f, 43, wall + .45f, .84f);
        mesh.pin(GOLD, 0, base, 1.25f, 1.5f).pin(EDGE, 0, base, .6f, 1.62f).pin(GOLD, 41.4f, base, .7f, 1.5f);
        if (outer < 0) mesh.plate(EDGE, 42.6f, base - .7f, -.5f, 45.4f, base + 1.7f, .5f);
        return mesh;
    }

    private static KnifeModel karambit() {
        var mesh = new KnifeMesh().blade(DARK_STEEL, STEEL, EDGE, .5f, new float[][]{
                {3,3.4f,3,-3.2f,.95f,.95f,0,0}, {-2.6f,4.2f,-2,-3,.95f,.92f,0,0}, {-5.4f,4.5f,-4.4f,-3.1f,.95f,.6f,0,0}, {-9.5f,4.7f,-7.8f,-3.4f,.93f,.52f,.1f,1}, {-17,3.8f,-13.4f,-4.6f,.86f,.5f,.35f,1},
                {-23.6f,1.4f,-18.4f,-6.9f,.76f,.49f,.7f,.6f}, {-30.4f,-3.8f,-24.6f,-10.9f,.58f,.48f,1,0}, {-34.8f,-10.8f,-30.6f,-15.8f,.36f,.46f,1,0}, {-37,-21,-36.8f,-21.1f,.03f,.5f,1,0}});
        jimping(mesh, -1.4f, 4.5f, .1f, 5, .8f);
        float[][] handle = {{1.5f,3.5f,1.5f,-3.6f,1.7f}, {5,3.7f,5.2f,-2.7f,2}, {9,3.5f,9.2f,-3.9f,2.12f}, {13.4f,3,13.2f,-3.5f,2.15f}, {18,2.3f,17,-4.9f,2.1f}, {22.4f,1,20.8f,-4.5f,2},
                {27,-.7f,25,-6.6f,1.85f}, {32.3f,-3,30.2f,-8.2f,1.35f}};
        mesh.grip(RUBBER, .72f, handle).grip(GUNMETAL, .5f, inset(handle, .35f, -.55f));
        // Polished bolster in front of the scales, and a double rim on the ring.
        mesh.grip(DARK_STEEL, .5f, new float[]{.4f,3.7f,.4f,-3.7f,1.6f}, new float[]{1.8f,3.8f,1.8f,-3.7f,1.86f}, new float[]{3,3.8f,3,-3.4f,1.95f});
        mesh.ring(GUNMETAL, 36.2f, -7.2f, 5, 1.25f, 1.2f).ring(DARK_STEEL, 36.2f, -7.2f, 5, .8f, 1.42f);
        return new KnifeModel(mesh.pin(EDGE, 6, .1f, .85f, 2).pin(EDGE, 22.5f, -2.3f, .85f, 1.95f), null, 0, null, 0);
    }

    /** The liner between two scales: a little taller than the handle and thinner. */
    private static float[][] inset(float[][] stations, float rise, float thin) {
        var result = new float[stations.length][];
        for (int i = 0; i < stations.length; i++) {
            float[] s = stations[i];
            result[i] = new float[]{s[0], s[1] + rise, s[2], s[3] - rise, s[4] * (1 + thin)};
        }
        return result;
    }

    private static KnifeModel bayonet() {
        var mesh = new KnifeMesh().blade(DARK_STEEL, STEEL, EDGE, .6f, new float[][]{
                {2,3.7f,2,-3.7f,1.05f,.95f,0,0}, {-3.6f,3.7f,-3.6f,-3.7f,1.05f,.95f,0,0}, {-6.6f,3.7f,-6.6f,-3.9f,1.05f,.68f,0,.2f}, {-9,3.7f,-9,-4,1.05f,.6f,0,1}, {-20,3.7f,-20,-4.2f,1.02f,.59f,0,1},
                {-31,3.6f,-31,-4.2f,.95f,.58f,0,1}, {-35,3.1f,-35,-4.1f,.88f,.56f,.4f,0}, {-39,1.9f,-39.6f,-3.7f,.74f,.52f,1,0}, {-45,.6f,-46.4f,-2.3f,.45f,.5f,1,0}, {-51.4f,.05f,-51.4f,-.05f,.03f,.5f,1,0}});
        // Saw teeth along the spine.
        for (int i = 0; i < 11; i++) {
            float x = -28 + i * 1.95f;
            mesh.slab(DARK_STEEL, 0, .8f, .1f, p(x, 3.2f), p(x + 1.7f, 3.2f), p(x + 1.7f, 4.7f), p(x + 1.2f, 4.7f));
        }
        mesh.plate(GUNMETAL, .8f, -5.4f, -1.7f, 3, 5, 1.7f).ring(GUNMETAL, 1.9f, 7.3f, 2.5f, .8f, 1);
        mesh.pin(EDGE, 1.9f, -4.2f, .5f, 1.72f).pin(HOLE, 34.2f, 0, 1, 2.5f);
        mesh.grip(OLIVE, .8f, new float[][]{{3,3,3,-3,2.3f}, {9,3.3f,9,-3.3f,2.5f}, {17,3.1f,17,-3.5f,2.5f}, {25,3.1f,25,-3.1f,2.4f}, {32,3.4f,32,-3.4f,2.4f}});
        for (int i = 0; i < 7; i++) {
            float x = 6 + i * 3.6f;
            mesh.grip(RUBBER, .8f, new float[]{x,3.6f,x,-3.7f,2.72f}, new float[]{x + 1.2f,3.6f,x + 1.2f,-3.7f,2.72f});
        }
        mesh.grip(GUNMETAL, .6f, new float[][]{{31.6f,3.8f,31.6f,-3.8f,2.5f}, {33.5f,4,33.5f,-4,2.6f}, {36,3.4f,36,-3.4f,2.2f}});
        return new KnifeModel(mesh, null, 0, null, 0);
    }

    private static KnifeModel flip() {
        var blade = new KnifeMesh().blade(DARK_STEEL, STEEL, EDGE, .5f, new float[][]{
                {3,2.1f,3,-2.4f,.6f,.95f,0,0}, {-3.4f,2.5f,-3.4f,-2.6f,.68f,.95f,0,0}, {-6,2.6f,-6,-2.9f,.68f,.62f,0,0}, {-9,2.6f,-9,-3.3f,.67f,.52f,0,1}, {-16,2.4f,-16,-3.9f,.65f,.5f,.1f,1},
                {-24,2.7f,-25,-4.1f,.58f,.49f,.45f,.7f}, {-29,3.4f,-31,-3.4f,.5f,.48f,.8f,0}, {-34,4.7f,-36.6f,-1.2f,.4f,.47f,1,0}, {-43.4f,8.7f,-43.5f,8.5f,.03f,.5f,1,0}});
        blade.pin(DARK_STEEL, -4.6f, 2.2f, .7f, 1.5f).pin(EDGE, -4.6f, 2.2f, .3f, 1.62f);
        jimping(blade, -7, 2.7f, 0, 4, .55f);
        float[][] handle = {{-3,2.6f,-3,-2.9f,1.7f}, {4,3,4,-3.3f,2}, {13,2.6f,13,-3,2.05f}, {22,1.5f,21,-4.2f,2}, {30,-.7f,29,-6.1f,1.85f}, {34,-3,33,-6.6f,1.4f}};
        var body = new KnifeMesh().grip(WOOD, .6f, handle).grip(BRASS, .5f, inset(handle, .3f, -.5f));
        // Polished bolsters at both ends of the wooden scales.
        body.grip(BRASS, .6f, new float[][]{{-3.4f,2.7f,-3.4f,-3,1.78f}, {0,3,0,-3.2f,1.98f}, {3.4f,3.1f,3.4f,-3.4f,2.1f}});
        body.pin(EDGE, 0, 0, 1.1f, 2).pin(BRASS, 13, -.2f, .7f, 2.05f).pin(BRASS, 24, -2, .7f, 1.98f);
        return new KnifeModel(body, blade, 0, null, 0);
    }

    private static KnifeModel huntsman() {
        var mesh = new KnifeMesh().blade(GUNMETAL, DARK_STEEL, EDGE, .52f, new float[][]{
                {2,3.6f,2,-3.3f,1.05f,.95f,0,0}, {-3.6f,3.8f,-3.6f,-3.5f,1.05f,.95f,0,0}, {-7,4.1f,-7,-3.8f,1.05f,.6f,0,0}, {-11,4.4f,-11,-4.2f,1.04f,.54f,0,1}, {-19,4.8f,-19,-4.8f,1,.53f,0,1},
                {-28,5.1f,-28,-5.2f,.95f,.52f,.2f,1}, {-32,5.1f,-32.4f,-5.1f,.9f,.52f,.6f,0}, {-36,4.9f,-37,-4.8f,.8f,.52f,1,0}});
        // The angular point is ground separately, so the corners stay sharp.
        mesh.blade(GUNMETAL, DARK_STEEL, EDGE, .52f, new float[]{-36,4.9f,-37,-4.8f,.8f,.52f,1,0}, new float[]{-48.6f,.6f,-48.4f,.4f,.03f,.5f,1,0});
        jimping(mesh, -1.6f, 4.1f, .1f, 8, .9f);
        mesh.plate(GUNMETAL, .6f, -5.6f, -1.9f, 2.8f, 4.6f, 1.9f);
        float[][] handle = {{2.6f,3.4f,2.6f,-3.4f,2.1f}, {8,3.6f,8,-2.9f,2.3f}, {14,3.2f,14,-4,2.4f}, {20,3.3f,20,-3.1f,2.35f}, {26,3,26,-4.1f,2.3f}, {33,3,34,-4.8f,2.1f}};
        mesh.grip(TAN, .62f, handle).grip(GUNMETAL, .5f, inset(handle, .3f, -.6f));
        for (float x : new float[]{7, 17, 28}) mesh.pin(GUNMETAL, x, -.2f, .9f, 2.35f);
        return new KnifeModel(mesh, null, 0, null, 0);
    }

    private static KnifeModel talon() {
        var mesh = new KnifeMesh().blade(DARK_STEEL, STEEL, EDGE, .46f, new float[][]{
                {3,3,3,-3,.9f,.95f,0,0}, {-2.6f,3.8f,-2.2f,-3,.92f,.95f,0,0}, {-6,4.4f,-5,-3.3f,.92f,.6f,0,0}, {-11,5,-9.4f,-3.6f,.91f,.5f,.1f,0}, {-17,4.9f,-14.6f,-4.3f,.87f,.47f,.3f,.8f},
                {-24.4f,3.6f,-20,-6,.78f,.46f,.6f,.8f}, {-32.4f,-1,-27.2f,-9.2f,.55f,.45f,1,0}, {-37,-6,-33.6f,-11.6f,.33f,.45f,1,0}, {-41,-13.4f,-40.8f,-13.5f,.03f,.5f,1,0}});
        mesh.pin(HOLE, -5, 1, 1, .8f).pin(HOLE, -8.6f, 1.6f, .85f, .82f).pin(HOLE, -11.8f, 1.9f, .7f, .84f);
        jimping(mesh, -1.2f, 3.9f, .12f, 5, .75f);
        float[][] handle = {{1,3.2f,1,-3.3f,1.7f}, {8,3.4f,8,-3,2}, {16,2.4f,15.5f,-4.1f,2.1f}, {24,.4f,22.5f,-5.4f,1.95f}, {31.8f,-2.7f,29.8f,-8.1f,1.4f}};
        mesh.grip(WOOD, .7f, handle).grip(BRASS, .5f, inset(handle, .32f, -.5f));
        mesh.grip(BRASS, .7f, new float[][]{{.4f,3.4f,.4f,-3.5f,1.8f}, {3,3.5f,3,-3.4f,1.95f}, {5,3.6f,5,-3.3f,2.02f}});
        mesh.ring(BRASS, 35.6f, -7, 4.9f, 1.2f, 1.3f);
        return new KnifeModel(mesh.pin(BRASS, 12, -.5f, .8f, 2.05f).pin(BRASS, 21.5f, -2.2f, .8f, 2), null, 0, null, 0);
    }

    private static KnifeModel skeleton() {
        var mesh = new KnifeMesh().blade(DARK_STEEL, STEEL, EDGE, .5f, new float[][]{
                {1,3.2f,1,-3.4f,.95f,.95f,0,0}, {-3.4f,3.5f,-3.4f,-3.6f,.95f,.95f,0,0}, {-6.4f,3.8f,-6.4f,-3.9f,.95f,.6f,0,0}, {-10,4,-10,-4.2f,.94f,.52f,0,1}, {-19,4.1f,-19,-4.9f,.9f,.5f,0,1},
                {-27,3.8f,-28,-4.8f,.8f,.49f,.4f,1}, {-32,3.1f,-33,-4.2f,.7f,.48f,.8f,0}, {-38.6f,1.3f,-39.2f,-2.7f,.44f,.48f,1,0}, {-45,-1,-45,-1.1f,.03f,.5f,1,0}});
        jimping(mesh, -1.6f, 3.6f, .06f, 6, .8f);
        // An open steel frame: finger ring first, then two wrapped rails that meet at the end.
        mesh.ring(DARK_STEEL, 6, -.4f, 4.6f, 1.3f, 1.05f);
        mesh.grip(CORD, .7f, new float[]{11,3.7f,11,1,1.5f}, new float[]{19,3.6f,19,1.2f,1.6f}, new float[]{28,2.9f,28,.6f,1.5f});
        mesh.grip(CORD, .7f, new float[]{11,-1.8f,11,-4.5f,1.5f}, new float[]{19,-2,19,-4.4f,1.6f}, new float[]{28,-1.4f,28,-3.7f,1.5f});
        mesh.grip(DARK_STEEL, .55f, new float[]{27,3.2f,27,-4,1.1f}, new float[]{31,2.7f,31,-3.5f,1.1f}, new float[]{34.5f,1.6f,34.5f,-2.4f,1});
        return new KnifeModel(mesh.pin(GROOVE, 31, -.4f, 1.1f, 1.12f), null, 0, null, 0);
    }
}
