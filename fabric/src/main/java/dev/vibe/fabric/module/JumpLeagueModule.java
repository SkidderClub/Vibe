package dev.vibe.fabric.module;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.rotation.MoveFix;
import dev.vibe.fabric.screen.VibeChat;
import dev.vibe.movement.parkour.ParkourGoal;
import dev.vibe.movement.parkour.ParkourInput;
import dev.vibe.movement.parkour.ParkourPhysics;
import dev.vibe.movement.parkour.ParkourSolver;
import dev.vibe.movement.parkour.ParkourState;
import dev.vibe.movement.parkour.ParkourWorld;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/**
 * Runs parkour modules from checkpoint to checkpoint. A checkpoint is a gold or emerald block with a pressure plate. While it
 * runs one module it already plans the next ones, and where it finds no way it goes as far as it can and leaves that part to
 * the player.
 */
public final class JumpLeagueModule {
    public static final String OWNER = "jumpleague";
    private static final int RANGE = 8, SIDE = 24, UP = 30, DOWN = 24, STILL = 2, ATTEMPTS = 4, TRIES = 3, SCAN = 20;
    /** Modules planned ahead, how far to the side the next checkpoint may be, and seconds before it sets off with half a way. */
    private static final int CHAIN = 4, LANE = 24, IMPATIENT = 8;
    private static final double TOLERANCE = .002, PROGRESS = 8;
    private static final int CORES = Runtime.getRuntime().availableProcessors();

    public final Option rotateCamera = Option.toggle("Rotate Camera", false);
    public final Option rotationSpeed = Option.number("Rotation Speed", 90, 15, 180, 5);
    public final Option enderChests = Option.toggle("Ender Chests", false);
    public final Option showPath = Option.toggle("Show Path", true);
    public final Option searchTime = Option.number("Search Time", 30, 5, 120, 5);
    public final Module module = Modules.toggle("Jump League", "Movement",
            "Runs one parkour module after the other and waits where it needs your help", false,
            rotateCamera, rotationSpeed, enderChests, showPath, searchTime);

    /** What to plan for: the goals in order, the last one is the checkpoint. */
    private record Course(BlockPos target, List<ParkourGoal> goals) { }
    private record Plan(Course course, ParkourState start, float turn, ParkourSolver.Result result) {
        boolean fits(Course other, Vec3 at, float speed) {
            return course.equals(other) && turn == speed && start.vx == 0 && start.vz == 0 && start.distance(at.x, at.y, at.z) < .001;
        }
    }
    private record Job(Course course, ParkourState start, CompletableFuture<Plan> plan, AtomicBoolean cancelled) {
        /** The finished plan, or null while it is still searching or when that went wrong. */
        Plan done() { return plan.isDone() && !plan.isCompletedExceptionally() ? plan.join() : null; }
    }
    /** The blocks around that matter. Bare emerald blocks end a course on servers that put no plate on them. */
    private record Marks(List<BlockPos> golds, List<BlockPos> emeralds, List<BlockPos> bare, List<BlockPos> chests) { }
    /** A place where the player has to take over, and the ticks that were still missing there. */
    private record Stuck(BlockPos target, Vec3 at, double left) { }

    private final Set<BlockPos> passed = new LinkedHashSet<>(), looted = new HashSet<>();
    private final Map<BlockPos, Integer> tries = new HashMap<>();
    private final Map<BlockPos, ParkourWorld> worlds = new HashMap<>();
    /** Plans from a stand, for the next time the player is put back there. */
    private final List<Plan> known = new ArrayList<>();
    /** What follows the plan that runs now, each from exactly where the one before ends. */
    private final ArrayDeque<Job> chain = new ArrayDeque<>();
    /** Plans from the middle of each checkpoint, where a fall ends. */
    private final Map<BlockPos, Job> spares = new HashMap<>();
    private final EnderChestStop chest = new EnderChestStop();
    private ClientLevel world;
    private Marks marks;
    private Vec3 last = Vec3.ZERO, heading = Vec3.ZERO, tried;
    private Job search;
    private Plan plan;
    private Stuck stuck;
    /** Whether the player has the controls until the stuck place is behind them. */
    private boolean waiting;
    /** The steps that stop the player when the next plan isn't ready. */
    private List<ParkourSolver.Step> brake;
    private int step, stop, still, wait, failures, scan;

