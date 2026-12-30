package dev.vibe.gambling;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.vibe.gambling.KnifeMesh.Material;
import java.util.function.BiConsumer;

/** Own guns after common types, not after any product. The moving part slides back, the magazine drops out. */
record GunModel(KnifeMesh body, KnifeMesh action, KnifeMesh magazine) {
    private static final Material COAT = new Material(KnifeMesh.PLAIN, 0xff69727f, .5f).painted(1), SHELL = new Material(KnifeMesh.PLAIN, 0xff4d5560, .35f).painted(.85f);
    private static final Material STEEL = new Material(KnifeMesh.BRUSHED, 0xff8d97a5, 1).asTrim(), DARK = new Material(KnifeMesh.PLAIN, 0xff363c46, .8f);
    private static final Material HOLE = new Material(KnifeMesh.PLAIN, 0xff0d0f13, .1f), POLYMER = new Material(KnifeMesh.PLAIN, 0xff2b2f36, .3f);
    private static final Material RUBBER = new Material(KnifeMesh.KNURLED, 0xff2f3339, .15f), WOOD = new Material(KnifeMesh.BRUSHED, 0xff8d512b, .3f);
    private static final Material GLASS = new Material(KnifeMesh.PLAIN, 0xff3f6fae, 1), SIGHT = new Material(KnifeMesh.PLAIN, 0xff74e39a, 0), BRASS = new Material(KnifeMesh.PLAIN, 0xffd2a24c, 1);

    static final KnifeMesh CASE = new KnifeMesh().turned(BRASS, 0, 0, 0, 0, new float[][]{{-3, .55f}, {-2.6f, .8f}, {2, .8f}, {2.2f, .6f}, {2.6f, .6f}, {2.7f, .9f}, {3, .9f}});
    private static final Material HOT = new Material(KnifeMesh.PLAIN, 0xfffff6d0, 0), FIRE = new Material(KnifeMesh.PLAIN, 0xffffb63e, 0);
    static final KnifeMesh FLASH = flash(), STAR = star();

    static GunModel create(GunType type) {
        return switch (type) {
            case HEAVY_PISTOL -> pistol();
            case SMG -> smg();
            case RIFLE -> rifle();
            case BULLPUP -> bullpup();
            case SHOTGUN -> shotgun();
            case SNIPER -> sniper();
            default -> ValorantModels.gun(type);
        };
    }

    void draw(PoseStack pose, GunType type, float slide, float drop, BiConsumer<KnifeMesh, PoseStack> out) {
        out.accept(body, pose);
        pose.pushPose();
        try {
            pose.translate(slide * type.travel, 0, 0);
            out.accept(action, pose);
        } finally { pose.popPose(); }
        if (magazine == null || drop > .97f) return;
        pose.pushPose();
        try {
            pose.translate(-3 * drop, -26 * drop, 0);
            pose.rotateDegrees(Axis.ZP, 14 * drop);
            out.accept(magazine, pose);
        } finally { pose.popPose(); }
    }

    private static float[] p(float x, float y) { return new float[]{x, y}; }

    static KnifeMesh rail(KnifeMesh mesh, float from, float to, float y) {
        mesh.plate(DARK, from, y - .5f, -1, to, y, 1);
        for (float x = from; x < to - 1; x += 2.2f) mesh.plate(DARK, x, y, -1.15f, x + 1.2f, y + .7f, 1.15f);
        return mesh;
    }

    static KnifeMesh trigger(KnifeMesh mesh, float x, float y) {
        return mesh.strip(DARK, .75f, .28f, p(x - 5, y + .3f), p(x - 4.7f, y - 3.4f), p(x - 3.4f, y - 4.8f), p(x + 1, y - 5), p(x + 3, y - 4), p(x + 4, y - 1.6f))
                .slab(STEEL, 0, .4f, .15f, p(x - 1.4f, y), p(x - .3f, y), p(x - .7f, y - 1.6f), p(x - 1.6f, y - 3.4f), p(x - 2.2f, y - 3.3f), p(x - 1.7f, y - 1.6f));
    }

    static KnifeMesh barrel(KnifeMesh mesh, float from, float to, float y, float radius) {
        return mesh.turned(STEEL, 0, 0, y, 0, p(from, radius * .62f), p(from, radius), p(to, radius)).turned(HOLE, 0, 0, y, 0, p(from - .04f, radius * .6f), p(from + 1, radius * .6f));
    }

