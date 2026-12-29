package dev.vibe.fabric.screen;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import static dev.vibe.fabric.screen.Glass.Theme.LAVALAMP;
import static dev.vibe.fabric.screen.LegacyMenuFont.*;

/** Searchable block multiselect with changes held until Apply. */
final class BlockPickerScreen extends Screen {
    private record Choice(String id, String label, ItemStack icon) { }
    private static final int PAD = 14, GAP = 5, BAR = 25;
    private final Screen parent;
    private final Consumer<List<String>> apply;
    private final List<String> defaults;
    private final Set<String> selected = new LinkedHashSet<>();
    private final List<Choice> catalog = new ArrayList<>();
    private List<Choice> matches;
    private Choice hovered;
    private long hoverStart;
    private EditBox search;
    private boolean selectedOnly, dragging;
    private int x, y, w, h, gridTop, columns, rows, cellWidth, cellHeight, scroll, dragOffset;

    BlockPickerScreen(Screen parent, String title, List<String> blocks, List<String> defaults, Consumer<List<String>> apply) {
        super(Component.literal(title));
        this.parent = parent;
        this.apply = apply;
        this.defaults = defaults;
        selected.addAll(blocks);
        for (var key : BuiltInRegistries.BLOCK.keySet()) {
            var block = BuiltInRegistries.BLOCK.getValue(key);
            if (block.defaultBlockState().isAir()) continue;
            String name = block.getName().getString();
            if (name.equals(block.getDescriptionId()) || name.isBlank()) name = key.getPath().replace('_', ' ');
            catalog.add(new Choice(key.toString(), name, new ItemStack(block)));
        }
        for (String id : selected) if (catalog.stream().noneMatch(choice -> choice.id.equals(id)))
            catalog.add(new Choice(id, id, ItemStack.EMPTY));
        // Put the current choices first when opening. Keep the grid still as blocks are toggled.
        catalog.sort(Comparator.comparing((Choice choice) -> !selected.contains(choice.id))
                .thenComparing(Choice::label, String.CASE_INSENSITIVE_ORDER));
    }

    @Override protected void init() {
        String query = search == null ? "" : search.getValue();
        w = Math.min(680, width - 16);
        h = Math.min(450, height - 16);
        x = (width - w) / 2;
        y = (height - h) / 2;
        gridTop = y + 73;
        int gridHeight = h - 116;
        columns = Math.max(1, (w - 32) / 124);
        rows = Math.max(1, gridHeight / 36);
        cellWidth = (w - 32) / columns;
        cellHeight = gridHeight / rows;
        int header = y + 38;
        int right = x + w - PAD;
        int tabs = right - 133;
        search = addRenderableWidget(new ViaFabricProtocolScreen.ProtocolSearch(font, x + PAD + 22, header,
                tabs - x - PAD - 34, "Search blocks", SMALL, Glass.TEXT, Glass.MUTED));
        search.setHeight(BAR);
        search.setMaxLength(80);
        search.setValue(query);
        search.setResponder(value -> filter(true));
        setInitialFocus(search);
        button("All blocks", tabs, header, 64, () -> showSelected(false));
        button("Selected", tabs + 69, header, 64, () -> showSelected(true));
        int footer = y + h - 36;
        int size = Math.min(78, (w - 2 * PAD - 24) / 4);
        button("Defaults", x + PAD, footer, size, () -> {
            selected.clear();
            selected.addAll(defaults);
            showSelected(true);
        });
        button("Clear", x + PAD + size + GAP, footer, size, () -> {
            selected.clear();
            filter(false);
        });
        button("Cancel", right - 2 * size - GAP, footer, size, this::onClose);
        addRenderableWidget(new Glass.Control(LAVALAMP, right - size, footer, size, BAR, "Apply", true, () -> {
            apply.accept(List.copyOf(selected));
            onClose();
        }).font(SMALL_BOLD));
        filter(false);
    }

    private void button(String text, int left, int top, int width, Runnable action) {
        addRenderableWidget(new Glass.Control(LAVALAMP, left, top, width, BAR, text, false, action).font(SMALL));
    }

