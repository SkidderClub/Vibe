package dev.vibe.fabric.render;

import dev.vibe.fabric.mixin.DestroyProgressAccess;
import java.lang.ref.WeakReference;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/** Read the native mining attempt and briefly show successful instant breaks. */
public final class MiningVisuals {
    public record Attempt(BlockPos pos, float progress) { }
    private static WeakReference<ClientLevel> completedLevel = new WeakReference<>(null);
    private static BlockPos completedPos;
    private static long completedUntil;
    private static WeakReference<ClientLevel> continuedLevel = new WeakReference<>(null);
    private static BlockPos continuedPos;

    private MiningVisuals() { }

    public static Attempt active(Minecraft client) {
        if (client.level == null || client.gameMode == null) return null;
        var access = (DestroyProgressAccess)client.gameMode;
        BlockPos pos = access.vibe$destroyBlockPos();
        if (pos == null || client.level.getBlockState(pos).isAir()) return null;
        float progress = Math.clamp(access.vibe$progress(), 0, 1);
        // The native held-mining path can increment progress at the last broken position without setting isDestroying.
        boolean continuing = client.level == continuedLevel.get() && pos.equals(continuedPos) && progress > 0;
        return client.gameMode.isDestroying() || continuing ? new Attempt(pos, progress) : null;
    }

    public static void continued(ClientLevel level, BlockPos pos) {
        if (level != continuedLevel.get()) continuedLevel = new WeakReference<>(level);
        continuedPos = pos.immutable();
    }

    public static void stopped() { continuedPos = null; }

    public static void completed(ClientLevel level, BlockPos pos) {
        stopped();
        completedLevel = new WeakReference<>(level);
        completedPos = pos.immutable();
        completedUntil = System.nanoTime() + 125_000_000L;
    }

    public static float crosshair(Minecraft client) {
        var active = active(client);
        if (client.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
            if (active != null && active.pos().equals(hit.getBlockPos())) return active.progress();
            if (!hit.getBlockPos().equals(completedPos)) return -1;
        } else if (active != null || client.hitResult != null && client.hitResult.getType() == HitResult.Type.ENTITY) return -1;
        return client.level != null && client.level == completedLevel.get() && System.nanoTime() < completedUntil ? 1 : -1;
    }
}
