package dev.vibe.fabric.render;

import dev.vibe.fabric.screen.EspEditorScreen;
import dev.vibe.fabric.screen.EspLabels;
import dev.vibe.fabric.module.ChestAppearance;
import dev.vibe.ui.render.esp.EspGradient;
import dev.vibe.ui.render.esp.EspLayout;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.QualityOfLife;
import dev.vibe.fabric.module.Modules.Esp;
import dev.vibe.fabric.module.EspProfile.Appearance;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

public final class EspRenderer {
    private ClientLevel level;
    private List<BlockPos> chests = List.of();
    private int refresh;

    public void tick(Minecraft client) {
        if (client.level != level || client.player == null || !VibeFabric.MODULES.chests.module.active()) {
            level = client.level;
            chests = List.of();
            refresh = 0;
        }
        if (level == null || client.player == null || !VibeFabric.MODULES.chests.module.active() || refresh-- > 0) return;
        refresh = 9;
        int range = VibeFabric.MODULES.chests.chest.distance.number();
        BlockPos origin = client.player.blockPosition();
        List<BlockPos> visible = new ArrayList<>();
        for (int x = (origin.getX() - range) >> 4; x <= (origin.getX() + range) >> 4; x++) {
            for (int z = (origin.getZ() - range) >> 4; z <= (origin.getZ() + range) >> 4; z++) {
                LevelChunk chunk = level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false);
                if (chunk == null) continue;
                chunk.getBlockEntities().forEach((pos, entity) -> {
                    if (entity instanceof ChestBlockEntity || entity instanceof EnderChestBlockEntity
                            || entity instanceof ShulkerBoxBlockEntity) visible.add(pos.immutable());
                });
            }
        }
        chests = List.copyOf(visible);
    }

    public void submit(LevelSubmitContext context) {
        SkeletalRenderer.begin();
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || client.player == null) return;
        Esp players = VibeFabric.MODULES.players, containers = VibeFabric.MODULES.chests, items = VibeFabric.MODULES.items;
        if (!players.module.active() && !containers.module.active() && !items.module.active()) return;
        var camera = context.levelState().cameraRenderState;
        Vec3 origin = camera.pos;
        try (var collector = context.levelRenderer().collectPerFrameRenderThreadGizmos()) {
            if (players.module.active() && (players.modes.selected("3D") || players.modes.selected("Skeletal"))) {
                float partial = context.levelState().worldPartialTicks;
                for (var player : client.level.players()) {
                    if (!showsPlayer(client, player)) continue;
                    if (players.modes.selected("Skeletal")) SkeletalRenderer.draw(player, partial);
                    if (!players.modes.selected("3D")) continue;
                    Vec3 offset = player.getPosition(partial).subtract(player.position());
                    var appearance = players.profiles.resolve(player);
                    float alpha = QualityOfLife.opacity(player);
                    if (alpha < 1) appearance = new Appearance(QualityOfLife.tint(appearance.outline(), alpha),
                            QualityOfLife.tint(appearance.fill(), alpha), appearance.width(), appearance.throughWalls());
                    draw(player.getBoundingBox().move(offset), appearance);
                }
            }
            if (items.module.active() && items.modes.selected("3D")) {
                float partial = context.levelState().worldPartialTicks;
                for (var entity : client.level.entitiesForRendering()) {
                    if (!(entity instanceof ItemEntity item) || !entity.isAlive() || !items.item.visible(item.getItem())) continue;
                    var appearance = items.item.resolve(item.getItem());
                    var offset = entity.getPosition(partial).subtract(entity.position());
                    draw(entity.getBoundingBox().move(offset).inflate(.04), appearance);
                }
            }
            if (containers.module.active() && containers.modes.selected("3D") && level == client.level) {
                var gradient = containers.chest.global.on() ? new EspGradient(containers.chest.gradient, System.nanoTime() / 1e9) : null;
                var projection = gradient == null ? null : WorldProjection.view(camera);
                for (BlockPos pos : chests) {
                    Vec3 offset = Vec3.atCenterOf(pos).subtract(origin);
                    float distance = (float)offset.length();
                    if (distance > containers.chest.distance.number() || !level.hasChunkAt(pos)) continue;
                    int type = ChestAppearance.type(level.getBlockState(pos));
                    if (!containers.chest.enabled(type)) continue;
                    int tint = 0;
                    if (gradient != null) {
                        var center = new Vector4f((float)offset.x, (float)offset.y, (float)offset.z, 1).mul(projection);
                        float w = dev.vibe.fabric.screen.MenuScale.hudWidth(), h = dev.vibe.fabric.screen.MenuScale.hudHeight();
                        tint = center.w <= 0 ? gradient.at(.5f)
                                : gradient.sample((1 + center.x / center.w) * w / 2, (1 - center.y / center.w) * h / 2, w, h);
                    }
                    var appearance = containers.chest.resolve(type, distance, tint);
                    draw(chestBounds(pos, type), appearance);
                }
            }
        }
    }

    public void hud(GuiGraphicsExtractor graphics) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || client.player == null || client.gui.screen() instanceof EspEditorScreen) return;
        var state = client.gameRenderer.gameRenderState();
        if (!state.shouldRenderLevel) return;
        var camera = state.levelRenderState.cameraRenderState;
        Vec3 origin = camera.pos;
        var players = VibeFabric.MODULES.players;
        var containers = VibeFabric.MODULES.chests;
        boolean images = players.module.active() && players.modes.selected("Image");
        boolean playerBoxes = has2D(players);
        boolean stats = VibeFabric.MODULES.statsChecker.showing();
        if (!(images || playerBoxes || stats || has2D(containers))) return;
        var projection = WorldProjection.view(camera);
        float partial = state.levelRenderState.worldPartialTicks;
        if (images || playerBoxes || stats) {
            for (var player : client.level.players()) {
                if (!showsPlayer(client, player)) continue;
                var box = player.getBoundingBox().move(player.getPosition(partial).subtract(player.position()));
                if (images) drawImage(graphics, client, projection, origin, box, player, players);
                if (playerBoxes || stats && player != client.player)
                    drawProjected(graphics, projection, origin, box, players, player, -1, null, !playerBoxes);
            }
        }
        if (has2D(containers) && level == client.level) {
            var gradient = containers.chest.global.on() ? new EspGradient(containers.chest.gradient, System.nanoTime() / 1e9) : null;
            for (var chest : chests) {
                if (!level.hasChunkAt(chest)) continue;
                int type = ChestAppearance.type(level.getBlockState(chest));
                if (containers.chest.enabled(type))
                    drawProjected(graphics, projection, origin, chestBounds(chest, type), containers, null, type, gradient, false);
            }
        }
    }

    private static boolean has2D(Esp settings) { return settings.module.active() && settings.modes.selected("2D"); }

    private static boolean showsPlayer(Minecraft client, Player player) {
        return player.isAlive() && !player.isSpectator() && QualityOfLife.showEsp(player)
                && QualityOfLife.opacity(player) > 0
                && (player != client.getCameraEntity() || !client.options.getCameraType().isFirstPerson()
                    || VibeFabric.CAMERA.flying());
    }

    public static boolean replacesNameTag(Minecraft client, Player player) {
        var esp = VibeFabric.MODULES.players;
        return client.level != null && client.level.getEntity(player.getId()) == player
                && !client.gui.hud.isHidden() && !(client.gui.screen() instanceof EspEditorScreen)
                && has2D(esp) && showsPlayer(client, player)
                && esp.profiles.layout(esp.profiles.kind(player)).name.enabled.isEnabled();
    }

    private static void drawImage(GuiGraphicsExtractor g, Minecraft client, Matrix4f matrix, Vec3 eye, AABB bounds,
                                  Player player, Esp settings) {
        var image = settings.profiles.image(settings.profiles.kind(player));
        if (client.player.distanceToSqr(player) > square(image.range.number())) return;
        var head = new Vec3((bounds.minX + bounds.maxX) / 2, bounds.maxY, (bounds.minZ + bounds.maxZ) / 2);
        var point = new Vector4f((float)(head.x - eye.x), (float)(head.y - eye.y), (float)(head.z - eye.z), 1).mul(matrix);
        if (!(point.w > .01f)) return;
        float focal = (float)Math.sqrt(matrix.m00() * matrix.m00() + matrix.m10() * matrix.m10() + matrix.m20() * matrix.m20());
        float scale = .5f * g.guiWidth() * focal / point.w;
        float x = (1 + point.x / point.w) * .5f * g.guiWidth(), y = (1 - point.y / point.w) * .5f * g.guiHeight();
        double extent = scale * image.size.decimal();
        if (x + extent < 0 || x - extent > g.guiWidth() || y < 0 || y - extent - scale * image.offset.decimal() > g.guiHeight()) return;
        if (!image.throughWalls.on()) {
            var context = new net.minecraft.world.level.ClipContext(eye, head.add(0, image.offset.decimal() + image.size.decimal() * .5, 0),
                    net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, client.getCameraEntity());
            if (client.level.clip(context).getType() == net.minecraft.world.phys.HitResult.Type.BLOCK) return;
        }
        EspImage.draw(g, image, x, y, scale, QualityOfLife.opacity(player));
    }

    private AABB chestBounds(BlockPos pos, int type) {
        if (type == ChestAppearance.SHULKER) {
            var shape = level.getBlockState(pos).getShape(level, pos);
            return shape.isEmpty() ? new AABB(pos) : shape.bounds().move(pos);
        }
        return new AABB(pos.getX() + .0625, pos.getY(), pos.getZ() + .0625,
                pos.getX() + .9375, pos.getY() + .875, pos.getZ() + .9375);
    }

    private static void drawProjected(GuiGraphicsExtractor g, Matrix4f projection, Vec3 origin, AABB bounds,
                                      Esp settings, Player player, int chestType, EspGradient gradient, boolean statsOnly) {
        Vec3 center = bounds.getCenter();
        if (settings.chest != null && origin.distanceToSqr(center) > square(settings.chest.distance.number())) return;
        double x0 = Double.POSITIVE_INFINITY, y0 = Double.POSITIVE_INFINITY;
        double x1 = Double.NEGATIVE_INFINITY, y1 = Double.NEGATIVE_INFINITY;
        var point = new Vector4f();
        for (int corner = 0; corner < 8; corner++) {
            point.set((float)(((corner & 1) == 0 ? bounds.minX : bounds.maxX) - origin.x),
                    (float)(((corner & 2) == 0 ? bounds.minY : bounds.maxY) - origin.y),
                    (float)(((corner & 4) == 0 ? bounds.minZ : bounds.maxZ) - origin.z), 1).mul(projection);
            if (point.w <= .0001f || !Float.isFinite(point.x) || !Float.isFinite(point.y)) return;
            double x = (1 + point.x / point.w) * .5 * g.guiWidth(), y = (1 - point.y / point.w) * .5 * g.guiHeight();
            x0 = Math.min(x0, x);
            x1 = Math.max(x1, x);
            y0 = Math.min(y0, y);
            y1 = Math.max(y1, y);
        }
        if (x1 <= 0 || y1 <= 0 || x0 >= g.guiWidth() || y0 >= g.guiHeight()) return;
        var rect = new EspLayout.Rect((float)x0, (float)y0, (float)(x1 - x0), (float)(y1 - y0));
        if (player != null) {
            EspLabels.draw(g, settings.profiles, player, rect, (float)origin.distanceTo(player.position()),
                    player.hurtTime > 0, statsOnly);
        } else {
            EspLabels.chest(g, settings.chest, chestType, (float)origin.distanceTo(center), rect.x, rect.y, rect.w, rect.h, gradient);
        }
    }

    private static void draw(AABB box, Appearance appearance) {
        var style = GizmoStyle.strokeAndFill(appearance.outline(), appearance.width(), appearance.fill());
        var gizmo = Gizmos.cuboid(box, style);
        if (appearance.throughWalls()) gizmo.setAlwaysOnTop();
    }

    private static int square(int range) { return range * range; }
}
