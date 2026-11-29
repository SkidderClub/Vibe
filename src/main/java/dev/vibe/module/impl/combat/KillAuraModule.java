package dev.vibe.module.impl.combat;

import dev.vibe.Vibe;
import dev.vibe.combat.AuraClickScheduler;
import dev.vibe.combat.AuraRotation;
import dev.vibe.combat.RotationMath;
import dev.vibe.input.VanillaClicks;
import dev.vibe.module.Category;
import dev.vibe.module.Module;
import dev.vibe.module.impl.movement.MoveFixModule;
import dev.vibe.module.impl.world.ScaffoldModule;
import dev.vibe.module.impl.world.BedAuraModule;
import dev.vibe.setting.BooleanSetting;
import dev.vibe.setting.ModeSetting;
import dev.vibe.setting.NumberSetting;
import dev.vibe.setting.RangeSetting;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemSword;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C07PacketPlayerDigging;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

/** Selects rotations before movement; supplies clicks in vanilla's input pass. */
public class KillAuraModule extends Module {
    private final RangeSetting reach = addSetting(new RangeSetting("Reach", 3.0D, 3.0D, 3.0D, 6.5D, 0.05D));
    public final NumberSetting targetAmount=addSetting(new NumberSetting("Target Amount",1,1,20,1));
    private boolean multiAttacking;
    private final ModeSetting autoblock = addSetting(new ModeSetting("Autoblock Mode", "None", "None", "Vanilla", "Fake", "Legit", "AAC330", "Hypixel", "Rewound", "RewoundNovoline"));
    private final BooleanSetting onlyRightClick = addSetting(new BooleanSetting("Only When Rightclicking", false,
            () -> realBlockMode()));
    private final NumberSetting blockingRange = addSetting(new NumberSetting("Blocking Range", 3.0D, 1.0D, 7.0D, 0.1D,
            () -> !autoblock.is("None") && !autoblock.is("Hypixel")));
    // RavenBS Auto Block, exposed here only when its Hypixel controller is
    // selected.  These defaults intentionally mirror the supplied preset.
    final NumberSetting hypixelRange = addSetting(new NumberSetting("Range", 3.5D, 2.0D, 6.0D, 0.1D,
            () -> autoblock.is("Hypixel")));
    final NumberSetting hypixelMaximumHurtTime = addSetting(new NumberSetting("Maximum hurt time", 200.0D, 50.0D, 500.0D, 50.0D,
            () -> autoblock.is("Hypixel")));
    final NumberSetting hypixelMaximumHoldDuration = addSetting(new NumberSetting("Maximum hold duration", 150.0D, 50.0D, 500.0D, 50.0D,
            () -> autoblock.is("Hypixel")));
    final NumberSetting hypixelCooldown = addSetting(new NumberSetting("Cooldown", 150.0D, 0.0D, 500.0D, 50.0D,
            () -> autoblock.is("Hypixel")));
    final ModeSetting hypixelUnblockOutOfRange = addSetting(new ModeSetting("Unblock out of range", "Once",
            () -> autoblock.is("Hypixel"), "Once", "Always", "Fake"));
    final BooleanSetting hypixelForceAttack = addSetting(new BooleanSetting("Force attack", true,
            () -> autoblock.is("Hypixel")));
    final BooleanSetting hypixelForceBlockAnimation = addSetting(new BooleanSetting("Force block animation", false,
            () -> autoblock.is("Hypixel")));
    final BooleanSetting hypixelRequireLeftMouse = addSetting(new BooleanSetting("Require left mouse", true,
            () -> autoblock.is("Hypixel")));
    final BooleanSetting hypixelRequireRightMouse = addSetting(new BooleanSetting("Require right mouse", false,
            () -> autoblock.is("Hypixel")));
    final BooleanSetting hypixelDamaged = addSetting(new BooleanSetting("Damaged", false,
            () -> autoblock.is("Hypixel")));
    final BooleanSetting hypixelIgnoreTeammates = addSetting(new BooleanSetting("Ignore teammates", true,
            () -> autoblock.is("Hypixel")));
    private final NumberSetting hypixelTargetCps = addSetting(new NumberSetting("Target CPS", 10.0D, 1.0D, 20.0D, 0.5D,
            () -> autoblock.is("Hypixel")));
    private final BooleanSetting hypixelSimulateExhaust = addSetting(new BooleanSetting("Simulate exhaust", true,
            () -> autoblock.is("Hypixel")));
    private final ModeSetting yawAimpoint = addSetting(new ModeSetting("Yaw Aimpoint", "Center", "Center", "Closest"));
    private final ModeSetting pitchAimpoint = addSetting(new ModeSetting("Pitch Aimpoint", "Center", "Center", "Closest"));
    private final ModeSetting rotationMode = addSetting(new ModeSetting("Rotation Mode", "Normal", "Normal", "Acceleration"));
    private final RangeSetting rotationSpeed = addSetting(new RangeSetting("Rotation Speed", 25.0D, 40.0D, 1.0D, 180.0D, 0.5D,
            () -> rotationMode.is("Normal")));
    private final RangeSetting rotationAcceleration = addSetting(new RangeSetting("Rotation Acceleration", 2.0D, 5.0D, 0.25D, 40.0D, 0.25D,
            () -> rotationMode.is("Acceleration")));
    private final NumberSetting clickingRange = addSetting(new NumberSetting("Clicking Range", 3.0D, 2.5D, 7.0D, 0.1D));
    private final ModeSetting clickingMode = addSetting(new ModeSetting("Clicking Mode", "Normal", () -> !autoblock.is("Hypixel"), "Normal", "Drag Clicking", "Butterfly"));
    private final RangeSetting normalCps = addSetting(new RangeSetting("Normal CPS", 8.0D, 12.0D, 1.0D, 20.0D, 0.1D,
            () -> !autoblock.is("Hypixel") && clickingMode.is("Normal")));
    private final RangeSetting dragCps = addSetting(new RangeSetting("Drag CPS", 25.0D, 40.0D, 5.0D, 60.0D, 0.5D,
            () -> !autoblock.is("Hypixel") && clickingMode.is("Drag Clicking")));
    private final RangeSetting dragDuration = addSetting(new RangeSetting("Drag Duration (ms)", 120.0D, 350.0D, 50.0D, 1000.0D, 10.0D,
            () -> !autoblock.is("Hypixel") && clickingMode.is("Drag Clicking")));
    private final RangeSetting dragPause = addSetting(new RangeSetting("Drag Pause (ms)", 150.0D, 400.0D, 50.0D, 1500.0D, 10.0D,
            () -> !autoblock.is("Hypixel") && clickingMode.is("Drag Clicking")));
    private final RangeSetting butterflyCps = addSetting(new RangeSetting("Butterfly CPS", 12.0D, 18.0D, 1.0D, 40.0D, 0.1D,
            () -> !autoblock.is("Hypixel") && clickingMode.is("Butterfly")));
    private final BooleanSetting notBlockBreaking = addSetting(new BooleanSetting("Not When BlockBreaking", true));
    private final BooleanSetting aimThroughWalls = addSetting(new BooleanSetting("Aim Through Walls", false));
    private final BooleanSetting piercing = addSetting(new BooleanSetting("Piercing", false));
    private final BooleanSetting notInInv = addSetting(new BooleanSetting("Not In Inv", true));
    private final ModeSetting targetMode = addSetting(new ModeSetting("Target Mode", "Health", "Health", "Armor", "Yaw", "Distance"));
    private final NumberSetting maxAngle = addSetting(new NumberSetting("Max Angle", 180.0D, 0.0D, 180.0D, 1.0D));

