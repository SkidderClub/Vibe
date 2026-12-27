package dev.vibe.fabric.screen;

import static dev.vibe.fabric.screen.ClickThemeDesign.Role.*;
import static dev.vibe.fabric.screen.ClickThemeDesign.fill;
import static dev.vibe.fabric.screen.ClickThemeDesign.left;
import static dev.vibe.fabric.screen.LegacyMenuFont.*;

import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules;
import dev.vibe.fabric.module.SettingKeys;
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
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarratedElementType;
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
    private static final java.time.format.DateTimeFormatter FUTURISTIC_TIME = java.time.format.DateTimeFormatter.ofPattern("dd MMM  HH:mm");
    private static final java.time.format.DateTimeFormatter XANAX_TIME = java.time.format.DateTimeFormatter.ofPattern("EEE MMM dd HH:mm:ss z yyyy", Locale.ENGLISH);
    private static final String VERSION = net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("vibe")
            .map(container -> container.getMetadata().getVersion().getFriendlyString()).orElse("");

    private final Screen parent;
    private final CodexClickView codex = new CodexClickView(this);
    private final XpBrowser browser = new XpBrowser(this);
    private final PanelClickView panelView = new PanelClickView(this);
    private final MetroClickView metro = new MetroClickView(this);
    private final ModuleHint moduleHint = new ModuleHint();
    private final Modules modules = VibeFabric.MODULES;
    /** Everything outside the dropdown panels. Each panel is a layer of its own above it, back to front. */
    private final Layer base = new Layer(null);
    private final List<Layer> layers = new ArrayList<>();
    private Layer layer = base;
    private final List<Area> choiceGroups = new ArrayList<>();
    private final List<Control> controls = new ArrayList<>();
    private final Map<Area, Integer> scrollLimits = new java.util.LinkedHashMap<>();
    private final Map<Area, Layer> scrollLayers = new HashMap<>();
    private final List<Area> separators = new ArrayList<>();
    private final Map<Object, Float> motion = new HashMap<>();
    private long motionAt;
    private float motionStep;
    ClickThemeDesign design;
    private Workspace state;
    private Area frame, list, inspector, searchBox, account, profileBox, breezeTabs, panelPan;
    private EditBox search, priorSearch;
    private String query = "";
    private int rail, panLimit, tabOffset, columnHeaderHeight, breezeTabLimit;
    private boolean choosingTheme, moveFrame, resizeFrame, dragPan;
    private Area resizeStart, draggingScrollbar;
    private double resizeMouseX, resizeMouseY;
    private String draggingPanel;
    private Option expanded;
    private Module bindCapture;
    private long capturedAt;
    private Gauge draggingGauge;
    private java.util.function.DoubleConsumer gaugeDrag;
    private ColorPicker picker;
    private Option inlineColor;
    private ColorPicker inlineDrag;
    private ModePopup modePopup;
    private int colorDrag;

    public ClickGui(Screen parent) {
        super(Component.literal("Vibe ClickGUI"));
        this.parent = parent;
    }

    @Override protected void init() {
        design = new ClickThemeDesign(Glass.Theme.from(modules.theme.value()));
        state = WORKSPACES.computeIfAbsent(design.theme, theme -> new Workspace(
                theme == Glass.Theme.LAVALAMP ? "Visual" : theme == Glass.Theme.BREEZE ? "All" : "Combat"));
        base.clear();
        layers.clear();
        layer = base;
        choiceGroups.clear();
        separators.clear();
        controls.clear();
        scrollLimits.clear();
        scrollLayers.clear();
        list = inspector = searchBox = account = profileBox = breezeTabs = panelPan = null;
        breezeTabLimit = 0;
        priorSearch = search;
        search = null;
        rail = 0;
        frame = frame();
        if (choosingTheme) {
            themePicker();
            return;
        }
        if (codexActive()) {
            codex.init(minecraft);
            return;
        }
        if (metroActive()) {
            metro.init(minecraft);
            return;
        }
        if (panelsActive()) {
            panelView.init(minecraft);
            return;
        }
        switch (design.layout) {
            case EXPLORER -> {
                browser.init(minecraft, frame, state.maximized);
                return;
            }
            case LAVALAMP -> lava();
            case DROPDOWN -> dropdown();
            case SKEET -> skeet();
            case NEVERLOSE -> neverLose();
            case XANAX -> xanax();
            case AUGUSTUS -> augustus();
            case LATEST -> latest();
            case BREEZE -> breeze();
        }
        toolbar();
    }

    private Area frame() {
        if (state.maximized && design.layout == Layout.EXPLORER)
            return new Area(0, 0, width, height - XpBrowser.TASKBAR, "Frame");
        if (state.maximized && (design.layout == Layout.AUGUSTUS || design.layout == Layout.LATEST || design.layout == Layout.BREEZE))
            return new Area(8, 6, width - 16, height - 30, "Frame");
        int wantedW = switch (design.layout) {
            case EXPLORER -> 660;
            case SKEET -> 350;
            case NEVERLOSE -> 640;
            case XANAX -> 536;
            case AUGUSTUS -> 550;
            case LATEST -> 640;
            default -> 720;
        };
        int wantedH = switch (design.layout) {
            case EXPLORER -> 418;
            case SKEET -> 300;
            case NEVERLOSE -> 460;
            case XANAX -> 598;
            case AUGUSTUS -> 320;
            case LATEST -> 366;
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
        int gap = 5;
        int[] tabs = Modules.CATEGORIES.stream().mapToInt(group -> tabWidth(group, SMALL)).toArray();
        int content = java.util.Arrays.stream(tabs).sum() + (count - 1) * gap;
        boolean overflow = last - first < content;
        if (overflow) {
            int tabLimit = Math.max(0, content - (last - first - 44));
            control(ICON, "‹", "", first - 2, y + 11, 20, 29, false, false, "", () -> panTabs(-85, tabLimit));
            control(ICON, "›", "", last - 18, y + 11, 20, 29, false, false, "", () -> panTabs(85, tabLimit));
            first += 22;
            last -= 22;
        } else tabOffset = 0;
        int spare = overflow ? 0 : last - first - content, next = first - (overflow ? tabOffset : 0);
        for (int i = 0; i < count; i++) {
            int tabW = tabs[i] + spare * (i + 1) / count - spare * i / count;
            int a = Math.max(next, first), b = Math.min(next + tabW, last);
            next += tabW + gap;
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
        else if (module.enabled() != null) control(ENABLE, displayEnabled(module) ? "Enabled" : "Disabled", "", cx + cw - toggleW, body, toggleW, titleH,
                displayEnabled(module), displayEnabled(module), "", () -> toggle(module)).motionKey = module;
        String description = module == modules.autoFish.module && displayEnabled(module)
                ? module.description() + ". " + modules.autoFish.status() : module.description();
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
        boolean futuristic = design.theme == Glass.Theme.FUTURISTIC;
        int count = Modules.CATEGORIES.size();
        int panelW = design.columnWidth(width, count), gap = design.columnGap();
        int columns = futuristic ? width >= 1000 ? Math.min(count, (width - 24 + gap) / (panelW + gap)) : width >= 650 ? 3 : 2 : count;
        if (futuristic && width < panelW * 2 + 34) columns = 1;
        int ranks = (count + columns - 1) / columns;
        int rankHeight = Math.min(230, Math.max(43, (height - 62) / ranks));
        int header = futuristic ? Math.min(design.headerHeight(), Math.max(14, rankHeight - 24)) : design.headerHeight();
        int moduleRow = futuristic ? Math.min(design.rowHeight(), Math.max(13, rankHeight - header - 9)) : design.rowHeight();
        columnHeaderHeight = header;
        int first = switch (design.theme) {
            case NOVOLINE -> 75;
            case DIABLO -> 10;
            case ADJUST -> Math.max(10, (width - (panelW + gap) * Modules.CATEGORIES.size() + gap) / 2);
            default -> 12;
        };
        int top = switch (design.theme) {
            case DIABLO -> 5;
            case NOVOLINE -> 10;
            case PACKETV3 -> 36;
            case SUIZIDEX -> 20;
            case ADJUST -> Math.min(ClickThemeDesign.adjustSize(168), Math.max(ClickThemeDesign.adjustSize(24), height / 6));
            case FUTURISTIC -> 42;
            default -> 8;
        };
        int far = 0;
        for (int i = 0; i < count; i++) {
            String group = Modules.CATEGORIES.get(i);
            far = Math.max(far, first + i % columns * (panelW + gap) + state.offset(group).x + panelW + 12);
        }
        panLimit = futuristic ? 0 : Math.max(0, far - width);
        state.pan = Math.clamp(state.pan, 0, panLimit);
        for (int i = 0; i < count; i++) {
            String group = Modules.CATEGORIES.get(i);
            Offset offset = state.offset(group);
            int x = first + i % columns * (panelW + gap) + offset.x - state.pan;
            if (futuristic) x = Math.clamp(x, 0, Math.max(0, width - panelW));
            int minY = futuristic ? top : 4;
            int y = Math.clamp(top + i / columns * rankHeight + offset.y, minY, Math.max(minY, height - header - 28));
            if (x + panelW < 0 || x >= width) continue;
            List<Module> items = modules(group);
            int row = moduleRow, content = 0;
            for (Module module : items) content += row + inlineHeight(module, row);
            boolean closed = state.collapsed.contains(group);
            int margin = futuristic ? 23 : panLimit > 0 ? 58 : design.theme == Glass.Theme.ADJUST ? 34 : 43;
            int limit = Math.max(header, height - y - margin);
            if (futuristic && ranks > 1) limit = Math.min(limit, rankHeight - 4);
            if (design.theme == Glass.Theme.ADJUST) limit = Math.min(limit, Math.round(height * .58f));
            int footer = switch (design.theme) {
                case NOVOLINE -> 1;
                case DIABLO -> 2;
                case ADJUST -> 3;
                default -> 5;
            };
            int h = closed ? header : Math.min(limit, header + content + footer);
            var column = new Area(x, y, panelW, h, group);
            layer = new Layer(column);
            layers.add(layer);
            var tab = control(HEADER, group, closed ? "+" : "−", x, y, panelW, header, false, false, group, () -> collapse(group));
            tab.right = () -> collapse(group);
            if (closed || h <= header + 2) continue;
            Area body = column.inset(futuristic ? 5 : 1, header, footer);
            int rowY = body.y - scroll(body, content);
            for (Module module : items) {
                if (body.row(rowY, row)) moduleControl(module, body.x, rowY, body.w, row, MODULE, false);
                rowY = inline(module, body, rowY + row, row, true);
            }
        }
        if (design.theme == Glass.Theme.WURST) for (Module module : state.expanded) {
            int index = Modules.CATEGORIES.indexOf(module.category());
            if (index < 0) continue;
            String name = "Settings:" + module.legacyName();
            Offset parent = state.offset(module.category()), offset = state.offset(name);
            int w = Math.min(wurstWidth(module, panelW), width - 8);
            int h = Math.min(Math.min(213, height - 48), header + 4 + settingsHeight(module, WURST_ROW, false));
            int categoryX = first + index * (panelW + gap) + parent.x - state.pan, next = categoryX + panelW + 5;
            int x = Math.clamp((next + w <= width ? next : categoryX - w - 5) + offset.x, 0, Math.max(0, width - w));
            int y = Math.clamp(state.anchors.getOrDefault(module, top + parent.y) + offset.y, 4, Math.max(4, height - h - 40));
            var panel = new Area(x, y, w, h, name);
            layer = new Layer(panel);
            layers.add(layer);
            control(HEADER, module.name(), "x", x, y, w, header, false, false, module.category(), () -> showModule(module));
            inspector = panel.inset(1, header, 2);
            settingsPane(module, inspector, WURST_ROW, false);
        }
        layer = base;
        layers.sort(Comparator.comparingInt(item -> state.order.indexOf(item.panel.name)));
        if (design.theme == Glass.Theme.ADJUST) {
            search(new Area((width - 180) / 2, height - 41, 180, 18, "Search"), "Search...");
            if (panLimit > 0) panelPan = new Area(10, height - 48, width - 20, 7, "Adjust horizontal scroll");
            return;
        }
        if (design.theme == Glass.Theme.DIABLO)
            button("Configs", width - 205, height - 25, 197, 20, () -> minecraft.gui.setScreen(new ToolScreen.Profiles(this)));
        if (panLimit <= 0) return;
        int[] tabs = Modules.CATEGORIES.stream().mapToInt(group -> tabWidth(group, COMPACT)).toArray();
        int total = java.util.Arrays.stream(tabs).sum(), used = 0;
        for (int i = 0; i < Modules.CATEGORIES.size(); i++) {
            int pos = first + i * (panelW + gap);
            String group = Modules.CATEGORIES.get(i);
            int left = 24 + (width - 48) * used / total, right = 24 + (width - 48) * (used += tabs[i]) / total;
            control(TAB, group, "", left, height - 31, right - left - 2, 13, group.equals(state.category), false, group, () -> {
                state.category = group;
                state.pan = Math.clamp(pos - (width - panelW) / 2, 0, panLimit);
                rebuildWidgets();
            });
        }
    }

    private static final int WURST_ROW = 13;

    /** Wide enough for every setting of the module, like Wurst sizes its windows. */
    private int wurstWidth(Module module, int minimum) {
        int wanted = Math.max(minimum, font.width(module.name()) + 20);
        for (Option option : module.options()) {
            if (!option.visible() || option.text()) continue;
            int label = font.width(option.label());
            wanted = Math.max(wanted, option.numeric() ? label + font.width(option.display()) + 18
                    : isSwitch(option) ? label + 22 : option.color() ? label + 40 : option.editableText() ? label + 14
                    : label + 30 + Math.min(90, option.choices().stream().mapToInt(font::width).max().orElse(0)));
        }
        return Math.min(wanted, 210);
    }

    /** The topmost dropdown panel under the mouse, or everything behind the panels. */
    private Layer layerAt(double x, double y) {
        for (Layer item : layers.reversed()) if (item.panel.contains(x, y)) return item;
        return base;
    }

    private void raise(String panel) {
        state.order.remove(panel);
        state.order.add(panel);
        layers.sort(Comparator.comparingInt(item -> state.order.indexOf(item.panel.name)));
    }

    @Override public java.util.Optional<net.minecraft.client.gui.components.events.GuiEventListener> getChildAt(double x, double y) {
        if (layers.isEmpty()) return super.getChildAt(x, y);
        Layer top = layerAt(x, y);
        for (var child : children())
            if (child.isMouseOver(x, y) && (top == base ? layers.stream().noneMatch(item -> item.widgets.contains(child)) : top.widgets.contains(child)))
                return java.util.Optional.of(child);
        return java.util.Optional.empty();
    }

    private void collapse(String group) {
        if (!state.collapsed.remove(group)) state.collapsed.add(group);
        rebuildWidgets();
    }

    private void skeet() {
        rail = 50;
        int step = Math.min(50, (frame.h - 6) / Modules.CATEGORIES.size());
        for (int i = 0; i < Modules.CATEGORIES.size(); i++)
            tab(Modules.CATEGORIES.get(i), frame.x + 3, frame.y + 3 + step * i, rail - 6, step - 5, false);
        list = new Area(frame.x + rail + 8, frame.y + 5, frame.w - rail - 15, frame.h - 10, "Modules");
        var visible = modules(state.category);
        int row = 15, settingsRow = 18, cell = (list.w - 5) / 2;
        int[] heights = {0, 0};
        for (int i = 0; i < visible.size(); i++) heights[i & 1] += row + 5 + inlineHeight(visible.get(i), settingsRow);
        int offset = scroll(list, Math.max(heights[0], heights[1]));
        int[] y = {list.y - offset, list.y - offset};
        for (int i = 0; i < visible.size(); i++) {
            Module module = visible.get(i);
            int side = i & 1, x = list.x + side * (cell + 5);
            int cardHeight = row + inlineHeight(module, settingsRow);
            if (y[side] + cardHeight > list.y && y[side] < list.bottom())
                layer.cards.add(new ModuleCard(module, new Area(x, y[side], cell, cardHeight, "Skeet card"), list, side));
            if (list.row(y[side], row)) moduleControl(module, x, y[side], cell, row, MODULE, false);
            var lane = new Area(x, list.y, cell, list.h, "Lane");
            y[side] = inline(module, lane, y[side] + row, settingsRow, false) + 5;
        }
    }

    private void neverLose() {
        rail = frame.w < 430 ? 100 : 128;
        int x = frame.x, y = frame.y;
        label(SMALL_BOLD, "Neverlose", x + 39, y + 9, rail - 44, 14, 0xfff0f2f6);
        label(COMPACT, "Vibe Client", x + 39, y + 23, rail - 44, 12, design.muted);
        boolean spacious = frame.h >= 330;
        int categoryY = y + (spacious ? 70 : 50), categoryStep = spacious
                ? Math.min(27, Math.max(12, (frame.h - 139) / Modules.CATEGORIES.size()))
                : Math.max(12, (frame.h - 98) / Modules.CATEGORIES.size());
        if (spacious) label(TINY, "GAMEPLAY", x + 13, categoryY - 17, rail - 24, 13, design.muted);
        for (String group : Modules.CATEGORIES) {
            if (spacious && group.equals("Client")) {
                categoryY += 23;
                label(TINY, "WORKSPACE", x + 13, categoryY - 17, rail - 24, 13, design.muted);
            }
            tab(group, x + 6, categoryY, rail - 12, categoryStep - 2, false);
            categoryY += categoryStep;
        }
        account = new Area(x + 6, frame.bottom() - 40, rail - 12, 34, "Account");
        int left = x + rail + 10, space = frame.right() - left - 12;
        int configWidth = Math.min(158, Math.max(70, space / 3));
        if (space - configWidth >= 53) {
            control(TOOL, VibeFabric.activeProfile(), "config", left, y + 10, configWidth, 24, false, false, "",
                    () -> minecraft.gui.setScreen(new ToolScreen.Profiles(this)));
            left += configWidth + 7;
        }
        search(new Area(left, y + 10, frame.right() - left - 12, 24, "Search"), "Search");
        list = new Area(x + rail + 10, y + ClickThemeDesign.NEVERLOSE_BAR + 7, space + 7, frame.h - ClickThemeDesign.NEVERLOSE_BAR - 17, "Modules");
        neverLoseCards(modules(state.category));
    }

    private void neverLoseCards(List<Module> visible) {
        int columns = list.w >= 407 ? 2 : 1, gap = 10, cardW = (list.w - 7 - (columns - 1) * gap) / columns;
        int[] heights = new int[columns];
        List<ModuleCard> cards = new ArrayList<>();
        for (Module module : visible) {
            int column = columns == 1 || heights[0] <= heights[1] ? 0 : 1;
            int h = 51 + inlineHeight(module, 28);
            var bounds = new Area(list.x + column * (cardW + gap), heights[column], cardW, h, "NeverLose card");
            cards.add(new ModuleCard(module, bounds, list, column));
            heights[column] += h + 12;
        }
        int offset = scroll(list, java.util.Arrays.stream(heights).max().orElse(0));
        for (ModuleCard card : cards) {
            Module module = card.module;
            int top = list.y + card.bounds.y - offset, x = card.bounds.x, bottom = top + card.bounds.h;
            if (bottom <= list.y || top >= list.bottom()) continue;
            var lane = new Area(x, list.y, cardW, list.h, "NeverLose lane");
            layer.cards.add(new ModuleCard(module, new Area(x, top + 19, cardW, card.bounds.h - 19, card.bounds.name), lane, card.lane));
            boolean expandable = editorRow(module) || module.options().stream().anyMatch(Option::visible);
            if (lane.row(top, 18)) {
                var header = control(HEADER, module.name().toUpperCase(Locale.ROOT),
                        expandable ? inlineOpen(module) ? "⌃" : "⌄" : "",
                        x + 11, top, cardW - 19, 18, false, false, module.category(), () -> showModule(module));
                header.right = () -> showModule(module);
                if (module.enabled() != null) header.middle = () -> captureKey(module);
                header.hint = module;
            }
            if (lane.row(top + 19, 28)) {
                if (module.enabled() != null) {
                    label(SMALL, "Enabled", x + 11, top + 19, cardW - 97, 28, design.text);
                    keyButton(module, x + cardW - 82, top + 25, 40, 16);
                    var toggle = control(TOGGLE, "Enabled", "", x + cardW - 36, top + 26, 26, 14,
                            displayEnabled(module), displayEnabled(module), module.category(), () -> toggle(module));
                    toggle.motionKey = module;
                } else if (hasEditor(module)) button("Open editor", x + 10, top + 24, cardW - 20, 18, () -> openModule(module));
            }
            inline(module, lane.inset(7, 0, 0), top + 47, 28, false);
        }
    }

    private void xanax() {
        int x = frame.x, y = frame.y, w = frame.w;
        label(COMPACT, "Xanax", x + 7, y + 2, 100, 12, design.accent);
        String timestamp = XANAX_TIME.format(java.time.ZonedDateTime.now());
        label(COMPACT, "v" + VERSION + " [" + timestamp + "]", x + 7, y + 14, w - 14, 11, design.text);
        horizontalTabs(x + 6, y + 34, w - 12, 29, true);
        int paneY = y + (frame.h < 240 ? 69 : 81), margin = w < 400 ? 14 : 24;
        int gap = w < 400 ? 20 : 36, pane = (w - margin * 2 - gap) / 2;
        list = new Area(x + margin, paneY, pane, frame.bottom() - paneY - 22, "Modules");
        inspector = new Area(list.right() + gap, paneY, pane, list.h, "Settings");
        label(COMPACT, "Modules", list.x + 7, list.y - 7, 52, 14, design.text);
        label(COMPACT, "Settings", inspector.x + 7, inspector.y - 7, 51, 14, design.text);
        List<Module> items = modules(state.category);
        chooseValid(items);
        moduleList(items, list.inset(6, 10, 4), 20, true);
        if (state.selected != null) settingsPane(state.selected, inspector.inset(6, 10, 4), 20, false);
        int configX = frame.right() + 32;
        if (width - configX >= 180) {
            profileBox = new Area(configX, y + 30, Math.min(198, width - configX - 8), Math.min(240, frame.h - 37), "Configs");
            label(BOLD, "Configs", profileBox.x + 9, profileBox.y + 7, profileBox.w - 18, 19, design.text);
            button("Local profiles", profileBox.x + 10, profileBox.y + 32, profileBox.w - 20, 19,
                    () -> minecraft.gui.setScreen(new ToolScreen.Profiles(this)));
        } else button("Configs", frame.right() - 78, frame.bottom() - 19, 62, 16,
                () -> minecraft.gui.setScreen(new ToolScreen.Profiles(this)));
    }

    private void augustus() {
        int x = frame.x, y = frame.y;
        int bar = ClickThemeDesign.AUGUSTUS_BAR;
        var face = ClickThemeDesign.AUGUSTUS;
        rail = Math.clamp(frame.w / 5, 84, 112);
        label(face, "ClickGUI", x + 8, y, frame.w - 60, bar, design.text);
        control(ICON, "□", "", frame.right() - 46, y, 23, bar, false, false, "", this::maximizeWorkspace);
        control(ICON, "×", "", frame.right() - 23, y, 23, bar, false, false, "", this::onClose);
        int first = x + rail + 8, tabX = first, tabY = y + bar + 8, right = frame.right() - 8;
        for (String group : Modules.CATEGORIES) {
            int tabW = (int)Math.ceil(face.width(group.toUpperCase(Locale.ROOT)));
            if (tabX > first && tabX + tabW > right) { tabX = first; tabY += 16; }
            tab(group, tabX, tabY, tabW, 14, true);
            tabX += tabW + 15;
        }
        list = new Area(x + 6, y + bar + 6, rail - 11, frame.h - bar - 12, "Modules");
        int line = tabY + 21;
        inspector = new Area(first, line + 4, right - first, Math.max(1, frame.bottom() - line - 10), "Settings");
        List<Module> items = modules(state.category);
        chooseValid(items);
        int listTop = list.y - scroll(list, items.size() * 13);
        for (Module module : items) {
            if (list.row(listTop, 12)) moduleControl(module, list.x, listTop, list.w - 4, 12, MODULE, true);
            listTop += 13;
        }
        Module module = state.selected;
        if (module == null) return;
        var title = ClickThemeDesign.AUGUSTUS_TITLE;
        int reset = (int)Math.ceil(face.width("Reset"));
        label(title, module.name() + ":", first, inspector.y, inspector.w - reset - 8, 14, design.accent);
        control(LINK, "Reset", "", right - reset, inspector.y, reset + 1, 14, false, false, "", () -> {
            resetSettings(module);
            saved();
        });
        int at = first, row = inspector.y + 15;
        if (module.enabled() != null) {
            String key = "Key: " + (bindCapture == module ? "..." : VibeFabric.moduleKeyLabel(module).equals("Unbound") ? "None" : VibeFabric.moduleKeyLabel(module));
            int keyW = (int)Math.ceil(face.width(key)) + 1;
            control(LINK, key, "", at, row, keyW, 13, bindCapture == module, false, "", () -> captureKey(module));
            at = Math.max(at + keyW + 16, first + 100);
            String shown = "ShowInArrayList: ";
            int shownW = (int)Math.ceil(face.width(shown));
            boolean visible = modules.arrayVisible(module);
            if (at + shownW + 30 < right) {
                label(face, shown, at, row, shownW + 2, 13, design.text);
                control(TOGGLE, Boolean.toString(visible), "", at + shownW, row, (int)Math.ceil(face.width(Boolean.toString(visible))) + 1, 13,
                        visible, visible, "", () -> { modules.toggleArrayVisibility(module); saved(); });
            }
            row += 15;
        }
        inspector = new Area(first, row, right - first, Math.max(1, frame.bottom() - row - 7), "Settings");
        settingsPane(module, inspector, 15, false);
    }

    private void latest() {
        int x = frame.x, y = frame.y, bar = ClickThemeDesign.LATEST_BAR;
        var face = ClickThemeDesign.LATEST;
        if (state.minimized) frame = new Area(x, y, frame.w, bar, "Frame");
        rail = Math.clamp(frame.w * 19 / 100, 86, 124);
        int right = frame.right(), buttons = right - 62;
        control(ICON, "Minimize", "", buttons, y + 5, 18, 16, false, false, "", () -> { state.minimized = !state.minimized; rebuildWidgets(); });
        control(ICON, "Maximize", "", buttons + 20, y + 5, 18, 16, false, false, "", () -> { state.minimized = false; maximizeWorkspace(); });
        control(ICON, "Close", "", buttons + 40, y + 5, 18, 16, false, false, "", this::onClose);
        String configs = "Configs";
        int first = x + 27, content = 13 + (int)Math.ceil(face.width(configs)) + 12;
        for (String group : Modules.CATEGORIES) content += (int)Math.ceil(face.width(group)) + 13;
        int searchW = Math.clamp(buttons - 8 - first - content - 8, 78, 130), end = buttons - 8 - searchW - 6;
        breezeTabs = new Area(first, y + 4, end - first, bar - 8, "Augustus categories");
        breezeTabLimit = Math.max(0, content - breezeTabs.w);
        state.breezeTab = Math.clamp(state.breezeTab, 0, breezeTabLimit);
        int at = first - state.breezeTab;
        for (String group : Modules.CATEGORIES) {
            int w = (int)Math.ceil(face.width(group)) + 12;
            if (at + w > first && at < end) {
                tab(group, at, y + 5, w, bar - 10, false);
                controls.getLast().clip = breezeTabs;
            }
            at += w + 1;
        }
        int divider = at + 5;
        if (divider > first && divider < end) separators.add(new Area(divider, y + 8, 1, bar - 16, "Divider"));
        at += 11;
        if (at < end) control(TAB, configs, "", at, y + 5, (int)Math.ceil(face.width(configs)) + 12, bar - 10, false, false, "",
                () -> minecraft.gui.setScreen(new ToolScreen.Profiles(this))).clip = breezeTabs;
        search(new Area(buttons - 8 - searchW, y + 5, searchW, bar - 10, "Search"), "Search modules & settings");
        if (state.minimized) return;
        list = new Area(x + 4, y + bar + 5, rail - 6, frame.h - bar - 10, "Modules");
        List<Module> items = modules(state.category);
        chooseValid(items);
        int step = 17, top = list.y - scroll(list, items.size() * step);
        for (Module module : items) {
            if (top + step > list.y && top < list.bottom()) {
                moduleControl(module, list.x, top, list.w - 5, step - 1, MODULE, true);
                controls.getLast().clip = list;
            }
            top += step;
        }
        Module module = state.selected;
        int cx = x + rail + 10, cw = right - cx - 10, cy = y + bar + 7;
        if (module == null) {
            label(face, "No matches", cx, cy, cw, 16, design.muted);
            return;
        }
        int edge = cx + cw;
        if (module.enabled() != null) {
            var toggle = control(TOGGLE, "Enabled", "", edge - 21, cy + 3, 21, 11, displayEnabled(module), displayEnabled(module), module.category(), () -> toggle(module));
            toggle.motionKey = module;
            edge -= 28;
        }
        int dots = edge - 14;
        control(ICON, "More", "", dots, cy + 1, 14, 15, false, false, "", () -> { state.more = !state.more; rebuildWidgets(); });
        edge -= 19;
        if (module.enabled() != null) {
            String key = bindCapture == module ? "..." : VibeFabric.moduleKeyLabel(module).equals("Unbound") ? "None" : VibeFabric.moduleKeyLabel(module);
            int keyW = Math.max(16, (int)Math.ceil(ClickThemeDesign.LATEST_SMALL.width(key)) + 10);
            control(VALUE, key, "", edge - keyW, cy + 2, keyW, 13, bindCapture == module, false, "", () -> captureKey(module));
            edge -= keyW + 5;
            int keyLabel = (int)Math.ceil(face.width("Key")) + 1;
            label(face, "Key", edge - keyLabel, cy + 2, keyLabel + 1, 13, design.text);
            edge -= keyLabel + 6;
        }
        label(ClickThemeDesign.LATEST_TITLE, module.name(), cx, cy, edge - cx, 17, 0xfff4f4f4);
        label(ClickThemeDesign.LATEST_SMALL, module.description(), cx, cy + 17, cw, 11, design.muted);
        inspector = new Area(cx, cy + 34, cw + 7, Math.max(1, frame.bottom() - cy - 41), "Settings");
        settingsPane(module, inspector, 19, false);
        if (!state.more) return;
        List<Runnable> actions = new ArrayList<>();
        List<String> names = new ArrayList<>();
        if (module.enabled() != null) {
            names.add(modules.arrayVisible(module) ? "Hide in Array List" : "Show in Array List");
            actions.add(() -> modules.toggleArrayVisibility(module));
        }
        names.add("Reset settings");
        actions.add(() -> resetSettings(module));
        int menuW = 12 + (int)Math.ceil(names.stream().mapToDouble(face::width).max().orElse(60)) + 6;
        var menu = new Area(Math.min(dots + 14, frame.right() - 6) - menuW, cy + 18, menuW, names.size() * 16 + 6, "More");
        layer = new Layer(menu);
        layers.add(layer);
        for (int i = 0; i < names.size(); i++) {
            Runnable action = actions.get(i);
            control(LINK, names.get(i), "", menu.x + 3, menu.y + 3 + i * 16, menu.w - 6, 15, false, false, "", () -> {
                state.more = false;
                action.run();
                saved();
            });
        }
        layer = base;
    }

    private void resetSettings(Module module) {
        module.options().stream().filter(option -> option.visible() && !option.text() && option != modules.theme).forEach(Option::reset);
    }

    private void latestSetting(Option option, int x, int y, int w, int h, String group) {
        var face = ClickThemeDesign.LATEST;
        int right = x + w, box = Math.min(110, w * 2 / 5);
        if (option.multi()) {
            control(GROUP, option.label(), "", x, y, w, h, expanded == option, false, group,
                    () -> { expanded = expanded == option ? null : option; rebuildWidgets(); });
            return;
        }
        int labelRight = right - 24;
        if (option.numeric()) {
            int valueWidth = Math.max(34, (int)Math.ceil(ClickThemeDesign.LATEST_SMALL.width(option.display())) + 12) + 7;
            int trackRight = right - valueWidth, trackLeft = Math.max(x + w * 2 / 5, trackRight - 120);
            if (trackRight - trackLeft >= 6) layer.gauges.add(new Gauge(option, trackLeft, trackRight, y + h / 2, h / 2, y, h, valueWidth, group, false, false));
            labelRight = trackLeft - 8;
        } else if (isSwitch(option)) {
            var toggle = control(TOGGLE, "", "", right - 17, y + (h - 9) / 2, 17, 9, option.on(), option.on(), group, () -> { option.adjust(1); saved(); });
            toggle.motionKey = option;
            toggle.setTooltip(Tooltip.create(Component.literal(option.label())));
        } else if (option.color()) {
            var swatch = control(SWATCH, option.label(), "", right - 24, y + (h - 11) / 2, 24, 11, false, false, "", () -> openColorPicker(option, right, y + h));
            swatch.swatch = option;
            labelRight = right - 30;
        } else if (option.editableText()) {
            edit(option, right - box, y + (h - 14) / 2, box, 14);
            labelRight = right - box - 5;
        } else {
            int top = y + (h - 13) / 2;
            control(VALUE, option.display(), "⌄", right - box, top, box, 13, modePopup != null && modePopup.option == option, false, group, () -> {
                if (!opensElsewhere(option)) openModePopup(option, right - box, top + 14, box);
            });
            labelRight = right - box - 5;
        }
        label(face, keyed(face, option.label(), option, null, labelRight - x), x, y, labelRight - x, h, design.text);
    }

    /** One word of a mode setting: b4 writes every mode after the name, separated by commas. */
    private record Word(String value, int x, int line, int w) { }

    private static boolean written(Option option) { return !option.choices().isEmpty() && !option.color() && option.choices().size() <= 24; }

    private List<Word> words(Option option, int width) {
        var face = ClickThemeDesign.AUGUSTUS;
        int start = (int)Math.ceil(face.width(keyed(face, option.label(), option, null, width) + ": ")), comma = (int)Math.ceil(face.width(", ")), x = start, line = 0;
        if (start > width / 2) { x = start = 10; line = 1; }
        List<Word> words = new ArrayList<>();
        for (String value : option.choices()) {
            int w = (int)Math.ceil(face.width(keyed(face, value, option, value, width))) + 1;
            if (x > start && x + w > width) { x = start; line++; }
            words.add(new Word(value, x, line, Math.min(w, width - x)));
            x += w + comma;
        }
        return words;
    }

    private void writtenModes(Option option, Area area, int y, String group) {
        var face = ClickThemeDesign.AUGUSTUS;
        int x = area.x, width = area.w - 8;
        if (area.row(y, 12)) label(face, keyed(face, option.label(), option, null, width) + ":", x, y, width, 12, design.text);
        bindRow(option, null, area, x, y, width, 12);
        var words = words(option, width);
        for (int i = 0; i < words.size(); i++) {
            Word word = words.get(i);
            int top = y + word.line * 12;
            if (!area.row(top, 12)) continue;
            bindRow(option, word.value, area, x + word.x, top, word.w, 12);
            control(LINK, keyed(face, word.value, option, word.value, word.w), "", x + word.x, top, word.w, 12, option.selected(word.value), false, group, () -> {
                option.toggle(word.value);
                saved();
            });
            if (i < words.size() - 1) label(face, ",", x + word.x + word.w, top, 8, 12, design.text);
        }
    }

    private void augustusSetting(Option option, int x, int y, int w, int h, String group) {
        var face = ClickThemeDesign.AUGUSTUS;
        String name = keyed(face, option.label(), option, null, w * 3 / 5 - 8) + ": ";
        int labelW = Math.min((int)Math.ceil(face.width(name)), w * 3 / 5), at = x + labelW + 1;
        label(face, name, x, y, labelW + 1, h, design.text);
        if (option.numeric()) {
            int valueWidth = (int)Math.ceil(face.width(option.display())) + 8;
            int right = Math.min(at + 104, x + w - valueWidth);
            if (right - at >= 6) layer.gauges.add(new Gauge(option, at, right, y + h / 2, h / 2, y, h, valueWidth, group, false, false));
        } else if (isSwitch(option)) {
            String value = option.on() ? "true" : "false";
            var toggle = control(TOGGLE, value, "", at, y, (int)Math.ceil(face.width(value)) + 1, h, option.on(), option.on(), group,
                    () -> { option.adjust(1); saved(); });
            toggle.setTooltip(Tooltip.create(Component.literal(option.label())));
        } else if (option.color()) {
            var swatch = control(SWATCH, option.label(), "", at, y + (h - 10) / 2, 26, 10, false, false, "",
                    () -> openColorPicker(option, at + 26, y + h));
            swatch.swatch = option;
        } else if (option.editableText()) edit(option, at, y + (h - 12) / 2, Math.max(20, x + w - at), 12);
        else {
            // Too many choices to write out. The full list opens beside the name.
            control(LINK, option.display(), "", at, y, x + w - at, h, option == expanded, false, group,
                    () -> { if (!opensElsewhere(option)) { expanded = expanded == option ? null : option; rebuildWidgets(); } });
        }
    }

    private void breeze() {
        int x = frame.x, y = frame.y;
        rail = Math.max(94, Math.min(164, frame.w * 22 / 100));
        label(LARGE_BOLD, "Vibe", x + 50, y + 10, rail - 57, 21, design.text);
        label(SMALL, "Breeze", x + 50, y + 30, rail - 57, 14, design.muted);
        boolean compact = frame.h < 300;
        int navWidth = rail - 20, navTop = y + (compact ? 56 : 64), navHeight = compact ? 22 : 24, navStep = compact ? 25 : 31;
        control(NAV, "Modules", "", x + 10, navTop, navWidth, navHeight, !state.themes, false, "modules", () -> selectCategory("All"));
        control(NAV, "Configs", "", x + 10, navTop + navStep, navWidth, navHeight, false, false, "configs",
                () -> minecraft.gui.setScreen(new ToolScreen.Profiles(this)));
        control(NAV, "Social", "", x + 10, navTop + 2 * navStep, navWidth, navHeight, false, false, "social",
                () -> minecraft.gui.setScreen(new FriendScreen(this)));
        control(NAV, "Themes", "", x + 10, navTop + 3 * navStep, navWidth, navHeight, state.themes, false, "themes", () -> {
            state.themes = true;
            state.selected = null;
            rebuildWidgets();
        });
        account = new Area(x + 9, frame.bottom() - (compact ? 60 : 80), rail - 18, compact ? 49 : 69, "Account");
        int footer = account.y + (compact ? 35 : 46), slot = account.w / 4, footerH = account.bottom() - footer;
        control(ICON, "Discord", "", account.x, footer, slot, footerH, false, false, "discord",
                () -> openBreezeLink("https://dsc.gg/vibe-skidder-club"));
        control(ICON, "Help", "", account.x + slot, footer, slot, footerH, false, false, "help",
                () -> openBreezeLink("https://skidderclub.xyz"));
        control(ICON, "Expand", "", account.x + slot * 2, footer, slot, footerH, false, false, "expand", this::maximizeWorkspace);
        control(ICON, "Close", "", account.x + slot * 3, footer, slot, footerH, false, false, "close", this::onClose);
        int cx = x + rail + 8, cw = frame.w - rail - 16;
        search(new Area(cx + Math.max(0, (cw - 204) / 2), y + 8, Math.min(204, cw), 34, "Search"), "Search...");
        if (state.themes) breezeThemes(cx, y + 53, cw);
        else if (state.selected == null) {
            breezeTabs(cx, y + 56, cw, 22);
            list = new Area(cx, y + 83, cw, frame.h - 95, "Modules");
            breezeCards(modules(state.category), list);
        } else {
            Module module = state.selected;
            control(VIBE_CARD, module.name(), module.description(), cx, y + 50, cw, 49,
                    displayEnabled(module), displayEnabled(module), module.category(), () -> toggle(module));
            control(ICON, "Back", "", cx + 1, y + 12, 24, 26, false, false, "back",
                    () -> { state.selected = null; rebuildWidgets(); });
            control(ICON, "Favorite", "", cx + cw - 38, y + 56, 32, 33, false, false,
                    state.favorites.contains(module) ? "star-filled" : "star", () -> {
                if (!state.favorites.remove(module)) state.favorites.add(module);
                rebuildWidgets();
            });
            inspector = new Area(cx + 2, y + 110, cw - 4, frame.h - 120, "Settings");
            settingsPane(module, inspector, 22, true);
        }
    }

    private void breezeThemes(int x, int y, int w) {
        label(BOLD, "Themes", x + 3, y, w - 100, 25, design.text);
        control(TOOL, "Bookmarked", "", x + w - 88, y + 2, 88, 21, state.bookmarked, false, "", () -> {
            state.bookmarked = !state.bookmarked;
            rebuildWidgets();
        });
        list = new Area(x, y + 31, w, frame.bottom() - y - 43, "Themes");
        var marks = breezeBookmarks();
        var palettes = java.util.Arrays.stream(dev.vibe.ui.clickgui.BreezePalette.values())
                .filter(palette -> !state.bookmarked || marks.contains(palette.label)).toList();
        if (palettes.isEmpty()) label(SMALL, "No bookmarked themes", x + 3, list.y, w, 20, design.muted);
        int columns = w >= 500 ? 3 : w >= 330 ? 2 : 1, gap = 8, cardW = (w - 4 - gap * (columns - 1)) / columns, cardH = 142;
        int rows = (palettes.size() + columns - 1) / columns, offset = scroll(list, Math.max(0, rows * (cardH + gap) - gap));
        for (int i = 0; i < palettes.size(); i++) {
            var palette = palettes.get(i);
            int left = x + i % columns * (cardW + gap), top = list.y + i / columns * (cardH + gap) - offset;
            if (top + cardH <= list.y || top >= list.bottom()) continue;
            boolean used = palette == design.breeze;
            var card = control(CHOICE, palette.label, "", left, top, cardW, cardH, used, false, "", () -> {
                modules.breezePalette.set(palette.label);
                saved();
            });
            card.clip = list;
            card.painter = (g, hot) -> breezeCard(g, palette, left, top, cardW, cardH, used, hot);
            var mark = control(ICON, "Bookmark " + palette.label, "", left + cardW - 25, top + 4, 21, 21,
                    marks.contains(palette.label), false, "bookmark", () -> {
                if (!marks.remove(palette.label)) marks.add(palette.label);
                modules.breezeBookmarks.set(String.join(",", marks));
                saved();
            });
            mark.clip = list;
        }
    }

    private Set<String> breezeBookmarks() {
        var marks = new java.util.LinkedHashSet<>(java.util.Arrays.asList(modules.breezeBookmarks.value().split(",")));
        marks.remove("");
        return marks;
    }

    /** A small Breeze window in the colours of the theme it stands for. */
    private void breezeCard(GuiGraphicsExtractor g, dev.vibe.ui.clickgui.BreezePalette theme, int x, int y, int w, int h, boolean used, boolean hot) {
        Glass.round(g, x, y, w, h, 9, used ? design.accent : hot ? design.border : design.raised);
        Glass.round(g, x + 1, y + 1, w - 2, h - 2, 8, design.surface | 0xff000000);
        Glass.round(g, x + 1, y + 1, w - 2, h - 2, 8, design.raised);
        left(g, SMALL, theme.label, x + 9, y + 3, w - 38, 22, design.text);
        int px = x + 7, py = y + 28, pw = w - 14, ph = 88;
        Glass.round(g, px, py, pw, ph, 5, theme.background);
        BreezeArtwork.draw(g, theme, px, py, pw, ph, 5, false);
        int side = pw * 34 / 100, top = py + 10, first = px + 9, second = first + side + 7, wide = px + pw - 9 - second;
        Glass.round(g, first, top, side, 68, 5, theme.raised);
        Glass.round(g, second, top, wide, 68, 5, theme.row);
        for (int i = 0; i < 3; i++) {
            Glass.round(g, first + 6, top + 7 + i * 10, Math.max(8, side - 18 - i * 3), 4, 2, theme.text);
            int bar = Math.max(10, wide - 24);
            Glass.round(g, second + 7, top + 8 + i * 14, bar, 4, 2, theme.muted);
            Glass.round(g, second + 7, top + 8 + i * 14, bar * (3 - i) / 4, 4, 2, theme.accent);
        }
        Glass.round(g, first + 6, top + 49, side - 12, 12, 4, theme.accent);
        Glass.round(g, second + wide - 25, top + 51, 18, 10, 5, theme.accent);
        Glass.round(g, second + wide - 15, top + 53, 6, 6, 3, theme.text);
        left(g, COMPACT, used ? "Selected" : "Use theme", x + 9, y + 117, w - 40, h - 118, used ? design.text : design.muted);
        if (used) SvgIconTextures.centered(g, "breeze", "check", x + w - 15, y + 117 + (h - 118) / 2f, 13, design.accent);
    }

    private void maximizeWorkspace() {
        state.maximized = !state.maximized;
        rebuildWidgets();
    }

    private void openBreezeLink(String address) {
        net.minecraft.client.gui.screens.ConfirmLinkScreen.confirmLinkNow(this, java.net.URI.create(address));
    }

    private void horizontalTabs(int x, int y, int w, int h, boolean uppercase) {
        var groups = new ArrayList<>(Modules.CATEGORIES);
        if (design.layout == Layout.XANAX) java.util.Collections.swap(groups, 1, 2);
        int[] tabs = groups.stream().mapToInt(group -> tabWidth(uppercase ? group.toUpperCase(Locale.ROOT) : group, COMPACT)).toArray();
        int total = java.util.Arrays.stream(tabs).sum(), used = 0;
        for (int i = 0; i < tabs.length; i++) {
            int a = x + w * used / total, b = x + w * (used += tabs[i]) / total;
            tab(groups.get(i), a, y, b - a - 1, h, uppercase);
        }
    }

    private void breezeTabs(int x, int y, int w, int h) {
        var groups = new ArrayList<>(Modules.CATEGORIES);
        groups.addAll(List.of("Favorite", "All"));
        int content = 0;
        for (String group : groups) content += (int)Math.ceil(SMALL.width(group)) + 18;
        boolean overflow = content > w;
        breezeTabs = new Area(x, y, w, h, "Breeze categories");
        Area view = new Area(x + (overflow ? 14 : 0), y, w - (overflow ? 28 : 0), h, "Category strip");
        breezeTabLimit = Math.max(0, content - view.w);
        state.breezeTab = Math.clamp(state.breezeTab, 0, breezeTabLimit);
        if (overflow) {
            control(ICON, "‹", "", x, y, 13, h, false, false, "", () -> scrollBreezeTabs(-72));
            control(ICON, "›", "", view.right() + 1, y, 13, h, false, false, "", () -> scrollBreezeTabs(72));
        }
        int at = view.x - state.breezeTab;
        for (String group : groups) {
            int cell = (int)Math.ceil(SMALL.width(group)) + 14;
            if (at + cell > view.x && at < view.right()) {
                var button = control(TAB, group, "", at, y, cell, h, query.isBlank() && state.category.equals(group),
                        false, group, () -> selectCategory(group));
                button.clip = view;
            }
            at += cell + 4;
        }
    }

    private void scrollBreezeTabs(int amount) {
        state.breezeTab = Math.clamp(state.breezeTab + amount, 0, breezeTabLimit);
        rebuildWidgets();
    }

    private static int tabWidth(String label, LegacyMenuFont font) { return (int)Math.ceil(font.width(label)) + 18; }

    private void tab(String group, int x, int y, int w, int h, boolean uppercase) {
        control(TAB, uppercase ? group.toUpperCase(Locale.ROOT) : group, "", x, y, w, h,
                query.isBlank() && state.category.equals(group), false, group, () -> selectCategory(group));
    }

    private void selectCategory(String group) {
        state.category = group;
        state.selected = null;
        state.themes = false;
        expanded = null;
        modePopup = null;
        query = "";
        rebuildWidgets();
    }

    private void chooseValid(List<Module> items) {
        if (!items.contains(state.selected)) state.selected = items.isEmpty() ? null : items.getFirst();
    }

    private void search(Area area, String hint) {
        searchBox = area;
        int textLeft = searchInset();
        int textWidth = Math.max(8, area.w - textLeft - 8);
        int textY = area.y + Glass.capTop(area.h);
        boolean lava = design.layout == Layout.LAVALAMP;
        boolean reuse = priorSearch != null && priorSearch.getValue().equals(query) && priorSearch.getMessage().getString().equals(hint)
                && (priorSearch instanceof ViaFabricProtocolScreen.ProtocolSearch) == lava;
        search = addRenderableWidget(reuse ? priorSearch
                : lava ? new ViaFabricProtocolScreen.ProtocolSearch(font, area.x + textLeft, area.y, textWidth,
                        hint, SMALL, design.text, design.muted)
                : new EditBox(font, area.x + textLeft, textY, textWidth, 12, Component.literal(hint)));
        search.setRectangle(textWidth, lava ? area.h : 12, area.x + textLeft, lava ? area.y : textY);
        search.setBordered(false);
        search.setTextShadow(false);
        search.setTextColor(design.text);
        search.setMaxLength(80);
        if (!reuse) search.setValue(query);
        search.setResponder(value -> {
            query = value;
            state.scroll.keySet().removeIf(key -> key.startsWith("Search:"));
            if (design.layout == Layout.BREEZE) {
                state.selected = null;
                state.themes = false;
            }
            rebuildWidgets();
            setFocused(search);
            search.setFocused(true);
        });
    }

    private int searchInset() {
        return switch (design.layout) {
            case LAVALAMP -> 28;
            case BREEZE, NEVERLOSE -> 26;
            case LATEST -> 18;
            default -> 9;
        };
    }

    private List<Module> modules(String group) {
        return modules(group, query);
    }

    List<Module> modules(String group, String filter) {
        String term = filter.strip().toLowerCase(Locale.ROOT);
        boolean settings = design.layout == Layout.LATEST;
        boolean favorite = group.equals("Favorite");
        boolean all = group.equals("All") || favorite || !term.isEmpty() && design.layout != Layout.DROPDOWN;
        var stream = modules.all.stream().filter(module -> (all || module.category().equals(group)) && (!favorite || state.favorites.contains(module)));
        boolean ranked = design.layout == Layout.LAVALAMP || panelsActive() && design.theme == Glass.Theme.NANO;
        if (!term.isEmpty()) stream = stream.filter(module -> panelsActive() && !ranked
                ? dev.vibe.fabric.module.ModuleNames.nameScore(module, term) != Integer.MAX_VALUE
                : dev.vibe.fabric.module.ModuleNames.score(module, term) != Integer.MAX_VALUE
                        || settings && module.options().stream().anyMatch(option -> option.visible() && !option.text() && contains(option.label(), term)));
        if (modules.moduleSorting.value().equals("Alphabetic")) stream = stream.sorted(Comparator.comparing(Module::name, String.CASE_INSENSITIVE_ORDER));
        if (!term.isEmpty() && ranked)
            stream = stream.sorted(Comparator.comparingInt(module -> dev.vibe.fabric.module.ModuleNames.score(module, term)));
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

    private void breezeCards(List<Module> items, Area area) {
        int row = 43, gap = 5, top = area.y - scroll(area, items.size() * (row + gap));
        for (Module module : items) {
            if (top + row > area.y && top < area.bottom()) {
                moduleControl(module, area.x, top, area.w - 6, row, VIBE_CARD, false);
                controls.getLast().clip = area;
                var dots = control(ICON, "⋮", "", area.right() - 30, top + 2, 22, row - 4, false, false, "dots", () -> showModule(module));
                dots.clip = area;
            }
            top += row + gap;
        }
    }


    private void moduleControl(Module module, int x, int y, int w, int h, Role role, boolean selectOnPress) {
        boolean lava = design.layout == Layout.LAVALAMP;
        boolean selected = selectOnPress ? state.selected == module || design.layout != Layout.AUGUSTUS && design.layout != Layout.LATEST && (module == modules.clickGui || module == modules.targets.module) : displayEnabled(module);
        boolean hasSettings = module.options().stream().anyMatch(Option::visible);
        boolean originalSuffix = design.layout == Layout.SKEET || design.theme == Glass.Theme.FUTURISTIC;
        String label = bindCapture == module && !originalSuffix ? "Press a key" : module.name();
        String detail = "";
        if (lava) detail = String.join(", ", module.aliases());
        if (role == VIBE_CARD) detail = module.description();
        else if (originalSuffix) {
            String key = VibeFabric.moduleKeyLabel(module);
            detail = bindCapture == module ? "Press key" : (key.equals("Unbound") ? "" : "[" + key + "] ")
                    + (hasSettings ? state.expanded.contains(module) ? "−" : "+" : "");
        } else if (design.layout == Layout.DROPDOWN && design.theme != Glass.Theme.DIABLO && design.theme != Glass.Theme.PACKETV3 && hasSettings)
            detail = state.expanded.contains(module) ? "⌃" : "⌄";
        boolean arrow = design.theme == Glass.Theme.WURST && !detail.isEmpty();
        Control row = control(role, label, detail, x, y, w, h, selected, displayEnabled(module), module.category(), () -> {
            if (design.layout == Layout.AUGUSTUS && module.enabled() != null) {
                state.selected = module;
                toggle(module);
            } else if (design.layout == Layout.LATEST) {
                state.more = false;
                showModule(module);
            } else if (module.enabled() == null && hasEditor(module)
                    && (module != modules.targets.module || !selectOnPress || lava)) openModule(module);
            else if (!selectOnPress || lava) toggle(module);
            else showModule(module);
        });
        row.right = design.layout == Layout.LATEST && module.enabled() != null ? () -> toggle(module) : () -> showModule(module);
        if (module.enabled() != null) row.middle = () -> captureKey(module);
        row.motionKey = module;
        row.hint = module;
        if (arrow) control(ARROW, "Settings", "", x + w - 12, y, 12, h, state.expanded.contains(module), false, module.category(), () -> showModule(module));
        if (design.theme == Glass.Theme.ADJUST && module.enabled() != null) {
            int hit = Math.max(12, ClickThemeDesign.adjustSize(20));
            var eye = control(ICON, "Show in Array List", "", x + w - hit * 2, y, hit, h,
                    modules.arrayVisible(module), false, module.category(), () -> { modules.toggleArrayVisibility(module); saved(); });
            eye.setTooltip(Tooltip.create(Component.literal("Show in Array List")));
            eye.eye = row;
        }
    }

    private void showModule(Module module) {
        if (module.enabled() == null && hasEditor(module) && module.options().stream().noneMatch(Option::visible)) {
            openModule(module);
            return;
        }
        state.selected = module;
        expanded = null;
        modePopup = null;
        if ((design.layout == Layout.DROPDOWN || design.layout == Layout.SKEET || design.layout == Layout.NEVERLOSE)
                && (module.options().stream().anyMatch(Option::visible) || hasEditor(module)))
            if (!state.expanded.remove(module)) {
                state.expanded.add(module);
                if (design.theme == Glass.Theme.WURST) {
                    // The window opens beside its module, above every other one.
                    String name = "Settings:" + module.legacyName();
                    state.offsets.remove(name);
                    controls.stream().filter(item -> item.hint == module).findFirst().ifPresent(row -> state.anchors.put(module, row.getY()));
                    raise(name);
                }
            }
        rebuildWidgets();
    }

    void toggle(Module module) {
        if (module.enabled() != null) module.enabled().adjust(1);
        if (design.layout == Layout.LAVALAMP) {
            state.selected = module;
            expanded = null;
        }
        saved();
    }

    private int inlineHeight(Module module, int step) {
        if (design.theme == Glass.Theme.WURST || !inlineOpen(module)) return 0;
        return settingsHeight(module, step, design.theme == Glass.Theme.ADJUST);
    }

    private boolean inlineOpen(Module module) {
        return state.expanded.contains(module) || design.theme == Glass.Theme.ADJUST && !query.isBlank();
    }

    private int inline(Module module, Area area, int y, int step, boolean narrow) {
        int height = inlineHeight(module, step);
        if (height == 0) return y;
        if (design.layout == Layout.DROPDOWN && y + height > area.y && y < area.bottom()) {
            int inset = switch (design.theme) {
                case NOVOLINE, DIABLO, ADJUST -> 0;
                default -> 3;
            };
            layer.cards.add(new ModuleCard(module, new Area(area.x + inset, y, area.w - inset * 2, height, "Dropdown settings"), area, 0));
        }
        return settings(module, area, y, step, design.theme == Glass.Theme.ADJUST, narrow);
    }

    private boolean editorRow(Module module) {
        return hasEditor(module) && module != modules.espEditor && design.layout != Layout.LAVALAMP;
    }

    private int settingsHeight(Module module, int step, boolean title) {
        int height = title && module.enabled() != null ? step : 0;
        if (editorRow(module)) height += step;
        for (Option option : module.options()) {
            if (!option.visible() || option.text()) continue;
            height += settingHeight(option, step, inspectorWidth());
            if (option == inlineColor) height += inlinePickerHeight();
            if (option == expanded) height += option.choices().size() * choiceHeight(option, step) + (lavaGlass() ? 8 : 0);
        }
        return height;
    }

    private int inspectorWidth() { return inspector == null ? 0 : inspector.w - 8; }

    private int settingHeight(Option option, int fallback, int width) {
        if (design.layout == Layout.AUGUSTUS && written(option) && !isSwitch(option)) return (words(option, width).getLast().line + 1) * 12 + 3;
        return switch (design.theme) {
            case NOVOLINE -> option.editableText() ? 22 : 15;
            case DIABLO -> option.numeric() ? 12 : option.editableText() ? 24 : 15;
            case WURST -> option.numeric() || option.editableText() ? 25 : WURST_ROW;
            case SUIZIDEX, PACKETV3, FAN -> option.numeric() || option.editableText() ? 32 : 22;
            case ADJUST -> ClickThemeDesign.adjustSize(option.numeric() ? 24 : option.editableText() ? 34 : 18);
            case XANAX -> isSwitch(option) ? 20 : option.ranged() ? 56 : 40;
            case NEVERLOSE -> 28;
            case LAVALAMP -> frame.h < 285 ? fallback : isSwitch(option) ? 39 : option.color() ? 40 : option.numeric() ? 60 : 41;
            default -> fallback;
        };
    }

    private int choiceHeight(Option option, int fallback) {
        return switch (design.theme) {
            case NOVOLINE, DIABLO -> option.multi() ? 17 : 20;
            case WURST -> WURST_ROW;
            case PACKETV3, SUIZIDEX, FAN -> option.multi() ? 18 : 20;
            case SKEET, FUTURISTIC -> 13;
            case ADJUST -> ClickThemeDesign.adjustSize(18);
            case LAVALAMP -> 29;
            default -> fallback;
        };
    }

    static boolean isSwitch(Option option) {
        return option.choices().equals(List.of("Off", "On"));
    }

    private void settingsPane(Module module, Area area, int step, boolean title) {
        var section = new Area(area.x, area.y, area.w, area.h, "Settings:" + module.legacyName());
        settings(module, section, area.y - scroll(section, settingsHeight(module, step, title)), step, title, false);
    }

    private int settings(Module module, Area area, int y, int step, boolean header, boolean narrow) {
        if (header && module.enabled() != null) {
            if (area.row(y, step - 1)) {
                label(design.layout == Layout.EXPLORER ? XpTheme.TEXT : design.theme == Glass.Theme.ADJUST ? design.settingFont() : COMPACT, "Bind", area.x + 4, y, area.w / 2, step - 1, design.muted);
                keyButton(module, area.right() - Math.min(70, area.w / 2), y + 1, Math.min(68, area.w / 2 - 2), step - 3);
                if (design.layout == Layout.XANAX || design.layout == Layout.AUGUSTUS) {
                    control(TOGGLE, displayEnabled(module) ? "On" : "Off", "", area.x + 27, y + (step - 12) / 2, 14, 12,
                            displayEnabled(module), displayEnabled(module), module.category(), () -> toggle(module));
                }
            }
            y += step;
        }
        if (editorRow(module)) {
            if (area.row(y, step - 2)) button("Open editor", area.x + 3, y, area.w - 6, step - 2, () -> openModule(module));
            y += step;
        }
        for (Option option : module.options()) {
            if (!option.visible() || option.text()) continue;
            int row = settingHeight(option, step, inspectorWidth()), choice = choiceHeight(option, step);
            if (design.layout == Layout.NEVERLOSE && y > area.y && y < area.bottom()) separators.add(new Area(area.x + 3, y, area.w - 6, 1, "Separator"));
            if (design.layout == Layout.AUGUSTUS && written(option) && !isSwitch(option)) writtenModes(option, area, y, module.category());
            else if (area.row(y, row - 1)) setting(option, area.x + 3, y, area.w - 6,
                    design.layout == Layout.LAVALAMP ? row - 1 : row, narrow, module.category());
            bindRow(option, null, area, area.x, y, area.w, row);
            y += row;
            if (option == inlineColor) {
                int height = inlinePickerHeight();
                if (y + height > area.y && y < area.bottom()) {
                    var bounds = new Area(area.x + 4, y, area.w - 8, height, "Inline color picker");
                    layer.pickers.add(new InlinePicker(new ColorPicker(option, bounds, true, design.layout == Layout.LAVALAMP), area));
                }
                y += height;
            }
            if (option != expanded) continue;
            boolean lava = design.layout == Layout.LAVALAMP;
            if (lava) {
                int start = Math.max(area.y, y), end = Math.min(area.bottom(), y + choice * option.choices().size() + 8);
                if (end > start) choiceGroups.add(new Area(area.x, start, area.w, end - start, "Choices"));
                y += 4;
            }
            for (String value : option.choices()) {
                bindRow(option, value, area, area.x, y, area.w, choice);
                if (design.layout == Layout.LATEST) {
                    if (area.row(y, choice - 1)) {
                        int right = area.right() - 7;
                        label(ClickThemeDesign.LATEST, keyed(ClickThemeDesign.LATEST, value, option, value, area.w - 45), area.x + 11, y, area.w - 45, choice, design.text);
                        var toggle = control(TOGGLE, value, "", right - 17, y + (choice - 9) / 2, 17, 9, option.selected(value), option.selected(value),
                                module.category(), () -> { option.toggle(value); saved(); });
                        toggle.motionKey = option.label() + "/" + value;
                    }
                } else if (area.row(y, choice - 1)) control(lava ? PICK : design.layout == Layout.AUGUSTUS ? LINK : CHOICE,
                        keyed(design.settingFont(), value, option, value, area.w - 26), "", area.x + 5, y, area.w - 10, choice - 2,
                        option.selected(value), false, module.category(), () -> {
                            option.toggle(value);
                            if (!option.multi()) expanded = null;
                            saved();
                        });
                y += choice;
            }
            if (lava) y += 4;
        }
        return y;
    }

    private void edit(Option option, int x, int y, int w, int h) {
        var edit = new EditBox(font, x, y, w, h, Component.literal(option.label()));
        edit.setMaxLength(option.maxLength());
        edit.setValue(option.value());
        edit.setResponder(option::set);
        place(edit);
    }

    /** Rows of a Wurst settings window: a box, a slider under its name, or a name with a list beside it. */
    private void wurstSetting(Option option, int x, int y, int w, int h, String group) {
        y += 2;
        if (option.numeric()) {
            layer.gauges.add(new Gauge(option, x + 4, x + w - 4, y + 16, 6, y, h - 2, 0, group, true, false));
        } else if (option.editableText()) {
            label(null, option.label(), x, y, w, 10, design.text);
            edit(option, x + 1, y + 10, w - 2, 12);
        } else if (isSwitch(option)) {
            var toggle = control(TOGGLE, "", "", x, y, 11, 11, option.on(), option.on(), group, () -> { option.adjust(1); saved(); });
            toggle.hitbox = new Area(x, y, w, 11, "Boolean");
            label(null, keyed(null, option.label(), option, null, w - 13), x + 13, y, w - 13, 11, design.text);
        } else if (option.color()) {
            label(null, option.label(), x, y, w - 30, 11, design.text);
            int bottom = y + 11;
            var swatch = control(SWATCH, option.label(), "", x + w - 26, y, 26, 11, false, false, "", () -> openColorPicker(option, x + w, bottom));
            swatch.swatch = option;
        } else {
            int boxW = option.choices().stream().mapToInt(font::width).max().orElse(option.action() ? font.width(option.display()) : 0) + 18;
            boxW = Math.clamp(Math.min(boxW, w - font.width(option.label()) - 5), Math.min(44, w / 2), w * 2 / 3);
            int boxX = x + w - boxW, bottom = y + 11, wide = boxW;
            label(null, keyed(null, option.label(), option, null, w - boxW - 3), x, y, w - boxW - 3, 11, design.text);
            control(VALUE, option.display(), "⌄", boxX, y, boxW, 11, option == expanded || modePopup != null && modePopup.option == option, false, group, () -> {
                if (opensElsewhere(option)) return;
                if (!option.multi()) openModePopup(option, boxX, bottom, wide);
                else { expanded = expanded == option ? null : option; rebuildWidgets(); }
            });
        }
    }

    private void setting(Option option, int x, int y, int w, int h, boolean narrow, String group) {
        if (design.theme == Glass.Theme.WURST) {
            wurstSetting(option, x, y, w, h, group);
            return;
        }
        if (design.layout == Layout.LATEST) {
            latestSetting(option, x - 3, y, w - 1, h, group);
            return;
        }
        if (design.layout == Layout.AUGUSTUS) {
            augustusSetting(option, x - 3, y, w, h, group);
            return;
        }
        boolean never = design.layout == Layout.NEVERLOSE;
        boolean lava = design.layout == Layout.LAVALAMP;
        boolean compactBar = design.theme == Glass.Theme.NOVOLINE || design.theme == Glass.Theme.DIABLO;
        boolean stacked = design.layout == Layout.XANAX || narrow && !compactBar;
        boolean legacyText = design.layout == Layout.SKEET || design.theme == Glass.Theme.FUTURISTIC;
        var face = lava ? SMALL : design.settingFont();
        int controlW = design.layout == Layout.LAVALAMP
                ? Math.min(w / 2, Math.min(190, Math.max(90, Math.round(w * .46F))))
                : Math.min(102, Math.max(32, w / 2));
        if (option.editableText()) {
            boolean below = stacked || compactBar;
            label(face, option.label(), x + 1, y, below ? w - 4 : w - controlW - 4, below ? 12 : h, design.text);
            edit(option, below ? x + 4 : x + w - controlW, below ? y + h - 14 : y + Math.max(0, (h - 14) / 2), below ? w - 8 : controlW, 14);
        } else if (option.color()) {
            boolean adjust = design.theme == Glass.Theme.ADJUST;
            int preview = lava ? Math.min(72, w / 2) : compactBar || adjust ? Math.min(22, w / 3) : 28;
            label(face, option.label(), x + 1, y, w - preview - 3, h, design.text);
            int swatchHeight = lava ? Math.min(29, h - 2) : never ? 14 : h - 4;
            var swatch = control(SWATCH, option.label(), "", x + w - preview, y + (h - swatchHeight) / 2, preview, swatchHeight,
                    option == inlineColor, false, "", () -> {
                        if (adjust || lava) {
                            inlineColor = inlineColor == option ? null : option;
                            rebuildWidgets();
                            return;
                        }
                        openColorPicker(option, x + w, y + h);
                    });
            swatch.swatch = option;
        } else if (option.numeric()) {
            int trackLeft = lava ? x + 4 : compactBar ? x + 1 : stacked ? x + 5 : x + Math.max(32, w * 43 / 100);
            int valueWidth = lava ? option.ranged() ? 90 : 57
                    : never ? Math.max(44, (int)Math.ceil(COMPACT.width(option.display())) + 18)
                    : option.ranged() ? Math.max(42, (int)Math.ceil(COMPACT.width(option.display())) + 4) : 25;
            int trackRight = x + w - (compactBar ? 1 : stacked ? 6 : valueWidth);
            int trackY = y + (lava ? h - 8 : stacked ? h - Math.min(8, h / 3) : h / 2);
            if (trackRight - trackLeft >= 6) layer.gauges.add(new Gauge(option, trackLeft, trackRight, trackY, lava || stacked ? 5 : h / 2,
                    y, h, valueWidth, group, stacked, compactBar));
            if (lava) label(face, option.label(), x + 1, y, w - 4, h - 12, design.text);
            else if (!compactBar) label(face, option.label(), x + 1, y,
                    stacked ? w - valueWidth - 4 : trackLeft - x - 4, stacked ? Math.min(18, h / 2) : h, design.text);
        } else if (isSwitch(option)) {
            boolean inFront = design.layout == Layout.XANAX;
            int toggleW = lava ? 40 : never ? 26 : legacyText || narrow && !compactBar ? 25 : compactBar || inFront ? 13 : 31;
            int toggleH = Math.min(h - 2, lava ? 22 : never ? 14 : compactBar || inFront ? 11 : 15);
            label(face, keyed(face, option.label(), option, null, w - toggleW - 4), x + (inFront ? 21 : 1), y, w - toggleW - 4, h, design.text);
            var toggle = control(TOGGLE, legacyText ? option.on() ? "ON" : "OFF" : "", "",
                    inFront ? x + 3 : x + w - toggleW, y + (h - toggleH) / 2, toggleW, toggleH,
                    option.on(), option.on(), group, () -> { option.adjust(1); saved(); });
            toggle.motionKey = option;
            if (lava || design.layout == Layout.EXPLORER) toggle.hitbox = new Area(x, y, w, h, "Boolean");
            toggle.setTooltip(Tooltip.create(Component.literal(option.label())));
        } else {
            boolean beneath = design.layout == Layout.XANAX;
            int labelW = beneath ? w - 4 : w - controlW - 4;
            label(face, keyed(face, option.label(), option, null, labelW), x + 1, y, labelW, beneath ? 18 : h, design.text);
            int valueX = beneath ? x + 18 : x + w - controlW;
            int valueW = beneath ? w - 22 : controlW;
            int valueH = lava ? Math.min(27, h - 2) : beneath ? h - 21 : never ? 18 : h - 2;
            int valueY = lava || never ? y + (h - valueH) / 2 : beneath ? y + 19 : y + 1;
            var control = control(lava ? SELECT : VALUE, option.display(), never ? "⌄" : "", valueX, valueY, valueW, valueH,
                    option == expanded, false, group, () -> {
                if (opensElsewhere(option)) return;
                if ((design.theme == Glass.Theme.DIABLO || design.theme == Glass.Theme.ADJUST) && !option.multi()) cycle(option, 1);
                else if (!option.multi() && (design.theme == Glass.Theme.SUIZIDEX || design.theme == Glass.Theme.FAN
                        || never || design.layout == Layout.XANAX))
                    openModePopup(option, valueX, valueY + valueH, valueW);
                else if (legacyText && !option.multi()) cycle(option, 1);
                else { expanded = expanded == option ? null : option; rebuildWidgets(); }
            });
            if (!option.multi() && (design.theme == Glass.Theme.DIABLO || design.theme == Glass.Theme.ADJUST || legacyText))
                control.right = () -> cycle(option, -1);
        }
    }

    void openColorPicker(Option option, int right, int bottom) {
        if (design.theme == Glass.Theme.PHANTOM) {
            int size = Math.min(panelView.colorSize(), height - 12);
            picker = new ColorPicker(option, new Area(Math.clamp(right - size, 4, width - size - 4),
                    Math.clamp(bottom, 4, height - size - 4), size, size, "Color wheel"));
            picker.wheel = new PhantomWheel(picker.area.x, picker.area.y, size, option);
            return;
        }
        int h = option.hasOpacity() ? 132 : 116;
        picker = new ColorPicker(option, new Area(Math.clamp(right - 166, 6, Math.max(6, width - 173)),
                Math.clamp(bottom + 4, 6, Math.max(6, height - h - 6)), 166, h, "Color picker"));
    }

    private int inlinePickerHeight() { return design.layout == Layout.LAVALAMP ? 174 : ClickThemeDesign.adjustSize(108); }

    private void cycle(Option option, int direction) {
        option.adjust(direction);
        saved();
    }

    private int popupRow() { return design.theme == Glass.Theme.WURST ? 13 : 20; }

    private void openModePopup(Option option, int x, int y, int w) {
        int width = Math.min(this.width - 8, design.theme == Glass.Theme.WURST ? w : Math.max(116, w));
        int height = Math.min(this.height - 8, Math.min(206, option.choices().size() * popupRow() + 6));
        modePopup = new ModePopup(option,
                new Area(Math.clamp(x, 4, this.width - width - 4), Math.clamp(y, 4, this.height - height - 4), width, height, "Mode"), popupRow());
    }

    private void keyButton(Module module, int x, int y, int w, int h) {
        String label = bindCapture == module ? "Press a key" : VibeFabric.moduleKeyLabel(module);
        if (design.layout == Layout.NEVERLOSE) label = bindCapture == module ? "..." : label.equals("Unbound") ? "None" : label;
        control(VALUE, label, "", x, y, w, h, bindCapture == module, false, "", () -> captureKey(module));
    }

    public boolean blocksMovementInput() {
        return capturing() || dev.vibe.fabric.module.GuiMove.typing(this);
    }

    boolean hasEditor(Module module) {
        return module == modules.espEditor || module == modules.hudEditor || module == modules.keybindEditor || module == modules.inventoryEditor.module
                || module == modules.friendEditor || module == modules.client.statistics || module == modules.client.configEditor || module == modules.client.chatter
                || module == modules.visuals.blocks || module == modules.baseFinder.module || module == modules.builder.module || module == modules.targets.module || module == modules.visuals.customModels
                || module == modules.visuals.freecam || module == modules.nes.module || modules.isArcade(module) || module == modules.slots || modules.boardGames.forModule(module) != null;
    }

    void openModule(Module module) {
        Screen screen;
        if (module == modules.espEditor) screen = new EspEditorScreen(this);
        else if (module == modules.hudEditor) screen = HudEditor.create(this);
        else if (module == modules.keybindEditor) screen = new KeybindScreen(this);
        else if (module == modules.inventoryEditor.module) screen = new InventoryEditorScreen(this);
        else if (module == modules.friendEditor) screen = new FriendScreen(this);
        else if (module == modules.client.statistics) screen = ToolScreen.statisticsScreen(this);
        else if (module == modules.client.configEditor) screen = ToolScreen.profilesScreen(this);
        else if (module == modules.client.chatter) screen = new ChatterScreen(this);
        else if (module == modules.visuals.blocks) screen = new ToolScreen.Blocks(this);
        else if (module == modules.baseFinder.module) screen = new ToolScreen.Blocks(this, modules.baseFinder);
        else if (module == modules.builder.module) screen = new BuildManagerScreen(this, modules.builder);
        else if (module == modules.targets.module) screen = new TargetManagerScreen(this, modules.targets);
        else if (module == modules.visuals.customModels) screen = new ToolScreen.Models(this);
        else if (module == modules.visuals.freecam) screen = new ToolScreen.Rig(this);
        else if (module == modules.nes.module) screen = new NesScreen(this, modules.nes);
        else if (modules.isArcade(module)) screen = new dev.vibe.fabric.arcade.ArcadeScreen(modules, module);
        else if (module == modules.slots) screen = new SlotsScreen(this);
        else if (modules.boardGames.forModule(module) != null) screen = new BoardGameScreen(this, modules.boardGames.forModule(module));
        else return;
        minecraft.gui.setScreen(screen);
    }

    private void toolbar() {
        int w = Math.min(width - 16, 219), x = (width - w) / 2, y = height - 19;
        int first = w * 40 / 100, second = w * 35 / 100;
        button(modules.theme.value(), x, y, first - 2, 16, this::showThemes);
        button("HUD Editor", x + first, y, second - 2, 16, () -> minecraft.gui.setScreen(HudEditor.create(this)));
        button("Tools", x + first + second, y, w - first - second, 16, () -> minecraft.gui.setScreen(new ToolScreen.Index(this)));
    }

    void showThemes() { modePopup = null; inlineColor = null; choosingTheme = true; rebuildWidgets(); }

    void addWorkspaceWidget(AbstractWidget widget) { addRenderableWidget(widget); }
    void refreshWorkspace() { rebuildWidgets(); }
    void xpMaximize() { state.maximized = !state.maximized; rebuildWidgets(); }
    void xpSettings(Module module, Area area) {
        int step = 17;
        var viewport = new Area(area.x, area.y, area.w, area.h, "Settings:" + module.legacyName());
        int size = settingsHeight(module, step, true);
        int gutter = size > area.h ? 7 : 0;
        var content = new Area(area.x, area.y, area.w - gutter, area.h, viewport.name);
        settings(module, content, area.y - scroll(viewport, size), step, true, false);
    }
    void xpNavigate() { expanded = null; rebuildWidgets(); }
    void xpFavorite(Module module) {
        if (!state.favorites.remove(module)) state.favorites.add(module);
        rebuildWidgets();
    }
    boolean xpFavoriteSelected(Module module) { return state.favorites.contains(module); }
    void captureKey(Module module) {
        SettingKeys.capture(null);
        bindCapture = module;
        rebuildWidgets();
    }
    /** Waits for the key of one setting, or of one choice of it. */
    boolean captureKey(Option option, String choice) {
        if (!SettingKeys.bindable(option, choice)) return false;
        bindCapture = null;
        SettingKeys.capture(new SettingKeys.Target(option, choice));
        rebuildWidgets();
        return true;
    }
    private boolean capturing() { return bindCapture != null || SettingKeys.capturing() != null; }
    /** Settings that open something of their own instead of a list. */
    boolean opensElsewhere(Option option) {
        if (option == modules.theme) showThemes();
        else return option.action() && captureKey(option, null);
        return true;
    }
    private void bindRow(Option option, String choice, Area area, int x, int y, int w, int h) {
        if (SettingKeys.bindable(option, choice)) layer.binds.add(new BindRow(new Area(x, y, w, h, "Key"), area, option, choice));
    }
    /** A name with its key behind it. The key stays readable when the name has to be cut. */
    static String keyed(LegacyMenuFont face, String text, Option option, String choice, int w) {
        String tag = SettingKeys.tag(option, choice);
        if (tag.isEmpty()) return text;
        text = dev.vibe.language.LanguageManager.translate(text);
        if (face != null) return face.fit(text, w - (int)Math.ceil(face.width(" " + tag)) - 1) + " " + tag;
        var font = net.minecraft.client.Minecraft.getInstance().font;
        return Glass.fit(font, text, w - font.width(" " + tag) - 1) + " " + tag;
    }
    private void finishCapture(InputConstants.Key key) {
        if (bindCapture != null) VibeFabric.setModuleKey(bindCapture, key);
        else {
            SettingKeys.set(SettingKeys.capturing(), key);
            VibeFabric.saveSettings();
        }
        bindCapture = null;
        SettingKeys.capture(null);
        capturedAt = System.nanoTime();
        rebuildWidgets();
    }
    boolean capturingKey(Module module) { return bindCapture == module; }
    private boolean codexActive() { return !choosingTheme && design != null && design.theme == Glass.Theme.CODEX; }
    private boolean metroActive() { return !choosingTheme && design != null && (design.theme == Glass.Theme.METRO || design.theme == Glass.Theme.WII); }
    private boolean panelsActive() { return !choosingTheme && design != null && (design.theme == Glass.Theme.NANO || design.theme == Glass.Theme.PHANTOM); }

    private void themePicker() {
        int w = Math.min(364, width - 28), h = Math.min(188, height - 20);
        frame = new Area((width - w) / 2, (height - h) / 2, w, h, "Themes");
        boolean desktop = design.layout == Layout.EXPLORER;
        label(desktop ? XpTheme.BOLD : BOLD, "ClickGUI theme", frame.x + 12, frame.y + 9, w - 24, 21, design.text);
        if (desktop) control(ICON, "Close", "", frame.right() - 11, frame.y - XpTheme.TITLE + 1, 12, 12, false, false, "", () -> {
            choosingTheme = false;
            rebuildWidgets();
        });
        var choices = modules.theme.choices();
        int rows = (choices.size() + 2) / 3;
        int cell = (w - 24) / 3, step = Math.max(12, (h - 39) / rows);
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

    int scroll(Area area, int size) {
        int limit = Math.max(0, size - area.h);
        scrollLimits.put(area, limit);
        scrollLayers.put(area, layer);
        return Math.clamp(state.scroll.getOrDefault(scrollKey(area), 0), 0, limit);
    }

    void saved() {
        VibeFabric.saveSettings();
        rebuildWidgets();
    }

    private void label(LegacyMenuFont font, String text, int x, int y, int w, int h, int color) {
        layer.labels.add(new Caption(font, text, x, y, w, h, color));
    }

    private Control control(Role role, String label, String detail, int x, int y, int w, int h,
                            boolean selected, boolean on, String group, Runnable action) {
        var control = place(new Control(role, label, detail, x, y, Math.max(1, w), Math.max(1, h),
                selected, on, group, action));
        control.home = layer;
        controls.add(control);
        return control;
    }

    /** Widgets of a panel are drawn with it, not with the screen's own list. */
    private <T extends AbstractWidget> T place(T widget) {
        if (layer == base) return addRenderableWidget(widget);
        layer.widgets.add(widget);
        return addWidget(widget);
    }

    private void button(String text, int x, int y, int w, int h, Runnable action) {
        control(TOOL, text, "", x, y, w, h, false, false, "", action);
    }

    @Override public void extractBackground(GuiGraphicsExtractor graphics) {
        if (metroActive()) {
            metro.background(graphics);
            return;
        }
        if (design.layout == Layout.EXPLORER) {
            if (minecraft.level == null) MenuBackdrops.draw(graphics);
            graphics.fill(0, 0, width, height, 0x48051931);
            return;
        }
        if (panelsActive() && design.theme == Glass.Theme.PHANTOM) {
            if (minecraft.level == null) MenuBackdrops.draw(graphics);
            graphics.fill(0, 0, width, height, panelView.searching() ? 0xe0000000 : 0x98040508);
            return;
        }
        if (design.theme == Glass.Theme.NANO) {
            if (minecraft.level == null) MenuBackdrops.draw(graphics);
            extractBlurredBackground(graphics);
            graphics.fill(0, 0, width, height, 0x5106050c);
            return;
        }
        if (codexActive()) {
            graphics.fill(0, 0, width, height, minecraft.level == null ? 0xff10111d : 0xb710111d);
            return;
        }
        if (minecraft.level == null) {
            if (design.layout == Layout.LAVALAMP) MenuBackdrops.draw(graphics);
            else graphics.fill(0, 0, width, height, 0xff161820);
        } else if (design.layout != Layout.LAVALAMP) {
            int color = switch (design.theme) {
                case NOVOLINE -> 0x78000000;
                case PACKETV3 -> 0x36000000;
                case FAN -> 0x660f1121;
                case FUTURISTIC -> 0xd00a1020;
                case BREEZE -> 0x28000000;
                case LATEST -> 0x30000000;
                case AUGUSTUS -> (VibeFabric.MODULES.augustusAlpha.number() / 2) << 24;
                case SKEET, NEVERLOSE -> 0xd90a0a0d;
                default -> 0x16000000;
            };
            if (design.theme == Glass.Theme.DIABLO) graphics.fillGradient(0, 0, width, height, 0x990e0e0e, 0);
            else graphics.fill(0, 0, width, height, color);
        }
        if (design.theme == Glass.Theme.FUTURISTIC) {
            for (int x = 0; x < width; x += 36) fill(graphics, x, 0, 1, height, 0x1100ffff);
            for (int y = 0; y < height; y += 36) fill(graphics, 0, y, width, 1, 0x1100ffff);
            int scanY = 42 + (int)((System.currentTimeMillis() / 18L) % Math.max(1, height - 42));
            fill(graphics, 0, scanY, width, 1, ClickThemeDesign.alpha(ClickThemeDesign.legacyAccent(.55f), 42));
        }
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        if (codexActive()) {
            codex.draw(g);
            super.extractRenderState(g);
            return;
        }
        long now = System.nanoTime();
        double elapsed = motionAt == 0 ? 1 : Math.clamp((now - motionAt) / 1e9, 0, .05);
        motionStep = (float)(1 - Math.exp(-16 * elapsed));
        motionAt = now;
        if (choosingTheme && design.layout == Layout.EXPLORER)
            XpTheme.window(g, "Display Properties", frame.x - 2, frame.y - 14, frame.w, frame.h, true);
        else if (choosingTheme && design.theme == Glass.Theme.WII) Wii.panel(g, frame.x, frame.y, frame.w, frame.h);
        else if (choosingTheme) Glass.panel(g, design.theme, frame.x, frame.y, frame.w, frame.h);
        else if (metroActive()) metro.draw(g);
        else if (panelsActive()) panelView.draw(g);
        else paintLayout(g);
        paintContents(g, base);
        super.extractRenderState(g);
        for (Layer item : layers) {
            g.nextStratum();
            Area panel = item.panel;
            design.column(g, panel.x, panel.y, panel.w, panel.h, panel.name);
            for (ModuleCard card : item.cards) paintCard(g, card);
            drawScrollbars(g, item);
            paintContents(g, item);
            for (AbstractWidget widget : item.widgets) widget.extractRenderState(g);
        }
        if (panelsActive() && picker == null) panelView.finish(g);
        else if (metroActive() && picker == null) metro.finish(g, design.hint());
        else moduleHint.draw(g, design.hint(), panelsActive() || choosingTheme || picker != null || modePopup != null || capturing()
                || draggingPanel != null || draggingScrollbar != null || draggingGauge != null || inlineDrag != null
                || dragPan || moveFrame || resizeFrame);
        if (picker != null) {
            g.nextStratum();
            picker.draw(g, design);
        }
        if (modePopup != null) {
            g.nextStratum();
            modePopup.draw(g, design);
        }
        if (!choosingTheme && design.layout != Layout.DROPDOWN && !state.maximized && !state.minimized && !(design.layout == Layout.EXPLORER && browser.minimized())) {
            int right = frame.right(), bottom = frame.bottom();
            if (design.layout == Layout.LAVALAMP) {
                int color = ClickThemeDesign.alpha(design.text, resizeGrip().contains(g.mouseX(), g.mouseY()) ? 240 : 170);
                HudPrimitives.line(g, right - 17, bottom - 8, right - 8, bottom - 17, 1.2f, color);
                HudPrimitives.line(g, right - 12, bottom - 8, right - 8, bottom - 12, 1.2f, color);
            } else for (int i = 0; i < 3; i++) {
                fill(g, right - 4 - 3 * i, bottom - 2, 2, 1, design.muted);
                fill(g, right - 2, bottom - 4 - 3 * i, 1, 2, design.muted);
            }
        }
    }

    private void paintContents(GuiGraphicsExtractor g, Layer item) {
        for (Caption c : item.labels) {
            if (c.font == null) ClickThemeDesign.plainText(g, c.text, c.x, c.y, c.w, c.h, c.color);
            else if (c.text.equals(",")) c.font.draw(g, c.text, c.x, c.y + (c.h - c.font.height("A")) / 2, c.color, "A");
            else if (!choosingTheme && (design.layout == Layout.DROPDOWN || design.layout == Layout.SKEET || design.layout == Layout.AUGUSTUS
                    || design.layout == Layout.LATEST))
                c.font.scroll(g, c.text, c.x, c.y, c.w, c.h, c.color, false);
            else left(g, c.font, c.text, c.x, c.y, c.w, c.h, c.color);
        }
        for (Gauge gauge : item.gauges) paintGauge(g, gauge);
        for (InlinePicker inline : item.pickers) {
            Area clip = inline.clip;
            g.enableScissor(clip.x, clip.y, clip.right(), clip.bottom());
            try { inline.picker.draw(g, design); }
            finally { g.disableScissor(); }
        }
    }

    private void paintCard(GuiGraphicsExtractor g, ModuleCard card) {
        Area a = card.bounds, clip = card.clip;
        g.enableScissor(clip.x, clip.y, clip.right(), clip.bottom());
        try {
            if (design.layout == Layout.DROPDOWN) design.settingBlock(g, a.x, a.y, a.w, a.h);
            else if (design.layout == Layout.NEVERLOSE) {
                Glass.round(g, a.x, a.y, a.w, a.h, 7, design.border);
                Glass.round(g, a.x + 1, a.y + 1, a.w - 2, a.h - 2, 6, design.raised);
            } else {
                int color = displayEnabled(card.module) ? ClickThemeDesign.alpha(ClickThemeDesign.legacyAccent(
                        Modules.CATEGORIES.indexOf(card.module.category()) * .2f + card.lane * .13f), 190) : design.border;
                fill(g, a.x, a.y, a.w, a.h, color);
                fill(g, a.x + 1, a.y + 1, a.w - 2, a.h - 2, 0xff161616);
            }
        } finally { g.disableScissor(); }
    }

    private void paintLayout(GuiGraphicsExtractor g) {
        if (design.layout == Layout.EXPLORER) {
            browser.draw(g);
            drawScrollbars(g, base);
            return;
        }
        design.frame(g, frame.x, frame.y, frame.w, frame.h, rail);
        if (design.theme == Glass.Theme.FUTURISTIC) paintFuturisticHeader(g);
        for (ModuleCard card : base.cards) paintCard(g, card);
        for (Area line : separators) fill(g, line.x, line.y, line.w, line.h, design.layout == Layout.LATEST ? 0xff444444 : 0xff1a1d24);
        if (searchBox != null) {
            if (design.layout == Layout.LAVALAMP)
                Glass.field(g, design.theme, searchBox.x, searchBox.y, searchBox.w, searchBox.h, search.isFocused());
            else if (design.layout == Layout.LATEST) {
                Glass.round(g, searchBox.x, searchBox.y, searchBox.w, searchBox.h, 4, search.isFocused() ? design.accent : 0xff444444);
                Glass.round(g, searchBox.x + 1, searchBox.y + 1, searchBox.w - 2, searchBox.h - 2, 3, 0xff292929);
                ClickThemeDesign.neverIcon(g, "search", searchBox.x + 10, searchBox.y + searchBox.h / 2f, 8, design.muted);
            }
            else if (design.layout == Layout.BREEZE || design.layout == Layout.NEVERLOSE) {
                int radius = design.layout == Layout.BREEZE ? 10 : 4;
                Glass.round(g, searchBox.x, searchBox.y, searchBox.w, searchBox.h, radius, design.border);
                Glass.round(g, searchBox.x + 1, searchBox.y + 1, searchBox.w - 2, searchBox.h - 2, radius - 1,
                        search.isFocused() ? design.raised : design.surface);
            }
            else {
                fill(g, searchBox.x, searchBox.y, searchBox.w, searchBox.h, design.border);
                fill(g, searchBox.x + 1, searchBox.y + 1, searchBox.w - 2, searchBox.h - 2, design.surface);
            }
            int textInset = searchInset();
            if (design.layout == Layout.BREEZE)
                SvgIconTextures.centered(g, "breeze", "search", searchBox.x + 14.5f, searchBox.y + searchBox.h / 2f, 17, design.muted);
            else if (design.layout == Layout.NEVERLOSE)
                ClickThemeDesign.neverIcon(g, "search", searchBox.x + 14, searchBox.y + searchBox.h / 2f, 12, design.muted);
            else if (design.layout == Layout.LAVALAMP) {
                int x = searchBox.x + 13, y = searchBox.y + searchBox.h / 2 - 1;
                HudPrimitives.ring(g, x, y, 4, design.muted);
                HudPrimitives.line(g, x + 3, y + 3, x + 7, y + 7, 1, design.muted);
            }
            if (design.layout != Layout.LAVALAMP && query.isBlank() && !search.isFocused())
                left(g, design.layout == Layout.LATEST ? ClickThemeDesign.LATEST : SMALL, search.getMessage().getString(), searchBox.x + textInset, searchBox.y,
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
        if (design.layout == Layout.LATEST) {
            Glass.round(g, frame.x + 6, frame.y + 5, 16, 16, 8, 0xff10283a);
            LegacyMenuPaint.espBox(g, frame.x + 6.5f, frame.y + 5.5f, 15, 15, 7.5f, 1, 0, design.accent);
            g.blit(GuiPipeline.TEXTURED, GHOST, frame.x + 8, frame.y + 7, 0, 0, 12, 12, 256, 256, 256, 256);
        }
        if (design.layout == Layout.BREEZE) {
            g.blit(GuiPipeline.TEXTURED, GHOST, frame.x + 14, frame.y + 13, 0, 0, 30, 30, 256, 256, 256, 256);
            fill(g, frame.x + rail + 1, frame.y + 49, frame.w - rail - 2, 1, ClickThemeDesign.alpha(design.muted, 26));
        }
        if (design.layout == Layout.NEVERLOSE) {
            int bar = frame.y + ClickThemeDesign.NEVERLOSE_BAR;
            fill(g, frame.x + 1, bar, frame.w - 2, 1, design.border);
            Glass.round(g, frame.x + 11, frame.y + 11, 22, 22, 6, 0xff0f2438);
            SMALL_BOLD.centered(g, "NL", frame.x + 11, frame.y + 11, 22, 22, 0xff4cb4ff);
        }
        if (design.layout == Layout.AUGUSTUS && inspector != null)
            fill(g, frame.x + rail + 1, tabLine(), frame.w - rail - 2, 2, design.border);
        if (account != null) {
            String username = VibeFabric.IDENTITY.isConfigured() ? VibeFabric.IDENTITY.getGamertag() : minecraft.getUser().getName();
            if (design.layout == Layout.BREEZE) {
                Glass.round(g, account.x, account.y, account.w, account.h, 12, design.breeze.row);
                int footerHeight = frame.h < 300 ? 14 : 23;
                Glass.round(g, account.x, account.bottom() - footerHeight, account.w, footerHeight, 7, design.breeze.raised);
                int size = frame.h < 300 ? 24 : 30;
                SvgIconTextures.draw(g, "breeze", "profile", account.x + 6, account.y + 7, size, design.muted);
                left(g, SMALL, username, account.x + size + 10, account.y + 7, account.w - size - 13, 18, design.text);
            } else {
                float middle = account.y + account.h / 2f;
                Glass.round(g, account.x + 5, account.y + 6, 22, 22, 11, 0xff16293f);
                SvgIconTextures.centered(g, "breeze", "profile", account.x + 16, middle, 20, design.accent);
                left(g, SMALL, username, account.x + 33, account.y + 4, account.w - 35, 14, design.text);
                left(g, COMPACT, "Vibe " + VERSION, account.x + 33, account.y + 17, account.w - 35, 12, design.muted);
            }
        }
        if (design.layout == Layout.XANAX) {
            paintXanaxPane(g, list);
            paintXanaxPane(g, inspector);
            paintXanaxPane(g, profileBox);
        }
        drawScrollbars(g, base);
    }

    /** The line under Augustus' category names, below the last row of them. */
    private int tabLine() {
        return controls.stream().filter(item -> item.role == TAB).mapToInt(item -> item.getY() + 18).max().orElse(frame.y + 45);
    }

    private void drawScrollbars(GuiGraphicsExtractor g, Layer owner) {
        for (var entry : scrollLimits.entrySet()) {
            Area area = entry.getKey();
            if (scrollLayers.get(area) != owner) continue;
            int limit = entry.getValue();
            if (limit == 0 || area.h <= 6) continue;
            int size = scrollThumb(area, limit);
            int amount = state.scroll.getOrDefault(scrollKey(area), 0);
            int top = area.y + Math.round((area.h - size) * Math.clamp(amount, 0, limit) / (float)limit);
            if (design.layout == Layout.EXPLORER) {
                XpTheme.scrollbar(g, area.right() - 6, area.y, 6, area.h, top, size);
            } else if (lavaGlass()) {
                var bar = scrollbar(area);
                fill(g, bar.x, bar.y, 2, bar.h, 0x306d98b5);
                ClickThemeDesign.lavaHalo(g, bar.x, top, 2, size, 1, design.accent, .4f);
                fill(g, bar.x, top, 2, size, ClickThemeDesign.alpha(design.accent, 215));
            } else if (design.layout == Layout.LATEST) {
                Glass.round(g, area.right() - 3, top, 2, size, 1, 0xff6a6a6a);
            } else if (design.theme == Glass.Theme.WURST) {
                fill(g, area.right() - 1, top, 2, size, 0xc0101010);
            } else {
                fill(g, area.right() - 3, area.y, 2, area.h, ClickThemeDesign.alpha(design.accent, 40));
                fill(g, area.right() - 3, top, 2, size, ClickThemeDesign.alpha(design.accent, 155));
            }
        }
        if (owner == base && panelPan != null) {
            int handle = panelPan.w * width / (width + panLimit);
            int left = panelPan.x + (panelPan.w - handle) * state.pan / panLimit;
            fill(g, panelPan.x, panelPan.y + 2, panelPan.w, 2, 0x77303036);
            fill(g, left, panelPan.y + 2, handle, 2, design.accent);
        }
    }

    private void scrollPanelsTo(double x) {
        int handle = panelPan.w * width / (width + panLimit);
        double progress = (x - panelPan.x - handle / 2.0) / (panelPan.w - handle);
        state.pan = (int)Math.round(Math.clamp(progress, 0, 1) * panLimit);
        rebuildWidgets();
    }

    private Area resizeGrip() {
        int size = lavaGlass() ? 19 : 11;
        return new Area(frame.right() - size, frame.bottom() - size, size, size, "Resize");
    }

    boolean displayEnabled(Module module) {
        return module == modules.clickGui || module == modules.targets.module || module.active();
    }

    private Area scrollbar(Area area) {
        if (design.layout == Layout.EXPLORER) return new Area(area.right() - 6, area.y, 6, area.h, area.name);
        return new Area(area.right() - 3, area.y, 2, area.h, area.name);
    }

    private int scrollThumb(Area area, int limit) {
        return Math.min(area.h, Math.max(lavaGlass() ? 15 : 10, area.h * area.h / (limit + area.h)));
    }

    private void scrollTo(double mouseY) {
        var bar = draggingScrollbar;
        for (var entry : scrollLimits.entrySet()) {
            Area area = entry.getKey();
            int limit = entry.getValue();
            if (!area.name.equals(bar.name) || limit == 0) continue;
            int thumb = scrollThumb(area, limit);
            double progress = (mouseY - area.y - thumb * .5) / Math.max(1, area.h - thumb);
            state.scroll.put(scrollKey(area), (int)Math.round(Math.clamp(progress, 0, 1) * limit));
            rebuildWidgets();
            return;
        }
    }

    private void paintFuturisticHeader(GuiGraphicsExtractor g) {
        Glass.round(g, 10, 6, width - 20, 32, 10, 0xff26334a);
        Glass.round(g, 11, 7, width - 22, 30, 9, 0xff0a1020);
        String identity = VibeFabric.IDENTITY.isConfigured() ? VibeFabric.IDENTITY.getGamertag() : minecraft.getUser().getName();
        String head = "Vibe v" + VERSION + "  |  " + identity + "  |  " + minecraft.getFps() + " FPS";
        String details = FUTURISTIC_TIME.format(java.time.LocalDateTime.now())
                + "  |  LMB toggle  |  RMB settings  |  MMB bind";
        g.centeredText(font, font.plainSubstrByWidth(head, width - 27), width / 2, 10, design.text);
        g.centeredText(font, font.plainSubstrByWidth(details, width - 27), width / 2, 22, design.muted);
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
        if (design.layout == Layout.EXPLORER) {
            XpBrowser.slider(g, gauge.option, gauge.left, gauge.y, w, lower, upper, gauge.valueWidth);
            return;
        }
        int accent = design.groupAccent(gauge.group);
        if (design.theme == Glass.Theme.WURST) {
            String value = gauge.option.display();
            int left = gauge.left - 4, right = gauge.right + 4, valueW = font.width(value);
            ClickThemeDesign.plainText(g, gauge.option.label(), left, gauge.rowY, right - left - valueW - 4, 11, design.text);
            ClickThemeDesign.plainText(g, value, right - valueW, gauge.rowY, valueW + 1, 11, design.text);
            fill(g, left, gauge.y - 1, right - left, 3, 0x80404040);
            fill(g, gauge.left + lower, gauge.y - 1, upper - lower, 3, 0x80101010);
            ClickThemeDesign.outline(g, left - 1, gauge.y - 2, right - left + 2, 5, 0x80101010);
            boolean hot = g.mouseX() >= left && g.mouseX() < right && Math.abs(g.mouseY() - gauge.y) <= 5;
            if (gauge.option.ranged()) wurstKnob(g, gauge.left + lower, gauge.y, lower / (float)w, hot);
            wurstKnob(g, gauge.left + upper, gauge.y, upper / (float)w, hot);
            return;
        }
        if (design.layout == Layout.AUGUSTUS) {
            int top = gauge.y - 5, h = 10;
            ClickThemeDesign.outline(g, gauge.left, top, w, h, design.border);
            int from = Math.min(lower, w - 2), to = Math.max(from, Math.min(upper, w - 1));
            fill(g, gauge.left + Math.max(1, from), top + 1, Math.max(gauge.option.ranged() ? 1 : 0, to - Math.max(1, from)), h - 2, accent);
            ClickThemeDesign.AUGUSTUS.aligned(g, gauge.option.display(), gauge.right + 5, gauge.rowY + gauge.rowHeight / 2f, design.text);
            return;
        }
        if (design.layout == Layout.NEVERLOSE || design.layout == Layout.LATEST) {
            boolean latest = design.layout == Layout.LATEST;
            Glass.round(g, gauge.left, gauge.y - 1, w, 3, 1, latest ? 0xff444444 : 0xff23272f);
            if (upper > lower) Glass.round(g, gauge.left + lower, gauge.y - 1, upper - lower, 3, 1, accent);
            LegacyMenuPaint.espBox(g, gauge.left + upper - 4, gauge.y - 3.5f, 8, 8, 4, 0, 0, 0xffffffff);
            if (gauge.option.ranged()) LegacyMenuPaint.espBox(g, gauge.left + lower - 4, gauge.y - 3.5f, 8, 8, 4, 0, 0, 0xffffffff);
            if (latest) {
                int box = gauge.right + 7, boxW = gauge.valueWidth - 7, boxY = gauge.rowY + (gauge.rowHeight - 13) / 2;
                Glass.round(g, box, boxY, boxW, 13, 3, 0xff424242);
                Glass.round(g, box + 1, boxY + 1, boxW - 2, 11, 2, 0xff303030);
                ClickThemeDesign.LATEST_SMALL.centered(g, gauge.option.display(), box, boxY, boxW, 13, design.text);
                return;
            }
            int pill = gauge.right + 9, pillW = gauge.valueWidth - 9, top = gauge.rowY + (gauge.rowHeight - 16) / 2;
            Glass.round(g, pill, top, pillW, 16, 4, 0xff1a1d25);
            COMPACT.centered(g, gauge.option.display(), pill, top, pillW, 16, 0xffa9afba);
            return;
        }
        if (gauge.compactBar) {
            boolean novo = design.theme == Glass.Theme.NOVOLINE;
            int top = gauge.rowY + (novo ? 3 : 0), h = novo ? 11 : gauge.rowHeight;
            fill(g, gauge.left, top, w, h, novo ? 0x32000000 : 0xff252525);
            fill(g, gauge.left + lower, top, upper - lower, h, novo ? accent : ClickThemeDesign.mix(accent, 0xff000000, .3f));
            var face = design.settingFont();
            String text = gauge.option.label(), value = gauge.option.display();
            if (novo) face.scroll(g, text + " " + value, gauge.left + 3, top, w - 6, h, design.text, false);
            else {
                int labelWidth = Math.min(w * 45 / 100, (int)Math.ceil(face.width(value)));
                face.scroll(g, text, gauge.left + 3, top, w - labelWidth - 9, h, design.text, false);
                face.scroll(g, value, gauge.right - labelWidth - 3, top, labelWidth, h, design.text, true);
            }
            return;
        }
        boolean rounded = design.layout == Layout.LAVALAMP || design.layout == Layout.BREEZE || gauge.stacked && design.layout == Layout.DROPDOWN;
        if (rounded) {
            Glass.round(g, gauge.left, gauge.y - 2, w, 4, 2, 0xff18252d);
            if (upper > lower) Glass.round(g, gauge.left + lower, gauge.y - 2, upper - lower, 4, 2, accent);
            LegacyMenuPaint.espBox(g, gauge.left + upper - 3, gauge.y - 3, 6, 6, 3, 0, 0, 0xffeef3ff);
            if (gauge.option.ranged()) LegacyMenuPaint.espBox(g, gauge.left + lower - 3, gauge.y - 3, 6, 6, 3, 0, 0, 0xffeef3ff);
        } else {
            fill(g, gauge.left, gauge.y - 2, w, 4, 0xff282830);
            fill(g, gauge.left + lower, gauge.y - 2, upper - lower, 4, accent);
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
        } else if (gauge.stacked)
{
            var face = design.settingFont();
            int valueW = Math.min(gauge.valueWidth, (int)Math.ceil(face.width(gauge.option.display())) + 1);
            left(g, face, gauge.option.display(), gauge.right - valueW + 3, gauge.rowY, valueW, Math.min(18, gauge.rowHeight / 2), design.text);
        }
        else left(g, COMPACT, gauge.option.display(), gauge.right + 4, gauge.rowY, gauge.valueWidth - 4, gauge.rowHeight, design.muted);
    }

    /** The knob runs from green to red with its value. */
    private static void wurstKnob(GuiGraphicsExtractor g, int x, int y, float amount, boolean hot) {
        int red = Math.round(255 * Math.min(1, amount * 2)), green = Math.round(255 * Math.min(1, 2 - amount * 2));
        fill(g, x - 4, y - 3, 8, 8, (hot ? 0xff : 0xc0) << 24 | red << 16 | green << 8);
        ClickThemeDesign.outline(g, x - 5, y - 4, 10, 10, 0x80101010);
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (metroActive()) return picker != null || metro.scroll(x, y, vertical != 0 ? vertical : -horizontal);
        if (panelsActive()) return picker != null || panelView.scroll(x, y, vertical != 0 ? vertical : -horizontal);
        if (codexActive()) return codex.scroll(x, y, vertical) || super.mouseScrolled(x, y, horizontal, vertical);
        if (choosingTheme) return super.mouseScrolled(x, y, horizontal, vertical);
        if (modePopup != null && modePopup.area.contains(x, y)) {
            modePopup.scroll(vertical);
            return true;
        }
        if (picker == null && vertical != 0 && minecraft.hasShiftDown()) {
            for (Gauge gauge : layerAt(x, y).gauges) {
                if (gauge.option.ranged() || x < gauge.left - 4 || x > gauge.right + gauge.valueWidth
                        || y < gauge.rowY || y >= gauge.rowY + gauge.rowHeight) continue;
                gauge.option.adjust(vertical > 0 ? 1 : -1);
                saved();
                return true;
            }
        }
        if (breezeTabs != null && breezeTabs.contains(x, y) && breezeTabLimit > 0) {
            scrollBreezeTabs((int)Math.signum(horizontal != 0 ? horizontal : -vertical) * 55);
            return true;
        }
        Layer top = layerAt(x, y);
        if (design.layout == Layout.DROPDOWN && (horizontal != 0 || scrollLimits.keySet().stream().noneMatch(r -> scrollLayers.get(r) == top && r.contains(x, y)))) {
            int delta = (int)Math.signum(horizontal != 0 ? horizontal : -vertical) * 55;
            state.pan = Math.clamp(state.pan + delta, 0, panLimit);
            rebuildWidgets();
            return true;
        }
        for (var entry : scrollLimits.entrySet()) {
            Area area = entry.getKey();
            boolean settingsColumn = design.layout == Layout.LAVALAMP && inspector != null && frame.contains(x, y)
                    && x >= inspector.x && y >= searchBox.y && area.name.startsWith("Settings:");
            boolean moduleColumn = design.layout == Layout.LAVALAMP && list != null && frame.contains(x, y)
                    && x >= list.x && x < list.right() && y >= searchBox.y && area.name.equals("List");
            if (entry.getValue() <= 0 || scrollLayers.get(area) != top || !area.contains(x, y) && !settingsColumn && !moduleColumn) continue;
            String key = scrollKey(area);
            double amount = vertical != 0 ? vertical : -horizontal;
            if (amount == 0) continue;
            state.scroll.put(key, Math.clamp(state.scroll.getOrDefault(key, 0) - (int)Math.signum(amount) * 31, 0, entry.getValue()));
            rebuildWidgets();
            return true;
        }
        return super.mouseScrolled(x, y, horizontal, vertical);
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (capturing() && event.button() > 2) {
            finishCapture(InputConstants.Type.MOUSE.getOrCreate(event.button()));
            return true;
        }
        if (codexActive()) return super.mouseClicked(event, doubleClick) || codex.press(event, doubleClick)
                || event.isLeftMouse() && codex.clickSetting(event.x(), event.y())
                || event.buttonInfo().isMiddleMouse() && codex.bindSetting(event.x(), event.y());
        double mx = event.x(), my = event.y();
        if (modePopup != null) {
            ModePopup popup = modePopup;
            modePopup = null;
            String choice = popup.choice(mx, my);
            if (choice != null && event.buttonInfo().isLeftMouse()) {
                popup.option.set(choice);
                saved();
                return true;
            }
            if (choice != null) {
                if (event.buttonInfo().isMiddleMouse() && captureKey(popup.option, choice)) modePopup = popup;
                return true;
            }
        }
        if (picker != null) {
            if (!picker.area.contains(mx, my) || !event.buttonInfo().isLeftMouse()) closePicker();
            else {
                colorDrag = picker.dragControl(mx, my);
                if (colorDrag != 0) picker.sample(mx, my, colorDrag);
            }
            return true;
        }
        if (metroActive()) return metro.press(event) || super.mouseClicked(event, doubleClick);
        if (panelsActive()) return panelView.press(event) || super.mouseClicked(event, doubleClick);
        Layer top = layerAt(mx, my);
        if (state.more && top == base && !choosingTheme) {
            state.more = false;
            rebuildWidgets();
            return true;
        }
        if (top != base) raise(top.panel.name);
        if (!choosingTheme && event.buttonInfo().isLeftMouse()) {
            if (design.layout != Layout.DROPDOWN && !state.maximized && !state.minimized && resizeGrip().contains(mx, my)
                    && !(design.layout == Layout.EXPLORER && browser.minimized())) {
                resizeFrame = true;
                resizeStart = frame;
                resizeMouseX = mx;
                resizeMouseY = my;
                return true;
            }
            for (var entry : scrollLimits.entrySet()) {
                var bar = scrollbar(entry.getKey());
                if (entry.getValue() <= 0 || scrollLayers.get(entry.getKey()) != top || !new Area(bar.x - 1, bar.y, bar.w + 2, bar.h, bar.name).contains(mx, my)) continue;
                draggingScrollbar = bar;
                scrollTo(my);
                return true;
            }
            if (panelPan != null && panelPan.contains(mx, my)) {
                dragPan = true;
                scrollPanelsTo(mx);
                return true;
            }
            for (InlinePicker item : top.pickers.reversed()) {
                if (!item.clip.contains(mx, my)) continue;
                int part = item.picker.dragControl(mx, my);
                if (part == 0) continue;
                inlineDrag = item.picker;
                colorDrag = part;
                inlineDrag.sample(mx, my, part);
                return true;
            }
            for (Gauge gauge : top.gauges) if (mx >= gauge.left - 4 && mx <= gauge.right + 4 && Math.abs(my - gauge.y) <= gauge.hotHeight) {
                draggingGauge = gauge;
                double ratio = gauge.ratio(mx);
                gaugeDrag = gauge.option.beginSlide(ratio);
                gaugeDrag.accept(ratio);
                return true;
            }
            if (design.layout == Layout.DROPDOWN && top != base && my < top.panel.y + columnHeaderHeight
                    && !(design.theme == Glass.Theme.WURST && mx >= top.panel.right() - 13)) {
                draggingPanel = top.panel.name;
                return true;
            }
        }
        if (event.buttonInfo().isMiddleMouse() && !choosingTheme) for (BindRow row : top.binds.reversed()) {
            if (row.row.contains(mx, my) && row.clip.contains(mx, my) && captureKey(row.option, row.choice)) return true;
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
        if (super.mouseClicked(event, doubleClick)) {
            if (!choosingTheme && design.layout == Layout.EXPLORER) browser.afterClick();
            return true;
        }
        if (!choosingTheme && !state.maximized && design.layout != Layout.DROPDOWN && my >= frame.y
                && my < frame.y + (design.layout == Layout.EXPLORER ? XpTheme.TITLE : 26) && frame.contains(mx, my)
                && !(design.layout == Layout.EXPLORER && browser.minimized())) {
            moveFrame = true;
            return true;
        }
        return false;
    }

    @Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (codexActive()) return codex.drag(event) || super.mouseDragged(event, dx, dy);
        if (metroActive() && picker == null) return metro.drag(event) || super.mouseDragged(event, dx, dy);
        if (panelsActive() && picker == null) return panelView.drag(event) || super.mouseDragged(event, dx, dy);
        if (draggingScrollbar != null) {
            scrollTo(event.y());
            return true;
        }
        if (dragPan && panelPan != null) {
            scrollPanelsTo(event.x());
            return true;
        }
        if (inlineDrag != null) {
            inlineDrag.sample(event.x(), event.y(), colorDrag);
            return true;
        }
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
                state.x = resizeStart.x;
                state.y = resizeStart.y;
                int maxW = width - state.x - 8, maxH = height - state.y - 24;
                state.w = Math.clamp(resizeStart.w + (int)Math.round(event.x() - resizeMouseX), Math.min(maxW, 310), maxW);
                state.h = Math.clamp(resizeStart.h + (int)Math.round(event.y() - resizeMouseY), Math.min(maxH, 175), maxH);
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
        if (codexActive()) return codex.release(event) || super.mouseReleased(event);
        if (metroActive() && picker == null) return metro.release(event) || super.mouseReleased(event);
        if (panelsActive() && picker == null) return panelView.release(event) || super.mouseReleased(event);
        if (draggingScrollbar != null || resizeFrame) {
            draggingScrollbar = null;
            resizeFrame = false;
            resizeStart = null;
            return true;
        }
        if (dragPan) {
            dragPan = false;
            return true;
        }
        if (inlineDrag != null) {
            inlineDrag = null;
            colorDrag = 0;
            saved();
            return true;
        }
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

    @Override public boolean charTyped(net.minecraft.client.input.CharacterEvent event) {
        // The letter of a key that was just bound is not text for the search or a field.
        if (capturing() || System.nanoTime() - capturedAt < 60_000_000L) return true;
        if (metroActive() && picker == null && bindCapture == null && !(getFocused() instanceof EditBox)
                && metro.directSearch(event)) return true;
        if (panelsActive() && picker == null && bindCapture == null && !(getFocused() instanceof EditBox)
                && panelView.directSearch(event)) return true;
        return super.charTyped(event);
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (capturing()) {
            finishCapture(event.key() == InputConstants.KEY_ESCAPE ? InputConstants.UNKNOWN : InputConstants.getKey(event));
            return true;
        }
        if (design.layout == Layout.EXPLORER && !choosingTheme && picker == null && bindCapture == null && browser.keyPressed(event)) return true;
        if (codexActive() && codex.keyPressed(event)) return true;
        if (metroActive() && bindCapture == null && picker == null && metro.keyPressed(event)) return true;
        if (panelsActive() && bindCapture == null && picker == null && panelView.keyPressed(event)) return true;
        boolean escape = event.key() == InputConstants.KEY_ESCAPE;
        if (bindCapture == null && (escape && (modePopup != null || expanded != null)
                || InputConstants.getKey(event).equals(VibeFabric.moduleKey(VibeFabric.MODULES.clickGui)))) {
            modePopup = null;
            expanded = null;
            onClose();
            return true;
        }
        if (picker != null && event.key() == InputConstants.KEY_ESCAPE) {
            closePicker();
            return true;
        }
        if (escape && choosingTheme) {
            choosingTheme = false;
            expanded = null;
            rebuildWidgets();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override public void removed() {
        SettingKeys.capture(null);
        super.removed();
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
        Module hint;
        Object motionKey;
        Option swatch;
        Control eye;
        Area clip, hitbox;
        Layer home = base;
        java.util.function.BiConsumer<GuiGraphicsExtractor, Boolean> painter;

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
        @Override public boolean isMouseOver(double x, double y) {
            return layerAt(x, y) == home && (clip == null || clip.contains(x, y)) && (eye == null || eye.isMouseOver(x, y))
                    && (hitbox == null ? super.isMouseOver(x, y) : visible && active && hitbox.contains(x, y));
        }

        @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
            if (hitbox != null && isMouseOver(event.x(), event.y()) && event.buttonInfo().isLeftMouse()) {
                onPress(event);
                return true;
            }
            return super.mouseClicked(event, doubleClick);
        }
        @Override protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
            if (hint != null) output.add(NarratedElementType.HINT, Component.literal(hint.description()));
        }

        @Override protected void extractContents(GuiGraphicsExtractor g) {
            if (hint != null && design.layout != Layout.BREEZE && isMouseOver(g.mouseX(), g.mouseY()))
                moduleHint.over(hint, getX(), getY(), width, height, design.layout == Layout.DROPDOWN);
            if (clip == null) paintContents(g);
            else {
                g.enableScissor(clip.x, clip.y, clip.right(), clip.bottom());
                try { paintContents(g); }
                finally { g.disableScissor(); }
            }
        }

        /** Rows behind another panel do not light up. */
        private boolean hot(GuiGraphicsExtractor g) { return isHovered() && layerAt(g.mouseX(), g.mouseY()) == home; }

        private void paintContents(GuiGraphicsExtractor g) {
            if (painter != null) {
                painter.accept(g, hot(g));
                return;
            }
            if (design.layout == Layout.EXPLORER) {
                XpBrowser.control(g, role, getMessage().getString(), getX(), getY(), width, height, selected, isHovered(), swatch, group);
                return;
            }
            if (eye != null) {
                if (!eye.isMouseOver(g.mouseX(), g.mouseY())) return;
                SharpIcons.centered(g, "adjust", selected ? "eye" : "eye-off", getX() + width / 2f, getY() + height / 2f,
                        Math.max(9, Math.min(height - 4, ClickThemeDesign.adjustSize(15))), hot(g) ? 0xffffffff : selected ? 0xffcbcbd1 : 0xff7d7d86);
                return;
            }
            if (swatch != null) {
                if (lavaGlass()) {
                    design.lavaSwatch(g, getX(), getY(), width, height, swatch.argb(), selected, hot(g));
                    return;
                }
                boolean flat = design.theme == Glass.Theme.WURST || design.layout == Layout.AUGUSTUS;
                Glass.round(g, getX(), getY(), width, height, flat ? 0 : 4, design.border);
                Glass.round(g, getX() + 1, getY() + 1, width - 2, height - 2, flat ? 0 : 3, swatch.argb());
                return;
            }
            float animation = on ? 1 : 0;
            if (motionKey != null) {
                float old = motion.getOrDefault(motionKey, animation);
                animation = old + (animation - old) * (lavaGlass() ? motionStep : .24f);
                motion.put(motionKey, animation);
            }
            design.button(g, role, getMessage().getString(), detail, getX(), getY(), width, height, selected, hot(g), animation, group);
        }
    }

    private static final class Workspace {
        final Map<String, Integer> scroll = new HashMap<>();
        final Map<String, Offset> offsets = new HashMap<>();
        final Set<String> collapsed = new HashSet<>();
        final Set<Module> expanded = new HashSet<>();
        /** Panels in the order they were last touched, and where each Wurst settings window opened. */
        final List<String> order = new ArrayList<>();
        final Map<Module, Integer> anchors = new HashMap<>();
        final Set<Module> favorites = new HashSet<>();
        String category;
        Module selected;
        boolean maximized, minimized, more, themes, bookmarked;
        int x = Integer.MIN_VALUE, y = Integer.MIN_VALUE, w, h, pan, breezeTab;

        Workspace(String category) { this.category = category; }

        Offset offset(String group) { return offsets.getOrDefault(group, new Offset(0, 0)); }
    }

    /** Where a middle click gives a setting its own key. */
    private record BindRow(Area row, Area clip, Option option, String choice) { }

    private static final class Layer {
        final Area panel;
        final List<Caption> labels = new ArrayList<>();
        final List<Gauge> gauges = new ArrayList<>();
        final List<ModuleCard> cards = new ArrayList<>();
        final List<InlinePicker> pickers = new ArrayList<>();
        final List<BindRow> binds = new ArrayList<>();
        final List<AbstractWidget> widgets = new ArrayList<>();

        Layer(Area panel) { this.panel = panel; }

        void clear() {
            labels.clear();
            gauges.clear();
            cards.clear();
            pickers.clear();
            binds.clear();
            widgets.clear();
        }
    }

    private record Offset(int x, int y) { }
    private record ModuleCard(Module module, Area bounds, Area clip, int lane) { }
    private record InlinePicker(ColorPicker picker, Area clip) { }
    private record Caption(LegacyMenuFont font, String text, int x, int y, int w, int h, int color) { }
    private record Gauge(Option option, int left, int right, int y, int hotHeight, int rowY, int rowHeight, int valueWidth,
                         String group, boolean stacked, boolean compactBar) {
        double ratio(double x) { return (x - left) / (right - left); }
    }

    private static final class ModePopup {
        final int row;
        final Option option;
        final Area area;
        private int offset;

        ModePopup(Option option, Area area, int row) {
            this.row = row;
            this.option = option;
            this.area = area;
        }

        void scroll(double amount) {
            int limit = Math.max(0, option.choices().size() * row + 6 - area.h);
            offset = Math.clamp(offset - (int)Math.signum(amount) * row, 0, limit);
        }

        String choice(double x, double y) {
            if (!area.inset(3, 3, 3).contains(x, y)) return null;
            int index = ((int)y - area.y - 3 + offset) / row;
            return index < option.choices().size() ? option.choices().get(index) : null;
        }

        void draw(GuiGraphicsExtractor g, ClickThemeDesign design) {
            var inner = area.inset(3, 3, 3);
            boolean light = design.theme == Glass.Theme.SUIZIDEX && !VibeFabric.MODULES.suizideDark.on();
            int surface = light ? 0xfff4f7f6 : design.layout == Layout.LATEST ? 0xff292929 : 0xff17171e;
            boolean wurst = design.theme == Glass.Theme.WURST;
            if (wurst) {
                fill(g, area.x, area.y, area.w, area.h, 0xe0303030);
                ClickThemeDesign.outline(g, area.x, area.y, area.w, area.h, 0xff101010);
            } else {
                Glass.round(g, area.x, area.y, area.w, area.h, 6, light ? 0xffb7c8c3 : 0xff41414b);
                Glass.round(g, area.x + 1, area.y + 1, area.w - 2, area.h - 2, 5, surface);
            }
            g.enableScissor(inner.x, inner.y, inner.right(), inner.bottom());
            try {
                String hovered = choice(g.mouseX(), g.mouseY());
                for (int i = 0; i < option.choices().size(); i++) {
                    int y = inner.y + i * row - offset;
                    if (y + row <= inner.y || y >= inner.bottom()) continue;
                    String value = option.choices().get(i);
                    boolean selected = option.selected(value);
                    if (wurst) {
                        if (selected || value.equals(hovered)) fill(g, inner.x, y, inner.w, row, selected ? 0x8000ff00 : 0x80606060);
                        ClickThemeDesign.plainText(g, keyed(null, value, option, value, inner.w - 3), inner.x + 2, y, inner.w - 3, row, design.text);
                        continue;
                    }
                    if (selected || value.equals(hovered))
                        Glass.round(g, inner.x, y, inner.w, row - 1, 3, ClickThemeDesign.mix(surface, design.accent, .24f));
                    design.settingFont().scroll(g, keyed(design.settingFont(), value, option, value, inner.w - 12), inner.x + 6, y, inner.w - 12, row,
                            selected ? design.accent : light ? 0xff20272b : design.text, false);
                }
            } finally { g.disableScissor(); }
        }
    }

    private static final class ColorPicker {
        final Option option;
        final Area area;
        final float[] hsv;
        final boolean inline, lava;
        private PhantomWheel wheel;
        int alpha;

        ColorPicker(Option option, Area area) {
            this(option, area, false, false);
        }

        ColorPicker(Option option, Area area, boolean inline, boolean lava) {
            this.option = option;
            this.area = area;
            this.inline = inline;
            this.lava = lava;
            int color = option.argb();
            alpha = color >>> 24;
            hsv = java.awt.Color.RGBtoHSB(color >> 16 & 255, color >> 8 & 255, color & 255, null);
        }

        Area saturationArea() { return lava ? new Area(area.x + 10, area.y + 10, area.w - 20, 86, "Saturation")
                : inline ? new Area(area.x + 2, area.y + 2, area.w - 4, ClickThemeDesign.adjustSize(72), "Saturation")
                : new Area(area.x + 8, area.y + 21, area.w - 16, 70, "Saturation"); }
        Area hueArea() { return lava ? new Area(area.x + 10, area.y + 106, area.w - 20, 10, "Hue")
                : inline ? new Area(area.x + 2, area.y + ClickThemeDesign.adjustSize(78), area.w - 4, ClickThemeDesign.adjustSize(10), "Hue")
                : new Area(area.x + 8, area.y + 97, area.w - 16, 10, "Hue"); }
        Area opacityArea() { return lava ? new Area(area.x + 10, area.y + 140, area.w - 20, 9, "Opacity")
                : inline ? new Area(area.x + 2, area.y + ClickThemeDesign.adjustSize(92), area.w - 4, ClickThemeDesign.adjustSize(10), "Opacity")
                : new Area(area.x + 8, area.y + 113, area.w - 16, 10, "Opacity"); }

        int dragControl(double x, double y) {
            if (wheel != null) return wheel.control(x, y);
            if (saturationArea().contains(x, y)) return 1;
            if (hueArea().contains(x, y)) return 2;
            return option.hasOpacity() && opacityArea().contains(x, y) ? 3 : 0;
        }

        void draw(GuiGraphicsExtractor g, ClickThemeDesign design) {
            if (wheel != null) {
                wheel.draw(g);
                return;
            }
            if (lava) LegacyMenuPaint.glass(g, area.x, area.y, area.w, 164, design.accent, false, 0);
            if (!inline) {
                boolean metro = design.theme == Glass.Theme.METRO, wii = design.theme == Glass.Theme.WII;
                Glass.round(g, area.x, area.y, area.w, area.h, metro ? 0 : 8, metro ? 0xffa6a6a6 : wii ? Wii.CYAN : design.border);
                Glass.round(g, area.x + 1, area.y + 1, area.w - 2, area.h - 2, metro ? 0 : 7, metro || wii ? design.surface | 0xff000000 : 0xff141922);
                left(g, SMALL, option.label(), area.x + 8, area.y + 3, area.w - 16, 16, design.text);
            }
            Area sat = saturationArea(), hue = hueArea();
            int steps = Math.min(sat.w, 32);
            for (int i = 0; i < steps; i++) {
                int x = sat.x + sat.w * i / steps, r = sat.x + sat.w * (i + 1) / steps;
                g.fillGradient(x, sat.y, r, sat.bottom(), java.awt.Color.HSBtoRGB(hsv[0], i / (steps - 1f), 1), 0xff000000);
                fill(g, x, hue.y, r - x, hue.h, java.awt.Color.HSBtoRGB(i / (float)steps, 1, 1));
            }
            int cursorX = sat.x + Math.round((sat.w - 1) * hsv[1]), cursorY = sat.y + Math.round((sat.h - 1) * (1 - hsv[2]));
            Glass.round(g, cursorX - 3, cursorY - 3, 6, 6, 3, 0xfff0f3f5);
            Glass.round(g, cursorX - 2, cursorY - 2, 4, 4, 2, option.argb() | 0xff000000);
            fill(g, hue.x + Math.round((hue.w - 1) * hsv[0]), hue.y - 2, 2, hue.h + 4, 0xfff0f3f5);
            if (option.hasOpacity()) {
                Area opacity = opacityArea();
                if (lava) {
                    left(g, COMPACT, "Opacity", opacity.x, opacity.y - 17, opacity.w / 2, 15, design.muted);
                    String percentage = Math.round(alpha / 2.55f) + "%";
                    COMPACT.draw(g, percentage, opacity.right() - (int)Math.ceil(COMPACT.width(percentage)), opacity.y - 15, design.text);
                }
                for (int i = 0; i < opacity.w; i += 5) {
                    int x = opacity.x + i, w = Math.min(5, opacity.w - i);
                    boolean light = i / 5 % 2 == 0;
                    int mid = opacity.h / 2;
                    fill(g, x, opacity.y, w, mid, light ? 0xffb4b4b4 : 0xff606060);
                    fill(g, x, opacity.y + mid, w, opacity.h - mid, light ? 0xff606060 : 0xffb4b4b4);
                    int segment = Math.round(255f * i / (opacity.w - 1));
                    fill(g, x, opacity.y, w, opacity.h, (segment << 24) | (option.argb() & 0xFFFFFF));
                }
                fill(g, opacity.x + Math.round((opacity.w - 1) * alpha / 255f), opacity.y - 2, 2, opacity.h + 4, 0xfff0f3f5);
            }
        }

        void sample(double x, double y, int control) {
            if (wheel != null) {
                wheel.sample(x, y, control);
                return;
            }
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

    record Area(int x, int y, int w, int h, String name) {
        int right() { return x + w; }
        int bottom() { return y + h; }
        boolean row(int top, int height) { return top >= y && top + Math.max(1, height) <= bottom(); }
        boolean contains(double xPos, double yPos) { return xPos >= x && xPos < right() && yPos >= y && yPos < bottom(); }
        Area inset(int side, int top, int bottom) { return new Area(x + side, y + top, w - side * 2, h - top - bottom, name); }
    }
}
