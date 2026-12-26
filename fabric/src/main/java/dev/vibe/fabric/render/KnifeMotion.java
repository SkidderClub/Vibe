package dev.vibe.fabric.render;

/**
 * First-person poses for a right hand. Clips run in ticks and pass through their key poses without stopping.
 * Grip positions are in camera space and angles in degrees.
 */
final class KnifeMotion {
    static final int X = 0, Y = 1, Z = 2, ARM = 3, FOREARM = 4, TURN = 5, TILT = 6, ROLL = 7, BLADE = 8, BITE = 9, SPIN = 10, LEFT = 11, FRONT = 12;
    static final int CHANNELS = 13;

    /** Key times, key poses and the slope of every channel at each key. */
    static final class Clip {
        final float[] times;
        private final float[][] poses, slopes;

        private Clip(float[][] keys) {
            int count = keys.length;
            times = new float[count];
            poses = new float[count][];
            slopes = new float[count][CHANNELS];
            for (int i = 0; i < count; i++) {
                times[i] = keys[i][0];
                poses[i] = java.util.Arrays.copyOfRange(keys[i], 1, CHANNELS + 1);
            }
            for (int i = 1; i < count - 1; i++) for (int k = 0; k < CHANNELS; k++) {
                float before = times[i] - times[i - 1], after = times[i + 1] - times[i];
                float a = (poses[i][k] - poses[i - 1][k]) / before, b = (poses[i + 1][k] - poses[i][k]) / after;
                // Monotone cubic: never overshoots a key, and rests only where the direction changes.
                if (a * b > 0) slopes[i][k] = 3 * (before + after) / ((2 * after + before) / a + (after + 2 * before) / b);
            }
        }

        float length() { return times[times.length - 1]; }

        float[] at(float time) {
            int last = times.length - 1;
            if (time <= 0) return poses[0].clone();
            if (time >= times[last]) return poses[last].clone();
            int i = 0;
            while (time > times[i + 1]) i++;
            float span = times[i + 1] - times[i], t = (time - times[i]) / span, t2 = t * t, t3 = t2 * t;
            float[] result = new float[CHANNELS];
            for (int k = 0; k < CHANNELS; k++)
                result[k] = (2 * t3 - 3 * t2 + 1) * poses[i][k] + (t3 - 2 * t2 + t) * span * slopes[i][k]
                        + (3 * t2 - 2 * t3) * poses[i + 1][k] + (t3 - t2) * span * slopes[i + 1][k];
            return result;
        }
    }

    /** The clips of one knife. */
    record Set(float[] ready, float[] stab, Clip draw, Clip slash, Clip backhand, Clip... inspects) { }

    private static final Set[] SETS = new Set[KnifeType.values().length];

    static Set of(KnifeType type) {
        Set set = SETS[type.ordinal()];
        if (set == null) SETS[type.ordinal()] = set = create(type);
        return set;
    }

    private static Set create(KnifeType type) {
        float[] ready = switch (type) {
            case BUTTERFLY, SKELETON -> pose(.45f,-.30f,-.80f, 0,0, -30,-13,14);
            case KARAMBIT, TALON -> pose(.45f,-.31f,-.78f, 0,4, -26,-20,10);
            case M9_BAYONET, HUNTSMAN -> pose(.46f,-.31f,-.82f, 0,0, -32,-17,16);
            case FLIP -> pose(.45f,-.30f,-.80f, 0,0, -30,-8,14);
        };
        float[] stab = pose(.20f,-.17f,-1.04f, 14,-10, -46,-22,24);
        return switch (type) {
            case BUTTERFLY -> set(ready, stab, butterflyDraw(ready), butterflyInspect(ready), butterflyFlourish(ready));
            case KARAMBIT, TALON -> set(ready, stab, spinDraw(ready), clawInspect(ready));
            case SKELETON -> set(ready, stab, spinDraw(ready), ringInspect(ready));
            case FLIP -> set(ready, stab, foldDraw(ready), foldInspect(ready));
            case M9_BAYONET, HUNTSMAN -> set(ready, stab, fixedDraw(ready), tossInspect(ready));
        };
    }

    private static Set set(float[] ready, float[] stab, Clip draw, Clip... inspects) {
        return new Set(ready, stab, draw, slash(ready), backhand(ready), inspects);
    }

    private static float[] pose(float... values) { return java.util.Arrays.copyOf(values, CHANNELS); }

    private static float[] key(float time, float... values) {
        float[] key = new float[CHANNELS + 1];
        key[0] = time;
        // While it moves, the knife turns in front of the fist instead of inside it. The ready pose overrides this.
        key[1 + FRONT] = 1;
        System.arraycopy(values, 0, key, 1, values.length);
        return key;
    }

