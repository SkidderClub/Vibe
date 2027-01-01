package dev.vibe.fabric.screen;

import static dev.vibe.fabric.screen.PanelStyle.*;

import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.DoubleConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Independently scrollable category panels. Each header paints its own surface before its clipped rows. */
final class PanelClickView {
    private static final class State {
        final Map<String, Placement> placements = new java.util.LinkedHashMap<>();
        final Set<String> open = new HashSet<>();
    }
    private static final State NANO = new State(), PHANTOM = new State();
    private State state;
    private boolean phantom;
    private PanelMotion motion;
    private SettingWidget.Drag graphDrag;
    private final ModuleHint moduleHint = new ModuleHint();
    private String hoveredHint, lastHint;
    private long hintSince;
    private final ClickGui host;
    private final Modules modules = VibeFabric.MODULES;
    private final List<Panel> panels = new ArrayList<>();
    private final Map<Object, Float> fades = new java.util.IdentityHashMap<>();
    private final Map<String, Integer> filteredScroll = new HashMap<>();
    private Minecraft client;
    private PanelStyle style;
    private ClickInput search;
    private Box searchBox;
    private Option expanded;
    private Object reveal;
    private int top;
    private Drag moving;
    private String scrolling;
    private DoubleConsumer slide;
    private long lastFrame;
    private float step;

    PanelClickView(ClickGui host) { this.host = host; }

    void init(Minecraft client) {
        this.client = client;
        if (phantom != modules.theme.value().equals("Phantom")) {
            phantom = modules.theme.value().equals("Phantom");
            search = null;
            expanded = null;
            moving = null;
            motion = null;
            filteredScroll.clear();
            fades.clear();
        }
        state = phantom ? PHANTOM : NANO;
        panels.clear();
        int scale = Math.max(1, client.getWindow().getGuiScale());
        var groups = phantom ? PhantomStyle.categories() : Modules.CATEGORIES;
        int count = groups.size();
        // On small windows wrap the panels so every category remains reachable without panning.
        int maxColumns = Math.max(1, host.width * scale / (phantom ? 116 : 154));
        int ranks = Math.ceilDiv(count, maxColumns);
        int columns = Math.ceilDiv(count, ranks);
        int pitch = host.width / columns;
        int width = Math.min(Math.round(pitch * .86f), Math.max(216 / scale, host.height / 5));
        width = Math.min(width, Math.max(1, (host.height - 4) * 216 / (54 + ranks * 84)));
        int gap = Math.min(pitch - width, width / 5);
        int left = (host.width - columns * width - (columns - 1) * gap) / 2;
        if (phantom) {
            gap = Math.max(1, Math.round(pitch * .022f));
            width = pitch - gap;
            left = (host.width - columns * width - (columns - 1) * gap) / 2;
        }
        style = phantom ? new PhantomStyle(width) : new NanoStyle(width);
        int pad = style.pad;
        int size = style.px(33), bar = Math.min(style.px(300), host.width - 10 * (size + pad));
        searchBox = new Box((host.width - bar) / 2, pad, bar, size);
        top = searchBox.bottom() + style.px(11);
        if (phantom) {
            int h = style.px(26), w = style.px(176);
            searchBox = new Box((host.width - w) / 2, pad, w, h);
            top = h + 2 * pad;
        }
        toolbar();
        int rankHeight = (host.height - top) / ranks;
        for (String group : groups) state.placements.computeIfAbsent(group, k -> new Placement());
        for (var entry : state.placements.entrySet()) {
            String name = entry.getKey();
            int i = groups.indexOf(name);
            Placement place = entry.getValue();
            int x = left + i % columns * (width + gap);
            int y = top + i / columns * rankHeight;
            if (place.moved) {
                x = Math.round(place.x * (host.width - width));
                y = top + Math.round(place.y * dragHeight());
            }
            int maxH = (place.moved ? host.height - y : rankHeight) - pad;
            if (phantom && filtering() && host.modules(name, search.getValue()).isEmpty()) continue;
            Panel panel = new Panel(name, place, x, y, maxH);
            panels.add(panel);
            panel.mount();
        }
        reveal = null;
    }

