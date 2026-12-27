package dev.vibe.fabric.render;

import static dev.vibe.fabric.render.KnifeMotion.*;

/**
 * First-person poses for a gun, in the same space and ticks as the knives. The muzzle looks along -X of the model,
 * so a turn of -90 points it away from the player.
 */
final class GunMotion {
    /** Shared channels with another meaning here: the sliding part, the dropped magazine and where each hand is. */
    static final int SLIDE = BLADE, DROP = BITE, HAND = SPIN, RIGHT = FRONT;
    /** Places for the front hand. Values in between travel. */
    static final float FORE = 0, MAGAZINE = 1, HANDLE = 2;

    record Set(float[] ready, float[] aim, Clip draw, Clip fire, Clip inspect) { }

    private static final Set[] SETS = new Set[GunType.values().length];

    static Set of(GunType type) {
        Set set = SETS[type.ordinal()];
        if (set == null) SETS[type.ordinal()] = set = create(type);
        return set;
    }

    private static Set create(GunType type) {
        return switch (type) {
            case HEAVY_PISTOL -> {
                float[] ready = pose(.19f,-.21f,-.60f, 0,0, -86,-2,0, 0,0,0,1);
                yield new Set(ready, pose(.10f,-.155f,-.55f, -4,2, -89,0,0, 0,0,0,1), pistolDraw(ready), pistolFire(ready), pistolInspect(ready));
            }
            case SMG -> {
                float[] ready = pose(.21f,-.235f,-.45f, 0,0, -86,-1,0, 0,0,0,1);
                yield new Set(ready, pose(.13f,-.19f,-.40f, -3,2, -89,0,0, 0,0,0,1), longDraw(ready), autoFire(ready, .8f), longInspect(ready, true));
            }
            case RIFLE -> {
                float[] ready = pose(.22f,-.24f,-.42f, 0,0, -86,-1,0, 0,0,0,1);
                yield new Set(ready, pose(.13f,-.20f,-.36f, -3,2, -89,0,0, 0,0,0,1), longDraw(ready), autoFire(ready, 1), longInspect(ready, true));
            }
            case BULLPUP -> {
                float[] ready = pose(.22f,-.24f,-.50f, 0,0, -86,-1,0, 0,0,0,1);
                yield new Set(ready, pose(.13f,-.205f,-.44f, -3,2, -89,0,0, 0,0,0,1), longDraw(ready), autoFire(ready, .9f), longInspect(ready, true));
            }
            case SHOTGUN -> {
                float[] ready = pose(.22f,-.225f,-.42f, 0,0, -86,-1,0, 0,0,0,1);
                yield new Set(ready, pose(.13f,-.18f,-.36f, -3,2, -89,0,0, 0,0,0,1), pumpDraw(ready), pumpFire(ready), longInspect(ready, false));
            }
            case SNIPER -> {
                float[] ready = pose(.23f,-.25f,-.40f, 0,0, -86,-1,0, 0,0,0,1);
                yield new Set(ready, pose(.12f,-.225f,-.33f, -3,2, -89,0,0, 0,0,0,1), boltDraw(ready), boltFire(ready), longInspect(ready, false));
            }
        };
    }

    private static float[] pose(float... values) { return java.util.Arrays.copyOf(values, CHANNELS); }

    private static float[] key(float time, float... values) {
        float[] key = new float[CHANNELS + 1];
        key[0] = time;
        System.arraycopy(values, 0, key, 1, values.length);
        return key;
    }

    /** The ready pose moved and turned a little. Values after the three offsets are arm, forearm, turn, tilt, roll. */
    private static float[] off(float time, float[] ready, float... offsets) {
        float[] key = key(time, ready);
        for (int i = 0; i < offsets.length; i++) key[1 + i] += offsets[i];
        return key;
    }

    // Offset columns: x, y, z, arm, forearm, turn, tilt, roll, slide, drop, front hand, front hand shown, right hand.

    private static Clip pistolDraw(float[] ready) {
        return clip(
                off(0,  ready, .10f,-.46f,.06f, -14,8, 10,42,-18, 0,0,0,-1),
                off(5,  ready, .00f,.02f,.03f,    4,-2, 6,-16,-8, 0,0,2,-.4f),
                off(7,  ready, -.02f,.04f,.03f,   6,-4, 8,-20,-14, 0,0,2,0),
                off(9,  ready, -.02f,.035f,.05f,  6,-4, 9,-20,-15, 1,0,2,0),
                off(10, ready, -.02f,.035f,.05f,  6,-4, 9,-20,-15, 1,0,2,0),
                off(11, ready, -.015f,.02f,.0f,   3,-2, 6,-8,-9, 0,0,1.4f,0),
                off(14, ready, 0,-.006f,-.008f,  -1,1, 1,2,1),
                off(17, ready));
    }

