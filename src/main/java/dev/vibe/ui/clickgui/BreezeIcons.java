package dev.vibe.ui.clickgui;

import java.util.*;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.texture.DynamicTexture;
import org.lwjgl.opengl.GL11;

/** Bundled SVGs rasterized at the physical display scale, with cached white tint masks. */
final class BreezeIcons {
    private static final Map<String,DynamicTexture> textures=new HashMap<String,DynamicTexture>();

    static void draw(String name,int x,int y,int size,int color){
        int pixels=Math.max(32,Math.min(256,size*new ScaledResolution(Minecraft.getMinecraft()).getScaleFactor()*2));String key=name+":"+pixels;DynamicTexture texture=textures.get(key);
        if(texture==null){texture=new DynamicTexture(BreezeIconArt.rasterize(name,pixels));texture.setBlurMipmap(true,false);textures.put(key,texture);}
        boolean alpha=GL11.glIsEnabled(GL11.GL_ALPHA_TEST);GlStateManager.enableTexture2D();GlStateManager.enableBlend();GlStateManager.tryBlendFuncSeparate(770,771,1,771);GlStateManager.disableAlpha();GlStateManager.bindTexture(texture.getGlTextureId());GlStateManager.color((color>>16&255)/255F,(color>>8&255)/255F,(color&255)/255F,(color>>>24)/255F);
        Gui.drawScaledCustomSizeModalRect(x,y,0,0,pixels,pixels,size,size,pixels,pixels);GlStateManager.resetColor();if(alpha)GlStateManager.enableAlpha();
    }
}
