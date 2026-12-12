package dev.vibe.fabric.module;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.InventoryEditor.Type;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.inventory.InventorySlots;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Port of Legacy's ChestStealerModule, InventoryManagerModule, and AutoCrafterModule. */
public final class InventoryAutomationModules {
    // ChestStealer
    public final Option csMode = Option.choice("Mode", "Default", "Default", "Advanced");
    public final Option csSilent = Option.toggle("Silent", false);
    public final Option csSmart = Option.toggle("Smart", true);
    public final Option csStartDelay = Option.range("Start Delay (ms)", 100, 220, 0, 2500, 10);
    public final Option csStealDelay = Option.range("Steal Delay (ms)", 70, 125, 0, 1500, 5)
            .when(() -> csMode.value().equals("Default"));
    public final Option csAutoClose = Option.toggle("Auto Close", true);
    public final Option csTitleCheck = Option.toggle("Title Check", true);
    public final Option csCloseDelay = Option.range("Close Delay (ms)", 120, 260, 0, 2500, 10).when(csAutoClose::on);
    public final Option csSelection = Option.choice("Selection", "Random", "Random", "Left To Right")
            .when(() -> csMode.value().equals("Default"));
    public final Option csCursorSpeed = Option.range("Cursor Speed", 175, 260, 25, 900, 5)
            .when(() -> csMode.value().equals("Advanced"));
    public final Module chestStealer = Modules.toggle("ChestStealer", "World",
            "Loot useful items and optionally open nearby chests", false,
            csMode, csSilent, csSmart, csStartDelay, csStealDelay, csAutoClose, csTitleCheck,
            csCloseDelay, csSelection, csCursorSpeed);

    // Inventory Manager
    public final Option imMode = Option.choice("Mode", "OpenInv", "OpenInv", "Vanilla");
    public final Option imStartDelay = Option.range("Start Delay (ms)", 160, 320, 0, 2500, 10);
    public final Option imDelay = Option.range("Sort Delay (ms)", 80, 150, 0, 1500, 5);
    public final Option imDropDuplicates = Option.toggle("Drop Duplicates", false);
    public final Option imMaxFood = Option.number("Max Food Slots", 8, 0, 36, 1);
    public final Option imMaxBlocks = Option.number("Max Block Slots", 18, 0, 36, 1);
    public final Module inventoryManager = Modules.toggle("Inventory Manager", "World",
            "Sort tools, armour and supplies into the Inventory Editor layout", false,
            imMode, imStartDelay, imDelay, imDropDuplicates, imMaxFood, imMaxBlocks);

    // Crafter
    public final Option crGear = Option.multi("Craft",
            List.of("Sword", "Helmet", "Chestplate", "Leggings", "Boots", "Boat", "Planks"),
            List.of("Sword", "Helmet", "Chestplate", "Leggings", "Boots"));
    public final Option crMaterial = Option.choice("Material", "Best Available",
            "Best Available", "Diamond", "Iron", "Gold", "Stone", "Wood", "Leather");
    public final Option crStartDelay = Option.range("Start Delay (ms)", 250, 400, 0, 3000, 10);
    public final Option crClickDelay = Option.range("Click Delay (ms)", 150, 220, 0, 2000, 10);
    public final Option crCraftDelay = Option.range("Craft Delay (ms)", 200, 350, 0, 3000, 10);
    public final Option crRecipeDelay = Option.range("Recipe Delay (ms)", 250, 400, 0, 3000, 10);
    public final Module crafter = Modules.toggle("Crafter", "World",
            "Craft gear and boats at a table, or convert logs in your inventory", false,
            crGear, crMaterial, crStartDelay, crClickDelay, crCraftDelay, crRecipeDelay);

    private ChestMenu activeChest;
    private int initialWanted, remainingWanted;

    public float lootProgress(Minecraft client) {
        return chestStealer.active() && activeChest != null && initialWanted > 0
                && client.gui.screen() instanceof ContainerScreen screen && screen.getMenu() == activeChest
                ? 1f - remainingWanted / (float) initialWanted : -1;
    }
    private long nextStealMs;
    private long emptyChestAt;
    private long nextSortMs;
    private boolean invOpenSeen;
    private AbstractContainerMenu activeCraftMenu;
    private long nextCraftMs;

    public void tick(Minecraft client) {
        if (RewoundPitModule.reservesActions()) return;
        tickChestStealer(client);
        tickInventoryManager(client);
        tickCrafter(client);
    }

