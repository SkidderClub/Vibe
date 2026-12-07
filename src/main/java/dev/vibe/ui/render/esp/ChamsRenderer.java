package dev.vibe.ui.render.esp;

import dev.vibe.Vibe;
import dev.vibe.module.impl.visual.EspModule;
import dev.vibe.module.impl.movement.FreecamModule;
import dev.vibe.module.impl.client.QolModule;
import dev.vibe.module.impl.combat.TargetsModule;
import dev.vibe.module.impl.meme.HypixelModule;
import dev.vibe.setting.ColorSetting;
import dev.vibe.ui.effect.EffectProgram;
import dev.vibe.ui.effect.EffectState;
import dev.vibe.ui.render.CustomModelRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import org.apache.logging.log4j.LogManager;
import org.lwjgl.opengl.*;

/** Two complementary depth passes replace the original model, so color alpha remains meaningful. */
public final class ChamsRenderer {
    private static int worldDepth;
    private static EffectProgram material;
    private static boolean shaderFailed;
    private static boolean directPreview;
    private static boolean worldShaders;
    private static int previewDepth;
    public static void beginPreview(){previewDepth++;}
    public static void endPreview(){previewDepth=Math.max(0,previewDepth-1);if(previewDepth==0)ChamsGlow.finish();}

    private ChamsRenderer() { }
    public static boolean worldRendering(){return worldDepth>0;}

    public static void beginWorld() {
        if(worldDepth++!=0)return;
        dev.vibe.ui.render.HologramRenderer.beginWorld();
        ChamsSceneDepth.invalidate();
        Vibe vibe=Vibe.getInstance();
        EspModule esp=vibe==null||vibe.getModuleManager()==null?null:vibe.getModuleManager().getModule(EspModule.class);
        Minecraft mc=Minecraft.getMinecraft();
        boolean shaderSupport = ShaderEspRenderer.supported() && !HypixelModule.visualsSuppressed();
        worldShaders = shaderSupport && esp != null && esp.isEnabled() && esp.hasShaderEffects();
        boolean objectShaders = shaderSupport && ObjectShaderEsp.beginWorld(vibe);
        if((objectShaders || worldShaders || esp!=null&&esp.isEnabled()&&esp.getModes().isSelected("Chams"))
                &&mc!=null&&mc.entityRenderer!=null&&mc.getFramebuffer()!=null) {
            try {
                ChamsSceneDepth.capture();
                if (worldShaders && esp.getModes().isSelected(EspModule.SHADER_GLASS) || ObjectShaderEsp.needsGlassScene()) {
                    ShaderEspRenderer.captureGlassScene();
                }
            }
            catch(RuntimeException|Error failure) {worldDepth--;worldShaders=false;ObjectShaderEsp.endWorld();ChamsSceneDepth.invalidate();throw failure;}
        }
    }
    public static void endWorld() {
        worldDepth = Math.max(0, worldDepth - 1);
        if (worldDepth != 0) return;
        try {
            ChamsGlow.finish();
            if (worldShaders || ObjectShaderEsp.active()) ShaderEspRenderer.finish();
        } finally {
            worldShaders = false;
            ObjectShaderEsp.endWorld();
            ChamsSceneDepth.invalidate();
            dev.vibe.ui.render.HologramRenderer.endWorld();
        }
    }

