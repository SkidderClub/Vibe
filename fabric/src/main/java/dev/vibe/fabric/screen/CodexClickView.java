package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.command.FabricSettingCommands;
import dev.vibe.fabric.mixin.EditBoxAccess;
import dev.vibe.fabric.module.ModuleNames;
import dev.vibe.fabric.module.Modules;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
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
final class CodexClickView {
    private static final int SIDE = 0xff1b1c28, MAIN = 0xff20212f, BAR = 0xff191a25;
    private static final int EDGE = 0xff414357, DIVIDER = 0xff303244;
    private static final int TEXT = 0xffe1e4f1, MUTED = 0xffb0b6cd, QUIET = 0xff8e96b4, ACCENT = 0xffbfcbfa;
    private static final int INPUT = 0xff272938, HOVER = 0xff2c3043, SELECTED = 0xff343b54, USER_BUBBLE = 0xff2d2e40;
    private static final int ROW = 14, LINE = 11, HISTORY_LIMIT = 40;
    private static final int MARGIN = 4, BAR_HEIGHT = 18, MIN_WIDTH = 296, MIN_HEIGHT = 164;
    private static final LegacyMenuFont COPY = LegacyMenuFont.asset("codex/Inter-Regular.ttf", 8);
    private static final LegacyMenuFont LABEL = LegacyMenuFont.asset("codex/Inter-Regular.ttf", 7);
    private static final LegacyMenuFont EMPHASIS = LegacyMenuFont.asset("codex/Inter-SemiBold.ttf", 8);
    private static final LegacyMenuFont BRAND = LegacyMenuFont.asset("codex/Inter-SemiBold.ttf", 10);
    private static final Placement PLACEMENT = new Placement();
    private static final String HELP = "Click a setting to start editing it. Try “set <setting> to <value>”, “toggle <setting>”, or “enable”. For a range, use “<setting> min <value>” or “<setting> max <value>”.";

    private final ClickGui host;
    private final Modules modules = VibeFabric.MODULES;
    private final Set<String> expanded = new HashSet<>();
    private final Map<Module, Conversation> conversations = new HashMap<>();
    private final List<Block> blocks = new ArrayList<>();
    private Minecraft client;
    private Module selected = modules.clickGui, composerModule;
    private Input search, composer;
    private Box frame, sidebar, feed, searchBox, inputBox, splitter, titleBar, grip;
    private Drag drag;
    private int navScroll, navLimit, feedLimit;

    CodexClickView(ClickGui host) { this.host = host; }

    void init(Minecraft client) {
        this.client = client;
        frame = window();
        int w = frame.w, h = frame.h;
        int sideWidth = Math.clamp(PLACEMENT.sidebar > 0 ? PLACEMENT.sidebar : w / 4, 86, Math.max(86, Math.min(210, w - 160)));
        int mainX = frame.x + sideWidth;
        int chatWidth = Math.min(514, Math.max(1, w - sideWidth - 30));
        int chatX = mainX + (w - sideWidth - chatWidth) / 2;
        titleBar = new Box(frame.x + 1, frame.y + 1, w - 2, BAR_HEIGHT);
        splitter = new Box(mainX - 2, titleBar.bottom(), 5, Math.max(0, h - BAR_HEIGHT - 2));
        grip = new Box(frame.right() - 10, frame.bottom() - 10, 10, 10);
        sidebar = new Box(frame.x + 5, frame.y + 78, sideWidth - 10, Math.max(0, h - 100));
        inputBox = new Box(chatX, frame.bottom() - 43, chatWidth, 34);
        feed = new Box(chatX, frame.y + 42, chatWidth, Math.max(0, inputBox.y - frame.y - 47));
        searchBox = new Box(frame.x + 8, frame.y + 24, sideWidth - 16, 14);

        if (search == null) {
            search = new Input(client, "Find a module", "Find a module");
            search.setMaxLength(64);
            search.setResponder(value -> {
                navScroll = 0;
                host.refreshCodex();
                host.setFocused(search);
            });
        }
        addInput(search, searchBox, 16, 4);
        addButton("HUD Editor", "hud", new Box(sidebar.x, frame.y + 41, sidebar.w, 13), ButtonStyle.LINK,
                () -> client.gui.setScreen(new HudEditor(host)));
        addButton("Tools", "tools", new Box(sidebar.x, frame.y + 54, sidebar.w, 13), ButtonStyle.LINK,
                () -> client.gui.setScreen(new ToolScreen.Index(host)));
        int actionX = frame.right() - 57;
        addButton("Themes", "themes", new Box(actionX, frame.y + 2, 17, 15), ButtonStyle.ICON, host::showThemes);
        addButton(PLACEMENT.maximized ? "Restore" : "Maximize", PLACEMENT.maximized ? "restore" : "maximize",
                new Box(actionX + 18, frame.y + 2, 17, 15), ButtonStyle.ICON, this::toggleMaximize);
        addButton("×", "close", new Box(actionX + 36, frame.y + 2, 17, 15), ButtonStyle.ICON, host::onClose);
        buildSidebar();

        if (selected == null) {
            blocks.clear();
            return;
        }
        Conversation chat = conversation();
        if (composerModule != selected) {
            composer = new Input(client, "Message Vibex", "Message Vibex…");
            composer.setMaxLength(1024);
            composer.setValue(chat.draft);
            composer.setResponder(value -> chat.draft = value);
            composerModule = selected;
        }
        addInput(composer, new Box(inputBox.x, inputBox.y + 2, inputBox.w, 16), 8, 8);
        addButton("Help", "help", new Box(inputBox.x + 5, inputBox.bottom() - 15, 13, 12), ButtonStyle.ICON,
                () -> reply("help"));
        addButton("Send", "send", new Box(inputBox.right() - 20, inputBox.bottom() - 16, 15, 13), ButtonStyle.SEND, this::send);
        if (host.hasEditor(selected)) {
            Module module = selected;
            addButton("Open", "open", new Box(frame.right() - 24, frame.y + 22, 16, 14), ButtonStyle.ICON, () -> host.openModule(module));
        }
        buildFeed();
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
        host.refreshCodex();
        if (focused == search || focused == composer) host.setFocused(focused);
        if (atEnd && !conversation().followReply) conversation().scroll = feedLimit;
    }

