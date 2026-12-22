package dev.vibe.fabric.arcade;

import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules;
import dev.vibe.fabric.module.EspEffects;
import dev.vibe.setting.*;
import java.util.ArrayList;
import java.util.List;
import java.io.IOException;
import java.io.File;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.resources.Identifier;
import org.lwjgl.sdl.SDLMouse;
import org.lwjgl.opengl.GL11;
import static org.lwjgl.opengl.GL11.*;

/** Host API for Vibe's three independent fixed-step games. GL calls here are
 * only made while ArcadeScreen owns the compatibility context. */
public final class Arcade {
    private static net.minecraft.client.Minecraft client() { return net.minecraft.client.Minecraft.getInstance(); }

    public static final class Gta8Module {
        private final List<Modules.Option> options = new ArrayList<>();
        private <T extends Setting<?>> T addSetting(T setting) {
            options.add(Modules.Option.legacy(setting));
            return setting;
        }

        public final ModeSetting graphics = addSetting(new ModeSetting("Graphics", "High", "Low", "Medium", "High", "Ultra"));
        public final NumberSetting renderScale = addSetting(new NumberSetting("Render Scale", 100, 50, 200, 5));
        public final ModeSetting density = addSetting(new ModeSetting("Traffic Density", "Medium", "Low", "Medium", "High", "Very High"));
        public final BooleanSetting bloom = addSetting(new BooleanSetting("Bloom", true));
        public final BooleanSetting antialiasing = addSetting(new BooleanSetting("FXAA", true));
        public final BooleanSetting sound = addSetting(new BooleanSetting("Game Audio", true));
        public final Modules.Module module = new Modules.Module("GTA8","Meme","Los Vibes: a realistic open city with driving physics, traffic, police, weather and a shader renderer",null,List.copyOf(options));
        public int qualityLevel() {
            String g = graphics.getValue();
            return "Low".equals(g) ? 0 : "Medium".equals(g) ? 1 : "Ultra".equals(g) ? 3 : 2;
        }
        public int densityLevel() {
            String d = density.getValue();
            return "Low".equals(d) ? 0 : "High".equals(d) ? 2 : "Very High".equals(d) ? 3 : 1;
        }
    }

    public static class GuiScreen extends Gui {
        public final Minecraft mc = new Minecraft();
        public final LegacyFont fontRendererObj = mc.fontRendererObj;
        public int width, height;
        int mx, my;
        public void initGui() {}
        public void onGuiClosed() {fontRendererObj.textures.values().forEach(DynamicTexture::deleteGlTexture);fontRendererObj.textures.clear();}
        public void drawScreen(int x,int y,float partial) {}
        public boolean doesGuiPauseGame() { return true; }
        protected void keyTyped(char c,int code) throws IOException {}
        protected void mouseClicked(int x,int y,int button) throws IOException {}
        protected void mouseClickMove(int x,int y,int button,long time) {}
        protected void mouseReleased(int x,int y,int button) {}
        public void handleMouseInput() throws IOException {
            if (Mouse.button < 0) return;
            if (Mouse.pressed) mouseClicked(mx,my,Mouse.button);
            else mouseReleased(mx,my,Mouse.button);
        }
    }

    static int mouseIndex(int button) {
        return switch (button) { case 1 -> 0; case 3 -> 1; case 2 -> 2; default -> button-1; };
    }
    public static class Minecraft {
        public int displayWidth, displayHeight;
        public final File mcDataDir = client().gameDirectory;
        public final GameSettings gameSettings = new GameSettings();
        public final LegacyFont fontRendererObj = new LegacyFont("Monospaced",0,16);
        public void displayGuiScreen(Screen next) { ArcadeScreen.exit(next); }
        public Minecraft getSoundHandler() { return this; }
        public void playSound(SimpleSoundInstance sound) { client().getSoundManager().play(sound); }
    }

