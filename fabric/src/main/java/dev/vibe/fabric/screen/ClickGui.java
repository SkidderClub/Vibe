package dev.vibe.fabric.screen;

import static dev.vibe.fabric.screen.ClickThemeDesign.Role.*;
import static dev.vibe.fabric.screen.ClickThemeDesign.fill;
import static dev.vibe.fabric.screen.ClickThemeDesign.left;
import static dev.vibe.fabric.screen.LegacyMenuFont.*;

import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.screen.ClickThemeDesign.Layout;
import dev.vibe.fabric.screen.ClickThemeDesign.Role;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** Legacy ClickGUI workspaces using native Fabric widgets and Vibe's Fabric settings model. */
public final class ClickGui extends Screen {
    private static final Identifier GHOST = Identifier.fromNamespaceAndPath("vibe", "branding/ghost-static.png");
    private static final Map<Glass.Theme, Workspace> WORKSPACES = new HashMap<>();

    private final Screen parent;
    private final Modules modules = VibeFabric.MODULES;
    private final List<Caption> labels = new ArrayList<>();
    private final List<Gauge> gauges = new ArrayList<>();
    private final List<Area> panels = new ArrayList<>();
    private final List<Area> choiceGroups = new ArrayList<>();
    private final List<Control> controls = new ArrayList<>();
    private final Map<Area, Integer> scrollLimits = new java.util.LinkedHashMap<>();
    private final Map<Object, Float> motion = new HashMap<>();
    private ClickThemeDesign design;
    private Workspace state;
    private Area frame, list, inspector, searchBox, account, profileBox;
    private EditBox search, priorSearch;
    private String query = "";
    private int rail, panLimit, tabOffset;
    private boolean choosingTheme, moveFrame, resizeFrame;
    private String draggingPanel;
    private Option expanded;
    private Module bindCapture;
    private Gauge draggingGauge;
    private java.util.function.DoubleConsumer gaugeDrag;
    private ColorPicker picker;
    private int colorDrag;

    public ClickGui(Screen parent) {
        super(Component.literal("Vibe ClickGUI"));
        this.parent = parent;
    }

    @Override protected void init() {
        design = new ClickThemeDesign(Glass.Theme.from(modules.theme.value()));
        state = WORKSPACES.computeIfAbsent(design.theme, ignored -> new Workspace());
        labels.clear();
        gauges.clear();
        panels.clear();
        choiceGroups.clear();
        controls.clear();
        scrollLimits.clear();
        list = inspector = searchBox = account = profileBox = null;
        priorSearch = search;
        search = null;
        rail = 0;
        frame = frame();
        if (choosingTheme) {
            themePicker();
            return;
        }
        switch (design.layout) {
            case LAVALAMP -> lava();
            case DROPDOWN -> dropdown();
            case SKEET -> skeet();
            case NEVERLOSE -> neverLose();
            case XANAX -> xanax();
            case AUGUSTUS -> augustus();
            case BREEZE -> breeze();
        }
        toolbar();
    }

    private Area frame() {
        int wantedW = switch (design.layout) {
            case SKEET -> 350;
            case NEVERLOSE -> 640;
            case XANAX -> 536;
            case AUGUSTUS -> 550;
            default -> 720;
        };
        int wantedH = switch (design.layout) {
            case SKEET -> 300;
            case NEVERLOSE -> 460;
            case XANAX -> 362;
            case AUGUSTUS -> 320;
            default -> 440;
        };
        int w = Math.min(width - 16, state.w > 0 ? state.w : wantedW);
        int h = Math.min(height - 35, state.h > 0 ? state.h : wantedH);
        int centerX = design.layout == Layout.XANAX && width > w + 230 ? (width - w - 230) / 2 : (width - w) / 2;
        int x = state.x == Integer.MIN_VALUE ? centerX : Math.clamp(state.x, 8, width - w - 8);
        int y = state.y == Integer.MIN_VALUE ? (height - h - 24) / 2 : Math.clamp(state.y, 6, height - h - 24);
        return new Area(x, y, w, h, "Frame");
    }

    private void lava() {
        int x = frame.x, y = frame.y, w = frame.w;
        int side = Math.max(108, Math.min(190, w * 28 / 100));
        boolean compact = frame.h < 285;
        int body = y + (compact ? 49 : 61), bottom = frame.bottom() - 17;
        int cx = x + side + 18, cw = w - side - 34;
        control(ICON, "×", "", frame.right() - 35, y + 12, 23, 24, false, false, "", this::onClose);
        int first = x + 74, last = frame.right() - 47, count = Modules.CATEGORIES.size();
        int min = Modules.CATEGORIES.stream().mapToInt(group -> (int)Math.ceil(SMALL.width(group)) + 18).max().orElse(52);
        int gap = 5;
        boolean overflow = last - first < count * min + (count - 1) * gap;
        if (overflow) {
            int tabLimit = Math.max(0, count * min + (count - 1) * gap - (last - first - 44));
            control(ICON, "‹", "", first - 2, y + 11, 20, 29, false, false, "", () -> panTabs(-85, tabLimit));
            control(ICON, "›", "", last - 18, y + 11, 20, 29, false, false, "", () -> panTabs(85, tabLimit));
            first += 22;
            last -= 22;
        } else tabOffset = 0;
        for (int i = 0; i < count; i++) {
            int a = overflow ? first - tabOffset + i * (min + gap) : first + i * (last - first) / count;
            int b = overflow ? a + min : first + (i + 1) * (last - first) / count - (i + 1 < count ? gap : 0);
            a = Math.max(a, first);
            b = Math.min(b, last);
            if (b - a > 10) tab(Modules.CATEGORIES.get(i), a, y + 11, b - a, 29, false);
        }
        search(new Area(x + 15, body, side - 23, compact ? 22 : 30, "Search"), "Search");
        list = new Area(x + 15, searchBox.bottom() + 8, side - 23, bottom - searchBox.bottom() - 8, "List");
        List<Module> visible = modules(state.category);
        chooseValid(visible);
        if (state.selected == modules.espEditor && query.isBlank() && visible.size() > 1)
            state.selected = visible.stream().filter(module -> module.enabled() != null).findFirst().orElse(state.selected);
        moduleList(visible, list, compact ? 26 : 35, true);
        Module module = state.selected;
        if (module == null) {
            label(SMALL, query.isBlank() ? "Choose a module" : "No matches", cx, body + 8, cw, 28, design.muted);
            return;
        }
        int titleH = compact ? 20 : 28, toggleW = Math.min(100, cw / 2 - 4);
        boolean actionable = module.enabled() != null || hasEditor(module);
        label(BOLD, module.name(), cx, body, actionable ? cw - toggleW - 8 : cw, titleH, design.text);
        if (module.enabled() == null && actionable) button("Open editor", cx + cw - toggleW, body, toggleW, titleH, () -> openModule(module));
        else if (module.enabled() != null) control(CHOICE, module.active() ? "Enabled" : "Disabled", "", cx + cw - toggleW, body, toggleW, titleH,
                module.active(), false, "", () -> toggle(module));
        String description = module == modules.autoFish.module && module.active()
                ? module.description() + " · " + modules.autoFish.status() : module.description();
        label(SMALL, description, cx, body + titleH + 2, cw, 13, design.muted);
        int bindY = compact ? body + titleH + 17 : body + 61;
        if (module.enabled() != null) {
            int bindWidth = compact ? 78 : 104, bindHeight = compact ? 18 : 26;
            label(SMALL, "Keybind", cx, bindY, cw - bindWidth - 4, bindHeight, design.muted);
            keyButton(module, cx + cw - bindWidth, bindY, bindWidth, bindHeight);
        }
        if (hasEditor(module) && module.enabled() != null && cw >= 176)
            button("Open editor", cx + 48, bindY, 64, 18, () -> openModule(module));
        int settingsTop = compact ? bindY + 23 : body + 96;
        inspector = new Area(cx, settingsTop, cw, Math.max(1, bottom - settingsTop), "Settings");
        settingsPane(module, inspector, compact ? 23 : 35, false);
    }

