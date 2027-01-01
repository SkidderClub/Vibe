package dev.vibe.extension.clickgui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.command.FabricSettingCommands;
import dev.vibe.fabric.module.ModuleNames;
import dev.vibe.fabric.module.Modules;
import dev.vibe.fabric.module.SettingKeys;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.extension.clickgui.CodexControls.ChoiceMenu;
import dev.vibe.extension.clickgui.CodexControls.Row;
import dev.vibe.extension.clickgui.CodexControls.Slider;
import dev.vibe.fabric.screen.ClickGui;
import dev.vibe.fabric.screen.ClickInput;
import dev.vibe.fabric.screen.ClickThemeDesign;
import dev.vibe.fabric.screen.ClickView;
import dev.vibe.fabric.screen.Glass;
import dev.vibe.fabric.screen.HudEditor;
import dev.vibe.fabric.screen.LegacyMenuFont;
import dev.vibe.fabric.screen.ModuleHint;
import dev.vibe.fabric.screen.SettingWidget;
import dev.vibe.fabric.screen.SvgIconTextures;
import dev.vibe.fabric.screen.ToolScreen;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Chat-style workspace for the Codex ClickGUI theme. */
final class CodexClickView implements ClickView {
    static final int SIDE = 0xff1d1e2d, MAIN = 0xff1e1e2e, CARD = 0xff222232;
    static final int EDGE = 0xff404152, DIVIDER = 0xff303141;
    static final int TEXT = 0xffced6f2, MUTED = 0xffabb3cf, QUIET = 0xff848ba6, ACCENT = 0xffcbd6fb;
    static final int INPUT = 0xff343545, HOVER = 0xff2a2b3c, SELECTED = 0xff37394d, USER_BUBBLE = 0xff272838;
    private static final int ROW = 15, LINE = 12, HISTORY_LIMIT = 40;
    private static final int MARGIN = 4, BAR_HEIGHT = 17, MIN_WIDTH = 296, MIN_HEIGHT = 164;
    static final LegacyMenuFont COPY = LegacyMenuFont.asset("codex/Inter-Regular.ttf", 7);
    static final LegacyMenuFont EMPHASIS = LegacyMenuFont.asset("codex/Inter-SemiBold.ttf", 7);
    private static final LegacyMenuFont BRAND = LegacyMenuFont.asset("codex/Inter-SemiBold.ttf", 10);
    private static final Placement PLACEMENT = new Placement();
    private static final String HELP = "Click a switch, pick a mode or drag a slider. Right-click a setting to edit it here. Try “set <setting> to <value>”, “toggle <setting>” or “enable”. For a range, use “<setting> min <value>” or “<setting> max <value>”.";

    private final ClickGui host;
    private final Modules modules = VibeFabric.MODULES;
    private final Set<String> expanded = new HashSet<>();
    private final Map<Module, Conversation> conversations = new HashMap<>();
    private final List<Block> blocks = new ArrayList<>();
    private final List<Module> history = new ArrayList<>(List.of(modules.clickGui));
    private int historyIndex;
    private Minecraft client;
    private Module selected = modules.clickGui, composerModule;
    private Input search, composer, filter;
    private Box frame, sidebar, feed, searchBox, inputBox, splitter, titleBar, grip, moduleSwitch, find;
    private boolean sidebarHidden, noMatches;
    private ChoiceMenu menu;
    private Slider slider;
    private SettingWidget.Drag graph;
    private final ModuleHint hint = new ModuleHint();
    private Drag drag;
    private int navScroll, navLimit, feedLimit;

    CodexClickView(ClickGui host) { this.host = host; }

