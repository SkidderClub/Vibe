package dev.vibe.module.impl.world;

import dev.vibe.Vibe;
import dev.vibe.inventory.ContainerClickDispatcher;
import dev.vibe.inventory.CursorClicks;
import dev.vibe.inventory.InventoryLayout;
import dev.vibe.inventory.InventoryLayout.Type;
import dev.vibe.inventory.PlayerInventorySession;
import dev.vibe.module.Category;
import dev.vibe.module.Module;
import dev.vibe.module.impl.client.InventoryEditorModule;
import dev.vibe.module.impl.combat.KillAuraModule;
import dev.vibe.setting.BooleanSetting;
import dev.vibe.setting.ModeSetting;
import dev.vibe.setting.NumberSetting;
import dev.vibe.setting.RangeSetting;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.init.Items;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.ContainerPlayer;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemFood;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemSword;
import net.minecraft.item.ItemTool;
import org.lwjgl.input.Keyboard;

/**
 * Inventory sorter using RavenBS-style, one-action-at-a-time container I/O.
 * A plan is recomputed from the live container and only one vanilla
 * PlayerController.windowClick is sent per delay interval. Sorting uses
 * number-key swaps so a world pickup between clicks cannot strand the item
 * being sorted on the cursor. Before each swap, both slots are checked
 * against the expected stacks.
 * A click that does not actually move the stack is abandoned, and the next
 * attempt waits longer each time instead of repeating the failed packet.
 */
public final class InventoryManagerModule extends Module {
    private static final int DEFAULT_FOOD_SLOTS = 8;
    private static final int DEFAULT_BLOCK_SLOTS = 18;
    private final ModeSetting mode = addSetting(new ModeSetting("Mode", "OpenInv", "OpenInv", "Vanilla"));
    private final RangeSetting startDelay = addSetting(new RangeSetting("Start Delay (ms)", 160.0D, 320.0D, 0.0D, 2500.0D, 10.0D));
    private final RangeSetting delay = addSetting(new RangeSetting("Sort Delay (ms)", 80.0D, 150.0D, 0.0D, 1500.0D, 5.0D));
    private final BooleanSetting dropDuplicates = addSetting(new BooleanSetting("Drop Duplicates", false));
    private final NumberSetting maxFoodSlots = addSetting(new NumberSetting("Max Food Slots", DEFAULT_FOOD_SLOTS, 0.0D, 36.0D, 1.0D));
    private final NumberSetting maxBlockSlots = addSetting(new NumberSetting("Max Block Slots", DEFAULT_BLOCK_SLOTS, 0.0D, 36.0D, 1.0D));
    private final Minecraft minecraft = Minecraft.getMinecraft();
    private final Random random = new Random();
    private final ContainerClickDispatcher clicks = new ContainerClickDispatcher();
    private final PlayerInventorySession session = new PlayerInventorySession(clicks);
    private long lastInterval;
    private PendingAction pendingAction;
    private Container activeContainer;
    private long startedAt;
    private long nextAction;
    private int cursorSlot = -1;
    private long cursorUntil;
    private int dropBlockedSlot = -1;
    private Item dropBlockedItem;
    private int dropBlockedDamage;
    private long dropBlockedUntil;
    private int strikes;
    private EntityPlayerSP awaitingWindowPlayer;
    private Object awaitingWindowWorld;
    private long awaitingWindowUntil;

    public InventoryManagerModule() {
        super("Inventory Manager", "Sort tools, armour and supplies into the Inventory Editor layout", Category.WORLD, Keyboard.KEY_NONE);
    }