    private void toolbar() {
        int size = searchBox.h;
        if (search == null || search.getHeight() != size) {
            String value = search == null ? "" : search.getValue();
            search = new ClickInput(client, "Search modules", "Search modules", style.body, TEXT, MUTED, style.accent) {
                @Override public void extractWidgetRenderState(GuiGraphicsExtractor g) {
                    if (!phantom || isFocused() || filtering()) super.extractWidgetRenderState(g);
                }
            };
            search.setMaxLength(80);
            search.setValue(value);
            search.setResponder(filter -> {
                filteredScroll.clear();
                host.refreshWorkspace();
                host.setFocused(search);
            });
        }
        search.setRectangle(searchBox.w - style.px(phantom ? 18 : 86), size, searchBox.x + style.px(phantom ? 9 : 37), searchBox.y);
        host.addWorkspaceWidget(search);
        if (phantom) {
            int side = style.px(54);
            var a = new Box(host.width - side - style.pad, host.height - side - style.pad, side, side);
            var button = new Button("Phantom", a, null, host::showThemes, (g, hot) -> {
                box(g, a.x, a.y, side, side, style.pad, hot ? 0xb8232325 : 0x94101012);
                LegacyMenuPaint.espBox(g, a.x, a.y, side, side, style.pad, style.scale, 0, 0x38ffffff);
                PhantomStyle.themeIcon(g, a.x, a.y, side);
            });
            button.hint("ClickGUI themes");
            return;
        }
        tool(4, "N an o Accent", "palette", () -> { modules.nanoAccent.adjust(1); host.saved(); });
        tool(3, "N an o", "themes", host::showThemes);
        tool(2, "Config Profiles", "cloud", () -> client.gui.setScreen(ToolScreen.profilesScreen(host)));
        tool(1, "HUD Editor", "hud", () -> client.gui.setScreen(HudEditor.create(host)));
        tool(0, "Tools", "tools", () -> client.gui.setScreen(new ToolScreen.Index(host)));
    }

    private void tool(int index, String title, String icon, Runnable action) {
        int size = searchBox.h;
        var a = new Box(host.width - style.pad - size - index * (size + style.pad), searchBox.y, size, size);
        var button = new Button(title, a, null, action, (g, hot) -> {
            style.surface(g, a.x, a.y, size, size, hot);
            style.icon(g, icon, a.x + size * .5f, a.y + size * .5f, style.px(20),
                    index == 4 ? style.iconTint : hot ? TEXT : SOFT);
        });
        String hint = index == 4 ? "Accent: " + modules.nanoAccent.value() : index == 3 ? "ClickGUI themes" : title;
        button.setTooltip(Tooltip.create(Component.literal(hint)));
    }

    void draw(GuiGraphicsExtractor g) {
        long now = System.nanoTime();
        double elapsed = lastFrame == 0 ? 1 : Math.clamp((now - lastFrame) / 1e9, 0, .05);
        step = (float)(1 - Math.exp(-19 * elapsed * (phantom ? modules.phantomSpeed.decimal() : 1)));
        lastFrame = now;
        if (motion != null) {
            double speed = modules.phantomSpeed.decimal();
            if (motion.advance(elapsed, speed, style.panelWidth, moving != null, modules.phantomBend.on())) motion = null;
        }
        Box a = searchBox;
        if (phantom) {
            hoveredHint = null;
            if (search.isFocused() || filtering()) {
                int w = filtering() ? Math.min(a.w, (int)Math.ceil(style.body.width(search.getValue())) + style.px(18)) : a.w;
                int x = (host.width - w) / 2;
                search.setRectangle(w - 2 * style.pad, a.h, x + style.pad, a.y);
                box(g, x, a.y, w, a.h, 2 * style.scale, 0xe6323234);
            }
            return;
        }
        style.surface(g, a.x, a.y, a.w, a.h, search.isFocused());
        int cy = a.y + a.h / 2;
        style.icon(g, "search", a.x + style.px(20), cy, style.px(20), search.isFocused() ? style.iconTint : MUTED);
        if (search.getValue().isEmpty()) {
            int w = style.px(37), h = style.px(20), x = a.right() - w - style.px(9);
            box(g, x, cy - h * .5f, w, h, style.px(5), 0x20ffffff);
            style.caption.centered(g, "Tab", x, cy - h * .5f, w, h, SOFT);
        } else style.icon(g, "close", a.right() - style.px(21), cy, style.px(17), SOFT);
    }

