package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.hud.DashboardSettings;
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

    private final HudProgress progress = new HudProgress();
    final HudLayout.Element bar = progress.element;

    boolean progressOnChest(Minecraft client) { return progress.onChestScreen(client); }
    void measureProgress(Minecraft client) { progress.measure(client, false); }
    final HudLayout.Element candle = new HudLayout.Element("Candle", 12, 190, 60, 88, false,
            "Vibe", "Vibe", "Skeet", "LiquidGlass", "Lavalamp", "Windows 8", "Wii", "Transparent");
    final HudLayout.Element bindList = new HudLayout.Element("Keybind List", 12, 290, 210, 45, false,
            "Vibe", "Vibe", "Skeet", "LiquidGlass", "Lavalamp", "Windows 8", "Wii");
    final HudLayout.Element countdown = new HudLayout.Element("Match Countdowns", 12, 110, 164, 82, false,
            "Skeet", "Skeet", "Vibe", "Lavalamp", "LiquidGlass", "Adjust", "Windows 8", "Wii");

    private final DashboardSettings wax = new DashboardSettings(s -> s, candle.name);
    private final DashboardSettings binds = new DashboardSettings(s -> s, bindList.name);
    private final DashboardSettings clock = new DashboardSettings(s -> s, countdown.name);
    private final List<Option> candleOptions = wax.all.stream().map(Option::legacy).toList();
    private final List<Option> bindOptions = binds.all.stream().map(Option::legacy).toList();
    private final List<Option> timerOptions = clock.all.stream().map(Option::legacy).toList();
    private List<Module> bound = List.of();
    private List<Countdown> visible = List.of();
    private long measuredAt;
    private float oldYaw, oldPitch, bend, velocity;
    private ClientLevel world;
    private int boardTicks;
    private String boardTitle = "";
    private java.util.Map<String, Countdown> timers = java.util.Map.of();

    List<Option> options(HudLayout.Element element) {
        if (element == bar) return progress.options;
        if (element == candle) return candleOptions;
        if (element == countdown) return timerOptions;
        if (element == bindList) return bindOptions;
        return List.of();
    }

    void measure(Minecraft client, boolean preview) {
        progress.measure(client, preview);
        if (bindList.enabled() || preview) {
            bound = VibeFabric.bindableModules().stream()
                    .filter(m -> !binds.onlyEnabled.isEnabled() || m.active())
                    .filter(m -> !VibeFabric.moduleKey(m).equals(com.mojang.blaze3d.platform.InputConstants.UNKNOWN))
                    .sorted(Comparator.comparing(Module::name, String.CASE_INSENSITIVE_ORDER)).toList();
            bindList.setSize(binds.width.getInt(), 30 + Math.max(1, Math.min(binds.bindLimit.getInt(), bound.size())) * 19);
        }
        if (!countdown.enabled() && !preview) return;
        measuredAt = millis();
        var rows = preview ? List.of(new Countdown("Chest refill", 48, measuredAt + 48000),
                new Countdown("Diamond II", 154, measuredAt + 154000),
                new Countdown("Sudden death", 433, measuredAt + 433000)) : timers.values();
        visible = rows.stream().filter(timer -> timer.deadline > measuredAt - 1000)
                .sorted(Comparator.comparingLong(Countdown::deadline)).limit(clock.rows.getInt()).toList();
        boolean adjust = countdown.theme().equals("Adjust");
        countdown.setSize(clock.width.getInt(), (adjust ? 20 : 24) + visible.size() * (adjust ? 15 : 18) + 4);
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
            if (entry.isHidden()) continue;
            String name = clean(PlayerTeam.formatNameForTeam(board.getPlayersTeam(entry.owner()), entry.ownerName()).getString());
            var match = TIMER.matcher(name);
            if (!match.matches() || !EVENT.matcher(match.group(1).trim()).matches()) continue;
            String label = match.group(1).trim();
            int seconds = parseSeconds(match.group(2));
            Countdown prior = timers.get(label);
            next.put(label, prior != null && prior.original == seconds ? prior : new Countdown(label, seconds, now + 1000L * seconds));
        }
        timers = next;
    }

    boolean hasContent(HudLayout.Element element) {
        return element == bar ? progress.hasContent() : !visible.isEmpty();
    }

    boolean draw(GuiGraphicsExtractor graphics, Minecraft client, HudLayout.Element element, boolean preview) {
        if (element == bar) progress.draw(graphics, client);
        else if (element == candle) drawCandle(graphics, preview);
        else if (element == bindList) drawBinds(graphics, client, preview);
        else if (element == countdown) drawCountdowns(graphics, client);
        else return false;
        return true;
    }

    private void drawCandle(GuiGraphicsExtractor g, boolean preview) {
        HudOverlays.panel(g, candle, wax, 0, 0, 60, 88, 1);
        HudPrimitives.roundedGradient(g, 19, 41, 22, 36, 4, 0xffe1d5be, 0xffa59883);
        Glass.round(g, 18, 38, 24, 7, 3, 0xfff1e3c8);
        g.fill(29, 33, 31, 40, 0xff38322d);
        float lean = (preview ? (float)Math.sin(System.nanoTime() / 1e9) * .15f : bend) * wax.flameStrength.getFloat();
        for (int i = 3; i >= 0; i--)
            flame(g, 10 + i * 3, 24 + i * 2, lean, wax.flame.getArgb(), i == 0 ? .9f : .06f);
        flame(g, 5, 16, lean, 0xfffff5bf, .95f);
    }

    private static void flame(GuiGraphicsExtractor g, int width, int height, float lean, int color, float opacity) {
        int tint = HudPrimitives.alpha(color, opacity);
        for (int i = 0; i < height; i++) {
            float t = (i + .5f) / height;
            float mid = 30 + lean * height * t * t;
            float radius = width * (float)Math.sqrt(t * (1 - t)) * (.9f - .6f * t);
            g.fill(Math.round(mid - radius), 33 - i, Math.round(mid + radius), 34 - i, tint);
        }
    }

    private void drawBinds(GuiGraphicsExtractor g, Minecraft client, boolean preview) {
        int w = bindList.baseWidth(), ink = binds.text.getArgb(), accent = Metro.accent(bindList, binds.accent.getArgb());
        boolean shadow = binds.shadow.isEnabled();
        var font = client.font;
        HudOverlays.panel(g, bindList, binds, 0, 0, w, bindList.baseHeight(), 1);
        g.text(font, "Keybinds", 10, 8, ink, shadow);
        String count = Integer.toString(bound.size());
        g.text(font, count, w - 10 - font.width(count), 8, accent, shadow);
        g.fill(9, 21, w - 9, 22, ClickThemeDesign.alpha(accent, 0x65));
        if (bound.isEmpty()) {
            g.text(font, Glass.fit(font, preview ? "Bound modules appear here" : "No active keybinds", w - 20),
                    10, 30, Metro.soft(bindList, 0xff9ca9ab), shadow);
        }
        for (int i = 0; i < Math.min(binds.bindLimit.getInt(), bound.size()); i++) {
            Module module = bound.get(i);
            int y = 28 + i * 19, right = w - 10;
            if (binds.bindStatus.isEnabled()) {
                String status = module.active() ? "On" : "Off";
                right -= font.width(status);
                g.text(font, status, right, y + 2, module.active() ? accent : Metro.soft(bindList, 0xff84909e), shadow);
                right -= 10;
            }
            var key = Glass.fit(font, VibeFabric.moduleKeyLabel(module), Math.max(12, right - 50));
            int kw = font.width(key) + 10;
            Glass.round(g, right - kw, y - 1, kw, 14, bindList.theme().equals("Skeet") ? 1 : Metro.on(bindList) && !Wii.on(bindList) ? 0 : 4, Metro.on(bindList) ? 0x40000000 : 0x403d4b60);
            g.text(font, key, right - kw + 5, y + 2, ink, shadow);
            g.text(font, font.plainSubstrByWidth(module.name(), Math.max(8, right - kw - 20)), 10, y + 2, ink, shadow);
        }
    }

    private void drawCountdowns(GuiGraphicsExtractor g, Minecraft client) {
        if (visible.isEmpty()) return;
        var font = client.font;
        boolean adjust = countdown.theme().equals("Adjust"), shadow = clock.shadow.isEnabled();
        int w = countdown.baseWidth(), h = countdown.baseHeight(), header = adjust ? 20 : 24, step = adjust ? 15 : 18;
        int accent = Metro.accent(countdown, clock.accent.getArgb()), ink = clock.text.getArgb(), rail = ClickThemeDesign.alpha(accent, 80);
        HudOverlays.panel(g, countdown, clock, 0, 0, w, h, 1);
        int x = (w - font.width(countdown.name) - 14) / 2, cy = (header - 2) / 2;
        Glass.roundOutline(g, x, cy - 4, 8, 8, 4, 1, accent);
        HudPrimitives.line(g, x + 4, cy - 2, x + 4, cy, 1f, accent);
        HudPrimitives.line(g, x + 4, cy, x + 5.5f, cy + 1, 1f, accent);
        g.text(font, countdown.name, x + 14, cy - 3, ink, shadow);
        g.fill(8, header - 3, w - 8, header - 2, rail);
        for (int i = 0; i < visible.size(); i++) {
            Countdown entry = visible.get(i);
            long left = Math.max(0, (entry.deadline - measuredAt + 999) / 1000);
            String time = String.format(Locale.ROOT, "%d:%02d", left / 60, left % 60);
            int row = header + i * step;
            if (adjust) {
                g.fill(7, row + 1, w - 7, row + step, 0x2a07070d);
                g.fill(7, row + 2, 9, row + step - 1, rail);
            }
            int timeX = w - 11 - font.width(time), textX = adjust ? 15 : 12, y = row + (step - 7) / 2;
            g.text(font, Glass.fit(font, entry.label, timeX - textX - 8), textX, y, ink, shadow);
            g.text(font, time, timeX, y, accent, shadow);
        }
        if (adjust) g.fill(4, h - 2, w - 4, h - 1, accent);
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
