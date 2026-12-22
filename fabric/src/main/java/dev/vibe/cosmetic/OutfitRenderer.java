package dev.vibe.cosmetic;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.extension.AvatarLayer;
import dev.vibe.fabric.extension.PlayerSkinProvider;
import dev.vibe.fabric.module.Modules.Module;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.ClientAsset;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;
import org.joml.Vector3f;

public final class OutfitRenderer implements AvatarLayer, PlayerSkinProvider {
    public static final class Preview extends AvatarRenderState {
        private final CosmeticPreset preset;

        public Preview(CosmeticPreset preset) {
            this.preset = preset;
            id = Integer.MIN_VALUE + 42;
        }
    }
    private final CosmeticPresetManager presets;
    private final CosmeticaCatalogService catalog;
    private final Module module;
    private final Map<String, CompletableFuture<Optional<PlayerSkin>>> skins = new HashMap<>();

    public OutfitRenderer(CosmeticPresetManager presets, CosmeticaCatalogService catalog, Module module) {
        this.presets = presets;
        this.catalog = catalog;
        this.module = module;
    }

    private CosmeticPreset resolve(AbstractClientPlayer player) {
        var client = Minecraft.getInstance();
        if (!module.active()) return null;
        if (player == client.player) return presets.getSelected();
        var friend = VibeFabric.FRIENDS.find(player.getGameProfile().name());
        return friend == null ? null : presets.findById(friend.cosmeticPreset());
    }

    private static int frame(CosmeticaAccessory a) {
        return (int)(System.nanoTime() / 50000000L / Math.max(1, a.getTicksPerFrame()) % Math.max(1, a.getFrames()));
    }

    @Override public PlayerSkin skin(AbstractClientPlayer player, PlayerSkin original) {
        var preset = resolve(player);
        if (preset == null) return original;
        return appearance(preset, original, player == Minecraft.getInstance().player
                && preset.isOnlyThirdPerson() && Minecraft.getInstance().options.getCameraType().isFirstPerson());
    }

    public PlayerSkin appearance(CosmeticPreset preset, PlayerSkin original, boolean hideCape) {
        var client = Minecraft.getInstance();
        var body = original.body();
        var model = original.model();
        String name = preset.getSkinName();
        if ("xheist_".equalsIgnoreCase(name)) {
            var id = catalog.defaultSkin();
            if (id != null) {
                body = new ClientAsset.ResourceTexture(id, id);
                model = PlayerModelType.SLIM;
            }
        } else if (!name.isBlank()) {
            var skin = skins.computeIfAbsent(name, n -> CompletableFuture.supplyAsync(() -> client.localProfileResolver().fetchByName(n))
                    .thenCompose(profile -> profile.map(client.getSkinManager()::get)
                            .orElseGet(() -> CompletableFuture.completedFuture(Optional.empty())))
                    .exceptionally(error -> Optional.empty())).getNow(Optional.empty());
            if (skin.isPresent()) {
                body = skin.get().body();
                model = skin.get().model();
            }
        }
        var cape = original.cape();
        if (!hideCape && preset.getCape() != null) {
            var item = preset.getCape();
            var id = catalog.texture(item, false, frame(item));
            if (id != null) cape = new ClientAsset.ResourceTexture(id, id);
        }
        if (body.equals(original.body()) && Objects.equals(cape, original.cape()) && model == original.model()) return original;
        return new PlayerSkin(body, cape, original.elytra(), model, body.equals(original.body()) && original.secure());
    }

