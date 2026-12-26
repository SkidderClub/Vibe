package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.HotbarSwitches;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.hud.OverlaySettings;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

final class HudBlockCounter {
    private final OverlaySettings.BlockCounter settings = new OverlaySettings.BlockCounter(setting -> setting);
    final List<Option> options = settings.all.stream().map(Option::legacy).toList();
    final HudLayout.Element element = new HudLayout.Element("Block Counter", 9, 145, 78, 28, false,
            "Vibe", "Vibe", "Skeet", "LiquidGlass", "Lavalamp", "Windows 8", "Wii");
    private final HudTween amount = new HudTween(), bar = new HudTween(), visibility = new HudTween();
    private ClientLevel level;
    private int baseline;
    private boolean visible;
    private String mode;
    private Frame frame;

    HudBlockCounter() { visibility.snap(0); }

    void measure(Minecraft client, boolean preview) {
        var modules = VibeFabric.MODULES;
        if (!preview && level != client.level) {
            level = client.level;
            baseline = 0;
            visible = false;
            visibility.snap(0);
        }
        boolean total = settings.calculate.is("Total");
        boolean requested = preview || (!settings.scaffold.isEnabled() && !settings.eagle.isEnabled()
                || settings.scaffold.isEnabled() && modules.world.scaffoldAndBlockIn.scaffold.active()
                || settings.eagle.isEnabled() && modules.movement.eagleActive());
        var inventory = client.player == null ? null : client.player.getInventory();
        int selected = HotbarSwitches.selectedSlot(client), count = 0;
        ItemStack sample = ItemStack.EMPTY;
        if (preview) {
            count = 180;
            if (client.level != null && settings.block.isEnabled()) sample = new ItemStack(Items.STONE);
        } else if (inventory != null) {
            for (int i = 0; i < 9; i++) {
                if (!total && i != selected) continue;
                var stack = inventory.getItem(i);
                if (!(stack.getItem() instanceof BlockItem) || stack.isEmpty()) continue;
                count += stack.getCount();
                if (sample.isEmpty() || i == selected) sample = stack;
            }
        }
        float fraction;
        if (preview) fraction = .7f;
        else {
            if (!visible || !settings.calculate.getValue().equals(mode)) baseline = Math.max(1, count);
            baseline = Math.max(baseline, count);
            visible = requested;
            mode = settings.calculate.getValue();
            fraction = requested ? Math.clamp(count / (float)baseline, 0, 1) : 0;
        }
        float duration = settings.animate.isEnabled() ? settings.duration.getFloat() : 0;
        long time = System.nanoTime() / 1_000_000;
        String ease = settings.easing.getValue();
        float opacity = preview ? 1 : visibility.update(requested ? 1 : 0, time, duration, ease);
        float fill = preview ? fraction : bar.update(fraction, time, duration, ease);
        int displayed = preview ? count : Math.round(amount.update(count, time, duration, ease));
        String text = displayed + (settings.label.isEnabled() ? displayed == 1 ? " block" : " blocks" : "");
        String percent = Math.round(fill * 100) + "%";
        boolean circle = settings.bar.isEnabled() && settings.barMode.is("Circle");
        int pad = settings.compact.isEnabled() ? 6 : 10, icon = settings.block.isEnabled() ? 21 : 0;
        int w = client.font.width(text) + icon + (circle ? settings.ringSize.getInt() + 6 : 0) + pad * 2;
        if (settings.bar.isEnabled() && settings.percentage.isEnabled() && !circle) w += client.font.width(percent) + 7;
        if (!settings.compact.isEnabled()) w = Math.max(w, settings.width.getInt());
        int h = Math.max(settings.block.isEnabled() ? 26 : 22,
                circle ? settings.ringSize.getInt() + pad * 2 : settings.bar.isEnabled() ? 28 : 22);
        element.setSize(w, h);
        frame = new Frame(text, percent, count, pad, icon, fill, opacity, circle, sample);
    }

    boolean hasContent() { return frame != null && frame.opacity >= .02f; }

