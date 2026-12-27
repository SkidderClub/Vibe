package dev.vibe.fabric.screen;

import dev.vibe.fabric.render.WeaponImage;
import dev.vibe.game.slots.WeaponCase.Item;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;

/** Pictures of every weapon with every finish, taken from the real models in the background. */
final class WeaponArt {
    private static final int W = 168, H = 84;
    private record Key(Item item, boolean large) { }
    private static final class Picture {
        final CompletableFuture<int[]> pixels;
        Identifier id;
        Picture(Key key) {
            int size = key.large ? 2 : 1;
            pixels = CompletableFuture.supplyAsync(() -> WeaponImage.of(key.item.weapon(), key.item.skin(), W * size, H * size));
        }
    }
    private static final Map<Key, Picture> PICTURES = new HashMap<>();
    private WeaponArt() { }

    /** Starts painting, so the picture is there when it scrolls in. */
    static void prepare(Item item, boolean large) { PICTURES.computeIfAbsent(new Key(item, large), Picture::new); }

    static boolean ready(Item item) {
        var picture = PICTURES.get(new Key(item, false));
        return picture != null && picture.id != null;
    }

    static void icon(GuiGraphicsExtractor g, Item item, boolean large, int x, int y, int width, int tint) {
        prepare(item, large);
        var picture = PICTURES.get(new Key(item, large));
        int w = large ? W * 2 : W, h = large ? H * 2 : H;
        if (picture.id == null) {
            if (!picture.pixels.isDone()) return;
            var image = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            image.setRGB(0, 0, w, h, picture.pixels.join(), 0, w);
            var id = Identifier.fromNamespaceAndPath("vibe", "casino/" + (item.weapon().name() + "_" + item.skin().name() + (large ? "_large" : "")).toLowerCase(Locale.ROOT));
            CasinoArt.upload(id, image);
            picture.id = id;
        }
        g.blit(GuiPipeline.TEXTURED, picture.id, x, y, 0, 0, width, width / 2, w, h, w, h, tint);
    }
}
