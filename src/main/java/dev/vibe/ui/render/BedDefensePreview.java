package dev.vibe.ui.render;

import dev.vibe.features.BedDefenseLayout;
import dev.vibe.features.BedDefenseLayout.Material;
import dev.vibe.ui.GuiClip;
import dev.vibe.ui.effect.EffectState;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL20;

/** Terrain-atlas previews shared by the editor and the incomplete in-world layout. */
public final class BedDefensePreview {
    private static final EnumFacing[] FACES = EnumFacing.values();
    private static final int[][] CORNERS = {
        {3, 0, 1, 2}, {4, 7, 6, 5}, {0, 4, 5, 1}, {2, 6, 7, 3}, {3, 7, 4, 0}, {1, 5, 6, 2}
    };
    private static final float[] LIGHT = {.55F, 1F, .80F, .80F, .68F, .68F};
    private static final int RADIUS = BedDefenseLayout.RADIUS;
    private static final FloatBuffer MODEL_VIEW = BufferUtils.createFloatBuffer(16);

    private BedDefensePreview() { }

    public static void world(Minecraft mc, World world, BlockPos foot, EnumFacing facing, Map<BlockPos, Material> layout) {
        double x = mc.getRenderManager().viewerPosX, y = mc.getRenderManager().viewerPosY, z = mc.getRenderManager().viewerPosZ;
        Map<BlockPos, Voxel> blocks = new LinkedHashMap<>();
        layout.forEach((cell, material) -> {
            BlockPos pos = BedDefenseLayout.toWorld(foot, facing, cell);
            if (!world.isBlockLoaded(pos)) return;
            IBlockState state = world.getBlockState(pos);
            boolean source = material == Material.WATER && material.matches(state.getBlock()) && state.getValue(BlockLiquid.LEVEL) == 0;
            if (source || material != Material.WATER && !state.getBlock().isReplaceable(world, pos)
                    || material == Material.WATER && state.getBlock().getMaterial().blocksMovement()) return;
            AxisAlignedBB box = bounds(pos, material == Material.WATER ? .87 : 1).expand(-.001, -.001, -.001);
            blocks.put(pos, new Voxel(box, material.texture, material.tint, .53F, false, false));
        });
        if (blocks.isEmpty()) return;
        MODEL_VIEW.clear();
        GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, MODEL_VIEW);
        double depthX = MODEL_VIEW.get(2), depthY = MODEL_VIEW.get(6), depthZ = MODEL_VIEW.get(10);
        List<Face> faces = new ArrayList<>();
        blocks.forEach((pos, voxel) -> {
            for (EnumFacing side : FACES) {
                Voxel neighbor = blocks.get(pos.offset(side));
                if (neighbor != null && coversFace(voxel, neighbor, side)) continue;
                Vec3 point = faceCenter(voxel.bounds, side);
                double dx = point.xCoord - x, dy = point.yCoord - y, dz = point.zCoord - z;
                if (dx * side.getFrontOffsetX() + dy * side.getFrontOffsetY() + dz * side.getFrontOffsetZ() < 0) {
                    faces.add(new Face(voxel, side, dx * depthX + dy * depthY + dz * depthZ));
                }
            }
        });
        faces.sort(Comparator.comparingDouble(face -> face.depth));
        try (EffectState state = new EffectState()) {
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glDepthFunc(GL11.GL_LEQUAL);
            bind(mc);
            GL11.glPushMatrix();
            try {
                GL11.glTranslated(-x, -y, -z);
                for (Face face : faces) drawFace(mc, face.voxel, face.side, null);
            } finally { GL11.glPopMatrix(); }
        }
    }

    private static boolean coversFace(Voxel voxel, Voxel neighbor, EnumFacing side) {
        if (side == EnumFacing.UP) return voxel.bounds.maxY >= neighbor.bounds.minY - .003;
        if (side == EnumFacing.DOWN) return neighbor.bounds.maxY >= voxel.bounds.minY - .003;
        return neighbor.bounds.maxY >= voxel.bounds.maxY;
    }

    /** A projective view and its inverse mouse ray in the same bed-local space. */
    public static final class View {
        private final double centerX, centerY, zoom, sinYaw, cosYaw, sinPitch, cosPitch;
        private final Vec3 direction;

        public View(double centerX, double centerY, double zoom, double yaw, double pitch) {
            this.centerX = centerX;
            this.centerY = centerY;
            this.zoom = zoom;
            sinYaw = Math.sin(yaw);
            cosYaw = Math.cos(yaw);
            sinPitch = Math.sin(pitch);
            cosPitch = Math.cos(pitch);
            direction = new Vec3(sinYaw * cosPitch, sinPitch, cosYaw * cosPitch);
        }

        public MovingObjectPosition pick(int x, int y, Map<BlockPos, Material> blocks) {
            double across = (x - centerX) / zoom, down = (y - centerY) / zoom;
            double along = down * sinPitch;
            Vec3 plane = new Vec3(across * cosYaw + along * sinYaw + .5,
                    -down * cosPitch, -across * sinYaw + along * cosYaw + 1);
            Vec3 start = plane.addVector(direction.xCoord * 20, direction.yCoord * 20, direction.zCoord * 20);
            Vec3 end = plane.addVector(-direction.xCoord * 20, -direction.yCoord * 20, -direction.zCoord * 20);
            AxisAlignedBB floor = new AxisAlignedBB(-RADIUS, -1, -RADIUS, RADIUS + 1, 0, RADIUS + 2);
            MovingObjectPosition hit = floor.calculateIntercept(start, end);
            MovingObjectPosition best = hit == null ? null : new MovingObjectPosition(hit.hitVec, hit.sideHit,
                    new BlockPos(hit.hitVec.xCoord, -.5, hit.hitVec.zCoord));
            best = closer(start, end, best, BedDefenseLayout.FOOT, .5625);
            best = closer(start, end, best, BedDefenseLayout.HEAD, .5625);
            for (Map.Entry<BlockPos, Material> entry : blocks.entrySet()) {
                best = closer(start, end, best, entry.getKey(), entry.getValue() == Material.WATER ? .87 : 1);
            }
            return best;
        }

        private MovingObjectPosition closer(Vec3 start, Vec3 end, MovingObjectPosition previous, BlockPos pos, double height) {
            MovingObjectPosition hit = bounds(pos, height).calculateIntercept(start, end);
            if (hit != null && (previous == null || start.squareDistanceTo(hit.hitVec) < start.squareDistanceTo(previous.hitVec))) {
                return new MovingObjectPosition(hit.hitVec, hit.sideHit, pos);
            }
            return previous;
        }

        private double along(double x, double z) { return (x - .5) * sinYaw + (z - 1) * cosYaw; }
        private double depth(Vec3 point) { return along(point.xCoord, point.zCoord) * cosPitch + point.yCoord * sinPitch; }

        private boolean visible(EnumFacing face) {
            return direction.xCoord * face.getFrontOffsetX() + direction.yCoord * face.getFrontOffsetY()
                    + direction.zCoord * face.getFrontOffsetZ() > .001;
        }

        private void vertex(double x, double y, double z) {
            GL11.glVertex3d(centerX + ((x - .5) * cosYaw - (z - 1) * sinYaw) * zoom,
                    centerY + (along(x, z) * sinPitch - y * cosPitch) * zoom, 0);
        }
    }

    public static void editor(Minecraft mc, View view, int x, int y, int width, int height,
                              Map<BlockPos, Material> layout, Map<BlockPos, Integer> flow, Map<BlockPos, Material> ghost) {
        List<Face> faces = new ArrayList<>();
        for (int bx = -RADIUS; bx <= RADIUS; bx++) for (int bz = -RADIUS; bz <= RADIUS + 1; bz++) {
            BlockPos cell = new BlockPos(bx, -1, bz);
            Voxel stone = new Voxel(bounds(cell, 1), "minecraft:blocks/stone", 0xA1B3C5, 1, false, false);
            collect(faces, stone, view, side -> side == EnumFacing.UP || bxEdge(cell, side));
        }
        collect(faces, new Voxel(bounds(BedDefenseLayout.FOOT, .5625), "", 0xFFFFFF, 1, true, false), view, face -> face != EnumFacing.SOUTH);
        collect(faces, new Voxel(bounds(BedDefenseLayout.HEAD, .5625), "", 0xFFFFFF, 1, true, true), view, face -> face != EnumFacing.NORTH);
        Map<BlockPos, Material> visible = new LinkedHashMap<>(layout);
        visible.putAll(ghost);
        visible.forEach((cell, material) -> {
            if (material == Material.WATER && !ghost.containsKey(cell)) return;
            collect(faces, Voxel.material(cell, material, material == Material.WATER ? .87 : 1, 1), view,
                    side -> !visible.containsKey(cell.offset(side)) || visible.get(cell.offset(side)) == Material.WATER);
        });
        flow.forEach((cell, level) -> {
            if (ghost.containsKey(cell)) return;
            collect(faces, Voxel.material(cell, Material.WATER, .87 - level * .091, 1),
                    view, side -> side == EnumFacing.UP || !flow.containsKey(cell.offset(side)));
        });
        faces.sort(Comparator.comparingDouble(face -> face.depth));
        try (EffectState state = new EffectState(); GuiClip clip = new GuiClip(x, y, width, height)) {
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            bind(mc);
            for (Face face : faces) drawFace(mc, face.voxel, face.side, view);
        }
    }

    /** The glass layer has no depth buffer. Draw the visible icon faces directly in screen space. */
    public static void icon(Minecraft mc, Material material, int x, int y) {
        try (EffectState state = new EffectState()) {
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            bind(mc);
            if (material == Material.WATER) {
                TextureAtlasSprite sprite = mc.getTextureMapBlocks().getAtlasSprite("minecraft:items/bucket_water");
                GL11.glColor4f(1, 1, 1, 1);
                GL11.glBegin(GL11.GL_QUADS);
                GL11.glTexCoord2f(sprite.getMinU(), sprite.getMinV()); GL11.glVertex2i(x, y);
                GL11.glTexCoord2f(sprite.getMaxU(), sprite.getMinV()); GL11.glVertex2i(x + 16, y);
                GL11.glTexCoord2f(sprite.getMaxU(), sprite.getMaxV()); GL11.glVertex2i(x + 16, y + 16);
                GL11.glTexCoord2f(sprite.getMinU(), sprite.getMaxV()); GL11.glVertex2i(x, y + 16);
                GL11.glEnd();
                return;
            }
            View view = new View(x + 10.7, y + 14.6, 9.5, -.60, .54);
            Voxel block = Voxel.material(BlockPos.ORIGIN, material, 1, 1);
            for (EnumFacing side : FACES) if (view.visible(side)) drawFace(mc, block, side, view);
        }
    }

    private static boolean bxEdge(BlockPos cell, EnumFacing side) {
        return side.getAxis().isHorizontal() && !BedDefenseLayout.inside(cell.offset(side));
    }

    private static void collect(List<Face> faces, Voxel voxel, View view, java.util.function.Predicate<EnumFacing> exposed) {
        for (EnumFacing face : FACES) if (view.visible(face) && exposed.test(face)) {
            faces.add(new Face(voxel, face, view.depth(center(voxel.bounds))));
        }
    }

    private static void bind(Minecraft mc) {
        GL20.glUseProgram(0);
        GL13.glActiveTexture(GL13.GL_TEXTURE1);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, mc.getTextureMapBlocks().getGlTextureId());
        GL11.glTexEnvi(GL11.GL_TEXTURE_ENV, GL11.GL_TEXTURE_ENV_MODE, GL11.GL_MODULATE);
        GL11.glEnable(GL11.GL_BLEND);
        GL14.glBlendEquation(GL14.GL_FUNC_ADD);
        GL14.glBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
    }

    private static void drawFace(Minecraft mc, Voxel voxel, EnumFacing face, View view) {
        String texture = voxel.texture;
        if (voxel.bed) {
            texture = "minecraft:blocks/bed_" + (voxel.head ? "head_" : "feet_")
                    + (face == EnumFacing.UP ? "top" : face.getAxis() == EnumFacing.Axis.Z ? "end" : "side");
        }
        TextureAtlasSprite sprite = mc.getTextureMapBlocks().getAtlasSprite(texture);
        float shade = LIGHT[face.ordinal()];
        if (view != null && voxel.texture.equals(Material.GLASS.texture)) {
            // The vanilla glass sprite has empty pixels. A solid colored backing makes the editor cell readable.
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            color(voxel, shade * .65F);
            drawQuad(voxel, face, view, sprite);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
        }
        color(voxel, shade);
        drawQuad(voxel, face, view, sprite);
    }

    private static void color(Voxel voxel, float shade) {
        GL11.glColor4f((voxel.tint >> 16 & 255) / 255F * shade, (voxel.tint >> 8 & 255) / 255F * shade,
                (voxel.tint & 255) / 255F * shade, voxel.alpha);
    }

    private static void drawQuad(Voxel voxel, EnumFacing face, View view, TextureAtlasSprite sprite) {
        GL11.glBegin(GL11.GL_QUADS);
        AxisAlignedBB b = voxel.bounds;
        int[] corners = CORNERS[face.ordinal()];
        for (int i = 0; i < 4; i++) {
            int corner = corners[i], floor = corner & 3;
            double x = floor == 1 || floor == 2 ? b.maxX : b.minX;
            double y = corner >= 4 ? b.maxY : b.minY;
            double z = floor >= 2 ? b.maxZ : b.minZ;
            if (voxel.bed && face == EnumFacing.UP) {
                GL11.glTexCoord2f(x == b.minX ? sprite.getMinU() : sprite.getMaxU(), z == b.minZ ? sprite.getMinV() : sprite.getMaxV());
            } else {
                GL11.glTexCoord2f(i < 2 ? sprite.getMinU() : sprite.getMaxU(), i == 1 || i == 2 ? sprite.getMinV() : sprite.getMaxV());
            }
            if (view == null) GL11.glVertex3d(x, y, z);
            else view.vertex(x, y, z);
        }
        GL11.glEnd();
    }

    private static AxisAlignedBB bounds(BlockPos pos, double height) {
        return new AxisAlignedBB(pos.getX(), pos.getY(), pos.getZ(), pos.getX() + 1, pos.getY() + height, pos.getZ() + 1);
    }

    private static Vec3 center(AxisAlignedBB box) {
        return new Vec3((box.minX + box.maxX) * .5, (box.minY + box.maxY) * .5, (box.minZ + box.maxZ) * .5);
    }

    private static Vec3 faceCenter(AxisAlignedBB b, EnumFacing face) {
        return center(b).addVector(face.getFrontOffsetX() * (b.maxX - b.minX) * .5,
                face.getFrontOffsetY() * (b.maxY - b.minY) * .5, face.getFrontOffsetZ() * (b.maxZ - b.minZ) * .5);
    }

    private static final class Voxel {
        final AxisAlignedBB bounds;
        final String texture;
        final int tint;
        final float alpha;
        final boolean bed, head;

        Voxel(AxisAlignedBB bounds, String texture, int tint, float alpha, boolean bed, boolean head) {
            this.bounds = bounds;
            this.texture = texture;
            this.tint = tint;
            this.alpha = alpha;
            this.bed = bed;
            this.head = head;
        }

        static Voxel material(BlockPos pos, Material material, double height, float alpha) {
            return new Voxel(bounds(pos, height), material.texture, material.tint, alpha, false, false);
        }
    }

    private static final class Face {
        final Voxel voxel;
        final EnumFacing side;
        final double depth;
        Face(Voxel voxel, EnumFacing side, double depth) { this.voxel = voxel; this.side = side; this.depth = depth; }
    }
}
