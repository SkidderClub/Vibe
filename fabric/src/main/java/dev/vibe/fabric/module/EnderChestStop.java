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

/** Opens and empties one ender chest that Jump League stands next to. ChestStealer does the emptying when it is on. */
final class EnderChestStop {
    /** Ticks before the next click, clicks before giving up, and the longest a chest may stay open. */
    private static final int AGAIN = 12, CLICKS = 3, OPEN = 160, AIMING = 40;

    private BlockPos chest;
    private boolean opened, finished;
    private int pause, clicks, open, empty, aiming;

    void reset() {
        chest = null;
        opened = finished = false;
        pause = clicks = open = empty = aiming = 0;
    }

    boolean done(BlockPos pos) {
        if (!pos.equals(chest)) { reset(); chest = pos; }
        if (!finished) return false;
        reset();
        return true;
    }

    void aim(LocalPlayer p, BlockPos pos, float speed, boolean camera) {
        if (opened) return;
        float[] to = CombatSupport.rotationsTo(p.getEyePosition(), Vec3.atLowerCornerOf(pos).add(.5, .44, .5));
        if (!JumpLeagueModule.turn(p, to[0], to[1], speed, camera) || ++aiming > AIMING + CLICKS * AGAIN) finished = true;
    }

    void tick(Minecraft client, LocalPlayer p) {
        if (chest == null || finished) return;
        if (p.containerMenu instanceof ChestMenu menu) {
            opened = true;
            empty(client, p, menu);
            return;
        }
        if (opened) { finished = true; return; }
        if (pause > 0) { pause--; return; }
        if (client.gui.screen() != null) return;
        // Click with the rotation the server already knows.
        var sent = (LocalPlayerRotationAccess)p;
        Vec3 eyes = p.getEyePosition(), look = Vec3.directionFromRotation(sent.vibe$lastSentPitch(), sent.vibe$lastSentYaw());
        var hit = p.level().clip(new ClipContext(eyes, eyes.add(look.scale(p.blockInteractionRange())), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, p));
        if (hit.getType() != HitResult.Type.BLOCK || !hit.getBlockPos().equals(chest)) return;
        if (clicks++ == CLICKS) { finished = true; return; }
        pause = AGAIN;
        NativeInput.withSentRotation(p, () -> NativeInput.use(client, p, InteractionHand.MAIN_HAND, hit));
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
