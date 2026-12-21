package dev.vibe.fabric.screen;

import static dev.vibe.fabric.screen.ClickThemeDesign.fill;
import static dev.vibe.fabric.screen.ClickThemeDesign.left;
import static dev.vibe.fabric.screen.LegacyMenuFont.*;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.screen.HudLayout.Element;
import dev.vibe.ui.ScrollbarDrag;
import dev.vibe.language.LanguageManager;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;

/** Legacy HUD elements, live canvas, inspector, and status strip. */
public final class HudEditor extends Screen {
    private static final Glass.Theme THEME = Glass.Theme.LAVALAMP;
    private static final int PANEL_PAD = 14, LABEL = 15, IDENTITY = 34, CONTROL = 42, PICKER = 96;
    private static final int GAP = 4, ROW = 24, SLIDER_ROW = 36, TEXT_ROW = 42, OPTION = 18;
    private final Screen parent;
    private final HudLayout hud = VibeFabric.HUD;
    private final List<SettingDraw> draws = new ArrayList<>();
    private final List<Slider> sliders = new ArrayList<>();
    private Element selected = hud.elements.stream().filter(Element::enabled).findFirst().orElse(hud.elements.getFirst());
    private Element dragging;
    private Slider activeSlider;
    private java.util.function.DoubleConsumer sliderDrag;
    private HudColorPicker colorPicker;
    private boolean pickingColor;
    private Option expandedOption, expandedColor;
    private final java.util.Set<Option> expandedMulti = new java.util.HashSet<>();
    private Area window, searchArea, elements, stage, canvas, inspector, settingsViewport, scaleCard, themeCard, themeViewport, footer;
    private EditBox search;
    private String query = "";
    private List<Element> matchingElements = List.of();
    private double startMouseX, startMouseY;
    private float previewScale;
    private boolean controlsInStage, compact;
    private int rowSize, listScroll, settingsScroll, themesScroll, listLimit, settingsLimit, themesLimit;
    private Element themeElement;
    private String themeChoice;
    private ScrollbarDrag scrollDrag;
    private java.util.function.IntConsumer scrollUpdate;
    private long changedAt;
    private int startX, startY, startScale, startWidth, startHeight, resizeAxis;
    private int guideX = -1, guideY = -1;
    private Option arrayModules;

    public HudEditor(Screen parent) {
        super(Component.literal("HUD Editor"));
        this.parent = parent;
    }

    @Override protected void init() {
        draws.clear();
        sliders.clear();
        colorPicker = null;
        layout();
        addSearch();
        button(window.right() - 62, window.y + (compact ? 10 : 15), 48, 24, "Close", "Close", false, this::onClose);
        button(window.right() - 147, window.y + (compact ? 10 : 15), 79, 24, "HUD Profiles", "HUD Profiles", false,
                () -> minecraft.gui.setScreen(ToolScreen.hudProfilesScreen(this)));
        String filter = query.strip().toLowerCase(Locale.ROOT);
        matchingElements = hud.elements.stream().filter(element -> element.name.toLowerCase(Locale.ROOT).contains(filter)
                || displayName(element).toLowerCase(Locale.ROOT).contains(filter)).toList();
        listLimit = Math.max(0, matchingElements.size() * rowSize - 4 - elements.h);
        listScroll = Math.clamp(listScroll, 0, listLimit);
        for (int i = 0; i < matchingElements.size(); i++) {
            Element element = matchingElements.get(i);
            int y = elements.y + i * rowSize - listScroll;
            if (y + rowSize - 4 <= elements.y || y >= elements.bottom()) continue;
            addRenderableWidget(new ElementRow(element, y, elements.w - (listLimit > 0 ? 6 : 0)));
        }
        int tag = visibilityWidth();
        button(inspector.right() - tag - 9, inspector.y + 9, tag, 18, selected.enabled() ? "On" : "Off",
                selected.enabled() ? "Visible" : "Hidden", selected.enabled(), () -> { hud.toggle(selected); changed(); });
        addOptions();
        addScale();
        addThemes();
    }

    private void addSearch() {
        int textHeight = font.lineHeight;
        int x = searchArea.x + 8, y = searchArea.y + (searchArea.h - textHeight) / 2;
        int textWidth = searchArea.w - 16;
        if (search == null) {
            search = new EditBox(font, x, y, textWidth, textHeight, Component.literal("Search HUD elements"));
            search.setBordered(false);
            search.setTextShadow(false);
            search.setMaxLength(80);
            search.setHint(Component.literal("Search…"));
            search.setResponder(value -> {
                query = value;
                listScroll = 0;
                rebuildWidgets();
                setFocused(search);
                search.setFocused(true);
            });
        }
        search.setRectangle(textWidth, textHeight, x, y);
        addRenderableWidget(search);
    }

    private int visibilityWidth() {
        return (int)Math.ceil(SMALL.width(selected.enabled() ? "Visible" : "Hidden")) + 16;
    }

    private void addScale() {
        if (selected != hud.containers.element) {
            int y = scaleCard.y + 22;
            if (!controlsInStage && (y < settingsViewport.y || y + 12 > settingsViewport.bottom())) return;
            addRenderableWidget(new ScaleButton(false, scaleCard.x + 8, y));
            addRenderableWidget(new ScaleButton(true, scaleCard.right() - 20, y));
            sliders.add(new Slider(selected.scale, scaleCard.x + 30, scaleCard.right() - 30, y + 6));
        }
    }

