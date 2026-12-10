package dev.vibe.fabric;

import dev.vibe.fabric.module.Modules;
import dev.vibe.fabric.render.EspRenderer;
import dev.vibe.fabric.rotation.MoveFix;
import dev.vibe.fabric.screen.ClickGui;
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
    private static final ClientSettings CONFIG = new ClientSettings(DIRECTORY);
    private static final EspRenderer ESP = new EspRenderer();

    @Override public void onInitializeClient() {
        CONFIG.load(MODULES);
        KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("vibe", "client"));
        KeyMapping clickGui = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.vibe.clickgui", InputConstants.KEY_RSHIFT, category));
        ClientTickEvents.START_CLIENT_TICK.register(MoveFix::tick);
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            ESP.tick(client);
            while (clickGui.consumeClick()) {
                if (client.gui.screen() instanceof ClickGui screen) screen.onClose();
                else if (client.gui.screen() == null) client.gui.setScreen(new ClickGui(null));
            }
        });
        LevelRenderEvents.BEFORE_GIZMOS.register(ESP::submit);
        LOGGER.info("Vibe {} loaded", FabricLoader.getInstance().getModContainer("vibe").orElseThrow().getMetadata().getVersion().getFriendlyString());
    }

    public static void saveSettings() { CONFIG.save(MODULES); }
}
