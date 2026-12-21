package dev.vibe.fabric.module;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.screen.VibeChat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** A second manual drop from the same slot confirms the item for two seconds. */
public final class DropConfirmation {
    private static final long WINDOW = 2_000_000_000L;
    private record Pending(LocalPlayer player, Object level, Object menu, int index, ItemStack item, long until) { }
    private Pending pending;

    public void tick(Minecraft client) {
        if (pending == null) return;
        var player = client.player;
        if (pending.player != player || client.level != pending.level || pending.until <= System.nanoTime()
                || !VibeFabric.MODULES.client.qolActive("Drop Confirm")
                || pending.menu != player.getInventory() && pending.menu != player.containerMenu) pending = null;
    }

    public boolean allow(LocalPlayer player, Slot slot, boolean all) {
        if (!VibeFabric.MODULES.client.qolActive("Drop Confirm")) return true;
        var inventory = player.getInventory();
        Object menu = slot == null ? inventory : player.containerMenu;
        int index = slot == null ? inventory.getSelectedSlot() : slot.index;
        var stack = slot == null ? inventory.getItem(index) : slot.getItem();
        if (!InventoryAutomationModules.shouldKeep(stack)) return true;
        long now = System.nanoTime();
        boolean confirmed = matches(player, menu, index, stack, now);
        pending = confirmed && (all || stack.getCount() < 2) ? null
                : new Pending(player, player.level(), menu, index, stack.copy(), now + WINDOW);
        if (!confirmed) player.sendSystemMessage(VibeChat.prefix().append("Press drop again within 2 seconds to drop ")
                .append(stack.getHoverName()).append("."));
        return confirmed;
    }

    private boolean matches(LocalPlayer player, Object menu, int index, ItemStack stack, long now) {
        return pending != null && pending.until > now && pending.player == player && pending.level == player.level()
                && pending.menu == menu && pending.index == index && ItemStack.isSameItemSameComponents(stack, pending.item);
    }

    public void drawHotbar(GuiGraphicsExtractor g, int x, int y, int size, int stride) {
        if (pending == null) return;
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        int index = pending.index;
        if (pending.menu == player.inventoryMenu) index -= net.minecraft.world.inventory.InventoryMenu.USE_ROW_SLOT_START;
        else if (pending.menu != player.getInventory()) return;
        if (index >= 0 && index < 9) draw(g, pending.menu, pending.index, player.getInventory().getItem(index),
                x + index * stride, y, size);
    }

    public void drawSlot(GuiGraphicsExtractor g, Slot slot, int x, int y) {
        if (pending != null) draw(g, pending.player.containerMenu, slot.index, slot.getItem(), x, y, 16);
    }

    private void draw(GuiGraphicsExtractor g, Object menu, int index, ItemStack item, int x, int y, int size) {
        long now = System.nanoTime();
        if (!matches(Minecraft.getInstance().player, menu, index, item, now)) return;
        float remaining = (pending.until - now) / (float)WINDOW;
        int alpha = Math.min(120, Math.round(120 * (1 - remaining) / .055f));
        g.fill(x, y + Math.round(size * (1 - remaining)), x + size, y + size,
                alpha << 24 | VibeFabric.MODULES.primaryColor.argb() & 0xffffff);
    }
}
