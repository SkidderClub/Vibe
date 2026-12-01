package dev.vibe.features;

import dev.vibe.ui.effect.EffectState;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.util.*;
import org.lwjgl.opengl.GL11;

public final class WorldDraw {
    private WorldDraw(){}
    public static void color(int c){GL11.glColor4f((c>>16&255)/255F,(c>>8&255)/255F,(c&255)/255F,(c>>>24)/255F);}
    public static void lines(List<Vec3> points,int c,float width,boolean glow){render(points,c,width,glow,GL11.GL_LINE_STRIP);}
    public static void segments(List<Vec3> points,int color,float width){render(points,color,width,false,GL11.GL_LINES);}
    public static void points(List<Vec3> points,int color,float size){render(points,color,size,false,GL11.GL_POINTS);}
    public static void gradient(List<Vec3> points, int[] colors, float width, int primitive) {
        render(points, 0, width, false, primitive, colors);
    }
    private static void render(List<Vec3> points, int c, float width, boolean glow, int primitive) {
        render(points, c, width, glow, primitive, null);
    }
    private static void render(List<Vec3> points,int c,float width,boolean glow,int primitive,int[] colors){if(points.size()<2)return;Minecraft mc=Minecraft.getMinecraft();if(mc.getRenderManager()==null)return;
        try(EffectState state=new EffectState()){GL11.glPushMatrix();try{GL11.glTranslated(-mc.getRenderManager().viewerPosX,-mc.getRenderManager().viewerPosY,-mc.getRenderManager().viewerPosZ);
            GL11.glDisable(GL11.GL_TEXTURE_2D);GL11.glDisable(GL11.GL_LIGHTING);GL11.glEnable(GL11.GL_BLEND);GL11.glBlendFunc(GL11.GL_SRC_ALPHA,GL11.GL_ONE_MINUS_SRC_ALPHA);GL11.glDepthMask(false);GL11.glEnable(GL11.GL_LINE_SMOOTH);
            if(glow){GL11.glBlendFunc(GL11.GL_SRC_ALPHA,GL11.GL_ONE);draw(points,(c&0xFFFFFF)|((c>>>24)/4<<24),width+3,primitive,null);GL11.glBlendFunc(GL11.GL_SRC_ALPHA,GL11.GL_ONE_MINUS_SRC_ALPHA);}
            if (colors != null) GL11.glShadeModel(GL11.GL_SMOOTH);
            draw(points,c,width,primitive,colors);
        }finally{GL11.glPopMatrix();}}
    }
    private static void draw(List<Vec3> points,int c,float width,int primitive,int[] colors){
        if (colors == null) color(c);
        if (primitive == GL11.GL_POINTS) { GL11.glEnable(GL11.GL_POINT_SMOOTH); GL11.glPointSize(width); }
        else GL11.glLineWidth(width);
        GL11.glBegin(primitive);
        int index = 0;
        for (Vec3 point : points) {
            if (colors != null) color(colors[index++]);
            GL11.glVertex3d(point.xCoord, point.yCoord, point.zCoord);
        }
        GL11.glEnd();
    }
    public static void box(AxisAlignedBB b,int c,float width,boolean glow){
        lines(java.util.Arrays.asList(new Vec3(b.minX,b.minY,b.minZ),new Vec3(b.maxX,b.minY,b.minZ),new Vec3(b.maxX,b.minY,b.maxZ),new Vec3(b.minX,b.minY,b.maxZ),new Vec3(b.minX,b.minY,b.minZ)),c,width,glow);
        lines(java.util.Arrays.asList(new Vec3(b.minX,b.maxY,b.minZ),new Vec3(b.maxX,b.maxY,b.minZ),new Vec3(b.maxX,b.maxY,b.maxZ),new Vec3(b.minX,b.maxY,b.maxZ),new Vec3(b.minX,b.maxY,b.minZ)),c,width,glow);
        for(int x=0;x<2;x++)for(int z=0;z<2;z++)lines(java.util.Arrays.asList(new Vec3(x==0?b.minX:b.maxX,b.minY,z==0?b.minZ:b.maxZ),new Vec3(x==0?b.minX:b.maxX,b.maxY,z==0?b.minZ:b.maxZ)),c,width,glow);
    }
}