    private void panTabs(int amount, int limit) {
        tabOffset = Math.clamp(tabOffset + amount, 0, limit);
        rebuildWidgets();
    }

    private void dropdown() {
        int panelW = design.columnWidth(), gap = design.columnGap(), header = design.headerHeight();
        int first = switch (design.theme) {
            case NOVOLINE -> 75;
            case ADJUST -> Math.max(10, (width - (panelW + gap) * Modules.CATEGORIES.size() + gap) / 2);
            default -> 12;
        };
        int top = switch (design.theme) {
            case DIABLO -> 5;
            case NOVOLINE -> 10;
            case PACKETV3 -> 36;
            case SUIZIDEX -> 20;
            case ADJUST -> Math.max(24, height / 6);
            case FUTURISTIC -> 43;
            default -> 8;
        };
        int far = 0;
        for (int i = 0; i < Modules.CATEGORIES.size(); i++) {
            String group = Modules.CATEGORIES.get(i);
            far = Math.max(far, first + i * (panelW + gap) + state.offset(group).x + panelW + 12);
        }
        panLimit = Math.max(0, far - width);
        state.pan = Math.clamp(state.pan, 0, panLimit);
        for (int i = 0; i < Modules.CATEGORIES.size(); i++) {
            String group = Modules.CATEGORIES.get(i);
            Offset offset = state.offset(group);
            int x = first + i * (panelW + gap) + offset.x - state.pan;
            int y = Math.clamp(top + offset.y, 4, Math.max(4, height - 90));
            if (x + panelW < 0 || x >= width) continue;
            List<Module> items = modules(group);
            int row = design.rowHeight(), content = 0;
            for (Module module : items) content += row + inlineHeight(module, row);
            boolean closed = state.collapsed.contains(group);
            int limit = Math.max(header, height - y - 64);
            if (design.theme == Glass.Theme.ADJUST) limit = Math.min(limit, Math.round(height * .58f));
            int h = closed ? header : Math.min(limit, header + content + 3);
            var column = new Area(x, y, panelW, h, group);
            panels.add(column);
            var tab = control(HEADER, group, "", x, y, panelW, header, false, false, group, () -> collapse(group));
            tab.right = () -> collapse(group);
            if (closed || h <= header + 2) continue;
            Area body = column.inset(1, header, 2);
            int rowY = body.y - scroll(body, content);
            for (Module module : items) {
                if (body.row(rowY, row)) moduleControl(module, body.x, rowY, body.w, row, MODULE, false);
                rowY = inline(module, body, rowY + row, row, true);
            }
        }
        if (design.theme == Glass.Theme.WURST && state.selected != null && state.expanded.contains(state.selected)) {
            int w = Math.min(147, width - 18), x = width - w - 8;
            Module module = state.selected;
            var panel = new Area(x, 24, w, Math.min(height - 91, 150), "Wurst options");
            panels.add(panel);
            control(HEADER, module.name(), "", x, 24, w, header, false, false, module.category(), () -> showModule(module));
            inspector = panel.inset(2, header, 2);
            settingsPane(module, inspector, 18, true);
        }
        search(new Area((width - 164) / 2, height - 55, 164, 17, "Search"), "Search modules");
        if (panLimit <= 0) return;
        int cell = (width - 48) / Modules.CATEGORIES.size();
        for (int i = 0; i < Modules.CATEGORIES.size(); i++) {
            int pos = first + i * (panelW + gap);
            String group = Modules.CATEGORIES.get(i);
            control(TAB, group, "", 24 + cell * i, height - 33, cell - 2, 13, group.equals(state.category), false, group, () -> {
                state.category = group;
                state.pan = Math.clamp(pos - (width - panelW) / 2, 0, panLimit);
                rebuildWidgets();
            });
        }
    }

    private void collapse(String group) {
        if (!state.collapsed.remove(group)) state.collapsed.add(group);
        rebuildWidgets();
    }

    private void skeet() {
        rail = 50;
        sidebar(frame.y + 3, frame.h - 6, 2);
        list = new Area(frame.x + rail + 8, frame.y + 5, frame.w - rail - 15, frame.h - 10, "Modules");
        var visible = modules(state.category);
        int row = 19, cell = (list.w - 6) / 2;
        int[] heights = {0, 0};
        for (int i = 0; i < visible.size(); i++) heights[i & 1] += row + 4 + inlineHeight(visible.get(i), row);
        int offset = scroll(list, Math.max(heights[0], heights[1]));
        int[] y = {list.y - offset, list.y - offset};
        for (int i = 0; i < visible.size(); i++) {
            Module module = visible.get(i);
            int side = i & 1, x = list.x + side * (cell + 5);
            if (list.row(y[side], row)) moduleControl(module, x, y[side], cell, row, MODULE, false);
            var lane = new Area(x, list.y, cell, list.h, "Lane");
            y[side] = inline(module, lane, y[side] + row, row, false) + 4;
        }
    }

    private void neverLose() {
        rail = frame.w < 430 ? 100 : 128;
        label(BOLD, "NL", frame.x + 12, frame.y + 10, 27, 21, design.accent);
        label(SMALL, "NeverLose", frame.x + 39, frame.y + 8, rail - 44, 15, design.text);
        label(COMPACT, "Vibe Client", frame.x + 39, frame.y + 24, rail - 44, 12, design.muted);
        sidebar(frame.y + 46, frame.h - 80, 5);
        account = new Area(frame.x + 8, frame.bottom() - 29, rail - 16, 23, "Account");
        search(new Area(frame.x + rail + 13, frame.y + 12, frame.w - rail - 27, 21, "Search"), "Search modules");
        list = new Area(frame.x + rail + 10, frame.y + 44, frame.w - rail - 22, frame.h - 56, "Modules");
        cards(modules(state.category), list, 28, 4, false);
    }

