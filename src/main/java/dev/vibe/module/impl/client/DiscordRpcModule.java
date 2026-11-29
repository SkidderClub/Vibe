package dev.vibe.module.impl.client;

import dev.vibe.core.DiscordPresence;
import dev.vibe.module.Category;
import dev.vibe.module.Module;
import dev.vibe.setting.BooleanSetting;
import org.lwjgl.input.Keyboard;

/** Controls Vibe's Discord activity and optional server sharing. */
public final class DiscordRpcModule extends Module {

    private final BooleanSetting showServer = addSetting(new BooleanSetting("Show Server", false));

    public DiscordRpcModule() {
        super("Discord Rich Presence", "Show Vibe activity in Discord", Category.CLIENT, Keyboard.KEY_NONE);
        setEnabled(true);
    }

    public boolean showServer() { return showServer.getValue(); }

    @Override protected void onDisable() { DiscordPresence.disable(); }
}
