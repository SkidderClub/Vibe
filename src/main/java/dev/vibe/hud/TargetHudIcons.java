package dev.vibe.hud;
import java.util.*;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.opengl.GL11;
/** Rasterises the three bundled LiquidBounce SVG paths once, preserving their original colours. */
final class TargetHudIcons{
    private static final Map<String,DynamicTexture> CACHE=new HashMap<>();
    static void draw(String name,float x,float y,float w,float h){
        DynamicTexture texture=CACHE.get(name);if(texture==null){texture=new DynamicTexture(TargetHudIconArt.load(name));texture.setBlurMipmap(true,false);CACHE.put(name,texture);}
        GlStateManager.enableTexture2D();GlStateManager.enableBlend();GlStateManager.tryBlendFuncSeparate(770,771,1,771);GlStateManager.disableAlpha();GlStateManager.bindTexture(texture.getGlTextureId());GlStateManager.color(1,1,1,1);
        GL11.glBegin(GL11.GL_QUADS);GL11.glTexCoord2f(0,0);GL11.glVertex2f(x,y);GL11.glTexCoord2f(0,1);GL11.glVertex2f(x,y+h);GL11.glTexCoord2f(1,1);GL11.glVertex2f(x+w,y+h);GL11.glTexCoord2f(1,0);GL11.glVertex2f(x+w,y);GL11.glEnd();GlStateManager.enableAlpha();
    }
}