    /** The ready pose after a number of whole turns. */
    private static float[] rest(float time, float[] ready, int tilts, int rolls) {
        float[] key = key(time, ready);
        key[1 + TILT] += 360 * tilts;
        key[1 + ROLL] += 360 * rolls;
        return key;
    }

    private static Clip clip(float[]... keys) { return new Clip(keys); }

    // Columns: ticks, x, y, z, arm, forearm, turn, tilt, roll, blade, bite, spin, left hand.

    private static Clip butterflyDraw(float[] ready) {
        return clip(
                key(0,  .56f,-.66f,-.72f, -10, 20, -30,  70, 10, -180,-360),
                key(3,  .48f,-.38f,-.74f,   8, 14, -26,   0, 10, -165,-300),
                key(5,  .44f,-.27f,-.75f,  24,-14, -20, -80,  4,  -70,-160),
                key(7,  .43f,-.24f,-.75f,  28,-24, -18,-140,  0, -100,-230),
                key(9,  .44f,-.26f,-.76f,  20,-22, -20, -70,  4, -176,-350),
                key(11, .46f,-.31f,-.77f,   4,  4, -26,-118, 10, -120,-190),
                key(13, .46f,-.28f,-.78f,  -4, 10, -30, -66, 14,  -36, -50),
                key(15, .44f,-.28f,-.80f,   2,  4, -31, -10, 16,    0,  -6),
                rest(18, ready, 0, 0));
    }

    /** Raise, fold it shut, show both sides next to the other hand and open it again. */
    private static Clip butterflyInspect(float[] ready) {
        return clip(rest(0, ready, 0, 0),
                key(5,  .42f,-.24f,-.78f, 14,-10, -30, -58, 10,    0,   0, 0,.3f),
                key(8,  .38f,-.15f,-.75f, 34,-24, -20, -96,  2,  -50, -90, 0,.8f),
                key(11, .35f,-.11f,-.73f, 44,-30, -12, -70, -6, -110,-210, 0,1),
                key(14, .34f,-.11f,-.72f, 42,-26,  -8,-104, -8, -172,-330, 0,1),
                key(18, .32f,-.12f,-.70f, 34,-16,  -6, -92, -4, -180,-360, 0,1),
                key(30, .30f,-.13f,-.69f, 30,-10,   6, -86, 26, -180,-360, 0,1),
                key(37, .30f,-.12f,-.69f, 26, -6,  10, -66,160, -180,-360, 0,1),
                key(50, .30f,-.13f,-.69f, 22, -2,  -4, -58,188, -180,-360, 0,1),
                key(55, .34f,-.13f,-.71f, 34,-20, -14, -98, 90, -150,-300, 0,.7f),
                key(59, .38f,-.17f,-.74f, 30,-20, -22,-130, 30,  -60,-150, 0,.3f),
                key(63, .43f,-.25f,-.78f, 10, -4, -28, -62, 14,    0, -20),
                rest(69, ready, 0, 0));
    }

    /** The long run of openings, rollovers and spins from the reference. */
    private static Clip butterflyFlourish(float[] ready) {
        return clip(rest(0, ready, 0, 0),
                key(4,   .47f,-.36f,-.78f,  -8, 16, -32,  12, 20,    0,   0),
                key(8,   .42f,-.24f,-.76f,  20,-16, -20, -84,  6,  -80,-150),
                key(12,  .44f,-.28f,-.76f,   6, 10, -24, -46,  6, -176,-350),
                key(16,  .42f,-.24f,-.75f,  18,-12, -20,-112,  0,  -96,-240),
                key(20,  .45f,-.29f,-.76f,  -2, 14, -26, -40, 10,    0, -30),
                key(24,  .43f,-.23f,-.75f,  26,-22, -16,-128,  0,  -70,-110),
                key(28,  .44f,-.25f,-.75f,  12, -4, -22, -62,  4, -140,-300),
                key(33,  .41f,-.21f,-.74f,  -6, 22, -30,-128, 10, -180,-360),
                key(41,  .40f,-.21f,-.73f, -10, 26, -36,-146, 24, -180,-360),
                key(45,  .43f,-.29f,-.75f,  10,  4, -26, -92, 90, -172,-330),
                key(49,  .41f,-.21f,-.74f,  30,-24, -14, -34,176, -100,-230),
                key(53,  .39f,-.19f,-.73f,  -4, 20, -28,-112,184,  -10, -60),
                key(62,  .39f,-.20f,-.72f,  -8, 24, -34,-138,196,    0,   0),
                key(66,  .42f,-.26f,-.75f,  18,-10, -20, -78,186,  -40, -70),
                key(70,  .39f,-.17f,-.74f,  38,-28, -10, -26,176, -110,-220),
                key(74,  .39f,-.18f,-.74f,  32,-18, -12, -92,182, -180,-360),
                key(79,  .39f,-.15f,-.73f,  42,-32,  -6,-168,180, -120,-280),
                key(83,  .41f,-.18f,-.74f,  46,-34,  -8,-300,186,  -60,-150),
                key(87,  .40f,-.14f,-.74f,  44,-30, -10,-424,240,  -90,-200),
                key(91,  .42f,-.20f,-.75f,  30,-14, -18,-492,320, -150,-310),
                key(95,  .43f,-.29f,-.76f,   6, 10, -26,-452,366, -180,-360),
                key(99,  .41f,-.21f,-.75f,  28,-22, -16,-398,370, -110,-240),
                key(103, .42f,-.19f,-.75f,  34,-24, -16,-468,372,  -40,-120),
                key(108, .44f,-.27f,-.78f,   6,  2, -28,-392,374,    0, -16),
                rest(115, ready, -1, 1));
    }

