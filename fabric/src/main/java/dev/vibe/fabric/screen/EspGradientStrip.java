package dev.vibe.fabric.screen;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import dev.vibe.ui.render.esp.EspGradient;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;

/** Share a small texture for each set of stops. Direction and time never require an upload. */
final class EspGradientStrip {
    private static final EspGradientStrip[] CACHE = new EspGradientStrip[16];
    private static long clock;
    private final Identifier texture;
    private final EspGradient stops;
    private long used;

    private EspGradientStrip(int slot, EspGradient stops) {
        this.stops = stops;
        this.texture = Identifier.fromNamespaceAndPath("vibe", "esp/gradient_" + slot);
        try (NativeImage image = new NativeImage(256, 1, false)) {
            for (int x = 0; x < 256; x++) image.setPixel(x, 0, stops.at(x / 255f));
            var gpu = TextureResources.from2dImage(texture::toString, image,
                    RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
            Minecraft.getInstance().getTextureManager().registerProvider(texture, new ExternalTextureProvider(gpu));
        }
    }

    static Identifier texture(EspGradient gradient) {
        int oldest = 0;
        for (int i = 0; i < CACHE.length; i++) {
            var entry = CACHE[i];
            if (entry == null) { oldest = i; break; }
            if (Arrays.equals(entry.stops.colors, gradient.colors) && Arrays.equals(entry.stops.positions, gradient.positions)) {
                entry.used = ++clock;
                return entry.texture;
            }
            if (entry.used < CACHE[oldest].used) oldest = i;
        }
        var entry = CACHE[oldest] = new EspGradientStrip(oldest, gradient);
        entry.used = ++clock;
        return entry.texture;
    }

    // One bit for screen space, nine bits for degrees and fourteen for the two-cycle phase.
    static int parameters(EspGradient gradient, boolean global, int color) {
        double degrees = Math.toDegrees(Math.atan2(gradient.dy, gradient.dx));
        int angle = Math.floorMod((int)Math.round(degrees), 360);
        int phase = Math.round(gradient.phase * 8192) & 16383;
        return (color & 0xff000000) | (global ? 0x800000 : 0) | (angle << 14) | phase;
    }
}
