package dev.vibe.fabric.module;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.rotation.MoveFix;
import dev.vibe.fabric.screen.VibeChat;
import dev.vibe.movement.parkour.ParkourInput;
import dev.vibe.movement.parkour.ParkourPhysics;
import dev.vibe.movement.parkour.ParkourSolver;
import dev.vibe.movement.parkour.ParkourState;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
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

/** Plans the way from a gold start plate to its emerald block and then presses the keys for it. */
public final class JumpLeagueModule {
    private static final String OWNER = "jumpleague";
    private static final int RANGE = 6, SIDE = 14, HEIGHT = 12, STILL = 3, ATTEMPTS = 4;
    private static final double TOLERANCE = .002;

    public final Option rotateCamera = Option.toggle("Rotate Camera", false);
    public final Option showPath = Option.toggle("Show Path", true);
    public final Option searchTime = Option.number("Search Time", 30, 5, 120, 5);
    public final Module module = Modules.toggle("Jump League", "Movement",
            "Runs the parkour from a gold start plate to the emerald block", false, rotateCamera, showPath, searchTime);

    private record Plan(BlockPos goal, ParkourSolver.Result result) { }

    private final Set<BlockPos> finished = new HashSet<>(), unsolved = new HashSet<>();
    private ClientLevel world;
    private Vec3 last = Vec3.ZERO;
    private CompletableFuture<Plan> search;
    private AtomicBoolean cancelled = new AtomicBoolean();
    private Plan plan;
    private Vec3 planStart;
    private int step, still, wait, failures;

    /** True while the module holds the keys. */
    public boolean running() { return plan != null; }

    public void tick(Minecraft client) {
        LocalPlayer p = client.player;
        if (!module.active() || p == null || client.level == null || !MovementSupport.playing(client)) { reset(); return; }
        if (world != client.level) { reset(); world = client.level; }
        Vec3 now = p.position();
        // A new module or a teleport back to the start.
        if (now.distanceToSqr(last) > 64) { finished.clear(); unsolved.clear(); }
        still = p.onGround() && now.distanceToSqr(last) < 1e-8 ? still + 1 : 0;
        last = now;
        if (wait > 0) wait--;
        if (plan != null) return;
        if (search != null) {
            if (now.distanceToSqr(planStart) > 1e-6) stopSearch();
            else if (search.isDone()) take(p);
            return;
        }
        if (still >= STILL && wait == 0 && MovementSupport.controlling(client)) begin(client.level, p);
    }

    private void begin(ClientLevel level, LocalPlayer p) {
        wait = 10;
        List<BlockPos> goals = goals(level, p);
        if (goals.isEmpty()) return;
        planStart = p.position();
        ParkourState start = new ParkourState(p.getX(), p.getY(), p.getZ());
        start.vy = p.getDeltaMovement().y;
        start.sprinting = p.isSprinting();
        var speed = p.getAttribute(Attributes.MOVEMENT_SPEED);
        double walk = speed.getBaseValue();
        double factor = 1;
        for (AttributeModifier modifier : speed.getModifiers()) {
            if (modifier.id().getPath().equals("sprinting")) continue;
            switch (modifier.operation()) {
                case ADD_VALUE -> walk += modifier.amount();
                case ADD_MULTIPLIED_BASE -> walk += speed.getBaseValue() * modifier.amount();
                case ADD_MULTIPLIED_TOTAL -> factor *= 1 + modifier.amount();
            }
        }
        float pace = (float)(walk * factor), jump = (float)p.getAttributeValue(Attributes.JUMP_STRENGTH) + p.getJumpBoostPower();
        double gravity = p.getAttributeValue(Attributes.GRAVITY);
        record Course(BlockPos goal, ParkourPhysics physics) { }
        List<Course> courses = new ArrayList<>();
        CollisionContext shape = CollisionContext.of(p);
        for (BlockPos goal : goals) {
            BlockPos from = p.blockPosition();
            BlockPos min = new BlockPos(Math.min(from.getX(), goal.getX()) - SIDE, Math.max(level.getMinY(), Math.min(from.getY(), goal.getY()) - HEIGHT),
                    Math.min(from.getZ(), goal.getZ()) - SIDE);
            BlockPos max = new BlockPos(Math.max(from.getX(), goal.getX()) + SIDE, Math.min(level.getMaxY(), Math.max(from.getY(), goal.getY()) + HEIGHT),
                    Math.max(from.getZ(), goal.getZ()) + SIDE);
            courses.add(new Course(goal, new ParkourPhysics(ParkourBlocks.copy(level, shape, min, max), pace, jump, gravity)));
        }
        AtomicBoolean stop = cancelled = new AtomicBoolean();
        long budget = searchTime.number() * 1_000_000_000L;
        search = CompletableFuture.supplyAsync(() -> {
            Plan best = null;
            for (Course course : courses) {
                long begun = System.nanoTime();
                BlockPos goal = course.goal();
                var result = ParkourSolver.solve(course.physics(), start, goal.getX(), goal.getY(), goal.getZ(),
                        () -> stop.get() || System.nanoTime() - begun > budget);
                if (result.found() || stop.get()) return new Plan(goal, result);
                // The one that was searched longest is the course the player is in.
                if (best == null || result.searched() > best.result().searched()) best = new Plan(goal, result);
            }
            return best;
        }, task -> Thread.ofPlatform().daemon().name("Vibe parkour search").priority(Thread.NORM_PRIORITY - 1).start(task));
    }

