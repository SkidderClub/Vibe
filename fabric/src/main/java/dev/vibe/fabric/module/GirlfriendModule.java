package dev.vibe.fabric.module;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import com.mojang.renderpearl.api.textures.FilterMode;
import dev.vibe.fabric.companion.CompanionSkin;
import dev.vibe.fabric.companion.CompanionFollower;
import dev.vibe.fabric.companion.CompanionModel;
import dev.vibe.fabric.companion.RiggedCompanion;
import dev.vibe.setting.*;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class GirlfriendModule {
    private final java.util.List<Modules.Option> options = new java.util.ArrayList<>();
    private <T extends Setting<?>> T addSetting(T setting) {
        options.add(Modules.Option.legacy(setting));
        return setting;
    }
    public final NumberSetting volume = addSetting(new NumberSetting("Volume", 100, 0, 100, 1));
    public final NumberSetting followDistance=addSetting(new NumberSetting("Follow Distance",2,1,3.5,.1));
    public final NumberSetting closeRadius=addSetting(new NumberSetting("Stay Within",6,3,12,.5));
    public final NumberSetting followSpeed=addSetting(new NumberSetting("Follow Speed",1,.6,1.6,.05));
    public final NumberSetting modelScale=addSetting(new NumberSetting("Model Scale",.95,.8,1.1,.05));
    private static final String BUILT_IN="Vibe", CEDRIC="Cedric";
    /** Cedric and Vibe come with the client, the others are rigged GLB files from config/vibe/girlfriend that stay on this computer. */
    public final ModeSetting look=addSetting(new ModeSetting("Model",CEDRIC,files().toArray(String[]::new)));
    private final java.util.function.BooleanSupplier builtIn=()->look.is(BUILT_IN);
    public final ModeSetting outfit=addSetting(new ModeSetting("Outfit","Goth",builtIn,"Goth","Chic","Casual"));
    public final ColorSetting hairColor=addSetting(new ColorSetting("Hair Color",0xFF684332,builtIn));
    public final ColorSetting outfitColor=addSetting(new ColorSetting("Outfit Color",0xFF507C79,builtIn));
    public final ColorSetting accentColor=addSetting(new ColorSetting("Accent Color",0xFFD9C5DF,builtIn));
    public final ColorSetting eyeColor=addSetting(new ColorSetting("Eye Color",0xFF5F9C91,builtIn));
    private final java.util.function.BooleanSupplier ownFile=()->!look.is(BUILT_IN);
    public final ColorSetting shirtColor=addSetting(new ColorSetting("Shirt Color",0xFFFFFFFF,ownFile));
    public final StringSetting shirtFront=addSetting(new StringSetting("Front Text","",80,ownFile));
    public final StringSetting shirtBack=addSetting(new StringSetting("Back Text","",80,ownFile));
    private final java.util.function.BooleanSupplier printed=()->ownFile.getAsBoolean() && !(shirtFront.getValue()+shirtBack.getValue()).isBlank();
    public final ColorSetting textColor=addSetting(new ColorSetting("Text Color",0xFF101010,printed));
    public final NumberSetting textSize=addSetting(new NumberSetting("Text Size",1,.4,3,.05,printed));
    public final ModeSetting textFont=addSetting(new ModeSetting("Text Font","Bold",printed,dev.vibe.fabric.companion.Merch.FONTS));
    public final NumberSetting neckLength=proportion("Neck Length",.4,3);
    public final NumberSetting headSize=proportion("Head Size",.5,2);
    public final NumberSetting bodyWeight=proportion("Body Weight",.6,2);
    public final NumberSetting bellySize=proportion("Belly Size",.8,2);
    public final NumberSetting shoulderWidth=proportion("Shoulder Width",.7,1.5);
    public final NumberSetting armLength=proportion("Arm Length",.5,2);
    public final NumberSetting legLength=proportion("Leg Length",.5,2);
    private NumberSetting proportion(String name,double low,double high) {
        return addSetting(new NumberSetting(name,1,low,high,.05,()->!look.is(BUILT_IN)));
    }
    { options.add(Modules.Option.action("Reset Proportions",com.mojang.blaze3d.platform.InputConstants.UNKNOWN.getValue(),()->{
        for (var setting:java.util.List.of(neckLength,headSize,bodyWeight,bellySize,shoulderWidth,armLength,legLength)) setting.setValue(1.0);
        dev.vibe.fabric.VibeFabric.saveSettings();
    }).when(ownFile)); }
    { options.add(Modules.Option.action("Model Folder",com.mojang.blaze3d.platform.InputConstants.UNKNOWN.getValue(),()->dev.vibe.fabric.VibeFabric.openFolder(folder()))); }
    { options.add(Modules.Option.action("Voice Folder",com.mojang.blaze3d.platform.InputConstants.UNKNOWN.getValue(),()->dev.vibe.fabric.VibeFabric.openFolder(voiceFolder())).when(ownFile)); }
    public final Modules.Module module = Modules.toggle("Girlfriend","Meme",
            "A nearby companion with local positional voice reactions",false,options.toArray(Modules.Option[]::new));
    private static final Identifier SKIN = Identifier.fromNamespaceAndPath("vibe","companion/girlfriend");
    private final CompanionFollower follower = new CompanionFollower();
    private final java.util.Random random = new java.util.Random();
    private CompanionModel model;
    private Object world;
    private int skinKey, hitCooldown;
    private boolean wasDead, wasEating;
    private float previousHealth = -1;
    private RiggedCompanion rigged;
    private String riggedName, withoutShirt;
    private final dev.vibe.fabric.companion.VoiceClips clips=new dev.vibe.fabric.companion.VoiceClips();
    private Voice voice;
    private long voiceStarted;

    public static java.nio.file.Path folder() {
        return net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("vibe").resolve("girlfriend");
    }

    private static java.util.List<String> files() {
        var names=new java.util.ArrayList<String>();
        names.add(CEDRIC);
        names.add(BUILT_IN);
        try (var list=java.nio.file.Files.list(folder())) {
            list.map(file->file.getFileName().toString()).filter(name->name.toLowerCase(java.util.Locale.ROOT).endsWith(".glb"))
                    .map(name->name.substring(0,name.length()-4)).filter(name->!name.equalsIgnoreCase(BUILT_IN) && !name.equalsIgnoreCase(CEDRIC)).sorted().forEach(names::add);
        } catch (java.io.IOException | RuntimeException ignored) { }
        return names;
    }

    /** Lines for hits, one folder for each model. */
    java.nio.file.Path voiceFolder() { return folder().resolve(look.getValue()); }

    /** Finds files that were added while the game runs. */
    public void refresh() {
        var names=files();
        if (!names.equals(look.getModes())) look.replaceModes(names);
    }

    // For the game test.
    boolean turned;
    boolean shown() { return rigged!=null && rigged.ready(); }
    Vec3 position() { return new Vec3(follower.x,follower.y,follower.z); }
    void greet() { rigged.wave(); }
    void push() { rigged.hurt(); follower.impact(.1,.35,.1); }

    private void rigged(Minecraft mc) {
        if (mc.player.tickCount%40==0) refresh();
        if (!look.getValue().equals(riggedName)) {
            if (rigged!=null) rigged.close();
            riggedName=look.getValue();
            rigged=builtIn.getAsBoolean() ? null : look.is(CEDRIC) ? RiggedCompanion.bundled("cedric") : new RiggedCompanion(folder().resolve(riggedName+".glb"));
        }
        if (rigged==null) return;
        rigged.tick(follower,voice!=null && mc.getSoundManager().isActive(voice));
        var merch=new dev.vibe.fabric.companion.Merch(shirtColor.getArgb()|0xFF000000,shirtFront.getValue(),shirtBack.getValue(),textColor.getArgb()|0xFF000000,textSize.getFloat(),textFont.getValue());
        rigged.merch(merch);
        if (rigged.ready() && !merch.plain() && !rigged.model().hasShirt() && !riggedName.equals(withoutShirt)) {
            withoutShirt=riggedName;
            mc.player.sendSystemMessage(dev.vibe.fabric.screen.VibeChat.prefix().append(riggedName+".glb has no material with shirt in its name, so its shirt can't be changed."));
        }
        String problem=rigged.problem();
        if (problem!=null) mc.player.sendSystemMessage(dev.vibe.fabric.screen.VibeChat.prefix().append("Can't show "+riggedName+".glb: "+problem+"."));
    }

    public void tick(Minecraft mc) {
        var p = mc.player;
        if (world != mc.level || !module.active() || p == null) {
            if (world != null) clear(mc);
            if (!module.active() || p == null || mc.level == null) return;
            world = mc.level;
        }
        if (hitCooldown>0) hitCooldown--;
        if (p.isAlive()) follower.tick(mc.level,p,followDistance.getDouble(),
                Math.max(closeRadius.getDouble(),followDistance.getDouble()+1),followSpeed.getDouble(),modelScale.getDouble());
        rigged(mc);
        boolean dead = !p.isAlive();
        if (dead && !wasDead) play("dying");
        wasDead = dead;
        float health=p.getHealth();
        if (health<previousHealth && health<p.getMaxHealth()*.5f && random.nextBoolean()) play("hurt");
        previousHealth=health;
        var stack=p.getUseItem();
        boolean eating=p.isUsingItem() && stack.getUseAnimation()==ItemUseAnimation.EAT;
        if (eating && !wasEating) {
            var food=stack.getItem();
            boolean vegan=food==Items.CARROT || food==Items.POTATO || food==Items.BAKED_POTATO
                    || food==Items.APPLE || food==Items.GOLDEN_APPLE || food==Items.MELON_SLICE;
            play(vegan?"eating_vegan":"eating_other");
        }
        wasEating=eating;
    }

    public void broken(boolean bed) {
        if (bed || random.nextInt(10)==0) play(bed?"breaking_bed":"breaking_other");
    }

    public boolean hit(Minecraft mc) {
        var p=mc.player;
        if (!module.active() || p==null || !p.isAlive() || mc.level!=world || mc.gui.screen()!=null
                || !follower.active || mc.getCameraEntity()!=p) return false;
        Vec3 eyes=p.getEyePosition();
        Vec3 end=eyes.add(p.getLookAngle().scale(p.isCreative()?6:3));
        var point=follower.bounds().inflate(.1).clip(eyes,end);
        if (point.isEmpty() || mc.hitResult!=null && mc.hitResult.getType()!=HitResult.Type.MISS
                && mc.hitResult.getLocation().distanceToSqr(eyes)<point.get().distanceToSqr(eyes)) {
            if (mc.hitResult instanceof EntityHitResult && random.nextInt(100)==0) play("attacking");
            return false;
        }
        p.swing(InteractionHand.MAIN_HAND,net.minecraft.world.item.component.SwingAnimation.DEFAULT,true);
        if (hitCooldown>0) return true;
        double yaw=Math.toRadians(p.getYRot());
        double dx=p.getX()-follower.x, dz=p.getZ()-follower.z;
        if (dx*dx+dz*dz<.0001) { dx=Math.sin(yaw)*.01; dz=-Math.cos(yaw)*.01; }
        double amount=.4/Math.hypot(dx,dz);
        int bonus=p.isSprinting()?1:0;
        var knockback=mc.level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                .get(net.minecraft.world.item.enchantment.Enchantments.KNOCKBACK);
        if (knockback.isPresent()) bonus+=p.getMainHandItem().getEnchantments().getLevel(knockback.get());
        follower.impact(follower.motionX()*.5-dx*amount-Math.sin(yaw)*bonus*.5,
                Math.min(.4,follower.motionY()*.5+.4)+(bonus>0?.1:0),
                follower.motionZ()*.5-dz*amount+Math.cos(yaw)*bonus*.5);
        hitCooldown=10;
        if (rigged!=null) {
            rigged.hurt();
            line();
        }
        return true;
    }

    private void play(String event) { play(event,null); }

    /** Says one of Cedric's lines or one from the folder of the model. Returns it for the game test. */
    dev.vibe.fabric.companion.VoiceClips.Clip line() {
        if (speaking()) return null;
        var clip=clips.next(voiceFolder(),look.is(CEDRIC));
        if (clip!=null) play("clip",clip);
        return clip;
    }

    boolean speaking() {
        return voice!=null && (System.currentTimeMillis()-voiceStarted<500 || Minecraft.getInstance().getSoundManager().isActive(voice));
    }

    private void play(String event,dev.vibe.fabric.companion.VoiceClips.Clip clip) {
        var mc=Minecraft.getInstance();
        if (!module.active() || !follower.active || volume.getInt()==0) return;
        if (speaking()) return;
        voice=new Voice(event,clip);
        voiceStarted=System.currentTimeMillis();
        mc.getSoundManager().play(voice);
    }

    private final class Voice extends AbstractTickableSoundInstance {
        private final dev.vibe.fabric.companion.VoiceClips.Clip clip;
        Voice(String event,dev.vibe.fabric.companion.VoiceClips.Clip clip) {
            super(SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath("vibe","girlfriend."+event)),
                    SoundSource.PLAYERS,RandomSource.create());
            this.clip=clip;
            tick();
        }
        @Override public java.util.concurrent.CompletableFuture<net.minecraft.client.sounds.AudioStream> getAudioStream(net.minecraft.client.sounds.SoundBufferLibrary buffers,Identifier id,boolean loop) {
            if (clip==null) return super.getAudioStream(buffers,id,loop);
            return java.util.concurrent.CompletableFuture.supplyAsync(()->{
                try { return clip.open(); }
                catch (java.io.IOException error) {
                    var mc=Minecraft.getInstance();
                    mc.execute(()->{
                        if (mc.player!=null) mc.player.sendSystemMessage(dev.vibe.fabric.screen.VibeChat.prefix().append("Can't play "+clip.name()+": "+error.getMessage()+"."));
                    });
                    return dev.vibe.fabric.companion.VoiceClips.silence();
                }
            },net.minecraft.util.Util.ioPool());
        }
        @Override public void tick() {
            if (!module.active() || !follower.active || Minecraft.getInstance().level!=world) { stop(); return; }
            x=follower.x; y=follower.y+1.55*modelScale.getFloat(); z=follower.z;
            volume=GirlfriendModule.this.volume.getFloat()/100;
        }
    }

    public void clear(Minecraft mc) {
        if (voice!=null) mc.getSoundManager().stop(voice);
        if (model!=null) mc.getTextureManager().release(SKIN);
        if (rigged!=null) rigged.close();
        rigged=null; riggedName=null;
        model=null; voice=null; world=null;
        hitCooldown=0; wasEating=wasDead=false; previousHealth=-1;
        follower.clear();
    }

    private void skin(Minecraft mc) {
        int key=java.util.Objects.hash(hairColor.getArgb(),outfitColor.getArgb(),accentColor.getArgb(),eyeColor.getArgb(),outfit.getValue());
        if (model!=null && key==skinKey) return;
        var image=CompanionSkin.create(hairColor.getArgb(),outfitColor.getArgb(),accentColor.getArgb(),eyeColor.getArgb(),outfit.getValue());
        try (NativeImage pixels=new NativeImage(image.getWidth(),image.getHeight(),false)) {
            for (int y=0;y<image.getHeight();y++) for (int x=0;x<image.getWidth();x++) pixels.setPixel(x,y,image.getRGB(x,y));
            if (model!=null) mc.getTextureManager().release(SKIN);
            var texture=TextureResources.from2dImage(SKIN::toString,pixels,RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
            mc.getTextureManager().registerProvider(SKIN,new ExternalTextureProvider(texture));
        }
        model=new CompanionModel(outfit.getValue());
        skinKey=key;
    }

    public void submit(LevelSubmitContext context) {
        var mc=Minecraft.getInstance();
        if (!module.active() || !follower.active || mc.level!=world || mc.player==null) return;
        boolean file=rigged!=null && rigged.ready();
        // Nothing for the moment it takes to load, and the drawn companion if that fails.
        if (rigged!=null && !file && !rigged.failed()) return;
        if (!file) skin(mc);
        float partial=context.levelState().cameraRenderState.cameraEntityPartialTicks;
        var f=follower;
        var at=new Vec3(f.previousX,f.previousY,f.previousZ).lerp(new Vec3(f.x,f.y,f.z),partial)
                .subtract(mc.gameRenderer.mainCamera().position());
        float yaw=Mth.rotLerp(partial,f.previousYaw,f.yaw);
        float head=Mth.rotLerp(partial,f.previousHeadYaw,f.headYaw);
        float amount=Mth.lerp(partial,f.previousWalkAmount,f.walkAmount);
        if (file) {
            var pose=context.poseStack();
            pose.pushPose();
            try {
                pose.translate(at.x,at.y,at.z);
                pose.rotateDegrees(Axis.YP,turned ? 180-yaw : -yaw);
                var around=net.minecraft.core.BlockPos.containing(f.x,f.y+1.2*modelScale.getDouble(),f.z);
                rigged.submit(pose,context.submitNodeCollector(),f,partial,-Mth.wrapDegrees(head-yaw),Mth.lerp(partial,f.previousPitch,f.pitch),
                        1.8f*modelScale.getFloat(),new dev.vibe.fabric.companion.Proportions(neckLength.getFloat(),headSize.getFloat(),bodyWeight.getFloat(),
                                bellySize.getFloat(),shoulderWidth.getFloat(),armLength.getFloat(),legLength.getFloat()),net.minecraft.util.LightCoordsUtil.getLightCoords(mc.level,around),
                        net.minecraft.client.renderer.texture.OverlayTexture.pack(0,hitCooldown>0?3:10));
            } finally { pose.popPose(); }
            return;
        }
        var root=model.animate(f.limbSwing-amount*(1-partial),amount,mc.player.tickCount+partial,
                Mth.wrapDegrees(head-yaw),Mth.lerp(partial,f.previousPitch,f.pitch),voice!=null && mc.getSoundManager().isActive(voice));
        int overlay=net.minecraft.client.renderer.texture.OverlayTexture.pack(0,hitCooldown>0?3:10);
        var pose=context.poseStack();
        pose.pushPose();
        try {
            pose.translate(at.x,at.y,at.z);
            pose.rotateDegrees(Axis.YP,180-yaw);
            float scale=modelScale.getFloat();
            pose.scale(-scale,-scale,scale);
            pose.translate(0,-1.5078125f,0);
            context.submitNodeCollector().submitCustomGeometry(pose,RenderTypes.entityCutout(SKIN,false),(matrix,vertices)->{
                var local=new com.mojang.blaze3d.vertex.PoseStack();
                local.mulPose(matrix.pose());
                root.render(local,vertices,LightCoordsUtil.pack(15,15),overlay);
            });
        } finally { pose.popPose(); }
    }
}
