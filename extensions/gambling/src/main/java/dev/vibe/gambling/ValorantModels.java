package dev.vibe.gambling;

import dev.vibe.gambling.KnifeMesh.Material;

/** Own low-poly takes on the clean, angular look of the weapons in VALORANT. Nothing here comes from the game's files. */
final class ValorantModels {
    private static final Material SHELL = new Material(KnifeMesh.PLAIN, 0xffb4bac3, .35f).painted(1), BODY = new Material(KnifeMesh.PLAIN, 0xff4a505b, .35f).painted(.8f);
    private static final Material DARK = new Material(KnifeMesh.PLAIN, 0xff2c3038, .45f), STEEL = new Material(KnifeMesh.BRUSHED, 0xff8d97a5, 1).asTrim();
    private static final Material HOLE = new Material(KnifeMesh.PLAIN, 0xff0d0f13, .1f), RUBBER = new Material(KnifeMesh.KNURLED, 0xff2f3339, .15f);
    private static final Material RED = new Material(KnifeMesh.PLAIN, 0xffe0524f, .15f).asTrim(), TEAL = new Material(KnifeMesh.PLAIN, 0xff4fd6c2, 0), WOOD = new Material(KnifeMesh.BRUSHED, 0xff7a4a2c, .3f);
    private static final Material GLASS = new Material(KnifeMesh.PLAIN, 0xff3f6fae, 1), EDGE = new Material(KnifeMesh.PLAIN, 0xfff0f4f8, 1), BRASS = new Material(KnifeMesh.PLAIN, 0xffd2a24c, 1);

    private ValorantModels() { }

    static GunModel gun(GunType type) {
        return switch (type) {
            case GHOST -> ghost();
            case SHERIFF -> sheriff();
            case SPECTRE -> spectre();
            case PHANTOM -> phantom();
            case VANDAL -> vandal();
            case JUDGE -> judge();
            case OPERATOR -> operator();
            default -> throw new IllegalArgumentException(type.name());
        };
    }

    static KnifeModel knife(KnifeType type) {
        return switch (type) {
            case TACTICAL -> tactical();
            case HATCHET -> hatchet();
            case REAPER_KARAMBIT -> reaper();
            case KUNAI -> kunai();
            default -> throw new IllegalArgumentException(type.name());
        };
    }

    private static float[] p(float x, float y) { return new float[]{x, y}; }

    /** A round can in front of the gun with a dark mouth and two rings. */
    private static void suppressor(KnifeMesh mesh, float from, float to, float y, float radius) {
        mesh.turned(SHELL, 0, 0, y, 0, p(from, radius * .82f), p(from + .8f, radius), p(to - 1, radius), p(to, radius * .8f));
        mesh.turned(HOLE, 0, 0, y, 0, p(from - .05f, radius * .45f), p(from + 1, radius * .45f));
        for (float x : new float[]{from + 3, to - 3}) mesh.turned(DARK, 0, 0, y, 0, p(x, radius + .02f), p(x + .1f, radius + .14f), p(x + .9f, radius + .14f), p(x + 1, radius + .02f));
    }

    private static GunModel ghost() {
        var body = new KnifeMesh().skin(1.15f, 6, -3);
        body.slab(BODY, 0, 1.55f, .3f, p(-22, 2.4f), p(-22, -.2f), p(-20, -1), p(-6, -1), p(8, -1.2f), p(12, .8f), p(11.6f, 2.4f));
        body.slab(RUBBER, 0, 1.7f, .45f, p(-.6f, -1), p(8.4f, -1), p(9, -4), p(12, -15), p(3.4f, -15.6f), p(1.2f, -7));
        body.slabs(BODY, 1.6f, 1.95f, .12f, p(1.6f, -3), p(7.6f, -3), p(9.8f, -12.6f), p(4, -12.8f));
        body.plate(RED, -19, -.2f, -1.62f, -13, .4f, 1.62f).pin(STEEL, 7, .4f, .5f, 1.6f);
        GunModel.trigger(body, -3, -1);
        suppressor(body, -41, -25, 4.4f, 2.1f);
        var slide = new KnifeMesh().skin(1.15f, 6, -3);
        slide.slab(SHELL, 0, 1.75f, .4f, p(-25, 2.6f), p(11.6f, 2.6f), p(12, 4), p(10.4f, 6.8f), p(-22, 6.8f), p(-25, 5));
        for (int i = 0; i < 4; i++) slide.slabs(DARK, 1.6f, 1.87f, .08f, p(4.4f + i * 1.4f, 3), p(5.1f + i * 1.4f, 3), p(6.1f + i * 1.4f, 6.2f), p(5.4f + i * 1.4f, 6.2f));
        slide.plate(HOLE, -9, 4.6f, -1.8f, -3, 6.7f, -1).plate(STEEL, -8.6f, 4.9f, -1.76f, -3.4f, 6.72f, .6f);
        slide.slabs(BODY, 1.6f, 1.84f, .06f, p(-22.6f, 3.2f), p(-11, 3.2f), p(-12.6f, 5), p(-22.6f, 5));
        slide.plate(DARK, -21.6f, 6.7f, -.35f, -20, 7.7f, .35f).plate(TEAL, -20.02f, 7.1f, -.2f, -19.9f, 7.5f, .2f).slabs(DARK, .45f, 1.1f, .1f, p(7.4f, 6.7f), p(9.4f, 6.7f), p(9.4f, 7.8f), p(8.2f, 7.8f));
        var magazine = new KnifeMesh().slab(STEEL, 0, 1.2f, .25f, p(2.6f, -2), p(8.2f, -2), p(11.4f, -15.4f), p(4.4f, -15.8f))
                .slab(DARK, 0, 1.85f, .3f, p(3, -15.4f), p(12.4f, -14.8f), p(12.8f, -16.6f), p(3.2f, -17.2f));
        return new GunModel(body, slide, magazine);
    }

