package dev.vibe;

import dev.vibe.account.AccountManager;
import dev.vibe.combat.CombatTimerAccess;
import dev.vibe.command.CommandManager;
import dev.vibe.config.VibeConfig;
import dev.vibe.event.ClientEvents;
import dev.vibe.event.GuiButtonLocalizationEvents;
import dev.vibe.event.MainMenuEvents;
import dev.vibe.event.ReconnectEvents;
import dev.vibe.extension.ExtensionManager;
import dev.vibe.friend.FriendManager;
import dev.vibe.hud.HudManager;
import dev.vibe.identity.ClientIdentity;
import dev.vibe.language.LanguageManager;
import dev.vibe.module.Module;
import dev.vibe.module.ModuleManager;
import dev.vibe.module.impl.client.ClickGuiModule;
import dev.vibe.module.impl.client.LanguageModule;
import dev.vibe.script.ScriptRuntime;
import dev.vibe.statistics.StatisticsService;
import dev.vibe.target.TargetManager;
import dev.vibe.ui.clickgui.AugustusImGui;
import dev.vibe.ui.clickgui.VibeClickGui;
import dev.vibe.ui.render.AnimationItemRenderer;
import java.io.File;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.IReloadableResourceManager;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import org.lwjgl.opengl.Display;

@Mod(modid = Vibe.MOD_ID, name = Vibe.FORGE_NAME, version = Vibe.VERSION, clientSideOnly = true, acceptedMinecraftVersions = "[1.8.9]")
public final class Vibe {

    public static final String MOD_ID = "clientcore";
    public static final String NAME = "Vibe";
    public static final String FORGE_NAME = "Client Core";
    public static final String VERSION = BuildInfo.VERSION;

    private static Vibe instance;

    static {
        LanguageManager.bind(() -> {
            Vibe client = getInstance();
            if (client == null) return "English";
            if (client.moduleManager == null) {
                return client.identity == null ? "English" : client.identity.getLanguage();
            }
            LanguageModule language = client.moduleManager.getModule(LanguageModule.class);
            return language == null ? "English" : language.getLanguage().getValue();
        });
    }

    private final Minecraft minecraft = Minecraft.getMinecraft();
    private ModuleManager moduleManager;
    private VibeConfig config;
    private final dev.vibe.config.OnlineConfigService onlineConfigs = new dev.vibe.config.OnlineConfigService();
    private CommandManager commandManager;
    private HudManager hudManager;
    private VibeClickGui clickGuiScreen;
    private ClientIdentity identity;
    private FriendManager friendManager;
    private TargetManager targetManager;
    private ScriptRuntime scriptRuntime;
    private AccountManager accountManager;
    private dev.vibe.server.ServerBrowserEvents serverBrowser;
    private StatisticsService statistics;
    private ExtensionManager extensions;
    private boolean extensionLoading;
    private final dev.vibe.feedback.ModuleFeedback feedback = new dev.vibe.feedback.ModuleFeedback();
    private int loadedModuleCount;
    private int loadedSettingCount;

    public static Vibe getInstance() {
        return instance;
    }

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        instance = this;
        org.apache.logging.log4j.LogManager.getLogger("Vibe")
                .info("Runtime: {}", dev.vibe.core.PlatformSupport.describe());
        // A timer-owned combat module can be enabled in the active profile.
        // Restore vanilla timing before config restoration and before a world
        // exists so a previous session can never start the client frozen.
        CombatTimerAccess.resetVanillaTimer();
        accountManager = new AccountManager(minecraft, new File(minecraft.mcDataDir, "vibe/accounts").toPath());
        serverBrowser = new dev.vibe.server.ServerBrowserEvents(minecraft, new File(minecraft.mcDataDir, "vibe/server-results.json").toPath());
        statistics = new StatisticsService(minecraft, new File(minecraft.mcDataDir, "vibe/statistics").toPath());
        statistics.recordLaunch();
        config = new VibeConfig(event.getModConfigurationDirectory());
        identity = new ClientIdentity(minecraft.mcDataDir);
        friendManager = new FriendManager(event.getModConfigurationDirectory());
        targetManager = new TargetManager(event.getModConfigurationDirectory());
        hudManager = new HudManager(event.getModConfigurationDirectory());
        moduleManager = new ModuleManager();
        scriptRuntime = new ScriptRuntime(minecraft.mcDataDir);
        LanguageModule language = moduleManager.getModule(LanguageModule.class);
        if (language != null) language.getLanguage().setValue(identity.getLanguage());
        commandManager = new CommandManager();
        updateWindowTitle();
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        ((IReloadableResourceManager) minecraft.getResourceManager()).registerReloadListener(AugustusImGui::resourcesReloaded);
        ClientEvents events = new ClientEvents();
        MinecraftForge.EVENT_BUS.register(events);
        MinecraftForge.EVENT_BUS.register(new dev.vibe.network.RewoundPitEvents());
        MinecraftForge.EVENT_BUS.register(new MainMenuEvents());
        MinecraftForge.EVENT_BUS.register(serverBrowser);
        FMLCommonHandler.instance().bus().register(serverBrowser);
        MinecraftForge.EVENT_BUS.register(new GuiButtonLocalizationEvents());
        ReconnectEvents reconnect = new ReconnectEvents();
        MinecraftForge.EVENT_BUS.register(reconnect);
        MinecraftForge.EVENT_BUS.register(new dev.vibe.event.ChestControlsEvents());
        FMLCommonHandler.instance().bus().register(reconnect);
        FMLCommonHandler.instance().bus().register(events);
        extensions = new ExtensionManager(minecraft.mcDataDir, moduleManager, statistics,
                MinecraftForge.EVENT_BUS, FMLCommonHandler.instance().bus());
        extensionLoading = true;
        try { extensions.load(); }
        finally { extensionLoading = false; }

