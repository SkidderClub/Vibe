package dev.vibe.fabric.screen;

import static dev.vibe.fabric.screen.ClickThemeDesign.fill;
import static dev.vibe.fabric.screen.LegacyMenuFont.*;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.screen.HudLayout.Element;
import dev.vibe.language.LanguageManager;
import dev.vibe.ui.ScrollbarDrag;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** The HUD at its real size, edited in place, with one small movable panel for its settings. */
public final class HudEditor extends Screen {
    private static final int MIN_WIDTH = 130, MIN_HEIGHT = 100, PAD = 5, HEADER = 16, TABS = 14, HINT = 11;
    private static final int ROW = 13, SLIDER = 18, CHOICE = 12, PICKER = 96;
    /** Where the panel was dragged to, kept while the game runs. It stays centred until then. */
    private static int panelX = -1, panelY, panelW = 146, panelH = 164;

    private final Screen parent;
    private final HudLayout hud = VibeFabric.HUD;
    private final Set<Option> expanded = new HashSet<>();
    private boolean general = true;
    /** The element whose settings are open, or null while the list is shown. */
    private Element selected;
    private Area window, viewport;
    private EditBox search;
    private String query = "", confirming = "";
    private int scroll, listScroll, limit;
    private ScrollbarDrag scrollDrag;
    private Element dragging;
    private boolean movingPanel, resizingPanel;
    private double startMouseX, startMouseY;
    private int startX, startY, startScale, startWidth, startHeight, resizeAxis;
    private int guideX = -1, guideY = -1;
    private Option arrayModules;

    public HudEditor(Screen parent) {
        super(Component.literal("HUD Editor"));
        this.parent = parent;
    }

    @Override protected void init() {
        int w = Math.min(panelW, width - 8), h = Math.min(panelH, height - 8);
        boolean centered = panelX < 0;
        window = new Area(Math.clamp(centered ? (width - w) / 2 : panelX, 0, Math.max(0, width - w)),
                Math.clamp(centered ? (height - h) / 2 : panelY, 0, Math.max(0, height - h)), w, h);
        int x = window.x + PAD;
        w -= 2 * PAD;

        addRenderableWidget(new Action("Close", "×", window.right() - 15, window.y + 3, 11, 11, false, this::onClose));
        addRenderableWidget(new Action("HUD Profiles", "Profiles", window.right() - 50, window.y + 3, 33, 11, false,
                () -> minecraft.gui.setScreen(ToolScreen.hudProfilesScreen(this))));
        int tabs = window.y + HEADER;
        addRenderableWidget(new Action("General", "General", x, tabs, w / 2 - 1, TABS - 2, general, () -> open(true, null)));
        addRenderableWidget(new Action("Elements", "Elements", x + w / 2 + 1, tabs, w / 2 - 1, TABS - 2, !general, () -> open(false, null)));

        int top = tabs + TABS + 2;
        if (!general) {
            if (selected == null) addSearch(x, top, w);
            else {
                addRenderableWidget(new Action("Back", "‹", x, top, 13, 12, false, () -> open(false, null)));
                addRenderableWidget(new VisibilityToggle(selected, x + w - 21, top - 1));
            }
            top += 15;
        }
        viewport = new Area(x, top, w, Math.max(0, window.bottom() - HINT - 2 - top));
        if (!general && selected == null) addElements();
        else addOptions();
    }

    private void open(boolean generalTab, Element element) {
        if (!general && selected == null) listScroll = scroll;
        general = generalTab;
        selected = element;
        expanded.clear();
        confirming = "";
        scroll = !generalTab && element == null ? listScroll : 0;
        rebuildWidgets();
    }