    private float fade(Object key, boolean enabled) {
        float target = enabled ? 1 : 0;
        float old = fades.getOrDefault(key, target);
        float value = old + step * (target - old);
        fades.put(key, value);
        return value;
    }

    int colorSize() { return style.panelWidth - style.px(20); }
    boolean searching() { return filtering() || search.isFocused(); }
    private boolean filtering() { return !search.getValue().isBlank(); }

    void finish(GuiGraphicsExtractor g) {
        boolean busy = moving != null || motion != null || slide != null || graphDrag != null || scrolling != null;
        moduleHint.draw(g, style.hint(), busy);
        if (!(style instanceof PhantomStyle p) || busy) return;
        if (!java.util.Objects.equals(hoveredHint, lastHint)) {
            hintSince = System.nanoTime();
            lastHint = hoveredHint;
        }
        if (lastHint != null && !lastHint.isBlank() && System.nanoTime() - hintSince > 400_000_000L)
            p.tooltip(g, lastHint);
    }

    private final class Panel {
        final String group;
        final Placement place;
        final Box frame, clip;
        final List<Row> rows = new ArrayList<>();
        final int limit, scroll, thumb;
        final boolean closed;

        Panel(String group, Placement place, int x, int y, int maxH) {
            this.group = group;
            this.place = place;
            var items = host.modules(group, phantom ? "" : search.getValue());
            var matches = phantom && filtering() ? host.modules(group, search.getValue()) : List.<Module>of();
            closed = filtering() ? items.isEmpty() : place.closed;
            if (!closed) for (Module module : items) {
                rows.add(new Row(Kind.MODULE, module, null, module.name(), style.row));
                if (state.open.contains(module.key())) settings(module);
            }
            int content = 0, target = -1;
            for (Row row : rows) {
                if (target < 0 && !filteredScroll.containsKey(group) && matches.contains(row.module)) target = content;
                if ((row.kind == Kind.MODULE && reveal == row.module)
                        || (row.kind == Kind.OPTION && reveal == row.option)) target = content;
                content += row.h;
            }
            int pad = closed ? 0 : style.pad;
            int body = Math.min(content, Math.max(style.row, maxH - style.header - 2 * pad));
            if (rows.size() == items.size()) body -= body % style.row;
            frame = new Box(x, y, style.panelWidth, style.header + body + pad * 2);
            clip = new Box(x + pad, y + style.header + pad, frame.w - pad * 2, body);
            limit = content - body;
            int amount = filtering() ? filteredScroll.getOrDefault(group, 0) : place.scroll;
            if (target >= 0) {
                if (reveal instanceof Module) amount = target;
                else amount = Math.max(amount, target - Math.max(0, body - 5 * style.row));
            }
            scroll = Math.clamp(amount, 0, limit);
            if (!closed) remember(scroll);
            thumb = limit == 0 ? 0 : Math.min(body, Math.max(style.row, body * body / content));
        }

        void remember(int value) {
            if (filtering()) filteredScroll.put(group, value);
            else place.scroll = value;
        }

        void scrollTo(int value) {
            int next = Math.clamp(value, 0, limit);
            if (next != scroll) {
                remember(next);
                host.refreshWorkspace();
            }
        }

