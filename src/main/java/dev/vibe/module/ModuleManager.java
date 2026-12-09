package dev.vibe.module;

import dev.vibe.module.impl.client.*;
import dev.vibe.module.impl.combat.*;
import dev.vibe.module.impl.meme.*;
import dev.vibe.module.impl.movement.*;
import dev.vibe.module.impl.visual.*;
import dev.vibe.module.impl.world.*;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReferenceFieldUpdater;

public final class ModuleManager {

    private final List<Module> modules = new ArrayList<Module>();
    /** Marks a type with no matching module, so misses are remembered too. */
    private static final Object NO_MODULE = new Object();
    private static final AtomicReferenceFieldUpdater<ModuleManager, TypeIndex> TYPE_INDEX =
            AtomicReferenceFieldUpdater.newUpdater(ModuleManager.class, TypeIndex.class, "typeIndex");
    /**
     * getModule(Class) answers from here instead of scanning every module; renderers ask for
     * modules many times per frame. It belongs to one list instance and is replaced whenever
     * that list changes. Null until the first lookup.
     */
    private volatile TypeIndex typeIndex;

    public ModuleManager() {
        register(new ProjectileDodgeModule());
        register(new CriticalsModule());
        register(new AutoWaterModule());
        register(new TargetStrafeModule());
        register(new AspectRatioModule());
        register(new PearlCatcherModule());
        register(new BeverageNotificationModule());
        register(new MovementPredictorModule());
        register(new CollisionPreviewModule());
        register(new EnchantmentGlintModule());
        register(new BlockDebrisModule());
        register(new StepModule());
        register(new NoEscMenuModule());
        register(new TimerModule());
        register(new AntiVoidModule());
        register(new ReverseStepModule());
        register(new ParkourModule());
        register(new FastLadderModule());
        register(new AutoFishModule());
        register(new EmoteWheelModule());
        register(new BobbleheadModule());
        register(new BigbrainModule());
        register(new PocketPetsModule());
        register(new EspModule());
        register(new EspEditorModule());
        register(new TargetEspModule());
        register(new OofArrowsModule());
        register(new PathModule());
        register(new ItemEspModule());
        register(new TntESPModule());
        register(new HitmarkerModule());
        register(new KillEffectsModule());
        register(new MotionBlurModule());
        register(new ChestEspModule());
        register(new BedEspModule());
        register(new BlockChangeEspModule());
        register(new BlockESPModule());
        register(new BlockOverlayModule());
        register(new CuteVisualsModule());
        register(new TrajectoriesModule());
        register(new FullBrightModule());
        register(new SaturationModule());
        register(new BreakProgressModule());
        register(new FovChangerModule());
        register(new NoHurtCamModule());
        register(new NoBobModule());
        register(new FakePlayerModule());
        register(new SmoothF5Module());
        register(new FreeLookModule());
        register(new ItemGlowModule());
        register(new ItemPhysicsModule());
        register(new DamageESPModule());
        register(new CustomCrosshairModule());
        register(new CustomCosmeticsModule());
        register(new CustomModelRendererModule());
        register(new ChunkAnimationModule());
        register(new MusicModule());
        register(new AnimationsModule());
        register(new AmbienceModule());
        register(new TargetsModule());
        register(new KeepSprintModule());
        register(new DisablerModule());
        register(new JesusModule());
        register(new PhaseModule());
        register(new AimAssistModule());
        register(new AntiFireballModule());
        register(new BowAimbotModule());
        register(new ProjectileAuraModule());
        register(new BacktrackModule());
        register(new LagRangeModule());
        register(new TickBaseModule());
        register(new TimerRangeModule());
        register(new WTapModule());
        register(new SprintResetModule());
        register(new ReachModule());
        register(new VelocityModule());
        register(new AutoClickerModule());
        register(new SprintModule());
        register(new AutoWalkModule());
        register(new TeleportModule());
        register(new GuiMoveModule());
        register(new AntiAFKModule());
        register(new NoSlowModule());
        register(new MoveFixModule());
        register(new KillAuraModule());
        register(new AIAuraModule());
        register(new dev.vibe.module.impl.combat.AIAuraV2Module());
        register(new SpeedModule());
        register(new FlyModule());
        register(new FreecamModule());
        register(new LongJumpModule());
        register(new NoFallModule());
        register(new BlurModule());
        register(new WaifuModule());
        register(new NesEmulatorModule());
        register(new Gta7Module());
        register(new Gta8Module());
        register(new Battlefront3Module());
        register(new GirlfriendModule());
        register(new DabModule());
        register(new ChessModule());
        register(new TicTacToeModule());
        register(new FourWinsModule());
        register(new SlotsModule());
        register(new dev.vibe.module.impl.meme.PhoneModule());
        register(new HypixelModule());
        register(new RewoundPitModule());
        register(new StatisticsModule());
        register(new FlagDetectorModule());
        register(new ParticlesModule());
        register(new DebugModule());
        register(new DebugInfoModule());
        register(new LanguageModule());
        register(new DiscordRpcModule());
        register(new QolModule());
        register(new ShopSaverModule());
        register(new dev.vibe.module.impl.client.JoinClaimModule());
        register(new dev.vibe.module.impl.movement.AntiAimModule());
        register(new dev.vibe.module.impl.movement.NoRotateSetModule());
        register(new RawMouseInputModule());
        register(new NoJumpDelayModule());
        register(new EagleModule());
        register(new FastPlaceModule());
        register(new ScaffoldModule());
        register(new BlockInModule());
        register(new BedDefenderModule());
        register(new InventoryManagerModule());
        register(new AutoBuffModule());
        register(new AutoRespawnModule());
        register(new AutoCrafterModule());
        register(new ChestStealerModule());
        register(new AutoToolModule());
        register(new PickenSwitchModule());
        register(new BedAuraModule());
        register(new FastBreakModule());
        register(new NoteBotModule());
        register(new FriendsModule());
        register(new HudModule());
        register(new ToggleSoundModule());
        register(new HudEditorModule());
        register(new NameProtectModule());
        register(new InventoryEditorModule());
        register(new FriendEditorModule());
        register(new ConfigEditorModule());
        register(new ChatterModule());
        register(new KillsayModule());
        register(new KeybindEditorModule());
        register(new ScriptsModule());
        register(new ClickGuiModule());
        // Complete the selector before VibeConfig loads or saves its selection.
        // First-frame registration would otherwise overwrite saved visibility.
        getModule(HudModule.class).synchronizeArrayListModules(modules);
    }

