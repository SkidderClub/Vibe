package dev.vibe.command;

import dev.vibe.chat.ChatTranslator;
import dev.vibe.identity.ClientIdentity;
import dev.vibe.language.LanguageManager;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;

final class ChatTranslationControls {
    private static final List<String> LANGUAGES = new ArrayList<>(ChatTranslator.languages());
    private static final List<String> PROVIDER_HELP = Arrays.asList(
            "Translate the messages you send", "Text is sent to adminForge LibreTranslate");
    private static final int RIGHT_MARGIN = 6;
    private static final int TOP = 6;
    private static final int HEIGHT = 17;
    private static final int TARGET_WIDTH = 102;
    private static final int TOGGLE_WIDTH = 124;
    private static final int OPTION_HEIGHT = 15;
    private static final int MENU_TOP = TOP + HEIGHT + 3;
    private boolean open;
    private int first;

    List<String> draw(FontRenderer font, ClientIdentity identity, int width, int height, int mouseX, int mouseY) {
        int right = width - RIGHT_MARGIN;
        int target = right - TARGET_WIDTH;
        int toggle = target - TOGGLE_WIDTH - 3;
        boolean enabled = identity.isOutgoingChatTranslated();
        boolean toggleHovered = inside(mouseX, mouseY, toggle, TOP, target - 3, TOP + HEIGHT);
        boolean targetHovered = inside(mouseX, mouseY, target, TOP, right, TOP + HEIGHT);
        Gui.drawRect(toggle, TOP, target - 3, TOP + HEIGHT,
                enabled ? (toggleHovered ? 0xF32C6863 : 0xE9234D4B) : (toggleHovered ? 0xF337414E : 0xE9232A35));
        label(font, "Translate outgoing", toggle + 5, TOP + 4, 97, 0xFFF4F6FC);
        label(font, enabled ? "On" : "Off", target - 23, TOP + 4, 18, enabled ? 0xFFA0F5DE : 0xFFB8C2CE);
        Gui.drawRect(target, TOP, right, TOP + HEIGHT, targetHovered || open ? 0xF337414E : 0xE9232A35);
        label(font, identity.getOutgoingChatLanguage(), target + 5, TOP + 4, TARGET_WIDTH - 18, 0xFFF4F6FC);
        font.drawString(open ? "-" : "+", right - 11, TOP + 4, 0xFFB8C2CE);

        if (open) {
            int rows = visibleRows(height);
            first = Math.min(first, LANGUAGES.size() - rows);
            Gui.drawRect(target, MENU_TOP, right, MENU_TOP + rows * OPTION_HEIGHT, 0xF3202630);
            for (int row = 0; row < rows; row++) {
                String language = LANGUAGES.get(first + row);
                int y = MENU_TOP + row * OPTION_HEIGHT;
                boolean selected = language.equals(identity.getOutgoingChatLanguage());
                if (selected || inside(mouseX, mouseY, target, y, right, y + OPTION_HEIGHT)) {
                    Gui.drawRect(target, y, right, y + OPTION_HEIGHT, selected ? 0xFF2C6863 : 0xFF394657);
                }
                label(font, language, target + 5, y + 3, TARGET_WIDTH - 13, 0xFFF4F6FC);
            }
            int track = rows * OPTION_HEIGHT;
            int thumbSize = Math.max(3, track * rows / LANGUAGES.size());
            int thumb = MENU_TOP + first * (track - thumbSize) / (LANGUAGES.size() - rows);
            Gui.drawRect(right - 3, thumb, right - 1, thumb + thumbSize, 0xFF83C7BE);
        }
        return toggleHovered ? PROVIDER_HELP : Collections.emptyList();
    }

    boolean click(ClientIdentity identity, int width, int height, int mouseX, int mouseY, int button) {
        int right = width - RIGHT_MARGIN;
        int target = right - TARGET_WIDTH;
        if (inside(mouseX, mouseY, target - TOGGLE_WIDTH - 3, TOP, right, TOP + HEIGHT)) {
            if (button == 0) {
                if (mouseX >= target) {
                    open = !open;
                    if (open) first = Math.max(0, Math.min(LANGUAGES.indexOf(identity.getOutgoingChatLanguage()),
                            LANGUAGES.size() - visibleRows(height)));
                } else if (mouseX < target - 3) {
                    identity.setOutgoingChatTranslated(!identity.isOutgoingChatTranslated());
                    open = false;
                }
            }
            return true;
        }
        if (overMenu(width, height, mouseX, mouseY)) {
            if (button == 0) {
                identity.setOutgoingChatLanguage(LANGUAGES.get(first + (mouseY - MENU_TOP) / OPTION_HEIGHT));
                open = false;
            }
            return true;
        }
        open = false;
        return false;
    }

    boolean scroll(int width, int height, int mouseX, int mouseY, int wheel) {
        if (!overMenu(width, height, mouseX, mouseY)) return false;
        first = Math.max(0, Math.min(LANGUAGES.size() - visibleRows(height), first - Integer.signum(wheel) * 2));
        return true;
    }

    boolean hovered(int width, int height, int mouseX, int mouseY) {
        int right = width - RIGHT_MARGIN;
        return inside(mouseX, mouseY, right - TARGET_WIDTH - TOGGLE_WIDTH - 3, TOP, right, TOP + HEIGHT)
                || overMenu(width, height, mouseX, mouseY);
    }

    void drawStatus(FontRenderer font, int width, String status, boolean pending) {
        if (status.isEmpty() || open) return;
        int right = width - RIGHT_MARGIN;
        String text = font.trimStringToWidth(LanguageManager.translate(status), right - 12);
        int left = right - font.getStringWidth(text) - 10;
        Gui.drawRect(left, MENU_TOP, right, MENU_TOP + HEIGHT, 0xF3202630);
        font.drawString(text, left + 5, MENU_TOP + 4, pending ? 0xFFA0F5DE : 0xFFFFC2AB);
    }

    private boolean overMenu(int width, int height, int x, int y) {
        int right = width - RIGHT_MARGIN;
        return open && inside(x, y, right - TARGET_WIDTH, MENU_TOP, right, MENU_TOP + visibleRows(height) * OPTION_HEIGHT);
    }

    private static int visibleRows(int height) {
        return Math.max(1, Math.min(7, (height - MENU_TOP - 28) / OPTION_HEIGHT));
    }

    private static void label(FontRenderer font, String text, int x, int y, int width, int color) {
        font.drawString(font.trimStringToWidth(LanguageManager.translate(text), width), x, y, color);
    }

    private static boolean inside(int x, int y, int left, int top, int right, int bottom) {
        return x >= left && x < right && y >= top && y < bottom;
    }
}
