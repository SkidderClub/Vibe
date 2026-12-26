package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.hud.ProgressBarSettings;
import java.awt.Color;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Legacy progress stack. Measurements and drawing consume the same per-frame samples. */
final class HudProgress {
    private static final String[] SOURCES = {ProgressBarSettings.FLY, ProgressBarSettings.BED,
            ProgressBarSettings.PHASE, ProgressBarSettings.CHATTER, ProgressBarSettings.CHEST, ProgressBarSettings.FLAG};
    private final ProgressBarSettings settings = new ProgressBarSettings(s -> s);
    final List<Option> options = settings.all.stream().map(Option::legacy).toList();
    final HudLayout.Element element = new HudLayout.Element("Bar", 0, 20, 100, 4, true, "None", "None");
    private final float[] samples = new float[SOURCES.length];
    private final long start = System.nanoTime();

    void measure(Minecraft client, boolean preview) {
        Arrays.fill(samples, -1);
        if (preview) {
            int sample = 0;
            while (sample < SOURCES.length && !settings.sources.isSelected(SOURCES[sample])) sample++;
            samples[sample == SOURCES.length ? 0 : sample] = .68f;
        } else if (element.enabled() && client.player != null) {
            var modules = VibeFabric.MODULES;
            if (settings.sources.isSelected(SOURCES[0])) samples[0] = modules.movement.fly.rewoundTimerProgress(client.player);
            if (settings.sources.isSelected(SOURCES[1])) samples[1] = modules.world.bed.breakProgress(client);
            if (settings.sources.isSelected(SOURCES[2])) samples[2] = modules.movement.phase.blinkProgress();
            // The Fabric Chatter port does not yet expose a BlinkPhase session.
            if (settings.sources.isSelected(SOURCES[4])) samples[4] = modules.world.inventory.lootProgress(client);
            if (settings.sources.isSelected(SOURCES[5])) samples[5] = modules.client.movementPauseProgress(client.player);
        }
        int height = 0;
        for (int i = 0; i < samples.length; i++) {
            if (!visible(i)) continue;
            if (height > 0) height += 5;
            height += settings.height.getInt() + (hasLabel(i) ? client.font.lineHeight + 2 : 0);
        }
        element.setSize(settings.width.getInt(), Math.max(settings.height.getInt(), height));
    }

    private boolean visible(int index) { return samples[index] >= 0 && Float.isFinite(samples[index]); }

    boolean hasContent() {
        for (int i = 0; i < samples.length; i++) if (visible(i)) return true;
        return false;
    }

    boolean onChestScreen(Minecraft client) {
        return element.enabled() && settings.sources.isSelected(ProgressBarSettings.CHEST)
                && client.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.ContainerScreen
                && VibeFabric.MODULES.world.inventory.lootProgress(client) >= 0;
    }
    private boolean hasLabel(int i) { return settings.labels.isEnabled() || percent(i); }
    private boolean percent(int i) {
        return i == 1 && settings.bedPercentage.isEnabled() || i == 4 && settings.chestPercentage.isEnabled();
    }

    void draw(GuiGraphicsExtractor g, Minecraft client) {
        int y = 0, w = element.baseWidth(), h = settings.height.getInt();
        double time = (System.nanoTime() - start) * 1e-9;
        for (int i = 0; i < samples.length; i++) {
            if (!visible(i)) continue;
            float fraction = Math.min(1, samples[i]);
            drawBar(g, y, w, h, fraction, time);
            y += h;
            if (hasLabel(i)) {
                String value = percent(i) ? Math.round(fraction * 100) + "%" : "";
                String label = settings.labels.isEnabled() ? SOURCES[i] + (value.isEmpty() ? "" : "  " + value) : value;
                if (!value.isEmpty() && client.font.width(label) > w) label = value;
                label = client.font.plainSubstrByWidth(label, w);
                g.text(client.font, label, (w - client.font.width(label)) / 2, y + 2, settings.textColor.getArgb(), true);
                y += client.font.lineHeight + 2;
            }
            y += 5;
        }
    }

    private void drawBar(GuiGraphicsExtractor g, int y, int w, int h, float fraction, double time) {
        int a = settings.fill.getArgb(), b = a;
        if (settings.colorMode.is("Fade")) b = ClickThemeDesign.mix(a, settings.fade.getArgb(), fraction);
        if (settings.colorMode.is("Rainbow")) {
            double hue = time * settings.rainbowSpeed.getDouble();
            a = rainbow(hue, a >>> 24);
            b = rainbow(hue + .32 * fraction, a >>> 24);
        }
        // Half-pixel corner and bubble sizes in the Legacy editor.
        g.pose().pushMatrix().translate(0, y).scale(.5f);
        int radius = Math.min(Math.round(2 * settings.radius.getFloat()), h);
        int fill = Math.round(2 * w * fraction);
        if (fill > 0 && settings.glow.isEnabled())
            ClickThemeDesign.lavaHalo(g, 0, 0, fill, 2 * h, radius, ClickThemeDesign.mix(a, b, .5f), .85f);
        Glass.round(g, 0, 0, 2 * w, 2 * h, radius, settings.track.getArgb());
        if (fill > 0) {
            if (a == b) Glass.round(g, 0, 0, fill, 2 * h, radius, a);
            else HudPrimitives.roundedGradient(g, 0, 0, fill, 2 * h, radius, a, b);
            if (settings.bubbles.isEnabled()) bubbles(g, fill, 2 * h, radius, time, a >>> 24);
        }
        if (settings.outline.isEnabled()) Glass.roundOutline(g, 0, 0, 2 * w, 2 * h, radius, 2, settings.outlineColor.getArgb());
        g.pose().popMatrix();
    }

    private static int rainbow(double hue, int alpha) {
        return ClickThemeDesign.alpha(Color.HSBtoRGB((float)(hue - Math.floor(hue)), .66f, 1), alpha);
    }

    private static void bubbles(GuiGraphicsExtractor g, int fill, int height, int rounding, double time, int opacity) {
        int inset = rounding + 4, space = fill - inset * 2;
        if (space <= 0 || height < 6 || opacity == 0) return;
        for (int i = 0; i < 7; i++) {
            double rise = time * (.35 + i * .027) + i * .384;
            float age = (float)(rise - Math.floor(rise));
            int r = Math.round(Math.min(height * .2f, 1.3f + i % 4 * .84f));
            int x = inset + Math.round(space * (((i * 3) % 7 + .5f + .26f * (float)Math.sin(time + i)) / 7));
            int y = height - r - Math.round((height - 2 * r) * age);
            int alpha = (int)(opacity * .43 * Math.sin(Math.PI * age));
            Glass.round(g, x - r, y - r, 2 * r, 2 * r, r, ClickThemeDesign.alpha(0xffffff, alpha));
        }
    }
}