    /** True while the module holds the keys. */
    public boolean running() { return plan != null || brake != null; }
    /** True while the module leaves a hard part to the player. */
    public boolean waiting() { return waiting; }

    public void tick(Minecraft client) {
        LocalPlayer p = client.player;
        if (!module.active() || p == null || client.level == null || !MovementSupport.playing(client)) { reset(); return; }
        if (world != client.level) { reset(); world = client.level; }
        Vec3 now = p.position();
        double moved = now.distanceToSqr(last);
        if (moved > 64) teleported(now);
        still = p.onGround() && moved < 1e-8 ? still + 1 : 0;
        last = now;
        if (wait > 0) wait--;
        if (marks == null || --scan <= 0) { marks = scan(client.level, p); scan = SCAN; }
        BlockPos on = p.onGround() ? checkpoint(now) : null;
        if (on != null && !running()) pass(on);
        if (plan != null) {
            if (atChest()) chest.tick(client, p);
            extend(client.level, p);
            return;
        }
        if (brake != null) return;
        if (search != null) {
            if (search.start.distance(now.x, now.y, now.z) > .001) stopSearch();
            else if (search.plan.isDone()) take(p);
            return;
        }
        if (still < STILL || wait > 0 || !able(client)) return;
        if (waiting && (now.distanceToSqr(stuck.at) < 1 || tried != null && now.distanceToSqr(tried) < .01)) return;
        begin(client.level, p);
    }

    /** A fall puts the player back on a checkpoint they had. Anything else is another round or another course. */
    private void teleported(Vec3 now) {
        wait = 0;
        waiting = false;
        tried = null;
        BlockPos back = null;
        for (BlockPos pos : passed) if (Vec3.atCenterOf(pos).distanceToSqr(now) < 16) back = pos;
        if (back == null) { forget(); return; }
        boolean later = false;
        for (Iterator<BlockPos> i = passed.iterator(); i.hasNext(); ) {
            BlockPos pos = i.next();
            if (later) i.remove();
            else later = pos.equals(back);
        }
    }

    /** Freecam and the screens GUI Move allows don't get in the way, because the module presses the keys itself. */
    private static boolean able(Minecraft client) {
        return client.player != null && client.level != null && client.player.isAlive() && !client.player.isPassenger()
                && VibeFabric.MODULES.guiMove.permitsRotation(client.gui.screen());
    }

    /** The checkpoint the player stands on. */
    private BlockPos checkpoint(Vec3 at) {
        for (List<BlockPos> list : List.of(marks.golds, marks.emeralds))
            for (BlockPos pos : list) if (Math.abs(at.y - pos.getY() - 1) < .1 && Math.abs(at.x - pos.getX() - .5) < .8 && Math.abs(at.z - pos.getZ() - .5) < .8) return pos;
        return null;
    }

    private void pass(BlockPos pos) {
        if (!passed.isEmpty() && !passed.contains(pos)) heading = along(Vec3.atCenterOf(pos).subtract(Vec3.atCenterOf(List.copyOf(passed).getLast())));
        if (passed.add(pos)) { waiting = false; stuck = null; tried = null; }
    }

    /** Modules follow each other along one axis. */
    private static Vec3 along(Vec3 way) {
        return Math.abs(way.x) > Math.abs(way.z) ? new Vec3(Math.signum(way.x), 0, 0) : new Vec3(0, 0, Math.signum(way.z));
    }