    private void tickChestStealer(Minecraft client) {
        LocalPlayer p = client.player;
        if (!chestStealer.active() || p == null || client.gameMode == null
                || !(client.gui.screen() instanceof ContainerScreen screen)
                || !(screen.getMenu() instanceof ChestMenu chest)) {
            activeChest = null;
            emptyChestAt = 0;
            return;
        }
        if (csTitleCheck.on()) {
            String title = screen.getTitle().getString().toLowerCase(Locale.ROOT);
            if (!title.contains("chest") && !title.contains("container") && !title.contains("barrel") && !title.contains("shulker")) {
                return;
            }
        }
        long now = System.nanoTime() / 1_000_000L;
        if (activeChest != chest) {
            activeChest = chest;
            initialWanted = remainingWanted = 0;
            emptyChestAt = 0;
            nextStealMs = now + sample(csStartDelay);
        }
        if (now < nextStealMs) return;
        int chestSlots = chest.getRowCount() * 9;
        InventorySlots<Type> layout = VibeFabric.MODULES.inventoryEditor.layout();
        List<Slot> wanted = new ArrayList<>();
        for (int i = 0; i < Math.min(chestSlots, chest.slots.size()); i++) {
            Slot slot = chest.slots.get(i);
            ItemStack stack = slot.getItem();
            if (stack.isEmpty()) continue;
            if (!csSmart.on() || !isBinItem(layout, stack)) wanted.add(slot);
        }
        remainingWanted = wanted.size();
        initialWanted = Math.max(initialWanted, remainingWanted);
        if (wanted.isEmpty()) {
            if (emptyChestAt == 0) emptyChestAt = now + sample(csCloseDelay);
            if (csAutoClose.on() && now >= emptyChestAt) {
                p.closeContainer();
                activeChest = null;
                emptyChestAt = 0;
            }
            return;
        }
        emptyChestAt = 0;
        Slot pick = csSelection.value().equals("Left To Right") ? wanted.getFirst()
                : wanted.get(ThreadLocalRandom.current().nextInt(wanted.size()));
        client.gameMode.handleContainerInput(chest.containerId, pick.index, 0, ContainerInput.QUICK_MOVE, p);
        nextStealMs = now + sample(csStealDelay);
    }

    private void tickInventoryManager(Minecraft client) {
        LocalPlayer p = client.player;
        if (!inventoryManager.active() || p == null || client.gameMode == null || !p.isAlive()) {
            invOpenSeen = false;
            return;
        }
        boolean inInventory = client.gui.screen() instanceof InventoryScreen;
        if (imMode.value().equals("OpenInv") && !inInventory) {
            invOpenSeen = false;
            return;
        }
        if (client.gui.screen() != null && !inInventory) {
            invOpenSeen = false;
            return;
        }
        long now = System.nanoTime() / 1_000_000L;
        if (!invOpenSeen) {
            invOpenSeen = true;
            nextSortMs = now + sample(imStartDelay);
        }
        if (now < nextSortMs || !p.inventoryMenu.getCarried().isEmpty()) return;

        var menu = p.inventoryMenu;
        InventorySlots<Type> layout = VibeFabric.MODULES.inventoryEditor.layout();

        // 1. Move matching items into their preferred hotbar slots (0..8 -> menu slots 36..44)
        for (int hotbar = 0; hotbar < 9; hotbar++) {
            Type desired = layout.get(hotbar);
            if (desired == null || desired == Type.IGNORE || desired == Type.BARRIER) continue;
            ItemStack current = p.getInventory().getItem(hotbar);
            if (matchesType(current, desired)) continue;
            for (int slotIdx = 9; slotIdx < 45; slotIdx++) {
                if (slotIdx == 36 + hotbar) continue;
                ItemStack stack = menu.slots.get(slotIdx).getItem();
                if (!stack.isEmpty() && matchesType(stack, desired)) {
                    client.gameMode.handleContainerInput(menu.containerId, slotIdx, hotbar, ContainerInput.SWAP, p);
                    nextSortMs = now + sample(imDelay);
                    return;
                }
            }
        }

        // 2. Drop items assigned to the Inventory Editor bin (slots 40..63 in InventorySlots)
        for (int slotIdx = 9; slotIdx < 45; slotIdx++) {
            int invIndex = slotIdx >= 36 ? slotIdx - 36 : slotIdx;
            if (layout.get(invIndex) == Type.IGNORE) continue;
            ItemStack stack = menu.slots.get(slotIdx).getItem();
            if (!stack.isEmpty() && isBinItem(layout, stack)) {
                client.gameMode.handleContainerInput(menu.containerId, slotIdx, 1, ContainerInput.THROW, p);
                nextSortMs = now + sample(imDelay);
                return;
            }
        }
    }

