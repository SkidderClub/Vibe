package dev.vibe.fabric.screen;

import dev.vibe.fabric.screen.HudLayout.Element;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.feedback.ModuleNotifications;
import dev.vibe.input.ClickStats;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import net.minecraft.network.chat.numbers.StyledFormat;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;

/** Combat history, sidebar objectives and the notification queue used by the new HUD elements. */
final class HudExtras {
    private static final FontDescription NOVOLINE_FONT = new FontDescription.Resource(Identifier.fromNamespaceAndPath("vibe", "novoline"));
    private static final int CLICK_SAMPLES = 40;
    private static final int LEFT_CLICK_INK = 0xff55dafa;
    private static final int RIGHT_CLICK_INK = 0xffc591fa;
    final Element target = new Element("Target HUD", -1, 68, 148, 40, false,
            "Novoline", "Novoline", "Diablo", "Adjust", "Tenacity", "Zeroday", "Rise", "LiquidGlass", "Lavalamp",
            "ThunderHack", "NurikZapen", "NurikZapen Mini", "CelkaPasta", "LiquidBounce", "Vibe", "Skeet");
    final Element scoreboard = new Element("Scoreboard", -2, -2, 140, 110, false);
    final Element notifications = new Element("Notifications", 8, -1, 126, 32, false,
            "Vibe", "Vibe", "Skeet", "LiquidGlass", "Lavalamp", "Novoline");
    final Element network = new Element("Network Graph", 10, 178, 126, 48, false);
    final Element health = new Element("Health", -1, 110, 63, 18, false);
    final Element cps = new Element("CPS", -1, 37, 92, 18, false);
    final Element cpsGraph = new Element("CPS Graph", -2, 9, 132, 44, false);

    private final Option linger = Option.number("Linger seconds", 3, 1, 10, 1);
    private final Option targetLimit = Option.number("Target count", 3, 1, 6, 1);
    private final Option targetWidth = Option.number("Card width", 148, 102, 240, 6);
    private final Option smoothHealth = Option.toggle("Smooth health", true);
    private final Option targetPing = Option.toggle("Show ping", true);
    private final Option targetAbsorption = Option.toggle("Show absorption", true);
    private final Option targetColors = Option.toggle("Original theme colors", true);
    private final Option targetThunderArt = Option.toggle("ThunderHack image", true).when(() -> target.theme().equals("ThunderHack"));
    private final Option targetPercent = Option.toggle("Health percent", false);
    private final Option targetTint = Option.toggle("Damage tint", true);
    private final Option sidebarPoints = Option.toggle("Show scores", true);
    private final Option sidebarHeader = Option.toggle("Show title", true);
    private final Option sidebarRows = Option.number("Rows", 15, 3, 15, 1);
    private final Option duration = Option.number("Duration ms", 3200, 1000, 10000, 200);
    private final Option notificationLimit = Option.number("Maximum cards", 4, 1, 8, 1);
    private final Option notificationWidth = Option.number("Card width", 126, 110, 320, 2);
    private final Option notificationHeight = Option.number("Card height", 32, 30, 60, 2);
    private final Option notificationGap = Option.number("Gap", 7, 2, 16, 1);
    private final Option animateNotifications = Option.toggle("Animate cards", true);
    private final Option notificationIcons = Option.toggle("Show icons", true);
    private final Option notificationState = Option.toggle("Show status", true);
    private final Option notificationProgress = Option.toggle("Progress bar", true);

    private final ModuleNotifications queue = new ModuleNotifications();
    private final LinkedHashMap<UUID, TrackedTarget> attacks = new LinkedHashMap<>();
    private final int[] pings = new int[30];
    private final int[] leftClicks = new int[CLICK_SAMPLES], rightClicks = new int[CLICK_SAMPLES];
    private int clickCursor;
    private int pingCursor, pingTimer;
    private ClientLevel world;

    HudExtras() { java.util.Arrays.fill(pings, -1); }