    /** Plans from where the player stands. */
    private void begin(ClientLevel level, LocalPlayer p) {
        wait = 5;
        Vec3 now = p.position();
        Course course = course(now, Set.of());
        if (course == null) return;
        float turn = rotationSpeed.number();
        // Back at a checkpoint after a fall: the way is known already.
        for (Plan plan : known) if (plan.fits(course, now, turn)) { run(plan); return; }
        for (Job spare : spares.values()) {
            Plan plan = spare.done();
            if (plan != null && !plan.result.steps().isEmpty() && plan.fits(course, now, turn)) { known.add(plan); run(plan); return; }
        }
        ParkourState start = new ParkourState(now.x, now.y, now.z);
        start.vy = p.getDeltaMovement().y;
        start.sprinting = p.isSprinting();
        start.yaw = MoveFix.angles(p).yaw();
        // The player waits for this one, so it gets the processor for itself.
        for (Job spare : spares.values()) if (!spare.plan.isDone()) spare.cancelled.set(true);
        spares.values().removeIf(spare -> spare.cancelled.get());
        search = job(level, p, course, start, CORES - 1, Math.min(searchTime.number(), IMPATIENT));
    }

    private Job job(ClientLevel level, LocalPlayer p, Course course, ParkourState start, int threads, int seconds) {
        BlockPos from = BlockPos.containing(start.x, start.y, start.z);
        ParkourWorld blocks = worlds.get(course.target);
        if (blocks == null || !blocks.contains(from.getX() - 12, from.getY() - 6, from.getZ() - 12) || !blocks.contains(from.getX() + 12, from.getY() + 6, from.getZ() + 12)) {
            BlockPos min = from, max = from;
            for (ParkourGoal goal : course.goals) {
                BlockPos at = new BlockPos(goal.x(), goal.y(), goal.z());
                min = BlockPos.min(min, at);
                max = BlockPos.max(max, at);
            }
            min = min.offset(-SIDE, -DOWN, -SIDE).atY(Math.max(level.getMinY(), min.getY() - DOWN));
            max = max.offset(SIDE, UP, SIDE).atY(Math.min(level.getMaxY(), max.getY() + UP));
            blocks = ParkourBlocks.copy(level, CollisionContext.of(p), min, max);
            worlds.put(course.target, blocks);
        }
        float turn = rotationSpeed.number();
        var physics = new ParkourPhysics(blocks, pace(p), (float)p.getAttributeValue(Attributes.JUMP_STRENGTH) + p.getJumpBoostPower(),
                p.getAttributeValue(Attributes.GRAVITY), turn);
        AtomicBoolean cancelled = new AtomicBoolean();
        ParkourState at = start.copy();
        return new Job(course, start, CompletableFuture.supplyAsync(() -> {
            long end = System.nanoTime() + seconds * 1_000_000_000L;
            return new Plan(course, at, turn, ParkourSolver.solve(physics, at, course.goals, threads, () -> cancelled.get() || System.nanoTime() > end));
        }, task -> Thread.ofPlatform().daemon().name("Vibe parkour search").priority(Thread.NORM_PRIORITY - 1).start(task)), cancelled);
    }

    /** Plans what comes after the current plan, and from the checkpoints ahead in case of a fall. */
    private void extend(ClientLevel level, LocalPlayer p) {
        Job end = chain.peekLast();
        Plan last = end == null ? plan : end.done();
        if (last != null && chain.size() < CHAIN && last.result.end() != null && !isStuck(last)) {
            Course next = last.course;
            if (last.result.complete()) {
                Set<BlockPos> planned = new HashSet<>(List.of(plan.course.target));
                for (Job job : chain) planned.add(job.course.target);
                next = course(Vec3.atBottomCenterOf(last.course.target.above()), planned);
            } else next = new Course(next.target, List.of(next.goals.getLast()));
            if (next != null) chain.add(job(level, p, next, last.result.end(), Math.max(1, CORES / 2),
                    last.result.complete() ? searchTime.number() : Math.min(searchTime.number(), IMPATIENT + 4)));
            return;
        }
        if (CORES < 6) return;
        int busy = 0;
        for (Job job : spares.values()) if (!job.plan.isDone()) busy++;
        if (busy >= Math.clamp(CORES / 6, 1, 3)) return;
        Set<BlockPos> before = new HashSet<>();
        for (Vec3 at = Vec3.atBottomCenterOf(plan.course.target.above()); ; ) {
            BlockPos from = BlockPos.containing(at).below();
            before.add(from);
            Course next = course(at, before);
            if (next == null) return;
            if (!spares.containsKey(from)) {
                ParkourState start = new ParkourState(at.x, at.y, at.z);
                start.vy = -.08 * .98f;
                start.yaw = (float)Math.toDegrees(Math.atan2(-heading.x, heading.z));
                spares.put(from, job(level, p, next, start, 2, searchTime.number()));
                return;
            }
            at = Vec3.atBottomCenterOf(next.target.above());
        }
    }

