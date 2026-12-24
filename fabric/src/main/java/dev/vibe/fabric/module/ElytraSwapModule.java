package dev.vibe.fabric.module;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.command.FabricCommands;
import dev.vibe.fabric.module.InventoryEditor.Type;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.inventory.InventorySlots;
import dev.vibe.inventory.ItemSwitching;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Swaps the worn chestplate and elytra once, then turns itself off. */
public final class ElytraSwapModule {
    private static final int CHEST_SLOT = InventoryMenu.ARMOR_SLOT_START + 1;
    private static final int TIMEOUT = 60;

    public final Option method = Option.choice("Swap Method", "Auto", "Auto", "Hotbar", "Inventory");
    public final Option startDelay = Option.range("Start Delay (ms)", 0, 40, 0, 1000, 5);
    public final ItemSwitching switching;
    public final Option switchBackDelay;
    public final Option inventoryMode = Option.choice("Inventory Mode", "Open Inventory", "Open Inventory", "Spoof")
            .when(this::usesInventory);
    public final Option openDelay = Option.range("Open Delay (ms)", 80, 140, 0, 1000, 5).when(this::usesInventory);
    public final Option clickDelay = Option.range("Click Delay (ms)", 50, 90, 0, 1000, 5).when(this::usesInventory);
    public final Option closeDelay = Option.range("Close Delay (ms)", 50, 100, 0, 1000, 5).when(this::usesInventory);
    public final Option blockInputs = Option.toggle("Block Inputs", true).when(this::usesInventory);
    public final Option syncEditor = Option.toggle("Update Inventory Editor", true);
    public final Module module;

    private enum Stage { IDLE, START, SWITCH_BACK, OPENING, CLICKING, CLOSING }
    private Stage stage = Stage.IDLE;
    private LocalPlayer owner;
    private boolean toElytra;
    /** Inventory index of the replacement, 0 to 35. */
    private int source;
    private long readyAt;
    private int deadline;
    private InventoryScreen opened;
    private HotbarSwitches.Lease lease;

    public ElytraSwapModule() {
        var options = new ArrayList<>(List.of(method, startDelay));
        switching = new ItemSwitching(setting -> options.add(Option.legacy(setting)), "Silent", this::usesHotbar);
        switchBackDelay = Option.range("Switch Back Delay (ms)", 50, 100, 0, 1000, 5)
                .when(() -> usesHotbar() && !switching.silent());
        options.addAll(List.of(switchBackDelay, inventoryMode, openDelay, clickDelay, closeDelay, blockInputs, syncEditor));
        module = Modules.toggle("Elytra Swap", "Movement",
                "Swap your chestplate and elytra once, then turn off", false, options.toArray(Option[]::new));
    }

    private boolean usesHotbar() { return !method.value().equals("Inventory"); }
    private boolean usesInventory() { return !method.value().equals("Hotbar"); }

    /** Other inventory automation waits while this owns the cursor. */
    public boolean busy() { return stage == Stage.OPENING || stage == Stage.CLICKING || stage == Stage.CLOSING; }
    public boolean blocksInput() { return module.active() && busy() && blockInputs.on(); }

    /** Runs before movement correction, so MoveFix also sees released keys. */
    public void input(LocalPlayer player) {
        if (player == owner && blocksInput()) player.input.keyPresses = Input.EMPTY;
    }

