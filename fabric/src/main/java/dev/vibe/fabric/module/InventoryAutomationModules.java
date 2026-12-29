package dev.vibe.fabric.module;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.InventoryEditor.Type;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.inventory.InventorySlots;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import dev.vibe.fabric.screen.ViaFabricProtocols;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.tags.EnchantmentTags;
import org.lwjgl.sdl.SDLMouse;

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
    public final Option csMisses = Option.number("Misses (%)", 0, 0, 100, 1);
    public final Option csCursorSpeed = Option.range("Cursor Speed", 175, 260, 25, 900, 5)
            .when(() -> csMode.value().equals("Advanced"));
    public final Option csRandomPath = Option.number("Path Variation (%)", 0, 0, 100, 1)
            .when(() -> csMode.value().equals("Advanced"));
    public final Option csPath = Option.toggle("Show Cursor Path", true).when(() -> csMode.value().equals("Advanced"));
    public final Option csHighlight = Option.toggle("Highlight Items", true);
    public final Option csColor = Option.legacy(new dev.vibe.setting.ColorSetting("Highlight Color", 0xff4ce3cb,
            () -> csHighlight.on() || csPath.visible() && csPath.on()));
    public final ChestAura chestAura = new ChestAura(() -> this.chestStealer.active());
    public final Module chestStealer = Modules.toggle("ChestStealer", "World",
            "Loot useful items and optionally open nearby chests", false,
            java.util.stream.Stream.concat(java.util.stream.Stream.of(
                    csMode, csSilent, csSmart, csStartDelay, csStealDelay, csAutoClose, csTitleCheck,
                    csCloseDelay, csSelection, csMisses, csCursorSpeed, csRandomPath, csPath, csHighlight, csColor),
                    chestAura.options().stream()).toArray(Option[]::new));

    // Inventory Manager
    public final Option imMode = Option.choice("Mode", "OpenInv", "OpenInv", "Vanilla");
    public final Option imStartDelay = Option.range("Start Delay (ms)", 160, 320, 0, 2500, 10);
    public final Option imDelay = Option.range("Sort Delay (ms)", 80, 150, 0, 1500, 5);
    public final Option imDropDuplicates = Option.toggle("Drop Duplicates", false);
    public final Option imMaxFood = Option.number("Max Food Slots", 8, 0, 36, 1);
    public final Option imMaxBlocks = Option.number("Max Block Slots", 18, 0, 36, 1);
    public final Option imHighlight = Option.toggle("Highlight Items", true);
    public final Option imColor = Option.legacy(new dev.vibe.setting.ColorSetting("Highlight Color", 0xff79adff, imHighlight::on));
    public final Module inventoryManager = Modules.toggle("Inventory Manager", "World",
            "Sort tools, armour and supplies into the Inventory Editor layout", false,
            imMode, imStartDelay, imDelay, imDropDuplicates, imMaxFood, imMaxBlocks, imHighlight, imColor);

    // Crafter
    public final Option crGear = Option.multi("Craft",
            List.of("Sword", "Helmet", "Chestplate", "Leggings", "Boots", "Boat", "Planks", "Shield"),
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
    private ContainerScreen silentScreen;
    private LocalPlayer silentPlayer;
    private ClientLevel silentLevel;

    public Screen onScreenOpening(Minecraft client, Screen next, Screen current) {
        ContainerScreen held = silentWindow(client);
        if (held != null && next instanceof InventoryScreen) {
            clearSilent();
            return held;
        }
        if (held != null && next != null && !(next instanceof ContainerScreen)) {
            clearSilent();
            if (held.getMenu().getCarried().isEmpty()) client.player.closeContainer();
        }
        if (!chestStealer.active() || !csSilent.on() || current != null || client.player == null
                || client.level == null || !client.player.isAlive() || client.player.isSpectator()
                || RewoundPitModule.reservesActions() || VibeFabric.MODULES.autoSeller.busy() || !(next instanceof ContainerScreen screen)
                || !(screen.getMenu() instanceof ChestMenu) || !eligibleTitle(screen)) return next;
        silentScreen = screen;
        silentPlayer = client.player;
        silentLevel = client.level;
        return null;
    }

    private boolean eligibleTitle(ContainerScreen screen) {
        if (!csTitleCheck.on()) return true;
        String title = screen.getTitle().getString().toLowerCase(Locale.ROOT);
        return title.contains("chest") || title.contains("container") || title.contains("barrel") || title.contains("shulker");
    }

    /** Whether ChestStealer takes care of the chest that is open now. */
    boolean loots(Minecraft client) {
        ContainerScreen screen = client.gui.screen() instanceof ContainerScreen visible ? visible : silentWindow(client);
        return chestStealer.active() && screen != null && eligibleTitle(screen);
    }

    private ContainerScreen silentWindow(Minecraft client) {
        return silentScreen != null && silentPlayer == client.player && silentLevel == client.level
                && silentPlayer.isAlive() && silentPlayer.containerMenu == silentScreen.getMenu() ? silentScreen : null;
    }

    private void clearSilent() { silentScreen = null; silentPlayer = null; silentLevel = null; }
    private void revealSilent(Minecraft client) {
        ContainerScreen held = silentWindow(client);
        clearSilent();
        if (held != null && client.gui.screen() == null) client.gui.setScreen(held);
    }
    private int initialWanted, remainingWanted;

    public float lootProgress(Minecraft client) {
        if (!chestStealer.active() || activeChest == null || initialWanted <= 0
                || client.player == null || !client.player.isAlive() || client.player.containerMenu != activeChest)
            return -1;
        ContainerScreen screen = client.gui.screen() instanceof ContainerScreen visible ? visible : silentWindow(client);
        if (screen == null || screen.getMenu() != activeChest || !eligibleTitle(screen)) return -1;
        return Math.clamp(1f - remainingWanted / (float) initialWanted, 0f, 1f);
    }
    private long nextStealMs;
    private long emptyChestAt;
    private long nextSortMs;
    private InventoryMenu sortingMenu;
    private final RepeatGuard<InventoryMove> sortAttempts = new RepeatGuard<>();
    private final CraftingController crafting = new CraftingController(this);

    public void tick(Minecraft client) {
        if (RewoundPitModule.reservesActions() || VibeFabric.MODULES.movement.elytraSwap.busy() || VibeFabric.MODULES.autoSeller.busy()) {
            activeChest = null;
            route.clear();
            sortingMenu = null;
            markedMenu = null;
            return;
        }
        tickChestStealer(client);
        tickInventoryManager(client);
        crafting.tick(client);
    }

    private final List<Slot> route = new ArrayList<>();
    private List<Slot> wantedSlots = List.of();
    private Slot missTarget;
    private boolean missed;
    private float cursorX, cursorY, startX, startY;
    private long depart, arrive;
    private int variation = -1;
    private AbstractContainerMenu markedMenu;
    private int sourceSlot, targetSlot;
    private long markedAt;

    void startCursor(Slot bottomMiddle) {
        cursorX = startX = bottomMiddle.x + 8;
        cursorY = startY = bottomMiddle.y + 8;
        route.clear();
        missTarget = null;
        missed = false;
        depart = arrive = 0;
    }

    private static double distance(Slot slot, float x, float y) {
        return Math.hypot(slot.x + 8 - x, slot.y + 8 - y);
    }

    static List<Slot> plan(List<Slot> candidates, float x, float y, int chance, java.util.random.RandomGenerator rng) {
        var pool = new ArrayList<>(candidates);
        var path = new ArrayList<Slot>(pool.size());
        while (!pool.isEmpty()) {
            Slot next = pool.getFirst();
            double closest = distance(next, x, y);
            for (Slot slot : pool) {
                double d = distance(slot, x, y);
                if (d < closest) { closest = d; next = slot; }
            }
            if (closest > 0 && chance > 0 && rng.nextInt(100) < chance) {
                Slot nearest = next;
                int alternatives = 0;
                for (Slot slot : pool) {
                    if (slot != nearest && distance(slot, x, y) <= closest + 18 && rng.nextInt(++alternatives) == 0)
                        next = slot;
                }
            }
            pool.remove(next);
            path.add(next);
            x = next.x + 8;
            y = next.y + 8;
        }
        return path;
    }

    static Slot emptyNear(List<Slot> slots, Slot from, Slot to, java.util.random.RandomGenerator rng) {
        Slot choice = null;
        double shortest = Double.POSITIVE_INFINITY;
        for (Slot slot : slots) {
            if (slot.hasItem()) continue;
            double detour = (from == null ? 0 : distance(slot, from.x + 8, from.y + 8))
                    + distance(slot, to.x + 8, to.y + 8) + rng.nextDouble() * 9;
            if (detour < shortest) {
                choice = slot;
                shortest = detour;
            }
        }
        return choice;
    }

    private Slot chooseMiss(List<Slot> chestSlots, Slot from, Slot to) {
        var rng = ThreadLocalRandom.current();
        return !missed && csMisses.number() > 0 && rng.nextInt(100) < csMisses.number()
                ? emptyNear(chestSlots, from, to, rng) : null;
    }

    private void travel(long now, List<Slot> chestSlots, Slot from) {
        if (route.isEmpty()) return;
        missTarget = chooseMiss(chestSlots, from, route.getFirst());
        if (missTarget != null) route.addFirst(missTarget);
        var next = route.getFirst();
        startX = cursorX;
        startY = cursorY;
        float lastCursorTravel = (float)distance(next, startX, startY);
        cursorX = next.x + 8;
        cursorY = next.y + 8;
        depart = now;
        arrive = now + Math.max(18, Math.round(1000.0 * Math.max(4, lastCursorTravel) / sample(csCursorSpeed)));
    }

    public record Path(float x, float y, List<Slot> slots, int color) {}
    public Path path(AbstractContainerMenu menu, long now) {
        if (menu != activeChest || !chestStealer.active() || !csPath.on() || !csMode.value().equals("Advanced")
                || route.isEmpty()) return null;
        float t = travelProgress(now);
        return new Path(startX + t * (cursorX - startX), startY + t * (cursorY - startY), route, csColor.argb());
    }

    private float travelProgress(long now) {
        float t = Math.clamp((now - depart) / (float)Math.max(1, arrive - depart), 0f, 1f);
        return t * t * (3 - 2 * t);
    }

    private void mark(AbstractContainerMenu menu, int source, int destination, long now) {
        markedMenu = menu;
        sourceSlot = source;
        targetSlot = destination;
        markedAt = now;
    }

    public int highlight(AbstractContainerMenu menu, Slot slot, long now) {
        if (menu == activeChest && chestStealer.active() && csHighlight.on()) {
            if (!route.isEmpty() && route.getFirst() == slot) return csColor.argb();
            if (wantedSlots.contains(slot)) return fade(csColor.argb(), .38f);
        }
        if (menu != markedMenu || now - markedAt >= 420) return 0;
        int color;
        if (menu == activeChest && chestStealer.active() && csHighlight.on()) color = csColor.argb();
        else if (menu == sortingMenu && inventoryManager.active() && imHighlight.on())
            color = targetSlot < 0 ? 0xffff697b : slot.index == targetSlot ? 0xff50e6a3 : imColor.argb();
        else return 0;
        return slot.index == sourceSlot || slot.index == targetSlot ? fade(color, 1 - (now - markedAt) / 420f) : 0;
    }

    private static int fade(int color, float alpha) {
        return (color & 0xffffff) | Math.round((color >>> 24) * alpha) << 24;
    }

    private void tickChestStealer(Minecraft client) {
        LocalPlayer p = client.player;
        if (!chestStealer.active() || !csSilent.on()) revealSilent(client);
        ContainerScreen screen = client.gui.screen() instanceof ContainerScreen visible ? visible : silentWindow(client);
        if (!chestStealer.active() || p == null || client.gameMode == null
                || screen == null
                || !(screen.getMenu() instanceof ChestMenu chest) || p.containerMenu != chest || !eligibleTitle(screen)) {
            if (silentScreen != null && silentWindow(client) == null) clearSilent();
            activeChest = null;
            route.clear();
            wantedSlots = List.of();
            emptyChestAt = 0;
            return;
        }
        long now = System.nanoTime() / 1_000_000L;
        if (activeChest != chest) {
            activeChest = chest;
            startCursor(chest.getSlot(chest.getRowCount() * 9 - 5));
            initialWanted = remainingWanted = 0;
            emptyChestAt = 0;
            nextStealMs = now + sample(csStartDelay);
        }
        if (!chest.getCarried().isEmpty()) {
            route.clear();
            missTarget = null;
            wantedSlots = List.of();
            emptyChestAt = 0;
            return;
        }
        int chestSlots = chest.getRowCount() * 9;
        List<Slot> chestArea = chest.slots.subList(0, chestSlots);
        InventorySlots<Type> layout = VibeFabric.MODULES.inventoryEditor.effectiveLayout(p);
        List<Slot> wanted = csSmart.on()
                ? smartLoot(chestArea, p.inventoryMenu.slots.subList(InventoryMenu.ARMOR_SLOT_START, ownedSlotEnd(p.inventoryMenu)),
                    chest.slots.subList(chestSlots, chest.slots.size()),
                    layout, imMaxFood.number(), imMaxBlocks.number())
                : chestArea.stream().filter(Slot::hasItem).toList();
        wantedSlots = wanted;
        remainingWanted = wanted.size();
        initialWanted = Math.max(initialWanted, remainingWanted);
        if (wanted.isEmpty()) {
            route.clear();
            missTarget = null;
            if (now < nextStealMs) return;
            if (emptyChestAt == 0) emptyChestAt = now + sample(csCloseDelay);
            if (csAutoClose.on() && now >= emptyChestAt) {
                clearSilent();
                p.closeContainer();
                activeChest = null;
                emptyChestAt = 0;
            }
            else if (!csAutoClose.on()) revealSilent(client);
            return;
        }
        emptyChestAt = 0;
        boolean advanced = csMode.value().equals("Advanced");
        Slot pick;
        if (advanced) {
            int misses = missTarget == null ? 0 : 1;
            if (variation != csRandomPath.number() || wanted.size() + misses != route.size()
                    || !route.containsAll(wanted) || missTarget != null && (missTarget.hasItem() || csMisses.number() == 0)) {
                variation = csRandomPath.number();
                if (!route.isEmpty()) {
                    float progress = travelProgress(now);
                    cursorX = startX + progress * (cursorX - startX);
                    cursorY = startY + progress * (cursorY - startY);
                }
                route.clear();
                route.addAll(plan(wanted, cursorX, cursorY, variation, ThreadLocalRandom.current()));
                travel(Math.max(now, nextStealMs), chestArea, null);
            }
            if (now < arrive) return;
            pick = route.removeFirst();
        } else {
            if (!route.isEmpty()) startCursor(chest.getSlot(chestSlots - 5));
            if (now < nextStealMs) return;
            pick = csSelection.value().equals("Left To Right") ? wanted.getFirst()
                    : wanted.get(ThreadLocalRandom.current().nextInt(wanted.size()));
            missTarget = chooseMiss(chestArea, null, pick);
            if (missTarget != null) pick = missTarget;
        }
        missed = pick == missTarget;
        missTarget = null;
        mark(chest, pick.index, -1, now);
        if (missed) {
            if (!pick.hasItem()) client.gameMode.handleContainerInput(chest.containerId, pick.index, 0, ContainerInput.PICKUP, p);
        } else if (pick.hasItem()) client.gameMode.handleContainerInput(chest.containerId, pick.index, 0, ContainerInput.QUICK_MOVE, p);
        nextStealMs = now + (advanced ? 0 : sample(csStealDelay));
        if (advanced) travel(now, chestArea, pick);
    }

    private void tickInventoryManager(Minecraft client) {
        LocalPlayer p = client.player;
        if (!inventoryManager.active() || p == null || client.gameMode == null || !p.isAlive()) {
            sortingMenu = null;
            return;
        }
        boolean inInventory = client.gui.screen() instanceof InventoryScreen;
        if (imMode.value().equals("OpenInv") && !inInventory) {
            sortingMenu = null;
            return;
        }
        if (p.containerMenu != p.inventoryMenu || client.gui.screen() != null && !inInventory) {
            sortingMenu = null;
            return;
        }
        var menu = p.inventoryMenu;
        long now = System.nanoTime() / 1_000_000L;
        if (sortingMenu != menu) {
            sortingMenu = menu;
            sortAttempts.clear();
            nextSortMs = now + sample(imStartDelay);
        }
        if (crafting.ownsCursor(menu)) return;
        if (inInventory && (SDLMouse.SDL_GetMouseState(null, null)
                & (SDLMouse.SDL_BUTTON_LMASK | SDLMouse.SDL_BUTTON_RMASK)) != 0) {
            // Let the player finish placing or dragging the stack before sorting resumes.
            nextSortMs = Math.max(nextSortMs, now + sample(imDelay));
            return;
        }
        if (now < nextSortMs) return;

        var layout = VibeFabric.MODULES.inventoryEditor.effectiveLayout(p);
        ItemStack carried = menu.getCarried();
        if (!carried.isEmpty()) {
            int slot = findCursorPlacement(p, layout, carried);
            if (slot < 0) slot = makeCursorRoom(p, layout, carried);
            if (slot != NO_SLOT) {
                client.gameMode.handleContainerInput(menu.containerId, slot, 0, ContainerInput.PICKUP, p);
                mark(menu, CURSOR_SLOT, slot, now);
                nextSortMs = now + sample(imDelay);
            }
            return;
        }

        InventoryPlan plan = inventoryPlan(p, layout, imDropDuplicates.on());
        boolean totemLocked = VibeFabric.MODULES.inventoryEditor.offhandLocked();
        InventoryMove move = plan.moves().stream().filter(candidate -> !totemLocked
                || candidate.source() != InventoryMenu.SHIELD_SLOT && candidate.destination() != InventoryMenu.SHIELD_SLOT)
                .filter(candidate -> sortAttempts.count(candidate, now) < 2)
                .findFirst().orElse(null);
        var drop = plan.drops().stream().map(slot -> new InventoryMove(slot, -1, false, false))
                .filter(candidate -> sortAttempts.count(candidate, now) < 2).findFirst().orElse(null);
        if (move != null) {
            // Servers before 1.16 ignore the offhand swap key. A move that did not stick is clicked by hand.
            swap(client, p, move, sortAttempts.count(move, now) > 0);
            sortAttempts.record(move, now);
            mark(menu, move.source(), move.destination(), now);
        } else if (drop != null) {
            int slot = drop.source();
            sortAttempts.record(drop, now);
            client.gameMode.handleContainerInput(menu.containerId, slot, 1, ContainerInput.THROW, p);
            mark(menu, slot, -1, now);
        } else {
            return;
        }
        nextSortMs = now + sample(imDelay);
    }

    private static int findCursorPlacement(LocalPlayer player, InventorySlots<Type> layout, ItemStack carried) {
        var menu = player.inventoryMenu;
        for (int i = InventoryMenu.ARMOR_SLOT_START; i < InventoryMenu.ARMOR_SLOT_END; i++) {
            var slot = menu.getSlot(i);
            Type rule = ruleAt(layout, i);
            if (!slot.hasItem() && (rule == null || matchesSlot(layout, carried, rule)) && canPlace(player, slot, carried))
                return i;
        }
        int assignedEmpty = -1;
        int merge = -1;
        for (int i = InventoryMenu.INV_SLOT_START; i < InventoryMenu.USE_ROW_SLOT_END; i++) {
            Type rule = ruleAt(layout, i);
            if (rule == Type.IGNORE || rule == Type.BARRIER) continue;
            var slot = menu.getSlot(i);
            if (!canPlace(player, slot, carried)) continue;
            if (!slot.hasItem()) {
                if (rule == null) return i;
                if (assignedEmpty < 0) assignedEmpty = i;
            } else if (merge < 0 && ItemStack.isSameItemSameComponents(slot.getItem(), carried)
                    && slot.getItem().getCount() + carried.getCount() <= slot.getMaxStackSize(carried)) {
                merge = i;
            }
        }
        return assignedEmpty >= 0 ? assignedEmpty : merge;
    }

    private static final int NO_SLOT = Integer.MIN_VALUE;

    /** With no free slot left, top up a matching stack or trade the held stack for one that may be thrown away. */
    private static int makeCursorRoom(LocalPlayer player, InventorySlots<Type> layout, ItemStack carried) {
        if (isBinItem(layout, carried)) return AbstractContainerMenu.SLOT_CLICKED_OUTSIDE;
        int bin = NO_SLOT;
        for (int i = InventoryMenu.INV_SLOT_START; i < InventoryMenu.USE_ROW_SLOT_END; i++) {
            Type rule = ruleAt(layout, i);
            if (rule == Type.IGNORE || rule == Type.BARRIER) continue;
            var slot = player.inventoryMenu.getSlot(i);
            if (!slot.mayPickup(player) || !canPlace(player, slot, carried)) continue;
            if (ItemStack.isSameItemSameComponents(slot.getItem(), carried)) {
                if (slot.getItem().getCount() < slot.getMaxStackSize(carried)) return i;
            } else if (bin == NO_SLOT && isBinItem(layout, slot.getItem())) bin = i;
        }
        return bin;
    }

    /** A virtual source used only by the inventory preview while a stack is held by the cursor. */
    public static final int CURSOR_SLOT = -1;

    public record InventoryMove(int source, int destination, boolean swap, boolean reverse) {}
    public record InventoryPlan(List<InventoryMove> moves, List<Integer> drops, Set<Integer> correct) {}

    public InventoryPlan inventoryPlan(LocalPlayer player) {
        return inventoryPlan(player, ItemStack.EMPTY);
    }

    public InventoryPlan inventoryPlan(LocalPlayer player, ItemStack carried) {
        return inventoryPlan(player, VibeFabric.MODULES.inventoryEditor.effectiveLayout(player), imDropDuplicates.on(), carried);
    }

    static InventoryPlan inventoryPlan(LocalPlayer player, InventorySlots<Type> layout, boolean dropDuplicates) {
        return inventoryPlan(player, layout, dropDuplicates, ItemStack.EMPTY);
    }

    private static int ownedSlotEnd(InventoryMenu menu) {
        // ViaFabricPlus omits the offhand slot on older protocols.
        return Math.min(menu.slots.size(), InventoryMenu.SHIELD_SLOT + 1);
    }

    private static InventoryPlan inventoryPlan(LocalPlayer player, InventorySlots<Type> layout, boolean dropDuplicates, ItemStack carried) {
        var menu = player.inventoryMenu;
        int slotEnd = ownedSlotEnd(menu);
        var moves = new ArrayList<InventoryMove>();
        var drops = new ArrayList<Integer>();
        var correct = new HashSet<Integer>();
        var occupied = new HashSet<Integer>();
        boolean legacyMelee = legacyMelee();
        var best = new EnumMap<Type, Integer>(Type.class);
        for (int i = InventoryMenu.ARMOR_SLOT_START; i < slotEnd; i++) {
            if (ruleAt(layout, i) == Type.IGNORE) continue;
            var stack = menu.getSlot(i).getItem();
            Type type = classify(stack);
            if (!uniqueGear(type) || !dropDuplicates && type != Type.SWORD) continue;
            Integer previous = best.get(type);
            int comparison = previous == null ? 1 : compareGear(type, stack, menu.getSlot(previous).getItem(), legacyMelee);
            if (comparison > 0 || comparison == 0 && ruleAt(layout, i) == type && ruleAt(layout, previous) != type) {
                best.put(type, i);
            }
        }
        Type carriedGear = classify(carried);
        if (uniqueGear(carriedGear) && (dropDuplicates || carriedGear == Type.SWORD)) {
            Integer previous = best.get(carriedGear);
            int comparison = previous == null ? 1 : compareGear(carriedGear, carried, menu.getSlot(previous).getItem(), legacyMelee);
            if (comparison > 0 || comparison == 0 && ruleAt(layout, previous) != carriedGear) {
                best.put(carriedGear, CURSOR_SLOT);
            }
        }
        for (int i = InventoryMenu.ARMOR_SLOT_START; i < slotEnd; i++) {
            Type rule = ruleAt(layout, i);
            if (rule == Type.IGNORE) occupied.add(i);
            else if (rule != Type.BLOCK && matchesSlot(layout, menu.getSlot(i).getItem(), rule)
                    && best.getOrDefault(rule, i) == i) {
                correct.add(i);
                occupied.add(i);
            }
        }

        // Keep equipment and hotbar priority, but allocate specific block categories before generic blocks.
        var targets = new ArrayList<Integer>();
        if (InventoryMenu.SHIELD_SLOT < slotEnd) targets.add(InventoryMenu.SHIELD_SLOT);
        for (int i = InventoryMenu.ARMOR_SLOT_START; i < InventoryMenu.ARMOR_SLOT_END; i++)
            targets.add(i);
        for (int i = InventoryMenu.USE_ROW_SLOT_START; i < InventoryMenu.USE_ROW_SLOT_END; i++)
            targets.add(i);
        for (int i = InventoryMenu.INV_SLOT_START; i < InventoryMenu.INV_SLOT_END; i++)
            targets.add(i);
        for (int index : targets) {
            if (ruleAt(layout, index) != Type.BLOCK)
                planMove(player, layout, index, occupied, moves, best, carried);
        }
        for (int index : targets) {
            if (ruleAt(layout, index) == Type.BLOCK && !occupied.contains(index)
                    && matchesSlot(layout, menu.getSlot(index).getItem(), Type.BLOCK)) {
                correct.add(index);
                occupied.add(index);
            }
        }
        for (int index : targets) {
            if (ruleAt(layout, index) == Type.BLOCK)
                planMove(player, layout, index, occupied, moves, best, carried);
        }

        for (int i = InventoryMenu.INV_SLOT_START; i < InventoryMenu.USE_ROW_SLOT_END; i++) {
            Slot slot = menu.getSlot(i);
            var stack = slot.getItem();
            Type type = classify(stack);
            boolean duplicate = dropDuplicates && type != null && best.containsKey(type) && best.get(type) != i
                    && !matchesType(stack, ruleAt(layout, i));
            if (!occupied.contains(i) && slot.hasItem() && slot.mayPickup(player) && (isBinItem(layout, stack) || duplicate))
                drops.add(i);
        }
        Type carriedType = classify(carried);
        if (!carried.isEmpty() && !occupied.contains(CURSOR_SLOT) && (isBinItem(layout, carried)
                || dropDuplicates && best.containsKey(carriedType) && best.get(carriedType) != CURSOR_SLOT)) drops.add(CURSOR_SLOT);
        return new InventoryPlan(List.copyOf(moves), List.copyOf(drops), Set.copyOf(correct));
    }

    private static void planMove(LocalPlayer player, InventorySlots<Type> layout, int index, Set<Integer> occupied,
                                 List<InventoryMove> moves, EnumMap<Type, Integer> best, ItemStack carried) {
        Type desired = ruleAt(layout, index);
        if (desired == null || occupied.contains(index)) return;
        var menu = player.inventoryMenu;
        Slot target = menu.getSlot(index);
        boolean keepFree = desired == Type.BARRIER;
        if ((keepFree && !target.hasItem()) || !target.mayPickup(player)) return;
        if (!keepFree && !occupied.contains(CURSOR_SLOT) && best.getOrDefault(desired, CURSOR_SLOT) == CURSOR_SLOT
                && matchesSlot(layout, carried, desired) && canPlace(player, target, carried)) {
            moves.add(new InventoryMove(CURSOR_SLOT, index, target.hasItem(), false));
            occupied.add(CURSOR_SLOT);
            occupied.add(index);
            return;
        }
        int first = keepFree ? InventoryMenu.INV_SLOT_START : InventoryMenu.ARMOR_SLOT_START;
        int end = keepFree ? InventoryMenu.USE_ROW_SLOT_END : ownedSlotEnd(menu);
        Slot chosen = null;
        for (int i = first; i < end; i++) {
            if (i == index || occupied.contains(i)) continue;
            if (!keepFree && best.getOrDefault(desired, i) != i) continue;
            Slot candidate = menu.getSlot(i);
            if (keepFree ? candidate.hasItem() || ruleAt(layout, i) != null : !matchesSlot(layout, candidate.getItem(), desired)) continue;
            Slot from = keepFree ? target : candidate, to = keepFree ? candidate : target;
            if (canSwap(player, from, to)) {
                chosen = candidate;
                // Prefer an unassigned stack over taking one already fulfilling a generic block rule.
                if (ruleAt(layout, i) != Type.BLOCK || !matchesSlot(layout, candidate.getItem(), Type.BLOCK)) break;
            }
        }
        if (chosen == null) return;
        Slot from = keepFree ? target : chosen, to = keepFree ? chosen : target;
        boolean reverse = to.hasItem() && matchesSlot(layout, to.getItem(), ruleAt(layout, from.index));
        moves.add(new InventoryMove(from.index, to.index, to.hasItem(), reverse));
        occupied.add(from.index);
        occupied.add(to.index);
    }

    private static boolean canPlace(LocalPlayer player, Slot to, ItemStack item) {
        return (to.index >= InventoryMenu.ARMOR_SLOT_END || !player.isFallFlying() && !item.isBroken() && item.getCount() == 1)
                && to.mayPlace(item) && item.getCount() <= to.getMaxStackSize(item);
    }

    private static boolean matchesSlot(InventorySlots<Type> layout, ItemStack stack, Type desired) {
        // Crystal blocks fill a general block slot only while they have no slot of their own.
        Type own = classify(stack);
        if (desired == Type.BLOCK && crystalBlock(own)) {
            if (layout.isAssigned(own) || ScaffoldBlocks.count(stack) == 0) return false;
        } else if (!matchesType(stack, desired)) return false;
        return (desired != Type.BLOCK
                || !layout.matchesDropRule(rule -> rule != Type.BLOCK && matchesType(stack, rule)));
    }

    private static boolean canSwap(LocalPlayer player, Slot from, Slot to) {
        boolean armor = from.index < InventoryMenu.ARMOR_SLOT_END || to.index < InventoryMenu.ARMOR_SLOT_END;
        ItemStack item = from.getItem(), replaced = to.getItem();
        return from.mayPickup(player) && to.mayPickup(player)
                && (!armor || !player.isFallFlying() && !item.isBroken() && item.getCount() == 1)
                && to.mayPlace(item) && item.getCount() <= to.getMaxStackSize(item)
                && (replaced.isEmpty() || from.mayPlace(replaced) && replaced.getCount() <= from.getMaxStackSize(replaced));
    }

    private static Type ruleAt(InventorySlots<Type> layout, int slot) {
        return layout.get(InventorySlots.fromContainerSlot(slot));
    }

    private static void swap(Minecraft client, LocalPlayer player, InventoryMove move, boolean byHand) {
        var menu = player.inventoryMenu;
        int from = move.source(), to = move.destination();
        int fromKey = swapKey(from), toKey = swapKey(to);
        if (!byHand && (fromKey >= 0 || toKey >= 0)) {
            client.gameMode.handleContainerInput(menu.containerId, fromKey >= 0 ? to : from,
                    fromKey >= 0 ? fromKey : toKey, ContainerInput.SWAP, player);
            return;
        }
        // A pickup swap can return the displaced stack even in a full inventory.
        client.gameMode.handleContainerInput(menu.containerId, from, 0, ContainerInput.PICKUP, player);
        if (!menu.getCarried().isEmpty())
            client.gameMode.handleContainerInput(menu.containerId, to, 0, ContainerInput.PICKUP, player);
        if (!menu.getCarried().isEmpty())
            client.gameMode.handleContainerInput(menu.containerId, from, 0, ContainerInput.PICKUP, player);
    }

    private static int swapKey(int slot) {
        if (slot == InventoryMenu.SHIELD_SLOT) return net.minecraft.world.entity.player.Inventory.SLOT_OFFHAND;
        return InventoryMenu.isHotbarSlot(slot) ? slot - InventoryMenu.USE_ROW_SLOT_START : -1;
    }

    private static boolean crystalBlock(Type type) {
        return type == Type.OBSIDIAN || type == Type.RESPAWN_ANCHOR || type == Type.GLOWSTONE || type == Type.ENDER_CHEST;
    }

    private static boolean isBlock(Type type) { return type == Type.BLOCK || crystalBlock(type); }

    static boolean isBinItem(InventorySlots<Type> layout, ItemStack stack) {
        return layout.matchesDropRule(rule -> matchesType(stack, rule));
    }

    static List<Slot> smartLoot(List<Slot> chest, List<Slot> owned, List<Slot> storage,
                                InventorySlots<Type> layout, int maxFood, int maxBlocks) {
        boolean legacyMelee = legacyMelee();
        var bestOwned = new EnumMap<Type, Double>(Type.class);
        for (Slot slot : owned) {
            ItemStack stack = slot.getItem();
            Type type = classify(stack);
            if (uniqueGear(type)) bestOwned.merge(type, gearValue(type, stack, legacyMelee), Math::max);
        }
        long foodSlots = storage.stream().filter(slot -> isFood(classify(slot.getItem()))).count();
        long blockSlots = storage.stream().filter(slot -> isBlock(classify(slot.getItem()))).count();
        var bestGear = new EnumMap<Type, Slot>(Type.class);
        var wanted = new ArrayList<Slot>();
        for (Slot slot : chest) {
            ItemStack stack = slot.getItem();
            if (stack.isEmpty() || isBinItem(layout, stack)) continue;
            Type type = classify(stack);
            long used = isFood(type) ? foodSlots : blockSlots;
            if (!canStore(storage, stack, supplyLimit(type, maxFood, maxBlocks) - used)) continue;
            if (!uniqueGear(type)) {
                wanted.add(slot);
                continue;
            }
            double value = gearValue(type, stack, legacyMelee);
            if (value <= bestOwned.getOrDefault(type, Double.NEGATIVE_INFINITY)) continue;
            var other = bestGear.get(type);
            if (other == null || value > gearValue(type, other.getItem(), legacyMelee)) bestGear.put(type, slot);
        }
        wanted.addAll(bestGear.values());
        wanted.sort(java.util.Comparator.comparingInt(slot -> slot.index));
        return wanted;
    }

    private static boolean canStore(List<Slot> slots, ItemStack stack, long availableSlots) {
        int remaining = stack.getCount();
        boolean space = false;
        for (Slot slot : slots) {
            if (!slot.mayPlace(stack)) continue;
            var current = slot.getItem();
            if (current.isEmpty()) space = true;
            else if (ItemStack.isSameItemSameComponents(stack, current))
                remaining -= Math.max(0, slot.getMaxStackSize(stack) - current.getCount());
        }
        return remaining <= 0 || space && availableSlots > 0;
    }

    private static boolean isFood(Type type) { return type == Type.FOOD || type == Type.GOLDEN_APPLE || type == Type.SOUP; }
    private static int supplyLimit(Type type, int food, int blocks) {
        return isFood(type) ? food : isBlock(type) ? blocks : Integer.MAX_VALUE;
    }

    private static boolean uniqueGear(Type type) { return type != null && (!type.repeatable() || type == Type.SHIELD); }

    private static boolean legacyMelee() {
        var connection = Minecraft.getInstance().getConnection();
        return connection != null && ViaFabricProtocols.usesLegacyMelee(connection.getConnection());
    }

    static double swordDamage(ItemStack stack, boolean legacyMelee) {
        var attributes = stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        double base = attributes.compute(Attributes.ATTACK_DAMAGE, 1, EquipmentSlot.MAINHAND);
        if (legacyMelee && (stack.is(Items.WOODEN_SWORD) || stack.is(Items.GOLDEN_SWORD) || stack.is(Items.STONE_SWORD)
                || stack.is(Items.IRON_SWORD) || stack.is(Items.DIAMOND_SWORD))) base++;
        return base + sharpnessDamage(level(stack, Enchantments.SHARPNESS), legacyMelee);
    }

    static double sharpnessDamage(int level, boolean legacyMelee) {
        if (level <= 0) return 0;
        return legacyMelee ? level * 1.25 : (level + 1) * .5;
    }

    static int compareGear(Type type, ItemStack a, ItemStack b, boolean legacyMelee) {
        int damage = Double.compare(gearValue(type, a, legacyMelee), gearValue(type, b, legacyMelee));
        if (damage != 0 || type != Type.SWORD) return damage;
        return Integer.compare(a.getMaxDamage() - a.getDamageValue(), b.getMaxDamage() - b.getDamageValue());
    }

    /** Higher is better. Only values of the same type can be compared. */
    static double gearValue(Type type, ItemStack stack, boolean legacyMelee) {
        var attributes = stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        var equipment = stack.get(DataComponents.EQUIPPABLE);
        double value;
        if (equipment != null && equipment.slot().isArmor()) value = armorValue(stack, equipment.slot(), attributes, legacyMelee);
        else value = switch (type) {
            // Extras and target-specific enchantments only decide between swords of equal damage.
            case SWORD -> swordDamage(stack, legacyMelee) + .02 * swordExtras(stack);
            case PICKAXE, AXE, SHOVEL, HOE -> toolValue(type, stack, legacyMelee);
            case BOW -> level(stack, Enchantments.POWER) > 0 ? 7.5 + 1.5 * level(stack, Enchantments.POWER) : 6;
            default -> 0;
        };
        if (type == Type.BOW) value += level(stack, Enchantments.FLAME) * 1.2 + level(stack, Enchantments.PUNCH) * .4
                + level(stack, Enchantments.INFINITY) * .8;
        else if (type == Type.CROSSBOW) value += level(stack, Enchantments.QUICK_CHARGE) + level(stack, Enchantments.MULTISHOT) * .9
                + level(stack, Enchantments.PIERCING) * .3;
        else if (type == Type.ROD) value += level(stack, Enchantments.LURE) + level(stack, Enchantments.LUCK_OF_THE_SEA);
        value += .004 * lasting(stack);
        for (var enchantment : stack.getEnchantments().entrySet()) if (enchantment.getKey().is(EnchantmentTags.CURSE))
            value -= type == Type.SWORD ? .01 : .3;
        if (type != Type.SWORD && stack.isDamageableItem() && stack.getDamageValue() >= stack.getMaxDamage() * .9) value -= .02;
        return value;
    }

    /** How much of a usual hit a full set of this quality would take away, from 0 to 1. */
    private static double armorValue(ItemStack stack, EquipmentSlot slot, ItemAttributeModifiers attributes, boolean legacy) {
        // Each slot gives its own part of the armor points. A diamond piece stands for all 20 of them.
        double share = switch (slot) {
            case HEAD, FEET -> 3 / 20.0;
            case CHEST -> 8 / 20.0;
            case LEGS -> 6 / 20.0;
            default -> 1;
        };
        double armor = attributes.compute(Attributes.ARMOR, 0, slot) / share;
        double toughness = attributes.compute(Attributes.ARMOR_TOUGHNESS, 0, slot) * 4;
        int protection = level(stack, Enchantments.PROTECTION);
        double points, blocked;
        if (legacy) {
            points = 4 * Math.floor(protection == 0 ? 0 : (6 + protection * protection) / 3.0 * .75);
            blocked = Math.min(20, armor);
        } else {
            points = 4 * protection;
            blocked = Math.min(20, Math.max(armor - 10 / (2 + toughness / 4), armor / 5));
        }
        // The other protections work against a part of all damage only.
        points += .8 * (level(stack, Enchantments.PROJECTILE_PROTECTION) + level(stack, Enchantments.BLAST_PROTECTION)
                + level(stack, Enchantments.FIRE_PROTECTION)) + .6 * level(stack, Enchantments.FEATHER_FALLING);
        double taken = (1 - blocked / 25) * (1 - Math.min(20, points) / 25);
        return 1 - taken + .0002 * points + .0005 * armor + .05 * attributes.compute(Attributes.KNOCKBACK_RESISTANCE, 0, slot)
                + .002 * (level(stack, Enchantments.THORNS) + level(stack, Enchantments.RESPIRATION) + level(stack, Enchantments.AQUA_AFFINITY)
                + level(stack, Enchantments.DEPTH_STRIDER) + level(stack, Enchantments.SOUL_SPEED) + level(stack, Enchantments.SWIFT_SNEAK));
    }

    /** The real mining speed. What a pickaxe can harvest at all comes first. */
    private static double toolValue(Type type, ItemStack stack, boolean legacyMelee) {
        var tool = stack.get(DataComponents.TOOL);
        if (tool == null) return swordDamage(stack, legacyMelee);
        var sample = switch (type) {
            case PICKAXE -> Blocks.STONE;
            case AXE -> Blocks.OAK_LOG;
            case SHOVEL -> Blocks.DIRT;
            default -> Blocks.HAY_BLOCK;
        };
        double value = tool.getMiningSpeed(sample.defaultBlockState());
        int efficiency = level(stack, Enchantments.EFFICIENCY);
        if (value > 1 && efficiency > 0) value += efficiency * efficiency + 1;
        if (type == Type.PICKAXE) {
            if (tool.isCorrectForDrops(Blocks.IRON_ORE.defaultBlockState())) value += 100;
            if (tool.isCorrectForDrops(Blocks.DIAMOND_ORE.defaultBlockState())) value += 100;
            if (tool.isCorrectForDrops(Blocks.OBSIDIAN.defaultBlockState())) value += 16;
        }
        return value + level(stack, Enchantments.FORTUNE) + 2 * level(stack, Enchantments.SILK_TOUCH)
                + .1 * swordDamage(stack, legacyMelee) + .25 * lasting(stack);
    }

    private static double swordExtras(ItemStack stack) {
        return 2 * level(stack, Enchantments.FIRE_ASPECT) + level(stack, Enchantments.KNOCKBACK) + level(stack, Enchantments.LOOTING)
                + level(stack, Enchantments.SWEEPING_EDGE) + .5 * level(stack, Enchantments.SMITE)
                + .5 * level(stack, Enchantments.BANE_OF_ARTHROPODS);
    }

    private static double lasting(ItemStack stack) {
        return level(stack, Enchantments.UNBREAKING) + 2 * level(stack, Enchantments.MENDING);
    }

    private static int level(ItemStack stack, net.minecraft.resources.ResourceKey<net.minecraft.world.item.enchantment.Enchantment> key) {
        for (var entry : stack.getEnchantments().entrySet()) if (entry.getKey().is(key)) return entry.getIntValue();
        return 0;
    }

    private static boolean matchesType(ItemStack stack, Type desired) {
        if (desired == null || stack == null || stack.isEmpty()) return false;
        if (desired == Type.DISK)
            return stack.has(DataComponents.JUKEBOX_PLAYABLE) || stack.is(Items.JUKEBOX) || stack.is(Items.NOTE_BLOCK);
        // A block slot takes what Scaffold would place, so no chests, sand or plants.
        if (desired == Type.BLOCK) return classify(stack) == Type.BLOCK && ScaffoldBlocks.count(stack) > 0;
        if (desired == Type.POTION || desired == Type.HEALING_POTION) {
            if (!stack.is(Items.POTION) && !stack.is(Items.SPLASH_POTION) && !stack.is(Items.LINGERING_POTION))
                return false;
            var contents = stack.get(DataComponents.POTION_CONTENTS);
            if (contents == null) return false;
            boolean beneficial = false;
            for (var effect : contents.getAllEffects()) {
                var kind = effect.getEffect();
                if (kind.equals(MobEffects.INSTANT_HEALTH) || kind.equals(MobEffects.REGENERATION))
                    return desired == Type.HEALING_POTION;
                beneficial |= kind.value().isBeneficial();
            }
            return beneficial && desired == Type.POTION;
        }
        if (stack.getItem() instanceof BlockItem block) {
            var state = block.getBlock().defaultBlockState();
            switch (desired) {
                case STAIRS -> { return state.is(BlockTags.STAIRS); }
                case SLAB -> { return state.is(BlockTags.SLABS); }
                case FLOWER -> { return state.is(BlockTags.FLOWERS); }
                case SAND -> { return block.getBlock() instanceof FallingBlock; }
                default -> { }
            }
        }
        return classify(stack) == desired;
    }

    static boolean shouldKeep(ItemStack stack) {
        return !stack.isEmpty() && (classify(stack) != null || stack.has(DataComponents.POTION_CONTENTS)
                || stack.has(DataComponents.TOOL));
    }

    private static Type classify(ItemStack stack) {
        if (stack.isEmpty()) return null;
        if (stack.is(Items.ELYTRA)) return Type.ELYTRA;
        if (stack.is(Items.SHIELD)) return Type.SHIELD;
        if (stack.is(Items.TOTEM_OF_UNDYING)) return Type.TOTEM;
        if (stack.is(Items.FIREWORK_ROCKET)) return Type.ROCKET;
        if (stack.is(Items.TORCH) || stack.is(Items.SOUL_TORCH)) return Type.TORCH;
        if (stack.is(Items.COBWEB)) return Type.COBWEB;
        if (stack.is(Items.END_CRYSTAL)) return Type.END_CRYSTAL;
        if (stack.is(Items.OBSIDIAN)) return Type.OBSIDIAN;
        if (stack.is(Items.RESPAWN_ANCHOR)) return Type.RESPAWN_ANCHOR;
        if (stack.is(Items.GLOWSTONE)) return Type.GLOWSTONE;
        if (stack.is(Items.ENDER_CHEST)) return Type.ENDER_CHEST;
        if (stack.is(Items.EXPERIENCE_BOTTLE)) return Type.EXPERIENCE_BOTTLE;
        var equipment = stack.get(DataComponents.EQUIPPABLE);
        if (equipment != null && !stack.is(Items.PLAYER_HEAD) && !(stack.getItem() instanceof BlockItem)) {
            switch (equipment.slot()) {
                case HEAD -> { return Type.HELMET; }
                case CHEST -> { return Type.CHESTPLATE; }
                case LEGS -> { return Type.LEGGINGS; }
                case FEET -> { return Type.BOOTS; }
                default -> { }
            }
        }
        if (stack.is(ItemTags.SWORDS)) return Type.SWORD;
        if (stack.is(ItemTags.PICKAXES)) return Type.PICKAXE;
        if (stack.is(ItemTags.AXES)) return Type.AXE;
        if (stack.is(ItemTags.SHOVELS)) return Type.SHOVEL;
        if (stack.is(ItemTags.HOES)) return Type.HOE;
        if (stack.getItem() instanceof BowItem) return Type.BOW;
        if (stack.is(Items.CROSSBOW)) return Type.CROSSBOW;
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

    static long sample(Option range) {
        long lo = Math.round(range.lower()), hi = Math.round(range.upper());
        return hi <= lo ? lo : ThreadLocalRandom.current().nextLong(lo, hi + 1);
    }
}
