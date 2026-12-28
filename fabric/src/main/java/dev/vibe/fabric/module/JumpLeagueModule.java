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
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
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

/** Plans the way from a gold start plate to its emerald block and then presses the keys for it. */
public final class JumpLeagueModule {
    public static final String OWNER = "jumpleague";
    private static final int RANGE = 8, SIDE = 24, UP = 30, DOWN = 24, STILL = 2, ATTEMPTS = 4, TRIES = 3;
    private static final double TOLERANCE = .002;

    public final Option rotateCamera = Option.toggle("Rotate Camera", false);
    public final Option rotationSpeed = Option.number("Rotation Speed", 90, 15, 180, 5);
    public final Option enderChests = Option.toggle("Ender Chests", false);
    public final Option showPath = Option.toggle("Show Path", true);
    public final Option searchTime = Option.number("Search Time", 30, 5, 120, 5);
    public final Module module = Modules.toggle("Jump League", "Movement",
            "Runs the parkour from a gold start plate to the emerald block", false,
            rotateCamera, rotationSpeed, enderChests, showPath, searchTime);

    /** What to plan for: the goals in order, the last one is the emerald block. */
    private record Course(BlockPos emerald, List<ParkourGoal> goals) { }
    private record Plan(Course course, Vec3 start, float yaw, float turn, ParkourSolver.Result result) { }

    private final Set<BlockPos> finished = new HashSet<>(), looted = new HashSet<>();
    private final Map<BlockPos, Integer> tries = new HashMap<>();
    private final EnderChestStop chest = new EnderChestStop();
    private ClientLevel world;
    private Vec3 last = Vec3.ZERO;
    private CompletableFuture<Plan> search;
    private AtomicBoolean cancelled = new AtomicBoolean();
    private Plan plan, known;
    private Vec3 searchStart;
    private int step, stop, still, wait, failures;

    /** True while the module holds the keys. */
    public boolean running() { return plan != null; }

    public void tick(Minecraft client) {
        LocalPlayer p = client.player;
        if (!module.active() || p == null || client.level == null || !MovementSupport.playing(client)) { reset(); return; }
        if (world != client.level) { reset(); world = client.level; }
        Vec3 now = p.position();
        double moved = now.distanceToSqr(last);
        // A new module or a teleport back to the start.
        if (moved > 64) { finished.clear(); tries.clear(); looted.clear(); wait = 0; }
        still = p.onGround() && moved < 1e-8 ? still + 1 : 0;
        last = now;
        if (wait > 0) wait--;
        if (plan != null) {
            if (atChest()) chest.tick(client, p);
            return;
        }
        if (search != null) {
            if (now.distanceToSqr(searchStart) > 1e-6) stopSearch();
            else if (search.isDone()) take(p);
            return;
        }
        if (still >= STILL && wait == 0 && able(client)) begin(client.level, p);
    }

    /** Freecam and the screens GUI Move allows don't get in the way, because the module presses the keys itself. */
    private static boolean able(Minecraft client) {
        return client.player != null && client.level != null && client.player.isAlive() && !client.player.isPassenger()
                && VibeFabric.MODULES.guiMove.permitsRotation(client.gui.screen());
    }