    @Override public void init(Minecraft client) {
        this.client = client;
        menu = null;
        frame = window();
        int w = frame.w, h = frame.h;
        int sideWidth = sidebarHidden ? 0 : Math.clamp(PLACEMENT.sidebar > 0 ? PLACEMENT.sidebar : w / 4, 86, Math.max(86, Math.min(210, w - 160)));
        int mainX = frame.x + sideWidth;
        int mainWidth = w - sideWidth;
        int chatWidth = Math.min(444, mainWidth - 20 - Math.max(0, mainWidth - 306) / 2);
        int chatX = mainX + (w - sideWidth - chatWidth) / 2;
        titleBar = new Box(frame.x + 1, frame.y + 1, w - 2, BAR_HEIGHT);
        splitter = new Box(mainX - 2, titleBar.bottom(), 5, Math.max(0, h - BAR_HEIGHT - 2));
        grip = new Box(frame.right() - 10, frame.bottom() - 10, 10, 10);
        sidebar = new Box(frame.x + 4, frame.y + 73, Math.max(0, sideWidth - 8), Math.max(0, h - 96));
        int inputHeight = Math.clamp(h / 8, 35, 49);
        inputBox = new Box(chatX, frame.bottom() - inputHeight - 8, chatWidth, inputHeight);
        feed = new Box(chatX, frame.y + 42, chatWidth, Math.max(0, inputBox.y - frame.y - 48));
        searchBox = new Box(frame.x + 6, frame.y + 41, sideWidth - 12, 16);

        if (search == null) {
            search = new Input(client, "Find a module", "Find a module");
            search.setMaxLength(64);
            search.setResponder(value -> {
                navScroll = 0;
                host.refreshWorkspace();
                host.setFocused(search);
            });
        }
        if (!sidebarHidden) {
            addInput(search, searchBox, 15, search.getValue().isEmpty() ? 4 : 14);
            if (!search.getValue().isEmpty()) addButton("Clear search", "close",
                    new Box(searchBox.right() - 14, searchBox.y + 1, 13, 14), ButtonStyle.ICON, () -> search.setValue(""));
            buildSidebar();
        }
        int tx = frame.x + 3, ty = frame.y + 2;
        addButton(sidebarHidden ? "Show sidebar" : "Hide sidebar", "sidebar", new Box(tx, ty, 15, 15), ButtonStyle.ICON,
                () -> { sidebarHidden = !sidebarHidden; relayout(); });
        addButton("Back", "back", new Box(tx + 17, ty, 15, 15), ButtonStyle.ICON, () -> navigate(-1)).active = historyIndex > 0;
        addButton("Forward", "expand", new Box(tx + 33, ty, 15, 15), ButtonStyle.ICON, () -> navigate(1)).active = historyIndex + 1 < history.size();
        addButton("Themes", "", new Box(tx + 53, ty, 36, 15), ButtonStyle.MENU, host::showThemes);
        addButton("HUD Editor", "", new Box(tx + 90, ty, 48, 15), ButtonStyle.MENU, () -> client.gui.setScreen(HudEditor.create(host)));
        addButton("Tools", "", new Box(tx + 139, ty, 29, 15), ButtonStyle.MENU, () -> client.gui.setScreen(new ToolScreen.Index(host)));
        addButton("Help", "", new Box(tx + 169, ty, 26, 15), ButtonStyle.MENU, () -> reply("help"));
        int actionX = frame.right() - 57;
        addButton(PLACEMENT.maximized ? "Restore" : "Maximize", PLACEMENT.maximized ? "restore" : "maximize",
                new Box(actionX + 18, frame.y + 2, 17, 15), ButtonStyle.ICON, this::toggleMaximize);
        addButton("×", "close", new Box(actionX + 36, frame.y + 2, 17, 15), ButtonStyle.ICON, host::onClose);
        Conversation chat = conversation();
        if (composerModule != selected) {
            composer = new Input(client, "Message Vibex", "Change a setting or ask for help…");
            composer.setMaxLength(1024);
            composer.setValue(chat.draft);
            composer.setResponder(value -> chat.draft = value);
            composerModule = selected;
        }
        addInput(composer, new Box(inputBox.x, inputBox.y + 2, inputBox.w, inputHeight - 20), 8, 8);
        addButton("Settings", "settings", new Box(inputBox.x + 4, inputBox.bottom() - 18, 54, 15), ButtonStyle.LINK,
                () -> { filter = null; showSettings(); host.refreshWorkspace(); });
        addButton("Send", "send", new Box(inputBox.right() - 19, inputBox.bottom() - 18, 14, 14), ButtonStyle.SEND, this::send);
        int right = frame.right() - 9;
        moduleSwitch = null;
        if (selected.enabled() != null || selected.alwaysEnabled()) {
            moduleSwitch = new Box(right - 58, frame.y + 21, 58, 16);
            right -= 62;
        }
        if (host.hasEditor(selected)) {
            Module module = selected;
            addButton("Open", "open", new Box(right - 16, frame.y + 21, 16, 16), ButtonStyle.ICON, () -> host.openModule(module));
            right -= 18;
        }
        find = new Box(right - 16, frame.y + 21, 16, 16);
        if (filter != null) addInput(filter, new Box(mainX + 6, find.y, find.x - mainX - 6, 16), 14, 2);
        buildFeed();
    }

    private void showSettings() {
        Conversation chat = conversation();
        chat.scroll = 0;
        chat.followReply = false;
        chat.collapsed = false;
    }

    private void findSetting(boolean open) {
        if (open && filter == null) {
            filter = new Input(client, "Find setting", "Find setting");
            filter.setMaxLength(64);
            filter.setResponder(value -> { showSettings(); buildFeed(); });
            showSettings();
        } else if (!open) filter = null;
        host.refreshWorkspace();
        host.setFocused(filter);
    }

    private Box window() {
        int maxW = host.width - MARGIN * 2, maxH = host.height - MARGIN * 2;
        if (PLACEMENT.maximized) return new Box(MARGIN, MARGIN, maxW, maxH);
        int w = Math.min(maxW, PLACEMENT.w > 0 ? PLACEMENT.w : Math.min(690, host.width - 24));
        int h = Math.min(maxH, PLACEMENT.h > 0 ? PLACEMENT.h : Math.min(470, host.height - 20));
        int x = PLACEMENT.x < 0 ? (host.width - w) / 2 : Math.clamp(PLACEMENT.x, MARGIN, host.width - MARGIN - w);
        int y = PLACEMENT.y < 0 ? (host.height - h) / 2 : Math.clamp(PLACEMENT.y, MARGIN, host.height - MARGIN - h);
        return new Box(x, y, w, h);
    }

    private void toggleMaximize() {
        PLACEMENT.maximized = !PLACEMENT.maximized;
        relayout();
    }

    private void relayout() {
        boolean atEnd = !conversation().messages.isEmpty() && conversation().scroll == feedLimit;
        var focused = host.getFocused();
        host.refreshWorkspace();
        if (focused == search && !sidebarHidden || focused == composer || focused == filter) host.setFocused(focused);
        if (atEnd && !conversation().followReply) conversation().scroll = feedLimit;
    }

    @Override public void background(GuiGraphicsExtractor g) {
        g.fill(0, 0, host.width, host.height, client.level == null ? 0xff10111d : 0xb710111d);
    }

