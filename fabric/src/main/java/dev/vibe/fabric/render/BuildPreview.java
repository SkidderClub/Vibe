package dev.vibe.fabric.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.rendering.v1.PictureInPictureRendererRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/** Orbit view of a schematic, drawn from the game's own block models with a depth buffer. */
public final class BuildPreview {
    /** Larger builds only show the blocks nearest the camera's focus. */
    private static final int MAX_BLOCKS = 40_000;
    private static final int LIGHT = 0xf000f0;

    private BuildPreview() { }

    public static void register() { PictureInPictureRendererRegistry.register(context -> new Renderer()); }

    public record Pick(BlockPos pos, Direction face, boolean floor) {
        /** Where a block placed against this face goes. */
        public BlockPos target() { return floor ? pos : pos.relative(face); }
    }

    /** The build plate: a grid at the bottom of layer y. */
    public record Floor(int minX, int minZ, int maxX, int maxZ, int y) { }

    /** Orthographic camera. Zoom is GUI pixels per block. */
    public record Camera(Vec3 focus, double yaw, double pitch, double zoom, double centerX, double centerY) {
        private Vec3 across() { return new Vec3(Math.cos(yaw), 0, -Math.sin(yaw)); }
        private Vec3 down() { return new Vec3(Math.sin(yaw) * Math.sin(pitch), -Math.cos(pitch), Math.cos(yaw) * Math.sin(pitch)); }
        private Vec3 back() { return new Vec3(Math.sin(yaw) * Math.cos(pitch), Math.sin(pitch), Math.cos(yaw) * Math.cos(pitch)); }

        public Vector2f project(Vec3 point) {
            Vec3 local = point.subtract(focus);
            return new Vector2f((float)(centerX + local.dot(across()) * zoom), (float)(centerY + local.dot(down()) * zoom));
        }
        /** The focus after dragging the scene by a screen distance. */
        public Vec3 pan(double dx, double dy) { return focus.subtract(across().scale(dx / zoom)).subtract(down().scale(dy / zoom)); }

        public Pick pick(double mouseX, double mouseY, Map<BlockPos, BlockState> blocks, int top, AABB bounds, Floor floor) {
            Vec3 plane = focus.add(across().scale((mouseX - centerX) / zoom)).add(down().scale((mouseY - centerY) / zoom));
            AABB area = bounds.minmax(new AABB(floor.minX, floor.y, floor.minZ, floor.maxX + 1, floor.y + 1, floor.maxZ + 1)).inflate(1);
            double reach = plane.distanceTo(area.getCenter()) + area.getSize() * 2 + 2;
            Vec3 start = plane.add(back().scale(reach)), end = plane.subtract(back().scale(reach));
            Vec3 enter = area.clip(start, end).orElse(null), leave = area.clip(end, start).orElse(null);
            if (enter == null || leave == null) return null;
            BlockHitResult hit = BlockGetter.traverseBlocks(enter, leave, null, (context, pos) -> {
                BlockState state = pos.getY() > top ? null : blocks.get(pos);
                if (state == null) return null;
                var shape = state.getShape(EmptyBlockGetter.INSTANCE, pos);
                return shape.isEmpty() ? AABB.clip(List.of(new AABB(0, 0, 0, 1, 1, 1)), start, end, pos.immutable())
                        : shape.clip(start, end, pos.immutable());
            }, context -> null);
            if (back().y > .001) {
                Vec3 ground = start.subtract(back().scale((start.y - floor.y) / back().y));
                int x = (int)Math.floor(ground.x), z = (int)Math.floor(ground.z);
                if (x >= floor.minX && x <= floor.maxX && z >= floor.minZ && z <= floor.maxZ
                        && (hit == null || start.distanceToSqr(ground) < start.distanceToSqr(hit.getLocation()) - 1e-6))
                    return new Pick(new BlockPos(x, floor.y, z), Direction.UP, true);
            }
            return hit == null ? null : new Pick(hit.getBlockPos().immutable(), hit.getDirection(), false);
        }

