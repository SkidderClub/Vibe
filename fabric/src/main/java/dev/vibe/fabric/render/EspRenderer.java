package dev.vibe.fabric.render;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Esp;
import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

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
        int range = VibeFabric.MODULES.chests.range.number();
        BlockPos origin = client.player.blockPosition();
        List<BlockPos> visible = new ArrayList<>();
        for (int x = (origin.getX() - range) >> 4; x <= (origin.getX() + range) >> 4; x++) {
            for (int z = (origin.getZ() - range) >> 4; z <= (origin.getZ() + range) >> 4; z++) {
                LevelChunk chunk = level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false);
                if (chunk == null) continue;
                chunk.getBlockEntities().forEach((pos, entity) -> {
                    if (entity instanceof ChestBlockEntity || entity instanceof EnderChestBlockEntity) visible.add(pos.immutable());
                });
            }
        }
        chests = List.copyOf(visible);
    }

    public void submit(LevelSubmitContext context) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || client.player == null) return;
        Esp players = VibeFabric.MODULES.players, containers = VibeFabric.MODULES.chests, items = VibeFabric.MODULES.items;
        if (!players.module.active() && !containers.module.active() && !items.module.active()) return;
        Vec3 origin = client.gameRenderer.mainCamera().position();
        try (var collector = context.levelRenderer().collectPerFrameRenderThreadGizmos()) {
            if (players.module.active() && !players.hasShader()) {
                GizmoStyle style = style(players);
                float partial = context.levelState().cameraRenderState.cameraEntityPartialTicks;
                for (var player : client.level.players()) {
                    if (player == client.player || player == client.getCameraEntity() || !player.isAlive() || player.isSpectator()
                            || player.position().distanceToSqr(origin) > square(players.range.number())) continue;
                    Vec3 offset = player.getPosition(partial).subtract(player.position());
                    draw(player.getBoundingBox().move(offset), players, style);
                }
            }
            if (items.module.active() && !items.hasShader()) {
                GizmoStyle style = style(items);
                for (var entity : client.level.entitiesForRendering()) {
                    if (entity instanceof ItemEntity && entity.isAlive() && entity.position().distanceToSqr(origin) <= square(items.range.number()))
                        draw(entity.getBoundingBox(), items, style);
                }
            }
            if (containers.module.active() && !containers.hasShader() && level == client.level) {
                GizmoStyle style = style(containers);
                for (BlockPos pos : chests) {
                    if (Vec3.atCenterOf(pos).distanceToSqr(origin) > square(containers.range.number())) continue;
                    var entity = level.getBlockEntity(pos);
                    if (!(entity instanceof ChestBlockEntity || entity instanceof EnderChestBlockEntity)) continue;
                    draw(new AABB(pos.getX() + .0625, pos.getY(), pos.getZ() + .0625,
                            pos.getX() + .9375, pos.getY() + .875, pos.getZ() + .9375), containers, style);
                }
            }
        }
    }

    private static void draw(AABB box, Esp options, GizmoStyle style) {
        var gizmo = Gizmos.cuboid(box, style);
        if (options.throughWalls.on()) gizmo.setAlwaysOnTop();
    }

    private static GizmoStyle style(Esp options) {
        int stroke = switch (options.color.value()) {
            case "Gold" -> 0xffffce72;
            case "Red" -> 0xffff6577;
            case "Violet" -> 0xffbd9bff;
            case "White" -> 0xfff3f5ff;
            case "Rainbow" -> Color.HSBtoRGB((System.currentTimeMillis() % 6000L) / 6000f, .66f, 1);
            default -> 0xff55e5f4;
        };
        int fill = (stroke & 0x00ffffff) | 0x35000000;
        return switch (options.style.value()) {
            case "Fill" -> GizmoStyle.fill(fill);
            case "Both" -> GizmoStyle.strokeAndFill(stroke, 1.6f, fill);
            default -> GizmoStyle.stroke(stroke, 1.6f);
        };
    }

    private static int square(int range) { return range * range; }
}
