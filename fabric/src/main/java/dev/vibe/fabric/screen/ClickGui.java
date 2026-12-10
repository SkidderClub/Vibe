package dev.vibe.fabric.screen;

import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

public final class ClickGui extends Screen {
    private static final int ROW = 21;
    private static final Map<String, Integer> MODULE_SCROLL = new HashMap<>();
    private static final Map<String, Integer> SETTINGS_SCROLL = new HashMap<>();
    private static String lastCategory = "Visual";
    private static Module lastSelected;
    private final Screen parent;
    private final Modules modules = VibeFabric.MODULES;
    private final List<Glass.Control> dynamic = new ArrayList<>();
    private final List<SettingRow> settings = new ArrayList<>();
    private Glass.Theme theme;
    private String category = lastCategory, query = "";
    private Module selected = lastSelected;
    private Option expanded;
    private EditBox search;
    private int x, y, w, h, listX, listWidth, listTop, listBottom, settingsX, settingsWidth, settingsTop;
    private int searchScroll, settingsCount;
    private boolean choosingTheme, tiles;

    public ClickGui(Screen parent) {
        super(Component.literal("Vibe ClickGUI"));
        this.parent = parent;
    }

    @Override protected void init() {
        dynamic.clear();
        theme = Glass.Theme.from(modules.theme.value());
        w = Math.min(theme.dropdown() ? 695 : 560, width - 18);
        h = Math.min(350, height - 18);
        x = (width - w) / 2;
        y = (height - h) / 2;
        tiles = theme.dropdown() && query.isBlank();
        listX = x + (theme.sidebar() ? 81 : 9);
        listWidth = tiles ? w - 18 : (w - (theme.sidebar() ? 72 : 0)) * 3 / 8;
        listTop = y + (theme.sidebar() ? 36 : 57);
        listBottom = tiles ? y + h / 2 : y + h - 8;
        settingsX = tiles ? x + 12 : listX + listWidth + 8;
        settingsWidth = x + w - 10 - settingsX;
        settingsTop = tiles ? listBottom + 8 : listTop;
        control(x + w - 29, y + 8, 21, "×", false, this::onClose);
        control(x + w - 124, y + 8, 89, modules.theme.value(), choosingTheme, () -> {
            choosingTheme = !choosingTheme;
            refresh();
        });
        if (w >= 340) control(x + w - 206, y + 8, 76, "HUD Editor", false,
                () -> minecraft.gui.setScreen(new HudEditor(this)));
        if (w >= 355) control(x + w - 260, y + 8, 48, "Tools", false,
                () -> minecraft.gui.setScreen(new ToolScreen.Index(this)));
        search = new EditBox(font, x + 15, y + 13, searchWidth() - 12, 12, Component.literal("Search modules"));
        search.setBordered(false);
        search.setHint(Glass.label("Search modules"));
        search.setMaxLength(60);
        search.setValue(query);
        search.setResponder(value -> {
            query = value;
            searchScroll = 0;
            if (tiles != (theme.dropdown() && query.isBlank())) {
                rebuildWidgets();
                setFocused(search);
                search.setFocused(true);
                search.moveCursorToEnd(false);
            } else refresh();
        });
        addRenderableWidget(search);
        refresh();
    }

    private int searchWidth() { return Math.min(175, w - (w >= 355 ? 275 : w >= 340 ? 221 : 138)); }

    private void refresh() {
        for (Glass.Control widget : dynamic) removeWidget(widget);
        dynamic.clear();
        settings.clear();
        settingsCount = 0;
        if (choosingTheme) {
            int cell = (w - 20) / 3;
            var choices = modules.theme.choices();
            for (int i = 0; i < choices.size(); i++) {
                String choice = choices.get(i);
                addDynamic(x + 10 + i % 3 * cell, y + 36 + i / 3 * ROW, cell - 4,
                        choice, choice.equals(modules.theme.value()), () -> selectTheme(choice));
            }
            return;
        }
        List<Module> visible = visibleModules();
        if (!visible.contains(selected)) selected = visible.isEmpty() ? null : visible.getFirst();
        if (tiles) {
            List<String> categories = Modules.CATEGORIES;
            for (int i = 0; i < categories.size(); i++) {
                String group = categories.get(i);
                int left = listX + i * listWidth / categories.size();
                int right = listX + (i + 1) * listWidth / categories.size() - 3;
                addDynamic(left, y + 34, right - left, group, group.equals(category), () -> chooseCategory(group));
                addModules(group, ordered(modules.all.stream().filter(module -> module.category().equals(group)).toList()), left, right - left);
            }
        } else {
            addCategories();
            addModules(category, visible, listX, listWidth);
        }
        refreshSettings();
    }

