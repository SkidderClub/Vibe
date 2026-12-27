package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.language.LanguageManager;
import dev.vibe.server.ServerJoinTracker;
import dev.vibe.ui.server.ServerAddressDisplay;
import dev.vibe.ui.server.ServerBrowserLayout;
import dev.vibe.ui.server.ServerOrder;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.multiplayer.ServerSelectionList;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.component.ResolvableProfile;

/** Legacy layout with 26.4 server storage, discovery, status and join actions. */
public final class VibeMultiplayer extends JoinMultiplayerScreen {
    private static final int GROUP_WIDTH = 84;
    private boolean minigames;
    private Glass.Control minigamesButton;

    private ServerBrowserLayout layout;
    private EditBox search;
    private Glass.Control accountButton;
    private Glass.Control viaButton;
    private ProtocolDropdown protocolDropdown;
    private final List<Button> footerButtons = new ArrayList<>();
    private List<ServerSelectionList.Entry> allEntries = List.of();
    private List<ServerSelectionList.Entry> filteredEntries = List.of();
    private String query = "";
    private int accountX, searchWidth;
    private ServerSelectionList.OnlineServerEntry candidate, dragged;
    private ServerData lastClicked;
    private List<ServerSelectionList.Entry> preview;
    private final IdentityHashMap<ServerData, Float> rowOffsets = new IdentityHashMap<>();
    private double pressX, pressY, dragOffset, dragY;
    private Identifier dragIcon;
    private long lastClick, lastFrame;
    private int protocolRefresh;

    public VibeMultiplayer(Screen parent) { super(parent); }

    @Override protected void init() {
        layout = new ServerBrowserLayout(width, height);
        footerButtons.clear();
        accountButton = null;
        viaButton = null;
        super.init();
        int buttonIndex = 0;
        var placements = layout.footerButtons();
        for (var child : List.copyOf(children())) {
            if (child instanceof StringWidget label) removeWidget(label);
            if (child instanceof Button button && buttonIndex < placements.length) {
                var position = placements[buttonIndex++];
                button.setMessage(Component.literal(position.label));
                footerButtons.add(button);
            }
        }
        search = new EditBox(font, layout.listX + 27, layout.listY - 30 + Glass.capTop(24), layout.listW - 44, 13, Component.literal("Search servers"));
        search.setBordered(false);
        search.setMaxLength(128);
        search.setValue(query);
        search.setResponder(value -> { query = value; endDrag(false); filter(); });
        addRenderableWidget(search);
        protocolDropdown = new ProtocolDropdown(minecraft, this::updateProtocol);
        viaButton = addRenderableWidget(new Glass.Control(MenuBackdrops.screenTheme(), 0, 0, 110, 24,
                protocolLabel(), false, () -> {
                    setFocused(null);
                    protocolDropdown.toggle(viaButton.getX(), viaButton.getY() + viaButton.getHeight(), width, height);
                }));
        accountButton = addRenderableWidget(new Glass.Control(MenuBackdrops.screenTheme(), 0, 0, 200, 27,
                "Alt Manager", false, () -> minecraft.gui.setScreen(new AccountsScreen(this)))
                .title(minecraft.getUser().getName()).detail("", 26));
        minigamesButton = addRenderableWidget(new GroupButton());
        applyLayout();
        boolean added = dev.vibe.fabric.miniblox.FabricMiniblox.ensureServer(getServers());
        if (MinigameServers.prepare(getServers()) | added) {
            serverSelectionList.updateOnlineServers(getServers());
        }
        allEntries = serverRows(serverSelectionList.children());
        filteredEntries = List.of();
        filter();
    }

    @Override protected void repositionElements() {
        layout = new ServerBrowserLayout(width, height);
        super.repositionElements();
        for (var widget : List.copyOf(children())) {
            if (widget instanceof Button button && button.getMessage().getString().equals("ViaFabricPlus")) {
                removeWidget(button);
            }
        }
        applyLayout();
    }

