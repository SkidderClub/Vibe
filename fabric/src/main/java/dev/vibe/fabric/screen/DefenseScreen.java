package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.BedDefenseLayout;
import dev.vibe.fabric.module.BedDefenseLayout.Material;
import dev.vibe.fabric.module.BedModules;
import dev.vibe.fabric.render.BedDefensePreview;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/** The Legacy layout manager. All edits stay in the draft until Apply. */
public final class DefenseScreen extends Screen {
    private static final Material[] MATERIALS = Material.values();
    private static final String HINT = "Right click to place, left click to remove, drag to rotate";
    private final Screen parent;
    private final BedModules module;
    private Map<BlockPos, Material> draft;
    private Map<BlockPos, Integer> flow;
    private Material brush = Material.WOOL;
    private String preset, name = "", saveError;
    private boolean mirrorX, mirrorZ, presetsOpen, saving, dragging;
    private int firstPreset;
    private List<String> savedNames = List.of();
    private List<String> presetNames = List.of();
    private double yaw = -.57, pitch = .68, zoom = 1;
    private int left, top, panelWidth, panelHeight, innerX, innerWidth, paletteY, optionsY, previewY, previewHeight, popupWidth;
    private EditBox nameBox;

    public DefenseScreen(Screen parent, BedModules module) {
        super(Component.literal("Bed defense layout"));
        this.parent = parent;
        this.module = module;
        mirrorX = module.mirrorX.on();
        mirrorZ = module.mirrorZ.on();
        load(module.activePreset());
    }

    @Override protected void init() {
        panelWidth = Math.min(640, width - 18);
        panelHeight = Math.min(480, height - 18);
        left = (width - panelWidth) / 2;
        top = (height - panelHeight) / 2;
        innerX = left + 10;
        innerWidth = panelWidth - 20;
        paletteY = top + 32;
        optionsY = paletteY + 36;
        previewY = optionsY + 25;
        previewHeight = panelHeight - (previewY - top) - 33;
        popupWidth = Math.min(205, innerWidth);
        option(0, innerWidth < 315 ? "Load" : "Load preset", false, this::openPresets);
        option(1, innerWidth < 315 ? "Save" : "Save preset", false, () -> {
            presetsOpen = false;
            saving = true;
            saveError = null;
            name = "";
            rebuildWidgets();
        });
        option(2, "Mirror sides", mirrorX, () -> { mirrorX = !mirrorX; rebuildWidgets(); });
        option(3, "Mirror ends", mirrorZ, () -> { mirrorZ = !mirrorZ; rebuildWidgets(); });
        int right = innerX + innerWidth, bottom = top + panelHeight - 28;
        control(right - 130, bottom, 62, "Cancel", false, this::onClose);
        control(right - 62, bottom, 62, "Apply", true, this::apply);
        if (saving) {
            nameBox = new EditBox(font, innerX + 10, previewY + 31, popupWidth - 20, 12, Component.literal("Preset name"));
            nameBox.setMaxLength(32);
            nameBox.setBordered(false);
            nameBox.setValue(name);
            nameBox.setResponder(value -> { name = value; saveError = null; });
            addRenderableWidget(nameBox);
            control(innerX + popupWidth - 62, previewY + 50, 53, "Save", true, this::savePreset).active = true;
            setInitialFocus(nameBox);
        }
    }

    private void option(int index, String label, boolean primary, Runnable press) {
        int start = optionOffset(index);
        control(innerX + start, optionsY, optionOffset(index + 1) - start - 4, label, primary, press);
    }

    private int optionOffset(int index) {
        int span = innerWidth + 4;
        if (innerWidth >= 315) return index * span / 4;
        int presetWidth = span / 5;
        return index <= 2 ? index * presetWidth : 2 * presetWidth + (index - 2) * (span - 2 * presetWidth) / 2;
    }

    private Glass.Control control(int x, int y, int width, String label, boolean primary, Runnable press) {
        var control = addRenderableWidget(new Glass.Control(MenuBackdrops.screenTheme(), x, y, width, 20, label, primary, press));
        control.active = !presetsOpen && !saving;
        return control;
    }