        private Matrix4f matrix(double radius) {
            Vec3 a = across(), d = down(), b = back();
            // The picture's depth range is fixed, so deep scenes are flattened along the view axis.
            double scale = Minecraft.getInstance().getWindow().getGuiScale();
            double depth = Math.min(zoom, 900 / (Math.max(1, radius) * scale));
            return new Matrix4f(
                    (float)(a.x * zoom), (float)(d.x * zoom), (float)(-b.x * depth), 0,
                    (float)(a.y * zoom), (float)(d.y * zoom), (float)(-b.y * depth), 0,
                    (float)(a.z * zoom), (float)(d.z * zoom), (float)(-b.z * depth), 0,
                    0, 0, 0, 1).translate((float)-focus.x, (float)-focus.y, (float)-focus.z);
        }
    }

    public static void draw(GuiGraphicsExtractor graphics, Camera camera, int x, int y, int width, int height, Mesh mesh,
                            AABB bounds, Floor floor, Pick hover, Mesh ghost, BlockPos ghostPos) {
        if (width < 1 || height < 1) return;
        var bottomLeft = new Vec3(Math.min(bounds.minX, floor.minX), Math.min(bounds.minY, floor.y), Math.min(bounds.minZ, floor.minZ));
        var topRight = new Vec3(Math.max(bounds.maxX, floor.maxX + 1), Math.max(bounds.maxY, floor.y + 1), Math.max(bounds.maxZ, floor.maxZ + 1));
        double radius = camera.focus.distanceTo(bottomLeft.add(topRight).scale(.5)) + bottomLeft.distanceTo(topRight) / 2 + 2;
        var scissor = graphics.scissorStack.peek();
        graphics.guiRenderState.addPicturesInPictureState(new State(mesh, ghost, ghostPos, hover, floor, camera, radius,
                x, y, x + width, y + height, scissor, PictureInPictureRenderState.getBounds(x, y, x + width, y + height, scissor)));
    }

    private record State(Mesh mesh, Mesh ghost, BlockPos ghostPos, Pick hover, Floor floor, Camera camera, double radius,
                         int x0, int y0, int x1, int y1, ScreenRectangle scissorArea, ScreenRectangle bounds) implements PictureInPictureRenderState {
        @Override public float scale() { return 1; }
    }

    private static final class Renderer extends PictureInPictureRenderer<State> {
        private State drawn;

        @Override public Class<State> getRenderStateClass() { return State.class; }
        @Override protected String getTextureLabel() { return "vibe build preview"; }
        @Override protected float getTranslateY(int height, int scale) { return height / 2f; }
        @Override protected boolean textureIsReadyToBlit(State state) { return state.equals(drawn); }

        @Override protected void renderToTexture(State state, PoseStack pose, SubmitNodeCollector out) {
            drawn = state;
            // The base class negates z after this transform, which turns "into the screen" the right way round.
            pose.mulPose(state.camera.matrix(state.radius));
            state.mesh.submit(pose, out, 255);
            out.submitCustomGeometry(pose, RenderTypes.debugQuads(), (matrix, quads) -> floor(matrix, quads, state));
            if (state.hover != null && !state.hover.floor)
                out.submitCustomGeometry(pose, RenderTypes.debugQuads(), (matrix, quads) -> highlight(matrix, quads, state.hover));
            if (state.ghost != null) {
                pose.pushPose();
                pose.translate(state.ghostPos.getX(), state.ghostPos.getY(), state.ghostPos.getZ());
                state.ghost.submit(pose, out, 150);
                pose.popPose();
            }
        }