    /** Whether a plan ends where the player already had to take over. */
    private boolean isStuck(Plan plan) {
        ParkourState end = plan.result.end();
        return stuck != null && !plan.result.complete() && stuck.target.equals(plan.course.target) && end.distance(stuck.at.x, stuck.at.y, stuck.at.z) < .5;
    }

    /** The walking speed without sprinting. */
    private static float pace(LocalPlayer p) {
        var speed = p.getAttribute(Attributes.MOVEMENT_SPEED);
        double walk = speed.getBaseValue(), factor = 1;
        for (AttributeModifier modifier : speed.getModifiers()) {
            if (modifier.id().getPath().equals("sprinting")) continue;
            switch (modifier.operation()) {
                case ADD_VALUE -> walk += modifier.amount();
                case ADD_MULTIPLIED_BASE -> walk += speed.getBaseValue() * modifier.amount();
                case ADD_MULTIPLIED_TOTAL -> factor *= 1 + modifier.amount();
            }
        }
        return (float)(walk * factor);
    }

    private void take(LocalPlayer p) {
        Job job = search;
        search = null;
        Plan done = result(job);
        if (done == null) { wait = 100; return; }
        var result = done.result;
        if (waiting) {
            // Standing somewhere to prepare for the jump is no reason to take the controls back.
            if (!result.complete() && (result.steps().isEmpty() || result.left() > stuck.left - PROGRESS)) { tried = p.position(); return; }
            waiting = false;
        }
        if (!result.steps().isEmpty()) {
            known.add(done);
            run(done);
        } else if (result.complete()) pass(done.course.target);
        // Parts of the course may not have arrived from the server yet.
        else if (result.searched() == 0 && tries.merge(done.course.target, 1, Integer::sum) < TRIES) { wait = 20; worlds.clear(); }
        else handOver(p, done.course.target, result.left());
    }

    private static Plan result(Job job) {
        try { return job.plan.join(); }
        catch (RuntimeException error) {
            VibeFabric.LOGGER.error("Could not search the parkour", error);
            return null;
        }
    }

    /** Leaves the next part to the player. */
    private void handOver(LocalPlayer p, BlockPos target, double left) {
        boolean again = stuck != null && stuck.target.equals(target) && stuck.at.distanceToSqr(p.position()) < 1;
        stuck = new Stuck(target, p.position(), left);
        waiting = true;
        tried = null;
        stop();
        if (!again) say(p, "Do the next jump yourself, I go on after it");
    }

    private void run(Plan next) {
        plan = next;
        brake = null;
        step = stop = 0;
        chest.reset();
    }

    private boolean atChest() {
        if (stop >= plan.result.ends().length) return false;
        ParkourGoal goal = plan.course.goals.get(stop);
        return goal.visit() && step == plan.result.ends()[stop];
    }