    protected final Minecraft minecraft = Minecraft.getMinecraft();
    private final Random random = new Random();
    protected final AuraRotation rotation = new AuraRotation();
    private final AuraClickScheduler clicks = new AuraClickScheduler(random);
    protected EntityLivingBase target;
    private EntityPlayer sessionPlayer;
    private boolean rotationInitialized;
    private boolean inputPrepared;
    private boolean attackOwned;
    private boolean useOwned;
    private boolean blockOwned;
    private GuiScreen guiInputScreen;
    private int guiAttackPresses;
    private boolean aacReleaseResubmit;
    private boolean visualBlocking;
    private boolean hitOverridden;
    private MovingObjectPosition savedMouseOver;
    private Entity savedPointedEntity;
    private long legitBlockUntil;
    private long nextLegitBlock;
    private final HypixelAutoblock hypixelBlock = new HypixelAutoblock(this);
    private final RewoundAutoblock rewoundBlock = new RewoundAutoblock();
    private final NovolineAutoblock novolineBlock = new NovolineAutoblock();
    private volatile boolean novolineWantsBlock;
    private long hypixelNextAttack;
    private String previousBlockMode = "None";
    private String previousClickMode = "Normal";

    public KillAuraModule() {
        this("Killaura", "Automatically aims, clicks and sword-blocks using vanilla input");
    }
    protected KillAuraModule(String name,String description){super(name,description,Category.COMBAT,Keyboard.KEY_NONE);}
    @Override protected void onEnable(){
        if(getClass()==KillAuraModule.class&&Vibe.getInstance()!=null&&Vibe.getInstance().getModuleManager()!=null){AIAuraModule ai=Vibe.getInstance().getModuleManager().getModule(AIAuraModule.class);if(ai!=null&&ai.isEnabled())ai.setEnabled(false);AIAuraV2Module v2=Vibe.getInstance().getModuleManager().getModule(AIAuraV2Module.class);if(v2!=null&&v2.isEnabled())v2.setEnabled(false);}
    }

    public void tickStart() {
        restoreInput();
        guiInputScreen = null;
        guiAttackPresses = 0;
        if(!autoblock.is("RewoundNovoline")) {novolineWantsBlock=false;novolineBlock.release();} else novolineBlock.validate();
        if (!autoblock.is("Rewound") || !rewoundBlock.blocking()) rewoundBlock.release();
        if (previousBlockMode.equals("Hypixel") && !autoblock.is("Hypixel")) {
            resetHypixelBlock(true);
            previousBlockMode = autoblock.getValue();
        }
        inputPrepared = false;
        if (sessionPlayer != minecraft.thePlayer) {
            clear();
            blockOwned = false;
            sessionPlayer = minecraft.thePlayer;
        }
        // Scaffold owns the server rotation and the held slot while enabled.
        if (combatInputBlocked()) { clear(); return; }
        EntityLivingBase selected = chooseTarget();
        if (selected == null) {
            // RavenBS permits the physical right mouse button to maintain its
            // manual block branch after a target leaves range.  Rotation and
            // aura attacks still stop immediately; the autoclicker can continue
            // while the physical attack button is held.
            if (autoblock.is("Hypixel")) {
                MoveFixModule fix = moveFix();
                if (fix != null) fix.clearFakeRotation(getId());
                target = null;
                rotationInitialized = false;
                clicks.reset();
                return;
            }
            clear();
            return;
        }
        if (target != selected) {
            clicks.reset();
            legitBlockUntil = nextLegitBlock = 0L;
            targetChanged(target,selected);
        }
        target = selected;
        MoveFixModule fix = moveFix();
        if (fix == null) { clear(); return; }
        if (!rotationInitialized) {
            rotation.reset(fix.getRotationYaw(), fix.getRotationPitch());
            rotationInitialized = true;
        }
        ProjectileAuraModule.prepareForAura(this, target);
        advanceRotation(target);
        if (turnsCamera()) {
            // Nyx's Change look: the camera is the aim, so nothing silent is sent, turned back from or moved by
            fix.discardOwnedState(getId());
            shownYaw = minecraft.thePlayer.rotationYaw;
            shownPitch = minecraft.thePlayer.rotationPitch;
            shown = true;
            minecraft.thePlayer.rotationYaw = rotation.getYaw();
            minecraft.thePlayer.rotationPitch = rotation.getPitch();
        } else fix.setFakeRotation(getId(), rotation.getYaw(), rotation.getPitch());
    }
    /** The camera as it was before this tick's turn: drawn turning from there over the tick, not jumping each one. */
    private float shownYaw, shownPitch;
    private boolean shown;
    /** True: the aim turns the camera itself (Nyx's Change look) instead of a silent MoveFix rotation. */
    protected boolean turnsCamera(){return false;}
    protected void advanceRotation(EntityLivingBase entity){Vec3 point=ProjectileAuraModule.rotationAimPoint(this,entity);float[] desired=point==null?rotationsTo(entity):rotationsTo(point);boolean acceleration=rotationMode.is("Acceleration");rotation.advance(desired[0],desired[1],(float)sample(acceleration?rotationAcceleration:rotationSpeed),acceleration,minecraft.gameSettings.mouseSensitivity);}
    protected void targetChanged(EntityLivingBase previous,EntityLivingBase next){}
    protected void resetPolicy(){}
    /** A subclass's own sword blocking, in place of Autoblock Mode; null leaves it to that setting. */
    protected Boolean ownBlock(long now){return null;}
    protected double selectionRange(){double range=Math.max(reach.getMax(),clickingRange.getDouble());return !autoblock.is("None")&&!autoblock.is("Hypixel")?Math.max(range,blockingRange.getDouble()):range;}
    protected double clickRange(){return clickingRange.getDouble();}
    protected double attackReach(){return sample(reach);}
    protected boolean clickDue(long now){return clicks.isDue(now);}
    protected int pollClicks(long now){RangeSetting cps=clickingMode.is("Drag Clicking")?dragCps:clickingMode.is("Butterfly")?butterflyCps:normalCps;return clicks.poll(now,clickingMode.getValue(),cps.getMin(),cps.getMax(),dragDuration.getMin(),dragDuration.getMax(),dragPause.getMin(),dragPause.getMax());}

