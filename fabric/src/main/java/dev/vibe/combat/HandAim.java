package dev.vibe.combat;

import java.util.ArrayDeque;
import java.util.Random;

/** Moves the view like a hand on a mouse: it reacts, turns along a curve, lands a little off and then follows the target. */
public final class HandAim {
    /** The eyes, the hitbox of the target and how far the target moved in the last tick. */
    public record Scene(double x, double y, double z, double minX, double minY, double minZ, double maxX, double maxY, double maxZ,
                        double moveX, double moveY, double moveZ, boolean airborne) { }
    public interface Sight { boolean clear(double x, double y, double z); }
    public record Look(double yaw, double pitch) { }

    /** One movement of the hand towards a goal that may itself move. */
    public static final class Turn {
        /** How much of the speed comes from the curve, the rest is an even movement. */
        private static final double SHAPED = .6;
        private double fromYaw, fromPitch;
        private double pushYaw, pushPitch;
        private final HandCurve yaw, pitch, yawMix, pitchMix;
        private final double yawBlend, pitchBlend;
        private final boolean yawMirror, pitchMirror, pitchMixMirror;
        public final double duration;
        private final double bend;
        private double missYaw, missPitch, unwrapped;
        private boolean overshot;
        private double elapsed;

        private Turn(HandProfile profile, Random random, int order, double fromYaw, double fromPitch, double goalYaw, double duration) {
            this.fromYaw = fromYaw;
            this.fromPitch = fromPitch;
            this.duration = duration;
            unwrapped = fromYaw + wrap(goalYaw - fromYaw);
            var shape = profile.shape();
            int count = shape.curves().size();
            int first = shape.choice().equals("In Order") ? Math.floorMod(order, count) : random.nextInt(count);
            int second = count == 1 ? 0 : (first + 1 + random.nextInt(count - 1)) % count;
            yaw = shape.curves().get(first);
            yawMix = shape.curves().get(second);
            yawBlend = shape.choice().equals("Blend") ? random.nextDouble() : 0;
            yawMirror = random.nextDouble() < shape.mirror();
            double share = .3 + .4 * random.nextDouble();
            switch (shape.pitch()) {
                case "Opposite" -> { pitch = pitchMix = yaw; pitchMirror = pitchMixMirror = !yawMirror; pitchBlend = 0; }
                case "Opposite Mix" -> { pitch = pitchMix = yaw; pitchMirror = yawMirror; pitchMixMirror = !yawMirror; pitchBlend = share; }
                case "Random" -> { pitch = pitchMix = yawMix; pitchMirror = pitchMixMirror = yawMirror; pitchBlend = 0; }
                default -> { pitch = yaw; pitchMix = yawMix; pitchMirror = pitchMixMirror = yawMirror; pitchBlend = yawBlend; }
            }
            double side = switch (shape.side()) { case "Left" -> -1; case "Right" -> 1; default -> random.nextBoolean() ? 1 : -1; };
            bend = shape.bend() * .35 * side * (.6 + .4 * random.nextDouble());
        }

        private static double at(HandCurve curve, boolean mirror, double t) {
            return t * (1 - SHAPED) + (mirror ? 1 - curve.at(1 - t) : curve.at(t)) * SHAPED;
        }

        public Look at(double time, double goalYaw, double goalPitch) {
            double real = Math.clamp(time / duration, 0, 1);
            // A hand gets going and comes to rest gently, the curves only shift the speed in between.
            double t = real * real * (3 - 2 * real), rest = time * (1 - real) * (1 - real);
            unwrapped += wrap(goalYaw - unwrapped);
            double x = unwrapped + missYaw - fromYaw, y = goalPitch + missPitch - fromPitch;
            double yawShare = at(yaw, yawMirror, t) * (1 - yawBlend) + at(yawMix, yawMirror, t) * yawBlend;
            double pitchShare = at(pitch, pitchMirror, t) * (1 - pitchBlend) + at(pitchMix, pitchMixMirror, t) * pitchBlend;
            double arc = bend * Math.sin(Math.PI * t);
            return new Look(fromYaw + x * yawShare - y * arc + pushYaw * rest, fromPitch + y * pitchShare + x * arc + pushPitch * rest);
        }

        /** The hand keeps following the target while it corrects. */
        private void carry(double yaw, double pitch) {
            fromYaw += yaw;
            fromPitch += pitch;
        }

        public double remaining() { return Math.max(0, duration - elapsed); }
    }