    private static Marks scan(ClientLevel level, LocalPlayer p) {
        Marks marks = new Marks(new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
        int cx = Mth.floor(p.getX()) >> 4, cz = Mth.floor(p.getZ()) >> 4;
        for (int x = cx - RANGE; x <= cx + RANGE; x++) for (int z = cz - RANGE; z <= cz + RANGE; z++) {
            var chunk = level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false);
            if (chunk == null) continue;
            var sections = chunk.getSections();
            for (int i = 0; i < sections.length; i++) {
                if (!sections[i].maybeHas(s -> s.is(Blocks.EMERALD_BLOCK) || s.is(Blocks.GOLD_BLOCK) || s.is(Blocks.ENDER_CHEST))) continue;
                int base = chunk.getSectionYFromSectionIndex(i) << 4;
                for (int y = 0; y < 16; y++) for (int dz = 0; dz < 16; dz++) for (int dx = 0; dx < 16; dx++) {
                    var state = sections[i].getBlockState(dx, y, dz);
                    boolean emerald = state.is(Blocks.EMERALD_BLOCK), gold = state.is(Blocks.GOLD_BLOCK);
                    if (!emerald && !gold && !state.is(Blocks.ENDER_CHEST)) continue;
                    BlockPos pos = new BlockPos((x << 4) + dx, base + y, (z << 4) + dz);
                    if (!emerald && !gold) marks.chests.add(pos);
                    else if (level.getBlockState(pos.above()).is(BlockTags.PRESSURE_PLATES)) (gold ? marks.golds : marks.emeralds).add(pos);
                    else if (emerald) marks.bare.add(pos);
                }
            }
        }
        return marks;
    }

    /** The next checkpoint from here and the ender chests on the way, or null when there is none. */
    private Course course(Vec3 at, Set<BlockPos> planned) {
        boolean fresh = passed.isEmpty() && planned.isEmpty();
        BlockPos target = null;
        if (fresh) {
            // In front of the start: it comes first, and shows where the course leads.
            target = marks.golds.stream().filter(g -> g.distToCenterSqr(at) < 24 * 24).min(Comparator.comparingDouble(g -> g.distToCenterSqr(at))).orElse(null);
            if (target != null && past(target, at)) target = null;
            else if (target != null && Vec3.atCenterOf(target).subtract(at).horizontalDistance() > 2) this.heading = along(Vec3.atCenterOf(target).subtract(at));
            else if (target == null && marks.golds.isEmpty()) return null;
        }
        if (target == null) {
            Vec3 heading = this.heading;
            double best = Double.POSITIVE_INFINITY;
            for (List<BlockPos> list : List.of(marks.emeralds, marks.golds, marks.bare)) for (BlockPos pos : list) {
                if (passed.contains(pos) || planned.contains(pos)) continue;
                Vec3 to = Vec3.atCenterOf(pos).subtract(at);
                double score = to.length(), ahead = to.dot(heading);
                if (heading != Vec3.ZERO) {
                    double aside = to.subtract(heading.scale(ahead)).horizontalDistance();
                    if (ahead < 2 || aside > LANE) continue;
                    // Modules can lie side by side.
                    score = ahead + aside * 4;
                } else if (list == marks.golds) score += 30;
                // Builders use emerald blocks too.
                if (list == marks.bare) score += 40;
                if (score < best) { best = score; target = pos; }
            }
            if (target == null) {
                if (heading == Vec3.ZERO || passed.size() + planned.size() > 1) return null;
                // The way to the start plate said nothing about the way after it.
                this.heading = Vec3.ZERO;
                return course(at, planned);
            }
            if (heading == Vec3.ZERO) this.heading = along(Vec3.atCenterOf(target).subtract(at));
        }
        List<ParkourGoal> goals = new ArrayList<>();
        if (enderChests.on() && !fresh) {
            Vec3 way = Vec3.atCenterOf(target).subtract(at);
            double length = way.lengthSqr();
            List<BlockPos> chests = new ArrayList<>(marks.chests);
            chests.removeIf(c -> {
                Vec3 to = Vec3.atCenterOf(c).subtract(at);
                double part = to.dot(way) / length;
                return looted.contains(c) || part <= 0 || part > 1 || to.subtract(way.scale(part)).length() > SIDE;
            });
            chests.sort(Comparator.comparingDouble(c -> Vec3.atCenterOf(c).dot(way)));
            for (BlockPos c : chests) goals.add(new ParkourGoal(c.getX(), c.getY(), c.getZ(), true));
        }
        goals.add(new ParkourGoal(target.getX(), target.getY(), target.getZ(), false));
        return new Course(target, goals);
    }