    private void xanax() {
        int x = frame.x, y = frame.y, w = frame.w;
        label(COMPACT, "Xanax", x + 7, y + 2, 100, 12, design.accent);
        label(COMPACT, "v0.0.8", x + 7, y + 14, 100, 11, design.text);
        horizontalTabs(x + 6, y + 34, w - 12, 26, true);
        int paneY = y + (frame.h < 240 ? 69 : 81), margin = w < 400 ? 14 : 24;
        int gap = w < 400 ? 20 : 36, pane = (w - margin * 2 - gap) / 2;
        list = new Area(x + margin, paneY, pane, frame.bottom() - paneY - 22, "Modules");
        inspector = new Area(list.right() + gap, paneY, pane, list.h, "Settings");
        label(COMPACT, "Modules", list.x + 7, list.y - 7, 52, 14, design.text);
        label(COMPACT, "Settings", inspector.x + 7, inspector.y - 7, 51, 14, design.text);
        List<Module> items = modules(state.category);
        chooseValid(items);
        moduleList(items, list.inset(6, 10, 4), 20, true);
        if (state.selected != null) settingsPane(state.selected, inspector.inset(6, 10, 4), 20, true);
        int configX = frame.right() + 32;
        if (width - configX >= 180) {
            profileBox = new Area(configX, y + 30, Math.min(180, width - configX - 8), Math.min(240, frame.h - 37), "Configs");
            label(BOLD, "Configs", profileBox.x + 9, profileBox.y + 7, profileBox.w - 18, 19, design.text);
            button("Local profiles", profileBox.x + 10, profileBox.y + 32, profileBox.w - 20, 19,
                    () -> minecraft.gui.setScreen(new ToolScreen.Profiles(this)));
        } else button("Configs", frame.right() - 78, frame.bottom() - 19, 62, 16,
                () -> minecraft.gui.setScreen(new ToolScreen.Profiles(this)));
    }

    private void augustus() {
        int x = frame.x, y = frame.y;
        rail = Math.min(100, Math.max(78, frame.w / 5));
        label(SMALL, "ClickGUI", x + 7, y, 90, 20, design.text);
        button("×", frame.right() - 20, y, 19, 19, this::onClose);
        horizontalTabs(x + rail + 7, y + 25, frame.w - rail - 14, 20, true);
        search(new Area(x + 6, y + 25, rail - 12, 16, "Search"), "Search");
        list = new Area(x + 6, y + 46, rail - 12, frame.h - 54, "Modules");
        inspector = new Area(x + rail + 9, y + 48, frame.w - rail - 18, frame.h - 56, "Settings");
        List<Module> items = modules(state.category);
        chooseValid(items);
        moduleList(items, list, 19, true);
        if (state.selected != null) settingsPane(state.selected, inspector, 21, true);
    }

    private void breeze() {
        int x = frame.x, y = frame.y;
        rail = Math.max(94, Math.min(164, frame.w * 22 / 100));
        label(BOLD, "Vibe", x + 45, y + 11, rail - 50, 16, design.text);
        label(SMALL, "Breeze", x + 45, y + 27, rail - 50, 12, design.muted);
        int navWidth = rail - 18;
        control(TAB, "Modules", "", x + 9, y + 47, navWidth, 20, true, false, "", () -> selectCategory("All"));
        button("Configs", x + 9, y + 70, navWidth, 20, () -> minecraft.gui.setScreen(new ToolScreen.Profiles(this)));
        button("Social", x + 9, y + 93, navWidth, 20, () -> minecraft.gui.setScreen(new FriendScreen(this)));
        button("Themes", x + 9, y + 116, navWidth, 20, this::showThemes);
        account = new Area(x + 8, frame.bottom() - 38, rail - 16, 29, "Account");
        int cx = x + rail + 8, cw = frame.w - rail - 16;
        search(new Area(cx + Math.max(0, (cw - 190) / 2), y + 9, Math.min(190, cw), 19, "Search"), "Search...");
        if (state.selected == null) {
            horizontalTabs(cx, y + 34, cw, 17, false);
            list = new Area(cx, y + 56, cw, frame.h - 64, "Modules");
            cards(modules(state.category), list, 43, 5, true);
        } else {
            Module module = state.selected;
            control(VIBE_CARD, module.name(), module.description(), cx, y + 35, cw, 42,
                    module.active(), module.active(), module.category(), () -> toggle(module));
            button("Back", cx + cw - 37, y + 39, 33, 17, () -> { state.selected = null; rebuildWidgets(); });
            button(state.favorites.contains(module) ? "★" : "☆", cx + cw - 36, y + 57, 32, 17, () -> {
                if (!state.favorites.remove(module)) state.favorites.add(module);
                rebuildWidgets();
            });
            inspector = new Area(cx + 2, y + 82, cw - 4, frame.h - 90, "Settings");
            settingsPane(module, inspector, 22, true);
        }
    }

    private void sidebar(int top, int span, int inset) {
        int step = Math.max(13, Math.min(50, span / Modules.CATEGORIES.size()));
        for (String group : Modules.CATEGORIES) {
            tab(group, frame.x + inset + 2, top, rail - inset * 2 - 4, step - 2, false);
            top += step;
        }
    }

    private void horizontalTabs(int x, int y, int w, int h, boolean uppercase) {
        var groups = new ArrayList<>(Modules.CATEGORIES);
        if (design.layout == Layout.BREEZE) groups.addAll(List.of("Favorite", "All"));
        for (int i = 0; i < groups.size(); i++) {
            int a = x + w * i / groups.size(), b = x + w * (i + 1) / groups.size();
            tab(groups.get(i), a, y, b - a - 1, h, uppercase);
        }
    }

    private void tab(String group, int x, int y, int w, int h, boolean uppercase) {
        control(TAB, uppercase ? group.toUpperCase(Locale.ROOT) : group, "", x, y, w, h,
                query.isBlank() && state.category.equals(group), false, group, () -> selectCategory(group));
    }

    private void selectCategory(String group) {
        state.category = group;
        state.selected = null;
        expanded = null;
        query = "";
        rebuildWidgets();
    }

    private void chooseValid(List<Module> items) {
        if (!items.contains(state.selected)) state.selected = items.isEmpty() ? null : items.getFirst();
    }

    private void search(Area area, String hint) {
        searchBox = area;
        int textLeft = design.layout == Layout.LAVALAMP ? 28 : 9;
        int textWidth = Math.max(8, area.w - textLeft - 8);
        int textY = area.y + Math.max(3, (area.h - 12) / 2);
        boolean reuse = priorSearch != null && priorSearch.getValue().equals(query) && priorSearch.getMessage().getString().equals(hint);
        search = addRenderableWidget(reuse ? priorSearch
                : new EditBox(font, area.x + textLeft, textY, textWidth, 12, Component.literal(hint)));
        search.setRectangle(textWidth, 12, area.x + textLeft, textY);
        search.setBordered(false);
        search.setTextShadow(false);
        search.setTextColor(design.text);
        search.setMaxLength(80);
        if (!reuse) search.setValue(query);
        search.setResponder(value -> {
            query = value;
            state.scroll.keySet().removeIf(key -> key.startsWith("Search:"));
            if (design.layout == Layout.BREEZE) state.selected = null;
            rebuildWidgets();
            setFocused(search);
            search.setFocused(true);
        });
    }