    private void showSelected(boolean only) {
        selectedOnly = only;
        search.setValue("");
        filter(true);
    }

    private void filter(boolean reset) {
        String query = search.getValue().strip().toLowerCase(Locale.ROOT).replace('_', ' ');
        matches = catalog.stream().filter(choice -> !selectedOnly || selected.contains(choice.id))
                .filter(choice -> choice.id.replace('_', ' ').contains(query) || choice.label.toLowerCase(Locale.ROOT).contains(query)).toList();
        scroll = reset ? 0 : Math.min(scroll, maxScroll());
    }

    private int maxScroll() { return Math.max(0, Math.ceilDiv(matches.size(), columns) - rows); }
    private int trackHeight() { return rows * cellHeight - GAP; }
    private int thumbHeight() { return Math.max(14, trackHeight() * rows / (maxScroll() + rows)); }
    private int thumbTop() { return gridTop + (trackHeight() - thumbHeight()) * scroll / maxScroll(); }

    private int indexAt(int mx, int my) {
        int dx = mx - x - PAD, dy = my - gridTop;
        if (dx < 0 || dy < 0 || dx >= columns * cellWidth || dy >= rows * cellHeight
                || dx % cellWidth >= cellWidth - GAP || dy % cellHeight >= cellHeight - GAP) return -1;
        int index = (scroll + dy / cellHeight) * columns + dx / cellWidth;
        return index < matches.size() ? index : -1;
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        int accent = Glass.activeAccent(LAVALAMP);
        int right = x + w - PAD;
        Glass.panel(g, LAVALAMP, x, y, w, h);
        Glass.round(g, x + 1, y + 1, w - 2, h - 2, 8, 0x74101a26);
        LARGE_BOLD.aligned(g, title.getString(), x + PAD, y + 20, Glass.TEXT);
        String count = selected.size() + " selected";
        SMALL_BOLD.aligned(g, count, right - SMALL_BOLD.width(count), y + 20, accent);
        Glass.field(g, LAVALAMP, x + PAD, search.getY(), w - 2 * PAD - 139, BAR, search.isFocused());
        int lens = x + PAD + 12, mid = search.getY() + BAR / 2 - 1;
        HudPrimitives.ring(g, lens, mid, 4, Glass.MUTED);
        HudPrimitives.line(g, lens + 3, mid + 3, lens + 6, mid + 6, 1, Glass.MUTED);
        Glass.round(g, right - (selectedOnly ? 64 : 133), search.getY(), 64, BAR, 6, Glass.alpha(accent, 92));
        if (matches.isEmpty()) SMALL.centered(g, selectedOnly && selected.isEmpty() ? "No blocks selected" : "No matching blocks",
                x, gridTop, w, trackHeight(), Glass.MUTED);
        int hover = indexAt(g.mouseX(), g.mouseY());
        for (int i = scroll * columns; i < Math.min(matches.size(), (scroll + rows) * columns); i++) {
            int left = x + PAD + i % columns * cellWidth;
            int top = gridTop + (i / columns - scroll) * cellHeight;
            drawBlock(g, matches.get(i), left, top, i == hover, accent);
        }
        if (maxScroll() > 0) {
            Glass.round(g, right - 3, gridTop, 3, trackHeight(), 2, 0x32ffffff);
            Glass.round(g, right - 3, thumbTop(), 3, thumbHeight(), 2, accent);
        }
        super.extractRenderState(g);
        drawHint(g, hover, accent);
    }