    private void applyLayout() {
        var placements = layout.footerButtons();
        for (int i = 0; i < footerButtons.size() && i < placements.length; i++) {
            var pos = placements[i];
            footerButtons.get(i).setRectangle(pos.w, 20, pos.x, pos.y);
        }
        if (serverSelectionList != null) {
            serverSelectionList.updateSizeAndPosition(layout.listW, layout.listH, layout.listX, layout.listY);
        }
        int accountWidth = layout.compact ? 128 : 200;
        accountX = layout.x + layout.w - accountWidth - 16;
        if (accountButton != null) {
            accountButton.setRectangle(accountWidth, 27, accountX, layout.y + 8);
        }
        searchWidth = layout.listW;
        if (viaButton != null) {
            int buttonWidth = Math.min(Math.max(110, font.width(viaButton.getMessage()) + 24), layout.listW / 2);
            int buttonX = accountX - buttonWidth - 8;
            int buttonY = layout.y + 9;
            if (buttonX < layout.x + 123) {
                searchWidth -= buttonWidth + 8;
                buttonX = layout.listX + searchWidth + 8;
                buttonY = layout.listY - 30;
            }
            viaButton.setRectangle(buttonWidth, 24, buttonX, buttonY);
        }
        if (minigamesButton != null) {
            searchWidth -= GROUP_WIDTH + 8;
            minigamesButton.setRectangle(GROUP_WIDTH, 24, layout.listX + searchWidth + 8, layout.listY - 30);
        }
        if (search != null) {
            search.setRectangle(Math.max(1, searchWidth - 44), 13, layout.listX + 27, layout.listY - 30 + Glass.capTop(24));
        }
    }

    private boolean filtering() { return minigames || !query.isBlank(); }

    private final class GroupButton extends Glass.Control {
        GroupButton() {
            super(MenuBackdrops.screenTheme(), 0, 0, GROUP_WIDTH, 24, "Minigames", false, () -> {
                minigames = !minigames;
                endDrag(false);
                filter();
                serverSelectionList.setScrollAmount(0);
            });
        }

        @Override protected void extractContents(GuiGraphicsExtractor graphics) {
            super.extractContents(graphics);
            if (minigames) Glass.round(graphics, getX() + 10, getY() + height - 4, width - 20, 2, 1, MenuBackdrops.accent());
        }
    }

    private String protocolLabel() {
        String selection = ViaFabricProtocols.selectedName();
        return "Protocol " + (selection.isBlank() ? net.minecraft.SharedConstants.getCurrentVersion().id() : selection);
    }

    private void updateProtocol() {
        viaButton.setMessage(Component.literal(protocolLabel()));
        applyLayout();
        VibeFabric.saveSettings();
    }

    private void filter() {
        if (serverSelectionList == null) return;
        String term = query.strip().toLowerCase(Locale.ROOT);
        if (!filtering()) filteredEntries = allEntries;
        else filteredEntries = allEntries.stream().filter(entry -> entry instanceof ServerSelectionList.OnlineServerEntry online
                && (!minigames || MinigameServers.contains(online.getServerData()))
                && (ServerAddressDisplay.mask(online.getServerData().name).toLowerCase(Locale.ROOT).contains(term)
                || (!minecraft.options.hideServerAddress && ServerAddressDisplay.mask(online.getServerData().ip).toLowerCase(Locale.ROOT).contains(term))))
                .toList();
        var chosen = serverSelectionList.getSelected();
        if (!serverSelectionList.children().equals(filteredEntries)) serverSelectionList.replaceEntries(filteredEntries);
        serverSelectionList.setSelected(chosen != null && filteredEntries.contains(chosen) ? chosen : null);
    }

    @Override public void tick() {
        super.tick();
        if (++protocolRefresh % 20 == 0 && viaButton != null) {
            String label = protocolLabel();
            if (!label.equals(viaButton.getMessage().getString())) {
                viaButton.setMessage(Component.literal(label));
                applyLayout();
            }
        }
        var current = serverSelectionList.children();
        if (dragged != null) {
            if (!current.equals(preview)) {
                var refreshed = serverRows(current);
                if (refreshed.contains(dragged)) {
                    if (!filtering()) allEntries = refreshed;
                    updateDrag();
                } else {
                    endDrag(false);
                    allEntries = refreshed;
                    filter();
                }
            }
            double scroll = serverSelectionList.scrollAmount();
            if (dragY < layout.listY + 16) serverSelectionList.setScrollAmount(scroll - 9);
            if (dragY > layout.listY + layout.listH - 16) serverSelectionList.setScrollAmount(scroll + 9);
            if (scroll != serverSelectionList.scrollAmount()) updateDrag();
            return;
        }
        if (!current.equals(filteredEntries)) {
            allEntries = serverRows(current);
            filter();
        }
    }

    private static List<ServerSelectionList.Entry> serverRows(List<ServerSelectionList.Entry> entries) {
        return entries.stream().filter(entry -> entry instanceof ServerSelectionList.OnlineServerEntry
                || entry instanceof ServerSelectionList.NetworkServerEntry).toList();
    }