    public void tick() {
        EntityPlayerSP player = minecraft.thePlayer;
        if (!isEnabled() || player == null || minecraft.theWorld == null || minecraft.playerController == null
                || !canManage() || awaitingWindow(player)) {
            resetRuntime();
            return;
        }
        AutoCrafterModule crafter = dev.vibe.features.FeatureModule.module(AutoCrafterModule.class);
        if (crafter != null && crafter.ownsInventoryCraft()) { resetRuntime(); return; }
        if (PlayerInventorySession.isBusy() && !session.valid()) return;

        Container container = player.inventoryContainer;
        if (container != activeContainer) {
            resetRuntime();
            activeContainer = container;
        }
        ItemStack carried = player.inventory.getItemStack();
        if (carried == null) {
            session.close();
            if (pendingAction != null && pendingAction.kind == ActionKind.PLACE) pendingAction = null;
            if (minecraft.currentScreen == null && combatHasTarget()) return;
        }
        long now = System.currentTimeMillis();
        if (startedAt == 0L) {
            startedAt = now;
            nextAction = now + pick(startDelay);
        }
        if (now < nextAction) return;

        InventoryLayout layout = layout();
        if (carried != null) {
            int place = findSafePlace(container, layout, carried);
            pendingAction = place < 0 ? null : PendingAction.placeHeld(place);
        } else if (pendingAction == null) {
            pendingAction = arrangeOne(container, layout);
            if (pendingAction == null) pendingAction = dropOneBinItem(container, layout);
            if (pendingAction == null && dropDuplicates.isEnabled()) pendingAction = dropOneDuplicate(container, layout);
            if (pendingAction == null) pendingAction = dropExcess(container, layout);
        }
        if (pendingAction == null) {
            session.close();
            nextAction = now + pick(delay);
            return;
        }
        if (minecraft.currentScreen == null && !session.openBackground(carried != null)) {
            nextAction = now + pick(delay);
            return;
        }
        boolean sent;
        try {
            sent = executePending(container, pendingAction, now);
        } finally {
            if (player.inventory.getItemStack() == null) session.close();
        }
        if (sent || pendingAction == null) {
            // A failed click may already have scheduled a longer pause.
            long soon = now + lastInterval;
            if (nextAction < soon) nextAction = soon;
        }
    }

    @Override
    protected void onDisable() {
        clearWindowWait();
        resetRuntime();
    }

    private boolean canManage() {
        EntityPlayerSP player = minecraft.thePlayer;
        return player != null && player.inventoryContainer instanceof ContainerPlayer
                && player.openContainer == player.inventoryContainer
                && (minecraft.currentScreen instanceof GuiInventory
                    || minecraft.currentScreen == null && !mode.is("OpenInv"));
    }

    public static void beforeUseInput() {
        InventoryManagerModule manager = dev.vibe.features.FeatureModule.module(InventoryManagerModule.class);
        if (manager == null || !manager.isEnabled() || !manager.canManage()
                || manager.minecraft.currentScreen != null) return;
        // The server can switch to a chest before the corresponding open-window packet reaches us.
        // Stop sending window-0 clicks during that transition, including taps released between ticks.
        manager.awaitingWindowPlayer = manager.minecraft.thePlayer;
        manager.awaitingWindowWorld = manager.minecraft.theWorld;
        manager.awaitingWindowUntil = System.nanoTime() + 500_000_000L;
        manager.resetRuntime();
    }

    private boolean awaitingWindow(EntityPlayerSP player) {
        boolean pending = player == awaitingWindowPlayer && minecraft.theWorld == awaitingWindowWorld
                && System.nanoTime() < awaitingWindowUntil;
        if (!pending) clearWindowWait();
        return minecraft.currentScreen == null && (pending || RavenBlockAccess.isBindDown(minecraft.gameSettings.keyBindUseItem));
    }

    public void onGuiOpening(GuiScreen screen) {
        if (screen instanceof GuiContainer && !(screen instanceof GuiInventory)) {
            clearWindowWait();
            resetRuntime();
        }
    }

    private void clearWindowWait() {
        awaitingWindowPlayer = null;
        awaitingWindowWorld = null;
        awaitingWindowUntil = 0;
    }

    private static boolean combatHasTarget() {
        KillAuraModule aura = KillAuraModule.activeController();
        return aura != null && aura.isEnabled() && aura.getTarget() != null;
    }

    static InventoryLayout layout() {
        InventoryEditorModule editor = dev.vibe.features.FeatureModule.module(InventoryEditorModule.class);
        return editor == null ? new InventoryLayout() : editor.getLayout();
    }

