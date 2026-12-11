package dev.vibe.fabric;

import dev.vibe.fabric.module.Modules;
import dev.vibe.fabric.render.EspRenderer;
import dev.vibe.fabric.render.VisualWorld;
import dev.vibe.fabric.render.VisualOverlay;
import dev.vibe.fabric.render.VisualFeedback;
import dev.vibe.fabric.render.CameraControls;
import dev.vibe.fabric.render.WorldDecorations;
import dev.vibe.fabric.render.FabricModels;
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
    public static final ServerListHistory SERVER_HISTORY = new ServerListHistory(DIRECTORY);
    public static final HudLayout HUD = new HudLayout();
    private static final ClientSettings CONFIG = new ClientSettings(DIRECTORY, HUD);
    private static final EspRenderer ESP = new EspRenderer();
    public static final VisualWorld VISUAL_WORLD = new VisualWorld();
    public static final VisualFeedback VISUAL_FEEDBACK = new VisualFeedback();
    public static final CameraControls CAMERA = new CameraControls();
    public static final WorldDecorations DECORATIONS = new WorldDecorations();
    public static final FabricModels MODELS = new FabricModels();
    private static java.util.List<KeyMapping> keys = java.util.List.of();
    private static final java.util.Map<Modules.Module, KeyMapping> moduleKeys = new java.util.LinkedHashMap<>();
    public static java.util.List<KeyMapping> keybinds() { return keys; }

    public static java.util.List<Modules.Module> bindableModules() {
        return MODULES.all.stream().filter(moduleKeys::containsKey).toList();
    }

    public static InputConstants.Key moduleKey(Modules.Module module) {
        var binding = moduleKeys.get(module);
        return binding == null ? InputConstants.UNKNOWN : InputConstants.getKey(binding.saveString());
    }

    public static void clearModuleKey(InputConstants.Key key) {
        if (key.equals(InputConstants.UNKNOWN)) return;
        moduleKeys.values().stream().filter(binding -> binding.matches(key))
                .forEach(binding -> binding.setKey(InputConstants.UNKNOWN));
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
        binding.setKey(key);
        KeyMapping.resetMapping();
        Minecraft.getInstance().options.save();
    }

    @Override public void onInitializeClient() {
        MODULES.waifu.load(FabricLoader.getInstance().getGameDir());
        CONFIG.load(MODULES);
        MODULES.interfaceLanguage.set(IDENTITY.getLanguage());
        MODULES.interfaceLanguage.onChange(IDENTITY::setLanguage);
        dev.vibe.language.LanguageManager.bind(MODULES.interfaceLanguage::value);
        FRIENDS.load();
        MODULES.boardGames.load(DIRECTORY);
        for (var module : MODULES.all) if (module.enabled() != null) {
            module.enabled().onChange(value -> {
                if (module == MODULES.killsayModule()) MODULES.killsay.reset();
                if (CONFIG.loading()) return;
                var client = Minecraft.getInstance();
                boolean enabled = "On".equals(value);
                if (client.level != null) HUD.notifyToggle(module.name(), enabled);
                if (MODULES.toggleSound.active() || module == MODULES.toggleSound) playToggle(client, enabled);
            });
        }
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
        for (var module : MODULES.boardGames.launchers())
            actions.put(module, () -> new BoardGameScreen(null, MODULES.boardGames.forModule(module)));
        for (var module : actions.keySet()) {
            moduleKeys.put(module, KeyMappingHelper.registerKeyMapping(
                    new KeyMapping(module.name(), InputConstants.UNKNOWN.getValue(), moduleCategory)));
        }
        ClientLifecycleEvents.CLIENT_STOPPING.register(HUD::stopMedia);
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> MODELS.close());
        ClientLifecycleEvents.CLIENT_STOPPING.register(dev.vibe.fabric.screen.WaifuOverlay::release);
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> dev.vibe.core.DiscordPresence.disable());
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay) {
                HUD.gameMessage(Minecraft.getInstance(), message);
                MODULES.boardGames.receive(message.getString());
            }
        });
        ClientReceiveMessageEvents.CHAT.register((message, signed, sender, boundType, receptionTimestamp) ->
                MODULES.boardGames.receive(message.getString(), sender == null ? null : sender.name()));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            MODULES.boardGames.disconnect();
            MODULES.autoFish.disconnected();
        });
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("vibe", "hud"), HUD::render);
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("vibe", "arrows"), VisualOverlay::arrows);
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("vibe", "hitmarker"), VISUAL_FEEDBACK::hud);
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("vibe", "debug_info"), dev.vibe.fabric.screen.DebugInfoHud::render);
        ClientTickEvents.START_CLIENT_TICK.register(MoveFix::tick);
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            MODULES.world.tick(client);
            MODULES.movement.tick(client);
            MODULES.combat.tick(client);
            MODULES.client.tick(client);
            MODULES.autoFish.tick(client);
            MODULES.nameProtect.tick(client);
            MODULES.debugInfo.tick(client);
            SERVER_HISTORY.tick(client);
            MODULES.meme.tick(client);
            MODULES.boardGames.tick();
            MODULES.waifu.tick();
            MODULES.discord.tick(client);
            ESP.tick(client);
            VISUAL_WORLD.tick(client);
            VISUAL_FEEDBACK.tick(client);
            if (MODULES.visuals.freeLookHold.on()) {
                while (freeLookKey.consumeClick()) { }
                boolean active = !freeLookKey.isUnbound() && freeLookKey.isDown() && client.player != null
                        && client.gui.screen() == null && client.isWindowActive() && client.mouseHandler.isMouseGrabbed();
                MODULES.visuals.freeLook.enabled().set(active ? "On" : "Off");
            }
            CAMERA.tick(client);
            DECORATIONS.tick(client);
            MODELS.tick(client);

            HUD.tick(client);
            if (client.gui.screen() == null) {
                boolean changed = false;
                for (var entry : moduleKeys.entrySet()) {
                    if (entry.getKey().enabled() == null) continue;
                    while (entry.getValue().consumeClick()) {
                        if (entry.getKey() == MODULES.visuals.freeLook && (client.player == null || MODULES.visuals.freeLookHold.on())) continue;
                        entry.getKey().enabled().adjust(1);
                        changed = true;
                    }
                }
                if (changed) saveSettings();
            }
            while (bookmark.consumeClick()) HUD.bookmark();
            while (hudEditor.consumeClick()) {
                if (client.gui.screen() instanceof HudEditor editor) editor.onClose();
                else if (client.gui.screen() == null) client.gui.setScreen(new HudEditor(null));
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
                    if (client.gui.screen() == null) client.gui.setScreen(screen.get());
                }
            });
        });
        LevelRenderEvents.BEFORE_GIZMOS.register(ESP::submit);
        LevelRenderEvents.BEFORE_GIZMOS.register(VISUAL_WORLD::submit);
        LevelRenderEvents.BEFORE_GIZMOS.register(VISUAL_FEEDBACK::submit);
        LevelRenderEvents.BEFORE_GIZMOS.register(CAMERA::submit);
        LevelRenderEvents.BEFORE_GIZMOS.register(DECORATIONS::submit);
        LevelRenderEvents.BEFORE_GIZMOS.register(context -> {
            MODULES.movement.render();
            MODULES.combat.render(Minecraft.getInstance());
            MODULES.world.render();
            MODULES.targets.render();
        });
        LOGGER.info("Vibe {} loaded", FabricLoader.getInstance().getModContainer("vibe").orElseThrow().getMetadata().getVersion().getFriendlyString());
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
    public static void saveProfile(String name) throws java.io.IOException { CONFIG.saveProfile(MODULES, name); }
    public static void loadProfile(String name) throws java.io.IOException { CONFIG.loadProfile(MODULES, name); }
    public static void deleteProfile(String name) throws java.io.IOException { CONFIG.deleteProfile(name); }
}