        void settings(Module module) {
            if (host.hasEditor(module)) rows.add(new Row(Kind.EDITOR, module, null, "Open editor", style.row));
            boolean first = true;
            for (Option o : module.options()) {
                if (o.text() || !o.shown()) continue;
                if (o.widget() != null) {
                    rows.add(new Row(Kind.WIDGET, module, o, o.label(), Math.round(o.widget().height() * Math.clamp(style.panelWidth / 140f, .7f, 1.4f))));
                    continue;
                }
                String section = section(module, o, first);
                if (!phantom && section != null) rows.add(new Row(Kind.SECTION, module, null, section, style.px(25)));
                first = false;
                int h = o.numeric() ? style.px(42) : o.editableText() ? style.px(52) : style.row;
                rows.add(new Row(Kind.OPTION, module, o, o.label(), h));
                if (expanded == o) for (String choice : o.choices()) {
                    rows.add(new Row(Kind.CHOICE, module, o, choice, style.px(26)));
                }
            }
        }

        void mount() {
            new Button(group, new Box(frame.x, frame.y, frame.w, style.header), this, this::collapse, (g, hot) -> {
                style.surface(g, frame.x, frame.y, frame.w, frame.h, moving != null && moving.name.equals(group));
                style.heading(g, group, PanelStyle.categoryIcon(group),
                        frame.x, frame.y, closed, hot);
                if (limit > 0) {
                    int y = clip.y + (clip.h - thumb) * scroll / limit;
                    float w = Math.max(1, style.pad * .6f);
                    box(g, clip.right() + (style.pad - w) / 2, y, w, thumb, w / 2, 0x80e0e0e6);
                }
            });
            int y = clip.y - scroll;
            for (Row row : rows) {
                if (y >= clip.bottom()) break;
                if (y + row.h > clip.y) mountRow(row, new Box(clip.x, y, clip.w, row.h));
                y += row.h;
            }
        }

        void collapse() {
            if (filtering()) return;
            place.closed = !place.closed;
            host.refreshWorkspace();
        }

