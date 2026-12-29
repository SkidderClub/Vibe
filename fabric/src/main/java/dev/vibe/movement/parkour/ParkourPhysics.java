package dev.vibe.movement.parkour;

import net.minecraft.util.Mth;

/** Minecraft 26.4's walking, jumping and climbing for one player tick, without a level or an entity. */
public final class ParkourPhysics {
    private static final double EPS = 1e-7, HALF = .3f, HEIGHT = 1.8f;
    private static final float RAD = (float)(Math.PI / 180), STEP = .6f;

    private final ParkourWorld world;
    private final float walkSpeed, sprintSpeed, jumpPower, turn;
    private final double gravity;
    private double[] boxes = new double[6 * 64];
    private int count;
    private double mx, my, mz;
    /** What the water around the player does: how deep they stand in it, whether it covers their eyes, and its push. */
    private double depth, flowX, flowY, flowZ;
    private boolean under;

    public ParkourPhysics(ParkourWorld world) { this(world, .1f, .42f, .08, 180); }

    /** The speed is the one without sprinting; the jump power already includes Jump Boost. Turn is degrees per tick. */
    public ParkourPhysics(ParkourWorld world, float walkSpeed, float jumpPower, double gravity, float turn) {
        this.world = world;
        this.walkSpeed = walkSpeed;
        this.sprintSpeed = (float)((double)walkSpeed * (1 + (double).3f));
        this.jumpPower = jumpPower;
        this.gravity = gravity;
        this.turn = turn;
    }

    /** Another one for the same world, for use on another thread. */
    ParkourPhysics copy() { return new ParkourPhysics(world, walkSpeed, jumpPower, gravity, turn); }

    public ParkourWorld world() { return world; }
    boolean turnsSlowly() { return turn < 90; }

    /** Finds the block below a player that stands still. */
    void settle(ParkourState s) {
        mx = mz = 0;
        support(s);
        water(s);
        s.wet = depth > 0;
    }

