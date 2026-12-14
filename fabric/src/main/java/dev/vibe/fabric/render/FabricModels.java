package dev.vibe.fabric.render;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.mojang.renderpearl.api.textures.FilterMode;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.model.BodyPart;
import dev.vibe.model.ModelCompatibility;
import dev.vibe.model.ModelFiles;
import dev.vibe.model.ModelKind;
import dev.vibe.model.SketchfabClient;
import dev.vibe.fabric.module.ModelSettings;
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
    public interface SwordRenderFlag { void vibe$sword(int slot); }
    public static final ThreadLocal<Integer> SWORD_SCOPE = ThreadLocal.withInitial(() -> -1);
    private static final ModelSettings S = VibeFabric.MODULES.visuals.models;
    private final Slot[] blades = {new Slot(true), new Slot(true), new Slot(true), new Slot(true), new Slot(true), new Slot(true)};
    private long nextRefresh;
    private record Quality(int triangles, int texture, int yaw, boolean fix) {}
    private Quality quality;
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "Vibe model loader");
        thread.setDaemon(true);
        return thread;
    });
    private final Slot avatar = new Slot(false);
    private long textureSerial;

    public static Path folder(boolean sword) { return VibeFabric.DIRECTORY.resolve("models").resolve(sword ? "swords" : "players"); }

    public static List<String> files(boolean sword) throws IOException {
        Path directory = folder(sword);
        Files.createDirectories(directory);
        try (var stream = Files.list(directory)) {
            return stream.filter(path -> !path.getFileName().toString().startsWith("."))
                    .filter(path -> Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) || Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)).map(p -> p.getFileName().toString())
                    .filter(name -> supported(name) || Files.isDirectory(directory.resolve(name), LinkOption.NOFOLLOW_LINKS)).sorted(String.CASE_INSENSITIVE_ORDER).limit(200).toList();
        }
    }

    private static boolean supported(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".zip") || lower.endsWith(".glb") || lower.endsWith(".gltf") || lower.endsWith(".obj");
    }

    public void refresh() {
        try {
            S.refresh(true, files(true));
            S.refresh(false, files(false));
        } catch (IOException error) {
            VibeFabric.LOGGER.warn("Could not scan custom models", error);
        }
        nextRefresh = System.nanoTime() + 3_000_000_000L;
    }

    private static ModelCompatibility.Profile profile() {
        return S.modelDefaults.isEnabled() ? ModelCompatibility.profile(S.catalog.find(ModelKind.PLAYERS, S.playerModel.getValue())) : null;
    }

    public void tick(Minecraft client) {
        boolean reload = S.reloadModels.isEnabled();
        if (S.openFolder.isEnabled()) {
            S.openFolder.setEnabled(false);
            VibeFabric.openFolder(folder(true).getParent());
        }
        if (reload || System.nanoTime() >= nextRefresh) refresh();
        var profile = profile();
        var next = new Quality(Integer.parseInt(S.detailLimit.getValue().replace("k", "000")),
                Integer.parseInt(S.textureSize.getValue()), profile == null ? S.playerRotation.getInt() : profile.yaw,
                profile == null ? S.fixPose.isEnabled() : profile.fixPose);
        if (reload || !next.equals(quality)) {
            S.reloadModels.setEnabled(false);
            quality = next;
            for (Slot slot : blades) slot.reset(client);
            avatar.reset(client);
        }
        boolean active = VibeFabric.MODULES.visuals.customModels.active();
        boolean swords = active && S.modes.isSelected(ModelSettings.SWORDS);
        blades[0].tick(client, swords ? S.swordModel.getValue() : "");
        for (int i = 0; i < S.swordModels.length; i++) {
            var choice = S.swordModels[i];
            boolean use = swords && S.perSword.isEnabled() && !choice.is("Global") && !choice.is("Vanilla");
            blades[i + 1].tick(client, use ? choice.getValue() : "");
        }
        avatar.tick(client, active && S.modes.isSelected(ModelSettings.PLAYER_MODEL) ? S.playerModel.getValue() : "");
    }

    public String status(boolean swords) { return (swords ? blades[0] : avatar).status; }

    public static int swordSlot(ItemDisplayContext context, net.minecraft.world.item.ItemStack stack,
                                net.minecraft.world.entity.ItemOwner owner) {
        if (!S.modes.isSelected(ModelSettings.SWORDS)) return -1;
        boolean visible = switch (context) {
            case FIRST_PERSON_LEFT_HAND, FIRST_PERSON_RIGHT_HAND -> S.swordViews.isSelected("First Person");
            case THIRD_PERSON_LEFT_HAND, THIRD_PERSON_RIGHT_HAND -> S.swordViews.isSelected(
                    owner == Minecraft.getInstance().player ? "Third Person" : "Other Players");
            case GUI, GROUND, FIXED -> S.inventorySwords.isEnabled();
            default -> false;
        };
        if (!visible) return -1;
        if (!S.perSword.isEnabled()) return 0;
        int index = switch (net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath()) {
            case "wooden_sword" -> 0;
            case "stone_sword" -> 1;
            case "iron_sword" -> 2;
            case "golden_sword" -> 3;
            case "diamond_sword" -> 4;
            default -> -1;
        };
        if (index < 0 || S.swordModels[index].is("Global")) return 0;
        return S.swordModels[index].is("Vanilla") ? -1 : index + 1;
    }

    public boolean submitSword(PoseStack pose, SubmitNodeCollector submits, int light, int overlay, boolean foil) {
        int index = SWORD_SCOPE.get();
        if (index < 0 || !VibeFabric.MODULES.visuals.customModels.active()) return false;
        Slot sword = blades[index];
        if (sword.model == null) return false;
        float scale = S.swordScale.getFloat();
        pose.pushPose();
        try {
            float[] grip = sword.model.model.anchors;
            pose.translate(-.5f, -.5f, -.5f);
            pose.translate(grip[0] + S.swordOffsetX.getFloat(), grip[1] + S.swordOffsetY.getFloat(), grip[2] + S.swordOffsetZ.getFloat());
            pose.rotateDegrees(Axis.ZP, S.swordRotateZ.getFloat());
            pose.rotateDegrees(Axis.YP, S.swordRotateY.getFloat());
            pose.rotateDegrees(Axis.XP, S.swordRotateX.getFloat());
            pose.scale(scale, scale, scale);
            pose.translate(-grip[0], -grip[1], -grip[2]);
            float x = (float)SwordFitter.ANCHOR[0], y = (float)SwordFitter.ANCHOR[1], z = (float)SwordFitter.ANCHOR[2];
            if (S.reverseBlade.isEnabled()) {
                float mx = (x + grip[3]) / 2, my = (y + grip[4]) / 2;
                pose.translate(mx, my, z);
                pose.rotateDegrees(Axis.ZP, 180);
                pose.translate(-mx, -my, -z);
            }
            if (S.flipBlade.isEnabled()) {
                pose.translate(x, y, z);
                pose.rotate(new org.joml.Quaternionf().rotationAxis((float)Math.PI, grip[3] - x, grip[4] - y, 0));
                pose.translate(-x, -y, -z);
            }
            batches(sword.model, sword.model.model.lods[0].parts[0], pose, submits, light, overlay, 0xffffffff, foil && S.enchantGlint.isEnabled());
        } finally { pose.popPose(); }
        return true;
    }

    public boolean submitPlayer(PlayerModel vanilla, AvatarRenderState state, PoseStack pose, SubmitNodeCollector submits,
                                int light, int overlay, int tint, int outline) {
        var settings = VibeFabric.MODULES.visuals;
        if (avatar.model == null || !settings.customModels.active() || !S.modes.isSelected(ModelSettings.PLAYER_MODEL) || state.isSpectator
                || state.isInvisibleToPlayer || outline != 0 && outline != -1) return false;
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null) return false;
        var entity = client.level.getEntity(state.id);
        String group = state.id == client.player.getId() ? "Self" :
                entity instanceof net.minecraft.world.entity.player.Player player && VibeFabric.MODULES.friends.isFriend(player) ? "Friends" : "Others";
        if (!S.playerTargets.isSelected(group)) return false;
        if (S.hideCape.isEnabled()) state.showCape = false;
        if (S.hideArmor.isEnabled()) {
            state.headEquipment = state.chestEquipment = state.legsEquipment = state.feetEquipment = net.minecraft.world.item.ItemStack.EMPTY;
        }
        var profile = profile();
        boolean animate = profile == null ? S.animateLimbs.isEnabled() : profile.animate;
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
        int lod = ready.model.lods.length > 1 && dx * dx + dy * dy + dz * dz > S.lodDistance.getDouble() * S.lodDistance.getDouble() ? 1 : 0;
        var geometry = ready.model.lods[lod].parts;
        for (int i = 0; i < parts.length; i++) {
            var part = parts[i];
            if (!part.visible || geometry[i].length == 0) continue;
            float[] pivot = ready.model.pivots[i];
            var rest = part.getInitialPose();
            pose.pushPose();
            try {
                float scale = S.playerScale.getFloat();
                pose.translate(0, 1.5f * (1 - scale), 0);
                pose.scale(scale / 16f, scale / 16f, scale / 16f);
                boolean move = animate;
                if (profile != null && part == vanilla.head) move = profile.head;
                if (profile != null && (part == vanilla.leftLeg || part == vanilla.rightLeg)) move = profile.legs;
                if (move) {
                    pose.translate(pivot[0] + part.x - rest.x(), pivot[1] + part.y - rest.y(), pivot[2] + part.z - rest.z());
                    pose.rotate(Axis.ZP, part.zRot);
                    pose.rotate(Axis.YP, part.yRot);
                    pose.rotate(Axis.XP, part.xRot);
                    pose.translate(-pivot[0], -pivot[1], -pivot[2]);
                }
                batches(ready, geometry[i], pose, submits, light, overlay, tint, false);
            } finally { pose.popPose(); }
        }
        return true;
    }

    private static void batches(RenderModel ready, PreparedModel.Batch[] batches, PoseStack pose, SubmitNodeCollector submits,
                                int light, int overlay, int tint, boolean glint) {
        for (var batch : batches) {
            var material = ready.model.materials.get(batch.material);
            submits.submitCustomGeometry(pose, glint ? RenderTypes.entitySolidGlint(ready.textures.get(batch.material)) : ready.types.get(batch.material),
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
        for (Slot slot : blades) slot.cancel(Minecraft.getInstance());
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
                    var limits = quality;
                    pending = CompletableFuture.supplyAsync(() -> load(swords, selected, limits), worker);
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

        void reset(Minecraft client) {
            cancel(client);
            requested = "";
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

    private static Result load(boolean sword, String file, Quality limits) {
        try {
            var entry = S.catalog.find(sword ? ModelKind.SWORDS : ModelKind.PLAYERS, file);
            if (entry != null) file = ModelFiles.safeName(entry.name);
            Path name = Path.of(file);
            if (name.getNameCount() != 1 || name.isAbsolute() || !name.getFileName().toString().equals(file)
                    || file.equals(".") || file.equals("..")) return new Result(null, "Unsupported model file");
            Path path = folder(sword).resolve(name);
            if (!Files.exists(path)) {
                for (String local : files(sword)) {
                    if (ModelFiles.baseName(new java.io.File(local)).equalsIgnoreCase(file)) {
                        path = folder(sword).resolve(local);
                        break;
                    }
                }
            }
            if (entry != null && !Files.exists(path)) {
                Path token = folder(sword).getParent().resolve(".sketchfab-token");
                if (!Files.isRegularFile(token, LinkOption.NOFOLLOW_LINKS))
                    return new Result(null, "Install the local model or configure models/.sketchfab-token");
                Path staging = Files.createTempDirectory(folder(sword), ".catalog-");
                try {
                    var downloaded = SketchfabClient.download(entry, Files.readString(token).trim(), staging.toFile(), (done, total) -> {});
                    Files.move(downloaded.toPath(), path);
                } finally {
                    if (Files.isDirectory(staging)) {
                        try (var contents = Files.list(staging)) {
                            if (contents.findAny().isEmpty()) Files.deleteIfExists(staging);
                        }
                    }
                }
            }
            if (ModelFiles.isArchive(path.toFile()) && Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) {
                var cache = folder(sword).resolve(".cache");
                Files.createDirectories(cache);
                String key = java.util.UUID.nameUUIDFromBytes((file + Files.getLastModifiedTime(path) + Files.size(path))
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
                Path extracted = cache.resolve(key);
                if (!Files.exists(extracted)) {
                    Path staging = Files.createTempDirectory(cache, "extract-");
                    ModelFiles.extract(path.toFile(), staging.toFile());
                    Files.move(staging, extracted);
                }
                path = extracted;
            }
            if (Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) {
                var nested = ModelFiles.findModelFile(path.toFile());
                if (nested != null) path = nested.toPath();
            }
            if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) || !path.toRealPath().startsWith(folder(sword).toRealPath()))
                return new Result(null, "Install the selected model in " + folder(sword));
            var mesh = ModelLoader.load(path.toFile(), new ModelLoadOptions(limits.texture, 3_000_000, 768L << 20));
            if (mesh.triangleCount() == 0 || mesh.materials.size() > 48) return new Result(null, "Model has no geometry or too many materials");
            var model = sword ? SwordFitter.prepare(mesh, limits.triangles) : PlayerFitter.prepare(mesh, limits.triangles, limits.yaw, limits.fix);
            return new Result(model, file + " · " + model.lods[0].triangles + " triangles");
        } catch (IOException | RuntimeException error) {
            VibeFabric.LOGGER.warn("Could not read the selected Vibe custom model", error);
            return new Result(null, "Could not load " + file);
        }
    }
}