        private static void floor(PoseStack.Pose matrix, VertexConsumer out, State state) {
            Floor f = state.floor;
            float x0 = f.minX, z0 = f.minZ, x1 = f.maxX + 1, z1 = f.maxZ + 1, y = f.y + .003f;
            float line = (float)Math.clamp(.6 / state.camera.zoom, .015, .2);
            flat(matrix, out, x0, z0, x1, z1, y, 0x4a7f9bb4);
            // Lines closer than a few pixels would merge into a solid sheet.
            int step = state.camera.zoom >= 5 ? 1 : 8;
            for (int x = f.minX; x <= f.maxX + 1; x += step) flat(matrix, out, x - line, z0, x + line, z1, y + .002f, 0x66c9dceb);
            for (int z = f.minZ; z <= f.maxZ + 1; z += step) flat(matrix, out, x0, z - line, x1, z + line, y + .002f, 0x66c9dceb);
        }
        private static void flat(PoseStack.Pose matrix, VertexConsumer out, float x0, float z0, float x1, float z1, float y, int color) {
            out.addVertex(matrix, x0, y, z0).setColor(color);
            out.addVertex(matrix, x0, y, z1).setColor(color);
            out.addVertex(matrix, x1, y, z1).setColor(color);
            out.addVertex(matrix, x1, y, z0).setColor(color);
        }
        private static void highlight(PoseStack.Pose matrix, VertexConsumer out, Pick hover) {
            for (Vector3f corner : face(new AABB(0, 0, 0, 1, 1, 1).inflate(.008), hover.face))
                out.addVertex(matrix, hover.pos.getX() + corner.x, hover.pos.getY() + corner.y, hover.pos.getZ() + corner.z).setColor(0x66ffffff);
        }
    }

    /** Baked quads in build coordinates. Compared by identity, so an unchanged view is not drawn again. */
    public static final class Mesh {
        private static final int STRIDE = 5;
        private final FloatArrayList[] vertices = {new FloatArrayList(), new FloatArrayList(), new FloatArrayList()};
        private final IntArrayList[] colors = {new IntArrayList(), new IntArrayList(), new IntArrayList()};
        private boolean partial;

        /** True when the build was too large to show completely. */
        public boolean partial() { return partial; }

        /** Blocks above top are left out. Focus decides what stays visible in very large builds. */
        public static Mesh of(Map<BlockPos, BlockState> blocks, int top, Vec3 focus) {
            var mesh = new Mesh();
            Predicate<BlockPos> hidden = pos -> {
                if (pos.getY() >= top) return false;
                for (var side : Direction.values()) {
                    BlockState next = blocks.get(pos.relative(side));
                    if (next == null || !next.isSolidRender()) return false;
                }
                return true;
            };
            var shown = new ArrayList<Map.Entry<BlockPos, BlockState>>();
            for (var entry : blocks.entrySet())
                if (entry.getKey().getY() <= top && !hidden.test(entry.getKey())) shown.add(entry);
            List<Map.Entry<BlockPos, BlockState>> list = shown;
            if (shown.size() > MAX_BLOCKS) {
                mesh.partial = true;
                shown.sort(Comparator.comparingDouble(entry -> Vec3.atCenterOf(entry.getKey()).distanceToSqr(focus)));
                list = shown.subList(0, MAX_BLOCKS);
            }
            var models = new HashMap<BlockState, List<BlockStateModelPart>>();
            for (var entry : list) mesh.block(entry.getKey(), entry.getValue(), blocks, top, models);
            return mesh;
        }

        private static BlockState at(Map<BlockPos, BlockState> blocks, int top, BlockPos pos) {
            BlockState state = pos.getY() > top ? null : blocks.get(pos);
            return state == null ? Blocks.AIR.defaultBlockState() : state;
        }