    private List<Module> modules(String group) {
        String term = query.strip().toLowerCase(Locale.ROOT);
        boolean favorite = group.equals("Favorite");
        boolean all = group.equals("All") || favorite || !term.isEmpty() && design.layout != Layout.DROPDOWN;
        var stream = modules.all.stream().filter(module -> (all || module.category().equals(group)) && (!favorite || state.favorites.contains(module)));
        if (!term.isEmpty()) stream = stream.filter(module -> contains(module.name(), term) || module.options().stream().anyMatch(
                option -> contains(option.label(), term) || option.choices().stream().anyMatch(choice -> contains(choice, term))));
        if (modules.moduleSorting.value().equals("Alphabetic")) stream = stream.sorted(Comparator.comparing(Module::name, String.CASE_INSENSITIVE_ORDER));
        if (!term.isEmpty()) stream = stream.sorted(Comparator.comparing(module -> !contains(module.name(), term)));
        return stream.toList();
    }

    private static boolean contains(String value, String term) { return value.toLowerCase(Locale.ROOT).contains(term); }

    private void moduleList(List<Module> items, Area area, int step, boolean selectOnPress) {
        int top = area.y - scroll(area, items.size() * step);
        for (Module module : items) {
            if (area.row(top, step - 3)) moduleControl(module, area.x, top, area.w, step - 3, MODULE, selectOnPress);
            top += step;
        }
    }

    private void cards(List<Module> items, Area area, int row, int gap, boolean breeze) {
        int size = 0;
        for (Module module : items) size += row + gap + (breeze ? 0 : inlineHeight(module, row));
        int top = area.y - scroll(area, size);
        for (Module module : items) {
            if (area.row(top, row)) {
                moduleControl(module, area.x, top, area.w, row, breeze ? VIBE_CARD : MODULE, false);
                if (breeze) button("⋮", area.right() - 24, top + 2, 22, row - 4, () -> showModule(module));
            }
            top += row;
            if (!breeze) top = inline(module, area, top, row, false);
            top += gap;
        }
    }


    private void moduleControl(Module module, int x, int y, int w, int h, Role role, boolean selectOnPress) {
        boolean lava = design.layout == Layout.LAVALAMP;
        boolean selected = selectOnPress ? state.selected == module : module.active();
        String label = bindCapture == module ? "Press a key" : module.name();
        String detail = role == VIBE_CARD ? module.description() : design.layout == Layout.DROPDOWN
                && design.theme != Glass.Theme.WURST && design.theme != Glass.Theme.PACKETV3 && !module.options().isEmpty()
                ? state.expanded.contains(module) ? "⌃" : "⌄" : "";
        Control row = control(role, label, detail, x, y, w, h, selected, module.active(), module.category(), () -> {
            if (module.enabled() == null && hasEditor(module)) openModule(module);
            else if (!selectOnPress || lava) toggle(module);
            else showModule(module);
        });
        row.right = () -> showModule(module);
        if (module.enabled() != null) row.middle = () -> { bindCapture = module; rebuildWidgets(); };
        row.motionKey = module;
        row.setTooltip(Tooltip.create(Component.literal(module.description())));
        if (design.theme == Glass.Theme.ADJUST && module.enabled() != null) {
            var eye = control(ICON, modules.arrayVisible(module) ? "◉" : "○", "", x + w - 33, y + 3, 14, h - 6,
                    false, false, module.category(), () -> { modules.toggleArrayVisibility(module); saved(); });
            eye.setTooltip(Tooltip.create(Component.literal("Show in Array List")));
        }
    }

    private void showModule(Module module) {
        if (module.enabled() == null && hasEditor(module) && module.options().stream().noneMatch(Option::visible)) {
            openModule(module);
            return;
        }
        state.selected = module;
        expanded = null;
        if (design.layout == Layout.DROPDOWN || design.layout == Layout.SKEET || design.layout == Layout.NEVERLOSE)
            if (!state.expanded.remove(module)) state.expanded.add(module);
        rebuildWidgets();
    }

    private void toggle(Module module) {
        if (module.enabled() != null) module.enabled().adjust(1);
        if (design.layout == Layout.LAVALAMP) {
            state.selected = module;
            expanded = null;
        }
        saved();
    }

    private int inlineHeight(Module module, int step) {
        if (design.theme == Glass.Theme.WURST || !state.expanded.contains(module)) return 0;
        return settingsCount(module, true) * step;
    }

    private int inline(Module module, Area area, int y, int step, boolean narrow) {
        return inlineHeight(module, step) == 0 ? y : settings(module, area, y, step, true, narrow);
    }

    private int settingsCount(Module module, boolean title) {
        int count = title && module.enabled() != null ? 1 : 0;
        if (hasEditor(module) && module != modules.espEditor && design.layout != Layout.LAVALAMP) count++;
        for (Option option : module.options()) {
            if (!option.visible() || option.text()) continue;
            count++;
            if (option == expanded) count += option.choices().size();
        }
        return count;
    }

    private void settingsPane(Module module, Area area, int step, boolean title) {
        var section = new Area(area.x, area.y, area.w, area.h, "Settings:" + module.name());
        settings(module, section, area.y - scroll(section, settingsCount(module, title) * step), step, title, false);
    }

    private int settings(Module module, Area area, int y, int step, boolean header, boolean narrow) {
        if (header && module.enabled() != null) {
            if (area.row(y, step - 1)) {
                label(COMPACT, "Bind", area.x + 4, y, area.w / 2, step - 1, design.muted);
                keyButton(module, area.right() - Math.min(70, area.w / 2), y + 1, Math.min(68, area.w / 2 - 2), step - 3);
                if (design.layout == Layout.XANAX || design.layout == Layout.AUGUSTUS) {
                    control(TOGGLE, module.active() ? "On" : "Off", "", area.x + 27, y + (step - 12) / 2, 14, 12,
                            module.active(), module.active(), module.category(), () -> toggle(module));
                }
            }
            y += step;
        }
        if (hasEditor(module) && module != modules.espEditor && design.layout != Layout.LAVALAMP) {
            if (area.row(y, step - 2)) button("Open editor", area.x + 3, y, area.w - 6, step - 2, () -> openModule(module));
            y += step;
        }
        for (Option option : module.options()) {
            if (!option.visible() || option.text()) continue;
            if (area.row(y, step - 1)) setting(option, area.x + 3, y, area.w - 6, step - 1, narrow);
            y += step;
            if (option != expanded) continue;
            boolean lava = design.layout == Layout.LAVALAMP;
            if (lava) {
                int start = Math.max(area.y, y), end = Math.min(area.bottom(), y + step * option.choices().size());
                if (end > start) choiceGroups.add(new Area(area.x, start, area.w, end - start, "Choices"));
            }
            for (String value : option.choices()) {
                if (area.row(y, step - 1)) control(lava ? PICK : CHOICE, value, "", area.x + 5, y, area.w - 10, step - 2,
                        option.selected(value), false, "", () -> {
                            option.toggle(value);
                            if (!option.multi()) expanded = null;
                            saved();
                        });
                y += step;
            }
        }
        return y;
    }

