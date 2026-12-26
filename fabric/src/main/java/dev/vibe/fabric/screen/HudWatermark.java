package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.hud.ServerTickRate;
import dev.vibe.hud.WatermarkSettings;
import dev.vibe.setting.StringSetting;
import java.awt.Color;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Legacy Watermark settings, run layout and Novoline lettering. */
final class HudWatermark {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm");
    private static final LegacyMenuFont NOVOLINE = LegacyMenuFont.asset("novoline/SF.ttf", 10);
    final HudLayout.Element element = new HudLayout.Element("Watermark", 9, 9, 115, 26, true, "Vibe",
            "Vibe", "Skeet", "LiquidGlass", "Lavalamp", "Windows 8", "Wii", "Novoline");
    private final Option outline = Option.toggle("Watermark Outline", true);
    private final Option details = Option.multi("Watermark Details",
            List.of("Version", "FPS", "TPS", "Speed", "Coordinates", "Date", "Time", "Username"), List.of("Version", "FPS"));
    private final Option text = Option.legacy(new StringSetting("Watermark Text", "Vibe", 24, null));
    private final WatermarkSettings style = new WatermarkSettings(option -> option);
    final List<Option> options;
    private final List<Piece> pieces = new ArrayList<>();
    private long second = Long.MIN_VALUE;
    private String date = "", time = "", clock = "";
    private String version;

    HudWatermark() {
        var all = new ArrayList<>(List.of(outline, details, text));
        style.all.stream().map(Option::legacy).forEach(all::add);
        options = List.copyOf(all);
    }

    void measure(Minecraft client, int viewport, boolean preview) {
        long now = System.currentTimeMillis() / 1000;
        if (second != now) {
            second = now;
            LocalDateTime local = LocalDateTime.now();
            date = DATE.format(local);
            time = TIME.format(local);
            clock = CLOCK.format(local);
        }
        if (element.theme().equals("Novoline")) {
            int width = (int)Math.ceil(NOVOLINE.width(text.value()) + (details.selected("Time")
                    ? NOVOLINE.width(" (" + clock + ")") + 2 : 0)) + 2;
            element.setSize(width, 14);
            return;
        }
        pieces.clear();
        int max = Math.max(30, (int)((viewport - 18) / element.scale()) - 20);
        Font font = client.font;
        boolean xp = element.xp();
        String title = xp ? XpTheme.BOLD.fit(text.value(), max) : font.plainSubstrByWidth(text.value(), max);
        pieces.add(new Piece(title, 0, 0, Kind.TITLE));
        int cursor = pieceWidth(font, pieces.getFirst()), height = 0, width = 0;
        String separator = style.separatorText();
        int gap = xp ? (int)Math.ceil(XpTheme.TEXT.width(separator)) : font.width(separator);
        var tags = tags(client, preview);
        for (int i = 0; i < tags.size(); i++) {
            String value = tags.get(i);
            String tag = xp ? XpTheme.TEXT.fit(value, max) : font.plainSubstrByWidth(value, max);
            int advance = xp ? (int)Math.ceil(XpTheme.TEXT.width(tag)) : font.width(tag);
            if (cursor + gap + advance > max) {
                width = Math.max(width, cursor);
                cursor = 0;
                height += 12;
            } else {
                pieces.add(new Piece(separator, cursor, height, Kind.SEPARATOR));
                cursor += gap;
            }
            pieces.add(new Piece(tag, cursor, height, Kind.TAG));
            cursor += advance;
        }
        element.setSize(Math.max(width, cursor) + 20, height + 26);
    }

    private List<String> tags(Minecraft client, boolean preview) {
        var tags = new ArrayList<String>(8);
        if (details.selected("Version")) {
            if (version == null) version = FabricLoader.getInstance().getModContainer("vibe").orElseThrow()
                    .getMetadata().getVersion().getFriendlyString();
            tags.add("v" + version);
        }
        if (details.selected("FPS")) tags.add(client.getFps() + " fps");
        if (details.selected("TPS")) {
            double tps = preview || client.hasSingleplayerServer() ? 20
                    : ServerTickRate.value(client.getConnection(), System.nanoTime() / 1_000_000L);
            tags.add(Double.isNaN(tps) ? "-- tps" : String.format(Locale.ROOT, "%.1f tps", tps));
        }
        if (details.selected("Speed")) {
            var p = client.player;
            double speed = p == null ? 0 : Math.hypot(p.getX() - p.xo, p.getZ() - p.zo) * 20;
            tags.add(String.format(Locale.ROOT, "%.1f b/s", preview ? 4.3 : speed));
        }
        if (details.selected("Coordinates")) {
            var pos = client.player == null ? null : client.player.blockPosition();
            tags.add(pos == null ? "0, 64, 0" : pos.getX() + ", " + pos.getY() + ", " + pos.getZ());
        }
        if (details.selected("Date")) tags.add(date);
        if (details.selected("Time")) tags.add(time);
        if (details.selected("Username"))
            tags.add(net.minecraft.ChatFormatting.stripFormatting(
                    VibeFabric.MODULES.nameProtect.displayName(client, client.getUser().getName())));
        return tags;
    }

