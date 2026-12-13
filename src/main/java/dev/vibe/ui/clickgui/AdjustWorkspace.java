package dev.vibe.ui.clickgui;

import dev.vibe.Vibe;
import dev.vibe.config.VibeConfig;
import dev.vibe.module.Module;
import dev.vibe.module.ModuleManager;
import dev.vibe.module.impl.client.ClickGuiModule;
import dev.vibe.module.impl.client.HudModule;
import dev.vibe.setting.*;
import dev.vibe.ui.GuiClip;
import dev.vibe.ui.GuiRenderState;
import dev.vibe.ui.RenderUtils;
import dev.vibe.ui.adjust.AdjustFonts;
import dev.vibe.ui.menu.MenuFont;
import dev.vibe.ui.menu.MenuTextField;
import dev.vibe.ui.screen.ConfigEditorGui;
import dev.vibe.ui.screen.FriendEditorGui;
import java.awt.Color;
import java.math.BigDecimal;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

/** OpenAdjust ClickGuiScreen, CategoryTab and setting rows, backed by Vibe's module model. */
final class AdjustWorkspace {
    // The layout uses twice OpenAdjust's units to keep its half-unit edges integral.
    private static final int PANEL_WIDTH = 132, PANEL_GAP = 4;
    private static final int HEADER_HEIGHT = 22, ROW_HEIGHT = 22, SETTING_ROW = 18;
    private static final int PICKER_HEIGHT = 108, COLOR_TYPE_HEIGHT = 18;
    private static final int SEARCH_Y = 26, SEARCH_WIDTH = 316, SEARCH_HEIGHT = 18;
    private static final int INK = 0xFFF5F5F5, OUTLINE = 0x64232323, RULE = 0xAA373738;
    private static final float DEFAULT_DEVICE_SCALE = 1.125F;
    private static final Map<Tab, int[]> SAVED = new EnumMap<>(Tab.class);
    private static final Set<String> EXPANDED = new HashSet<>();
    private static float savedPan;

    private final Minecraft mc = Minecraft.getMinecraft();
    private float deviceScale = DEFAULT_DEVICE_SCALE;
    private final MenuFont bodyFont = new MenuFont(AdjustFonts.face(false), 12F, () -> deviceScale);
    private final MenuFont titleFont = new MenuFont(AdjustFonts.face(true), 12F, () -> deviceScale);
    private final MenuFont smallFont = new MenuFont(AdjustFonts.face(false), 10F, () -> deviceScale);
    private final MenuFont smallBold = new MenuFont(AdjustFonts.face(true), 10F, () -> deviceScale);
    private final MenuFont symbolFont = new MenuFont(AdjustFonts.face(false), 13F, () -> deviceScale);
    private final MenuFont iconFont = new MenuFont(AdjustFonts.icons(), 13F, () -> deviceScale);
    private final List<Panel> panels = new ArrayList<>();
    private final List<Hit> hits = new ArrayList<>();
    private final Set<Setting<?>> open = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Map<ColorSetting, Picker> pickers = new IdentityHashMap<>();
    private final Map<Object, Float> highlight = new IdentityHashMap<>();

    private Panel moving, hovered;
    private int dx, dy, width, height, mouseX, mouseY, anchorX, anchorY, searchX, searchWidth;
    private float pan, panMax, scale = 1F, elapsed;
    private Hit dragging;
    private RangeSetting.Drag rangeDrag;
    private Module binding;
    private Module hoveredModule, tooltipModule;
    private long tooltipSince;
    private Setting<?> editing;
    private MenuTextField editor, search;
    private boolean creatingConfig, separators;
    private long previous;
    private int accent, secondary;
    private List<String> configs = Collections.emptyList();
    private long nextConfigRefresh;
    private String oldQuery = "";
    private String dialogFeedback;
    private GuiScreen parent;

    void draw(GuiScreen owner, int w, int h, int mx, int my) {
        parent = owner;
        GuiRenderState.prepare(false);
        Vibe vibe = Vibe.getInstance();
        ClickGuiModule gui = vibe.getModuleManager().getModule(ClickGuiModule.class);
        separators = gui.getTheme().is(ClickGuiModule.ADJUST_SEPARATED);
        if (dragging == null || dragging.setting != gui.getAdjustScale()) {
            deviceScale = DEFAULT_DEVICE_SCALE * gui.getAdjustScale().getInt() / 100F;
        }
        scale = deviceScale / new ScaledResolution(mc).getScaleFactor();
        accent = gui.getAdjustColor();
        secondary = gui.getAdjustSecondaryColor();
        if (mc.theWorld == null) Gui.drawRect(0, 0, w, h, 0xFF131315);
        boolean searching = search != null && !search.getText().isEmpty();
        int dim = moving != null ? 95 : search != null && search.isFocused() ? (searching ? 40 : 60) : searching ? 20 : 45;
        Gui.drawRect(0, 0, w, h, dim << 24);

        GL11.glPushMatrix();
        try {
            GL11.glScalef(scale, scale, 1);
            drawWorkspace(Math.round(mc.displayWidth / deviceScale), Math.round(mc.displayHeight / deviceScale),
                    coordinate(mx), coordinate(my), vibe);
        } finally {
            GL11.glPopMatrix();
            GuiRenderState.prepare(false);
        }
    }

    private int coordinate(int value) {
        return (int) Math.floor(value / scale);
    }

