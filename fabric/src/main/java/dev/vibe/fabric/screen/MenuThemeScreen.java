package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Option;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class MenuThemeScreen extends Screen {
    private final Screen parent;
    private int x, y, w, h;

    MenuThemeScreen(Screen parent) {
        super(Component.literal("Themes"));
        this.parent = parent;
    }

    @Override protected void init() {
        w = Math.min(350, width - 18);
        h = Math.min(228, height - 14);
        x = (width - w) / 2;
        y = (height - h) / 2;
        var modules = VibeFabric.MODULES;
        var choices = modules.menuBackground.choices();
        int column = (w - 30) / 2;
        for (int i = 0; i < choices.size(); i++) {
            String name = choices.get(i);
            button(x + 12 + i % 2 * (column + 6), y + 34 + i / 2 * 22, column, name, modules.menuBackground.value().equals(name), () -> {
                modules.menuBackground.set(name);
                save();
            });
        }
        int row = Math.min(y + 128, y + h - 89);
        for (Option option : modules.menu.subList(1, modules.menu.size())) {
            button(x + w - column - 12, row, column, option.value(), false, () -> {
                option.adjust(1);
                save();
            });
            row += 20;
        }
        button(x + w - 84, y + h - 25, 72, "Done", true, this::onClose);
    }

    private void save() { VibeFabric.saveSettings(); rebuildWidgets(); }

    private void button(int x, int y, int w, String label, boolean primary, Runnable action) {
        addRenderableWidget(new Glass.Control(MenuBackdrops.theme(), x, y, w, 18, label, primary, action));
    }

    @Override public void extractBackground(GuiGraphicsExtractor g) { MenuBackdrops.draw(g); }

    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        Glass.panel(g, MenuBackdrops.theme(), x, y, w, h);
        Glass.text(g, font, "Themes", x + 12, y + 13, Glass.TEXT);
        int row = Math.min(y + 128, y + h - 89) + 5;
        for (Option option : VibeFabric.MODULES.menu.subList(1, VibeFabric.MODULES.menu.size())) {
            Glass.text(g, font, option.label(), x + 12, row, Glass.MUTED);
            row += 20;
        }
        super.extractRenderState(g);
    }

    @Override public void onClose() { minecraft.gui.setScreen(parent); }
}
