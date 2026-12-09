package dev.vibe.ui.menu;

import dev.vibe.features.BedDefenseLayout;
import dev.vibe.features.BedDefenseLayout.Material;
import dev.vibe.language.LanguageManager;
import dev.vibe.module.impl.world.BedDefenderModule;
import dev.vibe.ui.GuiRenderState;
import dev.vibe.ui.MenuRoundedRenderer;
import dev.vibe.ui.render.BedDefensePreview;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.BlockPos;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

/** Edits a draft; Apply promotes it to the module's active layout. */
public final class BedDefenseLayoutGui extends GuiScreen {
    private static final Material[] MATERIALS = Material.values();
    private final BedDefenderModule module;
    private final GuiScreen parent;
    private Map<BlockPos, Material> draft;
    private Map<BlockPos, Integer> flow;
    private String preset;
    private Material selected = Material.WOOL;
    private boolean mirrorX, mirrorZ, presetsOpen, savingPreset, dragging;
    private List<String> savedNames = Collections.emptyList();
    private List<String> presetNames = Collections.emptyList();
    private int firstPreset;
    private String saveError;
    private double yaw = -.57, pitch = .68, zoom = 1;
    private int dragX, dragY;
    private int left, top, panelWidth, panelHeight, innerX, innerWidth, paletteY, optionsY, previewY, previewHeight, popupWidth;
    private AccountScreenStyle.Button acrossButton, lengthButton, confirmSave;
    private MenuTextField presetName;

    public BedDefenseLayoutGui(BedDefenderModule module, GuiScreen parent) {
        this.module = module;
        this.parent = parent;
        mirrorX = module.mirrorHorizontally.isEnabled();
        mirrorZ = module.mirrorVertically.isEnabled();
        load(module.activePreset());
    }

    @Override public void initGui() {
        Keyboard.enableRepeatEvents(true);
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
        buttonList.clear();
        option(1, 0, compactOptions() ? "Load" : "Load preset", false);
        option(6, 1, compactOptions() ? "Save" : "Save preset", false);
        acrossButton = option(2, 2, "Mirror sides", mirrorX);
        lengthButton = option(3, 3, "Mirror ends", mirrorZ);
        button(4, innerX + innerWidth - 130, top + panelHeight - 28, 62, 20, "Cancel", false);
        button(5, innerX + innerWidth - 62, top + panelHeight - 28, 62, 20, "Apply", true);
        String text = presetName == null ? "" : presetName.getText();
        presetName = new MenuTextField(0, fontRendererObj, innerX + 9, previewY + 25, popupWidth - 18, 19);
        presetName.setMaxStringLength(32);
        presetName.setText(text);
        presetName.setFocused(savingPreset);
        firstPreset = Math.min(firstPreset, presetNames.size() - visiblePresets());
        confirmSave = new AccountScreenStyle.Button(7, innerX + popupWidth - 62, previewY + 50,
                53, 19, "Save", "", true, false);
    }

    private AccountScreenStyle.Button option(int id, int index, String label, boolean primary) {
        int x = innerX + optionOffset(index);
        int end = innerX + optionOffset(index + 1) - 4;
        return button(id, x, optionsY, end - x, 20, label, primary);
    }

    private boolean compactOptions() { return innerWidth < 315; }

    private int optionOffset(int index) {
        int width = innerWidth + 4;
        if (!compactOptions()) return index * width / 4;
        int presetWidth = width / 5;
        return index <= 2 ? index * presetWidth : 2 * presetWidth + (index - 2) * (width - 2 * presetWidth) / 2;
    }

    private AccountScreenStyle.Button button(int id, int x, int y, int width, int height, String label, boolean primary) {
        AccountScreenStyle.Button button = new AccountScreenStyle.Button(id, x, y, width, height, label, "", primary, false);
        buttonList.add(button);
        return button;
    }

