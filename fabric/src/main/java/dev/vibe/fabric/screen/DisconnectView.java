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
    private static final int LINE_HEIGHT = 12;
    private final Component title, reason;
    private final List<AbstractWidget> nativeButtons;
    private final List<Glass.Control> actions;
    private final Glass.Control copy;
    private final Font font = Minecraft.getInstance().font;
    private List<FormattedCharSequence> lines = List.of();
    private int x, y, width, height, titleHeight, reasonY, reasonHeight, reasonPadding, scroll;

    public DisconnectView(Screen parent, Component title, Component reason, List<AbstractWidget> nativeButtons,
                          ServerListHistory.Destination destination, Runnable openAccounts) {
        this.title = title;
        this.reason = dev.vibe.fabric.module.NameProtect.shown(reason);
        this.nativeButtons = nativeButtons;
        copy = new Glass.Control(MenuBackdrops.screenTheme(), 0, 0, 1, 20, "Copy text", false, this::copyReason);
        var reconnect = new Glass.Control(MenuBackdrops.screenTheme(), 0, 0, 1, 20, "Reconnect", true,
                () -> WorldTools.connect(parent, destination.address(), destination.data(), false));
        var accounts = new Glass.Control(MenuBackdrops.screenTheme(), 0, 0, 1, 20, "Alt Manager", false, openAccounts);
        var random = new Glass.Control(MenuBackdrops.screenTheme(), 0, 0, 1, 20, "Random username", false,
                () -> WorldTools.connect(parent, destination.address(), destination.data(), true));
        reconnect.active = random.active = destination != null && Minecraft.getInstance().allowsMultiplayer();
        actions = List.of(reconnect, accounts, random, copy);
    }

    public List<? extends AbstractWidget> actions() { return actions; }

    private void copyReason() {
        Minecraft.getInstance().keyboardHandler.setClipboard(ChatFormatting.stripFormatting(reason.getString()));
        copy.setMessage(Component.literal("Copied!"));
    }

    public void layout(int screenWidth, int screenHeight) {
        width = Math.min(484, Math.max(1, screenWidth - 24));
        x = (screenWidth - width) / 2;
        int contentWidth = Math.max(1, width - 28);
        lines = font.split(reason, Math.max(1, contentWidth - 24));
        boolean compact = screenHeight < 220;
        int margin = compact ? 6 : 12;
        int gap = compact ? 4 : 6;
        int sectionGap = compact ? 5 : 8;
        int buttonHeight = compact ? 18 : 20;
        int buttonStep = buttonHeight + gap;
        int half = Math.max(1, (contentWidth - gap) / 2);
        titleHeight = compact ? 28 : 34;
        reasonPadding = compact ? 5 : 8;
        int actionsHeight = buttonHeight + buttonStep;
        int nativeColumns = nativeButtons.size() > 1 && (compact || half >= 122) ? 2 : 1;
        int nativeRows = (nativeButtons.size() + nativeColumns - 1) / nativeColumns;
        int nativeHeight = Math.max(0, nativeRows * buttonStep - gap);
        int fixedHeight = titleHeight + sectionGap + actionsHeight + sectionGap + nativeHeight + margin;
        reasonHeight = Math.max(LINE_HEIGHT + 2 * reasonPadding, Math.min(lines.size() * LINE_HEIGHT + 2 * reasonPadding,
                screenHeight - 2 * margin - fixedHeight));
        height = fixedHeight + reasonHeight;
        y = Math.max(0, (screenHeight - height) / 2);
        reasonY = y + titleHeight;
        scroll = Math.clamp(scroll, 0, maxScroll());

        int actionY = reasonY + reasonHeight + sectionGap;
        int left = x + 14;
        for (int i = 0; i < actions.size(); i++) {
            var button = actions.get(i);
            int column = i % 2;
            button.font(half < 155 ? LegacyMenuFont.SMALL : LegacyMenuFont.BODY);
            button.setRectangle(column == 0 ? half : contentWidth - half - gap, buttonHeight,
                    left + column * (half + gap), actionY + i / 2 * buttonStep);
        }
        int buttonY = actionY + actionsHeight + sectionGap;
        for (int i = 0; i < nativeButtons.size(); i++) {
            AbstractWidget button = nativeButtons.get(i);
            boolean single = nativeColumns == 1 || (i == nativeButtons.size() - 1 && i % nativeColumns == 0);
            int buttonWidth = single ? Math.min(contentWidth, 260) : half;
            int buttonX = single ? x + (width - buttonWidth) / 2 : left + i % nativeColumns * (half + gap);
            button.setRectangle(buttonWidth, buttonHeight, buttonX, buttonY + i / nativeColumns * buttonStep);
        }
    }

    public boolean drawBackground(GuiGraphicsExtractor graphics) {
        if (MenuBackdrops.panorama()) return false;
        MenuBackdrops.draw(graphics);
        return true;
    }

    public void draw(GuiGraphicsExtractor graphics) {
        Glass.panel(graphics, MenuBackdrops.screenTheme(), x, y, width, height);
        LegacyMenuFont.TITLE.centered(graphics, LegacyMenuFont.TITLE.fit(title.getString(), width - 24),
                x, y, width, titleHeight, Glass.TEXT);
        Glass.field(graphics, MenuBackdrops.screenTheme(), x + 14, reasonY, width - 28, reasonHeight, false);
        int top = reasonY + reasonPadding, bottom = reasonY + reasonHeight - reasonPadding;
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
            Glass.round(graphics, x + width - 20, thumbY, 3, thumb, 2, Glass.activeAccent(MenuBackdrops.screenTheme()));
        }
        for (AbstractWidget button : nativeButtons) {
            if (!button.isVisible()) continue;
            boolean hovered = button.isMouseOver(graphics.mouseX(), graphics.mouseY()) || button.isFocused();
            Glass.buttonFace(graphics, font, MenuBackdrops.screenTheme(), button.getX(), button.getY(), button.getWidth(), button.getHeight(),
                    button.getMessage().getString(), "", 0, hovered ? 1 : 0, false, button.active);
        }
        for (AbstractWidget button : actions) button.extractRenderState(graphics);
    }

    private int maxScroll() { return Math.max(0, lines.size() * LINE_HEIGHT + 2 * reasonPadding - reasonHeight); }

    public boolean scroll(double mouseX, double mouseY, double vertical) {
        if (mouseX < x + 14 || mouseX >= x + width - 14 || mouseY < reasonY || mouseY >= reasonY + reasonHeight
                || maxScroll() == 0) return false;
        scroll = Math.clamp(scroll - (int)Math.round(vertical * LINE_HEIGHT * 3), 0, maxScroll());
        return true;
    }
}
