package dev.vibe.fabric.screen;

import static dev.vibe.fabric.screen.ClickThemeDesign.fill;
import static dev.vibe.fabric.screen.ClickThemeDesign.left;
import static dev.vibe.fabric.screen.LegacyMenuFont.*;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.screen.HudLayout.Element;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Legacy HUD elements, live canvas, inspector, and status strip. */
public final class HudEditor extends Screen {
    private static final Glass.Theme THEME = Glass.Theme.LAVALAMP;
    private static final int PANEL_PAD = 14, LABEL = 15, IDENTITY = 34, CONTROL = 42;
    private final Screen parent;
    private final HudLayout hud = VibeFabric.HUD;
    private final List<SettingDraw> draws = new ArrayList<>();
    private final List<Slider> sliders = new ArrayList<>();
    private Element selected = hud.elements.stream().filter(Element::enabled).findFirst().orElse(hud.elements.getFirst());
    private Element dragging;
    private Slider activeSlider;
    private HudColorPicker colorPicker;
    private Option expandedOption;
    private Area window, elements, stage, canvas, inspector, scaleCard, themeCard, footer;
    private double startMouseX, startMouseY;
    private float previewScale;
    private boolean themesOpen;
    private int rowSize, listScroll, settingsScroll, themesScroll, listRoom, settingsLimit, themesLimit;
    private int startX, startY, startScale, startWidth, startHeight, resizeAxis;
    private int guideX = -1, guideY = -1;

    public HudEditor(Screen parent) {
        super(Component.literal("HUD Editor"));
        this.parent = parent;
    }

    @Override protected void init() {
        draws.clear();
        sliders.clear();
        layout();
        button(window.right() - 63, window.y + 10, 48, 23, "Done", "Close", false, this::onClose);
        listRoom = Math.max(1, elements.h / rowSize);
        listScroll = Math.clamp(listScroll, 0, Math.max(0, hud.elements.size() - listRoom));
        for (int i = listScroll; i < Math.min(hud.elements.size(), listScroll + listRoom); i++) {
            Element element = hud.elements.get(i);
            int y = elements.y + (i - listScroll) * rowSize;
            int w = elements.w - 6, h = rowSize - 4;
            button(elements.x, y, w - 24, h, element.name, element.name, element == selected, () -> choose(element));
            button(elements.x + w - 23, y, 23, h, "Toggle " + element.name, element.enabled() ? "●" : "○",
                    element.enabled(), () -> {
                        selected = element;
                        selected.shown.adjust(1);
                        changed();
                    });
        }
        int tag = Math.min(50, inspector.w / 2);
        button(inspector.right() - tag - 7, inspector.y + 8, tag, 18, selected.shown.value(),
                selected.enabled() ? "Visible" : "Hidden", selected.enabled(), () -> { selected.shown.adjust(1); changed(); });
        if (selected != hud.containers.element) {
            button(scaleCard.x + 7, scaleCard.bottom() - 15, 13, 12, "−", "−", false, () -> scale(-1));
            button(scaleCard.right() - 20, scaleCard.bottom() - 15, 13, 12, "+", "+", false, () -> scale(1));
            sliders.add(new Slider(selected.scale, scaleCard.x + 27, scaleCard.right() - 27, scaleCard.bottom() - 9));
        }
        button(themeCard.x + 8, themeCard.bottom() - 19, themeCard.w - 16, 16, selected.style.value(), selected.style.value(),
                themesOpen, () -> { themesOpen = !themesOpen; themesScroll = 0; rebuildWidgets(); });
        if (themesOpen) addThemes();
        else addOptions();
    }

