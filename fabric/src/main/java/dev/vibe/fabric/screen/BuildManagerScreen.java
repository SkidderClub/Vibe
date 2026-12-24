package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.BuilderModule;
import dev.vibe.fabric.module.BuilderSchematic;
import dev.vibe.fabric.render.BedDefensePreview;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Block picker, layer editor and orbit preview for arbitrary schematic blocks. */
public final class BuildManagerScreen extends Screen {
    private static final int GAP = 8, ROW = 18, SLOT = 18, ERROR = 0xffff848b;
    private static final String HINT = "Right click adds · Left click removes";
    private record Entry(Block block, String id, String name, ItemStack[] icon) { }
    private record Field(EditBox box, String prefix, int inset) { }

    private final Screen parent;
    private final BuilderModule builder;
    private final List<Entry> blocks;
    private List<Entry> matches;
    private Map<BlockPos, BlockState> draft;
    private String path, search = "", status, summary = "";
    private boolean failed, changed;
    private BlockState brush = Blocks.STONE.defaultBlockState();
    private int centerX, layer, centerZ;
    private int x, y, w, h, bodyY, bodyH, footerY;
    private int paletteX, paletteW, listY, listH, columns, rows, firstRow;
    private int gridX, gridY, gridW, wellX, cell, count, previewX, previewW, wellY, wellH;
    private double yaw = -.57, pitch = .68, zoom = 1;
    private EditBox pathBox, searchBox, px, py, pz, cx, cy, cz;
    private final List<Field> fields = new java.util.ArrayList<>();
    private Glass.Control start, stop;
    private boolean orbiting, dragged, scrolling;
    private Map<BlockPos, BlockState> previewBlocks = Map.of();

    public BuildManagerScreen(Screen parent, BuilderModule builder) {
        super(Component.literal("Build Manager"));
        this.parent = parent;
        this.builder = builder;
        blocks = BuiltInRegistries.BLOCK.stream().filter(block -> !block.defaultBlockState().isAir())
                .map(block -> new Entry(block, BuiltInRegistries.BLOCK.getKey(block).toString(), block.getName().getString(), new ItemStack[1]))
                .toList();
        matches = blocks;
        draft = new LinkedHashMap<>(builder.design());
        path = builder.file() == null ? "My build.litematic" : builder.file().toString();
        status = builder.running() ? builder.status() : HINT;
        centerDraft();
        summarize();
    }

    private void centerDraft() {
        var min = BuilderSchematic.minimum(draft);
        var max = BuilderSchematic.maximum(draft);
        centerX = min.getX() + (max.getX() - min.getX()) / 2;
        centerZ = min.getZ() + (max.getZ() - min.getZ()) / 2;
        layer = min.getY();
    }