    private static EspModule module(Object candidate, boolean shaderPass) {
        if (directPreview || worldDepth == 0 || !(candidate instanceof EntityLivingBase)) return null;
        Vibe vibe = Vibe.getInstance();
        Minecraft mc = Minecraft.getMinecraft();
        if (vibe == null || vibe.getModuleManager() == null || mc == null
                || mc.theWorld == null || mc.thePlayer == null) return null;
        EspModule esp = vibe.getModuleManager().getModule(EspModule.class);
        HypixelModule hypixel = vibe.getModuleManager().getModule(HypixelModule.class);
        if (hypixel != null && hypixel.suppressVisuals()) return null;
        if (esp == null || !esp.isEnabled() || (shaderPass ? !worldShaders : !esp.getModes().isSelected("Chams"))) return null;
        EntityLivingBase entity = (EntityLivingBase) candidate;
        if(!dev.vibe.ui.render.RewoundPlayers.showEsp(entity))return null;
        if (entity.worldObj != mc.theWorld || !entity.isEntityAlive() || entity.isDead) return null;
        if (entity == mc.thePlayer) return FreecamModule.thirdPersonHook(mc.gameSettings.thirdPersonView) != 0 ? esp : null;
        TargetsModule targets = vibe.getModuleManager().getModule(TargetsModule.class);
        return (targets != null && targets.canVisualize(entity)) || antiInvisible(entity) != null ? esp : null;
    }

    public static boolean appliesTo(Object entity) { return module(entity, false) != null; }

    private static QolModule antiInvisible(EntityLivingBase entity) {
        if (!(entity instanceof EntityPlayer) || !entity.isInvisible()) return null;
        QolModule qol = Vibe.getInstance().getModuleManager().getModule(QolModule.class);
        return qol != null && qol.isEnabled() && qol.getFeatures().isSelected("AntiInvisibility") ? qol : null;
    }

    public static void renderBody(Object model, Object entity, float swing, float amount, float age,
                                  float yaw, float pitch, float scale) {
        render((ModelBase) model, (Entity) entity, swing, amount, age, yaw, pitch, scale, false);
    }

    public static void renderArmor(Object model, Object entity, float swing, float amount, float age,
                                   float yaw, float pitch, float scale) {
        render((ModelBase) model, (Entity) entity, swing, amount, age, yaw, pitch, scale, true);
    }

    public static int armorColor(int color, Object entity) {
        return appliesTo(entity) ? -1 : color;
    }

    public static boolean armorHasEffect(boolean effect, Object entity) {
        return effect && !appliesTo(entity);
    }

    private static void render(ModelBase model, Entity entity, float swing, float amount, float age,
                               float yaw, float pitch, float scale, boolean armor) {
        // CustomModelRenderer's player models replace the body and do not wear vanilla armor.
        if (armor && CustomModelRenderer.hidesArmor(entity)) return;
        EspModule esp = module(entity, false);
        if (entity instanceof EntityPlayer) {
            if (worldShaders) {
                EspModule shaders = esp != null ? esp : module(entity, true);
                if (shaders != null) captureShaders(shaders, (EntityPlayer) entity,
                        () -> renderGeometry(model, entity, swing, amount, age, yaw, pitch, scale, armor));
            } else if (armor && ShaderEspRenderer.previewing()) {
                ShaderEspRenderer.capturePreview(() -> renderGeometry(model, entity, swing, amount, age, yaw, pitch, scale, true));
            }
        }
        if (esp == null) {
            renderGeometry(model, entity, swing, amount, age, yaw, pitch, scale, armor);
            return;
        }
        QolModule qol = antiInvisible((EntityLivingBase) entity);
        float opacity = qol == null ? 1 : qol.getInvisibleAlpha().getFloat() / 255.0F;
        EntityLivingBase living=(EntityLivingBase)entity;
        draw(esp,armor,opacity,()->renderGeometry(model,entity,swing,amount,age,yaw,pitch,scale,armor),false,
                esp.resolvedProfile(esp.profileFor(living)),esp.teamColor(living),living.hurtTime>0,-1,overrideColor(living));
    }

    private static void captureShaders(EspModule esp, EntityPlayer player, Runnable geometry) {
        Minecraft mc = Minecraft.getMinecraft();
        Entity viewer = mc.getRenderViewEntity();
        double distanceSq = player.getDistanceSqToEntity(viewer == null ? mc.thePlayer : viewer);
        QolModule invisible = antiInvisible(player);
        float opacity = invisible == null ? 1 : invisible.getInvisibleAlpha().getFloat() / 255F;
        ShaderEspRenderer.captureWorld(esp, esp.profileFor(player), esp.teamColor(player), player.hurtTime > 0, opacity, distanceSq, geometry);
        GlStateManager.resetColor();
    }