    private void drawWorkspace(int w, int h, int mx, int my, Vibe vibe) {
        width = w;
        height = h;
        mouseX = mx;
        mouseY = my;
        if (search == null) {
            search = textField(410, "", 100, SEARCH_HEIGHT, bodyFont);
            search.setFocused(false);
        }
        String query = search.getText().trim().toLowerCase(Locale.ROOT);
        long now = System.nanoTime();
        elapsed = previous == 0 ? .095F : Math.min(.095F, (now - previous) / 1e9F);
        previous = now;
        if (now >= nextConfigRefresh && vibe.getConfig() != null) {
            configs = vibe.getConfig().list();
            nextConfigRefresh = now + 1_000_000_000L;
        }
        placePanels();
        if (moving != null) {
            moving.x = Math.max(0, mx + Math.round(pan) - dx);
            moving.y = Math.max(0, Math.min(height - HEADER_HEIGHT, my - dy));
        }
        int right = 0;
        for (Panel panel : panels) right = Math.max(right, panel.x + PANEL_WIDTH);
        panMax = Math.max(0, right + PANEL_GAP - w);
        pan = Math.max(0, Math.min(pan, panMax));
        if (dragging != null) {
            if (!Mouse.isButtonDown(0) || !dragging.setting.isVisible()) release(0);
            else drag(mx, my);
        }

        hits.clear();
        ModuleManager modules = vibe.getModuleManager();
        for (Panel panel : panels) {
            panel.modules.clear();
            panel.configs.clear();
        }
        for (Module module : ClickGuiModule.sortedModules(modules.getModules())) {
            if (matches(module, query)) panel(tabFor(module)).modules.add(module);
        }
        for (String config : configs) {
            if (config.toLowerCase(Locale.ROOT).contains(query)) panel(Tab.CONFIGURATION).configs.add(config);
        }

        for (Panel panel : panels) {
            if (!oldQuery.equals(query)) panel.target = panel.scroll = 0;
            panel.y = Math.max(0, Math.min(height - HEADER_HEIGHT, panel.y));
            int size = panel.configs.size() * ROW_HEIGHT;
            for (Module module : panel.modules) {
                size += ROW_HEIGHT;
                if (expanded(module, query)) {
                    for (Setting<?> setting : module.getSettings()) {
                        if (supported(setting) && setting.isVisible()) size += settingHeight(setting);
                    }
                }
            }
            int cap = Math.max(0, Math.min(height - panel.y, Math.round(height / 1.75F)) - HEADER_HEIGHT);
            panel.h = HEADER_HEIGHT + (panel.collapsed && query.isEmpty() ? 0 : Math.min(cap, size));
            panel.max = Math.max(0, size - (panel.h - HEADER_HEIGHT));
            panel.target = Math.max(0, Math.min(panel.max, panel.target));
            panel.scroll += (panel.target - panel.scroll) * (1 - (float) Math.exp(-22 * elapsed));
        }
        oldQuery = query;
        hovered = panelAt(mx, my);
        hoveredModule = null;
        HudModule hud = modules.getModule(HudModule.class);
        String activeConfig = vibe.getConfig() == null ? "" : vibe.getConfig().getActiveName();
        for (Panel panel : panels) drawPanel(panel, query, hud, activeConfig);
        drawSearch();
        if (panMax > 0) {
            float span = (width - 20) * (width / (width + panMax));
            int left = 10 + Math.round((width - 20 - span) * pan / panMax);
            rect(10, height - 4, width - 20, 2, 0x77353535);
            rect(left, height - 4, Math.round(span), 2, accent);
        }
        drawTooltip(now);
        if (binding != null) drawDialog("Keybind for " + binding.getName(), "Press a key, or Delete to clear");
        else if (creatingConfig) drawDialog("Create configuration", "Configuration name");
        else if (editing != null && !(editing instanceof StringSetting)) drawDialog("Set value of " + editing.getName(), "Value");
    }

    private void placePanels() {
        int left = Math.max(0, (width - Tab.values().length * (PANEL_WIDTH + PANEL_GAP)) / 2);
        int top = Math.round(height / 4.5F);
        if (panels.isEmpty()) {
            pan = savedPan;
            for (Tab tab : Tab.values()) {
                int[] saved = SAVED.get(tab);
                Panel panel = new Panel(tab, left + tab.ordinal() * (PANEL_WIDTH + PANEL_GAP), top);
                if (saved != null) {
                    panel.x += saved[0];
                    panel.y += saved[1];
                    panel.collapsed = saved[2] != 0;
                    panel.scroll = panel.target = saved[3];
                }
                panels.add(panel);
            }
        } else if (left != anchorX || top != anchorY) {
            for (Panel panel : panels) {
                panel.x = Math.max(0, panel.x + left - anchorX);
                panel.y += top - anchorY;
            }
        }
        anchorX = left;
        anchorY = top;
    }

    private Panel panel(Tab tab) {
        for (Panel panel : panels) {
            if (panel.tab == tab) return panel;
        }
        throw new IllegalStateException(tab.label);
    }

    private static Tab tabFor(Module module) {
        switch (module.getRawName()) {
            case "Phase": case "Disabler": case "JoinClaim": case "Hypixel": return Tab.EXPLOITS;
            case "AntiAim": case "NoFall": case "NoRotateSet": case "AntiAFK": case "Blink": return Tab.PLAYER;
            case "Scaffold": return Tab.MOVEMENT;
            case "ClickGUI": case "HUD": case "Freecam": return Tab.RENDER;
            default:
                switch (module.getCategory()) {
                    case COMBAT: return Tab.COMBAT;
                    case VISUAL: return Tab.RENDER;
                    case MOVEMENT: return Tab.MOVEMENT;
                    case CLIENT: return Tab.EXPLOITS;
                    default: return Tab.PLAYER;
                }
        }
    }

    private static boolean matches(Module module, String query) {
        if (query.isEmpty() || module.getName().toLowerCase(Locale.ROOT).contains(query)
                || module.getRawName().toLowerCase(Locale.ROOT).contains(query)) return true;
        return hasMatchingSetting(module, query);
    }

    private static boolean hasMatchingSetting(Module module, String query) {
        for (Setting<?> setting : module.getSettings()) {
            if (setting.isVisible() && supported(setting)
                    && setting.getName().toLowerCase(Locale.ROOT).contains(query)) return true;
        }
        return false;
    }

    private static boolean expanded(Module module, String query) {
        return !query.isEmpty() ? hasMatchingSetting(module, query) : EXPANDED.contains(module.getId());
    }

    private Panel panelAt(int mx, int my) {
        for (int i = panels.size() - 1; i >= 0; i--) {
            Panel panel = panels.get(i);
            if (inside(mx, my, panel.x - Math.round(pan), panel.y, PANEL_WIDTH, panel.h)) return panel;
        }
        return null;
    }

