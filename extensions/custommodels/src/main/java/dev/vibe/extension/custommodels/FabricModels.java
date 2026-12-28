package dev.vibe.extension.custommodels;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.mojang.renderpearl.api.textures.FilterMode;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.command.FabricCommands;
import dev.vibe.fabric.extension.CustomModelRenderer;
import dev.vibe.model.BodyPart;
import dev.vibe.model.CustomModelManager;
import dev.vibe.model.MeshData;
import dev.vibe.model.ModelCompatibility;
import dev.vibe.model.ModelKind;
import dev.vibe.model.PreparedModel;
import dev.vibe.model.SwordFitter;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/** Loads models like Vibe Legacy does and submits their geometry through the game's renderer. */
public final class FabricModels implements CustomModelRenderer, AutoCloseable {
    private static final long CHOICES_NANOS = 3_000_000_000L;

    public final CustomModelManager<RenderModel> manager;
    public final ModelSettings settings;
    /** The model for all swords, followed by the ones for single swords. */
    private final CustomModelManager.Request[] swordRequests = new CustomModelManager.Request[6];
    private final RenderModel[] swords = new RenderModel[swordRequests.length];
    private CustomModelManager.Request playerRequest;
    private RenderModel player;
    private long nextRefresh, textureSerial;
    private boolean shown;

    /** @param legacyFolder where Vibe Legacy kept its models, read as well */
    public FabricModels(Path folder, Path legacyFolder) {
        manager = new CustomModelManager<>(folder.toFile(), legacyFolder.toFile(), this::upload);
        settings = new ModelSettings(manager);
    }

    private ModelCompatibility.Profile profile() {
        return settings.modelDefaults.isEnabled()
                ? ModelCompatibility.profile(manager.getCatalog().find(ModelKind.PLAYERS, settings.playerModel.getValue())) : null;
    }

    public void tick(Minecraft client) {
        if (settings.openFolder.isEnabled()) {
            settings.openFolder.setEnabled(false);
            openFolder(null);
        }
        if (settings.reloadModels.isEnabled()) {
            settings.reloadModels.setEnabled(false);
            reload();
        }
        boolean active = settings.module.active();
        manager.tick(active);
        long now = System.nanoTime();
        if (now >= nextRefresh) {
            nextRefresh = now + CHOICES_NANOS;
            settings.refresh();
        }
        if (active) update();
        else if (shown) {
            clear();
            manager.releaseAll();
        }
        shown = active;
        if (client.player == null) return;
        String message;
        for (int i = 0; i < 4 && (message = manager.pollMessage()) != null; i++) FabricCommands.say(message);
    }

    /** Looks up every selected model. The first lookup starts loading it. */
    private void update() {
        boolean blades = settings.shows(ModelKind.SWORDS);
        for (int i = 0; i < swords.length; i++) {
            var choice = i == 0 ? settings.swordModel : settings.swordModels[i - 1];
            boolean used = blades && (i == 0 || settings.perSword.isEnabled() && !choice.is("Global") && !choice.is("Vanilla"));
            swords[i] = used ? manager.get(swordRequests[i] = request(swordRequests[i], ModelKind.SWORDS, choice.getValue(), 0, false)) : null;
        }
        var profile = profile();
        player = settings.shows(ModelKind.PLAYERS) ? manager.get(playerRequest = request(playerRequest, ModelKind.PLAYERS,
                settings.playerModel.getValue(), profile == null ? settings.playerRotation.getInt() : profile.yaw,
                profile == null ? settings.fixPose.isEnabled() : profile.fixPose)) : null;
    }

    private CustomModelManager.Request request(CustomModelManager.Request last, ModelKind kind, String name, int yaw, boolean fixPose) {
        int triangles = settings.triangles(), texture = settings.texture();
        return last != null && last.matches(name, triangles, texture, yaw, fixPose) ? last
                : new CustomModelManager.Request(kind, name, triangles, texture, yaw, fixPose);
    }

    private void clear() {
        java.util.Arrays.fill(swords, null);
        player = null;
    }

    public void reload() {
        clear();
        manager.reload();
        settings.refresh();
        FabricCommands.say("Reloaded custom models.");
    }

    public void openFolder(ModelKind kind) {
        var folder = kind == null ? manager.getRoot() : manager.folder(kind);
        if (VibeFabric.openFolder(folder.toPath())) FabricCommands.say("Opened the model folder.");
        else FabricCommands.say("Model folder: §f" + folder.getAbsolutePath());
    }

