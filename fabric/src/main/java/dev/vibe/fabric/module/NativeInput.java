package dev.vibe.fabric.module;

import dev.vibe.fabric.mixin.AttackInputAccess;
import dev.vibe.fabric.mixin.LocalPlayerRotationAccess;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;

/** Clicks for automatic modules that send the same packets and swings as the attack and use keys. */
final class NativeInput {
    private NativeInput() { }

    /** One use click on a block. The item is never used in the air when the block ignores it. */
    static boolean use(Minecraft client, LocalPlayer player, InteractionHand hand, BlockHitResult hit) {
        var stack = player.getItemInHand(hand);
        if (player.isHandsBusy() || player.getCooldowns().isOnCooldown(stack)
                || !stack.isItemEnabled(client.level.enabledFeatures())) return false;
        var animation = stack.getInteractAnimation();
        int count = stack.getCount();
        var result = client.gameMode.useItemOn(player, hand, hit);
        if (result instanceof InteractionResult.Success success
                && success.swingSource() == InteractionResult.SwingSource.PREDICTED) {
            player.swing(hand, animation, false);
            if (!stack.isEmpty() && (stack.getCount() != count || player.hasInfiniteMaterials())) player.itemUsed(hand);
        }
        return result.consumesAction();
    }

    /** One use click on an entity. */
    static boolean interact(Minecraft client, LocalPlayer player, InteractionHand hand, EntityHitResult hit) {
        var animation = player.getItemInHand(hand).getInteractAnimation();
        var result = client.gameMode.interact(player, hit.getEntity(), hit, hand);
        if (result instanceof InteractionResult.Success success
                && success.swingSource() == InteractionResult.SwingSource.PREDICTED) player.swing(hand, animation, false);
        return result.consumesAction();
    }

    /**
     * One tick of holding the attack key on a block. Vanilla's own methods run, so the start, stop,
     * swing and 26.4 punch packets keep their native order.
     */
    static boolean mine(Minecraft client, BlockHitResult hit) { return mine(client, hit, false); }

    /** A key that is still held from the last block waits out vanilla's pause instead of clicking again. */
    static boolean mine(Minecraft client, BlockHitResult hit, boolean held) {
        if (client.player.isHandsBusy()) return false;
        boolean started = held || client.gameMode.isDestroying();
        if (!started && client.missTime > 0) return false;
        var previousHit = client.hitResult;
        var previousPick = client.crosshairPickEntity;
        try {
            client.hitResult = hit;
            client.crosshairPickEntity = null;
            if (started) ((AttackInputAccess)client).vibe$continueAttack(true);
            else ((AttackInputAccess)client).vibe$startAttack();
            return true;
        } finally {
            client.hitResult = previousHit;
            client.crosshairPickEntity = previousPick;
        }
    }

    /** Predict an interaction with the rotation the server already has, then restore the camera. */
    static <T> T withSentRotation(LocalPlayer player, Supplier<T> action) {
        float yaw = player.getYRot(), pitch = player.getXRot();
        var sent = (LocalPlayerRotationAccess)player;
        try {
            player.setYRot(sent.vibe$lastSentYaw());
            player.setXRot(sent.vibe$lastSentPitch());
            return action.get();
        } finally {
            player.setYRot(yaw);
            player.setXRot(pitch);
        }
    }
}
