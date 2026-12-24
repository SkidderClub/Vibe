package dev.vibe.fabric.render;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.vibe.fabric.mixin.GuiBlitAccess;
import dev.vibe.fabric.module.BedDefenseLayout;
import dev.vibe.fabric.module.BedDefenseLayout.Material;
import dev.vibe.fabric.module.BlockPalette;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3x2f;
import org.joml.Vector2f;

/** Legacy's bed-local orbit view, textured block faces and inverse mouse ray. */
public final class BedDefensePreview {
    private static final int RADIUS = BedDefenseLayout.RADIUS;
    private static final double BED_HEIGHT = .5625;
    private static final double WATER_HEIGHT = .87;
    private static final float[] LIGHT = {.55f, 1, .80f, .80f, .68f, .68f};
    private static final AABB FLOOR = new AABB(-RADIUS, -1, -RADIUS, RADIUS + 1, 0, RADIUS + 2);
    private static final List<AABB> FLOOR_SHAPE = List.of(FLOOR);

    public record Pick(BlockPos pos, Direction face) { }
    private record Face(AABB bounds, Direction side, String texture, int color, float v0, float v1, boolean flip) { }
    /** Texture name under block/, or empty for a flat color. */
    private record Look(String texture, int color) { }

    private BedDefensePreview() { }

    public static final class View {
        private final double x, y, zoom, sinYaw, cosYaw, sinPitch, cosPitch;
        private final Vec3 direction;

        public View(double x, double y, double zoom, double yaw, double pitch) {
            this.x = x;
            this.y = y;
            this.zoom = zoom;
            sinYaw = Math.sin(yaw);
            cosYaw = Math.cos(yaw);
            sinPitch = Math.sin(pitch);
            cosPitch = Math.cos(pitch);
            direction = new Vec3(sinYaw * cosPitch, sinPitch, cosYaw * cosPitch);
        }

        public Vector2f project(Vec3 point) {
            double across = (point.x - .5) * cosYaw - (point.z - 1) * sinYaw;
            double vertical = along(point) * sinPitch - point.y * cosPitch;
            return new Vector2f((float)(x + across * zoom), (float)(y + vertical * zoom));
        }

        public Pick pick(double mouseX, double mouseY, Map<BlockPos, Material> layout) {
            double across = (mouseX - x) / zoom, down = (mouseY - y) / zoom;
            double along = down * sinPitch;
            var plane = new Vec3(across * cosYaw + along * sinYaw + .5,
                    -down * cosPitch, -across * sinYaw + along * cosYaw + 1);
            var start = plane.add(direction.scale(20));
            var end = plane.subtract(direction.scale(20));
            var floor = AABB.clip(FLOOR_SHAPE, start, end, BlockPos.ZERO);
            BlockHitResult best = floor == null ? null : new BlockHitResult(floor.getLocation(), floor.getDirection(),
                    BlockPos.containing(floor.getLocation().x, -.5, floor.getLocation().z), false);
            best = closer(start, end, best, BedDefenseLayout.FOOT, BED_HEIGHT);
            best = closer(start, end, best, BedDefenseLayout.HEAD, BED_HEIGHT);
            for (var entry : layout.entrySet())
                best = closer(start, end, best, entry.getKey(), entry.getValue() == Material.WATER ? WATER_HEIGHT : 1);
            return best == null ? null : new Pick(best.getBlockPos(), best.getDirection());
        }

        public Pick pickBuild(double mouseX, double mouseY, java.util.Set<BlockPos> blocks, int radius) {
            double across = (mouseX - x) / zoom, down = (mouseY - y) / zoom;
            double along = down * sinPitch;
            Vec3 plane = new Vec3(across * cosYaw + along * sinYaw + .5,
                    -down * cosPitch, -across * sinYaw + along * cosYaw + 1);
            Vec3 start = plane.add(direction.scale(64)), end = plane.subtract(direction.scale(64));
            var floor = AABB.clip(List.of(new AABB(-radius, -1, -radius, radius + 1, 0, radius + 1)),
                    start, end, BlockPos.ZERO);
            BlockHitResult best = floor == null ? null : new BlockHitResult(floor.getLocation(), floor.getDirection(),
                    BlockPos.containing(floor.getLocation().x, -.5, floor.getLocation().z), false);
            for (BlockPos pos : blocks) best = closer(start, end, best, pos, 1);
            return best == null ? null : new Pick(best.getBlockPos(), best.getDirection());
        }