    private void drawPanel(Panel panel, String query, HudModule hud, String activeConfig) {
        int x = panel.x - Math.round(pan), y = panel.y;
        if (x + PANEL_WIDTH < 0 || x >= width) return;
        boolean hover = panel == hovered;
        float glow = animate(panel, hover ? 1F : 0F);
        float f = hover ? Math.max(0, Math.min(1, (mouseX - x) / (2F * PANEL_WIDTH))) : 0;
        int alpha = (int) (210 + (glow - .3F * f) * 30);
        int start = tint(accent, 1F / (.5F - (.08F + .08F * f) * glow), alpha);
        int end = tint(secondary, 1F - (.2F + .3F * f) * glow, alpha);
        DropdownStyle.gradient(x, y, PANEL_WIDTH, HEADER_HEIGHT, start, end);
        border(x, y, PANEL_WIDTH, HEADER_HEIGHT, OUTLINE);
        boolean configuration = panel.tab == Tab.CONFIGURATION;
        float center = x + PANEL_WIDTH / 2F + 2 - (configuration ? 16 : 0);
        centered(titleFont, panel.tab.label, center, y + 16, shade(220, (moving == panel ? .3F : 0) + (hover ? .4F : 0)));
        hit(panel, x, y, PANEL_WIDTH, HEADER_HEIGHT, Kind.HEADER, null, null, null, 0);
        if (configuration) {
            configButton(panel, x + PANEL_WIDTH - 16, y + 4, "+", bodyFont, Kind.NEW_CONFIG);
            configButton(panel, x + PANEL_WIDTH - 32, y + 4, "f", iconFont, Kind.ONLINE);
        }
        if (panel.h <= HEADER_HEIGHT) return;

        try (GuiClip ignored = GuiClip.local(x, y + HEADER_HEIGHT, PANEL_WIDTH, panel.h - HEADER_HEIGHT)) {
            int rowTop = y + HEADER_HEIGHT - Math.round(panel.scroll);
            for (String config : panel.configs) {
                if (rowTop >= y + panel.h) break;
                boolean rowHover = rowHover(panel, x, rowTop, PANEL_WIDTH, ROW_HEIGHT);
                rowBackground(x, rowTop, ROW_HEIGHT, 0, rowHover);
                label(bodyFont, config, x + 4, rowTop + 15, PANEL_WIDTH - 8,
                        shade(190, (rowHover ? .2F : 0) + (activeConfig.equalsIgnoreCase(config) ? .8F : 0)));
                hit(panel, x, rowTop, PANEL_WIDTH, ROW_HEIGHT, Kind.CONFIG, null, null, config, 0);
                rowTop += ROW_HEIGHT;
            }
            for (Module module : panel.modules) {
                if (rowTop >= y + panel.h) break;
                boolean expanded = expanded(module, query);
                drawModule(panel, module, hud, x, rowTop, expanded);
                rowTop += ROW_HEIGHT;
                if (!expanded) continue;
                for (Setting<?> setting : module.getSettings()) {
                    if (rowTop >= y + panel.h) break;
                    if (!supported(setting) || !setting.isVisible()) continue;
                    if (rowTop + settingHeight(setting) > y + HEADER_HEIGHT) drawSetting(panel, setting, x, rowTop);
                    rowTop += settingHeight(setting);
                }
            }
        }
    }

    private void configButton(Panel panel, int x, int y, String symbol, MenuFont font, Kind kind) {
        boolean hover = panel == hovered && inside(mouseX, mouseY, x, y, 12, 12);
        rect(x, y, 12, 12, hover ? 0x663C3C3C : 0x522D2D2D);
        border(x, y, 12, 12, 0x7A2D2D2D);
        icon(symbol, font, x + 6, y + 10, shade(190, hover ? .7F : 0F));
        hit(panel, x, y, 12, 12, kind, null, null, null, 0);
    }

    private void drawModule(Panel panel, Module module, HudModule hud, int x, int y, boolean expanded) {
        if (y + ROW_HEIGHT <= panel.y + HEADER_HEIGHT) return;
        boolean hover = rowHover(panel, x, y, PANEL_WIDTH, ROW_HEIGHT);
        if (hover) hoveredModule = module;
        boolean eye = hover && hud != null;
        boolean expandable = !module.getSettings().isEmpty();
        rowBackground(x, y, ROW_HEIGHT, 0, hover);
        float v = animate(module, (module.isEnabled() ? .667F : 0F) + (hover ? .333F : 0F));
        int reserve = 9 + (expandable ? 12 : 0) + (eye ? 19 : 0);
        label(bodyFont, module.getName(), x + 5, y + 16, PANEL_WIDTH - reserve, shade(190, v));
        hit(panel, x, y, PANEL_WIDTH, ROW_HEIGHT, Kind.MODULE, module, null, null, 0);
        if (expandable) {
            drawExpand(x + PANEL_WIDTH - 9, y + 14, expanded, hover);
            hit(panel, x + PANEL_WIDTH - 15, y, 13, ROW_HEIGHT, Kind.EXPAND, module, null, null, 0);
        }
        if (eye) {
            int left = x + PANEL_WIDTH - (expandable ? 34 : 21);
            boolean shown = hud.getArrayListModules().isSelected(module.getRawName());
            icon(shown ? "d" : "e", iconFont, left + 10, y + 15, shade(190, shown ? 1F : .05F));
            hit(panel, left, y, 19, ROW_HEIGHT, Kind.EYE, module, null, null, 0);
        }
    }

    private static boolean supported(Setting<?> setting) {
        return setting instanceof BooleanSetting || setting instanceof NumberSetting || setting instanceof RangeSetting
                || setting instanceof ModeSetting || setting instanceof MultiSelectSetting || setting instanceof ColorSetting
                || setting instanceof StringSetting;
    }