    /** A heavy revolver. Only its hammer moves. */
    private static GunModel sheriff() {
        var body = new KnifeMesh().skin(1.15f, 6, -3);
        body.slab(SHELL, 0, 1.7f, .4f, p(-31, 2.6f), p(-14, 2.2f), p(-13, 1), p(-12.6f, 7.8f), p(-31, 7.8f), p(-32.6f, 6.6f));
        // Vents through the rib over the barrel.
        for (int i = 0; i < 4; i++) body.slabs(HOLE, 1.5f, 1.74f, .04f, p(-29 + i * 4, 6.3f), p(-26.6f + i * 4, 6.3f), p(-26 + i * 4, 7.1f), p(-28.4f + i * 4, 7.1f));
        GunModel.barrel(body, -34, -31, 5, 1.15f);
        body.slab(BODY, 0, 1.55f, .3f, p(-14, 8), p(-13, 8.4f), p(5.6f, 8.4f), p(8, 6.6f), p(9.4f, 2), p(10, -1.4f), p(-1, -1.8f), p(-13, -.8f), p(-14, 1), p(-11.6f, 1.2f), p(-.8f, 1), p(-.8f, 7.4f), p(-11.6f, 7.4f));
        body.turned(STEEL, 0, 0, 4.2f, 0, p(-11.4f, 2.7f), p(-10.8f, 3.1f), p(-2, 3.1f), p(-1, 2.9f));
        for (int i = 0; i < 6; i++) {
            double a = Math.PI / 6 + i * Math.PI / 3;
            body.turned(HOLE, 0, 0, 4.2f + 3 * (float)Math.sin(a), 3 * (float)Math.cos(a), p(-10.9f, .1f), p(-10.4f, .62f), p(-5.6f, .62f), p(-4.8f, .1f));
        }
        body.slab(WOOD, 0, 1.75f, .6f, p(.4f, -1.4f), p(9.8f, -.8f), p(10.4f, -3), p(10, -6), p(14.6f, -15), p(12, -17), p(5, -16), p(3.4f, -9), p(1.8f, -5));
        body.pin(BRASS, 7, -6, .6f, 1.76f).plate(RED, -31.4f, 7.7f, -.35f, -28.6f, 9, .35f).slabs(DARK, .45f, 1, .1f, p(4, 8.2f), p(6.4f, 8), p(6.4f, 9.2f), p(4.8f, 9.2f));
        body.slabs(BODY, 1.45f, 1.62f, .04f, p(-28, 3.2f), p(-16, 3), p(-17, 4.6f), p(-28, 4.6f));
        GunModel.trigger(body, -2, -1.4f);
        var hammer = new KnifeMesh().slab(STEEL, 0, .55f, .15f, p(7, 5), p(9, 5), p(11.2f, 8), p(13, 8.6f), p(12.8f, 9.6f), p(10, 9.4f), p(8, 7.4f));
        return new GunModel(body, hammer, null);
    }

