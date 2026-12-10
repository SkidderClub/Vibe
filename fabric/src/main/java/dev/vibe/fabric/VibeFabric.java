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
import dev.vibe.fabric.screen.HudEditor;
import dev.vibe.fabric.screen.HudLayout;
import dev.vibe.fabric.screen.VibeHome;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import java.nio.file.Path;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.client.Minecraft;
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
    private static KeyMapping freeLookKey;

    public static boolean freeLookKeyDown() { return freeLookKey != null && freeLookKey.isDown(); }
    public static boolean freeLookUnbound() { return freeLookKey == null || freeLookKey.isUnbound(); }

    public static java.util.List<KeyMapping> keybinds() { return keys; }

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
        CONFIG.load(MODULES);
        MODULES.interfaceLanguage.set(IDENTITY.getLanguage());
        MODULES.interfaceLanguage.onChange(IDENTITY::setLanguage);
        dev.vibe.language.LanguageManager.bind(MODULES.interfaceLanguage::value);
        FRIENDS.load();
        for (var module : MODULES.all) if (module.enabled() != null) {
            module.enabled().onChange(value -> {
                if (net.minecraft.client.Minecraft.getInstance().level != null) HUD.notifyToggle(module.name(), "On".equals(value));
            });
        }
        KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("vibe", "client"));
        KeyMapping clickGui = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.vibe.clickgui", InputConstants.KEY_RSHIFT, category));
        KeyMapping hudEditor = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.vibe.hud_editor", InputConstants.KEY_H, category));
        KeyMapping bookmark = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.vibe.bookmark", InputConstants.UNKNOWN.getValue(), category));
        freeLookKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.vibe.free_look", InputConstants.UNKNOWN.getValue(), category));
        keys = java.util.List.of(clickGui, hudEditor, bookmark, freeLookKey);
        var moduleCategory = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("vibe", "modules"));
        for (var module : MODULES.all) if (module.enabled() != null) moduleKeys.put(module,
                KeyMappingHelper.registerKeyMapping(new KeyMapping(module.name(), InputConstants.UNKNOWN.getValue(), moduleCategory)));
        ClientLifecycleEvents.CLIENT_STOPPING.register(HUD::stopMedia);
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> MODELS.close());
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay) HUD.gameMessage(Minecraft.getInstance(), message);
        });
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("vibe", "hud"), HUD::render);
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("vibe", "arrows"), VisualOverlay::arrows);
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("vibe", "hitmarker"), VISUAL_FEEDBACK::hud);
        ClientTickEvents.START_CLIENT_TICK.register(MoveFix::tick);
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            ESP.tick(client);
            VISUAL_WORLD.tick(client);
            VISUAL_FEEDBACK.tick(client);
            while (freeLookKey.consumeClick()) if (MODULES.visuals.freeLook.active() && !MODULES.visuals.freeLookHold.on()) CAMERA.toggleLook();
            CAMERA.tick(client);
            DECORATIONS.tick(client);
            MODELS.tick(client);

            HUD.tick(client);
            if (client.gui.screen() == null) {
                boolean changed = false;
                for (var entry : moduleKeys.entrySet()) while (entry.getValue().consumeClick()) {
                    entry.getKey().enabled().adjust(1);
                    changed = true;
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
        });
        LevelRenderEvents.BEFORE_GIZMOS.register(ESP::submit);
        LevelRenderEvents.BEFORE_GIZMOS.register(VISUAL_WORLD::submit);
        LevelRenderEvents.BEFORE_GIZMOS.register(VISUAL_FEEDBACK::submit);
        LevelRenderEvents.BEFORE_GIZMOS.register(CAMERA::submit);
        LevelRenderEvents.BEFORE_GIZMOS.register(DECORATIONS::submit);
        LOGGER.info("Vibe {} loaded", FabricLoader.getInstance().getModContainer("vibe").orElseThrow().getMetadata().getVersion().getFriendlyString());
    }

    public static void saveSettings() { CONFIG.save(MODULES); }
    public static java.util.List<String> profiles() throws java.io.IOException { return CONFIG.profiles(); }
    public static void saveProfile(String name) throws java.io.IOException { CONFIG.saveProfile(MODULES, name); }
    public static void loadProfile(String name) throws java.io.IOException { CONFIG.loadProfile(MODULES, name); }
    public static void deleteProfile(String name) throws java.io.IOException { CONFIG.deleteProfile(name); }
}