        void mountRow(Row row, Box area) {
            Module module = row.module;
            Option o = row.option;
            if (row.kind == Kind.MODULE) {
                boolean hasSettings = host.hasEditor(module) || module.options().stream().anyMatch(a -> !a.text() && a.visible());
                String key = VibeFabric.moduleKeyLabel(module);
                String bind = "Unbound".equals(key) ? "" : key;
                Runnable open = () -> {
                    if (!hasSettings) return;
                    expanded = null;
                    if (!state.open.remove(module.key())) {
                        state.open.add(module.key());
                        reveal = module;
                    }
                    host.refreshWorkspace();
                };
                Runnable primary = module.enabled() != null ? () -> host.toggle(module)
                        : host.hasEditor(module) && module != VibeFabric.MODULES.targets.module ? () -> host.openModule(module) : open;
                boolean match = !filtering() || dev.vibe.fabric.module.ModuleNames.nameScore(module,
                        search.getValue().strip().toLowerCase(Locale.ROOT)) != Integer.MAX_VALUE;
                Button button = new Button(row.label, area, this, primary, (g, hot) -> {
                    style.module(g, area.x, area.y, area.w, host.capturingKey(module) ? "Press a key" : module.legacyName(),
                            bind, hasSettings, state.open.contains(module.key()), hot, fade(module, host.displayEnabled(module)));
                    if (phantom && filtering()) {
                        if (!match) box(g, area.x, area.y, area.w, area.h, 0, 0xb4000000);
                        else LegacyMenuPaint.espBox(g, area.x, area.y + style.scale, area.w, area.h - 2 * style.scale,
                                2 * style.scale, 1.5f * style.scale, 0, style.accent);
                    }
                });
                if (hasSettings) button.secondary = open;
                if (module.enabled() != null) button.middle = () -> host.captureKey(module);
                button.module = module;
                return;
            }
            if (row.kind == Kind.WIDGET) {
                int inset = style.px(6);
                var frame = new SettingWidget.Frame(area.x + inset, area.y, area.w - 2 * inset, area.h);
                var graph = new Button(row.label, area, this, () -> { }, (g, hot) -> o.widget().draw(g, frame,
                        SettingWidget.Look.of(style.small, TEXT, SOFT, style.accent)));
                graph.graph = o.widget();
                graph.frame = frame;
                return;
            }
            int x = area.x + style.px(phantom ? 6 : 24), w = area.w - style.px(phantom ? 12 : 44), y = area.y, h = area.h;
            Button button = new Button(row.label, area, this, () -> {
                switch (row.kind) {
                    case EDITOR -> host.openModule(module);
                    case CHOICE -> {
                        o.toggle(row.label);
                        if (!o.multi()) expanded = null;
                        host.saved();
                    }
                    case OPTION -> {
                        if (host.opensElsewhere(o)) return;
                        if (o.color()) host.openColorPicker(o, x + w, y + h);
                        else if (ClickGui.isSwitch(o)) { o.adjust(1); host.saved(); }
                        else if (!o.numeric() && !o.editableText()) {
                            expanded = expanded == o ? null : o;
                            reveal = expanded;
                            host.refreshWorkspace();
                        }
                    }
                    default -> { }
                }
            }, (g, hot) -> {
                if (!phantom) box(g, area.x + style.pad, y, Math.max(.5f, style.pad / 3f), h, 0, 0x23cacada);
                switch (row.kind) {
                    case SECTION -> style.caption.aligned(g, row.label, x - style.pad, y + h * .6f, MUTED);
                    case EDITOR, CHOICE -> {
                        boolean selected = o != null && o.selected(row.label);
                        String name = o == null ? row.label : ClickGui.keyed(style.small, row.label, o, row.label, w - style.px(26));
                        if (style instanceof PhantomStyle p) {
                            p.choice(g, x, y, w, h, name, selected || o == null, hot);
                            break;
                        }
                        box(g, x, y, w, h - 1, style.pad, hot ? 0x26ffffff : 0x12000000);
                        style.small.aligned(g, style.small.fit(name, w - style.px(26)), x + style.pad,
                                y + (h - 1) * .5f, selected || o == null ? style.iconTint : SOFT);
                        if (selected || o == null) style.icon(g, selected ? "check" : "right",
                                x + w - style.px(10), y + (h - 1) * .5f, style.px(14), style.iconTint);
                    }
                    case OPTION -> {
                        if (o.editableText()) {
                            style.small.aligned(g, style.small.fit(row.label, w), x, y + style.px(12), SOFT);
                            box(g, x, y + style.px(24), w, style.px(26), style.pad, 0x64000000);
                        } else style.setting(g, o, x, y, w, h, expanded == o, hot,
                                ClickGui.isSwitch(o) ? fade(o, o.on()) : 0);
                    }
                    default -> { }
                }
            });
            if (row.kind == Kind.SECTION || row.kind == Kind.OPTION && o.editableText()) button.active = false;
            else if (row.kind == Kind.OPTION && o.numeric()) {
                button.slider = o;
                button.track = new Box(x + style.pad, y + h - style.px(20), w - style.pad * 2, style.px(20));
            }
            if (o != null) button.middle = () -> host.captureKey(o, row.kind == Kind.CHOICE ? row.label : null);
            if (row.kind == Kind.OPTION && !o.hint().isEmpty()) button.option = o;
            else if (o != null) button.hint(row.kind == Kind.CHOICE ? row.label : o.editableText()
                    ? o.label() : o.label() + ": " + o.display());
            if (row.kind == Kind.OPTION && o.editableText()) {
                var field = new ClickInput(client, o.label(), "", style.small, TEXT, MUTED, style.accent) {
                    @Override protected boolean areCoordinatesInRectangle(double mx, double my) {
                        return super.areCoordinatesInRectangle(mx, my) && clip.contains(mx, my) && panelAt(mx, my) == Panel.this;
                    }
                    @Override public void extractWidgetRenderState(GuiGraphicsExtractor g) {
                        paintRow(g, () -> super.extractWidgetRenderState(g));
                    }
                };
                field.setRectangle(w - 2 * style.pad, style.px(26), x + style.pad, y + style.px(24));
                field.setMaxLength(o.maxLength());
                field.setValue(o.value());
                field.setResponder(o::set);
                host.addWorkspaceWidget(field);
            }
        }

