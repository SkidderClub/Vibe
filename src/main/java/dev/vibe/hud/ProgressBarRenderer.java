package dev.vibe.hud;

import dev.vibe.Vibe;
import dev.vibe.module.ModuleManager;
import dev.vibe.module.impl.client.ChatterModule;
import dev.vibe.module.impl.client.FlagDetectorModule;
import dev.vibe.module.impl.movement.FlyModule;
import dev.vibe.module.impl.movement.PhaseModule;
import dev.vibe.module.impl.world.BedAuraModule;
import dev.vibe.module.impl.world.ChestStealerModule;
import dev.vibe.ui.RenderUtils;
import java.awt.Color;
import java.util.Arrays;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;

final class ProgressBarRenderer {
    private static final String[] SOURCES = {ProgressBarSettings.FLY, ProgressBarSettings.BED,
            ProgressBarSettings.PHASE, ProgressBarSettings.CHATTER, ProgressBarSettings.CHEST, ProgressBarSettings.FLAG};
    private final long started = System.nanoTime();
    private final float[] progress = new float[SOURCES.length];

    void draw(ProgressBarSettings settings, HudManager.HudElement element, ScaledResolution resolution,
            FontRenderer font, boolean preview) {
        Arrays.fill(progress, -1F);
        if (preview) {
            int sample = 0;
            while (sample < SOURCES.length && !settings.sources.isSelected(SOURCES[sample])) sample++;
            progress[sample < SOURCES.length ? sample : 0] = .68F;
        } else {
            readProgress(Vibe.getInstance().getModuleManager(), settings);
        }

        int width = settings.width.getInt(), height = settings.height.getInt();
        int labelHeight = font == null ? 0 : font.FONT_HEIGHT + 2;
        int totalHeight = 0;
        for (int i = 0; i < progress.length; i++) {
            if (progress[i] < 0 || !Float.isFinite(progress[i])) continue;
            if (totalHeight > 0) totalHeight += 5;
            totalHeight += height + (hasLabel(settings, i) ? labelHeight : 0);
        }
        if (totalHeight == 0) return;

        int x = element.left(resolution, width), top = element.top(resolution, totalHeight), y = top;
        double time = (System.nanoTime() - started) * 1E-9;
        for (int i = 0; i < progress.length; i++) {
            if (progress[i] < 0 || !Float.isFinite(progress[i])) continue;
            float value = Math.min(1, progress[i]);
            drawBar(settings, x, y, width, height, value, time);
            y += height;
            if (labelHeight > 0 && hasLabel(settings, i)) {
                String percent = hasPercentage(settings, i) ? (int) (value * 100) + "%" : "";
                String text = settings.labels.isEnabled() ? SOURCES[i] + (percent.isEmpty() ? "" : "  " + percent) : percent;
                if (font.getStringWidth(text) > width && !percent.isEmpty()) text = percent;
                text = font.trimStringToWidth(text, width);
                font.drawStringWithShadow(text, x + (width - font.getStringWidth(text)) / 2F, y + 2, settings.textColor.getArgb());
                y += labelHeight;
            }
            y += 5;
        }
        element.setBounds(x, top, width, totalHeight);
    }