    /** Whether the player is already on the way from this start to the end closest to it. */
    private boolean past(BlockPos start, Vec3 at) {
        Vec3 from = Vec3.atCenterOf(start);
        var ends = new ArrayList<>(marks.emeralds);
        ends.addAll(marks.bare);
        BlockPos end = ends.stream().min(Comparator.comparingDouble(e -> e.distToCenterSqr(from))).orElse(null);
        if (end == null || at.subtract(from).dot(Vec3.atCenterOf(end).subtract(from)) <= 0 || at.subtract(from).horizontalDistance() < 1) return false;
        heading = along(Vec3.atCenterOf(end).subtract(from));
        return true;
    }

    /** Presses the planned keys, as long as the player is exactly where the plan put them. */
    public void input(LocalPlayer p) {
        if (!running() || !module.active()) return;
        List<ParkourSolver.Step> steps = brake != null ? brake : plan.result.steps();
        ParkourState expected = step > 0 ? steps.get(step - 1).after() : brake != null ? plan.result.end() : plan.start;
        if (expected.distance(p.getX(), p.getY(), p.getZ()) > TOLERANCE) {
            strayed(p, expected);
            return;
        }
        if (!able(Minecraft.getInstance()) && !(brake == null && atChest())) { stop(); return; }
        if (brake != null) {
            if (step == brake.size()) { stop(); wait = 0; }
            else press(p, brake, expected);
            return;
        }
        int[] ends = plan.result.ends();
        while (stop < ends.length && (ends[stop] < step || ends[stop] == step && !plan.course.goals.get(stop).visit())) stop++;
        if (atChest()) {
            ParkourGoal goal = plan.course.goals.get(stop);
            BlockPos pos = new BlockPos(goal.x(), goal.y(), goal.z());
            p.input.keyPresses = Input.EMPTY;
            if (!chest.done(pos)) { chest.aim(p, pos, rotationSpeed.number(), camera()); return; }
            looted.add(pos);
            stop++;
        }
        if (step == steps.size()) {
            if (!follow(p)) return;
            steps = brake != null ? brake : plan.result.steps();
            if (steps.isEmpty()) { stop(); return; }
        }
        // The plan counts on a turn that starts from here.
        boolean starting = brake == null && (step == 0 && plan.start.vx == 0 && plan.start.vz == 0
                || step > 0 && stop > 0 && plan.result.ends()[stop - 1] == step && plan.course.goals.get(stop - 1).visit());
        if (starting && plan.turn < 180 && Math.abs(Mth.wrapDegrees(expected.yaw - MoveFix.angles(p).yaw())) > .01f) {
            p.input.keyPresses = Input.EMPTY;
            if (!turn(p, expected.yaw, p.getXRot(), plan.turn, camera())) stop();
            return;
        }
        press(p, steps, expected);
    }

    private void press(LocalPlayer p, List<ParkourSolver.Step> steps, ParkourState expected) {
        ParkourInput next = steps.get(step).input();
        if (next.forward() && !turn(p, next.yaw(), p.getXRot(), 180, camera())) { stop(); return; }
        p.input.keyPresses = new Input(next.forward(), false, false, false, next.jump(), false, next.forward());
        step++;
    }

