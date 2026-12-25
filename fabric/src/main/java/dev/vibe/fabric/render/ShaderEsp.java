package dev.vibe.fabric.render;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Esp;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

public final class ShaderEsp {
    public static final Identifier CHAIN = Identifier.fromNamespaceAndPath("vibe", "esp");

    private ShaderEsp() { }

    public static boolean active() {
        var registry = VibeFabric.MODULES;
        return enabled(registry.players) || enabled(registry.chests) || enabled(registry.items);
    }

    private static boolean enabled(Esp settings) { return settings.module.active() && (settings.hasShader() || settings.modes.selected("Chams")); }

    public static int entityMask(Entity entity) {
        Minecraft client = Minecraft.getInstance();
        if (!entity.isAlive() || entity.isSpectator()
                || entity != client.player && entity == client.getCameraEntity()) return 0;
        Esp settings;
        if (entity instanceof Player player) {
            settings = VibeFabric.MODULES.players;
            if (!enabled(settings) || !dev.vibe.fabric.module.QualityOfLife.showEsp(player)) return 0;
        }
        else if (entity instanceof ItemEntity) settings = VibeFabric.MODULES.items;
        else return 0;
        if (entity instanceof ItemEntity item && !settings.item.visible(item.getItem())) return 0;
        return mask(settings, entity.getBoundingBox().getCenter(), entity instanceof Player p ? settings.profiles.kind(p) : "Players");
    }

    public static int chestMask(net.minecraft.core.BlockPos pos) {
        var settings = VibeFabric.MODULES.chests;
        if (!enabled(settings)) return 0;
        var level = Minecraft.getInstance().level;
        if (level == null || !settings.chest.enabled(dev.vibe.fabric.module.ChestAppearance.type(level.getBlockState(pos)))) return 0;
        Vec3 point = Vec3.atCenterOf(pos);
        int mask = mask(settings, point, "Players");
        if (mask == 0 || !settings.chest.fadeAlpha.on()) return mask;
        // Each effect ends at its own range, usually before the module's maximum. Fade to whichever comes first.
        double reach = 0;
        var shaders = settings.effects.shaders("Players");
        for (var effect : dev.vibe.fabric.module.EspEffects.ShaderEffect.MENU_ORDER)
            if (shaders.selected(effect)) reach = Math.max(reach, shaders.get(effect).range.getDouble());
        reach = Math.min(reach, settings.chest.distance.number());
        double distance = Minecraft.getInstance().gameRenderer.mainCamera().position().distanceTo(point);
        return faded(mask, 1 - distance / reach);
    }

    /** Chests carry their opacity in the green marker, from 200 (invisible) to the usual 231. */
    public static int faded(int mask, double opacity) {
        int level = (int)Math.round(Math.clamp(opacity, 0, 1) * 31);
        return level == 0 ? 0 : mask & ~0xff00 | 200 + level << 8;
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
        for (var effect : dev.vibe.fabric.module.EspEffects.ShaderEffect.MENU_ORDER) {
            if (shaders.selected(effect) && distance <= shaders.get(effect).range.getDouble()) flags |= effect.mask;
        }
        if (settings.profiles != null && settings.modes.selected("Chams")) flags |= 16;
        if (flags == 0) return 0;
        int row = settings.profiles != null ? dev.vibe.fabric.module.EspProfile.NAMES.indexOf(kind)
                : settings.item == null ? 3 : 4;
        return 0xff80e700 | (behind ? 0x200000 : 0) | flags << 16 | row;
    }

    /** Armour is submitted separately from the player's skin. Preserve all shader channels. */
    public static int armorMask(int color) {
        if ((color & 0x90ff00) != 0x90e700 || (color & 255) >= 3) return color;
        // The compositor can apply Visible Armor and Invisible Armor independently
        // with the same per-pixel depth comparison as the body.
        return (color & ~0x00ff00) | 0x00e800;
    }

}