    boolean press(MouseButtonEvent event, boolean twice) {
        if (!event.isLeftMouse()) return false;
        double x = event.x(), y = event.y();
        DragMode mode;
        if (splitter.has(x, y)) mode = DragMode.SIDEBAR;
        else if (!PLACEMENT.maximized && grip.has(x, y)) mode = DragMode.RESIZE;
        else if (titleBar.has(x, y)) {
            if (twice) {
                toggleMaximize();
                return true;
            }
            if (PLACEMENT.maximized) return false;
            mode = DragMode.MOVE;
        } else return false;
        drag = new Drag(mode, frame, splitter.x + 2 - frame.x, x, y);
        return true;
    }

    boolean drag(MouseButtonEvent event) {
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

    boolean release(MouseButtonEvent event) {
        if (drag == null || !event.isLeftMouse()) return false;
        drag = null;
        return true;
    }

    private void addInput(Input box, Box area, int left, int right) {
        box.setRectangle(Math.max(1, area.w - left - right), area.h, area.x + left, area.y);
        host.addCodexWidget(box);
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
            rows.add(new NavRow(category, category.equals("SMP") ? "smp" : "category", open ? "collapse" : "expand", false,
                    !open && selected != null && selected.category().equals(category), () -> {
                if (!query.isEmpty()) {
                    expanded.add(category);
                    search.setValue("");
                } else {
                    if (!expanded.remove(category)) expanded.add(category);
                    host.refreshCodex();
                }
            }));
            if (open) for (Module module : entries)
                rows.add(new NavRow(module.name(), "conversation", "", true, module == selected, () -> select(module)));
        }
        navLimit = Math.max(0, rows.size() * ROW - sidebar.h);
        navScroll = Math.clamp(navScroll, 0, navLimit);
        for (int i = 0; i < rows.size(); i++) {
            int y = sidebar.y + i * ROW - navScroll;
            if (y + ROW <= sidebar.y || y >= sidebar.bottom()) continue;
            NavRow row = rows.get(i);
            int inset = row.indent ? 9 : 0;
            int x = sidebar.x + inset;
            host.addCodexWidget(new Button(row.label, row.icon, new Box(x, y, sidebar.w - inset - 4, ROW - 1),
                    row.selected, row.action, sidebar, row.disclosure, ButtonStyle.LINK));
        }
    }

    private void select(Module module) {
        selected = module;
        host.refreshCodex();
    }

    private Conversation conversation() { return conversations.computeIfAbsent(selected, ignored -> new Conversation()); }

    private List<Option> visibleOptions() { return selected.options().stream().filter(Option::visible).toList(); }