        void paintRow(GuiGraphicsExtractor g, Runnable paint) {
            boolean displaced = displaced(), bending = bending();
            if (displaced) transform(g);
            try {
                // Scissors are axis aligned. Keep only complete rows while rotating the panel.
                if (!bending) clip.scissor(g);
                try { paint.run(); } finally { if (!bending) g.disableScissor(); }
            } finally {
                if (displaced) g.pose().popMatrix();
            }
        }

        boolean displaced() { return motion != null && group.equals(motion.group); }
        boolean bending() { return displaced() && motion.angle != 0; }

        void transform(GuiGraphicsExtractor g) {
            float cx = frame.x + frame.w / 2f, cy = frame.y + style.header / 2f;
            g.pose().pushMatrix().translate(motion.x - frame.x, motion.y - frame.y)
                    .translate(cx, cy).rotate(motion.angle).translate(-cx, -cy);
        }
    }

    private String section(Module module, Option option, boolean first) {
        var aura = modules.combat.killAura;
        if (module == aura.module) {
            if (option == aura.reach) return "Targeting";
            if (option == aura.autoblock) return "Blocking";
            if (option == aura.yawAimpoint) return "Rotation";
            if (option == aura.clickingRange) return "Clicking";
            if (option == aura.notBlockBreaking) return "Combat";
        }
        return first ? "Settings" : null;
    }

    private Panel panelAt(double x, double y) {
        for (Panel panel : panels.reversed()) if (panel.frame.contains(x, y)) return panel;
        return null;
    }

    private int dragHeight() {
        return Math.max(1, host.height - top - style.header - style.row - 3 * style.pad);
    }

    boolean press(MouseButtonEvent event) {
        if (moving == null) motion = null;
        double x = event.x(), y = event.y();
        if (event.isLeftMouse() && searchBox.contains(x, y)) {
            if (!phantom && x >= searchBox.right() - style.px(42)) search.setValue("");
            if (search.isMouseOver(x, y)) return false;
            host.setFocused(search);
            return true;
        }
        Panel panel = panelAt(x, y);
        if (panel == null) {
            host.setFocused(null);
            return false;
        }
        if (y < panel.frame.y + style.header) {
            host.setFocused(null);
            if (event.isLeftMouse()) {
                moving = new Drag(panel.group, panel.frame.x, panel.frame.y, x, y);
                if (phantom) motion = new PanelMotion(panel.group, panel.frame.x, panel.frame.y);
                state.placements.remove(panel.group);
                state.placements.put(panel.group, panel.place);
                host.refreshWorkspace();
            } else if (event.buttonInfo().isRightMouse()) panel.collapse();
            return true;
        }
        if (event.isLeftMouse() && panel.limit > 0 && x >= panel.clip.right() - 1) {
            scrolling = panel.group;
            return drag(event);
        }
        if (!panel.clip.contains(x, y)) return true;
        for (var child : host.children()) {
            if (!(child instanceof Button button) || !button.isMouseOver(x, y)) continue;
            if (event.buttonInfo().isMiddleMouse() && button.middle != null) {
                button.middle.run();
                return true;
            }
            if (button.secondary != null && (event.buttonInfo().isRightMouse()
                    || event.isLeftMouse() && (phantom ? x < panel.clip.x + style.px(23) : x >= panel.clip.right() - style.px(23)))) {
                button.secondary.run();
                return true;
            }
            if (event.isLeftMouse() && button.graph != null) {
                graphDrag = button.graph.press(button.frame, x, y);
                if (graphDrag != null) graphDrag.move(x, y);
                return true;
            }
            if (event.isLeftMouse() && button.slider != null) {
                Box track = button.track;
                if (y >= track.y) {
                    var drag = button.slider.beginSlide((x - track.x) / track.w);
                    slide = mx -> drag.accept((mx - track.x) / track.w);
                    slide.accept(x);
                }
                return true;
            }
            break;
        }
        return false;
    }

