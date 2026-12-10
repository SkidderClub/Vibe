package dev.vibe.fabric;

import dev.vibe.fabric.module.Modules;
import dev.vibe.fabric.render.EspRenderer;
import dev.vibe.fabric.rotation.MoveFix;
import dev.vibe.fabric.screen.ClickGui;
import dev.vibe.fabric.screen.HudEditor;
import dev.vibe.fabric.screen.HudLayout;
import dev.vibe.fabric.screen.VibeHome;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import java.nio.file.Path;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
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
    public static final HudLayout HUD = new HudLayout();
    private static final ClientSettings CONFIG = new ClientSettings(DIRECTORY, HUD);
    private static final EspRenderer ESP = new EspRenderer();

    @Override public void onInitializeClient() {
        CONFIG.load(MODULES);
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
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("vibe", "hud"), HUD::render);
        ClientTickEvents.START_CLIENT_TICK.register(MoveFix::tick);
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            ESP.tick(client);
            HUD.tick(client);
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
        LOGGER.info("Vibe {} loaded", FabricLoader.getInstance().getModContainer("vibe").orElseThrow().getMetadata().getVersion().getFriendlyString());
    }

    public static void saveSettings() { CONFIG.save(MODULES); }
}