    private int settingHeight(Setting<?> setting) {
        if (setting instanceof NumberSetting || setting instanceof RangeSetting) return ROW_HEIGHT;
        if (!open.contains(setting)) return SETTING_ROW;
        if (setting instanceof ColorSetting) return SETTING_ROW + COLOR_TYPE_HEIGHT + PICKER_HEIGHT;
        if (setting instanceof MultiSelectSetting) {
            return SETTING_ROW * (1 + ((MultiSelectSetting) setting).getOptions().size()) + (separators ? 1 : 0);
        }
        return setting instanceof StringSetting ? SETTING_ROW * 2 : SETTING_ROW;
    }

    private void drawSetting(Panel panel, Setting<?> setting, int x, int y) {
        int left = x + 2, right = x + PANEL_WIDTH - 2;
        boolean slider = setting instanceof NumberSetting || setting instanceof RangeSetting;
        int rowHeight = slider ? ROW_HEIGHT : SETTING_ROW;
        boolean hover = rowHover(panel, left, y, right - left, rowHeight);
        boolean expanded = open.contains(setting);
        boolean enabled = setting instanceof BooleanSetting && ((BooleanSetting) setting).isEnabled();
        float v = animate(setting, enabled ? .6F : expanded ? (hover ? 1F : .8F) : hover ? .2F : 0F);
        int ink = shade(190, v);
        rowBackground(x, y, rowHeight, 1, hover);
        if (expanded) rect(left, y + rowHeight - 1, right - left, 1, RULE);

        if (setting instanceof BooleanSetting) {
            check(left + 4, y + 4, RenderUtils.alpha(accent, (int) (v * 255)));
            caption(setting.getName(), enabled ? "On" : "Off", left + 18, y + 13, right - 4, ink, ink);
        } else if (slider) {
            drawSlider(panel, setting, left, right, y, v);
            return;
        } else if (setting instanceof ModeSetting) {
            caption(setting.getName(), ((ModeSetting) setting).getValue(), left + 4, y + 13, right - 4, shade(170, v), ink);
        } else if (setting instanceof MultiSelectSetting) {
            MultiSelectSetting multi = (MultiSelectSetting) setting;
            caption(setting.getName(), Integer.toString(multi.getValue().size()), left + 4, y + 13, right - 16, shade(170, v), ink);
            drawExpand(right - 7, y + 12, expanded, hover);
            if (expanded) drawOptions(panel, multi, x, y + SETTING_ROW);
        } else if (setting instanceof ColorSetting) {
            ColorSetting color = (ColorSetting) setting;
            check(left + 4, y + 4, RenderUtils.alpha(color.getArgb(), hover ? 255 : 201));
            label(smallFont, setting.getName(), left + 18, y + 13, right - left - 32, ink);
            drawExpand(right - 7, y + 12, expanded, hover);
            if (expanded) {
                rowBackground(x, y + SETTING_ROW, COLOR_TYPE_HEIGHT, 2, false);
                caption("Type", "Plain", x + 8, y + SETTING_ROW + 13, right - 4, shade(170, 0), shade(190, 0));
                drawPicker(panel, color, x, y + SETTING_ROW + COLOR_TYPE_HEIGHT);
            }
        } else if (setting instanceof StringSetting) {
            label(smallFont, setting.getName(), left + 4, y + 13, right - left - 20, ink);
            drawExpand(right - 7, y + 12, expanded, hover);
            if (expanded) {
                int fieldTop = y + SETTING_ROW;
                rowBackground(x, fieldTop, SETTING_ROW, 2, false);
                drawField(left + 4, fieldTop + 1, right - left - 8, SETTING_ROW - 2);
                if (editing == setting) {
                    editor.xPosition = left + 7;
                    editor.yPosition = fieldTop + 1;
                    editor.width = right - left - 14;
                    editor.drawTextBox();
                } else label(smallFont, ((StringSetting) setting).getValue(), left + 7, fieldTop + 13,
                        right - left - 14, shade(190, 0));
                hit(panel, left + 4, fieldTop, right - left - 8, SETTING_ROW, Kind.TEXT, null, setting, null, 0);
            }
        }
        hit(panel, left, y, right - left, SETTING_ROW, Kind.SETTING, null, setting, null, 0);
    }

    private void drawOptions(Panel panel, MultiSelectSetting setting, int x, int y) {
        int left = x + 4;
        for (String option : setting.getOptions()) {
            boolean hover = rowHover(panel, left, y, PANEL_WIDTH - 8, SETTING_ROW);
            boolean selected = setting.isSelected(option);
            rowBackground(x, y, SETTING_ROW, 2, hover);
            check(left + 4, y + 4, selected ? RenderUtils.alpha(accent, 153) : 0);
            label(smallFont, option, left + 18, y + 13, PANEL_WIDTH - 30, shade(190, selected ? .6F : 0));
            hit(panel, left, y, PANEL_WIDTH - 8, SETTING_ROW, Kind.OPTION, null, setting, option, 0);
            y += SETTING_ROW;
        }
        if (separators) DropdownStyle.gradient(left, y, PANEL_WIDTH - 8, 1, RenderUtils.alpha(accent, 76), 0xAA0D0D0D);
    }

    private void drawSlider(Panel panel, Setting<?> setting, int left, int right, int y, float v) {
        boolean range = setting instanceof RangeSetting;
        double min, max, low, high;
        if (range) {
            RangeSetting value = (RangeSetting) setting;
            min = value.getMinimum(); max = value.getMaximum();
            low = value.getMin(); high = value.getMax();
        } else {
            NumberSetting value = (NumberSetting) setting;
            min = value.getMinimum(); max = value.getMaximum();
            low = min; high = value.getDouble();
        }
        String value = range ? number(low) + " - " + number(high) : number(high);
        int valueX = right - 5 - Math.round(smallBold.width(value));
        label(smallFont, setting.getName(), left + 4, y + 13, valueX - left - 7, shade(190, v));
        label(smallBold, value, valueX, y + 13, right - valueX, shade(190, v));
        int trackLeft = left + 8, trackRight = right - 4;
        int span = trackRight - trackLeft;
        double domain = Math.max(Double.MIN_NORMAL, max - min);
        int start = trackLeft + (int) Math.round((low - min) / domain * span);
        int end = trackLeft + (int) Math.round((high - min) / domain * span);
        int endColor = secondary == accent ? tint(accent, .58F, 255) : RenderUtils.blend(secondary, accent, (end - trackLeft) / (float) span);
        DropdownStyle.gradient(start, y + 17, end - start, 1, tint(accent, .70F, 255), tint(endColor, .87F, 255));
        DropdownStyle.gradient(start, y + 18, end - start, 1, tint(accent, .585F, 255), tint(endColor, .598F, 255));
        rect(trackLeft, y + 17, span, 2, RenderUtils.alpha(accent, (int) (90 * v)));
        border(trackLeft, y + 17, span, 2, shade(5, v));
        if (range) {
            rect(start, y + 16, 1, 4, shade(190, v));
            rect(end - 1, y + 16, 1, 4, shade(190, v));
        }
        hit(panel, trackLeft, y, span, ROW_HEIGHT, Kind.SLIDER, null, setting, null, 0);
    }

