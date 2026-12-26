package dev.vibe.fabric.screen;

import dev.vibe.fabric.screen.HudLayout.Element;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.feedback.ModuleNotifications;
import dev.vibe.input.ClickStats;
import dev.vibe.feedback.NotificationSettings;
import dev.vibe.hud.TargetHudSettings;
import dev.vibe.hud.DashboardSettings;
import dev.vibe.hud.NetworkSamples;
import dev.vibe.hud.ServerTickRate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.scores.Objective;
/** Combat history, sidebar objectives and the notification queue used by the new HUD elements. */
final class HudExtras {
    static final FontDescription NOVOLINE_FONT = new FontDescription.Resource(Identifier.fromNamespaceAndPath("vibe", "novoline"));
    private static final int CLICK_SAMPLES = 96;
    private static final int LEFT_CLICK_INK = 0xff55e8ff;
    private static final int RIGHT_CLICK_INK = 0xffc17cff;
    private String cpsText = "[0 | 0]";
    private final TargetHudSettings targetStyle = new TargetHudSettings(setting -> setting);
    private final List<Option> targetOptions = targetStyle.all.stream().map(Option::legacy).toList();
    final Element target = new Element("Target HUD", -1, 68, 96, 40, false, targetOptions.getFirst());
    private final HudScoreboard sidebar = new HudScoreboard();
    final Element scoreboard = sidebar.element;
    final Element notifications = new Element("Notifications", -2, -1, 190, 38, true,
            "Vibe", "Vibe", "Skeet", "LiquidGlass", "Lavalamp", "Windows 8", "Wii", "Novoline");
    private final NotificationSettings noticeStyle = new NotificationSettings(setting -> {});
    private final List<Option> noticeOptions = noticeStyle.all.stream().map(setting -> {
        var option = Option.legacy(setting);
        if (setting == noticeStyle.radius) option.when(() -> !notifications.xp() && !notifications.theme().equals("Skeet") && !Metro.on(notifications));
        if (setting == noticeStyle.background) option.when(() -> !notifications.xp() && !notifications.theme().equals("Lavalamp")
                && !notifications.theme().equals("LiquidGlass") && !Metro.on(notifications));
        // Windows XP windows have their own colors and frame.
        if (List.of(noticeStyle.shadow, noticeStyle.border, noticeStyle.opacity, noticeStyle.enabledColor,
                noticeStyle.disabledColor, noticeStyle.text).contains(setting)) option.when(() -> !notifications.xp());
        return option;
    }).toList();
    private final HudNotifications queue = new HudNotifications();
    final Element network = new Element("Network Graph", 12, 218, 210, 74, false);
    private final DashboardSettings graph = new DashboardSettings(setting -> setting, network.name);
    private final List<Option> graphOptions = graph.all.stream().map(Option::legacy).toList();
    private final HudMoney money = new HudMoney();
    final Element moneyGraph = money.element;
    final Element health = new Element("Health", -1, 110, 63, 18, false);
    final Element cps = new Element("CPS", -1, 37, 92, 18, false);
    final Element cpsGraph = new Element("CPS Graph", 9, 190, 196, 64, false);

    private final Option healthMaximum = Option.legacy(new dev.vibe.setting.ColorSetting("Health Max Color", 0xff5be8a6));
    private final Option healthMinimum = Option.legacy(new dev.vibe.setting.ColorSetting("Health Min Color", 0xffff5b6e));
    private final Option healthAbsorption = Option.toggle("Health Absorption", true);
    private final Option absorptionColor = Option.legacy(
            new dev.vibe.setting.ColorSetting("Absorption Color", 0xffffc857, healthAbsorption::on));
    private final Option healthHideFull = Option.toggle("Hide Health When Full", false);

    private final TargetThemes.Effects previewEffects = new TargetThemes.Effects();
    private final List<TrackedTarget> cards = new ArrayList<>();
    private TargetThemes.Data previewData;
    private long frameTime;
    private final LinkedHashMap<UUID, TrackedTarget> attacks = new LinkedHashMap<>();
    private final NetworkSamples samples = new NetworkSamples();
    private final int[] leftClicks = new int[CLICK_SAMPLES], rightClicks = new int[CLICK_SAMPLES];
    private int clickCursor;
    private long nextSample, lastTick;
    private boolean stalled;
    private ClientLevel world;