        private void block(BlockPos pos, BlockState state, Map<BlockPos, BlockState> blocks, int top,
                           Map<BlockState, List<BlockStateModelPart>> models) {
            var client = Minecraft.getInstance();
            var set = client.getModelManager().getBlockStateModelSet();
            var parts = models.computeIfAbsent(state, key -> {
                var collected = new ArrayList<BlockStateModelPart>();
                set.get(key).collectParts(RandomSource.create(42), collected);
                return collected;
            });
            boolean drawn = false;
            for (var part : parts) {
                for (BakedQuad quad : part.getQuads(null)) { quad(pos, state, quad, null, blocks, top); drawn = true; }
                for (var side : Direction.values()) {
                    var quads = part.getQuads(side);
                    if (quads.isEmpty()) continue;
                    drawn = true;
                    if (!Block.shouldRenderFace(state, at(blocks, top, pos.relative(side)), side)) continue;
                    for (BakedQuad quad : quads) quad(pos, state, quad, side, blocks, top);
                }
            }
            FluidState fluid = state.getFluidState();
            if (!fluid.isEmpty()) {
                fluid(pos, fluid, blocks, top);
                drawn = true;
            }
            // Chests, beds and signs are drawn by entity renderers. Their outline gives the right size.
            if (!drawn) {
                var sprite = set.getParticleMaterial(state).sprite();
                var boxes = state.getShape(EmptyBlockGetter.INSTANCE, pos).toAabbs();
                for (AABB box : boxes.isEmpty() ? List.of(new AABB(0, 0, 0, 1, 1, 1)) : boxes)
                    for (var side : Direction.values()) box(pos, box, side, sprite, 1, 0xffffffff);
            }
        }

        private void quad(BlockPos pos, BlockState state, BakedQuad quad, Direction side, Map<BlockPos, BlockState> blocks, int top) {
            var material = quad.materialInfo();
            int tint = -1;
            if (material.isTinted()) {
                var source = Minecraft.getInstance().getBlockColors().getTintSource(state, material.tintIndex());
                if (source != null) tint = source.color(state) | 0xff000000;
            }
            var facing = material.shadeDirectionOverride() == null ? quad.direction() : material.shadeDirectionOverride();
            int layer = material.layer() == ChunkSectionLayer.SOLID ? 0 : material.layer() == ChunkSectionLayer.CUTOUT ? 1 : 2;
            for (int i = 0; i < 4; i++) {
                Vector3fc at = quad.position(i);
                float light = shade(facing) * (side == null ? 1 : occlusion(pos, side, at, blocks, top));
                vertex(layer, pos, at.x(), at.y(), at.z(), UVPair.unpackU(quad.packedUV(i)), UVPair.unpackV(quad.packedUV(i)), scale(tint, light));
            }
        }

        /** Darkens the corners where a face meets its neighbors. */
        private static float occlusion(BlockPos pos, Direction side, Vector3fc at, Map<BlockPos, BlockState> blocks, int top) {
            BlockPos front = pos.relative(side);
            Direction first = null, second = null;
            for (var axis : Direction.Axis.values()) {
                if (axis == side.getAxis()) continue;
                double along = axis.choose(at.x(), at.y(), at.z());
                var toward = Direction.fromAxisAndDirection(axis, along > .5 ? Direction.AxisDirection.POSITIVE : Direction.AxisDirection.NEGATIVE);
                if (first == null) first = toward;
                else second = toward;
            }
            boolean a = at(blocks, top, front.relative(first)).isSolidRender();
            boolean b = at(blocks, top, front.relative(second)).isSolidRender();
            boolean corner = at(blocks, top, front.relative(first).relative(second)).isSolidRender();
            int covered = a && b ? 3 : (a ? 1 : 0) + (b ? 1 : 0) + (corner ? 1 : 0);
            return 1 - covered * .16f;
        }

        private void fluid(BlockPos pos, FluidState fluid, Map<BlockPos, BlockState> blocks, int top) {
            boolean water = fluid.is(FluidTags.WATER);
            var kind = water ? FluidTags.WATER : FluidTags.LAVA;
            var sprite = Minecraft.getInstance().getModelManager().getBlockStateModelSet()
                    .getParticleMaterial((water ? Blocks.WATER : Blocks.LAVA).defaultBlockState()).sprite();
            boolean covered = at(blocks, top, pos.above()).getFluidState().is(kind);
            var box = new AABB(0, 0, 0, 1, covered ? 1 : fluid.getOwnHeight(), 1);
            for (var side : Direction.values()) {
                BlockState next = at(blocks, top, pos.relative(side));
                if (next.getFluidState().is(kind) || side != Direction.UP && next.isSolidRender()) continue;
                box(pos, box, side, sprite, water ? 2 : 0, water ? 0xff3f76e4 : 0xffffffff);
            }
        }