    /** Injected after physical input/hotbar handling, before vanilla isUsingItem. */
    private void prepareInput() {
        if (inputPrepared) return;
        inputPrepared = true;
        if (combatInputBlocked()) {
            clear();
            releaseOwnedBlock();
            return;
        }
        if (ProjectileAuraModule.reserving()) {
            // The linked aura keeps its target and rotation policy, but must not
            // swing or sword-block while the projectile transaction owns use.
            restoreInput();
            releaseOwnedBlock();
            return;
        }
        long now = System.nanoTime() / 1000000L;
        if (autoblock.is("Hypixel")) {
            prepareHypixelInput(now);
            return;
        }
        if (target == null || !validTarget(target)) {
            clear();
            releaseOwnedBlock();
            return;
        }
        if (!previousClickMode.equals(clickingMode.getValue())) {
            clicks.reset();
            previousClickMode = clickingMode.getValue();
        }
        if (!previousBlockMode.equals(autoblock.getValue())) {
            legitBlockUntil = nextLegitBlock = 0L;
            releaseOwnedBlock();
            previousBlockMode = autoblock.getValue();
        }
        if (autoblock.is("Rewound") || autoblock.is("RewoundNovoline")) {
            // ncp.json attacks in Post, after the rotated walking packet. Do
            // not queue a second vanilla-input hit or force local item use.
            KeyBinding attack = minecraft.gameSettings.keyBindAttack;
            attackOwned = true;
            VanillaClicks.discardPresses(attack);
            KeyBinding.setKeyBindState(attack.getKeyCode(), false);
            return;
        }
        double distance = distanceTo(target);
        boolean inClickRange = distance <= clickRange();
        if (!inClickRange) clicks.reset();
        // your own right click with something that is not a sword - a block, a rod, water - is yours: no click and no
        // crosshair of the aura's this tick, or it would go to them instead
        boolean ownUse = VanillaClicks.physicallyDown(minecraft.gameSettings.keyBindUseItem) && !swordHeld();
        boolean clickDue = inClickRange && !ownUse && clickDue(now);
        boolean inBlockRange = swordHeld() && distance <= blockingRange.getDouble();
        visualBlocking = !autoblock.is("None") && inBlockRange
                && (autoblock.is("Fake") || !onlyRightClick.isEnabled() || rightMouseDown());
        boolean wantsBlock = realBlockMode() && visualBlocking;
        if (autoblock.is("Legit")) {
            if (!wantsBlock) legitBlockUntil = nextLegitBlock = 0L;
            if (wantsBlock && now >= nextLegitBlock) {
                legitBlockUntil = random.nextDouble() < 0.4D ? now + 100L + random.nextInt(151) : 0L;
                nextLegitBlock = now + 350L + random.nextInt(401);
            }
            wantsBlock &= now < legitBlockUntil;
            visualBlocking = wantsBlock;
        }
        Boolean own = ownBlock(now);
        if (own != null) visualBlocking = wantsBlock = own && swordHeld();
        KeyBinding attack = minecraft.gameSettings.keyBindAttack;
        attackOwned = true;
        VanillaClicks.discardPresses(attack);
        KeyBinding.setKeyBindState(attack.getKeyCode(), false);
        // Let vanilla abort an existing dig before combat takes over, even
        // when the user permits aura to interrupt block breaking.
        if (minecraft.playerController.getIsHittingBlock()) return;
        MovingObjectPosition hit = clickDue || wantsBlock ? attackHit(attackReach()) : null;
        // Keep a due melee click pending while the aim is still turning onto the target.
        // Out-of-reach swings still use the configured Clicking Range.
        if (clickDue && getClass() == KillAuraModule.class && distance <= reach.getMax()
                && hit.entityHit != target) clickDue = false;
        // Vanilla releases use and discards attacks in this branch. Attack on
        // the following tick, never by injecting release+attack packets here.
        if (minecraft.thePlayer.isUsingItem()) {
            if (minecraft.thePlayer.isBlocking() && (blockOwned || wantsBlock)) {
                setUseKey(wantsBlock && (!clickDue || own != null || autoblock.is("Legit")));
            } else blockOwned = false;
            return;
        }
        blockOwned = false;
        // the crosshair is the aura's only on ticks it clicks or blocks: on the others your own right click is untouched
        if (clickDue || wantsBlock) overrideHit(hit);
        if (clickDue) {
            queueAttackPresses(attack, pollClicks(now));
            // a tap, not a hold: let go before vanilla looks at the button again, so a swing at the air resets its miss
            // delay as your taps do. Held, the next tick's click was eaten after every air swing
            KeyBinding.setKeyBindState(attack.getKeyCode(), false);
        }
        if (wantsBlock) {
            // A physical-style use edge; vanilla emits interact-at/interact/use.
            setUseKey(true);
            KeyBinding.onTick(minecraft.gameSettings.keyBindUseItem.getKeyCode());
            blockOwned = true;
        }
    }