        private static BlockHitResult closer(Vec3 start, Vec3 end, BlockHitResult best, BlockPos pos, double height) {
            var hit = AABB.clip(List.of(new AABB(0, 0, 0, 1, height, 1)), start, end, pos);
            return hit != null && (best == null || start.distanceToSqr(hit.getLocation()) < start.distanceToSqr(best.getLocation()))
                    ? hit : best;
        }

        private double along(Vec3 point) { return (point.x - .5) * sinYaw + (point.z - 1) * cosYaw; }
        private double depth(Vec3 point) { return direction.x * point.x + direction.y * point.y + direction.z * point.z; }
        private boolean visible(Direction side) { return direction.dot(side.getUnitVec3()) > .001; }
    }

    public static void render(GuiGraphicsExtractor graphics, View view, int x, int y, int width, int height,
                       Map<BlockPos, Material> layout, Map<BlockPos, Integer> flow, Map<BlockPos, Material> ghost) {
        var faces = new ArrayList<Face>();
        for (int bx = -RADIUS; bx <= RADIUS; bx++) for (int bz = -RADIUS; bz <= RADIUS + 1; bz++) {
            BlockPos pos = new BlockPos(bx, -1, bz);
            collect(faces, view, bounds(pos, 1), "stone", 0xffa1b3c5,
                    side -> side == Direction.UP || side.getAxis().isHorizontal() && !BedDefenseLayout.inside(pos.relative(side)));
        }
        bed(faces, view, BedDefenseLayout.FOOT, false);
        bed(faces, view, BedDefenseLayout.HEAD, true);
        layout.forEach((pos, material) -> {
            if (material == Material.WATER) return;
            collect(faces, view, bounds(pos, 1), material.texture, 0xff000000 | material.tint,
                    side -> layout.get(pos.relative(side)) == null || layout.get(pos.relative(side)) == Material.WATER);
        });
        flow.forEach((pos, level) -> collect(faces, view, bounds(pos, WATER_HEIGHT - level * .091),
                Material.WATER.texture, 0xb0000000 | Material.WATER.tint,
                side -> side == Direction.UP || !flow.containsKey(pos.relative(side))));
        ghost.forEach((pos, material) -> collect(faces, view, bounds(pos, material == Material.WATER ? WATER_HEIGHT : 1),
                material.texture, 0x90000000 | material.tint, side -> !ghost.containsKey(pos.relative(side))));
        faces.sort(Comparator.comparingDouble(face -> view.depth(face.bounds().getCenter())));
        graphics.enableScissor(x, y, x + width, y + height);
        try {
            var atlas = blockAtlas();
            for (var face : faces) draw(graphics, view, atlas, face);
        } finally {
            graphics.disableScissor();
        }
    }

    public static void icon(GuiGraphicsExtractor graphics, Material material, int x, int y) {
        if (material == Material.WATER) {
            graphics.blit(GuiPipeline.TEXTURED, Identifier.withDefaultNamespace("textures/item/water_bucket.png"),
                    x, y, 0, 0, 16, 16, 16, 16);
            return;
        }
        var view = new View(x + 10.7, y + 14.6, 9.5, -.60, .54);
        var atlas = blockAtlas();
        for (var side : Direction.values()) if (view.visible(side))
            draw(graphics, view, atlas, new Face(bounds(BlockPos.ZERO, 1), side, material.texture, 0xff000000 | material.tint, 0, 1, false));
    }