    @Override public boolean press(MouseButtonEvent event, boolean twice) {
        double x = event.x(), y = event.y();
        if (menu != null) {
            String choice = menu.choiceAt(x, y);
            if (choice != null && event.isLeftMouse()) choose(choice);
            else if (choice != null && event.buttonInfo().isMiddleMouse()) host.captureKey(menu.option, choice);
            else menu = null;
            return true;
        }
        if (event.buttonInfo().isMiddleMouse()) return bindSetting(x, y);
        if (!event.isLeftMouse()) return event.buttonInfo().isRightMouse() && clickSetting(x, y, true);
        if (find.has(x, y)) {
            findSetting(filter == null);
            return true;
        }
        if (moduleSwitch != null && moduleSwitch.has(x, y)) {
            if (!selected.alwaysEnabled()) {
                selected.enabled().adjust(1);
                changed();
            }
            return true;
        }
        DragMode mode;
        if (!sidebarHidden && splitter.has(x, y)) mode = DragMode.SIDEBAR;
        else if (!PLACEMENT.maximized && grip.has(x, y)) mode = DragMode.RESIZE;
        else if (titleBar.has(x, y)) {
            if (twice) {
                toggleMaximize();
                return true;
            }
            if (PLACEMENT.maximized) return false;
            mode = DragMode.MOVE;
        } else return clickSetting(x, y, false);
        drag = new Drag(mode, frame, splitter.x + 2 - frame.x, x, y);
        return true;
    }

    @Override public boolean drag(MouseButtonEvent event) {
        if (graph != null) {
            graph.move(event.x(), event.y());
            return true;
        }
        if (slider != null) {
            slider.move(event.x());
            return true;
        }
        if (drag == null) return false;
        Box origin = drag.bounds;
        int dx = (int)Math.round(event.x() - drag.x), dy = (int)Math.round(event.y() - drag.y);
        switch (drag.mode) {
            case MOVE -> {
                PLACEMENT.x = Math.clamp(origin.x + dx, MARGIN, host.width - MARGIN - origin.w);
                PLACEMENT.y = Math.clamp(origin.y + dy, MARGIN, host.height - MARGIN - origin.h);
            }
            case RESIZE -> {
                int maxW = host.width - origin.x - MARGIN, maxH = host.height - origin.y - MARGIN;
                PLACEMENT.x = origin.x;
                PLACEMENT.y = origin.y;
                PLACEMENT.w = Math.clamp(origin.w + dx, Math.min(MIN_WIDTH, maxW), maxW);
                PLACEMENT.h = Math.clamp(origin.h + dy, Math.min(MIN_HEIGHT, maxH), maxH);
            }
            case SIDEBAR -> PLACEMENT.sidebar = Math.clamp(drag.sideWidth + dx, 86, Math.max(86, Math.min(210, origin.w - 160)));
        }
        relayout();
        return true;
    }

    @Override public boolean release(MouseButtonEvent event) {
        if (graph != null && event.isLeftMouse()) {
            graph = null;
            changed();
            return true;
        }
        if (slider != null && event.isLeftMouse()) {
            slider = null;
            changed();
            return true;
        }
        if (drag == null || !event.isLeftMouse()) return false;
        drag = null;
        return true;
    }

    private void addInput(Input box, Box area, int left, int right) {
        box.setRectangle(Math.max(1, area.w - left - right), area.h, area.x + left, area.y);
        host.addWorkspaceWidget(box);
    }

    private void buildSidebar() {
        String query = ModuleNames.compact(search.getValue());
        List<NavRow> rows = new ArrayList<>();
        for (String category : Modules.CATEGORIES) {
            var matches = modules.all.stream().filter(module -> module.category().equals(category))
                    .filter(module -> ModuleNames.compact(module.name()).contains(query)
                            || ModuleNames.compact(module.legacyName()).contains(query)
                            || ModuleNames.compact(category).contains(query)
                            || module.aliases().stream().anyMatch(alias -> ModuleNames.compact(alias).contains(query)));
            if (modules.moduleSorting.value().equals("Alphabetic"))
                matches = matches.sorted(Comparator.comparing(Module::name, String.CASE_INSENSITIVE_ORDER));
            var entries = matches.toList();
            if (entries.isEmpty()) continue;
            boolean open = !query.isEmpty() || expanded.contains(category);
            rows.add(new NavRow(category, java.util.Objects.requireNonNullElse(ClickThemeDesign.symbol(category), "category"), open ? "collapse" : "expand", false,
                    !open && selected != null && selected.category().equals(category), () -> {
                if (!query.isEmpty()) {
                    expanded.add(category);
                    search.setValue("");
                } else {
                    if (!expanded.remove(category)) expanded.add(category);
                    host.refreshWorkspace();
                }
            }));
            if (open) for (Module module : entries)
                rows.add(new NavRow(module.name(), "conversation", "", true, module == selected, () -> select(module)));
        }
        noMatches = rows.isEmpty();
        navLimit = Math.max(0, rows.size() * ROW - sidebar.h);
        navScroll = Math.clamp(navScroll, 0, navLimit);
        for (int i = 0; i < rows.size(); i++) {
            int y = sidebar.y + i * ROW - navScroll;
            if (y + ROW <= sidebar.y || y >= sidebar.bottom()) continue;
            NavRow row = rows.get(i);
            host.addWorkspaceWidget(new Button(row.label, row.icon, new Box(sidebar.x, y, sidebar.w - 4, ROW - 1),
                    row.selected, row.action, sidebar, row.disclosure, row.indent ? ButtonStyle.MODULE : ButtonStyle.LINK));
        }
    }

    private void select(Module module) {
        if (module == selected) return;
        filter = null;
        history.subList(historyIndex + 1, history.size()).clear();
        history.add(module);
        if (history.size() > HISTORY_LIMIT) history.removeFirst();
        historyIndex = history.size() - 1;
        selected = module;
        host.refreshWorkspace();
    }