    /** Comes up spinning around the index finger. */
    private static Clip spinDraw(float[] ready) {
        float end = ready[TILT];
        return clip(
                key(0,  .56f,-.66f,-.72f, -10, 18, -20, end + 800, 6, 0,0, 1),
                key(4,  .46f,-.34f,-.75f,   6, -2, -16, end + 560, 4, 0,0, 1),
                key(8,  .43f,-.25f,-.76f,  16,-12, -14, end + 290, 4, 0,0, 1),
                key(12, .44f,-.27f,-.77f,   8, -4, -20, end +  60, 8, 0,0,.7f),
                key(15, .46f,-.32f,-.78f,  -4,  8, -26, end -  10,12),
                rest(19, ready, 0, 0));
    }

    private static Clip clawInspect(float[] ready) {
        return clip(rest(0, ready, 0, 0),
                key(6,  .38f,-.18f,-.74f,  18,-16, -12, -26, 0),
                key(18, .34f,-.15f,-.71f,  14,-10,   8, -16, 6),
                key(26, .33f,-.14f,-.71f,  24,-18,   4, -30,168),
                key(40, .33f,-.15f,-.70f,  18,-10,  -8, -44,192),
                key(46, .37f,-.18f,-.73f,  22,-16, -10, -80,340, 0,0,.6f),
                key(50, .40f,-.19f,-.74f,  26,-20, -10,-250,362, 0,0, 1),
                key(55, .41f,-.17f,-.74f,  22,-14, -10,-540,362, 0,0, 1),
                key(60, .40f,-.19f,-.74f,  28,-22, -10,-840,362, 0,0, 1),
                key(65, .42f,-.20f,-.75f,  18,-10, -14,-1070,364, 0,0,.8f),
                key(69, .46f,-.30f,-.78f,  -2,  8, -24,-1130,368),
                rest(75, ready, -3, 1));
    }

    private static Clip ringInspect(float[] ready) {
        return clip(rest(0, ready, 0, 0),
                key(6,  .40f,-.20f,-.75f,  16,-12, -14, -60, 4, 0,0,.4f),
                key(10, .39f,-.18f,-.74f,  22,-16, -10,-230, 2, 0,0, 1),
                key(15, .39f,-.16f,-.74f,  18,-10, -10,-520, 0, 0,0, 1),
                key(19, .36f,-.16f,-.73f,  14, -6,  -2,-700, 0, 0,0,.5f),
                key(24, .33f,-.15f,-.71f,  14, -8,   6,-738, 6),
                key(36, .32f,-.14f,-.70f,  18,-12,  10,-730,20),
                key(43, .32f,-.14f,-.70f,  26,-18,   2,-742,170),
                key(56, .33f,-.15f,-.71f,  20,-10, -10,-752,194),
                key(62, .38f,-.18f,-.74f,  24,-16, -14,-880,320, 0,0, 1),
                key(67, .42f,-.23f,-.76f,  14, -6, -20,-1060,366, 0,0,.5f),
                rest(74, ready, -3, 1));
    }

    private static Clip foldDraw(float[] ready) {
        return clip(
                key(0,  .56f,-.64f,-.72f, -8, 18, -26,  30, 10, -180),
                key(5,  .46f,-.32f,-.76f,  4,  4, -20, -34,  6, -180),
                key(7,  .45f,-.28f,-.76f, 14, -8, -18, -64,  4, -160),
                key(10, .44f,-.27f,-.77f, -4, 10, -26,   4, 12,  -10),
                key(12, .46f,-.32f,-.79f, -3,  6, -30,  -8, 16),
                rest(16, ready, 0, 0));
    }