    private void layout() {
        int w = Math.min(1200, width - 16), h = Math.min(700, height - 16);
        boolean compact = w < 600 || h < 330;
        window = new Area((width - w) / 2, (height - h) / 2, w, h);
        int innerLeft = window.x + PANEL_PAD, innerWidth = w - 2 * PANEL_PAD;
        int labelTop = window.y + (compact ? 44 : 60), areaTop = labelTop + LABEL;
        int statusHeight = compact ? 22 : 27;
        footer = new Area(innerLeft, window.bottom() - statusHeight - 10, innerWidth, statusHeight);
        int contentBottom = footer.y - (compact ? 8 : 10);
        rowSize = (compact ? 22 : 26) + 4;
        int gap = compact ? 8 : 12;
        int listWidth = Math.clamp(Math.round(innerWidth * .19f), compact ? 102 : 116, 170);
        int inspectorWidth = Math.clamp(Math.round(innerWidth * .28f), compact ? 133 : 168, 250);
        int missing = 80 - (innerWidth - listWidth - inspectorWidth - 2 * gap);
        if (missing > 0) {
            listWidth = Math.max(70, listWidth - missing / 3);
            inspectorWidth = Math.max(100, inspectorWidth - (missing - missing / 3));
        }
        elements = new Area(innerLeft, areaTop, listWidth, contentBottom - areaTop);
        inspector = new Area(innerLeft + innerWidth - inspectorWidth, areaTop, inspectorWidth, contentBottom - areaTop);
        int stageX = elements.right() + gap, stageWidth = Math.max(14, inspector.x - gap - stageX);
        boolean controlsUnderStage = stageWidth >= 300;
        int stageBottom = controlsUnderStage ? contentBottom - CONTROL - 8 : contentBottom;
        stage = new Area(stageX, areaTop, stageWidth, Math.max(12, stageBottom - areaTop));
        previewScale = Math.max(.02f, Math.min(Math.max(8, stage.w - 16) / (float)width, Math.max(8, stage.h - 16) / (float)height));
        int previewW = Math.round(width * previewScale), previewH = Math.round(height * previewScale);
        canvas = new Area(stage.x + (stage.w - previewW) / 2, stage.y + (stage.h - previewH) / 2, previewW, previewH);
        if (controlsUnderStage) {
            int half = (stage.w - 4) / 2;
            scaleCard = new Area(stage.x, stage.bottom() + 8, half, CONTROL);
            themeCard = new Area(stage.x + half + 4, scaleCard.y, stage.w - half - 4, CONTROL);
        } else {
            // At small GUI scales, share the compact inspector controls across one row.
            int half = (inspector.w - 4) / 2;
            scaleCard = new Area(inspector.x, inspector.y + IDENTITY + 4, half, 34);
            themeCard = new Area(inspector.x + half + 4, scaleCard.y, inspector.w - half - 4, 34);
        }
    }

    private void addThemes() {
        int top = inspector.y + IDENTITY + 4;
        if (scaleCard.y > inspector.y && scaleCard.right() <= inspector.right() && scaleCard.x == inspector.x) top = themeCard.bottom() + 4;
        int room = Math.max(1, (inspector.bottom() - top) / 18), total = selected.style.choices().size();
        int cells = inspector.w >= 150 ? 2 : 1;
        themesLimit = Math.max(0, (total + cells - 1) / cells - room);
        themesScroll = Math.clamp(themesScroll, 0, themesLimit);
        int cell = (inspector.w - 3 * (cells - 1)) / cells;
        for (int i = themesScroll * cells; i < Math.min(total, (themesScroll + room) * cells); i++) {
            String name = selected.style.choices().get(i);
            int x = inspector.x + i % cells * (cell + 3);
            int y = top + (i / cells - themesScroll) * 18;
            button(x, y, cell, 16, name, name, name.equals(selected.style.value()), () -> {
                selected.style.set(name);
                themesOpen = false;
                changed();
            });
        }
    }