    private void drawPicker(Panel panel, ColorSetting color, int x, int y) {
        Picker picker = pickers.computeIfAbsent(color, ignored -> new Picker());
        picker.sync(color);
        rowBackground(x, y, PICKER_HEIGHT, 0, false);
        int left = x + 4, w = PANEL_WIDTH - 8, square = y + 4, hueY = y + 80, alphaY = y + 94;
        int hue = Color.HSBtoRGB(picker.hue, 1, 1);
        DropdownStyle.gradient(left, square, w, 72, 0xFFFFFFFF, hue);
        DropdownStyle.verticalGradient(left, square, w, 72, 0x19000000, 0xFF000000);
        int indicatorX = left + Math.max(0, Math.min(w - 6, Math.round(picker.saturation * w) - 3));
        int indicatorY = square + Math.max(0, Math.min(66, Math.round((1 - picker.brightness) * 72) - 3));
        pickerOutline(indicatorX, indicatorY, 6, 6);
        hit(panel, left, square, w, 72, Kind.COLOR, null, color, null, 0);
        for (int i = 0; i < 6; i++) {
            int a = w * i / 6, b = w * (i + 1) / 6;
            DropdownStyle.gradient(left + a, hueY, b - a, 10, Color.HSBtoRGB(i / 6F, 1, 1),
                    Color.HSBtoRGB((i + 1) / 6F, 1, 1));
        }
        RenderUtils.transparencyGrid(left, alphaY, left + w, alphaY + 10, 4);
        DropdownStyle.gradient(left, alphaY, w, 10, color.getArgb() & 0xFFFFFF, color.getArgb() | 0xFF000000);
        pickerHandle(left, hueY, w, picker.hue);
        pickerHandle(left, alphaY, w, color.getAlpha() / 255F);
        hit(panel, left, hueY, w, 10, Kind.COLOR, null, color, null, 1);
        hit(panel, left, alphaY, w, 10, Kind.COLOR, null, color, null, 2);
    }

    private static void pickerHandle(int x, int y, int width, float progress) {
        int left = x + Math.max(0, Math.min(width - 5, Math.round(width * progress) - 2));
        pickerOutline(left, y, 5, 10);
    }

    private static void pickerOutline(int x, int y, int w, int h) {
        border(x, y, w, h, 0xC8090909);
        border(x + 1, y + 1, w - 2, h - 2, 0xC8E4E4E4);
    }

    private void drawSearch() {
        searchWidth = Math.min(SEARCH_WIDTH, width - 46);
        searchX = (width - searchWidth - SEARCH_HEIGHT) / 2;
        search.xPosition = searchX + 4;
        search.yPosition = SEARCH_Y;
        search.width = searchWidth - 8;
        drawField(searchX, SEARCH_Y, searchWidth, SEARCH_HEIGHT);
        drawField(homeX(), SEARCH_Y, SEARCH_HEIGHT, SEARCH_HEIGHT);
        icon("k", iconFont, homeX() + SEARCH_HEIGHT / 2F, SEARCH_Y + 13, shade(190, .3F));
        if (search.getText().isEmpty() && !search.isFocused()) {
            float keyX = search.xPosition + bodyFont.width("Press ");
            float restX = keyX + bodyFont.width("ENTER");
            label(bodyFont, "Press ", search.xPosition, SEARCH_Y + 14, search.width, 0xAA8E8E8E);
            label(bodyFont, "ENTER", keyX, SEARCH_Y + 14, search.width - keyX + search.xPosition, 0xAADDDDDD);
            label(bodyFont, " to search...", restX, SEARCH_Y + 14, search.width - restX + search.xPosition, 0xAA8E8E8E);
        } else search.drawTextBox();
    }

    private int homeX() { return searchX - SEARCH_HEIGHT - 4; }

    private void drawTooltip(long now) {
        if (tooltipModule != hoveredModule) {
            tooltipModule = hoveredModule;
            tooltipSince = now;
        }
        if (tooltipModule == null || moving != null || dragging != null) return;
        float fade = Math.min(1F, (now - tooltipSince - 300_000_000L) / 90_000_000F);
        String description = tooltipModule.getDescription();
        if (fade <= 0 || description == null || description.isEmpty()) return;
        int w = Math.min(width - 8, (int) Math.ceil(smallFont.width(description)) + 4);
        int x = Math.min(mouseX + 10, width - w - 4), y = Math.max(0, mouseY - 12);
        int alpha = (int) (170 * fade);
        rect(x, y, w, 13, RenderUtils.alpha(0xFF19191C, alpha));
        border(x, y, w, 13, RenderUtils.alpha(0xFF232326, alpha));
        label(smallFont, description, x + 2, y + 10, w - 4, RenderUtils.alpha(0xFFE9EBEA, alpha));
    }