    public record ResourceLocation(String name) {}
    public static final class PositionedSoundRecord {
        public static SimpleSoundInstance create(ResourceLocation location,float pitch) {
            String id = switch (location.name) {
                case "random.explode" -> "entity.generic.explode";
                case "random.successful_hit" -> "entity.arrow.hit_player";
                default -> location.name;
            };
            return SimpleSoundInstance.forUI(net.minecraft.core.Holder.direct(SoundEvent.createVariableRangeEvent(Identifier.parse(id))),pitch,1f);
        }
    }
    public static final class GameSettings {
        private final net.minecraft.client.Options o = client().options;
        public final float mouseSensitivity = o.sensitivity().get().floatValue(), fovSetting = o.fov().get();
        public final boolean invertMouse = o.invertMouseY().get();
        public final KeyBinding keyBindForward = new KeyBinding(o.keyUp), keyBindBack = new KeyBinding(o.keyDown),
                keyBindLeft = new KeyBinding(o.keyLeft), keyBindRight = new KeyBinding(o.keyRight),
                keyBindSneak = new KeyBinding(o.keyShift), keyBindJump = new KeyBinding(o.keyJump),
                keyBindSprint = new KeyBinding(o.keySprint), keyBindAttack = new KeyBinding(o.keyAttack),
                keyBindUseItem = new KeyBinding(o.keyUse), keyBindInventory = new KeyBinding(o.keyInventory),
                keyBindDrop = new KeyBinding(o.keyDrop), keyBindTogglePerspective = new KeyBinding(o.keyTogglePerspective);
        public final KeyBinding[] keyBindsHotbar = java.util.Arrays.stream(o.keyHotbarSlots).map(KeyBinding::new).toArray(KeyBinding[]::new);
        public static String getKeyDisplayString(int code) {
            return code < 0 ? "Mouse "+(code+101) : InputConstants.Type.KEYBOARD.getOrCreate(code).getDisplayName().getString();
        }
    }
    public record KeyBinding(KeyMapping key) {
        public int getKeyCode() {
            var k = InputConstants.getKey(key.saveString());
            return k.getType()==InputConstants.Type.MOUSE ? mouseIndex(k.getValue())-100 : k.getValue();
        }
    }
    public static final class Keyboard {
        public static final int KEYBOARD_SIZE = Integer.MAX_VALUE;
        public static boolean isCreated() { return client().isWindowActive(); }
        public static boolean isKeyDown(int code) { return InputConstants.isKeyDown(code); }
    }
    public static final class Display {
        public static boolean isActive() { return client().isWindowActive(); }
    }
    public static final class Mouse {
        static int button, wheel, dx, dy;
        static boolean pressed, grabbed;
        public static boolean isCreated() { return true; }
        public static boolean isGrabbed() { return grabbed; }
        public static void setGrabbed(boolean capture) {
            SDLMouse.SDL_SetWindowRelativeMouseMode(client().getWindow().handle(),capture);
            grabbed=capture;
            dx=dy=0;
        }
        public static int getDX() { int value=dx; dx=0; return value; }
        public static int getDY() { int value=dy; dy=0; return value; }
        public static int getButtonCount() { return 5; }
        public static boolean isButtonDown(int key) {
            int index=key==1?2:key==2?1:key;
            return (SDLMouse.SDL_GetMouseState(null,null)&(1<<index))!=0;
        }
        public static int getEventDWheel(){return wheel;}
        public static int getEventButton(){return button;}
        public static boolean getEventButtonState(){return pressed;}
    }
    public static class GlStateManager {
        public static void bindTexture(int id){glBindTexture(GL_TEXTURE_2D,id);}
        public static void enableTexture2D(){glEnable(GL_TEXTURE_2D);}
        public static void disableTexture2D(){glDisable(GL_TEXTURE_2D);}
        public static void enableDepth(){glEnable(GL_DEPTH_TEST);}
        public static void disableDepth(){glDisable(GL_DEPTH_TEST);}
        public static void depthMask(boolean mask){glDepthMask(mask);}
        public static void disableAlpha(){glDisable(GL_ALPHA_TEST);}
        public static void enableAlpha(){glEnable(GL_ALPHA_TEST);}
        public static void alphaFunc(int f,float r){glAlphaFunc(f,r);}
        public static void enableBlend(){glEnable(GL_BLEND);}
        public static void tryBlendFuncSeparate(int a,int b,int c,int d){org.lwjgl.opengl.GL14.glBlendFuncSeparate(a,b,c,d);}
        public static void setActiveTexture(int t){org.lwjgl.opengl.GL13.glActiveTexture(t);}
        public static void pushMatrix(){glPushMatrix();}
        public static void popMatrix(){glPopMatrix();}
        public static void scale(double x,double y,double z){glScaled(x,y,z);}
        public static void translate(double x,double y,double z){glTranslated(x,y,z);}
        public static void rotate(float a,float x,float y,float z){glRotatef(a,x,y,z);}
        public static void resetColor(){glColor4f(1,1,1,1);}
        public static void color(float r,float g,float b,float a){glColor4f(r,g,b,a);}
    }
    public static class OpenGlHelper extends org.lwjgl.opengl.GL30 {
        public static final int defaultTexUnit=GL_TEXTURE0,lightmapTexUnit=GL_TEXTURE1;
        public static final boolean framebufferSupported=true,shadersSupported=true;
        public static boolean isFramebufferEnabled(){return true;}
        public static void setActiveTexture(int unit){glActiveTexture(unit);}
    }
    public static class GLU {
        private static void multiply(org.joml.Matrix4f m) {
            try(var stack=org.lwjgl.system.MemoryStack.stackPush()) {glMultMatrixf(m.get(stack.mallocFloat(16)));}
        }
        public static void gluPerspective(float angle,float ratio,float near,float far) {
            multiply(new org.joml.Matrix4f().perspective((float)Math.toRadians(angle),ratio,near,far));
        }
        public static void gluLookAt(float x,float y,float z,float tx,float ty,float tz,float a,float b,float c) {
            multiply(new org.joml.Matrix4f().lookAt(x,y,z,tx,ty,tz,a,b,c));
        }
    }