    private static GunModel pistol() {
        var body = new KnifeMesh().skin(1.25f, 4, -3);
        body.slab(SHELL, 0, 1.55f, .3f, p(-24, 2.2f), p(-24, .4f), p(-20, -.6f), p(-7, -.6f), p(-5, -1.2f), p(8, -1.2f), p(11, 1), p(10.6f, 2.2f));
        body.plate(POLYMER, -22, -.9f, -1, -12, -.3f, 1);
        body.slab(RUBBER, 0, 1.75f, .45f, p(-1, -1), p(8.4f, -1), p(9.2f, -3), p(9.6f, -8), p(12.2f, -15), p(3.6f, -15.8f), p(1.6f, -10), p(1.4f, -6));
        body.slab(DARK, 0, 1.2f, .3f, p(8, 1), p(12.4f, .8f), p(13.4f, -.2f), p(9, -1.6f));
        body.pin(STEEL, -3, .6f, .5f, 1.6f).pin(STEEL, 6.4f, .1f, .5f, 1.6f).plate(DARK, -4, 1, 1.5f, 3, 1.8f, 1.85f);
        trigger(body, -3, -1);
        var slide = new KnifeMesh().skin(1.25f, 4, -3);
        slide.slab(COAT, 0, 1.7f, .45f, p(-26, 2.4f), p(11, 2.4f), p(11.4f, 5.4f), p(10, 6.6f), p(-24.6f, 6.6f), p(-26, 5.4f));
        for (int i = 0; i < 6; i++) slide.slabs(DARK, 1.55f, 1.82f, .08f, p(4 + i, 2.9f), p(4.5f + i, 2.9f), p(5.1f + i, 6), p(4.6f + i, 6));
        for (int i = 0; i < 4; i++) slide.slabs(DARK, 1.55f, 1.82f, .08f, p(-23 + i, 2.9f), p(-22.5f + i, 2.9f), p(-21.9f + i, 6), p(-22.4f + i, 6));
        slide.plate(HOLE, -9, 4.4f, -1.76f, -3, 6.5f, -1).plate(STEEL, -8.6f, 4.7f, -1.72f, -3.4f, 6.55f, .6f);
        slide.plate(DARK, -24.6f, 6.5f, -.35f, -23, 7.5f, .35f).plate(SIGHT, -23.05f, 6.9f, -.2f, -22.9f, 7.3f, .2f);
        slide.slabs(DARK, .45f, 1.1f, .1f, p(7.6f, 6.5f), p(9.8f, 6.5f), p(9.8f, 7.5f), p(8.4f, 7.5f));
        slide.slabs(SIGHT, .6f, .95f, .02f, p(9.8f, 6.9f), p(9.9f, 6.9f), p(9.9f, 7.25f), p(9.8f, 7.25f));
        barrel(slide, -27, -24, 4.4f, 1.05f);
        var magazine = new KnifeMesh().slab(STEEL, 0, 1.2f, .25f, p(2.6f, -2), p(8.2f, -2), p(11.6f, -15.6f), p(4.6f, -16))
                .slab(POLYMER, 0, 1.9f, .4f, p(3.2f, -15.6f), p(12.6f, -14.9f), p(12.9f, -16.4f), p(3.4f, -17.2f));
        return new GunModel(body, slide, magazine);
    }