    private PendingAction arrangeOne(Container container, InventoryLayout layout) {
        Map<Integer, Type> assignments = layout.assignments();
        Type[] armor = {Type.HELMET, Type.CHESTPLATE, Type.LEGGINGS, Type.BOOTS};
        for (int index = 0; index < armor.length; index++) {
            if (!layout.isAssigned(armor[index]) && !assignments.containsKey(36 + index)) assignments.put(36 + index, armor[index]);
        }
        List<Map.Entry<Integer, Type>> ordered = new ArrayList<Map.Entry<Integer, Type>>(assignments.entrySet());
        ordered.sort((a, b) -> Integer.compare(priority(a.getValue()), priority(b.getValue())));
        for (Map.Entry<Integer, Type> assignment : ordered) {
            if (assignment.getKey() >= 40) continue;
            int target = InventoryLayout.toContainerSlot(assignment.getKey());
            if (target < 0 || target >= container.inventorySlots.size() || layout.isIgnoredContainerSlot(target)) continue;
            Type type = assignment.getValue();
            ItemStack existing = container.getSlot(target).getStack();
            if (type == Type.BARRIER) {
                if (existing != null && !dropBlocked(target, existing)) {
                    return protectedFromDrop(existing) ? null : PendingAction.drop(target, existing);
                }
                continue;
            }
            int source = findBest(container, layout, type, target);
            if (source < 0 || source == target) continue;
            ItemStack best = container.getSlot(source).getStack();
            if (!InventoryLayout.matches(type, existing) || score(best) > score(existing) + 0.001D) {
                if(existing==null&&best.getItem() instanceof ItemArmor&&target==5+((ItemArmor)best.getItem()).armorType)
                    return PendingAction.equip(source, target, best);
                PendingAction move = swapSlots(container, layout, source, target);
                if (move != null) return move;
                if (existing != null) {
                    int park = findSafePlace(container, layout, existing);
                    if (park >= 0 && !container.getSlot(park).getHasStack()) {
                        PendingAction clear = swapSlots(container, layout, target, park);
                        if (clear != null) return clear;
                    }
                }
            }
        }
        return null;
    }

    private PendingAction swapSlots(Container container, InventoryLayout layout, int source, int target) {
        Slot from = container.getSlot(source);
        Slot to = container.getSlot(target);
        ItemStack incoming = from.getStack();
        ItemStack displaced = to.getStack();
        if (!accepts(from, displaced) || !accepts(to, incoming)) return null;
        if (target >= 36) return PendingAction.swap(source, target - 36, incoming, displaced, null);
        if (source >= 36) return PendingAction.swap(target, source - 36, displaced, incoming, null);

        int buffer = -1;
        for (int button = 0; button < 9; button++) {
            if (minecraft.thePlayer != null && button == minecraft.thePlayer.inventory.currentItem) continue;
            Type assignment = layout.get(button);
            if (assignment == Type.IGNORE || assignment == Type.BARRIER
                    || !accepts(from, container.getSlot(36 + button).getStack())) continue;
            buffer = button;
            if (assignment == null) break;
        }
        if (buffer < 0) return null;

        ItemStack original = container.getSlot(36 + buffer).getStack();
        // Move the source through an unselected hotbar slot, then restore its original contents.
        PendingAction restore = ItemStack.areItemStacksEqual(original, displaced) ? null
                : PendingAction.swap(source, buffer, original, displaced, null);
        PendingAction place = PendingAction.swap(target, buffer, displaced, incoming, restore);
        place.onConflict = PendingAction.swap(source, buffer, original, incoming, null);
        return PendingAction.swap(source, buffer, incoming, original, place);
    }

    private static boolean accepts(Slot slot, ItemStack stack) {
        return stack == null || slot.isItemValid(stack) && stack.stackSize <= slot.getItemStackLimit(stack);
    }

    private static int priority(Type type) {
        if (type == Type.SWORD) return 0;
        return type == Type.HELMET || type == Type.CHESTPLATE || type == Type.LEGGINGS || type == Type.BOOTS ? 1 : 2;
    }