        config.load(moduleManager);
        // Script modules are registered after the normal profile is loaded,
        // so a broken or removed .java file can never prevent Vibe itself
        // from starting. The runtime retains Raven's source-level API.
        scriptRuntime.reload();
        config.restoreSession(moduleManager);
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try { config.saveSession(moduleManager); }
            finally {
                try {
                    dev.vibe.module.impl.client.RawMouseInputModule rawMouse = moduleManager.getModule(dev.vibe.module.impl.client.RawMouseInputModule.class);
                    if (rawMouse != null) rawMouse.shutdown();
                } finally {
                    try { extensions.shutdown(); } finally { serverBrowser.shutdown(); }
                }
            }
        }, "Vibe-Shutdown"));
        feedback.start();
        refreshLoadedCounts();
        LanguageModule language = moduleManager.getModule(LanguageModule.class);
        if (language != null) identity.setLanguage(language.getLanguage().getValue());
        AnimationItemRenderer.install(minecraft);
        AugustusImGui.prepare();
        updateWindowTitle();
    }

    public void openClickGui() {
        ClickGuiModule clickGui = moduleManager == null ? null
                : moduleManager.getModule(ClickGuiModule.class);
        if (clickGui != null) clickGui.setEnabled(true);
        // Keep each workspace's category, expanded settings and scroll positions for this session.
        if(clickGuiScreen==null)clickGuiScreen=new VibeClickGui();
        minecraft.displayGuiScreen(clickGuiScreen);
    }

    public boolean isClickGuiPressed() {
        // ClickGUI binding belongs solely to the ClickGUI module.  Keeping a
        // second hard-coded Forge key binding here caused Right Shift to keep
        // opening the GUI after the module had been rebound.
        return false;
    }

    public ModuleManager getModuleManager() {
        return moduleManager;
    }
    public dev.vibe.feedback.ModuleFeedback getFeedback() { return feedback; }

    public VibeConfig getConfig() {
        return config;
    }

    public dev.vibe.config.OnlineConfigService getOnlineConfigs() { return onlineConfigs; }

    public CommandManager getCommandManager() {
        return commandManager;
    }

    public HudManager getHudManager() {
        return hudManager;
    }

    public ClientIdentity getIdentity() {
        return identity;
    }

    public FriendManager getFriendManager() { return friendManager; }
    public TargetManager getTargetManager() { return targetManager; }
    public ScriptRuntime getScriptRuntime() { return scriptRuntime; }
    public AccountManager getAccountManager() { return accountManager; }
    public dev.vibe.server.ServerBrowserEvents getServerBrowser() { return serverBrowser; }
    public StatisticsService getStatistics() { return statistics; }
    public ExtensionManager getExtensions() { return extensions; }
    public boolean isExtensionLoading() { return extensionLoading; }

    /** Snapshot shown on the menu; recalculated after every client startup. */
    public void refreshLoadedCounts() {
        if (moduleManager == null) { loadedModuleCount = loadedSettingCount = 0; return; }
        loadedModuleCount = moduleManager.getModules().size();
        int settings = 0;
        for (Module module : moduleManager.getModules()) settings += module.getSettings().size();
        loadedSettingCount = settings;
    }

    public int getLoadedModuleCount() { return loadedModuleCount; }
    public int getLoadedSettingCount() { return loadedSettingCount; }
    public String getLoadedCountsText() { return loadedModuleCount + " modules and " + loadedSettingCount + " settings loaded"; }

    public void updateWindowTitle() {
        if (!Display.isCreated()) {
            return;
        }
        String tag = identity != null && identity.isConfigured() ? identity.getGamertag() : "Gamertag";
        Display.setTitle(NAME + " - " + VERSION + " - " + tag);
    }

    public Minecraft getMinecraft() {
        return minecraft;
    }
}