    List<Option> options(Element element) {
        if (element == target) return List.of(linger, targetLimit, targetWidth, smoothHealth, targetPing,
                targetAbsorption, targetColors, targetThunderArt, targetPercent, targetTint);
        if (element == scoreboard) return List.of(sidebarPoints, sidebarHeader, sidebarRows);
        if (element == notifications) return List.of(duration, notificationLimit, notificationWidth, notificationHeight,
                notificationGap, animateNotifications, notificationIcons, notificationState, notificationProgress);
        return List.of();
    }

    void updateBounds() {
        int width = Math.round(TargetThemes.baseWidth(target.theme()) * targetWidth.number() / 148f);
        target.setSize(width, TargetThemes.height(target.theme(), width));
        notifications.setSize(notificationWidth.number(), notificationHeight.number());
    }

    void tick(Minecraft client, HudSession journal) {
        if (world != client.level) {
            attacks.clear();
            queue.clear();
            java.util.Arrays.fill(pings, -1);
            java.util.Arrays.fill(leftClicks, 0);
            java.util.Arrays.fill(rightClicks, 0);
            clickCursor = pingCursor = pingTimer = 0;
            world = client.level;
        }
        long now = millis();
        attacks.values().removeIf(card -> {
            boolean dead = card.player.isDeadOrDying();
            if (dead) journal.observed(client, card.player, card.weapon);
            return dead || card.player.isRemoved() || now - card.hit > Math.max(3000, linger.number() * 1000L + 220);
        });
        if (client.player != null && cpsGraph.enabled()) {
            leftClicks[clickCursor] = ClickStats.leftCps();
            rightClicks[clickCursor] = ClickStats.rightCps();
            clickCursor = (clickCursor + 1) % CLICK_SAMPLES;
        }
        if (client.player == null || !network.enabled() || ++pingTimer < 10) return;
        pingTimer = 0;
        var info = client.player.connection.getPlayerInfo(client.player.getUUID());
        pings[pingCursor] = info == null || client.isLocalServer() ? -1 : Math.max(0, info.getLatency());
        pingCursor = (pingCursor + 1) % pings.length;
    }

    void attack(Minecraft client, Player hit) {
        if (client.player == null || hit == client.player || hit.level() != client.level
                || !hit.isAlive() || hit.isSpectator()) return;
        if (world != client.level) {
            attacks.clear();
            world = client.level;
        }
        long now = millis();
        TrackedTarget last = attacks.remove(hit.getUUID());
        if (last == null || last.player != hit) last = new TrackedTarget(hit, now);
        last.hit = now;
        last.weapon = client.player.getMainHandItem().copy();
        attacks.put(hit.getUUID(), last);
        while (attacks.size() > 16) attacks.pollFirstEntry();
    }

    boolean recent(Player player) { return attacks.containsKey(player.getUUID()); }

    ModuleNotifications.Entry latestNotification(long now) {
        var active = queue.active(now);
        return active.isEmpty() ? null : active.getLast();
    }

    TargetThemes.Data latestTarget(Minecraft client) {
        if (client.player == null || attacks.isEmpty()) return null;
        var latest = attacks.lastEntry().getValue();
        if (!latest.player.isAlive() || millis() - latest.hit >= linger.number() * 1000L) return null;
        var info = client.player.connection.getPlayerInfo(latest.player.getUUID());
        return TargetThemes.Data.of(client, latest.player, latest.display, info == null ? -1 : info.getLatency(), targetAbsorption.on());
    }

    void notice(String id, String title, String body, boolean island) {
        if (!notifications.enabled() && !island) return;
        long now = millis();
        queue.configure(notificationLimit.number(), duration.number(), now);
        queue.addMessage(id, title, body, now);
    }

    void toggled(String name, boolean enabled, boolean island) {
        if (!notifications.enabled() && !island) return;
        long now = millis();
        queue.configure(notificationLimit.number(), duration.number(), now);
        queue.add(name, name, enabled, now);
    }