    private int pieceWidth(Font font, Piece piece) {
        return element.xp() ? (int)Math.ceil((piece.kind == Kind.TITLE ? XpTheme.BOLD : XpTheme.TEXT).width(piece.text))
                : font.width(piece.text);
    }

    void draw(GuiGraphicsExtractor graphics, Font font) {
        long now = System.currentTimeMillis();
        if (element.theme().equals("Novoline")) {
            drawNovoline(graphics, now);
            return;
        }
        var theme = Glass.Theme.from(element.theme());
        HudPrimitives.surface(graphics, element, 0, 0, element.baseWidth(), element.baseHeight());
        if (outline.on() && !element.xp() && theme != Glass.Theme.SKEET && !Metro.on(element) && theme != Glass.Theme.VIBE)
            Glass.roundOutline(graphics, 0, 0, element.baseWidth(), element.baseHeight(), theme.radius, 1,
                    ClickThemeDesign.alpha(Glass.activeAccent(theme), 118));
        int lines = pieces.isEmpty() ? 1 : pieces.getLast().y / 12 + 1;
        int top = (element.baseHeight() - (lines - 1) * 12 - 7) / 2;
        boolean shadowed = style.shadow.isEnabled() && !Metro.flat(element);
        graphics.pose().pushMatrix();
        // The half unit that whole coordinates lose in an even height.
        if (!element.xp()) HudPrimitives.shift(graphics, 0, (element.baseHeight() - (lines - 1) * 12 - 7) / 2f - top);
        int[] widths = new int[lines];
        for (Piece piece : pieces) widths[piece.y / 12] = piece.x + pieceWidth(font, piece);
        for (Piece piece : pieces) {
            int x = (element.baseWidth() - widths[piece.y / 12]) / 2 + piece.x, y = top + piece.y;
            if (element.xp()) {
                boolean title = piece.kind == Kind.TITLE;
                (title ? XpTheme.BOLD : XpTheme.TEXT).aligned(graphics, piece.text, x, y + 4,
                        title ? XpTheme.LINK : piece.kind == Kind.SEPARATOR ? 0xff807e76 : XpTheme.INK);
            } else if (piece.kind == Kind.TITLE) {
                style.client.draw(font::width, (glyph, gx, gy, ink) -> {
                    // The animated colours vanish on a coloured tile. The dark shadow pass stays as it is.
                    boolean shadow = Math.max(Math.max(ink >> 16 & 255, ink >> 8 & 255), ink & 255) < 0x48;
                    int color = shadow ? ink : Metro.accent(element, ink);
                    var pose = graphics.pose();
                    pose.pushMatrix().translate(gx, gy);
                    graphics.text(font, glyph, 0, 0, color, false);
                    pose.popMatrix();
                }, piece.text, x, y, 1, shadowed, now);
            } else {
                int color = (piece.kind == Kind.SEPARATOR ? style.separatorColor : style.tags).getArgb();
                if ((color >>> 24) >= 4) graphics.text(font, piece.text, x, y, color, shadowed);
            }
        }
        graphics.pose().popMatrix();
    }

    private void drawNovoline(GuiGraphicsExtractor graphics, long now) {
        int base = style.client.color.getArgb();
        float[] hsb = Color.RGBtoHSB(base >> 16 & 255, base >> 8 & 255, base & 255, null);
        float x = 1;
        String name = text.value();
        for (int i = 0, offset = 0; offset < name.length(); i++) {
            int end = name.offsetByCodePoints(offset, 1);
            String glyph = name.substring(offset, end);
            offset = end;
            float brightness = 1 - Math.abs((float)Math.sin((now - i * 300L) % 6000L / 6000F * Math.PI * 2) * .6F);
            novolineText(graphics, glyph, x, 1.5F, Color.HSBtoRGB(hsb[0], hsb[1], brightness));
            x += NOVOLINE.width(glyph);
        }
        if (details.selected("Time")) {
            x += 2;
            novolineText(graphics, "(", x, 1, 0xffaaaaaa);
            x += NOVOLINE.width("(");
            novolineText(graphics, clock, x, 1, 0xffffffff);
            novolineText(graphics, ")", x + NOVOLINE.width(clock), 1, 0xffaaaaaa);
        }
    }

    private static void novolineText(GuiGraphicsExtractor graphics, String text, float x, float y, int color) {
        NOVOLINE.draw(graphics, text, x + .5F, y + .5F, 0xff000000 | ((color & 0xfcfcfc) >> 2));
        NOVOLINE.draw(graphics, text, x, y, color);
    }

    private enum Kind { TITLE, TAG, SEPARATOR }
    private record Piece(String text, int x, int y, Kind kind) { }
}