    /** Schematic blocks around the origin. Ghost blocks preview the next placement. */
    public static void build(GuiGraphicsExtractor graphics, View view, int x, int y, int width, int height,
                             Map<BlockPos, BlockState> blocks, int radius, Map<BlockPos, BlockState> ghost) {
        var faces = new ArrayList<Face>();
        for (int bx = -radius; bx <= radius; bx++) for (int bz = -radius; bz <= radius; bz++) {
            BlockPos pos = new BlockPos(bx, -1, bz);
            if (!blocks.containsKey(pos)) collect(faces, view, bounds(pos, 1), "",
                    (bx + bz & 1) == 0 ? 0xff5d6973 : 0xff68737c, side -> side == Direction.UP);
        }
        var tops = new HashMap<BlockState, Look>();
        var sides = new HashMap<BlockState, Look>();
        blocks.forEach((pos, state) -> buildFaces(faces, view, pos, state, 255, tops, sides, blocks));
        ghost.forEach((pos, state) -> buildFaces(faces, view, pos, state, 150, tops, sides, ghost));
        faces.sort(Comparator.comparingDouble(face -> view.depth(face.bounds().getCenter())));
        graphics.enableScissor(x, y, x + width, y + height);
        try {
            var atlas = blockAtlas();
            for (var face : faces) paint(graphics, view, atlas, face);
        } finally { graphics.disableScissor(); }
    }

    private static void buildFaces(List<Face> faces, View view, BlockPos pos, BlockState state, int alpha,
                                   Map<BlockState, Look> tops, Map<BlockState, Look> sides, Map<BlockPos, BlockState> blocks) {
        for (var side : Direction.values()) {
            if (!view.visible(side) || blocks.containsKey(pos.relative(side))) continue;
            Look look = side.getAxis() == Direction.Axis.Y ? tops.computeIfAbsent(state, key -> look(key, "_top"))
                    : sides.computeIfAbsent(state, key -> look(key, "_side"));
            faces.add(new Face(bounds(pos, 1), side, look.texture(), look.color() & 0xffffff | alpha << 24, 0, 1, false));
        }
    }

    /** A small isometric cube, for when item models are not available. */
    public static void cube(GuiGraphicsExtractor graphics, BlockState state, int x, int y) {
        var faces = new ArrayList<Face>();
        var view = new View(x + 10.7, y + 14.6, 9.5, -.60, .54);
        buildFaces(faces, view, BlockPos.ZERO, state, 255, new HashMap<>(), new HashMap<>(), Map.of());
        var atlas = blockAtlas();
        for (var face : faces) paint(graphics, view, atlas, face);
    }

    /** The block seen from above, filling a square. */
    public static void tile(GuiGraphicsExtractor graphics, BlockState state, int x, int y, int size, int alpha) {
        Look look = look(state, "_top");
        if (look.texture().isEmpty() || !state.canOcclude())
            graphics.fill(x, y, x + size, y + size, natural(state) | (look.texture().isEmpty() ? alpha : alpha * 2 / 5) << 24);
        if (look.texture().isEmpty()) return;
        var atlas = blockAtlas();
        var sprite = atlas.getSprite(Identifier.withDefaultNamespace("block/" + look.texture()));
        var texture = atlas.getTexture();
        ((GuiBlitAccess)graphics).vibe$blit(GuiPipeline.TEXTURED, texture.textureView(), texture.sampler(),
                x, y, x + size, y + size, sprite.getU0(), sprite.getU1(), sprite.getV0(), sprite.getV1(),
                look.color() & 0xffffff | alpha << 24);
    }

    /** Finds a face texture by name, then falls back to the model's particle texture and the map color. */
    private static Look look(BlockState state, String suffix) {
        var id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        if (id.getNamespace().equals("minecraft")) for (String name : new String[]{id.getPath() + suffix, id.getPath()}) {
            var texture = Identifier.withDefaultNamespace("block/" + name);
            if (blockAtlas().getSprite(texture).contents().name().equals(texture)) return new Look(name, tint(name));
        }
        var particle = Minecraft.getInstance().getModelManager().getBlockStateModelSet().getParticleMaterial(state)
                .sprite().contents().name();
        if (particle.getNamespace().equals("minecraft") && particle.getPath().startsWith("block/")) {
            String name = particle.getPath().substring(6);
            return new Look(name, tint(name));
        }
        return new Look("", 0xff000000 | natural(state));
    }