    List<Option> options(Element element) {
        if (element == target) return targetOptions;
        if (element == scoreboard) return sidebar.options;
        if (element == network) return graphOptions;
        if (element == moneyGraph) return money.options;
        if (element == health) return List.of(healthMaximum, healthMinimum, healthAbsorption, absorptionColor, healthHideFull);
        if (element == notifications) return noticeOptions;
        return List.of();
    }

    private long lingerMillis() { return Math.round(targetStyle.linger.getDouble() * 1000); }

    void updateBounds() {
        money.updateBounds();
        network.setSize(graph.width.getInt(), graph.height.getInt());
        notifications.setSize(noticeStyle.width.getInt(), notifications.theme().equals("Novoline") ? 24 : noticeStyle.height.getInt());
    }

    void measure(Minecraft client, int width, int height, boolean preview) {
        frameTime = millis();
        if (preview || cps.enabled()) {
            cpsText = "[" + ClickStats.leftCps() + " | " + ClickStats.rightCps() + "]";
            int padding = cps.theme().equals("Lavalamp") || Metro.on(cps) ? 12 : 0;
            cps.setSize(client.font.width(cpsText) + padding, 8 + padding + 2);
        }
        if (preview || notifications.enabled()) queue.measure(notifications, noticeStyle, width, height, preview, frameTime);
        if (preview) sidebar.measurePreview(client, width);
        cards.clear();
        if (!preview && (!target.enabled() || client.player == null || attacks.isEmpty())) return;
        int rowHeight = TargetThemes.height(targetStyle);
        if (preview) {
            var player = client.player;
            float fraction = player == null ? .66f : Math.clamp(dev.vibe.fabric.VibeFabric.MODULES.targets.health(player) / Math.max(1f, player.getMaxHealth()), 0f, 1f);
            previewData = TargetThemes.Data.of(client, player, fraction, 28, targetStyle.absorption.isEnabled());
            target.setSize(TargetThemes.width(targetStyle, previewData, client.font), rowHeight);
            return;
        }
        int gap = targetStyle.gap.getInt();
        int capacity = Math.clamp((int)(height / target.scale() / (rowHeight + gap)), 1, targetStyle.maxTargets.getInt());
        int cardWidth = 0;
        float offset = 0;
        for (TrackedTarget card : attacks.reversed().values()) {
            boolean active = frameTime - card.hit <= lingerMillis() && cards.size() < capacity;
            float pop = card.transition.update(active ? 1 : 0, frameTime,
                    targetStyle.animations.isEnabled() ? targetStyle.animationDuration.getFloat() : 0, "Smoothstep");
            if (pop < .001f || cards.size() >= capacity) continue;
            Player player = card.player;
            float amount = Math.clamp(dev.vibe.fabric.VibeFabric.MODULES.targets.health(player) / Math.max(1f, player.getMaxHealth()), 0f, 1f);
            float delta = Math.clamp((frameTime - card.lastFrame) / 1000f, 0f, .1f);
            card.lastFrame = frameTime;
            card.display += (amount - card.display) * (targetStyle.smoothing.isEnabled() ? 1 - (float)Math.exp(-delta * 12) : 1);
            var info = client.player.connection.getPlayerInfo(player.getUUID());
            card.data = TargetThemes.Data.of(client, player, card.display, info == null ? -1 : info.getLatency(),
                    targetStyle.absorption.isEnabled());
            cardWidth = Math.max(cardWidth, TargetThemes.width(targetStyle, card.data, client.font));
            card.pop = pop;
            card.offset = offset;
            offset += (rowHeight + gap) * pop;
            cards.add(card);
        }
        if (!cards.isEmpty()) target.setSize(cardWidth, Math.max(1, (int)Math.ceil(offset - cards.getLast().pop * gap)));
    }
    void tick(Minecraft client, HudSession journal, boolean island) {
        money.tick(client, millis());
        if (world != client.level) {
            attacks.clear();
            if (client.level == null) queue.clear();
            else queue.clearModules();
            samples.reset();
            lastTick = nextSample = 0;
            stalled = false;
            java.util.Arrays.fill(leftClicks, 0);
            java.util.Arrays.fill(rightClicks, 0);
            clickCursor = 0;
            world = client.level;
        }
        long now = millis();
        if (client.player != null && !(client.gui.screen() instanceof net.minecraft.client.gui.screens.LevelLoadingScreen))
            queue.admit(noticeStyle, island, now);
        attacks.values().removeIf(card -> {
            boolean dead = card.player.isDeadOrDying();
            if (dead) journal.observed(client, card.player, card.weapon);
            return dead || card.player.isRemoved() || now - card.hit > Math.max(3000, lingerMillis() + targetStyle.animationDuration.getInt());
        });
        if (client.player != null && cpsGraph.enabled()) {
            leftClicks[clickCursor] = ClickStats.leftCps();
            rightClicks[clickCursor] = ClickStats.rightCps();
            clickCursor = (clickCursor + 1) % CLICK_SAMPLES;
        }
        if (lastTick != 0 && now - lastTick > 250) stalled = true;
        lastTick = now;
        if (client.player == null || now < nextSample) return;
        var info = client.player.connection.getPlayerInfo(client.player.getUUID());
        samples.add(info == null || client.isLocalServer() ? Double.NaN : Math.max(0, info.getLatency()), stalled);
        stalled = false;
        nextSample = now + 500;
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
        return queue.latest(now);
    }
    TargetThemes.Data latestTarget(Minecraft client) {
        if (client.player == null || attacks.isEmpty()) return null;
        var latest = attacks.lastEntry().getValue();
        if (!latest.player.isAlive() || millis() - latest.hit >= lingerMillis()) return null;
        var info = client.player.connection.getPlayerInfo(latest.player.getUUID());
        return TargetThemes.Data.of(client, latest.player, latest.display, info == null ? -1 : info.getLatency(), targetStyle.absorption.isEnabled());
    }