    private void navigate(int direction) {
        filter = null;
        historyIndex = Math.clamp(historyIndex + direction, 0, history.size() - 1);
        selected = history.get(historyIndex);
        if (search.getValue().isEmpty()) host.refreshWorkspace();
        else search.setValue("");
    }

    private Conversation conversation() { return conversations.computeIfAbsent(selected, ignored -> new Conversation()); }

    private List<Option> visibleOptions() { return selected.options().stream().filter(option -> option.visible() && option.widget() == null && !drawn(option)).toList(); }
    /** Text that only a graph edits. */
    private static boolean drawn(Option option) { return option.text() && option.parent() != null; }

    private void buildFeed() {
        blocks.clear();
        int y = 3;
        if (!selected.description().isBlank()) y = addBlock(y, selected.description(), Kind.REPLY, 0);
        String query = filter == null ? "" : ModuleNames.compact(filter.getValue());
        // A search also finds what is folded away.
        List<Option> options = query.isEmpty() ? selected.options().stream().filter(option -> option.shown() && !drawn(option)).toList() : visibleOptions();
        if (!query.isEmpty()) options = options.stream()
                .filter(o -> ModuleNames.compact(o.label()).contains(query)
                        || o.choices().stream().anyMatch(c -> ModuleNames.compact(c).contains(query))).toList();
        if (options.isEmpty()) y = addBlock(y, query.isEmpty() ? "No configurable settings." : "No matching settings.", Kind.REPLY, 0);
        else {
            y += 3;
            blocks.add(new Block(new Box(feed.x, y, feed.w, 21), List.of(settingCount(options)),
                    Kind.HEADING, 0, 0, null));
            y += 21;
            if (!conversation().collapsed) for (Option option : options) {
                if (option.widget() != null) {
                    int height = option.widget().height() + 4;
                    blocks.add(new Block(new Box(feed.x, y, feed.w, height), List.of(), Kind.SETTING, 8, 0, new Row(option, feed.w)));
                    y += height;
                    continue;
                }
                Row row = new Row(option, feed.w);
                List<String> lines = wrap((dev.vibe.language.LanguageManager.translate(option.label()) + " " + SettingKeys.tag(option, null)).strip(), row.labelWidth());
                int height = Math.max(20, lines.size() * LINE + 6);
                blocks.add(new Block(new Box(feed.x, y, feed.w, height), lines, Kind.SETTING, 8, 0, row));
                y += height;
            }
            y += 6;
        }
        for (Exchange exchange : conversation().messages) {
            y = addBlock(y + 9, exchange.prompt, Kind.USER, 0);
            y = addBlock(y + 4, "Vibex", Kind.AUTHOR, 0);
            y = addBlock(y, exchange.reply, Kind.REPLY, exchange.started);
        }
        feedLimit = Math.max(0, y - feed.h);
        conversation().scroll = Math.clamp(conversation().scroll, 0, feedLimit);
    }

    private static String settingCount(List<Option> options) {
        long count = options.stream().filter(option -> option.widget() == null).count();
        return count + (count == 1 ? " setting" : " settings");
    }

    private SettingWidget.Frame graphFrame(Block block) {
        return new SettingWidget.Frame(feed.x + 6, feed.y + block.bounds.y - conversation().scroll + 2, block.bounds.w - 12, block.bounds.h - 3);
    }

    private int addBlock(int y, String text, Kind kind, long started) {
        int max = kind == Kind.USER ? feed.w * 4 / 5 : feed.w;
        int pad = kind == Kind.USER ? 8 : kind == Kind.AUTHOR ? 14 : 1;
        List<String> lines = wrap(text, Math.max(1, max - 2 * pad));
        int w = kind == Kind.USER ? Math.min(max, 2 * pad + (int)Math.ceil(lines.stream().mapToDouble(COPY::width).max().orElse(0))) : max;
        int h = lines.size() * LINE + (kind == Kind.USER ? 8 : 2);
        int x = kind == Kind.USER ? feed.right() - w : feed.x;
        blocks.add(new Block(new Box(x, y, Math.max(1, w), h), lines, kind, pad, started, null));
        return y + h + 4;
    }

    private static List<String> wrap(String text, int width) {
        var lines = new ArrayList<String>();
        for (String paragraph : text.split("\\R", -1)) {
            String rest = paragraph.strip();
            while (COPY.width(rest) > width && rest.codePointCount(0, rest.length()) > 1) {
                int end = rest.offsetByCodePoints(0, 1);
                for (int next = end; next < rest.length();) {
                    next = rest.offsetByCodePoints(next, 1);
                    if (COPY.width(rest.substring(0, next)) > width) break;
                    end = next;
                }
                int separator = rest.lastIndexOf(' ', end);
                if (separator > 0) end = separator;
                lines.add(rest.substring(0, end));
                rest = rest.substring(end).stripLeading();
            }
            lines.add(rest);
        }
        return lines;
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (menu != null) {
            if (event.isConfirmation()) choose(menu.current());
            else if (!menu.key(event)) menu = null;
            return true;
        }
        if (event.key() == InputConstants.KEY_F && event.hasControlDownWithQuirk()) {
            findSetting(true);
            return true;
        }
        if (event.key() == InputConstants.KEY_ESCAPE && filter != null) {
            findSetting(false);
            return true;
        }
        if (host.getFocused() != composer || !event.isConfirmation()) return false;
        send();
        return true;
    }

    private void send() {
        if (composer.getValue().isBlank()) return;
        String prompt = composer.getValue().strip();
        composer.setValue("");
        reply(prompt);
    }

