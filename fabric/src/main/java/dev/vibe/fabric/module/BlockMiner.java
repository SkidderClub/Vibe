package dev.vibe.fabric.module;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.mixin.LocalPlayerRotationAccess;
import dev.vibe.inventory.ItemSwitching;
import java.util.ArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Holds the attack key on one block at a time, with the best hotbar tool and the rotation the server already has. */
final class BlockMiner {
    private final ItemSwitching switching;
    private BlockPos mining;
    private boolean holding;
    private ClientLevel world;
    /** Stays selected between blocks. Switching back each time would flicker through the hotbar. */
    private HotbarSwitches.Lease held;

    BlockMiner(ItemSwitching switching) { this.switching = switching; }

    BlockPos mining() { return mining; }

    /** Vanilla stops block breaking whenever the attack key is up. */
    boolean ownsMining(Minecraft client) {
        return mining != null && client.level == world && !client.options.keyAttack.isDown();
    }

    /** A visible point on the block within reach, or null. */
    static BlockHitResult aim(ClientLevel level, LocalPlayer player, BlockPos pos, double reach) {
        var shape = level.getBlockState(pos).getShape(level, pos);
        if (shape.isEmpty()) return null;
        AABB box = shape.bounds().move(pos);
        Vec3 eyes = player.getEyePosition(), center = box.getCenter();
        var points = new ArrayList<Vec3>();
        for (double spread : new double[]{0, .35}) for (Direction side : Direction.values()) {
            Vec3 normal = Vec3.atLowerCornerOf(side.getUnitVec3i());
            Vec3 face = center.add(normal.x * box.getXsize() * .49, normal.y * box.getYsize() * .49, normal.z * box.getZsize() * .49);
            if (eyes.subtract(face).dot(normal) <= 0) continue;
            if (spread == 0) { points.add(face); continue; }
            for (int a = -1; a <= 1; a += 2) for (int b = -1; b <= 1; b += 2) {
                double x = a * spread, y = b * spread;
                points.add(switch (side.getAxis()) {
                    case X -> face.add(0, x * box.getYsize(), y * box.getZsize());
                    case Y -> face.add(x * box.getXsize(), 0, y * box.getZsize());
                    case Z -> face.add(x * box.getXsize(), y * box.getYsize(), 0);
                });
            }
        }
        points.add(center);
        for (Vec3 point : points) {
            var hit = trace(level, player, eyes, point);
            if (hits(hit, pos) && hit.getLocation().distanceToSqr(eyes) <= reach * reach) return hit;
        }
        return null;
    }

    /** One tick of mining. True once the block is gone. */
    boolean mine(Minecraft client, LocalPlayer player, BlockPos pos, double reach) {
        ClientLevel level = client.level;
        var sent = (LocalPlayerRotationAccess)player;
        Vec3 eyes = player.getEyePosition();
        Vec3 look = Vec3.directionFromRotation(sent.vibe$lastSentPitch(), sent.vibe$lastSentYaw());
        var hit = trace(level, player, eyes, eyes.add(look.scale(reach)));
        // The aim is still turning towards the block.
        if (!hits(hit, pos)) return false;
        BlockState before = level.getBlockState(pos);
        if (mining != null && !mining.equals(pos)) stop(client);
        if (!hold(client, player, toolSlot(player, before))) return false;
        boolean clicked = held == null ? NativeInput.mine(client, hit, holding)
                : held.perform(() -> NativeInput.mine(client, hit, holding));
        if (!clicked) return false;
        mining = pos.immutable();
        world = level;
        holding = true;
        if (level.getBlockState(pos).is(before.getBlock())) return false;
        stop(client);
        holding = true;
        return true;
    }

    void stop(Minecraft client) {
        if (mining != null && client.gameMode != null && client.player != null && client.level == world
                && !client.options.keyAttack.isDown()) client.gameMode.stopDestroyBlock();
        mining = null;
        world = null;
        holding = false;
    }

    void releaseItem() {
        if (held == null) return;
        held.close();
        held = null;
    }

    /** False when the block would take the slow bare-hand speed and drop nothing. */
    boolean hasTool(LocalPlayer player, BlockState state) {
        int slot = toolSlot(player, state);
        return slot >= 0 && (!state.requiresCorrectToolForDrops()
                || player.getInventory().getItem(slot).isCorrectToolForDrops(state));
    }

    private int toolSlot(LocalPlayer player, BlockState state) {
        var inventory = player.getInventory();
        int current = held != null && held.valid() ? held.slot() : inventory.getSelectedSlot();
        for (int i = 0; i < 9 && !mines(inventory.getItem(current)); i++) if (mines(inventory.getItem(i))) current = i;
        if (!mines(inventory.getItem(current))) return -1;
        int best = VibeFabric.MODULES.world.autoToolAndWater.bestToolForBlock(player, state);
        return mines(inventory.getItem(best))
                && inventory.getItem(best).getDestroySpeed(state) > inventory.getItem(current).getDestroySpeed(state) ? best : current;
    }

    /** Spears stab instead of breaking the block. */
    private static boolean mines(ItemStack stack) { return !stack.has(DataComponents.PIERCING_WEAPON); }

    private boolean hold(Minecraft client, LocalPlayer player, int slot) {
        if (slot < 0) return false;
        if (held != null && held.valid() && held.slot() == slot) return true;
        releaseItem();
        if (slot == player.getInventory().getSelectedSlot()) return HotbarSwitches.selectedSlot(client) == slot;
        held = HotbarSwitches.acquire(client, switching, slot);
        return held != null;
    }

    private static boolean hits(BlockHitResult hit, BlockPos pos) {
        return hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(pos);
    }

    private static BlockHitResult trace(ClientLevel level, LocalPlayer player, Vec3 from, Vec3 to) {
        return level.clip(new ClipContext(from, to, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
    }
}