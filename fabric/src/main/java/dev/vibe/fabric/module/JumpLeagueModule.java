package dev.vibe.fabric.module;

import com.mojang.blaze3d.platform.InputConstants;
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
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/**
 * Runs parkour modules between selected checkpoints. Gold pressure plates mark checkpoints by default, and the
 * next one always lies further south (+z). While it runs one module it already plans the next ones, and where it finds no way
 * it goes as far as it can and leaves that part to the player.
 */
public final class JumpLeagueModule {
    public static final String OWNER = "jumpleague";
    private static final int RANGE = 8, SIDE = 24, UP = 30, DOWN = 24, STILL = 2, ATTEMPTS = 4, TRIES = 3, SCAN = 20;
    /** Modules planned ahead, how far to the side the next checkpoint may be, and seconds before it sets off with half a way. */
    private static final int CHAIN = 4, LANE = 24, IMPATIENT = 8;
    private static final double TOLERANCE = .002, PROGRESS = 8;
    private static final int CORES = Runtime.getRuntime().availableProcessors();
    private static final String DEFAULT_CHECKPOINT = "minecraft:light_weighted_pressure_plate";

    public final Option rotateCamera = Option.toggle("Rotate Camera", false);
    public final Option rotationSpeed = Option.number("Rotation Speed", 90, 15, 180, 5);
    public final Option enderChests = Option.toggle("Ender Chests", false);
    public final Option showPath = Option.toggle("Show Path", true);
    public final Option searchTime = Option.number("Search Time", 30, 5, 120, 5);
    public final Option checkpointBlocks = Option.text("Checkpoint Blocks", DEFAULT_CHECKPOINT, 150_000);
    public final Option parkourKey = Option.action("Parkour to Block", InputConstants.UNKNOWN.getValue(), this::parkourToBlock);
    public final Module module = Modules.toggle("Jump League", "Movement",
            "Runs one parkour module after the other and waits where it needs your help", false,
            rotateCamera, rotationSpeed, enderChests, showPath, searchTime, checkpointBlocks, parkourKey);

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
    /** The landing blocks of nearby checkpoints and the ender chests nearby. */
    private record Marks(Set<BlockPos> checkpoints, List<BlockPos> chests) { }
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
    private String scannedSelection;
    private Set<Block> checkpointTypes = Set.of();
    private BlockPos aimedBlock, manualTarget;
    private Vec3 last = Vec3.ZERO, tried;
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

    public List<String> checkpointBlockIds() {
        return checkpointBlocks.value().isEmpty() ? List.of() : List.of(checkpointBlocks.value().split(","));
    }

    public List<String> defaultCheckpointBlockIds() { return List.of(DEFAULT_CHECKPOINT); }

