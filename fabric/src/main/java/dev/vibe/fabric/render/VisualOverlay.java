package dev.vibe.fabric.render;

import dev.vibe.fabric.VibeFabric;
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
            if (mining > 0) ring(graphics, settings.breakCircleRadius.getInt(), 96, Math.max(1, Math.round(mining * 96)),
                    settings.breakCircleColor.getArgb(), settings.breakCircleWidth.getFloat());
        } finally { pose.popMatrix(); }
        if (OPTIONS.crosshairCooldown.on()) {
            float partial = graphics.deltaTracker().getGameTimeDeltaPartialTick(false);
            float attack = client.player.getAttackStrengthScale(partial);
            float item = client.player.getCooldowns().getCooldownPercent(client.player.getMainHandItem(), partial);
            float ready = Math.clamp(Math.min(attack, 1 - item), 0f, 1f);
            if (ready < 1f) {
                int extent = settings.style.is("Circle") ? settings.circleRadius.getInt() : settings.style.is("Dot") ? 1 : gap + length;
                if (mining > 0) extent = Math.max(extent, settings.breakCircleRadius.getInt());
                int top = y + extent + thickness + border + 3;
                graphics.fill(x - 10, top - 1, x + 10, top + 3, 0xb0000000);
                graphics.fill(x - 9, top, x + 9, top + 2, 0x55ffffff);
                graphics.fill(x - 9, top, x - 9 + Math.round(18 * ready), top + 2, color);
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
        var client = Minecraft.getInstance();
        if (!OPTIONS.arrows.active() || client.player == null || client.level == null || client.gui.screen() != null) return;
        var camera = client.gameRenderer.mainCamera();
        Matrix4f matrix = camera.getViewRotationProjectionMatrix(new Matrix4f());
        Vec3 origin = camera.position();
        double range = OPTIONS.arrowRange.number();
        String selected = OPTIONS.arrowMode.value();
        int centerX = graphics.guiWidth() / 2, centerY = graphics.guiHeight() / 2, count = 0;
        var input = new Vector4f();
        for (var entity : client.level.entitiesForRendering()) {
            if (entity == client.player || entity == client.getCameraEntity() || !entity.isAlive() || entity.isSpectator()) continue;
            boolean projectile = entity instanceof Projectile;
            if (!(entity instanceof Player) && !projectile || projectile && selected.equals("Players")
                    || !projectile && selected.equals("Projectiles") || entity.position().distanceToSqr(origin) > range * range) continue;
            Vec3 delta = entity.position().add(0, .5 * entity.getBbHeight(), 0).subtract(origin);
            matrix.transform(input.set((float)delta.x, (float)delta.y, (float)delta.z, 1));
            if (input.w > .001 && Math.abs(input.x / input.w) <= 1.05 && Math.abs(input.y / input.w) <= 1.05) continue;
            float ax = input.x, ay = -input.y;
            float length = (float)Math.hypot(ax, ay);
            if (length < .001f) { ax = 0; ay = 1; length = 1; }
            int radius = Math.max(12, Math.min(centerX, centerY) - 25);
            int x = centerX + Math.round(ax / length * radius), y = centerY + Math.round(ay / length * radius);
            int murderer = entity instanceof Player player ? VibeFabric.MODULES.hypixel.murdererColor(player) : 0;
            int color = murderer != 0 ? murderer : projectile ? 0xffffce72 : VisualModules.tint(OPTIONS.arrowColor.value());
            graphics.pose().pushMatrix().translate(x, y).rotate((float)Math.atan2(ax, -ay));
            line(graphics, -4, 4, 0, -5, 2, color);
            line(graphics, 0, -5, 4, 4, 2, color);
            line(graphics, 4, 4, 0, 2, 1, color);
            line(graphics, 0, 2, -4, 4, 1, color);
            graphics.pose().popMatrix();
            if (++count >= 24) break;
        }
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
