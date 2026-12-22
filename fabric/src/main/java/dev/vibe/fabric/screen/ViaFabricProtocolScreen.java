package dev.vibe.fabric.screen;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.client.input.MouseButtonEvent;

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

    @Override protected void build() {
        rows.clear();
        if (!protocols.unavailable.isEmpty()) {
            notice = LegacyMenuFont.BODY.wrap(protocols.unavailable, w - 24);
            return;
        }
        capacity = Math.max(1, (h - 92) / 22);
        search = addRenderableWidget(new ProtocolSearch(font, x + 17, y + 34, w - 34));
        search.setValue(query);
        search.setCanLoseFocus(true);
        search.moveCursorToEnd(false);
        search.setResponder(value -> {
            query = value;
            scroll = 0;
            filter();
        });
        filter();
    }

    private void filter() {
        String term = query.strip().toLowerCase(Locale.ROOT);
        filtered = protocols.choices.stream().filter(choice -> matches(choice, term)).toList();
        refreshRows();
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (search != null && !search.isMouseOver(event.x(), event.y())) {
            search.setHighlightPos(search.getCursorPosition());
            if (getFocused() == search) setFocused(null);
        }
        return super.mouseClicked(event, doubleClick);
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
            rows.add(button(x + 12, y + 60 + (i - scroll) * 22, w - 28, choice.name(), false, () -> {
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

    @Override protected void decorate(GuiGraphicsExtractor graphics) {
        if (!protocols.unavailable.isEmpty()) {
            int row = y + 44;
            for (String line : notice) {
                LegacyMenuFont.BODY.draw(graphics, line, x + 12, row, Glass.MUTED);
                row += 17;
            }
            return;
        }
        Glass.field(graphics, MenuBackdrops.screenTheme(), x + 12, y + 33, w - 24, 21, search.isFocused());
        if (filtered.isEmpty()) LegacyMenuFont.BODY.draw(graphics, "No matching versions", x + 12, y + 64, Glass.MUTED);
        String selection = protocols.current == null ? "" : "Selected: " + protocols.current.name();
        LegacyMenuFont.SMALL.draw(graphics, error.isEmpty() ? selection : error, x + 12, y + h - 20,
                error.isEmpty() ? Glass.MUTED : 0xffff969f);
        int current = protocols.current == null ? -1 : filtered.indexOf(protocols.current);
        if (current >= scroll && current < scroll + capacity) {
            int top = y + 64 + (current - scroll) * 22;
            Glass.round(graphics, x + 19, top, 2, 10, 1, Glass.TEXT);
        }
        if (filtered.size() > capacity) {
            int height = capacity * 22 - 4, thumb = Math.max(10, height * capacity / filtered.size());
            int top = y + 60 + (height - thumb) * scroll / (filtered.size() - capacity);
            int color = MenuBackdrops.accent();
            Glass.round(graphics, x + w - 12, y + 60, 3, height, 2, color & 0x00ffffff | 0x20000000);
            Glass.round(graphics, x + w - 12, top, 3, thumb, 2, color);
        }
    }
    static final class ProtocolSearch extends EditBox {
        private final String hint;
        private final LegacyMenuFont face;
        private final int ink, muted;

        ProtocolSearch(net.minecraft.client.gui.Font font, int x, int y, int width) {
            this(font, x, y, width, "Search versions", LegacyMenuFont.BODY, Glass.TEXT, Glass.MUTED);
        }

        ProtocolSearch(net.minecraft.client.gui.Font font, int x, int y, int width, String hint,
                       LegacyMenuFont face, int ink, int muted) {
            super(font, x, y, width, 19, Component.literal(hint));
            this.hint = hint;
            this.face = face;
            this.ink = ink;
            this.muted = muted;
            setBordered(false);
            setMaxLength(48);
        }

        private float start(String value) {
            return getX() + Math.max(0, (getWidth() - face.width(value)) / 2);
        }

        @Override public void extractWidgetRenderState(GuiGraphicsExtractor graphics) {
            String value = getValue();
            if (value.isEmpty()) {
                face.centered(graphics, hint, getX(), getY(), getWidth(), getHeight(), muted);
                if (!isFocused()) return;
            }
            float left = start(value.isEmpty() ? hint : value), middle = getY() + getHeight() / 2f;
            int cursor = getCursorPosition();
            float caret = left + face.width(value.substring(0, cursor));
            // Follow the caret when the input is wider than the visible field.
            float offset = Math.max(0, caret - (getX() + getWidth() - 2));
            graphics.enableScissor(getX(), getY(), getX() + getWidth(), getY() + getHeight());
            try {
                int anchor = ((dev.vibe.fabric.mixin.EditBoxAccess)(Object)this).vibe$highlight();
                if (isFocused() && anchor != cursor) {
                    float edge = left + face.width(value.substring(0, anchor)) - offset;
                    graphics.fill((int)Math.min(edge, caret - offset), (int)middle - 7,
                            (int)Math.ceil(Math.max(edge, caret - offset)), (int)middle + 7, 0x806291ab);
                }
                if (!value.isEmpty()) face.aligned(graphics, value, left - offset, middle, ink);
                if (isFocused() && System.currentTimeMillis() / 500 % 2 == 0) {
                    int cx = Math.round(caret - offset);
                    graphics.fill(cx, (int)middle - 6, cx + 1, (int)middle + 6, ink);
                }
            } finally { graphics.disableScissor(); }
        }

        private int indexAt(double x) {
            String value = getValue();
            float left = start(value);
            float caret = left + face.width(value.substring(0, getCursorPosition()));
            left -= Math.max(0, caret - (getX() + getWidth() - 2));
            for (int i = 0; i < value.length();) {
                int end = value.offsetByCodePoints(i, 1);
                float mid = (face.width(value.substring(0, i)) + face.width(value.substring(0, end))) / 2;
                if (x < left + mid) return i;
                i = end;
            }
            return value.length();
        }

        @Override public void onClick(MouseButtonEvent event, boolean doubleClick) {
            int index = indexAt(event.x());
            moveCursorTo(index, event.hasShiftDown());
            if (doubleClick) {
                String value = getValue();
                int left = index, right = index;
                while (left > 0 && !Character.isWhitespace(value.charAt(left - 1))) left--;
                while (right < value.length() && !Character.isWhitespace(value.charAt(right))) right++;
                moveCursorTo(left, false);
                moveCursorTo(right, true);
            }
        }

        @Override protected void onDrag(MouseButtonEvent event, double dx, double dy) {
            moveCursorTo(indexAt(event.x()), true);
        }
    }
}
