package dev.vibe.fabric.module;

import dev.vibe.combat.RotationMath;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.mixin.LocalPlayerRotationAccess;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.rotation.MoveFix;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Port of Legacy's Chest Aura. Each chest is opened once per world, and both halves of a double chest count as one. */
public final class ChestAura {
    private static final String OWNER = "chest_aura";

    public final Option enabled = Option.toggle("Chest Aura", false);
    public final Option range = Option.decimal("Aura Range", 4, 1, 5, .1).when(enabled::on);
    public final Option preAimRange = Option.decimal("Aura Pre-Aim Range", 4, 1, 7, .1).when(enabled::on);
    public final Option speed = Option.number("Aura Rotation Speed", 90, 5, 180, 1).when(enabled::on);
    public final Option delay = Option.range("Aura Open Delay (ms)", 250, 400, 100, 2000, 10).when(enabled::on);
    public final Option walls = Option.toggle("Aura Through Walls", false).when(enabled::on);
    public final Option checkLid = Option.toggle("Aura Check Lid", true).when(enabled::on);
    public final Option pauseCombat = Option.toggle("Aura Pause In Combat", true).when(enabled::on);

    private final BooleanSupplier stealer;
    private final Set<BlockPos> attempted = new HashSet<>();
    private ClientLevel world;
    private BlockPos target;
    private long next;

    ChestAura(BooleanSupplier stealer) { this.stealer = stealer; }

    List<Option> options() {
        return List.of(enabled, range, preAimRange, speed, delay, walls, checkLid, pauseCombat);
    }

    public void prepare(Minecraft client) {
        target = null;
        if (world != client.level) {
            world = client.level;
            attempted.clear();
            next = 0;
        }
        // Turning the module or the aura off and on again allows the same chests to be opened once more.
        if (!stealer.getAsBoolean() || !enabled.on()) attempted.clear();
        LocalPlayer player = client.player;
        if (!canAct(client) || now() < next || MoveFix.hasOtherRotationOwner(OWNER)) {
            MoveFix.release(OWNER);
            return;
        }
        Vec3 aim = nearest(player);
        if (aim == null) {
            next = now() + 150;
            MoveFix.release(OWNER);
            return;
        }
        var current = MoveFix.angles(player);
        float[] wanted = CombatSupport.rotationsTo(player.getEyePosition(), aim);
        float limit = speed.number();
        if (!MoveFix.requestFallback(player, OWNER,
                current.yaw() + Math.clamp(RotationMath.difference(wanted[0], current.yaw()), -limit, limit),
                current.pitch() + Math.clamp(wanted[1] - current.pitch(), -limit, limit))) target = null;
    }

    /** Click during input handling, using the rotation from the previous movement packet. */
    public void input(Minecraft client) {
        BlockPos pos = target;
        target = null;
        LocalPlayer player = client.player;
        if (pos == null || world != client.level || !MoveFix.ownsRotation(OWNER) || !canAct(client) || !eligible(pos)) return;
        var sent = (LocalPlayerRotationAccess)player;
        Vec3 eyes = player.getEyePosition();
        Vec3 look = Vec3.directionFromRotation(sent.vibe$lastSentPitch(), sent.vibe$lastSentYaw());
        BlockHitResult hit = trace(player, pos, eyes, eyes.add(look.scale(reach(player))));
        if (hit == null) return;
        attempted.add(pos);
        BlockPos other = otherHalf(pos);
        if (other != null) attempted.add(other);
        next = now() + InventoryAutomationModules.sample(delay);
        NativeInput.withSentRotation(player, () -> NativeInput.use(client, player, InteractionHand.MAIN_HAND, hit));
        MoveFix.release(OWNER);
    }

    private boolean canAct(Minecraft client) {
        var modules = VibeFabric.MODULES;
        return stealer.getAsBoolean() && enabled.on() && MovementSupport.controlling(client) && client.gameMode != null
                && !client.player.isSpectator() && client.getCameraEntity() == client.player
                && client.player.containerMenu == client.player.inventoryMenu
                && !client.player.isUsingItem() && !client.player.isHandsBusy() && !client.player.isSecondaryUseActive()
                && !client.options.keyAttack.isDown() && !client.options.keyUse.isDown() && !client.gameMode.isDestroying()
                && !RewoundPitModule.reservesActions() && !modules.movement.elytraSwap.busy() && !modules.autoSeller.busy()
                && !modules.world.bed.ownsMining(client) && !modules.builder.ownsMining(client)
                && !modules.world.scaffoldAndBlockIn.scaffold.active() && !modules.combat.shieldBreaker.busy()
                && !(pauseCombat.on() && modules.combat.auraHasTarget());
    }

    private Vec3 nearest(LocalPlayer player) {
        Vec3 eyes = player.getEyePosition(), aim = null;
        double search = Math.max(reach(player), preAimRange.decimal()), nearest = search * search;
        int blocks = (int)Math.ceil(search) + 1;
        BlockPos origin = BlockPos.containing(eyes);
        for (int x = origin.getX() - blocks >> 4; x <= origin.getX() + blocks >> 4; x++) {
            for (int z = origin.getZ() - blocks >> 4; z <= origin.getZ() + blocks >> 4; z++) {
                if (!world.hasChunk(x, z)) continue;
                for (var entity : world.getChunk(x, z).getBlockEntities().values()) {
                    BlockPos pos = entity.getBlockPos();
                    if (!(entity instanceof ChestBlockEntity) || entity.isRemoved()
                            || eyes.distanceToSqr(Vec3.atCenterOf(pos)) > (search + 1) * (search + 1) || !eligible(pos)) continue;
                    Vec3 point = aimPoint(player, pos, eyes);
                    if (point == null || eyes.distanceToSqr(point) > nearest) continue;
                    nearest = eyes.distanceToSqr(point);
                    aim = point;
                    target = pos.immutable();
                }
            }
        }
        return aim;
    }

    private Vec3 aimPoint(LocalPlayer player, BlockPos pos, Vec3 eyes) {
        Vec3 center = Vec3.atLowerCornerOf(pos).add(.5, .44, .5);
        var hit = trace(player, pos, eyes, center);
        if (hit != null) return hit.getLocation();
        for (Direction side : Direction.values()) {
            if (side == Direction.DOWN) continue;
            hit = trace(player, pos, eyes, center.add(side.getStepX() * .35, side.getStepY() * .35, side.getStepZ() * .35));
            if (hit != null) return hit.getLocation();
        }
        return null;
    }

    private BlockHitResult trace(LocalPlayer player, BlockPos pos, Vec3 eyes, Vec3 end) {
        var hit = walls.on() ? world.getBlockState(pos).getShape(world, pos).clip(eyes, end, pos)
                : world.clip(new ClipContext(eyes, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        return hit != null && hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(pos) ? hit : null;
    }

    private boolean eligible(BlockPos pos) {
        if (attempted.contains(pos) || !(world.getBlockState(pos).getBlock() instanceof ChestBlock) || blocked(pos)) return false;
        BlockPos other = otherHalf(pos);
        return other == null || !attempted.contains(other) && !blocked(other);
    }

    private boolean blocked(BlockPos pos) { return checkLid.on() && ChestBlock.isChestBlockedAt(world, pos); }

    private BlockPos otherHalf(BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        return state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE
                ? ChestBlock.getConnectedBlockPos(pos, state) : null;
    }

    private double reach(LocalPlayer player) { return Math.min(range.decimal(), player.blockInteractionRange()); }
    private static long now() { return System.nanoTime() / 1_000_000L; }
}
