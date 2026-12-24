package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.BlockPalette;
import dev.vibe.fabric.module.BuilderModule;
import dev.vibe.fabric.module.BuilderSchematic;
import dev.vibe.fabric.render.BedDefensePreview;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Layer editing and orbit preview for arbitrary schematic blocks. */
public final class BuildManagerScreen extends Screen {
    private final Screen parent;
    private final BuilderModule builder;
    private Map<BlockPos, BlockState> draft;
    private String path, brushText = "minecraft:stone", status;
    private BlockState brush = Blocks.STONE.defaultBlockState();
    private int centerX, layer, centerZ, x, y, w, h, gridX, gridY, cell, count, previewX, previewY, previewW, previewH;
    private double yaw = -.57, pitch = .68, zoom = 1;
    private EditBox pathBox, brushBox, px, py, pz, cx, cy, cz;
    private int matchIndex;
    private boolean dragged;
    private Map<BlockPos, BlockState> previewBlocks = Map.of();

    public BuildManagerScreen(Screen parent, BuilderModule builder) {
        super(Component.literal("Build Manager"));
        this.parent = parent;
        this.builder = builder;
        draft = new LinkedHashMap<>(builder.design());
        path = builder.file() == null ? "My build.litematic" : builder.file().toString();
        status = "Left click remove · Right click place · Drag orbit";
        centerDraft();
    }

    private void centerDraft() {
        var min = BuilderSchematic.minimum(draft);
        var max = BuilderSchematic.maximum(draft);
        centerX = min.getX() + (max.getX() - min.getX()) / 2;
        centerZ = min.getZ() + (max.getZ() - min.getZ()) / 2;
        layer = min.getY();
    }

    @Override protected void init() {
        w = Math.min(780, width - 12); h = Math.min(470, height - 12);
        x = (width - w) / 2; y = (height - h) / 2;
        int left = x + 8, right = x + w - 8;
        control(right - 48, y + 6, 48, "Back", this::onClose);
        int pathW = Math.max(48, w - 187);
        pathBox = field(left, y + 28, pathW, "File path", path, 1024);
        pathBox.setResponder(value -> path = value);
        control(left + pathW + 4, y + 28, 37, "Load", this::load);
        control(left + pathW + 45, y + 28, 37, "Save", this::save);
        control(left + pathW + 86, y + 28, 36, "New", () -> {
            builder.stop(); draft.clear(); centerDraft(); path = "My build.litematic";
            pathBox.setValue(path); status = "New draft"; resetEditorFields();
        });
        control(left + pathW + 126, y + 28, 42, "Files", () -> {
            try { java.nio.file.Files.createDirectories(builder.folder()); VibeFabric.openFolder(builder.folder()); }
            catch (IOException e) { status = e.getMessage(); }
        });
        int coordinateWidth = Math.max(30, (w - 189) / 3);
        px = field(left + 32, y + 50, coordinateWidth, "World X", Integer.toString(builder.origin().getX()), 12);
        py = field(left + 32 + coordinateWidth + 4, y + 50, coordinateWidth, "World Y", Integer.toString(builder.origin().getY()), 12);
        pz = field(left + 32 + (coordinateWidth + 4) * 2, y + 50, coordinateWidth, "World Z", Integer.toString(builder.origin().getZ()), 12);
        control(right - 130, y + 50, 62, "Set pos", this::position);
        control(right - 64, y + 50, 64, "Here", () -> {
            if (minecraft.player == null) { status = "Join a world first"; return; }
            var pos = minecraft.player.blockPosition();
            px.setValue(Integer.toString(pos.getX())); py.setValue(Integer.toString(pos.getY())); pz.setValue(Integer.toString(pos.getZ()));
            position();
        });
        brushBox = field(left, y + 72, Math.max(40, w - 163), "Block ID or search", brushText, 256);
        brushBox.setResponder(value -> { brushText = value; matchIndex = 0; });
        control(right - 143, y + 72, 65, "Use", this::chooseBrush);
        control(right - 74, y + 72, 74, "Search", this::nextMatch);
        int gridW = Math.max(82, (w - 26) / 2);
        int navW = Math.max(16, (gridW - 35) / 3);
        cx = field(left + 27, y + 94, navW, "Grid X", Integer.toString(centerX), 12);
        cy = field(left + 27 + navW + 4, y + 94, navW, "Layer Y", Integer.toString(layer), 12);
        cz = field(left + 27 + 2 * (navW + 4), y + 94, navW, "Grid Z", Integer.toString(centerZ), 12);
        cx.setResponder(value -> centerX = parseOr(value, centerX));
        cy.setResponder(value -> layer = parseOr(value, layer));
        cz.setResponder(value -> centerZ = parseOr(value, centerZ));
        previewX = left + gridW + 8;
        int pw = right - previewX;
        control(previewX, y + 94, (pw - 8) / 2, "Layer −", () -> cy.setValue(Integer.toString(layer - 1)));
        control(previewX + (pw + 8) / 2, y + 94, (pw - 8) / 2, "Layer +", () -> cy.setValue(Integer.toString(layer + 1)));
        gridY = y + 116;
        int area = Math.max(20, h - 163);
        count = Math.max(3, Math.min(15, (Math.min(gridW, area) / 12) | 1));
        cell = Math.max(4, Math.min(gridW, area) / count);
        gridX = left + (gridW - cell * count) / 2;
        previewY = gridY; previewW = pw; previewH = area;
        int bottom = y + h - 25;
        control(left, bottom, 51, "Apply", this::apply);
        control(left + 55, bottom, 52, "Start", () -> {
            if (position() && builder.start(minecraft)) minecraft.gui.setScreen(null);
            else status = builder.status();
        });
        control(left + 111, bottom, 49, "Stop", () -> { builder.stop(); status = builder.status(); });
        control(right - 67, bottom, 67, "Rotate", () -> {
            draft = new LinkedHashMap<>(BuilderSchematic.transform(draft, "right")); centerDraft(); resetEditorFields();
        });
        control(right - 131, bottom, 60, "Mirror X", () -> {
            draft = new LinkedHashMap<>(BuilderSchematic.transform(draft, "mirrorx")); centerDraft(); resetEditorFields();
        });
    }

