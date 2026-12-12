package dev.vibe.fabric.screen;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;

/** The multiplayer protocol picker shares Vibe's Lavalamp menu compositor and controls. */
final class ViaFabricProtocolScreen extends ToolScreen {
    private final ViaFabricProtocols protocols;
    private final List<Glass.Control> rows = new ArrayList<>();
    private List<ViaFabricProtocols.Choice> filtered;
    private String query = "", error = "";
    private EditBox search;
    private int capacity;
    private List<String> notice = List.of();

    ViaFabricProtocolScreen(VibeMultiplayer parent) {
        super(parent, "Protocol version");
        protocols = ViaFabricProtocols.read();
        filtered = protocols.choices;
    }

    @Override void build() {
        rows.clear();
        if (!protocols.unavailable.isEmpty()) {
            notice = LegacyMenuFont.BODY.wrap(protocols.unavailable, w - 24);
            button(x + 12, y + h - 31, 134, "View downloads", true,
                    () -> ConfirmLinkScreen.confirmLinkNow(this, URI.create(ViaFabricProtocols.DOWNLOADS)));
            return;
        }
        capacity = Math.max(1, (h - 92) / 22);
        search = input(x + 12, y + 34, w - 24, "Search versions", query, 48);
        search.setResponder(value -> {
            query = value;
            String term = query.strip().toLowerCase(Locale.ROOT);
            filtered = protocols.choices.stream().filter(choice -> matches(choice, term)).toList();
            scroll = 0;
            refreshRows();
        });
        refreshRows();
    }

    private static boolean matches(ViaFabricProtocols.Choice choice, String term) {
        return choice.name().toLowerCase(Locale.ROOT).contains(term)
                || choice.aliases().stream().anyMatch(alias -> alias.toLowerCase(Locale.ROOT).contains(term));
    }

    private void refreshRows() {
        rows.forEach(this::removeWidget);
        rows.clear();
        scroll = Math.clamp(scroll, 0, Math.max(0, filtered.size() - capacity));
        for (int i = scroll; i < Math.min(filtered.size(), scroll + capacity); i++) {
            var choice = filtered.get(i);
            rows.add(button(x + 12, y + 60 + (i - scroll) * 22, w - 28, choice.name(), choice.equals(protocols.current), () -> {
                if (protocols.select(choice)) onClose();
                else error = "The protocol could not be changed.";
            }));
        }
    }

    @Override public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (mx >= x && mx < x + w && my >= y + 56 && my < y + h - 26 && dy != 0 && !filtered.isEmpty()) {
            scroll -= (int)Math.signum(dy) * 3;
            refreshRows();
            return true;
        }
        return super.mouseScrolled(mx, my, dx, dy);
    }

    @Override void decorate(GuiGraphicsExtractor graphics) {
        if (!protocols.unavailable.isEmpty()) {
            int row = y + 44;
            for (String line : notice) {
                LegacyMenuFont.BODY.draw(graphics, line, x + 12, row, Glass.MUTED);
                row += 17;
            }
            return;
        }
        Glass.field(graphics, THEME, x + 12, y + 33, w - 24, 21, search.isFocused());
        if (filtered.isEmpty()) LegacyMenuFont.BODY.draw(graphics, "No matching versions", x + 12, y + 64, Glass.MUTED);
        String selection = protocols.current == null ? "" : "Selected: " + protocols.current.name();
        LegacyMenuFont.SMALL.draw(graphics, error.isEmpty() ? selection : error, x + 12, y + h - 20,
                error.isEmpty() ? Glass.MUTED : 0xffff969f);
        if (filtered.size() > capacity) {
            int height = capacity * 22 - 4, thumb = Math.max(10, height * capacity / filtered.size());
            int top = y + 60 + (height - thumb) * scroll / (filtered.size() - capacity);
            int color = MenuBackdrops.accent();
            Glass.round(graphics, x + w - 12, y + 60, 3, height, 2, color & 0x00ffffff | 0x20000000);
            Glass.round(graphics, x + w - 12, top, 3, thumb, 2, color);
        }
    }
}
