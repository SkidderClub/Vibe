package dev.vibe.fabric.module;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.companion.PathTerrain;
import dev.vibe.fabric.companion.WalkPathfinder;
import dev.vibe.fabric.pit.*;
import dev.vibe.fabric.rotation.MoveFix;
import dev.vibe.setting.*;
import java.util.*;
import java.util.function.LongSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

public final class RewoundPitModule {
    private static final String OWNER="Rewound Pit";
    private final List<Modules.Option> options=new ArrayList<>();
    private <T extends Setting<?>> T addSetting(T setting){options.add(Modules.Option.legacy(setting));return setting;}
    private Minecraft mc;
    private boolean running;
    private long nextClick;
    private List<BlockPos> path=List.of();
    private int waypoint;

    public static final String UPGRADE="Auto Upgrade",PRESTIGE="Auto Prestige";
    public final BooleanSetting onlyInPit = addSetting(new BooleanSetting("Only in Pit", true));
    public final MultiSelectSetting modes=addSetting(new MultiSelectSetting("Modes",Arrays.asList(UPGRADE,PRESTIGE),Arrays.asList(UPGRADE,PRESTIGE)));
    public final BooleanSetting filterMessages=addSetting(new BooleanSetting("Filter Messages",true));
    public final BooleanSetting alwaysUseTargetArea=addSetting(new BooleanSetting("Always Use TargetArea",true));
    public final BooleanSetting autoUnstuck=addSetting(new BooleanSetting("Auto Unstuck",true));
    public final NumberSetting unstuckSeconds=addSetting(new NumberSetting("Unstuck Delay (s)",60,10,600,5,autoUnstuck::isEnabled));
    public final NumberSetting clickDelay=addSetting(new NumberSetting("Menu Delay (ms)",200,125,1000,25));
    public final ModeSetting perk1=perkSetting(1,PitPerk.GOLDEN_HEADS),perk2=perkSetting(2,PitPerk.STRENGTH),
            perk3=perkSetting(3,PitPerk.DIAMOND),perk4=perkSetting(4,PitPerk.SAFETY);
    private ModeSetting perkSetting(int slot,PitPerk value){return addSetting(new ModeSetting("Perk Slot "+slot,value.label,()->modes.isSelected(UPGRADE),PitPerk.options()));}
    private enum Phase { IDLE,WALKING,OPENING,PERMANENT,CHOOSE,EQUIP,CONFIRM,RESET }
    private Phase phase=Phase.IDLE;
    private boolean prestigeJob,extraSlot;
    private final boolean[] known=new boolean[4];
    private final PitPerk[] equipped=new PitPerk[4];
    private final LongSupplier clock;
    private ClientLevel world;
    private LocalPlayer player;
    private boolean inPit;
    private Villager npc;
    private ChestMenu ownedMenu;
    private PitStatus stats=PitStatus.EMPTY,previous=PitStatus.EMPTY;
    private long lastFight,nextSpawn,nextJob,phaseSince,started,nextInteract;
    private int pending=-1,interactions;
    private PitPerk buying;
    private double budget;
    private String status="Idle";
    private String reported="";
    private long nextReport;