    private int findBest(Container container, InventoryLayout layout, Type type, int preferred) {
        int best = InventoryLayout.matches(type, container.getSlot(preferred).getStack()) ? preferred : -1;
        double bestScore = best < 0 ? Double.NEGATIVE_INFINITY : score(container.getSlot(best).getStack());
        for (int slot = 5; slot <= 44; slot++) {
            if (layout.isIgnoredContainerSlot(slot)) continue;
            ItemStack stack = container.getSlot(slot).getStack();
            if (!InventoryLayout.matches(type, stack)) continue;
            if (slot != preferred && isReserved(layout, slot, stack)) continue;
            double value = score(stack);
            if (best < 0 || value > bestScore) {
                best = slot;
                bestScore = value;
            }
        }
        return best;
    }

    private PendingAction dropOneBinItem(Container container, InventoryLayout layout) {
        for (int slot : playerSlots()) {
            if (layout.isIgnoredContainerSlot(slot)) continue;
            ItemStack stack = container.getSlot(slot).getStack();
            if (protectedFromDrop(stack) || dropBlocked(slot, stack)) continue;
            Type type = classify(stack);
            if (type != null && layout.isDropType(type)) return PendingAction.drop(slot, stack);
        }
        return null;
    }

    private PendingAction dropOneDuplicate(Container container, InventoryLayout layout) {
        for (int slot : playerSlots()) {
            if (layout.isIgnoredContainerSlot(slot)) continue;
            ItemStack stack = container.getSlot(slot).getStack();
            if (protectedFromDrop(stack) || dropBlocked(slot, stack)) continue;
            Type type = classify(stack);
            if (type == null || !isUnique(type)) continue;
            int preferred = slot;
            if (stack.getItem() instanceof ItemArmor) preferred = 5 + ((ItemArmor) stack.getItem()).armorType;
            else for (Map.Entry<Integer, Type> assignment : layout.assignments().entrySet()) {
                if (assignment.getKey() < 40 && assignment.getValue() == type) preferred = InventoryLayout.toContainerSlot(assignment.getKey());
            }
            // All copies use one deterministic keeper, including exact ties.
            // Equipped armour participates so a spare is not mistaken for the best.
            int best = findBest(container, layout, type, preferred);
            if (best == slot) {
                for (int other = 5; other < slot; other++) {
                    if (!layout.isIgnoredContainerSlot(other) && InventoryLayout.matches(type, container.getSlot(other).getStack())
                            && Math.abs(score(container.getSlot(other).getStack()) - score(stack)) < 0.000001D) { best = other; break; }
                }
            }
            if (best >= 0 && best != slot && score(container.getSlot(best).getStack()) >= score(stack)) {
                return PendingAction.drop(slot, stack);
            }
        }
        return null;
    }

    private PendingAction dropExcess(Container container, InventoryLayout layout) {
        List<Integer> food = new ArrayList<Integer>();
        List<Integer> blocks = new ArrayList<Integer>();
        for (int slot : playerSlots()) {
            if (layout.isIgnoredContainerSlot(slot)) continue;
            ItemStack stack = container.getSlot(slot).getStack();
            if (protectedFromDrop(stack)) continue;
            if (stack == null) continue;
            if (countsAsFood(stack)) food.add(slot);
            if (countsAsBlock(stack)) blocks.add(slot);
        }
        if (food.size() > maxFoodSlots.getInt()) {
            for (int i = food.size() - 1; i >= 0; i--) {
                int slot = food.get(i);
                if (!isReserved(layout, slot, container.getSlot(slot).getStack())
                        && !dropBlocked(slot, container.getSlot(slot).getStack()))
                    return PendingAction.drop(slot, container.getSlot(slot).getStack());
            }
        }
        if (blocks.size() > maxBlockSlots.getInt()) {
            int smallest = -1;
            for (int slot : blocks) {
                if (!isReserved(layout, slot, container.getSlot(slot).getStack())
                        && !dropBlocked(slot, container.getSlot(slot).getStack())
                        && (smallest < 0 || container.getSlot(slot).getStack().stackSize < container.getSlot(smallest).getStack().stackSize)) smallest = slot;
            }
            if (smallest >= 0) return PendingAction.drop(smallest, container.getSlot(smallest).getStack());
        }
        return null;
    }