    private void buildFeed() {
        blocks.clear();
        int y = 0;
        y = addBlock(y, "Vibex", Kind.AUTHOR, 0, null);
        if (!selected.description().isBlank()) y = addBlock(y, selected.description(), Kind.REPLY, 0, null);
        if (selected.enabled() != null || selected.alwaysEnabled()) {
            String state = selected.alwaysEnabled() ? "Always enabled" : selected.active() ? "Enabled" : "Disabled";
            y = addBlock(y, state, Kind.STATUS, 0, selected.enabled());
        }
        List<Option> options = visibleOptions();
        if (options.isEmpty()) y = addBlock(y, "No configurable settings.", Kind.REPLY, 0, null);
        else {
            y = addBlock(y, "Current settings", Kind.HEADING, 0, null);
            for (Option option : options) {
                String value = option.multi() ? option.value().replace(",", ", ") : option.display();
                if (value.isBlank()) value = option.multi() ? "None selected" : "Empty";
                y = addSetting(y, option, preview(value));
            }
            y += 6;
        }
        for (Exchange exchange : conversation().messages) {
            y = addBlock(y + 9, exchange.prompt, Kind.USER, 0, null);
            y = addBlock(y + 4, "Vibex", Kind.AUTHOR, 0, null);
            y = addBlock(y, exchange.reply, Kind.REPLY, exchange.started, null);
        }
        feedLimit = Math.max(0, y - feed.h);
        conversation().scroll = Math.clamp(conversation().scroll, 0, feedLimit);
    }

    private int addBlock(int y, String text, Kind kind, long started, Option option) {
        int max = kind == Kind.USER ? feed.w * 4 / 5 : feed.w - 5;
        int pad = kind == Kind.USER ? 8 : kind == Kind.AUTHOR ? 14 : 2;
        int action = kind == Kind.STATUS ? 12 : 0;
        List<String> lines = wrap(text, Math.max(1, max - 2 * pad - action));
        int w = kind == Kind.USER ? Math.min(max, 2 * pad + (int)Math.ceil(lines.stream().mapToDouble(COPY::width).max().orElse(0))) : max;
        int h = lines.size() * LINE + (kind == Kind.USER ? 8 : 2);
        int x = kind == Kind.USER ? feed.right() - w - 5 : feed.x;
        blocks.add(new Block(new Box(x, y, Math.max(1, w), h), lines, List.of(), kind, pad, started, option));
        return y + h + 4;
    }

    private int addSetting(int y, Option option, String value) {
        int width = feed.w - 5;
        int split = settingDivider(width);
        List<String> label = wrap(option.label(), Math.max(1, split - 16));
        List<String> values = wrap(value, Math.max(1, width - split - 16));
        int height = Math.max(label.size(), values.size()) * LINE + 4;
        blocks.add(new Block(new Box(feed.x, y, width, height), label, values, Kind.SETTING, 8, 0, option));
        return y + height;
    }