    @Override protected void init() {
        fields.clear();
        w = Math.min(780, width - 12); h = Math.min(470, height - 12);
        x = (width - w) / 2; y = (height - h) / 2;
        int left = x + GAP, right = x + w - GAP, inner = w - 2 * GAP;
        control(right - 48, y + 6, 48, "Back", false, this::onClose);

        int fileY = y + 28, pathW = Math.max(48, inner - 164);
        pathBox = field(left, fileY, pathW, "", "File path", path, 1024);
        pathBox.setResponder(value -> path = value);
        int next = left + pathW + 4;
        control(next, fileY, 38, "Load", false, this::load);
        control(next + 41, fileY, 38, "Save", false, this::save);
        control(next + 82, fileY, 37, "New", false, () -> {
            builder.stop(); draft.clear(); centerDraft(); path = "My build.litematic";
            pathBox.setValue(path); say("New draft"); resetEditorFields(); touched();
        });
        control(next + 122, fileY, 38, "Files", false, () -> {
            try { java.nio.file.Files.createDirectories(builder.folder()); VibeFabric.openFolder(builder.folder()); }
            catch (IOException e) { fail(e.getMessage()); }
        });

        footerY = y + h - 25;
        bodyY = y + 51;
        bodyH = Math.max(60, footerY - 6 - bodyY);
        paletteX = left;
        paletteW = Math.clamp(inner / 4, 72, 178);
        gridW = (inner - paletteW - 2 * GAP) / 2;
        wellX = left + paletteW + GAP;
        previewX = wellX + gridW + GAP;
        previewW = right - previewX;
        wellY = bodyY + ROW + 4;
        wellH = bodyH - ROW - 4;

        searchBox = field(paletteX, bodyY, paletteW, "", paletteW < 96 ? "Search" : "Search blocks", search, 256);
        searchBox.setResponder(this::filter);
        listY = wellY;
        listH = wellH - ROW - 4;
        columns = Math.max(1, (paletteW - 10) / SLOT);
        rows = Math.max(1, (listH - 6) / SLOT);
        firstRow = Math.clamp(firstRow, 0, maxRow());

        int numberW = Math.max(16, (gridW - 40) / 3), layerX = wellX + 2 * (numberW + 3);
        cx = field(wellX, bodyY, numberW, "X", "Grid center X", Integer.toString(centerX), 12);
        cz = field(wellX + numberW + 3, bodyY, numberW, "Z", "Grid center Z", Integer.toString(centerZ), 12);
        control(layerX, bodyY, 14, "−", false, () -> cy.setValue(Integer.toString(layer - 1)));
        cy = field(layerX + 17, bodyY, numberW, "Y", "Layer", Integer.toString(layer), 12);
        control(layerX + 20 + numberW, bodyY, 14, "+", false, () -> cy.setValue(Integer.toString(layer + 1)));
        cx.setResponder(value -> centerX = parseOr(value, centerX));
        cy.setResponder(value -> layer = parseOr(value, layer));
        cz.setResponder(value -> centerZ = parseOr(value, centerZ));
        int space = Math.min(gridW, wellH) - 6;
        count = Math.clamp(space / 11 - 1 | 1, 3, 15);
        cell = Math.max(4, space / count);
        gridX = wellX + (gridW - cell * count) / 2;
        gridY = wellY + (wellH - cell * count) / 2;

        control(previewX, bodyY, (previewW - 4) / 2, "Rotate", false, () -> transform("right"));
        control(previewX + (previewW + 4) / 2, bodyY, (previewW - 4) / 2, previewW < 120 ? "Mirror" : "Mirror X", false, () -> transform("mirrorx"));

        int worldW = Math.clamp((inner - 182) / 3, 18, 76);
        px = field(left, footerY, worldW, "X", "World X", Integer.toString(builder.origin().getX()), 12);
        py = field(left + worldW + 3, footerY, worldW, "Y", "World Y", Integer.toString(builder.origin().getY()), 12);
        pz = field(left + 2 * (worldW + 3), footerY, worldW, "Z", "World Z", Integer.toString(builder.origin().getZ()), 12);
        next = left + 3 * (worldW + 3);
        control(next, footerY, 36, "Set", false, this::position);
        control(next + 39, footerY, 36, "Here", false, () -> {
            if (minecraft.player == null) { fail("Join a world first"); return; }
            var pos = minecraft.player.blockPosition();
            px.setValue(Integer.toString(pos.getX())); py.setValue(Integer.toString(pos.getY())); pz.setValue(Integer.toString(pos.getZ()));
            position();
        });
        control(right - 44, footerY, 44, "Apply", true, this::apply);
        start = control(right - 87, footerY, 40, "Start", false, () -> {
            if (!position()) return;
            if (builder.start(minecraft)) minecraft.gui.setScreen(null);
            else fail(builder.status());
        });
        stop = control(right - 87, footerY, 40, "Stop", false, () -> { builder.stop(); say(builder.status()); });
    }

