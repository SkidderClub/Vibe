package dev.vibe.fabric.render;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.screen.LegacyMenuPaint;
import dev.vibe.fabric.module.VisualModules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class VisualOverlay {
    private static final VisualModules OPTIONS = VibeFabric.MODULES.visuals;
    private VisualOverlay() { }

    public static boolean crosshair(GuiGraphicsExtractor graphics) {
        var client = Minecraft.getInstance();
        if (!OPTIONS.crosshair.active() || client.player == null || client.player.isSpectator()) return false;
        var settings = OPTIONS.hair;
        var window = client.getWindow();
        // The HUD projection divides the framebuffer dimensions by GUI scale without rounding.
        float halfScale = .5f / window.getGuiScale();
        float x = window.getWidth() * halfScale + settings.horizontalOffset.getInt();
        float y = window.getHeight() * halfScale + settings.verticalOffset.getInt();
        int gap = settings.gap.getInt(), length = settings.length.getInt(), thickness = settings.thickness.getInt();
        if (settings.style.is("Dynamic") && settings.movementGap.isEnabled()) {
            double motion = client.player.getDeltaMovement().horizontalDistance() * 9;
            gap += (int)Math.round(Math.min(1, motion) * settings.movementGapAmount.getDouble());
        }
        long now = System.currentTimeMillis();
        int color = fade(settings.color.getArgb(), settings.opacity.getFloat() / 255);
        if (settings.rainbow.isEnabled()) {
            float hue = (float)(now / 12000.0 * settings.rainbowSpeed.getDouble() % 1);
            color = color & 0xff000000 | java.awt.Color.HSBtoRGB(hue, .82f, 1) & 0xffffff;
        }
        int border = settings.outline.isEnabled() ? settings.outlineSize.getInt() : 0;
        int outline = fade(settings.outlineColor.getArgb(), settings.opacity.getFloat() / 255);
        float mining = settings.breakCircle.isEnabled() ? MiningVisuals.crosshair(client) : -1;
        var pose = graphics.pose();
        pose.pushMatrix().translate(x, y);
        try {
            if (settings.rotate.isEnabled()) pose.rotate((float)(now / 10000.0 * settings.rotationSpeed.getDouble() % 1 * Math.TAU));
            if (settings.style.is("Circle")) {
                int radius = settings.circleRadius.getInt(), detail = settings.circleSegments.getInt();
                if (border > 0) ring(graphics, radius, detail, detail, outline, thickness + border * 2);
                ring(graphics, radius, detail, detail, color, thickness);
            } else {
                boolean arms = !settings.style.is("Dot");
                boolean dot = !arms || settings.style.is("Cross Dot") || settings.centerDot.isEnabled();
                if (border > 0) reticle(graphics, arms, dot, gap, length, thickness, border, outline);
                reticle(graphics, arms, dot, gap, length, thickness, 0, color);
            }
        } finally { pose.popMatrix(); }
        if (mining >= 0) {
            float bx = x + settings.breakX.getInt(), by = y + settings.breakY.getInt();
            float radius = settings.breakCircleRadius.getFloat(), stroke = settings.breakCircleWidth.getFloat();
            LegacyMenuPaint.progressArc(graphics, bx, by, radius, stroke + 1, 1, false, settings.breakTrack.getArgb());
            if (mining > 0) LegacyMenuPaint.progressArc(graphics, bx, by, radius, stroke, mining,
                    settings.breakReverse.isEnabled(), settings.breakCircleColor.getArgb());
        }
        if (OPTIONS.crosshairCooldown.on()) {
            float partial = graphics.deltaTracker().getGameTimeDeltaPartialTick(false);
            float attack = client.player.getAttackStrengthScale(partial);
            float item = 1 - client.player.getCooldowns().getCooldownPercent(client.player.getMainHandItem(), partial);
            float ready = Math.clamp(settings.cooldownSource.is("Attack") ? attack
                    : settings.cooldownSource.is("Item") ? item : Math.min(attack, item), 0f, 1f);
            if (ready < 1f || settings.showReady.isEnabled()) {
                float cx = x + settings.cooldownX.getInt(), cy = y + settings.cooldownY.getInt();
                int ink = settings.cooldownMatch.isEnabled() ? color : settings.cooldownColor.getArgb();
                float stroke = settings.cooldownWidth.getFloat();
                boolean reverse = settings.cooldownReverse.isEnabled();
                int track = settings.cooldownTrack.getArgb();
                float glowRadius = settings.cooldownGlow.isEnabled() ? settings.cooldownGlowRadius.getFloat() : 0f;
                int glowColor = fade(settings.cooldownGlowMatch.isEnabled() ? ink : settings.cooldownGlowColor.getArgb(),
                        settings.cooldownGlowStrength.getFloat());
                if (settings.cooldownStyle.is("Ring")) {
                    float radius = settings.cooldownRadius.getFloat();
                    LegacyMenuPaint.progressArc(graphics, cx, cy, radius, stroke + 1, 1, false, track);
                    LegacyMenuPaint.progressArcGlow(graphics, cx, cy, radius, stroke, ready, reverse, glowRadius, glowColor);
                    LegacyMenuPaint.progressArc(graphics, cx, cy, radius, stroke, ready, reverse, ink);
                } else {
                    float extent = settings.style.is("Circle") ? settings.circleRadius.getFloat()
                            : settings.style.is("Dot") ? .5f : gap + length + .5f;
                    LegacyMenuPaint.progressBar(graphics, cx, cy + extent + thickness + border + 3,
                            settings.cooldownLength.getInt(), stroke, ready, reverse, track, ink, glowRadius, glowColor);
                }
            }
        }
        return true;
    }

    private static int fade(int color, float opacity) {
        return color & 0xffffff | Math.round((color >>> 24) * opacity) << 24;
    }

    private static void reticle(GuiGraphicsExtractor g, boolean arms, boolean dot, int gap, int length, int thickness,
                                int padding, int color) {
        if (arms) {
            float start = gap + .5f - padding, end = gap + .5f + length + padding;
            float width = length + 2f * padding;
            float half = thickness * .5f + padding;
            LegacyMenuPaint.rotatedBox(g, -end, -half, width, 2 * half, 0, color);
            LegacyMenuPaint.rotatedBox(g, start, -half, width, 2 * half, 0, color);
            LegacyMenuPaint.rotatedBox(g, -half, -end, 2 * half, width, 0, color);
            LegacyMenuPaint.rotatedBox(g, -half, start, 2 * half, width, 0, color);
        }
        if (dot) {
            float radius = .5f + padding;
            LegacyMenuPaint.rotatedBox(g, -radius, -radius, 2 * radius, 2 * radius, radius, color);
        }
    }

    public static void arrows(GuiGraphicsExtractor graphics) {
        dev.vibe.fabric.VibeFabric.MODULES.world.scaffoldAndBlockIn.hud(graphics);
        var client = Minecraft.getInstance();
        if (!OPTIONS.arrows.active() || client.player == null || client.level == null || client.gui.screen() != null) return;
        OofArrows.draw(graphics, client);
    }

    private static void ring(GuiGraphicsExtractor g, int radius, int segments, int count, int color, float width) {
        float stroke = width / (float)Minecraft.getInstance().getWindow().getGuiScale();
        float length = (float)(2 * radius * Math.sin(Math.PI / segments));
        var pose = g.pose();
        float top = -(float)(radius * Math.cos(Math.PI / segments)) - stroke / 2;
        for (int i = 0; i < count; i++) {
            pose.pushMatrix().rotate((float)(Math.TAU * (i + .5) / segments))
                    .translate(-length / 2, top)
                    .scale(length, stroke);
            g.fill(0, 0, 1, 1, color);
            pose.popMatrix();
        }
    }

}