    public void tick(Minecraft client) {
        LocalPlayer p = client.player;
        if ((!module.active() && manualTarget == null) || !MovementSupport.playing(client)) { reset(); return; }
        if (world != client.level) { reset(); world = client.level; }
        updateSelection();
        if (!module.active() && manualTarget == null) return;
        Vec3 now = p.position();
        double moved = now.distanceToSqr(last);
        if (moved > 64) teleported(now);
        still = p.onGround() && moved < 1e-8 ? still + 1 : 0;
        last = now;
        if (wait > 0) wait--;
        if (manualTarget == null) {
            if (marks == null || --scan <= 0) refreshMarks(client.level, p);
            if (p.onGround() && !running() && onCheckpoint(p) && landing(p.getOnPos()).insideLanding(p.getX(), p.getZ()))
                pass(p.getOnPos());
        }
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

    private boolean onCheckpoint(LocalPlayer p) {
        return marks != null && marks.checkpoints.contains(p.getOnPos());
    }

    private void pass(BlockPos pos) {
        if (manualTarget != null && (marks == null || !marks.checkpoints.contains(pos))) return;
        if (passed.add(pos)) { waiting = false; stuck = null; tried = null; }
    }

    /** Plans from where the player stands. */
    private void begin(ClientLevel level, LocalPlayer p) {
        wait = 5;
        Vec3 now = p.position();
        // A player can stand on the lip of the support without touching the plate.
        BlockPos target = manualTarget;
        if (target == null && onCheckpoint(p) && !passed.contains(p.getOnPos())) target = p.getOnPos();
        Course course = target == null ? course(now, Set.of()) : new Course(target, List.of(landing(target)));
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
        search = job(level, p, course, start, CORES - 1, manualTarget != null ? searchTime.number() : Math.min(searchTime.number(), IMPATIENT));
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
        if (manualTarget != null && (last == null || last.result.complete())) return;
        if (last != null && chain.size() < CHAIN && last.result.end() != null && !isStuck(last)) {
            Course next = last.course;
            if (last.result.complete()) {
                Set<BlockPos> planned = new HashSet<>(List.of(plan.course.target));
                for (Job job : chain) planned.add(job.course.target);
                next = course(Vec3.atBottomCenterOf(last.course.target.above()), planned);
            } else next = new Course(next.target, List.of(next.goals.getLast()));
            if (next != null) chain.add(job(level, p, next, last.result.end(), Math.max(1, CORES / 2),
                    last.result.complete() || manualTarget != null ? searchTime.number() : Math.min(searchTime.number(), IMPATIENT + 4)));
            return;
        }
        if (manualTarget != null || CORES < 6) return;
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
        if (done == null) { manualTarget = null; wait = 100; return; }
        var result = done.result;
        if (waiting) {
            // Standing somewhere to prepare for the jump is no reason to take the controls back.
            if (!result.complete() && (result.steps().isEmpty() || result.left() > stuck.left - PROGRESS)) { tried = p.position(); return; }
            waiting = false;
        }
        if (!result.steps().isEmpty()) {
            known.add(done);
            run(done);
        } else if (result.complete()) {
            pass(done.course.target);
            manualTarget = null;
        }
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
        if (manualTarget != null) {
            finish();
            say(p, "Could not reach the selected block");
            return;
        }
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

    private void updateSelection() {
        String selection = checkpointBlocks.value();
        if (selection.equals(scannedSelection)) return;
        forget();
        scannedSelection = selection;
        Set<Block> types = new HashSet<>();
        for (String id : checkpointBlockIds()) {
            Identifier key = Identifier.tryParse(id);
            if (key == null) continue;
            Block block = BuiltInRegistries.BLOCK.getValue(key);
            if (!block.defaultBlockState().isAir()) types.add(block);
        }
        checkpointTypes = types;
    }

    /** Capture the crosshair before the tick that dispatches the action can turn the camera. */
    public void captureAim(InputConstants.Key key) {
        if (!key.equals(SettingKeys.key(parkourKey, null)) || key.equals(InputConstants.UNKNOWN)) return;
        aimedBlock = null;
        Minecraft client = Minecraft.getInstance();
        if (client.gui.screen() != null || !MovementSupport.playing(client)) return;
        var camera = client.gameRenderer.mainCamera();
        Vec3 eye = camera.position();
        Vec3 direction = new Vec3(camera.forwardVector());
        Vec3 end = eye;
        // Stop at the edge of the loaded world, including when aiming into the sky.
        boolean inside = !client.level.isOutsideBuildHeight(BlockPos.containing(eye));
        while (true) {
            Vec3 next = end.add(direction);
            BlockPos block = BlockPos.containing(next);
            if (!client.level.hasChunkAt(block)) break;
            boolean inHeight = !client.level.isOutsideBuildHeight(block);
            if (!inHeight && (inside || direction.y == 0
                    || next.y >= client.level.getMaxY() && direction.y > 0
                    || next.y < client.level.getMinY() && direction.y < 0)) break;
            end = next;
            inside |= inHeight;
        }
        var hit = client.level.clip(new ClipContext(eye, end,
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, client.player));
        if (hit.getType() == HitResult.Type.BLOCK) aimedBlock = hit.getBlockPos().immutable();
    }

    private void parkourToBlock() {
        Minecraft client = Minecraft.getInstance();
        BlockPos pos = aimedBlock;
        aimedBlock = null;
        if (!MovementSupport.playing(client) || !able(client)) return;
        LocalPlayer p = client.player;
        if (pos == null) {
            say(p, "Aim at a loaded block");
            return;
        }
        BlockPos target = surface(client.level, pos, client.level.getBlockState(pos));
        if (target == null) {
            say(p, "You can't stand on that block");
            return;
        }
        if (world != client.level) { reset(); world = client.level; }
        updateSelection();
        if (running()) stop();
        stopSearch();
        // A new route can start on a block missing from the old snapshot.
        if (stuck != null) worlds.remove(stuck.target);
        manualTarget = target;
        last = p.position();
        waiting = false;
        stuck = null;
        tried = null;
        wait = 0;
    }

    private static BlockPos surface(ClientLevel level, BlockPos pos, BlockState state) {
        // Pressure plates mark the supporting block, whose surface the solver uses as its goal.
        if (state.getBlock() instanceof BasePressurePlateBlock) return pos.below();
        BlockPos above = pos.above();
        return state.getCollisionShape(level, pos).isEmpty() || level.getBlockState(above).isCollisionShapeFullBlock(level, above)
                ? null : pos;
    }

    private void refreshMarks(ClientLevel level, LocalPlayer p) {
        marks = new Marks(new LinkedHashSet<>(), new ArrayList<>());
        scan = SCAN;
        if (checkpointTypes.isEmpty()) return;
        int cx = Mth.floor(p.getX()) >> 4, cz = Mth.floor(p.getZ()) >> 4;
        var pos = new BlockPos.MutableBlockPos();
        for (int x = cx - RANGE; x <= cx + RANGE; x++) for (int z = cz - RANGE; z <= cz + RANGE; z++) {
            var chunk = level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false);
            if (chunk == null) continue;
            var sections = chunk.getSections();
            for (int i = 0; i < sections.length; i++) {
                if (!sections[i].maybeHas(s -> checkpointTypes.contains(s.getBlock()) || s.is(Blocks.ENDER_CHEST))) continue;
                int base = chunk.getSectionYFromSectionIndex(i) << 4;
                for (int y = 0; y < 16; y++) for (int dz = 0; dz < 16; dz++) for (int dx = 0; dx < 16; dx++) {
                    var state = sections[i].getBlockState(dx, y, dz);
                    boolean checkpoint = checkpointTypes.contains(state.getBlock()), chest = state.is(Blocks.ENDER_CHEST);
                    if (!checkpoint && !chest) continue;
                    pos.set((x << 4) + dx, base + y, (z << 4) + dz);
                    if (checkpoint) {
                        BlockPos landing = surface(level, pos, state);
                        if (landing != null) marks.checkpoints.add(landing.immutable());
                    }
                    if (chest) marks.chests.add(pos.immutable());
                }
            }
        }
    }

    /** The next checkpoint from here and the ender chests on the way, or null when there is none. Nothing behind the player counts. */
    private Course course(Vec3 at, Set<BlockPos> planned) {
        BlockPos target = null;
        double best = Double.POSITIVE_INFINITY;
        for (BlockPos pos : marks.checkpoints) {
            if (passed.contains(pos) || planned.contains(pos)) continue;
            Vec3 to = Vec3.atCenterOf(pos).subtract(at);
            double aside = Math.abs(to.x);
            if (to.z < 1.2 || aside > LANE) continue;
            // Modules can lie side by side.
            double score = to.z + aside * 4;
            if (score < best) { best = score; target = pos; }
        }
        if (target == null) return null;
        List<ParkourGoal> goals = new ArrayList<>();
        if (enderChests.on()) {
            BlockPos destination = target;
            Vec3 way = Vec3.atCenterOf(target).subtract(at);
            double length = way.lengthSqr();
            List<BlockPos> chests = new ArrayList<>(marks.chests);
            chests.removeIf(c -> {
                Vec3 to = Vec3.atCenterOf(c).subtract(at);
                double part = to.dot(way) / length;
                return c.equals(destination) || looted.contains(c) || part <= 0 || part > 1 || to.subtract(way.scale(part)).length() > SIDE;
            });
            chests.sort(Comparator.comparingDouble(c -> Vec3.atCenterOf(c).dot(way)));
            for (BlockPos c : chests) goals.add(new ParkourGoal(c.getX(), c.getY(), c.getZ(), true));
        }
        goals.add(landing(target));
        return new Course(target, goals);
    }

    private ParkourGoal landing(BlockPos pos) {
        boolean plate = world.getBlockState(pos.above()).getBlock() instanceof BasePressurePlateBlock;
        return new ParkourGoal(pos.getX(), pos.getY(), pos.getZ(), false, false, plate);
    }

    /** Presses the planned keys, as long as the player is exactly where the plan put them. */
    public void input(LocalPlayer p) {
        if (!running() || (!module.active() && manualTarget == null)) return;
        List<ParkourSolver.Step> steps = brake != null ? brake : plan.result.steps();
        ParkourState expected = step > 0 ? steps.get(step - 1).after() : brake != null ? plan.result.end() : plan.start;
        if (expected.distance(p.getX(), p.getY(), p.getZ()) > TOLERANCE) {
            strayed(p, expected);
            return;
        }
        if (!able(Minecraft.getInstance()) && !(brake == null && atChest())) { stop(); return; }
        if (brake != null) {
            if (step == brake.size()) { finish(); wait = 0; }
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
            if (steps.isEmpty()) { finish(); return; }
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
        p.input.keyPresses = new Input(next.forward(), false, false, false, next.jump(), false, next.forward() && !p.isInWater());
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
        if (manualTarget != null) { finish(); return; }
        // Falling back to the start is part of the game. Being pushed off course again and again is not.
        boolean strayed = step > 0 && expected.distance(p.getX(), p.getY(), p.getZ()) < 8 && !onCheckpoint(p);
        Plan failed = plan;
        stop();
        // Before a round starts the server holds everyone in place. The same way works as soon as it lets go.
        if (failed != null && failed.start.distance(p.getX(), p.getY(), p.getZ()) < 1) { wait = 0; return; }
        known.remove(failed);
        if (strayed && ++failures >= ATTEMPTS) {
            failures = 0;
            wait = 60;
            say(p, "The server keeps moving you, trying again in 3 seconds");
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

    private void finish() {
        stop();
        manualTarget = null;
    }

    /** Drops everything that belongs to one course. */
    private void forget() {
        if (running()) stop();
        manualTarget = null;
        stopSearch();
        for (Job job : spares.values()) job.cancelled.set(true);
        spares.clear();
        known.clear();
        worlds.clear();
        passed.clear();
        looted.clear();
        tries.clear();
        chest.forget();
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
