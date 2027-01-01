package dev.vibe.fabric.screen;

import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.DoubleConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.component.ResolvableProfile;

/**
 * Windows 8 start screen: a sideways scrolling field of module tiles, with settings in a pane on the right.
 * The Wii look uses the same field as pages of channels above the silver bar.
 */
final class MetroClickView {
    private static final int GAP = 4, GROUP_GAP = 18;
    private static final LegacyMenuFont TILE_LABEL = LegacyMenuFont.COMPACT;
    private static float savedScroll;

    private final ClickGui host;
    private final Modules modules = VibeFabric.MODULES;
    private SettingWidget.Drag graphDrag;
    private boolean settingHovered;
    private final ModuleHint moduleHint = new ModuleHint();
    private final List<ModuleTile> tiles = new ArrayList<>();
    private final List<Heading> headings = new ArrayList<>();
    private final Map<Object, Float> fades = new IdentityHashMap<>();
    private final long opened = System.nanoTime();
    private Minecraft client;
    private ClickInput search;
    private Box searchBox, person, pane, paneBody;
    private int silver;
    private int left, top, bottom, unit, limit, paneLimit, paneScroll, paneColor;
    private float scroll = savedScroll, target = savedScroll, paneShift = 1, step;
    private long lastFrame;
    private Module selected;
    private Option expanded;
    private DoubleConsumer slide;
    private boolean panning, scrollbar, panned;
    private double panStart, panFrom;

    MetroClickView(ClickGui host) { this.host = host; }

    void init(Minecraft client) {
        this.client = client;
        tiles.clear();
        headings.clear();
        pane = null;
        if (wii()) {
            channels();
            return;
        }
        int height = host.height, width = host.width;
        left = Math.clamp(width / 20, 12, 60);
        int header = Math.clamp(height / 5, 44, 72);
        top = header + 14;
        bottom = height - 14;
        int rows = Math.max(1, Math.round((bottom - top + GAP) / 58f));
        unit = Math.min(74, (bottom - top + GAP) / rows - GAP);
        header(width, header);

        float x = left;
        for (String group : Modules.CATEGORIES) {
            var items = host.modules(group, search.getValue());
            if (items.isEmpty()) continue;
            headings.add(new Heading(group, x));
            x = place(group, items, x, rows) + GROUP_GAP;
        }
        limit = Math.max(0, Math.round(x - GROUP_GAP + left - width));
        target = Math.clamp(target, 0, limit);
        scroll = Math.clamp(scroll, 0, limit);
        if (selected != null) pane();
        position();
    }

    private boolean wii() { return host.design.theme == Glass.Theme.WII; }
    private LegacyMenuFont label() { return wii() ? Wii.SMALL : TILE_LABEL; }
    private LegacyMenuFont body() { return wii() ? Wii.BODY : LegacyMenuFont.SMALL; }
    private int text() { return wii() ? Wii.INK : Metro.TEXT; }
    private int soft() { return wii() ? Wii.SOFT : Metro.SOFT; }

    /** Every category starts a new page. The pages lie side by side, a screen apart. Search results fill them without gaps. */
    private void channels() {
        int width = host.width, height = host.height, gap = Math.clamp(height / 80, 3, 6);
        silver = Math.clamp(height / 5, 48, 100);
        left = Math.clamp(width / 18, 24, 60);
        top = 36;
        bottom = height - silver - 2;
        int rows = Math.clamp(Math.round((bottom - top) / 62f), 2, 5), columns = Math.clamp(Math.round((width - 2f * left) / 124), 3, 7);
        int cw = (width - 2 * left - (columns - 1) * gap) / columns;
        unit = Math.min((bottom - top - (rows - 1) * gap) / rows, Math.round(cw * .62f));
        int page = 0, found = 0;
        boolean searching = search != null && !search.getValue().isBlank();
        searchField(width - 12, 9, Math.clamp(width / 6, 80, 130), 18);
        for (String group : Modules.CATEGORIES) {
            var items = host.modules(group, search.getValue());
            if (items.isEmpty()) continue;
            if (!searching) headings.add(new Heading(group, page * width));
            for (int i = 0; i < items.size(); i++) {
                int at = searching ? found++ : i, slot = at % (rows * columns);
                if (at > 0 && slot == 0) page++;
                tiles.add(new ModuleTile(items.get(i), page * width + left + slot % columns * (cw + gap),
                        top + slot / columns * (unit + gap), cw, Metro.color(group, i), false));
            }
            if (!searching) page++;
        }
        limit = Math.max(0, searching ? page : page - 1) * width;
        target = Math.clamp(Math.round(target / width) * width, 0, limit);
        scroll = Math.clamp(scroll, 0, limit);
        tabs(searchBox.x - 10);
        int size = Math.round(silver * .7f), small = Math.round(size * .74f), y = height - silver + (silver - size) / 2 + 1;
        orb(12, y, size, "HUD Editor", "hud", () -> client.gui.setScreen(HudEditor.create(host)));
        orb(18 + size, y + (size - small) / 2, small, "Tools", "wrench", () -> client.gui.setScreen(new ToolScreen.Index(host)));
        orb(width - 12 - size, y, size, "Themes", "brush", host::showThemes);
        for (int way : new int[]{-1, 1}) {
            int w = Math.min(14, left - 8), x = way < 0 ? (left - w) / 2 - 1 : width - (left + w) / 2 + 1;
            new Item(way < 0 ? "Previous page" : "Next page", new Box(x, (top + bottom) / 2 - 14, w, 28), null, () -> turn(way), (g, a, hot) -> {
                if (way < 0 ? target > 0 : target < limit) Wii.arrow(g, a.x, a.y, a.w, a.h, way < 0, hot);
            });
        }
        if (selected != null) pane();
        position();
    }

