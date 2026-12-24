package dev.vibe.fabric.screen;

import static dev.vibe.fabric.screen.ClickThemeDesign.fill;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.screen.HudLayout.Element;
import dev.vibe.language.LanguageManager;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Both layouts edit the same HUD in game coordinates. Only the preview scales the canvas. */
public abstract class HudEditor extends Screen {
    private static boolean fullSize;
    private final Screen parent;
    final HudLayout hud = VibeFabric.HUD;
    Element selected;
    Area canvas;
    float previewScale = 1;
    EditBox search;
    private String query = "";
    private Option arrayModules;
    private Element dragging;
    double startMouseX, startMouseY;
    private int startX, startY, startScale, startWidth, startHeight, resizeAxis;
    private int guideX = -1, guideY = -1;
    long changedAt;
    private ZoomButton zoom;

    public static HudEditor create(Screen parent) {
        return create(parent, null);
    }

    private static HudEditor create(Screen parent, Element selection) {
        return fullSize ? new FullHudEditor(parent, selection) : new PreviewHudEditor(parent, selection);
    }

    HudEditor(Screen parent) {
        super(Component.literal("HUD Editor"));
        this.parent = parent;
    }

    static int hudWidth() { return MenuScale.hudWidth(); }
    static int hudHeight() { return MenuScale.hudHeight(); }

    abstract void choose(Element element);
    Element activeSelection() { return selected; }

    final void addZoom(boolean zoomIn, Area panel) {
        int edge = Math.min(canvas.w, canvas.h);
        int size = Math.min(edge, Math.clamp(edge / 3, 14, 20));
        int inset = Math.min(zoomIn ? 6 : 4, (edge - size) / 2);
        int x = canvas.right() - size - inset, y = canvas.bottom() - size - inset;
        // Keep the movable panel's resize handle accessible in the corner.
        if (panel != null && panel.right() + 4 > x && panel.bottom() + 4 > y) {
            if (panel.x >= size + 8) x = panel.x - size - 4;
            else if (panel.y >= size + 8) y = panel.y - size - 4;
        }
        zoom = addRenderableWidget(new ZoomButton(x, y, size, zoomIn));
    }

    final boolean clickZoom(MouseButtonEvent event, boolean doubleClick) {
        return zoom.isMouseOver(event.x(), event.y()) && zoom.mouseClicked(event, doubleClick);
    }

    private final class ZoomButton extends EditorButton {
        private final boolean zoomIn;

        ZoomButton(int x, int y, int size, boolean zoomIn) {
            super(zoomIn ? "Zoom in" : "Zoom out", x, y, size, size);
            this.zoomIn = zoomIn;
            setTooltip(Tooltip.create(Component.literal(zoomIn ? "Zoom in to the live preview" : "Zoom out to the full HUD")));
        }

        @Override public void onPress(InputWithModifiers input) {
            fullSize = !zoomIn;
            HudEditor next = create(parent, activeSelection());
            next.query = query;
            minecraft.gui.setScreen(next);
        }

        @Override protected void extractContents(GuiGraphicsExtractor g) {
            g.nextStratum();
            boolean hot = isHovered() || isFocused();
            Glass.round(g, getX(), getY(), width, height, 5, hot ? 0xf02b455d : 0xcf0a1422);
            Glass.roundOutline(g, getX(), getY(), width, height, 5, 1, hot ? 0xdaaff0ff : 0x60ffffff);
            int pad = width / 6;
            SvgIconTextures.draw(g, "hud", zoomIn ? "zoom-in" : "zoom-out", getX() + pad, getY() + pad, width - 2 * pad, 0xffffffff);
        }
    }

    final void addSearch(int x, int y, int w, Runnable resetScroll) {
        if (search == null) {
            search = new EditBox(font, x, y, w, font.lineHeight, Component.literal("Search HUD elements"));
            search.setBordered(false);
            search.setTextShadow(false);
            search.setMaxLength(80);
            search.setHint(Component.literal("Search…").withColor(Glass.MUTED));
            search.setValue(query);
            search.setResponder(value -> {
                query = value;
                resetScroll.run();
                rebuildWidgets();
                setFocused(search);
                search.setFocused(true);
            });
        }
        search.setRectangle(w, font.lineHeight, x, y);
        addRenderableWidget(search);
    }

    final List<Element> matchingElements() {
        String filter = query.strip().toLowerCase(Locale.ROOT);
        return hud.elements.stream().filter(element -> element.name.toLowerCase(Locale.ROOT).contains(filter)
                || displayName(element).toLowerCase(Locale.ROOT).contains(filter)).toList();
    }