    boolean drag(MouseButtonEvent event) {
        if (graphDrag != null) {
            graphDrag.move(event.x(), event.y());
            return true;
        }
        if (slide != null) {
            slide.accept(event.x());
            return true;
        }
        if (scrolling != null) {
            for (Panel panel : panels) if (panel.group.equals(scrolling)) {
                double amount = (event.y() - panel.clip.y - panel.thumb * .5) / Math.max(1, panel.clip.h - panel.thumb);
                panel.scrollTo((int)Math.round(amount * panel.limit));
                break;
            }
            return true;
        }
        if (moving == null) return false;
        if (motion != null) {
            motion.dragged |= moving.distance(event) >= 1;
            if (motion.dragged) {
                motion.targetX = (float)Math.clamp(moving.x + event.x() - moving.mx, 0, Math.max(0, host.width - style.panelWidth));
                motion.targetY = (float)Math.clamp(moving.y + event.y() - moving.my, top, top + dragHeight());
            }
            return true;
        }
        if (moving.distance(event) >= 1) {
            Placement p = state.placements.get(moving.name);
            p.moved = true;
            p.x = (float)Math.clamp((moving.x + event.x() - moving.mx) / (host.width - style.panelWidth), 0, 1);
            p.y = (float)Math.clamp((moving.y + event.y() - moving.my - top) / dragHeight(), 0, 1);
            host.refreshWorkspace();
        }
        return true;
    }

    boolean release(MouseButtonEvent event) {
        if (!event.isLeftMouse()) return false;
        if (graphDrag != null) {
            graphDrag = null;
            host.saved();
        } else if (slide != null) {
            slide = null;
            host.saved();
        } else if (scrolling != null) scrolling = null;
        else if (moving != null) {
            Drag drag = moving;
            boolean dragged = drag.distance(event) >= 1 || motion != null && motion.dragged;
            if (motion != null && dragged) {
                drag(event);
                Placement p = state.placements.get(drag.name);
                p.moved = true;
                p.x = motion.targetX / Math.max(1, host.width - style.panelWidth);
                p.y = (motion.targetY - top) / dragHeight();
                motion.targetX = Math.round(motion.targetX);
                motion.targetY = Math.round(motion.targetY);
            }
            moving = null;
            if (motion != null && dragged) host.refreshWorkspace();
            else motion = null;
            Panel panel = panelAt(event.x(), event.y());
            if (!dragged && panel != null && panel.group.equals(drag.name)) panel.collapse();
        } else return false;
        return true;
    }

    boolean scroll(double x, double y, double amount) {
        Panel panel = panelAt(x, y);
        if (panel == null || amount == 0) return false;
        if (client.hasShiftDown()) {
            for (var widget : host.children()) {
                if (widget instanceof Button b && b.slider != null && !b.slider.ranged() && b.isMouseOver(x, y)) {
                    b.slider.adjust(amount > 0 ? 1 : -1);
                    host.saved();
                    return true;
                }
            }
        }
        panel.scrollTo(panel.scroll - (int)Math.signum(amount) * 2 * style.row);
        return true;
    }

    boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_TAB) {
            host.setFocused(search);
            search.moveCursorToEnd(false);
            search.setHighlightPos(0);
            return true;
        }
        if (event.key() == InputConstants.KEY_ESCAPE && (filtering() || phantom && search.isFocused())) {
            search.setValue("");
            host.setFocused(null);
            return true;
        }
        return false;
    }

    boolean directSearch(net.minecraft.client.input.CharacterEvent event) {
        if (!phantom || !modules.phantomSearch.on() || Character.isISOControl(event.codepoint())
                || !filtering() && Character.isWhitespace(event.codepoint())) return false;
        host.setFocused(search);
        return search.charTyped(event);
    }

    private final class Button extends AbstractButton {
        final Panel panel;
        final boolean header;
        final Runnable primary;
        final Paint paint;
        Runnable secondary, middle;
        Option slider;
        Box track;
        String hint;
        Module module;
        Option option;
        SettingWidget graph;
        SettingWidget.Frame frame;

        void hint(String value) {
            if (phantom) hint = value;
            else setTooltip(Tooltip.create(Component.literal(value)));
        }

        Button(String title, Box a, Panel panel, Runnable primary, Paint paint) {
            super(a.x, a.y, a.w, a.h, Component.literal(title));
            this.panel = panel;
            header = panel != null && a.w == panel.frame.w;
            this.primary = primary;
            this.paint = paint;
            setTooltipDelay(java.time.Duration.ofMillis(550));
            host.addWorkspaceWidget(this);
        }

        @Override protected boolean areCoordinatesInRectangle(double x, double y) {
            return super.areCoordinatesInRectangle(x, y)
                    && (panel == null || panelAt(x, y) == panel && (header || panel.clip.contains(x, y)));
        }

        @Override public void onPress(InputWithModifiers input) { primary.run(); }
        @Override protected void updateWidgetNarration(NarrationElementOutput out) {
            defaultButtonNarrationText(out);
            if (module != null) out.add(NarratedElementType.HINT, Component.literal(module.description()));
        }
        @Override protected void extractContents(GuiGraphicsExtractor g) {
            boolean hot = active && isMouseOver(g.mouseX(), g.mouseY());
            if (hot && hint != null) hoveredHint = hint;
            if (hot && module != null && !host.capturingKey(module))
                moduleHint.over(module, panel.frame.x, getY(), panel.frame.w, getHeight(), true);
            if (hot && option != null) moduleHint.over(option, panel.frame.x, getY(), panel.frame.w, getHeight(), true);
            if (panel != null && !header) {
                if (panel.bending() && (getY() < panel.clip.y || getY() + getHeight() > panel.clip.bottom())) return;
                panel.paintRow(g, () -> paint.draw(g, hot));
            } else if (panel != null && panel.displaced()) {
                panel.transform(g);
                try { paint.draw(g, hot); } finally { g.pose().popMatrix(); }
            } else paint.draw(g, hot);
        }
    }

    private interface Paint { void draw(GuiGraphicsExtractor g, boolean hot); }
    private enum Kind { MODULE, EDITOR, SECTION, OPTION, CHOICE, WIDGET }
    private record Row(Kind kind, Module module, Option option, String label, int h) { }
    private record Box(int x, int y, int w, int h) {
        int bottom() { return y + h; }
        int right() { return x + w; }
        boolean contains(double mx, double my) { return x <= mx && mx < right() && y <= my && my < bottom(); }
        void scissor(GuiGraphicsExtractor g) { g.enableScissor(x, y, right(), bottom()); }
    }
    private record Drag(String name, int x, int y, double mx, double my) {
        double distance(MouseButtonEvent event) { return Math.hypot(event.x() - mx, event.y() - my); }
    }

    static final class PanelMotion {
        final String group;
        float x, y, targetX, targetY, angle;
        boolean dragged;
        private double angularVelocity;

        PanelMotion(String group, float x, float y) {
            this.group = group;
            this.x = targetX = x;
            this.y = targetY = y;
        }

        boolean advance(double elapsed, double speed, int width, boolean dragging, boolean bend) {
            double positionStep = -Math.expm1(-36 * elapsed * speed);
            float lean = dragging && bend ? Math.clamp((targetX - x) / width * 1.4f, -.15f, .15f) : 0;
            x += (targetX - x) * positionStep;
            y += (targetY - y) * positionStep;
            if (!bend) {
                angle = 0;
                angularVelocity = 0;
            } else {
                // Solve a critically damped spring so the tilt eases in both directions
                // and settles consistently at different frame rates.
                double frequency = 24 * speed;
                double offset = angle - lean;
                double slope = angularVelocity + frequency * offset;
                double decay = Math.exp(-frequency * elapsed);
                angle = (float)(lean + (offset + slope * elapsed) * decay);
                angularVelocity = (angularVelocity - frequency * slope * elapsed) * decay;
                if (Math.abs(angle) < .0005 && Math.abs(angularVelocity) < .02 && lean == 0) angle = 0;
            }
            return !dragging && Math.abs(targetX - x) < .05 && Math.abs(targetY - y) < .05 && angle == 0;
        }
    }
    private static final class Placement {
        boolean closed, moved;
        float x, y;
        int scroll;
    }
}
