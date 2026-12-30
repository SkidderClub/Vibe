package dev.vibe.extension.custommodels;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.screen.Glass;
import dev.vibe.fabric.screen.ToolScreen;
import dev.vibe.model.ModelKind;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/** Picks the models. Files on disk come first, followed by those Sketchfab can deliver. */
final class ModelsScreen extends ToolScreen {
    private final FabricModels models;
    private ModelKind kind = ModelKind.SWORDS;
    private List<String> names = List.of();
    private long nextLook;

    ModelsScreen(Screen parent, FabricModels models) {
        super(parent, "Custom Models");
        this.models = models;
    }

    @Override protected void build() {
        var settings = models.settings;
        int tab = (w - 93) / 2;
        action(x + 12, y + 34, tab, "Swords", kind == ModelKind.SWORDS, () -> category(ModelKind.SWORDS));
        action(x + 17 + tab, y + 34, tab, "Players", kind == ModelKind.PLAYERS, () -> category(ModelKind.PLAYERS));
        action(x + w - 65, y + 34, 53, "Reload", false, () -> {
            models.reload();
            rebuildWidgets();
        });
        names = models.manager.choices(kind);
        scroll = Math.clamp(scroll, 0, Math.max(0, names.size() - capacity()));
        var chosen = settings.selection(kind);
        int row = y + 60;
        for (String name : names.stream().skip(scroll).limit(capacity()).toList()) {
            action(x + 12, row, w - 24, name, settings.shows(kind) && chosen.is(name), () -> {
                settings.refresh();
                chosen.setValue(name);
                settings.module.enabled().set("On");
                settings.enable(kind, true);
                VibeFabric.saveSettings();
                rebuildWidgets();
            });
            row += 20;
        }
        action(x + 12, y + h - 46, 80, "Use vanilla", false, () -> {
            settings.enable(kind, false);
            VibeFabric.saveSettings();
            rebuildWidgets();
        });
        action(x + 99, y + h - 46, 80, "Open folder", false, () -> models.openFolder(kind));
        if (settings.weapons != null) action(x + 186, y + h - 46, 100, "Slots inventory", false,
                () -> minecraft.gui.setScreen(settings.weapons.openInventory(this)));
    }

    private void category(ModelKind next) {
        kind = next;
        scroll = 0;
        rebuildWidgets();
    }

    /** Files dropped into the folder appear while the list is open. */
    @Override public void tick() {
        super.tick();
        if (System.nanoTime() < nextLook) return;
        nextLook = System.nanoTime() + 1_000_000_000L;
        if (!models.manager.choices(kind).equals(names)) rebuildWidgets();
    }

    @Override protected void decorate(GuiGraphicsExtractor graphics) {
        String name = models.settings.selection(kind).getValue();
        String status = models.settings.shows(kind) ? name + ": " + models.manager.status(kind, name)
                : models.manager.localModels(kind).isEmpty() ? "Add a GLB, glTF, OBJ or ZIP file to this folder." : "Vanilla";
        graphics.text(font, Glass.fit(font, status, w - 24), x + 12, y + h - 18, Glass.MUTED, false);
    }

    private int capacity() { return Math.max(1, (h - 110) / 20); }

    @Override public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        wheel(names.size(), capacity(), dy);
        return true;
    }
}