    void render(GuiGraphicsExtractor graphics, Minecraft client, Element element, boolean preview) {
        if (element == target) drawTargets(graphics, client, preview);
        else if (element == notifications) drawNotifications(graphics, client, preview);
        else if (element == scoreboard && preview) scoreboard(graphics, client.font, Component.literal("Bed Wars"),
                List.of(new SidebarRow(Component.literal("Your team"), Component.literal("4")),
                        new SidebarRow(Component.literal("Beds remaining"), Component.literal("3")),
                        new SidebarRow(Component.literal("Next upgrade"), Component.literal("1:16"))), scoreboard.baseWidth());
        else if (element == network) drawNetwork(graphics, client, preview);
        else if (element == cps || element == cpsGraph) drawCps(graphics, client.font, element, preview);
        else if (element == health) {
            surface(graphics, health, 0, 0, health.baseWidth(), health.baseHeight());
            String value = client.player == null ? "18 HP" : String.format(Locale.ROOT, "%.0f HP", client.player.getHealth());
            graphics.centeredText(client.font, value, health.baseWidth() / 2, 5, Glass.TEXT);
        }
    }

    private void drawTargets(GuiGraphicsExtractor graphics, Minecraft client, boolean preview) {
        int width = target.baseWidth();
        if (preview) {
            drawTarget(graphics, client.font, TargetThemes.Data.of(client, null, .8f, 42, targetAbsorption.on()), 0, 1, width);
            return;
        }
        long now = millis();
        int slot = 0;
        for (TrackedTarget card : attacks.reversed().values()) {
            if (slot >= targetLimit.number()) break;
            Player player = card.player;
            float amount = Math.clamp(player.getHealth() / Math.max(1f, player.getMaxHealth()), 0f, 1f);
            float delta = Math.min(.1f, Math.max(0, now - card.lastFrame) / 1000f);
            card.lastFrame = now;
            card.display += (amount - card.display) * (smoothHealth.on() ? 1f - (float)Math.exp(-delta * 17f) : 1f);
            float visibility = 1 - MenuCompositor.smooth((now - card.hit - linger.number() * 1000L) / 220f);
            if (visibility <= 0) continue;
            var info = client.player.connection.getPlayerInfo(player.getUUID());
            var data = TargetThemes.Data.of(client, player, card.display,
                    targetPing.on() && info != null ? info.getLatency() : -1, targetAbsorption.on());
            drawTarget(graphics, client.font, data, slot++ * (target.baseHeight() + 6), visibility, width);
        }
    }