    void notice(String id, String title, String body, boolean island) {
        if (notifications.enabled() || island) queue.add(noticeStyle, id, title, body, true, millis());
    }

    void clearNotifications() { queue.clear(); }

    boolean advancement(net.minecraft.advancements.AdvancementHolder earned, boolean island) {
        var display = earned.value().display().orElse(null);
        if (display == null || !noticeStyle.advancements.isEnabled() || !notifications.enabled() && !island) return false;
        queue.add(noticeStyle, earned.id().toString(), display);
        return true;
    }

    void toggled(String name, boolean enabled, boolean island) {
        if (notifications.enabled() || island) queue.add(noticeStyle, name, name, null, enabled, millis());
    }

    boolean hasContent(Element element, Minecraft client) {
        if (element == notifications) return queue.hasContent();
        if (element == target) return !cards.isEmpty();
        if (element == health && healthHideFull.on() && client.player != null)
            return client.player.getHealth() < client.player.getMaxHealth() || !absorptionText(client).isEmpty();
        return true;
    }

    void render(GuiGraphicsExtractor graphics, Minecraft client, Element element, boolean preview) {
        if (element == target) drawTargets(graphics, client, preview);
        else if (element == notifications) queue.draw(graphics, client.font, notifications, noticeStyle, preview);
        else if (element == scoreboard && preview) sidebar.draw(graphics, client.font);
        else if (element == network) drawNetwork(graphics, client, preview);
        else if (element == moneyGraph) money.draw(graphics, client, preview, millis());
        else if (element == cps || element == cpsGraph) drawCps(graphics, client.font, element, preview);
        else if (element == health) drawHealth(graphics, client, preview);
    }

    void measureHealth(Minecraft client) {
        String absorption = absorptionText(client);
        health.setSize(client.font.width(healthText(client)) + client.font.width(absorption) + 4, 18);
    }