    private static void renderGeometry(ModelBase model, Entity entity, float swing, float amount, float age,
                                       float yaw, float pitch, float scale, boolean armor) {
        if (armor || !CustomModelRenderer.renderBody(model, entity, swing, amount, age, yaw, pitch, scale)) {
            model.render(entity, swing, amount, age, yaw, pitch, scale);
        }
    }

    /** Shared with the offscreen driver check; geometry already has vanilla's transforms and pose. */
    static void draw(EspModule esp, boolean armor, float opacity, Runnable geometry) {
        draw(esp, armor, opacity, geometry, false);
    }

    /** GTA7 meshes supply their surface colors as vertex colors instead of a skin texture. */
    public static void drawNative(EspModule esp, Runnable geometry) { draw(esp, false, 1, geometry, true); }

    private static void draw(EspModule esp, boolean armor, float opacity, Runnable geometry, boolean nativeMesh) {
        draw(esp,armor,opacity,geometry,nativeMesh,0,0,false,-1,0);
    }

    public static void preview(EspModule esp,int profile,boolean occluded,int team,boolean hurt,boolean armor,Runnable geometry) {
        boolean previous=directPreview;directPreview=true;
        try { draw(esp,armor,1,geometry,false,esp.resolvedProfile(profile),team,hurt,occluded?0:1,esp.inheritedColorOverride(profile,team,hurt)); }
        finally {directPreview=previous;}
    }

