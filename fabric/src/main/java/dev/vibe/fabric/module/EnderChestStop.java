package dev.vibe.fabric.module;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.mixin.LocalPlayerRotationAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Clicks one ender chest that Jump League stands next to. Jump League servers then hand over the items at once. Where a chest
 * opens instead, it is emptied, by ChestStealer when that is on.
 */
final class EnderChestStop {
    /** Ticks to wait for an answer to the click, to get the chest into view, and the longest a chest may stay open. */
    private static final int ANSWER = 12, OPEN = 160, AIMING = 40;

    private BlockPos chest;
    private boolean opened, finished, clicked;
    private int wait, items, open, empty, aiming;
    /** Whether this server hands over the items without opening the chest. */
    private boolean direct;

    void forget() { reset(); direct = false; }

    void reset() {
        chest = null;
        opened = finished = clicked = false;
        wait = items = open = empty = aiming = 0;
    }

    boolean done(BlockPos pos) {
        if (!pos.equals(chest)) { reset(); chest = pos; }
        if (!finished) return false;
        reset();
        return true;
    }

    void aim(LocalPlayer p, BlockPos pos, float speed, boolean camera) {
        if (opened || clicked) return;
        float[] to = CombatSupport.rotationsTo(p.getEyePosition(), Vec3.atLowerCornerOf(pos).add(.5, .44, .5));
        if (!JumpLeagueModule.turn(p, to[0], to[1], speed, camera) || ++aiming > AIMING) finished = true;
    }

    void tick(Minecraft client, LocalPlayer p) {
        if (chest == null || finished) return;
        if (p.containerMenu instanceof ChestMenu menu) {
            opened = true;
            empty(client, p, menu);
            return;
        }
        if (opened) { finished = true; return; }
        if (clicked) {
            if (items(p) != items) direct = finished = true;
            else finished = --wait <= 0;
            return;
        }
        if (client.gui.screen() != null) return;
        // Click with the rotation the server already knows.
        var sent = (LocalPlayerRotationAccess)p;
        Vec3 eyes = p.getEyePosition(), look = Vec3.directionFromRotation(sent.vibe$lastSentPitch(), sent.vibe$lastSentYaw());
        var hit = p.level().clip(new ClipContext(eyes, eyes.add(look.scale(p.blockInteractionRange())), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, p));
        if (hit.getType() != HitResult.Type.BLOCK || !hit.getBlockPos().equals(chest)) return;
        clicked = true;
        wait = ANSWER;
        items = items(p);
        NativeInput.withSentRotation(p, () -> NativeInput.use(client, p, InteractionHand.MAIN_HAND, hit));
        finished = direct;
    }

    private static int items(LocalPlayer p) {
        int items = 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) items += p.getInventory().getItem(i).getCount();
        return items;
    }

    private void empty(Minecraft client, LocalPlayer p, ChestMenu menu) {
        open++;
        int size = menu.getRowCount() * 9, full = -1;
        for (int i = 0; i < size && full < 0; i++) if (menu.getSlot(i).hasItem()) full = i;
        empty = full < 0 ? empty + 1 : 0;
        // The items arrive a moment after the chest itself.
        boolean over = open > OPEN || empty > 6;
        if (!VibeFabric.MODULES.world.inventory.loots(client)) {
            if (full >= 0 && open % 2 == 0) client.gameMode.handleContainerInput(menu.containerId, full, 0, ContainerInput.QUICK_MOVE, p);
            over |= p.getInventory().getFreeSlot() < 0;
        }
        if (over) p.closeContainer();
    }
}