    private static GunModel spectre() {
        var body = new KnifeMesh().skin(.9f, 8, -3);
        body.slab(SHELL, 0, 2, .5f, p(-28, 1.4f), p(12, 1.4f), p(13.4f, 3), p(12.4f, 6.6f), p(9, 7.8f), p(-24, 7.8f), p(-28, 6));
        body.slab(BODY, 0, 1.85f, .4f, p(-30, 1.6f), p(-27, -1.4f), p(-16, -1.8f), p(-15.4f, -4.4f), p(-5, -4.4f), p(-4, -1.6f), p(9, -1.6f), p(12.4f, 1.6f));
        body.slab(RUBBER, 0, 1.6f, .45f, p(.2f, -1.4f), p(7, -1.4f), p(8, -5), p(10.6f, -13), p(4, -13.8f), p(1.6f, -6));
        GunModel.trigger(body, -3, -1.5f);
        suppressor(body, -50, -28, 4, 2.3f);
        for (int i = 0; i < 3; i++) body.slabs(HOLE, 1.8f, 2.04f, .04f, p(-25 + i * 4, 3), p(-22.4f + i * 4, 3), p(-21 + i * 4, 5.6f), p(-23.6f + i * 4, 5.6f));
        body.plate(HOLE, -8, 4, -2.05f, 0, 6.6f, -1.5f).plate(STEEL, -7.6f, 4.3f, -2.1f, -2, 6.3f, -1.6f).plate(RED, 3, 4.6f, -2.08f, 8, 5.2f, 2.08f);
        // Low sight in a frame, and a short folding stock.
        body.plate(DARK, -20, 7.6f, -1, 8, 8.4f, 1).slabs(DARK, .9f, 1.35f, .12f, p(-5, 8.2f), p(0, 8.2f), p(-1, 12), p(-4, 12)).plate(DARK, -4, 11.5f, -1.3f, -1, 12.1f, 1.3f).plate(TEAL, .1f, 8.5f, -.2f, .3f, 8.8f, .2f);
        body.plate(DARK, 12, 4, -.8f, 25, 5.8f, .8f).slab(BODY, 0, 1.4f, .4f, p(22, 6.6f), p(29.6f, 6.6f), p(30.4f, -5.4f), p(27.4f, -5.8f), p(25, 1.4f), p(22, 2.6f));
        body.slab(RUBBER, 0, 1.6f, .4f, p(29.2f, 6.8f), p(31.4f, 6.4f), p(32, -5.6f), p(30, -6)).pin(STEEL, 9.6f, .2f, .55f, 1.9f).pin(STEEL, -13, -1.4f, .5f, 1.9f);
        var action = new KnifeMesh().plate(STEEL, -20, 6, 1.7f, -17.6f, 6.7f, 3.2f).turned(DARK, 2, -18.8f, 6.35f, 0, p(2.6f, .75f), p(4.4f, .75f));
        var magazine = new KnifeMesh().slab(DARK, 0, 1.25f, .3f, p(-14.4f, -3), p(-6.2f, -3), p(-6.6f, -21), p(-13, -22.4f))
                .slabs(STEEL, 1.15f, 1.32f, .04f, p(-12.6f, -6), p(-11.4f, -6), p(-11, -19), p(-12.2f, -19.2f));
        return new GunModel(body, action, magazine);
    }

    private static GunModel phantom() {
        var body = new KnifeMesh().skin(.76f, 12, -3);
        body.slab(SHELL, 0, 1.95f, .5f, p(-22, 1), p(13, 1), p(15, 3), p(14, 6.4f), p(10, 8), p(-20, 8), p(-22, 6.6f));
        body.slab(BODY, 0, 1.8f, .4f, p(-17, -4.6f), p(-6.6f, -4.6f), p(-5.6f, -2), p(9, -2), p(13, 1.2f), p(-21, 1.2f), p(-19, -1.4f));
        // A long tapered handguard that runs into the suppressor.
        body.slab(SHELL, 0, 2.3f, .7f, p(-48, 2.6f), p(-44, .2f), p(-22, -.6f), p(-20, .4f), p(-20, 7.6f), p(-46, 7.2f), p(-48, 5.8f));
        body.slabs(BODY, 2.15f, 2.42f, .08f, p(-44, 1.4f), p(-24, .6f), p(-22, 2.4f), p(-42.4f, 3));
        for (int i = 0; i < 4; i++) body.slabs(HOLE, 2.1f, 2.36f, .04f, p(-42 + i * 5, 4.2f), p(-38.6f + i * 5, 4.2f), p(-37.4f + i * 5, 5.8f), p(-40.8f + i * 5, 5.8f));
        suppressor(body, -72, -47, 4, 2);
        body.plate(DARK, -44, 7.4f, -.9f, 10, 8.4f, .9f);
        body.plate(DARK, -8, 8.2f, -1.3f, 2, 9.4f, 1.3f).slabs(DARK, 1.1f, 1.55f, .15f, p(-7.6f, 9.2f), p(-1.6f, 9.2f), p(-3, 14), p(-6, 14)).plate(DARK, -6, 13.5f, -1.5f, -3, 14.1f, 1.5f).plate(TEAL, -1.4f, 9.3f, -.25f, -1.2f, 9.6f, .25f);
        body.slab(RUBBER, 0, 1.6f, .5f, p(2.6f, -1.8f), p(9, -1.8f), p(10, -5), p(13.4f, -13.4f), p(7, -14.4f), p(4.2f, -7));
        GunModel.trigger(body, -.6f, -1.9f);
        body.slab(BODY, 0, 1.75f, .5f, p(14, 6.4f), p(37, 7), p(38, -5.8f), p(33.6f, -6.6f), p(27, .4f), p(14, 1.6f));
        body.slabs(SHELL, 1.6f, 1.9f, .1f, p(19, 5.8f), p(35.4f, 6.2f), p(36, .4f), p(28.4f, 2.6f), p(19, 3.4f));
        body.slab(RUBBER, 0, 1.85f, .45f, p(36.8f, 7.2f), p(39.4f, 6.8f), p(40, -6), p(37.4f, -6.6f));
        body.plate(HOLE, -8, 3.6f, -2, 1, 6.2f, -1.4f).plate(HOLE, -15, 5.9f, 1.5f, 3, 6.8f, 1.99f).plate(RED, 4, 3.2f, -2.02f, 10, 3.8f, 2.02f);
        body.pin(STEEL, -14.6f, .2f, .55f, 1.85f).pin(STEEL, 10.4f, .1f, .55f, 1.85f);
        var action = new KnifeMesh().plate(STEEL, -9, 6, 1.6f, -6.6f, 6.7f, 3.2f).turned(DARK, 2, -7.8f, 6.35f, 0, p(2.4f, .85f), p(4.4f, .7f)).plate(STEEL, -7.6f, 3.9f, -2.04f, .6f, 5.9f, -1.5f);
        var magazine = new KnifeMesh().skin(.76f, 12, -3).slab(DARK, 0, 1.3f, .35f, p(-16, -3), p(-7.6f, -3), p(-8.4f, -11), p(-10.4f, -19.6f), p(-18.6f, -18), p(-16.6f, -10))
                .slabs(BODY, 1.2f, 1.44f, .08f, p(-14.6f, -6), p(-9.6f, -6), p(-11.4f, -17), p(-16, -16.2f));
        return new GunModel(body, action, magazine);
    }