    private void addSearch(int x, int y, int w) {
        if (search == null) {
            search = new EditBox(font, 0, 0, w, font.lineHeight, Component.literal("Search HUD elements"));
            search.setBordered(false);
            search.setTextShadow(false);
            search.setMaxLength(80);
            search.setHint(Component.literal("Search…"));
            search.setResponder(value -> {
                query = value;
                scroll = 0;
                rebuildWidgets();
                setFocused(search);
                search.setFocused(true);
            });
        }
        search.setRectangle(w - 12, font.lineHeight, x + 5, y + 2);
        addRenderableWidget(search);
    }

    private void addElements() {
        String filter = query.strip().toLowerCase(Locale.ROOT);
        var matching = hud.elements.stream().filter(element -> element.name.toLowerCase(Locale.ROOT).contains(filter)
                || displayName(element).toLowerCase(Locale.ROOT).contains(filter)).toList();
        scrollLimit(matching.size() * ROW);
        int y = viewport.y - scroll;
        for (Element element : matching) {
            if (shows(y, ROW)) addRenderableWidget(new ElementRow(element, y));
            y += ROW;
        }
    }

    private void addOptions() {
        List<Option> options = general ? hud.generalOptions(VibeFabric.MODULES.client) : hud.inspectorOptions(selected);
        if (!general && selected == hud.array.element) {
            options = new ArrayList<>(options);
            options.add(arrayModuleOption());
        }
        scrollLimit(options.stream().mapToInt(option -> rowHeight(option) + (expanded.contains(option)
                ? option.color() ? PICKER : option.choices().size() * CHOICE + 3 : 0)).sum() + (general ? 2 * ROW : 0));
        int y = viewport.y - scroll;
        for (Option option : options) {
            int h = rowHeight(option);
            if (shows(y, h)) {
                if (option.editableText()) addText(option, y);
                else addRenderableWidget(option.numeric() ? new SliderRow(option, y) : new OptionRow(option, y));
            }
            y += h;
            if (!expanded.contains(option)) continue;
            if (option.color()) {
                if (shows(y, PICKER)) addRenderableWidget(new PickerRow(option, y));
                y += PICKER;
            } else {
                for (String choice : option.choices()) {
                    if (shows(y, CHOICE)) addRenderableWidget(new ChoiceRow(option, choice, y));
                    y += CHOICE;
                }
                y += 3;
            }
        }
        if (!general) return;
        if (shows(y, ROW)) addRenderableWidget(new ConfirmRow("Apply to every element", y, hud.general::followAll));
        if (shows(y + ROW, ROW)) addRenderableWidget(new ConfirmRow("Restore defaults", y + ROW, hud.general::reset));
    }

    private void addText(Option option, int y) {
        addRenderableWidget(new OptionRow(option, y));
        if (y < viewport.y || y + ROW > viewport.bottom()) return;
        int w = rowWidth() / 2;
        var box = new EditBox(font, viewport.x + rowWidth() - w, y + 1, w - 2, ROW - 2, Component.literal(settingName(option)));
        box.setMaxLength(option.maxLength());
        box.setValue(option.value());
        box.setResponder(option::set);
        addRenderableWidget(box);
    }

    private void scrollLimit(int content) {
        limit = Math.max(0, content - viewport.h);
        scroll = Math.clamp(scroll, 0, limit);
    }

    private boolean shows(int y, int h) { return y + h > viewport.y && y < viewport.bottom(); }
    private int rowWidth() { return viewport.w - (limit > 0 ? 6 : 0); }
    private static int rowHeight(Option option) { return option.numeric() ? SLIDER : ROW; }
    private static boolean toggles(Option option) { return !option.multi() && option.choices().equals(List.of("Off", "On")); }