    private void reply(String prompt) {
        Conversation chat = conversation();
        String reply = apply(prompt);
        chat.messages.add(new Exchange(prompt, reply, System.nanoTime()));
        if (chat.messages.size() > HISTORY_LIMIT) chat.messages.removeFirst();
        if (filter != null || selected == modules.clickGui) {
            filter = null;
            host.refreshWorkspace();
        }
        if (!modules.theme.value().equals("Codex")) return;
        buildFeed();
        chat.followReply = true;
        followReply(chat);
        host.setFocused(composer);
    }

    private String apply(String prompt) {
        String lower = prompt.toLowerCase(Locale.ROOT);
        if (lower.equals("help")) return HELP;
        if (lower.equals("settings") || lower.equals("show settings") || lower.equals("show me the settings")) {
            var options = visibleOptions();
            if (options.isEmpty()) return "No configurable settings.";
            return "Here are the current settings.\n" + String.join("\n", options.stream()
                    .map(option -> option.label() + ": " + preview(option.multi() ? option.value() : option.display())).toList());
        }
        if (Set.of("enable", "disable", "toggle", "on", "off").contains(lower)) {
            if (selected.enabled() == null) return selected.alwaysEnabled() ? "This module is always enabled." : "This module has no on/off switch.";
            boolean on = lower.equals("toggle") ? !selected.active() : lower.equals("enable") || lower.equals("on");
            selected.enabled().set(on ? "On" : "Off");
            VibeFabric.saveSettings();
            return selected.name() + (selected.active() ? " is enabled." : " is disabled.");
        }
        String command = prompt.replaceFirst("(?i)^(?:set|change|turn)\\s+", "");
        if (lower.startsWith("turn on ") || lower.startsWith("turn off ")) {
            int split = prompt.indexOf(' ', 5);
            command = prompt.substring(split + 1).strip() + " " + lower.substring(5, split);
        } else if (lower.startsWith("enable ") || lower.startsWith("disable ") || lower.startsWith("toggle ")) {
            int split = prompt.indexOf(' ');
            String verb = lower.substring(0, split);
            command = prompt.substring(split + 1).strip() + (verb.equals("enable") ? " on" : verb.equals("disable") ? " off" : " toggle");
        }
        List<Option> options = visibleOptions();
        for (Option option : options.stream().sorted(Comparator.comparingInt((Option option) -> option.label().length()).reversed()).toList()) {
            String label = option.label();
            if (!command.regionMatches(true, 0, label, 0, label.length())) continue;
            String suffix = command.substring(label.length());
            if (suffix.isEmpty() || Character.isWhitespace(suffix.charAt(0)) || suffix.startsWith("=")) {
                command = label + " " + suffix.stripLeading().replaceFirst("(?i)^(?:=\\s*|to\\s+)", "");
                break;
            }
        }
        var scope = new Module(selected.legacyName(), selected.category(), selected.description(), selected.enabled(), options, selected.alwaysEnabled());
        var result = FabricSettingCommands.apply(scope, command);
        if (result.changed()) VibeFabric.saveSettings();
        String reply = result.message().replaceAll("(?i)§[0-9A-FK-OR]", "");
        return preview(reply);
    }

    private static String preview(String text) { return text.length() <= 240 ? text : text.substring(0, 237) + "…"; }

    @Override public boolean menuOpen() { return menu != null; }

    @Override public void drawMenu(GuiGraphicsExtractor graphics) {
        if (menu != null) {
            graphics.nextStratum();
            menu.draw(graphics);
        }
        hint.draw(graphics, host.design().hint(), menu != null || slider != null || graph != null || drag != null);
    }

    private void changed() {
        VibeFabric.saveSettings();
        conversation().followReply = false;
        if (selected == modules.clickGui) host.refreshWorkspace();
        else buildFeed();
    }

    private void choose(String choice) {
        Option option = menu.option;
        option.toggle(choice);
        if (!option.multi() || !option.visible()) menu = null;
        changed();
    }

    private void prefill(Option option) {
        composer.setValue("set " + option.label() + (option.ranged() ? " min " : " to "));
        host.setFocused(composer);
    }

    private boolean clickSetting(double x, double y, boolean edit) {
        if (!feed.has(x, y)) return false;
        double rowY = y - feed.y + conversation().scroll;
        for (Block block : blocks) {
            if (!block.bounds.has(x, rowY)) continue;
            if (block.kind == Kind.HEADING && !edit) {
                conversation().collapsed = !conversation().collapsed;
                conversation().followReply = false;
                buildFeed();
                return true;
            }
            Row row = block.row;
            if (row == null) return false;
            Option option = row.option;
            Box control = row.control(feed.x, feed.y + block.bounds.y - conversation().scroll, block.bounds.h);
            host.setFocused(null);
            if (option.widget() != null) {
                var frame = graphFrame(block);
                if (edit || !frame.has(x, y)) return true;
                graph = option.widget().press(frame, x, y);
                if (graph != null) graph.move(x, y);
                return true;
            }
            if (option.action()) return host.captureKey(option, null);
            if (edit) prefill(option);
            else if (ClickGui.isSwitch(option) && !option.multi()) {
                option.adjust(1);
                changed();
            } else if (option.color()) host.openColorPicker(option, control.right(), control.bottom());
            else if (option.numeric() && x >= control.x - 3 && x <= row.trackEnd(control) + 3) {
                slider = new Slider(row, control, x);
                slider.move(x);
            } else if (row.segmented() && control.has(x, y)) {
                option.toggle(row.segmentAt(control, x));
                changed();
            } else if (!option.choices().isEmpty()) menu = new ChoiceMenu(option, control, frame);
            else prefill(option);
            return true;
        }
        return false;
    }