    private static GunModel smg() {
        var body = new KnifeMesh().skin(.95f, 6, -3);
        body.slab(COAT, 0, 2, .5f, p(-27, 1.6f), p(12, 1.6f), p(13, 3), p(13, 6.4f), p(11.6f, 7.6f), p(-26, 7.6f), p(-28, 6));
        body.slab(SHELL, 0, 1.8f, .4f, p(-15, -3.4f), p(-5.4f, -3.4f), p(-4.4f, -1.4f), p(9, -1.4f), p(12, 1.7f), p(-26, 1.7f), p(-26, .2f), p(-16, -.6f));
        body.slab(RUBBER, 0, 1.6f, .45f, p(0, -1.2f), p(6.6f, -1.2f), p(8, -5), p(10.4f, -12.4f), p(4, -13.4f), p(1.6f, -6));
        body.slab(RUBBER, 0, 1.4f, .5f, p(-26, .4f), p(-20.6f, .4f), p(-21.4f, -9), p(-22.6f, -10), p(-24.8f, -10), p(-26, -8.8f));
        trigger(body, -3, -1.3f);
        barrel(body, -42, -27, 4, 1).turned(DARK, 0, 0, 4, 0, p(-41, 1.6f), p(-40.6f, 1.9f), p(-34, 1.9f), p(-33.6f, 1.2f));
        for (int i = 0; i < 4; i++) body.slabs(HOLE, 1.85f, 2.04f, .04f, p(-25 + i * 3.4f, 3.6f), p(-23 + i * 3.4f, 3.6f), p(-22.2f + i * 3.4f, 5.6f), p(-24.2f + i * 3.4f, 5.6f));
        body.plate(HOLE, -9, 4, -2.05f, -1, 6.4f, -1.5f).plate(STEEL, -8.6f, 4.3f, -2.1f, -3.4f, 6.1f, -1.6f).plate(HOLE, -19, 6, 1.6f, -8, 6.7f, 2.04f);
        rail(body, -22, 10, 8);
        body.slabs(DARK, .5f, 1.05f, .1f, p(6, 8), p(8.6f, 8), p(8.6f, 11), p(6.8f, 11)).plate(DARK, -21, 8, -.3f, -19.4f, 11, .3f).plate(SIGHT, -19.4f, 10.2f, -.16f, -19.3f, 10.8f, .16f);
        // A wire stock with a rubber butt.
        for (int side : new int[]{-1, 1}) body.turned(STEEL, 0, 0, 5.6f, side * 1.5f, p(12, .45f), p(29, .45f)).turned(STEEL, 0, 0, 1.4f, side * 1.5f, p(10, .45f), p(29, .45f));
        body.slab(RUBBER, 0, 2, .5f, p(28, 7.4f), p(30.6f, 7.4f), p(31.4f, -3.6f), p(29, -4.4f));
        body.pin(STEEL, 9, .2f, .55f, 1.85f).pin(STEEL, -12.5f, -1.6f, .5f, 1.85f);
        var action = new KnifeMesh().plate(STEEL, -20, 6, 1.7f, -17.6f, 6.7f, 3.4f).turned(DARK, 2, -18.8f, 6.35f, 0, p(2.6f, .8f), p(4.6f, .8f));
        var magazine = new KnifeMesh().slab(STEEL, 0, 1.25f, .3f, p(-14.2f, -2), p(-6.4f, -2), p(-6.8f, -21), p(-13.8f, -21.4f));
        for (int i = 0; i < 6; i++) magazine.slabs(HOLE, 1.1f, 1.28f, .03f, p(-10.8f, -6 - i * 2.4f), p(-9.9f, -6 - i * 2.4f), p(-9.9f, -5 - i * 2.4f), p(-10.8f, -5 - i * 2.4f));
        magazine.slab(POLYMER, 0, 1.6f, .35f, p(-14.6f, -20.8f), p(-6.2f, -20.4f), p(-6.2f, -22.4f), p(-14.4f, -22.8f));
        return new GunModel(body, action, magazine);
    }