    private static int settingDivider(int width) {
        return width * 52 / 100;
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

    boolean keyPressed(KeyEvent event) {
        if (selected == null || host.getFocused() != composer || !event.isConfirmation()) return false;
        send();
        return true;
    }

    private void send() {
        if (selected == null || composer.getValue().isBlank()) return;
        String prompt = composer.getValue().strip();
        composer.setValue("");
        reply(prompt);
    }

    private void reply(String prompt) {
        Conversation chat = conversation();
        String reply = apply(prompt);
        chat.messages.add(new Exchange(prompt, reply, System.nanoTime()));
        if (chat.messages.size() > HISTORY_LIMIT) chat.messages.removeFirst();
        buildFeed();
        chat.followReply = true;
        followReply(chat);
        host.setFocused(composer);
        if (!modules.theme.value().equals("Codex")) host.refreshCodex();
    }

    private String apply(String prompt) {
        String lower = prompt.toLowerCase(Locale.ROOT);
        if (lower.equals("help")) return HELP;
        if (lower.equals("settings") || lower.equals("show settings") || lower.equals("show me the settings")) {
            var options = visibleOptions();
            if (options.isEmpty()) return "No configurable settings.";
            return "Here are the current settings.\n" + String.join("\n", options.stream()
                    .map(option -> option.label() + " · " + preview(option.multi() ? option.value() : option.display())).toList());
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

    boolean clickSetting(double x, double y) {
        if (selected == null || !feed.has(x, y)) return false;
        double rowY = y - feed.y + conversation().scroll;
        for (Block block : blocks) {
            if (block.option == null || !block.bounds.has(x, rowY)) continue;
            composer.setValue(block.kind == Kind.STATUS ? "toggle" : "set " + block.option.label() + " to ");
            host.setFocused(composer);
            return true;
        }
        return false;
    }

    boolean scroll(double x, double y, double vertical) {
        if (vertical == 0) return false;
        int delta = (int)Math.signum(vertical) * 40;
        if (sidebar.has(x, y)) {
            navScroll = Math.clamp(navScroll - delta, 0, navLimit);
            var focused = host.getFocused();
            host.refreshCodex();
            if (focused == search) host.setFocused(search);
            else if (focused instanceof EditBox && selected != null) host.setFocused(composer);
            return true;
        }
        if (selected == null || !feed.has(x, y)) return false;
        Conversation chat = conversation();
        chat.followReply = false;
        chat.scroll = Math.clamp(chat.scroll - delta, 0, feedLimit);
        return true;
    }

    void draw(GuiGraphicsExtractor graphics) {
        Glass.round(graphics, frame.x, frame.y, frame.w, frame.h, 3, EDGE);
        Glass.round(graphics, frame.x + 1, frame.y + 1, frame.w - 2, frame.h - 2, 2, MAIN);
        int divider = splitter.x + 2;
        graphics.fill(frame.x + 1, titleBar.bottom(), divider, frame.bottom() - 1, SIDE);
        graphics.fill(titleBar.x + 1, titleBar.y + 1, titleBar.right() - 1, titleBar.bottom(), BAR);
        graphics.fill(frame.x + 1, titleBar.bottom(), frame.right() - 1, titleBar.bottom() + 1, DIVIDER);
        boolean splitHovered = splitter.has(graphics.mouseX(), graphics.mouseY()) || drag != null && drag.mode == DragMode.SIDEBAR;
        graphics.fill(divider, titleBar.bottom() + 1, divider + 1, frame.bottom() - 1, splitHovered ? ACCENT : DIVIDER);
        icon(graphics, "vibex", frame.x + 7, frame.y + 4, 12, ACCENT);
        BRAND.aligned(graphics, "Vibex", frame.x + 23, frame.y + 10, TEXT);
        EMPHASIS.draw(graphics, "Categories", sidebar.x + 4, sidebar.y - 9, MUTED);
        field(graphics, searchBox, search.isFocused(), 2);
        icon(graphics, "search", searchBox.x + 4, searchBox.y + 2, 10, MUTED);
        scrollbar(graphics, sidebar, navScroll, navLimit);
        String username = client.player == null ? client.getUser().getName() : client.player.getGameProfile().name();
        int profileY = frame.bottom() - 18;
        graphics.fill(sidebar.x + 2, profileY - 5, sidebar.right() - 2, profileY - 4, DIVIDER);
        Glass.round(graphics, frame.x + 8, profileY, 12, 12, 6, SELECTED);
        EMPHASIS.centered(graphics, username.isEmpty() ? "?" : username.substring(0, 1).toUpperCase(Locale.ROOT),
                frame.x + 8, profileY, 12, 12, ACCENT);
        ClickThemeDesign.left(graphics, COPY, username, frame.x + 25, profileY, sidebar.w - 22, 12, MUTED);
        if (!PLACEMENT.maximized) {
            boolean hot = grip.has(graphics.mouseX(), graphics.mouseY()) || drag != null && drag.mode == DragMode.RESIZE;
            icon(graphics, "resize", grip.x, grip.y, grip.w, hot ? ACCENT : QUIET);
        }
        graphics.fill(divider + 1, frame.y + 37, frame.right() - 7, frame.y + 38, DIVIDER);
        int headerWidth = Math.min(feed.w, frame.right() - feed.x - (host.hasEditor(selected) ? 28 : 10));
        LABEL.aligned(graphics, selected.category(), feed.x + 2, frame.y + 28, QUIET);
        int titleX = feed.x + 13 + (int)Math.ceil(LABEL.width(selected.category()));
        icon(graphics, "expand", titleX - 9, frame.y + 25, 7, QUIET);
        ClickThemeDesign.left(graphics, EMPHASIS, selected.name(), titleX, frame.y + 21, feed.x + headerWidth - titleX, 14, TEXT);
        field(graphics, inputBox, composer.isFocused(), 3);
        drawFeed(graphics);
    }

    private void drawFeed(GuiGraphicsExtractor graphics) {
        Conversation chat = conversation();
        if (chat.followReply) followReply(chat);
        int scroll = chat.scroll;
        graphics.enableScissor(feed.x, feed.y, feed.right(), feed.bottom());
        try {
            for (Block block : blocks) {
                Box a = block.bounds;
                int top = feed.y + a.y - scroll;
                if (top + a.h <= feed.y || top >= feed.bottom()) continue;
                boolean hot = block.option != null && feed.has(graphics.mouseX(), graphics.mouseY())
                        && a.has(graphics.mouseX(), graphics.mouseY() - feed.y + scroll);
                if (block.kind == Kind.SETTING) {
                    drawSetting(graphics, block, top, hot);
                    continue;
                }
                if (block.kind == Kind.USER || hot)
                    Glass.round(graphics, a.x, top, a.w, a.h, 3, hot ? HOVER : USER_BUBBLE);
                if (block.kind == Kind.AUTHOR) icon(graphics, "vibex", a.x + 1, top, 10, ACCENT);
                if (hot) icon(graphics, "edit", a.right() - 14, top + (a.h - 11) / 2, 11, ACCENT);
                var face = block.kind == Kind.AUTHOR || block.kind == Kind.HEADING ? EMPHASIS : COPY;
                int color = switch (block.kind) {
                    case AUTHOR -> ACCENT;
                    case STATUS -> hot ? ACCENT : MUTED;
                    default -> TEXT;
                };
                int remaining = block.visibleCharacters();
                int y = top + (block.kind == Kind.USER ? 6 : 1);
                if (remaining == 0) COPY.draw(graphics, "Typing…", a.x + block.pad, y, MUTED);
                else for (String line : block.lines) {
                    if (remaining <= 0) break;
                    int end = Math.min(line.length(), remaining);
                    if (end > 0 && Character.isHighSurrogate(line.charAt(end - 1))) end--;
                    face.draw(graphics, line.substring(0, end), a.x + block.pad, y, color);
                    remaining -= line.length();
                    y += LINE;
                }
            }
        } finally { graphics.disableScissor(); }
        scrollbar(graphics, feed, scroll, feedLimit);
    }

    private static void drawSetting(GuiGraphicsExtractor graphics, Block block, int top, boolean hot) {
        Box a = block.bounds;
        graphics.fill(a.x, top, a.right(), top + a.h, hot ? HOVER : INPUT);
        graphics.fill(a.x, top + a.h - 1, a.right(), top + a.h, DIVIDER);
        int y = top + 4;
        for (String line : block.lines) {
            COPY.draw(graphics, line, a.x + block.pad, y, TEXT);
            y += LINE;
        }
        y = top + 4;
        for (String value : block.values) {
            COPY.draw(graphics, value, a.x + settingDivider(a.w), y, MUTED);
            y += LINE;
        }
        if (hot) icon(graphics, "edit", a.right() - 14, top + (a.h - 10) / 2, 10, ACCENT);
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

    private static void field(GuiGraphicsExtractor graphics, Box a, boolean focused, int radius) {
        Glass.round(graphics, a.x, a.y, a.w, a.h, radius, focused ? 0xff535c8a : DIVIDER);
        Glass.round(graphics, a.x + 1, a.y + 1, a.w - 2, a.h - 2, radius - 1, INPUT);
    }

    private static void scrollbar(GuiGraphicsExtractor graphics, Box a, int scroll, int limit) {
        if (limit == 0 || a.h <= 0) return;
        int thumb = Math.min(a.h, Math.max(10, a.h * a.h / (limit + a.h)));
        int y = a.y + (a.h - thumb) * scroll / limit;
        Glass.round(graphics, a.right() - 2, y, 2, thumb, 1, 0xff535976);
    }

    private static void icon(GuiGraphicsExtractor graphics, String name, int x, int y, int size, int tint) {
        SvgIconTextures.draw(graphics, "codex", name, x, y, size, tint);
    }

    private void addButton(String label, String icon, Box a, ButtonStyle style, Runnable press) {
        var button = new Button(label, icon, a, false, press, null, "", style);
        if (style != ButtonStyle.LINK) button.setTooltip(Tooltip.create(Component.literal(label.equals("×") ? "Close" : label)));
        host.addCodexWidget(button);
    }

    private static final class Input extends EditBox {
        private final String hint;

        Input(Minecraft client, String label, String hint) {
            super(client.font, Component.literal(label));
            this.hint = hint;
            setBordered(false);
        }

        @Override public void extractWidgetRenderState(GuiGraphicsExtractor graphics) {
            String value = getValue();
            int cursor = getCursorPosition();
            float caret = COPY.width(value.substring(0, cursor));
            float left = getX() - offset(caret);
            int middle = getY() + getHeight() / 2;
            graphics.enableScissor(getX(), getY(), getX() + getWidth(), getY() + getHeight());
            try {
                int anchor = ((EditBoxAccess)(Object)this).vibe$highlight();
                if (isFocused() && anchor != cursor) {
                    float edge = left + COPY.width(value.substring(0, anchor));
                    graphics.fill((int)Math.min(edge, left + caret), middle - 5,
                            (int)Math.ceil(Math.max(edge, left + caret)), middle + 5, 0xff404e7b);
                }
                COPY.aligned(graphics, value.isEmpty() ? hint : value, left, middle, value.isEmpty() ? QUIET : TEXT);
                if (isFocused() && System.currentTimeMillis() / 500 % 2 == 0) {
                    int x = Math.round(left + caret);
                    graphics.fill(x, middle - 5, x + 1, middle + 5, ACCENT);
                }
            } finally { graphics.disableScissor(); }
        }

        private float offset(float caret) { return Math.max(0, caret - getWidth() + 2); }

        private int indexAt(double x) {
            String value = getValue();
            double target = x - getX() + offset(COPY.width(value.substring(0, getCursorPosition())));
            int low = 0, high = value.codePointCount(0, value.length());
            while (low < high) {
                int middle = (low + high) / 2;
                int start = value.offsetByCodePoints(0, middle);
                int end = value.offsetByCodePoints(start, 1);
                float split = (COPY.width(value.substring(0, start)) + COPY.width(value.substring(0, end))) / 2;
                if (target < split) high = middle;
                else low = middle + 1;
            }
            return value.offsetByCodePoints(0, low);
        }

        @Override public void onClick(MouseButtonEvent event, boolean twice) {
            int index = indexAt(event.x());
            moveCursorTo(index, event.hasShiftDown());
            if (twice) {
                String value = getValue();
                int start = index, end = index;
                while (start > 0 && !Character.isWhitespace(value.charAt(start - 1))) start--;
                while (end < value.length() && !Character.isWhitespace(value.charAt(end))) end++;
                moveCursorTo(start, false);
                moveCursorTo(end, true);
            }
        }

        @Override protected void onDrag(MouseButtonEvent event, double dx, double dy) {
            moveCursorTo(indexAt(event.x()), true);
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
                boolean hot = isHovered() || isFocused();
                int color = selected || hot ? TEXT : MUTED;
                if (hot || selected || style == ButtonStyle.SEND) {
                    int background = style == ButtonStyle.SEND ? (hot ? 0xffd0d8ff : ACCENT) : selected ? SELECTED : HOVER;
                    Glass.round(graphics, getX(), getY(), width, height, 2, background);
                }
                if (style == ButtonStyle.LINK) {
                    icon(graphics, icon, getX() + 4, getY() + (height - 10) / 2, 10, selected ? ACCENT : color);
                    if (!disclosure.isEmpty())
                        icon(graphics, disclosure, getX() + width - 12, getY() + (height - 8) / 2, 8, QUIET);
                    ClickThemeDesign.left(graphics, selected ? EMPHASIS : COPY, getMessage().getString(),
                            getX() + 18, getY(), width - (disclosure.isEmpty() ? 21 : 31), height, color);
                } else {
                    icon(graphics, icon, getX() + (width - 11) / 2, getY() + (height - 11) / 2,
                            11, style == ButtonStyle.SEND ? SIDE : color);
                }
            } finally { if (clip != null) graphics.disableScissor(); }
        }
    }

    private enum ButtonStyle { LINK, ICON, SEND }
    private enum DragMode { MOVE, RESIZE, SIDEBAR }
    private enum Kind { AUTHOR, HEADING, REPLY, SETTING, STATUS, USER }
    private record Drag(DragMode mode, Box bounds, int sideWidth, double x, double y) { }
    private record Box(int x, int y, int w, int h) {
        int right() { return x + w; }
        int bottom() { return y + h; }
        boolean has(double px, double py) { return px >= x && px < right() && py >= y && py < bottom(); }
    }
    private record Block(Box bounds, List<String> lines, List<String> values, Kind kind, int pad, long started, Option option) {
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
        boolean followReply;
    }
}