    @Override public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        GuiRenderState.prepare(false);
        MenuGlass.beginLavalamp(this, width, height);
        try {
            AccountScreenStyle.window(left, top, panelWidth, panelHeight);
            String title = LanguageManager.translate("Bed defense layout");
            AccountScreenStyle.depthTitle(MenuFont.TITLE.fit(title, innerWidth), innerX, top + 9);
            drawPalette(mouseX, mouseY);
            AccountScreenStyle.panel(innerX, previewY, innerWidth, previewHeight, AccountScreenStyle.BACKGROUND, AccountScreenStyle.BORDER);
            BedDefensePreview.View view = view();
            BlockPos hover = !presetsOpen && !savingPreset && !dragging && overPreview(mouseX, mouseY)
                    ? destination(view.pick(mouseX, mouseY, draft)) : null;
            Map<BlockPos, Material> ghost = Collections.emptyMap();
            if (hover != null) {
                ghost = new LinkedHashMap<>();
                BedDefenseLayout.edit(ghost, hover, selected, mirrorX, mirrorZ);
            }
            BedDefensePreview.editor(mc, view, innerX + 2, previewY + 2, innerWidth - 4,
                    Math.max(0, previewHeight - 16), draft, flow, ghost);
            String shortcut = LanguageManager.translate("Right click place · Left click remove · Drag rotate");
            MenuFont.SMALL.centered(MenuFont.SMALL.fit(shortcut, innerWidth - 12), innerX,
                    previewY + previewHeight - 13, innerWidth, 11, AccountScreenStyle.TEXT);
            MenuFont.SMALL.middle(LanguageManager.format("%d blocks", draft.size()), innerX + 2, top + panelHeight - 28, 20, AccountScreenStyle.TEXT);
            super.drawScreen(mouseX, mouseY, partialTicks);
            if (presetsOpen) drawPresets(mouseX, mouseY);
            if (savingPreset) drawSavePreset(mouseX, mouseY);
        } finally {
            MenuGlass.end();
        }
    }

    private void drawPalette(int mouseX, int mouseY) {
        for (int i = 0; i < MATERIALS.length; i++) {
            int x = paletteStart(i);
            int cellWidth = paletteStart(i + 1) - x - 4;
            Material material = MATERIALS[i];
            boolean hovered = mouseX >= x && mouseX < x + cellWidth && mouseY >= paletteY && mouseY < paletteY + 31;
            AccountScreenStyle.panel(x, paletteY, cellWidth, 31, material == selected || hovered ? AccountScreenStyle.HOVER : AccountScreenStyle.SURFACE,
                    material == selected ? AccountScreenStyle.ACCENT : AccountScreenStyle.BORDER);
            BedDefensePreview.icon(mc, material, x + (cellWidth - 16) / 2, paletteY + 1);
            String label = MenuFont.SMALL.fit(LanguageManager.translate(material.label), cellWidth - 2);
            MenuFont.SMALL.centered(label, x, paletteY + 18, cellWidth, 10, AccountScreenStyle.TEXT);
        }
    }

    private int paletteStart(int index) { return innerX + index * (innerWidth + 4) / MATERIALS.length; }

    private void drawPresets(int mouseX, int mouseY) {
        int rows = visiblePresets();
        AccountScreenStyle.panel(innerX, previewY, popupWidth, rows * 17 + 6,
                AccountScreenStyle.BACKGROUND, AccountScreenStyle.ACCENT);
        for (int row = 0; row < rows; row++) {
            int entryY = previewY + 3 + row * 17;
            int index = firstPreset + row;
            String name = presetNames.get(index);
            boolean saved = index < savedNames.size();
            boolean hovered = mouseX >= innerX && mouseX < innerX + popupWidth && mouseY >= entryY && mouseY < entryY + 17;
            if (hovered || !saved && name.equals(preset)) MenuRoundedRenderer.rect(
                    innerX + 4, entryY, popupWidth - 9, 16, 5, AccountScreenStyle.HOVER);
            String label = saved ? name : LanguageManager.translate(name);
            int labelWidth = popupWidth - (saved ? 60 : 22);
            MenuFont.SMALL.middle(MenuFont.SMALL.fit(label, labelWidth), innerX + 9, entryY, 16, AccountScreenStyle.TEXT);
            if (saved) MenuFont.SMALL.middle(LanguageManager.translate("Saved"), innerX + popupWidth - 43,
                    entryY, 16, AccountScreenStyle.MUTED);
        }
        int remaining = presetNames.size() - rows;
        if (remaining > 0) {
            int track = rows * 17, thumb = Math.max(6, track * rows / presetNames.size());
            MenuRoundedRenderer.rect(innerX + popupWidth - 4, previewY + 3 + firstPreset * (track - thumb) / remaining,
                    2, thumb, 1, AccountScreenStyle.ACCENT);
        }
    }

    private void drawSavePreset(int mouseX, int mouseY) {
        AccountScreenStyle.panel(innerX, previewY, popupWidth, 76, AccountScreenStyle.BACKGROUND, AccountScreenStyle.ACCENT);
        String title = saveError == null ? "Preset name" : saveError;
        AccountScreenStyle.text(title, innerX + 9, previewY + 9,
                saveError == null ? AccountScreenStyle.TEXT : AccountScreenStyle.ERROR);
        MenuRoundedRenderer.rect(innerX + 6, previewY + 24, popupWidth - 12, 21, 5, AccountScreenStyle.SURFACE);
        presetName.drawTextBox();
        confirmSave.drawButton(mc, mouseX, mouseY);
    }

    private int visiblePresets() {
        return Math.min(presetNames.size(), Math.max(1, (previewHeight - 19) / 17));
    }

    private void openPresets() {
        savedNames = module.savedPresetNames();
        presetNames = new ArrayList<>(savedNames);
        presetNames.addAll(BedDefenseLayout.PRESETS);
        firstPreset = 0;
        presetsOpen = true;
    }

    private void savePreset() {
        String name = presetName.getText().trim();
        if (name.isEmpty()) saveError = "Enter a preset name";
        else if (!module.savePreset(name, draft)) saveError = "Preset limit reached";
        else savingPreset = false;
    }

    @Override protected void actionPerformed(GuiButton button) {
        switch (button.id) {
            case 1: openPresets(); break;
            case 6:
                savingPreset = true;
                saveError = null;
                presetName.setText("");
                presetName.setFocused(true);
                break;
            case 2:
                mirrorX = !mirrorX;
                acrossButton.setPrimary(mirrorX);
                break;
            case 3:
                mirrorZ = !mirrorZ;
                lengthButton.setPrimary(mirrorZ);
                break;
            case 4: mc.displayGuiScreen(parent); break;
            case 5:
                module.applyLayout(preset, draft);
                module.mirrorHorizontally.setEnabled(mirrorX);
                module.mirrorVertically.setEnabled(mirrorZ);
                mc.displayGuiScreen(parent);
                break;
            default: break;
        }
    }

    @Override protected void mouseClicked(int x, int y, int button) throws IOException {
        if (savingPreset) {
            if (button == 0) {
                if (confirmSave.mousePressed(mc, x, y)) savePreset();
                else if (x >= innerX && x < innerX + popupWidth && y >= previewY && y < previewY + 76) {
                    presetName.mouseClicked(x, y, button);
                } else savingPreset = false;
            }
            return;
        }
        if (presetsOpen) {
            if (button != 0) return;
            int row = (y - previewY - 3) / 17;
            if (x >= innerX && x < innerX + popupWidth && y >= previewY + 3 && row < visiblePresets()) {
                int index = firstPreset + row;
                String name = presetNames.get(index);
                if (index < savedNames.size()) {
                    draft = module.readSavedPreset(name);
                    preset = BedDefenseLayout.CUSTOM;
                    flow = BedDefenseLayout.waterFlow(draft);
                } else load(name);
            }
            presetsOpen = false;
            return;
        }
        if (button == 0 && y >= paletteY && y < paletteY + 31) {
            for (int i = 0; i < MATERIALS.length; i++) if (x >= paletteStart(i) && x < paletteStart(i + 1) - 4) {
                selected = MATERIALS[i];
                return;
            }
        }
        if (overPreview(x, y) && (button == 0 || button == 1)) {
            MovingObjectPosition hit = view().pick(x, y, draft);
            if (button == 1) {
                BlockPos destination = destination(hit);
                if (destination != null) edit(destination, selected);
            } else if (hit != null && draft.containsKey(hit.getBlockPos())) {
                edit(hit.getBlockPos(), null);
            } else {
                dragging = true;
                dragX = x;
                dragY = y;
            }
            return;
        }
        super.mouseClicked(x, y, button);
    }

    @Override protected void mouseClickMove(int x, int y, int button, long time) {
        if (!dragging || button != 0) return;
        yaw += (x - dragX) * .014;
        pitch = MathHelper.clamp_double(pitch + (y - dragY) * .012, .24, 1.43);
        dragX = x;
        dragY = y;
    }

    @Override protected void mouseReleased(int x, int y, int button) {
        if (button == 0) dragging = false;
        super.mouseReleased(x, y, button);
    }

    @Override public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0 || savingPreset) return;
        int x = Mouse.getEventX() * width / mc.displayWidth, y = height - Mouse.getEventY() * height / mc.displayHeight - 1;
        if (presetsOpen) {
            if (x >= innerX && x < innerX + popupWidth && y >= previewY && y < previewY + visiblePresets() * 17 + 6) {
                firstPreset = MathHelper.clamp_int(firstPreset - Integer.signum(wheel), 0, presetNames.size() - visiblePresets());
            }
            return;
        }
        if (overPreview(x, y)) zoom = MathHelper.clamp_double(zoom + Math.signum(wheel) * .1, .7, 2.4);
    }

    @Override protected void keyTyped(char character, int key) {
        if (savingPreset) {
            if (key == Keyboard.KEY_ESCAPE) savingPreset = false;
            else if (key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER) savePreset();
            else {
                presetName.textboxKeyTyped(character, key);
                saveError = null;
            }
            return;
        }
        if (key == Keyboard.KEY_ESCAPE) {
            if (presetsOpen) presetsOpen = false;
            else mc.displayGuiScreen(parent);
        }
    }

    @Override public void updateScreen() {
        if (savingPreset) presetName.updateCursorCounter();
    }

    @Override public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
    }

    private BedDefensePreview.View view() {
        return new BedDefensePreview.View(innerX + innerWidth * .5, previewY + (previewHeight - 14) * .56,
                Math.min(innerWidth / 11.5, (previewHeight - 16) / 8.5) * zoom, yaw, pitch);
    }

    private boolean overPreview(int x, int y) {
        return x >= innerX && x < innerX + innerWidth && y >= previewY && y < previewY + previewHeight - 14;
    }

    private BlockPos destination(MovingObjectPosition hit) {
        if (hit == null) return null;
        BlockPos cell = hit.getBlockPos().offset(hit.sideHit);
        return BedDefenseLayout.editable(cell) && !draft.containsKey(cell) ? cell : null;
    }

    private void load(String name) {
        preset = name;
        draft = module.readLayout(name);
        flow = BedDefenseLayout.waterFlow(draft);
    }

    private void edit(BlockPos cell, Material material) {
        BedDefenseLayout.edit(draft, cell, material, mirrorX, mirrorZ);
        preset = BedDefenseLayout.CUSTOM;
        flow = BedDefenseLayout.waterFlow(draft);
    }
}