    public void tick(Minecraft client) {
        LocalPlayer player = client.player;
        if (!module.active()) {
            if (stage != Stage.IDLE) cancel(client);
            return;
        }
        if (player == null || client.level == null || client.gameMode == null || client.getConnection() == null
                || !player.isAlive() || player.isSpectator() || stage != Stage.IDLE && player != owner) {
            finish(client, null);
            return;
        }
        long now = now();
        switch (stage) {
            case IDLE -> {
                owner = player;
                toElytra = !player.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA);
                readyAt = now + InventoryAutomationModules.sample(startDelay);
                stage = Stage.START;
                deadline = 0;
                if (readyAt <= now) start(client, player);
            }
            case START -> { if (now >= readyAt) start(client, player); }
            case SWITCH_BACK -> { if (now >= readyAt || !lease.valid()) finish(client, null); }
            case OPENING, CLICKING -> { if (now >= readyAt) click(client, player, now); }
            case CLOSING -> { if (now >= readyAt) finish(client, null); }
        }
    }

    private void start(Minecraft client, LocalPlayer player) {
        // ClickGUI is usually open when the module is clicked. Begin once the player is back in the game.
        if (client.gui.screen() != null || player.containerMenu != player.inventoryMenu || player.isUsingItem()
                || !player.inventoryMenu.getCarried().isEmpty()) return;
        String wanted = toElytra ? "elytra" : "chestplate";
        if (!player.inventoryMenu.getSlot(CHEST_SLOT).mayPickup(player)) {
            finish(client, "Your worn chest item can't be removed.");
            return;
        }
        int hotbar = usesHotbar() ? best(player, 9) : -1;
        if (hotbar >= 0) {
            source = hotbar;
            useFromHotbar(client, player);
            return;
        }
        source = usesInventory() ? best(player, 36) : -1;
        if (source < 0) {
            finish(client, "No usable " + wanted + " in your " + (usesInventory() ? "inventory." : "hotbar."));
            return;
        }
        if (inventoryMode.value().equals("Open Inventory")) {
            opened = new InventoryScreen(player);
            client.gui.setScreen(opened);
        }
        stage = Stage.OPENING;
        deadline = player.tickCount + TIMEOUT + (int)(openDelay.upper() + clickDelay.upper() * 3) / 50;
        readyAt = now() + InventoryAutomationModules.sample(openDelay);
    }

    /** Right-clicking armour equips it and returns the worn piece to the same hotbar slot. */
    private void useFromHotbar(Minecraft client, LocalPlayer player) {
        if (player.isHandsBusy() || client.gameMode.isDestroying()) return;
        if (deadline == 0) deadline = player.tickCount + TIMEOUT;
        lease = HotbarSwitches.acquire(client, switching, source);
        if (lease == null) {
            if (player.tickCount > deadline) finish(client, "Another module is using the hotbar.");
            return;
        }
        var result = lease.perform(() -> NativeInput.withSentRotation(player, () -> {
            var animation = player.getMainHandItem().getInteractAnimation();
            var use = client.gameMode.useItem(player, InteractionHand.MAIN_HAND);
            if (use instanceof InteractionResult.Success success
                    && success.swingSource() == InteractionResult.SwingSource.PREDICTED)
                player.swing(InteractionHand.MAIN_HAND, animation, false);
            return use;
        }));
        if (!result.consumesAction() || !matches(player.getItemBySlot(EquipmentSlot.CHEST))) {
            finish(client, "The item couldn't be equipped.");
            return;
        }
        updateEditor();
        if (switching.silent()) {
            finish(client, null);
            return;
        }
        stage = Stage.SWITCH_BACK;
        readyAt = now() + InventoryAutomationModules.sample(switchBackDelay);
    }

    private void click(Minecraft client, LocalPlayer player, long now) {
        if (opened != null && client.gui.screen() != opened || player.containerMenu != player.inventoryMenu) {
            // The player closed the inventory. Vanilla returns a carried item on close.
            finish(client, "Swap cancelled.");
            return;
        }
        if (player.tickCount > deadline) {
            finish(client, "The swap timed out.");
            return;
        }
        stage = Stage.CLICKING;
        var menu = player.inventoryMenu;
        var chest = menu.getSlot(CHEST_SLOT);
        int from = source < 9 ? InventoryMenu.USE_ROW_SLOT_START + source : source;
        ItemStack carried = menu.getCarried();
        if (carried.isEmpty() && matches(chest.getItem())) {
            updateEditor();
            stage = Stage.CLOSING;
            readyAt = now + InventoryAutomationModules.sample(closeDelay);
            return;
        }
        if (carried.isEmpty()) {
            if (!matches(menu.getSlot(from).getItem())) {
                finish(client, "The replacement item moved.");
                return;
            }
            if (source < 9) client.gameMode.handleContainerInput(menu.containerId, CHEST_SLOT, source, ContainerInput.SWAP, player);
            else client.gameMode.handleContainerInput(menu.containerId, from, 0, ContainerInput.PICKUP, player);
        } else if (matches(carried) && !matches(chest.getItem())) {
            client.gameMode.handleContainerInput(menu.containerId, CHEST_SLOT, 0, ContainerInput.PICKUP, player);
        } else {
            int free = menu.getSlot(from).hasItem() ? player.getInventory().getFreeSlot() : source;
            if (free < 0) {
                finish(client, "No space for the old chest item.");
                return;
            }
            client.gameMode.handleContainerInput(menu.containerId, free < 9 ? InventoryMenu.USE_ROW_SLOT_START + free : free,
                    0, ContainerInput.PICKUP, player);
        }
        readyAt = now + InventoryAutomationModules.sample(clickDelay);
    }

    /** Swap the two Inventory Editor rules, so Inventory Manager keeps the item that is now worn. */
    private void updateEditor() {
        if (!syncEditor.on()) return;
        var editor = VibeFabric.MODULES.inventoryEditor;
        var layout = editor.layout();
        if (moveRules(layout, toElytra ? Type.ELYTRA : Type.CHESTPLATE)) editor.save(layout);
    }

    static boolean moveRules(InventorySlots<Type> layout, Type worn) {
        int chest = InventorySlots.fromContainerSlot(CHEST_SLOT);
        Type old = layout.get(chest), previous = worn == Type.ELYTRA ? Type.CHESTPLATE : Type.ELYTRA;
        // Ignore Slot is an explicit choice, and an item in the drop bin must stay there.
        if (old == worn || old != null && old != previous || layout.isDropType(worn)) return false;
        int stored = -1;
        for (var entry : layout.assignments().entrySet()) if (entry.getValue() == worn) stored = entry.getKey();
        layout.set(chest, worn);
        if (stored >= 0 && !layout.isDropType(previous)) layout.set(stored, previous);
        return true;
    }

    private int best(LocalPlayer player, int slots) {
        Type type = toElytra ? Type.ELYTRA : Type.CHESTPLATE;
        int best = -1;
        for (int i = 0; i < slots; i++) {
            var stack = player.getInventory().getItem(i);
            if (!matches(stack) || stack.isBroken() || toElytra && stack.nextDamageWillBreak() || stack.getCount() != 1
                    || !player.inventoryMenu.getSlot(CHEST_SLOT).mayPlace(stack)) continue;
            if (best < 0 || InventoryAutomationModules.compareGear(type, stack, player.getInventory().getItem(best), false) > 0) best = i;
        }
        return best;
    }

    private boolean matches(ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (toElytra) return stack.is(Items.ELYTRA);
        var equipment = stack.get(DataComponents.EQUIPPABLE);
        return !stack.is(Items.ELYTRA) && equipment != null && equipment.slot() == EquipmentSlot.CHEST;
    }

    private void finish(Minecraft client, String problem) {
        if (problem != null) FabricCommands.say("Elytra Swap: " + problem);
        cancel(client);
        module.enabled().set("Off");
        VibeFabric.saveSettings();
    }

    private void cancel(Minecraft client) {
        boolean inventory = busy();
        stage = Stage.IDLE;
        if (lease != null) {
            lease.close();
            lease = null;
        }
        if (inventory && client.player != null && client.player == owner) {
            if (opened != null) {
                if (client.gui.screen() == opened) client.player.closeContainer();
            } else if (client.getConnection() != null) {
                var menu = client.player.inventoryMenu;
                // The server also returns a carried item when the inventory closes.
                client.getConnection().send(new ServerboundContainerClosePacket(menu.containerId));
                menu.removed(client.player);
            }
        }
        opened = null;
        owner = null;
    }

    private static long now() { return System.nanoTime() / 1_000_000L; }
}