    public final Modules.Module module=new Modules.Module(OWNER,"Meme","Buy configured perks and prestige at spawn",Modules.Option.toggle("Enabled",false),List.copyOf(options));
    private boolean isEnabled(){return module.active();}
    public RewoundPitModule(){this(System::currentTimeMillis);}
    RewoundPitModule(LongSupplier clock){this.clock=clock;}
    public void tick(Minecraft client) {
        mc=client;
        if(running!=isEnabled()){
            running=isEnabled();
            if(running)onEnable();else onDisable();
        }
        if(!running)return;
        update();
    }
    private void onEnable(){lastFight=clock.getAsLong();nextSpawn=nextJob=0;reported="";nextReport=lastFight+2000;resetKnowledge();}
    private void onDisable(){finish(true,0);resetKnowledge();world=null;player=null;stats=previous=PitStatus.EMPTY;status="Idle";}
    private void resetKnowledge(){Arrays.fill(known,false);Arrays.fill(equipped,null);extraSlot=false;}
    private boolean spawn(double x,double y,double z){return !VibeFabric.MODULES.targets.inConfiguredTargetArea(x,y,z);}
    public boolean atSpawn(){return mc!=null&&mc.player!=null&&spawn(mc.player.getX(),mc.player.getY(),mc.player.getZ());}
    private boolean allowed(BlockPos p){return spawn(p.getX()+.5,p.getY()+.05,p.getZ()+.5);}
    private boolean operatesHere() {
        return mc!=null && mc.player!=null && mc.level!=null && isEnabled() && (!onlyInPit.isEnabled() || (inPit && world == mc.level && player == mc.player));
    }
    public boolean busy(){return operatesHere()&&phase!=Phase.IDLE&&stats.active&&world==mc.level&&player==mc.player&&mc.player!=null&&!mc.player.isDeadOrDying()&&atSpawn();}
    public static boolean reservesActions(){RewoundPitModule pit=VibeFabric.MODULES.rewoundPit;return pit!=null&&pit.busy();}
    public static boolean forcesTargetArea(){RewoundPitModule pit=VibeFabric.MODULES.rewoundPit;return pit!=null&&pit.alwaysUseTargetArea.isEnabled()&&pit.operatesHere();}
    public String getStatus(){return status;}
    public PitStatus getPitStatus(){return stats;}
    public void fought(Entity entity){if(operatesHere()&&entity instanceof Player&&entity!=mc.player)lastFight=clock.getAsLong();}
    public boolean filterMessage(String text) {
        return isEnabled() && filterMessages.isEnabled() && PitMenus.noisyMessage(text) && inPit && mc!=null && world==mc.level;
    }

