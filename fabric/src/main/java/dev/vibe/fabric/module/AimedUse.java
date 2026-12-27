package dev.vibe.fabric.module;

import dev.vibe.combat.RotationMath;
import dev.vibe.fabric.mixin.LocalPlayerRotationAccess;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.rotation.MoveFix;
import dev.vibe.inventory.ItemSwitching;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Turns to one animal or block at a time and right-clicks it with a hotbar item. */
final class AimedUse {
    private static final int HOLD_TICKS = 20, MAX_AIMS = 24;

    /** An entity, or a block when there is none, and the items that work on it. */
    record Job(Entity entity, BlockPos block, Predicate<ItemStack> item) { }
    private record Aim(Job job, Vec3 point) { }

    final Option range, rotate, rotationSpeed, delay, raycast;
    final ItemSwitching switching;
    private final String owner;
    private final HeldItem held;
    private final List<Option> options = new ArrayList<>();
    private LocalPlayer player;
    private ClientLevel world;
    private Aim pending;
    private int idleTicks;
    private long next;

    AimedUse(String owner, String delayLabel, double reach) {
        this.owner = owner;
        range = Option.decimal("Range", reach, 1, 6, .1);
        rotate = Option.toggle("Rotate", true);
        rotationSpeed = Option.number("Rotation Speed", 45, 1, 180, 1).when(rotate::on);
        delay = Option.range(delayLabel, 150, 300, 0, 2000, 10);
        raycast = Option.toggle("Raycast", true);
        options.addAll(List.of(range, delay, rotate, rotationSpeed, raycast));
        switching = new ItemSwitching(setting -> options.add(Option.legacy(setting)), "Silent");
        held = new HeldItem(switching);
    }

    Option[] options(Option... own) {
        var all = new ArrayList<>(List.of(own));
        all.addAll(options);
        return all.toArray(Option[]::new);
    }

    void prepare(Minecraft client, Module module, Function<LocalPlayer, List<Job>> work) {
        pending = null;
        if (!module.active() || client.player == null || player != client.player || world != client.level) {
            if (player != null) stop();
            player = null;
            if (!module.active() || client.player == null) return;
            player = client.player;
            world = client.level;
            next = 0;
        }
        if (!canAct(client) || MoveFix.hasOtherRotationOwner(owner)) {
            stop();
            return;
        }
        Aim aim = nearest(work.apply(player));
        if (aim == null) {
            MoveFix.release(owner);
            if (++idleTicks > HOLD_TICKS) held.release();
            return;
        }
        idleTicks = 0;
        if (!rotate.on()) MoveFix.release(owner);
        else if (!turn(aim.point())) return;
        pending = aim;
    }

    /** Click during input handling, using the rotation from the previous movement packet. */
    void input(Minecraft client, Module module, Consumer<Job> used) {
        Aim aim = pending;
        pending = null;
        long now = System.nanoTime();
        if (aim == null || now < next || !module.active() || client.player != player || client.level != world
                || rotate.on() && !MoveFix.ownsRotation(owner) || !canAct(client)) return;
        Job job = aim.job();
        HitResult hit = clicked(aim);
        if (hit == null || !held.hold(client, player, slotFor(job))) return;
        InteractionHand hand = job.item().test(player.getInventory().getItem(held.slot(player)))
                ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        held.perform(() -> NativeInput.withSentRotation(player, () -> hit instanceof EntityHitResult entity
                ? NativeInput.interact(client, player, hand, entity) : NativeInput.use(client, player, hand, (BlockHitResult)hit)));
        next = now + InventoryAutomationModules.sample(delay) * 1_000_000L;
        used.accept(job);
    }

    double reach(LocalPlayer player, boolean entity) {
        return Math.min(range.decimal(), entity ? player.entityInteractionRange() : player.blockInteractionRange());
    }

    boolean inReach(LocalPlayer player, Entity entity) {
        double reach = reach(player, true);
        return entity.getBoundingBox().distanceToSqr(player.getEyePosition()) <= reach * reach;
    }

    /** Whether the hotbar or the offhand has an item for a job. */
    boolean has(LocalPlayer player, Predicate<ItemStack> item) {
        return held.find(player, item) >= 0 || item.test(player.getOffhandItem());
    }

    private boolean canAct(Minecraft client) {
        return AutoFarmModule.handsFree(client) && !client.gameMode.isDestroying()
                && !dev.vibe.fabric.VibeFabric.MODULES.ownsMining(client);
    }

    /** The offhand saves a switch unless the main hand already has the item. */
    private int slotFor(Job job) {
        int current = held.slot(player);
        return !job.item().test(player.getInventory().getItem(current)) && job.item().test(player.getOffhandItem())
                ? current : held.find(player, job.item());
    }