    private static final double GLIDE = 150;
    private final Random random;
    private final ArrayDeque<double[]> motion = new ArrayDeque<>();
    private Object target;
    private double yaw, pitch, outYaw, outPitch;
    private double anchorYaw, anchorPitch;
    private double spreadX, spreadY, spreadZ, nextX, nextY, nextZ, holdLeft;
    private double moveX, moveY, moveZ, speedYaw, speedPitch;
    private double waiting, outside, reaction;
    private boolean tracking;
    private Turn turn;
    private int turns;
    private double slipYaw, slipPitch, slipTime, slipLeft;
    private double wander, wanderYaw, wanderPitch, calm = 1, strength;
    private double earlyClick = -1;
    private Look goal;

    public HandAim(Random random) { this.random = random; }

    public void reset(double yaw, double pitch) {
        this.yaw = outYaw = yaw;
        this.pitch = outPitch = pitch;
        target = null;
        turn = null;
        slipLeft = strength = 0;
        calm = 1;
        earlyClick = -1;
    }

    public double yaw() { return outYaw; }
    public double pitch() { return outPitch; }

    /** True once when a click should come before the crosshair has arrived. */
    public boolean takeEarlyClick() {
        if (earlyClick < 0 || turn == null || turn.remaining() > earlyClick) return false;
        earlyClick = -1;
        return true;
    }

    /** A first turn towards a target, with the error and overshoot of the profile. */
    public static Turn plan(HandProfile profile, Random random, int order, Look from, Look to, double halfYaw, double halfPitch,
                            double edgeYaw, double edgePitch, double step) {
        double x = wrap(to.yaw - from.yaw), y = to.pitch - from.pitch, angle = Math.hypot(x, y);
        var mouse = profile.mouse();
        var turn = new Turn(profile, random, order, from.yaw, from.pitch, to.yaw, mouse.milliseconds(angle, step, mouse.speed().pick(random)));
        double error = mouse.error() * angle * .05;
        turn.missYaw = gauss(random) * error;
        turn.missPitch = gauss(random) * error * .6;
        var over = profile.overshoot();
        if (angle > 0 && angle >= over.minAngle() && random.nextDouble() < over.chance()) {
            // The share of the hitbox that lies in the direction of the turn.
            double across = 2 * Math.min(halfYaw / Math.max(1e-6, Math.abs(x / angle)), halfPitch / Math.max(1e-6, Math.abs(y / angle)));
            double amount = over.amount().pick(random) * across;
            turn.missYaw += x / angle * amount;
            turn.missPitch += y / angle * amount;
            turn.overshot = true;
            if (over.stayOnHitbox()) {
                turn.missYaw = stay(turn.missYaw, edgeYaw, halfYaw);
                turn.missPitch = stay(turn.missPitch, edgePitch, halfPitch);
            }
        }
        return turn;
    }

    /** @param edge where the goal lies, measured from the middle of the hitbox */
    private static double stay(double miss, double edge, double half) {
        double limit = Math.max(Math.abs(edge), half * .9);
        return Math.clamp(edge + miss, -limit, limit) - edge;
    }

