package dev.vibe.fabric.module;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.InventoryEditor.Type;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.*;
import static dev.vibe.fabric.module.InventoryAutomationModules.sample;

/** Legacy CraftingPlanner priorities and one acknowledged container operation per step. */
final class CraftingController {
    private static final String[] MATERIALS = {"Diamond","Iron","Stone","Wood","Gold","Leather"};
    private static final String[] PARTS = {"Helmet","Chestplate","Leggings","Boots"};
    private static final int[][] ARMOR = {{0,1,2,3,5},{0,2,3,4,5,6,7,8},{0,1,2,3,5,6,8},{0,2,3,5}};
    private static final int[][] PROTECTION = {{3,8,6,3},{2,6,5,2},{},{},{2,5,3,1},{1,3,2,1}};
    private static final int[] DAMAGE = {3,2,1,0,0,-1};
    private final InventoryAutomationModules settings;
    private AbstractContainerMenu menu;
    private int start, end, source = -1;
    private long due;
    private boolean ready;
    private ItemStack carried;
    private Plan plan;

    CraftingController(InventoryAutomationModules settings) { this.settings = settings; }

    boolean ownsCursor(AbstractContainerMenu current) {
        return settings.crafter.active() && menu == current && plan != null && source >= 0
                && !current.getCarried().isEmpty() && ItemStack.matches(current.getCarried(), carried);
    }