    private void drawHealth(GuiGraphicsExtractor graphics, Minecraft client, boolean preview) {
        var player = client.player;
        float current = player == null ? 20 : Math.max(0, player.getHealth()), maximum = player == null ? 20 : Math.max(1, player.getMaxHealth());
        String absorption = absorptionText(client);
        if (!preview && healthHideFull.on() && current >= maximum && absorption.isEmpty()) return;
        String text = healthText(client);
        if (health.theme().equals("Lavalamp") || Metro.on(health)) surface(graphics, health, 0, 0, health.baseWidth(), health.baseHeight());
        int tint = ClickThemeDesign.mix(healthMinimum.argb(), healthMaximum.argb(), Math.clamp(current / maximum, 0, 1));
        tint = Metro.accent(health, tint);
        graphics.text(client.font, text, 2, 5, tint, true);
        if (!absorption.isEmpty()) graphics.text(client.font, absorption, 2 + client.font.width(text), 5, Metro.accent(health, absorptionColor.argb()), true);
    }

    private String absorptionText(Minecraft client) {
        float value = client.player == null ? 0f : Math.max(0, client.player.getAbsorptionAmount());
        return healthAbsorption.on() && value > 0 ? String.format(Locale.ROOT, " +%.1f", value) : "";
    }

    private static String healthText(Minecraft client) {
        return String.format(Locale.ROOT, "%.1f HP", client.player == null ? 20f : Math.max(0, client.player.getHealth()));
    }

    private void drawTargets(GuiGraphicsExtractor graphics, Minecraft client, boolean preview) {
        int width = target.baseWidth();
        if (preview) {
            TargetThemes.draw(graphics, client.font, targetStyle, previewData, width, previewEffects, frameTime, true);
            return;
        }
        for (TrackedTarget card : cards) {
            graphics.pose().pushMatrix().translate((1 - card.pop) * width / 2, card.offset).scale(card.pop);
            try { TargetThemes.draw(graphics, client.font, targetStyle, card.data, width, card.effects, frameTime, false); }
            finally { graphics.pose().popMatrix(); }
        }
    }

    void drawScoreboard(GuiGraphicsExtractor graphics, Minecraft client, Objective objective) {
        sidebar.drawLive(graphics, client, objective);
    }
    private void drawNetwork(GuiGraphicsExtractor graphics, Minecraft client, boolean preview) {
        int width = network.baseWidth(), height = network.baseHeight();
        HudOverlays.panel(graphics, network, graph, 0, 0, width, height, 1);
        int latest = samples.count == 0 ? -1 : samples.at(samples.count - 1);
        double ping = latest < 0 ? Double.NaN : samples.ping[latest];
        double jitter = latest < 0 ? Double.NaN : samples.jitter[latest];
        double tps = client.getConnection() == null ? Double.NaN : ServerTickRate.value(client.getConnection(), millis());
        String header = "Ping " + number(ping, " ms") + (graph.jitter.isEnabled() ? "   Jitter " + number(jitter, " ms") : "");
        graphics.text(client.font, client.font.plainSubstrByWidth(header, width - 14), 7, 7, graph.text.getArgb(), graph.shadow.isEnabled());
        graphics.text(client.font, "TPS estimate " + number(tps, ""), 7, height - 15, Metro.soft(network, 0xff9caab8), graph.shadow.isEnabled());

        int bottom = height - 20, count = preview ? 60 : samples.count;
        float stride = (width - 14f) / Math.max(1, count - 1);
        double max = 100;
        for (double value : samples.ping) if (Double.isFinite(value)) max = Math.max(max, value * 1.1);
        for (int pass = 0; pass < (graph.jitter.isEnabled() ? 2 : 1); pass++) {
            double[] values = pass == 0 ? samples.ping : samples.jitter;
            int color = pass == 0 ? Metro.accent(network, graph.accent.getArgb()) : Metro.on(network) ? 0xffffe08a : graph.friends.getArgb();
            float last = Float.NaN;
            for (int i = 0; i < count; i++) {
                double value = preview ? 35 + Math.sin(i * .25) * (pass == 0 ? 12 : 3) : values[samples.at(i)];
                float x = 7 + i * stride;
                float y = bottom - (float)Math.min(1, value / max) * (bottom - 22);
                if (Float.isFinite(last) && Float.isFinite(y)) HudPrimitives.line(graphics, x - stride, last, x, y, 1.4f, color);
                last = y;
            }
        }
        if (graph.stalls.isEnabled() && !preview) {
            for (int i = 0; i < count; i++) if (samples.stall[samples.at(i)]) {
                int x = Math.round(7 + i * stride);
                graphics.fill(x, 22, x + 1, bottom, 0xbfff7d72);
            }
        }
    }