    private Option arrayModuleOption() {
        var modules = VibeFabric.MODULES;
        var selectable = modules.all.stream().filter(module -> !module.alwaysEnabled())
                .sorted(java.util.Comparator.comparing(dev.vibe.fabric.module.Modules.Module::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
        var names = selectable.stream().map(dev.vibe.fabric.module.Modules.Module::name).toList();
        var visible = selectable.stream().filter(modules::arrayVisible).map(dev.vibe.fabric.module.Modules.Module::name).toList();
        if (arrayModules == null || !arrayModules.choices().equals(names)) {
            arrayModules = Option.multi("ArrayList Modules", names, visible);
            arrayModules.onChange(ignored -> {
                for (var module : selectable) {
                    if (modules.arrayVisible(module) != arrayModules.selected(module.name())) modules.toggleArrayVisibility(module);
                }
            });
        } else arrayModules.set(String.join(",", visible));
        return arrayModules;
    }

    private String settingName(Option option) {
        String label = option.label();
        if (selected != null && option == selected.style && hud.general.styles(selected, option)) return LanguageManager.translate("Theme");
        if (label.equals("Chat Infinite Scrolling")) return LanguageManager.translate("Extended History");
        if (selected == hud.array.element)
            return LanguageManager.translate(label.replaceFirst("(?i)^Array(?:List)?\\s*", ""));
        String prefix = selected == null ? "" : switch (selected.name) {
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

    private void apply() {
        hud.general.keepDifferences();
        hud.updateBounds();
        if (minecraft.level != null) minecraft.gui.hud.getChat().rescaleChat();
    }

    private void changed() {
        apply();
        VibeFabric.saveSettings();
        rebuildWidgets();
    }

    /** The panel wears the shared theme too, so leaving the lava look changes the editor as well. */
    private Glass.Theme theme() { return Glass.Theme.from(hud.general.theme.value()); }
    private int accent() { return Glass.activeAccent(theme()); }

    @Override public void extractBackground(GuiGraphicsExtractor graphics) {
        if (minecraft.level == null) MenuBackdrops.draw(graphics);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        drawHud(g);
        g.nextStratum();
        Glass.panel(g, theme(), window.x, window.y, window.w, window.h);
        // The lava surface alone is too bright behind small text.
        if (theme() == Glass.Theme.LAVALAMP) Glass.round(g, window.x + 1, window.y + 1, window.w - 2, window.h - 2, 7, 0x90101a26);
        text(g, COMPACT_BOLD, "HUD Editor", window.x + PAD + 2, window.y + 1, 90, 15, Glass.TEXT);
        if (!general && selected == null) {
            Glass.round(g, viewport.x, viewport.y - 15, viewport.w, 13, 3, search.isFocused() ? 0x40ffffff : 0x24ffffff);
            if (limit == 0 && children().stream().noneMatch(ElementRow.class::isInstance))
                text(g, TINY, "No matching elements", viewport.x + 6, viewport.y, viewport.w - 12, ROW, Glass.MUTED);
        } else if (!general) {
            text(g, COMPACT_BOLD, displayName(selected), viewport.x + 18, viewport.y - 15, viewport.w - 42, 12, Glass.TEXT);
        }
        String hint = general ? "Used by every element by default"
                : selected == null ? "Drag elements on the screen"
                : hud.general.styles(selected) && selected.generalStyle.on() ? "General Style off = own look" : "Drag the corner dot to resize";
        text(g, TINY, hint, window.x + PAD + 2, window.bottom() - HINT, window.w - 2 * PAD - 8, HINT - 2, 0xffc3ccd6);
        if (limit > 0) {
            int thumb = ScrollbarDrag.thumb(viewport.h, limit, 12);
            int top = viewport.y + Math.round((viewport.h - thumb) * scroll / (float)limit);
            Glass.round(g, viewport.right() - 3, viewport.y, 2, viewport.h, 1, 0x20ffffff);
            Glass.round(g, viewport.right() - 3, top, 2, thumb, 1, accent());
        }
        super.extractRenderState(g);
        Glass.round(g, window.right() - 5, window.bottom() - 5, 6, 6, 3, accent());
    }

    private void drawHud(GuiGraphicsExtractor g) {
        hud.watermark.measure(minecraft, width, true);
        hud.array.measure(font, width, height, true);
        hud.effects.measure(minecraft, height, true);
        hud.customHealth.measurePreview();
        hud.customHotbar.measurePreview(minecraft);
        hud.customTab.measurePreview(minecraft, width, height);
        hud.blockCounter.measure(minecraft, true);
        hud.measureIsland(minecraft, width, height, true);
        hud.measureBasics(minecraft, width, height, true);
        for (Element element : hud.elements)
            if (element == hud.containers.element ? selected == element : element.enabled())
                element.draw(g, element.x(width), element.y(height), true, 1);
        g.nextStratum();
        int accent = accent();
        if (guideX >= 0) fill(g, Math.min(width - 1, guideX), 0, 1, height, accent);
        if (guideY >= 0) fill(g, 0, Math.min(height - 1, guideY), width, 1, accent);
        if (selected == null || selected == hud.containers.element || !selected.enabled()) return;
        Area a = bounds(selected);
        LegacyMenuPaint.espBox(g, a.x - 1, a.y - 1, a.w + 2, a.h + 2, 3, 1, 0, accent);
        Glass.round(g, a.right() - 3, a.bottom() - 3, 6, 6, 3, accent);
        if (selected == hud.chat) {
            Glass.round(g, a.right() - 2, a.y + a.h / 2 - 4, 4, 8, 2, accent);
            Glass.round(g, a.x + a.w / 2 - 4, a.bottom() - 2, 8, 4, 2, accent);
        }
    }

    private Area bounds(Element element) {
        return new Area(element.x(width), element.y(height), Math.max(1, element.width()), Math.max(1, element.height()));
    }

    private static void text(GuiGraphicsExtractor g, LegacyMenuFont face, String label, int x, int y, int w, int h, int color) {
        if (w > 1 && !label.isEmpty()) face.aligned(g, face.fit(label, w), x, y + h / 2f, color);
    }

    private static void toggle(GuiGraphicsExtractor g, int x, int y, boolean on, int accent) {
        Glass.round(g, x, y, 15, 8, 4, on ? accent : 0xff486172);
        Glass.round(g, x + (on ? 8 : 1), y + 1, 6, 6, 3, on ? 0xff141e27 : Glass.MUTED);
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (!window.has(x, y)) return super.mouseScrolled(x, y, horizontal, vertical);
        scroll = Math.clamp(scroll - (int)Math.signum(vertical) * 2 * ROW, 0, limit);
        rebuildWidgets();
        return true;
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double x = event.x(), y = event.y();
        if (!event.buttonInfo().isLeftMouse()) return super.mouseClicked(event, doubleClick);
        if (Math.abs(x - window.right() + 2) <= 6 && Math.abs(y - window.bottom() + 2) <= 6) {
            resizingPanel = true;
            panelX = window.x;
            panelY = window.y;
            startMouseX = window.right() - x;
            startMouseY = window.bottom() - y;
            return true;
        }
        if (window.has(x, y)) {
            if (limit > 0 && viewport.has(x, y) && x >= viewport.right() - 6) {
                scrollDrag = new ScrollbarDrag(viewport.y, viewport.bottom(), scroll, limit, 12, (int)y);
                scroll = scrollDrag.at((int)y);
                rebuildWidgets();
                return true;
            }
            if (super.mouseClicked(event, doubleClick)) return true;
            if (y < window.y + HEADER) {
                movingPanel = true;
                startMouseX = x - window.x;
                startMouseY = y - window.y;
            }
            return true;
        }
        if (selected != null && selected != hud.containers.element && selected.enabled()) {
            Area a = bounds(selected);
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
        startWidth = hud.chatStyle.width.getInt();
        startHeight = hud.chatStyle.height.getInt();
        if (selected != element) open(false, element);
        return true;
    }

    @Override public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        if (scrollDrag != null) {
            scroll = scrollDrag.at((int)event.y());
            rebuildWidgets();
            return true;
        }
        if (movingPanel) {
            panelX = Math.max(0, (int)Math.round(event.x() - startMouseX));
            panelY = Math.max(0, (int)Math.round(event.y() - startMouseY));
            rebuildWidgets();
            return true;
        }
        if (resizingPanel) {
            panelW = Math.clamp(Math.round(event.x() + startMouseX) - window.x, MIN_WIDTH, Math.max(MIN_WIDTH, width - window.x));
            panelH = Math.clamp(Math.round(event.y() + startMouseY) - window.y, MIN_HEIGHT, Math.max(MIN_HEIGHT, height - window.y));
            rebuildWidgets();
            return true;
        }
        if (dragging == null) return super.mouseDragged(event, deltaX, deltaY);
        double dx = event.x() - startMouseX, dy = event.y() - startMouseY;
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
        Snap best = align(new Snap(-1, 0), position, size, 0, horizontal ? width : height);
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
                if (Math.abs(delta) < (best.guide < 0 ? 5 : Math.abs(best.delta))) best = new Snap(guide, delta);
            }
        return best;
    }

    private record Snap(int guide, int delta) { }

    @Override public boolean mouseReleased(MouseButtonEvent event) {
        if (scrollDrag != null || movingPanel || resizingPanel) {
            scrollDrag = null;
            movingPanel = resizingPanel = false;
            return true;
        }
        if (dragging == null) return super.mouseReleased(event);
        dragging = null;
        guideX = guideY = -1;
        changed();
        return true;
    }

    @Override public void onClose() {
        VibeFabric.saveSettings();
        minecraft.gui.setScreen(parent);
    }

    @Override public boolean isPauseScreen() { return false; }

    private abstract static class EditorButton extends AbstractButton {
        EditorButton(String label, int x, int y, int width, int height) {
            super(x, y, width, height, Component.literal(label));
        }

        @Override protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }

    /** Header buttons and tabs. */
    private final class Action extends EditorButton {
        private final String label;
        private final boolean on;
        private final Runnable action;

        Action(String name, String label, int x, int y, int w, int h, boolean on, Runnable action) {
            super(name, x, y, w, h);
            this.label = label;
            this.on = on;
            this.action = action;
        }

        @Override public void onPress(InputWithModifiers input) { action.run(); }

        @Override protected void extractContents(GuiGraphicsExtractor g) {
            Glass.round(g, getX(), getY(), width, height, 4,
                    on ? ClickThemeDesign.alpha(accent(), 95) : (isHovered() || isFocused()) ? 0x40ffffff : 0x1cffffff);
            (label.length() == 1 ? COMPACT : TINY).centered(g, label, getX(), getY(), width, height, on || (isHovered() || isFocused()) ? Glass.TEXT : 0xffc3ccd6);
        }
    }

    private final class VisibilityToggle extends EditorButton {
        private final Element element;

        VisibilityToggle(Element element, int x, int y) {
            super(element.enabled() ? "On" : "Off", x, y, 22, 15);
            this.element = element;
        }

        @Override public void onPress(InputWithModifiers input) { hud.toggle(element); changed(); }
        @Override protected void extractContents(GuiGraphicsExtractor g) { toggle(g, getX() + 3, getY() + 2, element.enabled(), accent()); }
    }

    /** A line inside the scrolling area. */
    private abstract class Row extends EditorButton {
        Row(String name, int y, int h) { super(name, viewport.x, y, rowWidth(), h); }

        @Override public boolean isMouseOver(double x, double y) { return viewport.has(x, y) && super.isMouseOver(x, y); }

        @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
            return isMouseOver(event.x(), event.y()) && super.mouseClicked(event, doubleClick);
        }

        @Override protected final void extractContents(GuiGraphicsExtractor g) {
            g.enableScissor(viewport.x, viewport.y, viewport.right(), viewport.bottom());
            try {
                if ((isHovered() || isFocused()) && !(this instanceof PickerRow)) Glass.round(g, getX(), getY(), width, height - 1, 4, 0x1cffffff);
                paint(g, getX(), getY());
            } finally { g.disableScissor(); }
        }

        abstract void paint(GuiGraphicsExtractor g, int x, int y);
    }

    private final class ElementRow extends Row {
        private final Element element;

        ElementRow(Element element, int y) {
            super(element.name, y, ROW);
            this.element = element;
        }

        @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
            if (isMouseOver(event.x(), event.y()) && event.buttonInfo().isLeftMouse() && event.x() >= getX() + width - 26) {
                hud.toggle(element);
                changed();
                return true;
            }
            return super.mouseClicked(event, doubleClick);
        }

        @Override public void onPress(InputWithModifiers input) { open(false, element); }

        @Override void paint(GuiGraphicsExtractor g, int x, int y) {
            boolean custom = !element.generalStyle.on() || !element.generalSize.on();
            text(g, COMPACT, displayName(element), x + 6, y, width - (custom ? 56 : 28), ROW - 1, element.enabled() ? Glass.TEXT : Glass.MUTED);
            if (custom) text(g, TINY, "Custom", x + width - 48, y, 28, ROW - 1, accent());
            toggle(g, x + width - 19, y + 2, element.enabled(), accent());
        }
    }

    /** A switch, a colour or a list of choices. */
    private final class OptionRow extends Row {
        private final Option option;

        OptionRow(Option option, int y) {
            super(settingName(option), y, ROW);
            this.option = option;
        }

        @Override public void onPress(InputWithModifiers input) {
            if (option.editableText()) return;
            if (toggles(option)) {
                option.adjust(1);
                changed();
                return;
            }
            boolean open = !expanded.remove(option);
            if (!option.multi()) expanded.removeIf(other -> !other.multi());
            if (open) {
                expanded.add(option);
                scroll += getY() - viewport.y;
            }
            rebuildWidgets();
        }

        @Override void paint(GuiGraphicsExtractor g, int x, int y) {
            int right = x + width - 6;
            if (toggles(option)) {
                toggle(g, right - 13, y + 2, option.on(), accent());
                right -= 17;
            } else if (option.color()) {
                Glass.round(g, right - 15, y + 2, 16, 8, 3, 0xff8a8a8a);
                Glass.round(g, right - 14, y + 3, 14, 6, 2, 0xff000000 | option.argb());
                right -= 20;
            } else if (option.editableText()) right = x + width / 2;
            else {
                String value = TINY.fit(LanguageManager.translate(option.display()), width / 2);
                int w = (int)Math.ceil(TINY.width(value)), turn = expanded.contains(option) ? -1 : 1, mid = y + ROW / 2;
                HudPrimitives.line(g, right - 6, mid - turn, right - 3, mid + 2 * turn, 1f, Glass.MUTED);
                HudPrimitives.line(g, right - 3, mid + 2 * turn, right, mid - turn, 1f, Glass.MUTED);
                text(g, TINY, value, right - 10 - w, y, w + 2, ROW - 1, accent());
                right -= w + 16;
            }
            text(g, COMPACT, getMessage().getString(), x + 6, y, right - x - 6, ROW - 1, Glass.TEXT);
        }
    }

    private final class SliderRow extends Row {
        private final Option option;
        private java.util.function.DoubleConsumer slide;

        SliderRow(Option option, int y) {
            super(settingName(option), y, SLIDER);
            this.option = option;
        }

        private double ratio(double x) { return (x - getX() - 8) / (width - 16); }

        @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
            if (!event.buttonInfo().isLeftMouse() || !isMouseOver(event.x(), event.y())) return false;
            slide = option.beginSlide(ratio(event.x()));
            move(event.x());
            return true;
        }

        @Override public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
            if (slide == null) return false;
            move(event.x());
            return true;
        }

