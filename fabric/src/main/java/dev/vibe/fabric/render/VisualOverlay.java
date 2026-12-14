package dev.vibe.fabric.render;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.screen.LegacyMenuPaint;
import dev.vibe.fabric.mixin.DestroyProgressAccess;
import dev.vibe.fabric.module.VisualModules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

public final class VisualOverlay {
    private static final VisualModules OPTIONS = VibeFabric.MODULES.visuals;
    private VisualOverlay() { }

    public static boolean crosshair(GuiGraphicsExtractor graphics) {
        var client = Minecraft.getInstance();
        if (!OPTIONS.crosshair.active() || client.player == null || client.player.isSpectator()) return false;
        var settings = OPTIONS.hair;
        int x = graphics.guiWidth() / 2 + settings.horizontalOffset.getInt();
        int y = graphics.guiHeight() / 2 + settings.verticalOffset.getInt();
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
        float mining = settings.breakCircle.isEnabled() && client.gameMode != null && client.gameMode.isDestroying()
                ? Math.clamp(((DestroyProgressAccess)client.gameMode).vibe$progress(), 0f, 1f) : 0;
        var pose = graphics.pose();
        pose.pushMatrix().translate(x, y);
        try {
            if (settings.rotate.isEnabled()) pose.rotate((float)(now / 10000.0 * settings.rotationSpeed.getDouble() % 1 * Math.TAU));
            if (settings.style.is("Circle")) {
                int radius = settings.circleRadius.getInt(), detail = settings.circleSegments.getInt();
                if (border > 0) ring(graphics, radius, detail, detail, outline, thickness + border * 2);
                ring(graphics, radius, detail, detail, color, thickness);
            } else if (!settings.style.is("Dot")) {
                int start = -thickness / 2, end = (thickness + 1) / 2;
                arm(graphics, -gap - length, start, -gap, end, color, border, outline);
                arm(graphics, gap + 1, start, gap + length + 1, end, color, border, outline);
                arm(graphics, start, -gap - length, end, -gap, color, border, outline);
                arm(graphics, start, gap + 1, end, gap + length + 1, color, border, outline);
            }
            if (settings.style.is("Dot") || settings.style.is("Cross Dot")
                    || !settings.style.is("Circle") && settings.centerDot.isEnabled())
                arm(graphics, 0, 0, 1, 1, color, border, outline);
        } finally { pose.popMatrix(); }
        if (mining > 0) {
            int bx = x + settings.breakX.getInt(), by = y + settings.breakY.getInt();
            float radius = settings.breakCircleRadius.getFloat(), stroke = settings.breakCircleWidth.getFloat();
            LegacyMenuPaint.progressArc(graphics, bx, by, radius, stroke + 1, 1, false, settings.breakTrack.getArgb());
            LegacyMenuPaint.progressArc(graphics, bx, by, radius, stroke, mining,
                    settings.breakReverse.isEnabled(), settings.breakCircleColor.getArgb());
        }
        if (OPTIONS.crosshairCooldown.on()) {
            float partial = graphics.deltaTracker().getGameTimeDeltaPartialTick(false);
            float attack = client.player.getAttackStrengthScale(partial);
            float item = 1 - client.player.getCooldowns().getCooldownPercent(client.player.getMainHandItem(), partial);
            float ready = Math.clamp(settings.cooldownSource.is("Attack") ? attack
                    : settings.cooldownSource.is("Item") ? item : Math.min(attack, item), 0f, 1f);
            if (ready < 1f || settings.showReady.isEnabled()) {
                int cx = x + settings.cooldownX.getInt(), cy = y + settings.cooldownY.getInt();
                int ink = settings.cooldownMatch.isEnabled() ? color : settings.cooldownColor.getArgb();
                float stroke = settings.cooldownWidth.getFloat();
                boolean reverse = settings.cooldownReverse.isEnabled();
                int track = settings.cooldownTrack.getArgb();
                if (settings.cooldownStyle.is("Ring")) {
                    float radius = settings.cooldownRadius.getFloat();
                    LegacyMenuPaint.progressArc(graphics, cx, cy, radius, stroke + 1, 1, false, track);
                    LegacyMenuPaint.progressArc(graphics, cx, cy, radius, stroke, ready, reverse, ink);
                } else {
                    int extent = settings.style.is("Circle") ? settings.circleRadius.getInt() : settings.style.is("Dot") ? 1 : gap + length;
                    LegacyMenuPaint.progressBar(graphics, cx, cy + extent + thickness + border + 3,
                            settings.cooldownLength.getInt(), stroke, ready, reverse, track, ink);
                }
            }
        }
        return true;
    }

    private static int fade(int color, float opacity) {
        return color & 0xffffff | Math.round((color >>> 24) * opacity) << 24;
    }

    private static void arm(GuiGraphicsExtractor graphics, int left, int top, int right, int bottom,
                            int color, int border, int outline) {
        if (border > 0) graphics.fill(left - border, top - border, right + border, bottom + border, outline);
        graphics.fill(left, top, right, bottom, color);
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

    private static void line(GuiGraphicsExtractor graphics, float x, float y, float toX, float toY, int t, int color) {
        float dx = toX - x, dy = toY - y;
        int length = (int)Math.ceil(Math.hypot(dx, dy));
        if (length <= 0) return;
        graphics.pose().pushMatrix().translate(x, y).rotate((float)Math.atan2(dy, dx));
        graphics.fill(0, -t / 2, length, (t + 1) / 2, color);
        graphics.pose().popMatrix();
    }
}
