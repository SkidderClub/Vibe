package dev.vibe.fabric.module;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.rotation.MoveFix;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CarpetBlock;
import net.minecraft.world.level.block.WebBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

/** Shared 26.4 movement helpers matching Legacy's AacMovementSupport, RewoundVoid, and TeleportDestination. */
public final class MovementSupport {
    private MovementSupport() { }

    public static boolean controlling(Minecraft client) {
        return client.player != null && client.level != null && client.gui.screen() == null
                && client.mouseHandler.isMouseGrabbed() && client.player.isAlive()
                && !client.player.isPassenger() && !VibeFabric.CAMERA.flying();
    }

    public static boolean playing(Minecraft client) {
        return client.player != null && client.level != null && client.player.isAlive() && !client.player.isSpectator();
    }

    public static boolean moving(LocalPlayer player) {
        if (player == null) return false;
        Vec2 move = player.input.getMoveVector();
        return move.x != 0f || move.y != 0f;
    }

    public static boolean inLiquid(Player player) {
        return player != null && (player.isInWater() || player.isInLava());
    }

    public static boolean onCarpet(LocalPlayer player) {
        if (player == null || player.level() == null) return false;
        return player.level().getBlockState(player.blockPosition()).getBlock() instanceof CarpetBlock;
    }

    public static boolean inWeb(LocalPlayer player) {
        if (player == null || player.level() == null) return false;
        AABB box = player.getBoundingBox();
        BlockPos min = BlockPos.containing(box.minX, box.minY, box.minZ);
        BlockPos max = BlockPos.containing(box.maxX, box.maxY, box.maxZ);
        for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
            if (player.level().getBlockState(pos).getBlock() instanceof WebBlock) return true;
        }
        return false;
    }

    public static double horizontalSpeed(Player player) {
        if (player == null) return 0.0;
        Vec3 v = player.getDeltaMovement();
        return Math.hypot(v.x, v.z);
    }

    public static void stopXZ(LocalPlayer player) {
        if (player == null) return;
        Vec3 v = player.getDeltaMovement();
        player.setDeltaMovement(0.0, v.y, 0.0);
    }

    public static void stopY(LocalPlayer player) {
        if (player == null) return;
        Vec3 v = player.getDeltaMovement();
        player.setDeltaMovement(v.x, 0.0, v.z);
    }

    public static float directionYaw(LocalPlayer player) {
        Vec2 move = player.input.getMoveVector();
        float forward = move.y;
        float side = move.x;
        float yaw = MoveFix.angles(player).yaw();
        if ("Off".equals(VibeFabric.MODULES.correction.value())
                || "Prevent Backwards Sprinting".equals(VibeFabric.MODULES.correction.value())) {
            yaw = player.getYRot();
        }
        if (forward < 0.0f) {
            yaw += 180.0f;
            forward = -0.5f;
        } else if (forward > 0.0f) {
            forward = 0.5f;
        } else {
            forward = 1.0f;
        }
        if (side > 0.0f) yaw -= 90.0f * forward;
        else if (side < 0.0f) yaw += 90.0f * forward;
        return yaw;
    }

    public static void strafe(LocalPlayer player, double speed) {
        if (player == null || !moving(player)) return;
        double[] orbit = VibeFabric.MODULES.movement.targetStrafe.speedDirection();
        Vec3 v = player.getDeltaMovement();
        if (orbit != null) {
            player.setDeltaMovement(orbit[0] * speed, v.y, orbit[1] * speed);
            return;
        }
        double radians = Math.toRadians(directionYaw(player));
        player.setDeltaMovement(-Math.sin(radians) * speed, v.y, Math.cos(radians) * speed);
    }

    public static double speedPotionMultiplier(LocalPlayer player) {
        double mult = 1.0;
        var speed = player.getEffect(MobEffects.SPEED);
        if (speed != null) mult *= 1.0 + 0.2 * (speed.getAmplifier() + 1);
        var slow = player.getEffect(MobEffects.SLOWNESS);
        if (slow != null) mult /= 1.0 + 0.2 * (slow.getAmplifier() + 1);
        return mult;
    }

    public static boolean loaded(ClientLevel level, AABB bounds) {
        for (int x = Mth.floor(bounds.minX) >> 4; x <= Mth.floor(bounds.maxX) >> 4; x++) {
            for (int z = Mth.floor(bounds.minZ) >> 4; z <= Mth.floor(bounds.maxZ) >> 4; z++) {
                if (level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false) == null) return false;
            }
        }
        return true;
    }

    /** 20-tick gravity/drag void prediction matching Legacy's RewoundVoid. */
    public static boolean isInVoid(LocalPlayer player) {
        if (player == null || !(player.level() instanceof ClientLevel level)) return false;
        double x = player.getX(), y = player.getY(), z = player.getZ();
        int minY = level.getMinY();
        if (hasSupportBelow(level, x, y, z, minY)) return false;
        Vec3 v = player.getDeltaMovement();
        double mx = v.x, my = v.y, mz = v.z;
        for (int i = 0; i < 20 && y > minY - 64; i++) {
            x += (mx *= 0.91);
            y += (my = (my - 0.08) * 0.98);
            z += (mz *= 0.91);
            if (hasSupportBelow(level, x, y, z, minY)) return false;
            if (Math.abs(mx) < 0.003 && Math.abs(mz) < 0.003) break;
        }
        return true;
    }

    public static boolean hasCollisionWithin(LocalPlayer player, int ticks) {
        if (player == null || !(player.level() instanceof ClientLevel level)) return true;
        int minY = level.getMinY();
        double x = player.getX(), y = player.getY(), z = player.getZ();
        Vec3 v = player.getDeltaMovement();
        double mx = v.x, my = v.y, mz = v.z;
        for (int i = 0; i < Math.min(ticks, 80) && y > minY - 16; i++) {
            mx *= 0.91;
            my = (my - 0.08) * 0.98;
            mz *= 0.91;
            x += mx;
            y += my;
            z += mz;
            if (hasSupportBelow(level, x, y, z, minY)) return true;
        }
        return false;
    }

    private static boolean hasSupportBelow(ClientLevel level, double x, double y, double z, int minY) {
        int topY = Math.min(level.getMaxY() - 1, Mth.floor(y - 0.01));
        if (topY < minY) return false;
        for (int bx = Mth.floor(x - 0.3); bx <= Mth.floor(x + 0.3); bx++) {
            for (int bz = Mth.floor(z - 0.3); bz <= Mth.floor(z + 0.3); bz++) {
                if (level.getChunkSource().getChunk(bx >> 4, bz >> 4, ChunkStatus.FULL, false) == null) {
                    return true; // Unknown chunks must never be mistaken for confirmed void.
                }
                for (int by = topY; by >= minY; by--) {
                    BlockPos pos = new BlockPos(bx, by, bz);
                    BlockState state = level.getBlockState(pos);
                    if (!state.getFluidState().isEmpty() || !state.getCollisionShape(level, pos).isEmpty()) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** Block raycast clamped to loaded chunks, matching Legacy's TeleportDestination.look. */
    public static BlockHitResult lookBlock(ClientLevel level, LocalPlayer player, Vec3 eyes, Vec3 direction, double range) {
        Vec3 end = eyes.add(direction.scale(range));
        if (!rayAreaLoaded(level, eyes, end)) {
            double low = 0, high = range;
            for (int i = 0; i < 12; i++) {
                double mid = (low + high) * 0.5;
                if (rayAreaLoaded(level, eyes, eyes.add(direction.scale(mid)))) low = mid;
                else high = mid;
            }
            if (low < 0.01) return null;
            end = eyes.add(direction.scale(Math.max(0.0, low - 0.001)));
        }
        HitResult hit = level.clip(new ClipContext(eyes, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        return hit instanceof BlockHitResult block && block.getType() == HitResult.Type.BLOCK ? block : null;
    }

    private static boolean rayAreaLoaded(ClientLevel level, Vec3 from, Vec3 to) {
        return loaded(level, new AABB(from, to).inflate(1, 0, 1));
    }

    /** Computes a clear standing coordinate on top of a block's actual collision shape. */
    public static Vec3 landingAbove(ClientLevel level, LocalPlayer player, BlockPos pos) {
        if (pos == null) return null;
        AABB area = new AABB(pos.getX() - 1, pos.getY() - 0.01, pos.getZ() - 1,
                pos.getX() + 2, pos.getY() + 2, pos.getZ() + 2);
        if (!loaded(level, area)) return null;
        BlockState state = level.getBlockState(pos);
        if (!state.getFluidState().isEmpty() || state.is(Blocks.FIRE) || state.is(Blocks.SOUL_FIRE) || state.is(Blocks.CACTUS)) {
            return null;
        }
        var shape = state.getCollisionShape(level, pos);
        if (shape.isEmpty()) return null;
        double x = pos.getX() + 0.5, z = pos.getZ() + 0.5, y = Double.NaN;
        for (AABB box : shape.toAabbs()) {
            AABB worldBox = box.move(pos);
            if (x >= worldBox.minX && x <= worldBox.maxX && z >= worldBox.minZ && z <= worldBox.maxZ) {
                y = Double.isNaN(y) ? worldBox.maxY : Math.max(y, worldBox.maxY);
            }
        }
        if (Double.isNaN(y) || y < level.getMinY() || y + player.getBbHeight() > level.getMaxY()) return null;
        double half = Math.max(0.3, player.getBbWidth() * 0.5);
        AABB body = new AABB(x - half, y + 0.001, z - half, x + half, y + player.getBbHeight(), z + half);
        if (!loaded(level, body.inflate(1, 0, 1))) return null;
        if (!level.getWorldBorder().isWithinBounds(BlockPos.containing(x, y, z))) return null;
        if (!level.noBlockCollision(player, body)) return null;
        BlockPos min = BlockPos.containing(body.minX, body.minY, body.minZ);
        BlockPos max = BlockPos.containing(body.maxX, body.maxY, body.maxZ);
        for (BlockPos cell : BlockPos.betweenClosed(min, max)) {
            BlockState b = level.getBlockState(cell);
            if (b.is(Blocks.LAVA) || b.is(Blocks.FIRE) || b.is(Blocks.SOUL_FIRE) || b.is(Blocks.CACTUS)) return null;
        }
        return new Vec3(x, y, z);
    }
}
