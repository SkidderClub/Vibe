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

    private static boolean enabled(Esp settings) { return settings.module.active() && (settings.hasShader() || settings.modes.selected("Chams")); }

    public static int entityMask(Entity entity) {
        Minecraft client = Minecraft.getInstance();
        if (!entity.isAlive() || entity.isSpectator()
                || entity != client.player && entity == client.getCameraEntity()) return 0;
        Esp settings;
        if (entity instanceof Player) settings = VibeFabric.MODULES.players;
        else if (entity instanceof ItemEntity) settings = VibeFabric.MODULES.items;
        else return 0;
        int configured = entity instanceof ItemEntity item && !settings.item.visible(item.getItem()) ? 0
                : mask(settings, entity.getBoundingBox().getCenter(), entity instanceof Player p ? settings.profiles.kind(p) : "Players");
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
        var settings = VibeFabric.MODULES.chests;
        if (!enabled(settings)) return 0;
        var level = Minecraft.getInstance().level;
        if (level == null || !settings.chest.enabled(dev.vibe.fabric.module.ChestAppearance.type(level.getBlockState(pos)))) return 0;
        return mask(settings, Vec3.atCenterOf(pos), "Players");
    }

    private static int mask(Esp settings, Vec3 point, String kind) {
        if (!enabled(settings)) return 0;
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || client.player == null) return 0;
        Vec3 eye = client.gameRenderer.mainCamera().position();
        if (settings.chest != null && eye.distanceTo(point) > settings.chest.distance.number()) return 0;
        return appearance(settings, false, kind, eye.distanceTo(point));
    }

    public static int appearance(Esp settings, boolean behind, String kind, double distance) {
        var shaders = settings.effects.shaders(kind);
        int flags = 0;
        int bit = 1;
        for (var effect : dev.vibe.fabric.module.EspEffects.ShaderEffect.MENU_ORDER) {
            if (shaders.selected(effect) && distance <= shaders.get(effect).range.getDouble()) flags |= bit;
            bit <<= 1;
        }
        if (settings.profiles != null && settings.modes.selected("Chams")) flags |= 16;
        if (flags == 0) return 0;
        int row = settings.profiles != null ? dev.vibe.fabric.module.EspProfile.NAMES.indexOf(kind)
                : settings.item == null ? 3 : 4;
        return 0xff80e700 | (behind ? 0x200000 : 0) | flags << 16 | row;
    }

    /** Armour is submitted separately from the player's skin. Preserve any
     * independent Fire, Glow, Waves or Glass channels in the same outline. */
    public static int armorMask(int color) {
        if ((color & 0xd0ff00) != 0x90e700 || (color & 255) >= 3) return color;
        // The compositor can apply Visible Armor and Invisible Armor independently
        // with the same per-pixel depth comparison as the body.
        return (color & ~0x00ff00) | 0x00e800;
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
