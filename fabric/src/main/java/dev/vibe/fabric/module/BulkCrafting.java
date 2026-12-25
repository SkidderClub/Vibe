package dev.vibe.fabric.module;

import dev.vibe.auction.TradeRecipe.Work;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.IntStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Crafts one step many times at a table by spreading stacks over the grid. Every call makes at most one mouse action. */
final class BulkCrafting {
    enum Status { RUNNING, DONE, FAILED }
    private static final int GRID = 1, INVENTORY = 10, END = 46, PATIENCE = 60;

    private final Predicate<ItemStack> usable;
    private Work work;
    private int source, merge, waited;
    private boolean clearing, failed, taken;

    BulkCrafting(Predicate<ItemStack> usable) { this.usable = usable; }

    /** The work must fit into one stack for every cell and its result must fit into the inventory. */
    void start(Work next) {
        work = next;
        source = merge = -1;
        waited = 0;
        clearing = failed = taken = false;
    }

    /** Puts everything in the grid and on the cursor back into the inventory. */
    void clear() {
        start(null);
        clearing = true;
    }

    boolean idle() { return work == null && !clearing; }

    Status tick(Minecraft client, CraftingMenu menu) {
        ItemStack cursor = menu.getCarried();
        if (clearing) return clear(client, menu, cursor);
        if (taken) return finish(client, menu);
        List<String> grid = work.step().grid();
        for (int cell = 0; cell < 9; cell++) {
            ItemStack stack = menu.getSlot(GRID + cell).getItem();
            if (!stack.isEmpty() && (grid.get(cell).isEmpty() || !stack.is(item(grid.get(cell))) || stack.getCount() > work.crafts())) return fail();
        }
        for (String id : work.step().ingredients().keySet()) {
            Item item = item(id);
            int[] cells = IntStream.range(0, 9).filter(cell -> grid.get(cell).equals(id)).map(cell -> cell + GRID).toArray();
            int left = work.crafts() - IntStream.of(cells).map(cell -> menu.getSlot(cell).getItem().getCount()).min().orElseThrow();
            if (cursor.isEmpty() && left == 0) continue;
            if (!cursor.isEmpty() && !cursor.is(item)) {
                if (left == 0) continue;
                return putBack(client, menu);
            }
            if (cursor.isEmpty()) return pickUp(client, menu, item, cells.length, left);
            if (merge >= 0) {
                click(client, menu, merge, 0);
                merge = -1;
                return Status.RUNNING;
            }
            int each = cursor.getCount() / cells.length;
            if (left == 0 || each == 0) return putBack(client, menu);
            spread(client, menu, cells, each <= left ? 0 : 1);
            return Status.RUNNING;
        }
        if (!cursor.isEmpty()) return putBack(client, menu);
        // The server works the result out, so it arrives a moment after the last ingredient.
        if (!menu.getSlot(0).getItem().is(item(work.step().output()))) return ++waited > PATIENCE ? fail() : Status.RUNNING;
        take(client, menu);
        return Status.RUNNING;
    }

    private void take(Minecraft client, CraftingMenu menu) {
        client.gameMode.handleContainerInput(menu.containerId, 0, 0, ContainerInput.QUICK_MOVE, client.player);
        taken = true;
        waited = 0;
    }

    private Status finish(Minecraft client, CraftingMenu menu) {
        boolean empty = IntStream.range(GRID, INVENTORY).noneMatch(slot -> menu.getSlot(slot).hasItem());
        if (empty) {
            // Leave the server a moment to correct a wrong prediction before the items are counted.
            if (++waited < 4) return Status.RUNNING;
            work = null;
            return Status.DONE;
        }
        if (++waited % 15 == 0 && menu.getSlot(0).getItem().is(item(work.step().output())))
            client.gameMode.handleContainerInput(menu.containerId, 0, 0, ContainerInput.QUICK_MOVE, client.player);
        return waited > PATIENCE ? fail() : Status.RUNNING;
    }

    /** Takes the stack, or half of it, that comes closest to the missing amount without needing many clicks. */
    private Status pickUp(Minecraft client, CraftingMenu menu, Item item, int cells, int left) {
        int best = -1, second = -1;
        for (int i = INVENTORY; i < END; i++) {
            ItemStack stack = menu.getSlot(i).getItem();
            if (!stack.is(item) || !usable.test(stack)) continue;
            if (best < 0 || stack.getCount() > menu.getSlot(best).getItem().getCount()) {
                second = best;
                best = i;
            } else if (second < 0) second = i;
        }
        if (best < 0) return fail();
        int count = menu.getSlot(best).getItem().getCount();
        if (count < cells) {
            if (second < 0) return fail();
            // Join small stacks until every cell can get one item.
            source = second;
            merge = best;
            click(client, menu, second, 0);
            return Status.RUNNING;
        }
        source = best;
        int half = (count + 1) / 2;
        click(client, menu, best, count / cells > left && half >= cells ? 1 : 0);
        return Status.RUNNING;
    }

    private Status putBack(Minecraft client, CraftingMenu menu) {
        ItemStack cursor = menu.getCarried();
        int target = accepts(menu, source, cursor) ? source : -1;
        for (int i = INVENTORY; target < 0 && i < END; i++) if (accepts(menu, i, cursor)) target = i;
        if (target < 0) return fail();
        click(client, menu, target, 0);
        source = -1;
        return Status.RUNNING;
    }

    private static boolean accepts(CraftingMenu menu, int slot, ItemStack cursor) {
        if (slot < 0) return false;
        ItemStack stack = menu.getSlot(slot).getItem();
        return stack.isEmpty() || ItemStack.isSameItemSameComponents(stack, cursor)
                && stack.getCount() + cursor.getCount() <= stack.getMaxStackSize();
    }

    private Status clear(Minecraft client, CraftingMenu menu, ItemStack cursor) {
        if (++waited > PATIENCE) return Status.FAILED;
        if (!cursor.isEmpty()) {
            int target = -1;
            for (int i = INVENTORY; target < 0 && i < END; i++) if (accepts(menu, i, cursor)) target = i;
            if (target < 0) return Status.FAILED;
            click(client, menu, target, 0);
            return Status.RUNNING;
        }
        for (int i = GRID; i < INVENTORY; i++) if (menu.getSlot(i).hasItem()) {
            client.gameMode.handleContainerInput(menu.containerId, i, 0, ContainerInput.QUICK_MOVE, client.player);
            return Status.RUNNING;
        }
        clearing = false;
        return failed ? Status.FAILED : Status.DONE;
    }

    private Status fail() {
        clear();
        failed = true;
        return Status.RUNNING;
    }

    /** Button 0 shares the stack evenly, button 1 puts one item into each cell. */
    private static void spread(Minecraft client, CraftingMenu menu, int[] cells, int button) {
        if (cells.length == 1) {
            click(client, menu, cells[0], button);
            return;
        }
        LocalPlayer player = client.player;
        drag(client, menu, player, -999, 0, button);
        for (int cell : cells) drag(client, menu, player, cell, 1, button);
        drag(client, menu, player, -999, 2, button);
    }

    private static void drag(Minecraft client, CraftingMenu menu, LocalPlayer player, int slot, int phase, int button) {
        client.gameMode.handleContainerInput(menu.containerId, slot, AbstractContainerMenu.getQuickcraftMask(phase, button),
                ContainerInput.QUICK_CRAFT, player);
    }

    private static void click(Minecraft client, CraftingMenu menu, int slot, int button) {
        client.gameMode.handleContainerInput(menu.containerId, slot, button, ContainerInput.PICKUP, client.player);
    }

    private static Item item(String id) { return AuctionScreens.item(id); }
}