    /**
     * RavenBS's Auto Block state machine, adapted to Vibe's vanilla-input
     * path.  It deliberately counts client ticks for max-hold/hurt windows
     * while using wall time only for the configured cooldown, exactly like
     * the source controller.
     */
    private void prepareHypixelInput(long now) {
        if (!previousBlockMode.equals(autoblock.getValue())) {
            hypixelBlock.reset(true);
            blockOwned = false;
            previousBlockMode = autoblock.getValue();
        }
        if (!previousClickMode.equals(clickingMode.getValue())) {
            clicks.reset();
            previousClickMode = clickingMode.getValue();
        }
        // Raven order: Auto Block, click producer, then LOWEST force-attack.
        hypixelBlock.onPrePlayerInteract();
        KeyBinding attack = minecraft.gameSettings.keyBindAttack;
        attackOwned = true;
        VanillaClicks.discardPresses(attack);
        KeyBinding.setKeyBindState(attack.getKeyCode(), false);
        boolean inClickRange = target != null && validTarget(target) && distanceTo(target) <= clickingRange.getDouble();
        // Raven's autoclicker also runs on physical LMB while aura has no target.
        boolean clickActive = inClickRange || target == null && VanillaClicks.physicallyDown(attack);
        if (!clickActive || !(minecraft.currentScreen==null?minecraft.inGameHasFocus:guiCombatAllowed())) hypixelNextAttack = 0L;
        else {
            long clickNow = System.currentTimeMillis();
            int count = 0;
            if (hypixelNextAttack == 0L) hypixelNextAttack = clickNow + hypixelAttackDelay();
            else while (hypixelNextAttack <= clickNow) {
                count++;
                hypixelNextAttack += hypixelAttackDelay();
            }
            queueAttackPresses(attack, count);
        }
        if (target != null && validTarget(target)) overrideHit(attackHit(sample(reach)));
        hypixelBlock.onForceAttack();
    }

    private void resetHypixelBlock(boolean release) { hypixelBlock.reset(release); hypixelNextAttack = 0L; }

    private void queueAttackPresses(KeyBinding attack, int count) {
        if (guiInputScreen != null) guiAttackPresses += count;
        for (int i = 0; i < count; i++) VanillaClicks.pulseAttack(attack);
    }

    /** AutoClicker.nextDelay from the uploaded RavenBS source. */
    private long hypixelAttackDelay() {
        int target = Math.max(1, (int) hypixelTargetCps.getDouble());
        int baseDelay = 1000 / target;
        int finalDelay;
        if (hypixelSimulateExhaust.isEnabled()) {
            int variation = random.nextInt(baseDelay + 1) - baseDelay / 2;
            finalDelay = baseDelay + variation;
            if (random.nextInt(100) < 15) {
                if (random.nextBoolean()) {
                    finalDelay = 25 + random.nextInt(16);
                } else {
                    finalDelay = baseDelay + 50 + random.nextInt(41);
                }
            }
            if (random.nextInt(100) < 8) {
                int spikeMult = 50 + random.nextInt(151);
                finalDelay = finalDelay * spikeMult / 100;
            }
            if (random.nextInt(100) < 10) {
                finalDelay += 10 + random.nextInt(26);
            }
        } else {
            finalDelay = baseDelay + (random.nextInt(21) - 10);
        }
        return Math.max(33, Math.min(180, finalDelay));
    }

    public void tickEnd() {
        restoreInput();
        // the world tick set prev to the turned camera; the frames until the next tick draw the turn instead
        if (shown && minecraft.thePlayer != null) {
            minecraft.thePlayer.prevRotationYaw = shownYaw;
            minecraft.thePlayer.prevRotationPitch = shownPitch;
        }
        shown = false;
    }

    protected boolean canOperate() {
          if (AutoBuffModule.ownsUseInput() || dev.vibe.module.impl.world.AutoWaterModule.reserving() || dev.vibe.inventory.PlayerInventorySession.isBusy()) return false;
        if (!isEnabled() || minecraft.thePlayer == null || minecraft.theWorld == null || minecraft.playerController == null
                || !minecraft.thePlayer.isEntityAlive() || minecraft.thePlayer.isSpectator() || minecraft.isGamePaused()) return false;
        return minecraft.currentScreen == null || guiCombatAllowed();
    }
    private boolean guiCombatAllowed(){return dev.vibe.module.impl.movement.GuiMoveModule.allowsKillaura()
            || !notInInv.isEnabled()&&minecraft.currentScreen instanceof GuiContainer;}

    private boolean combatInputBlocked() {
        return !canOperate() || isBreakingBlock() || ScaffoldModule.isActive() || BedAuraModule.ownsMiningInput()
                || AntiFireballModule.reserving() || ProjectileAuraModule.blocksRotations(this)
                || PearlCatcherModule.reserving() || BowAimbotModule.drawing();
    }

