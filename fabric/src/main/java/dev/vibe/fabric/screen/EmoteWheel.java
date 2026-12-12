package dev.vibe.fabric.screen;

import dev.vibe.fabric.module.MemeAnimations;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.entity.EntityTypes;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class EmoteWheel extends Screen {
    private static final net.minecraft.resources.Identifier SECTOR =
            net.minecraft.resources.Identifier.fromNamespaceAndPath("vibe","wheel_sector");
    private boolean uploaded;
    private void prepareSector() {
        if (uploaded) return;
        try (var mask = new com.mojang.blaze3d.platform.NativeImage(256,128,true)) {
            for (int y=0;y<128;y++) for (int x=0;x<256;x++) {
                double dx = x-127.5, dy=319.5-y;
                double r = Math.hypot(dx,dy);
                double outer = Math.min(320-r,r-320*.63);
                double side = r * (Math.PI/8-.025-Math.abs(Math.atan2(dx,dy)));
                int alpha = (int)(Math.clamp(.5+Math.min(side,outer),0,1)*255);
                mask.setPixel(x,y,alpha<<24 | 0xffffff);
            }
            var texture = net.minecraft.client.renderer.texture.TextureResources.from2dImage(SECTOR::toString,mask,
                    com.mojang.blaze3d.systems.RenderSystem.getSamplerCache().getClampToEdge(com.mojang.renderpearl.api.textures.FilterMode.LINEAR));
            minecraft.getTextureManager().registerProvider(SECTOR,new net.minecraft.client.renderer.texture.ExternalTextureProvider(texture));
            uploaded=true;
        }
    }
    @Override public void removed() {
        if (uploaded) minecraft.getTextureManager().release(SECTOR);
        uploaded=false;
    }
    public String preview;
    public AvatarRenderState portrait;
    private final MemeAnimations module;
    private final float[] focus=new float[MemeAnimations.EMOTES.length];
    private long last=System.nanoTime();
    public EmoteWheel(MemeAnimations module){super(Component.literal("Emotes"));this.module=module;}
    private float radius(){return Math.max(60,Math.min(144,Math.min(width,height)*.5F-27));}
    private int choice(int mx,int my){double x=mx-width/2.,y=my-height/2.,r=radius();if(x*x+y*y<r*r*.39||x*x+y*y>r*r)return -1;double step=Math.PI*2/focus.length,angle=Math.atan2(y,x)+Math.PI/2+step/2;angle=(angle+Math.PI*2)%(Math.PI*2);return (int)(angle/step);}
    @Override public void extractRenderState(GuiGraphicsExtractor g){
        prepareSector();
        int mx=(int)g.mouseX(), my=(int)g.mouseY();
        int cx=width/2,cy=height/2,selected=choice(mx,my),accent=MenuBackdrops.accent();float radius=radius();
        long now=System.nanoTime();float dt=Math.min(.1F,(now-last)/1E9F);last=now;
        for(int i=0;i<focus.length;i++)focus[i]+=((i==selected?1:0)-focus[i])*(1-(float)Math.exp(-18*dt));

        for (int i = 0; i < focus.length; i++) {
            double step = Math.PI * 2 / focus.length, mid = -Math.PI / 2 + i * step;
            int color = ClickThemeDesign.mix(0xD3121822, 0xdc000000 | accent & 0xffffff, focus[i]);
            double span = step - .05;
            g.pose().pushMatrix().translate(cx,cy).rotate((float)(i*step)).scale(radius/320);
            g.blit(net.minecraft.client.gui.GuiPipeline.TEXTURED,SECTOR,-128,-320,0,0,256,128,256,128,color);
            g.pose().popMatrix();
            for (int j = 0; j < 24; j++) {
                double a = mid + ((j + .5) / 24 - .5) * span;
                float start = (float)(a - span / 48), end = (float)(a + span / 48);
                HudPrimitives.line(g, cx + radius*(float)Math.cos(start), cy + radius*(float)Math.sin(start),
                        cx + radius*(float)Math.cos(end), cy + radius*(float)Math.sin(end), 1.3f,
                        i == selected ? 0xf0000000 | accent & 0xffffff : 0x3cb5c8de);
            }
            float x = cx + (float)Math.cos(mid)*radius*.81f, y = cy + (float)Math.sin(mid)*radius*.81f;
            glyph(g, i, x, y-5, Math.max(.65f, radius/144), i == selected ? -1 : 0xffc9d6e6);
            LegacyMenuFont.SMALL.centered(g, MemeAnimations.EMOTES[i], x-34, y+6, 68, 13, i == selected ? -1 : 0xffccd5e2);
        }
        LegacyMenuFont.BOLD.centered(g, "Emotes", cx-80, cy-radius-23, 160, 17, 0xfff4f7fc);
        preview = selected < 0 ? module.selected() : MemeAnimations.EMOTES[selected];
        if (minecraft.player != null) {
            var state = portrait = new AvatarRenderState();
            state.entityType = EntityTypes.PLAYER;
            state.skin = minecraft.player.getSkin();
            state.boundingBoxHeight = 1.8f;
            state.boundingBoxWidth = .6f;
            state.eyeHeight = 1.62f;
            state.scale = state.ageScale = 1;
            state.bodyRot = 180;
            state.showHat = state.showJacket = state.showLeftSleeve = state.showRightSleeve = true;
            state.showLeftPants = state.showRightPants = true;
            state.lightCoords = LightCoordsUtil.pack(15, 15);
            int half = (int)(radius*.49);
            g.entity(state, Math.max(15, radius*.29f), new Vector3f(0,.9f,0),
                    new Quaternionf().rotateZ((float)Math.PI), null, cx-half, cy-half, cx+half, cy+half);
        }
        LegacyMenuFont.SMALL.centered(g, preview,cx-50,cy+radius*.43F,100,13,0xFFF4F7FC);
        LegacyMenuFont.SMALL.centered(g, "Choose an emote",cx-100,cy+radius+8,200,15,0xFFE0E7F1);
    }
    private static void glyph(GuiGraphicsExtractor g, int kind,float x,float y,float scale,int color){
        g.pose().pushMatrix().translate(x,y).scale(scale);
        if (kind == 7) {
            HudPrimitives.line(g,-5,-5,5,5,1.8f,color);
            HudPrimitives.line(g,5,-5,-5,5,1.8f,color);
        } else {
            HudPrimitives.ring(g,0,-8,2,color);
            float[][] arms={{-8,-5,8,-5},{-7,2,7,2},{-7,0,7,-10},{-7,-9,7,-9},{-8,-4,8,0},{-5,4,6,4},{-6,0,2,-8}};
            HudPrimitives.line(g,0,-4,0,4,1.8f,color);
            for (int n=0;n<4;n+=2) HudPrimitives.line(g,0,-2,arms[kind][n],arms[kind][n+1],1.8f,color);
            for (int dx : new int[]{-4,4}) HudPrimitives.line(g,0,4,dx,kind==1?4:10,1.8f,color);
        }
        g.pose().popMatrix();
    }
    @Override public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        int i = choice((int)event.x(), (int)event.y());
        if (i < 0 || !event.buttonInfo().isLeftMouse()) return false;
        module.select(MemeAnimations.EMOTES[i]);
        onClose();
        return true;
    }
    @Override public void extractBackground(GuiGraphicsExtractor g) {}
    @Override public boolean isPauseScreen() {return false;}
}