    @Override public void extractBackground(GuiGraphicsExtractor graphics) {
        if (minecraft.level == null) MenuBackdrops.draw(graphics);
        else graphics.fill(0, 0, width, height, 0x7d0a111b);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
        Glass.panel(graphics, MenuBackdrops.screenTheme(), left, top, panelWidth, panelHeight);
        LegacyMenuFont.TITLE.draw(graphics, getTitle().getString(), innerX, top + 9, Glass.TEXT);
        int mouseX = graphics.mouseX(), mouseY = graphics.mouseY();
        drawPalette(graphics, mouseX, mouseY);
        Glass.panel(graphics, MenuBackdrops.screenTheme(), innerX, previewY, innerWidth, previewHeight);
        var view = view();
        BlockPos hover = !presetsOpen && !saving && !dragging && overPreview(mouseX, mouseY)
                ? destination(view.pick(mouseX, mouseY, draft)) : null;
        Map<BlockPos, Material> ghost = new LinkedHashMap<>();
        if (hover != null) BedDefenseLayout.edit(ghost, hover, brush, mirrorX, mirrorZ);
        BedDefensePreview.render(graphics, view, innerX + 2, previewY + 2, innerWidth - 4,
                Math.max(0, previewHeight - 16), draft, flow, ghost);
        var hint = Glass.fit(font, HINT, innerWidth - 12);
        graphics.text(font, hint, innerX + (innerWidth - font.width(hint)) / 2, previewY + previewHeight - 12, Glass.TEXT, false);
        Glass.text(graphics, draft.size() + " blocks", innerX + 2, top + panelHeight - 23, Glass.TEXT);
        if (presetsOpen) drawPresets(graphics, mouseX, mouseY);
        if (saving) {
            Glass.panel(graphics, MenuBackdrops.screenTheme(), innerX, previewY, popupWidth, 76);
            Glass.text(graphics, saveError == null ? "Preset name" : saveError, innerX + 9, previewY + 9,
                    saveError == null ? Glass.TEXT : 0xffff848b);
            Glass.field(graphics, MenuBackdrops.screenTheme(), innerX + 6, previewY + 24, popupWidth - 12, 21, nameBox.isFocused());
        }
        super.extractRenderState(graphics);
    }

    private void drawPalette(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        for (int i = 0; i < MATERIALS.length; i++) {
            int x = paletteStart(i), w = paletteStart(i + 1) - x - 4;
            var material = MATERIALS[i];
            boolean hovered = mouseX >= x && mouseX < x + w && mouseY >= paletteY && mouseY < paletteY + 31;
            Glass.surface(graphics, x, paletteY, w, 31, MenuBackdrops.accent(), material == brush, hovered ? 1 : 0);
            BedDefensePreview.icon(graphics, material, x + (w - 16) / 2, paletteY + 1);
            var label = Glass.fit(font, material.label, w - 2);
            graphics.text(font, label, x + (w - font.width(label)) / 2, paletteY + 19, Glass.TEXT, false);
        }
    }

    private int paletteStart(int index) { return innerX + index * (innerWidth + 4) / MATERIALS.length; }

    private void openPresets() {
        savedNames = module.savedPresetNames();
        presetNames = new ArrayList<>(savedNames);
        presetNames.addAll(BedDefenseLayout.PRESETS);
        firstPreset = 0;
        presetsOpen = true;
        rebuildWidgets();
    }

    private void drawPresets(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        int count = visiblePresets();
        Glass.panel(graphics, MenuBackdrops.screenTheme(), innerX, previewY, popupWidth, count * 17 + 6);
        for (int row = 0; row < count; row++) {
            int index = firstPreset + row, y = previewY + 3 + row * 17;
            String label = presetNames.get(index);
            boolean saved = index < savedNames.size();
            if (mouseX >= innerX && mouseX < innerX + popupWidth && mouseY >= y && mouseY < y + 17
                    || !saved && label.equals(preset))
                Glass.round(graphics, innerX + 4, y, popupWidth - 9, 16, 5, 0x7471a5d5);
            graphics.text(font, Glass.fit(font, label, popupWidth - (saved ? 60 : 22)), innerX + 9, y + 4, Glass.TEXT, false);
            if (saved) Glass.text(graphics, "Saved", innerX + popupWidth - 43, y + 4, Glass.MUTED);
        }
        int remaining = presetNames.size() - count;
        if (remaining > 0) {
            int track = count * 17, thumb = Math.max(6, track * count / presetNames.size());
            Glass.round(graphics, innerX + popupWidth - 4, previewY + 3 + firstPreset * (track - thumb) / remaining,
                    2, thumb, 1, MenuBackdrops.accent());
        }
    }

    private int visiblePresets() { return Math.min(presetNames.size(), Math.max(1, (previewHeight - 19) / 17)); }