    /** @param step the smallest turn in degrees
     *  @param hitSoon an attack is about to happen, so the hand calms down */
    public void advance(HandProfile profile, Object next, Scene s, Sight sight, double step, double millis, boolean hitSoon) {
        var point = profile.point();
        var track = profile.tracking();
        double middleX = (s.minX + s.maxX) / 2, middleY = (s.minY + s.maxY) / 2, middleZ = (s.minZ + s.maxZ) / 2;
        double halfX = (s.maxX - s.minX) / 2, halfY = (s.maxY - s.minY) / 2, halfZ = (s.maxZ - s.minZ) / 2;
        double flat = Math.max(.4, Math.hypot(middleX - s.x, middleZ - s.z));
        double halfYaw = Math.toDegrees(Math.atan(Math.max(halfX, halfZ) / flat)), halfPitch = Math.toDegrees(Math.atan(halfY / flat));

        Look anchor = look(s, middleX, middleY, middleZ, yaw, pitch);
        boolean fresh = next != target || goal == null;
        holdLeft -= millis;
        if (fresh || holdLeft <= 0) {
            nextX = 2 * random.nextDouble() - 1;
            nextY = 2 * random.nextDouble() - 1;
            nextZ = 2 * random.nextDouble() - 1;
            holdLeft = point.hold().pick(random);
        }
        // The spot and the lead glide, so that the hand never has to jump.
        double glide = fresh ? 1 : 1 - Math.exp(-millis / GLIDE);
        spreadX += (nextX - spreadX) * glide;
        spreadY += (nextY - spreadY) * glide;
        spreadZ += (nextZ - spreadZ) * glide;
        moveX += (s.moveX - moveX) * glide;
        moveY += (s.moveY - moveY) * glide;
        moveZ += (s.moveZ - moveZ) * glide;
        goal = goal(point, s, sight, middleX, middleY, middleZ, halfX, halfY, halfZ);
        if (fresh) {
            target = next;
            motion.clear();
            anchorYaw = anchor.yaw;
            anchorPitch = anchor.pitch;
            turn = null;
            tracking = false;
            outside = 0;
            waiting = track.reaction().pick(random);
            reaction = track.reaction().pick(random);
            wanderYaw = random.nextDouble() * 2 * Math.PI;
            wanderPitch = random.nextDouble() * 2 * Math.PI;
            yaw = outYaw;
            pitch = outPitch;
            strength = slipLeft = speedYaw = speedPitch = 0;
            var hand = profile.hand();
            earlyClick = random.nextDouble() < hand.earlyClick() ? hand.earlyClickTime().pick(random) : -1;
        }
        double movedYaw = wrap(anchor.yaw - anchorYaw), movedPitch = anchor.pitch - anchorPitch;
        anchorYaw = anchor.yaw;
        anchorPitch = anchor.pitch;
        double[] seen = delayed(movedYaw, movedPitch, track.followDelay() / millis);
        double followYaw = seen[0] * track.follow(), followPitch = seen[1] * track.follow() * (s.airborne ? 1 - track.jumpCalm() : 1);
        double startYaw = yaw, startPitch = pitch;

        if (!tracking && turn == null) {
            waiting -= millis;
            if (waiting < 0) {
                turn = plan(profile, random, turns++, new Look(yaw, pitch), goal, halfYaw, halfPitch,
                        wrap(goal.yaw - anchor.yaw), goal.pitch - anchor.pitch, step);
                turn.elapsed = -waiting - millis;
            }
        }
        if (turn != null) {
            turn.elapsed += millis;
            if (tracking) turn.carry(followYaw, followPitch);
            Look now = turn.at(turn.elapsed, goal.yaw, goal.pitch);
            yaw = now.yaw;
            pitch = now.pitch;
            if (turn.elapsed >= turn.duration) {
                boolean back = turn.overshot;
                turn = back ? correction(profile, profile.overshoot().back().pick(random)) : null;
                tracking = true;
                outside = 0;
            }
        } else if (tracking) {
            yaw += followYaw;
            pitch += followPitch;
            double awayYaw = wrap(goal.yaw - yaw), awayPitch = goal.pitch - pitch;
            if (Math.max(Math.abs(awayYaw) / halfYaw, Math.abs(awayPitch) / halfPitch) > track.freeZone() + .02) {
                outside += millis;
                if (outside >= reaction) {
                    double angle = Math.hypot(awayYaw, awayPitch);
                    double time = track.correction().pick(random);
                    // A target that is far away by now needs a whole turn.
                    if (angle > 20) time = Math.max(time, profile.mouse().milliseconds(angle, step, profile.mouse().speed().pick(random)));
                    turn = correction(profile, time);
                    turn.pushYaw = speedYaw;
                    turn.pushPitch = speedPitch;
                    outside = 0;
                    reaction = track.reaction().pick(random);
                }
            } else outside = 0;
            double pull = 1 - Math.pow(1 - track.magnet() * .5, millis / 50);
            yaw += awayYaw * pull;
            pitch += awayPitch * pull;
        }
        speedYaw = (wrap(yaw - startYaw) - (tracking ? followYaw : 0)) / millis;
        speedPitch = (pitch - startPitch - (tracking ? followPitch : 0)) / millis;
        unsteady(profile, halfYaw, halfPitch, millis, hitSoon);
    }

    private Turn correction(HandProfile profile, double time) {
        return new Turn(profile, random, turns++, yaw, pitch, goal.yaw, Math.max(1, time));
    }