    private static String number(double value, String suffix) {
        return Double.isFinite(value) ? String.format(Locale.ROOT, "%.0f%s", value, suffix) : "—";
    }
    private void drawCps(GuiGraphicsExtractor graphics, Font font, Element element, boolean preview) {
        if (element == cps) {
            if (cps.xp()) {
                XpTheme.BOLD.centered(graphics, cpsText, 0, 0, cps.baseWidth(), cps.baseHeight(), XpTheme.INK);
                return;
            }
            int padding = cps.theme().equals("Lavalamp") || Metro.on(cps) ? 6 : 0;
            if (padding != 0) surface(graphics, cps, 0, 0, cps.baseWidth(), cps.baseHeight());
            graphics.text(font, cpsText, padding, padding + 1, dev.vibe.fabric.VibeFabric.HUD.general.text(cps, Glass.TEXT), true);
            return;
        }
        surface(graphics, element, 0, 0, element.baseWidth(), element.baseHeight());
        graphics.text(font, dev.vibe.language.LanguageManager.translate("CPS GRAPH"), 7, 7, dev.vibe.fabric.VibeFabric.HUD.general.text(element, Glass.TEXT), true);
        graphics.text(font, "L", 7, 18, leftInk(), true);
        graphics.text(font, "R", 19, 18, rightInk(), true);
        graphics.fill(7, 56, 189, 57, Metro.soft(element, 0x557fa1bd));
        drawClicks(graphics, leftClicks, leftInk());
        drawClicks(graphics, rightClicks, rightInk());
    }

    private int leftInk() { return Metro.accent(cpsGraph, LEFT_CLICK_INK); }
    private int rightInk() { return Metro.on(cpsGraph) ? 0xffffe08a : RIGHT_CLICK_INK; }

    private void drawClicks(GuiGraphicsExtractor graphics, int[] samples, int color) {
        float stride = 182f / (CLICK_SAMPLES - 1), previous = 0;
        for (int i = 0; i < CLICK_SAMPLES; i++) {
            float y = 57 - Math.clamp(samples[(clickCursor + i) % CLICK_SAMPLES], 0, 20) / 20f * 29;
            if (i > 0) HudPrimitives.line(graphics, 7 + (i - 1) * stride, previous, 7 + i * stride, y, 1.5f, color);
            previous = y;
        }
    }
    private static void surface(GuiGraphicsExtractor graphics, Element element, int x, int y, int width, int height) {
        HudPrimitives.surface(graphics, element, x, y, width, height);
    }
    private static long millis() { return System.nanoTime() / 1_000_000L; }

    private static final class TrackedTarget {
        final Player player;
        final HudTween transition = new HudTween();
        final TargetThemes.Effects effects = new TargetThemes.Effects();
        TargetThemes.Data data;
        long hit, lastFrame;
        float display, pop, offset;
        net.minecraft.world.item.ItemStack weapon = net.minecraft.world.item.ItemStack.EMPTY;
        TrackedTarget(Player player, long now) {
            this.player = player;
            transition.snap(0);
            hit = lastFrame = now;
            display = Math.clamp(dev.vibe.fabric.VibeFabric.MODULES.targets.health(player) / Math.max(1f, player.getMaxHealth()), 0f, 1f);
        }
    }
}
