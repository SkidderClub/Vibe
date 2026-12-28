package dev.vibe.extension.clickgui;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.screen.ClickGui;
import dev.vibe.fabric.screen.Glass;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

final class FuturisticDesign extends PanelDesign {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd MMM  HH:mm");

    FuturisticDesign() { super(Glass.Theme.FUTURISTIC, 0xe9182240, 0xaa3e88b7, TEXT, VibeFabric.MODULES.primaryColor.argb()); }

    @Override public boolean grid() { return true; }
    @Override public int columnWidth(int viewport, int categories) { return Math.min(176, viewport - 24); }
    @Override public int headerHeight() { return 24; }
    @Override public int rowHeight() { return 20; }
    @Override public int columnRadius() { return 9; }
    @Override public int columnTop(int height) { return 42; }
    @Override public int columnInset() { return 5; }
    @Override public int columnMargin() { return 23; }
    @Override public boolean keySuffix() { return true; }
    @Override public boolean textSwitches() { return true; }
    @Override public boolean cyclesChoices() { return true; }
    @Override public int settingHeight(Option option, int fallback) { return fallback; }
    @Override public int choiceHeight(Option option, int fallback) { return 13; }

    @Override public void background(GuiGraphicsExtractor g, int width, int height) { fill(g, 0, 0, width, height, 0xd00a1020); }

    @Override public void backgroundDetail(GuiGraphicsExtractor g, int width, int height) {
        for (int x = 0; x < width; x += 36) fill(g, x, 0, 1, height, 0x1100ffff);
        for (int y = 0; y < height; y += 36) fill(g, 0, y, width, 1, 0x1100ffff);
        int scanY = 42 + (int)((System.currentTimeMillis() / 18L) % Math.max(1, height - 42));
        fill(g, 0, scanY, width, 1, alpha(legacyAccent(.55f), 42));
    }

    @Override public void header(GuiGraphicsExtractor g, ClickGui gui) {
        var client = Minecraft.getInstance();
        int width = gui.width;
        Glass.round(g, 10, 6, width - 20, 32, 10, 0xff26334a);
        Glass.round(g, 11, 7, width - 22, 30, 9, 0xff0a1020);
        String identity = VibeFabric.IDENTITY.isConfigured() ? VibeFabric.IDENTITY.getGamertag() : client.getUser().getName();
        String head = "Vibe v" + ClickGui.VERSION + "  |  " + identity + "  |  " + client.getFps() + " FPS";
        String details = TIME.format(LocalDateTime.now()) + "  |  LMB toggle  |  RMB settings  |  MMB bind";
        g.centeredText(client.font, client.font.plainSubstrByWidth(head, width - 27), width / 2, 10, text);
        g.centeredText(client.font, client.font.plainSubstrByWidth(details, width - 27), width / 2, 22, muted);
    }

    @Override public void column(GuiGraphicsExtractor g, int x, int y, int w, int h, String category) {
        Glass.round(g, x - 2, y - 2, w + 4, h + 4, 11, 0xd5060b14);
        Glass.round(g, x, y, w, h, 9, 0xff283a58);
        Glass.round(g, x + 1, y + 1, w - 2, h - 2, 8, 0xc80c172a);
    }

    @Override protected void columnHeader(GuiGraphicsExtractor g, String title, String detail, int x, int y, int w, int h, int tint, String group) {
        g.enableScissor(x, y, x + w, y + h);
        Glass.round(g, x + 1, y + 1, w - 2, h + (detail.equals("+") ? 0 : 9), 8, 0xd5122845);
        g.disableScissor();
        nativeText(g, title.toUpperCase(Locale.ROOT), x + 10, y, w - 17, h, text);
    }

    @Override protected void columnRow(GuiGraphicsExtractor g, String label, String detail, int x, int y, int w, int h, float enabled, boolean hot, int tint) {
        Glass.round(g, x, y, w, h - 1, 6, enabled > .5f ? alpha(tint, 105) : hot ? 0xff1b304d : 0xf9112036);
        int suffix = Minecraft.getInstance().font.width(detail);
        nativeText(g, label, x + 7, y, w - 14 - suffix, h, text);
        nativeText(g, detail, x + w - suffix - 5, y, suffix, h, muted);
    }

    @Override public void settingBlock(GuiGraphicsExtractor g, int x, int y, int w, int h) { Glass.round(g, x, y, w, h, 5, 0xfa0a1628); }

    @Override protected void paintToggle(GuiGraphicsExtractor g, String label, int x, int y, int w, int h, boolean on, float animation, int tint, String group) {
        nativeText(g, label, x, y, w, h, on ? legacyAccent(0) : 0xff667995);
    }
}
