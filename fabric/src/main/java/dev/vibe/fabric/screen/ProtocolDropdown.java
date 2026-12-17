package dev.vibe.fabric.screen;

import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.PreeditEvent;

/** An overlay on the server list, with no screen transition or server-list rebuild. */
final class ProtocolDropdown {
    private final Minecraft client;
    private final Runnable changed;
    private ViaFabricProtocols protocols;
    private EditBox search;
    private List<ViaFabricProtocols.Choice> filtered = List.of();
    private int x, y, w, h, first, selected, capacity;
    private boolean open;
    private String error = "";

    ProtocolDropdown(Minecraft client, Runnable changed) { this.client = client; this.changed = changed; }
    boolean open() { return open; }
    void close() { open = false; if (search != null) search.setFocused(false); }
    void toggle(int left, int top, int screenWidth, int screenHeight) {
        if (open) { close(); return; }
        protocols = ViaFabricProtocols.read();
        x = Math.clamp(left, 4, Math.max(4, screenWidth - 230));
        y = top + 3;
        w = Math.min(226, screenWidth - 8);
        capacity = Math.clamp((screenHeight - y - 40) / 22, 1, 10);
        h = capacity * 22 + 34;
        first = selected = 0;
        error = "";
        search = new ViaFabricProtocolScreen.ProtocolSearch(client.font, x + 10, y + 6, w - 20);
        search.setResponder(query -> {
            String term = query.strip().toLowerCase(Locale.ROOT);
            filtered = protocols.choices.stream().filter(c -> c.name().toLowerCase(Locale.ROOT).contains(term)
                    || c.aliases().stream().anyMatch(a -> a.toLowerCase(Locale.ROOT).contains(term))).toList();
            first = selected = 0;
        });
        filtered = protocols.choices;
        if (protocols.current != null) selected = Math.max(0, filtered.indexOf(protocols.current));
        first = Math.clamp(selected - capacity / 2, 0, Math.max(0, filtered.size() - capacity));
        search.setFocused(true);
        open = true;
    }

    void draw(GuiGraphicsExtractor g) {
        if (!open) return;
        g.nextStratum();
        LegacyMenuPaint.hudGlass(g, x, y, w, h, 9, MenuBackdrops.lavaAccent(), .96f, true, 431);
        Glass.field(g, Glass.Theme.LAVALAMP, x + 6, y + 4, w - 12, 23, search.isFocused());
        search.extractRenderState(g);
        if (!protocols.unavailable.isEmpty()) {
            int row = y + 36;
            for (String line : LegacyMenuFont.SMALL.wrap(protocols.unavailable, w - 20)) {
                LegacyMenuFont.SMALL.draw(g, line, x + 10, row, Glass.MUTED);
                row += 15;
            }
            return;
        }
        if (filtered.isEmpty()) LegacyMenuFont.SMALL.draw(g, "No matching versions", x + 10, y + 37, Glass.MUTED);
        for (int i = first; i < Math.min(filtered.size(), first + capacity); i++) {
            var choice = filtered.get(i);
            int top = y + 30 + (i - first) * 22;
            boolean hover = g.mouseX() >= x + 5 && g.mouseX() < x + w - 8 && g.mouseY() >= top && g.mouseY() < top + 21;
            boolean active = choice.equals(protocols.current);
            LegacyMenuPaint.glass(g, x + 5, top, w - 13, 21, MenuBackdrops.lavaAccent(), active, hover || i == selected ? .65f : 0);
            LegacyMenuFont.BODY.centered(g, choice.name(), x + 12, top, w - 28, 21, Glass.TEXT);
        }
        if (filtered.size() > capacity) {
            int track = capacity * 22 - 3, thumb = Math.max(10, track * capacity / filtered.size());
            int top = y + 30 + (track - thumb) * first / (filtered.size() - capacity);
            Glass.round(g, x + w - 6, top, 2, thumb, 1, MenuBackdrops.lavaAccent());
        }
        if (!error.isEmpty()) LegacyMenuFont.SMALL.draw(g, error, x + 9, y + h - 15, 0xffff969f);
    }

    boolean click(MouseButtonEvent event, boolean twice) {
        if (!open) return false;
        if (event.x() < x || event.x() >= x + w || event.y() < y || event.y() >= y + h) { close(); return false; }
        if (event.isLeftMouse()) {
            if (event.y() < y + 28) search.mouseClicked(event, twice);
            else if (event.y() >= y + 30) select(first + ((int)event.y() - y - 30) / 22);
        }
        return true;
    }
    boolean drag(MouseButtonEvent event, double dx, double dy) {
        if (!open) return false;
        search.mouseDragged(event, dx, dy);
        return true;
    }
    boolean scroll(double dy) {
        if (!open) return false;
        first = Math.clamp(first - (int)Math.signum(dy) * 3, 0, Math.max(0, filtered.size() - capacity));
        selected = Math.clamp(selected, first, Math.max(first, Math.min(filtered.size(), first + capacity) - 1));
        return true;
    }
    boolean key(KeyEvent event) {
        if (!open) return false;
        if (event.isEscape()) close();
        else if (event.isConfirmation()) select(selected);
        else if (event.isUp() || event.isDown()) {
            selected = Math.clamp(selected + (event.isUp() ? -1 : 1), 0, Math.max(0, filtered.size() - 1));
            first = Math.clamp(first, Math.max(0, selected - capacity + 1), selected);
        } else search.keyPressed(event);
        return true;
    }
    boolean type(CharacterEvent event) { return open && search.charTyped(event); }
    boolean preedit(PreeditEvent event) { return open && search.preeditUpdated(event); }
    private void select(int row) {
        if (row < 0 || row >= filtered.size()) return;
        if (protocols.select(filtered.get(row))) { close(); changed.run(); }
        else error = "Could not change protocol";
    }
}