    private void layout() {
        int w = Math.min(1200, width - 16), h = Math.min(700, height - 16);
        compact = w < 600 || h < 330;
        window = new Area((width - w) / 2, (height - h) / 2, w, h);
        int innerLeft = window.x + PANEL_PAD, innerWidth = w - 2 * PANEL_PAD;
        int labelTop = window.y + (compact ? 44 : 60), areaTop = labelTop + LABEL;
        int statusHeight = compact ? 22 : 27;
        footer = new Area(innerLeft, window.bottom() - statusHeight - 10, innerWidth, statusHeight);
        int contentBottom = footer.y - (compact ? 8 : 10);
        rowSize = (compact ? 22 : 26) + 4;
        int gap = compact ? 8 : 12;
        int listWidth = Math.clamp(Math.round(innerWidth * .19f), 116, 170);
        int inspectorWidth = Math.clamp(Math.round(innerWidth * .28f), 168, 250);
        int missing = 80 - (innerWidth - listWidth - inspectorWidth - 2 * gap);
        if (missing > 0) {
            listWidth = Math.max(80, listWidth - missing / 3);
            inspectorWidth = Math.max(120, inspectorWidth - (missing - missing / 3));
        }
        searchArea = new Area(innerLeft, areaTop, listWidth, compact ? 22 : 26);
        int listTop = searchArea.bottom() + 8;
        elements = new Area(innerLeft, listTop, listWidth, Math.max(0, contentBottom - listTop));
        inspector = new Area(innerLeft + innerWidth - inspectorWidth, areaTop, inspectorWidth, contentBottom - areaTop);
        int stageX = elements.right() + gap, stageWidth = Math.max(14, inspector.x - gap - stageX);
        controlsInStage = stageWidth >= 300;
        int stageBottom = controlsInStage ? contentBottom - CONTROL - 8 : contentBottom;
        stage = new Area(stageX, areaTop, stageWidth, Math.max(12, stageBottom - areaTop));
        previewScale = Math.max(.02f, Math.min(Math.max(8, stage.w - 16) / (float)width, Math.max(8, stage.h - 16) / (float)height));
        int previewW = Math.round(width * previewScale), previewH = Math.round(height * previewScale);
        canvas = new Area(stage.x + (stage.w - previewW) / 2, stage.y + (stage.h - previewH) / 2, previewW, previewH);
        settingsViewport = new Area(inspector.x, inspector.y + IDENTITY + 4, inspector.w, Math.max(0, inspector.h - IDENTITY - 4));
        if (controlsInStage) {
            int half = hasThemes() ? (stage.w - 4) / 2 : stage.w;
            scaleCard = new Area(stage.x, stage.bottom() + 8, half, CONTROL);
            themeCard = hasThemes() ? new Area(stage.x + half + 4, scaleCard.y, stage.w - half - 4, CONTROL) : null;
        }
    }

    private void addThemes() {
        themeViewport = null;
        themesLimit = 0;
        if (themeCard == null) return;
        int total = selected.style.choices().size();
        int columns = selected.legacyId().equals("targethud") ? Math.clamp((themeCard.w - 8) / 88, 1, 3) : (total + (total > 3 ? 1 : 0)) / (total > 3 ? 2 : 1);
        int row = total <= 3 ? 16 : 17;
        int top = themeCard.y + (total <= 3 ? 21 : 4), bottom = themeCard.bottom() - 4;
        int cellWidth = themeCard.w - 8;
        themesLimit = Math.max(0, ((total + columns - 1) / columns) * row - (bottom - top));
        String current = selected.style.value();
        if (themeElement != selected || !current.equals(themeChoice)) {
            int index = Math.max(0, selected.style.choices().indexOf(current));
            themesScroll = Math.max(0, (index / columns + 1) * row - (bottom - top));
            themeElement = selected;
            themeChoice = current;
        }
        themesScroll = Math.clamp(themesScroll, 0, themesLimit);
        themeViewport = new Area(themeCard.x + 3, top, themeCard.w - 6, bottom - top);
        if (!controlsInStage) themeViewport = themeViewport.clipY(settingsViewport);
        if (themesLimit > 0) cellWidth -= 5;
        for (int i = 0; i < total; i++) {
            int y = top + i / columns * row - themesScroll;
            if (y + row <= themeViewport.y || y >= themeViewport.bottom()) continue;
            String name = selected.style.choices().get(i);
            int column = i % columns, x = themeCard.x + 4 + cellWidth * column / columns;
            int w = themeCard.x + 4 + cellWidth * (column + 1) / columns - x - 1;
            addRenderableWidget(new ThemeCell(name, x, y, w, row - 1));
        }
    }

    private void addOptions() {
        int top = settingsViewport.y;
        var options = hud.inspectorOptions(selected, VibeFabric.MODULES.client);
        if (selected == hud.array.element) {
            options = new java.util.ArrayList<>(options);
            options.add(1, arrayModuleOption());
        }
        int cards = controlsInStage ? 0 : (CONTROL + 4) * (hasThemes() ? 2 : 1);
        int height = cards + options.stream().mapToInt(option -> optionHeight(option) + GAP
                + (option == expandedColor ? PICKER : 0)
                + (expanded(option) ? option.choices().size() * OPTION + GAP : 0)).sum();
        settingsLimit = Math.max(0, height - GAP - settingsViewport.h);
        settingsScroll = Math.clamp(settingsScroll, 0, settingsLimit);
        int y = top - settingsScroll;
        if (!controlsInStage) {
            scaleCard = new Area(inspector.x, y, inspector.w - (settingsLimit > 0 ? 6 : 0), CONTROL);
            themeCard = hasThemes() ? new Area(inspector.x, y + CONTROL + 4, scaleCard.w, CONTROL) : null;
            y += cards;
        }
        for (Option option : options) {
            String name = settingName(option);
            int step = optionHeight(option);
            int right = inspector.right() - 6;
            if (y + step > top && y < settingsViewport.bottom()) {
                draws.add(new SettingDraw(option, y, step));
                if (option.numeric()) sliders.add(new Slider(option, inspector.x + 10, right - 10, y + 26));
                else if (option.editableText()) {
                    if (y + 20 >= top && y + 36 <= settingsViewport.bottom()) {
                        var box = new EditBox(font, inspector.x + 8, y + 20, inspector.w - 22, 16, Component.literal(name));
                        box.setMaxLength(option.maxLength());
                        box.setValue(option.value());
                        box.setResponder(option::set);
                        addRenderableWidget(box);
                    }
                } else if (option.color()) addRenderableWidget(new ColorRow(option, name, y));
                else if (option.choices().equals(List.of("Off", "On"))) addRenderableWidget(new SettingToggle(option, y, step));
                else addRenderableWidget(new SettingMode(option, name, y, step));
            }
            y += step;
            if (option == expandedColor) {
                if (y + PICKER > top && y < settingsViewport.bottom())
                    colorPicker = new HudColorPicker(option, inspector.x + 8, y, inspector.w - 22);
                y += PICKER;
            }
            if (expanded(option)) {
                for (String choice : option.choices()) {
                    if (y + OPTION > top && y < settingsViewport.bottom())
                        addRenderableWidget(new ChoiceRow(option, choice, y));
                    y += OPTION;
                }
                y += GAP;
            }
            y += GAP;
        }
    }