    /** Moves the state one tick on. False means the player touched something that ends the run. */
    public boolean tick(ParkourState s, ParkourInput input) {
        if (s.jumpDelay > 0) s.jumpDelay--;
        if (s.wet) {
            water(s);
            // The player would start to swim and lie flat, which needs another set of rules.
            if (under && s.sprinting) return false;
            double push = Math.sqrt(flowX * flowX + flowY * flowY + flowZ * flowZ), px = s.vx + flowX, pz = s.vz + flowZ;
            double more = px * px + pz * pz < 9e-6 && push > 1e-5 && push < .0045 ? .0045 / push : 1;
            s.vx += flowX * more; s.vy += flowY * more; s.vz += flowZ * more;
        }
        if (input.forward()) s.sprinting = true;
        if (!input.forward() || s.blocked || s.wet) s.sprinting = false;
        if (s.vx * s.vx + s.vz * s.vz < 9e-6) { s.vx = 0; s.vz = 0; }
        if (Math.abs(s.vy) < .003) s.vy = 0;
        if (input.forward()) s.yaw = turn >= 180 ? input.yaw() : s.yaw + Math.clamp(Mth.wrapDegrees(input.yaw() - s.yaw), -turn, turn);
        float sin = Mth.sin(s.yaw * RAD), cos = Mth.cos(s.yaw * RAD);
        if (!input.jump()) s.jumpDelay = 0;
        else if (s.wet && (!s.ground || depth > .4)) s.vy += .04f;
        else if (s.ground && s.jumpDelay == 0) {
            float factor = cell(s.x, s.y, s.z).jump();
            if (factor == 1) factor = below(s, .500001f).jump();
            s.vy = Math.max(jumpPower * factor, s.vy);
            if (s.sprinting) { s.vx += -sin * .2; s.vz += cos * .2; }
            s.jumpDelay = 10;
        }
        if (s.wet) return swim(s, input, sin, cos);
        float friction = s.ground ? below(s, .500001f).friction() : 1;
        if (input.forward()) {
            float speed = s.sprinting ? sprintSpeed : walkSpeed;
            float accel = !s.ground ? s.sprinting ? .025999999f : .02f
                    : friction > .6 ? speed * (.21600002f / (friction * friction * friction)) : speed;
            double push = (double).98f * accel;
            s.vx -= push * sin;
            s.vz += push * cos;
        }
        if (cell(s.x, s.y, s.z).climbable()) {
            s.vx = Math.clamp(s.vx, -.15f, .15f);
            s.vz = Math.clamp(s.vz, -.15f, .15f);
            s.vy = Math.max(s.vy, -.15f);
        }
        double wantX = s.vx, wantY = s.vy, wantZ = s.vz;
        collide(s, wantX, wantY, wantZ);
        if (mx * mx + my * my + mz * mz > EPS
                || wantX * wantX + wantY * wantY + wantZ * wantZ - (mx * mx + my * my + mz * mz) < EPS) {
            s.x += mx; s.y += my; s.z += mz;
        }
        boolean hitX = Math.abs(wantX - mx) >= 1e-5f, hitZ = Math.abs(wantZ - mz) >= 1e-5f, hitY = wantY != my;
        s.ground = hitY && wantY < 0;
        support(s);
        s.blocked = (hitX || hitZ) && !glancing(input, sin, cos);
        if (hitX) s.vx = 0;
        if (hitZ) s.vz = 0;
        if (hitY) {
            float bounce = s.ground && -s.vy > gravity ? below(s, .2f).bounce() : 0;
            if (bounce > 0) {
                double part = my / s.vy;
                s.vy = (part * gravity - s.vy) * (1 + part * ((double).98f - 1)) * bounce;
            } else s.vy = 0;
        }
        float slow = cell(s.x, s.y, s.z).speed();
        if (slow == 1) slow = below(s, .500001f).speed();
        s.vx *= slow;
        s.vz *= slow;
        if ((hitX || hitZ || input.jump()) && cell(s.x, s.y, s.z).climbable()) s.vy = .2;
        s.vy = (s.vy - gravity) * .98f;
        float drag = friction * .91f;
        s.vx *= drag;
        s.vz *= drag;
        if (s.ground && below(s, .2f).slowsSteps()) {
            double fall = Math.abs(s.vy);
            if (fall < .1) { s.vx *= .4 + fall * .2; s.vz *= .4 + fall * .2; }
        }
        return end(s);
    }

    private boolean end(ParkourState s) {
        if (world.wet()) { water(s); s.wet = depth > 0; }
        return !world.touches() || inside(s);
    }

    /** One tick in water, after the keys. The player never swims in it, only wades and floats up. */
    private boolean swim(ParkourState s, ParkourInput input, float sin, float cos) {
        boolean falling = s.vy <= 0;
        double old = s.y;
        if (input.forward()) {
            double push = (double).98f * .02f;
            s.vx -= push * sin;
            s.vz += push * cos;
        }
        double wantX = s.vx, wantY = s.vy, wantZ = s.vz;
        collide(s, wantX, wantY, wantZ);
        if (mx * mx + my * my + mz * mz > EPS
                || wantX * wantX + wantY * wantY + wantZ * wantZ - (mx * mx + my * my + mz * mz) < EPS) {
            s.x += mx; s.y += my; s.z += mz;
        }
        boolean hitX = Math.abs(wantX - mx) >= 1e-5f, hitZ = Math.abs(wantZ - mz) >= 1e-5f, hitY = wantY != my;
        s.ground = hitY && wantY < 0;
        support(s);
        s.blocked = (hitX || hitZ) && !glancing(input, sin, cos);
        if (hitX) s.vx = 0;
        if (hitZ) s.vz = 0;
        if (hitY) s.vy = 0;
        float slow = cell(s.x, s.y, s.z).speed();
        if (slow == 1) slow = below(s, .500001f).speed();
        s.vx *= slow;
        s.vz *= slow;
        if ((hitX || hitZ) && cell(s.x, s.y, s.z).climbable()) s.vy = .2;
        s.vx *= .8f;
        s.vy *= .8f;
        s.vz *= .8f;
        s.vy = falling && Math.abs(s.vy - .005) >= .003 && Math.abs(s.vy - gravity / 16) < .003 ? -.003 : s.vy - gravity / 16;
        if ((hitX || hitZ) && input.jump() && free(s.x + s.vx, old + s.vy + .6f, s.z + s.vz)) s.vy = .3f;
        return end(s);
    }

