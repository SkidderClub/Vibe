package dev.vibe.fabric.screen;

import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

public final class ClickGui extends Screen {
    private final Screen parent;
    private final Modules modules = VibeFabric.MODULES;
    private final List<Glass.Control> dynamic = new ArrayList<>();
    private Glass.Theme theme;
    private String category = "Visual", query = "";
    private Module selected;
    private EditBox search;
    private int x, y, w, h, listX, listWidth, listTop, settingsX, settingsWidth;
    private boolean sideCategories;

    public ClickGui(Screen parent) {
        super(Component.literal("Vibe ClickGUI"));
        this.parent = parent;
    }

    @Override protected void init() {
        theme = Glass.Theme.from(modules.theme.value());
        w = Math.min(550, width - 20);
        h = Math.min(340, height - 20);
        x = (width - w) / 2;
        y = (height - h) / 2;
        sideCategories = theme == Glass.Theme.SKEET;
        listX = x + (sideCategories ? 82 : 10);
        listWidth = Math.max(83, (w - (sideCategories ? 72 : 0)) / 3);
        listTop = y + (sideCategories ? 38 : 62);
        settingsX = listX + listWidth + 8;
        settingsWidth = x + w - 10 - settingsX;
        control(x + w - 32, y + 8, 23, "×", false, this::onClose);
        search = new EditBox(font, x + 17, y + 14, searchWidth() - 14, 11, Component.literal("Search modules"));
        search.setBordered(false);
        search.setHint(Glass.label("Search modules"));
        search.setMaxLength(60);
        search.setValue(query);
        search.setResponder(value -> { query = value; refresh(); });
        addRenderableWidget(search);
        control(x + w - 139, y + 8, 100, modules.theme.value(), false, () -> {
            modules.theme.adjust(1);
            VibeFabric.saveSettings();
            rebuildWidgets();
        });
        refresh();
    }

    private int searchWidth() { return Math.min(150, w / 2 - 15); }

    private void refresh() {
        for (Glass.Control widget : dynamic) removeWidget(widget);
        dynamic.clear();
        int count = Modules.CATEGORIES.size();
        for (int index = 0; index < count; index++) {
            String name = Modules.CATEGORIES.get(index);
            int left = sideCategories ? x + 10 : x + 9 + index * (w - 18) / count;
            int right = sideCategories ? x + 74 : x + 9 + (index + 1) * (w - 18) / count;
            int top = y + (sideCategories ? 37 + index * 21 : 34);
            addDynamic(left, top, right - left - 2, name, category.equals(name) && query.isBlank(), () -> {
                category = name;
                if (!query.isEmpty()) {
                    query = "";
                    rebuildWidgets();
                } else refresh();
            });
        }
        List<Module> visible = visibleModules();
        if (!visible.contains(selected)) selected = visible.isEmpty() ? null : visible.getFirst();
        for (int row = 0; row < visible.size(); row++) {
            Module module = visible.get(row);
            String label = (module.active() ? "●  " : "") + module.name();
            addDynamic(listX, listTop + 23 * row, listWidth - 3, label, selected == module, () -> {
                selected = module;
                refresh();
            });
        }
        if (selected == null) return;
        int line = listTop + 34;
        if (selected.enabled() != null) {
            option(selected.enabled(), line);
            line += 22;
        }
        for (Option option : selected.options()) {
            option(option, line);
            line += 22;
        }
    }

    private List<Module> visibleModules() {
        String term = query.strip().toLowerCase(Locale.ROOT);
        if (term.isEmpty()) return modules.all.stream().filter(module -> module.category().equals(category)).toList();
        return modules.all.stream().filter(module -> module.name().toLowerCase(Locale.ROOT).contains(term)
                || module.options().stream().anyMatch(option -> option.label().toLowerCase(Locale.ROOT).contains(term))).toList();
    }

    private void option(Option option, int y) {
        int valueWidth = Math.min(108, (settingsWidth - 7) * 55 / 100);
        int right = settingsX + settingsWidth - valueWidth;
        if (option.numeric()) {
            addDynamic(right, y, 20, "−", false, () -> change(option, -1));
            addDynamic(right + valueWidth - 20, y, 20, "+", false, () -> change(option, 1));
        } else {
            addDynamic(right, y, valueWidth, option.value(), option.on(), () -> change(option, 1));
        }
    }

    private void change(Option option, int direction) {
        option.adjust(direction);
        VibeFabric.saveSettings();
        if (option == modules.theme) rebuildWidgets(); else refresh();
    }

    private Glass.Control control(int x, int y, int width, String label, boolean emphasis, Runnable action) {
        return addRenderableWidget(new Glass.Control(theme, x, y, width, 19, label, emphasis, action));
    }

    private void addDynamic(int x, int y, int width, String label, boolean emphasis, Runnable action) {
        dynamic.add(control(x, y, width, label, emphasis, action));
    }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
        Glass.panel(graphics, theme, x, y, w, h);
        Glass.field(graphics, theme, x + 10, y + 9, searchWidth(), 18, search.isFocused());
        if (selected == null) {
            graphics.text(font, Glass.fit(font, "No modules here yet", listWidth), listX, listTop + 5, Glass.MUTED, false);
        } else {
            Glass.text(graphics, font, selected.name(), settingsX, listTop + 2, Glass.TEXT);
            graphics.text(font, Glass.fit(font, selected.description(), settingsWidth), settingsX, listTop + 16, Glass.MUTED, false);
            int line = listTop + 34;
            if (selected.enabled() != null) {
                label(graphics, selected.enabled(), line);
                line += 22;
            }
            for (Option option : selected.options()) {
                label(graphics, option, line);
                line += 22;
            }
        }
        super.extractRenderState(graphics);
    }

    private void label(GuiGraphicsExtractor graphics, Option option, int y) {
        int valueWidth = Math.min(108, (settingsWidth - 7) * 55 / 100);
        graphics.text(font, Glass.fit(font, option.label(), settingsWidth - valueWidth - 4),
                settingsX, y + 6, Glass.TEXT, false);
        if (option.numeric()) {
            graphics.centeredText(font, option.value(), settingsX + settingsWidth - valueWidth / 2, y + 6, Glass.TEXT);
        }
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_ESCAPE) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override public void onClose() { minecraft.gui.setScreen(parent); }
    @Override public boolean isPauseScreen() { return false; }
}