    private void turn(int pages) { target = Math.clamp((Math.round(target / host.width) + pages) * (float)host.width, 0, limit); }

    private void orb(int x, int y, int size, String name, String icon, Runnable action) {
        new Item(name, new Box(x, y, size, size), null, action, (g, a, hot) -> {
            Wii.orb(g, a.x, a.y, a.w, hot ? 1 : 0);
            Metro.icon(g, icon, a.x + a.w / 2f - .5f, a.y + a.h / 2f - .5f, Math.round(a.w * .46f), Wii.SOFT);
            if (hot) Wii.bubble(g, name, a.x + a.w / 2f, a.y - 21, host.width);
        });
    }

    /** Category names jump to their first page. A narrow window shows their pictures instead. */
    private void tabs(int right) {
        float room = right - left, total = 0;
        for (Heading heading : headings) total += Wii.BODY.width(heading.name) + 16;
        boolean named = total <= room;
        float x = left - 4;
        for (int i = 0; i < headings.size(); i++) {
            Heading heading = headings.get(i);
            float end = i + 1 < headings.size() ? headings.get(i + 1).x : Float.MAX_VALUE;
            int w = named ? (int)Math.ceil(Wii.BODY.width(heading.name)) + 14 : Math.min(26, (int)(room / headings.size()) - 2);
            new Item(heading.name, new Box(Math.round(x), 9, w, 18), null, () -> target = heading.x, (g, a, hot) -> {
                boolean on = target >= heading.x && target < end;
                if (on) {
                    Glass.round(g, a.x, a.y, a.w, a.h, 9, 0xffffffff);
                    Glass.roundOutline(g, a.x, a.y, a.w, a.h, 9, 1.5f, Wii.CYAN);
                } else if (hot) Glass.round(g, a.x, a.y, a.w, a.h, 9, 0xa0ffffff);
                int color = on || hot ? Wii.INK : Wii.SOFT;
                if (named) Wii.BODY.centered(g, heading.name, a.x, a.y, a.w, a.h, color);
                else Metro.icon(g, Metro.icon("", heading.name), a.x + a.w / 2f, a.y + a.h / 2f, 11, color);
            });
            x += w + 2;
        }
    }

    private void header(int width, int header) {
        int head = 20, y = header / 2 - head / 2;
        String name = client.getUser().getName();
        person = new Box(width - left - head, y, head, head);
        int cursor = person.x - 8 - (int)Math.ceil(Metro.LARGE.width(name)) - 12;
        cursor = tool(cursor, y, "Themes", "brush", host::showThemes);
        cursor = tool(cursor, y, "HUD Editor", "hud", () -> client.gui.setScreen(HudEditor.create(host)));
        cursor = tool(cursor, y, "Tools", "wrench", () -> client.gui.setScreen(new ToolScreen.Index(host)));
        int right = cursor - 4, from = left + (int)Math.ceil(Metro.HUGE.width("Start")) + 14;
        int w = Math.clamp(right - from, 40, 150);
        searchField(right, y, w, head);
    }

    private void searchField(int right, int y, int w, int head) {
        searchBox = new Box(right - w, y, w, head);
        if (search == null) {
            search = new ClickInput(client, "Search modules", "Search", body(), 0xff1d1d1d, 0xff6d6d6d, wii() ? Wii.CYAN : Glass.Theme.METRO.accent);
            search.setMaxLength(80);
            search.setResponder(filter -> {
                scroll = target = filter.isBlank() ? savedScroll : 0;
                host.refreshWorkspace();
                host.setFocused(search);
            });
        }
        search.setRectangle(w - 26, head, searchBox.x + 6, y);
        host.addWorkspaceWidget(search);
    }

    private int tool(int right, int y, String name, String icon, Runnable action) {
        new Item(name, new Box(right - 20, y, 20, 20), null, action, (g, a, hot) -> {
            if (hot) g.fill(a.x, a.y, a.right(), a.bottom(), 0x33ffffff);
            Metro.border(g, a.x, a.y, a.w, a.h, hot ? 0xffffffff : 0x66ffffff);
            Metro.icon(g, icon, a.x + a.w / 2f, a.y + a.h / 2f, 13, Metro.TEXT);
        });
        return right - 24;
    }

    /** Tiles run through columns two squares wide. Every seventh module gets a wide one where there is room for it. */
    private float place(String group, List<Module> items, float x, int rows) {
        int row = 0, half = 0, wideEvery = 7, sinceWide = wideEvery - 1;
        float end = x;
        for (int i = 0; i < items.size(); i++) {
            Module module = items.get(i);
            boolean wide = half == 0 && sinceWide >= wideEvery - 1;
            sinceWide = wide ? 0 : sinceWide + 1;
            int w = wide ? 2 * unit + GAP : unit;
            float tileX = x + half * (unit + GAP);
            tiles.add(new ModuleTile(module, tileX, top + row * (unit + GAP), w, Metro.color(group, i), wide));
            end = Math.max(end, tileX + w);
            half = wide ? 0 : 1 - half;
            if (half == 0 && ++row == rows) {
                row = 0;
                if (i < items.size() - 1) x += 2 * (unit + GAP);
            }
        }
        return end;
    }