    private void take(LocalPlayer p) {
        Plan done;
        try { done = search.join(); }
        catch (RuntimeException error) {
            VibeFabric.LOGGER.error("Could not search the parkour", error);
            done = null;
        }
        search = null;
        if (done == null) { wait = 100; return; }
        if (done.result().found()) {
            plan = done;
            step = 0;
        } else {
            unsolved.add(done.goal());
            say(p, done.result().reason());
        }
    }

    /** Emerald blocks near a start plate, the closest first. */
    private List<BlockPos> goals(ClientLevel level, LocalPlayer p) {
        List<BlockPos> starts = new ArrayList<>(), goals = new ArrayList<>();
        int cx = Mth.floor(p.getX()) >> 4, cz = Mth.floor(p.getZ()) >> 4;
        for (int x = cx - RANGE; x <= cx + RANGE; x++) for (int z = cz - RANGE; z <= cz + RANGE; z++) {
            var chunk = level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false);
            if (chunk == null) continue;
            var sections = chunk.getSections();
            for (int i = 0; i < sections.length; i++) {
                if (!sections[i].maybeHas(s -> s.is(Blocks.EMERALD_BLOCK) || s.is(Blocks.GOLD_BLOCK))) continue;
                int base = chunk.getSectionYFromSectionIndex(i) << 4;
                for (int y = 0; y < 16; y++) for (int dz = 0; dz < 16; dz++) for (int dx = 0; dx < 16; dx++) {
                    var state = sections[i].getBlockState(dx, y, dz);
                    BlockPos pos = new BlockPos((x << 4) + dx, base + y, (z << 4) + dz);
                    if (state.is(Blocks.EMERALD_BLOCK)) goals.add(pos);
                    else if (state.is(Blocks.GOLD_BLOCK) && level.getBlockState(pos.above()).is(BlockTags.PRESSURE_PLATES)) starts.add(pos);
                }
            }
        }
        if (starts.isEmpty()) return List.of();
        goals.removeIf(g -> finished.contains(g) || unsolved.contains(g));
        goals.sort(Comparator.comparingDouble(g -> g.distToCenterSqr(p.position())));
        return goals.size() > 4 ? goals.subList(0, 4) : goals;
    }

    /** Presses the planned keys, as long as the player is exactly where the plan put them. */
    public void input(LocalPlayer p) {
        if (plan == null || !module.active()) return;
        List<ParkourSolver.Step> steps = plan.result().steps();
        ParkourState expected = step == 0 ? null : steps.get(step - 1).after();
        double off = expected == null ? p.position().distanceTo(planStart) : expected.distance(p.getX(), p.getY(), p.getZ());
        if (off > TOLERANCE) {
            // Falling back to the start is part of the game. Being pushed off course again and again is not.
            boolean strayed = step > 0 && off < 8;
            stop();
            if (strayed && ++failures >= ATTEMPTS) {
                failures = 0;
                wait = 200;
                say(p, "The server keeps moving you, trying again in 10 seconds");
            }
            return;
        }
        if (step == steps.size()) {
            finished.add(plan.goal());
            failures = 0;
            stop();
            return;
        }
        ParkourInput next = steps.get(step).input();
        if (!MovementSupport.controlling(Minecraft.getInstance())) { stop(); return; }
        if (next.forward()) {
            // A turn back to the camera that is still running would steer these keys.
            if (rotateCamera.on()) MoveFix.discardOwnedState(OWNER);
            if (rotateCamera.on()) p.setYRot(p.getYRot() + Mth.wrapDegrees(next.yaw() - p.getYRot()));
            else if (!MoveFix.request(p, OWNER, 90, next.yaw(), p.getXRot(), "Strict")) { stop(); return; }
        }
        p.input.keyPresses = new Input(next.forward(), false, false, false, next.jump(), false, next.forward());
        step++;
    }

    public void render() {
        if (plan == null || !showPath.on()) return;
        List<ParkourSolver.Step> steps = plan.result().steps();
        Vec3 from = null;
        for (int i = Math.max(0, step - 1); i < steps.size(); i++) {
            ParkourState s = steps.get(i).after();
            Vec3 to = new Vec3(s.x, s.y + .05, s.z);
            if (from != null) Gizmos.line(from, to, 0xDD5CE1E6, 2.2f);
            from = to;
        }
    }

    private void say(LocalPlayer p, String text) {
        p.sendSystemMessage(VibeChat.prefix().append(Component.literal(text)));
    }

    private void stopSearch() {
        cancelled.set(true);
        search = null;
    }

    private void stop() {
        plan = null;
        step = 0;
        still = 0;
        MoveFix.release(OWNER);
    }

    private void reset() {
        if (plan != null) stop();
        if (search != null) stopSearch();
        finished.clear();
        unsolved.clear();
        failures = wait = still = 0;
        world = null;
    }
}