    private boolean bindSetting(double x, double y) {
        if (selected == null || !feed.has(x, y)) return false;
        double rowY = y - feed.y + conversation().scroll;
        for (Block block : blocks)
            if (block.kind == Kind.SETTING && block.bounds.has(x, rowY)) return host.captureKey(block.row.option, null);
        return false;
    }

    @Override public boolean scroll(double x, double y, double vertical) {
        if (vertical == 0) return false;
        if (menu != null) {
            menu.scroll(vertical);
            return true;
        }
        if (slider != null || graph != null) return true;
        int delta = (int)Math.signum(vertical) * 40;
        if (sidebar.has(x, y)) {
            navScroll = Math.clamp(navScroll - delta, 0, navLimit);
            var focused = host.getFocused();
            host.refreshWorkspace();
            if (focused == search) host.setFocused(search);
            else if (focused instanceof EditBox && selected != null) host.setFocused(composer);
            return true;
        }
        if (x < splitter.right() || x >= frame.right() || y < feed.y || y >= inputBox.y) return false;
        Conversation chat = conversation();
        chat.followReply = false;
        chat.scroll = Math.clamp(chat.scroll - delta, 0, feedLimit);
        return true;
    }

    @Override public void draw(GuiGraphicsExtractor graphics) {
        Glass.round(graphics, frame.x, frame.y, frame.w, frame.h, 4, EDGE);
        Glass.round(graphics, frame.x + 1, frame.y + 1, frame.w - 2, frame.h - 2, 3, SIDE);
        int divider = splitter.x + 2;
        boolean splitHovered = !sidebarHidden && (splitter.has(graphics.mouseX(), graphics.mouseY())
                || drag != null && drag.mode == DragMode.SIDEBAR);
        int panelX = Math.max(frame.x + 1, divider);
        Glass.round(graphics, panelX, titleBar.bottom(), frame.right() - panelX - 1, frame.bottom() - titleBar.bottom() - 1, 6, DIVIDER);
        Glass.round(graphics, panelX + 1, titleBar.bottom() + 1, frame.right() - panelX - 2, frame.bottom() - titleBar.bottom() - 2, 5, MAIN);
        if (splitHovered) graphics.fill(divider, titleBar.bottom() + 5, divider + 1, frame.bottom() - 5, ACCENT);
        if (!sidebarHidden) drawSidebar(graphics);
        if (!PLACEMENT.maximized) {
            boolean hot = grip.has(graphics.mouseX(), graphics.mouseY()) || drag != null && drag.mode == DragMode.RESIZE;
            icon(graphics, "resize", grip.x, grip.y, grip.w, hot ? ACCENT : QUIET);
        }

        int right = find.x - 2;
        int titleX = divider + 11;
        if (filter != null) {
            Glass.round(graphics, divider + 6, find.y, find.right() - divider - 6, 16, 5, HOVER);
            icon(graphics, "search", divider + 8, find.y + 3, 10, MUTED);
        } else {
            int categoryWidth = (int)Math.ceil(COPY.width(selected.category()));
            if (right - titleX > categoryWidth + 12 + EMPHASIS.width(selected.name())) {
                COPY.aligned(graphics, selected.category(), titleX, frame.y + 29, QUIET);
                titleX += categoryWidth + 12;
                icon(graphics, "expand", titleX - 10, frame.y + 25, 8, QUIET);
            }
            ClickThemeDesign.left(graphics, EMPHASIS, selected.name(), titleX, frame.y + 21, right - titleX, 16, TEXT);
        }
        if (find.has(graphics.mouseX(), graphics.mouseY())) Glass.round(graphics, find.x, find.y, find.w, find.h, 4, INPUT);
        icon(graphics, filter == null ? "search" : "close", find.x + 3, find.y + 3, 10, MUTED);
        if (moduleSwitch != null) {
            Box a = moduleSwitch;
            if (selected.alwaysEnabled()) EMPHASIS.centered(graphics, "Always enabled", a.x, a.y, a.w, a.h, MUTED);
            else {
                boolean hot = menu == null && a.has(graphics.mouseX(), graphics.mouseY());
                if (hot) Glass.round(graphics, a.x, a.y, a.w, a.h, 4, HOVER);
                COPY.centered(graphics, selected.active() ? "Enabled" : "Disabled", a.x, a.y, 35, a.h, selected.active() ? ACCENT : MUTED);
                CodexControls.toggle(graphics, a.right() - 21, a.y + 3, selected.active(), hot);
            }
        }
        Glass.round(graphics, inputBox.x, inputBox.y, inputBox.w, inputBox.h, 10, INPUT);
        Glass.roundOutline(graphics, inputBox.x, inputBox.y, inputBox.w, inputBox.h, 10, .5f, composer.isFocused() ? 0xff676c88 : EDGE);
        int available = inputBox.w - 88;
        String context = COPY.fit(selected.name(), available);
        COPY.aligned(graphics, context, inputBox.right() - 26 - COPY.width(context), inputBox.bottom() - 11, MUTED);
        drawFeed(graphics);
    }