    private static Clip longDraw(float[] ready) {
        return clip(
                off(0,  ready, .12f,-.48f,.10f, -14,8, 14,38,-26, 0,0,0,-.6f),
                off(5,  ready, .01f,-.02f,.03f,   3,-2, 9,-6,-16, 0,0,.9f,0),
                off(8,  ready, -.02f,.01f,.03f,   5,-4, 12,-9,-24, 0,0,2,0),
                off(10, ready, -.02f,.00f,.05f,   5,-4, 13,-10,-26, 1,0,2,0),
                off(11, ready, -.02f,.00f,.05f,   5,-4, 13,-10,-26, 1,0,2,0),
                off(12, ready, -.015f,.00f,.01f,  4,-3, 10,-5,-18, 0,0,1.6f,0),
                off(16, ready, 0,-.008f,-.010f,  -1,1, 1,2,3, 0,0,.1f,0),
                off(20, ready));
    }

    private static Clip pumpDraw(float[] ready) {
        return clip(
                off(0,  ready, .12f,-.48f,.10f, -14,8, 14,38,-22, 0,0,0,-.4f),
                off(5,  ready, .0f,.02f,.02f,     3,-2, 5,-10,-8),
                off(8,  ready, -.01f,.03f,.05f,   5,-4, 7,-15,-12, 1),
                off(9,  ready, -.01f,.03f,.05f,   5,-4, 7,-15,-12, 1),
                off(11, ready, -.01f,.015f,-.01f, 3,-2, 4,-7,-7, 0),
                off(14, ready, 0,-.008f,-.008f,  -1,1, 0,2,1),
                off(18, ready));
    }

    private static Clip boltDraw(float[] ready) {
        return clip(
                off(0,  ready, .14f,-.52f,.10f, -14,8, 16,36,-20, 0,0,0,-.4f),
                off(6,  ready, .0f,.0f,.02f,      3,-2, 6,-6,8, 0,0,0,0,.4f),
                off(9,  ready, -.01f,.01f,.02f,   4,-2, 7,-7,14, 0,0,0,0,1),
                off(11, ready, -.01f,.00f,.05f,   4,-2, 8,-9,15, 1,0,0,0,1),
                off(12, ready, -.01f,.00f,.05f,   4,-2, 8,-9,15, 1,0,0,0,1),
                off(14, ready, -.01f,.00f,.01f,   3,-1, 5,-5,11, 0,0,0,0,1),
                off(18, ready, 0,-.008f,-.008f,  -1,1, 1,1,1, 0,0,0,0,.1f),
                off(22, ready));
    }

    private static Clip pistolFire(float[] ready) {
        return clip(off(0, ready),
                off(.7f, ready, .004f,.020f,.075f, 5,-3, 1.5f,-13,2, 1),
                off(1.6f,ready, .003f,.030f,.060f, 6,-4, 2,-16,2.5f, .75f),
                off(2.6f,ready, .002f,.018f,.030f, 4,-2, 1,-9,1, 0),
                off(5,   ready, 0,-.004f,-.004f,  -1,1, 0,1.5f,0),
                off(8,   ready));
    }

    private static Clip autoFire(float[] ready, float kick) {
        return clip(off(0, ready),
                off(.6f, ready, .003f,.008f * kick,.070f * kick, 2,-1, .8f,-4 * kick,1.5f, 1),
                off(1.4f,ready, -.002f,.012f * kick,.050f * kick, 2,-1, -.6f,-5 * kick,2, .6f),
                off(2.2f,ready, .001f,.007f * kick,.024f * kick, 1,-1, .4f,-3 * kick,1, 0),
                off(4.4f,ready, 0,-.003f,-.004f, 0,0, 0,.7f,0),
                off(7,   ready));
    }

    private static Clip pumpFire(float[] ready) {
        return clip(off(0, ready),
                off(.7f, ready, .005f,.018f,.105f, 6,-3, 1,-10,3),
                off(2,   ready, .004f,.032f,.080f, 7,-4, 1.5f,-13,3.5f),
                off(5,   ready, .000f,.012f,.020f, 4,-2, 2,-7,-4),
                off(7,   ready, -.01f,.016f,.045f, 5,-3, 4,-11,-9, 1),
                off(8,   ready, -.01f,.016f,.045f, 5,-3, 4,-11,-9, 1),
                off(10,  ready, -.005f,.006f,-.010f, 2,-1, 2,-4,-4, 0),
                off(13,  ready, 0,-.004f,-.004f, -1,1, 0,1,0),
                off(16,  ready));
    }