    private Option arrayModuleOption() {
        var modules = VibeFabric.MODULES;
        var selectable = modules.all.stream().filter(module -> !module.alwaysEnabled())
                .sorted(java.util.Comparator.comparing(dev.vibe.fabric.module.Modules.Module::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
        var names = selectable.stream().map(dev.vibe.fabric.module.Modules.Module::name).toList();
        var visible = selectable.stream().filter(modules::arrayVisible).map(dev.vibe.fabric.module.Modules.Module::name).toList();
        if (arrayModules == null || !arrayModules.choices().equals(names)) {
            expandedMulti.remove(arrayModules);
            arrayModules = Option.multi("ArrayList Modules", names, visible);
            arrayModules.onChange(ignored -> {
                for (var module : selectable) {
                    if (modules.arrayVisible(module) != arrayModules.selected(module.name())) modules.toggleArrayVisibility(module);
                }
            });
        } else arrayModules.set(String.join(",", visible));
        return arrayModules;
    }

    private boolean expanded(Option option) {
        return option.multi() ? expandedMulti.contains(option) : option == expandedOption;
    }

    private boolean hasThemes() { return selected != hud.instruments.bar; }

    private String settingName(Option option) {
        String label = option.label();
        if (label.equals("Chat Infinite Scrolling")) return LanguageManager.translate("Extended History");
        if (selected == hud.array.element)
            return LanguageManager.translate(label.replaceFirst("(?i)^Array(?:List)?\\s*", ""));
        String prefix = switch (selected.name) {
            case "Custom Chat" -> "Chat";
            case "Custom Hotbar" -> "Hotbar";
            case "Custom Tab" -> "Tab";
            default -> selected.name;
        };
        return LanguageManager.translate(label.startsWith(prefix + " ") ? label.substring(prefix.length() + 1) : label);
    }

    private static String displayName(Element element) {
        return LanguageManager.translate(switch (element.name) {
            case "Array List" -> "Array list";
            case "Motion Graph" -> "Motion graph";
            case "CPS Graph" -> "CPS graph";
            case "Session Info" -> "Statistics";
            default -> element.name;
        });
    }

    private static int optionHeight(Option option) {
        return option.editableText() ? TEXT_ROW : option.numeric() ? SLIDER_ROW : ROW;
    }

    private void button(int x, int y, int w, int h, String label, String title, boolean active, Runnable action) {
        var face = w <= 92 ? COMPACT : SMALL;
        var control = addRenderableWidget(new Glass.Control(THEME, x, y, w, h, label, active, action)).title(title).font(face);
        if (face.width(title) > w - 5) control.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(title)));
    }

    private void scale(int direction) {
        selected.scale.set(Integer.toString(selected.scale.number() + direction * 5));
        changed();
    }

    private void changed() {
        hud.updateBounds();
        if (minecraft.level != null) minecraft.gui.hud.getChat().rescaleChat();
        VibeFabric.saveSettings();
        changedAt = System.nanoTime();
        rebuildWidgets();
    }

    private void choose(Element element) {
        if (selected != element) {
            expandedOption = null;
            expandedMulti.clear();
            expandedColor = null;
            settingsScroll = 0;
        }
        selected = element;
        int index = matchingElements.indexOf(element);
        if (index >= 0) {
            int row = index * rowSize;
            if (row < listScroll) listScroll = row;
            if (row + rowSize > listScroll + elements.h) listScroll = row + rowSize - elements.h;
        }
        rebuildWidgets();
    }