    private void open(Module module) {
        if (!hasSettings(module)) return;
        paneShift = selected == null ? 1 : paneShift;
        selected = module;
        expanded = null;
        paneScroll = 0;
        host.refreshWorkspace();
    }

    private void closePane() {
        selected = null;
        expanded = null;
        host.refreshWorkspace();
    }

    private boolean hasSettings(Module module) {
        return module.enabled() != null || host.hasEditor(module) || module.options().stream().anyMatch(o -> !o.text() && o.visible());
    }

    private void pane() {
        int w = Math.clamp(host.width * 2 / 5, 150, 230);
        boolean wii = wii();
        pane = wii ? new Box(host.width - w - 8, 8, w, host.height - 16) : new Box(host.width - w, 0, w, host.height);
        paneBody = new Box(pane.x, pane.y + 40, w, pane.h - 46);
        paneColor = tiles.stream().filter(t -> t.module == selected).findFirst().map(t -> t.color).orElse(Glass.Theme.METRO.accent);
        host.addWorkspaceWidget(new Item(selected.name(), pane, null, () -> { }, (g, a, hot) -> {
            if (wii) {
                Wii.panel(g, a.x, a.y, a.w, a.h);
                Wii.LARGE.aligned(g, Wii.LARGE.fit(selected.name(), a.w - 76), a.x + 36, a.y + 20, Wii.INK);
                Wii.channel(g, a.right() - 38, a.y + 10, 28, 20, Wii.color(paneColor), 1);
                Metro.icon(g, Metro.icon(selected.name(), selected.category()), a.right() - 24, a.y + 20, 13, Metro.TEXT);
                g.fill(a.x + 12, a.y + 38, a.right() - 12, a.y + 39, 0xffc3c7cc);
                return;
            }
            g.fill(a.x - 1, a.y, a.x, a.bottom(), 0x40ffffff);
            g.fill(a.x, a.y, a.right(), a.bottom(), 0xff262626);
            g.fill(a.x, a.y, a.right(), 40, paneColor);
            Metro.LARGE.aligned(g, Metro.LARGE.fit(selected.name(), a.w - 62), a.x + 34, 20, Metro.TEXT);
            Metro.icon(g, Metro.icon(selected.name(), selected.category()), a.right() - 17, 20, 16, Metro.TEXT);
        }, false));
        new Item("Back", new Box(pane.x + (wii ? 11 : 8), pane.y + 11, 18, 18), null, this::closePane, (g, a, hot) -> {
            if (wii) {
                Wii.button(g, a.x, a.y, a.w, a.h, false, hot ? 1 : 0, true);
                Metro.icon(g, "back", a.x + a.w / 2f, a.y + a.h / 2f, 10, Wii.SOFT);
                return;
            }
            LegacyMenuPaint.espBox(g, a.x, a.y, a.w, a.h, a.w / 2f, 1.2f, 0, Metro.TEXT);
            if (hot) LegacyMenuPaint.espBox(g, a.x, a.y, a.w, a.h, a.w / 2f, 0, 0, 0x60ffffff);
            Metro.icon(g, "back", a.x + a.w / 2f, a.y + a.h / 2f, 10, Metro.TEXT);
        });
        List<Row> rows = new ArrayList<>();
        var lines = selected.description().isBlank() ? List.<String>of()
                : label().wrap(dev.vibe.language.LanguageManager.translate(selected.description()), w - 24);
        if (!lines.isEmpty()) rows.add(new Row(Kind.TEXT, null, "", lines.size() * 11 + 6));
        if (selected.enabled() != null) {
            rows.add(new Row(Kind.ENABLED, selected.enabled(), "Enabled", 24));
            rows.add(new Row(Kind.KEY, null, "Keybind", 24));
        }
        if (host.hasEditor(selected)) rows.add(new Row(Kind.EDITOR, null, "Open editor", 26));
        for (Option option : selected.options()) {
            if (option.text() || !option.shown()) continue;
            if (option.widget() != null) {
                rows.add(new Row(Kind.WIDGET, option, option.label(), option.widget().height() + 4));
                continue;
            }
            boolean simple = ClickGui.isSwitch(option) || option.color();
            rows.add(new Row(Kind.OPTION, option, option.label(), simple ? 24 : option.numeric() ? 34 : 38));
            if (expanded == option) for (String choice : option.choices()) rows.add(new Row(Kind.CHOICE, option, choice, 17));
        }
        paneLimit = Math.max(0, rows.stream().mapToInt(Row::h).sum() - paneBody.h);
        paneScroll = Math.clamp(paneScroll, 0, paneLimit);
        int y = paneBody.y + 6 - paneScroll;
        for (Row row : rows) {
            if (y + row.h > paneBody.y && y < paneBody.bottom()) mount(row, new Box(pane.x + 12, y, w - 24, row.h), lines);
            y += row.h;
        }
    }

