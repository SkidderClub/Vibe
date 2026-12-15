package dev.vibe.fabric.module;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.InventoryEditor.Type;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.inventory.InventorySlots;
import java.util.ArrayList;
import java.util.EnumMap;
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
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.tags.EnchantmentTags;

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
    public final Module chestStealer = Modules.toggle("ChestStealer", "World",
            "Loot useful items and optionally open nearby chests", false,
            csMode, csSilent, csSmart, csStartDelay, csStealDelay, csAutoClose, csTitleCheck,
            csCloseDelay, csSelection, csMisses, csCursorSpeed, csRandomPath, csPath, csHighlight, csColor);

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
    private final CraftingController crafting = new CraftingController(this);

    public void tick(Minecraft client) {
        if (RewoundPitModule.reservesActions()) {
            activeChest = null;
            route.clear();
            invOpenSeen = false;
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
        else if (!(menu instanceof ChestMenu) && inventoryManager.active() && imHighlight.on() && invOpenSeen)
            color = targetSlot < 0 ? 0xffff697b : slot.index == targetSlot ? 0xff50e6a3 : imColor.argb();
        else return 0;
        return slot.index == sourceSlot || slot.index == targetSlot ? fade(color, 1 - (now - markedAt) / 420f) : 0;
    }

    private static int fade(int color, float alpha) {
        return (color & 0xffffff) | Math.round((color >>> 24) * alpha) << 24;
    }

    private void tickChestStealer(Minecraft client) {
        LocalPlayer p = client.player;
        if (!chestStealer.active() || p == null || client.gameMode == null
                || !(client.gui.screen() instanceof ContainerScreen screen)
                || !(screen.getMenu() instanceof ChestMenu chest) || p.containerMenu != chest) {
            activeChest = null;
            route.clear();
            wantedSlots = List.of();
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
        InventorySlots<Type> layout = VibeFabric.MODULES.inventoryEditor.layout();
        List<Slot> wanted = csSmart.on()
                ? smartLoot(chestArea, p.inventoryMenu.slots.subList(5, 46), chest.slots.subList(chestSlots, chest.slots.size()),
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
                p.closeContainer();
                activeChest = null;
                emptyChestAt = 0;
            }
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
            invOpenSeen = false;
            return;
        }
        boolean inInventory = client.gui.screen() instanceof InventoryScreen;
        if (imMode.value().equals("OpenInv") && !inInventory) {
            invOpenSeen = false;
            return;
        }
        if (p.containerMenu != p.inventoryMenu || client.gui.screen() != null && !inInventory) {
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

        for (int rule : EQUIPMENT) {
            Type desired = layout.get(rule);
            if (desired == null || desired == Type.IGNORE) continue;
            int target = InventorySlots.toContainerSlot(rule);
            Slot worn = menu.getSlot(target);
            if (matchesType(worn.getItem(), desired) || !worn.mayPickup(p)) continue;
            if (rule == InventorySlots.OFFHAND && desired == Type.BARRIER && !worn.hasItem()) continue;
            for (int i = 9; i < 45; i++) {
                Slot source = menu.getSlot(i);
                ItemStack stack = source.getItem();
                Type reserved = layout.get(i >= 36 ? i - 36 : i);
                if (reserved == Type.IGNORE || !source.mayPickup(p)) continue;
                if (desired == Type.BARRIER) {
                    if (!stack.isEmpty() || reserved != null) continue;
                } else if (!matchesType(stack, desired) || !worn.mayPlace(stack)) continue;
                if (rule == InventorySlots.OFFHAND) {
                    client.gameMode.handleContainerInput(menu.containerId, i,
                            net.minecraft.world.entity.player.Inventory.SLOT_OFFHAND, ContainerInput.SWAP, p);
                } else {
                    if (stack.getCount() != 1 || stack.isBroken() || p.isFallFlying()) continue;
                    if (i >= 36) {
                        client.gameMode.handleContainerInput(menu.containerId, target, i - 36, ContainerInput.SWAP, p);
                    } else {
                        // Return the previous equipment to the source even with a full inventory.
                        client.gameMode.handleContainerInput(menu.containerId, i, 0, ContainerInput.PICKUP, p);
                        if (!menu.getCarried().isEmpty())
                            client.gameMode.handleContainerInput(menu.containerId, target, 0, ContainerInput.PICKUP, p);
                        if (!menu.getCarried().isEmpty())
                            client.gameMode.handleContainerInput(menu.containerId, i, 0, ContainerInput.PICKUP, p);
                    }
                }
                mark(menu, i, target, now);
                nextSortMs = now + sample(imDelay);
                return;
            }
        }

        // 1. Move matching items into their preferred hotbar slots (0..8 -> menu slots 36..44)
        for (int hotbar = 0; hotbar < 9; hotbar++) {
            Type desired = layout.get(hotbar);
            if (desired == null || desired == Type.IGNORE || desired == Type.BARRIER) continue;
            ItemStack current = p.getInventory().getItem(hotbar);
            if (matchesType(current, desired)) continue;
            for (int slotIdx = 9; slotIdx < 45; slotIdx++) {
                if (slotIdx == 36 + hotbar) continue;
                ItemStack stack = menu.slots.get(slotIdx).getItem();
                Type reserved = layout.get(slotIdx >= 36 ? slotIdx - 36 : slotIdx);
                if (reserved == Type.IGNORE || reserved == desired) continue;
                if (!stack.isEmpty() && matchesType(stack, desired)) {
                    client.gameMode.handleContainerInput(menu.containerId, slotIdx, hotbar, ContainerInput.SWAP, p);
                    mark(menu, slotIdx, 36 + hotbar, now);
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
                mark(menu, slotIdx, -1, now);
                nextSortMs = now + sample(imDelay);
                return;
            }
        }
    }

    private static final int[] EQUIPMENT = {InventorySlots.OFFHAND, 36, 37, 38, 39};

    static boolean isBinItem(InventorySlots<Type> layout, ItemStack stack) {
        return layout.isDropType(classify(stack));
    }

    static List<Slot> smartLoot(List<Slot> chest, List<Slot> owned, List<Slot> storage,
                                InventorySlots<Type> layout, int maxFood, int maxBlocks) {
        var bestOwned = new EnumMap<Type, Double>(Type.class);
        for (Slot slot : owned) {
            ItemStack stack = slot.getItem();
            Type type = classify(stack);
            if (uniqueGear(type)) bestOwned.merge(type, gearValue(type, stack), Math::max);
        }
        long foodSlots = storage.stream().filter(slot -> isFood(classify(slot.getItem()))).count();
        long blockSlots = storage.stream().filter(slot -> classify(slot.getItem()) == Type.BLOCK).count();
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
            double value = gearValue(type, stack);
            if (value <= bestOwned.getOrDefault(type, Double.NEGATIVE_INFINITY)) continue;
            var other = bestGear.get(type);
            if (other == null || value > gearValue(type, other.getItem())) bestGear.put(type, slot);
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
        return isFood(type) ? food : type == Type.BLOCK ? blocks : Integer.MAX_VALUE;
    }

    private static boolean uniqueGear(Type type) { return type != null && (!type.repeatable() || type == Type.SHIELD); }

    private static double gearValue(Type type, ItemStack stack) {
        var attributes = stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        var equipment = stack.get(DataComponents.EQUIPPABLE);
        double value;
        if (equipment != null && equipment.slot().isArmor()) {
            var slot = equipment.slot();
            value = attributes.compute(Attributes.ARMOR, 0, slot)
                    + .25 * attributes.compute(Attributes.ARMOR_TOUGHNESS, 0, slot)
                    + attributes.compute(Attributes.KNOCKBACK_RESISTANCE, 0, slot);
        } else {
            var tool = stack.get(DataComponents.TOOL);
            value = attributes.compute(Attributes.ATTACK_DAMAGE, 0, EquipmentSlot.MAINHAND);
            if (tool != null) {
                var sample = switch (type) {
                    case PICKAXE -> Blocks.STONE;
                    case AXE -> Blocks.OAK_LOG;
                    case SHOVEL -> Blocks.DIRT;
                    case HOE -> Blocks.HAY_BLOCK;
                    default -> null;
                };
                if (sample != null) value = tool.getMiningSpeed(sample.defaultBlockState());
                if (type == Type.PICKAXE) {
                    if (tool.isCorrectForDrops(Blocks.IRON_ORE.defaultBlockState())) value += 16;
                    if (tool.isCorrectForDrops(Blocks.DIAMOND_ORE.defaultBlockState())) value += 16;
                    if (tool.isCorrectForDrops(Blocks.OBSIDIAN.defaultBlockState())) value += 16;
                }
            }
        }
        for (var enchantment : stack.getEnchantments().entrySet()) {
            value += enchantment.getKey().is(EnchantmentTags.CURSE) ? -3 : enchantment.getIntValue() * .5;
        }
        if (stack.isDamageableItem() && stack.getDamageValue() >= stack.getMaxDamage() * .9) value -= .25;
        return value;
    }

    private static boolean matchesType(ItemStack stack, Type desired) {
        if (stack == null || stack.isEmpty()) return false;
        if (desired == Type.DISK)
            return stack.has(DataComponents.JUKEBOX_PLAYABLE) || stack.is(Items.JUKEBOX) || stack.is(Items.NOTE_BLOCK);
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

    private static Type classify(ItemStack stack) {
        if (stack.isEmpty()) return null;
        if (stack.is(Items.ELYTRA)) return Type.ELYTRA;
        if (stack.is(Items.SHIELD)) return Type.SHIELD;
        if (stack.is(Items.TOTEM_OF_UNDYING)) return Type.TOTEM;
        if (stack.is(Items.FIREWORK_ROCKET)) return Type.ROCKET;
        if (stack.is(Items.TORCH) || stack.is(Items.SOUL_TORCH)) return Type.TORCH;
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
