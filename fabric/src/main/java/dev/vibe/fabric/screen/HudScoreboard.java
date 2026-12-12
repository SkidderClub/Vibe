package dev.vibe.fabric.screen;

import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.setting.ColorSetting;
import dev.vibe.setting.NumberSetting;
import java.awt.Color;
import java.util.Comparator;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.numbers.StyledFormat;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.TeamColor;

final class HudScoreboard {
    private static final String DOMAIN = "bipas.gay";
    private static final Component SAMPLE_TITLE = Component.literal("VIBE").withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD);
    private static final List<Row> SAMPLE = List.of(
            sample("Map: ", "Lobby", 4), sample("Players: ", "12", 3), sample("Kills: ", "3", 2),
            new Row(Component.literal("vibe.client").withStyle(ChatFormatting.GRAY), Component.literal("1").withStyle(ChatFormatting.RED)));
    private final Option replace = Option.toggle("Replace Scoreboard Server", false);
    private final Option mode = Option.choice("Scoreboard Domain Color Mode", "Static", "Static", "Fade", "Rainbow").when(replace::on);
    private final Option color = Option.legacy(new ColorSetting("Scoreboard Domain Color", 0xffffffff, replace::on));
    private final Option secondary = Option.legacy(new ColorSetting("Scoreboard Domain Fade Color", 0xffa855f7,
            () -> replace.on() && mode.value().equals("Fade")));
    private final Option speed = Option.legacy(new NumberSetting("Scoreboard Domain Speed", 1, .1, 5, .1,
            () -> replace.on() && !mode.value().equals("Static")));
    private final Option saturation = Option.legacy(new NumberSetting("Scoreboard Domain Saturation", .8, 0, 1, .05,
            () -> replace.on() && mode.value().equals("Rainbow")));
    final List<Option> options = List.of(replace, mode, color, secondary, speed, saturation);
    final HudLayout.Element element = new HudLayout.Element("Scoreboard", -2, -2, 100, 48, true);
    private List<Row> rows = SAMPLE;
    private Component title = SAMPLE_TITLE;

    private static Row sample(String name, String value, int points) {
        return new Row(Component.literal(name).append(Component.literal(value).withStyle(ChatFormatting.GREEN)),
                Component.literal(Integer.toString(points)).withStyle(ChatFormatting.RED));
    }

    void measurePreview(Minecraft client, int width) {
        Objective objective = null;
        if (client.level != null && client.player != null) {
            var board = client.level.getScoreboard();
            var team = board.getPlayersTeam(client.player.getScoreboardName());
            var slot = team == null ? null : team.getColor().map(TeamColor::displaySlot).orElse(null);
            if (slot != null) objective = board.getDisplayObjective(slot);
            if (objective == null) objective = board.getDisplayObjective(DisplaySlot.SIDEBAR);
        }
        measure(client.font, objective, width, true);
    }

    private void measure(Font font, Objective objective, int viewport, boolean preview) {
        rows = List.of();
        if (objective != null) {
            var board = objective.getScoreboard();
            var format = objective.numberFormatOrDefault(StyledFormat.SIDEBAR_DEFAULT);
            rows = board.listPlayerScores(objective).stream()
                    .filter(row -> !row.owner().startsWith("#"))
                    .sorted(Comparator.comparingInt(PlayerScoreEntry::value).reversed()
                            .thenComparing(PlayerScoreEntry::owner, String.CASE_INSENSITIVE_ORDER))
                    .limit(15)
                    .map(row -> new Row(PlayerTeam.formatNameForTeam(board.getPlayerTeam(row.owner()), row.ownerName()),
                            row.formatValue(format))).toList();
            title = objective.getDisplayName();
        }
        if (rows.isEmpty() && preview) {
            rows = SAMPLE;
            title = SAMPLE_TITLE;
        }
        if (replace.on()) title = Component.literal(DOMAIN);
        int width = font.width(title);
        for (Row row : rows) width = Math.max(width, font.width(row.name) + font.width(" ") + font.width(row.value));
        element.setSize(Math.min(width + 8, Math.max(8, (int)(viewport / element.scale()))), (rows.size() + 1) * font.lineHeight + 3);
    }

    void drawLive(GuiGraphicsExtractor graphics, Minecraft client, Objective objective) {
        measure(client.font, objective, graphics.guiWidth(), false);
        if (rows.isEmpty()) return;
        graphics.pose().pushMatrix().translate(element.x(graphics.guiWidth()), element.y(graphics.guiHeight())).scale(element.scale());
        try { draw(graphics, client.font); }
        finally { graphics.pose().popMatrix(); }
    }

    void draw(GuiGraphicsExtractor g, Font font) {
        int width = element.baseWidth();
        HudPrimitives.surface(g, element, 0, 0, width, element.baseHeight());
        int max = width - 8;
        var heading = font.substrByWidth(title, max);
        int x = 2 + (max - font.width(heading)) / 2;
        if (!replace.on()) g.text(font, Language.getInstance().getVisualOrder(heading), x, 1, 0xffffffff, false);
        else {
            long now = System.currentTimeMillis();
            for (int i = 0; i < DOMAIN.length(); i++) {
                String letter = DOMAIN.substring(i, i + 1);
                int ink = colorAt(now, i);
                if (x + font.width(letter) > width - 2) break;
                if ((ink >>> 24) >= 4) g.text(font, letter, x, 1, ink, false);
                x += font.width(letter);
            }
        }
        int y = font.lineHeight + 3;
        for (Row row : rows) {
            int valueWidth = font.width(row.value);
            var name = font.substrByWidth(row.name, Math.max(0, width - valueWidth - 6));
            g.text(font, Language.getInstance().getVisualOrder(name), 2, y, 0xffffffff, false);
            g.text(font, row.value, width - 3 - valueWidth, y, 0xffffffff, true);
            y += font.lineHeight;
        }
    }

    private int colorAt(long time, int index) {
        if (mode.value().equals("Static")) return color.argb();
        double phase = Math.floorMod(time, 600000L) * speed.decimal() / 6000 + index * .065;
        if (mode.value().equals("Rainbow"))
            return color.argb() & 0xff000000 | Color.HSBtoRGB((float)(phase % 1), (float)saturation.decimal(), 1) & 0xffffff;
        return ClickThemeDesign.mix(color.argb(), secondary.argb(), (float)(.5 + .5 * Math.sin(phase * Math.PI * 2)));
    }

    private record Row(Component name, Component value) { }
}