    private static GunModel rifle() {
        var body = new KnifeMesh().skin(.8f, 10, -3);
        body.slab(COAT, 0, 1.9f, .45f, p(-20, 1.4f), p(13, 1.4f), p(14.4f, 3), p(14.4f, 6), p(12.6f, 7.4f), p(-20, 7.4f));
        body.slab(SHELL, 0, 1.75f, .4f, p(-17, -4.4f), p(-7, -4.4f), p(-6, -2), p(9, -2), p(12.6f, 1.6f), p(-19, 1.6f), p(-19, -.4f), p(-17.4f, -1.4f));
        // Handguard with slanted openings.
        body.slab(COAT, 0, 2.3f, .7f, p(-49, 1.4f), p(-46.4f, .4f), p(-20, .4f), p(-20, 7.4f), p(-49, 7.4f));
        for (int i = 0; i < 6; i++) body.slabs(HOLE, 2.1f, 2.34f, .05f, p(-46 + i * 4.2f, 2.6f), p(-43.2f + i * 4.2f, 2.6f), p(-42.2f + i * 4.2f, 5.4f), p(-45 + i * 4.2f, 5.4f));
        barrel(body, -67, -49, 4, .85f).turned(DARK, 0, 0, 4, 0, p(-66.4f, 1.1f), p(-66, 1.45f), p(-60.4f, 1.45f), p(-60, 1));
        for (int i = 0; i < 3; i++) body.slabs(HOLE, 1.2f, 1.5f, .04f, p(-65.2f + i * 1.7f, 3.4f), p(-64.3f + i * 1.7f, 3.4f), p(-64.3f + i * 1.7f, 4.6f), p(-65.2f + i * 1.7f, 4.6f));
        rail(body, -48, 12, 7.8f);
        // Compact reflex sight.
        body.plate(DARK, -9, 8.4f, -1.3f, 1, 9.8f, 1.3f).slabs(DARK, 1.15f, 1.6f, .15f, p(-8.6f, 9.6f), p(-3.6f, 9.6f), p(-4.4f, 14.2f), p(-7.6f, 14.2f));
        body.plate(DARK, -7.6f, 13.7f, -1.5f, -4.4f, 14.3f, 1.5f).plate(SIGHT, -3.4f, 9.7f, -.25f, -3.2f, 10, .25f);
        body.slab(RUBBER, 0, 1.6f, .5f, p(2.6f, -1.8f), p(8.8f, -1.8f), p(10, -5), p(13, -13), p(7, -14), p(4.2f, -7));
        trigger(body, -.6f, -1.9f);
        body.turned(DARK, 0, 0, 4.4f, 0, p(14, 1.5f), p(28, 1.5f));
        body.slab(SHELL, 0, 1.7f, .5f, p(20, 6.4f), p(36.4f, 6.8f), p(37, -5.6f), p(33.4f, -6.4f), p(28.4f, 1.2f), p(20.4f, 2.2f));
        body.slab(RUBBER, 0, 1.8f, .45f, p(36.4f, 7), p(38.6f, 6.6f), p(39.2f, -6), p(36.8f, -6.4f)).slabs(HOLE, 1.6f, 1.74f, .04f, p(24, 3.4f), p(32, 3.6f), p(32, 4.8f), p(24, 4.6f));
        body.plate(HOLE, -8, 3.4f, -1.96f, 1, 6, -1.4f).plate(HOLE, -15, 5.7f, 1.5f, 3, 6.6f, 1.95f);
        body.pin(STEEL, -14.6f, .4f, .55f, 1.8f).pin(STEEL, 10.4f, .5f, .55f, 1.8f).turned(DARK, 2, 4.6f, .2f, 0, p(1.6f, .9f), p(2.1f, .9f)).plate(DARK, 2.6f, -.1f, 1.8f, 5, .5f, 2.3f);
        var action = new KnifeMesh().plate(STEEL, -9, 5.8f, 1.6f, -6.6f, 6.5f, 3.2f).turned(DARK, 2, -7.8f, 6.15f, 0, p(2.4f, .85f), p(4.4f, .7f)).plate(STEEL, -7.6f, 3.7f, -2, .6f, 5.7f, -1.5f);
        var magazine = new KnifeMesh().skin(.8f, 10, -3).slab(SHELL, 0, 1.3f, .35f, p(-16.2f, -2.6f), p(-8, -2.6f), p(-8.4f, -8), p(-10.4f, -14.4f), p(-13.6f, -20.6f), p(-21, -17.4f), p(-18.2f, -12), p(-16.6f, -7));
        for (int i = 0; i < 3; i++) magazine.slabs(DARK, 1.2f, 1.42f, .08f, p(-14.6f - i * .9f, -6 - i * 3.6f), p(-9.8f - i * .9f, -5.6f - i * 3.6f), p(-10 - i, -6.4f - i * 3.6f), p(-14.8f - i, -6.8f - i * 3.6f));
        return new GunModel(body, action, magazine);
    }