    final Option arrayModuleOption() {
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

    final String settingName(Option option) {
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

    static String displayName(Element element) {
        return LanguageManager.translate(switch (element.name) {
            case "Array List" -> "Array list";
            case "Motion Graph" -> "Motion graph";
            case "CPS Graph" -> "CPS graph";
            case "Session Info" -> "Statistics";
            default -> element.name;
        });
    }

    final void apply() {
        hud.general.keepDifferences();
        hud.updateBounds();
        if (minecraft.level != null) minecraft.gui.hud.getChat().rescaleChat();
    }

    final void changed() {
        apply();
        VibeFabric.saveSettings();
        changedAt = System.nanoTime();
        rebuildWidgets();
    }

    @Override public void extractBackground(GuiGraphicsExtractor graphics) {
        if (minecraft.level == null) MenuBackdrops.draw(graphics);
    }

    final void drawElements(GuiGraphicsExtractor g, int accent, boolean grid) {
        int width = hudWidth(), height = hudHeight();
        hud.watermark.measure(minecraft, width, true);
        hud.array.measure(font, width, height, true);
        hud.effects.measure(minecraft, height, true);
        hud.customHealth.measurePreview();
        hud.customHotbar.measurePreview(minecraft);
        hud.customTab.measurePreview(minecraft, width, height);
        hud.blockCounter.measure(minecraft, true);
        hud.measureIsland(minecraft, width, height, true);
        hud.measureBasics(minecraft, width, height, true);
        for (Element element : hud.elements) {
            if (element == hud.containers.element ? selected == element : element.enabled())
                element.draw(g, elementLeft(element), elementTop(element), true, previewScale);
        }
        g.nextStratum();
        if (grid) {
            fill(g, canvas.x + canvas.w / 2, canvas.y, 1, canvas.h, 0x286b9ca7);
            fill(g, canvas.x, canvas.y + canvas.h / 2, canvas.w, 1, 0x286b9ca7);
        }
        if (guideX >= 0) fill(g, Math.min(canvas.right() - 1, canvas.x + Math.round(guideX * previewScale)), canvas.y, 1, canvas.h, accent);
        if (guideY >= 0) fill(g, canvas.x, Math.min(canvas.bottom() - 1, canvas.y + Math.round(guideY * previewScale)), canvas.w, 1, accent);
        if (selected == null || selected == hud.containers.element || !selected.enabled()) return;
        Area a = bounds(selected);
        if (grid) {
            fill(g, a.x, a.y, a.w, 1, accent);
            fill(g, a.x, a.bottom() - 1, a.w, 1, accent);
            fill(g, a.x, a.y, 1, a.h, accent);
            fill(g, a.right() - 1, a.y, 1, a.h, accent);
        } else LegacyMenuPaint.espBox(g, a.x - 1, a.y - 1, a.w + 2, a.h + 2, 3, 1, 0, accent);
        Glass.round(g, a.right() - 3, a.bottom() - 3, 6, 6, 3, accent);
        if (selected == hud.chat) {
            Glass.round(g, a.right() - 2, a.y + a.h / 2 - 4, 4, 8, 2, accent);
            Glass.round(g, a.x + a.w / 2 - 4, a.bottom() - 2, 8, 4, 2, accent);
        }
    }

    private int elementLeft(Element element) { return canvas.x + Math.round(element.x(hudWidth()) * previewScale); }
    private int elementTop(Element element) { return canvas.y + Math.round(element.y(hudHeight()) * previewScale); }

    private Area bounds(Element element) {
        return new Area(elementLeft(element), elementTop(element), Math.max(1, Math.round(element.width() * previewScale)),
                Math.max(1, Math.round(element.height() * previewScale)));
    }

    final boolean clickCanvas(double x, double y) {
        if (!canvas.has(x, y)) return false;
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
        return false;
    }

    private boolean beginDrag(Element element, double x, double y, int axis) {
        dragging = element;
        resizeAxis = axis;
        startMouseX = x;
        startMouseY = y;
        startX = element.x(hudWidth());
        startY = element.y(hudHeight());
        startScale = element.scale.number();
        startWidth = hud.chatStyle.width.getInt();
        startHeight = hud.chatStyle.height.getInt();
        choose(element);
        return true;
    }

    @Override public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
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
            dragging.moveTo(startX, startY, hudWidth(), hudHeight());
        }
        return true;
    }

    private void moveElement(int x, int y) {
        Snap horizontal = nearestGuide(x, dragging.width(), true);
        Snap vertical = nearestGuide(y, dragging.height(), false);
        guideX = horizontal.guide;
        guideY = vertical.guide;
        dragging.moveTo(x + horizontal.delta, y + vertical.delta, hudWidth(), hudHeight());
    }

    private Snap nearestGuide(int position, int size, boolean horizontal) {
        Snap best = align(new Snap(-1, 0), position, size, 0, horizontal ? hudWidth() : hudHeight());
        for (Element other : hud.elements) {
            if (other == dragging || !other.enabled() || other == hud.containers.element) continue;
            best = align(best, position, size, horizontal ? other.x(hudWidth()) : other.y(hudHeight()),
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

    abstract static class EditorButton extends AbstractButton {
        EditorButton(String label, int x, int y, int width, int height) {
            super(x, y, width, height, Component.literal(label));
        }

        @Override protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }

    static final class Area {
        final int x, y, w, h;

        Area(int x, int y, int w, int h) {
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
        }

        int right() { return x + w; }
        int bottom() { return y + h; }
        boolean has(double px, double py) { return px >= x && px < right() && py >= y && py < bottom(); }
        Area clipY(Area clip) {
            int top = Math.max(y, clip.y);
            return new Area(x, top, w, Math.max(0, Math.min(bottom(), clip.bottom()) - top));
        }
    }
}