    /** Whether a player fits here without touching a block or water. */
    private boolean free(double x, double y, double z) {
        for (int by = Mth.floor(y) - 1; by <= Mth.floor(y + HEIGHT); by++) for (int bx = Mth.floor(x - HALF); bx <= Mth.floor(x + HALF); bx++)
            for (int bz = Mth.floor(z - HALF); bz <= Mth.floor(z + HALF); bz++) {
                ParkourCell cell = world.get(bx, by, bz);
                if (cell.water() != null && by >= Mth.floor(y)) return false;
                double[] b = cell.boxes();
                for (int i = 0; i < b.length; i += 6)
                    if (bx + b[i] < x + HALF - EPS && bx + b[i + 3] > x - HALF + EPS && by + b[i + 1] < y + HEIGHT - EPS && by + b[i + 4] > y + EPS
                            && bz + b[i + 2] < z + HALF - EPS && bz + b[i + 5] > z - HALF + EPS) return false;
            }
        return true;
    }

    private void water(ParkourState s) {
        depth = flowX = flowY = flowZ = 0;
        under = false;
        double in = .001, low = s.y + in, eye = s.y + 1.62;
        int count = 0, cx = Mth.floor(s.x), cz = Mth.floor(s.z);
        for (int x = Mth.floor(s.x - HALF + in); x <= Mth.ceil(s.x + HALF - in) - 1; x++) for (int y = Mth.floor(low); y <= Mth.ceil(s.y + HEIGHT - in) - 1; y++)
            for (int z = Mth.floor(s.z - HALF + in); z <= Mth.ceil(s.z + HALF - in) - 1; z++) {
                ParkourCell.Water water = world.get(x, y, z).water();
                if (water == null || y + water.height() < low) continue;
                double top = y + water.height();
                if (x == cx && z == cz && eye >= y && eye <= top) under = true;
                depth = Math.max(top - s.y, depth);
                double part = depth < .4 ? depth : 1;
                flowX += water.x() * part; flowY += water.y() * part; flowZ += water.z() * part;
                count++;
            }
        if (count == 0) return;
        double scale = flowX * flowX + flowY * flowY + flowZ * flowZ < 1e-5f ? 0 : .014 / count;
        flowX *= scale; flowY *= scale; flowZ *= scale;
    }

    private boolean glancing(ParkourInput input, float sin, float cos) {
        if (!input.forward()) return false;
        double ax = -.98f * sin, az = .98f * cos, a = ax * ax + az * az, m = mx * mx + mz * mz;
        return a >= 1e-5f && m >= 1e-5f && Math.acos((ax * mx + az * mz) / Math.sqrt(a * m)) < .13962634f;
    }

    /** Applies blocks the player is in, and reports the deadly ones. */
    private boolean inside(ParkourState s) {
        double in = 1e-5;
        int x1 = Mth.floor(s.x + HALF - in), y1 = Mth.floor(s.y + HEIGHT - in), z1 = Mth.floor(s.z + HALF - in);
        for (int y = Mth.floor(s.y + in); y <= y1; y++) for (int x = Mth.floor(s.x - HALF + in); x <= x1; x++)
            for (int z = Mth.floor(s.z - HALF + in); z <= z1; z++) {
                ParkourCell cell = world.get(x, y, z);
                if (cell.deadly()) return false;
            }
        if (world.sticky() && !s.ground) honey(s);
        return true;
    }