    private void savePreset() {
        if (name.isBlank()) saveError = "Enter a preset name";
        else if (!module.savePreset(name, draft)) saveError = "Preset limit reached";
        else {
            VibeFabric.saveSettings();
            dismissPopup();
        }
    }

    private void dismissPopup() {
        saving = presetsOpen = false;
        rebuildWidgets();
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        double x = event.x(), y = event.y();
        if (saving) {
            if (event.isLeftMouse() && (x < innerX || x >= innerX + popupWidth || y < previewY || y >= previewY + 76))
                dismissPopup();
            else super.mouseClicked(event, twice);
            return true;
        }
        if (presetsOpen) {
            if (!event.isLeftMouse()) return true;
            int row = (int)Math.floor((y - previewY - 3) / 17);
            if (x >= innerX && x < innerX + popupWidth && row >= 0 && row < visiblePresets()) {
                int index = firstPreset + row;
                String picked = presetNames.get(index);
                if (index < savedNames.size()) setDraft(BedDefenseLayout.CUSTOM, module.readSavedPreset(picked));
                else load(picked);
            }
            dismissPopup();
            return true;
        }
        if (event.isLeftMouse() && y >= paletteY && y < paletteY + 31) {
            for (int i = 0; i < MATERIALS.length; i++) if (x >= paletteStart(i) && x < paletteStart(i + 1) - 4) {
                brush = MATERIALS[i];
                return true;
            }
        }
        if (overPreview(x, y) && (event.isLeftMouse() || event.isRightMouse())) {
            var hit = view().pick(x, y, draft);
            if (event.isRightMouse()) {
                var cell = destination(hit);
                if (cell != null) edit(cell, brush);
            } else if (hit != null && draft.containsKey(hit.pos())) edit(hit.pos(), null);
            else dragging = true;
            return true;
        }
        return super.mouseClicked(event, twice);
    }

    @Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (!dragging || !event.isLeftMouse()) return super.mouseDragged(event, dx, dy);
        yaw += dx * .014;
        pitch = Math.clamp(pitch + dy * .012, .24, 1.43);
        return true;
    }

    @Override public boolean mouseReleased(MouseButtonEvent event) {
        if (event.isLeftMouse() && dragging) { dragging = false; return true; }
        return super.mouseReleased(event);
    }

    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (saving) return true;
        if (presetsOpen) {
            if (x >= innerX && x < innerX + popupWidth && y >= previewY && y < previewY + visiblePresets() * 17 + 6)
                firstPreset = Math.clamp(firstPreset - (int)Math.signum(dy), 0, presetNames.size() - visiblePresets());
            return true;
        }
        if (!overPreview(x, y)) return false;
        zoom = Math.clamp(zoom + Math.signum(dy) * .1, .7, 2.4);
        return true;
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (event.key() == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE && (saving || presetsOpen)) {
            dismissPopup();
            return true;
        }
        if (saving && event.isConfirmation()) { savePreset(); return true; }
        return super.keyPressed(event);
    }

    @Override public void onClose() { minecraft.gui.setScreen(parent); }
    @Override public boolean isPauseScreen() { return false; }

    private void apply() {
        module.applyLayout(preset, draft);
        module.mirrorX.set(mirrorX ? "On" : "Off");
        module.mirrorZ.set(mirrorZ ? "On" : "Off");
        VibeFabric.saveSettings();
        onClose();
    }

    private BedDefensePreview.View view() {
        return new BedDefensePreview.View(innerX + innerWidth * .5, previewY + (previewHeight - 14) * .56,
                Math.max(1, Math.min(innerWidth / 11.5, (previewHeight - 16) / 8.5)) * zoom, yaw, pitch);
    }

    private boolean overPreview(double x, double y) {
        return x >= innerX && x < innerX + innerWidth && y >= previewY && y < previewY + previewHeight - 14;
    }

    private BlockPos destination(BedDefensePreview.Pick hit) {
        if (hit == null) return null;
        var pos = hit.pos().relative(hit.face());
        return BedDefenseLayout.editable(pos) && !draft.containsKey(pos) ? pos : null;
    }

    private void load(String name) { setDraft(name, module.readLayout(name)); }

    private void setDraft(String name, Map<BlockPos, Material> layout) {
        preset = name;
        draft = new LinkedHashMap<>(layout);
        flow = BedDefenseLayout.waterFlow(draft);
    }

    private void edit(BlockPos pos, Material material) {
        BedDefenseLayout.edit(draft, pos, material, mirrorX, mirrorZ);
        preset = BedDefenseLayout.CUSTOM;
        flow = BedDefenseLayout.waterFlow(draft);
    }
}
