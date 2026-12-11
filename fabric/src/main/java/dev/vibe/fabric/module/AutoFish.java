package dev.vibe.fabric.module;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.mixin.FishingHookAccess;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.inventory.ItemSwitching;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.Items;

/** Reels an observed bite through the vanilla item-use controller. */
public final class AutoFish {
    private final Option delay = Option.number("Delay (ms)", 400, 0, 2500, 25);
    private final Option reserve = Option.number("Stop At Durability", 5, 0, 64, 1);
    private final Option timeout = Option.number("Cast Timeout (s)", 45, 5, 90, 1);
    private final ItemSwitching switching;
    public final Module module;
    private HotbarSwitches.Lease lease;
    private LocalPlayer owner;
    private FishingHook hook;
    private long castAt, actionAt, pendingUntil;
    private boolean reel;
    private String status = "Ready";

    public AutoFish() {
        var settings = new ArrayList<>(List.of(delay, reserve, timeout));
        switching = new ItemSwitching(setting -> settings.add(Option.legacy(setting)), "Basic");
        module = Modules.toggle("AutoFish", "World", "Reel on observed bites and recast with a protected fishing rod",
                false, settings.toArray(Option[]::new));
    }

    public String status() { return status; }

    public void manualAction() {
        if (lease == null) return;
        release();
        actionAt = System.nanoTime() / 1_000_000L + delay.number();
    }

    public void disconnected() {
        release();
        HotbarSwitches.clearHighlight();
        owner = null;
        hook = null;
    }

    public void tick(Minecraft client) {
        var player = client.player;
        long now = System.nanoTime() / 1_000_000L;
        if (!module.active() || owner != player || !canFish(client, player) || lease != null && !lease.valid()) {
            release();
            owner = player;
            hook = null;
            castAt = pendingUntil = 0;
            reel = false;
            actionAt = now + delay.number();
            status = "Paused";
            return;
        }
        if (player.fishing != hook) {
            hook = player.fishing;
            castAt = now;
            pendingUntil = 0;
            reel = false;
            actionAt = now + delay.number();
        }
        if (!reel && hook != null && now >= pendingUntil
                && (((FishingHookAccess)hook).vibe$biting() || now - castAt >= timeout.number() * 1000L)) {
            reel = true;
            actionAt = now + delay.number();
        }
        status = reel ? "Reeling in" : hook != null ? "Waiting for a bite"
                : now < pendingUntil ? "Waiting for hook" : "Ready";
        if (now < actionAt || now < pendingUntil || hook != null && !reel) return;
        int slot = lease == null ? rodSlot(player) : lease.slot();
        if (slot < 0 || !usable(player, slot)) {
            release();
            status = "No usable rod";
            return;
        }
        if (lease == null) lease = HotbarSwitches.acquire(client, switching, slot);
        if (lease == null) return;
        var result = lease.perform(() -> client.gameMode.useItem(player, InteractionHand.MAIN_HAND));
        if (result.consumesAction()) {
            if (hook != null) {
                release();
                reel = false;
            }
            pendingUntil = now + 3000;
        } else release();
        actionAt = now + delay.number();
    }

    private static boolean canFish(Minecraft client, LocalPlayer player) {
        return player != null && client.level != null && client.gameMode != null && client.gui.screen() == null
                && player.isAlive() && !player.isSpectator() && !player.isPassenger() && !player.isUsingItem()
                && !client.gameMode.isDestroying() && !VibeFabric.CAMERA.flying()
                && client.isWindowActive() && client.mouseHandler.isMouseGrabbed()
                && !client.options.keyUse.isDown() && !client.options.keyAttack.isDown();
    }

    private int rodSlot(LocalPlayer player) {
        for (int slot = 0; slot < 9; slot++) if (usable(player, slot)) return slot;
        return -1;
    }

    private boolean usable(LocalPlayer player, int slot) {
        var stack = player.getInventory().getItem(slot);
        return stack.is(Items.FISHING_ROD) && stack.getMaxDamage() - stack.getDamageValue() > reserve.number();
    }

    private void release() {
        if (lease != null) { lease.close(); lease = null; }
    }
}