    @Override public void extractBackground(GuiGraphicsExtractor graphics) {
        if (minecraft.level == null) MenuBackdrops.draw(graphics);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
        Glass.panel(graphics, THEME, window.x, window.y, window.w, window.h);
        TITLE.draw(graphics, "HUD editor", elements.x, window.y + (compact ? 10 : 14), Glass.TEXT);
        SMALL.draw(graphics, "Arrange your in-game overlay", elements.x, window.y + (compact ? 27 : 33), Glass.MUTED);
        columnTitle(graphics, searchArea, "HUD elements");
        Glass.field(graphics, THEME, searchArea.x, searchArea.y, searchArea.w, searchArea.h, search.isFocused());
        if (matchingElements.isEmpty())
            left(graphics, COMPACT, "No matching elements", elements.x + 8, elements.y,
                    elements.w - 16, rowSize, Glass.MUTED);
        columnTitle(graphics, stage, "Live preview");
        columnTitle(graphics, inspector, "Inspector");
        int count = (int)hud.elements.stream().filter(Element::enabled).count();
        String countLabel = count + "/" + hud.elements.size();
        int countWidth = (int)Math.ceil(COMPACT.width(countLabel)) + 2;
        if (elements.w - countWidth > SMALL.width("HUD elements") + 6)
            left(graphics, COMPACT, countLabel, searchArea.right() - countWidth, searchArea.y - LABEL, countWidth, LABEL - 1, Glass.MUTED);
        if (stage.w >= 116) left(graphics, COMPACT, width + " × " + height, stage.right() - 51, stage.y - LABEL,
                49, LABEL - 1, Glass.MUTED);
        preview(graphics);
        surface(graphics, new Area(inspector.x, inspector.y, inspector.w, IDENTITY));
        int identityText = inspector.w - visibilityWidth() - 24;
        left(graphics, inspector.w < 150 ? COMPACT : SMALL, displayName(selected), inspector.x + 8, inspector.y + 2, identityText, 15, Glass.TEXT);
        String coordinates = "X " + selected.x(width) + "  Y " + selected.y(height);
        left(graphics, COMPACT, coordinates, inspector.x + 8, inspector.y + 17, identityText, 14, Glass.MUTED);
        if (!controlsInStage) graphics.enableScissor(settingsViewport.x, settingsViewport.y, settingsViewport.right(), settingsViewport.bottom());
        drawScale(graphics);
        if (themeCard != null) {
            surface(graphics, themeCard);
            if (selected.style.choices().size() <= 3)
                left(graphics, SMALL, selected == hud.ghosts.element || selected == hud.health ? "Style" : "Theme",
                        themeCard.x + 8, themeCard.y + 3, themeCard.w - 16, 16, Glass.TEXT);
            int top = themeCard.y + (selected.style.choices().size() <= 3 ? 21 : 4);
            scrollbar(graphics, new Area(themeCard.x, top, themeCard.w - 1, themeCard.bottom() - 4 - top), themesScroll, themesLimit, 8);
        }
        if (!controlsInStage) graphics.disableScissor();
        graphics.enableScissor(settingsViewport.x, settingsViewport.y, settingsViewport.right() - 6, settingsViewport.bottom());
        try {
            for (SettingDraw draw : draws) {
                if (!draw.option.numeric() && !draw.option.editableText()) continue;
                surface(graphics, new Area(inspector.x, draw.y, inspector.w - 6, draw.height));
                String value = draw.option.numeric() ? draw.option.display() : "";
                int amount = value.isEmpty() ? 0 : (int)Math.ceil(SMALL.width(value));
                left(graphics, SMALL, settingName(draw.option), inspector.x + 10, draw.y + 2,
                        inspector.w - amount - 34, 17, Glass.TEXT);
                if (amount > 0) left(graphics, SMALL, value, inspector.right() - 16 - amount, draw.y + 2,
                        amount + 2, 17, MenuBackdrops.accent());
            }
            for (Slider slider : sliders) if (slider.option != selected.scale) drawSlider(graphics, slider);
        } finally { graphics.disableScissor(); }
        for (Slider slider : sliders) if (slider.option == selected.scale) drawSlider(graphics, slider);
        surface(graphics, footer);
        int accent = MenuBackdrops.accent();
        boolean saved = System.nanoTime() - changedAt < 2_000_000_000L;
        int success = 0xff70edab;
        Glass.round(graphics, footer.x + 9, footer.y + footer.h / 2 - 2, 4, 4, 2, saved ? success : accent);
        int statusWidth = saved ? (int)Math.ceil(SMALL.width("Changed")) + 16 : 0;
        left(graphics, SMALL, "Drag elements | ESC to save and return", footer.x + 20, footer.y, footer.w - 30 - statusWidth, footer.h, Glass.MUTED);
        if (saved) left(graphics, SMALL, "Changed", footer.right() - statusWidth + 4, footer.y, statusWidth - 8, footer.h, success);
        scrollbar(graphics, elements, listScroll, listLimit, 12);
        scrollbar(graphics, settingsViewport, settingsScroll, settingsLimit, 12);
        super.extractRenderState(graphics);
        if (colorPicker != null) {
            graphics.enableScissor(settingsViewport.x, settingsViewport.y, settingsViewport.right() - 6, settingsViewport.bottom());
            try { colorPicker.drawInline(graphics); } finally { graphics.disableScissor(); }
        }
    }

    private void drawScale(GuiGraphicsExtractor g) {
        surface(g, scaleCard);
        if (selected == hud.containers.element) {
            ClickThemeDesign.centered(g, SMALL, "Fixed native layout", scaleCard.x, scaleCard.y, scaleCard.w, scaleCard.h, Glass.MUTED);
            return;
        }
        String percent = selected.scale.number() + "%";
        int percentWidth = (int)Math.ceil(SMALL.width(percent));
        left(g, SMALL, "Scale", scaleCard.x + 10, scaleCard.y + 4, scaleCard.w - percentWidth - 28, 17, Glass.TEXT);
        left(g, SMALL, percent, scaleCard.right() - 10 - percentWidth, scaleCard.y + 4, percentWidth + 2, 17, MenuBackdrops.accent());
    }

    private void columnTitle(GuiGraphicsExtractor g, Area column, String title) {
        left(g, SMALL, title, column.x + 1, column.y - LABEL, column.w - 2, LABEL - 1, Glass.TEXT);
    }

    private static void surface(GuiGraphicsExtractor g, Area area) {
        Glass.field(g, THEME, area.x, area.y, area.w, area.h, false);
    }

