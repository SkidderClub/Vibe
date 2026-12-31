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
import net.minecraft.world.entity.LivingEntity;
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
    public final NumberSetting followSpeed=addSetting(new NumberSetting("Follow Speed",1,.6,1.6,.05));
    public final NumberSetting modelScale=addSetting(new NumberSetting("Model Scale",.95,.8,1.1,.05));
    static final String BUILT_IN="Vibe", CEDRIC="Cedric";
    /** Cedric and Vibe come with the client, the others are rigged GLB files from config/vibe/girlfriend that stay on this computer. All chosen ones follow at once. */
    public final MultiSelectSetting look=addSetting(new MultiSelectSetting("Model",files(),java.util.List.of(CEDRIC)));
    private final java.util.function.BooleanSupplier cedric=()->look.isSelected(CEDRIC);
    public final BooleanSetting fights=addSetting(new BooleanSetting("Help In Fights",true,cedric));
    private static final String NEVER="Never", SOMETIMES="Sometimes";
    public final ModeSetting mount=addSetting(new ModeSetting("Ride",SOMETIMES,cedric,NEVER,SOMETIMES,PocketPetsModule.CARL,PocketPetsModule.ANTON));
    public final BooleanSetting chinaHat=addSetting(new BooleanSetting("China Hat",false,cedric));
    private final java.util.function.BooleanSupplier builtIn=()->look.isSelected(BUILT_IN);
    public final ModeSetting outfit=addSetting(new ModeSetting("Outfit","Goth",builtIn,"Goth","Chic","Casual"));
    public final ColorSetting hairColor=addSetting(new ColorSetting("Hair Color",0xFF684332,builtIn));
    public final ColorSetting outfitColor=addSetting(new ColorSetting("Outfit Color",0xFF507C79,builtIn));
    public final ColorSetting accentColor=addSetting(new ColorSetting("Accent Color",0xFFD9C5DF,builtIn));
    public final ColorSetting eyeColor=addSetting(new ColorSetting("Eye Color",0xFF5F9C91,builtIn));
    private final java.util.function.BooleanSupplier ownFile=()->look.getValue().stream().anyMatch(name->!name.equals(BUILT_IN));
    private static final String FRONT="N an o", BACK="joxo.cc";
    public final ColorSetting shirtColor=addSetting(new ColorSetting("Shirt Color",0xFFFFFFFF,ownFile));
    public final StringSetting shirtFront=addSetting(new StringSetting("Front Text",FRONT,80,ownFile));
    public final StringSetting shirtBack=addSetting(new StringSetting("Back Text",BACK,80,ownFile));
    private final java.util.function.BooleanSupplier printed=()->ownFile.getAsBoolean() && !(shirtFront.getValue()+shirtBack.getValue()).isBlank();
    public final ColorSetting textColor=addSetting(new ColorSetting("Text Color",0xFF101010,printed));
    public final NumberSetting textSize=addSetting(new NumberSetting("Text Size",1,.4,3,.05,printed));
    public final ModeSetting textFont=addSetting(new ModeSetting("Text Font","Comic Sans",printed,dev.vibe.fabric.companion.Merch.FONTS));
    public final NumberSetting neckLength=proportion("Neck Length",.4,3);
    public final NumberSetting headSize=proportion("Head Size",.5,2);
    public final NumberSetting bodyWeight=proportion("Body Weight",.6,2);
    public final NumberSetting bellySize=proportion("Belly Size",.8,2);
    public final NumberSetting shoulderWidth=proportion("Shoulder Width",.7,1.5);
    public final NumberSetting armLength=proportion("Arm Length",.5,2);
    public final NumberSetting legLength=proportion("Leg Length",.5,2);
    private NumberSetting proportion(String name,double low,double high) {
        return addSetting(new NumberSetting(name,1,low,high,.05,ownFile));
    }
    public final BooleanSetting resetProportions=button("Reset Proportions",ownFile,()->{
        for (var setting:java.util.List.of(neckLength,headSize,bodyWeight,bellySize,shoulderWidth,armLength,legLength)) setting.setValue(1.0);
        dev.vibe.fabric.VibeFabric.saveSettings();
    });
    public final BooleanSetting modelFolder=button("Open Model Folder",()->true,()->dev.vibe.fabric.VibeFabric.openFolder(folder()));
    public final BooleanSetting voiceFolder=button("Open Voice Folder",ownFile,()->dev.vibe.fabric.VibeFabric.openFolder(voiceFolder()));
    /** Switches itself off again. */
    private BooleanSetting button(String name,java.util.function.BooleanSupplier visible,Runnable action) {
        var setting=addSetting(new BooleanSetting(name,false,visible));
        return setting.onEnable(()->{ setting.setEnabled(false); action.run(); });
    }
    public final Modules.Module module = Modules.toggle("Girlfriend","Meme",
            "Companions that follow you, talk, and with Cedric also ride and fight",false,options.toArray(Modules.Option[]::new));
    private static final Identifier SKIN = Identifier.fromNamespaceAndPath("vibe","companion/girlfriend");
    /** Where each one walks: blocks to the right of the player and behind the follow distance. */
    private static final double[][] FORMATION={{.4,0},{-1,.3},{1.7,.8},{-.3,1.4}};
    private final java.util.Random random = new java.util.Random();
    /** Everyone who follows, by the name under Model. */
    private final java.util.Map<String,Companion> companions=new java.util.LinkedHashMap<>();
    private CompanionModel model;
    private Object world;
    private int skinKey, age;
    private boolean wasDead, wasEating;
    private float previousHealth = -1;
    private double fallen;
    private String withoutShirt;
    private long quietUntil;
    /** Who the player hit last, and until which tick that counts. */
    private LivingEntity foe;
    private int foeUntil;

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

    /** Lines for one model: those for hits, with a folder in it for every other situation. */
    java.nio.file.Path voiceFolder() {
        String name=look.isSelected(CEDRIC) ? CEDRIC : look.getValue().stream().filter(other->!other.equals(BUILT_IN)).findFirst().orElse(CEDRIC);
        var folder=folder().resolve(name);
        try { for (String situation:dev.vibe.fabric.companion.VoiceClips.SITUATIONS) java.nio.file.Files.createDirectories(folder.resolve(situation)); }
        catch (java.io.IOException ignored) { }
        return folder;
    }

    /** Finds files that were added while the game runs. */
    public void refresh() {
        var names=files();
        if (!names.equals(look.getOptions())) look.replaceOptions(names);
    }

    /** Whether Cedric sits on this pet at the moment. */
    boolean rides(String pet) { return companions.values().stream().anyMatch(companion->pet.equals(companion.mounted)); }
    java.util.List<CompanionFollower> followers() { return module.active() ? companions.values().stream().map(companion->companion.follower).toList() : java.util.List.of(); }

    // For the game test.
    boolean turned;
    Companion get(String name) { return companions.get(name); }
    boolean shown() { return companions.values().stream().anyMatch(companion->companion.rigged!=null && companion.rigged.ready()); }
    Vec3 position() { return companions.values().iterator().next().follower.position(); }
    void greet() { companions.values().iterator().next().rigged.wave(); }
    void push() { var companion=companions.values().iterator().next(); companion.rigged.hurt(); companion.follower.impact(.1,.35,.1); }
    dev.vibe.fabric.companion.VoiceClips.Clip line() { return companions.values().iterator().next().line(dev.vibe.fabric.companion.VoiceClips.HIT); }
    boolean speaking() { return anyoneSpeaking(); }

    private boolean anyoneSpeaking() { return companions.values().stream().anyMatch(Companion::speaking); }

    /** One of them, with its own way of walking and its own voice. */
    final class Companion {
        final String name;
        final CompanionFollower follower=new CompanionFollower();
        /** Null for Vibe, who is drawn from boxes. */
        final RiggedCompanion rigged;
        private final dev.vibe.fabric.companion.VoiceClips clips=new dev.vibe.fabric.companion.VoiceClips();
        private Voice voice;
        private long voiceStarted;
        /** The pet it sits on, or null. */
        private String mounted;
        private int until, nextRide=600+random.nextInt(2400), nextPunch, hitAt=-1, seen;
        private boolean fighting;

        Companion(String name) {
            this.name=name;
            rigged=name.equals(BUILT_IN) ? null : name.equals(CEDRIC) ? RiggedCompanion.bundled("cedric") : new RiggedCompanion(folder().resolve(name+".glb"));
        }

        java.nio.file.Path voiceFolder() { return folder().resolve(name); }

        void tick(Minecraft mc,int slot,java.util.List<CompanionFollower> group) {
            var p=mc.player;
            boolean fight=fights.isEnabled() && rigged!=null && rigged.fights() && foe!=null && follower.active
                    && follower.position().distanceTo(foe.position())<20 && !follower.stranded();
            if (fight && !fighting) {
                if (mounted==null && mount.is(SOMETIMES) && random.nextInt(3)==0) ride(mc,PocketPetsModule.CARL,400);
                if (random.nextFloat()<.6f) say("fight");
                nextPunch=p.tickCount+8;
            }
            fighting=fight;
            double[] place=FORMATION[Math.min(slot,FORMATION.length-1)];
            int before=follower.teleports;
            follower.tick(mc.level,p,followDistance.getDouble()+place[1],place[0],followSpeed.getDouble(),.56,1.8*modelScale.getDouble(),group,fight ? foe : null);
            if (follower.teleports!=before && random.nextInt(3)==0) say("left");
            if (rigged!=null) {
                if (fight) fight(mc);
                mount(mc);
                rigged(mc);
            }
        }

        /** Only looks like a fight. Nothing of it reaches the server or the opponent. */
        private void fight(Minecraft mc) {
            int now=mc.player.tickCount;
            double flat=Math.hypot(follower.x-foe.getX(),follower.z-foe.getZ())-foe.getBbWidth()/2;
            if (hitAt>=0 && now>=hitAt) {
                hitAt=-1;
                double y=foe.getY()+foe.getBbHeight()*.65;
                mc.level.playLocalSound(foe.getX(),y,foe.getZ(),net.minecraft.sounds.SoundEvents.PLAYER_ATTACK_WEAK,SoundSource.PLAYERS,volume.getFloat()/200,1,false);
                for (int i=0;i<4;i++) mc.level.addParticle(net.minecraft.core.particles.ParticleTypes.CRIT,foe.getX(),y,foe.getZ(),random.nextGaussian()*.25,random.nextDouble()*.2,random.nextGaussian()*.25);
            }
            if (now<nextPunch || flat>1.7 || Math.abs(follower.y-foe.getY())>1.8 || mc.player.isDeadOrDying()) return;
            rigged.punch();
            hitAt=now+4;
            nextPunch=now+11+random.nextInt(8);
            if (random.nextInt(8)==0) say("punch");
        }

        private void mount(Minecraft mc) {
            if (!name.equals(CEDRIC)) return;
            int now=++seen;
            String wanted=mount.is(NEVER) ? null : mount.is(SOMETIMES) ? mounted!=null && (now<until || fighting) ? mounted : null : mount.getValue();
            if (mount.is(SOMETIMES) && mounted==null && now>=nextRide && !fighting) {
                ride(mc,random.nextBoolean() ? PocketPetsModule.CARL : PocketPetsModule.ANTON,900+random.nextInt(900));
                return;
            }
            if (!java.util.Objects.equals(wanted,mounted)) {
                if (wanted==null) dismount(mc);
                else ride(mc,wanted,0);
            }
        }

        void ride(Minecraft mc,String pet,int ticks) {
            if (rigged==null || !rigged.ready() || !follower.active) return;
            if (mounted!=null) dismount(mc);
            mounted=pet;
            until=seen+ticks;
            poof(mc);
            if (random.nextBoolean()) say("ride");
        }

        private void dismount(Minecraft mc) {
            dev.vibe.fabric.VibeFabric.MODULES.pets.put(mounted,follower);
            mounted=null;
            nextRide=seen+2400+random.nextInt(4800);
            poof(mc);
        }

        private void poof(Minecraft mc) {
            for (int i=0;i<10;i++) mc.level.addParticle(net.minecraft.core.particles.ParticleTypes.POOF,follower.x+random.nextGaussian()*.3,follower.y+random.nextDouble()*.7,follower.z+random.nextGaussian()*.3,0,.02,0);
        }

        private void rigged(Minecraft mc) {
            rigged.tick(follower,voice!=null && mc.getSoundManager().isActive(voice),mounted!=null);
            var merch=new dev.vibe.fabric.companion.Merch(shirtColor.getArgb()|0xFF000000,shirtFront.getValue(),shirtBack.getValue(),textColor.getArgb()|0xFF000000,textSize.getFloat(),textFont.getValue());
            rigged.merch(merch);
            boolean changed=!shirtFront.getValue().equals(FRONT) || !shirtBack.getValue().equals(BACK) || (merch.shirt()|0xFF000000)!=-1;
            if (rigged.ready() && changed && !merch.plain() && !rigged.model().hasShirt() && !name.equals(withoutShirt)) {
                withoutShirt=name;
                mc.player.sendSystemMessage(dev.vibe.fabric.screen.VibeChat.prefix().append(name+".glb has no material with shirt in its name, so its shirt can't be changed."));
            }
            String problem=rigged.problem();
            if (problem!=null) mc.player.sendSystemMessage(dev.vibe.fabric.screen.VibeChat.prefix().append("Can't show "+name+".glb: "+problem+"."));
        }

        void struck(Minecraft mc) {
            if (rigged!=null) {
                rigged.hurt();
                line(dev.vibe.fabric.companion.VoiceClips.HIT);
            }
            if (mounted!=null) PocketPetsModule.cry(mounted,follower);
        }

        /** Vibe has her own voice for a few situations. Everyone else only uses lines of their own. */
        boolean say(String situation) {
            if (rigged!=null) return line(situation)!=null;
            String event=switch (situation) {
                case "death" -> "dying";
                case "low" -> "hurt";
                case "eat" -> "eating_other";
                case "vegan" -> "eating_vegan";
                case "bed" -> "breaking_bed";
                case "break" -> "breaking_other";
                case "attacking" -> "attacking";
                default -> null;
            };
            return event!=null && play(event,null);
        }

        /** Says one of Cedric's lines or one from the folder of the model. Returns it for the game test. */
        dev.vibe.fabric.companion.VoiceClips.Clip line(String situation) {
            if (anyoneSpeaking()) return null;
            var clip=clips.next(voiceFolder(),name.equals(CEDRIC),situation.equals("vegan") ? "eat" : situation);
            return clip!=null && play("clip",clip) ? clip : null;
        }

        boolean speaking() {
            return voice!=null && (System.currentTimeMillis()-voiceStarted<500 || Minecraft.getInstance().getSoundManager().isActive(voice));
        }

        private boolean play(String event,dev.vibe.fabric.companion.VoiceClips.Clip clip) {
            if (!module.active() || !follower.active || volume.getInt()==0 || anyoneSpeaking()) return false;
            voice=new Voice(this,event,clip);
            voiceStarted=System.currentTimeMillis();
            Minecraft.getInstance().getSoundManager().play(voice);
            return true;
        }

        void close(Minecraft mc) {
            if (voice!=null) mc.getSoundManager().stop(voice);
            if (rigged!=null) rigged.close();
            voice=null;
            follower.clear();
        }
    }

    public void tick(Minecraft mc) {
        var p = mc.player;
        if (world != mc.level || !module.active() || p == null) {
            if (world != null) clear(mc);
            if (!module.active() || p == null || mc.level == null) return;
            world = mc.level;
        }
        if (p.tickCount%40==0) refresh();
        companions.entrySet().removeIf(entry->{
            if (look.isSelected(entry.getKey())) return false;
            entry.getValue().close(mc);
            return true;
        });
        for (String name:look.getOptions()) if (look.isSelected(name)) companions.computeIfAbsent(name,Companion::new);
        opponent(mc);
        if (p.isAlive()) {
            var group=new java.util.ArrayList<>(followers());
            if (dev.vibe.fabric.VibeFabric.MODULES.pets.module.active())
                dev.vibe.fabric.VibeFabric.MODULES.pets.active().values().forEach(pet->group.add(pet.follower));
            int slot=0;
            for (var companion:companions.values()) companion.tick(mc,slot++,group);
        }
        events(mc);
    }

    private void events(Minecraft mc) {
        var p=mc.player;
        boolean dead = !p.isAlive();
        if (dead && !wasDead) say("death",1);
        if (!dead && wasDead) say("respawn",.8f);
        wasDead = dead;
        if (++age==80) say("join",.5f);
        float health=p.getHealth();
        if (!dead && health<previousHealth) {
            if (health<p.getMaxHealth()*.5f) say("low",.5f);
            else if (fallen>3.5) say("fall",.6f);
        }
        if (p.onGround() || p.isInWater()) fallen=0;
        else fallen=Math.max(fallen,p.fallDistance);
        previousHealth=health;
        var stack=p.getUseItem();
        boolean eating=p.isUsingItem() && stack.getUseAnimation()==ItemUseAnimation.EAT;
        if (eating && !wasEating) {
            var food=stack.getItem();
            boolean vegan=food==Items.CARROT || food==Items.POTATO || food==Items.BAKED_POTATO
                    || food==Items.APPLE || food==Items.GOLDEN_APPLE || food==Items.MELON_SLICE;
            say(vegan?"vegan":"eat",1);
        }
        wasEating=eating;
    }

    /** One of them says something about it. Cedric leaves a pause between two lines, except when somebody dies. */
    private void say(String situation,float chance) {
        if (random.nextFloat()>=chance) return;
        var all=new java.util.ArrayList<>(companions.values());
        java.util.Collections.shuffle(all,random);
        long now=System.currentTimeMillis();
        for (var companion:all) {
            boolean pause=companion.rigged!=null && now<quietUntil && !situation.equals("death") && !situation.equals("kill");
            if (pause || !companion.say(situation)) continue;
            quietUntil=now+9000;
            return;
        }
    }

    public void broken(boolean bed) {
        if (bed) say("bed",1);
        else say("break",random.nextInt(3)==0 ? .3f : 0);
    }

    /** Called after every attack of the player, also those of Kill Aura and Left Clicker. */
    public void onAttack(Minecraft mc,net.minecraft.world.entity.Entity target) {
        if (!module.active() || mc.level!=world) return;
        if (random.nextInt(100)==0 && companions.containsKey(BUILT_IN)) companions.get(BUILT_IN).say("attacking");
        if (!(target instanceof net.minecraft.world.entity.player.Player other) || other==mc.player) return;
        foe=other;
        foeUntil=mc.player.tickCount+120;
    }

    private void opponent(Minecraft mc) {
        if (foe==null) return;
        if (foe.isDeadOrDying()) { say("kill",.9f); foe=null; }
        else if (foe.isRemoved() || foe.level()!=mc.level || mc.player.isDeadOrDying()) foe=null;
        else if (mc.player.tickCount>foeUntil || foe.distanceTo(mc.player)>16) {
            if (foe.distanceTo(mc.player)>8) say("escape",.7f);
            foe=null;
        }
    }

    /** A swing at one of the companions or pets. False if there is none in reach or something is in front. */
    public boolean hit(Minecraft mc) {
        var p=mc.player;
        if (p==null || !p.isAlive() || mc.level==null || mc.gui.screen()!=null || mc.getCameraEntity()!=p) return false;
        // Real opponents come first, even if a companion runs in between.
        if (mc.hitResult instanceof EntityHitResult) return false;
        Vec3 eyes=p.getEyePosition();
        Vec3 end=eyes.add(p.getLookAngle().scale(p.isCreative()?6:3));
        var nearest=new Object() { double distance=mc.hitResult!=null && mc.hitResult.getType()!=HitResult.Type.MISS ? mc.hitResult.getLocation().distanceToSqr(eyes) : Double.POSITIVE_INFINITY; CompanionFollower follower; Runnable struck; };
        java.util.function.BiConsumer<CompanionFollower,Runnable> add=(follower,struck)->{
            if (!follower.active) return;
            var point=follower.bounds().inflate(.1).clip(eyes,end);
            if (point.isEmpty() || point.get().distanceToSqr(eyes)>=nearest.distance) return;
            nearest.distance=point.get().distanceToSqr(eyes);
            nearest.follower=follower;
            nearest.struck=struck;
        };
        if (module.active() && mc.level==world && foe==null) for (var companion:companions.values()) add.accept(companion.follower,()->companion.struck(mc));
        if (foe==null) dev.vibe.fabric.VibeFabric.MODULES.pets.targets((follower,struck)->add.accept(follower,()->{
            struck.run();
            say("pet",.35f);
        }));
        if (nearest.follower==null) return false;
        p.swing(InteractionHand.MAIN_HAND,net.minecraft.world.item.component.SwingAnimation.DEFAULT,true);
        if (nearest.follower.hurt>0) return true;
        nearest.follower.struckBy(p);
        nearest.struck.run();
        return true;
    }

    private final class Voice extends AbstractTickableSoundInstance {
        private final Companion from;
        private final dev.vibe.fabric.companion.VoiceClips.Clip clip;
        Voice(Companion from,String event,dev.vibe.fabric.companion.VoiceClips.Clip clip) {
            super(SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath("vibe","girlfriend."+event)),
                    SoundSource.PLAYERS,RandomSource.create());
            this.from=from;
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
            var follower=from.follower;
            if (!module.active() || !follower.active || Minecraft.getInstance().level!=world) { stop(); return; }
            x=follower.x; y=follower.y+1.55*modelScale.getFloat(); z=follower.z;
            volume=GirlfriendModule.this.volume.getFloat()/100;
        }
    }

    public void clear(Minecraft mc) {
        companions.values().forEach(companion->companion.close(mc));
        companions.clear();
        if (model!=null) mc.getTextureManager().release(SKIN);
        model=null; world=null; foe=null;
        wasEating=wasDead=false; previousHealth=-1; fallen=0; quietUntil=0; age=0;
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
        if (!module.active() || mc.level!=world || mc.player==null) return;
        for (var companion:companions.values()) if (companion.follower.active) submit(context,mc,companion);
    }

    private void submit(LevelSubmitContext context,Minecraft mc,Companion companion) {
        var rigged=companion.rigged;
        boolean file=rigged!=null && rigged.ready();
        // Nothing for the moment it takes to load, and the drawn companion if that fails.
        if (rigged!=null && !file && !rigged.failed()) return;
        if (!file) skin(mc);
        float partial=context.levelState().cameraRenderState.cameraEntityPartialTicks;
        var f=companion.follower;
        var at=new Vec3(f.previousX,f.previousY,f.previousZ).lerp(new Vec3(f.x,f.y,f.z),partial)
                .subtract(mc.gameRenderer.mainCamera().position());
        float yaw=Mth.rotLerp(partial,f.previousYaw,f.yaw);
        float head=Mth.rotLerp(partial,f.previousHeadYaw,f.headYaw);
        float amount=Mth.lerp(partial,f.previousWalkAmount,f.walkAmount);
        if (file) {
            float size=1.8f*modelScale.getFloat();
            if (companion.mounted!=null) {
                var pets=dev.vibe.fabric.VibeFabric.MODULES.pets;
                pets.submitAnimal(context,mc,companion.mounted,f,false,false);
                // The rider sinks in a little and is thrown up with every step.
                at=at.add(0,pets.height(companion.mounted)*.86-.445*size+Math.abs(Math.sin(f.limbSwing*.6662f))*amount*.05,0);
            }
            var pose=context.poseStack();
            pose.pushPose();
            try {
                pose.translate(at.x,at.y,at.z);
                pose.rotateDegrees(Axis.YP,turned ? 180-yaw : -yaw);
                var around=net.minecraft.core.BlockPos.containing(f.x,f.y+1.2*modelScale.getDouble(),f.z);
                rigged.submit(pose,context.submitNodeCollector(),f,partial,-Mth.wrapDegrees(head-yaw),Mth.lerp(partial,f.previousPitch,f.pitch),
                        size,new dev.vibe.fabric.companion.Proportions(neckLength.getFloat(),headSize.getFloat(),bodyWeight.getFloat(),
                                bellySize.getFloat(),shoulderWidth.getFloat(),armLength.getFloat(),legLength.getFloat()),net.minecraft.util.LightCoordsUtil.getLightCoords(mc.level,around),
                        net.minecraft.client.renderer.texture.OverlayTexture.pack(0,f.hurt>0?3:10));
            } finally { pose.popPose(); }
            if (chinaHat.isEnabled() && companion.name.equals(CEDRIC)) hat(context,mc,rigged.model(),at,turned ? 180-yaw : -yaw,size);
            return;
        }
        var root=model.animate(f.limbSwing-amount*(1-partial),amount,mc.player.tickCount+partial,
                Mth.wrapDegrees(head-yaw),Mth.lerp(partial,f.previousPitch,f.pitch),companion.voice!=null && mc.getSoundManager().isActive(companion.voice));
        int overlay=net.minecraft.client.renderer.texture.OverlayTexture.pack(0,f.hurt>0?3:10);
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

    private static void hat(LevelSubmitContext context,Minecraft mc,dev.vibe.fabric.companion.RiggedModel model,Vec3 feet,float turn,float size) {
        var point=new org.joml.Vector3f();
        var up=new org.joml.Vector3f();
        var front=new org.joml.Vector3f();
        if (!model.crown(point,up,front)) return;
        float angle=(float)Math.toRadians(turn);
        point.sub(0,model.floor,0).mul(size/model.height).rotateY(angle);
        up.rotateY(angle);
        front.rotateY(angle);
        var rim=mc.gameRenderer.mainCamera().position().add(feet).add(point.x,point.y,point.z).subtract(new Vec3(up).scale(.05));
        dev.vibe.fabric.VibeFabric.DECORATIONS.hat(context,rim,new Vec3(up),new Vec3(front),.9375*size/1.8);
    }
}