    private void readProgress(ModuleManager modules, ProgressBarSettings settings) {
        if (settings.sources.isSelected(ProgressBarSettings.FLY)) {
            FlyModule fly = modules.getModule(FlyModule.class);
            if (fly != null) progress[0] = fly.getRewoundHudProgress();
        }
        if (settings.sources.isSelected(ProgressBarSettings.BED)) {
            BedAuraModule bed = modules.getModule(BedAuraModule.class);
            if (bed != null) progress[1] = bed.getAuraBreakProgress();
        }
        if (settings.sources.isSelected(ProgressBarSettings.PHASE)) {
            PhaseModule phase = modules.getModule(PhaseModule.class);
            if (phase != null) progress[2] = phase.blinkHudProgress();
        }
        if (settings.sources.isSelected(ProgressBarSettings.CHATTER)) {
            ChatterModule chatter = modules.getModule(ChatterModule.class);
            if (chatter != null && chatter.isEnabled()) progress[3] = chatter.blinkPhase().hudProgress();
        }
        if (settings.sources.isSelected(ProgressBarSettings.CHEST)) {
            ChestStealerModule chestStealer = modules.getModule(ChestStealerModule.class);
            if (chestStealer != null) progress[4] = chestStealer.getLootHudProgress();
        }
        if (settings.sources.isSelected(ProgressBarSettings.FLAG)) {
            FlagDetectorModule flags = modules.getModule(FlagDetectorModule.class);
            if (flags != null) progress[5] = flags.movementPauseProgress();
        }
    }

    private static boolean hasLabel(ProgressBarSettings settings, int source) {
        return settings.labels.isEnabled() || hasPercentage(settings, source);
    }

    private static boolean hasPercentage(ProgressBarSettings settings, int source) {
        return source == 1 && settings.bedPercentage.isEnabled() || source == 4 && settings.chestPercentage.isEnabled();
    }

    private static void drawBar(ProgressBarSettings settings, int x, int y, int width, int height, float progress, double time) {
        float radius = Math.min(settings.radius.getFloat(), height / 2F);
        float fill = width * progress;
        int start = settings.fill.getArgb(), end = start;
        if (settings.colorMode.is("Fade")) {
            end = RenderUtils.blend(start, settings.fade.getArgb(), progress);
        } else if (settings.colorMode.is("Rainbow")) {
            double hue = time * settings.rainbowSpeed.getDouble();
            int alpha = start >>> 24;
            start = rainbow(hue, alpha);
            end = rainbow(hue + .32 * progress, alpha);
        }

        if (settings.glow.isEnabled()) HudBarGlow.line(x, y, fill, height, RenderUtils.blend(start, end, .5F), .85F);
        HudShapes.round(x, y, width, height, radius, settings.track.getArgb());
        HudShapes.gradient(x, y, fill, height, radius, start, end);
        if (settings.bubbles.isEnabled()) bubbles(x, y, fill, height, radius, time, start >>> 24);
        if (!settings.outline.isEnabled()) return;
        int outline = settings.outlineColor.getArgb();
        if (radius > 0) {
            RenderUtils.roundedOutline(x, y, x + width, y + height, radius, 1, outline);
        } else {
            Gui.drawRect(x, y, x + width, y + 1, outline);
            Gui.drawRect(x, y + height - 1, x + width, y + height, outline);
            Gui.drawRect(x, y + 1, x + 1, y + height - 1, outline);
            Gui.drawRect(x + width - 1, y + 1, x + width, y + height - 1, outline);
        }
    }

    private static int rainbow(double hue, int alpha) {
        return RenderUtils.alpha(Color.HSBtoRGB((float) (hue - Math.floor(hue)), .66F, 1), alpha);
    }

    private static void bubbles(float x, float y, float fill, float height, float rounding, double time, int opacity) {
        float inset = rounding + 2;
        float space = fill - inset * 2;
        if (space <= 0 || height < 3 || opacity == 0) return;
        for (int i = 0; i < 7; i++) {
            double rise = time * (.35 + i * .027) + i * .384;
            float age = (float) (rise - Math.floor(rise));
            float radius = Math.min(height * .20F, .65F + i % 4 * .42F);
            float px = x + inset + space * (((i * 3) % 7 + .5F + .26F * (float) Math.sin(time + i)) / 7);
            float py = y + height - radius - (height - 2 * radius) * age;
            int alpha = (int) (opacity * .43F * Math.sin(Math.PI * age));
            HudShapes.round(px - radius, py - radius, 2 * radius, 2 * radius, radius, RenderUtils.alpha(0xFFFFFF, alpha));
        }
    }
}