    private Look goal(HandProfile.Point p, Scene s, Sight sight, double middleX, double middleY, double middleZ,
                      double halfX, double halfY, double halfZ) {
        double inner = 1 - Math.min(.95, p.margin());
        double rangeX = halfX * inner, rangeY = halfY * inner, rangeZ = halfZ * inner;
        double centerY = Math.clamp(s.minY + 2 * halfY * p.height(), middleY - rangeY, middleY + rangeY);
        double total = p.best() + p.nearest() + p.center();
        double x = middleX, y = centerY, z = middleZ;
        if (total > 0) {
            double distance = Math.sqrt(square(middleX - s.x) + square(middleY - s.y) + square(middleZ - s.z));
            double turnYaw = Math.toRadians(outYaw), turnPitch = Math.toRadians(outPitch);
            // Best needs the least turning, Nearest lies closest to the eyes.
            double bestX = s.x - Math.sin(turnYaw) * Math.cos(turnPitch) * distance;
            double bestY = s.y - Math.sin(turnPitch) * distance;
            double bestZ = s.z + Math.cos(turnYaw) * Math.cos(turnPitch) * distance;
            x = (p.best() * inside(bestX, middleX, rangeX) + p.nearest() * inside(s.x, middleX, rangeX) + p.center() * middleX) / total;
            y = (p.best() * inside(bestY, middleY, rangeY) + p.nearest() * inside(s.y, middleY, rangeY) + p.center() * centerY) / total;
            z = (p.best() * inside(bestZ, middleZ, rangeZ) + p.nearest() * inside(s.z, middleZ, rangeZ) + p.center() * middleZ) / total;
        }
        x = inside(x + spreadX * p.spread() * rangeX + moveX * p.lead() * 2, middleX, rangeX);
        y = inside(y + spreadY * p.spread() * rangeY + moveY * p.lead() * 2, middleY, rangeY);
        z = inside(z + spreadZ * p.spread() * rangeZ + moveZ * p.lead() * 2, middleZ, rangeZ);
        if (!sight.clear(x, y, z)) {
            x = middleX;
            y = s.minY + 2 * halfY * .6;
            z = middleZ;
        }
        return look(s, x, y, z, yaw, pitch);
    }

    /** Small movements that lie on top of the aim: slips, drifting and trembling. */
    private void unsteady(HandProfile profile, double halfYaw, double halfPitch, double millis, boolean hitSoon) {
        var track = profile.tracking();
        var hand = profile.hand();
        calm += ((hitSoon ? 1 - track.hitFocus() : 1) - calm) * .4;
        strength = Math.min(1, strength + (tracking ? .2 : .05) * millis / 50);
        if (slipLeft > 0) slipLeft -= millis;
        else if (tracking && random.nextDouble() < (1 - track.accuracy()) * .06 * calm * millis / 50) {
            double direction = random.nextDouble() * 2 * Math.PI, distance = track.slipDistance().pick(random), time = Math.max(1, track.slipTime().pick(random));
            // There is no time to get far in a short slip.
            distance *= Math.min(1, time / 400);
            slipYaw = Math.cos(direction) * distance * halfYaw;
            slipPitch = Math.sin(direction) * distance * halfPitch;
            slipTime = slipLeft = time;
        }
        double slip = slipLeft <= 0 ? 0 : square(Math.sin(Math.PI * slipLeft / slipTime));
        wander += millis / 1000 * 2 * Math.PI * (.05 + .5 * hand.wanderSpeed());
        double drift = hand.wander() * .4, shake = hand.shake() * .06;
        double x = slipYaw * slip + halfYaw * drift * wave(wander, wanderYaw) + gauss(random) * shake;
        double y = slipPitch * slip + halfPitch * drift * .6 * wave(wander * .83, wanderPitch) + gauss(random) * shake;
        outYaw = yaw + x * calm * strength;
        outPitch = Math.clamp(pitch + y * calm * strength, -90, 90);
    }

    private double[] delayed(double movedYaw, double movedPitch, double ticks) {
        motion.addFirst(new double[]{movedYaw, movedPitch});
        int whole = (int)ticks;
        double part = ticks - whole;
        while (motion.size() > whole + 2) motion.removeLast();
        double[] result = new double[2];
        int i = 0;
        for (double[] moved : motion) {
            double share = i == whole ? 1 - part : i == whole + 1 ? part : 0;
            result[0] += moved[0] * share;
            result[1] += moved[1] * share;
            i++;
        }
        return result;
    }

    private static Look look(Scene s, double x, double y, double z, double yaw, double pitch) {
        double dx = x - s.x, dy = y - s.y, dz = z - s.z, flat = Math.hypot(dx, dz);
        // Standing inside the target leaves no direction to turn to.
        if (flat < 1e-3) return new Look(yaw, pitch);
        return new Look(Math.toDegrees(Math.atan2(dz, dx)) - 90, -Math.toDegrees(Math.atan2(dy, flat)));
    }

    private static double inside(double value, double middle, double range) { return Math.clamp(value, middle - range, middle + range); }
    private static double wave(double time, double phase) { return (Math.sin(time + phase) + .35 * Math.sin(1.7 * time + 2 * phase)) / 1.35; }
    private static double gauss(Random random) { return Math.clamp(random.nextGaussian(), -2, 2); }
    private static double square(double value) { return value * value; }
    private static double wrap(double degrees) {
        degrees %= 360;
        return degrees >= 180 ? degrees - 360 : degrees < -180 ? degrees + 360 : degrees;
    }
}