    private static GunModel vandal() {
        var body = new KnifeMesh().skin(.8f, 10, -3);
        body.slab(BODY, 0, 1.9f, .45f, p(-21, 1), p(12, 1), p(14, 2.6f), p(14, 5.6f), p(11, 7.8f), p(-19, 7.8f), p(-21, 6.4f));
        body.slab(SHELL, 0, 1.8f, .4f, p(-18, -3.8f), p(-7, -3.8f), p(-6, -1.8f), p(9, -1.8f), p(13, 1.4f), p(-20, 1.4f));
        body.slabs(SHELL, 1.75f, 2.06f, .1f, p(-6, 2.2f), p(10.6f, 2.2f), p(12.6f, 3.6f), p(10, 6.8f), p(3, 6.8f));
        // Blocky lower handguard with a gas tube over it.
        body.slab(SHELL, 0, 2.4f, .6f, p(-43, 1), p(-40, -1.2f), p(-23, -1.8f), p(-20, .4f), p(-20, 4.4f), p(-43, 4.4f));
        for (int i = 0; i < 3; i++) body.slabs(HOLE, 2.2f, 2.45f, .04f, p(-39 + i * 5.4f, .4f), p(-35.4f + i * 5.4f, .2f), p(-34 + i * 5.4f, 2.6f), p(-37.6f + i * 5.4f, 2.8f));
        body.turned(DARK, 0, 0, 6.6f, 0, p(-46, 1), p(-45.4f, 1.35f), p(-20, 1.35f)).plate(RED, -42, 4.3f, -1.9f, -24, 4.9f, 1.9f);
        GunModel.barrel(body, -58, -42, 4, .95f);
        body.slab(DARK, 0, .7f, .2f, p(-52, 4), p(-48, 4), p(-49, 10.4f), p(-50.4f, 10.4f)).plate(TEAL, -49, 9.6f, -.16f, -48.9f, 10.2f, .16f);
        body.slab(SHELL, 0, 1.7f, .4f, p(-66, 3), p(-64, 1.9f), p(-57, 1.9f), p(-56, 3), p(-56, 5), p(-57, 6.1f), p(-64, 6.1f), p(-66, 5));
        for (int i = 0; i < 2; i++) body.slabs(HOLE, 1.5f, 1.74f, .04f, p(-63.6f + i * 3, 2.8f), p(-62 + i * 3, 2.8f), p(-62 + i * 3, 5.2f), p(-63.6f + i * 3, 5.2f));
        body.turned(HOLE, 0, 0, 4, 0, p(-66.05f, .8f), p(-65, .8f));
        body.plate(DARK, -18, 7.7f, -.9f, 8, 8.5f, .9f).slabs(DARK, .5f, 1.1f, .1f, p(-14, 8.4f), p(-9, 8.4f), p(-9, 10.4f), p(-11, 10.4f));
        body.slab(RUBBER, 0, 1.6f, .5f, p(2.6f, -1.6f), p(9, -1.6f), p(10.4f, -5), p(14, -13), p(7.8f, -14.4f), p(4.4f, -7));
        GunModel.trigger(body, -.6f, -1.7f);
        // Open stock.
        body.slab(BODY, 0, 1.5f, .4f, p(13, 6), p(36, 6.6f), p(37.4f, -7), p(33, -7.6f), p(31.6f, -2.8f), p(33, 3.4f), p(20, 3), p(17, 1), p(31.6f, -2.8f), p(33, -7.6f), p(15, -.6f), p(13, 1.8f));
        body.slab(RUBBER, 0, 1.75f, .4f, p(35.8f, 7), p(38.6f, 6.6f), p(39.8f, -7.4f), p(37, -7.8f));
        body.plate(HOLE, -9, 3.4f, -1.98f, 1, 6.2f, -1.4f).plate(HOLE, -15, 5.7f, 1.5f, 3, 6.6f, 1.95f).pin(STEEL, -15, -.4f, .55f, 1.85f).pin(STEEL, 10.4f, .4f, .55f, 1.85f);
        var action = new KnifeMesh().plate(STEEL, -9, 5.8f, 1.6f, -6.6f, 6.5f, 3.2f).turned(DARK, 2, -7.8f, 6.15f, 0, p(2.4f, .85f), p(4.4f, .7f)).plate(STEEL, -8.6f, 3.7f, -2.02f, .6f, 5.9f, -1.5f);
        var magazine = new KnifeMesh().skin(.8f, 10, -3).slab(BODY, 0, 1.35f, .35f, p(-16.6f, -2.6f), p(-8, -2.6f), p(-8.8f, -9), p(-12.6f, -17), p(-16.6f, -21), p(-23.4f, -15.4f), p(-19, -10));
        for (int i = 0; i < 2; i++) magazine.slabs(DARK, 1.25f, 1.46f, .08f, p(-16 - i * 2.4f, -7 - i * 4.6f), p(-10 - i * 2.4f, -7.4f - i * 4.6f), p(-10.8f - i * 2.6f, -9 - i * 4.6f), p(-17 - i * 2.6f, -8.8f - i * 4.2f));
        return new GunModel(body, action, magazine);
    }