    private void preview(GuiGraphicsExtractor g) {
        hud.watermark.measure(minecraft, width, true);
        hud.array.measure(font, width, height, true);
        hud.effects.measure(minecraft, height, true);
        hud.customHealth.measurePreview();
        hud.customHotbar.measurePreview(minecraft);
        hud.customTab.measurePreview(minecraft, width, height);
        hud.blockCounter.measure(minecraft, true);
        hud.measureIsland(minecraft, width, height, true);
        hud.measureBasics(minecraft, width, height, true);
        surface(g, stage);
        Glass.round(g, canvas.x - 1, canvas.y - 1, canvas.w + 2, canvas.h + 2, 4, 0x95607989);
        Glass.round(g, canvas.x, canvas.y, canvas.w, canvas.h, 3, 0xe50a131d);
        g.enableScissor(canvas.x, canvas.y, canvas.right(), canvas.bottom());
        try {
            int accent = MenuBackdrops.accent();
            if (minecraft.level != null) MenuCompositor.hudPreview(g, canvas.x, canvas.y, canvas.w, canvas.h);
            for (Element element : hud.elements) {
                if (element == hud.containers.element ? selected == element : element.enabled())
                    element.draw(g, elementLeft(element), elementTop(element), true, previewScale);
            }
            fill(g, canvas.x + canvas.w / 2, canvas.y, 1, canvas.h, 0x286b9ca7);
            fill(g, canvas.x, canvas.y + canvas.h / 2, canvas.w, 1, 0x286b9ca7);
            if (guideX >= 0) fill(g, Math.min(canvas.right() - 1, canvas.x + Math.round(guideX * previewScale)), canvas.y, 1, canvas.h, accent);
            if (guideY >= 0) fill(g, canvas.x, Math.min(canvas.bottom() - 1, canvas.y + Math.round(guideY * previewScale)), canvas.w, 1, accent);
            if (selected == hud.containers.element || !selected.enabled()) return;
            Area bounds = bounds(selected);
            fill(g, bounds.x, bounds.y, bounds.w, 1, accent);
            fill(g, bounds.x, bounds.bottom() - 1, bounds.w, 1, accent);
            fill(g, bounds.x, bounds.y, 1, bounds.h, accent);
            fill(g, bounds.right() - 1, bounds.y, 1, bounds.h, accent);
            Glass.round(g, bounds.right() - 3, bounds.bottom() - 3, 6, 6, 3, accent);
            if (selected == hud.chat) {
                Glass.round(g, bounds.right() - 2, bounds.y + bounds.h / 2 - 4, 4, 8, 2, accent);
                Glass.round(g, bounds.x + bounds.w / 2 - 4, bounds.bottom() - 2, 8, 4, 2, accent);
            }
        } finally { g.disableScissor(); }
    }

    private void drawSlider(GuiGraphicsExtractor g, Slider s) {
        int w = s.right - s.left;
        if (w < 3) return;
        double span = s.option.maximum() - s.option.minimum();
        int begun = span <= 0 ? 0 : (int)Math.round(w * (s.option.upper() - s.option.minimum()) / span);
        int lower = span <= 0 || !s.option.ranged() ? 0 : (int)Math.round(w * (s.option.lower() - s.option.minimum()) / span);
        int accent = MenuBackdrops.accent();
        Glass.round(g, s.left, s.y - 1, w, 3, 1, 0x9d293d4b);
        if (begun > lower) Glass.round(g, s.left + lower, s.y - 1, begun - lower, 3, 1, accent);
        Glass.round(g, s.left + begun - 3, s.y - 3, 6, 6, 3, Glass.TEXT);
        if (s.option.ranged()) Glass.round(g, s.left + lower - 3, s.y - 3, 6, 6, 3, Glass.TEXT);
    }

    private void scrollbar(GuiGraphicsExtractor g, Area a, int value, int maximum, int minimumThumb) {
        if (maximum < 1 || a.h <= 0) return;
        int thumb = ScrollbarDrag.thumb(a.h, maximum, minimumThumb);
        int top = a.y + Math.round((a.h - thumb) * value / (float)maximum);
        int color = MenuBackdrops.accent();
        fill(g, a.right() - 3, a.y, 2, a.h, 0x306d98b5);
        ClickThemeDesign.lavaHalo(g, a.right() - 3, top, 2, thumb, 1, color, .4f);
        fill(g, a.right() - 3, top, 2, thumb, ClickThemeDesign.alpha(color, 215));
    }

    private int elementLeft(Element element) { return canvas.x + Math.round(element.x(width) * previewScale); }
    private int elementTop(Element element) { return canvas.y + Math.round(element.y(height) * previewScale); }

