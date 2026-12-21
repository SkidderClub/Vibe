package dev.vibe.fabric.screen;

import dev.vibe.chat.ChatTranslator;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.language.LanguageManager;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSink;
import net.minecraft.util.StringDecomposer;

/** Hover actions for the lines Minecraft actually drew, including scaled Custom Chat. */
public final class ChatActions {
    public interface History {
        boolean vibe$remove(GuiMessage.Line line, boolean single);
    }

    public interface Access extends History {
        int vibe$lineWidth();
    }

    private record Row(GuiMessage.Line line, float left, int top, int bottom, int actionsX, int size) { }
    private static final String[] ICONS = {"copy", "delete", "translate"};
    private static final int[] ICON_SIZES = {9, 9, 32};
    private static final String[][] HELP = {
            {"Copy message", "Ctrl-click for this line", "Alt-click to include formatting"},
            {"Remove from local history", "Ctrl-click for this line"},
            {"Translate message", "Sends this text to Google Translate"}
    };
    private static final List<Row> ROWS = new ArrayList<>();
    private static GuiGraphicsExtractor graphics;
    private static int chatWidth;
    private static Object screen;

    private ChatActions() { }

    public static int lineWidth(Minecraft client) {
        return ((Access)client.gui.hud.getChat()).vibe$lineWidth();
    }

    public static void begin(GuiGraphicsExtractor extractor, int width) {
        graphics = extractor;
        chatWidth = width;
        screen = Minecraft.getInstance().gui.screen();
        ROWS.clear();
    }

    public static void row(GuiMessage.Line line, int top, int bottom) {
        if (graphics == null) return;
        var client = Minecraft.getInstance();
        var pose = graphics.pose();
        float left = pose.m20() - 4 * pose.m00();
        int y1 = Math.round(pose.m21() + top * pose.m11());
        int y2 = Math.round(pose.m21() + bottom * pose.m11());
        int size = Math.max(5, y2 - y1);
        int x = Math.min(Math.round(pose.m20() + (chatWidth + 7) * pose.m00()),
                client.getWindow().getGuiScaledWidth() - 3 * (size + 1) - 2);
        ROWS.add(new Row(line, left, y1, y2, x, size));
    }

    public static void end() {
        var g = graphics;
        graphics = null;
        Row row = hovered(g.mouseX(), g.mouseY());
        if (row == null) return;
        var client = Minecraft.getInstance();
        for (int i = 0; i < ICONS.length; i++) {
            int x = row.actionsX + i * (row.size + 1);
            boolean hot = g.mouseX() >= x && g.mouseX() < x + row.size;
            g.fill(x, row.top, x + row.size, row.bottom, hot ? 0x8068738a : 0xaa131721);
            g.blit(GuiPipeline.TEXTURED, Identifier.fromNamespaceAndPath("vibe", "textures/chat/" + ICONS[i] + ".png"),
                    x, row.top, 0, 0, row.size, row.bottom - row.top, ICON_SIZES[i], ICON_SIZES[i],
                    ICON_SIZES[i], ICON_SIZES[i]);
            if (hot) g.setComponentTooltipForNextFrame(client.font,
                    java.util.Arrays.stream(HELP[i]).map(LanguageManager::translate).<Component>map(Component::literal).toList(),
                    g.mouseX(), g.mouseY());
        }
    }

    private static Row hovered(double x, double y) {
        if (screen != Minecraft.getInstance().gui.screen()) return null;
        for (Row row : ROWS)
            if (y >= row.top && y < row.bottom && x >= Math.min(row.left, row.actionsX)
                    && x < row.actionsX + 3 * (row.size + 1)) return row;
        return null;
    }

    public static boolean click(Minecraft client, MouseButtonEvent event) {
        if (!event.isLeftMouse()) return false;
        Row row = hovered(event.x(), event.y());
        if (row == null || event.x() < row.actionsX) return false;
        int offset = (int)(event.x() - row.actionsX);
        if (offset % (row.size + 1) >= row.size) return false;
        boolean single = event.hasControlDownWithQuirk();
        switch (offset / (row.size + 1)) {
            case 0 -> client.keyboardHandler.setClipboard(copy(client, row.line, single, event.hasAltDown()));
            case 1 -> {
                if (((Access)client.gui.hud.getChat()).vibe$remove(row.line, single)) ROWS.clear();
            }
            case 2 -> translate(client, row.line);
            default -> { return false; }
        }
        return true;
    }

    private static String copy(Minecraft client, GuiMessage.Line line, boolean single, boolean formatting) {
        StringBuilder text = new StringBuilder();
        Style[] previous = {null};
        FormattedCharSink sink = (index, style, value) -> {
            if (formatting && !style.equals(previous[0])) {
                appendFormatting(text, style);
                previous[0] = style;
            }
            text.appendCodePoint(value);
            return true;
        };
        if (single) line.content().accept(sink);
        else StringDecomposer.iterateFormatted(VibeFabric.MODULES.nameProtect.protect(client, line.parent().content(), true),
                Style.EMPTY, sink);
        return text.toString();
    }

    private static void appendFormatting(StringBuilder text, Style style) {
        text.append(ChatFormatting.RESET);
        if (style.getColor() != null) {
            String hex = String.format("%06x", style.getColor().getValue());
            text.append("§x");
            for (int i = 0; i < hex.length(); i++) text.append('§').append(hex.charAt(i));
        }
        if (style.isBold()) text.append(ChatFormatting.BOLD);
        if (style.isItalic()) text.append(ChatFormatting.ITALIC);
        if (style.isUnderlined()) text.append(ChatFormatting.UNDERLINE);
        if (style.isStrikethrough()) text.append(ChatFormatting.STRIKETHROUGH);
        if (style.isObfuscated()) text.append(ChatFormatting.OBFUSCATED);
    }

    private static void translate(Minecraft client, GuiMessage.Line line) {
        var world = client.level;
        if (world == null) return;
        String language = LanguageManager.selectedLanguage();
        if (!ChatTranslator.supports(language)) language = "English";
        ChatTranslator.translate(copy(client, line, false, false), language)
                .whenComplete((result, error) -> client.execute(() -> {
                    if (client.level != world) return;
                    String text = error == null ? LanguageManager.translate("Translation") + "  " + ChatTranslation.clean(result)
                            : LanguageManager.translate(ChatTranslator.failureMessage(error));
                    client.gui.hud.getChat().addClientSystemMessage(VibeChat.tag().append(" » ").append(text));
                }));
    }
}
