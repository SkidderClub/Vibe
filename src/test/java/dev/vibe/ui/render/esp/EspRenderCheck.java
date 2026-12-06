package dev.vibe.ui.render.esp;

import dev.vibe.Vibe;
import dev.vibe.module.ModuleManager;
import dev.vibe.ui.GuiInput;
import dev.vibe.module.impl.visual.ChestEspModule;
import dev.vibe.module.impl.visual.Esp2DSettings;
import dev.vibe.module.impl.visual.EspEditorModule;
import dev.vibe.module.impl.visual.EspModule;
import dev.vibe.path.PathTestFixture;
import dev.vibe.ui.GuiRenderState;
import dev.vibe.ui.screen.EspEditorGui;
import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.reflect.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.*;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.*;
import net.minecraft.client.resources.*;
import net.minecraft.client.resources.data.*;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.tileentity.TileEntityEnderChest;
import net.minecraft.util.BlockPos;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.*;

/** Real-driver checks: screen gradient masks, health units, state restoration and editor interactions. */
public final class EspRenderCheck {
    private static final int W=920,H=560;
    private static Minecraft mc;
    private static EspModule esp;
    private static ChestEspModule chests;
    private static Esp2DRenderer renderer;
    private static Path output;
    private static void set(Class<?> c,Object o,String n,Object v)throws Exception{Field f=c.getDeclaredField(n);f.setAccessible(true);f.set(o,v);}
    public static void main(String[] args)throws Exception {
        output=Paths.get("build/esp-render-check");Files.createDirectories(output);
        Pbuffer buffer=new Pbuffer(W,H,new PixelFormat(8,24,8),null,null);buffer.makeCurrent();
        try {
            Class<?> u=Class.forName("sun.misc.Unsafe");Field f=u.getDeclaredField("theUnsafe");f.setAccessible(true);Object unsafe=f.get(null);
            mc=(Minecraft)u.getMethod("allocateInstance",Class.class).invoke(unsafe,PreviewMinecraft.class);set(Minecraft.class,null,"theMinecraft",mc);
            mc.displayWidth=W;mc.displayHeight=H;mc.gameSettings=new GameSettings();mc.gameSettings.guiScale=1;
            set(Minecraft.class,mc,"mcDataDir",output.toFile());
            IMetadataSerializer meta=new IMetadataSerializer();set(Minecraft.class,mc,"mcLanguageManager",new LanguageManager(meta,"en_US"));
            meta.registerMetadataSectionType(new TextureMetadataSectionSerializer(),TextureMetadataSection.class);meta.registerMetadataSectionType(new FontMetadataSectionSerializer(),FontMetadataSection.class);
            SimpleReloadableResourceManager resources=new SimpleReloadableResourceManager(meta);resources.reloadResourcePack(new DefaultResourcePack(Collections.<String,File>emptyMap()));
            set(Minecraft.class,mc,"mcResourceManager",resources);mc.renderEngine=new TextureManager(resources);
            OpenGlHelper.initializeTextures();
            mc.fontRendererObj=new FontRenderer(mc.gameSettings,new ResourceLocation("textures/font/ascii.png"),mc.renderEngine,false);mc.fontRendererObj.onResourceManagerReload(resources);
            Vibe vibe=new Vibe();set(Vibe.class,null,"instance",vibe);esp=new EspModule();EspEditorModule editorModule=new EspEditorModule();chests=new ChestEspModule();
            ModuleManager modules=(ModuleManager)u.getMethod("allocateInstance",Class.class).invoke(unsafe,ModuleManager.class);
            set(ModuleManager.class,modules,"modules",new ArrayList<dev.vibe.module.Module>(Arrays.asList(esp,editorModule,chests)));set(Vibe.class,vibe,"moduleManager",modules);
            esp.getModes().setValue(new LinkedHashSet<String>(Arrays.asList("2D")));renderer=new Esp2DRenderer();
            cornersAndContext();textBackgrounds();textAfterBars();fontFilterRestored();distanceAnchors();subpixelOutlines();subpixelBars();scalingGallery();healthAndState();check("bars");gradientMask();check("gradient");textFonts();check("fonts");editor(editorModule);check("editor");protectedNameGlow();check("protected name");
            inheritedTargetColor();effectTag();shaderOcclusion();shaderGradient();hotbarDepthOverlay();chestProjection();check("ChestESP world and overlay");
            if(GL11.glGetError()!=0)throw new AssertionError("OpenGL error after ESP checks");
            System.out.println("ESP native checks passed: Player ESP rendering, editor controls, both ChestESP previews and projected double chests.");
        } finally {buffer.destroy();}
    }
    private static Esp2DRenderer.Actor actor(float health,float max) {Esp2DRenderer.Actor a=new Esp2DRenderer.Actor("Player",health,max,14,12,"Service pistol",null,null,1);a.nativeItem="Pistol";return a;}

    private static void effectTag() throws Exception {
        Esp2DSettings settings = new EspModule().get2D();
        for (Esp2DSettings.Element element : settings.elements) element.enabled.setValue(false);
        settings.distanceScaling.setValue(0D);
        settings.effects.enabled.setValue(true);
        Esp2DRenderer.Actor actor = actor(20, 20);
        EspLayout.Rect box = new EspLayout.Rect(300, 180, 100, 180);
        if (renderer.measure(settings, actor, box).elements.containsKey("Effects")) {
            throw new AssertionError("Empty effect tags reserve layout space");
        }
        actor.captureEffects(Arrays.asList(new PotionEffect(Potion.damageBoost.id, 600, 1),
                new PotionEffect(Potion.absorption.id, 600, 0)));
        frame();
        EspLayout.Rect tag = renderer.draw(settings, actor, box, W, H, true).elements.get("Effects");
        int red = dev.vibe.hud.EffectText.color(Potion.damageBoost) & 0xFFFFFF;
        int gold = dev.vibe.hud.EffectText.color(Potion.absorption) & 0xFFFFFF;
        boolean hasRed = false, hasGold = false;
        for (int y = (int) tag.y; y < Math.ceil(tag.bottom()); y++) {
            for (int x = (int) tag.x; x < Math.ceil(tag.right()); x++) {
                int rgb = pixel(x, y) & 0xFFFFFF;
                hasRed |= rgb == red;
                hasGold |= rgb == gold;
            }
        }
        if (!hasRed || !hasGold) throw new AssertionError("The effects tag lost its per-effect colors");
        save("effects-tag.png");

        // A shorter projection brings the effects into the same row as the player's name.
        settings.name.enabled.setValue(true);
        actor = new Esp2DRenderer.Actor("Long player display name", 20, 20, 0, 12, "", null, null, 1);
        actor.captureEffects(Arrays.asList(new PotionEffect(Potion.damageBoost.id, 600, 1),
                new PotionEffect(Potion.absorption.id, 600, 0)));
        for (String side : new String[]{"Right Up", "Left Down"}) {
            settings.effects.position.setValue(side);
            settings.name.position.setValue(side.equals("Right Up") ? "Bottom" : "Top");
            EspLayout.Rect tall = new EspLayout.Rect(300, 180, 24, 180);
            EspLayout.Rect shortBox = new EspLayout.Rect(300, 180, 24, 8);
            EspLayout.Rect tallTag = renderer.measure(settings, actor, tall).elements.get("Effects");
            frame();
            Esp2DRenderer.Frame compact = renderer.draw(settings, actor, shortBox, W, H, true);
            EspLayout.Rect shortTag = compact.elements.get("Effects");
            if (Math.abs(tallTag.x - shortTag.x) > .001F) {
                throw new AssertionError(side + " effects jumped sideways near a wide name tag");
            }
            if (shortTag.overlaps(compact.elements.get("Name"), 4.99F)) {
                throw new AssertionError(side + " effects overlapped the name tag or its shadow");
            }
        }
    }