    private static GunModel bullpup() {
        var body = new KnifeMesh().skin(.85f, 0, -4);
        body.slab(COAT, 0, 2.1f, .7f, p(-30, .2f), p(-20, -1.4f), p(-8, -1.8f), p(4, -2), p(10, -4.2f), p(24, -4.6f), p(33, -6.4f), p(35, -5), p(35, 6), p(32, 7.6f), p(-24, 7.6f), p(-31, 5.4f));
        body.slab(RUBBER, 0, 2.3f, .5f, p(34.6f, 6.8f), p(37, 6), p(37.4f, -6), p(34.6f, -7));
        body.slab(RUBBER, 0, 1.6f, .5f, p(-7.4f, -1.4f), p(-1, -1.6f), p(-.4f, -6), p(2, -13), p(-4.2f, -14), p(-6, -7));
        trigger(body, -10, -1.5f);
        body.slabs(SHELL, 1.9f, 2.4f, .2f, p(-26, 1), p(-14, .2f), p(-6, 1.4f), p(10, 1.2f), p(13, 4.2f), p(-22, 5.2f));
        for (int i = 0; i < 4; i++) body.slabs(HOLE, 2.25f, 2.44f, .04f, p(-22.4f + i * 3.2f, 2), p(-20.4f + i * 3.2f, 2), p(-19.6f + i * 3.2f, 4), p(-21.6f + i * 3.2f, 4));
        barrel(body, -56, -30, 4, .85f).turned(DARK, 0, 0, 4, 0, p(-55.4f, 1), p(-55, 1.4f), p(-50, 1.4f), p(-49.6f, 1)).turned(DARK, 0, 0, 4, 0, p(-36, 1.5f), p(-30, 1.7f));
        // Carry handle that holds a short optic.
        body.slab(SHELL, 0, .9f, .3f, p(-20, 7.4f), p(-17, 10.6f), p(6, 10.6f), p(9, 7.4f), p(6, 7.4f), p(4.4f, 9.2f), p(-15.6f, 9.2f), p(-17.4f, 7.4f));
        body.turned(DARK, 0, 0, 12.4f, 0, p(-16, 1.7f), p(-15.6f, 2), p(-10, 2), p(-8.6f, 1.5f), p(1, 1.5f), p(2, 1.8f), p(5, 1.8f), p(5.3f, 1.5f));
        body.turned(GLASS, 0, 0, 12.4f, 0, p(-16.05f, 1.6f), p(-15.9f, 1.6f)).turned(GLASS, 0, 0, 12.4f, 0, p(5.25f, 1.4f), p(5.35f, 1.4f));
        body.plate(HOLE, 14, 2.6f, -2.16f, 22, 5.2f, -1.6f).plate(HOLE, -27, 6.2f, 1.6f, -14, 7, 2.16f);
        body.pin(STEEL, 12, -1.6f, .55f, 2.15f).pin(STEEL, 28, .6f, .55f, 2.15f);
        var action = new KnifeMesh().plate(STEEL, -23, 6.3f, 1.8f, -20.6f, 7, 3.5f).turned(DARK, 2, -21.8f, 6.65f, 0, p(2.8f, .8f), p(4.6f, .7f)).plate(STEEL, 14.4f, 2.9f, -2.2f, 20.4f, 4.9f, -1.7f);
        var magazine = new KnifeMesh().slab(POLYMER, 0, 1.3f, .35f, p(17, -3), p(25, -3), p(24.4f, -9), p(22, -16.6f), p(14.8f, -15), p(16.4f, -9));
        for (int i = 0; i < 3; i++) magazine.slabs(DARK, 1.2f, 1.42f, .08f, p(17.6f - i * .4f, -6.6f - i * 3), p(23.6f - i * .8f, -6.2f - i * 3), p(23.4f - i * .8f, -7 - i * 3), p(17.4f - i * .4f, -7.4f - i * 3));
        return new GunModel(body, action, magazine);
    }