    private Area bounds(Element element) {
        return new Area(elementLeft(element), elementTop(element), Math.max(1, Math.round(element.width() * previewScale)),
                Math.max(1, Math.round(element.height() * previewScale)));
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        int direction = (int)Math.signum(vertical);
        if (themeViewport != null && themeViewport.has(x, y) && themesLimit > 0) {
            themesScroll = Math.clamp(themesScroll - direction * 17, 0, themesLimit);
        } else if (elements.has(x, y)) {
            listScroll = Math.clamp(listScroll - direction * 2 * rowSize, 0, listLimit);
        } else if (inspector.has(x, y)) {
            settingsScroll = Math.clamp(settingsScroll - direction * 24, 0, settingsLimit);
        } else return super.mouseScrolled(x, y, horizontal, vertical);
        rebuildWidgets();
        return true;
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double x = event.x(), y = event.y();
        if (event.buttonInfo().isLeftMouse()) {
            if (colorPicker != null && settingsViewport.has(x, y) && colorPicker.clickInline(x, y)) {
                pickingColor = true;
                return true;
            }
            if (themeViewport != null && themeViewport.h > 0 && themeViewport.has(x, y) && x >= themeCard.right() - 8
                    && themesLimit > 0) {
                return beginScroll(themeCard.y + (selected.style.choices().size() <= 3 ? 21 : 4), themeCard.bottom() - 4,
                        themesScroll, themesLimit, 8, y, scroll -> themesScroll = scroll);
            }
            if (listLimit > 0 && elements.has(x, y) && x >= elements.right() - 6)
                return beginScroll(elements.y, elements.bottom(), listScroll, listLimit, 12, y, scroll -> listScroll = scroll);
            if (settingsLimit > 0 && settingsViewport.has(x, y) && x >= settingsViewport.right() - 6)
                return beginScroll(settingsViewport.y, settingsViewport.bottom(), settingsScroll, settingsLimit, 12, y, scroll -> settingsScroll = scroll);
            for (Slider slider : sliders) {
                boolean scale = slider.option == selected.scale;
                if (scale ? x < slider.left - 3 || x > slider.right + 3 || Math.abs(y - slider.y) > 5
                        : !settingsViewport.has(x, y) || y < slider.y - 26 || y >= slider.y - 26 + SLIDER_ROW) continue;
                activeSlider = slider;
                double ratio = slider.ratio(x);
                sliderDrag = slider.option.beginSlide(ratio);
                sliderDrag.accept(ratio);
                hud.updateBounds();
                return true;
            }
            if (canvas.has(x, y)) {
                Area a = bounds(selected);
                if (selected != hud.containers.element && selected.enabled()) {
                    if (Math.abs(x - a.right()) <= 5 && Math.abs(y - a.bottom()) <= 5) return beginDrag(selected, x, y, 3);
                    if (selected == hud.chat) {
                        if (Math.abs(x - a.right()) <= 5 && Math.abs(y - (a.y + a.h / 2)) <= 6) return beginDrag(selected, x, y, 1);
                        if (Math.abs(x - (a.x + a.w / 2)) <= 6 && Math.abs(y - a.bottom()) <= 5) return beginDrag(selected, x, y, 2);
                    }
                }
                for (Element element : hud.elements.reversed()) {
                    if (element != hud.containers.element && element.enabled() && bounds(element).has(x, y))
                        return beginDrag(element, x, y, 0);
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    private boolean beginScroll(int top, int bottom, int value, int limit, int thumb, double y, java.util.function.IntConsumer update) {
        scrollDrag = new ScrollbarDrag(top, bottom, value, limit, thumb, (int)y);
        scrollUpdate = update;
        update.accept(scrollDrag.at((int)y));
        rebuildWidgets();
        return true;
    }

    private boolean beginDrag(Element element, double x, double y, int axis) {
        dragging = element;
        resizeAxis = axis;
        startMouseX = x;
        startMouseY = y;
        startX = element.x(width);
        startY = element.y(height);
        startScale = element.scale.number();
        startWidth = hud.chatStyle.width.getInt();
        startHeight = hud.chatStyle.height.getInt();
        choose(element);
        return true;
    }

    @Override public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        if (scrollDrag != null) {
            scrollUpdate.accept(scrollDrag.at((int)event.y()));
            rebuildWidgets();
            return true;
        }
        if (pickingColor && colorPicker != null) {
            colorPicker.drag(event.x(), event.y());
            return true;
        }
        if (activeSlider != null) {
            sliderDrag.accept(activeSlider.ratio(event.x()));
            hud.updateBounds();
            return true;
        }
        if (dragging == null) return super.mouseDragged(event, deltaX, deltaY);
        double dx = (event.x() - startMouseX) / previewScale, dy = (event.y() - startMouseY) / previewScale;
        switch (resizeAxis) {
            case 1 -> hud.chatWidth.set(Integer.toString((int)Math.round(startWidth + dx / dragging.scale())));
            case 2 -> hud.chatHeight.set(Integer.toString((int)Math.round(startHeight + dy / dragging.scale())));
            case 3 -> {
                double w = dragging.baseWidth(), h = dragging.baseHeight();
                dragging.scale.set(Integer.toString(startScale + (int)Math.round(100 * (dx * w + dy * h) / (w * w + h * h))));
            }
            default -> moveElement(startX + (int)Math.round(dx), startY + (int)Math.round(dy));
        }
        if (resizeAxis != 0) {
            hud.updateBounds();
            dragging.moveTo(startX, startY, width, height);
        }
        return true;
    }

    private void moveElement(int x, int y) {
        Snap horizontal = nearestGuide(x, dragging.width(), true);
        Snap vertical = nearestGuide(y, dragging.height(), false);
        guideX = horizontal.guide;
        guideY = vertical.guide;
        dragging.moveTo(x + horizontal.delta, y + vertical.delta, width, height);
    }

    private Snap nearestGuide(int position, int size, boolean horizontal) {
        int viewport = horizontal ? width : height;
        Snap best = new Snap(-1, 0);
        best = align(best, position, size, 0, viewport);
        for (Element other : hud.elements) {
            if (other == dragging || !other.enabled() || other == hud.containers.element) continue;
            best = align(best, position, size, horizontal ? other.x(width) : other.y(height),
                    horizontal ? other.width() : other.height());
        }
        return best;
    }

    private static Snap align(Snap best, int position, int size, int target, int targetSize) {
        for (int guide : new int[]{target, target + targetSize / 2, target + targetSize})
            for (int point : new int[]{position, position + size / 2, position + size}) {
                int delta = guide - point;
                if (Math.abs(delta) < (best.guide < 0 ? 6 : Math.abs(best.delta))) best = new Snap(guide, delta);
            }
        return best;
    }

    private record Snap(int guide, int delta) { }
    @Override public boolean mouseReleased(MouseButtonEvent event) {
        if (scrollDrag != null) {
            scrollDrag = null;
            scrollUpdate = null;
            return true;
        }
        if (pickingColor) {
            pickingColor = false;
            if (colorPicker != null) colorPicker.release();
            changed();
            return true;
        }
        if (dragging == null && activeSlider == null) return super.mouseReleased(event);
        dragging = null;
        activeSlider = null;
        sliderDrag = null;
        guideX = guideY = -1;
        changed();
        return true;
    }

    @Override public void onClose() {
        VibeFabric.saveSettings();
        minecraft.gui.setScreen(parent);
    }

    @Override public boolean isPauseScreen() { return false; }

    private static void paintToggle(GuiGraphicsExtractor graphics, int x, int y, boolean on) {
        Glass.round(graphics, x, y, 22, 12, 6, on ? MenuBackdrops.accent() : 0xff486172);
        Glass.round(graphics, x + (on ? 11 : 1), y + 1, 10, 10, 5, on ? 0xff141e27 : Glass.MUTED);
    }

    private abstract static class EditorButton extends AbstractButton {
        EditorButton(String label, int x, int y, int width, int height) {
            super(x, y, width, height, Component.literal(label));
        }

        @Override protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }

    private final class ElementRow extends EditorButton {
        private final Element element;

        ElementRow(Element element, int y, int w) {
            super(element.name, elements.x, y, w, rowSize - 4);
            this.element = element;
        }

        @Override public boolean isMouseOver(double x, double y) {
            return elements.has(x, y) && super.isMouseOver(x, y);
        }

        @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
            if (!isMouseOver(event.x(), event.y())) return false;
            if (event.buttonInfo().isLeftMouse() && event.x() >= getX() + width - 32) {
                choose(element);
                hud.toggle(element);
                changed();
                return true;
            }
            return super.mouseClicked(event, doubleClick);
        }

        @Override public void onPress(InputWithModifiers input) { choose(element); }

        @Override protected void extractContents(GuiGraphicsExtractor g) {
            g.enableScissor(elements.x, elements.y, elements.right(), elements.bottom());
            try {
                int x = getX(), y = getY();
                LegacyMenuPaint.glass(g, x, y, width, height, MenuBackdrops.accent(), false,
                        element == selected ? .52f : isHovered() ? .24f : 0f);
                int pad = compact ? 8 : 10;
                left(g, BODY, displayName(element), x + pad, y, width - 32 - pad, height, element.enabled() ? Glass.TEXT : Glass.MUTED);
                paintToggle(g, x + width - 28, y + (height - 12) / 2, element.enabled());
            } finally { g.disableScissor(); }
        }
    }

    private final class ScaleButton extends EditorButton {
        private final boolean increase;

        ScaleButton(boolean increase, int x, int y) {
            super(increase ? "+" : "−", x, y, 12, 12);
            this.increase = increase;
        }

        @Override public void onPress(InputWithModifiers input) { scale(increase ? 1 : -1); }

        @Override protected void extractContents(GuiGraphicsExtractor g) {
            int x = getX(), y = getY(), color = isHovered() ? Glass.TEXT : Glass.MUTED;
            Glass.round(g, x, y, 12, 12, 4, isHovered() ? 0x99638a9c : 0x60537c90);
            fill(g, x + 3, y + 5, 6, 2, color);
            if (increase) fill(g, x + 5, y + 3, 2, 6, color);
        }
    }

    private final class ThemeCell extends EditorButton {
        ThemeCell(String theme, int x, int y, int w, int h) { super(theme, x, y, w, h); }

        @Override public boolean isMouseOver(double x, double y) {
            return themeViewport.has(x, y) && super.isMouseOver(x, y);
        }

        @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
            return isMouseOver(event.x(), event.y()) && super.mouseClicked(event, doubleClick);
        }

        @Override public void onPress(InputWithModifiers input) {
            selected.style.set(getMessage().getString());
            changed();
        }

        @Override protected void extractContents(GuiGraphicsExtractor g) {
            g.enableScissor(themeViewport.x, themeViewport.y, themeViewport.right(), themeViewport.bottom());
            try {
                String name = getMessage().getString();
                boolean on = name.equals(selected.style.value());
                if (on || isHovered())
                    LegacyMenuPaint.glass(g, getX(), getY(), width, height, MenuBackdrops.accent(), false, on ? .53f : .27f);
                String label = name.equals("LiquidGlass") && selected != hud.instruments.countdown ? "Glass" : name;
                ClickThemeDesign.centered(g, width < 47 ? COMPACT : SMALL, label, getX(), getY(), width, height, on ? Glass.TEXT : Glass.MUTED);
            } finally { g.disableScissor(); }
        }
    }

    private abstract class InspectorRow extends EditorButton {
        InspectorRow(String name, int x, int y, int width, int height) {
            super(name, x, y, width, height);
        }

        @Override public boolean isMouseOver(double x, double y) {
            return settingsViewport.has(x, y) && super.isMouseOver(x, y);
        }

        @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
            return isMouseOver(event.x(), event.y()) && super.mouseClicked(event, doubleClick);
        }

        @Override protected final void extractContents(GuiGraphicsExtractor graphics) {
            graphics.enableScissor(settingsViewport.x, settingsViewport.y, settingsViewport.right() - 6, settingsViewport.bottom());
            try { paint(graphics); } finally { graphics.disableScissor(); }
        }

        abstract void paint(GuiGraphicsExtractor graphics);
    }