    private record Plan(Item output, Item[] cells, boolean bulkPlanks) {}
    private static Item item(String id) { return BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(id)); }
    private static Item gear(int tier, String piece) {
        String prefix = switch (tier) { case 3 -> "wooden"; case 4 -> "golden"; default -> MATERIALS[tier].toLowerCase(java.util.Locale.ROOT); };
        return item(prefix + "_" + piece.toLowerCase(java.util.Locale.ROOT));
    }
    private static Plan recipe(Item output, Item material, int... positions) {
        Item[] cells = new Item[9];
        for (int i : positions) cells[i] = material;
        return new Plan(output, cells, output == null && positions.length == 1);
    }

    private ItemStack stack(int i) { return menu.slots.get(i).getItem(); }
    private boolean usable(int i) {
        int relative = i - start;
        int slot = relative < 27 ? relative + 9 : relative - 27;
        return VibeFabric.MODULES.inventoryEditor.layout().get(slot) != Type.IGNORE;
    }
    private int count(Predicate<ItemStack> matches) {
        int n = 0;
        for (int i = start; i < end; i++) if (usable(i) && matches.test(stack(i))) n += stack(i).getCount();
        return n;
    }
    private boolean owns(Minecraft client, Item item) {
        for (int i = 0; i < client.player.getInventory().getContainerSize(); i++)
            if (client.player.getInventory().getItem(i).is(item)) return true;
        return false;
    }
    private Plan planks() {
        for (int i = start; i < end; i++) if (usable(i) && stack(i).is(ItemTags.LOGS))
            return recipe(null, stack(i).getItem(), start == 10 ? 4 : 0);
        return null;
    }
    private boolean allowed(int tier) {
        String choice = settings.crMaterial.value();
        return choice.equals("Best Available") || choice.equals(MATERIALS[tier]);
    }

    private Plan choose(Minecraft client) {
        var selected = settings.crGear;
        int wood = count(stack -> stack.is(ItemTags.PLANKS));
        boolean boat = selected.selected("Boat") && count(stack -> stack.is(ItemTags.BOATS)) == 0;
        boolean shield = selected.selected("Shield") && !owns(client, Items.SHIELD);
        if (start != 10) return selected.selected("Planks") || boat && wood < 5 || shield && wood < 6 ? planks() : null;
        Item[] resources = {Items.DIAMOND, Items.IRON_INGOT, Items.COBBLESTONE, Items.OAK_PLANKS, Items.GOLD_INGOT, Items.LEATHER};
        if (selected.selected("Sword")) {
            int best = owns(client, Items.NETHERITE_SWORD) ? 4 : -1;
            for (int i = 0; i < 5; i++) if (owns(client, gear(i, "sword"))) best = Math.max(best, DAMAGE[i]);
            for (int i = 0; i < 5; i++) {
                Item ingredient = resources[i];
                if (!allowed(i) || DAMAGE[i] <= best) continue;
                if (i == 3 && wood < 2) {
                    var logs = planks();
                    if (logs != null) return logs;
                    continue;
                }
                if (i != 3 && count(stack -> stack.is(ingredient)) < 2) continue;
                if (count(stack -> stack.is(Items.STICK)) == 0)
                    return wood >= (i == 3 ? 4 : 2) ? recipe(Items.STICK, Items.OAK_PLANKS, 1,4) : planks();
                Plan sword = recipe(gear(i, "sword"), ingredient, 1,4);
                sword.cells[7] = Items.STICK;
                return sword;
            }
        }
        if (shield && count(stack -> stack.is(Items.IRON_INGOT)) > 0) {
            if (wood < 6) return planks();
            var out = recipe(Items.SHIELD, Items.OAK_PLANKS, 0,2,3,4,5,7);
            out.cells[1] = Items.IRON_INGOT;
            return out;
        }
        int gain = 0, cost = Integer.MAX_VALUE;
        Plan best = null;
        for (int part = 0; part < 4; part++) {
            if (!selected.selected(PARTS[part])) continue;
            String name = PARTS[part].toLowerCase(java.util.Locale.ROOT);
            if (owns(client, item("netherite_" + name))) continue;
            int current = 0;
            for (int i = 0; i < 6; i++) if (PROTECTION[i].length > 0 && owns(client, gear(i, name)))
                current = Math.max(current, PROTECTION[i][part]);
            for (int i = 0; i < 6; i++) {
                if (!allowed(i) || PROTECTION[i].length == 0) continue;
                Item resource = resources[i];
                int delta = PROTECTION[i][part] - current, needed = ARMOR[part].length;
                if (delta <= 0 || delta < gain || delta == gain && needed >= cost || count(st -> st.is(resource)) < needed) continue;
                best = recipe(gear(i, name), resource, ARMOR[part]);
                gain = delta;
                cost = needed;
            }
        }
        if (best != null) return best;
        if (boat) {
            for (int i = start; i < end; i++) if (usable(i) && stack(i).is(ItemTags.PLANKS)) {
                var plank = stack(i).getItem();
                if (count(st -> st.is(plank)) >= 5) return recipe(null, plank, 0,2,3,4,5);
            }
            return planks();
        }
        return selected.selected("Planks") ? planks() : null;
    }

    private boolean matches(Item wanted, ItemStack stack) {
        if (wanted == null) return false;
        return wanted == Items.OAK_PLANKS && plan.output != null ? stack.is(ItemTags.PLANKS) : stack.is(wanted);
    }

    private void reset() { plan = null; source = -1; carried = null; ready = false; }

    private void click(Minecraft client, int index, int button, boolean result, long now) {
        client.gameMode.handleContainerInput(menu.containerId, index, button,
                result ? ContainerInput.QUICK_MOVE : ContainerInput.PICKUP, client.player);
        due = now + Math.max(125, sample(result ? settings.crRecipeDelay : settings.crClickDelay));
        carried = menu.getCarried().copy();
        if (carried.isEmpty()) source = -1;
    }

    void tick(Minecraft client) {
        boolean table = client.gui.screen() instanceof CraftingScreen;
        if (!settings.crafter.active() || client.player == null || !client.player.isAlive() || client.gameMode == null
                || !table && !(client.gui.screen() instanceof InventoryScreen)) { menu = null; reset(); return; }
        long now = System.nanoTime() / 1_000_000;
        if (menu != client.player.containerMenu) {
            reset();
            menu = client.player.containerMenu;
            start = table ? 10 : 9;
            end = start + 36;
            due = now + sample(settings.crStartDelay);
        }
        if (now < due || menu.slots.size() < end) return;
        int size = table ? 9 : 4;
        var cursor = menu.getCarried();
        if (plan == null) {
            if (!cursor.isEmpty()) return;
            for (int i = 0; i <= size; i++) if (!stack(i).isEmpty()) return;
            plan = choose(client);
            if (plan == null) { due = now + 250; return; }
        }
        if (!cursor.isEmpty() && (source < 0 || !ItemStack.matches(cursor, carried))) { reset(); return; }
        int missing = -1;
        for (int i = 1; i <= size; i++) {
            Item wanted = plan.cells[i-1];
            if (!stack(i).isEmpty()) {
                if (!matches(wanted, stack(i)) || !plan.bulkPlanks() && stack(i).getCount() != 1) { reset(); return; }
            } else if (wanted != null && missing < 0 && (cursor.isEmpty() || matches(wanted, cursor))) missing = i;
        }
        if (!cursor.isEmpty()) {
            if (missing > 0) click(client, missing, plan.bulkPlanks() ? 0 : 1, false, now);
            else if (stack(source).isEmpty()) click(client, source, 0, false, now);
            else reset();
            return;
        }
        if (missing > 0) {
            for (int i = start; i < end; i++) if (usable(i) && matches(plan.cells[missing-1], stack(i))) {
                source = i;
                click(client, source, 0, false, now);
                return;
            }
            reset();
            return;
        }
        var result = stack(0);
        if (result.isEmpty()) return;
        if (plan.output == null ? !(result.is(ItemTags.PLANKS) || result.is(ItemTags.BOATS)) : !result.is(plan.output)) { reset(); return; }
        if (!ready) { ready = true; due = now + sample(settings.crCraftDelay); return; }
        for (int i = start; i < end; i++) if (stack(i).isEmpty() || ItemStack.isSameItemSameComponents(result, stack(i))
                && stack(i).getCount() + result.getCount() <= result.getMaxStackSize()) {
            click(client, 0, 0, true, now);
            if (!plan.bulkPlanks() || stack(0).isEmpty()) reset();
            return;
        }
    }
}
