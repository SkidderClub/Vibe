package dev.vibe.module.impl.combat;

import dev.vibe.features.*;
import dev.vibe.module.Category;
import dev.vibe.movement.AdjustCriticals;
import dev.vibe.module.impl.world.BedAuraModule;
import dev.vibe.module.impl.movement.FlyModule;
import dev.vibe.module.impl.world.ScaffoldModule;
import dev.vibe.setting.ModeSetting;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.network.Packet;
import net.minecraft.potion.Potion;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.util.MovementInput;
import net.minecraft.client.entity.EntityPlayerSP;
import java.lang.reflect.Field;

/** NoGround, Jump and the Adjust-derived Rewound mode. */
public final class CriticalsModule extends FeatureModule {
    public final ModeSetting mode=addSetting(new ModeSetting("Mode","NoGround","NoGround","Jump","Rewound"));
    private final AdjustCriticals adjust = new AdjustCriticals();
    private boolean adjustWalking;
    private EntityPlayerSP jumpingPlayer;
    private boolean jumpWalking;
    private volatile boolean spoof;
    private boolean prime=true;
    private int attackTicks;
    private String previousMode;
    private EntityPlayerSP rewoundPlayer;
    private net.minecraft.world.World rewoundWorld;
    private static Field ground;
    public CriticalsModule(){super("Criticals","Controls NoGround, Jump and imported Rewound critical-hit modes",Category.COMBAT);}
    private boolean allowed(){FlyModule fly=module(FlyModule.class);return controlling()&&mc.thePlayer.capabilities!=null&&!mc.thePlayer.capabilities.isFlying
            &&(fly==null||!fly.isEnabled())&&!mc.thePlayer.isInWater()&&!mc.thePlayer.isInLava()&&!mc.thePlayer.isRiding()
            &&MovementForecast.loaded(mc.thePlayer.getEntityBoundingBox())&&!mc.thePlayer.isOnLadder()&&!dev.vibe.combat.CombatRangeSupport.isInWeb(mc.thePlayer)
            &&!mc.thePlayer.isPotionActive(net.minecraft.potion.Potion.blindness)&&!mc.thePlayer.isUsingItem()&&!ScaffoldModule.isActive()&&!dev.vibe.module.impl.world.AutoWaterModule.reserving();}
    @Override public void tick() {
        if (!mode.getValue().equals(previousMode)) {
            previousMode = mode.getValue();
            prime = mode.is("NoGround");
            attackTicks = 0;
            jumpingPlayer = null;
            resetRewound();
        }
        if (attackTicks > 0) attackTicks--;
        spoof = mode.is("NoGround") && allowed();
        if (!playing()) {
            attackTicks = 0;
            prime = mode.is("NoGround");
            jumpingPlayer = null;
        }
        if (!mode.is("Rewound") || !playing() || rewoundPlayer != mc.thePlayer) resetRewound();
    }
    @Override public void input(MovementInput input){if(mode.is("Rewound")||!allowed()||input.sneak||!mc.thePlayer.onGround)return;
        boolean wants=mode.is("NoGround")?prime:attackTicks>0||combatTarget()!=null;
        if(!wants||!mc.theWorld.getCollidingBoundingBoxes(mc.thePlayer,mc.thePlayer.getEntityBoundingBox().offset(0,.42,0)).isEmpty())return;
        input.jump=true;prime=false;
        if (mode.is("Jump")) jumpingPlayer = mc.thePlayer;
    }
    private EntityLivingBase combatTarget(){AIAuraModule ai=module(AIAuraModule.class);KillAuraModule aura=module(KillAuraModule.class);EntityLivingBase target=ai!=null&&ai.isEnabled()?ai.getTarget():null;if(target==null&&aura!=null&&aura.isEnabled())target=aura.getTarget();return target!=null&&target.isEntityAlive()&&target.worldObj==mc.theWorld&&dev.vibe.combat.CombatRangeSupport.distanceToBox(target)<=3?target:null;}
    public boolean outbound(Packet<?> packet) {
        if (!isEnabled() || !(packet instanceof C03PacketPlayer)) return false;
        if (!mode.is("NoGround") || !spoof) return false;
        try{if(ground==null){ground=net.minecraftforge.fml.relauncher.ReflectionHelper.findField(C03PacketPlayer.class,"onGround","field_149474_g");ground.setAccessible(true);}ground.setBoolean(packet,false);}catch(IllegalAccessException failure){throw new IllegalStateException("Criticals movement ground field",failure);}
        return true;
    }
    public static void attackHook(Object target){CriticalsModule module=module(CriticalsModule.class);
        if (module != null && module.isEnabled() && module.mode.is("Rewound") && target instanceof EntityLivingBase
                && module.playing() && module.adjust.canShowCritical() && !module.mc.thePlayer.isInWater()
                && !module.mc.thePlayer.isOnLadder() && !module.mc.thePlayer.isPotionActive(Potion.blindness)
                && !module.mc.thePlayer.isRiding())
            module.mc.thePlayer.onCriticalHit((EntityLivingBase) target);

        if(module!=null&&module.isEnabled()&&module.mode.is("Jump")&&target instanceof EntityLivingBase&&((EntityLivingBase)target).isEntityAlive()&&module.allowed())module.attackTicks=4;}
    public void rewoundBeforeWalking(Object entity){
        endRewoundWalking();
        if(dev.vibe.movement.AdjustJesus.standing())return;
        if (entity == mc.thePlayer && mode.is("Jump")) {
            jumpWalking = jumpingPlayer == entity && allowed();
            if (!jumpWalking || mc.thePlayer.onGround) jumpingPlayer = null;
            return;
        }
        if (isEnabled() && mode.is("Rewound") && entity == mc.thePlayer && playing()) {
            if (rewoundPlayer != mc.thePlayer || rewoundWorld != mc.theWorld) {
                resetRewound();
                rewoundPlayer = mc.thePlayer;
                rewoundWorld = mc.theWorld;
            }

            final FlyModule fly = module(FlyModule.class);
            if (fly != null && fly.isEnabled()) return;
            adjust.prepare(mc.thePlayer, mc.thePlayer.motionY > 0,
                    (mc.playerController != null && mc.playerController.getIsHittingBlock()) || BedAuraModule.ownsMiningInput());
            adjustWalking = true;
        }
    }
    public boolean rewoundGround(final Object entity, final boolean vanilla) {
        return adjustWalking && entity == mc.thePlayer ? adjust.ground : vanilla;
    }

    public boolean ownsWalkingGround(Object entity) {
        return entity == mc.thePlayer && isEnabled() && (adjustWalking || jumpWalking);
    }

    public double rewoundWalkingY(final double vanilla) {
        return adjustWalking ? vanilla + adjust.offset : vanilla;
    }
    public void adjustAfterWalking() {
        if (adjustWalking)
            adjust.afterWalking();
    }

    public void endRewoundWalking() {
        adjustWalking = jumpWalking = false;
    }
    private void resetRewound(){adjust.reset();rewoundPlayer=null;rewoundWorld=null;endRewoundWalking();}
    @Override protected void onEnable(){prime=true;previousMode=mode.getValue();attackTicks=0;spoof=false;jumpingPlayer=null;resetRewound();}
    @Override protected void onDisable(){attackTicks=0;spoof=false;prime=false;jumpingPlayer=null;resetRewound();}
}
