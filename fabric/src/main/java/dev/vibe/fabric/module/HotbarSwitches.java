package dev.vibe.fabric.module;

import dev.vibe.fabric.mixin.HotbarControllerMixin;
import dev.vibe.inventory.ItemSwitching;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;

/** Provides one scoped hotbar selection through the native controller's synchronization. */
public final class HotbarSwitches {
    private static Lease active;
    private static Highlight flash;
    private static long flashUntil;

    private HotbarSwitches() { }

    public static Lease acquire(Minecraft client, ItemSwitching options, int slot) {
        return acquire(client, options, slot, false);
    }

    static Lease acquirePriority(Minecraft client, ItemSwitching options, int slot) {
        return acquire(client, options, slot, true);
    }

    private static Lease acquire(Minecraft client, ItemSwitching options, int slot, boolean priority) {
        if (client.player == null || client.gameMode == null || slot < 0 || slot > 8) return null;
        if (active != null && (!priority || active.inside)) return null;
        // A priority swap may borrow the slot briefly, then resume the current owner's selection.
        var lease = new Lease(client, options, slot, active);
        active = lease;
        if (!lease.silent) lease.player.getInventory().setSelectedSlot(slot);
        try {
            lease.sync();
            return lease;
        } catch (RuntimeException | Error failure) {
            lease.close();
            throw failure;
        }
    }

    public static int synchronizedSlot(MultiPlayerGameMode controller, int vanilla) {
        var lease = active;
        return lease != null && lease.controller == controller && lease.context()
                && (lease.inside || lease.valid()) ? lease.slot : vanilla;
    }

    public static int selectedSlot(Minecraft client) {
        return client.player == null ? 0 : synchronizedSlot(client.gameMode, client.player.getInventory().getSelectedSlot());
    }

    public static Highlight highlight(Minecraft client) {
        Lease lease = active;
        if (lease != null && lease.valid() && lease.options.highlight.isEnabled())
            return new Highlight(lease.player, lease.slot, lease.options.color.getArgb());
        long remaining = flashUntil - now();
        if (flash == null) return null;
        if (flash.player != client.player || remaining <= 0) {
            flash = null;
            return null;
        }
        int alpha = Math.round((flash.color >>> 24) * Math.min(1, remaining / 140F));
        return new Highlight(flash.player, flash.slot, (alpha << 24) | (flash.color & 0x00ffffff));
    }

    private static long now() { return System.nanoTime() / 1_000_000L; }

    static void clearHighlight() { flash = null; }

    public record Highlight(LocalPlayer player, int slot, int color) { }

    public static final class Lease implements AutoCloseable {
        private final Minecraft client;
        private final LocalPlayer player;
        private final MultiPlayerGameMode controller;
        private final ItemSwitching options;
        private final int original, slot;
        private final boolean silent;
        private final Lease previous;
        private boolean inside;

        private Lease(Minecraft client, ItemSwitching options, int slot, Lease previous) {
            this.client = client;
            this.options = options;
            this.player = client.player;
            this.controller = client.gameMode;
            this.slot = slot;
            this.previous = previous;
            original = player.getInventory().getSelectedSlot();
            silent = options.silent();
        }

        private boolean context() { return client.player == player && client.gameMode == controller; }
        public boolean valid() {
            return active == this && context() && options.silent() == silent
                    && player.getInventory().getSelectedSlot() == (silent ? original : slot);
        }
        public int slot() { return slot; }

        public <T> T perform(Supplier<T> action) {
            if (!valid()) throw new IllegalStateException("Hotbar selection changed before the action");
            if (!silent) return action.get();
            var inventory = player.getInventory();
            inventory.setSelectedSlot(slot);
            inside = true;
            try { return action.get(); }
            finally {
                if (active == this && inventory.getSelectedSlot() == slot) inventory.setSelectedSlot(original);
                inside = false;
            }
        }

        private void sync() { ((HotbarControllerMixin)controller).vibe$syncSelectedSlot(); }

        void keepSelection() {
            if (active == this && !silent) active = null;
        }

        @Override public void close() {
            if (active != this) return;
            active = previous;
            var inventory = player.getInventory();
            if ((!silent || inside) && inventory.getSelectedSlot() == slot) inventory.setSelectedSlot(original);
            if (context()) {
                if (options.highlight.isEnabled()) {
                    flash = new Highlight(player, slot, options.color.getArgb());
                    flashUntil = now() + 240;
                }
                sync();
            }
        }
    }
}