    private void mount(Row row, Box area, List<String> lines) {
        Option o = row.option;
        Module module = selected;
        Runnable action = switch (row.kind) {
            case ENABLED -> () -> host.toggle(module);
            case KEY -> () -> host.captureKey(module);
            case EDITOR -> () -> host.openModule(module);
            case CHOICE -> () -> {
                o.toggle(row.label);
                if (!o.multi()) expanded = null;
                host.saved();
            };
            case OPTION -> () -> {
                if (host.opensElsewhere(o)) return;
                if (o.color()) host.openColorPicker(o, area.right(), area.bottom());
                else if (ClickGui.isSwitch(o)) {
                    o.adjust(1);
                    host.saved();
                } else if (!o.numeric() && !o.editableText()) {
                    expanded = expanded == o ? null : o;
                    host.refreshWorkspace();
                }
            };
            case TEXT, WIDGET -> () -> { };
        };
        Item item = new Item(row.label.isEmpty() ? "Description" : row.label, area, paneBody, action,
                (g, a, hot) -> paint(g, row, a, hot, lines));
        item.active = row.kind != Kind.TEXT && !(row.kind == Kind.OPTION && o.editableText());
        if (o != null && (row.kind == Kind.OPTION || row.kind == Kind.CHOICE))
            item.middle = () -> host.captureKey(o, row.kind == Kind.CHOICE ? row.label : null);
        if (row.kind == Kind.WIDGET) {
            item.graph = o.widget();
            item.frame = new SettingWidget.Frame(area.x, area.y, area.w, area.h - 2);
        }
        if (row.kind != Kind.OPTION) return;
        item.option = o;
        if (o.numeric()) {
            item.slider = o;
            item.track = new Box(area.x, area.y + 15, area.w, 16);
        } else if (o.editableText()) {
            var field = new ClickInput(client, o.label(), "", body(), 0xff1d1d1d, 0xff6d6d6d, Glass.Theme.METRO.accent) {
                @Override protected boolean areCoordinatesInRectangle(double mx, double my) {
                    return super.areCoordinatesInRectangle(mx, my) && paneBody.has(mx, my);
                }
                @Override public void extractWidgetRenderState(GuiGraphicsExtractor g) {
                    clipped(g, paneBody, () -> super.extractWidgetRenderState(g));
                }
            };
            field.setRectangle(area.w - 10, 17, area.x + 5, area.y + 15);
            field.setMaxLength(o.maxLength());
            field.setValue(o.value());
            field.setResponder(o::set);
            host.addWorkspaceWidget(field);
        }
    }

    private void paint(GuiGraphicsExtractor g, Row row, Box a, boolean hot, List<String> lines) {
        Option o = row.option;
        boolean wii = wii();
        int accent = wii ? Wii.CYAN : Glass.Theme.METRO.accent, middle = a.y + a.h / 2;
        switch (row.kind) {
            case TEXT -> {
                for (int i = 0; i < lines.size(); i++) label().aligned(g, lines.get(i), a.x, a.y + 5.5f + i * 11, soft());
            }
            case EDITOR -> {
                press(g, a.x, a.y + 2, a.w, 20, true, hot ? 1 : 0, true);
                body().centered(g, row.label, a.x, a.y + 2, a.w, 20, text());
            }
            case KEY -> {
                String key = host.capturingKey(selected) ? "Press a key" : VibeFabric.moduleKeyLabel(selected);
                body().aligned(g, row.label, a.x, middle, text());
                int w = Math.min(a.w / 2, (int)Math.ceil(label().width(key)) + 14);
                press(g, a.right() - w, a.y + 4, w, 16, host.capturingKey(selected), hot ? 1 : 0, true);
                label().centered(g, label().fit(key, w - 6), a.right() - w, a.y + 4, w, 16, text());
            }
            case WIDGET -> o.widget().draw(g, new SettingWidget.Frame(a.x, a.y, a.w, a.h - 2), SettingWidget.Look.of(label(), text(), soft(), accent));
            case ENABLED -> toggle(g, row.label, a, host.displayEnabled(selected), selected.enabled());
            case CHOICE -> {
                boolean on = o.selected(row.label);
                g.fill(a.x, a.y, a.right(), a.bottom(), hot ? 0xffdadada : wii ? 0xfffafbfc : 0xfff0f0f0);
                if (on) g.fill(a.x, a.y, a.right(), a.bottom(), accent);
                label().aligned(g, label().fit(ClickGui.keyed(label(), row.label, o, row.label, a.w - 26), a.w - 26), a.x + 6, middle, on ? 0xffffffff : wii ? Wii.INK : 0xff1d1d1d);
                if (on && o.multi()) Metro.icon(g, "check", a.right() - 9, middle, 9, 0xffffffff);
            }
            case OPTION -> {
                if (ClickGui.isSwitch(o)) toggle(g, ClickGui.keyed(body(), row.label, o, null, a.w - 58), a, o.on(), o);
                else if (o.color()) {
                    body().scroll(g, row.label, a.x, a.y, a.w - 40, a.h, text(), false);
                    if (wii) {
                        Glass.round(g, a.right() - 32, a.y + 4, 32, 16, 6, hot ? Wii.CYAN : 0xffb4b7bc);
                        Glass.round(g, a.right() - 31, a.y + 5, 30, 14, 5, 0xffffffff);
                        Glass.round(g, a.right() - 31, a.y + 5, 30, 14, 5, o.argb());
                        return;
                    }
                    g.fill(a.right() - 32, a.y + 5, a.right(), a.y + 19, hot ? 0xffffffff : 0xffa6a6a6);
                    g.fill(a.right() - 31, a.y + 6, a.right() - 1, a.y + 18, 0xff1d1d1d);
                    g.fill(a.right() - 31, a.y + 6, a.right() - 1, a.y + 18, o.argb());
                } else if (o.numeric()) {
                    String value = o.display();
                    int w = (int)Math.ceil(label().width(value));
                    body().scroll(g, row.label, a.x, a.y, a.w - w - 6, 14, text(), false);
                    label().aligned(g, value, a.right() - w, a.y + 7, soft());
                    double from = o.ranged() ? ratio(o, o.lower()) : 0, to = ratio(o, o.ranged() ? o.upper() : o.decimal());
                    int y = a.y + 20, h = 6, track = a.w - 4;
                    if (wii) {
                        int start = a.x + (int)Math.round((a.w - 10) * from), end = a.x + (int)Math.round((a.w - 10) * to);
                        Glass.round(g, a.x, y, a.w, h, 3, 0xffcfd3d8);
                        Glass.round(g, start, y, end - start + 6, h, 3, accent);
                        if (o.ranged()) knob(g, start, y);
                        knob(g, end, y);
                        return;
                    }
                    g.fill(a.x, y, a.right(), y + h, 0xff5a5a5a);
                    g.fill(a.x + (int)Math.round(track * from), y, a.x + (int)Math.round(track * to) + 2, y + h, hot ? Metro.light(accent, .15f) : accent);
                    if (o.ranged()) thumb(g, a.x + (int)Math.round(track * from), y, h);
                    thumb(g, a.x + (int)Math.round(track * to), y, h);
                } else {
                    body().scroll(g, ClickGui.keyed(body(), row.label, o, null, a.w), a.x, a.y, a.w, 14, text(), false);
                    if (wii) Wii.field(g, a.x, a.y + 15, a.w, 17, hot || expanded == o);
                    else g.fill(a.x, a.y + 15, a.right(), a.y + 32, hot || o.editableText() ? 0xffffffff : 0xffe4e4e4);
                    if (o.editableText()) return;
                    label().aligned(g, label().fit(o.display(), a.w - 24), a.x + 6, a.y + 23.5f, wii ? Wii.INK : 0xff1d1d1d);
                    float cx = a.right() - 9, cy = a.y + 23.5f, d = expanded == o ? -2 : 2;
                    HudPrimitives.line(g, cx - 3, cy - d / 2, cx, cy + d / 2 + d / 4, 1.2f, wii ? 0xff1f9fd2 : 0xff1d1d1d);
                    HudPrimitives.line(g, cx, cy + d / 2 + d / 4, cx + 3, cy - d / 2, 1.2f, wii ? 0xff1f9fd2 : 0xff1d1d1d);
                }
            }
        }
    }

