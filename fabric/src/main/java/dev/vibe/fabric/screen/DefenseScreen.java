package dev.vibe.fabric.screen;

import dev.vibe.fabric.module.BedDefenseLayout;
import dev.vibe.fabric.module.BedDefenseLayout.Material;
import dev.vibe.fabric.module.BedModules;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.BlockPos;

public final class DefenseScreen extends ToolScreen {
    private final BedModules module;
    private Map<BlockPos, Material> cells;
    private String preset, name = "", status = "";
    private int layer;
    private Material brush = Material.WOOL;
    private int size;

    public DefenseScreen(Screen parent, BedModules module) {
        super(parent, "Bed Defender");
        this.module = module;
        preset = module.activePreset();
        cells = new LinkedHashMap<>(module.readLayout(preset));
    }

    private void cycle() {
        var names = new ArrayList<>(BedDefenseLayout.PRESETS);
        names.add(BedDefenseLayout.CUSTOM);
        for (String saved : module.savedPresetNames()) names.add("* " + saved);
        preset = names.get((names.indexOf(preset) + 1) % names.size());
        cells = new LinkedHashMap<>(preset.startsWith("* ") ? module.readSavedPreset(preset.substring(2)) : module.readLayout(preset));
        rebuildWidgets();
    }

    @Override protected void build() {
        size = Math.min((h - 46) / 8, (w - 169) / 7);
        int right = x + w - 152, top = y + 34;
        button(right, top, 140, preset, true, this::cycle);
        button(right, top + 21, 140, "Layer " + (layer + 1) + " / 4", false, () -> {
            layer = (layer + 1) % 4;
            rebuildWidgets();
        });
        button(right, top + 42, 140, "Block  " + brush.label, false, () -> {
            brush = Material.values()[(brush.ordinal() + 1) % Material.values().length];
            rebuildWidgets();
        });
        button(right, top + 63, 68, "Mirror X", module.mirrorX.on(), () -> { module.mirrorX.adjust(1); rebuildWidgets(); });
        button(right + 72, top + 63, 68, "Mirror Z", module.mirrorZ.on(), () -> { module.mirrorZ.adjust(1); rebuildWidgets(); });
        input(right, top + 85, 140, "Preset name", name, 32).setResponder(value -> name = value);
        button(right, top + 107, 68, "Save", false, () -> {
            status = module.savePreset(name, cells) ? "Saved" : "Name required or full";
        });
        button(right + 72, top + 107, 68, "Clear", false, () -> {
            cells.clear(); preset = BedDefenseLayout.CUSTOM; rebuildWidgets();
        });
        button(right, top + 129, 140, "Apply layout", true, () -> {
            module.applyLayout(preset.startsWith("* ") ? BedDefenseLayout.CUSTOM : preset, cells);
            onClose();
        });
    }

    @Override protected void decorate(GuiGraphicsExtractor g) {
        var water = BedDefenseLayout.waterFlow(cells);
        for (int i = 0; i < 7; i++) for (int j = 0; j < 8; j++) {
            var cell = new BlockPos(i - 3, layer, j - 3);
            int color = BedDefenseLayout.bed(cell) ? 0xffc6344d : cells.containsKey(cell)
                    ? 0xff000000 | cells.get(cell).tint : water.containsKey(cell) ? 0x904faef9 : 0x502e405c;
            Glass.round(g, x + 10 + i * size, y + 34 + j * size, size - 1, size - 1, 2, color);
        }
        Glass.text(g, status.isEmpty() ? "Right click to erase" : status, x + w - 150, y + 186, Glass.TEXT);
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        int i = (int)Math.floor((event.x() - x - 10) / size), j = (int)Math.floor((event.y() - y - 34) / size);
        var cell = new BlockPos(i - 3, layer, j - 3);
        if (!BedDefenseLayout.editable(cell)) return super.mouseClicked(event, twice);
        BedDefenseLayout.edit(cells, cell, event.button() == 1 ? null : brush, module.mirrorX.on(), module.mirrorZ.on());
        preset = BedDefenseLayout.CUSTOM;
        rebuildWidgets();
        return true;
    }
}