    private void drawDialog(String title, String caption) {
        int w = Math.min(300, width - 16), x = (width - w) / 2, y = height / 2 - 45;
        rect(0, 0, width, height, 0x66000000);
        rect(x, y, w, 90, 0xF0131313);
        DropdownStyle.gradient(x, y, w, HEADER_HEIGHT, tint(accent, 2, 220), tint(secondary, 1, 220));
        border(x, y, w, 90, OUTLINE);
        centered(titleFont, titleFont.fit(title, w - 10), x + w / 2F, y + 16, INK);
        label(bodyFont, caption, x + 12, y + 41, w - 24, shade(190, 0));
        if (editor != null) {
            drawField(x + 12, y + 49, w - 24, 21);
            editor.xPosition = x + 16;
            editor.yPosition = y + 50;
            editor.width = w - 32;
            editor.drawTextBox();
            String hint = dialogFeedback == null ? "Enter to confirm   Esc to cancel" : dialogFeedback;
            label(smallFont, hint, x + 12, y + 83, w - 24, shade(170, 0));
        }
    }

    private static void drawField(int x, int y, int w, int h) {
        rect(x, y, w, h, 0x5A2D2D2D);
        border(x, y, w, h, 0x822D2D2D);
    }

    private void caption(String name, String value, int x, int baseline, int right, int nameColor, int valueColor) {
        float reserve = Math.min(smallBold.width(value), (right - x) * .54F);
        String prefix = smallFont.fit(name + ": ", right - x - reserve);
        label(smallFont, prefix, x, baseline, right - x - reserve, nameColor);
        float valueX = x + smallFont.width(prefix);
        label(smallBold, value, valueX, baseline, right - valueX, valueColor);
    }

    private void drawExpand(int x, int baseline, boolean expanded, boolean hover) {
        int ink = shade(120, hover ? 1F : 0);
        if (expanded) rect(x - 3, baseline - 4, 7, 1, ink);
        else icon("+", symbolFont, x, baseline, ink);
    }

    private static void check(int x, int y, int fill) {
        rect(x, y, 11, 11, 0x620F0F13);
        rect(x + 1, y + 1, 9, 9, fill);
    }

    private boolean rowHover(Panel panel, int x, int y, int w, int h) {
        return panel == hovered && mouseY >= panel.y + HEADER_HEIGHT && inside(mouseX, mouseY, x, y, w, h);
    }

    private static void rowBackground(int x, int y, int h, int depth, boolean hover) {
        int inset = depth * 2, gray = 19 - 3 * depth;
        rect(x + inset, y, PANEL_WIDTH - 2 * inset, h, 0xAA000000 | gray * 0x010101);
        if (hover) rect(x + inset, y, PANEL_WIDTH - 2 * inset, h, 0x45353535);
    }

    private static void border(int x, int y, int w, int h, int color) {
        rect(x, y, w, 1, color);
        rect(x, y + h - 1, w, 1, color);
        rect(x, y + 1, 1, h - 2, color);
        rect(x + w - 1, y + 1, 1, h - 2, color);
    }

    private static void rect(int x, int y, int w, int h, int color) {
        if (w > 0 && h > 0 && (color >>> 24) > 0) Gui.drawRect(x, y, x + w, y + h, color);
    }

    private float animate(Object key, float target) {
        float old = highlight.getOrDefault(key, target);
        float next = old + Math.copySign(Math.min(elapsed / .095F, Math.abs(target - old)), target - old);
        highlight.put(key, next);
        return next;
    }

    private static int shade(int base, float v) {
        int channel = Math.min(255, (int) (base + 110 * v));
        return Math.min(255, (int) (base + 10 + 48 * v)) << 24 | channel * 0x010101;
    }

    private static int tint(int color, float factor, int alpha) {
        return alpha << 24
                | Math.min(255, (int) ((color >>> 16 & 255) * factor)) << 16
                | Math.min(255, (int) ((color >>> 8 & 255) * factor)) << 8
                | Math.min(255, (int) ((color & 255) * factor));
    }

    private static void label(MenuFont font, String text, float x, float baseline, float width, int color) {
        if (width <= 0 || text.isEmpty()) return;
        String fitted = font.fit(text, width);
        font.drawBaseline(fitted, x + 1, baseline + 1, (color & 0xFF000000) | ((color & 0xFCFCFC) >>> 2));
        font.drawBaseline(fitted, x, baseline, color);
    }

    private static void centered(MenuFont font, String text, float center, float baseline, int color) {
        float w = font.width(text);
        label(font, text, center - w / 2, baseline, w + 1, color);
    }

    private static void icon(String icon, MenuFont font, float center, float baseline, int color) {
        font.drawBaseline(icon, center - font.width(icon) / 2F, baseline, color);
    }