    private void addOptions() {
        int top = inspector.y + IDENTITY + 4;
        if (scaleCard.x == inspector.x) top = themeCard.bottom() + 4;
        var options = hud.options(selected).stream().filter(Option::visible).toList();
        int height = options.stream().mapToInt(option -> optionHeight(option)
                + (option == expandedOption ? option.choices().size() * 18 : 0)).sum();
        settingsLimit = Math.max(0, height - (inspector.bottom() - top));
        settingsScroll = Math.clamp(settingsScroll, 0, settingsLimit);
        int y = top - settingsScroll;
        for (Option option : options) {
            int step = optionHeight(option);
            if (y >= top && y + step <= inspector.bottom()) {
                draws.add(new SettingDraw(option, y, step - 3));
                if (option.numeric()) sliders.add(new Slider(option, inspector.x + 9, inspector.right() - 11, y + 20));
                else if (option.editableText()) {
                    var box = new EditBox(font, inspector.x + 8, y + 15, inspector.w - 20, 15, Component.literal(option.label()));
                    box.setMaxLength(option.maxLength());
                    box.setValue(option.value());
                    box.setResponder(option::set);
                    addRenderableWidget(box);
                } else if (option.color()) {
                    int row = y;
                    button(inspector.x, y, inspector.w - 4, step - 3, option.label(), "", false,
                            () -> colorPicker = new HudColorPicker(option, inspector.x + 8,
                                    Math.clamp(row, 30, Math.max(30, height - 108)), inspector.w - 24));
                }
                else if (option.multi()) {
                    String label = option.label() + " · " + option.display();
                    button(inspector.x, y, inspector.w - 4, step - 3, label, label, expandedOption == option, () -> {
                        expandedOption = expandedOption == option ? null : option;
                        rebuildWidgets();
                    });
                } else {
                    String text = option.choices().equals(List.of("Off", "On"))
                            ? option.label() : option.label() + " · " + option.value();
                    button(inspector.x, y, inspector.w - 4, step - 3, text, text, option.on(),
                            () -> { option.adjust(1); changed(); });
                }
            }
            y += step;
            if (expandedOption == option) for (String choice : option.choices()) {
                if (y >= top && y + 17 <= inspector.bottom()) {
                    boolean checked = option.selected(choice);
                    button(inspector.x + 6, y, inspector.w - 10, 16, choice, choice, checked, () -> {
                        option.toggle(choice);
                        changed();
                    });
                }
                y += 18;
            }
        }
    }

    private static int optionHeight(Option option) {
        return option.editableText() ? 33 : option.numeric() ? 28 : 22;
    }

