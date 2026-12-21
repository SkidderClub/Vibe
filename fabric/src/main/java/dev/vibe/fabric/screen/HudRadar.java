package dev.vibe.fabric.screen;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.hud.DashboardSettings;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.BindGroupLayouts;
import dev.vibe.fabric.mixin.GuiBlitAccess;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;

final class HudRadar {
    private static final Identifier MAP = Identifier.fromNamespaceAndPath("vibe", "hud/radar_map");
    private static final int GRID = 128, INSET = 3;
    private static final Identifier MASK = Identifier.fromNamespaceAndPath("vibe", "menu/radar_map");
    private static final GuiPipeline TERRAIN = GuiPipeline.of(() -> RenderPipeline.builder()
            .withLocation(MASK).withVertexShader(Identifier.fromNamespaceAndPath("vibe", "menu/glass")).withFragmentShader(MASK)
            .withBindGroupLayout(BindGroupLayouts.PROJECTION)
            .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withCull(false).withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
            .withPrimitiveTopology(PrimitiveTopology.QUADS).build());

    final HudLayout.Element element = new HudLayout.Element("Radar", 12, 60, 144, 144, false,
            "Vibe", "Vibe", "Skeet", "LiquidGlass", "Lavalamp", "Transparent");
    private final DashboardSettings settings = new DashboardSettings(setting -> setting, element.name);
    private final List<Option> options = settings.all.stream().map(Option::legacy).toList();

    private final int[] colors = new int[GRID * GRID], heights = new int[GRID * GRID];
    private ClientLevel world;
    private int scanX, scanZ, scanStep, row = GRID;
    private int mapX, mapZ, mapStep;
    private boolean ready;
    private int refresh;
    private TextureResources terrain;

    List<Option> options() { return options; }

    void measure() {
        int width = settings.width.getInt();
        element.setSize(width, settings.mode.is("Map") && settings.mapCorners.getInt() == 100 ? width : settings.height.getInt());
    }

    private double distance() { return settings.range.getDouble() / settings.zoom.getDouble(); }

