package dev.vibe.fabric.command;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.InventoryMenu;

/** Finite, player-inventory-only whole-stack drop sequence for .vomit / .clear. */
public final class FabricInventoryDropper {
    private static final long DROP_INTERVAL_MS = 125L;
    private final Consumer<String> feedback;
    private final Deque<Integer> slots = new ArrayDeque<>();
    private LocalPlayer player;
    private ClientLevel level;
    private InventoryMenu menu;
    private long requestedAt;
    private long nextDropAt;
    private int dropped;

    public FabricInventoryDropper(Consumer<String> feedback) {
        this.feedback = feedback;
    }

    public void start(Minecraft client) {
        if (player != null) {
            feedback.accept("Inventory clearing is already running.");
            return;
        }
        LocalPlayer p = client.player;
        ClientLevel w = client.level;
        if (p == null || w == null || client.gameMode == null || !p.isAlive() || p.isSpectator()) {
            feedback.accept("Join a world before clearing your inventory.");
            return;
        }
        var screen = client.gui.screen();
        if (p.containerMenu != p.inventoryMenu
                || (screen != null && !(screen instanceof ChatScreen) && !(screen instanceof InventoryScreen))) {
            feedback.accept("Close the other menu before clearing your inventory.");
            return;
        }
        if (!p.inventoryMenu.getCarried().isEmpty()) {
            feedback.accept("Put the item on your cursor back into a slot first.");
            return;
        }
        InventoryMenu inv = p.inventoryMenu;
        // Slot 0 is the crafting result; 1-4 crafting inputs, 5-8 armor, 9-35 storage, 36-44 hotbar, 45 offhand.
        for (int slot = 1; slot < inv.slots.size(); slot++) {
            if (inv.getSlot(slot).hasItem()) slots.addLast(slot);
        }
        if (slots.isEmpty()) {
            feedback.accept("Your inventory is already empty.");
            return;
        }
        player = p;
        level = w;
        menu = inv;
        requestedAt = System.currentTimeMillis();
        nextDropAt = 0L;
        dropped = 0;
        feedback.accept("Dropping " + slots.size() + " inventory stacks, including equipped armor.");
    }

    public void tick(Minecraft client) {
        if (player == null) return;
        if (player != client.player || level != client.level || client.gameMode == null
                || !player.isAlive() || player.isSpectator() || player.containerMenu != menu
                || !menu.getCarried().isEmpty()) {
            stop("Inventory clearing cancelled because your inventory or world changed.");
            return;
        }
        long now = System.currentTimeMillis();
        var screen = client.gui.screen();
        if (screen instanceof ChatScreen && now - requestedAt < 3000L) return;
        if (screen != null && !(screen instanceof ChatScreen) && !(screen instanceof InventoryScreen)) {
            stop("Inventory clearing cancelled because another menu opened.");
            return;
        }
        while (!slots.isEmpty() && !menu.getSlot(slots.peekFirst()).hasItem()) slots.removeFirst();
        if (slots.isEmpty()) {
            stop("Dropped " + dropped + " stacks from your inventory.");
            return;
        }
        if (now < nextDropAt) return;
        int slot = slots.removeFirst();
        client.gameMode.handleContainerInput(menu.containerId, slot, 1, ContainerInput.THROW, player);
        dropped++;
        nextDropAt = now + DROP_INTERVAL_MS;
        if (slots.isEmpty()) {
            stop("Dropped " + dropped + " stacks from your inventory.");
        }
    }

    private void stop(String message) {
        slots.clear();
        player = null;
        level = null;
        menu = null;
        feedback.accept(message);
    }
}