    private void register(Module module) {
        modules.add(module);
        moduleListChanged();
    }

    /** Registers a module supplied by the local scripting runtime. */
    public void registerDynamic(Module module) {
        if (module != null && !modules.contains(module)) {
            modules.add(module);
            moduleListChanged();
        }
    }

    /** Removes a script or extension module even when its disable callback fails. */
    public void unregisterDynamic(Module module) {
        if (module != null) {
            try { if (module.isEnabled()) module.setEnabled(false); }
            finally { modules.remove(module); moduleListChanged(); }
        }
    }

    /** A fresh index (never null), so a lookup that began before the change cannot store its stale answer. */
    private void moduleListChanged() {
        typeIndex = new TypeIndex(modules, Collections.<Class<?>, Object>emptyMap());
    }

    public List<Module> getModules() {
        return Collections.unmodifiableList(modules);
    }

    public List<Module> getModules(Category category) {
        List<Module> found = new ArrayList<Module>();
        for (Module module : modules) {
            if (module.getCategory() == category) {
                found.add(module);
            }
        }
        return found;
    }

    public Module getModule(String name) {
        if (name == null) {
            return null;
        }
        if ("autocrafter".equalsIgnoreCase(name)) name = "crafter";
        for (Module module : modules) {
            if (module.getRawName().equalsIgnoreCase(name) || module.getId().equalsIgnoreCase(name)) {
                return module;
            }
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    public <T extends Module> T getModule(Class<T> type) {
        List<Module> current = modules;
        TypeIndex index = typeIndex;
        boolean valid = index != null && index.modules == current;
        if (valid) {
            Object cached = index.byType.get(type);
            if (cached != null) return cached == NO_MODULE ? null : (T) cached;
        }
        T found = null;
        for (Module module : current) {
            if (type.isInstance(module)) {
                found = (T) module;
                break;
            }
        }
        Map<Class<?>, Object> next = new HashMap<Class<?>, Object>(valid ? index.byType : Collections.<Class<?>, Object>emptyMap());
        next.put(type, found == null ? NO_MODULE : found);
        // Only store the answer if the list did not change while it was computed.
        TYPE_INDEX.compareAndSet(this, index, new TypeIndex(current, next));
        return found;
    }

    private static final class TypeIndex {
        final List<Module> modules;
        final Map<Class<?>, Object> byType;
        TypeIndex(List<Module> modules, Map<Class<?>, Object> byType) { this.modules = modules; this.byType = byType; }
    }
}