    private boolean guiAttackEligible() {
        return minecraft.currentScreen != null && target != null && !combatInputBlocked()
                && !ProjectileAuraModule.reserving() && !minecraft.playerController.getIsHittingBlock()
                && validTarget(target);
    }

    private boolean isBreakingBlock() {
        if (!notBlockBreaking.isEnabled() || minecraft.playerController == null) return false;
        return minecraft.playerController.getIsHittingBlock() || (minecraft.objectMouseOver != null
                && minecraft.objectMouseOver.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK
                && VanillaClicks.physicallyDown(minecraft.gameSettings.keyBindAttack));
    }

    protected EntityLivingBase chooseTarget() {
        EntityLivingBase best = null;
        for (Object value : minecraft.theWorld.loadedEntityList) {
            if (!(value instanceof EntityLivingBase)) continue;
            EntityLivingBase candidate = (EntityLivingBase) value;
            if (validTarget(candidate) && (best == null || compare(candidate, best) < 0)) best = candidate;
        }
        return best;
    }

    private int compare(EntityLivingBase first, EntityLivingBase second) {
        if (getClass() == KillAuraModule.class) {
            // A target in autoblock or projectile range can be tracked, but cannot
            // keep a reachable opponent from being selected for melee.
            double meleeRange = Math.min(reach.getMax(), clickRange());
            int reachable = Boolean.compare(distanceTo(second) <= meleeRange, distanceTo(first) <= meleeRange);
            if (reachable != 0) return reachable;
        }
        int preferred=dev.vibe.target.TargetManager.comparePriority(first,second);if(preferred!=0)return preferred;
        int result = Double.compare(score(first), score(second));
        if (result == 0) result = Double.compare(distanceTo(first), distanceTo(second));
        if (result == 0) result = Integer.compare(first.getEntityId(), second.getEntityId());
        return result;
    }

    private boolean priority(EntityLivingBase entity) {
        return dev.vibe.target.TargetManager.priority(entity);
    }

    protected double score(EntityLivingBase entity) {
        if (targetMode.is("Health")) return entity.getHealth() + entity.getAbsorptionAmount();
        if (targetMode.is("Armor")) return entity.getTotalArmorValue();
        if (targetMode.is("Yaw")) return Math.abs(RotationMath.difference(rotationsTo(entity)[0], minecraft.thePlayer.rotationYaw));
        return distanceTo(entity);
    }

    protected boolean validTarget(EntityLivingBase entity) {
        if (entity == null || entity == minecraft.thePlayer || entity.worldObj != minecraft.theWorld
                || !entity.isEntityAlive() || entity.isDead || !entity.canBeCollidedWith()
                || (entity == minecraft.thePlayer.ridingEntity && !minecraft.thePlayer.canRiderInteract())
                || (entity instanceof EntityPlayer && ((EntityPlayer) entity).isSpectator())) return false;
        TargetsModule targets = Vibe.getInstance().getModuleManager().getModule(TargetsModule.class);
        if (targets == null || !targets.canTarget(entity)) return false;
        double range = selectionRange();
        if (distanceTo(entity) > range && !ProjectileAuraModule.extendsTargetRange(this, entity)) return false;
        float[] desired = rotationsTo(entity);
        if (targetAmount.getInt()==1&&!RotationMath.withinAngle(desired[0], desired[1], minecraft.thePlayer.rotationYaw,
                minecraft.thePlayer.rotationPitch, maxAngle.getFloat())) return false;
        return aimThroughWalls.isEnabled() || piercing.isEnabled()
                || minecraft.theWorld.rayTraceBlocks(eyes(), aimPoint(entity), false, true, false) == null;
    }

    /** AimAssist's horizontal and vertical aimpoint choices are independent. */
    protected Vec3 aimPoint(EntityLivingBase entity) {
        AxisAlignedBB box = entity.getEntityBoundingBox();
        Vec3 eye = eyes();
        double inset = Math.min(0.1D, (box.maxY - box.minY) * 0.25D);
        return new Vec3(yawAimpoint.is("Closest") ? clamp(eye.xCoord, box.minX, box.maxX) : (box.minX + box.maxX) * 0.5D,
                pitchAimpoint.is("Closest") ? clamp(eye.yCoord, box.minY + inset, box.maxY - inset)
                        : box.minY + (box.maxY - box.minY) * 0.60D,
                yawAimpoint.is("Closest") ? clamp(eye.zCoord, box.minZ, box.maxZ) : (box.minZ + box.maxZ) * 0.5D);
    }

    protected float[] rotationsTo(EntityLivingBase entity) {
        return rotationsTo(aimPoint(entity));
    }
    private float[] rotationsTo(Vec3 aim) {
        Vec3 point = aim.subtract(eyes());
        double horizontal = Math.sqrt(point.xCoord * point.xCoord + point.zCoord * point.zCoord);
        float yaw = horizontal < 1.0E-7D ? (rotationInitialized ? rotation.getYaw() : minecraft.thePlayer.rotationYaw)
                : (float) (Math.toDegrees(Math.atan2(point.zCoord, point.xCoord)) - 90.0D);
        return new float[] {yaw, (float) -Math.toDegrees(Math.atan2(point.yCoord, horizontal))};
    }

