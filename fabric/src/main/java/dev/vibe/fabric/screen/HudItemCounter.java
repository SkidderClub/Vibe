package dev.vibe.fabric.screen;

import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.hud.OverlaySettings;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** How many of the chosen items the player carries, including the offhand. */
final class HudItemCounter {
    private static final int PADDING = 6, ICON = 16, TEXT_GAP = 4, GAP = 8, ROW = 18, MUTED = 0xff9caab8;

    private enum Entry {
        CRYSTALS("End Crystals", () -> Items.END_CRYSTAL, 48), TOTEMS("Totems", () -> Items.TOTEM_OF_UNDYING, 5),
        ANCHORS("Respawn Anchors", () -> Items.RESPAWN_ANCHOR, 12), GLOWSTONE("Glowstone", () -> Items.GLOWSTONE, 64);

        final String label;
        private final Supplier<Item> item;
        final int sample;

        /** Items only exist once the game has registered them. */
        Entry(String label, Supplier<Item> item, int sample) {
            this.label = label;
            this.item = item;
            this.sample = sample;
        }

        Item item() { return item.get(); }
    }
    private record Cell(Item item, int count, int x, int y) { }

    private final OverlaySettings.ItemCounter settings = new OverlaySettings.ItemCounter(setting -> setting,
            java.util.Arrays.stream(Entry.values()).map(entry -> entry.label).toList());
    final List<Option> options = settings.all.stream().map(Option::legacy).toList();
    final HudLayout.Element element = new HudLayout.Element("Item Counter", 9, 178, 120, 28, false);
    private final List<Cell> cells = new ArrayList<>();

    void measure(Minecraft client, boolean preview) {
        cells.clear();
        boolean vertical = settings.layout.is("Vertical");
        int x = PADDING, y = PADDING, widest = 0;
        for (Entry entry : Entry.values()) {
            if (!settings.items.getValue().contains(entry.label)) continue;
            int count = preview ? entry.sample : client.player == null ? 0 : client.player.getInventory().countItem(entry.item());
            if (count == 0 && settings.hideEmpty.isEnabled()) continue;
            int width = ICON + TEXT_GAP + client.font.width(Integer.toString(count));
            cells.add(new Cell(entry.item(), count, x, y));
            widest = Math.max(widest, width);
            if (vertical) y += ROW;
            else x += width + GAP;
        }
        if (cells.isEmpty()) element.setSize(ICON + 2 * PADDING, ICON + 2 * PADDING);
        else if (vertical) element.setSize(widest + 2 * PADDING, y - ROW + ICON + PADDING);
        else element.setSize(x - GAP + PADDING, ICON + 2 * PADDING);
    }

    boolean hasContent() { return !cells.isEmpty(); }

    void draw(GuiGraphicsExtractor graphics, Minecraft client) {
        if (cells.isEmpty()) return;
        HudOverlays.panel(graphics, element, settings, 0, 0, element.baseWidth(), element.baseHeight(), 1);
        boolean shadow = settings.shadow.isEnabled() && !Metro.flat(element);
        for (Cell cell : cells) {
            // Items have no model before a world is loaded.
            if (client.level != null) graphics.item(new ItemStack(cell.item), cell.x, cell.y);
            graphics.text(client.font, Integer.toString(cell.count), cell.x + ICON + TEXT_GAP, cell.y + Glass.capTop(ICON),
                    cell.count == 0 ? Metro.soft(element, MUTED) : settings.text.getArgb(), shadow);
        }
    }
}