    private void update(){
        try{tickAutomation();}finally{
            if(operatesHere()&&mc.player!=null&&clock.getAsLong()>=nextReport&&!status.equals(reported)
                    &&(status.startsWith("Waiting")||status.startsWith("Looking")||status.equals("In combat area"))){
                reported=status;nextReport=clock.getAsLong()+10000;
                say("Rewound Pit: "+status+(status.equals("In combat area")?". Spawn is outside the configured combat area (inversion applies).":" (level "+stats.level+", gold "+stats.gold+")."));
            }
        }
    }
    private void tickAutomation(){
        if(!isEnabled())return;
        long now=clock.getAsLong();
        MoveFix.clearForcedMovement(OWNER);
        if(world!=mc.level||player!=mc.player){finish(false,0);resetKnowledge();world=mc.level;player=mc.player;previous=PitStatus.EMPTY;lastFight=now;nextSpawn=0;}
        if(mc.level==null||mc.player==null||!mc.player.isAlive()||mc.player.isSpectator()||mc.player.isPassenger()||VibeFabric.CAMERA.flying()){
            finish(false,0);inPit=false;stats=PitStatus.EMPTY;status="Paused";return;
        }
        stats=PitStatus.read(mc);
        inPit=PitStatus.inPit(mc, stats);
        if (!operatesHere()) {
            finish(false,0);
            if (previous.active) resetKnowledge();
            stats=previous=PitStatus.EMPTY;
            lastFight=now;
            nextSpawn=nextJob=0;
            status="Outside Pit";
            return;
        }
        if(!stats.active){finish(false,0);status="Waiting for the Rewound Pit sidebar";return;}
        boolean reset=previous.active&&(stats.level<previous.level||stats.prestige>previous.prestige&&previous.prestige>=0);
        if(reset)resetKnowledge();previous=stats;
        if(mc.player.hurtTime>0)lastFight=now;
        if(!atSpawn()){
            finish(false,0);status="In combat area";
            if(autoUnstuck.isEnabled()&&mc.gui.screen()==null&&now-lastFight>=unstuckSeconds.getDouble()*1000&&now>=nextSpawn){
                mc.player.connection.sendCommand("spawn");lastFight=now;nextSpawn=now+(long)(unstuckSeconds.getDouble()*1000);status="Returning to spawn";
            }return;
        }
        // Time at spawn does not consume the next combat inactivity window.
        lastFight=now;
        if(phase==Phase.RESET&&reset){finish(true,1500);status="Prestige complete";say("Prestiged. Returning to normal walking.");return;}
        if(phase!=Phase.IDLE&&(!modes.isSelected(prestigeJob?PRESTIGE:UPGRADE)||!prestigeJob&&stats.level>=120))finish(true,0);
        if(phase==Phase.IDLE){
            if(mc.gui.screen()!=null||now<nextJob)return;
            budget=stats.gold;int choice=nextPerk();
            boolean prestige=stats.level==120&&modes.isSelected(PRESTIGE);
            if(!prestige&&(stats.level>=120||!modes.isSelected(UPGRADE)||choice<0)){status="Nothing to buy";return;}
            npc=findNpc(prestige);if(npc==null){nextJob=now+3000;status="Looking for the "+(prestige?"prestige":"upgrades")+" villager";return;}
            prestigeJob=prestige;pending=choice;started=now;interactions=0;change(Phase.WALKING);
        }
        if(!busy()){finish(false,1000);return;}
        if(now-started>45000||now-phaseSince>(phase==Phase.WALKING?30000:6000)){fail("Menu or route timed out",15000);return;}
        if(mc.gui.screen()!=null){
            if(!(mc.gui.screen() instanceof ContainerScreen)||!(mc.player.containerMenu instanceof ChestMenu)){finish(false,3000);return;}
            ChestMenu chest=(ChestMenu)mc.player.containerMenu;
            String title=PitMenus.title(chest);
            if(!expectedTitle(title)){finish(false,3000);return;}
            ownedMenu=chest;hold();
            if(now-phaseSince<clickDelay.getInt())return;
            menu(chest,title,now);return;
        }
        if(phase==Phase.RESET){hold();return;}
        // Server close/open packets can arrive on different ticks while changing menus.
        if(phase!=Phase.WALKING&&phase!=Phase.OPENING){hold();return;}
        if(npc==null||npc.isDeadOrDying()||npc.level()!=world||world.getEntity(npc.getId())!=npc){fail("Villager is no longer available",5000);return;}
        if(mc.player.distanceToSqr(npc)<=6.25&&mc.player.hasLineOfSight(npc)){
            hold();if(phase==Phase.WALKING)change(Phase.OPENING);status="Opening "+(prestigeJob?"prestige":"permanent upgrades");
        }else{
            if(phase==Phase.OPENING)change(Phase.WALKING);
            navigate();status="Walking to "+(prestigeJob?"prestige":"upgrades");
        }
    }
    private boolean expectedTitle(String title){return prestigeJob?title.equals("prestige")||title.equals("confirm prestige"):
            title.equals("permanent upgrades")||title.equals("permament upgrades")||title.equals("choose a perk");}
    private void hold(){MoveFix.setForcedMovement(OWNER,0,0,false);}

    private void navigate() {
        var terrain=new PathTerrain(world,player,this::allowed);
        if(path.isEmpty()||waypoint>=path.size()||player.tickCount%10==0) {
            BlockPos start=terrain.grounded(player.blockPosition());
            BlockPos end=terrain.interactionGoal(npc);
            if(start==null||end==null){hold();return;}
            path=WalkPathfinder.find(terrain,start,end,64,4096);
            waypoint=0;
        }
        while(waypoint<path.size()){
            var pos=path.get(waypoint);
            double dx=pos.getX()+.5-player.getX(),dz=pos.getZ()+.5-player.getZ();
            if(dx*dx+dz*dz<.12&&Math.abs(player.getY()-terrain.standingY(pos))<.6){waypoint++;continue;}
            if(!terrain.canStand(pos)){path=List.of();break;}
            float yaw=(float)Math.toDegrees(Math.atan2(dz,dx))-90;
            if(MoveFix.request(player,OWNER,60,yaw,player.getXRot()))
                MoveFix.setForcedMovement(OWNER,1,0,terrain.standingY(pos)>player.getY()+.4||player.horizontalCollision);
            return;
        }
        hold();
    }