    private void begin(ClientLevel level, LocalPlayer p) {
        wait = 5;
        Course course = course(level, p);
        if (course == null) return;
        float turn = rotationSpeed.number();
        // Back at the start after a fall: the way is known already.
        if (known != null && known.course().equals(course) && known.turn() == turn && known.start().distanceToSqr(p.position()) < 1e-6) {
            run(known);
            return;
        }
        float yaw = MoveFix.angles(p).yaw();
        searchStart = p.position();
        ParkourState start = new ParkourState(p.getX(), p.getY(), p.getZ());
        start.vy = p.getDeltaMovement().y;
        start.sprinting = p.isSprinting();
        start.yaw = yaw;
        BlockPos min = p.blockPosition(), max = min;
        for (ParkourGoal goal : course.goals()) {
            BlockPos at = new BlockPos(goal.x(), goal.y(), goal.z());
            min = BlockPos.min(min, at);
            max = BlockPos.max(max, at);
        }
        min = min.offset(-SIDE, -DOWN, -SIDE).atY(Math.max(level.getMinY(), min.getY() - DOWN));
        max = max.offset(SIDE, UP, SIDE).atY(Math.min(level.getMaxY(), max.getY() + UP));
        var blocks = ParkourBlocks.copy(level, CollisionContext.of(p), min, max);
        var physics = new ParkourPhysics(blocks, pace(p), (float)p.getAttributeValue(Attributes.JUMP_STRENGTH) + p.getJumpBoostPower(),
                p.getAttributeValue(Attributes.GRAVITY), turn);
        AtomicBoolean stopped = cancelled = new AtomicBoolean();
        long end = System.nanoTime() + searchTime.number() * 1_000_000_000L;
        Vec3 from = searchStart;
        search = CompletableFuture.supplyAsync(() -> new Plan(course, from, yaw, turn,
                        ParkourSolver.solve(physics, start, course.goals(), () -> stopped.get() || System.nanoTime() > end)),
                task -> Thread.ofPlatform().daemon().name("Vibe parkour search").priority(Thread.NORM_PRIORITY - 1).start(task));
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
        Plan done;
        try { done = search.join(); }
        catch (RuntimeException error) {
            VibeFabric.LOGGER.error("Could not search the parkour", error);
            done = null;
        }
        search = null;
        if (done == null) { wait = 100; return; }
        if (done.result().found()) {
            known = done;
            run(done);
        } else if (tries.merge(done.course().emerald(), 1, Integer::sum) < TRIES) {
            // Parts of the course may not have arrived from the server yet.
            wait = 20;
        } else say(p, done.result().reason());
    }

    private void run(Plan next) {
        plan = next;
        step = stop = 0;
        chest.reset();
    }

    private boolean atChest() {
        if (stop >= plan.result().ends().length) return false;
        ParkourGoal goal = plan.course().goals().get(stop);
        return goal.visit() && step == plan.result().ends()[stop];
    }