    private boolean executePending(Container container, PendingAction action, long now) {
        if (action == null || container != minecraft.thePlayer.openContainer
                || action.slot < 0 || action.slot >= container.inventorySlots.size()) {
            pendingAction = null;
            return false;
        }
        long interval = pick(delay);lastInterval=interval;
        if (action.kind == ActionKind.DROP) {
            ItemStack stack = container.getSlot(action.slot).getStack();
            if (protectedFromDrop(stack) || !ItemStack.areItemStacksEqual(stack, action.expectedSlot)) {
                pendingAction = null;
                return false;
            }
            if (!clicks.click(container, action.slot, 1, 4, interval)) return false;
            ItemStack after = container.getSlot(action.slot).getStack();
            if (ItemStack.areItemStacksEqual(after, action.expectedSlot)) {
                // The drop key was swallowed (drop confirmation, a rejected
                // transaction or a lagging server). Retrying the same stack
                // every interval is what caused the endless Q-drop loop, so
                // leave this exact stack alone for a few seconds.
                dropBlockedSlot = action.slot;
                dropBlockedItem = action.expectedSlot.getItem();
                dropBlockedDamage = action.expectedSlot.getItemDamage();
                dropBlockedUntil = now + 5000L;
                return fail(now);
            }
            cursorSlot = action.slot;
            cursorUntil = now + 450L;
            pendingAction = null;
            strikes = 0;
            return true;
        }
        if (action.kind == ActionKind.EQUIP) {
            if (!ItemStack.areItemStacksEqual(container.getSlot(action.slot).getStack(), action.expectedSlot)
                    || container.getSlot(action.target).getHasStack()) {
                pendingAction = null;
                return false;
            }
            if (!clicks.click(container, action.slot, 0, 1, interval)) return false;
            if (!ItemStack.areItemStacksEqual(container.getSlot(action.target).getStack(), action.expectedSlot)) return fail(now);
            return finishClick(null, action.target, now);
        }
        if (action.kind == ActionKind.HOTBAR_SWAP) {
            Slot hovered = container.getSlot(action.slot);
            Slot hotbar = container.getSlot(36 + action.hotbarButton);
            if (!ItemStack.areItemStacksEqual(hovered.getStack(), action.expectedSlot)
                    || !ItemStack.areItemStacksEqual(hotbar.getStack(), action.expectedHotbar)) {
                pendingAction = action.onConflict;
                return false;
            }
            if (!clicks.click(container, action.slot, action.hotbarButton, 2, interval)) return false;
            if (!ItemStack.areItemStacksEqual(hotbar.getStack(), action.expectedSlot)
                    || !ItemStack.areItemStacksEqual(hovered.getStack(), action.expectedHotbar)) return fail(now);
            return finishClick(action.next, action.slot, now);
        }

        ItemStack held = minecraft.thePlayer.inventory.getItemStack();
        if (!CursorClicks.canPlace(container.getSlot(action.slot), held)) {
            pendingAction = null;
            return false;
        }
        int before = held.stackSize;
        if (!clicks.click(container, action.slot, 0, 0, interval)) return false;
        ItemStack after = minecraft.thePlayer.inventory.getItemStack();
        if (after != null && (!ItemStack.areItemsEqual(held, after) || after.stackSize >= before)) return fail(now);
        return finishClick(null, action.slot, now);
    }

    private boolean finishClick(PendingAction next, int slot, long now) {
        pendingAction = next;
        cursorSlot = slot;
        cursorUntil = now + 450L;
        strikes = 0;
        return true;
    }

    /** The click was sent, but the stack is still where it was. Wait longer before trying that sort again. */
    private boolean fail(long now) {
        pendingAction = null;
        strikes = Math.min(6, strikes + 1);
        long pause = Math.max(lastInterval, 200L * strikes);
        if (nextAction < now + pause) nextAction = now + pause;
        return false;
    }