    private static GunModel judge() {
        var body = new KnifeMesh().skin(.9f, 6, -3);
        body.slab(BODY, 0, 2.2f, .6f, p(-22, .4f), p(-20, -1.6f), p(8, -2), p(13, 1), p(13.4f, 6), p(10, 8.6f), p(-20, 8.6f), p(-22, 7));
        // A square shroud around a wide barrel.
        body.slab(SHELL, 0, 2.6f, .6f, p(-45, 1.6f), p(-43, .4f), p(-20, -.4f), p(-19, 1), p(-19, 7.8f), p(-43, 7.8f), p(-45, 6.6f));
        for (int i = 0; i < 4; i++) body.slabs(HOLE, 2.4f, 2.66f, .05f, p(-41.6f + i * 5, 2.4f), p(-38.6f + i * 5, 2.4f), p(-37 + i * 5, 5.6f), p(-40 + i * 5, 5.6f));
        GunModel.barrel(body, -48, -45, 4, 1.7f);
        body.slab(RUBBER, 0, 2.2f, .5f, p(-34, 0), p(-22, -.6f), p(-23, -3.4f), p(-33, -2.8f));
        body.slab(RUBBER, 0, 1.75f, .5f, p(1, -1.8f), p(8.4f, -1.8f), p(9.4f, -5), p(12.4f, -13.4f), p(5.6f, -14.4f), p(2.8f, -7));
        GunModel.trigger(body, -2, -1.8f);
        // Carry handle on top doubles as the sight.
        body.slab(SHELL, 0, 1.1f, .3f, p(-20, 8.4f), p(-17, 12), p(3, 12), p(7, 8.4f), p(3.6f, 8.4f), p(1.4f, 10.4f), p(-15.4f, 10.4f), p(-16.6f, 8.4f));
        body.plate(TEAL, 2.9f, 11.2f, -.3f, 3.1f, 11.7f, .3f).plate(RED, -14, 6.2f, -2.28f, 8, 6.8f, 2.28f).plate(HOLE, -8, 2.6f, -2.26f, 1, 5.4f, -1.5f);
        body.slab(BODY, 0, 1.7f, .5f, p(13, 6.4f), p(32, 6), p(33, -7), p(28.6f, -7.4f), p(22, -.6f), p(13, .8f)).slab(RUBBER, 0, 1.9f, .45f, p(32, 6.6f), p(34.8f, 6.2f), p(35.6f, -7), p(32.8f, -7.6f));
        body.pin(STEEL, 9.6f, .6f, .6f, 2.25f).pin(STEEL, -17, .6f, .6f, 2.25f);
        var action = new KnifeMesh().plate(STEEL, -15, 6.8f, 1.8f, -12.6f, 7.6f, 3.6f).turned(DARK, 2, -13.8f, 7.2f, 0, p(2.8f, .9f), p(4.8f, .8f)).plate(STEEL, -7.6f, 2.9f, -2.3f, .6f, 5.1f, -1.6f);
        // Drum: a wide disc across the gun under a short neck.
        var magazine = new KnifeMesh().skin(.9f, 6, -3).slab(DARK, 0, 1.6f, .3f, p(-15, -1), p(-7, -1), p(-7, -6), p(-15, -6));
        magazine.turned(BODY, 2, -11, -10, 0, p(-3, 6), p(-2.6f, 6.6f), p(2.6f, 6.6f), p(3, 6)).turned(DARK, 2, -11, -10, 0, p(-3.2f, 3), p(3.2f, 3)).turned(RED, 2, -11, -10, 0, p(-3.3f, .9f), p(3.3f, .9f));
        return new GunModel(body, action, magazine);
    }