    @Override public int swordSlot(ItemDisplayContext context, ItemStack stack, ItemOwner owner) {
        if (!settings.shows(ModelKind.SWORDS)) return -1;
        boolean visible = switch (context) {
            case FIRST_PERSON_LEFT_HAND, FIRST_PERSON_RIGHT_HAND -> settings.swordViews.isSelected("First Person");
            case THIRD_PERSON_LEFT_HAND, THIRD_PERSON_RIGHT_HAND -> settings.swordViews.isSelected(
                    owner == Minecraft.getInstance().player ? "Third Person" : "Other Players");
            case GUI, GROUND, FIXED -> settings.inventorySwords.isEnabled();
            default -> false;
        };
        if (!visible) return -1;
        if (!settings.perSword.isEnabled()) return 0;
        int index = switch (BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath()) {
            case "wooden_sword" -> 0;
            case "stone_sword" -> 1;
            case "iron_sword" -> 2;
            case "golden_sword" -> 3;
            case "diamond_sword" -> 4;
            default -> -1;
        };
        if (index < 0 || settings.swordModels[index].is("Global")) return 0;
        return settings.swordModels[index].is("Vanilla") ? -1 : index + 1;
    }

    @Override public boolean submitSword(int index, PoseStack pose, SubmitNodeCollector submits, int light, int overlay, boolean foil) {
        var sword = swords[index];
        if (sword == null) return false;
        var S = settings;
        float scale = S.swordScale.getFloat();
        pose.pushPose();
        try {
            float[] grip = sword.prepared.anchors;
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
            batches(sword, sword.prepared.lods[0].parts[0], pose, submits, light, overlay, 0xffffffff, foil && S.enchantGlint.isEnabled());
        } finally { pose.popPose(); }
        return true;
    }

    @Override public boolean submitPlayer(PlayerModel vanilla, AvatarRenderState state, PoseStack pose, SubmitNodeCollector submits,
                                int light, int overlay, int tint, int outline) {
        var ready = player;
        var S = settings;
        if (ready == null || state.isSpectator
                || state.isInvisibleToPlayer || outline != 0 && outline != -1) return false;
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null) return false;
        var entity = client.level.getEntity(state.id);
        String group = state.id == client.player.getId() ? "Self" :
                entity instanceof net.minecraft.world.entity.player.Player other && VibeFabric.MODULES.friends.isFriend(other) ? "Friends" : "Others";
        if (!S.playerTargets.isSelected(group)) return false;
        if (S.hideCape.isEnabled()) state.showCape = false;
        if (S.hideArmor.isEnabled()) {
            state.headEquipment = state.chestEquipment = state.legsEquipment = state.feetEquipment = net.minecraft.world.item.ItemStack.EMPTY;
        }
        var profile = profile();
        boolean animate = profile == null ? S.animateLimbs.isEnabled() : profile.animate;
        vanilla.setupAnim(state);
        ModelPart[] parts = new ModelPart[BodyPart.values().length];
        parts[BodyPart.HEAD.ordinal()] = vanilla.head;
        parts[BodyPart.BODY.ordinal()] = vanilla.body;
        parts[BodyPart.LEFT_ARM.ordinal()] = vanilla.leftArm;
        parts[BodyPart.RIGHT_ARM.ordinal()] = vanilla.rightArm;
        parts[BodyPart.LEFT_LEG.ordinal()] = vanilla.leftLeg;
        parts[BodyPart.RIGHT_LEG.ordinal()] = vanilla.rightLeg;
        double dx = state.x - client.player.getX(), dy = state.y - client.player.getY(), dz = state.z - client.player.getZ();
        int lod = ready.prepared.lods.length > 1 && dx * dx + dy * dy + dz * dz > S.lodDistance.getDouble() * S.lodDistance.getDouble() ? 1 : 0;
        var geometry = ready.prepared.lods[lod].parts;
        for (int i = 0; i < parts.length; i++) {
            var part = parts[i];
            if (!part.visible || geometry[i].length == 0) continue;
            float[] pivot = ready.prepared.pivots[i];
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
            var material = ready.prepared.materials.get(batch.material);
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

    private RenderModel upload(PreparedModel model) {
        var client = Minecraft.getInstance();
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
        clear();
        manager.close();
    }

    public record RenderModel(PreparedModel prepared, List<Identifier> textures, List<RenderType> types) implements CustomModelManager.Uploaded {
        @Override public void delete() {
            for (Identifier id : textures) Minecraft.getInstance().getTextureManager().release(id);
        }
    }
}
