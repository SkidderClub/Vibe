package dev.vibe.fabric.screen;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Option;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;

final class HudRadar {
    private static final Identifier MAP = Identifier.fromNamespaceAndPath("vibe", "hud/radar_map");
    private static final int GRID = 33, INSET = 4;
    private static final int SELF = 0xffeff8ff, FRIEND = 0xff66e5b3, TARGET = 0xffffa76e, PLAYER = 0xfff47585;

    final HudLayout.Element element = new HudLayout.Element("Radar", -2, 72, 112, 112, false);
    private final Option mode = Option.choice("Mode", "Radar", "Radar", "Map");
    private final Option range = Option.number("Range", 40, 16, 96, 4);
    private final Option rotate = Option.toggle("Rotate with camera", true);
    private final Option sweep = Option.toggle("Search sweep", true).when(() -> mode.value().equals("Radar"));
    private final Option markers = Option.choice("Markers", "Dot", "Dot", "Head", "Square", "Arrow");
    private final Option allies = Option.toggle("Team colors", true);
    private final Option friends = Option.toggle("Friend markers", true);
    private final Option markTargets = Option.toggle("Highlight targets", true);
    private final List<Option> options = List.of(mode, range, rotate, sweep, markers, allies, friends, markTargets);

    private final int[] colors = new int[GRID * GRID], heights = new int[GRID * GRID];
    private ClientLevel world;
    private int scanX, scanZ, scanStep, row = GRID;
    private int mapX, mapZ, mapStep;
    private boolean ready;
    private int refresh;

    List<Option> options() { return options; }

