package dev.vibe.fabric.screen;

/** Time-based display tracks. The wallet commits the real result before any track starts. */
final class CasinoMotion {
    private CasinoMotion() { }
    private static final int[] WHEEL = {0,32,15,19,4,21,2,25,17,34,6,27,13,36,11,30,8,23,10,
            5,24,16,33,1,20,14,31,9,22,18,29,7,28,12,35,3,26};
    static final int ROULETTE_MS = 2600;
    static final int CASE_MS = 1800;
    static final int KNIFE_MS = 4200;
    static final int KNIFE_STOP = 34;
    static int distance(int reel) { return 12+reel*2; }
    static int stop(int reel) { return 1140+reel*235; }

    /** Motion in reel cells, with an ease-in and a short spring at the detent. */
    static double remaining(int reel, long millis) {
        long start = 42L*reel, end = stop(reel)-150;
        if (millis <= start) return distance(reel);
        if (millis >= stop(reel)) return 0;
        if (millis >= end) {
            double t = (millis-end)/150.0;
            return -.1*Math.sin(t*Math.PI)*(1-t);
        }
        double t = (double)(millis-start)/(end-start);
        return distance(reel)*(1-t*t*(3-2*t));
    }

    static double easeOut(long elapsed, int duration) {
        double remaining = 1-Math.clamp((double)elapsed/duration,0,1);
        return 1-remaining*remaining*remaining;
    }

    /** Which tile of the Knife Case reel is under the marker. It always stops inside the winning one. */
    static double knife(long millis, double rest) {
        double left = 1-Math.clamp((double)millis/KNIFE_MS,0,1);
        return 3+(KNIFE_STOP-3+rest)*(1-left*left*left*left);
    }

    static int pocket(int index) { return WHEEL[Math.floorMod(index,WHEEL.length)]; }

    static double ball(int number, long millis) {
        int position = 0;
        while (position < WHEEL.length && WHEEL[position] != number) position++;
        if (position == WHEEL.length) throw new IllegalArgumentException("Invalid pocket");
        return (3*WHEEL.length + position)*easeOut(millis,ROULETTE_MS);
    }
}
