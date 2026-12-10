package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.mixin.DestroyProgressAccess;
import dev.vibe.fabric.module.Modules.Option;
import java.awt.Color;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.PlayerTeam;

final class HudInstruments {
    private static final Pattern MATCH = Pattern.compile("\\b(?:bed\\s*wars|sky\\s*wars|blitz|survival games|duels|zombies|pit)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern TIMER = Pattern.compile("^(?:Next Event:\\s*)?(.+?)\\s*(?:\\s+in\\b:?|:|\\s)\\s*(\\d{1,3}:[0-5]\\d(?::[0-5]\\d)?|\\d{1,3}s)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern EVENT = Pattern.compile("^(?:(?:diamond|emerald)(?: generator)?(?:\\s+(?:[ivx]+|upgrade))?|(?:chest\\s+)?refills?|bed(?:s)? (?:gone|break|destruction)|sudden death|more dragons|doom|game (?:end|over)|(?:game |match )?starts?|starting|deathmatch|border(?: shrink)?|(?:next )?wave(?: \\d+)?|next (?:minor|major)(?: event)?)$", Pattern.CASE_INSENSITIVE);

    final HudLayout.Element bar = new HudLayout.Element("Bar", -1, 120, 100, 4, true,
            "None", "None", "Lavalamp", "LiquidGlass", "Vibe", "Skeet");
    final HudLayout.Element candle = new HudLayout.Element("Candle", 10, 78, 40, 67, false,
            "None", "None", "Lavalamp", "LiquidGlass", "Vibe", "Skeet");
    final HudLayout.Element bindList = new HudLayout.Element("Keybind List", 8, 118, 150, 61, false);
    final HudLayout.Element countdown = new HudLayout.Element("Match Countdowns", -2, 55, 134, 54, false,
            "Skeet", "Skeet", "Vibe", "Lavalamp", "LiquidGlass", "Adjust");

    private final Option barWidth = Option.number("Width", 100, 48, 260, 2);
    private final Option barHeight = Option.number("Height", 4, 2, 24, 1);
    private final Option barRound = Option.number("Rounding", 0, 0, 12, 1);
    private final Option barOutline = Option.toggle("Outline", false);
    private final Option barGlow = Option.toggle("Glow", false);
    private final Option barPercent = Option.toggle("Show percentage", true);
    private final Option barColors = Option.choice("Color", "Static", "Static", "Fade", "Rainbow");
    private final Option flameColor = Option.choice("Flame", "Amber", "Amber", "Mint", "Lavender", "Ember");
    private final Option flameBend = Option.number("Camera response", 100, 0, 200, 10);
    private final Option countdownRows = Option.number("Maximum timers", 3, 1, 5, 1);
    private final Option bindUnassigned = Option.toggle("Unassigned keys", false);

    private float oldYaw, oldPitch, bend, velocity;
    private ClientLevel world;
    private int boardTicks;
    private String boardTitle = "";
    private java.util.Map<String, Countdown> timers = java.util.Map.of();

    List<Option> options(HudLayout.Element element) {
        if (element == bar) return List.of(barWidth, barHeight, barRound, barOutline, barGlow, barPercent, barColors);
        if (element == candle) return List.of(flameColor, flameBend);
        if (element == countdown) return List.of(countdownRows);
        if (element == bindList) return List.of(bindUnassigned);
        return List.of();
    }

    void updateBounds() {
        bar.setSize(barWidth.number(), barHeight.number() + (barPercent.on() ? 11 : 0));
        countdown.setSize(134, 8 + countdownRows.number() * 15);
    }

    void tick(Minecraft client) {
        if (client.level != world) {
            world = client.level;
            timers = java.util.Map.of();
            boardTitle = "";
            bend = velocity = 0;
            oldYaw = client.player == null ? 0 : client.player.getYRot();
            oldPitch = client.player == null ? 0 : client.player.getXRot();
            boardTicks = 0;
        }
        if (client.player == null || world == null) return;
        float yaw = client.player.getYRot(), pitch = client.player.getXRot();
        if (candle.enabled()) {
            velocity = (velocity - bend * .2f + Mth.wrapDegrees(yaw - oldYaw) * .003f + (pitch - oldPitch) * .0015f) * .78f;
            bend = Math.clamp(bend + velocity, -.5f, .5f);
        }
        oldYaw = yaw;
        oldPitch = pitch;
        if (countdown.enabled() && boardTicks++ % 5 == 0) readScoreboard(client);
    }

    private void readScoreboard(Minecraft client) {
        var board = world.getScoreboard();
        var team = board.getPlayersTeam(client.player.getScoreboardName());
        var teamSlot = team == null ? null : team.getColor().map(net.minecraft.world.scores.TeamColor::displaySlot).orElse(null);
        var objective = teamSlot == null ? null : board.getDisplayObjective(teamSlot);
        if (objective == null) objective = board.getDisplayObjective(DisplaySlot.SIDEBAR);
        String title = objective == null ? "" : clean(objective.getDisplayName().getString());
        if (!title.equals(boardTitle)) {
            boardTitle = title;
            timers = java.util.Map.of();
        }
        if (objective == null || !MATCH.matcher(title).find()) return;
        long now = millis();
        var next = new LinkedHashMap<String, Countdown>();
        for (var entry : board.listPlayerScores(objective)) {
            if (entry.owner().startsWith("#")) continue;
            String name = clean(PlayerTeam.formatNameForTeam(board.getPlayerTeam(entry.owner()), entry.ownerName()).getString());
            var match = TIMER.matcher(name);
            if (!match.matches() || !EVENT.matcher(match.group(1).trim()).matches()) continue;
            String label = match.group(1).trim();
            int seconds = parseSeconds(match.group(2));
            Countdown prior = timers.get(label);
            next.put(label, prior != null && prior.original == seconds ? prior : new Countdown(label, seconds, now + 1000L * seconds));
        }
        timers = next;
    }

    boolean draw(GuiGraphicsExtractor graphics, Minecraft client, HudLayout.Element element, boolean preview) {
        if (element == bar) drawBar(graphics, client, preview);
        else if (element == candle) drawCandle(graphics, preview);
        else if (element == bindList) drawBinds(graphics, client);
        else if (element == countdown) drawCountdowns(graphics, client, preview);
        else return false;
        return true;
    }

    private void drawBar(GuiGraphicsExtractor graphics, Minecraft client, boolean preview) {
        float progress = preview ? .68f : client.gameMode == null || !client.gameMode.isDestroying() ? 0
                : ((DestroyProgressAccess)client.gameMode).vibe$progress();
        if (progress <= 0f) return;
        int w = barWidth.number(), h = barHeight.number(), r = barRound.number();
        int fill = Math.round(Math.clamp(progress, 0f, 1f) * w);
        if (!bar.theme().equals("None")) HudPrimitives.surface(graphics, bar, -3, -3, w + 6, bar.baseHeight() + 6);
        if (barOutline.on()) Glass.round(graphics, -1, -1, w + 2, h + 2, r + 1, 0xaaf2efff);
        Glass.round(graphics, 0, 0, w, h, r, 0xc0182130);
        int color = barColors.value().equals("Rainbow") ? Color.HSBtoRGB((millis() % 6000L) / 6000f, .55f, 1f) : 0xff77bbff;
        if (barGlow.on() && fill > 2) Glass.round(graphics, -2, -2, fill + 4, h + 4, r + 2, HudPrimitives.alpha(color, .27f));
        if (fill > 0) {
            Glass.round(graphics, 0, 0, fill, h, r, color);
            if (barColors.value().equals("Fade") && h >= 4 && fill > 4)
                graphics.fillGradient(2, 1, fill - 2, h - 1, color, 0xffad80ff);
        }
        if (barPercent.on()) graphics.centeredText(client.font, Math.round(progress * 100) + "%", w / 2, h + 2, Glass.TEXT);
    }

    private void drawCandle(GuiGraphicsExtractor graphics, boolean preview) {
        HudPrimitives.surface(graphics, candle, 0, 0, 40, 67);
        Glass.round(graphics, 8, 35, 24, 30, 4, 0xffa99a7c);
        graphics.fillGradient(10, 36, 30, 63, 0xffffe8bb, 0xffbfac88);
        Glass.round(graphics, 8, 33, 24, 6, 3, 0xfff0e2bf);
        graphics.fill(19, 28, 21, 35, 0xff3c3430);
        double time = System.nanoTime() / 1e9;
        float sway = (preview ? (float)Math.sin(time * 2) * .18f : bend) * flameBend.number() / 100f;
        int color = switch (flameColor.value()) {
            case "Mint" -> 0xff69eeab;
            case "Lavender" -> 0xffba95fe;
            case "Ember" -> 0xffff754d;
            default -> 0xffffad49;
        };
        int height = 23 + Math.round((float)Math.sin(time * 7) * 2f);
        for (int layer = 3; layer >= 0; layer--) for (int i = 0; i < height + layer * 2; i++) {
            float t = i / (float)(height + layer * 2);
            int x = 20 + Math.round(sway * height * t * t);
            int r = Math.max(1, Math.round((5.5f + layer * 2) * (float)Math.sqrt(t * (1 - t)) * (2.35f - t)));
            graphics.fill(x - r, 31 - i, x + r + 1, 32 - i, HudPrimitives.alpha(color, layer == 0 ? .92f : .07f));
            if (layer == 0 && t < .66f) {
                int core = Math.max(1, r / 2);
                graphics.fill(x - core, 31 - i, x + core + 1, 32 - i, 0xffffefd3);
            }
        }
    }

    private void drawBinds(GuiGraphicsExtractor graphics, Minecraft client) {
        var keys = VibeFabric.keybinds().stream().filter(key -> bindUnassigned.on() || !key.isUnbound()).toList();
        if (keys.isEmpty()) return;
        int width = bindList.baseWidth();
        HudPrimitives.surface(graphics, bindList, 0, 0, width, 8 + keys.size() * 16);
        int y = 6;
        for (var key : keys) {
            String name = net.minecraft.network.chat.Component.translatable(key.getName()).getString();
            String binding = key.getTranslatedKeyMessage().getString();
            int right = width - client.font.width(binding) - 8;
            Glass.round(graphics, right - 4, y - 2, width - right, 12, 3, 0x517289a0);
            graphics.text(client.font, binding, right, y, Glass.TEXT, false);
            graphics.text(client.font, Glass.fit(client.font, name, right - 12), 6, y, Glass.MUTED, false);
            y += 16;
        }
    }

    private void drawCountdowns(GuiGraphicsExtractor graphics, Minecraft client, boolean preview) {
        long now = millis();
        List<Countdown> visible = preview ? List.of(new Countdown("Chest refill", 48, now + 48000),
                new Countdown("Diamond II", 154, now + 154000)) : timers.values().stream()
                .filter(timer -> timer.deadline > now - 1000).sorted(Comparator.comparingLong(Countdown::deadline))
                .limit(countdownRows.number()).toList();
        if (visible.isEmpty()) return;
        int width = countdown.baseWidth();
        HudPrimitives.surface(graphics, countdown, 0, 0, width, 8 + 15 * visible.size());
        for (int i = 0; i < visible.size(); i++) {
            Countdown entry = visible.get(i);
            long left = Math.max(0, (entry.deadline - now + 999) / 1000);
            String time = String.format(Locale.ROOT, "%d:%02d", left / 60, left % 60);
            int x = width - client.font.width(time) - 6, y = 6 + i * 15;
            graphics.text(client.font, Glass.fit(client.font, entry.label, x - 12), 6, y, Glass.TEXT, false);
            graphics.text(client.font, time, x, y, left < 15 ? 0xffffa76e : 0xffabdefb, false);
        }
    }

    private static String clean(String value) {
        String stripped = net.minecraft.ChatFormatting.stripFormatting(value);
        return stripped == null ? "" : stripped.replace('\u00a0', ' ').trim().replaceAll("\\s+", " ");
    }

    private static int parseSeconds(String value) {
        if (value.endsWith("s") || value.endsWith("S")) return Integer.parseInt(value.substring(0, value.length() - 1));
        int result = 0;
        for (String part : value.split(":")) result = result * 60 + Integer.parseInt(part);
        return result;
    }

    private static long millis() { return System.nanoTime() / 1_000_000L; }
    private record Countdown(String label, int original, long deadline) { }
}