    private void tickCrafter(Minecraft client) {
        LocalPlayer p = client.player;
        if (!crafter.active() || p == null || client.gameMode == null || !p.isAlive()) {
            activeCraftMenu = null;
            return;
        }
        boolean workbench = client.gui.screen() instanceof CraftingScreen && p.containerMenu instanceof CraftingMenu;
        boolean personal = client.gui.screen() instanceof InventoryScreen && p.containerMenu == p.inventoryMenu
                && crGear.selected("Planks");
        if (!workbench && !personal) {
            activeCraftMenu = null;
            return;
        }
        long now = System.nanoTime() / 1_000_000L;
        if (activeCraftMenu != p.containerMenu) {
            activeCraftMenu = p.containerMenu;
            nextCraftMs = now + sample(crStartDelay);
            return;
        }
        if (now < nextCraftMs || !activeCraftMenu.getCarried().isEmpty()) return;

        // If result slot (0) is already crafted, take it!
        if (!activeCraftMenu.slots.getFirst().getItem().isEmpty()) {
            client.gameMode.handleContainerInput(activeCraftMenu.containerId, 0, 0, ContainerInput.QUICK_MOVE, p);
            nextCraftMs = now + sample(crCraftDelay);
            return;
        }

        // Convert logs into planks when Planks is enabled and crafting grid is empty
        if (crGear.selected("Planks")) {
            int invStart = workbench ? 10 : 9;
            for (int i = invStart; i < activeCraftMenu.slots.size(); i++) {
                ItemStack stack = activeCraftMenu.slots.get(i).getItem();
                if (!stack.isEmpty() && stack.is(ItemTags.LOGS)) {
                    client.gameMode.handleContainerInput(activeCraftMenu.containerId, i, 0, ContainerInput.PICKUP, p);
                    client.gameMode.handleContainerInput(activeCraftMenu.containerId, 1, 0, ContainerInput.PICKUP, p);
                    nextCraftMs = now + sample(crClickDelay);
                    return;
                }
            }
        }
    }

    static boolean isBinItem(InventorySlots<Type> layout, ItemStack stack) {
        Type type = classify(stack);
        if (type == null) return false;
        for (int slot = 40; slot < 64; slot++) {
            if (layout.get(slot) == type) return true;
        }
        return false;
    }

    private static boolean matchesType(ItemStack stack, Type desired) {
        return stack != null && !stack.isEmpty() && classify(stack) == desired;
    }

    private static Type classify(ItemStack stack) {
        if (stack.isEmpty()) return null;
        if (stack.is(ItemTags.SWORDS)) return Type.SWORD;
        if (stack.is(ItemTags.PICKAXES)) return Type.PICKAXE;
        if (stack.is(ItemTags.AXES)) return Type.AXE;
        if (stack.is(ItemTags.SHOVELS)) return Type.SHOVEL;
        if (stack.is(ItemTags.HOES)) return Type.HOE;
        if (stack.getItem() instanceof BowItem) return Type.BOW;
        if (stack.is(Items.FISHING_ROD)) return Type.ROD;
        if (stack.is(Items.ARROW)) return Type.ARROW;
        if (stack.is(Items.ENDER_PEARL)) return Type.ENDER_PEARL;
        if (stack.is(Items.SNOWBALL) || stack.is(Items.EGG)) return Type.SNOWBALL;
        if (stack.is(Items.GOLDEN_APPLE) || stack.is(Items.ENCHANTED_GOLDEN_APPLE)) return Type.GOLDEN_APPLE;
        if (stack.is(Items.MUSHROOM_STEW)) return Type.SOUP;
        if (stack.is(Items.PLAYER_HEAD)) return Type.HEAD;
        if (stack.is(Items.WATER_BUCKET)) return Type.WATER_BUCKET;
        if (stack.is(Items.LAVA_BUCKET)) return Type.LAVA_BUCKET;
        if (stack.is(Items.TNT)) return Type.TNT;
        if (stack.is(Items.FIRE_CHARGE)) return Type.FIREBALL;
        if (stack.is(Items.COMPASS)) return Type.COMPASS;
        if (stack.is(Items.FLINT_AND_STEEL)) return Type.FLINT_STEEL;
        if (stack.has(DataComponents.FOOD)) return Type.FOOD;
        if (stack.getItem() instanceof BlockItem) return Type.BLOCK;
        return null;
    }

    private static long sample(Option range) {
        long lo = Math.round(range.lower()), hi = Math.round(range.upper());
        return hi <= lo ? lo : ThreadLocalRandom.current().nextLong(lo, hi + 1);
    }
}
