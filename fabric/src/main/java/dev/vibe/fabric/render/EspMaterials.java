package dev.vibe.fabric.render;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.EspEffects.*;
import dev.vibe.fabric.module.EspProfile;
import dev.vibe.fabric.module.Modules.Esp;
import dev.vibe.ui.render.esp.EspGradient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;

/** One row per appearance. Shared by the world post chain and GUI entity previews.
 * 0..11 = three texels per effect (front, hidden, controls), 12..17 = glass and Chams,
 * 18..19 = gradient mask and direction, 20..83 = the gradient stops sampled in order,
 * 84..87 = N an o front, hidden and two control texels.
 */
public final class EspMaterials {
    private static final Identifier ID = Identifier.fromNamespaceAndPath("vibe", "textures/effect/esp_materials.png");
    private static TextureResources texture;
    private static NativeImage pixels;
    private static int reach;
    private EspMaterials() {}

    public static void update() {
        var modules = VibeFabric.MODULES;
        if (pixels == null) pixels = new NativeImage(88, 5, true);
        reach = 1;
        double time = System.nanoTime() / 1e9;
        for (int i = 0; i < 3; i++) row(modules.players, EspProfile.NAMES.get(i), i, time);
        row(modules.chests, "Players", 3, time);
        row(modules.items, "Players", 4, time);
        pixels.setPixel(17, 0, 0xff000000 | reach << 16);
        if (texture == null) {
            texture = TextureResources.from2dImage(ID::toString, pixels,
                    RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
            Minecraft.getInstance().getTextureManager().registerProvider(ID, new ExternalTextureProvider(texture));
        } else pixels.writeToGpuTexture(RenderSystem.getDevice().createCommandEncoder(), texture.texture());
    }

    public static TextureSetup preview(TextureSetup source) {
        update();
        return TextureSetup.doubleTexture(source.texure0(), source.sampler0(), texture.textureView(), texture.sampler());
    }

    public static void close(Minecraft client) {
        if (texture != null) client.getTextureManager().release(ID);
        if (pixels != null) pixels.close();
        texture = null;
        pixels = null;
    }

    private static int channel(double d) { return (int)Math.round(Math.clamp(d, 0, 1) * 255); }
    private static int pack(double r, double g, double b, double a) {
        return channel(a) << 24 | channel(r) << 16 | channel(g) << 8 | channel(b);
    }
    private static int tint(int argb, int override, double opacity) {
        return (int)Math.round((argb >>> 24) * opacity) << 24 | (override != 0 ? override : argb) & 0xffffff;
    }
    private static void row(Esp esp, String kind, int row, double time) {
        int override = esp.profiles == null ? 0 : esp.profiles.override(kind);
        var shaders = esp.effects.shaders(kind);
        int index = 0, gradientBits = 0;
        for (var effect : ShaderEffect.MENU_ORDER) {
            var s = shaders.get(effect);
            if (esp.module.active() && shaders.selected(effect)) reach = Math.max(reach, switch (s) {
                case FireSettings fire -> Math.max(14, fire.height.getInt() + 2);
                case GlowSettings glow -> glow.radius.getInt() + 1;
                case WaveSettings wave -> wave.reach.getInt() + 1;
                case NanoSettings nano -> (int)Math.ceil(nano.outlineWidth.getDouble()) + 1
                        + (nano.glowStrength.getDouble() > 0 ? nano.glowRadius.getInt() : 0);
                default -> 1;
            });
            int base = effect == ShaderEffect.NANO ? 84 : 3 * index;
            boolean gradient = s.colorMode.is("Global Gradient");
            if (gradient) gradientBits |= 1 << index;
            double alpha = s.opacity.getDouble() / 100;
            int front = gradient && effect == ShaderEffect.NANO ? 0xffffffff : s.resolveColor(0, false, time);
            pixels.setPixel(base, row, tint(front, override, alpha));
            pixels.setPixel(base + 1, row, tint(s.behindWallsColor.getArgb(), override, alpha));
            int params = switch (s) {
                case FireSettings f -> pack(f.outlineWidth.getDouble()/6, f.height.getDouble()/32, f.speed.getDouble()/3, f.glow.getDouble());
                case GlowSettings g -> pack(g.radius.getDouble()/36, g.strength.getDouble()/2, g.softness.getDouble(), 0);
                case WaveSettings w -> pack(w.reach.getDouble()/48, w.spacing.getDouble()/24, w.thickness.getDouble()/5, w.speed.getDouble()/60);
                case GlassSettings g -> {
                    pixels.setPixel(12, row, pack(g.rimStrength.getDouble(),0,0,0));
                    yield pack(g.refraction.getDouble()/14, g.frost.getDouble(), g.tint.getDouble(), g.rimWidth.getDouble()/7);
                }
                case NanoSettings n -> {
                    pixels.setPixel(base + 3, row, pack(n.innerGlow.getDouble()/100, n.fillOpacity.getDouble()/100,
                            n.separateWallColor.isEnabled() ? 1 : 0, 0));
                    yield pack(n.outlineWidth.getDouble()/6, n.glowRadius.getDouble()/36,
                            n.glowStrength.getDouble()/2, n.coreBrightness.getDouble()/100);
                }
                default -> throw new IllegalStateException(effect.label);
            };
            pixels.setPixel(base + 2, row, params);
            index++;
        }
        if (esp.profiles != null) for (int side = 0; side < 2; side++) {
            var c = esp.effects.chams(kind, side == 1);
            if (esp.module.active() && esp.modes.selected("Chams") && c.getMode().is("Glow"))
                reach = Math.max(reach, 12);
            pixels.setPixel(13 + side * 2, row, tint(c.getColor().getArgb(), override, 1));
            pixels.setPixel(14 + side * 2, row, pack(c.getShowSkin().isEnabled() ? 1 : 0,
                    c.getMode().is("Glow") ? 1 : 0, c.getMode().is("Metallic") ? 1 : 0, c.getArmor().isEnabled() ? 1 : 0));
        }
        pixels.setPixel(18, row, gradientBits << 16 | 0xff000000);
        if (gradientBits == 0) return;
        var gradient = new EspGradient(esp.shaderGradient(kind), time);
        pixels.setPixel(19, row, pack(.5+.5*gradient.dx, .5+.5*gradient.dy, gradient.phase/2, 0));
        for (int n = 0; n < 64; n++) pixels.setPixel(20 + n, row, tint(gradient.at(n/63f), override, 1));
    }
}