    /** The start plate, the ender chests and the emerald block that belong together, as far as they are still ahead. */
    private Course course(ClientLevel level, LocalPlayer p) {
        List<BlockPos> starts = new ArrayList<>(), ends = new ArrayList<>(), chests = new ArrayList<>();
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
                    BlockPos pos = new BlockPos((x << 4) + dx, base + y, (z << 4) + dz);
                    if (state.is(Blocks.EMERALD_BLOCK)) ends.add(pos);
                    else if (state.is(Blocks.ENDER_CHEST)) chests.add(pos);
                    else if (state.is(Blocks.GOLD_BLOCK) && level.getBlockState(pos.above()).is(BlockTags.PRESSURE_PLATES)) starts.add(pos);
                }
            }
        }
        Vec3 at = p.position();
        BlockPos gold = starts.stream().min(Comparator.comparingDouble(s -> s.distToCenterSqr(at))).orElse(null);
        if (gold == null) return null;
        // Modules can lie side by side. The one that goes with this start is the least to the side of it.
        Vec3 ahead = Vec3.atCenterOf(gold).subtract(at).multiply(1, 0, 1);
        Vec3 heading = ahead.length() > 2 ? ahead.normalize() : Vec3.ZERO;
        BlockPos emerald = ends.stream().filter(e -> !finished.contains(e) && tries.getOrDefault(e, 0) < TRIES)
                .min(Comparator.comparingDouble(e -> aside(Vec3.atCenterOf(e).subtract(at), heading))).orElse(null);
        if (emerald == null) return null;
        List<ParkourGoal> goals = new ArrayList<>();
        Vec3 way = Vec3.atCenterOf(emerald).subtract(Vec3.atCenterOf(gold));
        if (at.subtract(Vec3.atCenterOf(gold)).dot(way) < 0 && ahead.length() < 24) goals.add(new ParkourGoal(gold.getX(), gold.getY(), gold.getZ(), false));
        if (enderChests.on()) {
            double from = Math.max(0, at.subtract(Vec3.atCenterOf(gold)).dot(way)), length = way.lengthSqr();
            chests.removeIf(c -> {
                Vec3 to = Vec3.atCenterOf(c).subtract(Vec3.atCenterOf(gold));
                double along = to.dot(way);
                return looted.contains(c) || along <= from || along > length * 1.1 || to.subtract(way.scale(along / length)).length() > SIDE;
            });
            chests.sort(Comparator.comparingDouble(c -> Vec3.atCenterOf(c).dot(way)));
            for (BlockPos c : chests) goals.add(new ParkourGoal(c.getX(), c.getY(), c.getZ(), true));
        }
        goals.add(new ParkourGoal(emerald.getX(), emerald.getY(), emerald.getZ(), false));
        return new Course(emerald, goals);
    }

    private static double aside(Vec3 to, Vec3 heading) {
        double along = to.dot(heading);
        return heading == Vec3.ZERO ? to.length() : to.subtract(heading.scale(along)).horizontalDistance() * 4 + Math.abs(along) + (along < 0 ? 1000 : 0);
    }

    /** Presses the planned keys, as long as the player is exactly where the plan put them. */
    public void input(LocalPlayer p) {
        if (plan == null || !module.active()) return;
        List<ParkourSolver.Step> steps = plan.result().steps();
        int[] ends = plan.result().ends();
        ParkourState expected = step == 0 ? null : steps.get(step - 1).after();
        double off = expected == null ? p.position().distanceTo(plan.start()) : expected.distance(p.getX(), p.getY(), p.getZ());
        if (off > TOLERANCE) {
            // Falling back to the start is part of the game. Being pushed off course again and again is not.
            boolean strayed = step > 0 && off < 8;
            stop();
            known = null;
            if (strayed && ++failures >= ATTEMPTS) {
                failures = 0;
                wait = 200;
                say(p, "The server keeps moving you, trying again in 10 seconds");
            }
            return;
        }
        while (stop < ends.length && (ends[stop] < step || ends[stop] == step && !plan.course().goals().get(stop).visit())) stop++;
        if (atChest()) {
            ParkourGoal goal = plan.course().goals().get(stop);
            BlockPos pos = new BlockPos(goal.x(), goal.y(), goal.z());
            p.input.keyPresses = Input.EMPTY;
            if (!chest.done(pos)) { chest.aim(p, pos, rotationSpeed.number(), camera()); return; }
            looted.add(pos);
            stop++;
        }
        if (step == steps.size()) {
            finished.add(plan.course().emerald());
            failures = 0;
            stop();
            return;
        }
        if (!able(Minecraft.getInstance())) { stop(); return; }
        // The plan counts on a turn that starts from here.
        float yaw = expected == null ? plan.yaw() : expected.yaw;
        boolean starting = step == 0 || stop > 0 && ends[stop - 1] == step && plan.course().goals().get(stop - 1).visit();
        if (starting && plan.turn() < 180 && Math.abs(Mth.wrapDegrees(yaw - MoveFix.angles(p).yaw())) > .01f) {
            p.input.keyPresses = Input.EMPTY;
            if (!turn(p, yaw, p.getXRot(), plan.turn(), camera())) stop();
            return;
        }
        ParkourInput next = steps.get(step).input();
        if (next.forward() && !turn(p, next.yaw(), p.getXRot(), 180, camera())) { stop(); return; }
        p.input.keyPresses = new Input(next.forward(), false, false, false, next.jump(), false, next.forward());
        step++;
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
        step = stop = still = 0;
        chest.reset();
        MoveFix.release(OWNER);
    }

    private void reset() {
        if (plan != null) stop();
        if (search != null) stopSearch();
        finished.clear();
        tries.clear();
        looted.clear();
        known = null;
        failures = wait = still = 0;
        world = null;
    }
}