    private void drawTarget(GuiGraphicsExtractor graphics, Font font, TargetThemes.Data data, int top, float opacity, int width) {
        int x = Math.round((1 - opacity) * 7);
        if (TargetThemes.draw(graphics, font, target.theme(), data, x, top, width, opacity,
                targetColors.on(), targetThunderArt.on(), targetPercent.on(), targetTint.on())) return;
        boolean novoline = target.theme().equals("Novoline");
        var profile = data.profile();
        String name = data.name();
        float hp = data.hp(), max = data.max(), absorption = data.absorption(), ratio = data.ratio();
        int hurt = targetTint.on() ? data.hurt() : 0, ping = data.ping();
        if (novoline) {
            graphics.fill(x, top, x + width, top + 40, alpha(0x1d1d1d, opacity));
            graphics.fill(x + 1, top + 2, x + width - 1, top + 38, alpha(0x282828, opacity));
        } else surface(graphics, target, x, top, width, target.baseHeight());
        if (opacity > .3f) PlayerFaceExtractor.extractRenderState(graphics, ResolvableProfile.createResolved(profile),
                x + (novoline ? 2 : 5), top + (novoline ? 2 : 5), novoline ? 35 : 30);
        if (hurt > 0) graphics.fill(x + 5, top + 5, x + 35, top + 35, Math.min(95, hurt * 8) << 24 | 0xfe2e4e);
        int start = x + 40, track = width - 45;
        int accent = novoline ? 0xffec78dd : Glass.activeAccent(Glass.Theme.from(target.theme()));
        if (novoline) {
            var label = Component.literal(name).withStyle(style -> style.withFont(NOVOLINE_FONT));
            graphics.text(font, Language.getInstance().getVisualOrder(font.substrByWidth(label, track)),
                    start, top + 6, alpha(0xffffff, opacity), true);
        } else graphics.text(font, Glass.fit(font, name, track), start, top + 6, alpha(0xffffff, opacity), true);
        int y = top + (novoline ? 18 : 24), h = novoline ? 11 : 5;
        graphics.fill(start, y, start + track, y + h, alpha(0x22303e, .82f * opacity));
        int filled = Math.round(track * ratio);
        if (filled > 0) graphics.fill(start, y, start + filled, y + h, alpha(accent, opacity));
        int shield = targetAbsorption.on() ? Math.min(track - filled, Math.round(track * absorption / Math.max(1f, max))) : 0;
        if (shield > 0) graphics.fill(start + filled, y, start + filled + shield, y + h, alpha(0xf0cd70, opacity));
        String value = novoline ? String.format(Locale.ROOT, "%.1f%%", hp * 100 / Math.max(1f, max))
                : String.format(Locale.ROOT, "%.0f HP", hp);
        if (novoline) graphics.centeredText(font, Component.literal(value).withStyle(style -> style.withFont(NOVOLINE_FONT)),
                start + track / 2, y + 1, alpha(0xffffff, opacity));
        else graphics.text(font, value, start, top + 30, alpha(0xf4f5fa, opacity), false);
        if (targetPing.on() && ping >= 0 && !novoline) {
            String latency = ping + " ms";
            graphics.text(font, latency, x + width - font.width(latency) - 6, top + 30, alpha(0xc0cfe8, opacity), false);
        }
    }

    void drawScoreboard(GuiGraphicsExtractor graphics, Minecraft client, Objective objective) {
        var board = objective.getScoreboard();
        var format = objective.numberFormatOrDefault(StyledFormat.SIDEBAR_DEFAULT);
        List<SidebarRow> rows = board.listPlayerScores(objective).stream()
                .filter(row -> !row.owner().startsWith("#"))
                .sorted(Comparator.comparingInt(PlayerScoreEntry::value).reversed().thenComparing(PlayerScoreEntry::owner, String.CASE_INSENSITIVE_ORDER))
                .limit(sidebarRows.number())
                .map(row -> new SidebarRow(PlayerTeam.formatNameForTeam(board.getPlayerTeam(row.owner()), row.ownerName()),
                        sidebarPoints.on() ? row.formatValue(format) : Component.empty())).toList();
        if (rows.isEmpty() && !sidebarHeader.on()) return;
        Font font = client.font;
        int width = sidebarHeader.on() ? font.width(objective.getDisplayName()) + 16 : 40;
        for (SidebarRow row : rows) width = Math.max(width, font.width(row.name()) + font.width(row.value()) + 22);
        width = Math.min(width, Math.max(40, Math.round((graphics.guiWidth() - 12) / scoreboard.scale())));
        int height = rows.size() * 11 + (sidebarHeader.on() ? 21 : 8);
        var pose = graphics.pose().pushMatrix();
        pose.translate(scoreboard.x(graphics.guiWidth(), width), scoreboard.y(graphics.guiHeight(), height)).scale(scoreboard.scale());
        try { scoreboard(graphics, font, objective.getDisplayName(), rows, width); }
        finally { pose.popMatrix(); }
    }

    private void scoreboard(GuiGraphicsExtractor graphics, Font font, Component title, List<SidebarRow> rows, int width) {
        int top = sidebarHeader.on() ? 17 : 4;
        surface(graphics, scoreboard, 0, 0, width, top + 4 + rows.size() * 11);
        if (sidebarHeader.on()) {
            graphics.centeredText(font, Language.getInstance().getVisualOrder(font.substrByWidth(title, width - 10)), width / 2, 5, Glass.TEXT);
            graphics.fill(6, 15, width - 6, 16, 0x417cb3cc);
        }
        for (SidebarRow row : rows) {
            int valueWidth = sidebarPoints.on() ? font.width(row.value()) : 0;
            graphics.text(font, Language.getInstance().getVisualOrder(font.substrByWidth(row.name(), Math.max(0, width - valueWidth - 14))),
                    6, top, Glass.TEXT, true);
            if (valueWidth > 0) graphics.text(font, row.value(), width - valueWidth - 6, top, Glass.TEXT, true);
            top += 11;
        }
    }

