package dev.vibe.cosmetic;

import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;

/** Authored models and textures bundled with the client. */
public final class CosmeticaCatalogService {
    private final Map<String, float[]> models = new HashMap<>();
    private final LinkedHashMap<String, Identifier> textures = new LinkedHashMap<>(128, .75f, true);
    private final List<CosmeticaAccessory> catalog;

    public CosmeticaCatalogService() {
        var items = new ArrayList<CosmeticaAccessory>();
        for (var entry : JsonParser.parseString(text("catalog.json")).getAsJsonObject().getAsJsonArray("accessories")) {
            var a = CosmeticaAccessory.fromApi(entry.getAsJsonObject());
            if (a != null) items.add(a);
        }
        catalog = List.copyOf(items);
    }

    public List<CosmeticaAccessory> items() { return catalog; }

    private static InputStream resource(String name) {
        return CosmeticaCatalogService.class.getResourceAsStream("/assets/vibe/cosmetica/" + name);
    }

    private static String text(String path) {
        try (var stream = resource(path)) {
            if (stream == null) throw new FileNotFoundException(path);
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException ex) { throw new UncheckedIOException(ex); }
    }

    private static String safe(String id) { return id.replaceAll("[^A-Za-z0-9_.-]", "_"); }

    float[] model(CosmeticaAccessory item) {
        return models.computeIfAbsent(item.getId(), id -> {
            try { return CosmeticaModel.parse(text("models/" + safe(id) + ".json")).bakedVertices(); }
            catch (RuntimeException bad) { return new float[0]; }
        });
    }

    public Identifier texture(CosmeticaAccessory item, boolean thumbnail, int frame) {
        String id = safe(item.getId());
        return load((thumbnail ? "thumbnails/" : "render-textures/") + id, "textures/" + id,
                frame, Math.max(1, item.getFrames()));
    }

    Identifier defaultSkin() { return load("skins/xheist_", null, -1, 1); }

    private Identifier load(String path, String fallback, int frame, int frames) {
        String key = path + "/" + frame;
        if (textures.containsKey(key)) return textures.get(key);
        InputStream input = resource(path + ".png");
        if (input == null && fallback != null) input = resource(fallback + ".png");
        if (input == null) return null;
        try (var stream = input; var image = NativeImage.read(stream)) {
            var id = Identifier.fromNamespaceAndPath("vibe", "cosmetica/" + UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8)));
            if (frame >= 0 && frames > 1) {
                int h = Math.max(1, image.getHeight() / frames);
                try (var part = new NativeImage(image.getWidth(), h, false)) {
                    image.copyRect(part, 0, h * frame, 0, 0, image.getWidth(), h, false, false);
                    upload(id, part, path.startsWith("thumbnails/"));
                }
            } else upload(id, image, path.startsWith("thumbnails/"));
            textures.put(key, id);
            if (textures.size() > 192) Minecraft.getInstance().getTextureManager().release(textures.pollFirstEntry().getValue());
            return id;
        } catch (IOException ex) { return null; }
    }

    private static void upload(Identifier id, NativeImage image, boolean thumbnail) {
        var sampler = RenderSystem.getSamplerCache().getClampToEdge(thumbnail ? FilterMode.LINEAR : FilterMode.NEAREST);
        var texture = TextureResources.from2dImage(id::toString, image, sampler);
        Minecraft.getInstance().getTextureManager().registerProvider(id, new ExternalTextureProvider(texture));
    }

    public void close() {
        for (var id : textures.values()) Minecraft.getInstance().getTextureManager().release(id);
        textures.clear();
        models.clear();
    }
}