    public void interact(){
        if(!running||!busy()||npc==null||phase!=Phase.OPENING||mc.gui.screen()!=null||player.isUsingItem()||mc.gameMode==null)return;
        Vec3 eyes=player.getEyePosition();
        Vec3 d=npc.position().add(0,npc.getBbHeight()*.65,0).subtract(eyes);
        var current=MoveFix.angles(player);
        float yaw=(float)Math.toDegrees(Math.atan2(d.z,d.x))-90;
        float pitch=(float)-Math.toDegrees(Math.atan2(d.y,d.horizontalDistance()));
        float y=current.yaw()+Math.clamp(net.minecraft.util.Mth.wrapDegrees(yaw-current.yaw()),-35f,35f);
        float p=current.pitch()+Math.clamp(pitch-current.pitch(),-35f,35f);
        if(!MoveFix.request(player,OWNER,60,y,p)||clock.getAsLong()<nextInteract||interactions>=3)return;
        if(!player.hasLineOfSight(npc)||player.distanceToSqr(npc)>6.25)return;
        var hit=npc.getBoundingBox().inflate(.1).clip(eyes,eyes.add(Vec3.directionFromRotation(current.pitch(),current.yaw()).scale(3)));
        if(hit.isEmpty())return;
        mc.gameMode.interact(player,npc,new EntityHitResult(npc,hit.get()),InteractionHand.MAIN_HAND);
        interactions++;
        nextInteract=clock.getAsLong()+1500;
    }

    private boolean click(ChestMenu chest,int slot) {
        long now=clock.getAsLong();
        if(mc.gameMode==null||player.containerMenu!=chest||now<nextClick||slot<0||slot>=chest.getRowCount()*9||!chest.getCarried().isEmpty())return false;
        mc.gameMode.handleContainerInput(chest.containerId,slot,0,ContainerInput.PICKUP,player);
        nextClick=now+clickDelay.getInt();
        return true;
    }
    private void say(String text){dev.vibe.fabric.command.FabricCommands.say(text);}