    private void drawNotifications(GuiGraphicsExtractor graphics, Minecraft client, boolean preview) {
        if (preview) {
            notification(graphics, client.font, "FullBright", "", true, 0, 0, 1, .73f);
            return;
        }
        long now = millis();
        var visible = queue.active(now);
        int stride = notificationHeight.number() + notificationGap.number();
        int top = notifications.y(graphics.guiHeight());
        int height = notifications.height();
        boolean upward = top + height / 2 >= graphics.guiHeight() / 2;
        for (int i = 0; i < visible.size(); i++) {
            var entry = visible.get(i);
            float amount = animateNotifications.on() ? entry.visibility(now) : 1;
            float slot = animateNotifications.on() ? entry.slot(now) : visible.size() - i - 1;
            int slide = Math.round((1 - amount) * 18);
            int offset = Math.round((upward ? -1 : 1) * stride * slot);
            int cardTop = top + Math.round(offset * notifications.scale());
            if (cardTop >= 0 && cardTop + height <= graphics.guiHeight()) {
                notification(graphics, client.font, entry.name, entry.detail, entry.enabled, slide, offset, amount, entry.remaining(now));
            }
        }
    }

    private void notification(GuiGraphicsExtractor graphics, Font font, String name, String detail, boolean enabled, int x, int y,
                              float opacity, float progress) {
        if (opacity <= 0) return;
        int w = notifications.baseWidth(), h = notifications.baseHeight();
        int accent = enabled ? 0xff89ddb6 : 0xffebadb3;
        boolean glass = notifications.theme().equals("Lavalamp") || notifications.theme().equals("LiquidGlass");
        if (glass && opacity > .84f) surface(graphics, notifications, x, y, w, h);
        else {
            var theme = Glass.Theme.from(notifications.theme());
            Glass.round(graphics, x, y, w, h, theme.radius, alpha(theme.control, .9f * opacity));
            if (theme == Glass.Theme.SKEET || theme == Glass.Theme.NOVOLINE) {
                graphics.fill(x + 2, y + 2, x + w - 2, y + 3, alpha(accent, opacity));
            }
        }
        int center = y + h / 2 - 1;
        if (notificationIcons.on()) {
            Glass.round(graphics, x + 7, center - 8, 16, 16, 8, alpha(accent, .20f * opacity));
            graphics.centeredText(font, detail.isEmpty() ? enabled ? "+" : "−" : "i", x + 15, center - 4, alpha(accent, opacity));
        }
        int textLeft = x + (notificationIcons.on() ? 29 : 9);
        int textRight = x + w - 7;
        if (notificationState.on() && detail.isEmpty()) {
            String state = enabled ? "On" : "Off";
            int pill = font.width(state) + 10;
            Glass.round(graphics, textRight - pill, center - 7, pill, 14, 6, alpha(accent, .18f * opacity));
            graphics.centeredText(font, state, textRight - pill / 2, center - 4, alpha(accent, opacity));
            textRight -= pill + 5;
        }
        graphics.text(font, Glass.fit(font, name, textRight - textLeft), textLeft,
                center - (detail.isEmpty() ? 4 : 9), alpha(0xf0f3f8, opacity), false);
        if (!detail.isEmpty()) graphics.text(font, Glass.fit(font, detail, textRight - textLeft),
                textLeft, center + 2, alpha(0xb9cadd, opacity), false);
        if (notificationProgress.on()) {
            int remaining = Math.round((w - 22) * progress);
            graphics.fill(x + 11, y + h - 5, x + w - 11, y + h - 4, alpha(0xffffff, .10f * opacity));
            if (remaining > 0) graphics.fill(x + 11, y + h - 5, x + 11 + remaining, y + h - 4, alpha(accent, opacity));
        }
    }