    private EditBox field(int x, int y, int w, String prefix, String hint, String initial, int length) {
        int inset = prefix.isEmpty() ? 6 : w < 32 ? 4 : 15;
        var field = new EditBox(font, x + inset, y + Glass.capTop(ROW), Math.max(4, w - inset - 4), 12, Component.literal(hint));
        field.setMaxLength(length); field.setBordered(false); field.setValue(initial);
        if (prefix.isEmpty()) field.setHint(Component.literal(hint));
        field.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(hint)));
        fields.add(new Field(field, inset == 15 ? prefix : "", inset));
        return addRenderableWidget(field);
    }
    private Glass.Control control(int x, int y, int width, String text, boolean primary, Runnable press) {
        return addRenderableWidget(new Glass.Control(MenuBackdrops.screenTheme(), x, y, Math.max(8, width), ROW, text, primary, press));
    }
    private static int parseOr(String value, int previous) {
        try { return Math.clamp(Integer.parseInt(value), -30000000, 30000000); }
        catch (NumberFormatException ignored) { return previous; }
    }
    private void resetEditorFields() {
        cx.setValue(Integer.toString(centerX)); cy.setValue(Integer.toString(layer)); cz.setValue(Integer.toString(centerZ));
    }
    private void say(String text) { status = text; failed = false; }
    private void fail(String text) { status = text; failed = true; }

    private void touched() { changed = true; summarize(); }
    private void summarize() {
        summary = draft.size() + (draft.size() == 1 ? " block" : " blocks");
        if (draft.isEmpty()) return;
        var min = BuilderSchematic.minimum(draft);
        var max = BuilderSchematic.maximum(draft);
        summary += " · " + (max.getX() - min.getX() + 1) + "×" + (max.getY() - min.getY() + 1) + "×" + (max.getZ() - min.getZ() + 1);
    }
    private void put(BlockPos pos) { draft.put(pos, brush); touched(); }
    private void remove(BlockPos pos) { if (draft.remove(pos) != null) touched(); }
    private void transform(String operation) {
        draft = new LinkedHashMap<>(BuilderSchematic.transform(draft, operation));
        centerDraft(); resetEditorFields(); touched();
    }

    /** Names and IDs narrow the list. An exact state such as minecraft:oak_stairs[half=top] is picked directly. */
    private void filter(String value) {
        search = value;
        firstRow = 0;
        int state = value.indexOf('[');
        String term = (state < 0 ? value : value.substring(0, state)).strip().toLowerCase(Locale.ROOT);
        matches = term.isEmpty() ? blocks : blocks.stream()
                .filter(entry -> entry.id.contains(term) || entry.name.toLowerCase(Locale.ROOT).contains(term)).toList();
        if (value.endsWith("]")) pickTyped();
    }
    private void pickTyped() {
        try { pick(BuilderSchematic.parseState(search)); }
        catch (IllegalArgumentException e) {
            if (search.indexOf('[') < 0 && !matches.isEmpty()) pick(matches.getFirst().block.defaultBlockState());
            else fail(matches.isEmpty() ? "No matching blocks" : e.getMessage());
        }
    }
    private void pick(BlockState state) {
        if (state.isAir()) { fail("Air cannot be placed"); return; }
        brush = state;
        say("Selected " + state.getBlock().getName().getString());
    }
    private int maxRow() { return Math.max(0, (matches.size() + columns - 1) / columns - rows); }

    private void apply() {
        String title = builder.name();
        try {
            if (!path.isBlank()) title = java.nio.file.Path.of(path).getFileName().toString().replaceFirst("(?i)\\.litematic$", "");
        } catch (RuntimeException ignored) { }
        builder.edit(draft, title);
        builder.module.enabled().set("On");
        changed = false;
        say(builder.status());
        VibeFabric.saveSettings();
    }
    private void load() {
        try {
            builder.load(path); draft = new LinkedHashMap<>(builder.design());
            centerDraft(); resetEditorFields(); summarize(); changed = false;
            pathBox.setValue(builder.file().toString()); say(builder.status());
        } catch (IOException | RuntimeException e) { fail("Load: " + e.getMessage()); }
    }
    private void save() {
        try { apply(); builder.save(path); pathBox.setValue(builder.file().toString()); say(builder.status()); }
        catch (IOException | RuntimeException e) { fail("Save: " + e.getMessage()); }
    }
    private boolean position() {
        try {
            BlockPos pos = new BlockPos(Integer.parseInt(px.getValue()), Integer.parseInt(py.getValue()), Integer.parseInt(pz.getValue()));
            apply();
            builder.position(pos);
            VibeFabric.saveSettings(); say(builder.status());
            return true;
        } catch (NumberFormatException e) { fail("Enter three integer coordinates"); return false; }
    }

    private BedDefensePreview.View view() {
        return new BedDefensePreview.View(previewX + previewW / 2.0, wellY + wellH * .5,
                Math.max(3, Math.min(previewW / (count * 1.62), wellH / (count * 1.1 + 1))) * zoom, yaw, pitch);
    }
    @Override public void extractBackground(GuiGraphicsExtractor g) {
        if (minecraft.level == null) MenuBackdrops.draw(g);
        else g.fill(0, 0, width, height, 0x7d0a111b);
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        var theme = MenuBackdrops.screenTheme();
        int mx = g.mouseX(), my = g.mouseY();
        start.shown(!builder.running());
        stop.shown(builder.running());
        Glass.panel(g, theme, x, y, w, h);
        for (var field : fields) {
            int left = field.box.getX() - field.inset, top = field.box.getY() - Glass.capTop(ROW);
            Glass.field(g, theme, left, top, field.box.getWidth() + field.inset + 4, ROW, field.box.isFocused());
            LegacyMenuFont.SMALL.aligned(g, field.prefix, left + 5, top + ROW / 2f, Glass.MUTED);
        }
        BlockPos hovered = gridCell(mx, my);
        drawPalette(g, theme, mx, my);
        drawGrid(g, theme, hovered);
        BlockPos target = drawPreview(g, theme, mx, my);
        drawHeader(g, hovered == null ? target : hovered);
        super.extractRenderState(g);
    }

    private void drawHeader(GuiGraphicsExtractor g, BlockPos hovered) {
        LegacyMenuFont.TITLE.draw(g, "Build Manager", x + GAP, y + 8, Glass.TEXT);
        int start = x + GAP + Math.round(LegacyMenuFont.TITLE.width("Build Manager")) + 12, end = x + w - GAP - 56;
        String text = status == null ? "" : status;
        boolean error = failed;
        if (hovered != null) {
            BlockState state = draft.get(hovered);
            text = (state == null ? "Empty" : state.getBlock().getName().getString()) + " · " + hovered.toShortString();
            error = false;
        }
        if (text.isEmpty() || end - start < 20) return;
        Glass.round(g, start, y + 13, 4, 4, 2, error ? ERROR : builder.running() ? 0xff7be0a0 : Glass.activeAccent(MenuBackdrops.screenTheme()));
        LegacyMenuFont.SMALL.aligned(g, LegacyMenuFont.SMALL.fit(text, end - start - 9), start + 9, y + 15, error ? ERROR : Glass.TEXT);
    }

    private void drawPalette(GuiGraphicsExtractor g, Glass.Theme theme, int mx, int my) {
        int accent = Glass.activeAccent(theme);
        Glass.field(g, theme, paletteX, listY, paletteW, listH, false);
        Entry hovered = entryAt(mx, my);
        int left = paletteLeft();
        for (int i = firstRow * columns; i < Math.min(matches.size(), (firstRow + rows) * columns); i++) {
            Entry entry = matches.get(i);
            int xx = left + i % columns * SLOT, yy = listY + 3 + (i / columns - firstRow) * SLOT;
            boolean selected = entry.block == brush.getBlock();
            if (selected || entry == hovered) Glass.round(g, xx, yy, SLOT, SLOT, 4, Glass.alpha(accent, selected ? 120 : 60));
            icon(g, entry, xx + 1, yy + 1);
        }
        if (matches.isEmpty()) LegacyMenuFont.SMALL.centered(g, "No matching blocks", paletteX, listY, paletteW, listH, Glass.MUTED);
        if (maxRow() > 0) {
            int track = listH - 10, thumb = Math.max(10, track * rows / (rows + maxRow()));
            Glass.round(g, paletteX + paletteW - 6, listY + 5 + (track - thumb) * firstRow / maxRow(), 2, thumb, 1, accent);
        }
        int chipY = bodyY + bodyH - ROW;
        Glass.field(g, theme, paletteX, chipY, paletteW, ROW, hovered != null);
        Block shown = hovered == null ? brush.getBlock() : hovered.block;
        for (Entry entry : blocks) if (entry.block == shown) {
            icon(g, entry, paletteX + 4, chipY + 1);
            LegacyMenuFont.SMALL.aligned(g, LegacyMenuFont.SMALL.fit(entry.name, paletteW - 30), paletteX + 24, chipY + ROW / 2f, Glass.TEXT);
            break;
        }
    }
    private void icon(GuiGraphicsExtractor g, Entry entry, int xx, int yy) {
        var item = entry.block.asItem();
        // Item models only work once a world has bound the item components.
        if (item != net.minecraft.world.item.Items.AIR && item.builtInRegistryHolder().areComponentsBound()) {
            if (entry.icon[0] == null) entry.icon[0] = new ItemStack(item);
            g.item(entry.icon[0], xx, yy);
        } else BedDefensePreview.cube(g, entry.block.defaultBlockState(), xx, yy);
    }

    private void drawGrid(GuiGraphicsExtractor g, Glass.Theme theme, BlockPos hovered) {
        Glass.field(g, theme, wellX, wellY, gridW, wellH, false);
        int half = count / 2;
        for (int z = 0; z < count; z++) for (int i = 0; i < count; i++) {
            BlockPos pos = new BlockPos(centerX + i - half, layer, centerZ + z - half);
            BlockState block = draft.get(pos);
            int xx = gridX + i * cell, yy = gridY + z * cell;
            g.fill(xx, yy, xx + cell - 1, yy + cell - 1, (i + z & 1) == 0 ? 0x5a455160 : 0x4a37424f);
            if (block != null) BedDefensePreview.tile(g, block, xx, yy, cell - 1, 255);
            else {
                BlockState below = draft.get(pos.below());
                if (below != null) BedDefensePreview.tile(g, below, xx, yy, cell - 1, 55);
                if (pos.equals(hovered)) BedDefensePreview.tile(g, brush, xx, yy, cell - 1, 150);
            }
            if (i == half && z == half) g.outline(xx, yy, cell - 1, cell - 1, Glass.alpha(Glass.activeAccent(theme), 255));
            if (pos.equals(hovered)) g.outline(xx, yy, cell - 1, cell - 1, 0xffffffff);
        }
    }

    /** Draws the orbit view and returns the block under the pointer. */
    private BlockPos drawPreview(GuiGraphicsExtractor g, Glass.Theme theme, int mx, int my) {
        var local = new LinkedHashMap<BlockPos, BlockState>();
        int radius = count / 2 + 1;
        for (int by = -radius; by <= radius; by++) for (int bz = -radius; bz <= radius; bz++) for (int bx = -radius; bx <= radius; bx++) {
            BlockState state = draft.get(new BlockPos(centerX + bx, layer + by, centerZ + bz));
            if (state != null) local.put(new BlockPos(bx, by, bz), state);
        }
        previewBlocks = local;
        var view = view();
        var pick = !dragged && overPreview(mx, my) ? view.pickBuild(mx, my, local.keySet(), radius) : null;
        BlockPos spot = pick == null ? null : pick.pos().relative(pick.face());
        Glass.field(g, theme, previewX, wellY, previewW, wellH, false);
        BedDefensePreview.build(g, view, previewX + 2, wellY + 2, previewW - 4, wellH - 4, local, radius,
                spot == null || local.containsKey(spot) ? Map.of() : Map.of(spot, brush));
        String text = summary + (changed ? " · edited" : "");
        LegacyMenuFont.SMALL.aligned(g, LegacyMenuFont.SMALL.fit(text, previewW - 16), previewX + 8, wellY + wellH - 9, Glass.TEXT);
        if (pick == null) return null;
        return (local.containsKey(pick.pos()) ? pick.pos() : spot).offset(centerX, layer, centerZ);
    }

    private int paletteLeft() { return paletteX + Math.max(2, (paletteW - 6 - columns * SLOT) / 2); }
    private boolean overPalette(double mx, double my) {
        return mx >= paletteX && mx < paletteX + paletteW && my >= listY && my < listY + listH;
    }
    private Entry entryAt(double mx, double my) {
        int column = (int)Math.floor((mx - paletteLeft()) / SLOT), row = (int)Math.floor((my - listY - 3) / SLOT);
        if (column < 0 || column >= columns || row < 0 || row >= rows) return null;
        int index = (firstRow + row) * columns + column;
        return index < matches.size() ? matches.get(index) : null;
    }
    private void scrollTo(double my) {
        firstRow = (int)Math.round(Math.clamp((my - listY - 5) / Math.max(1, listH - 10), 0, 1) * maxRow());
    }
    private boolean overPreview(double mx, double my) {
        return mx >= previewX && mx < previewX + previewW && my >= wellY && my < wellY + wellH;
    }
    private BlockPos gridCell(double mx, double my) {
        if (mx < gridX || mx >= gridX + count * cell || my < gridY || my >= gridY + count * cell) return null;
        return new BlockPos(centerX + (int)((mx - gridX) / cell) - count / 2, layer, centerZ + (int)((my - gridY) / cell) - count / 2);
    }
    /** Screen position of a visible cell on the current layer. */
    public org.joml.Vector2d cellCenter(int blockX, int blockZ) {
        return new org.joml.Vector2d(gridX + (blockX - centerX + count / 2 + .5) * cell, gridY + (blockZ - centerZ + count / 2 + .5) * cell);
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        double mx = event.x(), my = event.y();
        BlockPos pos = gridCell(mx, my);
        if (pos != null) {
            setFocused(null);
            if (event.isLeftMouse()) remove(pos);
            else if (event.isRightMouse()) put(pos);
            return true;
        }
        if (overPreview(mx, my)) {
            setFocused(null);
            dragged = false;
            orbiting = true;
            return true;
        }
        if (overPalette(mx, my)) {
            if (!event.isLeftMouse()) return true;
            Entry entry = entryAt(mx, my);
            if (maxRow() > 0 && mx >= paletteX + paletteW - 9) { scrolling = true; scrollTo(my); }
            else if (entry != null) pick(entry.block.defaultBlockState());
            return true;
        }
        return super.mouseClicked(event, twice);
    }
    @Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (scrolling) { scrollTo(event.y()); return true; }
        if (orbiting) {
            dragged = true; yaw += dx * .012; pitch = Math.clamp(pitch + dy * .009, .15, 1.45); return true;
        }
        return super.mouseDragged(event, dx, dy);
    }
    @Override public boolean mouseReleased(MouseButtonEvent event) {
        if (scrolling) { scrolling = false; return true; }
        if (orbiting) {
            boolean click = !dragged;
            orbiting = dragged = false;
            var pick = click ? view().pickBuild(event.x(), event.y(), previewBlocks.keySet(), count / 2 + 1) : null;
            if (pick != null) {
                BlockPos pos = pick.pos().offset(centerX, layer, centerZ);
                if (event.isLeftMouse()) remove(pos);
                else if (event.isRightMouse()) put(pos.relative(pick.face()));
            }
            return true;
        }
        return super.mouseReleased(event);
    }
    @Override public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (overPalette(mx, my)) { firstRow = Math.clamp(firstRow - 2 * (int)Math.signum(dy), 0, maxRow()); return true; }
        if (overPreview(mx, my)) { zoom = Math.clamp(zoom + dy * .12, .3, 5); return true; }
        if (gridCell(mx, my) != null) { cy.setValue(Integer.toString(layer + (int)Math.signum(dy))); return true; }
        return super.mouseScrolled(mx, my, dx, dy);
    }
    @Override public boolean keyPressed(KeyEvent event) {
        if (searchBox.isFocused() && event.isConfirmation()) { pickTyped(); return true; }
        return super.keyPressed(event);
    }
    @Override public void onClose() { minecraft.gui.setScreen(parent); }
    @Override public boolean isPauseScreen() { return false; }
}