    void tick(Minecraft client) {
        if (world != client.level || !element.enabled() || !mode.value().equals("Map")) {
            if (ready) client.getTextureManager().release(MAP);
            ready = false;
            row = GRID;
            refresh = 0;
            world = client.level;
        }
        if (world == null || client.player == null || !element.enabled() || !mode.value().equals("Map")) return;
        int step = Math.max(1, (int)Math.ceil(range.number() * 2.85 / (GRID - 1)));
        var pos = client.player.blockPosition();
        boolean moved = !ready || mapStep != step || Math.abs(pos.getX() - mapX) >= step || Math.abs(pos.getZ() - mapZ) >= step;
        if (row == GRID && (moved || refresh-- <= 0)) {
            scanStep = step;
            scanX = Math.floorDiv(pos.getX(), step) * step;
            scanZ = Math.floorDiv(pos.getZ(), step) * step;
            row = 0;
        }
        if (row == GRID) return;
        var sample = new BlockPos.MutableBlockPos();
        int end = Math.min(row + 4, GRID);
        for (; row < end; row++) for (int col = 0; col < GRID; col++) {
            int x = scanX + (col - GRID / 2) * scanStep, z = scanZ + (row - GRID / 2) * scanStep;
            var chunk = world.getChunkSource().getChunk(x >> 4, z >> 4, ChunkStatus.FULL, false);
            int i = row * GRID + col;
            colors[i] = 0xff152832;
            heights[i] = Integer.MIN_VALUE;
            if (chunk == null) continue;
            int y = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x & 15, z & 15);
            sample.set(x, y, z);
            var color = chunk.getBlockState(sample).getMapColor(world, sample);
            if (color == MapColor.NONE) continue;
            colors[i] = color.calculateARGBColor(MapColor.Brightness.NORMAL);
            heights[i] = y;
        }
        if (row == GRID) upload(client);
    }

    private void upload(Minecraft client) {
        try (NativeImage image = new NativeImage(GRID, GRID, false)) {
            for (int z = 0; z < GRID; z++) for (int x = 0; x < GRID; x++) {
                int i = z * GRID + x, y = heights[i], color = colors[i];
                int north = z > 0 ? heights[i - GRID] : y;
                float shade = north == Integer.MIN_VALUE || y == Integer.MIN_VALUE ? 1f
                        : 1f + Math.clamp(y - north, -2, 2) * .075f;
                image.setPixel(x, z, 0xff000000
                        | Math.min(255, Math.round((color >>> 16 & 255) * shade)) << 16
                        | Math.min(255, Math.round((color >>> 8 & 255) * shade)) << 8
                        | Math.min(255, Math.round((color & 255) * shade)));
            }
            var texture = TextureResources.from2dImage(() -> MAP.toString(), image,
                    RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
            client.getTextureManager().registerProvider(MAP, new ExternalTextureProvider(texture));
        }
        mapX = scanX;
        mapZ = scanZ;
        mapStep = scanStep;
        refresh = 25;
        ready = true;
    }

    void draw(GuiGraphicsExtractor graphics, Minecraft client, boolean preview) {
        int size = element.baseWidth(), middle = size / 2;
        float pixels = (middle - INSET - 3) / (float)range.number();
        boolean map = mode.value().equals("Map");
        float angle = rotate.on() && client.player != null ? (float)Math.toRadians(180 - client.player.getYRot()) : 0f;
        if (!element.theme().equals("None")) Glass.field(graphics, Glass.Theme.from(element.theme()), 0, 0, size, size, false);
        graphics.enableScissor(INSET, INSET, size - INSET, size - INSET);
        try {
            if (map && ready && client.player != null && !preview) {
                graphics.pose().pushMatrix().translate(middle, middle).rotate(angle);
                int span = Math.max(1, Math.round(GRID * mapStep * pixels));
                int x = (int)Math.round((mapX - client.player.getX()) * pixels - span / 2f);
                int z = (int)Math.round((mapZ - client.player.getZ()) * pixels - span / 2f);
                graphics.blit(GuiPipeline.TEXTURED, MAP, x, z, 0, 0, span, span, GRID, GRID, GRID, GRID);
                graphics.pose().popMatrix();
            } else if (map && preview) {
                graphics.fill(INSET, INSET, size - INSET, size - INSET, 0xff485c3e);
                for (int i = 0; i < 10; i++) graphics.fill(24 + i * 2, INSET + i * 9, 44 + i * 2, INSET + i * 9 + 9, 0xff406779);
                graphics.fill(76, 64, 92, 83, 0xff958b67);
            } else grid(graphics, middle, size);
            if (preview) {
                dot(graphics, middle - 17, middle - 23, FRIEND);
                dot(graphics, middle + 25, middle + 14, TARGET);
                dot(graphics, middle - 29, middle + 20, PLAYER);
            } else if (client.player != null) {
                for (var player : client.level.players()) {
                    if (player == client.player || !player.isAlive() || player.isSpectator()) continue;
                    double dx = player.getX() - client.player.getX(), dz = player.getZ() - client.player.getZ();
                    if (dx * dx + dz * dz > (double)range.number() * range.number()) continue;
                    int x = middle + (int)Math.round((dx * Math.cos(angle) - dz * Math.sin(angle)) * pixels);
                    int z = middle + (int)Math.round((dx * Math.sin(angle) + dz * Math.cos(angle)) * pixels);
                    boolean friendly = friends.on() && VibeFabric.FRIENDS.find(player.getGameProfile().name()) != null;
                    int color = friendly || (allies.on() && client.player.isAlliedTo(player)) ? FRIEND
                            : markTargets.on() && VibeFabric.HUD.recentTarget(player) ? TARGET : PLAYER;
                    marker(graphics, x, z, color, player, angle);
                }
            }
            float heading = rotate.on() ? 0f : client.player == null ? 0f : (float)Math.toRadians(client.player.getYRot() + 180);
            HudPrimitives.arrow(graphics, middle, middle, heading, SELF);
        } finally { graphics.disableScissor(); }
    }

    private void grid(GuiGraphicsExtractor graphics, int middle, int size) {
        graphics.fill(INSET, middle, size - INSET, middle + 1, 0x5987a8be);
        graphics.fill(middle, INSET, middle + 1, size - INSET, 0x5987a8be);
        for (int ring = 1; ring <= 3; ring++) HudPrimitives.ring(graphics, middle, middle, ring * (middle - 7) / 3, 0x5987a8be);
        if (!mode.value().equals("Radar") || !sweep.on()) return;
        float angle = System.nanoTime() % 3_900_000_000L / 3_900_000_000f * (float)(Math.PI * 2);
        for (int i = 0; i < 10; i++) {
            float sweepAngle = angle - .028f * i;
            float radius = middle - 7;
            HudPrimitives.line(graphics, middle, middle, middle + (float)Math.sin(sweepAngle) * radius,
                    middle - (float)Math.cos(sweepAngle) * radius, 1, (0x8d - i * 11) << 24 | 0x7dffcf);
        }
    }

    private void marker(GuiGraphicsExtractor graphics, int x, int z, int color, Player player, float rotation) {
        switch (markers.value()) {
            case "Head" -> {
                if (player instanceof AbstractClientPlayer p) PlayerFaceExtractor.extractRenderState(graphics, p.getSkin(), x - 3, z - 3, 6);
                else dot(graphics, x, z, color);
                graphics.fill(x - 3, z + 3, x + 3, z + 4, color);
            }
            case "Square" -> graphics.fill(x - 2, z - 2, x + 2, z + 2, color);
            case "Arrow" -> HudPrimitives.arrow(graphics, x, z, (float)Math.toRadians(player.getYRot() + 180) + rotation, color);
            default -> dot(graphics, x, z, color);
        }
    }

    private static void dot(GuiGraphicsExtractor graphics, int x, int y, int color) {
        graphics.fill(x - 2, y - 1, x + 3, y + 2, color);
        graphics.fill(x - 1, y - 2, x + 2, y + 3, color);
    }
}