    private void chooseCategory(String group) {
        category = lastCategory = group;
        expanded = null;
        if (!query.isEmpty()) {
            query = "";
            rebuildWidgets();
        } else refresh();
    }

    private void addCategories() {
        int count = Modules.CATEGORIES.size();
        for (int index = 0; index < count; index++) {
            String name = Modules.CATEGORIES.get(index);
            int left = theme.sidebar() ? x + 9 : x + 9 + index * (w - 18) / count;
            int right = theme.sidebar() ? x + 75 : x + 9 + (index + 1) * (w - 18) / count;
            int top = y + (theme.sidebar() ? 36 + index * ROW : 34);
            addDynamic(left, top, right - left - 2, name, category.equals(name) && query.isBlank(),
                    () -> chooseCategory(name));
        }
    }

    private void addModules(String group, List<Module> visible, int left, int width) {
        int capacity = Math.max(0, (listBottom - listTop) / ROW);
        int start = Math.min(Math.max(0, visible.size() - capacity),
                query.isBlank() ? MODULE_SCROLL.getOrDefault(scrollKey(group), 0) : searchScroll);
        for (int i = start; i < Math.min(visible.size(), start + capacity); i++) {
            Module module = visible.get(i);
            int line = listTop + (i - start) * ROW;
            int toggleWidth = module.enabled() == null ? 0 : tiles ? 12 : 17;
            Glass.Control row = addDynamic(left, line, width - toggleWidth - 2, module.name(),
                    selected == module, () -> selectModule(module));
            if (font.width(Glass.label(module.name())) > width - toggleWidth - 10) {
                row.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(module.name())));
            }
            if (toggleWidth != 0) addDynamic(left + width - toggleWidth, line, toggleWidth - 2,
                    module.active() ? "●" : "○", module.active(), () -> {
                        selectModuleState(module);
                        change(module.enabled(), 1);
                    });
        }
    }

    private void selectModuleState(Module module) {
        if (selected != module) expanded = null;
        category = lastCategory = module.category();
        selected = lastSelected = module;
    }

    private void selectModule(Module module) {
        if (module == modules.espEditor) {
            minecraft.gui.setScreen(new ToolScreen.Esp(this));
            return;
        }
        selectModuleState(module);
        refresh();
    }

    private List<Module> visibleModules() {
        String term = query.strip().toLowerCase(Locale.ROOT);
        if (term.isEmpty()) return ordered(modules.all.stream().filter(module -> module.category().equals(category)).toList());
        return ordered(modules.all.stream().filter(module -> matches(module.name(), term)
                || module.options().stream().anyMatch(option -> matches(option.label(), term))).toList())
                .stream().sorted(Comparator.comparing(module -> !matches(module.name(), term))).toList();
    }

    private static boolean matches(String label, String term) { return label.toLowerCase(Locale.ROOT).contains(term); }

    private List<Module> ordered(List<Module> items) {
        return "Alphabetic".equals(modules.moduleSorting.value())
                ? items.stream().sorted(Comparator.comparing(Module::name, String.CASE_INSENSITIVE_ORDER)).toList() : items;
    }

    private void refreshSettings() {
        if (selected == null) return;
        Screen tool = null;
        if (selected == modules.visuals.blocks) tool = new ToolScreen.Blocks(this);
        else if (selected == modules.visuals.customModels) tool = new ToolScreen.Models(this);
        else if (selected == modules.visuals.freecam) tool = new ToolScreen.Rig(this);
        if (tool != null) {
            Screen destination = tool;
            addDynamic(settingsX + settingsWidth - 68, settingsTop - 1, 68, "Open editor", false,
                    () -> minecraft.gui.setScreen(destination));
        }
        List<Option> options = new ArrayList<>();
        if (selected.enabled() != null) options.add(selected.enabled());
        selected.options().stream().filter(Option::visible).forEach(options::add);
        int capacity = settingCapacity();
        List<SettingRow> rows = new ArrayList<>();
        for (Option option : options) {
            rows.add(new SettingRow(option, null, 0));
            if (expanded == option) for (String value : option.choices()) rows.add(new SettingRow(option, value, 0));
        }
        settingsCount = rows.size();
        int start = Math.min(Math.max(0, rows.size() - capacity), SETTINGS_SCROLL.getOrDefault(settingsKey(), 0));
        SETTINGS_SCROLL.put(settingsKey(), start);
        int valueWidth = valueWidth();
        int right = settingsX + settingsWidth - valueWidth;
        for (int i = start; i < Math.min(rows.size(), start + capacity); i++) {
            SettingRow row = rows.get(i);
            int top = settingsTop + 29 + (i - start) * ROW;
            Option option = row.option();
            if (row.choice() != null) {
                addDynamic(right, top, valueWidth, row.choice(), row.choice().equals(option.value()), () -> {
                    option.set(row.choice());
                    save(option);
                });
                continue;
            }
            settings.add(new SettingRow(option, null, top));
            if (option.numeric()) {
                addDynamic(right, top, 19, "−", false, () -> change(option, -1));
                addDynamic(right + valueWidth - 19, top, 19, "+", false, () -> change(option, 1));
            } else {
                addDynamic(right, top, valueWidth, option.value(), option.on(), () -> {
                    if (option == modules.theme) {
                        choosingTheme = true;
                        refresh();
                    } else if (option.choices().size() == 2 && option.choices().contains("On")) {
                        change(option, 1);
                    } else {
                        expanded = expanded == option ? null : option;
                        refresh();
                    }
                });
            }
        }
    }

    private int valueWidth() { return Math.min(110, (settingsWidth - 7) / 2); }
    private int settingCapacity() { return Math.max(1, (y + h - settingsTop - 34) / ROW); }
    private String scrollKey(String group) { return theme.name() + "/" + group; }
    private String settingsKey() { return theme.name() + "/" + selected.name(); }

    private void selectTheme(String value) {
        choosingTheme = false;
        expanded = null;
        modules.theme.set(value);
        VibeFabric.saveSettings();
        rebuildWidgets();
    }

    private void change(Option option, int direction) {
        option.adjust(direction);
        save(option);
    }

    private void save(Option option) {
        if (expanded == option) expanded = null;
        VibeFabric.saveSettings();
        refresh();
    }

    private Glass.Control control(int x, int y, int width, String label, boolean emphasis, Runnable action) {
        return addRenderableWidget(new Glass.Control(theme, x, y, width, 18, label, emphasis, action));
    }

    private Glass.Control addDynamic(int x, int y, int width, String label, boolean emphasis, Runnable action) {
        Glass.Control widget = control(x, y, width, label, emphasis, action);
        dynamic.add(widget);
        return widget;
    }

    @Override public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        int change = -(int)Math.signum(vertical) * 2;
        if (choosingTheme || change == 0) return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
        if (mouseY >= listTop && mouseY < listBottom && mouseX >= listX && mouseX < listX + listWidth) {
            int column = Math.min(Modules.CATEGORIES.size() - 1, (int)((mouseX - listX) * Modules.CATEGORIES.size() / listWidth));
            String group = tiles ? Modules.CATEGORIES.get(column) : category;
            int count = tiles ? (int)modules.all.stream().filter(module -> module.category().equals(group)).count() : visibleModules().size();
            int max = Math.max(0, count - (listBottom - listTop) / ROW);
            String key = scrollKey(group);
            if (query.isBlank()) MODULE_SCROLL.put(key, Math.clamp(MODULE_SCROLL.getOrDefault(key, 0) + change, 0, max));
            else searchScroll = Math.clamp(searchScroll + change, 0, max);
        } else if (selected != null && mouseX >= settingsX && mouseX < settingsX + settingsWidth && mouseY >= settingsTop) {
            String key = settingsKey();
            SETTINGS_SCROLL.put(key, Math.clamp(SETTINGS_SCROLL.getOrDefault(key, 0) + change,
                    0, Math.max(0, settingsCount - settingCapacity())));
        } else return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
        refresh();
        return true;
    }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
        Glass.panel(graphics, theme, x, y, w, h);
        Glass.field(graphics, theme, x + 9, y + 8, searchWidth(), 18, search.isFocused());
        if (!choosingTheme && selected != null) {
            Glass.text(graphics, font, selected.name(), settingsX, settingsTop, Glass.TEXT);
            graphics.text(font, Glass.fit(font, selected.description(), settingsWidth), settingsX, settingsTop + 13, Glass.MUTED, false);
            for (SettingRow row : settings) {
                Option option = row.option();
                graphics.text(font, Glass.fit(font, option.label(), settingsWidth - valueWidth() - 3),
                        settingsX, row.y() + 5, Glass.TEXT, false);
                if (option.numeric()) graphics.centeredText(font, option.value(),
                        settingsX + settingsWidth - valueWidth() / 2, row.y() + 5, Glass.TEXT);
            }
        }
        super.extractRenderState(graphics);
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_ESCAPE && choosingTheme) {
            choosingTheme = false;
            refresh();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override public void onClose() { minecraft.gui.setScreen(parent); }
    @Override public boolean isPauseScreen() { return false; }
    private record SettingRow(Option option, String choice, int y) { }
}