    private void button(int x, int y, int w, int h, String label, String title, boolean active, Runnable action) {
        var face = w <= 92 ? COMPACT : SMALL;
        var control = addRenderableWidget(new Glass.Control(THEME, x, y, w, h, label, active, action)).title(title).font(face);
        if (face.width(title) > w - 5) control.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(title)));
    }

    private void scale(int direction) { selected.scale.adjust(direction); changed(); }

    private void changed() {
        hud.updateBounds();
        if (minecraft.level != null) minecraft.gui.hud.getChat().rescaleChat();
        VibeFabric.saveSettings();
        rebuildWidgets();
    }

    private void choose(Element element) {
        if (selected != element) {
            themesOpen = false;
            expandedOption = null;
            settingsScroll = 0;
        }
        selected = element;
        int index = hud.elements.indexOf(element);
        if (index < listScroll) listScroll = index;
        if (index >= listScroll + listRoom) listScroll = index - listRoom + 1;
        rebuildWidgets();
    }

    @Override public void extractBackground(GuiGraphicsExtractor graphics) {
        if (minecraft.level == null) MenuBackdrops.draw(graphics);
        else graphics.fill(0, 0, width, height, 0x66000000);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
        Glass.panel(graphics, THEME, window.x, window.y, window.w, window.h);
        TITLE.draw(graphics, "HUD editor", elements.x, window.y + 12, Glass.TEXT);
        SMALL.draw(graphics, "Arrange your in-game overlay", elements.x, window.y + 32, Glass.MUTED);
        columnTitle(graphics, elements, "HUD elements");
        columnTitle(graphics, stage, "Live preview");
        columnTitle(graphics, inspector, "Inspector");
        int count = (int)hud.elements.stream().filter(Element::enabled).count();
        String countLabel = elements.w >= 125 ? count + " visible" : Integer.toString(count);
        int countWidth = (int)Math.ceil(COMPACT.width(countLabel)) + 2;
        if (elements.w - countWidth > SMALL.width("HUD elements") + 6)
            left(graphics, COMPACT, countLabel, elements.right() - countWidth, elements.y - LABEL, countWidth, LABEL - 1, Glass.MUTED);
        if (stage.w >= 116) left(graphics, COMPACT, width + " × " + height, stage.right() - 51, stage.y - LABEL,
                49, LABEL - 1, Glass.MUTED);
        preview(graphics);
        surface(graphics, new Area(inspector.x, inspector.y, inspector.w, IDENTITY));
        int identityText = inspector.w - Math.min(50, inspector.w / 2) - 18;
        left(graphics, inspector.w < 150 ? COMPACT : SMALL, selected.name, inspector.x + 8, inspector.y + 2, identityText, 15, Glass.TEXT);
        String coordinates = "X " + selected.x(width) + "   Y " + selected.y(height);
        left(graphics, COMPACT, coordinates, inspector.x + 8, inspector.y + 17, identityText, 14, Glass.MUTED);
        surface(graphics, scaleCard);
        surface(graphics, themeCard);
        if (selected == hud.containers.element) left(graphics, COMPACT, "Fixed layout", scaleCard.x + 6, scaleCard.y + 4,
                scaleCard.w - 12, scaleCard.h - 8, Glass.MUTED);
        else left(graphics, COMPACT, "Scale " + selected.scale.number() + "%", scaleCard.x + 8, scaleCard.y + 1,
                scaleCard.w - 16, 15, Glass.TEXT);
        left(graphics, COMPACT, selected == hud.ghosts.element ? "Mode" : "Theme",
                themeCard.x + 8, themeCard.y, themeCard.w - 16, 14, Glass.TEXT);
        for (SettingDraw draw : draws) if (draw.option.numeric()) {
            surface(graphics, new Area(inspector.x, draw.y, inspector.w - 4, draw.height));
            left(graphics, COMPACT, draw.option.label(), inspector.x + 8, draw.y, inspector.w - 45, 17, Glass.TEXT);
            left(graphics, COMPACT, draw.option.value(), inspector.right() - 34, draw.y, 27, 17, Glass.MUTED);
        }
        for (SettingDraw draw : draws) if (draw.option.editableText()) {
            surface(graphics, new Area(inspector.x, draw.y, inspector.w - 4, draw.height));
            left(graphics, COMPACT, draw.option.label(), inspector.x + 8, draw.y, inspector.w - 16, 15, Glass.TEXT);
        }
        for (Slider slider : sliders) drawSlider(graphics, slider);
        surface(graphics, footer);
        int accent = MenuBackdrops.accent();
        Glass.round(graphics, footer.x + 8, footer.y + footer.h / 2 - 2, 4, 4, 2, accent);
        left(graphics, SMALL, "Drag elements · Esc to save and return", footer.x + 19, footer.y, footer.w - 26, footer.h, Glass.MUTED);
        scrollbar(graphics, elements, listScroll, hud.elements.size() - listRoom);
        super.extractRenderState(graphics);
        for (SettingDraw draw : draws) if (draw.option.color()) {
            left(graphics, COMPACT, draw.option.label(), inspector.x + 8, draw.y, inspector.w - 35, draw.height, Glass.TEXT);
            Glass.round(graphics, inspector.right() - 26, draw.y + 4, 14, 11, 3, 0xffd4d7db);
            Glass.round(graphics, inspector.right() - 25, draw.y + 5, 12, 9, 2, draw.option.argb());
        }
        if (colorPicker != null) colorPicker.draw(graphics);
    }

    private void columnTitle(GuiGraphicsExtractor g, Area column, String title) {
        left(g, SMALL, title, column.x + 1, column.y - LABEL, column.w - 2, LABEL - 1, Glass.TEXT);
    }

    private static void surface(GuiGraphicsExtractor g, Area area) {
        Glass.field(g, THEME, area.x, area.y, area.w, area.h, false);
    }

    private void preview(GuiGraphicsExtractor g) {
        hud.watermark.measure(minecraft, width, true);
        hud.array.measure(font, height, true);
        surface(g, stage);
        Glass.round(g, canvas.x - 1, canvas.y - 1, canvas.w + 2, canvas.h + 2, 4, 0x95607989);
        Glass.round(g, canvas.x, canvas.y, canvas.w, canvas.h, 3, 0xe50a131d);
        g.enableScissor(canvas.x, canvas.y, canvas.right(), canvas.bottom());
        try {
            int accent = MenuBackdrops.accent();
            int midX = canvas.x + canvas.w / 2, midY = canvas.y + canvas.h / 2;
            fill(g, midX, canvas.y, 1, canvas.h, ClickThemeDesign.alpha(accent, 47));
            fill(g, canvas.x, midY, canvas.w, 1, ClickThemeDesign.alpha(accent, 47));
            for (Element element : hud.elements) {
                if (element == selected || (element.enabled() && element != hud.containers.element))
                    element.draw(g, elementLeft(element), elementTop(element), true, previewScale);
            }
            if (guideX >= 0) fill(g, canvas.x + Math.round(guideX * previewScale), canvas.y, 1, canvas.h, accent);
            if (guideY >= 0) fill(g, canvas.x, canvas.y + Math.round(guideY * previewScale), canvas.w, 1, accent);
            Area bounds = bounds(selected);
            fill(g, bounds.x, bounds.y, bounds.w, 1, accent);
            fill(g, bounds.x, bounds.bottom() - 1, bounds.w, 1, accent);
            fill(g, bounds.x, bounds.y, 1, bounds.h, accent);
            fill(g, bounds.right() - 1, bounds.y, 1, bounds.h, accent);
            if (selected != hud.containers.element) Glass.round(g, bounds.right() - 3, bounds.bottom() - 3, 6, 6, 3, accent);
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
        int begun = span <= 0 ? 0 : (int)Math.round(w * (s.option.decimal() - s.option.minimum()) / span);
        int accent = MenuBackdrops.accent();
        Glass.round(g, s.left, s.y - 1, w, 3, 1, 0x9d293d4b);
        if (begun > 0) Glass.round(g, s.left, s.y - 1, begun, 3, 1, accent);
        Glass.round(g, s.left + begun - 3, s.y - 3, 6, 6, 3, Glass.TEXT);
    }

    private void scrollbar(GuiGraphicsExtractor g, Area a, int value, int maximum) {
        if (maximum < 1) return;
        int thumb = Math.max(12, a.h * listRoom / hud.elements.size());
        int top = a.y + Math.round((a.h - thumb) * value / (float)maximum);
        fill(g, a.right() - 3, a.y, 2, a.h, 0x40203343);
        fill(g, a.right() - 3, top, 2, thumb, MenuBackdrops.accent());
    }

    private int elementLeft(Element element) { return canvas.x + Math.round(element.x(width) * previewScale); }
    private int elementTop(Element element) { return canvas.y + Math.round(element.y(height) * previewScale); }

    private Area bounds(Element element) {
        return new Area(elementLeft(element), elementTop(element), Math.max(1, Math.round(element.width() * previewScale)),
                Math.max(1, Math.round(element.height() * previewScale)));
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (colorPicker != null) return true;
        int direction = (int)Math.signum(vertical);
        if (elements.has(x, y)) {
            listScroll = Math.clamp(listScroll - direction * 2, 0, Math.max(0, hud.elements.size() - listRoom));
        } else if (inspector.has(x, y)) {
            if (themesOpen) themesScroll = Math.clamp(themesScroll - direction, 0, themesLimit);
            else settingsScroll = Math.clamp(settingsScroll - direction * 24, 0, settingsLimit);
        } else return super.mouseScrolled(x, y, horizontal, vertical);
        rebuildWidgets();
        return true;
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double x = event.x(), y = event.y();
        if (event.buttonInfo().isLeftMouse()) {
            if (colorPicker != null) {
                if (!colorPicker.click(x, y)) colorPicker = null;
                return true;
            }
            for (Slider slider : sliders) if (x >= slider.left - 3 && x <= slider.right + 3 && Math.abs(y - slider.y) <= 5) {
                activeSlider = slider;
                slider.sample(x);
                hud.updateBounds();
                return true;
            }
            if (canvas.has(x, y)) {
                Area a = bounds(selected);
                if (selected != hud.containers.element) {
                    if (Math.abs(x - a.right()) <= 5 && Math.abs(y - a.bottom()) <= 5) return beginDrag(selected, x, y, 3);
                    if (selected == hud.chat) {
                        if (Math.abs(x - a.right()) <= 5 && Math.abs(y - (a.y + a.h / 2)) <= 6) return beginDrag(selected, x, y, 1);
                        if (Math.abs(x - (a.x + a.w / 2)) <= 6 && Math.abs(y - a.bottom()) <= 5) return beginDrag(selected, x, y, 2);
                    }
                }
                for (Element element : hud.elements.reversed()) {
                    if (element != hud.containers.element && (element == selected || element.enabled()) && bounds(element).has(x, y))
                        return beginDrag(element, x, y, 0);
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    private boolean beginDrag(Element element, double x, double y, int axis) {
        dragging = element;
        resizeAxis = axis;
        startMouseX = x;
        startMouseY = y;
        startX = element.x(width);
        startY = element.y(height);
        startScale = element.scale.number();
        startWidth = hud.chatWidth.number();
        startHeight = hud.chatHeight.number();
        choose(element);
        return true;
    }

    @Override public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        if (colorPicker != null) {
            colorPicker.drag(event.x(), event.y());
            return true;
        }
        if (activeSlider != null) {
            activeSlider.sample(event.x());
            hud.updateBounds();
            return true;
        }
        if (dragging == null) return super.mouseDragged(event, deltaX, deltaY);
        double dx = (event.x() - startMouseX) / previewScale, dy = (event.y() - startMouseY) / previewScale;
        switch (resizeAxis) {
            case 1 -> hud.chatWidth.set(Integer.toString(startWidth + (int)Math.round(dx / dragging.scale())));
            case 2 -> hud.chatHeight.set(Integer.toString(startHeight + (int)Math.round(dy / dragging.scale())));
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
        guideX = nearestGuide(x, dragging.width(), width);
        guideY = nearestGuide(y, dragging.height(), height);
        dragging.moveTo(snapped(x, dragging.width(), guideX), snapped(y, dragging.height(), guideY), width, height);
    }

    private static int nearestGuide(int position, int size, int viewport) {
        int target = -1, error = 6;
        for (int guide : new int[]{0, viewport / 2, viewport}) for (int edge : new int[]{position, position + size / 2, position + size}) {
            if (Math.abs(guide - edge) >= error) continue;
            error = Math.abs(guide - edge);
            target = guide;
        }
        return target;
    }

    private static int snapped(int position, int size, int guide) {
        if (guide < 0) return position;
        int offset = Math.clamp(Math.round((guide - position) / (float)Math.max(1, size) * 2), 0, 2);
        return guide - size * offset / 2;
    }

    @Override public boolean mouseReleased(MouseButtonEvent event) {
        if (colorPicker != null) {
            colorPicker.release();
            VibeFabric.saveSettings();
            return true;
        }
        if (dragging == null && activeSlider == null) return super.mouseReleased(event);
        dragging = null;
        activeSlider = null;
        guideX = guideY = -1;
        changed();
        return true;
    }

    @Override public void onClose() {
        VibeFabric.saveSettings();
        if (colorPicker != null) { colorPicker = null; return; }
        minecraft.gui.setScreen(parent);
    }

    @Override public boolean isPauseScreen() { return false; }

    private record SettingDraw(Option option, int y, int height) { }
    private record Slider(Option option, int left, int right, int y) {
        void sample(double x) { if (right > left) option.slide((x - left) / (right - left)); }
    }
    private record Area(int x, int y, int w, int h) {
        int right() { return x + w; }
        int bottom() { return y + h; }
        boolean has(double px, double py) { return px >= x && px < right() && py >= y && py < bottom(); }
    }
}
