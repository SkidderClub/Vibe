package dev.vibe.fabric.render;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Esp;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class ShaderEsp {
    public static final Identifier CHAIN = Identifier.fromNamespaceAndPath("vibe", "esp");

    private ShaderEsp() { }

    public static boolean active() {
        var registry = VibeFabric.MODULES;
        return enabled(registry.players) || enabled(registry.chests) || enabled(registry.items) || registry.visuals.itemGlow.active() && registry.visuals.itemGlowDropped.on();
    }

    private static boolean enabled(Esp settings) { return settings.module.active() && settings.hasShader(); }

    public static int entityMask(Entity entity) {
        Minecraft client = Minecraft.getInstance();
        if (entity == client.player || entity == client.getCameraEntity() || !entity.isAlive() || entity.isSpectator()) return 0;
        Esp settings;
        if (entity instanceof Player) settings = VibeFabric.MODULES.players;
        else if (entity instanceof ItemEntity) settings = VibeFabric.MODULES.items;
        else return 0;
        int configured = mask(settings, entity.getBoundingBox().getCenter(), null);
        var visual = VibeFabric.MODULES.visuals;
        if (configured != 0 || !(entity instanceof ItemEntity) || !visual.itemGlow.active() || !visual.itemGlowDropped.on() || client.player == null)
            return configured;
        int range = visual.itemGlowRange.number();
        if (entity.distanceToSqr(client.player) > range * range) return 0;
        var eye = client.gameRenderer.mainCamera().position();
        var hit = client.level.clip(new ClipContext(eye, entity.getBoundingBox().getCenter(), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, client.getCameraEntity()));
        if (hit.getType() != HitResult.Type.MISS) return 0;
        int strength = visual.itemGlowStrength.number();
        if (visual.itemGlowPulse.on()) strength = Math.max(10, (int)(strength * (.8 + .2 * Math.sin(System.nanoTime() / 560_000_000.0))));
        int color = palette(visual.itemGlowColor.value());
        return encode(2, color == 5 ? 2 : 0, color, strength);
    }

    public static int chestMask(net.minecraft.core.BlockPos pos) {
        return mask(VibeFabric.MODULES.chests, Vec3.atCenterOf(pos), pos);
    }

    private static int mask(Esp settings, Vec3 point, net.minecraft.core.BlockPos targetBlock) {
        if (!enabled(settings)) return 0;
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || client.player == null) return 0;
        Vec3 eye = client.gameRenderer.mainCamera().position();
        int range = settings.range.number();
        if (eye.distanceToSqr(point) > range * range) return 0;
        // The native outline target has no model depth. Use the camera ray, excluding the target chest itself.
        var hit = client.level.clip(new ClipContext(eye, point, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, client.getCameraEntity()));
        boolean behind = hit.getType() == HitResult.Type.BLOCK && !hit.getBlockPos().equals(targetBlock);
        int mode = behind ? 0 : settings.shaderColors.choices().indexOf(settings.shaderColors.value());
        int color = palette(behind ? settings.occludedColor.value() : settings.color.value());
        if (!behind && color == 5 && mode == 0) mode = 2;
        return encode(settings.mask(), mode, color, settings.shaderStrength.number());
    }

    private static int palette(String name) {
        return switch (name) {
            case "Gold" -> 1;
            case "Red" -> 2;
            case "Violet" -> 3;
            case "White" -> 4;
            case "Rainbow" -> 5;
            default -> 0;
        };
    }

    static int encode(int effects, int mode, int palette, int strength) {
        int red = 64 | (mode << 4) | effects;
        int blue = (palette << 4) | strength / 10;
        return 0xff000000 | (red << 16) | 0xe700 | blue;
    }
}
