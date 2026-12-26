package dev.vibe.fabric.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.vibe.fabric.render.KnifeMesh.Material;
import net.minecraft.client.renderer.SubmitNodeCollector;

/** Own low-poly takes on the knife shapes. The handle holds still, the blade and a second handle can hinge on it. */
record KnifeModel(KnifeMesh body, KnifeMesh blade, float hingeY, KnifeMesh bite, float biteY) {
    private static final Material STEEL = new Material(KnifeMesh.BRUSHED, 0xffc3cedc, 1), EDGE = new Material(KnifeMesh.PLAIN, 0xfff4f8fc, 1);
    private static final Material DARK_STEEL = new Material(KnifeMesh.BRUSHED, 0xff7f8a9a, 1).asTrim(), GUNMETAL = new Material(KnifeMesh.PLAIN, 0xff596274, .9f).asTrim();
    private static final Material GROOVE = new Material(KnifeMesh.PLAIN, 0xff424a58, .6f).painted(.45f), GOLD = new Material(KnifeMesh.PLAIN, 0xfff0ba50, 1);
    private static final Material BRASS = new Material(KnifeMesh.PLAIN, 0xffc79a4e, 1), RUBBER = new Material(KnifeMesh.KNURLED, 0xff3b4048, .25f);
    private static final Material OLIVE = new Material(KnifeMesh.KNURLED, 0xff566046, .2f), WOOD = new Material(KnifeMesh.BRUSHED, 0xff96562e, .3f);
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
        };
    }

    void submit(PoseStack pose, SubmitNodeCollector submits, int light, KnifeSkin skin, float bladeAngle, float biteAngle) {
        body.submit(pose, submits, light, skin);
        if (blade == null) return;
        pose.pushPose();
        try {
            pose.translate(0, hingeY, 0);
            pose.rotateDegrees(Axis.ZP, bladeAngle);
            blade.submit(pose, submits, light, skin);
            if (bite != null) {
                // The second handle is pinned to the blade, so it travels along with it.
                pose.translate(0, biteY, 0);
                pose.rotateDegrees(Axis.ZP, biteAngle - bladeAngle);
                bite.submit(pose, submits, light, skin);
            }
        } finally { pose.popPose(); }
    }

    private static KnifeModel butterfly() {
        var blade = new KnifeMesh().blade(DARK_STEEL, STEEL, EDGE, .56f, new float[][]{
                {2.4f,.5f,2.4f,-4.9f,.52f}, {-3.5f,.7f,-3.5f,-5.1f,.55f}, {-8,1.5f,-8,-5.6f,.56f}, {-20,2.1f,-20,-6.2f,.54f},
                {-29,2,-29,-6.1f,.46f}, {-36.5f,.2f,-36,-5.4f,.32f}, {-43,-2.9f,-43,-3,.03f}});
        blade.sides(GROOVE, -28, .35f, -10, 1.05f, .3f, .585f);
        blade.pin(GOLD, -5.6f, -2.2f, .75f, .56f);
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
                {3,3.4f,3,-3.2f,.95f}, {-5,4.4f,-4,-3.1f,.95f}, {-14,4.3f,-11,-3.9f,.9f}, {-23,1.8f,-18,-6.4f,.78f},
                {-30,-3.4f,-24,-10.4f,.6f}, {-34.5f,-10.5f,-30,-15.5f,.38f}, {-36.5f,-20,-36.3f,-20.1f,.03f}});
        mesh.sides(GROOVE, -15, .6f, -4, 1.7f, .5f, .97f);
        float[][] handle = {{1.5f,3.5f,1.5f,-3.4f,1.7f}, {7,3.5f,7.5f,-3.1f,2}, {14,2.9f,13.5f,-4.3f,2.1f}, {21,1.5f,19.5f,-4.7f,2},
                {27,-.7f,25,-6.4f,1.8f}, {31,-2.4f,29,-7.6f,1.5f}};
        mesh.grip(RUBBER, .72f, handle).grip(GUNMETAL, .5f, inset(handle, .35f, -.55f));
        mesh.ring(GUNMETAL, 36.2f, -7.2f, 5, 1.25f, 1.25f);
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
                {2,3.7f,2,-3.7f,1.05f}, {-6,3.7f,-6,-3.9f,1.05f}, {-20,3.7f,-20,-4.1f,1.02f}, {-32,3.6f,-32,-4.1f,.95f},
                {-38,2,-39,-3.7f,.75f}, {-44,.5f,-46,-2.3f,.45f}, {-51,.05f,-51,-.05f,.03f}});
        mesh.sides(GROOVE, -31, .9f, -5, 2, .6f, 1.075f);
        // Saw teeth along the spine.
        for (int i = 0; i < 9; i++) mesh.plate(DARK_STEEL, -28 + i * 2.4f, 3.3f, -.75f, -26.7f + i * 2.4f, 4.6f, .75f);
        mesh.plate(GUNMETAL, .8f, -5.4f, -1.7f, 3, 5, 1.7f).ring(GUNMETAL, 1.9f, 7.3f, 2.5f, .8f, 1);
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
                {3,2.1f,3,-2.4f,.6f}, {-4,2.6f,-4,-2.7f,.68f}, {-14,2.4f,-14,-3.7f,.66f}, {-24,2.7f,-25,-4,.58f},
                {-33,4.3f,-35,-1.8f,.42f}, {-42.5f,8.2f,-42.6f,8,.03f}});
        blade.sides(GROOVE, -21, .7f, -7, 1.4f, .3f, .69f).pin(DARK_STEEL, -3, 2.4f, .8f, 1.3f);
        float[][] handle = {{-3,2.6f,-3,-2.9f,1.7f}, {4,3,4,-3.3f,2}, {13,2.6f,13,-3,2.05f}, {22,1.5f,21,-4.2f,2}, {30,-.7f,29,-6.1f,1.85f}, {34,-3,33,-6.6f,1.4f}};
        var body = new KnifeMesh().grip(WOOD, .6f, handle).grip(BRASS, .5f, inset(handle, .3f, -.5f));
        // Polished bolsters at both ends of the wooden scales.
        body.grip(BRASS, .6f, new float[][]{{-3.4f,2.7f,-3.4f,-3,1.78f}, {0,3,0,-3.2f,1.98f}, {3.4f,3.1f,3.4f,-3.4f,2.1f}});
        body.pin(EDGE, 0, 0, 1.1f, 2).pin(BRASS, 13, -.2f, .7f, 2.05f).pin(BRASS, 24, -2, .7f, 1.98f);
        return new KnifeModel(body, blade, 0, null, 0);
    }

    private static KnifeModel huntsman() {
        var mesh = new KnifeMesh().blade(GUNMETAL, DARK_STEEL, EDGE, .52f, new float[][]{
                {2,3.6f,2,-3.3f,1.05f}, {-6,4,-6,-3.7f,1.05f}, {-18,4.7f,-18,-4.7f,1}, {-28,5.1f,-28,-5.2f,.95f}, {-36,4.9f,-37,-4.8f,.8f}});
        // The angular point is ground separately, so the corners stay sharp.
        mesh.blade(GUNMETAL, DARK_STEEL, EDGE, .52f, new float[]{-36,4.9f,-37,-4.8f,.8f}, new float[]{-48,.6f,-47.8f,.4f,.03f});
        for (int i = 0; i < 4; i++) mesh.plate(GUNMETAL, -4 - i * 2.6f, 3.4f, -.8f, -2.6f - i * 2.6f, 5, .8f);
        mesh.sides(GROOVE, -30, 1.2f, -12, 2.1f, .5f, 1.03f);
        mesh.plate(GUNMETAL, .6f, -5.6f, -1.9f, 2.8f, 4.6f, 1.9f);
        float[][] handle = {{2.6f,3.4f,2.6f,-3.4f,2.1f}, {8,3.6f,8,-2.9f,2.3f}, {14,3.2f,14,-4,2.4f}, {20,3.3f,20,-3.1f,2.35f}, {26,3,26,-4.1f,2.3f}, {33,3,34,-4.8f,2.1f}};
        mesh.grip(TAN, .62f, handle).grip(GUNMETAL, .5f, inset(handle, .3f, -.6f));
        for (float x : new float[]{7, 17, 28}) mesh.pin(GUNMETAL, x, -.2f, .9f, 2.35f);
        return new KnifeModel(mesh, null, 0, null, 0);
    }

    private static KnifeModel talon() {
        var mesh = new KnifeMesh().blade(DARK_STEEL, STEEL, EDGE, .46f, new float[][]{
                {3,3,3,-3,.9f}, {-6,4.3f,-5,-3.2f,.92f}, {-15,5,-13,-3.9f,.88f}, {-24,3.6f,-20,-5.6f,.78f}, {-32,-.8f,-27,-8.6f,.55f}, {-39.5f,-10.4f,-39.2f,-10.6f,.03f}});
        mesh.pin(GROOVE, -5, 1, .9f, .93f).pin(GROOVE, -9, 1.3f, .75f, .92f).pin(GROOVE, -12.6f, 1.5f, .6f, .9f);
        float[][] handle = {{1,3.2f,1,-3.3f,1.7f}, {8,3.4f,8,-3,2}, {16,2.4f,15.5f,-4.1f,2.1f}, {24,.4f,22.5f,-5.4f,1.95f}, {30.5f,-2,28.5f,-7.4f,1.6f}};
        mesh.grip(WOOD, .7f, handle).grip(BRASS, .5f, inset(handle, .32f, -.5f));
        mesh.grip(BRASS, .7f, new float[][]{{.4f,3.4f,.4f,-3.5f,1.8f}, {3,3.5f,3,-3.4f,1.95f}, {5,3.6f,5,-3.3f,2.02f}});
        mesh.ring(BRASS, 35.6f, -7, 4.9f, 1.2f, 1.3f);
        return new KnifeModel(mesh.pin(BRASS, 12, -.5f, .8f, 2.05f).pin(BRASS, 21.5f, -2.2f, .8f, 2), null, 0, null, 0);
    }

    private static KnifeModel skeleton() {
        var mesh = new KnifeMesh().blade(DARK_STEEL, STEEL, EDGE, .5f, new float[][]{
                {1,3.2f,1,-3.4f,.95f}, {-8,3.9f,-8,-4,.95f}, {-20,4,-20,-4.8f,.9f}, {-30,3.4f,-31,-4.4f,.75f}, {-38,1.4f,-38.5f,-2.8f,.45f}, {-44,-.9f,-44,-1,.03f}});
        mesh.sides(GROOVE, -26, 1, -9, 1.8f, .5f, .97f);
        // An open steel frame: finger ring first, then two wrapped rails that meet at the end.
        mesh.ring(DARK_STEEL, 6, -.4f, 4.6f, 1.3f, 1.05f);
        mesh.grip(CORD, .7f, new float[]{11,3.7f,11,1,1.5f}, new float[]{19,3.6f,19,1.2f,1.6f}, new float[]{28,2.9f,28,.6f,1.5f});
        mesh.grip(CORD, .7f, new float[]{11,-1.8f,11,-4.5f,1.5f}, new float[]{19,-2,19,-4.4f,1.6f}, new float[]{28,-1.4f,28,-3.7f,1.5f});
        mesh.grip(DARK_STEEL, .55f, new float[]{27,3.2f,27,-4,1.1f}, new float[]{31,2.7f,31,-3.5f,1.1f}, new float[]{34.5f,1.6f,34.5f,-2.4f,1});
        return new KnifeModel(mesh.pin(GROOVE, 31, -.4f, 1.1f, 1.12f), null, 0, null, 0);
    }
}