    /** Honey beside the player slows a fall. Blocks they passed in this tick still count, so it holds on for a moment. */
    private void honey(ParkourState s) {
        double in = 1e-5, x = s.x - mx, y = s.y - my, z = s.z - mz;
        // The game looks at the way up or down first, and then along the longer side.
        for (int part = 0; part < 3; part++) {
            boolean alongZ = part > 0 && Math.abs(mx) < Math.abs(mz) == (part == 1);
            double tx = part > 0 && !alongZ ? s.x : x, ty = s.y, tz = alongZ ? s.z : z;
            for (int by = Mth.floor(Math.min(y, ty) + in); by <= Mth.floor(Math.max(y, ty) + HEIGHT - in); by++)
                for (int bx = Mth.floor(Math.min(x, tx) - HALF + in); bx <= Mth.floor(Math.max(x, tx) + HALF - in); bx++)
                    for (int bz = Mth.floor(Math.min(z, tz) - HALF + in); bz <= Mth.floor(Math.max(z, tz) + HALF - in); bz++) {
                        if (!world.get(bx, by, bz).honey() || s.y > by + .9375 - EPS) continue;
                        double old = s.vy / .98f + .08;
                        if (old >= -.08) return;
                        if (Math.abs(bx + .5 - s.x) + EPS <= .4375 + HALF && Math.abs(bz + .5 - s.z) + EPS <= .4375 + HALF) continue;
                        if (old < -.13) { s.vx *= -.05 / old; s.vz *= -.05 / old; }
                        s.vy = (-.05 - .08) * .98f;
                        return;
                    }
            x = tx; y = ty; z = tz;
        }
    }

    private ParkourCell cell(double x, double y, double z) {
        return world.get(Mth.floor(x), Mth.floor(y), Mth.floor(z));
    }

    private ParkourCell below(ParkourState s, float offset) {
        if (!s.supported) return cell(s.x, s.y - offset, s.z);
        ParkourCell on = world.get(s.supportX, s.supportY, s.supportZ);
        return on.tall() ? on : world.get(s.supportX, Mth.floor(s.y - offset), s.supportZ);
    }

    private void support(ParkourState s) {
        s.supported = false;
        if (!s.ground) return;
        if (!support(s, 0, 0)) support(s, -mx, -mz);
    }

    private boolean support(ParkourState s, double dx, double dz) {
        double x0 = s.x - HALF + dx, x1 = s.x + HALF + dx, z0 = s.z - HALF + dz, z1 = s.z + HALF + dz;
        double y0 = s.y - 1e-6, best = Double.MAX_VALUE;
        for (int y = Mth.floor(y0) - 1; y <= Mth.floor(s.y); y++) for (int x = Mth.floor(x0); x <= Mth.floor(x1); x++)
            for (int z = Mth.floor(z0); z <= Mth.floor(z1); z++) {
                double[] b = world.get(x, y, z).boxes();
                for (int i = 0; i < b.length; i += 6) {
                    if (x + b[i] >= x1 - EPS || x + b[i + 3] <= x0 + EPS || z + b[i + 2] >= z1 - EPS || z + b[i + 5] <= z0 + EPS
                            || y + b[i + 1] >= s.y || y + b[i + 4] <= y0) continue;
                    double ex = x + .5 - s.x, ey = y + .5 - s.y, ez = z + .5 - s.z, d = ex * ex + ey * ey + ez * ez;
                    if (d < best) { best = d; s.supported = true; s.supportX = x; s.supportY = y; s.supportZ = z; }
                    break;
                }
            }
        return s.supported;
    }

