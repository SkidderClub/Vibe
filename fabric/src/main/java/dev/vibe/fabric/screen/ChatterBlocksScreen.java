package dev.vibe.fabric.screen;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;

/** Legacy's searchable All blocks / Selected grid edits the rule draft until Apply. */
final class ChatterBlocksScreen extends Screen {
    private record Choice(String id, String label, ItemStack icon) { }
    private final Screen parent;
    private final Consumer<List<String>> apply;
    private final Set<String> selected = new LinkedHashSet<>();
    private final List<Choice> catalog = new ArrayList<>();
    private EditBox search;
    private boolean selectedOnly;
    private int x, y, w, h, gridTop, gridBottom, columns, rows, cellWidth, scroll;

    ChatterBlocksScreen(Screen parent, List<String> blocks, Consumer<List<String>> apply) {
        super(Component.literal("BlinkPhase blocks"));
        this.parent = parent;
        this.apply = apply;
        selected.addAll(blocks);
        for (var key : BuiltInRegistries.BLOCK.keySet()) {
            var block = BuiltInRegistries.BLOCK.getValue(key);
            if (block == Blocks.AIR) continue;
            var icon = new ItemStack(block);
            catalog.add(new Choice(key.toString(), icon.isEmpty() ? key.getPath() : icon.getHoverName().getString(), icon));
        }
        for (String id : selected) if (catalog.stream().noneMatch(choice -> choice.id.equals(id)))
            catalog.add(new Choice(id, id, ItemStack.EMPTY));
        catalog.sort(Comparator.comparing(choice -> choice.label.toLowerCase(Locale.ROOT)));
    }

    @Override protected void init() {
        String query = search == null ? "" : search.getValue();
        w = Math.min(720, width - 24);
        h = Math.min(480, height - 24);
        x = (width - w) / 2;
        y = (height - h) / 2;
        gridTop = y + 100;
        gridBottom = y + h - 54;
        columns = Math.max(3, (w - 40) / 62);
        rows = Math.max(1, (gridBottom - gridTop) / 52);
        cellWidth = (w - 36) / columns;
        search = addRenderableWidget(new EditBox(font, x + 24, y + 38, w - 48, 20, Component.literal("Search blocks")));
        search.setMaxLength(80);
        search.setValue(query);
        search.setResponder(value -> scroll = 0);
        button("All blocks", 18, 68, 110, () -> { selectedOnly = false; scroll = 0; });
        button("Selected", 134, 68, 110, () -> { selectedOnly = true; scroll = 0; });
        button("Defaults", 18, h - 32, 90, () -> { selected.clear(); selected.add("minecraft:glass"); });
        button("Clear", 114, h - 32, 70, selected::clear);
        button("Cancel", w - 188, h - 32, 80, this::onClose);
        button("Apply", w - 100, h - 32, 82, () -> { apply.accept(List.copyOf(selected)); onClose(); });
    }

    private void button(String text, int left, int top, int width, Runnable action) {
        addRenderableWidget(Button.builder(Component.literal(text), button -> action.run())
                .bounds(x + left, y + top, width, 20).build());
    }

    private List<Choice> choices() {
        String query = search.getValue().strip().toLowerCase(Locale.ROOT);
        return catalog.stream().filter(choice -> (!selectedOnly || selected.contains(choice.id))
                && (choice.id.toLowerCase(Locale.ROOT).contains(query) || choice.label.toLowerCase(Locale.ROOT).contains(query))).toList();
    }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
        SkeetToolPaint.window(graphics, font, x, y, w, h, "BlinkPhase blocks", selected.size() + " selected");
        var choices = choices();
        scroll = Math.clamp(scroll, 0, Math.max(0, (choices.size() + columns - 1) / columns - rows));
        for (int i = scroll * columns; i < choices.size() && i < (scroll + rows) * columns; i++) {
            var choice = choices.get(i);
            int left = x + 18 + i % columns * cellWidth, top = gridTop + (i / columns - scroll) * 52;
            SkeetToolPaint.row(graphics, left, top, cellWidth - 4, 48, selected.contains(choice.id),
                    graphics.mouseX() >= left && graphics.mouseX() < left + cellWidth - 4
                            && graphics.mouseY() >= top && graphics.mouseY() < top + 48);
            if (!choice.icon.isEmpty()) graphics.item(choice.icon, left + (cellWidth - 16) / 2, top + 5);
            graphics.centeredText(font, font.plainSubstrByWidth(choice.label, cellWidth - 10), left + cellWidth / 2 - 2, top + 29, SkeetToolPaint.TEXT);
        }
        super.extractRenderState(graphics);
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        if (super.mouseClicked(event, twice)) return true;
        if (!event.isLeftMouse() || event.y() < gridTop || event.y() >= gridTop + rows * 52) return false;
        int column = ((int)event.x() - x - 18) / cellWidth;
        if (event.x() < x + 18 || column >= columns) return false;
        int index = (scroll + ((int)event.y() - gridTop) / 52) * columns + column;
        var choices = choices();
        if (index >= choices.size()) return false;
        String id = choices.get(index).id;
        if (!selected.remove(id)) selected.add(id);
        return true;
    }

    @Override public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
        if (vertical == 0) return false;
        scroll = Math.clamp(scroll + (vertical > 0 ? -1 : 1), 0,
                Math.max(0, (choices().size() + columns - 1) / columns - rows));
        return true;
    }

    @Override public void extractBackground(GuiGraphicsExtractor graphics) { graphics.fill(0, 0, width, height, 0xda08080b); }
    @Override public void onClose() { minecraft.gui.setScreen(parent); }
    @Override public boolean isPauseScreen() { return false; }
}