        private void box(BlockPos pos, AABB box, Direction side, TextureAtlasSprite sprite, int layer, int tint) {
            int color = scale(tint, shade(side));
            for (Vector3f at : face(box, side)) {
                float u = side.getAxis() == Direction.Axis.X ? at.z : at.x, v = side.getAxis() == Direction.Axis.Y ? at.z : 1 - at.y;
                vertex(layer, pos, at.x, at.y, at.z, sprite.getU(Math.clamp(u, 0f, 1f)), sprite.getV(Math.clamp(v, 0f, 1f)), color);
            }
        }

        private void vertex(int layer, BlockPos pos, float x, float y, float z, float u, float v, int color) {
            var list = vertices[layer];
            list.add(pos.getX() + x); list.add(pos.getY() + y); list.add(pos.getZ() + z); list.add(u); list.add(v);
            colors[layer].add(color);
        }

        private void submit(PoseStack pose, SubmitNodeCollector out, int alpha) {
            for (int layer = 0; layer < 3; layer++) {
                if (colors[layer].isEmpty()) continue;
                float[] data = vertices[layer].elements();
                int[] tints = colors[layer].elements();
                int count = colors[layer].size();
                var type = alpha < 255 || layer == 2 ? RenderTypes.translucentMovingBlock()
                        : layer == 1 ? RenderTypes.cutoutMovingBlock() : RenderTypes.solidMovingBlock();
                out.submitCustomGeometry(pose, type, (matrix, quads) -> {
                    for (int i = 0, at = 0; i < count; i++, at += STRIDE)
                        quads.addVertex(matrix, data[at], data[at + 1], data[at + 2]).setColor(tints[i] & 0xffffff | alpha << 24)
                                .setUv(data[at + 3], data[at + 4]).setLight(LIGHT);
                });
            }
        }
    }

    private static float shade(Direction side) {
        return switch (side) { case UP -> 1; case DOWN -> .5f; case NORTH, SOUTH -> .82f; case EAST, WEST -> .66f; };
    }
    private static int scale(int color, float light) {
        return color & 0xff000000 | (int)((color >>> 16 & 255) * light) << 16
                | (int)((color >>> 8 & 255) * light) << 8 | (int)((color & 255) * light);
    }

    /** Corners in counterclockwise order, seen from outside. */
    private static Vector3f[] face(AABB b, Direction side) {
        float x = (float)b.minX, y = (float)b.minY, z = (float)b.minZ, X = (float)b.maxX, Y = (float)b.maxY, Z = (float)b.maxZ;
        return switch (side) {
            case UP -> new Vector3f[]{new Vector3f(x, Y, z), new Vector3f(x, Y, Z), new Vector3f(X, Y, Z), new Vector3f(X, Y, z)};
            case DOWN -> new Vector3f[]{new Vector3f(x, y, Z), new Vector3f(x, y, z), new Vector3f(X, y, z), new Vector3f(X, y, Z)};
            case NORTH -> new Vector3f[]{new Vector3f(X, Y, z), new Vector3f(X, y, z), new Vector3f(x, y, z), new Vector3f(x, Y, z)};
            case SOUTH -> new Vector3f[]{new Vector3f(x, Y, Z), new Vector3f(x, y, Z), new Vector3f(X, y, Z), new Vector3f(X, Y, Z)};
            case WEST -> new Vector3f[]{new Vector3f(x, Y, z), new Vector3f(x, y, z), new Vector3f(x, y, Z), new Vector3f(x, Y, Z)};
            case EAST -> new Vector3f[]{new Vector3f(X, Y, Z), new Vector3f(X, y, Z), new Vector3f(X, y, z), new Vector3f(X, Y, z)};
        };
    }
}
