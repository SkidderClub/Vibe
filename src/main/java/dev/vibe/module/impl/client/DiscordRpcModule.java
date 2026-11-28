package dev.vibe.module.impl.client;

import dev.vibe.module.Category;
import dev.vibe.module.Module;
import dev.vibe.setting.BooleanSetting;
import org.lwjgl.input.Keyboard;

/** Persistent switch for sharing the current server in the Discord card. */
public final class DiscordRpcModule extends Module {

    private final BooleanSetting showServer = addSetting(new BooleanSetting("Show Server", true));

    public DiscordRpcModule() {
        super("DiscordRPC", "Show the current server in the Discord activity", Category.CLIENT, Keyboard.KEY_NONE);
        setEnabled(true);
    }

    public boolean showServer() { return showServer.getValue(); }

    @Override public boolean isToggleable() { return false; }
}
