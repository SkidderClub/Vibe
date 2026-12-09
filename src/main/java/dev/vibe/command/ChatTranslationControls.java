package dev.vibe.command;

import dev.vibe.chat.ChatTranslator;
import dev.vibe.identity.ClientIdentity;
import dev.vibe.language.LanguageManager;
import dev.vibe.ui.MenuRoundedRenderer;
import dev.vibe.ui.menu.AccountScreenStyle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiTextField;
import org.lwjgl.input.Keyboard;

final class ChatTranslationControls {
    private static final List<String> LANGUAGES = new ArrayList<>(ChatTranslator.languages());
    private static final List<String> PROVIDER_HELP = Arrays.asList(
            "Translate the messages you send", "Text is sent to Google Translate");
    private static final int HEIGHT = 21;
    private static final int BUTTON_GAP = 4;
    private static final int MENU_HEADER = 23;
    private static final int ROW_HEIGHT = 17;

    private int right, left, target, top, menuLeft, menuTop, menuBottom, rowsTop, maxRows;
    private AccountScreenStyle.Button toggleButton, languageButton;
    private GuiTextField search;
    private boolean open;
    private List<String> matches = LANGUAGES;
    private int first, focused;

    void init(FontRenderer font, int width, int height) {
        right = width - 8;
        left = Math.max(8, right - 254);
        target = left + Math.min(102, (right - left) / 2);
        // Leave room for the taller Custom Chat input as well as the vanilla input.
        top = height - 32 - HEIGHT;
        menuLeft = Math.max(left, right - 185);
        menuBottom = top - BUTTON_GAP;
        maxRows = Math.max(1, Math.min(8, (menuBottom - MENU_HEADER - 3 - 8) / ROW_HEIGHT));
        rowsTop = menuBottom - maxRows * ROW_HEIGHT - 3;
        menuTop = rowsTop - MENU_HEADER;
        toggleButton = new AccountScreenStyle.Button(0, left, top, target - left - BUTTON_GAP,
                HEIGHT, "", "", false, false);
        languageButton = new AccountScreenStyle.Button(1, target, top, right - target,
                HEIGHT, "", "", false, false);
        search = new GuiTextField(0, font, menuLeft + 9, menuTop + 8, right - menuLeft - 18, 12);
        search.setEnableBackgroundDrawing(false);
        search.setCanLoseFocus(false);
        search.setMaxStringLength(48);
        open = false;
    }

    List<String> draw(ClientIdentity identity, int mouseX, int mouseY) {
        boolean enabled = identity.isOutgoingChatTranslated();
        toggleButton.displayString = LanguageManager.translate("Translate") + " " + LanguageManager.translate(enabled ? "On" : "Off");
        languageButton.displayString = LanguageManager.translate("To") + " "
                + LanguageManager.translate(display(identity.getOutgoingChatLanguage())) + (open ? " ▾" : " ▴");
        toggleButton.setPrimary(enabled);
        languageButton.setPrimary(open);
        Minecraft mc = Minecraft.getMinecraft();
        toggleButton.drawButton(mc, mouseX, mouseY);
        languageButton.drawButton(mc, mouseX, mouseY);
        if (open) drawMenu(identity, mouseX, mouseY);
        return toggleButton.isMouseOver() ? PROVIDER_HELP : Collections.emptyList();
    }

    private void drawMenu(ClientIdentity identity, int mouseX, int mouseY) {
        AccountScreenStyle.panel(menuLeft, menuTop, right - menuLeft, menuBottom - menuTop,
                AccountScreenStyle.SURFACE, AccountScreenStyle.BORDER);
        MenuRoundedRenderer.rect(menuLeft + 4, menuTop + 4, right - menuLeft - 8,
                MENU_HEADER - 7, 4, AccountScreenStyle.BACKGROUND);
        search.drawTextBox();
        if (search.getText().isEmpty()) label("Search languages", search.xPosition + 3, search.yPosition,
                right - menuLeft - 21, AccountScreenStyle.MUTED);
        if (matches.isEmpty()) {
            label("No languages found", menuLeft + 8, rowsTop + 3, right - menuLeft - 16, AccountScreenStyle.MUTED);
            return;
        }
        for (int row = 0; row < visibleRows(); row++) {
            int index = first + row;
            String language = matches.get(index);
            int y = rowsTop + row * ROW_HEIGHT;
            boolean selected = language.equals(identity.getOutgoingChatLanguage());
            if (selected || index == focused || inside(mouseX, mouseY, menuLeft, y, right, y + ROW_HEIGHT)) {
                MenuRoundedRenderer.rect(menuLeft + 4, y, right - menuLeft - 10, ROW_HEIGHT - 1, 4,
                        selected ? AccountScreenStyle.ACCENT : AccountScreenStyle.HOVER);
            }
            label(display(language), menuLeft + 8, y + 3, right - menuLeft - 18, AccountScreenStyle.TEXT);
        }
        if (matches.size() > maxRows) {
            int track = maxRows * ROW_HEIGHT;
            int thumbSize = Math.max(4, track * maxRows / matches.size());
            int thumb = rowsTop + first * (track - thumbSize) / (matches.size() - maxRows);
            Gui.drawRect(right - 4, thumb, right - 2, thumb + thumbSize, AccountScreenStyle.ACCENT);
        }
    }

