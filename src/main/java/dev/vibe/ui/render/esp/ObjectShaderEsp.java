package dev.vibe.ui.render.esp;

import dev.vibe.Vibe;
import dev.vibe.module.impl.visual.ChestEspModule;
import dev.vibe.module.impl.visual.EspModule.ShaderEffect;
import dev.vibe.module.impl.visual.ItemEspModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelChest;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.resources.model.IBakedModel;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.client.model.pipeline.LightUtil;
import org.lwjgl.opengl.GL11;

/** Reuses the current drop/chest model transforms for Shader ESP silhouettes. */
public final class ObjectShaderEsp {
    private static final EnumFacing[] FACES = EnumFacing.values();
    private static ChestEspModule chests;
    private static ItemEspModule items;

    private ObjectShaderEsp() { }

    static boolean beginWorld(Vibe vibe) {
        if (vibe == null || vibe.getModuleManager() == null) return false;
        ChestEspModule chest = vibe.getModuleManager().getModule(ChestEspModule.class);
        ItemEspModule item = vibe.getModuleManager().getModule(ItemEspModule.class);
        chests = chest != null && chest.isEnabled() && chest.getShaders().active() ? chest : null;
        items = item != null && item.isEnabled() && item.getShaders().active() ? item : null;
        return active();
    }

    static boolean active() { return chests != null || items != null; }
    static boolean needsGlassScene() {
        return chests != null && chests.getShaders().selected(ShaderEffect.GLASS)
                || items != null && items.getShaders().selected(ShaderEffect.GLASS);
    }

    static void endWorld() { chests = null; items = null; }

    public static void captureChest(TileEntity tile, ModelChest model, int destroyStage) {
        if (chests == null || destroyStage >= 0 || !tile.hasWorldObj() || tile.isInvalid()) return;
        Minecraft mc = Minecraft.getMinecraft();
        Entity viewer = mc.getRenderViewEntity();
        if (viewer == null || tile.getWorld() != mc.theWorld) return;
        BlockPos pos = tile.getPos();
        double distanceSq = viewer.getDistanceSq(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5);
        double range = chests.getMaxDistance().getDouble();
        if (distanceSq > range * range) return;
        ChestEspModule.Type type = ChestEspRenderer.typeOf(tile.getBlockType());
        if (type == null || !chests.getStyle(type).enabled.isEnabled()) return;
        float opacity = ChestEspRenderer.opacity(chests, (float) (Math.sqrt(distanceSq) / range));
        ShaderEspRenderer.captureObject(chests.getShaders(), chests.getGradient(), ShaderEspRenderer.CHESTS,
                opacity, distanceSq, model::renderAll);
    }

    public static void captureItem(EntityItem drop, RenderItem renderer, ItemStack stack, IBakedModel model) {
        if (items == null || drop.isDead || stack == null || !ItemEspRenderer.shouldDraw(items, stack)) return;
        Minecraft mc = Minecraft.getMinecraft();
        Entity viewer = mc.getRenderViewEntity();
        if (viewer == null || drop.worldObj != mc.theWorld) return;
        ShaderEspRenderer.captureObject(items.getShaders(), items.getGradient(), ShaderEspRenderer.ITEMS, 1,
                viewer.getDistanceSqToEntity(drop), () -> drawItemMask(renderer, stack, model));
    }

    /** Baked geometry uses the same offsets as vanilla's base draw and omits the glint layer. */
    public static void drawItemMask(RenderItem renderer, ItemStack stack, IBakedModel model) {
        if (model.isBuiltInRenderer()) {
            try {
                renderer.renderItem(stack, model);
            } finally {
                Minecraft.getMinecraft().getTextureManager().bindTexture(TextureMap.locationBlocksTexture);
                GlStateManager.resetColor();
            }
            return;
        }
        GL11.glPushMatrix();
        try {
            GL11.glScaled(.5, .5, .5);
            GL11.glTranslated(-.5, -.5, -.5);
            Tessellator tessellator = Tessellator.getInstance();
            WorldRenderer buffer = tessellator.getWorldRenderer();
            buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.ITEM);
            for (EnumFacing face : FACES) {
                model.getFaceQuads(face).forEach(quad -> LightUtil.renderQuadColor(buffer, quad, -1));
            }
            model.getGeneralQuads().forEach(quad -> LightUtil.renderQuadColor(buffer, quad, -1));
            tessellator.draw();
        } finally {
            GL11.glPopMatrix();
        }
    }
}