    private void press(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean primary, float hover, boolean active) {
        if (wii()) Wii.button(g, x, y, w, h, primary, hover, active);
        else Metro.button(g, x, y, w, h, primary, hover, active);
    }

    private static void knob(GuiGraphicsExtractor g, int x, int y) {
        LegacyMenuPaint.espBox(g, x, y - 2, 10, 10, 5, 0, 0, Wii.CYAN);
        LegacyMenuPaint.espBox(g, x + 1.5f, y - .5f, 7, 7, 3.5f, 0, 0, 0xffffffff);
    }

    private static void thumb(GuiGraphicsExtractor g, int x, int y, int h) { g.fill(x, y - 1, x + 4, y + h + 1, 0xffffffff); }
    private static double ratio(Option o, double value) {
        return Math.clamp((value - o.minimum()) / Math.max(1e-9, o.maximum() - o.minimum()), 0, 1);
    }

    private void toggle(GuiGraphicsExtractor g, String label, Box a, boolean on, Object key) {
        String state = on ? "On" : "Off";
        body().scroll(g, label, a.x, a.y, a.w - 58, a.h, text(), false);
        label().aligned(g, state, a.right() - 34 - label().width(state), a.y + a.h / 2f, soft());
        if (wii()) Wii.toggle(g, a.right() - 28, a.y + a.h / 2 - 7, 28, 14, fade(key, on));
        else Metro.toggle(g, a.right() - 28, a.y + a.h / 2 - 5, 28, 10, fade(key, on));
    }

    private float fade(Object key, boolean on) {
        float goal = on ? 1 : 0, old = fades.getOrDefault(key, goal), next = old + (goal - old) * step;
        fades.put(key, next);
        return next;
    }

    void background(GuiGraphicsExtractor g) {
        if (wii()) {
            Wii.background(g, host.width, host.height, client.level == null ? 1 : .96f);
            return;
        }
        int color = modules.metroBackground.argb() & 0x00ffffff;
        Metro.background(g, host.width, host.height, color | (client.level == null ? 0xff000000 : 0xf5000000));
    }