    private void drawSidebar(GuiGraphicsExtractor graphics) {
        BRAND.aligned(graphics, "Vibex", frame.x + 9, frame.y + 29, TEXT);
        icon(graphics, "vibex", sidebar.right() - 16, frame.y + 23, 12, MUTED);
        Glass.round(graphics, searchBox.x, searchBox.y, searchBox.w, searchBox.h, 5, HOVER);
        if (search.isFocused()) Glass.roundOutline(graphics, searchBox.x, searchBox.y, searchBox.w, searchBox.h, 5, .5f, QUIET);
        icon(graphics, "search", searchBox.x + 3, searchBox.y + 3, 10, MUTED);
        EMPHASIS.aligned(graphics, search.getValue().isEmpty() ? "Categories" : "Results", sidebar.x + 5, sidebar.y - 7, QUIET);
        if (noMatches) COPY.aligned(graphics, "No modules found", sidebar.x + 5, sidebar.y + 8, MUTED);
        scrollbar(graphics, sidebar, navScroll, navLimit);
        String username = client.player == null ? client.getUser().getName() : client.player.getGameProfile().name();
        int profileY = frame.bottom() - 18;
        Glass.round(graphics, frame.x + 8, profileY, 11, 11, 6, 0xff247fb3);
        EMPHASIS.centered(graphics, username.isEmpty() ? "?" : username.substring(0, 1).toUpperCase(Locale.ROOT),
                frame.x + 8, profileY, 11, 11, 0xffe6f4ff);
        ClickThemeDesign.left(graphics, COPY, username, frame.x + 23, profileY, sidebar.w - 22, 11, MUTED);
    }

    private void drawFeed(GuiGraphicsExtractor graphics) {
        Conversation chat = conversation();
        if (chat.followReply) followReply(chat);
        int scroll = chat.scroll;
        graphics.enableScissor(feed.x, feed.y, feed.right(), feed.bottom());
        try {
            for (int i = 0; i < blocks.size(); i++) {
                Block block = blocks.get(i);
                Box a = block.bounds;
                int top = feed.y + a.y - scroll;
                if (top + a.h <= feed.y || top >= feed.bottom()) continue;
                boolean hot = menu == null && feed.has(graphics.mouseX(), graphics.mouseY())
                        && a.has(graphics.mouseX(), graphics.mouseY() - feed.y + scroll);
                if (block.kind == Kind.HEADING) {
                    Glass.round(graphics, a.x, top, a.w, a.h, 5, hot ? HOVER : USER_BUBBLE);
                    if (!chat.collapsed) graphics.fill(a.x, top + a.h - 5, a.right(), top + a.h, hot ? HOVER : USER_BUBBLE);
                    icon(graphics, "settings", a.x + 7, top + 5, 11, MUTED);
                    EMPHASIS.aligned(graphics, block.lines.getFirst(), a.x + 23, top + 10, TEXT);
                    icon(graphics, chat.collapsed ? "expand" : "collapse", a.right() - 17, top + 6, 9, MUTED);
                    continue;
                }
                if (block.kind == Kind.SETTING) {
                    boolean last = i + 1 == blocks.size() || blocks.get(i + 1).kind != Kind.SETTING;
                    int background = hot ? HOVER : CARD;
                    if (last) Glass.round(graphics, a.x, top, a.w, a.h, 5, background);
                    graphics.fill(a.x, top, a.right(), top + a.h - (last ? 5 : 0), background);
                    graphics.fill(a.x, top, a.right(), top + 1, DIVIDER);
                    if (block.row.option.widget() != null) {
                        block.row.option.widget().draw(graphics, graphFrame(block), SettingWidget.Look.of(COPY, TEXT, MUTED, ACCENT));
                        continue;
                    }
                    if (hot && slider == null) hint.over(block.row.option, a.x, top, a.w, a.h, false);
                    int cy = top + a.h / 2 - (block.lines.size() - 1) * LINE / 2;
                    for (String line : block.lines) {
                        COPY.aligned(graphics, line, a.x + block.pad, cy, TEXT);
                        cy += LINE;
                    }
                    block.row.draw(graphics, block.row.control(a.x, top, a.h), hot);
                    continue;
                }
                if (block.kind == Kind.USER)
                    Glass.round(graphics, a.x, top, a.w, a.h, 10, USER_BUBBLE);
                if (block.kind == Kind.AUTHOR) icon(graphics, "vibex", a.x + 1, top, 10, ACCENT);
                var face = block.kind == Kind.AUTHOR ? EMPHASIS : COPY;
                int color = block.kind == Kind.AUTHOR ? ACCENT : TEXT;
                int remaining = block.visibleCharacters();
                int y = top + (block.kind == Kind.USER ? 10 : 5);
                if (remaining == 0) COPY.aligned(graphics, "Typing…", a.x + block.pad, y, MUTED);
                else for (String line : block.lines) {
                    if (remaining <= 0) break;
                    int end = Math.min(line.length(), remaining);
                    if (end > 0 && Character.isHighSurrogate(line.charAt(end - 1))) end--;
                    face.aligned(graphics, line.substring(0, end), a.x + block.pad, y, color);
                    remaining -= line.length();
                    y += LINE;
                }
            }
        } finally { graphics.disableScissor(); }
        scrollbar(graphics, new Box(frame.right() - 6, feed.y, 2, feed.h), scroll, feedLimit);
    }

    private void followReply(Conversation chat) {
        Block reply = blocks.getLast();
        int remaining = reply.visibleCharacters();
        int rows = 0;
        for (String line : reply.lines) {
            rows++;
            remaining -= line.length();
            if (remaining < 0) break;
        }
        chat.followReply = remaining < 0;
        int bottom = reply.bounds.y + rows * LINE + 7;
        chat.scroll = chat.followReply ? Math.clamp(bottom - feed.h, 0, feedLimit) : feedLimit;
    }