    /** First slot where the cursor stack can be set down safely. */
    private int findSafePlace(Container container, InventoryLayout layout, ItemStack carried) {
        if (carried.getItem() instanceof ItemArmor) {
            int armorSlot = 5 + ((ItemArmor) carried.getItem()).armorType;
            if (armorSlot < container.inventorySlots.size() && !layout.isIgnoredContainerSlot(armorSlot)
                    && CursorClicks.canPlace(container.getSlot(armorSlot), carried)) return armorSlot;
        }
        int empty = -1;
        int assignedEmpty = -1;
        int merge = -1;
        for (int slot = 9; slot <= 44 && slot < container.inventorySlots.size(); slot++) {
            if (layout.isIgnoredContainerSlot(slot) || assignedType(layout, slot) == Type.BARRIER) continue;
            net.minecraft.inventory.Slot target = container.getSlot(slot);
            if (!CursorClicks.canPlace(target, carried)) continue;
            if (!target.getHasStack()) {
                if (assignedType(layout, slot) == null) {
                    if (empty < 0) empty = slot;
                } else if (assignedEmpty < 0) assignedEmpty = slot;
            } else if (merge < 0) merge = slot;
        }
        if (empty >= 0) return empty;
        if (assignedEmpty >= 0) return assignedEmpty;
        return merge;
    }

    private static Type assignedType(InventoryLayout layout, int containerSlot) {
        for (Map.Entry<Integer, Type> entry : layout.assignments().entrySet()) {
            if (entry.getKey() < 40 && InventoryLayout.toContainerSlot(entry.getKey()) == containerSlot) return entry.getValue();
        }
        return null;
    }

    private static boolean isUnique(Type type) {
        return type == Type.SWORD || type == Type.PICKAXE || type == Type.AXE || type == Type.SHOVEL || type == Type.HOE
                || type == Type.HELMET || type == Type.CHESTPLATE || type == Type.LEGGINGS || type == Type.BOOTS||type==Type.BOW||type==Type.ROD;
    }
    public boolean hasPendingInteraction() {
        return pendingAction != null && canManage() && !awaitingWindow(minecraft.thePlayer)
                && (minecraft.currentScreen != null || !combatHasTarget());
    }
    public boolean ownsDispatcher(ContainerClickDispatcher dispatcher){return clicks==dispatcher;}
    /**
     * Golden apples are PvP supplies, including renamed healing heads, so the
     * automatic cleanup paths never discard them even when Drop confirm is
     * off. Other items keep following the configured drop bin and QoL guard.
     */
    private static boolean protectedFromDrop(ItemStack stack) {
        return stack != null && (stack.getItem() == Items.golden_apple
                || dev.vibe.inventory.DropConfirmation.protects(stack));
    }

    /** A refused drop must not be retried every interval on the same stack. */
    private boolean dropBlocked(int slot, ItemStack stack) {
        if (slot != dropBlockedSlot || stack == null || System.currentTimeMillis() >= dropBlockedUntil) return false;
        return stack.getItem() == dropBlockedItem && stack.getItemDamage() == dropBlockedDamage;
    }
    public static boolean isReserved(InventoryLayout layout, int containerSlot, ItemStack stack) {
        for (Map.Entry<Integer,Type> entry : layout.assignments().entrySet())
            if (entry.getKey() < 40 && InventoryLayout.toContainerSlot(entry.getKey()) == containerSlot
                    && InventoryLayout.matches(entry.getValue(), stack)) return true;
        return false;
    }

    private long pick(RangeSetting setting) {
        int min = setting.getMinInt();
        int max = setting.getMaxInt();
        return min + (max <= min ? 0 : random.nextInt(max - min + 1));
    }

    public boolean shouldDrawCursor() {
        return isEnabled() && cursorSlot >= 0 && System.currentTimeMillis() < cursorUntil;
    }

    public int getCursorSlot() { return cursorSlot; }

    private void resetRuntime() {
        session.close();
        startedAt = 0L;
        nextAction = 0L;
        pendingAction = null;
        activeContainer = null;
        cursorSlot = -1;
        cursorUntil = 0L;
        dropBlockedSlot = -1;
        dropBlockedItem = null;
        dropBlockedDamage = 0;
        dropBlockedUntil = 0L;
        strikes = 0;
        clicks.reset();
    }

    private List<Integer> playerSlots() {
        List<Integer> result = new ArrayList<Integer>();
        for (int slot = 9; slot <= 44; slot++) result.add(slot);
        return result;
    }

