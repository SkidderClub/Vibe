package dev.vibe.ui.screen;

import dev.vibe.module.impl.visual.ItemEspModule;
import dev.vibe.ui.GuiRenderState;
import dev.vibe.ui.WorldRenderUtils;
import dev.vibe.ui.render.esp.ItemEspRenderer;
import dev.vibe.ui.render.esp.ObjectShaderEsp;
import dev.vibe.ui.render.esp.ShaderEspRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.resources.model.IBakedModel;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import org.lwjgl.opengl.GL11;

final class ItemEspPreview {
    private ItemEspPreview() { }

    static void draw(ItemEspModule module, ItemStack stack, float yaw, int x, int y, boolean occluded) {
        Minecraft mc = Minecraft.getMinecraft();
        RenderItem renderer = mc.getRenderItem();
        IBakedModel model = renderer.getItemModelMesher().getItemModel(stack);
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GlStateManager.pushMatrix();
        try {
            GuiRenderState.prepare(true);
            GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);
            RenderHelper.enableGUIStandardItemLighting();
            mc.getTextureManager().bindTexture(TextureMap.locationBlocksTexture);
            GlStateManager.translate(x, y, 50);
            GlStateManager.scale(242, -242, 242);
            GlStateManager.rotate(20, 1, 0, 0);
            GlStateManager.rotate(yaw, 0, 1, 0);
            if (module.is3D()) {
                WorldRenderUtils.begin(true);
                try {
                    ItemEspRenderer.drawBox(module, stack, new AxisAlignedBB(-.28, -.28, -.28, .28, .28, .28));
                } finally {
                    WorldRenderUtils.end(true);
                }
            }
            ShaderEspRenderer.previewObject(module.getShaders(), module.getGradient(), 0, occluded,
                    () -> ObjectShaderEsp.drawItemMask(renderer, stack, model), () -> renderer.renderItem(stack, model));
        } finally {
            RenderHelper.disableStandardItemLighting();
            GlStateManager.popMatrix();
            GL11.glPopAttrib();
            GuiRenderState.prepare(false);
        }
    }
}