    void draw(GuiGraphicsExtractor g) {
        long now = System.nanoTime();
        double elapsed = lastFrame == 0 ? 0 : Math.clamp((now - lastFrame) / 1e9, 0, .05);
        lastFrame = now;
        step = (float)(1 - Math.exp(-18 * elapsed));
        scroll += (target - scroll) * step;
        if (Math.abs(target - scroll) < .05f) scroll = target;
        if (search.getValue().isBlank()) savedScroll = target;
        paneShift += ((selected == null ? 1 : 0) - paneShift) * step;
        position();
        int middle = searchBox.y + searchBox.h / 2;
        if (wii()) {
            Wii.bar(g, "click_bar", host.width, host.height, silver);
            Wii.clock(g, host.width / 2f, host.height - silver * .79f, silver * .26f, 0xff9a9ca1);
            int pages = limit / host.width + 1, at = Math.round(target / host.width);
            Wii.LARGE.centered(g, Wii.date(), 0, host.height - silver * .5f, host.width, silver * .26f, 0xff85878d);
            for (int i = 0; i < pages && pages > 1; i++)
                Glass.round(g, host.width / 2 - pages * 4 + i * 8 + 1, host.height - 11, 5, 5, 3, i == at ? Wii.CYAN : 0xffa9adb5);
            Wii.field(g, searchBox.x, searchBox.y, searchBox.w, searchBox.h, search.isFocused());
            Metro.icon(g, "search", searchBox.right() - 11, middle, 10, Wii.CYAN);
            if (tiles.isEmpty()) Wii.LARGE.centered(g, "No modules found", 0, top, host.width, bottom - top, Wii.SOFT);
            return;
        }
        Metro.HUGE.aligned(g, "Start", left, middle, Metro.TEXT);
        g.fill(searchBox.x, searchBox.y, searchBox.right(), searchBox.bottom(), search.isFocused() ? 0xffffffff : 0xffd9d9d9);
        g.fill(searchBox.right() - 20, searchBox.y, searchBox.right(), searchBox.bottom(), Glass.Theme.METRO.accent);
        Metro.icon(g, "search", searchBox.right() - 10, middle, 11, Metro.TEXT);
        String name = client.getUser().getName();
        Metro.LARGE.aligned(g, name, person.x - 8 - Metro.LARGE.width(name), middle, Metro.TEXT);
        PlayerFaceExtractor.extractRenderState(g, ResolvableProfile.createResolved(client.getGameProfile()), person.x, person.y, person.w);
        for (Heading heading : headings) {
            float x = heading.x - scroll + entrance(heading.x);
            if (x < host.width && x > -160) Metro.HEADING.aligned(g, heading.name, x, top - 10, Metro.SOFT);
        }
        if (tiles.isEmpty()) Metro.LARGE.aligned(g, "No modules found", left, top + 20, Metro.MUTED);
        if (limit > 0) {
            Box bar = bar();
            g.fill(left, bar.y + 2, host.width - left, bar.y + 4, 0x30ffffff);
            g.fill(bar.x, bar.y + 1, bar.right(), bar.y + 5, bar.has(g.mouseX(), g.mouseY()) || scrollbar ? 0xffffffff : 0x90ffffff);
        }
    }

    private Box bar() {
        int track = host.width - 2 * left, w = Math.max(24, track * host.width / (host.width + limit));
        return new Box(left + Math.round((track - w) * scroll / Math.max(1, limit)), host.height - 9, w, 7);
    }

    /** Tiles glide in from the right when the screen opens, further columns a little later. */
    private float entrance(float x) {
        if (wii()) return 0;
        double t = Math.clamp((System.nanoTime() - opened) / 1e9 / .45 - Math.min(1, (x - scroll) / Math.max(1, host.width)) * .35, 0, 1);
        return (float)Math.pow(1 - t, 3) * 90;
    }

    private void position() {
        for (ModuleTile tile : tiles) {
            float x = tile.baseX - scroll + entrance(tile.baseX);
            tile.setX(Math.round(x));
            tile.show(x < host.width && x + tile.getWidth() > 0);
        }
    }

    void finish(GuiGraphicsExtractor g, ModuleHint.Look look) {
        moduleHint.draw(g, look, pane != null && !settingHovered || slide != null || graphDrag != null || panning || scrollbar);
        settingHovered = false;
    }

    private boolean overPane(double x, double y) { return pane != null && pane.has(x, y); }

    boolean press(MouseButtonEvent event) {
        double x = event.x(), y = event.y();
        if (event.isLeftMouse() && searchBox.has(x, y) && !overPane(x, y)) {
            if (x >= searchBox.right() - 20 && !search.getValue().isEmpty()) search.setValue("");
            if (search.isMouseOver(x, y)) return false;
            host.setFocused(search);
            return true;
        }
        for (var child : host.children()) {
            if (child instanceof ModuleTile tile && tile.isMouseOver(x, y)) {
                if (event.buttonInfo().isRightMouse()) open(tile.module);
                else if (event.buttonInfo().isMiddleMouse() && tile.module.enabled() != null) host.captureKey(tile.module);
                else return false;
                return true;
            }
            if (child instanceof Item item && item.middle != null && event.buttonInfo().isMiddleMouse() && item.isMouseOver(x, y)) {
                item.middle.run();
                return true;
            }
            if (child instanceof Item item && item.graph != null && event.isLeftMouse() && item.isMouseOver(x, y)) {
                graphDrag = item.graph.press(item.frame, x, y);
                if (graphDrag != null) graphDrag.move(x, y);
                return true;
            }
            if (child instanceof Item item && item.slider != null && event.isLeftMouse() && item.isMouseOver(x, y)) {
                if (item.track.has(x, y)) {
                    var drag = item.slider.beginSlide((x - item.track.x) / item.track.w);
                    Box track = item.track;
                    slide = mx -> drag.accept((mx - track.x) / track.w);
                    slide.accept(x);
                }
                return true;
            }
        }
        if (overPane(x, y)) return false;
        if (event.isLeftMouse() && !wii() && limit > 0 && y >= host.height - 12) {
            scrollbar = true;
            Box bar = bar();
            panFrom = bar.has(x, bar.y) ? x - bar.x : bar.w / 2.0;
            return drag(event);
        }
        if (host.children().stream().anyMatch(child -> child.isMouseOver(x, y))) return false;
        host.setFocused(null);
        if (!event.isLeftMouse()) return false;
        panning = true;
        panned = false;
        panStart = x;
        panFrom = target;
        return true;
    }