    @Override public void removed() {
        endDrag(false);
        if (serverSelectionList != null && filtering()) serverSelectionList.replaceEntries(allEntries);
        super.removed();
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (protocolDropdown != null && protocolDropdown.open()) {
            if (viaButton.isMouseOver(event.x(), event.y())) { protocolDropdown.close(); return true; }
            if (protocolDropdown.click(event, doubleClick)) return true;
        }
        if (event.buttonInfo().isLeftMouse() && layout.inList((int)event.x(), (int)event.y())) {
            for (var entry : filteredEntries) {
                if (!(entry instanceof ServerSelectionList.OnlineServerEntry online)) continue;
                int y = rowY(online);
                if (event.x() < online.getX() || event.x() >= online.getX() + online.getWidth()
                        || event.y() < y || event.y() >= y + layout.row) continue;
                serverSelectionList.setSelected(online);
                setFocused(serverSelectionList);
                ServerData server = online.getServerData();
                long now = System.nanoTime();
                if (server == lastClicked && now - lastClick < 250_000_000L) {
                    candidate = null;
                    lastClicked = null;
                    join(server);
                } else {
                    candidate = online;
                    pressX = event.x();
                    pressY = event.y();
                    dragOffset = event.y() - y;
                    lastClicked = server;
                    lastClick = now;
                }
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (protocolDropdown != null && protocolDropdown.drag(event, dx, dy)) return true;
        if (event.buttonInfo().isLeftMouse() && candidate != null) {
            if (dragged == null && Math.abs(event.x() - pressX) + Math.abs(event.y() - pressY) >= 5) {
                dragged = candidate;
                dragIcon = null;
                lastClicked = null;
            }
            if (dragged != null) {
                dragY = event.y();
                updateDrag();
            }
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override public boolean mouseReleased(MouseButtonEvent event) {
        if (event.buttonInfo().isLeftMouse() && candidate != null) {
            endDrag(layout.inList((int)event.x(), (int)event.y()));
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (protocolDropdown != null && protocolDropdown.key(event)) return true;
        if (dragged != null && event.key() == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE) {
            endDrag(false);
            return true;
        }
        return super.keyPressed(event);
    }

    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        return protocolDropdown != null && protocolDropdown.scroll(dy) || super.mouseScrolled(x, y, dx, dy);
    }

    @Override public boolean charTyped(net.minecraft.client.input.CharacterEvent event) {
        return protocolDropdown != null && protocolDropdown.open() ? protocolDropdown.type(event) : super.charTyped(event);
    }

    @Override public boolean preeditUpdated(net.minecraft.client.input.PreeditEvent event) {
        return protocolDropdown != null && protocolDropdown.open() ? protocolDropdown.preedit(event) : super.preeditUpdated(event);
    }

    private void updateDrag() {
        List<ServerSelectionList.Entry> visible = filteredEntries.stream()
                .filter(row -> row != dragged && row instanceof ServerSelectionList.OnlineServerEntry).toList();
        var current = serverSelectionList.children();
        int top = current.isEmpty() ? layout.listY : current.getFirst().getY();
        int slot = Math.clamp((int)Math.round((dragY - dragOffset + layout.row / 2.0 - top) / layout.step), 0, visible.size());
        var ordered = new ArrayList<>(visible);
        ordered.add(slot, dragged);
        filteredEntries.stream().filter(row -> row instanceof ServerSelectionList.NetworkServerEntry).forEach(ordered::add);
        preview = ordered;
        reorderDisplayed(ordered);
    }

    private void endDrag(boolean commit) {
        candidate = null;
        if (dragged == null) return;
        var moved = dragged;
        dragged = null;
        if (commit && preview != null && !preview.equals(filteredEntries)) {
            var saved = getServers();
            var original = new ArrayList<ServerData>(saved.size());
            for (int i = 0; i < saved.size(); i++) original.add(saved.get(i));
            int slot = preview.indexOf(moved);
            var following = slot + 1 < preview.size() && preview.get(slot + 1) instanceof ServerSelectionList.OnlineServerEntry online
                    ? online.getServerData() : null;
            if (following == null && slot > 0) {
                var remaining = new ArrayList<>(original);
                remaining.remove(moved.getServerData());
                if (preview.get(slot - 1) instanceof ServerSelectionList.OnlineServerEntry previous) {
                    int after = remaining.indexOf(previous.getServerData()) + 1;
                    if (after < remaining.size()) following = remaining.get(after);
                }
            }
            var order = ServerOrder.before(original, moved.getServerData(), following);
            for (int i = 0; i < order.size(); i++) saved.replace(i, order.get(i));
            saved.save();
            double scroll = serverSelectionList.scrollAmount();
            serverSelectionList.updateOnlineServers(saved);
            allEntries = serverRows(serverSelectionList.children());
            filter();
            serverSelectionList.setScrollAmount(scroll);
            for (var row : filteredEntries) {
                if (row instanceof ServerSelectionList.OnlineServerEntry online && online.getServerData() == moved.getServerData()) {
                    serverSelectionList.setSelected(online);
                    rowOffsets.put(online.getServerData(), floatingY() - online.getY());
                    break;
                }
            }
        } else {
            reorderDisplayed(filteredEntries);
            rowOffsets.put(moved.getServerData(), floatingY() - moved.getY());
        }
        preview = null;
        dragIcon = null;
    }

    private void reorderDisplayed(List<ServerSelectionList.Entry> order) {
        if (serverSelectionList.children().equals(order)) return;
        var positions = new IdentityHashMap<ServerData, Integer>();
        for (var row : serverSelectionList.children()) {
            if (row instanceof ServerSelectionList.OnlineServerEntry online) positions.put(online.getServerData(), rowY(online));
        }
        var selected = serverSelectionList.getSelected();
        serverSelectionList.replaceEntries(order);
        serverSelectionList.setSelected(selected);
        for (var row : order) {
            if (row instanceof ServerSelectionList.OnlineServerEntry online && positions.containsKey(online.getServerData()))
                rowOffsets.put(online.getServerData(), (float)(positions.get(online.getServerData()) - online.getY()));
        }
    }

    private int rowY(ServerSelectionList.OnlineServerEntry row) {
        return row.getY() + Math.round(rowOffsets.getOrDefault(row.getServerData(), 0f));
    }

    private float floatingY() {
        return (float)Math.clamp(dragY - dragOffset, layout.listY - layout.row / 2.0,
                layout.listY + layout.listH - layout.row / 2.0);
    }

    @Override public void extractBackground(GuiGraphicsExtractor graphics) {
        if (MenuBackdrops.panorama()) extractPanorama(graphics); else MenuBackdrops.draw(graphics);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
        long now = System.nanoTime();
        float ease = (float)Math.exp(-17 * Math.min(.05, (now - lastFrame) / 1e9));
        lastFrame = now;
        rowOffsets.replaceAll((server, offset) -> offset * ease);
        rowOffsets.values().removeIf(offset -> Math.abs(offset) < .35f);
        Glass.Theme theme = MenuBackdrops.screenTheme();
        Glass.panel(graphics, theme, layout.x, layout.y, layout.w, layout.h);
        LegacyMenuFont.TITLE.aligned(graphics, "Multiplayer", layout.x + 18, layout.y + 21.5f, Glass.TEXT);
        int searchY = layout.listY - 30;
        Glass.field(graphics, theme, layout.listX, searchY, searchWidth, 24, search.isFocused());
        LegacyMenuFont.BODY.aligned(graphics, "⌕", layout.listX + 10, searchY + 12, Glass.MUTED);
        if (query.isEmpty() && !search.isFocused()) {
            LegacyMenuFont.BODY.aligned(graphics, LegacyMenuFont.BODY.fit("Search servers", Math.max(0, searchWidth - 34)),
                    layout.listX + 28, searchY + 12, Glass.MUTED);
        }
        if (filteredEntries.isEmpty()) {
            LegacyMenuFont.BODY.draw(graphics, query.isBlank() ? "Your next world starts here" : "No matching servers",
                    layout.listX + 20, layout.listY + 26, Glass.TEXT);
            LegacyMenuFont.SMALL.draw(graphics, query.isBlank() ? "Add a server or join by address below." : "Try a different name or address.",
                    layout.listX + 20, layout.listY + 49, Glass.MUTED);
        }
        super.extractRenderState(graphics);
        if (dragged != null && dragIcon != null) {
            graphics.enableScissor(layout.listX, layout.listY, layout.listX + layout.listW, layout.listY + layout.listH);
            graphics.nextStratum();
            drawServerRowAt(graphics, dragged, dragIcon, false, Math.round(floatingY()));
            graphics.disableScissor();
        }
        PlayerFaceExtractor.extractRenderState(graphics, ResolvableProfile.createResolved(minecraft.getGameProfile()),
                accountX + 7, layout.y + 12, 19);
        if (protocolDropdown != null) protocolDropdown.draw(graphics);
    }

    public int rowStep() { return layout.step; }

    public void drawScrollbar(GuiGraphicsExtractor graphics, int x, int y, int height, int top, int thumb) {
        int accent = MenuBackdrops.accent() & 0x00ffffff;
        Glass.round(graphics, x + 2, y, 3, height, 2, 0x16000000 | accent);
        Glass.round(graphics, x, top - 1, 7, thumb + 2, 4, 0x18000000 | accent);
        Glass.round(graphics, x + 2, top, 3, thumb, 2, 0xff000000 | accent);
        graphics.fillGradient(x + 2, top + 1, x + 4, top + thumb - 1, 0x72ffffff, 0x16ffffff);
    }

    public void drawServerRow(GuiGraphicsExtractor graphics, ServerSelectionList.OnlineServerEntry entry,
                              Identifier icon, boolean hovered) {
        if (entry == dragged) {
            dragIcon = icon;
            Glass.field(graphics, MenuBackdrops.screenTheme(), entry.getX(), entry.getY(), entry.getWidth(), layout.row, true);
            return;
        }
        drawServerRowAt(graphics, entry, icon, hovered && dragged == null, rowY(entry));
    }

    private void drawServerRowAt(GuiGraphicsExtractor graphics, ServerSelectionList.OnlineServerEntry entry,
                                 Identifier icon, boolean hovered, int y) {
        int x = entry.getX(), w = entry.getWidth(), h = layout.row;
        ServerData server = entry.getServerData();
        boolean selected = serverSelectionList.getSelected() == entry;
        var theme = MenuBackdrops.screenTheme();
        Glass.field(graphics, theme, x, y, w, h, hovered || selected);
        int iconSize = layout.icon;
        graphics.blit(net.minecraft.client.gui.GuiPipeline.TEXTURED, icon, x + 12, y + (h - iconSize) / 2, 0, 0,
                iconSize, iconSize, iconSize, iconSize);
        int textX = x + iconSize + 23;
        int right = x + w - 9;
        boolean miniblox = dev.vibe.fabric.miniblox.FabricMiniblox.isMiniblox(server, null);
        String latency = miniblox ? "Bridge" : switch (server.state()) {
            case SUCCESSFUL -> server.ping + " ms";
            case INCOMPATIBLE, UNREACHABLE -> "Offline";
            default -> "Pinging";
        };
        int textBudget = Math.max(0, right - textX - (layout.listW >= 420 ? 154 : 86));
        LegacyMenuFont.BOLD.draw(graphics, LegacyMenuFont.BOLD.fit(ServerAddressDisplay.mask(server.name), textBudget),
                textX, y + 4, Glass.TEXT);
        if (!minigames && layout.listW >= 420 && MinigameServers.contains(server)) {
            float tag = textX + LegacyMenuFont.BOLD.width(LegacyMenuFont.BOLD.fit(ServerAddressDisplay.mask(server.name), textBudget)) + 8;
            if (tag + LegacyMenuFont.COMPACT.width("Minigames") < textX + textBudget)
                LegacyMenuFont.COMPACT.draw(graphics, "Minigames", tag, y + 6, 0xff000000 | MenuBackdrops.accent());
        }
        if (!miniblox && layout.listW >= 420 && server.players != null) {
            String population = server.players.online() + "/" + server.players.max();
            LegacyMenuFont.SERVER.draw(graphics, LegacyMenuFont.SERVER.fit(population, 70), right - 152, y + 6, Glass.TEXT);
        }
        LegacyMenuFont.SERVER.draw(graphics, latency, right - 75, y + 6, Glass.TEXT);
        Component description = miniblox ? Component.literal("Miniblox Translation Layer ready") : server.motd;
        if (description == null || description.getString().isEmpty()) description = Component.literal("Checking server...");
        if (textBudget > 0) {
            // Wrap the original styled component so server-supplied colors and formatting survive.
            var descriptionLines = font.split(Glass.label("").copy().append(description), textBudget);
            int descriptionY = h < 50 ? y + 16 : y + 18;
            graphics.enableScissor(textX, descriptionY - 1, textX + textBudget, y + h - 12);
            for (int i = 0; i < Math.min(2, descriptionLines.size()); i++)
                drawDescription(graphics, descriptionLines.get(i), textX, descriptionY + i * 10);
            graphics.disableScissor();
        }
        LegacyMenuFont.SERVER.draw(graphics, LegacyMenuFont.SERVER.fit(
                minecraft.options.hideServerAddress ? "Saved server" : ServerAddressDisplay.mask(server.ip), textBudget),
                textX, y + h - 12, Glass.TEXT);
        for (int j = 0; j < 3; j++) for (int i = 0; i < 2; i++)
            Glass.round(graphics, x + 4 + i * 3, y + h / 2 - 5 + j * 4, 2, 2, 1, hovered ? 0xafa1aebd : 0x63768194);
        drawJoinBadge(graphics, theme, server, right, y + h - 25, hovered);
    }

    private static void drawDescription(GuiGraphicsExtractor graphics, net.minecraft.util.FormattedCharSequence line, int x, int y) {
        // Keep the smooth menu font and render adjacent glyphs with the same Minecraft style as a single run.
        record Run(net.minecraft.network.chat.Style style, StringBuilder text) { }
        var runs = new ArrayList<Run>();
        line.accept((index, style, codepoint) -> {
            if (runs.isEmpty() || !runs.getLast().style().equals(style)) runs.add(new Run(style, new StringBuilder()));
            runs.getLast().text().appendCodePoint(codepoint);
            return true;
        });
        // Server resource-pack glyphs and animated obfuscated text use Minecraft's own font renderer.
        var menuFont = Glass.label("").getStyle().getFont();
        if (runs.stream().anyMatch(run -> run.style().isObfuscated() || !menuFont.equals(run.style().getFont())
                && !net.minecraft.network.chat.FontDescription.DEFAULT.equals(run.style().getFont()))) {
            graphics.text(net.minecraft.client.Minecraft.getInstance().font, line, x, y, Glass.TEXT, false);
            return;
        }
        float cursor = x;
        for (Run run : runs) {
            var style = run.style();
            LegacyMenuFont face = style.isBold()
                    ? (style.isItalic() ? LegacyMenuFont.SERVER_BOLD_ITALIC : LegacyMenuFont.SERVER_BOLD)
                    : (style.isItalic() ? LegacyMenuFont.SERVER_ITALIC : LegacyMenuFont.SERVER);
            String value = run.text().toString();
            int color = style.getColor() == null ? Glass.TEXT : 0xff000000 | style.getColor().getValue();
            float advance = face.width(value);
            face.draw(graphics, value, cursor, y, color, "Ag");
            if (style.isUnderlined()) graphics.fill(Math.round(cursor), y + 9, Math.round(cursor + advance), y + 10, color);
            if (style.isStrikethrough()) graphics.fill(Math.round(cursor), y + 4, Math.round(cursor + advance), y + 5, color);
            cursor += advance;
        }
    }

    private void drawJoinBadge(GuiGraphicsExtractor graphics, Glass.Theme theme, ServerData server, int right, int y, boolean hovered) {
        var result = VibeFabric.SERVER_HISTORY.result(minecraft, server);
        var badge = switch (result.status) {
            case JOINED -> JoinBadge.JOINED;
            case FAILED -> ServerJoinTracker.isBanReason(result.reason) ? JoinBadge.BANNED : JoinBadge.FAILED;
            case CONNECTING -> JoinBadge.CONNECTING;
            case UNKNOWN -> JoinBadge.UNKNOWN;
        };
        String label = LanguageManager.translate(badge.label);
        int width = Math.min(76, (int)Math.ceil(LegacyMenuFont.SERVER.width(label)) + 16), x = right - width;
        Glass.field(graphics, theme, x, y, width, 18, false);
        LegacyMenuFont.SERVER.centered(graphics, LegacyMenuFont.SERVER.fit(label, width - 12), x, y, width, 18, badge.color);
        int mx = graphics.mouseX(), my = graphics.mouseY();
        if (!hovered || mx < x || mx >= right || my < y || my >= y + 18) return;
        var tooltip = new ArrayList<Component>();
        if (result.time > 0) tooltip.add(Component.literal(DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                .format(new Date(result.time))));
        for (String line : result.reason.lines().toList()) tooltip.add(Component.literal(line));
        graphics.setComponentTooltipForNextFrame(font, tooltip, mx, my);
    }

    private enum JoinBadge {
        JOINED("Join OK", 0xff7dddc3), BANNED("Banned", 0xfff28594), FAILED("Failed", 0xffe4bb7e),
        UNKNOWN("Untried", 0xffa0a7b6), CONNECTING("Joining", 0xffb4a0ff);

        private final String label;
        private final int color;

        JoinBadge(String label, int color) { this.label = label; this.color = color; }
    }
}