    /** The rotated ray must intersect the target within reach; otherwise swing air. */
    private MovingObjectPosition attackHit(double attackReach) {
        if(targetAmount.getInt()>1&&target!=null&&validTarget(target)&&distanceTo(target)<=Math.min(attackReach,clickRange()))
            return new MovingObjectPosition(target,aimPoint(target));
        Vec3 eye = eyes();
        double yaw = Math.toRadians(rotation.getYaw());
        double pitch = Math.toRadians(rotation.getPitch());
        Vec3 end = eye.addVector(-Math.sin(yaw) * Math.cos(pitch) * attackReach,
                -Math.sin(pitch) * attackReach, Math.cos(yaw) * Math.cos(pitch) * attackReach);
        MovingObjectPosition miss = new MovingObjectPosition(MovingObjectPosition.MovingObjectType.MISS, end, null, new BlockPos(end));
        AxisAlignedBB box = hitbox(target);
        MovingObjectPosition intercept = box.calculateIntercept(eye, end);
        Vec3 point = box.isVecInside(eye) ? eye : intercept == null ? null : intercept.hitVec;
        if (point == null) return miss;
        // as vanilla's crosshair: grass, flowers and torches stop it too
        if (!piercing.isEnabled() && minecraft.theWorld.rayTraceBlocks(eye, point, false, false, false) != null) return miss;
        // Friends and other entities obstruct this ray even with Piercing on.
        for (Object value : minecraft.theWorld.getEntitiesWithinAABBExcludingEntity(minecraft.thePlayer,
                minecraft.thePlayer.getEntityBoundingBox().addCoord(end.xCoord - eye.xCoord,
                        end.yCoord - eye.yCoord, end.zCoord - eye.zCoord).expand(1.0D, 1.0D, 1.0D))) {
            Entity other = (Entity) value;
            if (other == target || !other.canBeCollidedWith() || other.isDead
                    || (other == minecraft.thePlayer.ridingEntity && !minecraft.thePlayer.canRiderInteract())) continue;
            AxisAlignedBB otherBox = hitbox(other);
            MovingObjectPosition obstruction = otherBox.calculateIntercept(eye, end);
            if (otherBox.isVecInside(eye) || (obstruction != null
                    && eye.squareDistanceTo(obstruction.hitVec) < eye.squareDistanceTo(point))) return miss;
        }
        return new MovingObjectPosition(target, point);
    }

    protected double distanceTo(Entity entity) {
        AxisAlignedBB box = hitbox(entity);
        Vec3 eye = eyes();
        return eye.distanceTo(new Vec3(clamp(eye.xCoord, box.minX, box.maxX), clamp(eye.yCoord, box.minY, box.maxY),
                clamp(eye.zCoord, box.minZ, box.maxZ)));
    }

    private AxisAlignedBB hitbox(Entity entity) {
        float border = entity.getCollisionBorderSize();
        return entity.getEntityBoundingBox().expand(border, border, border);
    }

    protected Vec3 eyes() { return minecraft.thePlayer.getPositionEyes(1.0F); }
    protected double clamp(double value, double min, double max) { return Math.max(min, Math.min(max, value)); }
    private double sample(RangeSetting setting) { return setting.getMin() + random.nextDouble() * (setting.getMax() - setting.getMin()); }
    private boolean realBlockMode() { return autoblock.is("Vanilla") || autoblock.is("Legit") || autoblock.is("AAC330"); }
    private boolean rightMouseDown() { return Mouse.isCreated() && Mouse.isButtonDown(1); }
    private boolean swordHeld() {
        ItemStack held = minecraft.thePlayer == null ? null : minecraft.thePlayer.getHeldItem();
        return held != null && held.getItem() instanceof ItemSword;
    }

    private void setUseKey(boolean down) {
        useOwned = true;
        KeyBinding binding = minecraft.gameSettings.keyBindUseItem;
        VanillaClicks.discardPresses(binding);
        KeyBinding.setKeyBindState(binding.getKeyCode(), down);
    }

    private void releaseOwnedBlock() {
        novolineWantsBlock=false;novolineBlock.release();
        if (!blockOwned || minecraft.thePlayer == null) return;
        if (minecraft.thePlayer.isBlocking()) setUseKey(false);
        else blockOwned = false;
    }

    /**
     * LiquidSense's AAC autoblock alternates release packets: the first
     * RELEASE_USE_ITEM is cancelled and pushed through the normal queue once
     * more; the replay is allowed. PacketDelayService calls this at that
     * boundary, so packet order remains Minecraft's original order.
     */
    public boolean deferAacRelease(Packet<?> packet) {
        if (!isEnabled() || !autoblock.is("AAC330") || !swordHeld()
                || !(packet instanceof C07PacketPlayerDigging)
                || ((C07PacketPlayerDigging) packet).getStatus() != C07PacketPlayerDigging.Action.RELEASE_USE_ITEM) return false;
        if (aacReleaseResubmit) { aacReleaseResubmit = false; return false; }
        aacReleaseResubmit = true;
        final Packet<?> replay = packet;
        minecraft.addScheduledTask(new Runnable() {
            @Override public void run() {
                if (aacReleaseResubmit && minecraft.getNetHandler() != null) minecraft.getNetHandler().addToSendQueue(replay);
            }
        });
        return true;
    }

    private void overrideHit(MovingObjectPosition hit) {
        savedMouseOver = minecraft.objectMouseOver;
        savedPointedEntity = minecraft.pointedEntity;
        hitOverridden = true;
        minecraft.objectMouseOver = hit;
        minecraft.pointedEntity = hit.entityHit;
    }

    private void restoreInput() {
        if (hitOverridden) {
            minecraft.objectMouseOver = savedMouseOver;
            minecraft.pointedEntity = savedPointedEntity;
            savedMouseOver = null;
            savedPointedEntity = null;
            hitOverridden = false;
        }
        if (minecraft.gameSettings != null) {
            if (attackOwned) {
                VanillaClicks.discardPresses(minecraft.gameSettings.keyBindAttack);
                VanillaClicks.restore(minecraft.gameSettings.keyBindAttack);
            }
            if (useOwned) {
                VanillaClicks.discardPresses(minecraft.gameSettings.keyBindUseItem);
                VanillaClicks.restore(minecraft.gameSettings.keyBindUseItem);
            }
        }
        attackOwned = useOwned = false;
    }

    private void clear() {
        novolineWantsBlock=false;novolineBlock.release();
        rewoundBlock.release();
        restoreInput();
        MoveFixModule fix = moveFix();
        if (fix != null) fix.clearFakeRotation(getId());
        target = null;
        rotationInitialized = false;
        visualBlocking = false;
        legitBlockUntil = nextLegitBlock = 0L;
        resetHypixelBlock(false);
        clicks.reset();
        resetPolicy();
    }