        @Override public boolean mouseReleased(MouseButtonEvent event) {
            if (slide == null) return false;
            slide = null;
            changed();
            return true;
        }

        private void move(double x) {
            slide.accept(ratio(x));
            apply();
        }

        @Override public void onPress(InputWithModifiers input) { option.adjust(1); changed(); }

        @Override void paint(GuiGraphicsExtractor g, int x, int y) {
            String value = option.display() + (option.label().equals("Scale") ? "%" : "");
            int w = (int)Math.ceil(TINY.width(value));
            text(g, TINY, value, x + width - 6 - w, y, w + 2, 11, accent());
            text(g, COMPACT, getMessage().getString(), x + 6, y, width - w - 18, 11, Glass.TEXT);
            int left = x + 8, track = width - 16;
            double span = Math.max(1e-6, option.maximum() - option.minimum());
            int end = (int)Math.round(track * (option.upper() - option.minimum()) / span);
            int start = option.ranged() ? (int)Math.round(track * (option.lower() - option.minimum()) / span) : 0;
            Glass.round(g, left, y + 12, track, 2, 1, 0x40ffffff);
            if (end > start) Glass.round(g, left + start, y + 12, end - start, 2, 1, accent());
            Glass.round(g, left + end - 2, y + 10, 5, 6, 2, Glass.TEXT);
            if (option.ranged()) Glass.round(g, left + start - 2, y + 10, 5, 6, 2, Glass.TEXT);
        }
    }

    private final class ChoiceRow extends Row {
        private final Option option;
        private final String choice;

        ChoiceRow(Option option, String choice, int y) {
            super(choice, y, CHOICE);
            this.option = option;
            this.choice = choice;
        }

        @Override public void onPress(InputWithModifiers input) {
            if (option.multi()) option.toggle(choice);
            else {
                option.set(choice);
                expanded.remove(option);
            }
            changed();
        }

        @Override void paint(GuiGraphicsExtractor g, int x, int y) {
            boolean checked = option.selected(choice);
            Glass.round(g, x + 10, y + 3, 6, 6, option.multi() ? 2 : 3, checked ? accent() : 0x50ffffff);
            text(g, TINY, LanguageManager.translate(choice), x + 21, y, width - 26, CHOICE - 1, checked ? Glass.TEXT : 0xffc3ccd6);
        }
    }

    private final class PickerRow extends Row {
        private final HudColorPicker picker;
        private boolean picking;

        PickerRow(Option option, int y) {
            super(option.label() + " picker", y, PICKER);
            picker = new HudColorPicker(option, viewport.x + 8, y + 2, rowWidth() - 16);
        }

        @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
            picking = event.buttonInfo().isLeftMouse() && isMouseOver(event.x(), event.y()) && picker.clickInline(event.x(), event.y());
            return picking;
        }

        @Override public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
            if (picking) picker.drag(event.x(), event.y());
            return picking;
        }

        @Override public boolean mouseReleased(MouseButtonEvent event) {
            if (!picking) return false;
            picking = false;
            picker.release();
            changed();
            return true;
        }

        @Override public void onPress(InputWithModifiers input) { }
        @Override void paint(GuiGraphicsExtractor g, int x, int y) { picker.drawInline(g); }
    }

    /** Overwrites settings, so it takes a second click. */
    private final class ConfirmRow extends Row {
        private final Runnable action;

        ConfirmRow(String name, int y, Runnable action) {
            super(name, y, ROW);
            this.action = action;
        }

        @Override public void onPress(InputWithModifiers input) {
            String name = getMessage().getString();
            if (!confirming.equals(name)) {
                confirming = name;
                return;
            }
            confirming = "";
            action.run();
            changed();
        }

        @Override void paint(GuiGraphicsExtractor g, int x, int y) {
            String name = getMessage().getString();
            boolean armed = confirming.equals(name);
            COMPACT.centered(g, armed ? "Click again to confirm" : name, x, y, width, ROW - 1, armed ? 0xffffb35c : accent());
        }
    }

    private record Area(int x, int y, int w, int h) {
        int right() { return x + w; }
        int bottom() { return y + h; }
        boolean has(double px, double py) { return px >= x && px < right() && py >= y && py < bottom(); }
    }
}