    @Override public void submit(PlayerModel body, AvatarRenderState state, PoseStack pose, SubmitNodeCollector submits,
                                 int light, int overlay) {
        var client = Minecraft.getInstance();
        CosmeticPreset preset;
        if (state instanceof Preview preview) preset = preview.preset;
        else {
            if (!module.active() || client.level == null ||
                    !(client.level.getEntity(state.id) instanceof AbstractClientPlayer player)) return;
            preset = resolve(player);
            if (preset == null || player == client.player && preset.isOnlyThirdPerson()
                    && client.options.getCameraType().isFirstPerson()) return;
        }
        if (preset.getAccessories().isEmpty()) return;
        body.setupAnim(state);
        for (var a : preset.getAccessories()) {
            if (!a.isEnabled() || a.isCape() || hidden(a, state)) continue;
            var vertices = catalog.model(a);
            if (vertices.length == 0) continue;
            var id = catalog.texture(a, false, frame(a));
            if (id == null) continue;
            boolean mirror = a.isMirrored();
            var part = switch (a.getAttachment()) {
                case "head" -> body.head;
                case "left_arm" -> mirror ? body.rightArm : body.leftArm;
                case "right_arm" -> mirror ? body.leftArm : body.rightArm;
                case "left_leg" -> mirror ? body.rightLeg : body.leftLeg;
                case "right_leg" -> mirror ? body.leftLeg : body.rightLeg;
                case "body" -> body.body;
                default -> null;
            };
            if (part == null || !part.visible) continue;
            pose.pushPose();
            try {
                part.translateAndRotate(pose);
                pose.scale(mirror ? -1 : 1, -1, -1);
                pose.rotateDegrees(Axis.YP, 180);
                float inset = state.skin.model().name().equals("SLIM") ? .5f : 1;
                float x = a.getAttachment().equals("right_arm") ? inset : a.getAttachment().equals("left_arm") ? -inset : 0;
                float y = part == body.head ? 4 : x == 0 ? -8 : -6;
                pose.translate((a.getOffsetX() + x) / 16, (a.getOffsetY() + y) / 16, a.getOffsetZ() / 16);
                int tint = state.isInvisible ? 0x26ffffff : -1;
                submits.submitCustomGeometry(pose, RenderTypes.entityTranslucent(id, false), (matrix, out) -> {
                    var normal = new Vector3f();
                    var along = new Vector3f();
                    for (int face = 0; face < vertices.length; face += 20) {
                        normal.set(vertices[face + 5] - vertices[face], vertices[face + 6] - vertices[face + 1],
                                vertices[face + 7] - vertices[face + 2]);
                        along.set(vertices[face + 10] - vertices[face], vertices[face + 11] - vertices[face + 1],
                                vertices[face + 12] - vertices[face + 2]);
                        normal.cross(along);
                        if (normal.lengthSquared() < 1e-10f) continue;
                        normal.normalize();
                        for (int i = face; i < face + 20; i += 5)
                            out.addVertex(matrix, vertices[i], vertices[i + 1], vertices[i + 2]).setColor(tint)
                                    .setUv(vertices[i + 3], vertices[i + 4]).setOverlay(overlay)
                                    .setLight(light).setNormal(matrix, normal.x, normal.y, normal.z);
                    }
                });
                // CustomGeometry does not automatically inherit the avatar's outline pass.
                // Submit its textured silhouette to the same outline target as the body.
                int outline = state.outlineColor;
                if (!(state instanceof Preview) && outline != 0) {
                    submits.submitCustomGeometry(pose, RenderTypes.outline(id), (matrix, out) -> {
                        for (int face = 0; face < vertices.length; face += 20) {
                            for (int vertex = 0; vertex < 4; vertex++) {
                                // The negative X scale reverses the winding of mirrored attachments.
                                int i = face + (mirror ? 3 - vertex : vertex) * 5;
                                out.addVertex(matrix, vertices[i], vertices[i + 1], vertices[i + 2])
                                        .setColor(outline).setUv(vertices[i + 3], vertices[i + 4]);
                            }
                        }
                    });
                }
            } finally { pose.popPose(); }
        }
    }

    private static boolean hidden(CosmeticaAccessory a, AvatarRenderState state) {
        return a.hasVisibilityFlag(CosmeticaAccessory.HIDE_WITH_HELMET) && !state.headEquipment.isEmpty()
                || a.hasVisibilityFlag(CosmeticaAccessory.HIDE_WITH_CHESTPLATE) && !state.chestEquipment.isEmpty()
                || a.hasVisibilityFlag(CosmeticaAccessory.HIDE_WITH_LEGGINGS) && !state.legsEquipment.isEmpty()
                || a.hasVisibilityFlag(CosmeticaAccessory.HIDE_WITH_BOOTS) && !state.feetEquipment.isEmpty()
                || a.hasVisibilityFlag(CosmeticaAccessory.HIDE_WITH_CLOAK) && state.skin.cape() != null
                || a.hasVisibilityFlag(CosmeticaAccessory.HIDE_WITH_PARROT)
                        && (state.parrotOnLeftShoulder != null || state.parrotOnRightShoulder != null)
                || a.hasVisibilityFlag(CosmeticaAccessory.HIDE_WITH_ELYTRA) && state.chestEquipment.is(net.minecraft.world.item.Items.ELYTRA);
    }
}