    private void setting(Option option, int x, int y, int w, int h, boolean narrow) {
        var face = !narrow && design.layout == Layout.LAVALAMP ? SMALL : COMPACT;
        int controlW = design.layout == Layout.LAVALAMP
                ? Math.min(w / 2, Math.min(190, Math.max(90, Math.round(w * .46F))))
                : Math.min(102, Math.max(32, w / 2));
        if (option.editableText()) {
            label(face, option.label(), x + 1, y, w - controlW - 4, h, design.text);
            var edit = new EditBox(font, x + w - controlW, y + Math.max(0, (h - 14) / 2), controlW, 14,
                    Component.literal(option.label()));
            edit.setMaxLength(option.maxLength());
            edit.setValue(option.value());
            edit.setResponder(option::set);
            addRenderableWidget(edit);
        } else if (option.color()) {
            label(face, option.label(), x + 1, y, w - 31, h, design.text);
            var swatch = control(SWATCH, option.label(), "", x + w - 28, y + 1, 28, h - 2,
                    false, false, "", () -> {
                        int height = option.hasOpacity() ? 132 : 116;
                        picker = new ColorPicker(option, new Area(Math.clamp(x + w - 166, 6, Math.max(6, width - 173)),
                                Math.clamp(y + h + 4, 6, Math.max(6, this.height - height - 6)), 166, height, "Color picker"));
                    });
            swatch.swatch = option;
        } else if (option.numeric()) {
            boolean lava = design.layout == Layout.LAVALAMP;
            int trackLeft = lava ? x + 4 : narrow ? x : x + Math.max(40, w * 43 / 100);
            int valueWidth = lava ? option.ranged() ? 90 : 57
                    : option.ranged() ? Math.max(42, (int)Math.ceil(COMPACT.width(option.display())) + 4) : 25;
            int trackRight = x + w - valueWidth;
            int trackY = y + (lava ? h - 8 : narrow ? h - 2 : h / 2);
            if (trackRight - trackLeft >= 6) gauges.add(new Gauge(option, trackLeft, trackRight, trackY, lava || narrow ? 5 : h / 2,
                    y, h, valueWidth));
            if (lava) label(face, option.label(), x + 1, y, w - 4, h - 12, design.text);
            else label(face, option.label(), x + 1, y - (narrow ? 2 : 0), narrow ? w - valueWidth : trackLeft - x - 5, h, design.text);
        } else if (option.choices().equals(List.of("Off", "On"))) {
            int toggleW = narrow ? 13 : 31, toggleH = narrow ? Math.min(11, h - 1) : 15;
            label(face, option.label(), x + 1, y, w - toggleW - 4, h, design.text);
            var toggle = control(TOGGLE, "", "", x + w - toggleW, y + (h - toggleH) / 2, toggleW, toggleH,
                    option.on(), option.on(), "", () -> { option.adjust(1); saved(); });
            toggle.motionKey = option;
            toggle.setTooltip(Tooltip.create(Component.literal(option.label())));
        } else {
            label(face, option.label(), x + 1, y, w - controlW - 4, h, design.text);
            control(CHOICE, option.display(), "", x + w - controlW, y + 1, controlW, h - 2, option == expanded, false, "", () -> {
                if (option == modules.theme) showThemes();
                else { expanded = expanded == option ? null : option; rebuildWidgets(); }
            });
        }
    }

    private void keyButton(Module module, int x, int y, int w, int h) {
        String label = bindCapture == module ? "Press a key" : VibeFabric.moduleKeyLabel(module);
        control(VALUE, label, "", x, y, w, h, bindCapture == module, false, "", () -> { bindCapture = module; rebuildWidgets(); });
    }

    public boolean blocksMovementInput() {
        return bindCapture != null || dev.vibe.fabric.module.GuiMove.typing(this);
    }

    private boolean hasEditor(Module module) {
        return module == modules.espEditor || module == modules.hudEditor || module == modules.keybindEditor || module == modules.inventoryEditor.module
                || module == modules.friendEditor || module == modules.client.statistics || module == modules.client.configEditor
                || module == modules.visuals.blocks || module == modules.visuals.customModels
                || module == modules.visuals.freecam || modules.boardGames.forModule(module) != null;
    }

    private void openModule(Module module) {
        Screen screen;
        if (module == modules.espEditor) screen = new ToolScreen.Esp(this);
        else if (module == modules.hudEditor) screen = new HudEditor(this);
        else if (module == modules.keybindEditor) screen = new KeybindScreen(this);
        else if (module == modules.inventoryEditor.module) screen = new InventoryEditorScreen(this);
        else if (module == modules.friendEditor) screen = new FriendScreen(this);
        else if (module == modules.client.statistics) screen = ToolScreen.statisticsScreen(this);
        else if (module == modules.client.configEditor) screen = ToolScreen.profilesScreen(this);
        else if (module == modules.visuals.blocks) screen = new ToolScreen.Blocks(this);
        else if (module == modules.visuals.customModels) screen = new ToolScreen.Models(this);
        else if (module == modules.visuals.freecam) screen = new ToolScreen.Rig(this);
        else if (modules.boardGames.forModule(module) != null) screen = new BoardGameScreen(this, modules.boardGames.forModule(module));
        else return;
        minecraft.gui.setScreen(screen);
    }

    private void toolbar() {
        int w = Math.min(width - 16, 219), x = (width - w) / 2, y = height - 19;
        int first = w * 40 / 100, second = w * 35 / 100;
        button(modules.theme.value(), x, y, first - 2, 16, this::showThemes);
        button("HUD Editor", x + first, y, second - 2, 16, () -> minecraft.gui.setScreen(new HudEditor(this)));
        button("Tools", x + first + second, y, w - first - second, 16, () -> minecraft.gui.setScreen(new ToolScreen.Index(this)));
    }

    private void showThemes() { choosingTheme = true; rebuildWidgets(); }

    private void themePicker() {
        int w = Math.min(364, width - 28), h = Math.min(188, height - 20);
        frame = new Area((width - w) / 2, (height - h) / 2, w, h, "Themes");
        label(BOLD, "ClickGUI theme", frame.x + 12, frame.y + 9, w - 24, 21, design.text);
        var choices = modules.theme.choices();
        int cell = (w - 24) / 3, step = Math.max(15, (h - 39) / 5);
        for (int i = 0; i < choices.size(); i++) {
            String choice = choices.get(i);
            control(CHOICE, choice, "", frame.x + 12 + i % 3 * cell, frame.y + 34 + i / 3 * step, cell - 3, step - 3,
                    choice.equals(modules.theme.value()), false, "", () -> {
                        choosingTheme = false;
                        query = "";
                        tabOffset = 0;
                        expanded = null;
                        modules.theme.set(choice);
                        saved();
                    });
        }
    }

    private String scrollKey(Area area) {
        boolean category = area.name.equals("Modules") || area.name.equals("List");
        return (query.isBlank() ? "Saved:" : "Search:") + area.name + (category ? ":" + state.category : "");
    }