    private EditBox field(int x, int y, int w, String hint, String initial, int length) {
        var field = new EditBox(font, x + 4, y + Glass.capTop(18), Math.max(4, w - 8), 12, Component.literal(hint));
        field.setMaxLength(length); field.setBordered(false); field.setHint(Component.literal(hint)); field.setValue(initial);
        field.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(hint)));
        return addRenderableWidget(field);
    }
    private void control(int x, int y, int width, String text, Runnable press) {
        addRenderableWidget(new Glass.Control(MenuBackdrops.screenTheme(), x, y, Math.max(8, width), 18, text, false, press));
    }
    private static int parseOr(String value, int previous) {
        try { return Math.clamp(Integer.parseInt(value), -30000000, 30000000); }
        catch (NumberFormatException ignored) { return previous; }
    }
    private void resetEditorFields() {
        cx.setValue(Integer.toString(centerX)); cy.setValue(Integer.toString(layer)); cz.setValue(Integer.toString(centerZ));
    }
    private void chooseBrush() {
        try { brush = BuilderSchematic.parseState(brushText); status = "Brush: " + brush.getBlock().getName().getString(); }
        catch (IllegalArgumentException e) { status = e.getMessage(); }
    }
    private void nextMatch() {
        String term = brushText.toLowerCase(java.util.Locale.ROOT);
        var matches = BuiltInRegistries.BLOCK.keySet().stream().filter(id -> id.toString().contains(term)
                || BuiltInRegistries.BLOCK.getValue(id).getName().getString().toLowerCase(java.util.Locale.ROOT).contains(term)).sorted().toList();
        if (matches.isEmpty()) { status = "No matching blocks"; return; }
        var id = matches.get(Math.floorMod(matchIndex++, matches.size()));
        brush = BuiltInRegistries.BLOCK.getValue(id).defaultBlockState();
        status = "Brush: " + id + " (" + (Math.floorMod(matchIndex - 1, matches.size()) + 1) + "/" + matches.size() + ")";
    }
    private void apply() {
        String title = builder.name();
        try {
            if (!path.isBlank()) title = java.nio.file.Path.of(path).getFileName().toString().replaceFirst("(?i)\\.litematic$", "");
        } catch (RuntimeException ignored) { }
        builder.edit(draft, title);
        builder.module.enabled().set("On");
        status = builder.status();
        VibeFabric.saveSettings();
    }
    private void load() {
        try {
            builder.load(path); draft = new LinkedHashMap<>(builder.design());
            centerDraft(); resetEditorFields(); pathBox.setValue(builder.file().toString()); status = builder.status();
        } catch (IOException | RuntimeException e) { status = "Load: " + e.getMessage(); }
    }
    private void save() {
        try { apply(); builder.save(path); pathBox.setValue(builder.file().toString()); status = builder.status(); }
        catch (IOException | RuntimeException e) { status = "Save: " + e.getMessage(); }
    }
    private boolean position() {
        try {
            BlockPos pos = new BlockPos(Integer.parseInt(px.getValue()), Integer.parseInt(py.getValue()), Integer.parseInt(pz.getValue()));
            apply();
            builder.position(pos);
            VibeFabric.saveSettings(); status = builder.status();
            return true;
        } catch (NumberFormatException e) { status = "Enter three integer coordinates"; return false; }
    }
    private BedDefensePreview.View view() {
        return new BedDefensePreview.View(previewX + previewW / 2.0, previewY + previewH * .53,
                Math.max(3, Math.min(previewW / (count * 1.65), previewH / (count * 1.15 + 1))) * zoom, yaw, pitch);
    }
    @Override public void extractBackground(GuiGraphicsExtractor g) {
        if (minecraft.level == null) MenuBackdrops.draw(g);
        else g.fill(0, 0, width, height, 0x7d0a111b);
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        Glass.panel(g, MenuBackdrops.screenTheme(), x, y, w, h);
        LegacyMenuFont.TITLE.draw(g, "Build Manager", x + 8, y + 7, Glass.TEXT);
        for (EditBox field : new EditBox[]{pathBox, brushBox, px, py, pz, cx, cy, cz})
            Glass.field(g, MenuBackdrops.screenTheme(), field.getX() - 4, field.getY() - Glass.capTop(18), field.getWidth() + 8, 18, field.isFocused());
        g.text(font, "World", x + 8, y + 55, Glass.TEXT, false);
        g.text(font, "Grid", x + 8, y + 99, Glass.TEXT, false);
        int half = count / 2;
        for (int z = 0; z < count; z++) for (int i = 0; i < count; i++) {
            BlockPos pos = new BlockPos(centerX + i - half, layer, centerZ + z - half);
            BlockState block = draft.get(pos);
            int xx = gridX + i * cell, yy = gridY + z * cell;
            g.fill(xx, yy, xx + cell - 1, yy + cell - 1, block == null ? 0x70455160 : color(block));
            if (i == half && z == half) g.fill(xx + 1, yy + 1, xx + cell - 2, yy + 2, 0xffffffff);
        }
        var local = new LinkedHashMap<BlockPos, BlockState>();
        int radius = half + 1;
        for (int by = -radius; by <= radius; by++) for (int bz = -radius; bz <= radius; bz++) for (int bx = -radius; bx <= radius; bx++) {
            BlockState state = draft.get(new BlockPos(centerX + bx, layer + by, centerZ + bz));
            if (state != null) local.put(new BlockPos(bx, by, bz), state);
        }
        previewBlocks = local;
        Glass.panel(g, MenuBackdrops.screenTheme(), previewX, previewY, previewW, previewH);
        BedDefensePreview.build(g, view(), previewX, previewY, previewW, previewH, local, radius);
        String info = draft.size() + " blocks · Y " + layer + " · " + brush.getBlock().getName().getString();
        g.text(font, Glass.fit(font, info, w - 18), x + 8, y + h - 44, Glass.TEXT, false);
        g.text(font, Glass.fit(font, status == null ? "" : status, w - 18), x + 8, y + h - 35, Glass.MUTED, false);
        super.extractRenderState(g);
    }
    private static int color(BlockState state) {
        var id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        return 0xff000000 | BlockPalette.natural(id, state.getMapColor(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).col);
    }
    private boolean overPreview(double mx, double my) {
        return mx >= previewX && mx < previewX + previewW && my >= previewY && my < previewY + previewH;
    }
    @Override public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        double mx = event.x(), my = event.y();
        if (mx >= gridX && mx < gridX + count * cell && my >= gridY && my < gridY + count * cell) {
            BlockPos pos = new BlockPos(centerX + (int)((mx - gridX) / cell) - count / 2, layer,
                    centerZ + (int)((my - gridY) / cell) - count / 2);
            if (event.button() == 1) draft.remove(pos);
            else if (event.button() == 3) draft.put(pos, brush);
            return true;
        }
        if (overPreview(mx, my)) {
            dragged = false;
            return true;
        }
        return super.mouseClicked(event, twice);
    }
    @Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (overPreview(event.x(), event.y())) {
            dragged = true; yaw += dx * .012; pitch = Math.clamp(pitch + dy * .009, .15, 1.45); return true;
        }
        return super.mouseDragged(event, dx, dy);
    }
    @Override public boolean mouseReleased(MouseButtonEvent event) {
        if (overPreview(event.x(), event.y()) && !dragged) {
            var pick = view().pickBuild(event.x(), event.y(), previewBlocks.keySet(), count / 2 + 1);
            if (pick != null) {
                BlockPos pos = pick.pos().offset(centerX, layer, centerZ);
                if (event.button() == 1) draft.remove(pos);
                else if (event.button() == 3) draft.put(pos.relative(pick.face()), brush);
            }
            return true;
        }
        return super.mouseReleased(event);
    }
    @Override public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (overPreview(mx, my)) { zoom = Math.clamp(zoom + dy * .12, .3, 5); return true; }
        if (mx >= gridX && mx < gridX + cell * count && my >= gridY && my < gridY + cell * count) {
            cy.setValue(Integer.toString(layer + (int)Math.signum(dy))); return true;
        }
        return super.mouseScrolled(mx, my, dx, dy);
    }
    @Override public void onClose() { minecraft.gui.setScreen(parent); }
    @Override public boolean isPauseScreen() { return false; }
}