    private static Clip foldInspect(float[] ready) {
        return clip(rest(0, ready, 0, 0),
                key(6,  .38f,-.18f,-.75f, 16,-12, -10, -22,  0),
                key(18, .33f,-.15f,-.71f, 12, -8,   8, -12,  8),
                key(25, .33f,-.14f,-.71f, 24,-18,   2, -30,170),
                key(37, .33f,-.15f,-.71f, 18,-10,  -8, -20,192),
                key(43, .36f,-.17f,-.73f, 20,-14, -10, -60,340),
                key(47, .38f,-.18f,-.74f, 26,-20, -12, -84,362, -120),
                key(50, .38f,-.18f,-.74f, 14, -4, -14, -56,364, -180),
                key(56, .37f,-.18f,-.73f, 12, -4, -12, -62,364, -180),
                key(59, .38f,-.17f,-.74f, 24,-18, -14, -92,364, -130),
                key(62, .41f,-.21f,-.76f, -4, 12, -24,   2,370,   -6),
                key(65, .45f,-.30f,-.79f, -3,  6, -30,  -6,375),
                rest(70, ready, 0, 1));
    }

    private static Clip fixedDraw(float[] ready) {
        return clip(
                key(0,  .58f,-.68f,-.70f, -14, 24, -14, 46,-20),
                key(5,  .47f,-.32f,-.76f,   6, -4, -20,-52, -4),
                key(9,  .43f,-.25f,-.78f,  10,-10, -26,-62, 10),
                key(12, .46f,-.32f,-.82f,  -3,  4, -34,-16, 20),
                rest(16, ready, 0, 0));
    }

    /** Look along both sides, then flip the knife once in the air and catch it. */
    private static Clip tossInspect(float[] ready) {
        return clip(rest(0, ready, 0, 0),
                key(7,  .38f,-.22f,-.76f, 14,-10, -12, -62,  0, 0,0,0,.2f),
                key(12, .34f,-.20f,-.73f, 12, -8,   0, -74,  0, 0,0,0,.8f),
                key(24, .33f,-.19f,-.72f,  8, -4,  16, -66, 10, 0,0,0,1),
                key(31, .33f,-.19f,-.72f, 20,-14,  -2, -80,166, 0,0,0,1),
                key(43, .33f,-.20f,-.72f, 14, -8, -14, -70,196, 0,0,0,.9f),
                key(49, .38f,-.25f,-.75f, 10, -4, -16, -52,340, 0,0,0,.2f),
                key(53, .40f,-.16f,-.76f, 22,-16, -16,-150,362, 0,0,.7f),
                key(57, .41f,-.13f,-.76f, 20,-14, -16,-310,362, 0,0,1),
                key(61, .43f,-.24f,-.77f,  4,  4, -22,-430,366, 0,0,.2f),
                key(64, .46f,-.33f,-.81f, -4,  6, -32,-376,374),
                rest(70, ready, -1, 1));
    }

    /** Across the view from the right. The hit lands within the first two ticks. */
    private static Clip slash(float[] ready) {
        return clip(rest(0, ready, 0, 0),
                key(.8f, .44f,-.10f,-.82f,  2, 12, -20,-64, 24),
                key(2.2f,.08f,-.12f,-.98f, 30,-22, -34,-24, 40),
                key(3.6f,-.20f,-.21f,-.90f,48,-30, -10, 14, 34),
                key(5.6f,-.10f,-.40f,-.84f,36,-14, -10, 20, 28),
                key(8,   .30f,-.42f,-.80f, 10,  4, -26,-10, 18),
                rest(11, ready, 0, 0));
    }

    /** The return stroke of a combo, starting where the slash ends. */
    private static Clip backhand(float[] ready) {
        return clip(
                key(0,  -.18f,-.28f,-.88f, 48,-28,   6, -8,-20),
                key(.8f,-.12f,-.18f,-.92f, 40,-24,   0,-30,-60),
                key(2.4f,.26f,-.12f,-.98f, 10, -4, -56,-34,-70),
                key(4,   .56f,-.18f,-.86f,-12, 16, -84,-44,-50),
                key(6,   .60f,-.36f,-.78f,-12, 14, -70,-34,-10),
                rest(10, ready, 0, 0));
    }

    static float[] blend(float[] from, float[] to, float t) {
        t = smooth(t);
        float[] result = new float[CHANNELS];
        for (int i = 0; i < CHANNELS; i++) result[i] = from[i] + (to[i] - from[i]) * t;
        return result;
    }

    /** The same orientation expressed with the turns closest to another pose, so a blend never unwinds spins. */
    static float[] near(float[] pose, float[] target) {
        float[] result = pose.clone();
        for (int i : new int[]{TURN, TILT, ROLL})
            result[i] = target[i] + (float)Math.IEEEremainder(pose[i] - target[i], 360);
        return result;
    }

    static float smooth(float t) {
        t = Math.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private KnifeMotion() { }
}