    public static Type classify(ItemStack stack) {
        for (Type type : Type.values()) {
            if (type != Type.BARRIER && InventoryLayout.matches(type, stack)) return type;
        }
        return null;
    }

    /** Shared filter used by Chest Stealer: leave low-value chest clutter behind. */
    public static boolean shouldKeep(ItemStack stack) {
        if (stack == null) return false;
        return classify(stack) != null || stack.getItem() instanceof ItemBlock || stack.getItem() instanceof ItemFood
                || stack.getItem() instanceof ItemSword || stack.getItem() instanceof ItemTool || stack.getItem() instanceof ItemArmor;
    }

    static Type lootEquipmentType(ItemStack stack) {
        Type type = classify(stack);
        return isUnique(type) ? type : null;
    }

    static boolean wantsChestLoot(ItemStack stack, Container inventory, InventoryLayout layout, InventoryManagerModule manager) {
        if (!shouldKeep(stack)) return false;
        Type equipment = lootEquipmentType(stack);
        if (equipment != null) {
            double quality = score(stack);
            for (int slot = 5; slot <= 44; slot++) {
                ItemStack owned = inventory.getSlot(slot).getStack();
                if (InventoryLayout.matches(equipment, owned) && score(owned) >= quality) return false;
            }
        }
        if (protectedFromDrop(stack)) return true;
        if (layout.isDropType(classify(stack))) return false;

        boolean food = countsAsFood(stack);
        boolean block = countsAsBlock(stack);
        int limit = food ? (manager == null ? DEFAULT_FOOD_SLOTS : manager.maxFoodSlots.getInt())
                : block ? (manager == null ? DEFAULT_BLOCK_SLOTS : manager.maxBlockSlots.getInt()) : Integer.MAX_VALUE;
        int occupied = 0;
        int firstEmpty = -1;
        int remaining = stack.stackSize;
        // A chest quick-move merges into the player's inventory from the last slot first.
        for (int slot = 44; slot >= 9; slot--) {
            net.minecraft.inventory.Slot destination = inventory.getSlot(slot);
            ItemStack owned = destination.getStack();
            if (owned == null) {
                if (firstEmpty < 0) firstEmpty = slot;
                continue;
            }
            if ((food && countsAsFood(owned) || block && countsAsBlock(owned))
                    && !layout.isIgnoredContainerSlot(slot) && !protectedFromDrop(owned)) occupied++;
            if (remaining > 0 && CursorClicks.canPlace(destination, stack)) {
                if (assignedType(layout, slot) == Type.BARRIER) return false;
                remaining -= Math.min(destination.getSlotStackLimit(), owned.getMaxStackSize()) - owned.stackSize;
            }
        }
        if (remaining <= 0) return true;
        if (firstEmpty < 0) return occupied < limit;
        Type assigned = assignedType(layout, firstEmpty);
        return assigned != Type.BARRIER && (occupied < limit || assigned == Type.IGNORE || InventoryLayout.matches(assigned, stack));
    }

    private static boolean countsAsFood(ItemStack stack) {
        return stack.getItem() instanceof ItemFood && stack.getItem() != Items.golden_apple;
    }

    private static boolean countsAsBlock(ItemStack stack) {
        return stack.getItem() instanceof ItemBlock;
    }

    /**
     * Smart ItemESP follows the actual inventory-editor drop-bin policy,
     * rather than the older generic chest-loot predicate. Items assigned to
     * a drop-bin category are deliberately hidden because the manager will
     * discard them; unassigned stacks stay visible because this manager never
     * discards them merely for being unclassified.
     */
    public static boolean shouldKeepForItemEsp(ItemStack stack) {
        if (stack == null) return false;
        Vibe vibe = Vibe.getInstance();
        InventoryEditorModule editor = vibe == null || vibe.getModuleManager() == null
                ? null : vibe.getModuleManager().getModule(InventoryEditorModule.class);
        if (editor == null) return shouldKeep(stack);
        Type type = classify(stack);
        return type == null || !editor.getLayout().isDropType(type);
    }