    private final class ColorRow extends InspectorRow {
        private final Option option;

        ColorRow(Option option, String name, int y) {
            super(name, inspector.x, y, inspector.w - 6, ROW);
            this.option = option;
        }

        @Override public void onPress(InputWithModifiers input) {
            expandedColor = expandedColor == option ? null : option;
            rebuildWidgets();
        }

        @Override void paint(GuiGraphicsExtractor g) {
            int x = getX(), y = getY(), swatch = x + width - 30;
            LegacyMenuPaint.glass(g, x, y, width, height, MenuBackdrops.accent(), false, isHovered() ? .23f : 0f);
            Glass.round(g, swatch - 1, y + 5, 22, 14, 4, 0x80567482);
            for (int i = 0; i < 20; i += 3) for (int j = 0; j < 12; j += 3)
                fill(g, swatch + i, y + 6 + j, Math.min(20 - i, 3), 3, (i + j) % 2 == 0 ? 0xffd5d5d5 : 0xff6a6a6a);
            fill(g, swatch, y + 6, 20, 12, option.argb());
            String label = getMessage().getString(), hex = option.value();
            int right = swatch - 8, size = (int)Math.ceil(COMPACT.width(hex));
            if (SMALL.width(label) + size + 26 < swatch - x) {
                left(g, COMPACT, hex, right - size, y, size + 2, height, Glass.MUTED);
                right -= size + 8;
            }
            left(g, SMALL, label, x + 10, y, right - x - 10, height, Glass.TEXT);
        }
    }