    private int scroll(Area area, int size) {
        int limit = Math.max(0, size - area.h);
        scrollLimits.put(area, limit);
        return Math.clamp(state.scroll.getOrDefault(scrollKey(area), 0), 0, limit);
    }

    private void saved() {
        VibeFabric.saveSettings();
        rebuildWidgets();
    }

    private void label(LegacyMenuFont font, String text, int x, int y, int w, int h, int color) {
        labels.add(new Caption(font, text, x, y, w, h, color));
    }

    private Control control(Role role, String label, String detail, int x, int y, int w, int h,
                            boolean selected, boolean on, String group, Runnable action) {
        var control = addRenderableWidget(new Control(role, label, detail, x, y, Math.max(1, w), Math.max(1, h),
                selected, on, group, action));
        controls.add(control);
        return control;
    }

    private void button(String text, int x, int y, int w, int h, Runnable action) {
        control(TOOL, text, "", x, y, w, h, false, false, "", action);
    }

    @Override public void extractBackground(GuiGraphicsExtractor graphics) {
        if (minecraft.level == null) {
            if (design.layout == Layout.LAVALAMP) MenuBackdrops.draw(graphics);
            else graphics.fill(0, 0, width, height, 0xff161820);
        } else if (design.layout != Layout.LAVALAMP) graphics.fill(0, 0, width, height,
                design.theme == Glass.Theme.NOVOLINE ? 0x78000000 : 0x48000000);
        if (design.theme == Glass.Theme.FUTURISTIC) {
            for (int x = 0; x < width; x += 16) fill(graphics, x, 0, 1, height, 0x1900ffff);
            for (int y = 0; y < height; y += 16) fill(graphics, 0, y, width, 1, 0x1900ffff);
        }
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        if (choosingTheme) Glass.panel(g, design.theme, frame.x, frame.y, frame.w, frame.h);
        else paintLayout(g);
        for (Caption c : labels) left(g, c.font, c.text, c.x, c.y, c.w, c.h, c.color);
        for (Gauge gauge : gauges) paintGauge(g, gauge);
        super.extractRenderState(g);
        if (picker != null) {
            g.nextStratum();
            picker.draw(g, design);
        }
        if (!choosingTheme && design.layout != Layout.DROPDOWN) {
            int right = frame.right(), bottom = frame.bottom();
            if (design.layout == Layout.LAVALAMP) {
                int color = ClickThemeDesign.alpha(design.text, g.mouseX() >= right - 19 && g.mouseY() >= bottom - 19 ? 240 : 170);
                HudPrimitives.line(g, right - 17, bottom - 8, right - 8, bottom - 17, 1.2f, color);
                HudPrimitives.line(g, right - 12, bottom - 8, right - 8, bottom - 12, 1.2f, color);
            } else for (int i = 0; i < 3; i++) {
                fill(g, right - 4 - 3 * i, bottom - 2, 2, 1, design.muted);
                fill(g, right - 2, bottom - 4 - 3 * i, 1, 2, design.muted);
            }
        }
    }

    private void paintLayout(GuiGraphicsExtractor g) {
        design.frame(g, frame.x, frame.y, frame.w, frame.h, rail);
        for (Area c : panels) design.column(g, c.x, c.y, c.w, c.h, c.name);
        if (searchBox != null) {
            if (design.layout == Layout.LAVALAMP || design.layout == Layout.BREEZE)
                Glass.field(g, design.theme, searchBox.x, searchBox.y, searchBox.w, searchBox.h, search.isFocused());
            else {
                fill(g, searchBox.x, searchBox.y, searchBox.w, searchBox.h, design.border);
                fill(g, searchBox.x + 1, searchBox.y + 1, searchBox.w - 2, searchBox.h - 2, design.surface);
            }
            int textInset = design.layout == Layout.LAVALAMP ? 28 : 9;
            if (design.layout == Layout.LAVALAMP) {
                int x = searchBox.x + 13, y = searchBox.y + searchBox.h / 2 - 1;
                HudPrimitives.ring(g, x, y, 4, design.muted);
                HudPrimitives.line(g, x + 3, y + 3, x + 7, y + 7, 1, design.muted);
            }
            if (query.isBlank() && !search.isFocused())
                left(g, SMALL, search.getMessage().getString(), searchBox.x + textInset, searchBox.y,
                        searchBox.w - textInset - 7, searchBox.h, design.muted);
        }
        if (design.layout == Layout.LAVALAMP) {
            LARGE_BOLD.draw(g, "Vibe", frame.x + 18, frame.y + 17, ClickThemeDesign.alpha(design.accent, 110));
            LARGE_BOLD.draw(g, "Vibe", frame.x + 18, frame.y + 16, design.text);
            fill(g, frame.x + 16, frame.y + (frame.h < 285 ? 46 : 49), frame.w - 32, 1, ClickThemeDesign.alpha(design.accent, 65));
            if (list != null) fill(g, list.right() + 13, searchBox.y + 2, 1, frame.bottom() - searchBox.y - 17,
                    ClickThemeDesign.alpha(design.accent, 65));
            if (inspector != null) fill(g, inspector.x, inspector.y - 4, inspector.w, 1, ClickThemeDesign.alpha(design.accent, 55));
            for (Area group : choiceGroups)
                Glass.field(g, design.theme, group.x, group.y, group.w, group.h, false);
        }
        if (design.layout == Layout.BREEZE) g.blit(GuiPipeline.TEXTURED, GHOST, frame.x + 11, frame.y + 10, 0, 0, 26, 26, 26, 26);
        if (account != null) {
            Glass.round(g, account.x, account.y, account.w, account.h, 6, design.raised);
            String username = VibeFabric.IDENTITY.isConfigured() ? VibeFabric.IDENTITY.getGamertag() : minecraft.getUser().getName();
            left(g, COMPACT, username, account.x + 7, account.y, account.w - 14, account.h, design.text);
        }
        if (design.layout == Layout.XANAX) {
            paintXanaxPane(g, list);
            paintXanaxPane(g, inspector);
            paintXanaxPane(g, profileBox);
        }
        for (var entry : scrollLimits.entrySet()) {
            Area area = entry.getKey();
            int limit = entry.getValue();
            if (limit == 0 || area.h <= 6) continue;
            int size = Math.max(10, area.h * area.h / (limit + area.h));
            int amount = state.scroll.getOrDefault(scrollKey(area), 0);
            int top = area.y + Math.round((area.h - size) * Math.clamp(amount, 0, limit) / (float)limit);
            fill(g, area.right() + 1, area.y, 2, area.h, ClickThemeDesign.alpha(design.accent, 40));
            fill(g, area.right() + 1, top, 2, size, ClickThemeDesign.alpha(design.accent, 155));
        }
    }

    private void paintXanaxPane(GuiGraphicsExtractor g, Area area) {
        if (area == null) return;
        fill(g, area.x, area.y, area.w, area.h, 0xff393939);
        fill(g, area.x + 1, area.y + 1, area.w - 2, area.h - 2, 0xff111111);
    }