    private static void shaderOcclusion() {
        EspModule esp = new EspModule();
        esp.getShaderFire(0).glow.setValue(0D);
        esp.getShaderFire(0).speed.setValue(0D);
        esp.getShaderWaves(0).speed.setValue(0D);
        DynamicTexture skin = new DynamicTexture(1, 1);
        skin.getTextureData()[0] = 0xFFFFFFFF;
        skin.updateDynamicTexture();
        try {
            for (EspModule.ShaderEffect effect : EspModule.ShaderEffect.DRAW_ORDER) {
                esp.getModes().setValue(Collections.singleton(effect.label));
                EspModule.ShaderSettings settings = esp.getShader(effect, 0);
                settings.color.setValue(0xFFFF5722);
                for (int alpha : new int[]{0, 255}) {
                    settings.behindWallsColor.setValue(alpha << 24 | 0x0020E0FF);
                    frame();
                    GL11.glEnable(GL11.GL_SCISSOR_TEST);
                    GL11.glScissor(440, 0, W - 440, H);
                    GL11.glDepthMask(true);
                    GL11.glClearDepth(.2);
                    GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);
                    GL11.glClearDepth(1);
                    GL11.glDisable(GL11.GL_SCISSOR_TEST);
                    GL11.glDisable(GL11.GL_DEPTH_TEST);
                    ChamsSceneDepth.capture();
                    GL11.glBindTexture(GL11.GL_TEXTURE_2D, skin.getGlTextureId());
                    ShaderEspRenderer.captureWorld(esp, 0, 0, false, 1, 0, () -> {
                        GL11.glBegin(GL11.GL_QUADS);
                        GL11.glTexCoord2f(.5F, .5F);
                        GL11.glVertex2f(400, 180);
                        GL11.glVertex2f(480, 180);
                        GL11.glVertex2f(480, 340);
                        GL11.glVertex2f(400, 340);
                        GL11.glEnd();
                    });
                    ShaderEspRenderer.finish();
                    int visible = 0, occluded = 0;
                    for (int i = 1; i < 24; i++) {
                        int left = pixel(400 - i, 280), right = pixel(479 + i, 280);
                        visible = Math.max(visible, (left >> 16 & 255) - (left & 255));
                        occluded = Math.max(occluded, (right & 255) - (right >> 16 & 255));
                        if (alpha == 0 && right != 0) throw new AssertionError(effect.label + " ignored transparent wall color");
                    }
                    if (visible < 30 || alpha != 0 && occluded < 30 || pixel(425, 280) != 0) {
                        throw new AssertionError(effect.label + " did not separate visible and occluded colors: " + visible + ", " + occluded);
                    }
                    if (GL11.glIsEnabled(GL11.GL_DEPTH_TEST) || GL11.glIsEnabled(GL11.GL_SCISSOR_TEST)) {
                        throw new AssertionError(effect.label + " leaked render state");
                    }
                }
            }
        } finally {
            ChamsSceneDepth.invalidate();
            skin.deleteGlTexture();
        }
    }

    private static void shaderGradient() {
        EspModule shaders = new EspModule();
        dev.vibe.module.impl.visual.Esp2DSettings.Gradient gradient = shaders.get2D().global;
        gradient.count.setValue(2D);
        gradient.direction.setValue(0D);
        gradient.positions.get(0).setValue(.41D);
        gradient.positions.get(1).setValue(.59D);
        gradient.colors.get(0).setValue(0xFFFF2020);
        gradient.colors.get(1).setValue(0xFF2020FF);
        shaders.getShaderWaves(0).speed.setValue(0D);
        DynamicTexture skin = new DynamicTexture(1, 1);
        skin.getTextureData()[0] = 0xFFFFFFFF;
        skin.updateDynamicTexture();
        try {
            for (EspModule.ShaderEffect effect : EspModule.ShaderEffect.DRAW_ORDER) {
                shaders.getModes().setValue(Collections.singleton(effect.label));
                EspModule.ShaderSettings settings = shaders.getShader(effect, 0);
                settings.colorMode.setValue("Global Gradient");
                if (!gradient.count.isVisible()) throw new AssertionError(effect.label + " needs 2D enabled to edit the gradient");
                frame();
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, skin.getGlTextureId());
                ShaderEspRenderer.captureWorld(shaders, 0, 0, false, 1, 0, () -> {
                    GL11.glBegin(GL11.GL_QUADS);
                    GL11.glTexCoord2f(.5F, .5F);
                    GL11.glVertex2f(300, 180);
                    GL11.glVertex2f(620, 180);
                    GL11.glVertex2f(620, 340);
                    GL11.glVertex2f(300, 340);
                    GL11.glEnd();
                });
                ShaderEspRenderer.finish();
                int left = 0, right = 0;
                for (int i = 1; i < 24; i++) {
                    int l = pixel(300 - i, 280), r = pixel(619 + i, 280);
                    left = Math.max(left, (l >> 16 & 255) - (l & 255));
                    right = Math.max(right, (r & 255) - (r >> 16 & 255));
                }
                if (left < 30 || right < 30 || pixel(460, 280) != 0) {
                    throw new AssertionError(effect.label + " did not render an exterior gradient: " + left + ", " + right);
                }
                if (effect == EspModule.ShaderEffect.WAVES && (pixel(292, 280) & 255) <= (pixel(296, 280) & 255) + 10) {
                    throw new AssertionError("ShaderWaves did not separate the outward crest from the gap");
                }
                check(effect.label + " gradient");
            }
        } finally {
            skin.deleteGlTexture();
        }
    }
    private static void inheritedTargetColor()throws Exception{
        EspModule targetEsp=new EspModule();Esp2DSettings settings=targetEsp.get2D();
        for(Esp2DSettings.Element element:settings.elements)element.enabled.setValue(false);
        settings.box.enabled.setValue(true);settings.box.corners.setValue(false);settings.box.rounding.setValue(0D);
        settings.box.outline.setValue(false);settings.box.backgroundEnabled.setValue(false);settings.box.color.mode.setValue("Static");settings.box.color.solid.setValue(0x5D00AAFF);
        settings.distanceScaling.setValue(0D);Esp2DRenderer.Actor actor=actor(20,20);
        frame();renderer.draw(settings,actor,new EspLayout.Rect(300,180,100,180),W,H,true);int source=pixel(350,180);
        actor.forcedColor=targetEsp.inheritedColorOverride(2,0,false);frame();renderer.draw(settings,actor,new EspLayout.Rect(300,180,100,180),W,H,true);int target=pixel(350,180);
        if((source&255)<10||(target>>16&255)<10||(target&0xFFFF)!=0)throw new AssertionError("Inherited target RGB override was not rendered");
        if(Math.abs((source&255)-(target>>16&255))>2)throw new AssertionError("Target override changed the source opacity");
        save("target-inherited-color.png");
        settings.box.color.mode.setValue("Custom Gradient");Esp2DSettings.Gradient gradient=settings.box.color.gradient;
        gradient.count.setValue(2D);gradient.positions.get(0).setValue(0D);gradient.positions.get(1).setValue(1D);
        gradient.colors.get(0).setValue(0x200000FF);gradient.colors.get(1).setValue(0xD00000FF);gradient.direction.setValue(0D);gradient.speed.setValue(0D);
        actor.forcedColor=0;frame();renderer.draw(settings,actor,new EspLayout.Rect(300,180,100,180),W,H,true);
        int low=pixel(310,180)&255,high=pixel(390,180)&255;
        actor.forcedColor=targetEsp.inheritedColorOverride(2,0,false);frame();renderer.draw(settings,actor,new EspLayout.Rect(300,180,100,180),W,H,true);
        if(high-low<20||Math.abs(low-(pixel(310,180)>>16&255))>2||Math.abs(high-(pixel(390,180)>>16&255))>2)
            throw new AssertionError("RGB override flattened the per-pixel alpha gradient");
        save("target-inherited-gradient-alpha.png");
    }
    private static void hotbarDepthOverlay()throws Exception{
        frame();GL11.glEnable(GL11.GL_DEPTH_TEST);GL11.glDepthMask(true);GL11.glDepthFunc(GL11.GL_LESS);
        GL11.glClearDepth(0);GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);GL11.glDisable(GL11.GL_BLEND);
        dev.vibe.ui.render.HotbarHighlightRenderer.draw(40,40,22,0xFF2DE2C2);
        if((pixel(51,40)>>8&255)<100)throw new AssertionError("Hotbar highlight disappeared behind item depth");
        if(!GL11.glIsEnabled(GL11.GL_DEPTH_TEST)||GL11.glIsEnabled(GL11.GL_BLEND))throw new AssertionError("Hotbar highlight leaked GL state");
        GL11.glClearDepth(1);save("hotbar-highlight-depth.png");
    }
    private static void frame() {
        GL11.glViewport(0,0,W,H);GL11.glClearColor(0,0,0,0);GL11.glClear(GL11.GL_COLOR_BUFFER_BIT|GL11.GL_DEPTH_BUFFER_BIT);
        GL11.glMatrixMode(GL11.GL_PROJECTION);GL11.glLoadIdentity();GL11.glOrtho(0,W,H,0,1000,3000);
        GL11.glMatrixMode(GL11.GL_MODELVIEW);GL11.glLoadIdentity();GL11.glTranslated(0,0,-2000);GuiRenderState.prepare(false);
    }
    private static void healthAndState() {
        Esp2DSettings s=esp.get2D();for(Esp2DSettings.Element e:s.elements)e.enabled.setValue(false);
        s.distanceScaling.setValue(0D);s.healthBar.enabled.setValue(true);s.healthBar.width.setValue(6D);s.healthBar.background.setValue(0x00000000);s.healthBar.outline.setValue(false);s.healthBar.color.solid.setValue(0xFF00FF00);
        for(String side:new String[]{"Left","Right","Top","Bottom"}) {
            s.healthBar.position.setValue(side);frame();Esp2DRenderer.Frame f=renderer.draw(s,actor(75,150),new EspLayout.Rect(300,180,100,180),W,H,true);EspLayout.Rect r=f.elements.get("Health Bar");
            int filled=pixel((int)(r.x+r.w*.25),(int)(r.y+r.h*.75));int empty=pixel((int)(r.x+r.w*.75),(int)(r.y+r.h*.25));
            if((filled&0x00FF00)==0||(empty&0x00FF00)!=0)throw new AssertionError("GTA7 health ratio/orientation "+side);
        }
        s.healthBar.position.setValue("Left");s.healthBar.outline.setValue(true);s.healthBar.outlineColor.setValue(0xFFFF0000);s.healthBar.outlineWidth.setValue(2D);
        s.healthBar.backgroundEnabled.setValue(true);s.healthBar.background.setValue(0x800000FF);frame();EspLayout.Rect bar=renderer.draw(s,actor(0,150),new EspLayout.Rect(300,180,100,180),W,H,true).elements.get("Health Bar");
        int bg=pixel((int)(bar.x+bar.w/2),(int)(bar.y+bar.h/2));if((bg>>16&255)!=0||Math.abs((bg&255)-128)>2)throw new AssertionError("Outline contaminated translucent bar background");
        s.healthBar.outline.setValue(false);s.healthBar.background.setValue(0);
        frame();GL11.glEnable(GL11.GL_DEPTH_TEST);GL11.glDepthMask(true);GL11.glDisable(GL11.GL_BLEND);
        renderer.draw(s,actor(75,150),new EspLayout.Rect(300,180,100,180),W,H,true);
        if(!GL11.glIsEnabled(GL11.GL_DEPTH_TEST)||GL11.glIsEnabled(GL11.GL_BLEND)||!GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK))throw new AssertionError("ESP changed caller GL state");
    }
    private static void cornersAndContext()throws Exception {
        Esp2DSettings s=new EspModule().get2D();for(Esp2DSettings.Element e:s.elements)e.enabled.setValue(false);
        s.distanceScaling.setValue(0D);s.box.enabled.setValue(true);s.box.width.setValue(2D);s.box.outline.setValue(true);s.box.outlineWidth.setValue(2D);
        s.box.outlineColor.setValue(0xFFFF0000);s.box.color.solid.setValue(0xFF00FFFF);s.box.corners.setValue(true);s.box.cornerDistance.setValue(0D);s.box.cornerLength.setValue(.25);s.box.rounding.setValue(0D);
        frame();renderer.draw(s,actor(20,20),new EspLayout.Rect(300,180,100,180),W,H,true);
        for(int[] point:new int[][]{{325,180},{374,180},{325,360},{374,360},{300,205},{400,205},{300,334},{400,334}})
            if((pixel(point[0],point[1])&0xFFFFFF)!=0xFF0000)throw new AssertionError("Corner outline missing end cap at "+Arrays.toString(point)+": "+Integer.toHexString(pixel(point[0],point[1])));
        save("corner-caps.png");
        s.box.color.mode.setValue("Team");s.box.color.solid.getHurtOverride().setValue(true);s.box.color.solid.getHurtColor().setValue(0xFFFF00FF);
        Esp2DRenderer.Actor a=actor(20,20);a.teamColor=0xFF55AAFF;
        frame();renderer.draw(s,a,new EspLayout.Rect(300,180,100,180),W,H,true);if((pixel(310,180)&0xFFFFFF)!=0x55AAFF)throw new AssertionError("Team color shader");
        a.hurt=true;frame();renderer.draw(s,a,new EspLayout.Rect(300,180,100,180),W,H,true);if((pixel(310,180)&0xFFFFFF)!=0xFF00FF)throw new AssertionError("Hurt color shader precedence");
    }
    private static void distanceAnchors(){
        Esp2DSettings s=new EspModule().get2D();s.distanceScaling.setValue(1D);s.name.offset.setValue(30D);s.name.position.setValue("Right Down");
        Esp2DRenderer.Frame near=renderer.measure(s,actor(20,20),new EspLayout.Rect(300,180,100,180));
        Esp2DRenderer.Frame far=renderer.measure(s,actor(20,20),new EspLayout.Rect(300,180,10,18));
        EspLayout.Rect n=near.elements.get("Name"),f=far.elements.get("Name");
        float pad=s.box.width.getFloat()/2+s.box.outlineWidth.getFloat();
        if(Math.abs(n.bottom()-near.box.bottom()-pad-30)>.01||Math.abs(f.bottom()-far.box.bottom()-pad*EspLayout.strokeScale(far.scale)-3)>.01)throw new AssertionError("Distance changed the along-edge anchor");
        if(f.w<n.w*.55F)throw new AssertionError("Distant labels became unreadable");
    }
    private static void subpixelOutlines()throws Exception{
        Esp2DSettings s=new EspModule().get2D();for(Esp2DSettings.Element e:s.elements)e.enabled.setValue(false);
        s.box.enabled.setValue(true);s.box.outline.setValue(false);s.box.corners.setValue(false);s.box.width.setValue(1.5D);s.box.color.solid.setValue(0xFFFFFFFF);
        for(int scale:new int[]{1,2,3}){
            double min=Double.POSITIVE_INFINITY,max=0;
            for(int phase=0;phase<=20;phase++){
                frame();GL11.glMatrixMode(GL11.GL_PROJECTION);GL11.glLoadIdentity();GL11.glOrtho(0,W/(double)scale,H/(double)scale,0,1000,3000);GL11.glMatrixMode(GL11.GL_MODELVIEW);
                renderer.draw(s,actor(20,20),new EspLayout.Rect(100+phase/20F,50,16,24),W/scale,H/scale,true);
                ByteBuffer pixels=BufferUtils.createByteBuffer(8*scale*4*scale*4);GL11.glReadPixels(97*scale,H-64*scale,8*scale,4*scale,GL11.GL_RGBA,GL11.GL_UNSIGNED_BYTE,pixels);
                double energy=0;for(int i=0;i<pixels.capacity();i+=4)energy+=(pixels.get(i)&255)/(255D*4*scale);
                min=Math.min(min,energy);max=Math.max(max,energy);
            }
            if(min<.5*scale||max-min>.12*scale)throw new AssertionError("Moving outline flickered at GUI scale "+scale+": "+min+".."+max);
        }
        frame();System.out.println("Subpixel outline coverage is stable through 21 pixel phases at GUI scales 1/2/3.");
    }
    private static void scalingGallery()throws Exception{
        Esp2DSettings s=new EspModule().get2D();s.armorBar.enabled.setValue(true);s.health.enabled.setValue(true);s.itemIcon.enabled.setValue(true);s.box.color.solid.setValue(0xFFEF55DD);
        frame();Gui.drawRect(0,0,W,H,0xFF26343B);
        float[] heights={22,45,90,180,360};
        for(int i=0;i<heights.length;i++)renderer.draw(s,actor(20,20),new EspLayout.Rect(60+i*175,450-heights[i],heights[i]/3,heights[i]),W,H,true);
        save("smooth-distance-scaling.png");
        frame();Gui.drawRect(0,0,W,H,0xFF26343B);renderer.draw(s,actor(20,20),new EspLayout.Rect(170,-80,240,720),W,H,true);save("smooth-close-up.png");
    }
    private static void subpixelBars(){
        Esp2DSettings s=new EspModule().get2D();for(Esp2DSettings.Element e:s.elements)e.enabled.setValue(false);
        s.healthBar.enabled.setValue(true);s.healthBar.width.setValue(.5);s.healthBar.outline.setValue(false);s.healthBar.color.solid.setValue(0xFFFFFFFF);
        for(int scale:new int[]{1,2,3}){
            double min=100,max=0;
            for(int phase=0;phase<=20;phase++){
                frame();GL11.glMatrixMode(GL11.GL_PROJECTION);GL11.glLoadIdentity();GL11.glOrtho(0,W/(double)scale,H/(double)scale,0,1000,3000);GL11.glMatrixMode(GL11.GL_MODELVIEW);
                renderer.draw(s,actor(20,20),new EspLayout.Rect(100+phase/20F,50,16,24),W/scale,H/scale,true);
                ByteBuffer pixels=BufferUtils.createByteBuffer(8*scale*4*scale*4);GL11.glReadPixels(93*scale,H-64*scale,8*scale,4*scale,GL11.GL_RGBA,GL11.GL_UNSIGNED_BYTE,pixels);
                double energy=0;for(int i=0;i<pixels.capacity();i+=4)energy+=(pixels.get(i)&255)/(255D*4*scale);min=Math.min(min,energy);max=Math.max(max,energy);
            }
            if(min<.25*scale||max-min>.08*scale)throw new AssertionError("A thin moving health bar flickered at scale "+scale+": "+min+".."+max);
        }
        frame();
    }
    private static void fontFilterRestored(){
        ResourceLocation ascii=new ResourceLocation("textures/font/ascii.png");mc.getTextureManager().bindTexture(ascii);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D,GL11.GL_TEXTURE_MIN_FILTER,GL11.GL_NEAREST);GL11.glTexParameteri(GL11.GL_TEXTURE_2D,GL11.GL_TEXTURE_MAG_FILTER,GL11.GL_NEAREST);
        Esp2DSettings s=new EspModule().get2D();frame();renderer.beginBatch();
        try{renderer.draw(s,actor(20,20),new EspLayout.Rect(300,180,60,90),W,H,true);mc.getTextureManager().bindTexture(ascii);if(GL11.glGetTexParameteri(GL11.GL_TEXTURE_2D,GL11.GL_TEXTURE_MAG_FILTER)!=GL11.GL_LINEAR)throw new AssertionError("ESP did not smooth the scaled Minecraft font");}
        finally{renderer.endBatch();}
        mc.getTextureManager().bindTexture(ascii);if(GL11.glGetTexParameteri(GL11.GL_TEXTURE_2D,GL11.GL_TEXTURE_MAG_FILTER)!=GL11.GL_NEAREST||GL11.glGetTexParameteri(GL11.GL_TEXTURE_2D,GL11.GL_TEXTURE_MIN_FILTER)!=GL11.GL_NEAREST)throw new AssertionError("ESP changed the font filter outside its render pass");
    }
    private static void textBackgrounds()throws Exception {
        Esp2DSettings s=new EspModule().get2D();for(Esp2DSettings.Element e:s.elements)e.enabled.setValue(false);
        s.distanceScaling.setValue(0D);s.name.enabled.setValue(true);s.name.outline.setValue(false);s.name.backgroundEnabled.setValue(true);s.name.background.setValue(0xFF400000);s.text.shadow.setValue(false);s.text.color.solid.setValue(0xFF00FFFF);
        frame();int col=0;
        for(String font:new String[]{"Minecraft","Sans","Sans Bold"}){
            s.text.font.setValue(font);EspLayout.Rect r=renderer.draw(s,actor(20,20),new EspLayout.Rect(140+col++*270,250,80,180),W,H,true).elements.get("Name");
            int minY=H,maxY=0;
            for(int y=(int)r.y-2;y<=r.bottom()+2;y++)for(int x=(int)r.x-2;x<=r.right()+2;x++)if((pixel(x,y)&0xFF00)>0x1000){minY=Math.min(minY,y);maxY=Math.max(maxY,y);}
            if(minY>maxY)throw new AssertionError("Text glyphs disappeared: "+font);
            for(int y=(int)r.y-2;y<r.bottom()+2;y++)for(int x=(int)r.x-2;x<r.right()+2;x++)
                if((pixel(x,y)>>16&255)>32)throw new AssertionError("Legacy text background was drawn: "+font);
        }
        save("text-without-background.png");
    }
    private static void textAfterBars()throws Exception {
        for(int profile=0;profile<3;profile++){
            Esp2DSettings s=new EspModule().get2D(profile);s.distanceScaling.setValue(0D);
            for(Esp2DSettings.Element e:s.elements)e.enabled.setValue(false);
            s.healthBar.position.setValue("Right");s.healthBar.outline.setValue(false);s.healthBar.backgroundEnabled.setValue(false);s.healthBar.color.solid.setValue(0);
            for(Esp2DSettings.Element e:s.elements)if(e.kind==Esp2DSettings.Kind.TEXT && e!=s.effects){
                e.enabled.setValue(true);e.backgroundEnabled.setValue(true);e.background.setValue(0xFFFF0000);e.outline.setValue(true);e.outlineColor.setValue(0xFF000000);
                for(String font:new String[]{"Minecraft","Sans","Sans Bold"}){
                    e.useDefaultText.setValue(profile!=1);Esp2DSettings.TextStyle t=e.resolvedText();t.font.setValue(font);t.shadow.setValue(true);t.color.solid.setValue(0xFFFFFFFF);
                    s.healthBar.enabled.setValue(false);frame();Gui.drawRect(0,0,W,H,0xFF687A8D);
                    EspLayout.Rect r=renderer.draw(s,actor(20,20),new EspLayout.Rect(350,220,100,180),W,H,true).elements.get(e.title);
                    byte[] clean=textPixels(r);
                    s.healthBar.enabled.setValue(true);frame();Gui.drawRect(0,0,W,H,0xFF687A8D);
                    renderer.draw(s,actor(20,20),new EspLayout.Rect(350,220,100,180),W,H,true);
                    if(!Arrays.equals(clean,textPixels(r)))throw new AssertionError("A preceding bar painted a text background: profile="+profile+", "+e.title+", "+font);
                }
                e.enabled.setValue(false);
            }
        }
        save("all-text-after-bars.png");
    }
    private static byte[] textPixels(EspLayout.Rect r){
        int x=(int)Math.floor(r.x)-4,y=(int)Math.floor(r.y)-4,w=(int)Math.ceil(r.w)+9,h=(int)Math.ceil(r.h)+9;
        ByteBuffer pixels=BufferUtils.createByteBuffer(w*h*4);GL11.glReadPixels(x,H-y-h,w,h,GL11.GL_RGBA,GL11.GL_UNSIGNED_BYTE,pixels);
        byte[] data=new byte[pixels.remaining()];pixels.get(data);return data;
    }
    private static void gradientMask()throws Exception {
        Esp2DSettings s=esp.get2D();s.healthBar.enabled.setValue(false);s.box.enabled.setValue(true);s.box.corners.setValue(false);s.box.width.setValue(6D);s.box.outline.setValue(false);s.box.color.mode.setValue("Global Gradient");
        s.global.direction.setValue(31D);s.global.speed.setValue(0D);EspGradient expected=new EspGradient(s.global,0);
        frame();renderer.draw(s,actor(75,150),new EspLayout.Rect(100,160,120,180),W,H,true);renderer.draw(s,actor(75,150),new EspLayout.Rect(600,160,120,180),W,H,true);
        for(int x:new int[]{100,220,600,720}){int actual=pixel(x,250),want=expected.sample(x+.5F,250+.5F,W,H);for(int shift:new int[]{0,8,16})if(Math.abs((actual>>shift&255)-(want>>shift&255))>3)throw new AssertionError("Global screen gradient mismatch at "+x+" actual="+Integer.toHexString(actual)+" want="+Integer.toHexString(want));}
        if(pixel(150,250)!=0||pixel(450,250)!=0)throw new AssertionError("Gradient painted outside element masks");
        save("global-gradient.png");
    }
    private static void textFonts()throws Exception {
        Esp2DSettings s=esp.get2D();s.name.enabled.setValue(true);s.distance.enabled.setValue(true);s.itemName.enabled.setValue(true);s.itemIcon.enabled.setValue(true);s.health.enabled.setValue(true);s.armorBar.enabled.setValue(true);s.healthBar.enabled.setValue(true);
        s.healthBar.background.setValue(0x70000000);s.healthBar.position.setValue("Left");s.healthBar.color.mode.setValue("Global Gradient");s.text.color.mode.setValue("Global Gradient");
        s.distanceScaling.setValue(.6);frame();
        int i=0;for(String font:new String[]{"Minecraft","Sans","Sans Bold"}){s.text.font.setValue(font);renderer.draw(s,actor(75,150),new EspLayout.Rect(140+i*270,180+i*30,100-i*25,180-i*45),W,H,true);i++;}
        save("fonts-distance-and-items.png");s.text.font.setValue("Minecraft");
    }
    private static void protectedNameGlow()throws Exception {
        dev.vibe.module.impl.client.NameProtectModule protect=new dev.vibe.module.impl.client.NameProtectModule();
        Vibe.getInstance().getModuleManager().registerDynamic(protect);
        for(dev.vibe.setting.Setting<?> setting:protect.getSettings()){
            if(setting.getRawName().equals("Protected Name"))((dev.vibe.setting.StringSetting)setting).setValue("VibeUser");
            if(setting.getRawName().equals("Override Color"))((dev.vibe.setting.BooleanSetting)setting).setEnabled(true);
        }
        protect.nameStyle.glow.setEnabled(true);protect.nameStyle.color.setValue(0xFF18F099);
        Esp2DSettings s=new EspModule().get2D();for(Esp2DSettings.Element e:s.elements)e.enabled.setValue(false);
        s.distanceScaling.setValue(0D);s.name.enabled.setValue(true);s.name.outline.setValue(true);s.name.outlineWidth.setValue(1D);
        s.text.size.setValue(18D);s.text.shadow.setValue(true);s.text.color.mode.setValue("Global Gradient");s.global.speed.setValue(0D);
        frame();int column=0;
        for(String font:new String[]{"Sans","Sans Bold"}){
            s.text.font.setValue(font);Esp2DRenderer.Actor actor=new Esp2DRenderer.Actor("VibeUser",20,20,12,0,"",null,null,.5F);
            EspLayout.Rect rect=renderer.draw(s,actor,new EspLayout.Rect(200+column++*350,250,100,160),W,H,true).elements.get("Name");
            int strongest=0;for(int y=(int)rect.y-3;y<rect.bottom()+3;y++)for(int x=(int)rect.x-3;x<rect.right()+3;x++){
                int rgb=pixel(x,y),r=rgb>>16&255,g=rgb>>8&255,b=rgb&255;
                if(g>r*3&&b>r*2)strongest=Math.max(strongest,g);
            }
            if(strongest<90||strongest>180)throw new AssertionError("Protected-name glow lost its own color or ESP alpha: "+font+" "+strongest);
        }
        save("protected-name-glow-and-esp-gradient.png");protect.setEnabled(false);
    }
    private static void editor(EspEditorModule module)throws Exception {
        // Register only client preview items. Forge's statistics bootstrap requires a LaunchClassLoader.
        set(net.minecraft.init.Bootstrap.class,null,"alreadyRegistered",true);
        net.minecraft.block.Block.registerBlocks();net.minecraft.item.Item.registerItems();
        installItemRenderer();
        set(Minecraft.class,mc,"renderManager",new net.minecraft.client.renderer.entity.RenderManager(mc.renderEngine,mc.getRenderItem()));
        mc.getRenderManager().options=mc.gameSettings;
        mc.entityRenderer=null;
        set(Minecraft.class,mc,"itemRenderer",new ItemRenderer(mc));
        armorLayout();
        esp.get2D().itemIcon.enabled.setValue(true);esp.get2D().armor.enabled.setValue(true);
        GuiScreen parent=new GuiScreen() { };EspEditorGui gui=new EspEditorGui(module,parent);gui.mc=mc;gui.width=W;gui.height=H;set(GuiScreen.class,gui,"fontRendererObj",mc.fontRendererObj);gui.initGui();
        frame();gui.drawScreen(0,0,0);save("editor.png");check("editor initial");
        Field frameField=EspEditorGui.class.getDeclaredField("frame");frameField.setAccessible(true);Esp2DRenderer.Frame measured=(Esp2DRenderer.Frame)frameField.get(gui);
        EspLayout.Rect name=measured.elements.get("Name");GuiInput.mouseClicked(gui,(int)(name.x+name.w/2),(int)(name.y+name.h/2),2);
        Field selected=EspEditorGui.class.getDeclaredField("selected");selected.setAccessible(true);if(selected.get(gui)!=esp.get2D().name)throw new AssertionError("Middle click did not select name");
        double before=esp.get2D().name.scale.getDouble();
        GuiInput.mouseClicked(gui,(int)name.right()+1,(int)name.bottom()+1,0);GuiInput.mouseClickMove(gui,(int)name.right()+28,(int)name.bottom()+12,0,100);GuiInput.mouseReleased(gui,0,0,0);
        if(esp.get2D().name.scale.getDouble()<=before)throw new AssertionError("Resize handle did not scale name");
        GuiInput.mouseClicked(gui,69,55,0);GuiInput.mouseClicked(gui,116,55,0);GuiInput.mouseClicked(gui,172,55,0);
        GuiInput.mouseClicked(gui,224,55,0);
        if(!esp.getModes().isSelected(EspModule.IMAGE))throw new AssertionError("Image mode could not be selected in the editor");
        frame();gui.drawScreen(0,0,0);save("editor-all-modes.png");check("editor all modes");
        Method openColor=EspEditorGui.class.getDeclaredMethod("openColor",dev.vibe.setting.ColorSetting.class);openColor.setAccessible(true);
        openColor.invoke(gui,esp.get2D().global.colors.get(1));frame();gui.drawScreen(0,0,0);save("editor-color-picker.png");check("color picker");
        GuiInput.mouseClicked(gui,624+14+120,144+32+80,0);GuiInput.mouseReleased(gui,624+14+120,144+32+80,0);
        float[] hsv=java.awt.Color.RGBtoHSB(esp.get2D().global.colors.get(1).getRed(),esp.get2D().global.colors.get(1).getGreen(),esp.get2D().global.colors.get(1).getBlue(),null);
        if(Math.abs(hsv[1]-.5)>.02||Math.abs(hsv[2]-.5)>.02)throw new AssertionError("Picker saturation/brightness interaction");
        GuiInput.keyTyped(gui,(char)0,org.lwjgl.input.Keyboard.KEY_ESCAPE);
        shaderFirePreview(gui);
        profilePreviews(gui);
        chestEditor(gui);
        gui.width=460;gui.height=280;gui.initGui();GL11.glMatrixMode(GL11.GL_PROJECTION);GL11.glLoadIdentity();GL11.glOrtho(0,460,280,0,1000,3000);GL11.glMatrixMode(GL11.GL_MODELVIEW);
        gui.drawScreen(0,0,0);save("editor-small.png");
        GuiInput.keyTyped(gui,(char)0,org.lwjgl.input.Keyboard.KEY_ESCAPE);
        if(((PreviewMinecraft)mc).destination!=parent)throw new AssertionError("Editor did not return to its parent screen");
    }

    private static void shaderFirePreview(EspEditorGui gui) throws Exception {
        esp.getModes().setValue(Collections.emptySet());
        frame();
        gui.drawScreen(0, 0, 0);
        int base = cyanPreviewPixels();
        GuiInput.mouseClicked(gui, 285, 55, 0);
        if (!esp.getModes().isSelected(EspModule.SHADER_FIRE)) throw new AssertionError("ShaderFire mode button missed");
        EspModule.FireSettings fire = esp.getShaderFire(0);
        int defaultColor = fire.color.getArgb();
        int defaultBehind = fire.behindWallsColor.getArgb();
        fire.color.setValue(0xFF00EAE8);
        frame();
        gui.drawScreen(0, 0, 0);
        if (cyanPreviewPixels() < base + 50) throw new AssertionError("ShaderFire preview did not use the picked color");
        fire.color.setValue(defaultColor);
        fire.behindWallsColor.setValue(0xFF00EAE8);
        GuiInput.mouseClicked(gui, 40, 515, 0);
        frame();
        gui.drawScreen(0, 0, 0);
        if (cyanPreviewPixels() < base + 50) throw new AssertionError("ShaderFire preview did not use the behind walls color");
        GuiInput.mouseClicked(gui, 40, 515, 0);
        fire.behindWallsColor.setValue(defaultBehind);
        frame();
        gui.drawScreen(0, 0, 0);
        save("editor-shader-fire.png");
        check("ShaderFire preview");

        GuiInput.mouseClicked(gui, 359, 55, 0);
        GuiInput.mouseClicked(gui, 437, 55, 0);
        if (!esp.hasShaderEffects() || !esp.getModes().isSelected(EspModule.SHADER_GLOW)
                || !esp.getModes().isSelected(EspModule.SHADER_WAVES)) throw new AssertionError("Shader mode buttons missed");
        frame();
        gui.drawScreen(0, 0, 0);
        save("editor-esp-shaders.png");
        check("Combined player shader modes");
    }

    private static int cyanPreviewPixels() {
        int width = 186, height = 186;
        ByteBuffer pixels = BufferUtils.createByteBuffer(width * height * 4);
        GL11.glReadPixels(103, H - 425, width, height, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
        int count = 0;
        for (int i = 0; i < pixels.capacity(); i += 4) {
            int red = pixels.get(i) & 255, green = pixels.get(i + 1) & 255, blue = pixels.get(i + 2) & 255;
            if (green > 100 && blue > 100 && red * 1.5F < Math.min(green, blue)) count++;
        }
        return count;
    }

    private static void chestEditor(EspEditorGui gui) throws Exception {
        GuiInput.mouseClicked(gui, 410, 15, 0);
        if (!chests.is3D() || chests.is2D()) throw new AssertionError("ChestESP must default to 3D");
        frame(); gui.drawScreen(0, 0, 0); save("chest-esp-editor-3d.png");
        GuiInput.mouseClicked(gui, 60, 53, 0);
        if (!chests.is2D() || !chests.is3D()) throw new AssertionError("Enabling 2D removed the 3D preview");
        GuiInput.mouseClicked(gui, 700, 127, 0);
        if (!chests.getBoxStyle().is("Full box")) throw new AssertionError("ChestESP editor did not change the live box style");
        GuiInput.mouseClicked(gui, 290, 128, 0);
        chests.getOutline2D().setValue(true);
        chests.getGlobalGradient().setValue(true);
        frame(); gui.drawScreen(0, 0, 0); save("chest-esp-editor-combined.png");
        int before = pixel(193, 320);
        GuiInput.mouseClicked(gui, 190, 320, 0);
        GuiInput.mouseClickMove(gui, 226, 320, 0, 100);
        GuiInput.mouseReleased(gui, 226, 320, 0);
        frame(); gui.drawScreen(0, 0, 0);
        if (before == pixel(193, 320)) throw new AssertionError("Chest preview did not rotate");

        GuiInput.mouseClicked(gui, 352, 509, 0);
        GuiInput.mouseReleased(gui, 352, 509, 0);
        Field distance = EspEditorGui.class.getDeclaredField("previewDistance");
        distance.setAccessible(true);
        if (((dev.vibe.setting.NumberSetting) distance.get(gui)).getInt() != 256) {
            throw new AssertionError("Preview distance did not reach the configured maximum");
        }
        GuiInput.mouseClicked(gui, 300, 15, 0);
        frame(); gui.drawScreen(0, 0, 0);
        check("return from chest tab to Player ESP");
    }

    private static void chestProjection() throws Exception {
        WorldClient originalWorld = mc.theWorld;
        EntityPlayerSP originalPlayer = mc.thePlayer;
        ChestFixture world = PathTestFixture.allocate(ChestFixture.class);
        TileEntityChest west = new TileEntityChest(), east = new TileEntityChest();
        west.setPos(new BlockPos(-3, -1, 0));
        east.setPos(new BlockPos(-2, -1, 0));
        west.adjacentChestXPos = east;
        east.adjacentChestXNeg = west;
        TileEntityEnderChest ender = new TileEntityEnderChest();
        ender.setPos(new BlockPos(2, -1, 0));
        world.ender = ender.getPos();
        set(World.class, world, "loadedTileEntityList", Arrays.<TileEntity>asList(west, east, ender));
        ChestEspModule settings = new ChestEspModule();
        settings.setEnabled(true);
        settings.getModes().toggle("2D");
        settings.getBoxStyle().setValue("Full box");
        settings.getFadeAlpha().setEnabled(false);
        settings.getNormalOutline().setValue(0xFFFF0000);
        settings.getNormalFill().setValue(0xFF00FF00);
        settings.getEnder().setEnabled(false);
        ChestEspRenderer renderer = new ChestEspRenderer();
        try {
            mc.theWorld = world;
            mc.thePlayer = PathTestFixture.allocate(EntityPlayerSP.class);
            frame();
            GL11.glMatrixMode(GL11.GL_PROJECTION);
            GL11.glLoadIdentity();
            GL11.glOrtho(-6, 6, -4, 4, -10, 10);
            GL11.glMatrixMode(GL11.GL_MODELVIEW);
            GL11.glLoadIdentity();
            renderer.renderWorld(settings);
            if (!renderer.hasOverlay()) throw new AssertionError("World mode did not capture projected chests");
            frame();
            renderer.renderOverlay(settings);
            if ((pixel(307, 318) & 0xFFFFFF) != 0x00FF00) throw new AssertionError("Double chest projection has a gap or seam");
            if (pixel(650, 318) != 0) throw new AssertionError("Disabled Ender Chest appeared in the 2D overlay");
            if (renderer.hasOverlay()) throw new AssertionError("World projection leaked into a later frame");
            save("chest-esp-world-2d.png");
        } finally {
            mc.theWorld = originalWorld;
            mc.thePlayer = originalPlayer;
        }
    }

    private static final class ChestFixture extends WorldClient {
        private BlockPos ender;

        private ChestFixture() {
            super(null, null, 0, null, null);
        }

        @Override public IBlockState getBlockState(BlockPos pos) {
            return (pos.equals(ender) ? Blocks.ender_chest : Blocks.chest).getDefaultState();
        }
    }
    private static void profilePreviews(EspEditorGui gui)throws Exception {
        esp.getModes().setValue(new LinkedHashSet<String>(Arrays.asList("Chams")));
        GuiInput.mouseClicked(gui,620,55,0);if(esp.editingProfile()!=1)throw new AssertionError("Friend profile tab");
        esp.getFriendsProfile().getUsePlayerDefaults().setValue(false);
        EspModule.ChamsSettings visible=esp.getChams(1,true),hidden=esp.getChams(1,false);
        visible.getMode().setValue("Glow");visible.getColor().setValue(0xFF00FF80);hidden.getMode().setValue("Glow");hidden.getColor().setValue(0xFFFF3232);
        frame();gui.drawScreen(0,0,0);int green=pixel(198,320);if((green>>8&255)<200||(green>>16&255)>40)throw new AssertionError("Real player visible material: "+Integer.toHexString(green));save("editor-friends-visible-glow.png");
        GuiInput.mouseClicked(gui,40,515,0);frame();gui.drawScreen(0,0,0);int red=pixel(198,320);if((red>>16&255)<200||(red>>8&255)>90)throw new AssertionError("Occluded preview did not select hidden material");save("editor-friends-occluded-glow.png");
        hidden.getColor().getHurtOverride().setValue(true);hidden.getColor().getHurtColor().setValue(0xFFAA88FF);
        GuiInput.mouseClicked(gui,150,515,0);frame();gui.drawScreen(0,0,0);int hurt=pixel(198,320);if((hurt&255)<200||(hurt>>8&255)<100)throw new AssertionError("Damage preview color");
        GuiInput.mouseClicked(gui,260,515,0);frame();gui.drawScreen(0,0,0);save("editor-armor-hurt.png");check("armor preview");
        Field p=EspEditorGui.class.getDeclaredField("preview");p.setAccessible(true);net.minecraft.client.entity.EntityOtherPlayerMP player=(net.minecraft.client.entity.EntityOtherPlayerMP)p.get(gui);
        if(player.getCurrentArmor(3)==null||player.getHeldItem()==null)throw new AssertionError("Preview has no actual equipment");
        GuiInput.mouseClicked(gui,725,55,0);if(esp.editingProfile()!=2||esp.getChams(2,true).getMode().is("Glow"))throw new AssertionError("Profile edits leaked to Targets");
        frame();gui.drawScreen(0,0,0);save("editor-targets-inherited.png");
        Field rowsField=EspEditorGui.class.getDeclaredField("rows");rowsField.setAccessible(true);boolean override=false,color=false;
        for(Object row:(List<?>)rowsField.get(gui)){Field setting=row.getClass().getDeclaredField("setting");setting.setAccessible(true);
            override|=setting.get(row)==esp.getTargetsProfile().getOverrideColors();color|=setting.get(row)==esp.getTargetsProfile().getOverrideColor();}
        if(!override||!color)throw new AssertionError("Inherited Targets editor hides its RGB override controls");
    }
    private static void installItemRenderer()throws Exception {
        installItemRenderer(mc);
    }
    public static void installItemRenderer(Minecraft mc)throws Exception {
        // A simple baked quad runs the real RenderItem path without Forge's resource-loader bootstrap.
        int[] vertices=new int[28];float[][] points={{0,1,0,0,0},{0,0,0,0,1},{1,0,0,1,1},{1,1,0,1,0}};
        for(int v=0;v<4;v++){int i=v*7;vertices[i]=Float.floatToRawIntBits(points[v][0]);vertices[i+1]=Float.floatToRawIntBits(points[v][1]);vertices[i+2]=Float.floatToRawIntBits(points[v][2]);vertices[i+3]=-1;vertices[i+4]=Float.floatToRawIntBits(points[v][3]);vertices[i+5]=Float.floatToRawIntBits(points[v][4]);vertices[i+6]=0x007F0000;}
        java.util.List<java.util.List<net.minecraft.client.renderer.block.model.BakedQuad>> faces=new ArrayList<>();for(int i=0;i<6;i++)faces.add(Collections.emptyList());
        net.minecraft.client.resources.model.IBakedModel model=new net.minecraft.client.resources.model.SimpleBakedModel(
                Arrays.asList(new net.minecraft.client.renderer.block.model.BakedQuad(vertices,-1,net.minecraft.util.EnumFacing.SOUTH)),faces,false,false,null,net.minecraft.client.renderer.block.model.ItemCameraTransforms.DEFAULT);
        net.minecraft.client.resources.model.ModelManager manager=new net.minecraft.client.resources.model.ModelManager(new TextureMap("textures")) {
            @Override public net.minecraft.client.resources.model.IBakedModel getModel(net.minecraft.client.resources.model.ModelResourceLocation location){return model;}
            @Override public net.minecraft.client.resources.model.IBakedModel getMissingModel(){return model;}
        };
        BufferedImage texture=new BufferedImage(16,16,BufferedImage.TYPE_INT_ARGB);
        for(int y=1;y<15;y++)for(int x=2;x<14;x++)texture.setRGB(x,y,0xFF82B4E8);
        mc.renderEngine.loadTexture(TextureMap.locationBlocksTexture,new DynamicTexture(texture));
        set(Minecraft.class,mc,"renderItem",new net.minecraft.client.renderer.entity.RenderItem(mc.renderEngine,manager));
    }
    private static void armorLayout()throws Exception {
        Esp2DSettings s=esp.get2D();s.armor.enabled.setValue(true);
        net.minecraft.item.ItemStack item=new net.minecraft.item.ItemStack(net.minecraft.init.Items.diamond_boots);
        Esp2DRenderer.Actor actor=new Esp2DRenderer.Actor("Player",20,20,16,12,"",item,new net.minecraft.item.ItemStack[]{item,item,item,item},1);
        for(String side:new String[]{"Left","Right","Top","Bottom"}) {
            s.armor.position.setValue(side);frame();Esp2DRenderer.Frame f=renderer.draw(s,actor,new EspLayout.Rect(400,170,100,180),W,H,true);EspLayout.Rect r=f.elements.get("Armor Display");
            boolean vertical=side.equals("Left")||side.equals("Right");if(Math.abs((vertical?r.h/r.w:r.w/r.h)-4)>0.001)throw new AssertionError("Armor orientation "+side);
            for(int i=0;i<4;i++){int x=(int)(r.x+(vertical?r.w/2:r.w*(i+.5)/4)),y=(int)(r.y+(vertical?r.h*(i+.5)/4:r.h/2));if(pixel(x,y)==0)throw new AssertionError("Missing armor icon "+side+" slot "+i);}
        }
        s.armor.position.setValue("Right");check("real item renderer");
    }
    public static final class PreviewMinecraft extends Minecraft {
        GuiScreen destination;
        private PreviewMinecraft(){super(null);}
        @Override public void displayGuiScreen(GuiScreen screen){destination=screen;}
    }
    private static void check(String stage){int error=GL11.glGetError();if(error!=0)throw new AssertionError(stage+" GL error "+error);}
    private static int pixel(int x,int y) {ByteBuffer b=BufferUtils.createByteBuffer(4);GL11.glReadPixels(x,H-1-y,1,1,GL11.GL_RGBA,GL11.GL_UNSIGNED_BYTE,b);return (b.get(0)&255)<<16|(b.get(1)&255)<<8|(b.get(2)&255);}
    private static void save(String name)throws Exception {ByteBuffer b=BufferUtils.createByteBuffer(W*H*4);GL11.glReadPixels(0,0,W,H,GL11.GL_RGBA,GL11.GL_UNSIGNED_BYTE,b);BufferedImage image=new BufferedImage(W,H,BufferedImage.TYPE_INT_RGB);for(int y=0;y<H;y++)for(int x=0;x<W;x++){int i=(y*W+x)*4;image.setRGB(x,H-1-y,(b.get(i)&255)<<16|(b.get(i+1)&255)<<8|(b.get(i+2)&255));}ImageIO.write(image,"png",output.resolve(name).toFile());}
}
