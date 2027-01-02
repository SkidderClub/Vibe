package dev.vibe.fabric;

import dev.vibe.fabric.module.SettingKeys;
import dev.vibe.fabric.module.Modules;
import dev.vibe.fabric.render.EspRenderer;
import dev.vibe.fabric.render.VisualWorld;
import dev.vibe.fabric.render.VisualOverlay;
import dev.vibe.fabric.render.VisualFeedback;
import dev.vibe.fabric.render.CameraControls;
import dev.vibe.fabric.render.WorldDecorations;
import dev.vibe.fabric.rotation.MoveFix;
import dev.vibe.fabric.screen.ClickGui;
import dev.vibe.fabric.screen.BoardGameScreen;
import dev.vibe.fabric.screen.FriendScreen;
import dev.vibe.fabric.screen.HudEditor;
import dev.vibe.fabric.screen.HudLayout;
import dev.vibe.fabric.screen.InventoryEditorScreen;
import dev.vibe.fabric.screen.KeybindScreen;
import dev.vibe.fabric.screen.VibeHome;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import java.nio.file.Path;
import java.util.Locale;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import com.mojang.blaze3d.platform.InputConstants;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class VibeFabric implements ClientModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("Vibe");
    public static final Modules MODULES = new Modules();
    public static final Path DIRECTORY = FabricLoader.getInstance().getConfigDir().resolve("vibe");
    public static final dev.vibe.identity.ClientIdentity IDENTITY = new dev.vibe.identity.ClientIdentity(
            FabricLoader.getInstance().getGameDir().toFile());
    public static final FriendRoster FRIENDS = new FriendRoster(DIRECTORY);
    public static final TargetRoster TARGETS = new TargetRoster(DIRECTORY);
    public static final ServerListHistory SERVER_HISTORY = new ServerListHistory(DIRECTORY);
    public static final HudLayout HUD = new HudLayout(MODULES.client);
    private static final ClientSettings CONFIG = new ClientSettings(DIRECTORY, HUD, new ClientSettings.Keybinds() {
        @Override public InputConstants.Key get(Modules.Module module) { return moduleKey(module); }
        @Override public void set(Modules.Module module, InputConstants.Key key) { setModuleKey(module, key); }
    }, MODULES.client::chatterEngine);
    private static final dev.vibe.config.OnlineConfigService ONLINE_CONFIGS = new dev.vibe.config.OnlineConfigService();
    public static final dev.vibe.fabric.command.FabricCommands COMMANDS = new dev.vibe.fabric.command.FabricCommands();
    public static final dev.vibe.fabric.miniblox.FabricMiniblox MINIBLOX = new dev.vibe.fabric.miniblox.FabricMiniblox(
            FabricLoader.getInstance().getGameDir());
    public static final dev.vibe.fabric.extension.ExtensionManager EXTENSIONS = new dev.vibe.fabric.extension.ExtensionManager(
            FabricLoader.getInstance().getGameDir(),
            MODULES,
            FabricLoader.getInstance().getModContainer("vibe").orElseThrow().getMetadata().getVersion().getFriendlyString());
    private static final EspRenderer ESP = new EspRenderer();
    public static final VisualWorld VISUAL_WORLD = new VisualWorld();
    public static final VisualFeedback VISUAL_FEEDBACK = new VisualFeedback();
    public static final CameraControls CAMERA = new CameraControls();
    public static final WorldDecorations DECORATIONS = new WorldDecorations();
    private static java.util.List<KeyMapping> keys = java.util.List.of();
    private static final java.util.Map<Modules.Module, KeyMapping> moduleKeys = new java.util.LinkedHashMap<>();
    private static final java.util.Map<Modules.Module, InputConstants.Key> startupKeys = new java.util.LinkedHashMap<>();
    private static boolean controlsReady;
    public static java.util.List<KeyMapping> keybinds() { return keys; }

    public static java.util.List<Modules.Module> bindableModules() {
        return MODULES.all.stream().filter(moduleKeys::containsKey).toList();
    }

    public static InputConstants.Key moduleKey(Modules.Module module) {
        var saved = startupKeys.get(module);
        if (saved != null) return saved;
        var binding = moduleKeys.get(module);
        return binding == null ? InputConstants.UNKNOWN : InputConstants.getKey(binding.saveString());
    }

    public static void clearModuleKey(InputConstants.Key key) {
        if (key.equals(InputConstants.UNKNOWN)) return;
        moduleKeys.values().stream().filter(binding -> binding.matches(key))
                .forEach(binding -> binding.setKey(InputConstants.UNKNOWN));
        SettingKeys.clear(key, MODULES);
        KeyMapping.resetMapping();
        Minecraft.getInstance().options.save();
    }

    public static String moduleKeyLabel(Modules.Module module) {
        var binding = moduleKeys.get(module);
        return binding == null || binding.isUnbound() ? "Unbound" : binding.getTranslatedKeyMessage().getString();
    }

    public static void setModuleKey(Modules.Module module, InputConstants.Key key) {
        var binding = moduleKeys.get(module);
        if (binding == null) return;
        if (!controlsReady) {
            startupKeys.put(module, key);
            return;
        }
        if (binding.matches(key)) return;
        binding.setKey(key);
        KeyMapping.resetMapping();
        Minecraft.getInstance().options.save();
    }

    @Override public void onInitializeClient() {
        dev.vibe.fabric.render.BuildPreview.register();
        dev.vibe.fabric.screen.WorldDownload.register();
        MODULES.movement.fly.rewound.registerPayloads();
        dev.vibe.fabric.miniblox.FabricMiniblox.registerPayload();
        MODULES.waifu.load(FabricLoader.getInstance().getGameDir());
        EXTENSIONS.load();
        EXTENSIONS.hudAddons().forEach(HUD::register);
        FRIENDS.load();
        TARGETS.load();
        MODULES.boardGames.load(DIRECTORY);
        KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("vibe", "client"));
        KeyMapping clickGui = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.vibe.clickgui", InputConstants.KEY_RSHIFT, category));
        KeyMapping hudEditor = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.vibe.hud_editor", InputConstants.KEY_H, category));
        KeyMapping keybindEditor = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("Keybind Editor", InputConstants.UNKNOWN.getValue(), category));
        KeyMapping bookmark = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.vibe.bookmark", InputConstants.UNKNOWN.getValue(), category));
        var freeLookKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.vibe.free_look", InputConstants.KEY_LALT, category));
        keys = java.util.List.of(clickGui, hudEditor, bookmark, freeLookKey);
        var moduleCategory = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("vibe", "modules"));
        for (var module : MODULES.all) if (module.enabled() != null) {
            int defaultKey = module == MODULES.movement.teleport.module ? InputConstants.KEY_G : InputConstants.UNKNOWN.getValue();
            moduleKeys.put(module, module == MODULES.visuals.freeLook ? freeLookKey
                    : KeyMappingHelper.registerKeyMapping(new KeyMapping(module.name(), defaultKey, moduleCategory)));
        }
        moduleKeys.put(MODULES.clickGui, clickGui);
        moduleKeys.put(MODULES.hudEditor, hudEditor);
        moduleKeys.put(MODULES.keybindEditor, keybindEditor);
        var actions = new java.util.LinkedHashMap<Modules.Module, java.util.function.Supplier<net.minecraft.client.gui.screens.Screen>>();
        actions.put(MODULES.inventoryEditor.module, () -> new InventoryEditorScreen(null));
        actions.put(MODULES.friendEditor, () -> new FriendScreen(null));
        actions.put(MODULES.client.statistics, () -> dev.vibe.fabric.screen.ToolScreen.statisticsScreen(null));
        actions.put(MODULES.client.configEditor, () -> dev.vibe.fabric.screen.ToolScreen.profilesScreen(null));
        actions.put(MODULES.nes.module, () -> new dev.vibe.fabric.screen.NesScreen(null, MODULES.nes));
        // A module that is switched on and off keeps its key for that.
        for (var module : EXTENSIONS.screenModules()) if (module.enabled() == null) actions.put(module, () -> EXTENSIONS.openScreen(module, null));
        for (var module : MODULES.boardGames.launchers())
            actions.put(module, () -> new BoardGameScreen(null, MODULES.boardGames.forModule(module)));
        for (var module : actions.keySet()) {
            moduleKeys.put(module, KeyMappingHelper.registerKeyMapping(
                    new KeyMapping(module.name(), InputConstants.UNKNOWN.getValue(), moduleCategory)));
        }
        var pearlBind = MODULES.combat.pearlBind;
        pearlBind.module.enabled().onChange(value -> {
            if ("On".equals(value)) pearlBind.activate(Minecraft.getInstance(), !CONFIG.loading());
        });
        CONFIG.load(MODULES);
        MODULES.interfaceLanguage.set(IDENTITY.getLanguage());
        MODULES.interfaceLanguage.onChange(IDENTITY::setLanguage);
        dev.vibe.language.LanguageManager.bind(MODULES.interfaceLanguage::value);
        for (var module : MODULES.all) if (module.enabled() != null && module != pearlBind.module) {
            module.enabled().onChange(value -> {
                if (module == MODULES.killsayModule()) MODULES.killsay.reset();
                if (CONFIG.loading()) return;
                var client = Minecraft.getInstance();
                boolean enabled = "On".equals(value);
                if (client.level != null) HUD.notifyToggle(module.name(), enabled);
                if (enabled && module == MODULES.iqZellen.module) MODULES.iqZellen.enabled(client);
                if (MODULES.toggleSound.active() || module == MODULES.toggleSound) playToggle(client, enabled);
            });
        }
        ClientLifecycleEvents.CLIENT_STARTED.register(client -> {
            dev.vibe.account.FabricAccounts.startCookieImporter();
            WorldClasses.load();
            // Fabric loads options.txt after mod initialization. Install the profile keys after that load.
            CONFIG.startProtocolProfiles();
            controlsReady = true;
            boolean saveOptions = false;
            if (!startupKeys.isEmpty()) {
                startupKeys.forEach((module, key) -> moduleKeys.get(module).setKey(key));
                startupKeys.clear();
                KeyMapping.resetMapping();
                saveOptions = true;
            }
            if (client.options.tutorialStep != net.minecraft.client.tutorial.TutorialSteps.NONE) {
                client.options.tutorialStep = net.minecraft.client.tutorial.TutorialSteps.NONE;
                client.getTutorial().setStep(net.minecraft.client.tutorial.TutorialSteps.NONE);
                saveOptions = true;
            }
            if (saveOptions) client.options.save();
        });
        ClientLifecycleEvents.CLIENT_STOPPING.register(HUD::stopMedia);
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> dev.vibe.account.FabricAccounts.stopCookieImporter());
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            MODULES.phone.close();
            MODULES.girlfriend.clear(client);
            dev.vibe.phone.FabricPhoneRenderer.INSTANCE.close(client);
        });
        ClientLifecycleEvents.CLIENT_STOPPING.register(dev.vibe.fabric.render.EspMaterials::close);
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            CONFIG.endHudPreview(MODULES, false);
            CONFIG.saveSession(MODULES);
        });
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            EXTENSIONS.shutdown();
            EXTENSIONS.close();
        });
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> ONLINE_CONFIGS.close());
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> MINIBLOX.close());
        ClientLifecycleEvents.CLIENT_STOPPING.register(dev.vibe.fabric.easter.FabricEasterEggs.INSTANCE::close);
        ClientLifecycleEvents.CLIENT_STOPPING.register(dev.vibe.fabric.screen.WaifuOverlay::release);
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> dev.vibe.fabric.screen.PracticeServer.shutdown());
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> dev.vibe.core.DiscordPresence.disable());
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> MODULES.statsChecker.save());
        ClientSendMessageEvents.COMMAND.register(MODULES.statsChecker::manualCommand);
        ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
            if (overlay) return true;
            String text = message.getString();
            return !MODULES.statsChecker.hideResponse(Minecraft.getInstance(), text) && !MODULES.rewoundPit.filterMessage(text);
        });
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay) {
                HUD.gameMessage(Minecraft.getInstance(), message);
                MODULES.hypixel.receiveChat(message.getString());
                MODULES.autoSeller.onMessage(message.getString());
                MODULES.boardGames.receive(message.getString());
            }
        });
        ClientReceiveMessageEvents.CHAT.register((message, signed, sender, boundType, receptionTimestamp) ->
                MODULES.boardGames.receive(message.getString(), sender == null ? null : sender.name()));
        ClientReceiveMessageEvents.CHAT.register((message, signed, sender, boundType, receptionTimestamp) ->
                MODULES.client.onChatMessage(Minecraft.getInstance(), message.getString()));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            dev.vibe.fabric.screen.PracticeServer.disconnected(handler.getServerData());
            MODULES.boardGames.disconnect();
            MODULES.autoFish.disconnected();
            MODULES.autoSeller.disconnected();
        });
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("vibe", "hud"), HUD::render);
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("vibe", "phone"), dev.vibe.phone.FabricPhoneRenderer.INSTANCE::render);
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("vibe", "esp"), ESP::hud);
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("vibe", "pitbot"), MODULES.hypixel::banner);
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("vibe", "arrows"), VisualOverlay::arrows);
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("vibe", "hitmarker"), VISUAL_FEEDBACK::hud);
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("vibe", "debug_info"), dev.vibe.fabric.screen.DebugInfoHud::render);
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("vibe", "extensions"), EXTENSIONS::renderHud);
        ClientTickEvents.START_CLIENT_TICK.register(client -> {
            MODULES.targets.tick(client);
            MODULES.combat.killAura.pauseInGui(client);
            MoveFix.tick(client);
            MODULES.combat.autoTotem.tick(client);
            MODULES.combat.surround.prepare(client);
            MODULES.combat.crystalAura.prepare(client);
            MODULES.builder.prepare(client);
            MODULES.bambooPlanter.prepare(client);
            MODULES.combat.anchorAura.prepare(client);
            MODULES.combat.surroundBreaker.prepare(client);
            MODULES.autoFarm.prepare(client);
            MODULES.autoBreeder.prepare(client);
            MODULES.animalHarvester.prepare(client);
            MODULES.areaMiner.prepare(client);
            MODULES.autoSeller.prepare(client);
            MODULES.world.inventory.chestAura.prepare(client);
            MODULES.movement.elytraSwap.tick(client);
            EXTENSIONS.tickStart();
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            dev.vibe.fabric.screen.PracticeServer.tick(client);
            dev.vibe.fabric.render.LavaOpacity.tick(client);
            MODULES.hypixel.tick(client);
            MODULES.statsChecker.tick(client);
            MODULES.rewoundPit.tick(client);
            MODULES.rewoundPit.interact();
            MODULES.world.tick(client);
            MODULES.movement.tick(client);
            MODULES.targets.simulation.tick(client);
            MODULES.combat.tick(client);
            MODULES.bambooPlanter.place(client);
            MODULES.client.tick(client);
            MODULES.autoFish.tick(client);
            MODULES.autoSeller.tick(client);
            MODULES.nameProtect.tick(client);
            MODULES.debugInfo.tick(client);
            SERVER_HISTORY.tick(client);
            MODULES.meme.tick(client);
            MODULES.pets.tick(client);
            MODULES.phone.tick(client);
            MODULES.girlfriend.tick(client);
            MODULES.nes.tick();
            MODULES.boardGames.tick();
            MODULES.waifu.tick();
            MODULES.discord.tick(client);
            ESP.tick(client);
            VISUAL_WORLD.tick(client);
            VISUAL_FEEDBACK.tick(client);
            if (MODULES.visuals.freeLookHold.on()) {
                while (freeLookKey.consumeClick()) { }
                boolean active = client.player != null && (client.gui.screen() != null ? MODULES.visuals.freeLook.active()
                        : !freeLookKey.isUnbound() && freeLookKey.isDown() && client.isWindowActive() && client.mouseHandler.isMouseGrabbed());
                MODULES.visuals.freeLook.enabled().set(active ? "On" : "Off");
            }
            CAMERA.tick(client);
            DECORATIONS.tick(client);
            COMMANDS.tick(client);
            MINIBLOX.tick(client);
            EXTENSIONS.tickEnd(client);
            dev.vibe.fabric.easter.FabricEasterEggs.INSTANCE.tick(client);
            CONFIG.tickSession(MODULES);

            HUD.tick(client);
            if (client.gui.screen() == null) {
                boolean changed = false;
                for (var entry : moduleKeys.entrySet()) {
                    if (entry.getKey().enabled() == null) continue;
                    while (entry.getValue().consumeClick()) {
                        if (entry.getKey() == MODULES.visuals.freeLook && (client.player == null || MODULES.visuals.freeLookHold.on())) continue;
                        if (entry.getKey() == MODULES.meme.wheel) MODULES.meme.openWheel(client);
                        else entry.getKey().enabled().adjust(1);
                        changed = true;
                    }
                }
                if (changed) saveSettings();
            }
            SettingKeys.tick(MODULES, client.gui.screen() == null, (module, target) -> {
                var option = target.option();
                boolean list = option.multi();
                HUD.notice("setting/" + module.key() + "/" + option.label(), module.name(),
                        (list ? target.choice() : option.label()) + ": " + (list ? option.selected(target.choice()) ? "On" : "Off" : option.display()));
                saveSettings();
            });
            while (bookmark.consumeClick()) HUD.bookmark();
            while (hudEditor.consumeClick()) {
                if (client.gui.screen() instanceof HudEditor editor) editor.onClose();
                else if (client.gui.screen() == null) client.gui.setScreen(HudEditor.create(null));
            }
            while (clickGui.consumeClick()) {
                if (client.gui.screen() instanceof ClickGui screen) screen.onClose();
                else if (client.gui.screen() == null || client.gui.screen() instanceof VibeHome) client.gui.setScreen(new ClickGui(client.gui.screen()));
            }
            while (keybindEditor.consumeClick()) {
                if (client.gui.screen() == null) client.gui.setScreen(new KeybindScreen(null));
            }
            actions.forEach((module, screen) -> {
                while (moduleKeys.get(module).consumeClick()) {
                    if (client.gui.screen() != null) continue;
                    var next = screen.get();
                    if (next != null) client.gui.setScreen(next);
                }
            });
        });
        LevelRenderEvents.BEFORE_GIZMOS.register(ESP::submit);
        LevelRenderEvents.BEFORE_GIZMOS.register(MODULES.pets::submit);
        LevelRenderEvents.BEFORE_GIZMOS.register(MODULES.girlfriend::submit);
        LevelRenderEvents.BEFORE_GIZMOS.register(MODULES.combat.backtrack::submit);
        LevelRenderEvents.BEFORE_GIZMOS.register(VISUAL_WORLD::submit);
        LevelRenderEvents.BEFORE_GIZMOS.register(VISUAL_FEEDBACK::submit);
        LevelRenderEvents.BEFORE_GIZMOS.register(CAMERA::submit);
        LevelRenderEvents.BEFORE_GIZMOS.register(DECORATIONS::submit);
        LevelRenderEvents.BEFORE_GIZMOS.register(context -> {
            // Without a collector of its own, this frame's shapes are dropped.
            try (var collector = context.levelRenderer().collectPerFrameRenderThreadGizmos()) {
                MODULES.movement.render();
                MODULES.autoFarm.render();
                MODULES.areaMiner.render(Minecraft.getInstance());
                MODULES.combat.render(Minecraft.getInstance());
                MODULES.world.render();
                MODULES.hypixel.renderWorld();
                MODULES.targets.render();
                MODULES.client.border.render();
            }
            EXTENSIONS.renderWorld(context);
        });
        LOGGER.info("Vibe {} loaded", FabricLoader.getInstance().getModContainer("vibe").orElseThrow().getMetadata().getVersion().getFriendlyString());
    }

    /** Opens what an extension registered for this module. */
    public static void openModuleScreen(Modules.Module module, net.minecraft.client.gui.screens.Screen parent) {
        var screen = EXTENSIONS.openScreen(module, parent);
        if (screen != null) Minecraft.getInstance().gui.setScreen(screen);
    }

    public static void saveSettings() { CONFIG.save(MODULES); }

    private static void playToggle(Minecraft client, boolean enabled) {
        float volume = MODULES.toggleSoundVolume.number() / 100f;
        if (volume <= 0) return;
        String style = MODULES.toggleSoundStyle.value().toLowerCase(Locale.ROOT);
        var id = Identifier.fromNamespaceAndPath("vibe", "toggle." + style + (enabled ? ".on" : ".off"));
        var cue = new SimpleSoundInstance(id, SoundSource.MASTER, volume, 1, RandomSource.create(),
                false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true);
        client.execute(() -> client.getSoundManager().play(cue));
    }
    public static java.util.List<String> profiles() throws java.io.IOException { return CONFIG.profiles(); }
    public static java.util.List<String> hudProfiles() throws java.io.IOException { return CONFIG.hudProfiles(); }
    public static void saveHudProfile(String name) throws java.io.IOException { CONFIG.saveHudProfile(MODULES, name); }
    public static com.google.gson.JsonObject hudProfile(String name) throws java.io.IOException { return CONFIG.readHudProfile(name); }
    public static void previewHud(com.google.gson.JsonObject profile) throws java.io.IOException {
        CONFIG.previewHud(MODULES, profile);
        Minecraft.getInstance().gui.hud.getChat().rescaleChat();
    }
    public static void withHud(com.google.gson.JsonObject profile, Runnable action) throws java.io.IOException {
        CONFIG.withHud(MODULES, profile, action);
    }
    public static void endHudPreview(boolean keep) {
        CONFIG.endHudPreview(MODULES, keep);
        Minecraft.getInstance().gui.hud.getChat().rescaleChat();
    }
    public static void deleteHudProfile(String name) throws java.io.IOException { CONFIG.deleteHudProfile(name); }
    public static boolean renameHudProfile(String from, String to) throws java.io.IOException { return CONFIG.renameHudProfile(from, to); }
    public static boolean openHudProfilesDirectory() { return openFolder(CONFIG.hudProfilesDirectory()); }
    public static String activeProfile() { return CONFIG.activeName(); }
    public static Path configDirectory() { return CONFIG.directory(); }
    public static dev.vibe.config.OnlineConfigService onlineConfigs() { return ONLINE_CONFIGS; }
    public static ClientSettings.ProfileInfo profileInfo(String name) { return CONFIG.profileInfo(name); }
    public static void saveProfile(String name) throws java.io.IOException { CONFIG.saveProfile(MODULES, name); }
    public static void loadProfile(String name) throws java.io.IOException { CONFIG.loadProfile(MODULES, name); }
    public static boolean loadProfile(String name, boolean withKeybinds, boolean withVisuals) throws java.io.IOException {
        return CONFIG.loadProfile(MODULES, name, withKeybinds, withVisuals);
    }
    public static boolean loadOnlineProfile(String name, com.google.gson.JsonObject root, boolean withKeybinds, boolean withVisuals) {
        return CONFIG.loadOnline(MODULES, name, root, withKeybinds, withVisuals);
    }

    public static ClientSettings.OnlineLoadResult loadOnlineProfileWithReport(String name, com.google.gson.JsonObject root,
                                                                            boolean withKeybinds, boolean withVisuals) {
        return CONFIG.loadOnlineWithReport(MODULES, name, root, withKeybinds, withVisuals);
    }
    public static void deleteProfile(String name) throws java.io.IOException { CONFIG.deleteProfile(name); }
    public static boolean renameProfile(String from, String to) throws java.io.IOException { return CONFIG.renameProfile(from, to); }
    public static boolean openConfigDirectory() { return openFolder(CONFIG.directory()); }
    public static java.util.List<String> extensionStatus() { return EXTENSIONS.getStatus(); }

    public static boolean openFolder(Path directory) {
        if (directory == null) return false;
        try { java.nio.file.Files.createDirectories(directory); }
        catch (java.io.IOException ignored) { return false; }
        java.io.File target;
        try { target = directory.toFile().getCanonicalFile(); }
        catch (java.io.IOException ignored) { target = directory.toFile().getAbsoluteFile(); }
        boolean windows = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
        if (windows) {
            try {
                String winDir = System.getenv("WINDIR");
                java.io.File explorer = winDir == null || winDir.isBlank() ? null : new java.io.File(winDir, "explorer.exe");
                String exe = explorer != null && explorer.isFile() ? explorer.getAbsolutePath() : "explorer.exe";
                new ProcessBuilder(exe, target.getAbsolutePath()).start();
                return true;
            } catch (Exception ignored) { }
        }
        try {
            if (java.awt.Desktop.isDesktopSupported() && java.awt.Desktop.getDesktop().isSupported(java.awt.Desktop.Action.OPEN)) {
                java.awt.Desktop.getDesktop().open(target);
                return true;
            }
        } catch (Exception ignored) { }
        if (windows) {
            try {
                new ProcessBuilder("cmd.exe", "/c", "start", "\"\"", target.getAbsolutePath()).start();
                return true;
            } catch (Exception ignored) { }
        }
        return false;
    }
}
