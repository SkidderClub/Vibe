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
        int x = graphics.guiWidth() / 2, y = graphics.guiHeight() / 2;
        int color = VisualModules.tint(OPTIONS.crosshairColor.value());
        int gap = OPTIONS.crosshairGap.number(), length = OPTIONS.crosshairLength.number(), thickness = OPTIONS.crosshairThickness.number();
        if (OPTIONS.crosshairDynamic.on()) gap += (int)Math.min(5, client.player.getDeltaMovement().horizontalDistance() * 14);
        if (OPTIONS.crosshairOutline.on()) drawHair(graphics, x, y, gap, length, thickness + 2, 0xcb000000);
        drawHair(graphics, x, y, gap, length, thickness, color);
        if (OPTIONS.crosshairCooldown.on()) {
            float partial = graphics.deltaTracker().getGameTimeDeltaPartialTick(false);
            float attack = client.player.getAttackStrengthScale(partial);
            float item = client.player.getCooldowns().getCooldownPercent(client.player.getMainHandItem(), partial);
            float ready = Math.clamp(Math.min(attack, 1 - item), 0f, 1f);
            if (ready < 1f) {
                int top = y + gap + length + thickness + 4;
                if (OPTIONS.crosshairBreak.on() && client.gameMode != null && client.gameMode.isDestroying()) top += 5;
                graphics.fill(x - 10, top - 1, x + 10, top + 3, 0xb0000000);
                graphics.fill(x - 9, top, x + 9, top + 2, 0x55ffffff);
                graphics.fill(x - 9, top, x - 9 + Math.round(18 * ready), top + 2, color);
            }
        }
        if (OPTIONS.crosshairBreak.on() && client.gameMode != null && client.gameMode.isDestroying()) {
            float amount = Math.clamp(((DestroyProgressAccess)client.gameMode).vibe$progress(), 0f, 1f);
            int steps = Math.round(amount * 36);
            if (steps > 0) ring(graphics, x, y, length + gap + 5, 36, 0x653d6376, 1);
            ring(graphics, x, y, length + gap + 5, steps, 0xff74eec7, 2);
        }
        return true;
    }

    private static void drawHair(GuiGraphicsExtractor g, int x, int y, int gap, int length, int t, int c) {
        switch (OPTIONS.crosshairMode.value()) {
            case "Dot" -> g.fill(x - t, y - t, x + t + 1, y + t + 1, c);
            case "Circle" -> ring(g, x, y, gap + length / 2, 36, c, t);
            case "Chevron" -> {
                line(g, x - length, y + gap, x, y, t, c);
                line(g, x, y, x + length, y + gap, t, c);
            }
            default -> {
                line(g, x - gap - length, y, x - gap, y, t, c);
                line(g, x + gap, y, x + gap + length, y, t, c);
                line(g, x, y - gap - length, x, y - gap, t, c);
                line(g, x, y + gap, x, y + gap + length, t, c);
            }
        }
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

    private static void ring(GuiGraphicsExtractor g, int x, int y, int r, int count, int color, int t) {
        for (int i = 0; i < count; i++) {
            double a = Math.PI * i / 18, b = Math.PI * (i + 1) / 18;
            line(g, x + (float)Math.sin(a) * r, y - (float)Math.cos(a) * r, x + (float)Math.sin(b) * r,
                    y - (float)Math.cos(b) * r, t, color);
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
