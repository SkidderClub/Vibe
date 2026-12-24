package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.command.FabricCommands;
import dev.vibe.fabric.module.Modules.Module;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.inventory.ShulkerBoxScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.world.Container;
import net.minecraft.world.ItemStackWithSlot;

/** Legacy's glass corner buttons for chests and the player inventory. */
public final class ChestControls {
    private static final int WIDTH = 140, HEIGHT = 20, STEP = 24, MARGIN = 8;

    private record Entry(Glass.Control button, BooleanSupplier available) { }

    private final AbstractContainerScreen<?> screen;
    private final List<Entry> entries;

    private ChestControls(AbstractContainerScreen<?> screen) {
        this.screen = screen;
        boolean chest = !(screen instanceof InventoryScreen);
        var modules = VibeFabric.MODULES;
        var aura = entry("Disable Killaura", modules.combat::killauraActive, () -> disable(modules.combat.killAura.module,
                modules.combat.aiAura.aiAura, modules.combat.aiAura.aiAuraV2));
        var copy = entry(chest ? "Copy Chest NBT" : "Copy Inventory NBT", () -> true, () -> copy(chest));
        entries = chest ? List.of(aura, entry("Disable Cheststealer", modules.world.inventory.chestStealer::active,
                () -> disable(modules.world.inventory.chestStealer)), copy) : List.of(aura, copy);
        layout();
    }

    /** Null for screens that had no corner buttons in Legacy. */
    public static ChestControls create(Screen screen) {
        return screen instanceof ContainerScreen || screen instanceof ShulkerBoxScreen || screen instanceof InventoryScreen
                ? new ChestControls((AbstractContainerScreen<?>)screen) : null;
    }

    public List<? extends AbstractWidget> widgets() { return entries.stream().map(Entry::button).toList(); }

    /** Hidden buttons leave no gap, and a module switched off elsewhere removes its button at once. */
    public void layout() {
        int width = Math.min(WIDTH, Math.max(0, screen.width - MARGIN * 2)), y = MARGIN;
        for (Entry entry : entries) {
            boolean shown = width > 0 && entry.available().getAsBoolean();
            entry.button().shown(shown);
            entry.button().setWidth(width);
            entry.button().setPosition(screen.width - width - MARGIN, y);
            if (shown) y += STEP;
        }
    }

    /** The HUD's module list uses the same corner, so its text would show through the glass. */
    public void backdrop(GuiGraphicsExtractor graphics) {
        layout();
        for (Entry entry : entries) {
            var button = entry.button();
            if (button.isVisible()) Glass.round(graphics, button.getX(), button.getY(), button.getWidth(), button.getHeight(),
                    HEIGHT / 2, 0xE6141C2B);
        }
    }

    /** Handled before the container, which could otherwise throw a carried stack on the same click. */
    public boolean click(MouseButtonEvent event) {
        layout();
        for (Entry entry : entries) {
            if (!entry.button().isMouseOver(event.x(), event.y())) continue;
            if (event.buttonInfo().isLeftMouse()) {
                entry.button().playDownSound(Minecraft.getInstance().getSoundManager());
                entry.button().onPress(event);
            }
            return true;
        }
        return false;
    }

    private Entry entry(String label, BooleanSupplier available, Runnable action) {
        var button = new Glass.Control(MenuBackdrops.screenTheme(), 0, MARGIN, WIDTH, HEIGHT, label, false, () -> {
            action.run();
            layout();
        });
        return new Entry(button, available);
    }

    private static void disable(Module... modules) {
        for (Module module : modules) module.enabled().set("Off");
        VibeFabric.saveSettings();
    }

    private void copy(boolean chest) {
        var client = Minecraft.getInstance();
        if (client.player == null || client.gui.screen() != screen) return;
        try {
            var registries = client.player.registryAccess();
            var data = chest ? chest(screen, registries) : inventory(client.player.getInventory(), registries);
            client.keyboardHandler.setClipboard(data.toString());
            FabricCommands.say((chest ? "Chest" : "Inventory") + " NBT copied to the clipboard.");
        } catch (RuntimeException error) {
            VibeFabric.LOGGER.warn("Could not copy container NBT", error);
            FabricCommands.say("Could not copy NBT. Please try again.");
        }
    }

    /** Exports exactly the chest data received by the client, including complete item components. */
    static CompoundTag chest(AbstractContainerScreen<?> screen, HolderLookup.Provider registries) {
        var menu = screen.getMenu();
        var player = Minecraft.getInstance().player;
        var storage = menu.slots.stream().filter(slot -> slot.container != player.getInventory()).toList();
        var root = new CompoundTag();
        root.putString("id", screen instanceof ShulkerBoxScreen ? "minecraft:shulker_box" : "minecraft:chest");
        root.putString("CustomName", screen.getTitle().getString());
        root.store("Title", ComponentSerialization.CODEC, registries.createSerializationContext(NbtOps.INSTANCE), title(screen));
        root.putInt("Size", storage.size());
        root.putInt("WindowId", menu.containerId);
        var items = new ListTag();
        for (int i = 0; i < storage.size(); i++) add(items, i, storage.get(i).getItem(), registries);
        root.put("Items", items);
        return root;
    }

    static CompoundTag inventory(net.minecraft.world.entity.player.Inventory inventory, HolderLookup.Provider registries) {
        var root = new CompoundTag();
        var items = new ListTag();
        Container container = inventory;
        for (int i = 0; i < container.getContainerSize(); i++) add(items, i, container.getItem(i), registries);
        root.put("Items", items);
        root.putInt("SelectedItemSlot", inventory.getSelectedSlot());
        return root;
    }

    private static Component title(Screen screen) { return screen.getTitle(); }

    private static void add(ListTag items, int slot, net.minecraft.world.item.ItemStack stack, HolderLookup.Provider registries) {
        if (stack.isEmpty()) return;
        items.add(ItemStackWithSlot.CODEC.encodeStart(registries.createSerializationContext(NbtOps.INSTANCE),
                new ItemStackWithSlot(slot, stack)).getOrThrow());
    }
}