    @Override protected void onDisable() { aacReleaseResubmit = false; resetHypixelBlock(true); releaseOwnedBlock(); clear(); }

    private MoveFixModule moveFix() {
        Vibe vibe = Vibe.getInstance();
        return vibe == null || vibe.getModuleManager() == null ? null : vibe.getModuleManager().getModule(MoveFixModule.class);
    }

    public EntityLivingBase getTarget() { return target; }
    /** Fan out only an aura-produced native primary hit, inside its existing hotbar/controller scope. */
    public static void multiAttackHook(Object player,Object attacked){
        KillAuraModule aura=module();
        if(aura==null||aura.multiAttacking||aura.targetAmount.getInt()<=1||player!=aura.minecraft.thePlayer
                ||attacked!=aura.target||!aura.canOperate()||!aura.validTarget(aura.target))return;
        double range=Math.min(aura.clickRange(),aura.attackReach());
        java.util.List<EntityLivingBase> extra=new java.util.ArrayList<>();
        for(Object object:aura.minecraft.theWorld.loadedEntityList)if(object instanceof EntityLivingBase){
            EntityLivingBase candidate=(EntityLivingBase)object;
            if(candidate!=attacked&&aura.validTarget(candidate)&&aura.distanceTo(candidate)<=range)extra.add(candidate);
        }
        extra.sort(aura::compare);java.util.Set<Integer> hit=new java.util.HashSet<>();hit.add(((Entity)attacked).getEntityId());
        aura.multiAttacking=true;
        try{for(EntityLivingBase candidate:extra){
            if(hit.size()>=aura.targetAmount.getInt())break;
            if(!hit.add(candidate.getEntityId())||!aura.validTarget(candidate)||aura.distanceTo(candidate)>range)continue;
            aura.minecraft.playerController.attackEntity(aura.minecraft.thePlayer,candidate);
        }}finally{aura.multiAttacking=false;}
    }
    public boolean isRewoundBlocking() { return isEnabled() && autoblock.is("Rewound") && rewoundBlock.blocking(); }

    private boolean meleeClickReady(long now) {
        if (getClass() != KillAuraModule.class) {
            return pollClicks(now) > 0 && attackHit(attackReach()).entityHit == target;
        }
        return clickDue(now) && attackHit(attackReach()).entityHit == target && pollClicks(now) > 0;
    }

    /** Start guarding in block range and refresh after the native attack. */
    public void rewoundAfterWalking(Object entity) {
        if (!autoblock.is("Rewound") || entity != minecraft.thePlayer) return;
        if (!canOperate() || isBreakingBlock() || ScaffoldModule.isActive() || BedAuraModule.ownsMiningInput()
                || AntiFireballModule.reserving() || ProjectileAuraModule.reserving() || ProjectileAuraModule.blocksRotations(this)
                || PearlCatcherModule.reserving() || BowAimbotModule.drawing() || target == null || !validTarget(target)) {
            rewoundBlock.release();
            visualBlocking = false;
            return;
        }
        boolean canBlock = swordHeld() && distanceTo(target) <= blockingRange.getDouble();
        if (!canBlock) rewoundBlock.release();
        else if (!rewoundBlock.blocking()) rewoundBlock.block();
        long now = System.nanoTime() / 1000000L;
        boolean inRange = distanceTo(target) <= clickRange();
        if (!inRange) clicks.reset();
        // Preserve Vibe's item-use ownership and ray/reach policy.
        if (inRange && (!minecraft.thePlayer.isUsingItem() || minecraft.thePlayer.isBlocking()) && meleeClickReady(now)) {
            minecraft.thePlayer.swingItem();
            minecraft.playerController.attackEntity(minecraft.thePlayer, target);
            if (canBlock) rewoundBlock.block();
        }
        visualBlocking = rewoundBlock.blocking();
    }
    public double getReachRadius() { return reach.getMax(); }
    private boolean novolineCanOperate(){
        return isEnabled()&&autoblock.is("RewoundNovoline")&&canOperate()&&!isBreakingBlock()&&!ScaffoldModule.isActive()
                &&!BedAuraModule.ownsMiningInput()&&!AntiFireballModule.reserving()&&!ProjectileAuraModule.reserving()
                &&!ProjectileAuraModule.blocksRotations(this)&&!PearlCatcherModule.reserving()&&!BowAimbotModule.drawing()
                &&target!=null&&validTarget(target);
    }
    public void novolineBeforeWalking(Object entity){
        if(entity!=minecraft.thePlayer)return;
        if(!novolineCanOperate()){novolineWantsBlock=false;novolineBlock.release();return;}
        novolineBlock.validate();
        novolineWantsBlock=swordHeld()&&minecraft.thePlayer.getDistanceToEntity(target)<=blockingRange.getDouble();
        net.minecraft.client.entity.EntityPlayerSP p=minecraft.thePlayer;
        if(!novolineWantsBlock||p.movementInput.moveForward!=0||p.movementInput.moveStrafe!=0)novolineBlock.release();
        long now=System.nanoTime()/1000000L;
        if (distanceTo(target) <= clickRange() && (!p.isUsingItem() || p.isBlocking()) && meleeClickReady(now)) {
            if (dev.vibe.movement.NovolineSupport.hypixel() && novolineWantsBlock)
                p.sendQueue.addToSendQueue(new net.minecraft.network.play.client.C02PacketUseEntity(target,net.minecraft.network.play.client.C02PacketUseEntity.Action.INTERACT));
            p.swingItem();
            minecraft.playerController.attackEntity(p, target);
        }
    }
    public void novolineAfterWalking(Object entity){
        if(entity!=minecraft.thePlayer||!autoblock.is("RewoundNovoline"))return;
        if(!novolineCanOperate()||!novolineWantsBlock){novolineBlock.release();visualBlocking=false;return;}
        // Source interactAutoBlock only runs for a physical use key.
        MovingObjectPosition hit=minecraft.objectMouseOver;
        if(minecraft.gameSettings.keyBindUseItem.isKeyDown()&&hit!=null){
            if(hit.entityHit!=null)minecraft.thePlayer.sendQueue.addToSendQueue(new net.minecraft.network.play.client.C02PacketUseEntity(hit.entityHit,net.minecraft.network.play.client.C02PacketUseEntity.Action.INTERACT));
            else if(hit.typeOfHit==MovingObjectPosition.MovingObjectType.BLOCK){
                net.minecraft.block.Block b=minecraft.theWorld.getBlockState(hit.getBlockPos()).getBlock();
                if(b instanceof net.minecraft.block.BlockChest||b instanceof net.minecraft.block.BlockWorkbench||b instanceof net.minecraft.block.BlockFurnace||b instanceof net.minecraft.block.BlockEnderChest||b instanceof net.minecraft.block.BlockEnchantmentTable)
                    minecraft.playerController.onPlayerRightClick(minecraft.thePlayer,minecraft.theWorld,minecraft.thePlayer.getHeldItem(),hit.getBlockPos(),hit.sideHit,hit.hitVec);
            }
        }
        novolineBlock.block();visualBlocking=novolineBlock.blocking();
    }
    public boolean novolineVeto(net.minecraft.network.Packet<?> packet){return isEnabled()&&autoblock.is("RewoundNovoline")&&novolineBlock.veto(packet,novolineWantsBlock);}
    public boolean isNovolineBlocking(){return isEnabled()&&autoblock.is("RewoundNovoline")&&novolineBlock.blocking();}
    public boolean novolineNoSlow(){return novolineCanOperate()&&swordHeld()&&minecraft.thePlayer.getDistanceToEntity(target)<=blockingRange.getDouble();}
    public void novolineCorrection(){novolineBlock.release();}
    boolean isHypixelBlock() { return autoblock.is("Hypixel"); }
    void setHypixelVisual(boolean value) { visualBlocking = value; }
    public void hypixelFrame() { if (isEnabled() && autoblock.is("Hypixel")) hypixelBlock.frame(); }
    public void onHypixelMouse(net.minecraftforge.client.event.MouseEvent event) {
        if (isEnabled() && autoblock.is("Hypixel")) hypixelBlock.onMouse(event);
    }
    public static boolean hypixelUseHook() {
        KillAuraModule aura = module();
        return aura != null && aura.isEnabled() && aura.autoblock.is("Hypixel") && aura.hypixelBlock.blocksUse();
    }
    public static boolean hypixelRightClickHook() {
        KillAuraModule aura = module();
        return aura != null && aura.isEnabled() && aura.autoblock.is("Hypixel") && aura.hypixelBlock.blocksRightClick();
    }