    private static int natural(BlockState state) {
        return BlockPalette.natural(BuiltInRegistries.BLOCK.getKey(state.getBlock()),
                state.getMapColor(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).col);
    }

    /** Biome-tinted textures are gray in the atlas. */
    private static int tint(String texture) {
        if (texture.startsWith("water_")) return 0xff4284ff;
        if (texture.endsWith("_leaves") && !texture.contains("azalea") && !texture.startsWith("cherry") && !texture.startsWith("pale_oak")
                || texture.equals("vine") || texture.equals("lily_pad")) return 0xff71a74d;
        if (texture.equals("grass_block_top") || texture.equals("short_grass") || texture.startsWith("tall_grass")
                || texture.equals("fern") || texture.startsWith("large_fern") || texture.equals("sugar_cane")) return 0xff8ebd5a;
        return -1;
    }

    private static void paint(GuiGraphicsExtractor graphics, View view, TextureAtlas atlas, Face face) {
        if (!face.texture().isEmpty()) {
            draw(graphics, view, atlas, face);
            return;
        }
        var corners = corners(face);
        var origin = view.project(corners[0]);
        var u = view.project(corners[1]).sub(origin);
        var v = view.project(corners[2]).sub(origin);
        graphics.pose().pushMatrix().mul(new Matrix3x2f(u.x, u.y, v.x, v.y, origin.x, origin.y));
        try { graphics.fill(0, 0, 1, 1, shade(face.color(), LIGHT[face.side().ordinal()])); }
        finally { graphics.pose().popMatrix(); }
    }