    private void drawNetwork(GuiGraphicsExtractor graphics, Minecraft client, boolean preview) {
        surface(graphics, network, 0, 0, network.baseWidth(), network.baseHeight());
        int latest = pings[Math.floorMod(pingCursor - 1, pings.length)];
        String text = preview ? "Ping  42 ms" : latest < 0 ? "Ping  —" : "Ping  " + latest + " ms";
        graphics.text(client.font, text, 6, 5, Glass.TEXT, false);
        for (int i = 0; i < pings.length; i++) {
            int sample = preview ? (int)(38 + 12 * Math.sin(i * .6)) : pings[(pingCursor + i) % pings.length];
            if (sample < 0) continue;
            int bar = Math.clamp(Math.round(sample * .16f), 1, 24);
            graphics.fill(5 + i * 4, 41 - bar, 7 + i * 4, 41, 0xff72cce9);
        }
    }

    private void drawCps(GuiGraphicsExtractor graphics, Font font, Element element, boolean preview) {
        int left = preview ? 8 : ClickStats.leftCps();
        int right = preview ? 4 : ClickStats.rightCps();
        int width = element.baseWidth(), height = element.baseHeight();
        surface(graphics, element, 0, 0, width, height);
        String attack = "L " + left, use = "R " + right;
        graphics.centeredText(font, attack, width / 4, 5, LEFT_CLICK_INK);
        graphics.centeredText(font, use, width * 3 / 4, 5, RIGHT_CLICK_INK);
        if (element != cpsGraph) return;
        int maximum = 12;
        for (int i = 0; i < CLICK_SAMPLES; i++) maximum = Math.max(maximum, Math.max(leftClicks[i], rightClicks[i]));
        int bottom = height - 5, graphHeight = height - 24;
        graphics.fill(6, bottom, width - 6, bottom + 1, 0x40748ba7);
        drawClicks(graphics, leftClicks, 0, bottom, graphHeight, maximum, LEFT_CLICK_INK, preview);
        drawClicks(graphics, rightClicks, 1, bottom, graphHeight, maximum, RIGHT_CLICK_INK, preview);
    }

    private void drawClicks(GuiGraphicsExtractor graphics, int[] samples, int side, int bottom, int height,
                            int maximum, int color, boolean preview) {
        for (int i = 0; i < CLICK_SAMPLES; i++) {
            int value = preview ? 2 + (int)(Math.abs(Math.sin(i * .15 + side * .9)) * (8 - 3 * side))
                    : samples[(clickCursor + i) % CLICK_SAMPLES];
            int bar = Math.round(height * value / (float)maximum);
            int x = 6 + i * 3 + side;
            if (bar > 0) graphics.fill(x, bottom - bar, x + 1, bottom, color);
        }
    }

    private static void surface(GuiGraphicsExtractor graphics, Element element, int x, int y, int width, int height) {
        if (!element.theme().equals("None")) Glass.field(graphics, Glass.Theme.from(element.theme()), x, y, width, height, false);
    }

    private static int alpha(int color, float a) { return Math.round(Math.clamp(a, 0f, 1f) * 255) << 24 | (color & 0x00ffffff); }
    private static long millis() { return System.nanoTime() / 1_000_000L; }

    private record SidebarRow(Component name, Component value) { }
    private static final class TrackedTarget {
        final Player player;
        long hit, lastFrame;
        float display;
        net.minecraft.world.item.ItemStack weapon = net.minecraft.world.item.ItemStack.EMPTY;
        TrackedTarget(Player player, long now) {
            this.player = player;
            hit = lastFrame = now;
            display = Math.clamp(player.getHealth() / Math.max(1f, player.getMaxHealth()), 0f, 1f);
        }
    }
}
