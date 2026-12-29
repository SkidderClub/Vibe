package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.mixin.TabTextAccess;
import dev.vibe.hud.OverlaySettings;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.locale.Language;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.level.GameType;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.ScoreHolder;

public final class HudTab {
    private static final Comparator<PlayerInfo> ORDER = Comparator
            .comparing((PlayerInfo player) -> player.getGameMode() == GameType.SPECTATOR)
            .thenComparing(player -> player.getTeam() == null ? "" : player.getTeam().getName())
            .thenComparing(player -> player.getProfile().name(), String.CASE_INSENSITIVE_ORDER);
    private final OverlaySettings.Tab settings = new OverlaySettings.Tab(setting -> setting);
    final List<Option> options = settings.all.stream().map(Option::legacy).toList();
    final HudLayout.Element element = new HudLayout.Element("Custom Tab", -1, 12, 182, 64, false,
            "Vibe", "Vibe", "Skeet", "LiquidGlass", "Lavalamp", "Windows 8", "Wii");
    private List<PlayerInfo> players = List.of();
    private Object session;
    private long nextRefresh;

    public static boolean keyToggle() { return VibeFabric.HUD.customTab.settings.toggle.isEnabled(); }

    public static void render(GuiGraphicsExtractor graphics, Minecraft client, float opening) {
        var tab = VibeFabric.HUD.customTab;
        var layout = tab.measure(client, graphics.guiWidth(), graphics.guiHeight(), tab.element.scale(), false);
        tab.element.setSize(layout.width, layout.height);
        int x = tab.element.x(graphics.guiWidth()), y = tab.element.y(graphics.guiHeight());
        graphics.pose().pushMatrix().translate(x, y - 8 * (1 - opening)).scale(tab.element.scale())
                .translate(layout.width / 2f, 0).scale(.96f + .04f * opening, opening).translate(-layout.width / 2f, 0);
        try {
            tab.element.beginWindow(graphics);
            HudOverlays.panel(graphics, tab.element, tab.settings, 0, 0, layout.width, layout.height, 1);
            tab.contents(graphics, client, layout, 0, 0, 1);
        } finally { graphics.pose().popMatrix(); }
    }

    void measurePreview(Minecraft client, int width, int height) {
        var layout = measure(client, width, height, element.scale(), true);
        element.setSize(layout.width, layout.height);
    }

    void preview(GuiGraphicsExtractor graphics, Minecraft client) {
        var layout = measure(client, MenuScale.hudWidth(), MenuScale.hudHeight(), element.scale(), true);
        HudOverlays.panel(graphics, element, settings, 0, 0, layout.width, layout.height, 1);
        contents(graphics, client, layout, 0, 0, 1);
    }

    Layout measure(Minecraft client, int width, int height, float scale, boolean preview) {
        refresh(client);
        int count = preview && players.isEmpty() ? 12 : players.size();
        int viewportW = Math.round(width / scale), viewportH = Math.round(height / scale);
        int columns = Math.max(1, Math.min(Math.min(settings.columns.getInt(), ceilDiv(count, settings.rows.getInt())), (viewportW - 24) / 80));
        int columnWidth = Math.min(settings.width.getInt(), Math.max(60, (viewportW - 24) / columns));
        int w = columns * columnWidth + 9, rowHeight = settings.rowHeight.getInt();
        var messages = (TabTextAccess)client.gui.hud.getTabList();
        var headerLines = split(client.font, dev.vibe.fabric.module.NameProtect.shown(messages.vibe$header()), w - 16, settings.header.isEnabled());
        var footerLines = split(client.font, dev.vibe.fabric.module.NameProtect.shown(messages.vibe$footer()), w - 16, settings.footer.isEnabled());
        int heading = settings.title.getValue().isEmpty() ? 0 : 18, linesHeight = (headerLines.size() + footerLines.size()) * 10;
        int maxRows = Math.max(1, Math.min(settings.rows.getInt(), (viewportH - 48 - heading - linesHeight) / rowHeight));
        int shown = Math.min(count, maxRows * columns), rows = Math.max(1, ceilDiv(shown, columns));
        int h = 12 + heading + linesHeight + rows * rowHeight + (shown < count ? 12 : 0);
        return new Layout(w, h, count, columnWidth, rowHeight, shown, rows, headerLines, footerLines, players);
    }