    /** Goes on with the next plan in the same tick. False when there is nothing to press now. */
    private boolean follow(LocalPlayer p) {
        failures = 0;
        boolean complete = plan.result.complete();
        if (complete) pass(plan.course.target);
        Job job = chain.peek();
        if (job != null && job.plan.isDone()) {
            chain.poll();
            Plan next = result(job);
            if (next != null && !next.result.steps().isEmpty()) {
                if (next.start.vx == 0 && next.start.vz == 0) known.add(next);
                run(next);
                return true;
            }
            if (!complete) {
                p.input.keyPresses = Input.EMPTY;
                handOver(p, plan.course.target, next == null ? plan.result.left() : Math.min(next.result.left(), plan.result.left()));
                return false;
            }
        } else if (!complete) {
            // Standing still, so the search from here can take its time.
            p.input.keyPresses = Input.EMPTY;
            if (job == null) handOver(p, plan.course.target, plan.result.left());
            return false;
        }
        brake = plan.result.brake();
        step = 0;
        return true;
    }

    private void strayed(LocalPlayer p, ParkourState expected) {
        // Falling back to the start is part of the game. Being pushed off course again and again is not.
        boolean strayed = step > 0 && expected.distance(p.getX(), p.getY(), p.getZ()) < 8 && checkpoint(p.position()) == null;
        Plan failed = plan;
        stop();
        known.remove(failed);
        if (strayed && ++failures >= ATTEMPTS) {
            failures = 0;
            wait = 200;
            say(p, "The server keeps moving you, trying again in 10 seconds");
        }
    }

    private boolean camera() { return rotateCamera.on() && !VibeFabric.CAMERA.flying(); }

    /** Turns the camera, or only the player that the server sees. False when something else holds the rotation. */
    static boolean turn(LocalPlayer p, float yaw, float pitch, float limit, boolean camera) {
        var now = camera ? new MoveFix.Angles(p.getYRot(), p.getXRot()) : MoveFix.angles(p);
        float to = now.yaw() + Math.clamp(Mth.wrapDegrees(yaw - now.yaw()), -limit, limit);
        float tilt = now.pitch() + Math.clamp(pitch - now.pitch(), -limit, limit);
        if (!camera) return MoveFix.request(p, OWNER, 90, to, tilt, "Strict");
        // A turn back to the camera that is still running would steer these keys.
        MoveFix.discardOwnedState(OWNER);
        p.setYRot(to);
        p.setXRot(tilt);
        return true;
    }

    public void render() {
        if (plan == null || !showPath.on()) return;
        draw(plan.result.steps(), Math.max(0, step - 1), 0xDD5CE1E6);
        for (Job job : chain) {
            Plan next = job.done();
            if (next != null) draw(next.result.steps(), 0, 0x885CE1E6);
        }
    }

    private static void draw(List<ParkourSolver.Step> steps, int first, int color) {
        Vec3 from = null;
        for (int i = first; i < steps.size(); i++) {
            ParkourState s = steps.get(i).after();
            Vec3 to = new Vec3(s.x, s.y + .05, s.z);
            if (from != null) Gizmos.line(from, to, color, 2.2f);
            from = to;
        }
    }

    private void say(LocalPlayer p, String text) {
        p.sendSystemMessage(VibeChat.prefix().append(Component.literal(text)));
    }

    private void stopSearch() {
        if (search != null) search.cancelled.set(true);
        search = null;
    }

    private void stop() {
        plan = null;
        brake = null;
        step = stop = still = 0;
        for (Job job : chain) job.cancelled.set(true);
        chain.clear();
        chest.reset();
        MoveFix.release(OWNER);
    }

    /** Drops everything that belongs to one course. */
    private void forget() {
        if (running()) stop();
        stopSearch();
        for (Job job : spares.values()) job.cancelled.set(true);
        spares.clear();
        known.clear();
        worlds.clear();
        passed.clear();
        looted.clear();
        tries.clear();
        chest.forget();
        heading = Vec3.ZERO;
        stuck = null;
        tried = null;
        waiting = false;
        marks = null;
        failures = wait = still = 0;
    }

    private void reset() {
        if (world == null) return;
        forget();
        world = null;
    }
}
