package dev.vibe.fabric.screen;

import dev.vibe.auction.Money;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.hud.MoneyHistory;
import dev.vibe.hud.OverlaySettings;
import dev.vibe.language.LanguageManager;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** The balance from the server's scoreboard, drawn over time. */
final class HudMoney {
    private static final int MUTED = 0xff9caab8, PADDING = 7;

    final HudLayout.Element element = new HudLayout.Element("Money Graph", 9, 110, 180, 84, false);
    private final OverlaySettings.MoneyGraph style = new OverlaySettings.MoneyGraph(setting -> setting);
    final List<Option> options = style.all.stream().map(Option::legacy).toList();
    private final MoneyHistory history = new MoneyHistory(), example = new MoneyHistory();
    private String server;
    private long next;

    HudMoney() {
        double[] values = {1.2, 1.2, .9, .7, .7, 1.1, 1.5, 1.4, 1.9, 1.6, 1.6, 2.1};
        for (int i = 0; i < values.length; i++) example.add(i, values[i] * 1000);
    }

    void updateBounds() { element.setSize(style.width.getInt(), style.height.getInt()); }

    /** Runs while the element is hidden too, so the graph isn't empty when it is turned on. */
    void tick(Minecraft client, long now) {
        if (client.getConnection() == null || now < next) return;
        next = now + 500;
        // Another world or sub-server behind the same address keeps the graph.
        var data = client.getCurrentServer();
        String address = data == null ? "" : data.ip;
        if (!address.equals(server)) {
            server = address;
            history.reset();
        }
        Money money = SidebarMoney.read(client);
        if (money != null) history.add(now, money.value());
    }

    void draw(GuiGraphicsExtractor graphics, Minecraft client, boolean preview, long now) {
        Font font = client.font;
        int width = element.baseWidth(), height = element.baseHeight();
        boolean shadow = style.shadow.isEnabled(), sample = preview && history.isEmpty();
        HudOverlays.panel(graphics, element, style, 0, 0, width, height, 1);
        var values = sample ? example : history;
        if (values.isEmpty()) {
            graphics.text(font, LanguageManager.translate("Money"), PADDING, PADDING, style.text.getArgb(), shadow);
            String text = LanguageManager.translate("No balance in the scoreboard");
            graphics.text(font, font.plainSubstrByWidth(text, width - 2 * PADDING), PADDING, PADDING + 13, MUTED, shadow);
            return;
        }
        // The time span grows until it reaches the setting, so a short session fills the graph as well.
        long span = Math.round(style.minutes.getDouble() * 60_000), to = sample ? 11 : now;
        long from = sample ? 0 : Math.max(now - span, Math.min(values.since(), now - 30_000));
        int left = PADDING, right = width - PADDING, top = PADDING + 14, bottom = height - PADDING;
        double[] points = values.sample(from, to, right - left + 1);
        double lowest = Double.POSITIVE_INFINITY, highest = Double.NEGATIVE_INFINITY, first = Double.NaN;
        for (double value : points) if (!Double.isNaN(value)) {
            if (Double.isNaN(first)) first = value;
            lowest = Math.min(lowest, value);
            highest = Math.max(highest, value);
        }
        String balance = Money.format(values.latest());
        graphics.text(font, balance, left, PADDING, style.text.getArgb(), shadow);
        if (style.change.isEnabled()) {
            double change = values.latest() - first;
            String text = (change > 0 ? "+" : "") + Money.format(change);
            int x = right - font.width(text);
            if (change != 0 && x > left + font.width(balance) + 4)
                graphics.text(font, text, x, PADDING, Metro.accent(element, (change > 0 ? style.gain : style.loss).getArgb()), shadow);
        }
        if (style.limits.isEnabled()) {
            String high = Money.format(highest), low = Money.format(lowest);
            left += Math.max(font.width(high), font.width(low)) + 5;
            graphics.text(font, high, PADDING, top, Metro.soft(element, MUTED), shadow);
            if (highest > lowest) graphics.text(font, low, PADDING, bottom - 8, Metro.soft(element, MUTED), shadow);
            points = values.sample(from, to, Math.max(2, right - left + 1));
        }
        graphics.fill(left, bottom, right, bottom + 1, 0x307fa1bd);
        double range = highest - lowest;
        float previous = Float.NaN;
        int start = 0;
        for (int i = 0; i < points.length; i++) {
            float y = Double.isNaN(points[i]) ? Float.NaN
                    : range == 0 ? (top + bottom) / 2f : bottom - 2 - (float)((points[i] - lowest) / range) * (bottom - top - 4);
            boolean last = i == points.length - 1;
            if (y == previous && !last) continue;
            // One flat piece for as long as the balance stayed the same, then a step to the new one.
            if (!Float.isNaN(previous)) {
                if (style.fill.isEnabled()) graphics.fill(left + start, Math.round(previous), left + i, bottom, fade(Metro.accent(element, style.accent.getArgb())));
                HudPrimitives.line(graphics, left + start, previous, left + i, previous, style.thickness.getFloat(), Metro.accent(element, style.accent.getArgb()));
                if (!Float.isNaN(y) && y != previous)
                    HudPrimitives.line(graphics, left + i, previous, left + i, y, style.thickness.getFloat(), Metro.accent(element, style.accent.getArgb()));
            }
            start = i;
            previous = y;
        }
    }

    private static int fade(int color) { return (color & 0xffffff) | (color >>> 24) / 5 << 24; }
}
