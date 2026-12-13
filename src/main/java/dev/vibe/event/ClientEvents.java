package dev.vibe.event;

import net.minecraft.util.BlockPos;

import dev.vibe.Vibe;
import dev.vibe.launcher.LauncherBridge;
import dev.vibe.command.VibeChatGui;
import dev.vibe.module.Module;
import dev.vibe.module.impl.combat.AutoClickerModule;
import dev.vibe.module.impl.combat.AimAssistModule;
import dev.vibe.module.impl.movement.SprintModule;
import dev.vibe.module.impl.visual.ChestEspModule;
import dev.vibe.module.impl.client.ClickGuiModule;
import dev.vibe.module.impl.movement.EagleModule;
import dev.vibe.module.impl.visual.EspModule;
import dev.vibe.module.impl.world.FastPlaceModule;
import dev.vibe.module.impl.world.ScaffoldModule;
import dev.vibe.module.impl.visual.FovChangerModule;
import dev.vibe.module.impl.visual.FullBrightModule;
import dev.vibe.module.impl.combat.ReachModule;
import dev.vibe.module.impl.client.NameProtectModule;
import dev.vibe.module.impl.movement.NoJumpDelayModule;
import dev.vibe.module.impl.movement.NoSlowModule;
import dev.vibe.module.impl.movement.MoveFixModule;
import dev.vibe.module.impl.combat.KillAuraModule;
import dev.vibe.module.impl.visual.ItemEspModule;
import dev.vibe.module.impl.meme.GirlfriendModule;
import dev.vibe.module.impl.meme.Gta7Module;
import dev.vibe.module.impl.client.QolModule;
import dev.vibe.module.impl.combat.VelocityModule;
import dev.vibe.module.impl.movement.FlyModule;
import dev.vibe.module.impl.movement.PhaseModule;
import dev.vibe.module.impl.movement.FreecamModule;
import dev.vibe.module.impl.movement.SpeedModule;
import dev.vibe.module.impl.movement.LongJumpModule;
import dev.vibe.module.impl.movement.NoFallModule;
import dev.vibe.module.impl.client.WaifuModule;
import dev.vibe.module.impl.client.HudModule;
import dev.vibe.module.impl.visual.CustomCrosshairModule;
import dev.vibe.module.impl.visual.HitmarkerModule;
import dev.vibe.module.impl.world.InventoryManagerModule;
import dev.vibe.module.impl.world.ChestStealerModule;
import dev.vibe.module.impl.client.InventoryEditorModule;
import dev.vibe.module.impl.world.AutoToolModule;
import dev.vibe.module.impl.world.BedAuraModule;
import dev.vibe.module.impl.world.NoteBotModule;
import dev.vibe.module.impl.visual.AmbienceModule;
import dev.vibe.module.impl.meme.NesEmulatorModule;
import dev.vibe.module.impl.combat.WTapModule;
import dev.vibe.module.impl.combat.SprintResetModule;
import dev.vibe.module.impl.combat.BacktrackModule;
import dev.vibe.module.impl.combat.LagRangeModule;
import dev.vibe.module.impl.combat.TickBaseModule;
import dev.vibe.module.impl.combat.TimerRangeModule;
import dev.vibe.module.impl.visual.BedEspModule;
import dev.vibe.module.impl.visual.BlockChangeEspModule;
import dev.vibe.module.impl.visual.BlockOverlayModule;
import dev.vibe.module.impl.visual.CuteVisualsModule;
import dev.vibe.module.impl.visual.TrajectoriesModule;
import dev.vibe.module.impl.meme.MemeGameModule;
import dev.vibe.module.impl.client.FlagDetectorModule;
import dev.vibe.input.ClickStats;
import dev.vibe.network.PacketDelayService;
import dev.vibe.script.ScriptRuntime;
import dev.vibe.ui.render.esp.ChestEspRenderer;
import dev.vibe.ui.render.ScaffoldCountRenderer;
import dev.vibe.ui.render.esp.EspRenderer;
import dev.vibe.ui.render.esp.TargetEspRenderer;
import dev.vibe.ui.render.esp.SkeletalRenderer;
import dev.vibe.ui.render.PlayerSkinRenderer;
import dev.vibe.ui.RenderUtils;
import dev.vibe.ui.render.CustomCrosshairRenderer;
import dev.vibe.ui.render.ParticlesRenderer;
import dev.vibe.ui.render.QolRenderer;
import dev.vibe.ui.render.HitmarkerRenderer;
import dev.vibe.ui.render.esp.BedEspRenderer;
import dev.vibe.ui.render.esp.BlockChangeEspRenderer;
import dev.vibe.ui.render.BlockOverlayRenderer;
import dev.vibe.ui.render.BedAuraRenderer;
import dev.vibe.ui.render.BacktrackRenderer;
import dev.vibe.ui.render.CuteVisualsRenderer;
import dev.vibe.ui.render.TrajectoriesRenderer;
import dev.vibe.ui.render.esp.ItemEspRenderer;
import dev.vibe.ui.render.CustomCosmeticsRenderer;
import dev.vibe.ui.render.FreecamHudRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.client.gui.inventory.GuiChest;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.scoreboard.ScoreObjective;
import net.minecraft.scoreboard.ScorePlayerTeam;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraftforge.client.event.GuiOpenEvent;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import dev.vibe.ui.render.WaifuRenderer;
import dev.vibe.ui.DebugOverlay;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.InputEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.IChatComponent;
import java.util.HashMap;
import java.util.Map;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;

public final class ClientEvents {
    @net.minecraftforge.fml.common.eventhandler.SubscribeEvent
    public void onBlockAtlas(net.minecraftforge.client.event.TextureStitchEvent.Post event){dev.vibe.ui.render.esp.BlockPaletteColors.clear();}

    private final dev.vibe.ui.render.OofArrowsRenderer oofArrowsRenderer = new dev.vibe.ui.render.OofArrowsRenderer();
    private final Minecraft minecraft = Minecraft.getMinecraft();
    private final dev.vibe.ui.render.BreakProgressRenderer breakProgressRenderer = new dev.vibe.ui.render.BreakProgressRenderer();
    private final EspRenderer espRenderer = new EspRenderer();
    private final dev.vibe.ui.render.esp.TntEspRenderer tntEspRenderer=new dev.vibe.ui.render.esp.TntEspRenderer();
    private final dev.vibe.ui.render.esp.BlockEspRenderer blockEspRenderer=new dev.vibe.ui.render.esp.BlockEspRenderer();
    private final TargetEspRenderer targetEspRenderer = new TargetEspRenderer();
    private final dev.vibe.ui.render.TargetAreaRenderer targetAreaRenderer = new dev.vibe.ui.render.TargetAreaRenderer();
    private final SkeletalRenderer skeletalRenderer = new SkeletalRenderer();
    private final PlayerSkinRenderer playerSkinRenderer = new PlayerSkinRenderer();
    private final ChestEspRenderer chestEspRenderer = new ChestEspRenderer();
    private final CustomCrosshairRenderer customCrosshairRenderer = new CustomCrosshairRenderer();
    private final ParticlesRenderer particlesRenderer = new ParticlesRenderer();
    private final QolRenderer qolRenderer = new QolRenderer();
    private final HitmarkerRenderer hitmarkerRenderer = new HitmarkerRenderer();
    private final dev.vibe.ui.render.KillEffectsRenderer killEffectsRenderer=new dev.vibe.ui.render.KillEffectsRenderer();
    private final dev.vibe.ui.render.MotionBlurRenderer motionBlurRenderer=new dev.vibe.ui.render.MotionBlurRenderer();
    private final dev.vibe.ui.render.CompanionRenderer companionRenderer=new dev.vibe.ui.render.CompanionRenderer();
    private final dev.vibe.ui.render.TeleportPortalRenderer teleportPortalRenderer=new dev.vibe.ui.render.TeleportPortalRenderer();
    private final dev.vibe.ui.render.esp.DamageEspRenderer damageEspRenderer = new dev.vibe.ui.render.esp.DamageEspRenderer();
    private final dev.vibe.ui.effect.FogRenderer fogRenderer = new dev.vibe.ui.effect.FogRenderer();
    private final BedEspRenderer bedEspRenderer = new BedEspRenderer();
    private final BlockChangeEspRenderer blockChangeEspRenderer = new BlockChangeEspRenderer();
    private final BlockOverlayRenderer blockOverlayRenderer = new BlockOverlayRenderer();
    private final BedAuraRenderer bedAuraRenderer = new BedAuraRenderer();
    private final BacktrackRenderer backtrackRenderer = new BacktrackRenderer();
    private final CuteVisualsRenderer cuteVisualsRenderer = new CuteVisualsRenderer();
    private final TrajectoriesRenderer trajectoriesRenderer = new TrajectoriesRenderer();
    private final ItemEspRenderer itemEspRenderer = new ItemEspRenderer();
    private final CustomCosmeticsRenderer customCosmeticsRenderer = new CustomCosmeticsRenderer();
    private final FreecamHudRenderer freecamHudRenderer = new FreecamHudRenderer();
    private final dev.vibe.ui.render.DebugInfoRenderer debugInfoRenderer = new dev.vibe.ui.render.DebugInfoRenderer();
    private final dev.vibe.ui.render.PathRenderer pathRenderer = new dev.vibe.ui.render.PathRenderer();
    private final ScaffoldCountRenderer scaffoldCountRenderer = new ScaffoldCountRenderer();
    private final dev.vibe.phone.PhoneRenderer phoneRenderer = new dev.vibe.phone.PhoneRenderer();
    private Scoreboard suppressedScoreboard;
    private ScoreObjective suppressedSidebar;
    private ScoreObjective suppressedTeamSidebar;
    private int suppressedTeamSlot = -1;
    private RenderGameOverlayEvent.Text debugText;
    private boolean deferredCrosshair;
    /** GTA7 reuses Minecraft input/player state, so it starts after the selected world joins. */
    private final Map<NetworkPlayerInfo, IChatComponent> protectedTabEntries = new HashMap<NetworkPlayerInfo, IChatComponent>();

