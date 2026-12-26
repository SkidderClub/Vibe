package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.screen.HudLayout.Element;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.joml.Matrix3x2f;

/** Styling and positioning for native overlays. Inventory items and chat input remain native. */
public final class HudOverlays {
    private static GuiGraphicsExtractor chatGraphics;
    private static int chatLeft, chatTop, chatRight, chatBottom, chatOpacity;

    private HudOverlays() { }

    public static boolean active(Element element) {
        Minecraft client = Minecraft.getInstance();
        return element.enabled() && client.player != null && !(client.gui.screen() instanceof HudEditor);
    }

    /** The editor draws its own copy, so the native one underneath is left out. */
    public static boolean edited(Element element) {
        return element.enabled() && Minecraft.getInstance().gui.screen() instanceof HudEditor;
    }

    public static int chatWidth() { return VibeFabric.HUD.chatStyle.width.getInt(); }
    public static int chatHeight() { return VibeFabric.HUD.chatStyle.height.getInt(); }
    public static int chatLineHeight() { return VibeFabric.HUD.chatStyle.lineHeight.getInt(); }
    public static boolean chatScrollbar() { return VibeFabric.HUD.chatStyle.scrollbar.isEnabled(); }
    public static int chatAccent() { return VibeFabric.HUD.chatStyle.accent.getArgb(); }
    public static boolean longerHistory() { return VibeFabric.HUD.chat.enabled() && VibeFabric.HUD.chatStyle.extendedHistory.isEnabled(); }

    public static float chatFade(int age) {
        var chat = VibeFabric.HUD.chatStyle;
        if (!chat.fade.isEnabled()) return 1f;
        float fade = Math.clamp((1 - age / (chat.fadeSeconds.getFloat() * 20)) * 10, 0, 1);
        return fade * fade;
    }

    public static float chatTextOpacity(float nativeOpacity) {
        return nativeOpacity * VibeFabric.HUD.chatStyle.opacity.getFloat() * (VibeFabric.HUD.chatStyle.text.getAlpha() / 255f);
    }

    public static net.minecraft.util.FormattedCharSequence chatText(net.minecraft.util.FormattedCharSequence text) {
        var chat = VibeFabric.HUD.chatStyle;
        return sink -> text.accept((index, style, value) -> {
            if (!chat.keepColors.isEnabled() || style.getColor() == null) style = style.withColor(chat.text.getArgb() & 0x00ffffff);
            if (!chat.shadow.isEnabled() && !VibeChat.animated(style))
                style = style.withShadowColor(net.minecraft.network.chat.Style.NO_SHADOW);
            return sink.accept(index, style, value);
        });
    }

    public static void chatPosition(Matrix3x2f pose, int height) {
        Element chat = VibeFabric.HUD.chat;
        int width = MenuScale.hudWidth();
        float y = chat.bottomAnchored() ? -8 : chat.y(height) + chatHeight() * chat.scale() - (height - 40);
        pose.translate(chat.x(width), y);
    }

    public static void beginChat(GuiGraphicsExtractor graphics) {
        chatGraphics = graphics;
        chatTop = Integer.MAX_VALUE;
        chatBottom = Integer.MIN_VALUE;
        chatOpacity = 0;
    }

    public static boolean collectChatRow(GuiGraphicsExtractor graphics, int left, int top, int right, int bottom, int color) {
        if (graphics != chatGraphics || left != -4) return false;
        chatLeft = left;
        chatRight = right;
        chatTop = Math.min(chatTop, top);
        chatBottom = Math.max(chatBottom, bottom);
        chatOpacity = Math.max(chatOpacity, color >>> 24);
        return true;
    }

    public static void endChatRows() {
        var graphics = chatGraphics;
        chatGraphics = null;
        if (graphics == null || chatBottom <= chatTop || chatOpacity == 0) return;
        if (VibeFabric.HUD.chat.xp()) {
            XpTheme.window(graphics, "Chat", chatLeft - XpTheme.BORDER, chatTop - 2 - XpTheme.TITLE,
                    chatRight - chatLeft, chatBottom - chatTop + 4, false);
            return;
        }
        chatPanel(graphics, chatLeft, chatTop - 2, chatRight - chatLeft, chatBottom - chatTop + 4,
                Math.min(1, chatOpacity / 128f));
    }

    public static void chatInput(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
        if (VibeFabric.HUD.chat.xp()) {
            graphics.fill(x, y, x + width, y + height, 0xff17386d);
            XpTheme.bevel(graphics, x, y, width, height, true);
            return;
        }
        chatPanel(graphics, x, y, width, height, 1);
    }

    private static void chatPanel(GuiGraphicsExtractor graphics, int x, int y, int w, int h, float fade) {
        var settings = VibeFabric.HUD.chatStyle;
        panel(graphics, VibeFabric.HUD.chat, settings, x, y, w, h, settings.opacity.getFloat() * fade);
    }

    static void panel(GuiGraphicsExtractor graphics, Element element, dev.vibe.hud.OverlaySettings settings,
                      int x, int y, int w, int h, float opacity) {
        if (element.xp()) return;
        String theme = element.theme();
        if (theme.equals("Transparent")) return;
        if (Metro.on(element)) {
            Metro.hud(graphics, element, settings.accent.getArgb(), x, y, w, h, opacity);
            return;
        }
        int radius = theme.equals("Skeet") ? 1 : settings.radius.getInt();
        if (theme.equals("Lavalamp") || theme.equals("LiquidGlass"))
            LegacyMenuPaint.hudGlass(graphics, x, y, w, h, radius, settings.accent.getArgb(), opacity,
                    theme.equals("Lavalamp"), 31 * (31 * element.name.hashCode() + x) + y);
        else Glass.round(graphics, x, y, w, h, radius,
                ClickThemeDesign.alpha(settings.background.getArgb(), Math.round(settings.background.getAlpha() * opacity)));
        if (settings.border.isEnabled() && !theme.equals("Lavalamp"))
            Glass.roundOutline(graphics, x, y, w, h, radius, 1, ClickThemeDesign.alpha(settings.accent.getArgb(), Math.round(90 * opacity)));
        if (theme.equals("Skeet") && w > 4)
            graphics.fill(x + 2, y + 2, x + w - 2, y + 3, ClickThemeDesign.alpha(settings.accent.getArgb(), Math.round(settings.accent.getAlpha() * opacity)));
    }

    static void preview(GuiGraphicsExtractor graphics, Minecraft client, Element element) {
        switch (element.name) {
            case "Custom Chat" -> {
                var style = VibeFabric.HUD.chatStyle;
                int lineHeight = style.lineHeight.getInt(), top = element.baseHeight() - 2 * lineHeight - 12;
                int textY = top + 6 + (lineHeight - 7) / 2;
                chatPanel(graphics, 0, top, element.baseWidth(), 2 * lineHeight + 12, 1);
                int argb = ClickThemeDesign.alpha(style.text.getArgb(), Math.round(style.text.getAlpha() * style.opacity.getFloat()));
                graphics.text(client.font, "Alex: Anyone up for a game?", 6, textY, argb, style.shadow.isEnabled());
                graphics.text(client.font, "Steve: Ready when you are.", 6, textY + lineHeight, argb, style.shadow.isEnabled());
            }
            case "Custom Hotbar" -> VibeFabric.HUD.customHotbar.preview(graphics, client);
            case "Custom Health" -> VibeFabric.HUD.customHealth.preview(graphics, client);
            case "Custom Tab" -> VibeFabric.HUD.customTab.preview(graphics, client);
            default -> { }
        }
    }

}