    private void drawHint(GuiGraphicsExtractor g, int index, int accent) {
        Choice choice = index < 0 ? null : matches.get(index);
        long now = System.nanoTime();
        if (hovered != choice) {
            hovered = choice;
            hoverStart = now;
        }
        if (choice == null || dragging || now - hoverStart < 350_000_000L) return;
        int span = Math.min(w - 16, (int)Math.ceil(Math.max(SMALL_BOLD.width(choice.label), COMPACT.width(choice.id))) + 18);
        int left = Math.clamp(g.mouseX() - span / 2, x + 8, x + w - span - 8);
        int rowTop = gridTop + (index / columns - scroll) * cellHeight;
        int top = rowTop + cellHeight;
        if (top + 35 > y + h - 40) top = rowTop - 40;
        g.nextStratum();
        Glass.round(g, left, top, span, 35, 6, 0xfa101a26);
        Glass.roundOutline(g, left, top, span, 35, 6, 1, Glass.alpha(accent, 136));
        SMALL_BOLD.aligned(g, SMALL_BOLD.fit(choice.label, span - 16), left + 8, top + 11, Glass.TEXT);
        COMPACT.aligned(g, COMPACT.fit(choice.id, span - 16), left + 8, top + 24, Glass.MUTED);
    }

    private void drawBlock(GuiGraphicsExtractor g, Choice choice, int left, int top, boolean hover, int accent) {
        int width = cellWidth - GAP, height = cellHeight - GAP, mid = top + height / 2;
        boolean checked = selected.contains(choice.id);
        if (checked || hover) LegacyMenuPaint.glass(g, left, top, width, height, accent, false, checked ? .6f : .25f);
        else Glass.round(g, left, top, width, height, 6, 0x45121d2a);
        if (checked) {
            Glass.roundOutline(g, left, top, width, height, 6, 1, Glass.alpha(accent, 175));
            int check = left + width - 14;
            HudPrimitives.line(g, check - 4, mid, check - 1, mid + 3, 1.5f, accent);
            HudPrimitives.line(g, check - 1, mid + 3, check + 5, mid - 4, 1.5f, accent);
        }
        if (!choice.icon.isEmpty()) g.item(choice.icon, left + 8, mid - 8);
        else SMALL_BOLD.centered(g, "?", left + 8, top, 16, height, Glass.MUTED);
        int span = width - 53;
        var lines = SMALL.wrap(choice.label, span);
        SMALL.aligned(g, SMALL.fit(lines.getFirst(), span), left + 30, lines.size() == 1 ? mid : mid - 6, Glass.TEXT);
        if (lines.size() > 1) {
            String rest = String.join(" ", lines.subList(1, lines.size()));
            SMALL.aligned(g, SMALL.fit(rest, span), left + 30, mid + 6, Glass.TEXT);
        }
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        if (super.mouseClicked(event, twice)) return true;
        if (!event.isLeftMouse()) return false;
        if (maxScroll() > 0 && Math.abs(event.x() - (x + w - PAD - 2)) <= 5 && event.y() >= gridTop && event.y() < gridTop + trackHeight()) {
            dragging = true;
            dragOffset = (int)event.y() - thumbTop();
            if (dragOffset < 0 || dragOffset >= thumbHeight()) dragOffset = thumbHeight() / 2;
            return mouseDragged(event, 0, 0);
        }
        int index = indexAt((int)event.x(), (int)event.y());
        if (index < 0) return false;
        String id = matches.get(index).id;
        if (!selected.remove(id)) selected.add(id);
        if (selectedOnly) filter(false);
        return true;
    }

    @Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (!dragging) return super.mouseDragged(event, dx, dy);
        double fraction = (event.y() - gridTop - dragOffset) / (trackHeight() - thumbHeight());
        scroll = (int)Math.round(Math.clamp(fraction, 0, 1) * maxScroll());
        return true;
    }

    @Override public boolean mouseReleased(MouseButtonEvent event) {
        dragging = false;
        return super.mouseReleased(event);
    }

    @Override public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
        if (vertical == 0) return false;
        scroll = Math.clamp(scroll + (vertical > 0 ? -1 : 1), 0, maxScroll());
        return true;
    }

    @Override public void extractBackground(GuiGraphicsExtractor graphics) {
        if (minecraft.level == null) MenuBackdrops.draw(graphics);
        else graphics.fill(0, 0, width, height, 0x6006101c);
    }
    @Override public void onClose() { minecraft.gui.setScreen(parent); }
    @Override public boolean isPauseScreen() { return false; }
}