    boolean click(ClientIdentity identity, int mouseX, int mouseY, int button) {
        if (inside(mouseX, mouseY, left, top, target - BUTTON_GAP, top + HEIGHT)) {
            if (button == 0) {
                identity.setOutgoingChatTranslated(!identity.isOutgoingChatTranslated());
                open = false;
            }
            return true;
        }
        if (inside(mouseX, mouseY, target, top, right, top + HEIGHT)) {
            if (button == 0) {
                open = !open;
                if (open) {
                    search.setText("");
                    search.setFocused(true);
                    matches = LANGUAGES;
                    focused = Math.max(0, matches.indexOf(identity.getOutgoingChatLanguage()));
                    first = Math.min(focused, Math.max(0, matches.size() - maxRows));
                }
            }
            return true;
        }
        if (overMenu(mouseX, mouseY)) {
            if (button == 0) {
                if (mouseY < rowsTop) search.mouseClicked(mouseX, mouseY, button);
                else {
                    int row = (mouseY - rowsTop) / ROW_HEIGHT;
                    if (row < visibleRows()) select(identity, first + row);
                }
            }
            return true;
        }
        if (button == 0) open = false;
        return false;
    }

    boolean keyTyped(ClientIdentity identity, char character, int key) {
        if (!open) return false;
        if (key == Keyboard.KEY_ESCAPE) open = false;
        else if (key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER) {
            if (!matches.isEmpty()) select(identity, focused);
        } else if (key == Keyboard.KEY_UP || key == Keyboard.KEY_DOWN) {
            focused = Math.max(0, Math.min(matches.size() - 1, focused + (key == Keyboard.KEY_UP ? -1 : 1)));
            if (focused < first) first = focused;
            if (focused >= first + maxRows) first = focused - maxRows + 1;
        } else {
            String previous = search.getText();
            search.textboxKeyTyped(character, key);
            if (!previous.equals(search.getText())) {
                String query = search.getText().trim().toLowerCase(Locale.ROOT);
                matches = new ArrayList<>();
                for (String language : LANGUAGES) {
                    if (display(language).toLowerCase(Locale.ROOT).contains(query)
                            || LanguageManager.translate(display(language)).toLowerCase(Locale.ROOT).contains(query)) {
                        matches.add(language);
                    }
                }
                first = focused = 0;
            }
        }
        return true;
    }

    boolean scroll(int mouseX, int mouseY, int wheel) {
        if (!overMenu(mouseX, mouseY)) return false;
        first = Math.max(0, Math.min(matches.size() - visibleRows(), first - Integer.signum(wheel) * 2));
        focused = Math.max(first, Math.min(first + visibleRows() - 1, focused));
        return true;
    }

    boolean hovered(int mouseX, int mouseY) {
        return inside(mouseX, mouseY, left, top, right, top + HEIGHT) || overMenu(mouseX, mouseY);
    }

    void tick() {
        if (open) search.updateCursorCounter();
    }

    void drawStatus(String status, boolean pending) {
        if (status.isEmpty() || open) return;
        String text = AccountScreenStyle.fit(status, right - 20);
        int width = AccountScreenStyle.textWidth(text) + 12;
        int y = menuBottom - HEIGHT;
        AccountScreenStyle.panel(right - width, y, width, HEIGHT, AccountScreenStyle.SURFACE, AccountScreenStyle.BORDER);
        AccountScreenStyle.rawText(text, right - width + 6, y + 5, pending ? AccountScreenStyle.TEXT : AccountScreenStyle.ERROR);
    }

    private void select(ClientIdentity identity, int index) {
        identity.setOutgoingChatLanguage(matches.get(index));
        open = false;
    }

    private boolean overMenu(int x, int y) {
        return open && inside(x, y, menuLeft, menuTop, right, menuBottom);
    }

    private int visibleRows() { return Math.min(maxRows, matches.size()); }

    private static String display(String language) {
        return ChatTranslator.DEFAULT_TARGET.equals(language) ? "Chinese (Simplified)" : language;
    }

    private static void label(String text, int x, int y, int width, int color) {
        AccountScreenStyle.rawText(AccountScreenStyle.fit(text, width), x, y, color);
    }

    private static boolean inside(int x, int y, int left, int top, int right, int bottom) {
        return x >= left && x < right && y >= top && y < bottom;
    }
}
