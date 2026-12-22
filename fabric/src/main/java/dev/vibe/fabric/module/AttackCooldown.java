package dev.vibe.fabric.module;

/** Estimates attack charge using completed server ticks since the last reset. */
final class AttackCooldown {
    private long resetAt;

    void reset(long now) { resetAt = now; }

    private double ticks(long now, double tps) {
        return Math.max(0, now - resetAt) * rate(tps) / 1000.0;
    }

    double progress(long now, double tps, double weaponDelay) {
        return (Math.floor(ticks(now, tps)) + .5) / weaponDelay;
    }

    boolean ready(long now, double tps, double weaponDelay, double minimum) {
        return progress(now, tps, weaponDelay) >= Math.max(.75, minimum);
    }

    double millisUntilReady(long now, double tps, double weaponDelay, double minimum) {
        double remaining = Math.ceil(Math.max(.75, minimum) * weaponDelay - .5) - ticks(now, tps);
        return Math.max(0, remaining) * 1000.0 / rate(tps);
    }

    private static double rate(double tps) { return Double.isFinite(tps) && tps > 0 ? tps : 20; }
}
