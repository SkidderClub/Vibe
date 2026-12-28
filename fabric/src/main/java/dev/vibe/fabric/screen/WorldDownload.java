package dev.vibe.fabric.screen;

import com.j0ker2j0ker.swd.client.download.SaveManager;
import com.j0ker2j0ker.swd.client.screen.SwdConfigScreen;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.SpriteIconButton;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;

/** Puts Simple World Downloader into Vibe's Esc menu. The mod can be missing or switched off. */
public final class WorldDownload {
    private static final boolean INSTALLED = FabricLoader.getInstance().isModLoaded("swd");
    private WorldDownload() { }

    /** Hides the two unlabeled icons of the mod, which do the same as Vibe's buttons. */
    public static void register() {
        if (INSTALLED) ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (!(screen instanceof PauseScreen)) return;
            for (var widget : Screens.getWidgets(screen))
                if (widget instanceof SpriteIconButton && widget.getMessage().getString().isEmpty()) widget.setVisible(false);
        });
    }

    /** Only the world of a server can be downloaded. */
    static boolean available() { return INSTALLED && Minecraft.getInstance().getSingleplayerServer() == null; }
    static boolean running() { return Mod.running(); }
    static void toggle() { Mod.toggle(); }
    static Screen settings(Screen parent) { return Mod.settings(parent); }

    /** Loaded only while the mod is present. */
    private static final class Mod {
        static boolean running() { return SaveManager.isSaving; }
        static void toggle() { SaveManager.toggle(); }
        static Screen settings(Screen parent) { return new SwdConfigScreen(parent); }
    }
}