    private void paintGauge(GuiGraphicsExtractor g, Gauge gauge) {
        int w = gauge.right - gauge.left;
        double span = gauge.option.maximum() - gauge.option.minimum();
        int lower = gauge.option.ranged() ? (int)Math.round(w * (gauge.option.lower() - gauge.option.minimum()) / span) : 0;
        int upper = (int)Math.round(w * (gauge.option.upper() - gauge.option.minimum()) / span);
        boolean rounded = design.layout == Layout.LAVALAMP || design.layout == Layout.NEVERLOSE || design.layout == Layout.BREEZE;
        if (rounded) {
            Glass.round(g, gauge.left, gauge.y - 2, w, 4, 2, 0xff18252d);
            if (upper > lower) Glass.round(g, gauge.left + lower, gauge.y - 2, upper - lower, 4, 2, design.accent);
            Glass.round(g, gauge.left + upper - 3, gauge.y - 3, 6, 6, 3, 0xffeef3ff);
            if (gauge.option.ranged()) Glass.round(g, gauge.left + lower - 3, gauge.y - 3, 6, 6, 3, 0xffeef3ff);
        } else {
            fill(g, gauge.left, gauge.y - 2, w, 4, 0xff282830);
            fill(g, gauge.left + lower, gauge.y - 2, upper - lower, 4, design.accent);
            if (gauge.option.ranged()) {
                fill(g, gauge.left + lower - 1, gauge.y - 3, 2, 6, 0xffeef3ff);
                fill(g, gauge.left + upper - 1, gauge.y - 3, 2, 6, 0xffeef3ff);
            }
        }
        if (design.layout == Layout.LAVALAMP) {
            int h = Math.min(20, Math.max(12, gauge.rowHeight - 14));
            int right = gauge.right + 7, top = gauge.y - h / 2;
            Glass.field(g, design.theme, right, top, gauge.valueWidth - 7, h, false);
            COMPACT.centered(g, gauge.option.display(), right, top, gauge.valueWidth - 7, h, design.text);
        } else left(g, COMPACT, gauge.option.display(), gauge.right + 4, gauge.rowY, gauge.valueWidth - 4, gauge.rowHeight, design.muted);
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (choosingTheme) return super.mouseScrolled(x, y, horizontal, vertical);
        if (design.layout == Layout.DROPDOWN && (horizontal != 0 || scrollLimits.keySet().stream().noneMatch(r -> r.contains(x, y)))) {
            int delta = (int)Math.signum(horizontal != 0 ? horizontal : -vertical) * 55;
            state.pan = Math.clamp(state.pan + delta, 0, panLimit);
            rebuildWidgets();
            return true;
        }
        for (var entry : scrollLimits.entrySet()) {
            Area area = entry.getKey();
            if (!area.contains(x, y)) continue;
            String key = scrollKey(area);
            state.scroll.put(key, Math.clamp(state.scroll.getOrDefault(key, 0) - (int)Math.signum(vertical) * 31, 0, entry.getValue()));
            rebuildWidgets();
            return true;
        }
        return super.mouseScrolled(x, y, horizontal, vertical);
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x(), my = event.y();
        if (picker != null) {
            if (!picker.area.contains(mx, my) || !event.buttonInfo().isLeftMouse()) closePicker();
            else {
                colorDrag = picker.dragControl(mx, my);
                if (colorDrag != 0) picker.sample(mx, my, colorDrag);
            }
            return true;
        }
        if (!choosingTheme && event.buttonInfo().isLeftMouse()) {
            for (Gauge gauge : gauges) if (mx >= gauge.left - 4 && mx <= gauge.right + 4 && Math.abs(my - gauge.y) <= gauge.hotHeight) {
                draggingGauge = gauge;
                double ratio = gauge.ratio(mx);
                gaugeDrag = gauge.option.beginSlide(ratio);
                gaugeDrag.accept(ratio);
                return true;
            }
            if (design.layout == Layout.DROPDOWN) {
                for (Area panel : panels.reversed())
                    if (panel.contains(mx, my) && my < panel.y + design.headerHeight()
                            && !panel.name.equals("Wurst options") && !(design.theme == Glass.Theme.WURST && mx >= panel.right() - 13)) {
                        draggingPanel = panel.name;
                        return true;
                    }
            } else if (mx >= frame.right() - 11 && my >= frame.bottom() - 11 && frame.contains(mx, my)) {
                resizeFrame = true;
                return true;
            }
        }
        for (Control control : controls.reversed()) {
            if (!control.isMouseOver(mx, my)) continue;
            if (event.buttonInfo().isLeftMouse() && control.mouseClicked(event, doubleClick)) return true;
            Runnable action = event.buttonInfo().isRightMouse() ? control.right
                    : event.buttonInfo().isMiddleMouse() ? control.middle : null;
            if (action == null) continue;
            action.run();
            return true;
        }
        if (super.mouseClicked(event, doubleClick)) return true;
        if (!choosingTheme && design.layout != Layout.DROPDOWN && my >= frame.y && my < frame.y + 26 && frame.contains(mx, my)) {
            moveFrame = true;
            return true;
        }
        return false;
    }

