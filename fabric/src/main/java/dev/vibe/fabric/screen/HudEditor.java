package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.screen.HudLayout.Element;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public final class HudEditor extends Screen {
    private final Screen parent;
    private static final Glass.Theme THEME = Glass.Theme.LAVALAMP;
    private final HudLayout hud = VibeFabric.HUD;
    private Element selected = hud.elements.getFirst();
    private Element dragging;
    private int x, y, heightAvailable, previewLeft, previewWidth, inspector;
    private double startMouseX, startMouseY;
    private boolean resizing, themesOpen;
    private int firstRow, visibleRows, settingsScroll;
    private int startX, startY, startScale;

    public HudEditor(Screen parent) {
        super(Component.literal("HUD Editor"));
        this.parent = parent;
    }

    @Override protected void init() {
        x = 8;
        y = 8;
        heightAvailable = height - 16;
        int leftWidth = width < 450 ? 91 : 118;
        int rightWidth = width < 450 ? 96 : 129;
        previewLeft = x + leftWidth + 6;
        inspector = width - rightWidth - x;
        previewWidth = inspector - previewLeft - 6;
        int rowY = y + 26;
        visibleRows = Math.max(1, (heightAvailable - 33) / 20);
        firstRow = Math.clamp(firstRow, 0, Math.max(0, hud.elements.size() - visibleRows));
        for (int i = firstRow; i < Math.min(hud.elements.size(), firstRow + visibleRows); i++) {
            Element element = hud.elements.get(i);
            control(x + 6, rowY, leftWidth - 12, element.name, element == selected, () -> choose(element));
            rowY += 20;
        }
        control(inspector + 6, y + 45, rightWidth - 12, selected.shown.value(),
                selected.shown.on(), () -> { selected.shown.adjust(1); changed(); });
        control(inspector + 6, y + 87, rightWidth - 12, selected.style.value(), themesOpen,
                () -> { themesOpen = !themesOpen; settingsScroll = 0; rebuildWidgets(); });
        if (themesOpen) {
            int themeY = y + 109;
            for (String style : selected.style.choices().stream().skip(settingsScroll).toList()) {
                if (themeY + 18 > height - 35) break;
                control(inspector + 6, themeY, rightWidth - 12, style, style.equals(selected.style.value()), () -> {
                    selected.style.set(style);
                    themesOpen = false;
                    settingsScroll = 0;
                    changed();
                });
                themeY += 19;
            }
        }
        int half = (rightWidth - 16) / 2;
        if (!themesOpen && selected != hud.containers.element) control(inspector + 6, y + 130, half, "−", false, () -> { selected.scale.adjust(-1); changed(); });
        if (!themesOpen && selected != hud.containers.element) control(inspector + 10 + half, y + 130, rightWidth - 16 - half, "+", false,
                () -> { selected.scale.adjust(1); changed(); });
        if (!themesOpen) {
            int optionY = y + 152;
            for (var option : hud.options(selected).stream().filter(dev.vibe.fabric.module.Modules.Option::visible).skip(settingsScroll).toList()) {
                if (optionY + 18 > height - 35) break;
                if (option.numeric()) {
                    int top = optionY;
                    control(inspector + 6, top, 18, "−", false, () -> { option.adjust(-1); changed(); });
                    control(width - x - 24, top, 18, "+", false, () -> { option.adjust(1); changed(); });
                } else {
                    String label = option.choices().contains("On") ? option.label() : option.label() + " · " + option.value();
                    control(inspector + 6, optionY, rightWidth - 12, label, option.on(),
                            () -> { option.adjust(1); changed(); });
                }
                optionY += 19;
            }
        }
        control(inspector + 6, height - 34, rightWidth - 12, "Done", true, this::onClose);
    }

    private void control(int x, int y, int w, String label, boolean primary, Runnable action) {
        var control = addRenderableWidget(new Glass.Control(THEME, x, y, w, 18, label, primary, action));
        if (LegacyMenuFont.BODY.width(label) > w - 14) {
            control.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(label)));
        }
    }

    private void changed() {
        hud.updateBounds();
        if (minecraft.level != null) minecraft.gui.hud.getChat().rescaleChat();
        VibeFabric.saveSettings();
        rebuildWidgets();
    }

    private void choose(Element draw) {
        if (selected != draw) {
            themesOpen = false;
            settingsScroll = 0;
        }
        selected = draw;
        int index = hud.elements.indexOf(draw);
        if (index < firstRow) firstRow = index;
        if (index >= firstRow + visibleRows) firstRow = index - visibleRows + 1;
        rebuildWidgets();
    }

    @Override public void extractBackground(GuiGraphicsExtractor g) {
        if (minecraft.level == null) MenuBackdrops.draw(g);
        else g.fill(0, 0, width, height, 0x55080c15);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        Glass.panel(g, THEME, x, y, previewLeft - x - 6, heightAvailable);
        Glass.panel(g, THEME, inspector, y, width - x - inspector, heightAvailable);
        g.fill(previewLeft, y, previewLeft + previewWidth, height - y, 0x36050b17);
        g.enableScissor(previewLeft, y, previewLeft + previewWidth, height - y);
        for (Element element : hud.elements) {
            if (element == selected || (element.shown.on() && element != hud.containers.element)) element.draw(g, left(element), top(element), true, ratio());
        }
        int left = left(selected), top = top(selected);
        int right = left + previewWidth(selected), bottom = top + previewHeight(selected);
        int accent = Glass.activeAccent(THEME);
        g.fill(left, top, right, top + 1, accent);
        g.fill(left, bottom - 1, right, bottom, accent);
        g.fill(left, top, left + 1, bottom, accent);
        g.fill(right - 1, top, right, bottom, accent);
        g.fill(right - 5, bottom - 5, right, bottom, accent);
        g.disableScissor();
        Glass.text(g, font, "HUD Editor", x + 6, y + 9, Glass.TEXT);
        Glass.text(g, font, selected.name, inspector + 6, y + 9, Glass.TEXT);
        Glass.text(g, font, "Visibility", inspector + 6, y + 32, Glass.MUTED);
        Glass.text(g, font, "Theme", inspector + 6, y + 74, Glass.MUTED);
        if (!themesOpen && selected != hud.containers.element) Glass.text(g, font, "Scale " + selected.scale.number() + "%", inspector + 6, y + 117, Glass.MUTED);
        if (!themesOpen) {
            int optionY = y + 157;
            for (var option : hud.options(selected).stream().filter(dev.vibe.fabric.module.Modules.Option::visible).skip(settingsScroll).toList()) {
                if (optionY + 13 > height - 35) break;
                if (option.numeric()) g.centeredText(font, option.label() + " " + option.value(),
                        (inspector + width - x) / 2, optionY, Glass.TEXT);
                optionY += 19;
            }
        }
        super.extractRenderState(g);
    }

    private float ratio() { return Math.min(previewWidth / (float)width, heightAvailable / (float)height); }
    private int previewWidth(Element element) { return Math.max(1, Math.round(element.width() * ratio())); }
    private int previewHeight(Element element) { return Math.max(1, Math.round(element.height() * ratio())); }
    private int left(Element element) {
        return previewLeft + Math.round((previewWidth - width * ratio()) / 2 + element.x(width) * ratio());
    }
    private int top(Element element) {
        return y + Math.round((heightAvailable - height * ratio()) / 2 + element.y(height) * ratio());
    }

    @Override public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (mouseX >= x && mouseX < previewLeft && Math.abs(vertical) > 0) {
            firstRow = Math.clamp(firstRow - (int)Math.signum(vertical) * 2, 0, Math.max(0, hud.elements.size() - visibleRows));
            rebuildWidgets();
            return true;
        }
        if (mouseX >= inspector && mouseX < width - x && Math.abs(vertical) > 0) {
            int size = themesOpen ? selected.style.choices().size() : (int)hud.options(selected).stream().filter(dev.vibe.fabric.module.Modules.Option::visible).count();
            int start = y + (themesOpen ? 109 : 152);
            int visible = Math.max(1, (height - 35 - start + 1) / 19);
            settingsScroll = Math.clamp(settingsScroll - (int)Math.signum(vertical), 0, Math.max(0, size - visible));
            rebuildWidgets();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.buttonInfo().isLeftMouse() && event.x() >= previewLeft && event.x() < inspector - 6) {
            var elements = hud.elements.reversed();
            for (Element element : elements) {
                if (element == hud.containers.element || (!element.shown.on() && selected != element)) continue;
                int left = left(element), top = top(element);
                int right = left + previewWidth(element), bottom = top + previewHeight(element);
                if (event.x() < left || event.x() >= right || event.y() < top || event.y() >= bottom) continue;
                dragging = element;
                resizing = selected == element && event.x() >= right - 5 && event.y() >= bottom - 5;
                startMouseX = event.x();
                startMouseY = event.y();
                startX = element.x(width);
                startY = element.y(height);
                startScale = element.scale.number();
                choose(element);
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        if (dragging == null) return super.mouseDragged(event, deltaX, deltaY);
        double dx = (event.x() - startMouseX) / ratio(), dy = (event.y() - startMouseY) / ratio();
        if (resizing) {
            double w = dragging.baseWidth(), h = dragging.baseHeight();
            int scale = startScale + (int)Math.round(100 * (dx * w + dy * h) / (w * w + h * h));
            dragging.scale.set(Integer.toString(scale));
        } else {
            dragging.moveTo(startX + (int)Math.round(dx), startY + (int)Math.round(dy), width, height);
        }
        return true;
    }

    @Override public boolean mouseReleased(MouseButtonEvent event) {
        if (dragging == null) return super.mouseReleased(event);
        dragging = null;
        changed();
        return true;
    }

    @Override public void onClose() {
        VibeFabric.saveSettings();
        minecraft.gui.setScreen(parent);
    }

    @Override public boolean isPauseScreen() { return false; }
}