    void tick(Minecraft client) {
        boolean active = (element.enabled() || client.gui.screen() instanceof HudEditor) && settings.mode.is("Map");
        if (world != client.level || !active) {
            if (terrain != null) {
                terrain.close();
                terrain = null;
            }
            ready = false;
            row = GRID;
            refresh = 0;
            world = client.level;
        }
        if (world == null || client.player == null || !active) return;
        int step = Math.max(1, (int)Math.ceil(distance() * 2.9 / GRID));
        var pos = client.player.blockPosition();
        boolean moved = !ready || mapStep != step || Math.abs(pos.getX() - mapX) >= 4 || Math.abs(pos.getZ() - mapZ) >= 4;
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
            colors[i] = 0;
            heights[i] = Integer.MIN_VALUE;
            if (chunk == null) continue;
            int y = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x & 15, z & 15);
            if (y < world.getMinY()) continue;
            sample.set(x, y, z);
            var color = chunk.getBlockState(sample).getMapColor(world, sample);
            if (color == MapColor.NONE) continue;
            colors[i] = color.calculateARGBColor(MapColor.Brightness.NORMAL);
            heights[i] = y;
        }
        if (row == GRID) upload();
    }

    private void upload() {
        try (NativeImage image = new NativeImage(GRID, GRID, false)) {
            for (int z = 0; z < GRID; z++) for (int x = 0; x < GRID; x++) {
                int i = z * GRID + x, y = heights[i], color = colors[i];
                if (y == Integer.MIN_VALUE) { image.setPixel(x, z, 0); continue; }
                int north = z > 0 ? heights[i - GRID] : y;
                float shade = north == Integer.MIN_VALUE || y == Integer.MIN_VALUE ? 1f
                        : 1f + Math.clamp(y - north, -2, 2) * .075f;
                image.setPixel(x, z, 0xff000000
                        | Math.min(255, Math.round((color >>> 16 & 255) * shade)) << 16
                        | Math.min(255, Math.round((color >>> 8 & 255) * shade)) << 8
                        | Math.min(255, Math.round((color & 255) * shade)));
            }
            if (terrain == null) terrain = TextureResources.from2dImage(MAP::toString, image,
                    RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
            else image.writeToGpuTexture(RenderSystem.getDevice().createCommandEncoder(), terrain.texture());
        }
        mapX = scanX;
        mapZ = scanZ;
        mapStep = scanStep;
        refresh = 25;
        ready = true;
    }

    void draw(GuiGraphicsExtractor g, Minecraft client, boolean preview) {
        int w = element.baseWidth(), h = element.baseHeight();
        float cx = w / 2f, cy = h / 2f;
        float pixels = (float)(Math.min(w, h) / (2 * distance()));
        boolean map = settings.mode.is("Map");
        float partial = g.deltaTracker().getGameTimeDeltaPartialTick(false);
        var center = client.player == null ? null : client.player.getPosition(partial);
        float yaw = client.player == null ? 180 : client.player.getViewYRot(partial);
        float angle = settings.rotate.isEnabled() ? (float)Math.toRadians(180 - yaw) : 0;
        if (!map) HudOverlays.panel(g, element, settings, 0, 0, w, h, 1);
        else if (settings.border.isEnabled() && !element.theme().equals("Transparent"))
            Glass.roundOutline(g, 0, 0, w, h, Math.round(Math.min(w, h) * settings.mapCorners.getFloat() / 200),
                    1, ClickThemeDesign.alpha(settings.accent.getArgb(), 90));
        g.enableScissor(INSET, INSET, w - INSET, h - INSET);
        try {
            if (!map) grid(g, w, h);
            else if (ready && center != null && client.level == world) drawTerrain(g, center, w, h, pixels, angle);
            else g.text(client.font, "Loading terrain…", 9, (int)cy - 4, 0xff9ca9bb, settings.shadow.isEnabled());
            if (client.player != null && client.level != null) {
                int drawn = 0;
                double sin = Math.sin(angle), cos = Math.cos(angle);
                double cutoff = Math.min(w, h) * .48;
                for (var entity : client.level.entitiesForRendering()) {
                    if (entity == client.player || entity.isRemoved()) continue;
                    boolean player = entity instanceof Player && settings.players.isEnabled();
                    if (!player && !(entity instanceof ItemEntity && settings.items.isEnabled())) continue;
                    var position = entity.getPosition(partial);
                    double dx = (position.x - center.x) * pixels;
                    double dz = (position.z - center.z) * pixels;
                    if (dx * dx + dz * dz > cutoff * cutoff) continue;
                    if (++drawn > 128) break;
                    int color = settings.accent.getArgb();
                    if (entity instanceof Player other) {
                        String name = other.getGameProfile().name();
                        color = VibeFabric.FRIENDS.find(name) != null ? settings.friends.getArgb()
                                : VibeFabric.TARGETS.isPriority(name) ? settings.targets.getArgb() : settings.hostile.getArgb();
                    }
                    marker(g, cx + (float)(dx * cos - dz * sin), cy + (float)(dx * sin + dz * cos), color,
                            entity instanceof AbstractClientPlayer p ? p : null, angle + (float)Math.toRadians(entity.getViewYRot(partial)));
                }
            } else if (preview) {
                marker(g, cx - 22, cy - 31, settings.friends.getArgb(), null, (float)Math.toRadians(45));
                marker(g, cx + 36, cy + 12, settings.targets.getArgb(), null, (float)Math.toRadians(210));
            }
            float heading = settings.rotate.isEnabled() ? 180 : yaw;
            marker(g, cx, cy, settings.accent.getArgb(), null, (float)Math.toRadians(heading));
        } finally { g.disableScissor(); }
    }

    private void drawTerrain(GuiGraphicsExtractor g, net.minecraft.world.phys.Vec3 center, int w, int h, float pixels, float angle) {
        int width = w - 2 * INSET, height = h - 2 * INSET;
        float span = GRID * mapStep;
        // Pack four extra fractional bits per axis alongside the corner radius so
        // terrain and heads track the same sub-tick movement, even at high zoom.
        int offsetX = Math.clamp((int)Math.round(2048 + (center.x - mapX) * 8192 / span), 0, 4095);
        int offsetZ = Math.clamp((int)Math.round(2048 + (center.z - mapZ) * 8192 / span), 0, 4095);
        int scale = Math.clamp(Math.round(4096 * Math.min(width, height) / (span * pixels)), 1, 65279);
        int state = ((scale >>> 8) + 1) << 24 | (offsetX >>> 4) << 16 | (offsetZ >>> 4) << 8 | scale & 255;
        float u = Math.floorMod(Math.round((float)Math.toDegrees(angle) * 32), 11520) + .25f;
        float v = (settings.mapCorners.getInt() | (offsetX & 15) << 7 | (offsetZ & 15) << 11) + .25f;
        ((GuiBlitAccess)g).vibe$blit(TERRAIN, terrain.textureView(), terrain.sampler(),
                INSET, INSET, INSET + width, INSET + height, u, u + .5f, v, v + .5f, state);
    }

    private void grid(GuiGraphicsExtractor g, int w, int h) {
        int cx = w / 2, cy = h / 2, size = Math.min(w, h);
        g.fill(4, cy, w - 4, cy + 1, 0x253f607b);
        g.fill(cx, 4, cx + 1, h - 4, 0x253f607b);
        for (int ring = 1; ring <= 3; ring++) HudPrimitives.ring(g, cx, cy, Math.round(size * .145f * ring), 0x383e607d);
        if (!settings.sweep.isEnabled()) return;
        double angle = System.nanoTime() * .8e-9;
        float radius = size * .47f;
        for (int i = 0; i <= 32; i++) {
            double sweep = angle - .65 + i * .65 / 32;
            HudPrimitives.line(g, cx, cy, cx + (float)Math.cos(sweep) * radius, cy + (float)Math.sin(sweep) * radius,
                    Math.max(1f, radius * .021f), ClickThemeDesign.alpha(settings.accent.getArgb(), i * 48 / 32));
        }
    }

    private void marker(GuiGraphicsExtractor g, float x, float y, int color, AbstractClientPlayer player, float rotation) {
        float size = settings.markerSize.getFloat();
        if (settings.mode.is("Map")) {
            float halfW = element.baseWidth() * .5f - INSET, halfH = element.baseHeight() * .5f - INSET;
            float radius = Math.min(halfW, halfH) * settings.mapCorners.getFloat() / 100;
            float dx = Math.abs(x - halfW - INSET) - halfW + radius;
            float dy = Math.abs(y - halfH - INSET) - halfH + radius;
            if (Math.hypot(Math.max(dx, 0), Math.max(dy, 0)) + Math.min(Math.max(dx, dy), 0) - radius > -size) return;
        }
        g.pose().pushMatrix().translate(x, y).scale(size / 10);
        try {
            if (settings.markers.is("Head") && player != null)
                PlayerFaceExtractor.extractRenderState(g, player.getSkin(), -10, -10, 20);
            else if (settings.markers.is("Head") || settings.markers.is("Dot")) Glass.round(g, -5, -5, 10, 10, 5, color);
            else {
                g.pose().rotate(rotation);
                if (settings.markers.is("Square")) g.fill(-5, -5, 5, 5, color);
                else for (int row = -6; row < 10; row++) {
                    int half = Math.max(1, Math.round((10 - row) * .4f));
                    g.fill(-half, row, half, row + 1, color);
                }
            }
        } finally { g.pose().popMatrix(); }
    }
}
