package dev.vibe.fabric.render;

import dev.vibe.fabric.VibeFabric;
import net.minecraft.client.Minecraft;

/** Publish one value to the chunk compiler workers after the slider settles. */
public final class LavaOpacity {
    private LavaOpacity() {}
    public record Variant(net.minecraft.client.renderer.block.FluidModel original, int alpha,
                          net.minecraft.client.renderer.block.FluidModel model) {}
    public static volatile int alpha = 255;
    private static int pending = 255, wait;

    public static void tick(Minecraft client) {
        var settings = VibeFabric.MODULES.visuals;
        int next = settings.transparentLava.active() ? settings.lavaAlpha.number() : 255;
        if (next != pending) {
            pending = next;
            wait = next == 255 || alpha == 255 ? 0 : 3;
        }
        if (alpha == next || wait-- > 0) return;
        alpha = next;
        if (client.level != null) client.levelRenderer.invalidateCompiledGeometry(client.level, client.options,
                client.gameRenderer.mainCamera(), client.getBlockColors());
    }
}