    boolean drag(MouseButtonEvent event) {
        if (graphDrag != null) graphDrag.move(event.x(), event.y());
        else if (slide != null) slide.accept(event.x());
        else if (scrollbar) {
            Box bar = bar();
            scroll = target = (float)Math.clamp((event.x() - panFrom - left) / Math.max(1, host.width - 2 * left - bar.w) * limit, 0, limit);
        } else if (panning) {
            panned |= Math.abs(event.x() - panStart) > 2;
            if (panned) target = (float)Math.clamp(panFrom + panStart - event.x(), 0, limit);
        } else return false;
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
        } else if (scrollbar) scrollbar = false;
        else if (panning) {
            panning = false;
            if (wii() && panned) target = Math.clamp((float)Math.floor(panFrom / host.width + Math.signum(target - panFrom) * (Math.abs(target - panFrom) > 30 ? 1 : 0) + .5) * host.width, 0, limit);
            if (!panned && selected != null) closePane();
        } else return false;
        return true;
    }

    boolean scroll(double x, double y, double amount) {
        if (amount == 0) return false;
        if (!overPane(x, y)) {
            if (wii()) turn(amount > 0 ? -1 : 1);
            else target = Math.clamp(target - (float)Math.signum(amount) * (unit + GAP) * 1.5f, 0, limit);
            return true;
        }
        if (client.hasShiftDown()) for (var child : host.children())
            if (child instanceof Item item && item.slider != null && !item.slider.ranged() && item.isMouseOver(x, y)) {
                item.slider.adjust(amount > 0 ? 1 : -1);
                host.saved();
                return true;
            }
        int next = Math.clamp(paneScroll - (int)Math.signum(amount) * 34, 0, paneLimit);
        if (next != paneScroll) {
            paneScroll = next;
            host.refreshWorkspace();
        }
        return true;
    }

    boolean keyPressed(KeyEvent event) {
        if (wii() && (event.key() == InputConstants.KEY_PAGEUP || event.key() == InputConstants.KEY_PAGEDOWN)) {
            turn(event.key() == InputConstants.KEY_PAGEUP ? -1 : 1);
            return true;
        }
        if (event.key() == InputConstants.KEY_ESCAPE) {
            if (selected != null) closePane();
            else if (!search.getValue().isEmpty()) {
                search.setValue("");
                host.setFocused(null);
            } else return false;
            return true;
        }
        return false;
    }

    boolean directSearch(CharacterEvent event) {
        if (!modules.phantomSearch.on() || Character.isISOControl(event.codepoint())
                || search.getValue().isEmpty() && Character.isWhitespace(event.codepoint())) return false;
        host.setFocused(search);
        return search.charTyped(event);
    }

    private void clipped(GuiGraphicsExtractor g, Box clip, Runnable paint) {
        float shift = paneShift < .004f ? 0 : paneShift * pane.w;
        g.pose().pushMatrix().translate(shift, 0);
        try {
            if (clip == null) paint.run();
            else {
                g.enableScissor(clip.x, clip.y, clip.right(), clip.bottom());
                try { paint.run(); } finally { g.disableScissor(); }
            }
        } finally { g.pose().popMatrix(); }
    }

    private final class ModuleTile extends Metro.Tile {
        final Module module;
        final float baseX;
        private final boolean wide;
        private final List<String> name;
        private final LegacyMenuFont face;
        private List<String> about;

        ModuleTile(Module module, float x, int y, int w, int color, boolean wide) {
            super(Math.round(x), y, w, unit, module.name(), "", Metro.icon(module.name(), module.category()), color, () -> {
                if (module.enabled() != null) host.toggle(module);
                else if (host.hasEditor(module) && module != VibeFabric.MODULES.targets.module) host.openModule(module);
                else open(module);
            });
            this.module = module;
            this.baseX = x;
            this.wide = wide;
            var lines = label().wrap(module.name(), w - 9);
            // One long word, such as Notifications, takes the smaller face instead of an ellipsis.
            boolean fits = lines.size() <= 2 && lines.stream().allMatch(line -> label().width(line) <= w - 9);
            face = fits ? label() : LegacyMenuFont.TINY;
            name = fits ? lines : face.wrap(module.name(), w - 9);
            host.addWorkspaceWidget(this);
        }

        @Override protected boolean areCoordinatesInRectangle(double x, double y) {
            return super.areCoordinatesInRectangle(x, y) && !overPane(x, y);
        }

        @Override protected void updateWidgetNarration(NarrationElementOutput out) {
            super.updateWidgetNarration(out);
            out.add(NarratedElementType.HINT, Component.literal(module.description()));
        }

        private float glow;
        private long seen = System.nanoTime();

        @Override protected void extractContents(GuiGraphicsExtractor g) {
            if (!wii()) {
                super.extractContents(g);
                return;
            }
            int x = getX(), y = getY(), color = Wii.color(this.color);
            boolean hot = isMouseOver(g.mouseX(), g.mouseY()), capture = host.capturingKey(module);
            glow = Wii.ease(glow, hot || isFocused() || selected == module, seen);
            seen = System.nanoTime();
            float on = fade(module, host.displayEnabled(module));
            if (on < 1) Wii.paper(g, x, y, width, height, 1);
            Wii.channel(g, x, y, width, height, color, on);
            int ink = ClickThemeDesign.mix(Wii.INK, 0xffffffff, on);
            Metro.icon(g, icon, x + width / 2f, y + height * .39f, Math.round(height * (.42f + .05f * glow)), ClickThemeDesign.mix(color, 0xffffffff, on));
            String text = capture ? "Press a key" : module.name();
            var type = Wii.BODY.width(text) <= width - 10 ? Wii.BODY : Wii.SMALL.width(text) <= width - 10 ? Wii.SMALL : Wii.TINY;
            type.centered(g, type.fit(text, width - 8), x + 4, y + height * .7f, width - 8, height * .24f, ink);
            Wii.focus(g, x, y, width, height, glow);
            if (hot && !capture) moduleHint.over(module, x, y, width, height, false);
        }

        @Override void content(GuiGraphicsExtractor g, int x, int y) {
            float on = fade(module, host.displayEnabled(module));
            if (on < 1) g.fill(x, y, x + width, y + height, HudPrimitives.alpha(0x4d101010, 1 - on));
            int ink = ClickThemeDesign.mix(0xffd4d4d4, Metro.TEXT, on);
            boolean capture = host.capturingKey(module);
            int lines = capture ? 1 : Math.min(2, name.size());
            for (int i = 0; i < lines; i++)
                face.aligned(g, face.fit(capture ? "Press a key" : name.get(i), width - 9), x + 5, y + height - 8 - (lines - 1 - i) * 9.5f, ink);
            int body = height - 6 - lines * 10;
            float flip = wide && modules.metroLive.on() && !module.description().isBlank() ? flip() : 0;
            if (flip < 1) {
                if (flip > 0) g.enableScissor(x, y, x + width, y + body + 4);
                try { Metro.icon(g, icon, x + width / 2f, y + body / 2f + 3 - flip * body, Math.round(body * .72f), ink); }
                finally { if (flip > 0) g.disableScissor(); }
            }
            if (flip > 0) {
                if (about == null) about = label().wrap(dev.vibe.language.LanguageManager.translate(module.description()), width - 12);
                int count = Math.min(about.size(), Math.max(1, (body - 3) / 10));
                g.enableScissor(x, y, x + width, y + body + 4);
                try {
                    for (int i = 0; i < count; i++) {
                        String line = i == count - 1 && about.size() > count ? label().fit(about.get(i) + " …", width - 12) : about.get(i);
                        label().aligned(g, line, x + 5, y + 9 + i * 10 + (1 - flip) * body, ink);
                    }
                } finally { g.disableScissor(); }
            }
            if (on > .02f) Metro.check(g, x + width, y, Math.round(Math.max(11, unit * .27f) * on), Glass.Theme.METRO.accent);
            if (isMouseOver(g.mouseX(), g.mouseY()) && !capture) moduleHint.over(module, x, y, width, height, false);
        }

        void show(boolean shown) { visible = shown; }

        /** 0 shows the icon, 1 the description. Every wide tile turns at its own time. */
        private float flip() {
            double period = 11, time = (System.nanoTime() / 1e9 + Math.floorMod(module.key().hashCode(), 110) / 10.0) % period;
            double t = time < 6 ? Math.clamp((time - 5.4) / .6, 0, 1) : 1 - Math.clamp((time - 10.4) / .6, 0, 1);
            return (float)(t * t * (3 - 2 * t));
        }
    }

    private final class Item extends AbstractButton {
        private final Box area, clip;
        private final Runnable action;
        private final Paint paint;
        private final boolean inPane;
        Option slider;
        Box track;
        Runnable middle;
        Option option;
        SettingWidget graph;
        SettingWidget.Frame frame;

        Item(String label, Box area, Box clip, Runnable action, Paint paint) {
            this(label, area, clip, action, paint, true);
            host.addWorkspaceWidget(this);
        }

        /** The caller adds a passive surface itself. */
        Item(String label, Box area, Box clip, Runnable action, Paint paint, boolean active) {
            super(area.x, area.y, area.w, area.h, Component.literal(label));
            this.area = area;
            this.clip = clip;
            this.action = action;
            this.paint = paint;
            this.active = active;
            inPane = pane != null && selected != null && area.x >= pane.x;
        }

        @Override protected boolean areCoordinatesInRectangle(double x, double y) {
            return super.areCoordinatesInRectangle(x, y) && (clip == null || clip.has(x, y)) && (inPane || !overPane(x, y));
        }
        @Override public void onPress(InputWithModifiers input) { action.run(); }
        @Override protected void updateWidgetNarration(NarrationElementOutput out) { defaultButtonNarrationText(out); }
        @Override protected void extractContents(GuiGraphicsExtractor g) {
            boolean hot = active && isMouseOver(g.mouseX(), g.mouseY());
            if (hot && option != null && !option.hint().isEmpty()) {
                settingHovered = true;
                moduleHint.over(option, area.x, area.y, area.w, area.h, false);
            }
            if (inPane) clipped(g, clip, () -> paint.draw(g, area, hot));
            else paint.draw(g, area, hot);
        }
    }

    private interface Paint { void draw(GuiGraphicsExtractor g, Box area, boolean hot); }
    private enum Kind { TEXT, ENABLED, KEY, EDITOR, OPTION, CHOICE, WIDGET }
    private record Row(Kind kind, Option option, String label, int h) { }
    private record Heading(String name, float x) { }
    private record Box(int x, int y, int w, int h) {
        int right() { return x + w; }
        int bottom() { return y + h; }
        boolean has(double px, double py) { return px >= x && px < right() && py >= y && py < bottom(); }
    }
}
