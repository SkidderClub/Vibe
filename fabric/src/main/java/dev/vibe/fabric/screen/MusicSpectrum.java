package dev.vibe.fabric.screen;

import dev.vibe.media.AudioSpectrum;
import dev.vibe.media.MusicSettings;
import java.awt.Color;
import java.util.Arrays;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** MusicVisualizer's original frequency mapping, cubic sampling and time-based release. */
final class MusicSpectrum {
    private final float[] levels = new float[128], peaks = new float[128];
    private long last;

    void draw(GuiGraphicsExtractor graphics, MusicSettings m, AudioSpectrum.Frame frame) {
        int width = graphics.guiWidth(), height = graphics.guiHeight();
        long now = System.nanoTime();
        float dt = last == 0 ? .016f : Math.min(.1f, (now - last) / 1e9f);
        last = now;
        int count = m.bands.getInt();
        float highest = 0, response = .015f + m.smoothing.getFloat() * .004f;
        for (int i = 0; i < count; i++) {
            float target = Math.min(1, frame.band(i, count, m.minHz.getFloat(), m.maxHz.getFloat()) * m.gain.getFloat());
            double time = target > levels[i] ? Math.max(.008, response * .3) : response;
            levels[i] += (target - levels[i]) * (1 - (float)Math.exp(-dt / time));
            peaks[i] = Math.max(levels[i], peaks[i] - dt * .4f);
            highest = Math.max(highest, levels[i]);
        }
        if (highest < .001) return;
        float total = width * m.waveWidth.getFloat() / 100, left = (width - total) / 2;
        float bottom = height - m.bottom.getFloat();
        float amplitude = Math.min(m.waveHeight.getFloat(), Math.max(0, bottom - 5));
        float stroke = m.lineWidth.getFloat() / (float)net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScale();
        float hue = System.currentTimeMillis() % 120000 / 12000f * m.rainbowSpeed.getFloat();
        if (m.style.is("Bars")) {
            float cell = total / count, gap = Math.min(cell * .8f, m.gap.getFloat());
            for (int i = 0; i < count; i++) {
                int bin = m.mirror.isEnabled() ? Math.min(count - 1, Math.abs(i - count / 2) * 2) : i;
                float x = left + i * cell;
                int color = color(m, i / (float)count, hue);
                column(graphics, x, bottom, cell - gap, levels[bin] * amplitude, color, alpha(color, .18f));
                if (m.peaks.isEnabled()) {
                    float y = bottom - peaks[bin] * amplitude;
                    HudPrimitives.line(graphics, x, y, x + cell - gap, y, stroke, color);
                }
            }
            return;
        }

        boolean waves = m.style.is("Waves");
        int layers = waves ? m.layers.getInt() : 1;
        int points = Math.max(24, Math.min(count * 4, (int)total));
        for (int layer = layers - 1; layer >= 0; layer--) {
            float previousX = left, previousY = bottom;
            float intensity = waves ? Math.max(.25f, .75f - layer * .12f) : 1;
            for (int i = 1; i <= points; i++) {
                float t = i / (float)points;
                float x = left + total * t;
                float y = bottom - waveValue(m, count, t, layer) * amplitude * (1 - layer * .13f);
                int color = color(m, t, hue);
                if (waves) column(graphics, previousX, bottom, x - previousX, bottom - (y + previousY) / 2,
                        alpha(color, .72f / (1 + layer * .35f)), alpha(color, .055f));
                HudPrimitives.line(graphics, previousX, previousY, x, y, stroke, alpha(color, intensity));
                previousX = x;
                previousY = y;
            }
        }
    }

    private static void column(GuiGraphicsExtractor g, float x, float bottom, float width, float height, int a, int b) {
        if (height <= 0) return;
        g.pose().pushMatrix().translate(x, bottom - height).scale(width, height);
        g.fillGradient(0, 0, 1, 1, a, b);
        g.pose().popMatrix();
    }

    private static int color(MusicSettings m, float t, float hue) {
        int color = switch (m.waveColor.getValue()) {
            case "Rainbow" -> Color.HSBtoRGB((hue + t) % 1, .75f, 1);
            case "Gradient" -> ClickThemeDesign.mix(m.first.getArgb(), m.second.getArgb(), t);
            default -> m.first.getArgb();
        };
        return alpha(color, m.waveOpacity.getFloat() / 100);
    }

    private static int alpha(int argb, float factor) {
        return ClickThemeDesign.alpha(argb, Math.round((argb >>> 24) * factor));
    }

    private float waveValue(MusicSettings m, int count, float t, int layer) {
        float position = m.mirror.isEnabled() ? Math.abs(t * 2 - 1) : t;
        return sample(levels, count, Math.min(1, position + layer * .012f)) * (float)Math.pow(Math.sin(Math.PI * t), .35);
    }

    private static float sample(float[] values, int count, float position) {
        float p = position * (count - 1);
        int i = (int)p;
        float t = p - i;
        float a = values[Math.max(0, i - 1)], b = values[i];
        float c = values[Math.min(count - 1, i + 1)], d = values[Math.min(count - 1, i + 2)];
        return Math.clamp(.5f * (2*b + (c-a)*t + (2*a-5*b+4*c-d)*t*t + (-a+3*b-3*c+d)*t*t*t), 0f, 1f);
    }
    void clear() {
        if (last == 0) return;
        Arrays.fill(levels, 0);
        Arrays.fill(peaks, 0);
        last = 0;
    }
}