    static void scrollbar(GuiGraphicsExtractor graphics, Box a, int scroll, int limit) {
        if (limit == 0 || a.h <= 0) return;
        int thumb = Math.min(a.h, Math.max(10, a.h * a.h / (limit + a.h)));
        int y = a.y + (a.h - thumb) * scroll / limit;
        Glass.round(graphics, a.right() - 2, y, 2, thumb, 1, 0xff535976);
    }

    static void icon(GuiGraphicsExtractor graphics, String name, int x, int y, int size, int tint) {
        SvgIconTextures.draw(graphics, "codex", name, x, y, size, tint);
    }

    private Button addButton(String label, String icon, Box a, ButtonStyle style, Runnable press) {
        var button = new Button(label, icon, a, false, press, null, "", style);
        if (style == ButtonStyle.ICON || style == ButtonStyle.SEND)
            button.setTooltip(Tooltip.create(Component.literal(label.equals("×") ? "Close" : label)));
        host.addWorkspaceWidget(button);
        return button;
    }

    private static final class Input extends ClickInput {
        Input(Minecraft client, String label, String hint) {
            super(client, label, hint, COPY, TEXT, QUIET, ACCENT);
        }
    }

    private static final class Button extends AbstractButton {
        private final Runnable press;
        private final boolean selected;
        private final Box clip;
        private final String icon, disclosure;
        private final ButtonStyle style;

        Button(String label, String icon, Box a, boolean selected, Runnable press, Box clip, String disclosure, ButtonStyle style) {
            super(a.x, a.y, a.w, a.h, Component.literal(label));
            this.icon = icon;
            this.selected = selected;
            this.press = press;
            this.clip = clip;
            this.disclosure = disclosure;
            this.style = style;
        }

        @Override public boolean isMouseOver(double x, double y) {
            return (clip == null || clip.has(x, y)) && super.isMouseOver(x, y);
        }

        @Override public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
            return isMouseOver(event.x(), event.y()) && super.mouseClicked(event, twice);
        }

        @Override public void onPress(InputWithModifiers input) { press.run(); }
        @Override protected void updateWidgetNarration(NarrationElementOutput output) { defaultButtonNarrationText(output); }

        @Override protected void extractContents(GuiGraphicsExtractor graphics) {
            if (clip != null) graphics.enableScissor(clip.x, clip.y, clip.right(), clip.bottom());
            try {
                boolean hot = active && (isHovered() || isFocused());
                int color = !active ? EDGE : selected || hot ? TEXT : style == ButtonStyle.MENU ? QUIET : MUTED;
                if (hot || selected || style == ButtonStyle.SEND) {
                    int background = style == ButtonStyle.SEND ? (hot ? 0xffe6ebff : ACCENT) : selected ? 0xff2a2d40 : HOVER;
                    Glass.round(graphics, getX(), getY(), width, height, style == ButtonStyle.SEND ? 7 : 4, background);
                }
                if (style == ButtonStyle.MENU) {
                    COPY.centered(graphics, getMessage().getString(), getX(), getY(), width, height, color);
                } else if (style == ButtonStyle.MODULE) {
                    ClickThemeDesign.left(graphics, COPY, getMessage().getString(), getX() + 17, getY(), width - 21, height, color);
                    if (selected) CodexClickView.icon(graphics, "conversation", getX() + 4, getY() + 3, 8, QUIET);
                } else if (style == ButtonStyle.LINK) {
                    SvgIconTextures.centered(graphics, "codex", icon, getX() + 9, getY() + height / 2f, 10,
                            ClickThemeDesign.symbolTint(icon, selected ? ACCENT : color));
                    if (!disclosure.isEmpty())
                        SvgIconTextures.centered(graphics, "codex", disclosure, getX() + width - 8, getY() + height / 2f, 8, QUIET);
                    ClickThemeDesign.left(graphics, selected ? EMPHASIS : COPY, getMessage().getString(),
                            getX() + 18, getY(), width - (disclosure.isEmpty() ? 21 : 31), height, color);
                } else {
                    SvgIconTextures.centered(graphics, "codex", icon, getX() + width / 2f, getY() + height / 2f,
                            11, style == ButtonStyle.SEND ? SIDE : color);
                }
            } finally { if (clip != null) graphics.disableScissor(); }
        }
    }

    private enum ButtonStyle { LINK, MODULE, ICON, MENU, SEND }
    private enum DragMode { MOVE, RESIZE, SIDEBAR }
    private enum Kind { AUTHOR, HEADING, REPLY, SETTING, USER }
    private record Drag(DragMode mode, Box bounds, int sideWidth, double x, double y) { }
    record Box(int x, int y, int w, int h) {
        int right() { return x + w; }
        int bottom() { return y + h; }
        boolean has(double px, double py) { return px >= x && px < right() && py >= y && py < bottom(); }
    }
    private record Block(Box bounds, List<String> lines, Kind kind, int pad, long started, Row row) {
        int visibleCharacters() {
            if (started == 0) return Integer.MAX_VALUE;
            long elapsed = (System.nanoTime() - started) / 1_000_000L;
            if (elapsed >= 1710) return Integer.MAX_VALUE;
            int count = lines.stream().mapToInt(String::length).sum();
            return (int)(Math.max(0, elapsed - 210) / 1500f * Math.max(125, count));
        }
    }
    private record NavRow(String label, String icon, String disclosure, boolean indent, boolean selected, Runnable action) { }
    private record Exchange(String prompt, String reply, long started) { }
    private static final class Placement {
        int x = -1, y = -1, w, h, sidebar;
        boolean maximized;
    }
    private static final class Conversation {
        final List<Exchange> messages = new ArrayList<>();
        String draft = "";
        int scroll;
        boolean followReply, collapsed;
    }
}