    private void gather(double x0, double y0, double z0, double x1, double y1, double z1) {
        count = 0;
        int fx = Mth.floor(x0 - EPS), tx = Mth.floor(x1 + EPS), fz = Mth.floor(z0 - EPS), tz = Mth.floor(z1 + EPS);
        for (int y = Mth.floor(y0 - EPS) - 1, ty = Mth.floor(y1 + EPS); y <= ty; y++)
            for (int z = fz; z <= tz; z++) for (int x = fx; x <= tx; x++) {
                double[] b = world.get(x, y, z).boxes();
                for (int i = 0; i < b.length; i += 6) {
                    if (count + 6 > boxes.length) boxes = java.util.Arrays.copyOf(boxes, boxes.length * 2);
                    boxes[count] = x + b[i]; boxes[count + 1] = y + b[i + 1]; boxes[count + 2] = z + b[i + 2];
                    boxes[count + 3] = x + b[i + 3]; boxes[count + 4] = y + b[i + 4]; boxes[count + 5] = z + b[i + 5];
                    count += 6;
                }
            }
    }

    private void collide(ParkourState s, double dx, double dy, double dz) {
        gather(s.x - HALF + Math.min(0, dx), s.y + Math.min(0, dy), s.z - HALF + Math.min(0, dz),
                s.x + HALF + Math.max(0, dx), s.y + HEIGHT + Math.max(STEP, dy), s.z + HALF + Math.max(0, dz));
        sweep(s.x, s.y, s.z, dx, dy, dz);
        boolean landed = my != dy && dy < 0;
        if (!landed && !s.ground || mx == dx && mz == dz) return;
        double bx = mx, by = my, bz = mz, floor = landed ? s.y + my : s.y, flat = mx * mx + mz * mz;
        float skip = (float)my, last = -1;
        while (true) {
            float next = Float.MAX_VALUE;
            for (int i = 0; i < count; i += 6) for (int side = 1; side <= 4; side += 3) {
                float up = (float)(boxes[i + side] - floor);
                if (up >= 0 && up > last && up != skip && up <= STEP) next = Math.min(next, up);
            }
            if (next == Float.MAX_VALUE) break;
            last = next;
            sweep(s.x, floor, s.z, dx, next, dz);
            if (mx * mx + mz * mz > flat) { my -= s.y - floor; return; }
        }
        mx = bx; my = by; mz = bz;
    }

    private void sweep(double x, double y, double z, double dx, double dy, double dz) {
        my = dy == 0 ? 0 : axis(1, x, y, z, dy);
        y += my;
        if (Math.abs(dx) < Math.abs(dz)) {
            mz = axis(2, x, y, z, dz);
            mx = dx == 0 ? 0 : axis(0, x, y, z + mz, dx);
        } else {
            mx = dx == 0 ? 0 : axis(0, x, y, z, dx);
            mz = dz == 0 ? 0 : axis(2, x + mx, y, z, dz);
        }
    }

    private double axis(int axis, double x, double y, double z, double d) {
        double x0 = x - HALF, x1 = x + HALF, y1 = y + HEIGHT, z0 = z - HALF, z1 = z + HALF;
        double low = axis == 0 ? x0 : axis == 1 ? y : z0, high = axis == 0 ? x1 : axis == 1 ? y1 : z1;
        for (int i = 0; i < count; i += 6) {
            if (Math.abs(d) < EPS) return 0;
            if (axis != 0 && (boxes[i] >= x1 - EPS || boxes[i + 3] <= x0 + EPS)
                    || axis != 1 && (boxes[i + 1] >= y1 - EPS || boxes[i + 4] <= y + EPS)
                    || axis != 2 && (boxes[i + 2] >= z1 - EPS || boxes[i + 5] <= z0 + EPS)) continue;
            if (d > 0) {
                double gap = boxes[i + axis] - high;
                if (gap >= -EPS) d = Math.min(d, gap);
            } else {
                double gap = boxes[i + axis + 3] - low;
                if (gap <= EPS) d = Math.max(d, gap);
            }
        }
        return d;
    }
}
