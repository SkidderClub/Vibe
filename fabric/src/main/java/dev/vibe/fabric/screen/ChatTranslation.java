package dev.vibe.fabric.screen;

import dev.vibe.chat.ChatTranslator;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.language.LanguageManager;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.PreeditEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringUtil;

public final class ChatTranslation {
    private static final List<String> LANGUAGES = List.copyOf(ChatTranslator.languages());
    private static final int ROW_HEIGHT = 14;
    private final Minecraft client;
    private final EditBox input, search;
    private final int left, split, right, y, menuLeft, menuTop, page;
    private boolean open;
    private int first, selected;
    private List<String> results = LANGUAGES;
    private CompletableFuture<String> request;
    private String status = "";

    public ChatTranslation(Minecraft client, EditBox input, int width, int height) {
        this.client = client;
        this.input = input;
        right = width - 6;
        left = Math.max(6, right - 244);
        split = left + (right - left) * 2 / 5;
        y = height - 33;
        menuLeft = Math.max(left, right - 188);
        page = Math.clamp((y - 28) / ROW_HEIGHT, 1, 8);
        menuTop = y - 25 - page * ROW_HEIGHT;
        search = new EditBox(client.font, menuLeft + 5, menuTop + 4, right - menuLeft - 10, 15, Component.literal("Search languages"));
        search.setHint(Component.literal("Search languages"));
        search.setMaxLength(48);
        search.setResponder(query -> {
            String needle = query.strip().toLowerCase(Locale.ROOT);
            results = LANGUAGES.stream().filter(language -> display(language).toLowerCase(Locale.ROOT).contains(needle)
                    || LanguageManager.translate(display(language)).toLowerCase(Locale.ROOT).contains(needle)).toList();
            first = selected = 0;
        });
    }

    public void draw(GuiGraphicsExtractor g) {
        var identity = VibeFabric.IDENTITY;
        if (identity == null) return;
        g.nextStratum();
        button(g, left, y, split - 2, y + 15, "Translate " + (identity.isOutgoingChatTranslated() ? "On" : "Off"),
                identity.isOutgoingChatTranslated());
        button(g, split, y, right, y + 15, "To " + display(identity.getOutgoingChatLanguage()) + (open ? " ▾" : " ▴"), open);
        if (hit(g.mouseX(), g.mouseY(), left, y, split - 2, y + 15))
            g.setTooltipForNextFrame(client.font, Component.literal("Outgoing messages are sent to Google Translate when enabled"),
                    g.mouseX(), g.mouseY());
        if (open) {
            LegacyMenuPaint.hudGlass(g, menuLeft, menuTop, right - menuLeft, y - 3 - menuTop,
                    7, MenuBackdrops.lavaAccent(), .94f, true, 862);
            search.extractRenderState(g);
            for (int i = first; i < Math.min(first + page, results.size()); i++) {
                int row = menuTop + 21 + (i - first) * ROW_HEIGHT;
                button(g, menuLeft + 3, row, right - 3, row + ROW_HEIGHT, display(results.get(i)), selected == i);
            }
            if (results.isEmpty()) g.text(client.font, "No languages found", menuLeft + 6, menuTop + 23, 0xffc7cfdf, true);
        } else if (!status.isEmpty()) {
            String clipped = client.font.plainSubstrByWidth(status, right - 14);
            int x = right - client.font.width(clipped) - 8;
            g.fill(x, y - 16, right, y - 2, 0xe0171c29);
            g.text(client.font, clipped, x + 4, y - 13, request == null ? 0xffffb3ae : 0xffe6edf9, true);
        }
    }

    private void button(GuiGraphicsExtractor g, int x, int top, int end, int bottom, String label, boolean selected) {
        boolean hover = hit(g.mouseX(), g.mouseY(), x, top, end, bottom);
        LegacyMenuPaint.glass(g, x, top, end - x, bottom - top, MenuBackdrops.lavaAccent(), selected, hover ? 1 : 0);
        String text = client.font.plainSubstrByWidth(LanguageManager.translate(label), Math.max(0, end - x - 8));
        g.text(client.font, text, x + (end - x - client.font.width(text)) / 2,
                top + (bottom - top - client.font.lineHeight) / 2, Glass.TEXT, true);
    }

