package dev.vibe.fabric.screen;

import dev.vibe.fabric.ServerListHistory;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** Lavalamp layout for the native disconnect screen and its report/navigation buttons. */
public final class DisconnectView {
    private static final Glass.Theme THEME = Glass.Theme.LAVALAMP;
    private static final int LINE_HEIGHT = 12;
    private final Component title, reason;
    private final List<AbstractWidget> nativeButtons;
    private final Glass.Control copy, reconnect, random;
    private final Font font = Minecraft.getInstance().font;
    private List<FormattedCharSequence> lines = List.of();
    private int x, y, width, height, reasonY, reasonHeight, scroll;

    public DisconnectView(Screen parent, Component title, Component reason, List<AbstractWidget> nativeButtons,
                          ServerListHistory.Destination destination) {
        this.title = title;
        this.reason = reason;
        this.nativeButtons = nativeButtons;
        copy = new Glass.Control(THEME, 0, 0, 1, 20, "Copy text", false, this::copyReason);
        reconnect = new Glass.Control(THEME, 0, 0, 1, 20, "Reconnect", true,
                () -> WorldTools.connect(parent, destination.address(), destination.data(), false));
        random = new Glass.Control(THEME, 0, 0, 1, 20, "Random username", false,
                () -> WorldTools.connect(parent, destination.address(), destination.data(), true));
        reconnect.active = random.active = destination != null && Minecraft.getInstance().allowsMultiplayer();
    }

    public List<AbstractWidget> actions() { return List.of(copy, reconnect, random); }

    private void copyReason() {
        Minecraft.getInstance().keyboardHandler.setClipboard(ChatFormatting.stripFormatting(reason.getString()));
        copy.setMessage(Component.literal("Copied!"));
    }

    public void layout(int screenWidth, int screenHeight) {
        width = Math.min(484, Math.max(1, screenWidth - 24));
        x = (screenWidth - width) / 2;
        int contentWidth = Math.max(1, width - 28);
        lines = font.split(reason, Math.max(1, contentWidth - 24));
        boolean narrow = contentWidth < 246;
        LegacyMenuFont actionFont = contentWidth < 360 ? LegacyMenuFont.SMALL : LegacyMenuFont.BODY;
        copy.font(actionFont);
        reconnect.font(actionFont);
        random.font(actionFont);
        int actionsHeight = narrow ? 44 : 20;
        int nativeColumns = screenHeight < 240 && contentWidth >= 246 ? 2 : 1;
        int nativeRows = (nativeButtons.size() + nativeColumns - 1) / nativeColumns;
        int fixedHeight = 34 + 8 + actionsHeight + 8 + nativeRows * 24 + 8;
        reasonHeight = Math.max(LINE_HEIGHT + 16, Math.min(lines.size() * LINE_HEIGHT + 16,
                screenHeight - 24 - fixedHeight));
        height = fixedHeight + reasonHeight;
        y = Math.max(4, (screenHeight - height) / 2);
        reasonY = y + 34;
        scroll = Math.clamp(scroll, 0, maxScroll());

        int actionY = reasonY + reasonHeight + 8;
        int left = x + 14;
        if (narrow) {
            int half = (contentWidth - 6) / 2;
            reconnect.setRectangle(half, 20, left, actionY);
            random.setRectangle(contentWidth - half - 6, 20, left + half + 6, actionY);
            copy.setRectangle(contentWidth, 20, left, actionY + 24);
        } else {
            int third = (contentWidth - 12) / 3;
            reconnect.setRectangle(third, 20, left, actionY);
            random.setRectangle(third, 20, left + third + 6, actionY);
            copy.setRectangle(contentWidth - third * 2 - 12, 20, left + third * 2 + 12, actionY);
        }
        int buttonY = actionY + actionsHeight + 8;
        for (int i = 0; i < nativeButtons.size(); i++) {
            AbstractWidget button = nativeButtons.get(i);
            boolean single = nativeColumns == 1 || (i == nativeButtons.size() - 1 && i % nativeColumns == 0);
            int buttonWidth = single ? Math.min(contentWidth, 260) : (contentWidth - 6) / 2;
            int buttonX = single ? x + (width - buttonWidth) / 2 : left + i % nativeColumns * (buttonWidth + 6);
            button.setRectangle(buttonWidth, 20, buttonX, buttonY + i / nativeColumns * 24);
        }
    }

    public boolean drawBackground(GuiGraphicsExtractor graphics) {
        if (MenuBackdrops.panorama()) return false;
        MenuBackdrops.draw(graphics);
        return true;
    }

    public void draw(GuiGraphicsExtractor graphics) {
        Glass.panel(graphics, THEME, x, y, width, height);
        LegacyMenuFont.TITLE.centered(graphics, LegacyMenuFont.TITLE.fit(title.getString(), width - 24),
                x, y + 7, width, 25, Glass.TEXT);
        Glass.field(graphics, THEME, x + 14, reasonY, width - 28, reasonHeight, false);
        int top = reasonY + 8, bottom = reasonY + reasonHeight - 8;
        if (bottom > top) {
            graphics.enableScissor(x + 22, top, x + width - 22, bottom);
            for (int i = 0; i < lines.size(); i++) {
                int lineY = top + i * LINE_HEIGHT - scroll;
                if (lineY + LINE_HEIGHT <= top || lineY >= bottom) continue;
                var line = lines.get(i);
                graphics.text(font, line, x + (width - font.width(line)) / 2, lineY, Glass.TEXT, false);
            }
            graphics.disableScissor();
        }
        if (maxScroll() > 0) {
            int track = Math.max(1, reasonHeight - 12);
            int thumb = Math.min(track, Math.max(8, track * track / (track + maxScroll())));
            int thumbY = reasonY + 6 + (track - thumb) * scroll / maxScroll();
            Glass.round(graphics, x + width - 20, thumbY, 3, thumb, 2, Glass.activeAccent(THEME));
        }
        for (AbstractWidget button : nativeButtons) {
            if (!button.isVisible()) continue;
            boolean hovered = button.isMouseOver(graphics.mouseX(), graphics.mouseY()) || button.isFocused();
            Glass.buttonFace(graphics, font, THEME, button.getX(), button.getY(), button.getWidth(), button.getHeight(),
                    button.getMessage().getString(), "", 0, hovered ? 1 : 0, false, button.active);
        }
        for (AbstractWidget button : actions()) button.extractRenderState(graphics);
    }

    private int maxScroll() { return Math.max(0, lines.size() * LINE_HEIGHT + 16 - reasonHeight); }

    public boolean scroll(double mouseX, double mouseY, double vertical) {
        if (mouseX < x + 14 || mouseX >= x + width - 14 || mouseY < reasonY || mouseY >= reasonY + reasonHeight
                || maxScroll() == 0) return false;
        scroll = Math.clamp(scroll - (int)Math.round(vertical * LINE_HEIGHT * 3), 0, maxScroll());
        return true;
    }
}