    private static TextureAtlas blockAtlas() {
        return Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS);
    }

    private static AABB bounds(BlockPos pos, double height) {
        return new AABB(pos.getX(), pos.getY(), pos.getZ(), pos.getX() + 1, pos.getY() + height, pos.getZ() + 1);
    }

    private static void collect(List<Face> faces, View view, AABB bounds, String texture, int color, Predicate<Direction> exposed) {
        for (var side : Direction.values())
            if (view.visible(side) && exposed.test(side)) faces.add(new Face(bounds, side, texture, color, 0, 1, false));
    }

    private static void bed(List<Face> faces, View view, BlockPos pos, boolean head) {
        for (var side : Direction.values()) {
            if (!view.visible(side) || side == (head ? Direction.NORTH : Direction.SOUTH)) continue;
            var source = side.getAxis().isHorizontal() ? side.getOpposite() : side;
            String texture = head && source == Direction.NORTH ? "bed_head_north"
                    : "red_bed_" + (head ? "head_" : "foot_") + source.getName();
            faces.add(new Face(bounds(pos, BED_HEIGHT), side, texture, -1, side == Direction.UP ? 0 : 7f / 16, 1,
                    side == Direction.UP));
        }
    }

    private static Vec3[] corners(Face face) {
        var b = face.bounds();
        double x = b.minX, y = b.minY, z = b.minZ, X = b.maxX, Y = b.maxY, Z = b.maxZ;
        return switch (face.side()) {
            case UP -> new Vec3[]{new Vec3(x,Y,z), new Vec3(X,Y,z), new Vec3(x,Y,Z)};
            case DOWN -> new Vec3[]{new Vec3(x,y,Z), new Vec3(X,y,Z), new Vec3(x,y,z)};
            case NORTH -> new Vec3[]{new Vec3(X,Y,z), new Vec3(x,Y,z), new Vec3(X,y,z)};
            case SOUTH -> new Vec3[]{new Vec3(x,Y,Z), new Vec3(X,Y,Z), new Vec3(x,y,Z)};
            case WEST -> new Vec3[]{new Vec3(x,Y,z), new Vec3(x,Y,Z), new Vec3(x,y,z)};
            case EAST -> new Vec3[]{new Vec3(X,Y,Z), new Vec3(X,Y,z), new Vec3(X,y,Z)};
        };
    }

    private static void draw(GuiGraphicsExtractor graphics, View view, TextureAtlas atlas, Face face) {
        var corners = corners(face);
        var origin = view.project(corners[0]);
        var u = view.project(corners[1]).sub(origin);
        var v = view.project(corners[2]).sub(origin);
        var transform = new Matrix3x2f(u.x, u.y, v.x, v.y, origin.x, origin.y);
        var sprite = atlas.getSprite(Identifier.withDefaultNamespace("block/" + face.texture()));
        var texture = atlas.getTexture();
        int color = shade(face.color(), LIGHT[face.side().ordinal()]);
        graphics.pose().pushMatrix().mul(transform);
        try {
            if (face.texture().equals("glass")) graphics.fill(0, 0, 1, 1, shade(color, .65f));
            float u0 = face.flip() ? sprite.getU1() : sprite.getU0();
            float u1 = face.flip() ? sprite.getU0() : sprite.getU1();
            float v0 = sprite.getV(face.flip() ? face.v1() : face.v0());
            float v1 = sprite.getV(face.flip() ? face.v0() : face.v1());
            ((GuiBlitAccess)graphics).vibe$blit(GuiPipeline.TEXTURED, texture.textureView(), texture.sampler(),
                    0, 0, 1, 1, u0, u1, v0, v1, color);
        } finally {
            graphics.pose().popMatrix();
        }
    }

    public static void world(LevelSubmitContext context, Map<BlockPos, Material> layout) {
        if (layout.isEmpty()) return;
        var eye = context.levelState().cameraRenderState.pos;
        var faces = new ArrayList<Face>();
        layout.forEach((pos, material) -> {
            double height = material == Material.WATER ? WATER_HEIGHT : 1;
            var box = bounds(pos, height).deflate(.001);
            for (var side : Direction.values()) {
                var neighbor = layout.get(pos.relative(side));
                if (neighbor != null && (neighbor != Material.WATER || side == Direction.DOWN || material == Material.WATER)) continue;
                var unit = side.getUnitVec3();
                double extent = (Math.abs(unit.x) * box.getXsize() + Math.abs(unit.y) * box.getYsize()
                        + Math.abs(unit.z) * box.getZsize()) / 2;
                if (eye.subtract(box.getCenter()).dot(unit) > extent)
                    faces.add(new Face(box, side, material.texture, 0x87000000 | material.tint, 0, 1, false));
            }
        });
        if (faces.isEmpty()) return;
        faces.sort(Comparator.comparingDouble((Face face) -> eye.distanceToSqr(face.bounds().getCenter())).reversed());
        var atlas = blockAtlas();
        context.submitNodeCollector().submitCustomGeometry(new PoseStack(), RenderTypes.entityTranslucent(atlas.location(), false),
                (matrix, out) -> {
                    for (var face : faces) {
                        var sprite = atlas.getSprite(Identifier.withDefaultNamespace("block/" + face.texture()));
                        var p = corners(face);
                        var points = new Vec3[]{p[0], p[2], p[1].add(p[2]).subtract(p[0]), p[1]};
                        var side = face.side();
                        int color = shade(face.color(), LIGHT[side.ordinal()]);
                        for (int i = 0; i < points.length; i++) {
                            Vec3 point = points[i].subtract(eye);
                            out.addVertex(matrix, (float)point.x, (float)point.y, (float)point.z).setColor(color)
                                    .setUv(i < 2 ? sprite.getU0() : sprite.getU1(), i == 0 || i == 3 ? sprite.getV0() : sprite.getV1())
                                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xf000f0)
                                    .setNormal(matrix, side.getStepX(), side.getStepY(), side.getStepZ());
                        }
                    }
                });
    }

    private static int shade(int color, float shade) {
        return color & 0xff000000 | (int)((color >>> 16 & 255) * shade) << 16
                | (int)((color >>> 8 & 255) * shade) << 8 | (int)((color & 255) * shade);
    }
}