    void click(int mx, int my, int button) {
        mx = coordinate(mx);
        my = coordinate(my);
        if (binding != null) return;
        if (editor != null && inside(mx, my, editor.xPosition, editor.yPosition, editor.width, SETTING_ROW)) {
            editor.mouseClicked(mx, my, button);
            return;
        }
        if (creatingConfig || editing != null && !(editing instanceof StringSetting)) return;
        if (button == 0 && inside(mx, my, homeX(), SEARCH_Y, SEARCH_HEIGHT, SEARCH_HEIGHT)) {
            commit();
            mc.displayGuiScreen(new FriendEditorGui(parent));
            return;
        }
        if (search != null && inside(mx, my, searchX, SEARCH_Y, searchWidth, SEARCH_HEIGHT)) {
            commit();
            search.mouseClicked(Math.max(search.xPosition, Math.min(search.xPosition + search.width - 1, mx)), my, button);
            return;
        }
        if (search != null) search.setFocused(false);
        commit();
        Panel active = panelAt(mx, my);
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit hit = hits.get(i);
            if (hit.panel != active || !hit.contains(mx, my)) continue;
            if (handleClick(hit, mx, my, button)) return;
        }
    }

    private boolean handleClick(Hit hit, int mx, int my, int button) {
        Vibe vibe = Vibe.getInstance();
        switch (hit.kind) {
            case HEADER:
                if (button == 1) hit.panel.collapsed = !hit.panel.collapsed;
                else if (button == 0) {
                    moving = hit.panel;
                    dx = mx + Math.round(pan) - moving.x;
                    dy = my - moving.y;
                    panels.remove(moving);
                    panels.add(moving);
                }
                return true;
            case NEW_CONFIG:
                if (button != 0) return false;
                creatingConfig = true;
                dialogFeedback = null;
                editor = textField(411, "", 48, 19, bodyFont);
                return true;
            case ONLINE:
                if (button != 0) return false;
                mc.displayGuiScreen(new ConfigEditorGui(parent, true));
                return true;
            case CONFIG:
                if (button == 0 && vibe.getConfig() != null) vibe.getConfig().load(hit.option, vibe.getModuleManager());
                return true;
            case EYE:
                if (button != 0) return false;
                HudModule hud = vibe.getModuleManager().getModule(HudModule.class);
                if (hud != null) {
                    hud.synchronizeArrayListModules();
                    hud.getArrayListModules().toggle(hit.module.getRawName());
                }
                return true;
            case MODULE:
                if (button == 0) hit.module.toggle();
                else if (button == 1) toggleModule(hit.module);
                else if (button == 2) binding = hit.module;
                return true;
            case EXPAND:
                if (button != 0 && button != 1) return false;
                toggleModule(hit.module);
                return true;
            case SLIDER:
                if (button == 0) {
                    dragging = hit;
                    if (hit.setting instanceof RangeSetting) rangeDrag = ((RangeSetting) hit.setting).beginDrag(sliderValue(hit, mx));
                    drag(mx, my);
                } else if (button == 2 && hit.setting instanceof NumberSetting) {
                    beginEdit(hit.setting, number(((NumberSetting) hit.setting).getDouble()), 64);
                }
                return true;
            case COLOR:
                if (button == 0) {
                    dragging = hit;
                    drag(mx, my);
                }
                return true;
            case TEXT:
                if (button == 0) {
                    StringSetting value = (StringSetting) hit.setting;
                    beginEdit(value, value.getValue(), value.getMaxLength());
                }
                return true;
            case OPTION:
                if (button == 0) {
                    ((MultiSelectSetting) hit.setting).toggle(hit.option);
                }
                return true;
            case SETTING:
                clickSetting(hit.setting, button);
                return true;
            default:
                return false;
        }
    }

    private void clickSetting(Setting<?> setting, int button) {
        if (setting instanceof BooleanSetting && button == 0) {
            BooleanSetting toggle = (BooleanSetting) setting;
            toggle.setValue(!toggle.isEnabled());
        } else if (setting instanceof ModeSetting && (button == 0 || button == 1)) {
            ModeSetting mode = (ModeSetting) setting;
            int index = mode.getModes().indexOf(mode.getValue());
            mode.setValue(mode.getModes().get(Math.floorMod(index + (button == 0 ? 1 : -1), mode.getModes().size())));
        } else if (button == 2 && setting instanceof ColorSetting) {
            beginEdit(setting, ((ColorSetting) setting).getHex(), 9);
        } else if (button == 0 && (setting instanceof MultiSelectSetting || setting instanceof ColorSetting || setting instanceof StringSetting)) {
            if (!open.add(setting)) open.remove(setting);
        }
    }

    private void toggleModule(Module module) {
        if (!EXPANDED.add(module.getId())) {
            EXPANDED.remove(module.getId());
            open.removeAll(module.getSettings());
        }
    }

    void wheel(int mx, int my, int wheel) {
        if (wheel == 0 || dragging != null || binding != null || creatingConfig) return;
        Panel panel = panelAt(coordinate(mx), coordinate(my));
        if (panel != null && !(Keyboard.isCreated() && GuiScreen.isShiftKeyDown())) {
            panel.target = Math.max(0, Math.min(panel.max, panel.target + (wheel > 0 ? -36 : 36)));
        } else pan = Math.max(0, Math.min(panMax, pan + (wheel > 0 ? -80 : 80)));
    }

    boolean key(char ch, int key) {
        boolean enter = key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER;
        if (binding != null) {
            if (key != Keyboard.KEY_ESCAPE) {
                binding.setKey(key == Keyboard.KEY_DELETE ? 0 : key);
            }
            binding = null;
            return true;
        }
        if (editor != null) {
            if (key == Keyboard.KEY_ESCAPE) {
                creatingConfig = false;
                editing = null;
                editor = null;
            } else if (enter && creatingConfig) {
                createConfig();
            } else if (enter) commit();
            else if (editor.textboxKeyTyped(ch, key)) dialogFeedback = null;
            return true;
        }
        if (search == null) return false;
        if (key == Keyboard.KEY_ESCAPE && (search.isFocused() || !search.getText().isEmpty())) {
            search.setText("");
            search.setFocused(false);
            return true;
        }
        if (enter && search.isFocused()) {
            search.setText("");
            search.setFocused(false);
            return true;
        }
        if (enter || key == Keyboard.KEY_F && GuiScreen.isCtrlKeyDown()) {
            search.setFocused(!search.isFocused());
            return true;
        }
        if (!search.isFocused()) return false;
        search.textboxKeyTyped(ch, key);
        return true;
    }

    void tick() {
        if (editor != null) editor.updateCursorCounter();
        if (search != null) search.updateCursorCounter();
    }

    void release(int button) {
        if (button != 0) return;
        moving = null;
        dragging = null;
        rangeDrag = null;
    }

    void close() {
        commit();
        release(0);
        binding = null;
        creatingConfig = false;
        for (Panel panel : panels) {
            int x = anchorX + panel.tab.ordinal() * (PANEL_WIDTH + PANEL_GAP);
            SAVED.put(panel.tab, new int[] {panel.x - x, panel.y - anchorY, panel.collapsed ? 1 : 0, Math.round(panel.scroll)});
        }
        if (!panels.isEmpty()) savedPan = pan;
    }

    private MenuTextField textField(int id, String value, int max, int h, MenuFont font) {
        MenuTextField field = new MenuTextField(id, mc.fontRendererObj, 0, 0, 160, h, font);
        field.setEnableBackgroundDrawing(false);
        field.palette(INK, accent);
        field.setMaxStringLength(max);
        field.setText(value);
        field.setFocused(true);
        return field;
    }

    private void beginEdit(Setting<?> setting, String value, int max) {
        editing = setting;
        dialogFeedback = null;
        editor = textField(411, value, max, setting instanceof StringSetting ? 16 : 19, bodyFont);
    }

    private void commit() {
        if (editing != null && editor != null) {
            String value = editor.getText();
            if (editing instanceof StringSetting) ((StringSetting) editing).setValue(value);
            else if (editing instanceof ColorSetting) ((ColorSetting) editing).setHex(value);
            else if (editing instanceof NumberSetting) {
                try {
                    double number = Double.parseDouble(value);
                    if (Double.isFinite(number)) ((NumberSetting) editing).setValue(number);
                } catch (NumberFormatException ignored) {
                    dev.vibe.feedback.ModuleFeedback.message("adjust-number", "Invalid value", "Enter a valid number for " + editing.getName() + ".");
                }
            }
        }
        editing = null;
        editor = null;
    }

    private void createConfig() {
        Vibe vibe = Vibe.getInstance();
        VibeConfig config = vibe.getConfig();
        String name = editor.getText().trim();
        if (config == null) return;
        if (!name.matches("[A-Za-z0-9._-]{1,48}")) {
            dialogFeedback = "Use letters, numbers, dots, dashes or underscores.";
            return;
        }
        for (String existing : config.list()) {
            if (existing.equalsIgnoreCase(name)) {
                dialogFeedback = "A configuration with that name already exists.";
                return;
            }
        }
        if (!config.save(name, vibe.getModuleManager())) {
            dialogFeedback = "Could not save this configuration.";
            return;
        }
        creatingConfig = false;
        editor = null;
        nextConfigRefresh = 0;
    }

    private double sliderValue(Hit hit, int mx) {
        double min, max;
        if (hit.setting instanceof NumberSetting) {
            NumberSetting value = (NumberSetting) hit.setting;
            min = value.getMinimum(); max = value.getMaximum();
        } else {
            RangeSetting value = (RangeSetting) hit.setting;
            min = value.getMinimum(); max = value.getMaximum();
        }
        return min + ratio(mx, hit.x, hit.w) * (max - min);
    }

    private void drag(int mx, int my) {
        Hit hit = dragging;
        if (hit.kind == Kind.SLIDER) {
            double value = sliderValue(hit, mx);
            if (hit.setting instanceof NumberSetting) ((NumberSetting) hit.setting).setValue(value);
            else if (rangeDrag != null) rangeDrag.move(value);
            return;
        }
        ColorSetting color = (ColorSetting) hit.setting;
        Picker picker = pickers.get(color);
        if (picker == null) return;
        float x = ratio(mx, hit.x, hit.w);
        int alpha = color.getAlpha();
        if (hit.part == 0) {
            picker.saturation = x;
            picker.brightness = 1 - ratio(my, hit.y, hit.h);
        } else if (hit.part == 1) picker.hue = x;
        else alpha = Math.round(x * 255);
        int rgb = Color.HSBtoRGB(picker.hue, picker.saturation, picker.brightness);
        color.setValue(alpha << 24 | rgb & 0xFFFFFF);
        picker.last = color.getArgb();
    }

    private void hit(Panel panel, int x, int y, int w, int h, Kind kind, Module module, Setting<?> setting, String option, int part) {
        boolean header = kind == Kind.HEADER || kind == Kind.NEW_CONFIG || kind == Kind.ONLINE;
        int top = header ? y : Math.max(y, panel.y + HEADER_HEIGHT);
        int bottom = header ? y + h : Math.min(y + h, panel.y + panel.h);
        if (bottom > top) hits.add(new Hit(panel, x, y, w, h, top, bottom, kind, module, setting, option, part));
    }

    private static float ratio(int value, int start, int length) {
        return Math.max(0, Math.min(1, (value - start) / (float) Math.max(1, length - 1)));
    }

    private static boolean inside(int x, int y, int left, int top, int w, int h) {
        return x >= left && x < left + w && y >= top && y < top + h;
    }

    private static String number(double number) {
        return BigDecimal.valueOf(number).stripTrailingZeros().toPlainString();
    }

    private enum Tab {
        COMBAT("Combat"), EXPLOITS("Exploits"), MOVEMENT("Movement"), PLAYER("Player"), RENDER("Render"),
        CONFIGURATION("Configuration");

        final String label;
        Tab(String label) { this.label = label; }
    }

    private enum Kind { HEADER, MODULE, EYE, EXPAND, SETTING, SLIDER, COLOR, OPTION, TEXT, CONFIG, NEW_CONFIG, ONLINE }

    private static final class Panel {
        final Tab tab;
        final List<Module> modules = new ArrayList<>();
        final List<String> configs = new ArrayList<>();
        int x, y, h, max;
        float scroll, target;
        boolean collapsed;

        Panel(Tab tab, int x, int y) { this.tab = tab; this.x = x; this.y = y; }
    }

    private static final class Picker {
        float hue, saturation, brightness;
        int last;
        boolean initialized;

        void sync(ColorSetting color) {
            if (initialized && last == color.getArgb()) return;
            float[] hsb = Color.RGBtoHSB(color.getRed(), color.getGreen(), color.getBlue(), null);
            hue = hsb[0];
            saturation = hsb[1];
            brightness = hsb[2];
            last = color.getArgb();
            initialized = true;
        }
    }

    private static final class Hit {
        final Panel panel;
        final int x, y, w, h, top, bottom, part;
        final Kind kind;
        final Module module;
        final Setting<?> setting;
        final String option;

        Hit(Panel panel, int x, int y, int w, int h, int top, int bottom, Kind kind, Module module,
                Setting<?> setting, String option, int part) {
            this.panel = panel;
            this.x = x; this.y = y;
            this.w = w; this.h = h;
            this.top = top; this.bottom = bottom;
            this.kind = kind;
            this.module = module;
            this.setting = setting;
            this.option = option;
            this.part = part;
        }

        boolean contains(int mx, int my) { return mx >= x && mx < x + w && my >= top && my < bottom; }
    }
}