    @SubscribeEvent
    public void onKey(InputEvent.KeyInputEvent event) {
        dev.vibe.module.impl.visual.FreeLookModule freeLook=Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.visual.FreeLookModule.class);
        if(freeLook!=null&&freeLook.hold.isEnabled()&&freeLook.getKey()!=Keyboard.KEY_NONE&&freeLook.getKey()==Keyboard.getEventKey()){
            freeLook.keyChanged(Keyboard.getEventKeyState(),minecraft.currentScreen==null&&minecraft.thePlayer!=null);
        }
        dev.vibe.module.impl.movement.AntiAFKModule antiAFK = Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.movement.AntiAFKModule.class);
        if (antiAFK != null) antiAFK.keyboardInput(Keyboard.getEventKey());
        if (!Keyboard.getEventKeyState()) {
            return;
        }
        int key = Keyboard.getEventKey();
        dev.vibe.features.UserActivity.mark();
        dev.vibe.module.impl.meme.EmoteWheelModule emotes=Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.meme.EmoteWheelModule.class);
        if(emotes!=null&&emotes.getKey()!=0&&key==emotes.getKey()&&minecraft.currentScreen==null){if(!Keyboard.isRepeatEvent())emotes.openWheel();return;}
        dev.vibe.module.impl.movement.FreecamModule viewFreecam=Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.movement.FreecamModule.class);
        if(viewFreecam!=null&&viewFreecam.isEnabled()&&minecraft.currentScreen==null&&key==minecraft.gameSettings.keyBindTogglePerspective.getKeyCode()&&!Keyboard.isRepeatEvent()){return;}
        dev.vibe.module.impl.meme.PhoneModule phone = Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.meme.PhoneModule.class);
        if (minecraft.currentScreen == null && minecraft.thePlayer != null && phone != null
                && phone.allowsContext(false, minecraft.gameSettings.thirdPersonView != 0, minecraft.gameSettings.hideGUI)
                && phone.handleKey(key, Keyboard.isRepeatEvent())) {
            // Rebound phone controls own their key; a key such as Q must not
            // also drop an item while changing a phone setting.
            for (net.minecraft.client.settings.KeyBinding vanilla : minecraft.gameSettings.keyBindings) {
                if (vanilla.getKeyCode() == key) {
                    net.minecraft.client.settings.KeyBinding.setKeyBindState(key, false);
                    while (vanilla.isPressed()) { }
                }
            }
            return;
        }
        ScriptRuntime scripts = Vibe.getInstance().getScriptRuntime();
        if (scripts != null && !scripts.key(Keyboard.getEventCharacter(), key)) {
            return;
        }
        dev.vibe.module.impl.client.ChatterModule keyChatter=Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.client.ChatterModule.class);
        if(keyChatter!=null&&!Keyboard.isRepeatEvent())keyChatter.hotkey(key);
        ClickGuiModule clickGui = Vibe.getInstance().getModuleManager().getModule(ClickGuiModule.class);
        if ((clickGui != null && clickGui.getKey() == key)
                && minecraft.currentScreen == null) {
            Vibe.getInstance().openClickGui();
            return;
        }
        if (minecraft.currentScreen != null) {
            return;
        }
        for (Module module : Vibe.getInstance().getModuleManager().getModules()) {
            if (module.getKey() != Keyboard.KEY_NONE && module.getKey() == key && !(module instanceof ClickGuiModule)
                    &&!(module instanceof dev.vibe.module.impl.visual.FreeLookModule&&((dev.vibe.module.impl.visual.FreeLookModule)module).hold.isEnabled())) {
                module.toggle();
            }
        }
    }

    @SubscribeEvent(priority = net.minecraftforge.fml.common.eventhandler.EventPriority.LOWEST)
    public void onManualTimerTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        dev.vibe.module.impl.world.TimerModule timer = dev.vibe.features.FeatureModule.module(dev.vibe.module.impl.world.TimerModule.class);
        if (timer != null) timer.tick();
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            dev.vibe.ui.menu.UnsupportedPlatformGui.tick(minecraft);
            dev.vibe.module.impl.client.DiscordRpcModule.tick();
        }
        if (event.phase == TickEvent.Phase.END) {
            dev.vibe.module.impl.meme.DabModule dab=Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.meme.DabModule.class);if(dab!=null)dab.tick();
            dev.vibe.module.impl.visual.KillEffectsModule kills=Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.visual.KillEffectsModule.class);if(kills!=null&&!minecraft.isGamePaused())kills.tick();
            if (Vibe.getInstance().getHudManager() != null) Vibe.getInstance().getHudManager().tickTargets();
            if (Vibe.getInstance().getConfig() != null)
                Vibe.getInstance().getConfig().tickSession(Vibe.getInstance().getModuleManager());
            dev.vibe.module.impl.meme.PhoneModule phone = Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.meme.PhoneModule.class);
            if (phone != null) phone.tickCommunications();
        }
        if (event.phase == TickEvent.Phase.START) {
            FlagDetectorModule movementGuard=dev.vibe.features.FeatureModule.module(FlagDetectorModule.class);if(movementGuard!=null)movementGuard.maintainPause();
            SpeedModule rewoundSpeed = Vibe.getInstance().getModuleManager().getModule(SpeedModule.class);
            if (rewoundSpeed != null) rewoundSpeed.maintainRewound();
            dev.vibe.module.impl.movement.GuiMoveModule guiMove=Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.movement.GuiMoveModule.class);if(guiMove!=null)guiMove.tick();
            dev.vibe.module.impl.visual.FreeLookModule freeLook=Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.visual.FreeLookModule.class);if(freeLook!=null)freeLook.tick();
            if (Vibe.getInstance().getCommandManager() != null) Vibe.getInstance().getCommandManager().tick();
            dev.vibe.module.impl.client.MusicModule music = Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.client.MusicModule.class);
            if (music != null) music.tick();
            dev.vibe.module.impl.client.RawMouseInputModule rawMouse = Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.client.RawMouseInputModule.class);
            if (rawMouse != null) rawMouse.tick();
            dev.vibe.module.impl.client.DebugInfoModule debugInfo = Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.client.DebugInfoModule.class);
            if (debugInfo != null) debugInfo.tick();
            MoveFixModule moveFix = Vibe.getInstance().getModuleManager().getModule(MoveFixModule.class);
            if (moveFix != null) moveFix.beginRotationTick();
            dev.vibe.features.FeatureHooks.tick();
            dev.vibe.module.impl.client.ShopSaverModule shopSaver = Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.client.ShopSaverModule.class);
            if (shopSaver != null) shopSaver.tick();
            dev.vibe.module.impl.movement.TeleportModule teleport=Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.movement.TeleportModule.class);if(teleport!=null)teleport.tick();
            NoteBotModule noteBot = Vibe.getInstance().getModuleManager().getModule(NoteBotModule.class);
            if (noteBot != null) noteBot.tickStart();
            dev.vibe.module.impl.world.AutoRespawnModule respawn = Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.world.AutoRespawnModule.class);
            if (respawn != null) respawn.tick();
            dev.vibe.module.impl.combat.AutoBuffModule autoBuff = Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.combat.AutoBuffModule.class);
            if (autoBuff != null) autoBuff.tick();
            ScriptRuntime scripts = Vibe.getInstance().getScriptRuntime();
            if (scripts != null) scripts.tickStart();
            // Producers select the fake rotation before vanilla samples input.
            dev.vibe.module.impl.combat.AntiFireballModule fireball=Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.combat.AntiFireballModule.class);if(fireball!=null)fireball.prepare();
            dev.vibe.module.impl.combat.ProjectileAuraModule projectile=Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.combat.ProjectileAuraModule.class);
            if(projectile!=null)projectile.prepare();
            if (Vibe.getInstance().getExtensions() != null) Vibe.getInstance().getExtensions().tickStart();
            KillAuraModule killaura = Vibe.getInstance().getModuleManager().getModule(KillAuraModule.class);
            if (killaura != null) killaura.tickStart();
            dev.vibe.module.impl.combat.AIAuraModule ai=Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.combat.AIAuraModule.class);
            if(ai!=null)ai.tickStart();
            dev.vibe.module.impl.combat.AIAuraV2Module v2=Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.combat.AIAuraV2Module.class);
            if(v2!=null)v2.tickStart();
            // Scaffold's rotation must win: it keeps the player on the bridge.
            ScaffoldModule scaffold = Vibe.getInstance().getModuleManager().getModule(ScaffoldModule.class);
            if (scaffold != null) scaffold.tickStart();
            dev.vibe.module.impl.combat.BowAimbotModule bow=Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.combat.BowAimbotModule.class);if(bow!=null)bow.tick();
            if(projectile!=null)projectile.apply();
            if(fireball!=null)fireball.apply();
            dev.vibe.features.FeatureHooks.rotate();
            ChestStealerModule chestStealer = Vibe.getInstance().getModuleManager().getModule(ChestStealerModule.class);
            if (chestStealer != null) chestStealer.applyRotation();
            FlyModule flight = Vibe.getInstance().getModuleManager().getModule(FlyModule.class);
            if (flight != null) flight.prepareRewoundRotation();
            if (moveFix != null) {
                moveFix.tick();
                moveFix.installInputHook();
            }
            GirlfriendModule girlfriend = Vibe.getInstance().getModuleManager().getModule(GirlfriendModule.class);
            if (girlfriend != null) girlfriend.tick();
            skeletalRenderer.installLayers();
            PacketDelayService.getInstance().tick();
            LagRangeModule lagRange = Vibe.getInstance().getModuleManager().getModule(LagRangeModule.class);
            if (lagRange != null) lagRange.tick();
            TickBaseModule tickBase = Vibe.getInstance().getModuleManager().getModule(TickBaseModule.class);
            if (tickBase != null) tickBase.tick();
            TimerRangeModule timerRange = Vibe.getInstance().getModuleManager().getModule(TimerRangeModule.class);
            if (timerRange != null) timerRange.tick();
            NoFallModule noFall = Vibe.getInstance().getModuleManager().getModule(NoFallModule.class);
            if (noFall != null) noFall.tick();
            ReachModule reach = Vibe.getInstance().getModuleManager().getModule(ReachModule.class);
            if (reach != null) reach.tick();
            // Tool selection must occur before Minecraft consumes the held
            // attack key, not at the end of the tick after a break action has
            // already begun.
            AutoToolModule autoTool = Vibe.getInstance().getModuleManager().getModule(AutoToolModule.class);
            dev.vibe.module.impl.combat.PickenSwitchModule picken=Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.combat.PickenSwitchModule.class);
            if(picken!=null)picken.tick();
            dev.vibe.module.impl.visual.CustomCosmeticsModule customCosmetics = Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.visual.CustomCosmeticsModule.class);
            if (customCosmetics != null) customCosmetics.tick();
            if (autoTool != null && !dev.vibe.module.impl.combat.AutoBuffModule.ownsUseInput()) autoTool.tick();
            BedAuraModule bedAura = Vibe.getInstance().getModuleManager().getModule(BedAuraModule.class);
            if (bedAura != null && !dev.vibe.module.impl.combat.AutoBuffModule.ownsUseInput()) bedAura.tick();
            NoSlowModule noSlow = Vibe.getInstance().getModuleManager().getModule(NoSlowModule.class);
            if (noSlow != null) {
                noSlow.installInputHook();
            }
            FreecamModule freecam = Vibe.getInstance().getModuleManager().getModule(FreecamModule.class);
            if (freecam != null) freecam.tick();
            // Pathing sets its server rotation and forced movement before
            // Minecraft samples MovementInput for this tick.
            dev.vibe.module.impl.meme.HypixelModule hypixel = Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.meme.HypixelModule.class);
            if (hypixel != null) hypixel.tick();
            dev.vibe.module.impl.movement.AutoWalkModule autoWalk = Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.movement.AutoWalkModule.class);
            if (autoWalk != null) autoWalk.tick();
            dev.vibe.module.impl.movement.AntiAFKModule antiAFK = Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.movement.AntiAFKModule.class);
            if (antiAFK != null) antiAFK.tick();
            dev.vibe.module.impl.movement.AntiAimModule antiAim=Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.movement.AntiAimModule.class);if(antiAim!=null&&antiAim.isEnabled())antiAim.applyFallback();
            // A normal GuiContainer click is handled before the player update
            // for this client tick.  Keeping automated container input here
            // preserves that same order instead of injecting a window click
            // after the movement update at tick end.
            InventoryManagerModule inventoryManager = Vibe.getInstance().getModuleManager().getModule(InventoryManagerModule.class);
            dev.vibe.module.impl.world.AutoCrafterModule crafter = Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.world.AutoCrafterModule.class);
            if (crafter != null) crafter.tick();
            if (inventoryManager != null) {
                inventoryManager.tick();
            }
            if (chestStealer != null) {
                chestStealer.tick();
            }
            WTapModule wTap = Vibe.getInstance().getModuleManager().getModule(WTapModule.class);
            if (wTap != null) wTap.tick();
            final SprintResetModule sprintReset = Vibe.getInstance().getModuleManager().getModule(SprintResetModule.class);
            if (sprintReset != null) sprintReset.tick();
            BedEspModule bedEsp = Vibe.getInstance().getModuleManager().getModule(BedEspModule.class);
            if (bedEsp != null) bedEsp.tick();
            BlockChangeEspModule blockChanges = Vibe.getInstance().getModuleManager().getModule(BlockChangeEspModule.class);
            if (blockChanges != null) blockChanges.tick();
            BlockOverlayModule blockOverlay = Vibe.getInstance().getModuleManager().getModule(BlockOverlayModule.class);
            if (blockOverlay != null) blockOverlay.tick();
            BacktrackModule backtrack = Vibe.getInstance().getModuleManager().getModule(BacktrackModule.class);
            if (backtrack != null) backtrack.tick();
            CuteVisualsModule cuteVisuals = Vibe.getInstance().getModuleManager().getModule(CuteVisualsModule.class);
            if (cuteVisuals != null) cuteVisuals.tick();
            TrajectoriesModule trajectories = Vibe.getInstance().getModuleManager().getModule(TrajectoriesModule.class);
            if (trajectories != null) trajectories.tick();
            return;
        }
        if (event.phase == TickEvent.Phase.END) {
            dev.vibe.module.impl.combat.AntiFireballModule fireball=Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.combat.AntiFireballModule.class);if(fireball!=null)fireball.restore();
            dev.vibe.module.impl.visual.SaturationModule saturation = Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.visual.SaturationModule.class);
            if (saturation != null) saturation.tick();
            dev.vibe.module.impl.visual.BreakProgressModule breakProgress = Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.visual.BreakProgressModule.class);
            if (breakProgress != null) breakProgress.tick();
            KillAuraModule killaura = Vibe.getInstance().getModuleManager().getModule(KillAuraModule.class);
            if (killaura != null) killaura.tickEnd();
            dev.vibe.module.impl.combat.AIAuraModule ai=Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.combat.AIAuraModule.class);
            if(ai!=null)ai.tickEnd();
            dev.vibe.module.impl.combat.AIAuraV2Module v2=Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.combat.AIAuraV2Module.class);
            if(v2!=null)v2.tickEnd();
            dev.vibe.module.impl.combat.AIAuraV2Module.learnTick();
            ScaffoldModule scaffold = Vibe.getInstance().getModuleManager().getModule(ScaffoldModule.class);
            if (scaffold != null) scaffold.tickEnd();
            dev.vibe.module.impl.visual.PathModule path = Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.visual.PathModule.class);
            if (path != null) path.tick();
            dev.vibe.module.impl.movement.AntiAFKModule antiAFK = Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.movement.AntiAFKModule.class);
            if (antiAFK != null) antiAFK.tickEnd();
            dev.vibe.module.impl.visual.DamageESPModule damageESP = Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.visual.DamageESPModule.class);
            dev.vibe.module.impl.visual.TntESPModule tnt=Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.visual.TntESPModule.class);if(tnt!=null)tnt.tick();
            dev.vibe.module.impl.visual.BlockESPModule blocks=Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.visual.BlockESPModule.class);if(blocks!=null)blocks.tick();
            if (damageESP != null) damageESP.tick();
            HitmarkerModule hitParticles=Vibe.getInstance().getModuleManager().getModule(HitmarkerModule.class);if(hitParticles!=null)hitParticles.tickParticles();
        }
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        dev.vibe.inventory.HotbarSwitches.finishInputHook();
        dev.vibe.easter.EasterEggs.INSTANCE.tick();
        if (Vibe.getInstance().getStatistics() != null) Vibe.getInstance().getStatistics().tick();
        dev.vibe.module.impl.client.ChatterModule chatter = Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.client.ChatterModule.class);
        if (chatter != null) chatter.tick();
        dev.vibe.module.impl.combat.AIAuraModule ai=Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.combat.AIAuraModule.class);
        if(ai!=null)ai.tickMenus();
        FlagDetectorModule flagDetector = Vibe.getInstance().getModuleManager().getModule(FlagDetectorModule.class);
        if (flagDetector != null) flagDetector.tick();
        NesEmulatorModule nes = Vibe.getInstance().getModuleManager().getModule(NesEmulatorModule.class);
        if (nes != null) {
            nes.tick();
        }
        for (Module module : Vibe.getInstance().getModuleManager().getModules()) {
            if (module instanceof MemeGameModule) ((MemeGameModule) module).tick();
        }
        dev.vibe.module.impl.visual.CustomModelRendererModule customModels = Vibe.getInstance().getModuleManager()
                .getModule(dev.vibe.module.impl.visual.CustomModelRendererModule.class);
        if (customModels != null) customModels.tick();
        final PhaseModule trackedPhase = Vibe.getInstance().getModuleManager().getModule(PhaseModule.class);
        if (trackedPhase != null) trackedPhase.maintainAdjust();
        final FlyModule trackedFly = Vibe.getInstance().getModuleManager().getModule(FlyModule.class);
        if (trackedFly != null) trackedFly.maintainRewound();
        if (minecraft.thePlayer == null) return;
        dev.vibe.module.impl.combat.TargetsModule targets = Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.combat.TargetsModule.class);
        if (targets != null) targets.tickWarnings();
        FullBrightModule fullBright = Vibe.getInstance().getModuleManager().getModule(FullBrightModule.class);
        if (fullBright != null) fullBright.tick();
        final SprintResetModule sprintReset = Vibe.getInstance().getModuleManager().getModule(SprintResetModule.class);
        if (sprintReset != null) sprintReset.applyInput();
        SprintModule sprint = Vibe.getInstance().getModuleManager().getModule(SprintModule.class);
        // Scaffold's own Sprint setting decides while it is enabled.
        if (sprint != null && sprint.isEnabled() && (sprintReset == null || !sprintReset.isStopping()) && !ScaffoldModule.isActive() && minecraft.thePlayer.movementInput.moveForward > 0.0F
                && !minecraft.thePlayer.isSneaking() && !minecraft.thePlayer.isCollidedHorizontally) {
            minecraft.thePlayer.setSprinting(true);
        }
        FovChangerModule fov = Vibe.getInstance().getModuleManager().getModule(FovChangerModule.class);
        if (fov != null) {
            fov.tick();
        }
        NoJumpDelayModule noJumpDelay = Vibe.getInstance().getModuleManager().getModule(NoJumpDelayModule.class);
        if (noJumpDelay != null) {
            noJumpDelay.tick();
        }
        EagleModule eagle = Vibe.getInstance().getModuleManager().getModule(EagleModule.class);
        if (eagle != null) {
            eagle.tick();
        }
        FastPlaceModule fastPlace = Vibe.getInstance().getModuleManager().getModule(FastPlaceModule.class);
        if (fastPlace != null) {
            fastPlace.tick();
        }
        AimAssistModule aimAssist = Vibe.getInstance().getModuleManager().getModule(AimAssistModule.class);
        if (aimAssist != null) {
            aimAssist.tick();
        }
        VelocityModule velocity = Vibe.getInstance().getModuleManager().getModule(VelocityModule.class);
        if (velocity != null) velocity.tick();
        SpeedModule speed = Vibe.getInstance().getModuleManager().getModule(SpeedModule.class);
        if (speed != null) speed.tick();
        LongJumpModule longJump = Vibe.getInstance().getModuleManager().getModule(LongJumpModule.class);
        if (longJump != null) longJump.tick();
        FlyModule fly = Vibe.getInstance().getModuleManager().getModule(FlyModule.class);
        if (fly != null) {
            fly.tick();
        }
        WaifuModule waifu = Vibe.getInstance().getModuleManager().getModule(WaifuModule.class);
        if (waifu != null) {
            waifu.tick();
        }
        AmbienceModule ambience = Vibe.getInstance().getModuleManager().getModule(AmbienceModule.class);
        if (ambience != null) {
            ambience.tick();
        }
        ScriptRuntime scripts = Vibe.getInstance().getScriptRuntime();
        if (scripts != null) scripts.tickEnd();
    }

    @SubscribeEvent(priority = net.minecraftforge.fml.common.eventhandler.EventPriority.LOWEST)
    public void onNotePlayed(net.minecraftforge.event.world.NoteBlockEvent.Play event) {
        if (event.world != minecraft.theWorld || !event.world.isRemote || event.instrument == null) return;
        NoteBotModule noteBot = Vibe.getInstance().getModuleManager().getModule(NoteBotModule.class);
        if (noteBot != null) noteBot.observe(minecraft.theWorld, event.pos, event.instrument.ordinal(), event.getVanillaNoteId());
    }

    @SubscribeEvent
    public void onMouseInput(InputEvent.MouseInputEvent event) {
        if(Mouse.getEventButtonState()||Mouse.getEventDWheel()!=0||Mouse.getEventDX()!=0||Mouse.getEventDY()!=0)dev.vibe.features.UserActivity.mark();
        dev.vibe.module.impl.movement.AntiAFKModule antiAFK = Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.movement.AntiAFKModule.class);
        if (antiAFK != null) antiAFK.mouseInput(Mouse.getEventButton(), Mouse.getEventDWheel(), Mouse.getEventDX(), Mouse.getEventDY());
        ScriptRuntime scripts = Vibe.getInstance().getScriptRuntime();
        if (scripts != null && !scripts.mouse(Mouse.getEventButton(), Mouse.getEventButtonState())) {
            event.setCanceled(true);
            return;
        }
        if (Mouse.getEventButtonState()) {
            if (Mouse.getEventButton() == 0) ClickStats.recordLeft();
            else if (Mouse.getEventButton() == 1) ClickStats.recordRight();
        }
    }

    @SubscribeEvent(priority = net.minecraftforge.fml.common.eventhandler.EventPriority.HIGHEST)
    public void onRavenMouse(net.minecraftforge.client.event.MouseEvent event) {
        if(event.dx!=0||event.dy!=0||event.dwheel!=0||event.buttonstate)dev.vibe.features.UserActivity.mark();
        if(event.button==0&&event.buttonstate)dev.vibe.module.impl.combat.AIAuraV2Module.learnClick(event.nanoseconds);
        KillAuraModule aura = Vibe.getInstance().getModuleManager().getModule(KillAuraModule.class);
        if (aura != null) aura.onHypixelMouse(event);
        ScaffoldModule scaffold = Vibe.getInstance().getModuleManager().getModule(ScaffoldModule.class);
        if (scaffold != null) scaffold.onHypixelMouse(event);
    }

    @SubscribeEvent(priority = net.minecraftforge.fml.common.eventhandler.EventPriority.LOWEST)
    public void onCameraSetup(net.minecraftforge.client.event.EntityViewRenderEvent.CameraSetup event) {
        dev.vibe.module.impl.combat.AIAuraModule.cameraSetupHook(event);
    }

    @SubscribeEvent
    public void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            dev.vibe.ui.render.ChunkAnimationHooks.beginFrame();
            motionBlurRenderer.beginFrame();
            chestEspRenderer.beginFrame();
            customCosmeticsRenderer.beginFrame();
            dev.vibe.easter.EasterEggs.INSTANCE.beginFrame();
            dev.vibe.module.impl.combat.AIAuraModule ai=Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.combat.AIAuraModule.class);
            if(ai!=null)ai.frameTick(event.renderTickTime);
            dev.vibe.module.impl.visual.SmoothF5Module smooth=Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.visual.SmoothF5Module.class);
            if(smooth!=null)smooth.frameTick(event.renderTickTime);
            hitmarkerRenderer.installLayers();
        }
        if (event.phase == TickEvent.Phase.END) {
            if(minecraft.currentScreen instanceof dev.vibe.ui.screen.AIAuraRecorderGui)return;
            if(minecraft.gameSettings.hideGUI)motionBlurRenderer.render(Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.visual.MotionBlurModule.class));
            if (minecraft.gameSettings.hideGUI && chestEspRenderer.hasOverlay() && minecraft.currentScreen == null
                    && !dev.vibe.module.impl.meme.HypixelModule.visualsSuppressed()) {
                minecraft.entityRenderer.setupOverlayRendering();
                chestEspRenderer.renderOverlay(Vibe.getInstance().getModuleManager().getModule(ChestEspModule.class));
            }
            // F1 can skip the entire HUD event. Draw once after the frame so the
            // Phone's visibility preference also works with hidden HUDs and menus.
            if (minecraft.theWorld != null && minecraft.thePlayer != null && !FreecamModule.hideHudHook()
                    && !dev.vibe.module.impl.meme.HypixelModule.visualsSuppressed()) {
                dev.vibe.module.impl.meme.PhoneModule phone = Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.meme.PhoneModule.class);
                if ((phone != null && phone.isEnabled()) || phoneRenderer.isActive()) {
                    if (minecraft.gameSettings.hideGUI && minecraft.currentScreen == null) phoneRenderer.captureWorld(phone);
                    minecraft.entityRenderer.setupOverlayRendering();
                    dev.vibe.ui.GuiRenderState.prepare(false);
                    phoneRenderer.render(phone, new net.minecraft.client.gui.ScaledResolution(minecraft));
                }
            }
            dev.vibe.easter.EasterEggs.INSTANCE.renderEnd();
            return;
        }
        KillAuraModule aura = Vibe.getInstance().getModuleManager().getModule(KillAuraModule.class);
        if (aura != null) aura.hypixelFrame();
        TimerRangeModule timerRange = Vibe.getInstance().getModuleManager().getModule(TimerRangeModule.class);
        if (timerRange != null) timerRange.frameTick();
        AmbienceModule ambience = Vibe.getInstance().getModuleManager().getModule(AmbienceModule.class);
        if (ambience != null) {
            ambience.renderTick();
        }
        ScriptRuntime scripts = Vibe.getInstance().getScriptRuntime();
        if (scripts != null) scripts.renderTick(event.renderTickTime);
        FreecamModule freecam = Vibe.getInstance().getModuleManager().getModule(FreecamModule.class);
        if (freecam != null) freecam.frameTick(event.renderTickTime);
    }

    @SubscribeEvent(receiveCanceled = true)
    public void onDebugText(RenderGameOverlayEvent.Text event) {
        // Keep the event itself: later subscribers can still edit or cancel its text.
        debugText = event;
    }

    @SubscribeEvent
    public void onPhoneCapture(RenderGameOverlayEvent.Pre event) {
        if (event.type == RenderGameOverlayEvent.ElementType.ALL)
            phoneRenderer.captureWorld(Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.meme.PhoneModule.class));
    }

    @SubscribeEvent(priority=net.minecraftforge.fml.common.eventhandler.EventPriority.HIGHEST)
    public void onMotionBlur(RenderGameOverlayEvent.Pre event){if(event.type==RenderGameOverlayEvent.ElementType.ALL)motionBlurRenderer.render(Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.visual.MotionBlurModule.class));}

    @SubscribeEvent(priority=net.minecraftforge.fml.common.eventhandler.EventPriority.HIGHEST)
    public void onKillCorpse(RenderPlayerEvent.Pre event){dev.vibe.module.impl.visual.KillEffectsModule kills=Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.visual.KillEffectsModule.class);if(kills!=null&&kills.hideCorpse(event.entityPlayer))event.setCanceled(true);}

    @SubscribeEvent
    public void onHud(RenderGameOverlayEvent.Post event) {
        if (event.type != RenderGameOverlayEvent.ElementType.TEXT
                && event.type != RenderGameOverlayEvent.ElementType.ALL) return;
        // Vanilla's hotbar/health are present here; Vibe's movable widgets follow below.
        if (event.type == RenderGameOverlayEvent.ElementType.TEXT
                && minecraft.currentScreen instanceof dev.vibe.hud.HudEditorGui)
            ((dev.vibe.hud.HudEditorGui) minecraft.currentScreen).captureGameView();
        if (event.type == RenderGameOverlayEvent.ElementType.ALL) restoreVanillaScoreboard();
        if (FreecamModule.hideHudHook()) return;
        if (minecraft.gameSettings.showDebugInfo && debugText != null && !debugText.isCanceled()) {
            DebugOverlay.begin(event.resolution.getScaledWidth(), minecraft.fontRendererObj.FONT_HEIGHT,
                    debugText.left, debugText.right, minecraft.fontRendererObj::getStringWidth);
        }
        try {
            dev.vibe.module.impl.meme.HypixelModule hypixel = Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.meme.HypixelModule.class);
            boolean pitBot = hypixel != null && hypixel.suppressVisuals();
            if (event.type == RenderGameOverlayEvent.ElementType.TEXT) {
                if (!pitBot) {
                    Vibe.getInstance().getHudManager().draw();
                    espRenderer.renderOverlay();
                    chestEspRenderer.renderOverlay(Vibe.getInstance().getModuleManager().getModule(ChestEspModule.class));
                    oofArrowsRenderer.render();
                    hitmarkerRenderer.renderOverlay();
                    scaffoldCountRenderer.render();
                    if (deferredCrosshair) customCrosshairRenderer.render();
                    freecamHudRenderer.render();
                    debugInfoRenderer.render();
                }
                if (hypixel != null) hypixel.renderPitBotBanner();
            } else {
                if (!pitBot) {
                    Vibe.getInstance().getHudManager().drawScoreboard(event.partialTicks);
                    qolRenderer.capture();
                    if (minecraft.currentScreen == null) Vibe.getInstance().getHudManager().drawNotifications();
                }
            }
        } finally {
            // Editors and standalone games draw their own previews after this pass.
            DebugOverlay.clear();
        }
    }

    @SubscribeEvent
    public void onChatPre(RenderGameOverlayEvent.Pre event) {
        if (event.type != RenderGameOverlayEvent.ElementType.CHAT) {
            return;
        }
        // Post-processing and additive HUD glow can otherwise leak into the
        // vanilla chat rectangle, making one fading message render solid
        // black. Restore Minecraft's normal transparent GUI state first.
        GL11.glColorMask(true, true, true, true);
        GL11.glDisable(GL11.GL_STENCIL_TEST);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        dev.vibe.hud.HudChat.restoreVanilla();
        if(dev.vibe.hud.HudChat.active()){Vibe.getInstance().getHudManager().drawChat();event.setCanceled(true);}
    }

    @SubscribeEvent
    public void onGuiDraw(GuiScreenEvent.DrawScreenEvent.Post event) {
        if (event.gui != null) LauncherBridge.markGameVisible(minecraft.mcDataDir);
        // VibeClickGui draws particles between its backdrop and panels. Other
        // vanilla GUIs still receive their post-content particle layer here.
        if (!(event.gui instanceof dev.vibe.ui.clickgui.VibeClickGui) && !isSkeetEditor(event.gui)) {
            particlesRenderer.draw(event.gui);
        }
        WaifuRenderer.draw(event.gui);
        drawChestCursor(event.gui);
        drawInventoryCursor(event.gui);
        if (!(event.gui instanceof dev.vibe.hud.HudEditorGui) && !dev.vibe.module.impl.meme.HypixelModule.visualsSuppressed()
                && !FreecamModule.hideHudHook()) Vibe.getInstance().getHudManager().drawNotifications();
    }

    /**
     * GuiInventory renders its player model through a fixed-function 3D
     * transform.  Restore the few global states altered by GUI overlays
     * before vanilla enters that transform, so an overlay cannot leave its
     * culling/depth/colour state inverted for the player preview.
     */
    @SubscribeEvent
    public void onInventoryDrawPre(GuiScreenEvent.DrawScreenEvent.Pre event) {
        if (!(event.gui instanceof GuiInventory)) return;
        dev.vibe.ui.GuiRenderState.prepare(true);
        GL11.glDisable(GL11.GL_STENCIL_TEST);
        GlStateManager.enableTexture2D();
        GlStateManager.enableDepth();
        GlStateManager.depthMask(true);
        GlStateManager.enableColorMaterial();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    @SubscribeEvent
    public void onGuiBackground(GuiScreenEvent.BackgroundDrawnEvent event) {
        qolRenderer.redrawBehind(event.gui);
    }

    @SubscribeEvent
    public void onGuiMouse(GuiScreenEvent.MouseInputEvent.Pre event) {
        WaifuRenderer.handleMouse(event.gui);
    }

    private void drawChestCursor(net.minecraft.client.gui.GuiScreen screen) {
        if (!(screen instanceof GuiChest) || minecraft.thePlayer == null || !(minecraft.thePlayer.openContainer instanceof net.minecraft.inventory.ContainerChest)) {
            return;
        }
        ChestStealerModule module = Vibe.getInstance().getModuleManager().getModule(ChestStealerModule.class);
        InventoryEditorModule editor = Vibe.getInstance().getModuleManager().getModule(InventoryEditorModule.class);
        if (module == null || editor == null || !editor.getDrawPosition().isEnabled() || !module.shouldDrawCursor()) return;
        dev.vibe.ui.render.InventoryHighlightRenderer.draw((net.minecraft.client.gui.inventory.GuiContainer) screen,
                module.getCursorX(), module.getCursorY(), editor.getPositionColor().getArgb());
    }

    /**
     * These editors explicitly render particles between their backdrop and
     * their Skeet window. Do not add a second foreground particle pass here.
     */
    private boolean isSkeetEditor(net.minecraft.client.gui.GuiScreen screen) {
        return screen instanceof dev.vibe.ui.screen.InventoryEditorGui
                || screen instanceof dev.vibe.ui.screen.ConfigEditorGui
                || screen instanceof dev.vibe.ui.screen.FriendEditorGui
                || screen instanceof dev.vibe.ui.screen.KeybindEditorGui
                || screen instanceof dev.vibe.ui.screen.EspEditorGui
                || screen instanceof dev.vibe.ui.game.NesEmulatorGui
                || screen instanceof dev.vibe.ui.game.Gta7Gui
                || screen instanceof dev.vibe.ui.game.Gta8Gui
                || screen instanceof dev.vibe.ui.game.Battlefront3Gui
                || screen instanceof dev.vibe.ui.game.MemeGameGui
                || screen instanceof dev.vibe.ui.game.SlotsGui
                || screen instanceof dev.vibe.ui.screen.ScriptsEditorGui;
    }

    private void drawInventoryCursor(net.minecraft.client.gui.GuiScreen screen) {
        if (!(screen instanceof net.minecraft.client.gui.inventory.GuiInventory) || minecraft.thePlayer == null) return;
        InventoryEditorModule editor = Vibe.getInstance().getModuleManager().getModule(InventoryEditorModule.class);
        InventoryManagerModule manager = Vibe.getInstance().getModuleManager().getModule(InventoryManagerModule.class);
        if (editor == null || manager == null || !editor.getDrawPosition().isEnabled() || !manager.shouldDrawCursor()) return;
        net.minecraft.client.gui.inventory.GuiContainer container = (net.minecraft.client.gui.inventory.GuiContainer) screen;
        int cursorSlot = manager.getCursorSlot();
        if (cursorSlot < 0 || cursorSlot >= container.inventorySlots.inventorySlots.size()) return;
        net.minecraft.inventory.Slot slot = container.inventorySlots.getSlot(cursorSlot);
        if (slot == null) return;
        dev.vibe.ui.render.InventoryHighlightRenderer.draw(container,
                slot.xDisplayPosition + 8, slot.yDisplayPosition + 8, editor.getPositionColor().getArgb());
    }

    @SubscribeEvent
    public void onHotbar(RenderGameOverlayEvent.Pre event) {
        if (event.type != RenderGameOverlayEvent.ElementType.HOTBAR) {
            return;
        }
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.enableAlpha();
        GlStateManager.enableTexture2D();
        GlStateManager.disableBlend();
        if(dev.vibe.hud.HudManager.replacesHotbar())event.setCanceled(true);
    }

    @SubscribeEvent public void onCustomHudReplacements(RenderGameOverlayEvent.Pre event){
        if((event.type==RenderGameOverlayEvent.ElementType.EXPERIENCE||event.type==RenderGameOverlayEvent.ElementType.JUMPBAR)&&dev.vibe.hud.HudManager.replacesHotbar())event.setCanceled(true);
        if(event.type==RenderGameOverlayEvent.ElementType.PLAYER_LIST&&dev.vibe.hud.HudManager.replaces(dev.vibe.hud.HudManager.TAB))event.setCanceled(true);
        if(dev.vibe.hud.HudManager.replaces(dev.vibe.hud.HudManager.CUSTOM_HEALTH)){
            HudModule hud=Vibe.getInstance().getModuleManager().getModule(HudModule.class);
            if(event.type==RenderGameOverlayEvent.ElementType.HEALTH||event.type==RenderGameOverlayEvent.ElementType.FOOD||event.type==RenderGameOverlayEvent.ElementType.ARMOR&&hud.customHealth.armor.isEnabled())event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onHotbarPost(RenderGameOverlayEvent.Post event) {
        if (FreecamModule.hideHudHook()) return;
        if (event.type != RenderGameOverlayEvent.ElementType.HOTBAR) return;
        if(dev.vibe.hud.HudManager.replacesHotbar())return;
        ScaledResolution resolution = new ScaledResolution(minecraft);
        int left = resolution.getScaledWidth() / 2 - 91;
        int top = resolution.getScaledHeight() - 22;
        int confirmedSlot=dev.vibe.inventory.DropConfirmation.hotbarSlot();
        if(confirmedSlot>=0)dev.vibe.inventory.DropConfirmation.drawSlot(left+confirmedSlot*20,top,22);
        dev.vibe.inventory.HotbarSwitches.Highlight slot=dev.vibe.inventory.HotbarSwitches.highlight();
        if (slot != null) {
            int x = left + slot.slot * 20;
            dev.vibe.ui.render.HotbarHighlightRenderer.draw(x,top,22,slot.color);
        }
    }

    @SubscribeEvent
    public void onCrosshair(RenderGameOverlayEvent.Pre event) {
        if (event.type != RenderGameOverlayEvent.ElementType.CROSSHAIRS) {
            return;
        }
        FreecamModule freecam = Vibe.getInstance().getModuleManager().getModule(FreecamModule.class);
        if (freecam != null && freecam.shouldDrawDroneHud()) {
            event.setCanceled(true);
            return;
        }
        CustomCrosshairModule crosshair = Vibe.getInstance().getModuleManager().getModule(CustomCrosshairModule.class);
        // The custom renderer intentionally remains first-person only, but
        // vanilla's textured crosshair must still be hidden in third person
        // while the replacement module is active.
        if (crosshair != null && crosshair.isEnabled()) {
            event.setCanceled(true);
            // F3 text is assembled later in this frame; measure it before drawing.
            if (minecraft.gameSettings.showDebugInfo) deferredCrosshair = true;
            else customCrosshairRenderer.render();
        }
    }

    @SubscribeEvent(priority = net.minecraftforge.fml.common.eventhandler.EventPriority.HIGHEST)
    public void onSeasonalHelmet(RenderGameOverlayEvent.Pre event) {
        if(event.type==RenderGameOverlayEvent.ElementType.HELMET
                && dev.vibe.easter.EasterEggs.INSTANCE.shouldRenderPumpkin()) {
            dev.vibe.easter.EasterEggs.INSTANCE.renderPumpkin(new net.minecraft.client.gui.ScaledResolution(minecraft));
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = net.minecraftforge.fml.common.eventhandler.EventPriority.HIGHEST)
    public void onPreAll(RenderGameOverlayEvent.Pre event) {
        if (event.type != RenderGameOverlayEvent.ElementType.ALL) return;
        if(dev.vibe.ui.render.AuraArenaRenderer.recorderOwnsFrame()){event.setCanceled(true);return;}
        if (FreecamModule.hideHudHook() && minecraft.currentScreen instanceof dev.vibe.hud.HudEditorGui)
            ((dev.vibe.hud.HudEditorGui) minecraft.currentScreen).captureGameView();
        if (FreecamModule.hideHudHook()) {
            restoreVanillaScoreboard();
            debugText = null;
            deferredCrosshair = false;
            DebugOverlay.clear();
            // ALL precedes vanilla's projection setup and every HUD widget, including the hotbar.
            // ESP annotates the world, not the hidden client HUD. Preserve its captured 2D pass.
            // Do not toggle any saved HUD/module settings.
            event.setCanceled(true);
            FreecamModule freecam = Vibe.getInstance().getModuleManager().getModule(FreecamModule.class);
            if (espRenderer.hasOverlay() || chestEspRenderer.hasOverlay() || freecam.shouldDrawDroneHud()) {
                minecraft.entityRenderer.setupOverlayRendering();
                dev.vibe.ui.GuiRenderState.prepare(false);
                espRenderer.renderOverlay();
                chestEspRenderer.renderOverlay(Vibe.getInstance().getModuleManager().getModule(ChestEspModule.class));
                freecamHudRenderer.render();
            }
            return;
        }
        dev.vibe.module.impl.meme.HypixelModule hypixel = Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.meme.HypixelModule.class);
        if (hypixel != null && hypixel.suppressVisuals()) {
            restoreVanillaScoreboard();
            debugText = null;
            deferredCrosshair = false;
            DebugOverlay.clear();
            // Cancel the complete vanilla overlay before any hotbar, health,
            // scoreboard or other HUD element renders; the module banner is
            // drawn on the already completed world frame.
            hypixel.renderPitBotBanner();
            event.setCanceled(true);
            return;
        }
        // The visualizer is intentionally painted before vanilla begins its
        // overlay, leaving the hotbar, health and held-item GUI above it.
        Vibe.getInstance().getHudManager().drawMusicVisualizer();
        debugText = null;
        deferredCrosshair = false;
        DebugOverlay.clear();
        if (suppressedScoreboard != null) return;
        HudModule hud = Vibe.getInstance().getModuleManager().getModule(HudModule.class);
        if (hud == null || !hud.isEnabled() || !hud.getHudElements().isSelectedIgnoreCase(dev.vibe.hud.HudManager.SCOREBOARD)
            || minecraft.theWorld == null || minecraft.thePlayer == null) {
            return;
        }
        dev.vibe.features.ServerGameMode.current();
        suppressedScoreboard = minecraft.theWorld.getScoreboard();
        suppressedSidebar = suppressedScoreboard.getObjectiveInDisplaySlot(1);
        ScorePlayerTeam team = suppressedScoreboard.getPlayersTeam(minecraft.thePlayer.getName());
        if (team != null && team.getChatFormat().getColorIndex() >= 0) {
            suppressedTeamSlot = 3 + team.getChatFormat().getColorIndex();
            suppressedTeamSidebar = suppressedScoreboard.getObjectiveInDisplaySlot(suppressedTeamSlot);
            suppressedScoreboard.setObjectiveInDisplaySlot(suppressedTeamSlot, null);
        }
        suppressedScoreboard.setObjectiveInDisplaySlot(1, null);
    }

    @SubscribeEvent
    public void onTabListPre(RenderGameOverlayEvent.Pre event) {
        if(dev.vibe.hud.HudManager.replaces(dev.vibe.hud.HudManager.TAB))return;
        if (event.type != RenderGameOverlayEvent.ElementType.PLAYER_LIST || minecraft.thePlayer == null || minecraft.getNetHandler() == null) {
            return;
        }
        NameProtectModule protect = Vibe.getInstance().getModuleManager().getModule(NameProtectModule.class);
        if (protect == null || !protect.isEnabled() || !protect.isConfigured()) {
            return;
        }
        protectedTabEntries.clear();
        for (NetworkPlayerInfo info : minecraft.getNetHandler().getPlayerInfoMap()) {
            String original = info.getDisplayName() == null
                    ? info.getGameProfile().getName() : info.getDisplayName().getFormattedText();
            String replacement = protect.getDisplayName(info.getGameProfile().getName());
            if (!original.equals(replacement)) {
                protectedTabEntries.put(info, info.getDisplayName());
                info.setDisplayName(new ChatComponentText(replacement));
            }
        }
    }

    @SubscribeEvent
    public void onTabListPost(RenderGameOverlayEvent.Post event) {
        if (event.type == RenderGameOverlayEvent.ElementType.PLAYER_LIST && !protectedTabEntries.isEmpty()) {
            for (Map.Entry<NetworkPlayerInfo, IChatComponent> entry : protectedTabEntries.entrySet()) {
                entry.getKey().setDisplayName(entry.getValue());
            }
            protectedTabEntries.clear();
        }
    }

    private void restoreVanillaScoreboard() {
        if (suppressedScoreboard == null) {
            return;
        }
        suppressedScoreboard.setObjectiveInDisplaySlot(1, suppressedSidebar);
        if (suppressedTeamSlot >= 0) {
            suppressedScoreboard.setObjectiveInDisplaySlot(suppressedTeamSlot, suppressedTeamSidebar);
        }
        suppressedScoreboard = null;
        suppressedSidebar = null;
        suppressedTeamSidebar = null;
        suppressedTeamSlot = -1;
    }

    @SubscribeEvent(priority = net.minecraftforge.fml.common.eventhandler.EventPriority.HIGHEST)
    public void onBreakProgressRender(RenderWorldLastEvent event) {
        dev.vibe.module.impl.meme.HypixelModule hypixel = Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.meme.HypixelModule.class);
        if (hypixel != null && hypixel.suppressVisuals()) return;
        breakProgressRenderer.render(event);
    }

    @SubscribeEvent
    public void onWorldRender(RenderWorldLastEvent event) {
        dev.vibe.features.FeatureHooks.render(event.partialTicks);
        oofArrowsRenderer.capture(event.partialTicks);
        dev.vibe.module.impl.meme.HypixelModule hypixel = Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.meme.HypixelModule.class);
        if (hypixel != null && hypixel.suppressVisuals()) return;
        fogRenderer.renderMinecraft();
        dev.vibe.ambience.AmbienceRenderer.INSTANCE.shine(event.partialTicks);
        companionRenderer.render(event.partialTicks);
        teleportPortalRenderer.render();
        ScaffoldModule scaffoldPath=Vibe.getInstance().getModuleManager().getModule(ScaffoldModule.class);if(scaffoldPath!=null)scaffoldPath.renderNovolinePath();
        dev.vibe.ambience.AmbienceRenderer.INSTANCE.fireflies(event.partialTicks);
        ScriptRuntime scripts = Vibe.getInstance().getScriptRuntime();
        if (scripts != null) scripts.renderWorld(event.partialTicks);
        EspModule esp = Vibe.getInstance().getModuleManager().getModule(EspModule.class);
        if (esp != null && esp.isEnabled()) {
            espRenderer.renderWorld(event);
        }
        chestEspRenderer.renderWorld(Vibe.getInstance().getModuleManager().getModule(ChestEspModule.class));
        bedEspRenderer.render(event);
        blockChangeEspRenderer.render(event);
        blockOverlayRenderer.render(event);
        bedAuraRenderer.render(event);
        backtrackRenderer.render(event);
        cuteVisualsRenderer.render(event);
        trajectoriesRenderer.render(event);
        itemEspRenderer.render(event);
        targetEspRenderer.render(event);
        targetAreaRenderer.render();
        pathRenderer.render(event);
        hitmarkerRenderer.renderWorld(event);
        killEffectsRenderer.render();
        damageEspRenderer.render(event);
        tntEspRenderer.render(event);
        blockEspRenderer.render(event);
        skeletalRenderer.render(event);
        customCosmeticsRenderer.render(event);
        if (hypixel != null) hypixel.renderWorld();
    }

    @SubscribeEvent
    public void onFogDensity(net.minecraftforge.client.event.EntityViewRenderEvent.FogDensity event) {
        if (!fogRenderer.hasFailed() && dev.vibe.ui.effect.FogRenderer.replacesVanillaFog()) {
            org.lwjgl.opengl.GL11.glFogi(org.lwjgl.opengl.GL11.GL_FOG_MODE, org.lwjgl.opengl.GL11.GL_EXP);
            event.density = 0;
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onPlayerRenderPre(RenderPlayerEvent.Pre event) {
        if (event.entityPlayer == minecraft.thePlayer) {
            MoveFixModule moveFix = Vibe.getInstance().getModuleManager().getModule(MoveFixModule.class);
            if (moveFix != null) moveFix.beginPlayerRender(minecraft.thePlayer);
        }
        playerSkinRenderer.prepareSkin(event);
    }

    /** Runs last, so no later listener can cancel the render and leave the scale matrix pushed. */
    @SubscribeEvent(priority = net.minecraftforge.fml.common.eventhandler.EventPriority.LOWEST)
    public void onPlayerRenderScale(RenderPlayerEvent.Pre event) {
        dev.vibe.ui.render.CustomModelRenderer.beginPlayerScale(event.entityPlayer, event.x, event.y, event.z);
    }

    @SubscribeEvent(priority = net.minecraftforge.fml.common.eventhandler.EventPriority.HIGHEST)
    public void onPlayerRenderScaleEnd(RenderPlayerEvent.Post event) {
        dev.vibe.ui.render.CustomModelRenderer.endPlayerScale(event.entityPlayer);
    }

    @SubscribeEvent
    public void onPlayerRender(RenderPlayerEvent.Post event) {
        if (event.entityPlayer == minecraft.thePlayer) {
            MoveFixModule moveFix = Vibe.getInstance().getModuleManager().getModule(MoveFixModule.class);
            if (moveFix != null) moveFix.endPlayerRender(minecraft.thePlayer);
        }
    }

    @SubscribeEvent
    public void onAttackEntity(AttackEntityEvent event) {
        if (event.entityPlayer != minecraft.thePlayer || !(event.target instanceof EntityLivingBase)) {
            return;
        }
        ScriptRuntime scripts = Vibe.getInstance().getScriptRuntime();
        if (scripts != null && !scripts.attack(keystrokesmod.script.model.Entity.convert(event.target), keystrokesmod.script.model.Entity.convert(event.entityPlayer))) {
            event.setCanceled(true);
            return;
        }
        if (Vibe.getInstance().getStatistics() != null) Vibe.getInstance().getStatistics().recordAttack((EntityLivingBase) event.target);
        dev.vibe.module.impl.combat.AIAuraV2Module.learnAttack(event.target);
        dev.vibe.module.impl.visual.KillEffectsModule kills=Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.visual.KillEffectsModule.class);if(kills!=null)kills.attack((EntityLivingBase)event.target);
        WTapModule wTap = Vibe.getInstance().getModuleManager().getModule(WTapModule.class);
        if (wTap != null) wTap.onAttack((EntityLivingBase) event.target);
        BacktrackModule backtrack = Vibe.getInstance().getModuleManager().getModule(BacktrackModule.class);
        if (backtrack != null) backtrack.onAttack((EntityLivingBase) event.target);
        HitmarkerModule hitmarker = Vibe.getInstance().getModuleManager().getModule(HitmarkerModule.class);
        if (hitmarker != null) {
            hitmarker.mark((EntityLivingBase) event.target);
        }
        GirlfriendModule girlfriend = Vibe.getInstance().getModuleManager().getModule(GirlfriendModule.class);
        if (girlfriend != null) girlfriend.onAttack((EntityLivingBase) event.target);
    }

    @SubscribeEvent(priority = net.minecraftforge.fml.common.eventhandler.EventPriority.LOWEST)
    public void onTargetHudAttack(AttackEntityEvent event) {
        if (event.isCanceled() || event.entityPlayer != minecraft.thePlayer || !(event.target instanceof EntityPlayer)) return;
        dev.vibe.module.impl.meme.RewoundPitModule pit=dev.vibe.features.FeatureModule.module(dev.vibe.module.impl.meme.RewoundPitModule.class);
        if(pit!=null)pit.fought(event.target);
        if (Vibe.getInstance().getHudManager() != null) Vibe.getInstance().getHudManager().recordTarget((EntityLivingBase) event.target);
    }

    @SubscribeEvent
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (event.entityPlayer != minecraft.thePlayer || event.pos == null) return;
        ScriptRuntime scripts = Vibe.getInstance().getScriptRuntime();
        if (scripts != null) scripts.playerInteract();
        if (Vibe.getInstance().getStatistics() != null) {
            if (event.action == PlayerInteractEvent.Action.LEFT_CLICK_BLOCK) {
                Vibe.getInstance().getStatistics().watchBlockBreak(event.pos);
            } else if (event.action == PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK) {
                ItemStack held = minecraft.thePlayer.getHeldItem();
                if (held != null && held.getItem() instanceof ItemBlock && event.face != null) {
                    BlockPos placement = minecraft.theWorld.getBlockState(event.pos).getBlock().isReplaceable(minecraft.theWorld, event.pos)
                            ? event.pos : event.pos.offset(event.face);
                    Vibe.getInstance().getStatistics().watchBlockPlacement(placement);
                }
            }
        }
        // CuteVisuals and Girlfriend now consume C07 START/STOP/ABORT packets
        // through PacketDelayService. A left-click event only means an
        // attempted break and must not create a false break reaction.
        BlockChangeEspModule blockChanges = Vibe.getInstance().getModuleManager().getModule(BlockChangeEspModule.class);
        if (blockChanges == null || !blockChanges.isEnabled()) return;
        if (event.action == PlayerInteractEvent.Action.LEFT_CLICK_BLOCK) {
            blockChanges.watch(event.pos);
        } else if (event.action == PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK) {
            ItemStack held = minecraft.thePlayer.getHeldItem();
            if (held != null && held.getItem() instanceof ItemBlock && event.face != null) {
                blockChanges.watch(event.pos.offset(event.face));
            }
        }
    }

    @SubscribeEvent
    public void onPlayerNameplate(RenderLivingEvent.Specials.Pre event) {
        // Only player labels are replaced by the tactical 2D ESP label. This
        // deliberately leaves ArmorStand and other entity labels untouched.
        if (!(event.entity instanceof EntityPlayer) || event.entity == minecraft.thePlayer) {
            return;
        }
        EspModule esp = Vibe.getInstance().getModuleManager().getModule(EspModule.class);
        dev.vibe.module.impl.meme.HypixelModule hypixel = Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.meme.HypixelModule.class);
        if (hypixel != null && hypixel.suppressVisuals()) return;
        if (esp != null && esp.isEnabled() && esp.getModes().isSelected("2D") && esp.get2D(esp.resolvedProfile(esp.profileFor(event.entity))).name.enabled.isEnabled()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onGuiOpen(GuiOpenEvent event) {
        dev.vibe.module.impl.client.ShopSaverModule shopSaver = Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.client.ShopSaverModule.class);
        if (shopSaver != null) event.gui = shopSaver.opening(event.gui);
        if (event.gui instanceof net.minecraft.client.gui.GuiIngameMenu && dev.vibe.module.impl.world.NoEscMenuModule.blocksMenuHook()) {
            event.setCanceled(true); return;
        }
        dev.vibe.module.impl.meme.PhoneModule phone = Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.meme.PhoneModule.class);
        if (phone != null && phone.isEnabled() && phone.binding() >= 0
                && event.gui instanceof net.minecraft.client.gui.GuiIngameMenu) {
            phone.cancelBinding(); event.setCanceled(true); return;
        }
        dev.vibe.module.impl.meme.HypixelModule hypixel = Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.meme.HypixelModule.class);
        if (hypixel != null && hypixel.blockEscapeMenu() && event.gui instanceof net.minecraft.client.gui.GuiIngameMenu) {
            event.setCanceled(true);
            return;
        }
        InventoryManagerModule inventoryManager = Vibe.getInstance().getModuleManager().getModule(InventoryManagerModule.class);
        if (inventoryManager != null) inventoryManager.onGuiOpening(event.gui);
        ChestStealerModule chestStealer = Vibe.getInstance().getModuleManager().getModule(ChestStealerModule.class);
        if (chestStealer != null) {
            boolean openingChest = event.gui instanceof GuiChest;
            chestStealer.onGuiOpening(event);
            if (openingChest && event.gui == null) dev.vibe.easter.EasterEggs.INSTANCE.chestOpened();
        }
        ScriptRuntime scripts = Vibe.getInstance().getScriptRuntime();
        if (scripts != null) scripts.gui(event.gui == null ? "" : event.gui.getClass().getSimpleName(), event.gui != null);
        if (event.gui != null && event.gui.getClass() == GuiChat.class) {
            event.gui = new VibeChatGui();
        }
    }

    @SubscribeEvent(priority = net.minecraftforge.fml.common.eventhandler.EventPriority.LOWEST)
    public void onChestOpened(GuiOpenEvent event) {
        if (event.gui instanceof GuiChest && event.gui != minecraft.currentScreen) {
            dev.vibe.easter.EasterEggs.INSTANCE.chestOpened();
        }
    }

    @SubscribeEvent
    public void onChat(ClientChatReceivedEvent event) {
        if (event.message != null) {
            if(event.type!=2)dev.vibe.hud.SessionJournal.INSTANCE.chat(event.message);
            // Read the original plain text before Name Protect changes its
            // presentation. Board state continues to update when closed.
            String raw = event.message.getUnformattedText();
            dev.vibe.module.impl.client.ChatterModule chatter = Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.client.ChatterModule.class);
            if (chatter != null && event.type != 2) chatter.receive(raw);
            dev.vibe.module.impl.meme.HypixelModule hypixel = Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.meme.HypixelModule.class);
            if (hypixel != null) hypixel.receiveChat(raw);
            for (Module module : Vibe.getInstance().getModuleManager().getModules()) {
                if (module instanceof MemeGameModule) ((MemeGameModule) module).receiveChat(raw);
            }
        }
        ScriptRuntime scripts = Vibe.getInstance().getScriptRuntime();
        if (scripts != null && event.message != null && !scripts.chat(event.message.getUnformattedText())) {
            event.setCanceled(true);
            return;
        }
        NameProtectModule protect = Vibe.getInstance().getModuleManager().getModule(NameProtectModule.class);
        dev.vibe.module.impl.meme.RewoundPitModule pit=dev.vibe.features.FeatureModule.module(dev.vibe.module.impl.meme.RewoundPitModule.class);
        if(pit!=null&&event.type!=2&&event.message!=null&&pit.filterMessage(event.message.getUnformattedText())){event.setCanceled(true);return;}
        if (protect != null && protect.isEnabled() && event.message != null) {
            // Do not flatten a received component to a plain string.  Doing
            // so discards ChatStyle, including click and hover events used by
            // server messages.  Text leaves are rebuilt only when a protected
            // name needs replacing, and every original style/sibling remains.
            event.message = protectChatComponent(event.message, protect);
        }
    }

    @SubscribeEvent
    public void onScriptWorldJoin(EntityJoinWorldEvent event) {
        ScriptRuntime scripts = Vibe.getInstance().getScriptRuntime();
        if (scripts != null && event.entity != null) scripts.worldJoin(event.entity);
    }

    @SubscribeEvent
    public void onScriptDisconnect(FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
        minecraft.addScheduledTask(() -> {
            dev.vibe.easter.EasterEggs.INSTANCE.clear();
            dev.vibe.module.impl.client.ChatterModule chatter = Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.client.ChatterModule.class);
            if (chatter != null) chatter.clear();
            dev.vibe.module.impl.visual.BlockESPModule blocks=Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.visual.BlockESPModule.class);if(blocks!=null)blocks.clear();
            dev.vibe.module.impl.visual.FreeLookModule look=Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.visual.FreeLookModule.class);if(look!=null&&look.isEnabled())look.setEnabled(false);
            fogRenderer.close(); hitmarkerRenderer.close(); phoneRenderer.close();
            killEffectsRenderer.close();motionBlurRenderer.close();
            companionRenderer.close();GirlfriendModule girlfriend=Vibe.getInstance().getModuleManager().getModule(GirlfriendModule.class);if(girlfriend!=null)girlfriend.clear();
            dev.vibe.module.impl.meme.DabModule dab=Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.meme.DabModule.class);if(dab!=null)dab.reset();
            teleportPortalRenderer.close();dev.vibe.module.impl.movement.TeleportModule teleport=Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.movement.TeleportModule.class);if(teleport!=null)teleport.clear();
            dev.vibe.module.impl.visual.KillEffectsModule kills=Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.visual.KillEffectsModule.class);if(kills!=null)kills.clear();
            damageEspRenderer.close();
            tntEspRenderer.close();
            dev.vibe.module.impl.visual.DamageESPModule damageESP = Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.visual.DamageESPModule.class);
            if (damageESP != null) damageESP.clear();
            dev.vibe.module.impl.visual.TntESPModule tnt=Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.visual.TntESPModule.class);if(tnt!=null)tnt.clear();
            oofArrowsRenderer.clear();
            qolRenderer.clear();
            dev.vibe.module.impl.meme.PhoneModule phone = Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.meme.PhoneModule.class);
            if (phone != null) phone.stopCommunications();
            dev.vibe.ui.render.ItemGlowRenderer.closeActive();
            if (Vibe.getInstance().getFeedback() != null) Vibe.getInstance().getFeedback().notifications().clear();
            HitmarkerModule markers = Vibe.getInstance().getModuleManager().getModule(HitmarkerModule.class);
            if (markers != null) markers.clear();
        });
        ScriptRuntime scripts = Vibe.getInstance().getScriptRuntime();
        if (scripts != null) scripts.disconnect();
    }

    private IChatComponent protectChatComponent(IChatComponent component, NameProtectModule protect) {
        if (!(component instanceof ChatComponentText)) {
            return component;
        }
        ChatComponentText text = (ChatComponentText) component;
        ChatComponentText copy = new ChatComponentText(protect.protectText(text.getChatComponentText_TextValue()));
        copy.setChatStyle(text.getChatStyle().createShallowCopy());
        for (IChatComponent sibling : text.getSiblings()) {
            copy.appendSibling(protectChatComponent(sibling, protect));
        }
        return copy;
    }

}