    private final class ChoiceRow extends InspectorRow {
        private final Option option;
        private final String choice;

        ChoiceRow(Option option, String choice, int y) {
            super(choice, inspector.x + 4, y, inspector.w - 14, OPTION);
            this.option = option;
            this.choice = choice;
        }

        @Override public void onPress(InputWithModifiers input) {
            if (option.multi()) option.toggle(choice);
            else { option.set(choice); expandedOption = null; }
            changed();
        }

        @Override void paint(GuiGraphicsExtractor g) {
            boolean checked = option.selected(choice);
            int x = getX(), y = getY(), accent = MenuBackdrops.accent();
            if (isHovered() || checked && !option.multi())
                Glass.round(g, x, y, width, height, 6, ClickThemeDesign.alpha(accent, checked ? 70 : 36));
            if (option.multi()) {
                Glass.round(g, x + 6, y + 4, 10, 10, 3, checked ? accent : 0x95436277);
                if (checked) {
                    HudPrimitives.line(g, x + 8, y + 9, x + 10, y + 11, 1.4f, 0xff141e27);
                    HudPrimitives.line(g, x + 10, y + 11, x + 14, y + 7, 1.4f, 0xff141e27);
                } else Glass.round(g, x + 7, y + 5, 8, 8, 2, 0x90212a35);
            } else if (checked) Glass.round(g, x + 6, y + 7, 4, 4, 2, accent);
            int pad = option.multi() ? 22 : 16;
            int color = option.multi() ? checked ? Glass.TEXT : Glass.MUTED : checked ? accent : Glass.TEXT;
            left(g, SMALL, LanguageManager.translate(choice), x + pad, y, width - pad - 6, height, color);
        }
    }

    private final class SettingToggle extends InspectorRow {
        private final Option option;

        SettingToggle(Option option, int y, int h) {
            super(settingName(option), inspector.x, y, inspector.w - 6, h);
            this.option = option;
        }

        @Override public void onPress(InputWithModifiers input) { option.adjust(1); changed(); }

        @Override void paint(GuiGraphicsExtractor g) {
            int x = getX(), y = getY();
            LegacyMenuPaint.glass(g, x, y, width, height, MenuBackdrops.accent(), false, isHovered() ? .23f : 0f);
            left(g, SMALL, getMessage().getString(), x + 10, y, width - 46, height, Glass.TEXT);
            paintToggle(g, x + width - 32, y + (height - 12) / 2, option.on());
        }
    }

    private final class SettingMode extends InspectorRow {
        private final Option option;

        SettingMode(Option option, String label, int y, int h) {
            super(label, inspector.x, y, inspector.w - 6, h);
            this.option = option;
        }

        @Override public void onPress(InputWithModifiers input) {
            if (option.multi()) {
                if (!expandedMulti.add(option)) expandedMulti.remove(option);
            } else expandedOption = expandedOption == option ? null : option;
            rebuildWidgets();
        }

        @Override void paint(GuiGraphicsExtractor graphics) {
            int x = getX(), y = getY();
            boolean open = expanded(option);
            int accent = MenuBackdrops.accent();
            LegacyMenuPaint.glass(graphics, x, y, width, height, accent, false, isHovered() ? .23f : 0f);
            String value = COMPACT.fit(option.display(), width / 2 - 19);
            int amount = (int)Math.ceil(COMPACT.width(value));
            left(graphics, SMALL, getMessage().getString(), x + 10, y, width - amount - 42, height, Glass.TEXT);
            left(graphics, COMPACT, value, x + width - 25 - amount, y, amount + 2, height, option.multi() ? Glass.MUTED : accent);
            int right = x + width - 15, mid = y + height / 2;
            int direction = open ? 1 : -1;
            HudPrimitives.line(graphics, right - 3, mid + direction * 2, right, mid - direction * 2, 1, Glass.MUTED);
            HudPrimitives.line(graphics, right, mid - direction * 2, right + 3, mid + direction * 2, 1, Glass.MUTED);
        }
    }

    private record SettingDraw(Option option, int y, int height) { }
    private record Slider(Option option, int left, int right, int y) {
        double ratio(double x) { return right <= left ? 0 : (x - left) / (right - left); }
    }
    private record Area(int x, int y, int w, int h) {
        int right() { return x + w; }
        int bottom() { return y + h; }
        boolean has(double px, double py) { return px >= x && px < right() && py >= y && py < bottom(); }
        Area clipY(Area clip) {
            int top = Math.max(y, clip.y);
            return new Area(x, top, w, Math.max(0, Math.min(bottom(), clip.bottom()) - top));
        }
    }
}
