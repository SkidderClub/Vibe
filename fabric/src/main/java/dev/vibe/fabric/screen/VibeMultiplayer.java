package dev.vibe.fabric.screen;

import dev.vibe.ui.server.ServerBrowserLayout;
import java.util.ArrayList;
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
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.component.ResolvableProfile;

/** Legacy layout with 26.4 server storage, discovery, status and join actions. */
public final class VibeMultiplayer extends JoinMultiplayerScreen {

    private ServerBrowserLayout layout;
    private EditBox search;
    private List<ServerSelectionList.Entry> allEntries = List.of();
    private List<ServerSelectionList.Entry> filteredEntries = List.of();
    private String query = "";
    private int accountX, accountWidth;

    public VibeMultiplayer(Screen parent) { super(parent); }

    @Override protected void init() {
        layout = new ServerBrowserLayout(width, height);
        super.init();
        int buttonIndex = 0;
        var placements = layout.footerButtons();
        for (var child : List.copyOf(children())) {
            if (child instanceof StringWidget label) removeWidget(label);
            if (child instanceof Button button && buttonIndex < placements.length) {
                var position = placements[buttonIndex++];
                button.setRectangle(position.w, 20, position.x, position.y);
                button.setMessage(Component.literal(position.label));
            }
        }
        serverSelectionList.updateSizeAndPosition(layout.listW, layout.listH, layout.listX, layout.listY);
        allEntries = List.copyOf(serverSelectionList.children());
        filteredEntries = allEntries;
        int searchY = layout.listY - 30;
        search = new EditBox(font, layout.listX + 27, searchY + 7, layout.listW - 44, 13, Component.literal("Search servers"));
        search.setBordered(false);
        search.setMaxLength(128);
        search.setValue(query);
        search.setResponder(value -> { query = value; filter(); });
        addRenderableWidget(search);
        accountWidth = layout.compact ? 128 : 200;
        accountX = layout.x + layout.w - accountWidth - 16;
        addRenderableWidget(new Glass.Control(MenuBackdrops.theme(), accountX, layout.y + 8, accountWidth, 27,
                "Alt Manager", false, () -> minecraft.gui.setScreen(new AccountsScreen(this)))
                .title(minecraft.getUser().getName()).detail(layout.compact ? "Accounts" : "Switch account", 23));
        filter();
    }

    private void filter() {
        if (serverSelectionList == null) return;
        String term = query.strip().toLowerCase(Locale.ROOT);
        if (term.isEmpty()) filteredEntries = allEntries;
        else filteredEntries = allEntries.stream().filter(entry -> entry instanceof ServerSelectionList.OnlineServerEntry online
                && (online.getServerData().name.toLowerCase(Locale.ROOT).contains(term)
                || (!minecraft.options.hideServerAddress && online.getServerData().ip.toLowerCase(Locale.ROOT).contains(term))))
                .toList();
        var chosen = serverSelectionList.getSelected();
        if (!serverSelectionList.children().equals(filteredEntries)) serverSelectionList.replaceEntries(filteredEntries);
        serverSelectionList.setSelected(chosen != null && filteredEntries.contains(chosen) ? chosen : null);
    }

    @Override public void tick() {
        super.tick();
        var current = List.copyOf(serverSelectionList.children());
        if (!current.equals(filteredEntries)) {
            if (query.isBlank()) allEntries = current;
            else {
                var merged = new ArrayList<>(allEntries.stream().filter(ServerSelectionList.OnlineServerEntry.class::isInstance).toList());
                current.stream().filter(entry -> !(entry instanceof ServerSelectionList.OnlineServerEntry)).forEach(merged::add);
                allEntries = List.copyOf(merged);
            }
            filter();
        }
    }

    @Override public void removed() {
        if (serverSelectionList != null && !query.isBlank()) serverSelectionList.replaceEntries(allEntries);
        super.removed();
    }

