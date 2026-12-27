package dev.vibe.fabric.module;

import dev.vibe.inventory.ItemSwitching;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;

/** A hotbar item that stays held between actions. Switching back each time would flicker through the hotbar. */
final class HeldItem {
    private final ItemSwitching switching;
    private HotbarSwitches.Lease lease;

    HeldItem(ItemSwitching switching) { this.switching = switching; }

    int slot(LocalPlayer player) {
        return lease != null && lease.valid() ? lease.slot() : player.getInventory().getSelectedSlot();
    }

    /** The held slot whenever it can do the job, so switches only happen when they are needed. */
    int find(LocalPlayer player, Predicate<ItemStack> wanted) {
        int current = slot(player);
        if (wanted.test(player.getInventory().getItem(current))) return current;
        for (int i = 0; i < 9; i++) if (wanted.test(player.getInventory().getItem(i))) return i;
        return -1;
    }

    /** Keeps or changes the held slot. False while another module owns the hotbar. */
    boolean hold(Minecraft client, LocalPlayer player, int slot) {
        if (slot < 0) return false;
        if (lease != null && lease.valid() && lease.slot() == slot) return true;
        release();
        if (slot == player.getInventory().getSelectedSlot()) return HotbarSwitches.selectedSlot(client) == slot;
        lease = HotbarSwitches.acquire(client, switching, slot);
        return lease != null;
    }

    boolean perform(BooleanSupplier action) {
        return lease == null ? action.getAsBoolean() : lease.perform(action::getAsBoolean);
    }

    void release() {
        if (lease == null) return;
        lease.close();
        lease = null;
    }
}