    private static GunModel operator() {
        var body = new KnifeMesh().skin(.68f, 14, -2);
        body.slab(BODY, 0, 2, .6f, p(-46, 1), p(-42, -1.4f), p(-20, -2.4f), p(-4, -2.4f), p(8, -2), p(11, 1), p(20, 2.4f), p(20, 5.4f), p(-20, 6.4f), p(-46, 5.4f));
        body.slabs(SHELL, 1.85f, 2.2f, .12f, p(-44, 1.6f), p(-22, -1), p(-6, -1), p(6, 1.4f), p(4, 4.4f), p(-42, 4.6f));
        for (int i = 0; i < 4; i++) body.slabs(HOLE, 2, 2.26f, .04f, p(-40 + i * 5, 1.8f), p(-37 + i * 5, 1.6f), p(-36 + i * 5, 3.6f), p(-39 + i * 5, 3.6f));
        body.slab(SHELL, 0, 1.8f, .5f, p(14, 2.4f), p(20, 5.4f), p(44, 6.4f), p(46, -8.6f), p(40, -9.2f), p(31, -4), p(20, -5.6f), p(18.6f, -3.6f), p(28, -1), p(28, 1.8f), p(20, 1.8f));
        body.slab(RUBBER, 0, 2, .5f, p(45, 6.8f), p(47.8f, 6.2f), p(48.8f, -8.8f), p(46, -9.4f)).slab(BODY, 0, 1.6f, .5f, p(25, 5.8f), p(40, 6.2f), p(38.6f, 8.6f), p(27, 8.2f));
        body.slab(RUBBER, 0, 1.7f, .55f, p(6, -1.8f), p(12.4f, 1.8f), p(14.4f, -4), p(17, -12.6f), p(10.6f, -14), p(8, -7));
        GunModel.trigger(body, 3, -2);
        body.turned(STEEL, 0, 0, 4.6f, 0, p(-18, 1.8f), p(8, 1.8f), p(9, 1.5f));
        GunModel.barrel(body, -80, -18, 4.6f, 1.15f);
        body.slab(SHELL, 0, 2, .5f, p(-88, 3.4f), p(-86, 2.4f), p(-76, 2.4f), p(-74.6f, 3.6f), p(-74.6f, 5.6f), p(-76, 6.8f), p(-86, 6.8f), p(-88, 5.8f));
        for (int i = 0; i < 3; i++) body.slabs(HOLE, 1.8f, 2.05f, .04f, p(-85.4f + i * 3, 3.4f), p(-83.6f + i * 3, 3.4f), p(-83 + i * 3, 5.8f), p(-84.8f + i * 3, 5.8f));
        body.turned(HOLE, 0, 0, 4.6f, 0, p(-88.05f, .9f), p(-87, .9f));
        // Large square scope housing.
        for (float x : new float[]{-13, 3}) body.plate(DARK, x, 6, -1.2f, x + 3, 9.4f, 1.2f);
        body.slab(BODY, 0, 2.5f, .7f, p(-27, 9), p(-16, 9), p(-13, 9.6f), p(8, 9.6f), p(11, 9), p(18, 9), p(18, 14), p(11, 14), p(8, 13.4f), p(-13, 13.4f), p(-16, 14.4f), p(-27, 14.4f));
        body.turned(GLASS, 0, 0, 11.7f, 0, p(-27.2f, 2.1f), p(-26.9f, 2.1f)).turned(GLASS, 0, 0, 11.5f, 0, p(17.9f, 1.8f), p(18.1f, 1.8f)).plate(RED, -12, 11.2f, -2.56f, 6, 11.8f, 2.56f);
        body.turned(DARK, 1, -3, 13, 0, p(.2f, 1.5f), p(2.2f, 1.5f), p(2.4f, 1.2f)).plate(HOLE, -12, 4.4f, -2.24f, -2, 6.3f, -1.2f).pin(STEEL, 5, -.4f, .55f, 2.05f);
        var action = new KnifeMesh().turned(STEEL, 0, 0, 4.6f, 0, p(-8, 1.4f), p(12, 1.4f), p(13, 1.1f)).turned(DARK, 0, 0, 4.6f, 0, p(12.6f, 1.6f), p(15, 1.4f));
        action.turned(STEEL, 2, 9, 4.2f, 0, p(-5, .5f), p(-1, .55f)).turned(RED, 2, 9, 4.2f, 0, p(-7.2f, .7f), p(-6.6f, 1.25f), p(-5.2f, 1.25f), p(-4.8f, .7f));
        var magazine = new KnifeMesh().slab(DARK, 0, 1.5f, .35f, p(-16, -1.6f), p(-6, -1.6f), p(-6.6f, -11), p(-16.6f, -11.8f)).slabs(BODY, 1.4f, 1.62f, .06f, p(-14.6f, -4), p(-7.6f, -4), p(-8, -9.6f), p(-15, -10));
        return new GunModel(body, action, magazine);
    }