    private Aim nearest(List<Job> jobs) {
        Vec3 eyes = player.getEyePosition();
        int current = held.slot(player);
        // Finish everything the held item can do before switching to another one.
        return jobs.stream().filter(job -> has(player, job.item()))
                .sorted(Comparator.<Job>comparingInt(job -> slotFor(job) == current ? 0 : 1)
                        .thenComparingDouble(job -> box(job).distanceToSqr(eyes)))
                .limit(MAX_AIMS).map(job -> aim(job, eyes)).filter(java.util.Objects::nonNull).findFirst().orElse(null);
    }

    private Aim aim(Job job, Vec3 eyes) {
        AABB box = box(job);
        double reach = reach(player, job.entity() != null);
        if (box.distanceToSqr(eyes) > reach * reach || !world.getWorldBorder().isWithinBounds(BlockPos.containing(box.getCenter()))) return null;
        AABB inner = box.deflate(box.getXsize() * .1, box.getYsize() * .1, box.getZsize() * .1);
        Vec3 center = box.getCenter();
        Vec3 near = new Vec3(Math.clamp(eyes.x, inner.minX, inner.maxX), Math.clamp(eyes.y, inner.minY, inner.maxY),
                Math.clamp(eyes.z, inner.minZ, inner.maxZ));
        var points = new ArrayList<>(List.of(center, near, center.with(Direction.Axis.Y, inner.maxY)));
        // Something else may cover the middle.
        for (double x : new double[]{inner.minX, inner.maxX}) for (double z : new double[]{inner.minZ, inner.maxZ})
            points.add(new Vec3(x, center.y, z));
        for (Vec3 point : points) {
            if (!raycast.on()) return new Aim(job, near);
            if (accepts(job, trace(eyes, point.subtract(eyes).normalize(), reach))) return new Aim(job, point);
        }
        return null;
    }

    private AABB box(Job job) {
        if (job.entity() != null) return job.entity().getBoundingBox();
        var shape = world.getBlockState(job.block()).getShape(world, job.block());
        return shape.isEmpty() ? new AABB(job.block()) : shape.bounds().move(job.block());
    }

    /** What the server will see under the crosshair, or null while the aim is still turning. */
    private HitResult clicked(Aim aim) {
        Job job = aim.job();
        Vec3 eyes = player.getEyePosition(), direction = aim.point().subtract(eyes).normalize();
        if (rotate.on()) {
            var sent = (LocalPlayerRotationAccess)player;
            float yaw = sent.vibe$lastSentYaw(), pitch = sent.vibe$lastSentPitch();
            float[] wanted = CombatSupport.rotationsTo(eyes, aim.point());
            if (!raycast.on() && (Math.abs(RotationMath.difference(wanted[0], yaw)) > 5 || Math.abs(wanted[1] - pitch) > 5)) return null;
            direction = Vec3.directionFromRotation(pitch, yaw);
        }
        if (raycast.on()) {
            HitResult hit = trace(eyes, direction, reach(player, job.entity() != null));
            return accepts(job, hit) ? hit : null;
        }
        return job.entity() != null ? new EntityHitResult(job.entity(), aim.point())
                : new BlockHitResult(aim.point(), Direction.getApproximateNearest(eyes.subtract(box(job).getCenter())), job.block(), false);
    }

    private static boolean accepts(Job job, HitResult hit) {
        if (job.entity() != null) return hit instanceof EntityHitResult entity && entity.getEntity() == job.entity();
        return hit instanceof BlockHitResult block && block.getType() == HitResult.Type.BLOCK && block.getBlockPos().equals(job.block());
    }

    private HitResult trace(Vec3 from, Vec3 direction, double reach) {
        Vec3 path = direction.scale(reach), to = from.add(path);
        var block = world.clip(new ClipContext(from, to, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        double limit = block.getType() == HitResult.Type.MISS ? reach * reach : block.getLocation().distanceToSqr(from);
        var entity = ProjectileUtil.getEntityHitResult(player, from, to, player.getBoundingBox().expandTowards(path).inflate(1),
                EntitySelector.CAN_BE_PICKED, limit);
        return entity == null ? block : entity;
    }

    private boolean turn(Vec3 point) {
        float[] wanted = CombatSupport.rotationsTo(player.getEyePosition(), point);
        var current = MoveFix.angles(player);
        float speed = rotationSpeed.number();
        return MoveFix.requestFallback(player, owner,
                current.yaw() + Math.clamp(RotationMath.difference(wanted[0], current.yaw()), -speed, speed),
                current.pitch() + Math.clamp(wanted[1] - current.pitch(), -speed, speed));
    }

    private void stop() {
        idleTicks = 0;
        held.release();
        MoveFix.release(owner);
    }
}