    @Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (picker != null && colorDrag != 0) {
            picker.sample(event.x(), event.y(), colorDrag);
            return true;
        }
        if (draggingGauge != null) {
            gaugeDrag.accept(draggingGauge.ratio(event.x()));
            return true;
        }
        if (draggingPanel != null) {
            Offset previous = state.offset(draggingPanel);
            state.offsets.put(draggingPanel, new Offset(previous.x + (int)Math.round(dx), previous.y + (int)Math.round(dy)));
            rebuildWidgets();
            return true;
        }
        if (resizeFrame || moveFrame) {
            if (resizeFrame) {
                state.w = Math.clamp(frame.w + (int)Math.round(dx), Math.min(width - 16, 310), width - 16);
                state.h = Math.clamp(frame.h + (int)Math.round(dy), Math.min(height - 35, 175), height - 35);
            } else {
                state.x = frame.x + (int)Math.round(dx);
                state.y = frame.y + (int)Math.round(dy);
            }
            rebuildWidgets();
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override public boolean mouseReleased(MouseButtonEvent event) {
        if (colorDrag != 0) {
            colorDrag = 0;
            VibeFabric.saveSettings();
            return true;
        }
        if (draggingGauge != null) {
            draggingGauge = null;
            gaugeDrag = null;
            saved();
            return true;
        }
        draggingPanel = null;
        moveFrame = resizeFrame = false;
        return super.mouseReleased(event);
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (picker != null && event.key() == InputConstants.KEY_ESCAPE) {
            closePicker();
            return true;
        }
        if (bindCapture != null) {
            VibeFabric.setModuleKey(bindCapture, event.key() == InputConstants.KEY_ESCAPE ? InputConstants.UNKNOWN : InputConstants.getKey(event));
            bindCapture = null;
            rebuildWidgets();
            return true;
        }
        if (event.key() == InputConstants.KEY_ESCAPE && (choosingTheme || expanded != null)) {
            choosingTheme = false;
            expanded = null;
            rebuildWidgets();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override public void onClose() { VibeFabric.saveSettings(); minecraft.gui.setScreen(parent); }
    @Override public boolean isPauseScreen() { return false; }
    boolean lavaGlass() { return design != null && design.layout == Layout.LAVALAMP; }

    private void closePicker() {
        picker = null;
        colorDrag = 0;
        saved();
    }

    private final class Control extends AbstractButton {
        final Role role;
        final String detail, group;
        final boolean selected, on;
        final Runnable action;
        Runnable right, middle;
        Object motionKey;
        Option swatch;

        Control(Role role, String label, String detail, int x, int y, int w, int h, boolean selected, boolean on, String group, Runnable action) {
            super(x, y, w, h, Component.literal(label));
            this.role = role;
            this.detail = detail;
            this.group = group;
            this.selected = selected;
            this.on = on;
            this.action = action;
        }

        @Override public void onPress(InputWithModifiers input) { action.run(); }
        @Override protected void updateWidgetNarration(NarrationElementOutput output) { defaultButtonNarrationText(output); }

        @Override protected void extractContents(GuiGraphicsExtractor g) {
            if (swatch != null) {
                Glass.round(g, getX(), getY(), width, height, 4, design.border);
                Glass.round(g, getX() + 1, getY() + 1, width - 2, height - 2, 3, swatch.argb());
                return;
            }
            float animation = on ? 1 : 0;
            if (motionKey != null) {
                float old = motion.getOrDefault(motionKey, animation);
                animation = old + (animation - old) * .24f;
                motion.put(motionKey, animation);
            }
            design.button(g, role, getMessage().getString(), detail, getX(), getY(), width, height, selected, isHovered(), animation, group);
        }
    }

    private static final class Workspace {
        final Map<String, Integer> scroll = new HashMap<>();
        final Map<String, Offset> offsets = new HashMap<>();
        final Set<String> collapsed = new HashSet<>();
        final Set<Module> expanded = new HashSet<>();
        final Set<Module> favorites = new HashSet<>();
        String category = "Visual";
        Module selected;
        int x = Integer.MIN_VALUE, y = Integer.MIN_VALUE, w, h, pan;

        Offset offset(String group) { return offsets.getOrDefault(group, new Offset(0, 0)); }
    }

    private record Offset(int x, int y) { }
    private record Caption(LegacyMenuFont font, String text, int x, int y, int w, int h, int color) { }
    private record Gauge(Option option, int left, int right, int y, int hotHeight, int rowY, int rowHeight, int valueWidth) {
        double ratio(double x) { return (x - left) / (right - left); }
    }

    private static final class ColorPicker {
        final Option option;
        final Area area;
        final float[] hsv;
        int alpha;

        ColorPicker(Option option, Area area) {
            this.option = option;
            this.area = area;
            int color = option.argb();
            alpha = color >>> 24;
            hsv = java.awt.Color.RGBtoHSB(color >> 16 & 255, color >> 8 & 255, color & 255, null);
        }

        Area saturationArea() { return new Area(area.x + 8, area.y + 21, area.w - 16, 70, "Saturation"); }
        Area hueArea() { return new Area(area.x + 8, area.y + 97, area.w - 16, 10, "Hue"); }
        Area opacityArea() { return new Area(area.x + 8, area.y + 113, area.w - 16, 10, "Opacity"); }

        int dragControl(double x, double y) {
            if (saturationArea().contains(x, y)) return 1;
            if (hueArea().contains(x, y)) return 2;
            return option.hasOpacity() && opacityArea().contains(x, y) ? 3 : 0;
        }

        void draw(GuiGraphicsExtractor g, ClickThemeDesign design) {
            Glass.round(g, area.x, area.y, area.w, area.h, 8, design.border);
            Glass.round(g, area.x + 1, area.y + 1, area.w - 2, area.h - 2, 7, 0xff141922);
            left(g, SMALL, option.label(), area.x + 8, area.y + 3, area.w - 16, 16, design.text);
            Area sat = saturationArea(), hue = hueArea();
            for (int i = 0; i < 32; i++) {
                int x = sat.x + sat.w * i / 32, r = sat.x + sat.w * (i + 1) / 32;
                g.fillGradient(x, sat.y, r, sat.bottom(), java.awt.Color.HSBtoRGB(hsv[0], i / 31f, 1), 0xff000000);
                fill(g, x, hue.y, r - x, hue.h, java.awt.Color.HSBtoRGB(i / 32f, 1, 1));
            }
            int cursorX = sat.x + Math.round((sat.w - 1) * hsv[1]), cursorY = sat.y + Math.round((sat.h - 1) * (1 - hsv[2]));
            Glass.round(g, cursorX - 3, cursorY - 3, 6, 6, 3, 0xfff0f3f5);
            Glass.round(g, cursorX - 2, cursorY - 2, 4, 4, 2, option.argb() | 0xff000000);
            fill(g, hue.x + Math.round((hue.w - 1) * hsv[0]), hue.y - 2, 2, hue.h + 4, 0xfff0f3f5);
            if (option.hasOpacity()) {
                Area opacity = opacityArea();
                for (int i = 0; i < opacity.w; i += 5) {
                    int x = opacity.x + i, w = Math.min(5, opacity.w - i);
                    boolean light = i / 5 % 2 == 0;
                    fill(g, x, opacity.y, w, 5, light ? 0xffb4b4b4 : 0xff606060);
                    fill(g, x, opacity.y + 5, w, 5, light ? 0xff606060 : 0xffb4b4b4);
                    int segment = Math.round(255f * i / (opacity.w - 1));
                    fill(g, x, opacity.y, w, 10, (segment << 24) | (option.argb() & 0xFFFFFF));
                }
                fill(g, opacity.x + Math.round((opacity.w - 1) * alpha / 255f), opacity.y - 2, 2, opacity.h + 4, 0xfff0f3f5);
            }
        }

        void sample(double x, double y, int control) {
            Area region = switch (control) {
                case 1 -> saturationArea();
                case 2 -> hueArea();
                default -> opacityArea();
            };
            float value = (float)Math.clamp((x - region.x) / (region.w - 1), 0, 1);
            if (control == 2) hsv[0] = Math.min(value, .99999f);
            else if (control == 3) alpha = Math.round(value * 255);
            else {
                hsv[1] = value;
                hsv[2] = 1 - (float)Math.clamp((y - region.y) / (region.h - 1), 0, 1);
            }
            option.setArgb((alpha << 24) | (java.awt.Color.HSBtoRGB(hsv[0], hsv[1], hsv[2]) & 0xFFFFFF));
        }
    }

    private record Area(int x, int y, int w, int h, String name) {
        int right() { return x + w; }
        int bottom() { return y + h; }
        boolean row(int top, int height) { return top >= y && top + Math.max(1, height) <= bottom(); }
        boolean contains(double xPos, double yPos) { return xPos >= x && xPos < right() && yPos >= y && yPos < bottom(); }
        Area inset(int side, int top, int bottom) { return new Area(x + side, y + top, w - side * 2, h - top - bottom, name); }
    }
}
