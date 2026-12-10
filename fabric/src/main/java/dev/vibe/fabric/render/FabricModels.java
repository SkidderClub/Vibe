package dev.vibe.fabric.render;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.mojang.renderpearl.api.textures.FilterMode;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.model.BodyPart;
import dev.vibe.model.MeshData;
import dev.vibe.model.ModelLoadOptions;
import dev.vibe.model.ModelLoader;
import dev.vibe.model.PlayerFitter;
import dev.vibe.model.PreparedModel;
import dev.vibe.model.SwordFitter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemDisplayContext;

/** Shares the existing mesh readers and fitters with Legacy, and submits the geometry through Fabric's renderer. */
public final class FabricModels implements AutoCloseable {
    public interface SwordRenderFlag { void vibe$sword(boolean value); }
    public static final ThreadLocal<Boolean> SWORD_SCOPE = ThreadLocal.withInitial(() -> false);
    private static final ModelLoadOptions LIMITS = new ModelLoadOptions(512, 400_000, 32L * 1024 * 1024);
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "Vibe model loader");
        thread.setDaemon(true);
        return thread;
    });
    private final Slot sword = new Slot(true), avatar = new Slot(false);
    private long textureSerial;

    public static Path folder(boolean sword) { return VibeFabric.DIRECTORY.resolve("models").resolve(sword ? "swords" : "players"); }

    public static List<String> files(boolean sword) throws IOException {
        Path directory = folder(sword);
        Files.createDirectories(directory);
        try (var stream = Files.list(directory)) {
            return stream.filter(path -> Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)).map(p -> p.getFileName().toString())
                    .filter(FabricModels::supported).sorted(String.CASE_INSENSITIVE_ORDER).limit(200).toList();
        }
    }

    private static boolean supported(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".glb") || lower.endsWith(".gltf") || lower.endsWith(".obj");
    }

    public void tick(Minecraft client) {
        var settings = VibeFabric.MODULES.visuals;
        boolean active = settings.customModels.active();
        sword.tick(client, active && settings.customSwords.on() ? settings.swordFile.value() : "");
        avatar.tick(client, active && settings.customAvatar.on() ? settings.avatarFile.value() : "");
    }

    public String status(boolean swords) { return (swords ? sword : avatar).status; }

    public static boolean swordContext(ItemDisplayContext context) {
        var options = VibeFabric.MODULES.visuals;
        return switch (context) {
            case FIRST_PERSON_LEFT_HAND, FIRST_PERSON_RIGHT_HAND, THIRD_PERSON_LEFT_HAND, THIRD_PERSON_RIGHT_HAND -> true;
            case GUI, GROUND, FIXED -> options.modelInventory.on();
            default -> false;
        };
    }

    public boolean submitSword(PoseStack pose, SubmitNodeCollector submits, int light, int overlay) {
        if (sword.model == null || !VibeFabric.MODULES.visuals.customModels.active() || !VibeFabric.MODULES.visuals.customSwords.on()) return false;
        float scale = VibeFabric.MODULES.visuals.swordScale.number() / 100f;
        pose.pushPose();
        try {
            pose.scale(scale, scale, scale);
            pose.translate(-.5f, -.5f, -.5f);
            batches(sword.model, sword.model.model.lods[0].parts[0], pose, submits, light, overlay, 0xffffffff);
        } finally { pose.popPose(); }
        return true;
    }

    public boolean submitPlayer(PlayerModel vanilla, AvatarRenderState state, PoseStack pose, SubmitNodeCollector submits,
                                int light, int overlay, int tint, int outline) {
        var settings = VibeFabric.MODULES.visuals;
        if (avatar.model == null || !settings.customModels.active() || !settings.customAvatar.on() || state.isSpectator
                || state.isInvisibleToPlayer || outline != 0 && outline != -1) return false;
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || !settings.modelOtherPlayers.on() && state.id != client.player.getId()) return false;
        var ready = avatar.model;
        vanilla.setupAnim(state);
        ModelPart[] parts = new ModelPart[BodyPart.values().length];
        parts[BodyPart.HEAD.ordinal()] = vanilla.head;
        parts[BodyPart.BODY.ordinal()] = vanilla.body;
        parts[BodyPart.LEFT_ARM.ordinal()] = vanilla.leftArm;
        parts[BodyPart.RIGHT_ARM.ordinal()] = vanilla.rightArm;
        parts[BodyPart.LEFT_LEG.ordinal()] = vanilla.leftLeg;
        parts[BodyPart.RIGHT_LEG.ordinal()] = vanilla.rightLeg;
        double dx = state.x - client.player.getX(), dy = state.y - client.player.getY(), dz = state.z - client.player.getZ();
        int lod = ready.model.lods.length > 1 && dx * dx + dy * dy + dz * dz > 18 * 18 ? 1 : 0;
        var geometry = ready.model.lods[lod].parts;
        for (int i = 0; i < parts.length; i++) {
            var part = parts[i];
            if (!part.visible || geometry[i].length == 0) continue;
            float[] pivot = ready.model.pivots[i];
            var rest = part.getInitialPose();
            pose.pushPose();
            try {
                pose.scale(1 / 16f, 1 / 16f, 1 / 16f);
                pose.translate(pivot[0] + part.x - rest.x(), pivot[1] + part.y - rest.y(), pivot[2] + part.z - rest.z());
                pose.rotate(Axis.ZP, part.zRot);
                pose.rotate(Axis.YP, part.yRot);
                pose.rotate(Axis.XP, part.xRot);
                pose.translate(-pivot[0], -pivot[1], -pivot[2]);
                batches(ready, geometry[i], pose, submits, light, overlay, tint);
            } finally { pose.popPose(); }
        }
        return true;
    }

    private static void batches(RenderModel ready, PreparedModel.Batch[] batches, PoseStack pose, SubmitNodeCollector submits,
                                int light, int overlay, int tint) {
        for (var batch : batches) {
            var material = ready.model.materials.get(batch.material);
            submits.submitCustomGeometry(pose, ready.types.get(batch.material),
                    (matrix, consumer) -> emit(matrix, consumer, batch, material, light, overlay, tint));
        }
    }

    private static void emit(PoseStack.Pose matrix, VertexConsumer consumer, PreparedModel.Batch batch, MeshData.Material material,
                             int light, int overlay, int tint) {
        float[] data = batch.vertices;
        float r = material.color[0] * (tint >>> 16 & 255) / 255f, g = material.color[1] * (tint >>> 8 & 255) / 255f;
        float b = material.color[2] * (tint & 255) / 255f, a = material.color[3] * (tint >>> 24) / 255f;
        for (int vertex = 0; vertex + 2 < batch.vertexCount(); vertex += 3) {
            // The native entity layer uses quads. The fourth vertex leaves the second triangle degenerate.
            for (int corner = 0; corner < 4; corner++) {
                int i = (vertex + Math.min(corner, 2)) * PreparedModel.STRIDE;
                consumer.addVertex(matrix, data[i], data[i + 1], data[i + 2])
                        .setColor(channel(r * data[i + 8]), channel(g * data[i + 9]), channel(b * data[i + 10]), channel(a * data[i + 11]))
                        .setUv(data[i + 6], data[i + 7]).setOverlay(overlay).setLight(light)
                        .setNormal(matrix, data[i + 3], data[i + 4], data[i + 5]);
            }
        }
    }

    private static int channel(float value) { return Math.clamp(Math.round(value * 255f), 0, 255); }

    private RenderModel prepareTextures(Minecraft client, PreparedModel model) {
        List<Identifier> images = new ArrayList<>();
        List<RenderType> types = new ArrayList<>();
        try {
            for (var material : model.materials) {
                var image = material.texture;
                Identifier id = Identifier.fromNamespaceAndPath("vibe", "custom_model/" + textureSerial++);
                boolean translucent = material.alphaMode == MeshData.Material.BLEND;
                boolean masked = material.alphaMode == MeshData.Material.MASK;
                try (var pixels = new NativeImage(image == null ? 1 : image.getWidth(), image == null ? 1 : image.getHeight(), false)) {
                    for (int y = 0; y < pixels.getHeight(); y++) for (int x = 0; x < pixels.getWidth(); x++) {
                        int c = image == null ? -1 : image.getRGB(x, y);
                        if (!translucent) c = (c & 0x00ffffff) | (masked && (c >>> 24) / 255f < material.alphaCutoff ? 0 : 0xff000000);
                        pixels.setPixel(x, y, c);
                    }
                    var sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
                    var texture = TextureResources.from2dImage(id::toString, pixels, sampler);
                    client.getTextureManager().registerProvider(id, new ExternalTextureProvider(texture));
                }
                images.add(id);
                types.add(translucent ? RenderTypes.entityTranslucent(id, false) : RenderTypes.entityCutout(id, false));
            }
        } catch (RuntimeException error) {
            for (Identifier id : images) client.getTextureManager().release(id);
            throw error;
        }
        return new RenderModel(model, List.copyOf(images), List.copyOf(types));
    }

    @Override public void close() {
        sword.cancel(Minecraft.getInstance());
        avatar.cancel(Minecraft.getInstance());
        worker.shutdownNow();
    }

    private record RenderModel(PreparedModel model, List<Identifier> textures, List<RenderType> types) { }
    private record Result(PreparedModel model, String status) { }

    private final class Slot {
        final boolean swords;
        String requested = "", status = "";
        CompletableFuture<Result> pending;
        RenderModel model;

        Slot(boolean swords) { this.swords = swords; }

        void tick(Minecraft client, String selected) {
            if (!requested.equals(selected)) {
                cancel(client);
                requested = selected;
                if (!selected.isEmpty()) {
                    status = "Loading " + selected;
                    pending = CompletableFuture.supplyAsync(() -> load(swords, selected), worker);
                } else status = "";
            }
            if (pending == null || !pending.isDone()) return;
            Result result = pending.join();
            pending = null;
            status = result.status;
            if (result.model != null) {
                try { model = prepareTextures(client, result.model); }
                catch (RuntimeException error) {
                    status = "Could not upload the model";
                    VibeFabric.LOGGER.warn("Could not upload a Vibe custom model", error);
                }
            }
        }

        void cancel(Minecraft client) {
            if (pending != null) pending.cancel(false);
            pending = null;
            if (model != null) {
                for (Identifier id : model.textures) client.getTextureManager().release(id);
                model = null;
            }
        }
    }

    private static Result load(boolean sword, String file) {
        try {
            Path name = Path.of(file);
            if (name.getNameCount() != 1 || name.isAbsolute() || !name.getFileName().toString().equals(file) || !supported(file)) return new Result(null, "Unsupported model file");
            Path path = folder(sword).resolve(name);
            if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) return new Result(null, "Model file is missing");
            var mesh = ModelLoader.load(path.toFile(), LIMITS);
            if (mesh.triangleCount() == 0 || mesh.materials.size() > 48) return new Result(null, "Model has no geometry or too many materials");
            var model = sword ? SwordFitter.prepare(mesh, 3400) : PlayerFitter.prepare(mesh, 5300, 0, true);
            return new Result(model, file + " · " + model.lods[0].triangles + " triangles");
        } catch (IOException | RuntimeException error) {
            VibeFabric.LOGGER.warn("Could not read the selected Vibe custom model", error);
            return new Result(null, "Could not load " + file);
        }
    }
}