    private static Clip boltFire(float[] ready) {
        return clip(off(0, ready),
                off(.7f, ready, .004f,.014f,.115f, 5,-3, 1,-7,3),
                off(2.2f,ready, .003f,.026f,.085f, 6,-3, 1.5f,-10,3.5f),
                off(6,   ready, .000f,.006f,.020f, 3,-1, 2,-4,5, 0,0,0,0,.5f),
                off(8,   ready, -.006f,.006f,.018f, 4,-2, 3,-5,11, 0,0,0,0,1),
                off(10,  ready, -.006f,.002f,.045f, 4,-2, 4,-7,12, 1,0,0,0,1),
                off(11.4f,ready, -.006f,.002f,.045f, 4,-2, 4,-7,12, 1,0,0,0,1),
                off(13.4f,ready, -.004f,.004f,.005f, 3,-1, 3,-4,9, 0,0,0,0,1),
                off(17,  ready, 0,-.004f,-.004f, -1,1, 1,1,1, 0,0,0,0,.2f),
                off(20,  ready));
    }

    /** Lay the gun over to read its left side, swing it across for the right one, check the magazine and settle. */
    private static Clip longInspect(float[] ready, boolean magazine) {
        float drop = magazine ? .42f : 0;
        return clip(off(0, ready),
                key(5,  .20f,-.22f,-.46f,  4,-3, -72, -8, -6, 0,0,0,1),
                key(11, .17f,-.17f,-.58f, 10,-8, -34,-16,-14, 0,0,.2f,.6f),
                key(15, .15f,-.155f,-.62f,12,-10,-24,-19,-10, 0,0,.4f,0),
                key(24, .14f,-.150f,-.62f,11,-9, -19,-21, -2, 0,0,.4f,0),
                key(30, .15f,-.155f,-.60f,10,-8, -26,-18,  5, 0,0,.4f,0),
                key(35, .11f,-.16f,-.62f, 14,-8, -88,-26, 10, 0,0,.4f,0),
                key(41, .02f,-.16f,-.66f, 20,-10,-146,-17, 12, 0,0,.4f,0),
                key(46, -.02f,-.155f,-.68f,22,-10,-158,-15, 6, 0,0,.4f,0),
                key(55, -.02f,-.150f,-.68f,22,-10,-162,-17,-4, 0,0,.4f,0),
                key(61, .06f,-.17f,-.62f, 16,-8, -128,-20, 0, 0,0,.6f,.2f),
                key(66, .17f,-.19f,-.50f,  8,-5, -78,-14,-16, 0,0,magazine ? 1 : 0,1),
                key(70, .18f,-.19f,-.48f,  7,-5, -70,-12,-24, 0,drop,magazine ? 1 : 0,1),
                key(74, .18f,-.19f,-.48f,  7,-5, -69,-12,-24, 0,drop,magazine ? 1 : 0,1),
                key(77, .19f,-.20f,-.46f,  5,-4, -74,-9,-16, 0,0,magazine ? 1 : 0,1),
                off(81, ready, 0,-.010f,-.008f, -1,1, 1,2,2, 0,0,.1f,0),
                off(86, ready));
    }

    private static Clip pistolInspect(float[] ready) {
        return clip(off(0, ready),
                key(5,  .18f,-.17f,-.58f,  8,-6, -64,-16,-6, 0,0,0,.7f),
                key(10, .14f,-.12f,-.56f, 14,-12,-22,-24,-8, 0,0,0,0),
                key(20, .13f,-.115f,-.55f,13,-10,-14,-22, 4, 0,0,0,0),
                key(26, .14f,-.12f,-.55f, 14,-10,-30,-28,10, 0,0,0,0),
                key(31, .11f,-.12f,-.56f, 18,-12,-96,-34,14, 0,0,0,0),
                key(36, .05f,-.12f,-.57f, 22,-14,-154,-22,10, 0,0,0,0),
                key(46, .04f,-.115f,-.57f,22,-13,-166,-20,-2, 0,0,0,0),
                key(52, .10f,-.13f,-.57f, 16,-10,-116,-26,-4, 0,0,1.2f,0),
                key(57, .16f,-.15f,-.56f, 10,-8, -70,-20,-16, 0,0,2,1),
                key(60, .16f,-.15f,-.55f, 10,-8, -66,-20,-20, .55f,0,2,1),
                key(65, .16f,-.15f,-.55f, 10,-8, -65,-20,-20, .55f,0,2,1),
                key(67, .17f,-.17f,-.58f,  6,-5, -72,-10,-12, 0,0,1.6f,1),
                off(71, ready, 0,-.006f,-.008f, -1,1, 1,2,1, 0,0,.1f,0),
                off(76, ready));
    }

    private GunMotion() { }
}