    private static KnifeModel tactical() {
        var mesh = new KnifeMesh().blade(DARK, SHELL, EDGE, .5f, new float[][]{
                {2,3,2,-3.4f,1,.95f,0,0}, {-3,3.2f,-3,-3.6f,1,.95f,0,0}, {-6,3.6f,-6,-4.2f,1,.6f,0,0}, {-18,3.8f,-18,-4.8f,.96f,.52f,0,.6f}, {-30,3.6f,-30,-5,.9f,.5f,.2f,.6f}, {-35,3.2f,-36,-4.6f,.8f,.5f,.6f,0}});
        // Straight cut point.
        mesh.blade(DARK, SHELL, EDGE, .5f, new float[]{-35,3.2f,-36,-4.6f,.8f,.5f,.6f,0}, new float[]{-50,-2.4f,-50.4f,-2.6f,.03f,.5f,1,0});
        for (int i = 0; i < 3; i++) mesh.slabs(HOLE, .82f, 1.04f, .03f, p(-24 + i * 5, .4f), p(-21 + i * 5, .4f), p(-20 + i * 5, 1.8f), p(-23 + i * 5, 1.8f));
        KnifeModel.jimping(mesh, -7, 3.6f, .02f, 6, .85f);
        mesh.slab(DARK, 0, 1.9f, .3f, p(.4f, 4.4f), p(3, 4.4f), p(3.6f, 0), p(3, -6), p(1, -6.4f));
        float[][] handle = {{2.6f,3.2f,2.6f,-3.2f,2}, {10,3.4f,10,-2.9f,2.3f}, {18,3.1f,18,-3.8f,2.35f}, {27,3.2f,27,-3,2.25f}, {35,3,36,-4.4f,2}};
        mesh.grip(RUBBER, .55f, handle);
        for (float x : new float[]{9, 16, 23}) mesh.slabs(RED, 2.2f, 2.5f, .06f, p(x, -1), p(x + 3.4f, -1), p(x + 4.2f, .8f), p(x + .8f, .8f));
        mesh.slab(STEEL, 0, 1.5f, .3f, p(34, 3.4f), p(38, 3), p(40.6f, .4f), p(39, -4.6f), p(35, -4.8f));
        return new KnifeModel(mesh.pin(HOLE, 37.4f, -.8f, .9f, 1.5f), null, 0, null, 0);
    }

    private static KnifeModel hatchet() {
        var mesh = new KnifeMesh();
        // The shaft, thicker towards the hand.
        mesh.grip(DARK, .6f, new float[][]{{-38,1.4f,-38,-1.6f,1.2f}, {-20,1.5f,-20,-1.6f,1.3f}, {4,1.7f,4,-1.8f,1.5f}, {24,2.2f,24,-2.2f,1.8f}, {38,2,38,-3,1.8f}});
        mesh.grip(RUBBER, .7f, new float[][]{{10,2.4f,10,-2.4f,1.9f}, {22,2.6f,22,-2.6f,2.1f}, {35,2.5f,35,-3,2.05f}});
        mesh.slab(SHELL, 0, 1.7f, .5f, p(-41, 4), p(-26, 3.6f), p(-24, 0), p(-26, -3), p(-28, -7), p(-20.4f, -12.6f), p(-34, -14), p(-46.6f, -11), p(-40, -6), p(-42, -2));
        // Ground edge and a spike opposite of it.
        mesh.blade(SHELL, SHELL, EDGE, .3f, new float[]{-20.2f,-11.4f,-19.4f,-13.4f,.06f}, new float[]{-26,-11.2f,-25.4f,-15.2f,.9f}, new float[]{-34,-10.8f,-34,-16.4f,1.1f}, new float[]{-41,-9.8f,-42,-15,.9f}, new float[]{-47,-10,-48.6f,-12,.06f});
        mesh.slab(STEEL, 0, .9f, .3f, p(-38, 3.6f), p(-30, 3.4f), p(-32, 6.4f), p(-40, 10.6f));
        mesh.slabs(RED, 1.6f, 1.86f, .06f, p(-37, -1), p(-29, -1), p(-31, -6.4f), p(-36.6f, -6)).pin(EDGE, -33.4f, 1.6f, .7f, 1.72f);
        mesh.slab(STEEL, 0, 1.6f, .3f, p(36, 2.4f), p(40, 1.6f), p(41, -3), p(37, -3.8f));
        return new KnifeModel(mesh, null, 0, null, 0);
    }