    void contents(GuiGraphicsExtractor g, Minecraft client, Layout layout, int x, int y, float opacity) {
        Font font = client.font;
        int text = HudPrimitives.alpha(settings.text.getArgb(), opacity), accent = HudPrimitives.alpha(settings.accent.getArgb(), opacity);
        boolean shadow = settings.shadow.isEnabled();
        int top = y + 6;
        if (!settings.title.getValue().isEmpty()) {
            g.text(font, settings.title.getValue() + "  " + layout.count, x + 7, top, text, shadow);
            top += 18;
        }
        for (var line : layout.header) { g.text(font, line, x + (layout.width - font.width(line)) / 2, top, text, shadow); top += 10; }
        var scoreboard = client.level == null ? null : client.level.getScoreboard();
        var objective = scoreboard == null || !settings.serverScores.isEnabled() ? null : scoreboard.getDisplayObjective(DisplaySlot.LIST);
        for (int i = 0; i < layout.shown; i++) {
            int row = i % layout.rows, xx = x + 6 + (i / layout.rows) * layout.columnWidth, yy = top + row * layout.rowHeight;
            int mid = yy + Glass.capTop(layout.rowHeight);
            PlayerInfo info = i < layout.players.size() ? layout.players.get(i) : null;
            g.fill(xx, yy, xx + layout.columnWidth - 3, yy + layout.rowHeight - 1,
                    HudPrimitives.alpha((row & 1) == 0 ? 0x242a3445 : 0x1218202c, opacity));
            int nameX = xx + 4, right = xx + layout.columnWidth - 7;
            if (settings.heads.isEnabled()) {
                PlayerFaceExtractor.extractRenderState(g, info == null ? DefaultPlayerSkin.getDefaultSkin() : info.getSkin(),
                        nameX, yy + (layout.rowHeight - 10) / 2, 10, HudPrimitives.alpha(0xffffffff, opacity));
                nameX += 14;
            }
            if (settings.ping.isEnabled()) {
                int ping = info == null ? 24 + i * 7 : info.getLatency();
                String label = ping < 0 ? "--" : ping + "ms";
                int color = ping < 0 ? 0xff8691a1 : ping < 100 ? 0xff80d8a3 : ping < 200 ? 0xffe4c57b : 0xfff28a8a;
                right -= font.width(label);
                g.text(font, label, right, mid, HudPrimitives.alpha(color, opacity), shadow);
                right -= 7;
            }
            if (objective != null && info != null) {
                var score = scoreboard.getPlayerScoreInfo(ScoreHolder.forNameOnly(info.getProfile().name()), objective);
                String value = Integer.toString(score == null ? 0 : score.value());
                right -= font.width(value);
                g.text(font, value, right, mid, accent, shadow);
                right -= 5;
            }
            var name = info == null ? Component.literal("Player" + (i + 1)) : client.gui.hud.getTabList().getNameForDisplay(info);
            g.text(font, Language.getInstance().getVisualOrder(font.substrByWidth(name, Math.max(1, right - nameX))), nameX, mid, text, shadow);
        }
        top += layout.rows * layout.rowHeight + 2;
        for (var line : layout.footer) { g.text(font, line, x + (layout.width - font.width(line)) / 2, top, text, shadow); top += 10; }
        if (layout.shown < layout.count) g.text(font, "+" + (layout.count - layout.shown) + " more players", x + 7, top, accent, shadow);
    }

    private void refresh(Minecraft client) {
        var connection = client.getConnection();
        long time = System.nanoTime();
        if (connection == session && time < nextRefresh) return;
        nextRefresh = time + 250_000_000L;
        session = connection;
        players = connection == null ? List.of() : dev.vibe.fabric.module.QualityOfLife.tab(
                connection.getListedOnlinePlayers()).stream().sorted(ORDER).toList();
    }

    private static List<FormattedCharSequence> split(Font font, Component text, int width, boolean enabled) {
        return enabled && text != null ? font.split(text, width) : List.of();
    }

    private static int ceilDiv(int n, int d) { return (n + d - 1) / d; }

    record Layout(int width, int height, int count, int columnWidth, int rowHeight, int shown,
                  int rows, List<FormattedCharSequence> header, List<FormattedCharSequence> footer, List<PlayerInfo> players) { }
}