    private static void draw(EspModule esp, boolean armor, float opacity, Runnable geometry, boolean nativeMesh,
                             int profile,int team,boolean hurt,int previewSide,int overrideColor) {
        try (EffectState state = new EffectState()) {
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glDepthMask(false);
            GL11.glEnable(GL11.GL_CULL_FACE);
            GL11.glCullFace(GL11.GL_BACK);
            if(nativeMesh) GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_POLYGON_OFFSET_FILL);
            GL11.glEnable(GL11.GL_BLEND);
            GL20.glBlendEquationSeparate(GL14.GL_FUNC_ADD, GL14.GL_FUNC_ADD);
            GL14.glBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA,
                    GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
            boolean shader = prepareMaterial();
            boolean sceneDepth=false;
            if (shader) {
                material.bind();
                material.integer("Skin", 0);
                material.integer("NativeMesh", nativeMesh ? 1 : 0);
                material.integer("MaskPass",0);
                sceneDepth=ChamsSceneDepth.bind(material,worldDepth>0&&previewSide<0);
            } else {
                GL20.glUseProgram(0);
                // Full-bright fallback must not inherit lightmap or hurt-flash combiners.
                for (int unit = 1; unit <= 2; unit++) {
                    GL13.glActiveTexture(GL13.GL_TEXTURE0 + unit);
                    GL11.glDisable(GL11.GL_TEXTURE_2D);
                }
                GL13.glActiveTexture(GL13.GL_TEXTURE0);
                GL11.glTexEnvi(GL11.GL_TEXTURE_ENV, GL11.GL_TEXTURE_ENV_MODE, GL11.GL_MODULATE);
            }
            EspModule.ChamsSettings hidden=esp.getChams(profile,false),visible=esp.getChams(profile,true);
            if(shader)material.integer("SceneSide",sceneDepth?0:-1);
            if(previewSide!=1)pass(hidden,armor,opacity,previewSide==0||sceneDepth?GL11.GL_ALWAYS:GL11.GL_GREATER,false,shader,geometry,team,hurt,overrideColor);
            // Write the visible model back to the depth buffer. Cape and other
            // vanilla player layers are rendered afterwards and must still be
            // occluded by the body rather than painting through its front.
            if(shader)material.integer("SceneSide",sceneDepth?1:-1);
            if(previewSide!=0)pass(visible,armor,opacity,previewSide==1?GL11.GL_ALWAYS:GL11.GL_LEQUAL,true,shader,geometry,team,hurt,overrideColor);
            if(shader&&((previewSide!=1&&hidden.getMode().is("Glow"))||(previewSide!=0&&visible.getMode().is("Glow")))) {
                final boolean useSceneDepth=sceneDepth;
                ChamsGlow.capture(()->{
                    if(nativeMesh)GL11.glDisable(GL11.GL_CULL_FACE);
                    material.integer("MaskPass",1);
                    if(useSceneDepth)ChamsSceneDepth.origin(material,true);
                    try {
                        material.integer("SceneSide",useSceneDepth?0:-1);
                        if(previewSide!=1&&hidden.getMode().is("Glow"))pass(hidden,armor,opacity,previewSide==0||useSceneDepth?GL11.GL_ALWAYS:GL11.GL_GREATER,false,true,geometry,team,hurt,overrideColor);
                        material.integer("SceneSide",useSceneDepth?1:-1);
                        if(previewSide!=0&&visible.getMode().is("Glow"))pass(visible,armor,opacity,previewSide==1?GL11.GL_ALWAYS:GL11.GL_LEQUAL,false,true,geometry,team,hurt,overrideColor);
                    } finally {material.integer("MaskPass",0);if(useSceneDepth)ChamsSceneDepth.origin(material,false);}
                });
            }
            if(worldDepth==0&&previewDepth==0)ChamsGlow.finish();
        } finally {
            // Models may use GlStateManager.color internally; force its next caller to resync.
            GlStateManager.resetColor();
        }
    }

    private static void pass(EspModule.ChamsSettings settings, boolean armor, float opacity,
                             int depth, boolean writeDepth, boolean shader, Runnable geometry,int team,boolean hurt,int overrideColor) {
        int color=settings.getColor().resolve(team,hurt);
        if(overrideColor!=0)color=(color&0xFF000000)|(overrideColor&0x00FFFFFF);
        float r=(color>>16&255)/255F,g=(color>>8&255)/255F,b=(color&255)/255F;
        float alpha = (color>>>24) / 255.0F * Math.max(0, Math.min(1, opacity));
        if (alpha <= 0 || (armor && !settings.getArmor().isEnabled())) return;
        GL11.glDepthFunc(depth);
        GL11.glDepthMask(writeDepth);
        if (shader) {
            material.vec3("Tint",r,g,b);
            material.scalar("Opacity", alpha);
            material.integer("ShowSkin", settings.getShowSkin().isEnabled() ? 1 : 0);
            material.integer("Material", settings.getMode().is("Glow") ? 1 : settings.getMode().is("Metallic") ? 2 : 0);
        } else {
            if (settings.getShowSkin().isEnabled()) GL11.glEnable(GL11.GL_TEXTURE_2D);
            else GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glColor4f(r,g,b,alpha);
        }
        geometry.run();
    }

    /** Murder Mystery colours are an explicit ESP override, including Chams. */
    private static int overrideColor(EntityLivingBase entity) {
        Vibe vibe=Vibe.getInstance();
        if(vibe==null||vibe.getModuleManager()==null)return 0;
        EspModule esp=vibe.getModuleManager().getModule(EspModule.class);
        int inherited=esp==null?0:esp.inheritedColorOverride(esp.profileFor(entity),esp.teamColor(entity),entity.hurtTime>0);
        if(inherited!=0)return inherited;
        dev.vibe.module.impl.meme.HypixelModule hypixel=vibe.getModuleManager().getModule(dev.vibe.module.impl.meme.HypixelModule.class);
        return hypixel==null?0:hypixel.visualColor(entity);
    }

    private static boolean prepareMaterial() {
        if (material == null && !shaderFailed) {
            try { material = new EffectProgram("Chams.vert", "Chams.frag"); }
            catch (Exception failure) {
                shaderFailed = true;
                LogManager.getLogger("Vibe").warn("Chams shader unavailable; using Flat rendering", failure);
            }
        }
        return material != null;
    }

    static boolean hasShaderFailed() { return shaderFailed; }
}