    private static KnifeModel reaper() {
        var mesh = new KnifeMesh().blade(DARK, SHELL, EDGE, .45f, new float[][]{
                {3,3.4f,3,-3.2f,1,.95f,0,0}, {-3,4.4f,-2.4f,-3,1,.8f,0,0}, {-10,5.6f,-7.6f,-3.2f,1,.5f,.1f,.6f}, {-19,5,-14.4f,-4.8f,.94f,.46f,.35f,.8f},
                {-27,1.6f,-20.6f,-8.2f,.8f,.45f,.6f,.6f}, {-34.6f,-5.6f,-28,-13.4f,.58f,.45f,1,0}, {-38.4f,-14,-34.6f,-18.6f,.34f,.45f,1,0}, {-39.6f,-25,-39.3f,-25.2f,.03f,.5f,1,0}});
        // Three barbs along the back.
        mesh.slab(DARK, 0, .7f, .2f, p(-4, 4), p(-10, 5), p(-13, 9.4f)).slab(DARK, 0, .65f, .2f, p(-12, 5), p(-18, 4.8f), p(-23, 8)).slab(DARK, 0, .6f, .2f, p(-21, 4), p(-26, 1.6f), p(-32, 3));
        mesh.slabs(TEAL, .8f, 1.06f, .04f, p(-6, 1.6f), p(-15, 2), p(-22.6f, -1), p(-15, .8f), p(-6, .6f));
        float[][] handle = {{1.5f,3.5f,1.5f,-3.6f,1.7f}, {9,3.6f,9.2f,-3.4f,2.1f}, {18,2.4f,17,-4.7f,2.1f}, {26,-.3f,24.4f,-6,1.9f}, {32.3f,-3,30.2f,-8.2f,1.35f}};
        mesh.grip(BODY, .55f, handle);
        for (int i = 0; i < 4; i++) {
            float x = 6 + i * 5.4f, y = -.2f * i * i;
            mesh.slabs(RUBBER, 1.8f, 2.3f, .1f, p(x, 2.4f + y), p(x + 2.6f, 2.2f + y), p(x + 1.8f, -3 + y), p(x - .8f, -2.8f + y));
        }
        mesh.slab(STEEL, 0, 1.9f, .3f, p(.6f, 4.6f), p(3.6f, 4.2f), p(4, -3.8f), p(1.4f, -6.4f));
        mesh.ring(DARK, 36.2f, -7.2f, 5, 1.2f, 1.2f).slab(DARK, 0, .7f, .2f, p(40, -4), p(41.4f, -8), p(45, -4.4f));
        return new KnifeModel(mesh, null, 0, null, 0);
    }

    private static KnifeModel kunai() {
        var mesh = new KnifeMesh();
        // A diamond section comes from a square exponent of two.
        mesh.grip(SHELL, 2, new float[][]{{-1,1.4f,-1,-1.4f,1}, {-6,4.6f,-6,-4.6f,1.6f}, {-12,6.4f,-12,-6.4f,1.8f}, {-24,4.6f,-24,-4.6f,1.4f}, {-36,2.4f,-36,-2.4f,.9f}, {-46.6f,.05f,-46.6f,-.05f,.04f}});
        mesh.grip(DARK, 1, new float[][]{{-2.4f,1.7f,-2.4f,-1.7f,1.7f}, {0,2,0,-2,2}, {6,1.7f,6,-1.7f,1.7f}, {31,1.6f,31,-1.6f,1.6f}});
        for (int i = 0; i < 9; i++) mesh.grip(i % 4 == 1 ? RED : RUBBER, 1, new float[]{6 + i * 2.7f,2.1f,6 + i * 2.7f,-2.1f,2.1f}, new float[]{8.4f + i * 2.7f,2.1f,8.4f + i * 2.7f,-2.1f,2.1f});
        mesh.ring(STEEL, 37, 0, 4.6f, 1.1f, 1.1f).slabs(TEAL, .9f, 1.5f, .1f, p(-9, 0), p(-13, 1.6f), p(-19, 0), p(-13, -1.6f));
        return new KnifeModel(mesh, null, 0, null, 0);
    }
}