    private static GunModel shotgun() {
        var body = new KnifeMesh().skin(.8f, 10, -2);
        body.slab(COAT, 0, 1.9f, .5f, p(-16, -1.6f), p(9, -2), p(13, .4f), p(13.4f, 4), p(10, 6.6f), p(-14, 7), p(-16, 6));
        barrel(body, -66, -16, 4.6f, 1.15f).turned(DARK, 0, 0, 1.4f, 0, p(-57, .7f), p(-56.4f, 1.15f), p(-16, 1.15f));
        body.plate(DARK, -58, .6f, -.7f, -56.6f, 5.6f, .7f).turned(BRASS, 1, -64, 0, 0, p(5.6f, .35f), p(6.6f, .35f));
        // Raised rib along the barrel.
        body.plate(DARK, -63, 6.2f, -.4f, -16, 6.7f, .4f);
        for (int i = 0; i < 11; i++) body.plate(DARK, -61 + i * 4, 5.5f, -.3f, -60 + i * 4, 6.3f, .3f);
        body.slab(WOOD, 0, 1.6f, .65f, p(9, -1.6f), p(12.8f, .6f), p(13, 4.4f), p(18, 3.4f), p(36.4f, 1.8f), p(37, -9.6f), p(33, -9.8f), p(20, -4.4f), p(14, -4.8f), p(10.6f, -7.6f), p(7, -6.6f), p(6, -2.2f));
        body.slab(RUBBER, 0, 1.7f, .5f, p(36.2f, 2.2f), p(38.4f, 1.8f), p(39, -9.8f), p(36.8f, -10));
        trigger(body, 1, -1.8f);
        body.plate(HOLE, -9, 1.6f, -1.96f, 2, 4.6f, -1.4f).plate(STEEL, -8.6f, 1.9f, -1.92f, 1.6f, 4.3f, -1.5f);
        // Spare shells on the left side.
        for (int i = 0; i < 5; i++) {
            float x = -11.4f + i * 3.4f;
            body.turned(new Material(KnifeMesh.PLAIN, 0xffa5322e, .15f), 1, x, 0, 2.9f, p(.4f, 1.1f), p(5, 1.1f)).turned(BRASS, 1, x, 0, 2.9f, p(-1.2f, 1.2f), p(.5f, 1.15f));
        }
        body.plate(POLYMER, -13.4f, 1.4f, 1.8f, 4.6f, 3.2f, 2.6f).pin(STEEL, 6, .6f, .55f, 1.95f);
        var action = new KnifeMesh().slab(WOOD, 0, 2, .8f, p(-45, 0), p(-43, -1.4f), p(-28, -1.4f), p(-26, 0), p(-26, 2.4f), p(-28, 3.4f), p(-43, 3.4f), p(-45, 2.4f));
        for (int i = 0; i < 7; i++) action.slabs(DARK, 1.9f, 2.06f, .05f, p(-42 + i * 2, -.6f), p(-41.3f + i * 2, -.6f), p(-41.3f + i * 2, 2.6f), p(-42 + i * 2, 2.6f));
        action.plate(DARK, -26, 1, 1, -17, 1.7f, 1.4f).plate(DARK, -26, 1, -1.4f, -17, 1.7f, -1);
        return new GunModel(body, action, null);
    }