    public static class WorldRenderUtils {
        public static void color(int c){glColor4ub((byte)(c>>16),(byte)(c>>8),(byte)c,(byte)(c>>>24));}
    }
    public static class RenderUtils {
        private static dev.vibe.game.gta8.Gta8Shader rounded;
        private static org.lwjgl.opengl.GLCapabilities owner;

        // Compile once for each arcade context.
        private static void bindRounded() {
            var context=org.lwjgl.opengl.GL.getCapabilities();
            if(owner!=context) try {
                rounded=new dev.vibe.game.gta8.Gta8Shader("rounded.vsh","rounded.fsh",null);
                owner=context;
            } catch(IOException failure) {throw new java.io.UncheckedIOException(failure);}
            rounded.bind();
        }
        public static void roundedRect(double x,double y,double right,double bottom,double radius,int color) {
            glPushAttrib(GL_ENABLE_BIT|GL_COLOR_BUFFER_BIT|GL_CURRENT_BIT);
            glDisable(GL_TEXTURE_2D);glDisable(GL_CULL_FACE);glEnable(GL_BLEND);
            glBlendFunc(GL_SRC_ALPHA,GL_ONE_MINUS_SRC_ALPHA);
            WorldRenderUtils.color(color);
            double w=(right-x)/2,h=(bottom-y)/2;
            bindRounded();
            rounded.set("box",(float)w,(float)h,(float)radius);
            glBegin(GL_QUADS);
            glTexCoord2d(-w,-h);glVertex2d(x,y);glTexCoord2d(w,-h);glVertex2d(right,y);
            glTexCoord2d(w,h);glVertex2d(right,bottom);glTexCoord2d(-w,h);glVertex2d(x,bottom);
            glEnd();org.lwjgl.opengl.GL20.glUseProgram(0);glPopAttrib();
        }
    }
    public static class Gui {
        public static void drawGradientRect(int x,int y,int r,int b,int top,int bottom) {
            glPushAttrib(GL_ALL_ATTRIB_BITS);glDisable(GL_TEXTURE_2D);glDisable(GL_CULL_FACE);glEnable(GL_BLEND);
            glBlendFunc(GL_SRC_ALPHA,GL_ONE_MINUS_SRC_ALPHA);glShadeModel(GL_SMOOTH);
            glBegin(GL_QUADS);
            WorldRenderUtils.color(top);glVertex2i(x,y);glVertex2i(r,y);
            WorldRenderUtils.color(bottom);glVertex2i(r,b);glVertex2i(x,b);
            glEnd();glPopAttrib();
        }
        public static void drawRect(int x,int y,int r,int b,int color) {
            glPushAttrib(GL_ENABLE_BIT|GL_COLOR_BUFFER_BIT|GL_CURRENT_BIT);
            glDisable(GL_TEXTURE_2D);glDisable(GL_CULL_FACE);glEnable(GL_BLEND);
            glBlendFunc(GL_SRC_ALPHA,GL_ONE_MINUS_SRC_ALPHA);
            WorldRenderUtils.color(color);
            glRecti(x,y,r,b);glPopAttrib();
        }
        public static void drawScaledCustomSizeModalRect(int x,int y,float u,float v,int sw,int sh,int w,int h,float tw,float th) {
            quad(x,y,w,h,u/tw,v/th,(u+sw)/tw,(v+sh)/th);
        }
        static void quad(double x,double y,double w,double h,float u,float v,float u1,float v1) {
            glBegin(GL_QUADS);
            glTexCoord2f(u,v);glVertex2d(x,y);glTexCoord2f(u,v1);glVertex2d(x,y+h);
            glTexCoord2f(u1,v1);glVertex2d(x+w,y+h);glTexCoord2f(u1,v);glVertex2d(x+w,y);
            glEnd();
        }
    }
    public static final class DynamicTexture {
        final int id=glGenTextures();
        public DynamicTexture(java.awt.image.BufferedImage image) {
            int w=image.getWidth(),h=image.getHeight();
            glBindTexture(GL_TEXTURE_2D,id);
            glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA,w,h,0,org.lwjgl.opengl.GL12.GL_BGRA,
                GL_UNSIGNED_BYTE,image.getRGB(0,0,w,h,null,0,w));
            setBlurMipmap(true,false);
        }
        public void setBlurMipmap(boolean blur,boolean mipmap) {
            glBindTexture(GL_TEXTURE_2D,id);
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,blur?GL_LINEAR:GL_NEAREST);
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,blur?GL_LINEAR:GL_NEAREST);
        }
        public int getGlTextureId(){return id;}
        public void deleteGlTexture(){glDeleteTextures(id);}
    }
    public static class LegacyFont {
        final java.awt.Font font;
        final java.awt.FontMetrics metrics;
        final java.util.LinkedHashMap<String,DynamicTexture> textures=new java.util.LinkedHashMap<>(128,.75f,true);
        public LegacyFont(String name,int style,int size) {
            font=new java.awt.Font(name,style,size);
            var g=new java.awt.image.BufferedImage(1,1,2).createGraphics();
            metrics=g.getFontMetrics(font);g.dispose();
        }
        public float width(String s){return metrics.stringWidth(s)*.5f;}
        public int getStringWidth(String s){return Math.round(width(s));}
        public String trimStringToWidth(String s,int max){while(!s.isEmpty()&&width(s)>max)s=s.substring(0,s.length()-1);return s;}
        public void drawStringWithShadow(String s,float x,float y,int c){draw(s,x+1,y+1,0x99000000);draw(s,x,y,c);}
        public void drawString(String s,int x,int y,int c){draw(s,x,y,c);}
        public void draw(String s,float x,float y,int c) {
            if(s==null||s.isEmpty())return;
            int w=metrics.stringWidth(s)+4,h=metrics.getHeight()+2;
            glPushAttrib(GL_ENABLE_BIT|GL_COLOR_BUFFER_BIT|GL_CURRENT_BIT|GL_TEXTURE_BIT);
            glEnable(GL_TEXTURE_2D);glEnable(GL_BLEND);glDisable(GL_CULL_FACE);glDisable(GL_ALPHA_TEST);
            glBlendFunc(GL_SRC_ALPHA,GL_ONE_MINUS_SRC_ALPHA);
            DynamicTexture tex=textures.get(s);
            if(tex==null) {
                if(textures.size()>=512)textures.pollFirstEntry().getValue().deleteGlTexture();
                var image=new java.awt.image.BufferedImage(w,h,2);
                var g=image.createGraphics();
                g.setFont(font);g.setColor(java.awt.Color.WHITE);
                g.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING,java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                g.drawString(s,1,metrics.getAscent());g.dispose();
                textures.put(s,tex=new DynamicTexture(image));
            }
            glBindTexture(GL_TEXTURE_2D,tex.id);
            WorldRenderUtils.color(c>>>24==0?c|0xff000000:c);
            Gui.quad(x-.5,y,w*.5,h*.5,0,0,1,1);
            glPopAttrib();
        }
    }
    public static class EspModule {
        final Modules.Esp esp=VibeFabric.MODULES.players;
        public boolean isEnabled(){return esp.module.active();}
        public int getKey(){var key=VibeFabric.moduleKey(esp.module);return key==null?0:key.getValue();}
        public void toggle(){esp.module.enabled().set(isEnabled()?"Off":"On");}
        public EspModule getModes(){return this;}
        public boolean isSelected(String name){return esp.modes.selected(name);}
        public EspEffects.SkeletalSettings getSkeletal(){return esp.effects.skeletal("Players");}
    }
    public static class ChamsRenderer {
        public static void drawNative(EspModule e,Runnable draw) {
            glPushAttrib(GL_ALL_ATTRIB_BITS);
            try {
                glDisable(GL_LIGHTING);glDisable(GL_TEXTURE_2D);glEnable(GL_BLEND);
                glBlendFunc(GL_SRC_ALPHA,GL_ONE_MINUS_SRC_ALPHA);
                for(boolean hidden:new boolean[]{true,false}) {
                    glDepthMask(!hidden);glDepthFunc(hidden?GL_GREATER:GL_LEQUAL);
                    WorldRenderUtils.color(e.esp.effects.chams("Players",hidden).getColor().getArgb());
                    draw.run();
                }
            } finally {glPopAttrib();}
        }
    }
    public record AxisAlignedBB(double x,double y,double z,double x1,double y1,double z1){}
    public static class EspRenderer {
        private record Box(float x,float y,float w,float h,float health){}
        private final List<Box> boxes=new ArrayList<>();
        private final org.joml.Matrix4f matrix=new org.joml.Matrix4f();
        public void beginLocalFrame(){
            boxes.clear();
            float[] a=new float[16],b=new float[16];
            glGetFloatv(GL_PROJECTION_MATRIX,a);glGetFloatv(GL_MODELVIEW_MATRIX,b);
            matrix.set(a).mul(new org.joml.Matrix4f().set(b));
        }
        public void captureLocalActor(AxisAlignedBB b,String name,float hp,float max,float dist,String item,EspModule esp) {
            if(!esp.isSelected("2D")&&!esp.isSelected("3D"))return;
            float x=1,y=1,u=-1,v=-1;
            var p=new org.joml.Vector4f();
            for(int i=0;i<8;i++){
                p.set((float)((i&1)==0?b.x:b.x1),(float)((i&2)==0?b.y:b.y1),(float)((i&4)==0?b.z:b.z1),1).mul(matrix);
                if(p.w<=0)return;
                float px=p.x/p.w,py=p.y/p.w;
                x=Math.min(px,x);y=Math.min(py,y);u=Math.max(px,u);v=Math.max(py,v);
            }
            if(u>x&&v>y) boxes.add(new Box(x,v,u-x,v-y,hp/max));
        }
        public void renderOverlay(){
            var window=client().getWindow();
            float w=window.getGuiScaledWidth()*.5f,h=window.getGuiScaledHeight()*.5f;
            for(Box b:boxes){
                int x=(int)((1+b.x)*w),y=(int)((1-b.y)*h),r=x+(int)(b.w*w),d=y+(int)(b.h*h);
                Gui.drawRect(x,y,r,y+1,-1);Gui.drawRect(x,d,r,d+1,-1);
                Gui.drawRect(x,y,x+1,d,-1);Gui.drawRect(r,y,r+1,d,-1);
                Gui.drawRect(x-2,d-(int)((d-y)*b.health),x-1,d,0xff55ff55);
            }
        }
    }
}