    @Override public void extractBackground(GuiGraphicsExtractor graphics) {
        if (MenuBackdrops.panorama()) extractPanorama(graphics); else MenuBackdrops.draw(graphics);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
        Glass.Theme theme = MenuBackdrops.theme();
        Glass.panel(graphics, theme, layout.x, layout.y, layout.w, layout.h);
        LegacyMenuFont.TITLE.draw(graphics, "Multiplayer", layout.x + 18, layout.y + 10, Glass.TEXT);
        int searchY = layout.listY - 30;
        Glass.field(graphics, theme, layout.listX, searchY, layout.listW, 24, search.isFocused());
        LegacyMenuFont.BODY.draw(graphics, "⌕", layout.listX + 10, searchY + 7, Glass.MUTED);
        if (query.isEmpty() && !search.isFocused()) {
            LegacyMenuFont.BODY.draw(graphics, "Search servers", layout.listX + 28, searchY + 7, Glass.MUTED);
        }
        if (filteredEntries.stream().noneMatch(entry -> entry instanceof ServerSelectionList.OnlineServerEntry)
                && (!query.isBlank() || filteredEntries.size() <= 1)) {
            LegacyMenuFont.BODY.draw(graphics, query.isBlank() ? "Your next world starts here" : "No matching servers",
                    layout.listX + 20, layout.listY + 18, Glass.TEXT);
            LegacyMenuFont.SMALL.draw(graphics, query.isBlank() ? "Add a server or join by address below." : "Try a different name or address.",
                    layout.listX + 20, layout.listY + 39, Glass.MUTED);
        }
        super.extractRenderState(graphics);
        PlayerFaceExtractor.extractRenderState(graphics, ResolvableProfile.createResolved(minecraft.getGameProfile()),
                accountX + 7, layout.y + 12, 19);
    }

    public int rowStep() { return layout.step; }

    public void drawScrollbar(GuiGraphicsExtractor graphics, int x, int y, int height, int top, int thumb) {
        int accent = MenuBackdrops.accent() & 0x00ffffff;
        graphics.fill(x + 2, y, x + 5, y + height, 0x49233345);
        graphics.fill(x + 1, top, x + 6, top + thumb, 0x44000000 | accent);
        graphics.fill(x + 2, top + 1, x + 5, top + thumb - 1, 0xd0000000 | accent);
    }

    public void drawServerRow(GuiGraphicsExtractor graphics, ServerSelectionList.OnlineServerEntry entry,
                              Identifier icon, boolean hovered) {
        int x = entry.getX(), y = entry.getY(), w = entry.getWidth(), h = layout.row;
        ServerData server = entry.getServerData();
        boolean selected = serverSelectionList.getSelected() == entry;
        var theme = MenuBackdrops.theme();
        Glass.field(graphics, theme, x, y, w, h, hovered || selected);
        graphics.blit(net.minecraft.client.gui.GuiPipeline.TEXTURED, icon, x + 8, y + (h - 28) / 2, 0, 0,
                28, 28, 28, 28);
        int textX = x + 45;
        int right = x + w - 12;
        String status = switch (server.state()) {
            case SUCCESSFUL -> server.ping + " ms";
            case INCOMPATIBLE -> "Incompatible";
            case UNREACHABLE -> "Offline";
            default -> "Checking…";
        };
        int color = switch (server.state()) {
            case SUCCESSFUL -> 0xff7dddc3;
            case UNREACHABLE, INCOMPATIBLE -> 0xffff969f;
            default -> Glass.MUTED;
        };
        int chipWidth = (int)Math.ceil(LegacyMenuFont.SMALL.width(status)) + 16;
        Glass.field(graphics, theme, right - chipWidth, y + 7, chipWidth, 16, false);
        LegacyMenuFont.SMALL.centered(graphics, status, right - chipWidth, y + 7, chipWidth, 16, color);
        LegacyMenuFont.BODY.draw(graphics, LegacyMenuFont.BODY.fit(server.name, right - chipWidth - textX - 10),
                textX, y + 8, Glass.TEXT);
        if (server.motd != null) {
            String description = server.motd.getString().strip().replace('\n', ' ');
            LegacyMenuFont.SMALL.draw(graphics, LegacyMenuFont.SMALL.fit(description, right - textX), textX, y + 22, Glass.MUTED);
        }
        if (!minecraft.options.hideServerAddress) LegacyMenuFont.SMALL.draw(graphics,
                LegacyMenuFont.SMALL.fit(server.ip, right - textX), textX, y + h - 12, Glass.MUTED);
    }
}