    private static GunModel sniper() {
        var body = new KnifeMesh().skin(.72f, 12, -2);
        // Thumbhole chassis.
        body.slab(COAT, 0, 1.9f, .6f, p(-42, .6f), p(-36, -.8f), p(-18, -1.6f), p(-6, -1.8f), p(7, -1.8f), p(8, 1), p(12, 2.4f), p(20, 3), p(20, 5), p(-20, 4.6f), p(-42, 3.8f));
        body.slab(COAT, 0, 1.6f, .5f, p(12, 2.6f), p(20, 5), p(42, 5.6f), p(43, -8), p(38, -8.6f), p(30, -5), p(20, -5.6f), p(19, -4), p(26, -2), p(26, 1.6f), p(18, 1.6f));
        body.slab(RUBBER, 0, 1.8f, .5f, p(42.4f, 6), p(44.8f, 5.4f), p(45.6f, -8.2f), p(43, -8.8f)).slab(POLYMER, 0, 1.5f, .5f, p(24, 5.2f), p(38, 5.6f), p(37, 7.8f), p(26, 7.4f));
        body.slab(RUBBER, 0, 1.7f, .55f, p(6, -1.6f), p(12.4f, 2), p(14.4f, -4), p(16.4f, -12), p(10.4f, -13.2f), p(8, -7));
        trigger(body, 3, -1.7f);
        body.turned(STEEL, 0, 0, 4.6f, 0, p(-18, 1.7f), p(8, 1.7f), p(9, 1.4f));
        barrel(body, -76, -18, 4.6f, 1).turned(STEEL, 0, 0, 4.6f, 0, p(-46, 1), p(-30, 1.35f), p(-18, 1.6f));
        body.turned(DARK, 0, 0, 4.6f, 0, p(-82, .6f), p(-82, 1.5f), p(-75, 1.7f), p(-74.6f, 1));
        for (int i = 0; i < 3; i++) body.slabs(HOLE, 1.3f, 1.75f, .04f, p(-80.8f + i * 1.9f, 3.9f), p(-79.6f + i * 1.9f, 3.9f), p(-79.6f + i * 1.9f, 5.3f), p(-80.8f + i * 1.9f, 5.3f));
        body.turned(HOLE, 0, 0, 4.6f, 0, p(-82.04f, .6f), p(-81, .6f));
        // Scope on two rings.
        for (float x : new float[]{-12, 2}) body.plate(DARK, x, 6, -1.1f, x + 2.6f, 9, 1.1f).turned(DARK, 0, 0, 11, 0, p(x, 1.95f), p(x + 2.6f, 1.95f));
        body.turned(DARK, 0, 0, 11, 0, p(-26, 2.4f), p(-25.6f, 2.8f), p(-19, 2.8f), p(-14.6f, 1.6f), p(7, 1.6f), p(10, 2.2f), p(16.6f, 2.2f), p(17, 1.9f));
        body.turned(GLASS, 0, 0, 11, 0, p(-25.4f, 2.3f), p(-25.2f, 2.3f)).turned(GLASS, 0, 0, 11, 0, p(16.9f, 1.8f), p(17.05f, 1.8f));
        body.turned(DARK, 1, -4, 11, 0, p(1.4f, 1.3f), p(3.4f, 1.3f), p(3.6f, 1)).turned(DARK, 2, -4, 11, 0, p(1.4f, 1.2f), p(3.2f, 1.2f), p(3.4f, .9f));
        body.plate(HOLE, -12, 4.2f, -1.9f, -2, 6, -1.2f);
        for (int i = 0; i < 4; i++) body.slabs(HOLE, 1.75f, 1.94f, .04f, p(-37 + i * 4.4f, .8f), p(-34.4f + i * 4.4f, .8f), p(-33.6f + i * 4.4f, 2.6f), p(-36.2f + i * 4.4f, 2.6f));
        body.pin(STEEL, -14, 0, .55f, 1.95f).pin(STEEL, 5, 0, .55f, 1.95f);
        var action = new KnifeMesh().turned(STEEL, 0, 0, 4.6f, 0, p(-8, 1.3f), p(12, 1.3f), p(13, 1)).turned(DARK, 0, 0, 4.6f, 0, p(12.6f, 1.5f), p(15, 1.3f));
        action.turned(STEEL, 2, 9, 4.2f, 0, p(-5, .5f), p(-1, .55f)).turned(DARK, 2, 9, 4.2f, 0, p(-7, .7f), p(-6.4f, 1.2f), p(-5.2f, 1.2f), p(-4.8f, .7f));
        var magazine = new KnifeMesh().slab(POLYMER, 0, 1.4f, .35f, p(-15, -1), p(-6.4f, -1), p(-6.8f, -9), p(-15.4f, -9.6f));
        return new GunModel(body, action, magazine);
    }

    /** A hot core along the barrel. */
    private static KnifeMesh flash() {
        return new KnifeMesh().turned(FIRE, 0, 0, 0, 0, p(-17, 0), p(-8, 1.9f), p(-1.5f, 2.6f), p(0, .4f)).turned(HOT, 0, 0, 0, 0, p(-10, 0), p(-5, 2.6f), p(-1.6f, 3), p(.1f, .5f));
    }

    /** Uneven spikes standing across the barrel, brighter in the middle. */
    private static KnifeMesh star() {
        float[] reach = {9.5f, 5.5f, 8, 6.4f, 10, 5, 7.4f};
        var mesh = new KnifeMesh();
        for (int layer = 0; layer < 2; layer++) {
            float[][] outline = new float[reach.length * 2][];
            for (int i = 0; i < outline.length; i++) {
                double angle = i * Math.PI / reach.length;
                float radius = (i % 2 == 0 ? reach[i / 2] : 2.4f) * (layer == 0 ? 1 : .55f);
                outline[i] = p(radius * (float)Math.cos(angle), radius * (float)Math.sin(angle));
            }
            mesh.slab(layer == 0 ? FIRE : HOT, 0, .2f + .3f * layer, .1f, outline);
        }
        return mesh;
    }
}