    public boolean isVisualBlocking() { return isEnabled() && visualBlocking && swordHeld(); }

    public static void prepareInputHook() {
        ScaffoldModule.prepareInputHook();
        AutoClickerModule.prepareInputHook();
        KillAuraModule aura = module();
        if (aura != null) aura.prepareInput();
        AutoBuffModule.prepareInputHook();
        AntiFireballModule.prepareInputHook();
        dev.vibe.module.impl.client.ChatterModule.prepareInputHook();
    }

    public static boolean allowInputHook(boolean vanilla) {
        KillAuraModule aura = module();
        if (aura == null || !aura.guiCombatAllowed() || !(aura.blockOwned || aura.guiAttackEligible())) return vanilla;
        aura.guiInputScreen = aura.minecraft.currentScreen;
        return true;
    }

    public static int guiAttackCooldownHook(int cooldown) {
        KillAuraModule aura = module();
        if (aura == null || aura.guiInputScreen == null) return cooldown;
        // Forward only clicks explicitly queued by the aura when it participates
        // in GUI input. Ordinary clicks on the GUI stay in the GUI.
        if (aura.guiAttackPresses <= 0 || aura.guiInputScreen != aura.minecraft.currentScreen
                || !aura.guiAttackEligible()) return Math.max(cooldown, 1);
        aura.guiAttackPresses--;
        return cooldown;
    }

    public static int guiClickCounterHook(int vanilla, int previous) {
        KillAuraModule aura = module();
        // Keep clicks scoped even in screens that run the native input loop,
        // such as Inventory, when the aura removes the GUI's attack lock.
        if (vanilla != 10000 || aura == null || !aura.guiAttackEligible()) return vanilla;
        aura.guiInputScreen = aura.minecraft.currentScreen;
        return previous >= 9999 ? 0 : previous;
    }

    public static KillAuraModule activeController(){return module();}
    /** Release native sword use before a consumable changes the shared held slot. */
    public static void pauseForConsumable(){
        KillAuraModule aura=module();if(aura==null||!aura.isEnabled())return;
        aura.resetHypixelBlock(true);aura.releaseOwnedBlock();aura.clear();
        Minecraft mc=aura.minecraft;
        ItemStack use=mc.thePlayer==null?null:mc.thePlayer.getItemInUse();
        if(use!=null&&use.getItem() instanceof ItemSword&&mc.playerController!=null)
            mc.playerController.onStoppedUsingItem(mc.thePlayer);
        aura.blockOwned=false;
    }

    private static KillAuraModule module() {
        Vibe vibe = Vibe.getInstance();
        if(vibe==null||vibe.getModuleManager()==null)return null;
        AIAuraV2Module v2=vibe.getModuleManager().getModule(AIAuraV2Module.class);
        if(v2!=null&&v2.isEnabled())return v2;
        AIAuraModule ai=vibe.getModuleManager().getModule(AIAuraModule.class);
        return ai!=null&&ai.isEnabled()?ai:vibe.getModuleManager().getModule(KillAuraModule.class);
    }
}
