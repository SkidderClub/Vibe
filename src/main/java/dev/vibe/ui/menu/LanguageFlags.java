package dev.vibe.ui.menu;

import dev.vibe.language.LanguageManager;
import dev.vibe.ui.GuiClip;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.opengl.GL11;

/** Resolution-independent national flags, drawn in their own proportions. */
public final class LanguageFlags {
    private LanguageFlags() { }
    public static void draw(String language, int x, int y) {
        language = LanguageManager.normalizeLanguage(language);
        int w = 24, h = "English".equals(language) ? 12 : 16;
        y += (16 - h) / 2;
        try (GuiClip clip = new GuiClip(x, y, w, h)) {
            boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
            boolean texture = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
            GlStateManager.pushMatrix();
            try {
                GlStateManager.translate(x, y, 0); GlStateManager.scale(w / 30F, h / 20F, 1);
                ART.draw(language);
            } finally {
                GlStateManager.popMatrix();
                // Gui.drawRect changes Minecraft's blend cache. A raw glPopAttrib
                // would restore only the driver, leaving the final framebuffer
                // blit blending the menu's transparent pixels over white.
                if (blend) GlStateManager.enableBlend(); else GlStateManager.disableBlend();
                if (texture) GlStateManager.enableTexture2D(); else GlStateManager.disableTexture2D();
                GlStateManager.color(1,1,1,1);
            }
        }
    }
    private static final LanguageFlagArt ART = new LanguageFlagArt() {
        @Override protected void rect(int left, int top, int right, int bottom, int color) {
            Gui.drawRect(left, top, right, bottom, color);
        }
        @Override protected void polygon(int color, float... points) {
            LanguageFlags.polygon(color, points);
        }
    };
    private static void polygon(int color,float... points) {
        GlStateManager.disableTexture2D();
        GlStateManager.color((color>>16&255)/255F,(color>>8&255)/255F,(color&255)/255F,1);
        GL11.glBegin(GL11.GL_POLYGON);
        for(int i=0;i<points.length;i+=2) GL11.glVertex2f(points[i],points[i+1]);
        GL11.glEnd(); GlStateManager.enableTexture2D();
    }
}