    static double score(ItemStack stack) {
        if (stack == null) return Double.NEGATIVE_INFINITY;
        double result = stack.stackSize * 0.01D;
        if (stack.getItem() instanceof ItemSword) {
            result += ((ItemSword) stack.getItem()).getDamageVsEntity()
                    + EnchantmentHelper.getEnchantmentLevel(Enchantment.sharpness.effectId, stack) * 1.25D;
            int fire = EnchantmentHelper.getEnchantmentLevel(Enchantment.fireAspect.effectId, stack);
            result += fire == 1 ? 0.66D : fire >= 2 ? 0.99D : 0.0D;
        } else if (stack.getItem() instanceof ItemTool) {
            ItemTool tool = (ItemTool) stack.getItem();
            net.minecraft.block.Block block = tool instanceof net.minecraft.item.ItemPickaxe ? net.minecraft.init.Blocks.stone
                    : tool instanceof net.minecraft.item.ItemAxe ? net.minecraft.init.Blocks.log : net.minecraft.init.Blocks.dirt;
            result += tool.getStrVsBlock(stack, block)
                    + Item.ToolMaterial.valueOf(tool.getToolMaterialName()).getHarvestLevel() * 2.0D
                    + EnchantmentHelper.getEnchantmentLevel(Enchantment.efficiency.effectId, stack) * 1.5D;
        } else if (stack.getItem() instanceof net.minecraft.item.ItemHoe) {
            result += stack.getMaxDamage() * 0.005D;
        } else if (stack.getItem() instanceof ItemArmor) {
            result += ((ItemArmor) stack.getItem()).damageReduceAmount
                    + EnchantmentHelper.getEnchantmentLevel(Enchantment.protection.effectId, stack) * 0.25D;
        } else if(stack.getItem()==Items.bow){
            result+=EnchantmentHelper.getEnchantmentLevel(Enchantment.power.effectId,stack)*2.5
                    +EnchantmentHelper.getEnchantmentLevel(Enchantment.punch.effectId,stack)*.75
                    +EnchantmentHelper.getEnchantmentLevel(Enchantment.flame.effectId,stack)*.6
                    +EnchantmentHelper.getEnchantmentLevel(Enchantment.infinity.effectId,stack)*1.5;
        } else if(stack.getItem()==Items.fishing_rod){
            result+=EnchantmentHelper.getEnchantmentLevel(Enchantment.unbreaking.effectId,stack)*.15;
        } else {
            result += stack.stackSize * 0.1D;
        }
        return result - stack.getItemDamage() * 0.0001D;
    }

    private enum ActionKind { DROP, HOTBAR_SWAP, PLACE, EQUIP }

    private static final class PendingAction {
        private final ActionKind kind;
        private final int slot;
        private final int target;
        private final int hotbarButton;
        private final ItemStack expectedSlot;
        private final ItemStack expectedHotbar;
        private final PendingAction next;
        private PendingAction onConflict;

        private PendingAction(ActionKind kind, int slot, int target, int hotbarButton,
                ItemStack expectedSlot, ItemStack expectedHotbar, PendingAction next) {
            this.kind = kind;
            this.slot = slot;
            this.target = target;
            this.hotbarButton = hotbarButton;
            this.expectedSlot = expectedSlot == null ? null : expectedSlot.copy();
            this.expectedHotbar = expectedHotbar == null ? null : expectedHotbar.copy();
            this.next = next;
        }

        private static PendingAction drop(int slot, ItemStack stack) {
            return new PendingAction(ActionKind.DROP, slot, -1, -1, stack, null, null);
        }

        private static PendingAction swap(int slot, int button, ItemStack hovered, ItemStack hotbar, PendingAction next) {
            return new PendingAction(ActionKind.HOTBAR_SWAP, slot, -1, button, hovered, hotbar, next);
        }

        private static PendingAction equip(int source, int target, ItemStack stack) {
            return new PendingAction(ActionKind.EQUIP, source, target, -1, stack, null, null);
        }

        private static PendingAction placeHeld(int slot) {
            return new PendingAction(ActionKind.PLACE, slot, -1, -1, null, null, null);
        }
    }
}