    public boolean click(MouseButtonEvent event, boolean doubleClick) {
        var identity = VibeFabric.IDENTITY;
        if (identity == null) return false;
        double x = event.x(), my = event.y();
        if (hit(x, my, left, y, split - 2, y + 15)) {
            if (event.isLeftMouse()) {
                identity.setOutgoingChatTranslated(!identity.isOutgoingChatTranslated());
                setOpen(false);
                invalidate();
            }
            return true;
        }
        if (hit(x, my, split, y, right, y + 15)) {
            if (event.isLeftMouse()) {
                setOpen(!open);
                if (open) {
                    search.setValue("");
                    selected = Math.max(0, results.indexOf(identity.getOutgoingChatLanguage()));
                    first = Math.min(selected, Math.max(0, results.size() - page));
                }
            }
            return true;
        }
        if (open && hit(x, my, menuLeft, menuTop, right, y - 3)) {
            if (event.isLeftMouse()) {
                int row = (int)my - menuTop - 21;
                if (row < 0) search.mouseClicked(event, doubleClick);
                else select(first + row / ROW_HEIGHT);
            }
            return true;
        }
        if (event.isLeftMouse()) setOpen(false);
        return false;
    }

    public boolean scroll(double x, double my, double dy) {
        if (!open || !hit(x, my, menuLeft, menuTop, right, y - 3)) return false;
        first = Math.clamp(first - (int)Math.signum(dy) * 2, 0, Math.max(0, results.size() - page));
        if (!results.isEmpty()) selected = Math.clamp(selected, first, Math.min(results.size(), first + page) - 1);
        return true;
    }

    public boolean key(KeyEvent event) {
        if (!open) return false;
        if (event.isEscape()) setOpen(false);
        else if (event.isConfirmation()) select(selected);
        else if ((event.isUp() || event.isDown()) && !results.isEmpty()) {
            selected = Math.clamp(selected + (event.isUp() ? -1 : 1), 0, results.size() - 1);
            first = Math.clamp(first, Math.max(0, selected - page + 1), selected);
        } else search.keyPressed(event);
        return true;
    }

    public boolean type(CharacterEvent event) { return open && search.charTyped(event); }
    public boolean preedit(PreeditEvent event) { return open && search.preeditUpdated(event); }

    private void select(int index) {
        if (index >= results.size()) return;
        VibeFabric.IDENTITY.setOutgoingChatLanguage(results.get(index));
        setOpen(false);
        invalidate();
    }

    private void setOpen(boolean value) {
        if (open == value) return;
        open = value;
        input.setFocused(!value);
        search.setFocused(value);
    }

    public boolean submit(String normalized, java.util.function.Consumer<String> send) {
        var identity = VibeFabric.IDENTITY;
        if (identity == null || !identity.isOutgoingChatTranslated() || !plainMessage(normalized) || client.player == null) return false;
        if (request != null) return true;
        var screen = client.gui.screen();
        var connection = client.getConnection();
        var world = client.level;
        String target = identity.getOutgoingChatLanguage(), draft = input.getValue();
        var pending = ChatTranslator.translate(normalized, target);
        request = pending;
        status = "Translating…";
        pending.whenComplete((result, error) -> client.execute(() -> {
            if (request != pending) return;
            request = null;
            status = "";
            if (client.gui.screen() != screen || client.level != world || client.getConnection() != connection
                    || !draft.equals(input.getValue()) || !identity.isOutgoingChatTranslated()
                    || !target.equals(identity.getOutgoingChatLanguage())) return;
            if (error != null) status = ChatTranslator.failureMessage(error);
            else {
                String translated = clean(result);
                if (!plainMessage(translated)) status = "The service did not return a valid chat message.";
                else if (translated.length() > 256) status = "Translation is too long. Shorten your message and retry.";
                else send.accept(translated);
            }
        }));
        return true;
    }

    public void invalidate() {
        var pending = request;
        request = null;
        status = "";
        if (pending != null) pending.cancel(false);
    }

    static String clean(String text) {
        return StringUtil.filterText(StringUtil.stripColor(text).replaceAll("[\\s\\p{Cntrl}]+", " ")).strip();
    }

    private static boolean plainMessage(String text) { return !text.isBlank() && !text.startsWith("/") && !text.startsWith("."); }
    private static String display(String language) { return ChatTranslator.DEFAULT_TARGET.equals(language) ? "Chinese (Simplified)" : language; }
    private static boolean hit(double x, double y, int left, int top, int right, int bottom) {
        return x >= left && x < right && y >= top && y < bottom;
    }
}