    private int nextPerk(){
        ModeSetting[] choices={perk1,perk2,perk3,perk4};
        for(int i=0;i<4;i++){
            PitPerk perk=PitPerk.named(choices[i].getValue());
            if(perk==null||!perk.affordable(stats,i)||budget<perk.price||known[i]&&equipped[i]==perk||i==3&&known[3]&&!extraSlot)continue;
            boolean duplicate=false;for(int j=0;j<4;j++)if(j!=i&&known[j]&&equipped[j]==perk)duplicate=true;
            if(!duplicate)return i;
        }return -1;
    }
    private void inspect(ChestMenu chest){
        for(int i=0;i<4;i++){
            int slot=PitMenus.findPerkSlot(chest,i+1);if(slot<0)continue;
            ItemStack item=chest.getSlot(slot).getItem();known[i]=true;equipped[i]=PitPerk.from(item);
            if(i==3)extraSlot=!PitMenus.locked(item);
        }
    }
    private void menu(ChestMenu chest,String title,long now){
        if(!chest.getCarried().isEmpty())return; // Wait for the server's cursor correction; never place a carried item into a menu.
        if(prestigeJob){
            if(phase==Phase.RESET){if(now-phaseSince>=300)closeOwned();return;}
            if(stats.level!=120){finish(true,1500);return;}
            if(title.equals("prestige")&&(phase==Phase.OPENING||phase==Phase.WALKING)){
                int diamond=PitMenus.findItem(chest,"diamond");if(diamond<0)return;
                if(!PitMenus.prestigeReady(chest.getSlot(diamond).getItem())){fail("Prestige requirements or cooldown are not ready",60000);return;}
                if(click(chest,diamond))change(Phase.CONFIRM);
            }else if(title.equals("confirm prestige")&&phase==Phase.CONFIRM){
                int emerald=PitMenus.findItem(chest,"emerald");if(emerald<0)return;
                ItemStack confirm=chest.getSlot(emerald).getItem();
                if(!PitMenus.text(confirm).toLowerCase(Locale.ROOT).startsWith("confirm")||PitMenus.locked(confirm))return;
                if(click(chest,emerald)){change(Phase.RESET);status="Waiting for prestige reset";}
            }return;
        }
        if(title.equals("permanent upgrades")||title.equals("permament upgrades")){
            if(phase==Phase.CHOOSE)return; // A sent slot click must produce the chooser before any next action.
            if(phase==Phase.EQUIP){
                int equippedSlot=PitMenus.findPerkSlot(chest,pending+1);
                if(equippedSlot<0||PitPerk.from(chest.getSlot(equippedSlot).getItem())!=buying)return;
                budget=Math.max(0,budget-buying.price);say("Equipped "+buying.label+" in perk slot "+(pending+1)+".");
                change(Phase.PERMANENT);
            }
            inspect(chest);pending=nextPerk();
            if(pending<0){finish(true,1500);status="Perks ready";return;}
            int slot=PitMenus.findPerkSlot(chest,pending+1);if(slot<0)return;
            if(PitMenus.locked(chest.getSlot(slot).getItem())){known[pending]=true;fail("Perk slot "+(pending+1)+" is locked",15000);return;}
            ModeSetting[] choices={perk1,perk2,perk3,perk4};buying=PitPerk.named(choices[pending].getValue());
            if(click(chest,slot)){change(Phase.CHOOSE);status="Choosing "+buying.label;}
        }else if(title.equals("choose a perk")&&phase==Phase.CHOOSE){
            ModeSetting[] choices={perk1,perk2,perk3,perk4};
            if(buying!=PitPerk.named(choices[pending].getValue())){finish(true,1500);return;}
            if(buying==null||!buying.affordable(stats,pending)||budget<buying.price){fail("Perk requirements changed",5000);return;}
            int slot=-1;for(int i=0;i<chest.getRowCount()*9;i++)if(buying.matches(chest.getSlot(i).getItem())){slot=i;break;}
            if(slot<0)return;
            if(PitMenus.locked(chest.getSlot(slot).getItem())){fail("The server did not offer this perk for purchase",30000);return;}
            if(click(chest,slot))change(Phase.EQUIP);
        }
    }
    private Villager findNpc(boolean prestige){
        Villager best=null;double distance=64*64;
        for(Entity entity:world.entitiesForRendering()){
            if(!(entity instanceof Villager)||!entity.isAlive())continue;
            StringBuilder labels=new StringBuilder(PitStatus.plain(entity.getName().getString()));
            for(Entity stand:world.entitiesForRendering())if(stand instanceof ArmorStand&&stand.hasCustomName()
                    &&Math.abs(stand.getX()-entity.getX())<2.5&&Math.abs(stand.getZ()-entity.getZ())<2.5&&stand.getY()>=entity.getY()-.5&&stand.getY()-entity.getY()<6)
                labels.append(' ').append(PitStatus.plain(stand.getName().getString()));
            String text=labels.toString().toLowerCase(Locale.ROOT);
            boolean match=prestige?text.contains("prestige"):text.contains("upgrades");
            double d=mc.player.distanceToSqr(entity);if(match&&d<distance&&new PathTerrain(world,mc.player,this::allowed).interactionGoal(entity)!=null){distance=d;best=(Villager)entity;}
        }return best;
    }
    private void change(Phase next){phase=next;phaseSince=clock.getAsLong();}
    private void closeOwned(){if(ownedMenu!=null&&mc.player!=null&&mc.player.containerMenu==ownedMenu&&mc.gui.screen() instanceof ContainerScreen)mc.player.closeContainer();ownedMenu=null;}
    private void finish(boolean close,long cooldown){
        if(close)closeOwned();else ownedMenu=null;
        MoveFix.release(OWNER);MoveFix.clearForcedMovement(OWNER);path=List.of();waypoint=0;
        phase=Phase.IDLE;npc=null;buying=null;pending=-1;nextClick=0;nextInteract=0;
        if(cooldown>0)nextJob=clock.getAsLong()+cooldown;
    }
    private void fail(String reason,long cooldown){finish(true,cooldown);status=reason;say("Rewound Pit: "+reason+". Retrying later.");}
}