    void draw(GuiGraphicsExtractor graphics, Minecraft client) {
        var data = frame;
        if (data == null || data.opacity < .02f) return;
        int w = element.baseWidth(), h = element.baseHeight();
        HudOverlays.panel(graphics, element, settings, 0, 0, w, h, data.opacity);
        boolean metro = Metro.on(element);
        int red = Math.min(settings.redAt.getInt(), settings.yellowAt.getInt());
        int yellow = Math.max(settings.redAt.getInt(), settings.yellowAt.getInt());
        boolean warn = settings.warning.isEnabled() && data.count <= yellow;
        int textColor = warn ? data.count <= red ? settings.red.getArgb() : settings.yellow.getArgb() : settings.text.getArgb();
        if (metro && warn) {
            // The whole tile warns, its lettering stays white.
            int tile = data.count <= red ? Metro.CRIMSON : Metro.ORANGE;
            if (Wii.on(element)) Wii.channel(graphics, 0, 0, w, h, Wii.color(tile), data.opacity);
            else Metro.tile(graphics, 0, 0, w, h, tile, data.opacity);
            textColor = settings.text.getArgb();
        }
        int reserve = settings.bar.isEnabled() && !data.circle ? 4 : 0;
        if (data.icon > 0 && data.opacity > .35f && !data.sample.isEmpty())
            graphics.item(data.sample, data.pad, (h - reserve - 16) / 2);
        int textY = Glass.capTop(h - reserve);
        graphics.text(client.font, data.text, data.pad + data.icon, textY, HudPrimitives.alpha(textColor, data.opacity), settings.shadow.isEnabled());
        if (!settings.bar.isEnabled()) return;

        int barColor = HudPrimitives.alpha(warn && !metro ? textColor : Metro.accent(element, settings.barColor.getArgb()), data.opacity);
        int empty = HudPrimitives.alpha(metro ? 0x40000000 : settings.barEmpty.getArgb(), data.opacity);
        String theme = element.theme();
        float glow = settings.barGlow.isEnabled() && (data.circle || theme.equals("Lavalamp") || theme.equals("LiquidGlass"))
                ? settings.barGlowStrength.getFloat() : 0;
        float thickness = settings.barThickness.getFloat();
        if (data.circle) {
            float cx = w - data.pad - settings.ringSize.getFloat() / 2, cy = h / 2f, radius = (settings.ringSize.getFloat() - thickness) / 2;
            LegacyMenuPaint.progressArc(graphics, cx, cy, radius, thickness, 1, false, empty);
            if (glow > 0) LegacyMenuPaint.softArcGlow(graphics, cx, cy, radius, thickness, data.fill,
                    Math.min(5, 2.5f + glow), HudPrimitives.alpha(barColor, .4f * glow));
            LegacyMenuPaint.progressArc(graphics, cx, cy, radius, thickness, data.fill, false, barColor);
            if (settings.percentage.isEnabled()) {
                int textWidth = client.font.width(data.percent);
                float scale = Math.min(.75f, (radius * 2 - thickness - 2) / textWidth);
                graphics.pose().pushMatrix().translate(cx - textWidth * scale / 2, cy - 4 * scale).scale(scale);
                try { graphics.text(client.font, data.percent, 0, 0, HudPrimitives.alpha(textColor, data.opacity), false); }
                finally { graphics.pose().popMatrix(); }
            }
            return;
        }
        int barWidth = w - data.pad * 2, fill = Math.round(barWidth * data.fill), barHeight = Math.round(thickness), y = h - 4 - barHeight;
        Glass.round(graphics, data.pad, y, barWidth, barHeight, barHeight / 2, empty);
        if (fill > 0) {
            ClickThemeDesign.lavaHalo(graphics, data.pad, y, fill, barHeight, barHeight / 2, barColor, glow);
            Glass.round(graphics, data.pad, y, fill, barHeight, barHeight / 2, barColor);
        }
        if (settings.percentage.isEnabled())
            graphics.text(client.font, data.percent, w - data.pad - client.font.width(data.percent), textY,
                    HudPrimitives.alpha(textColor, data.opacity), settings.shadow.isEnabled());
    }

    private record Frame(String text, String percent, int count, int pad, int icon, float fill,
                         float opacity, boolean circle, ItemStack sample) { }
}
