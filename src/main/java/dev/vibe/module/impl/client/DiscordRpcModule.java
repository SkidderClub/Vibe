package dev.vibe.module.impl.client;

import dev.vibe.Vibe;
import dev.vibe.core.DiscordPresence;
import dev.vibe.module.Category;
import dev.vibe.module.Module;
import dev.vibe.setting.BooleanSetting;
import net.minecraft.client.Minecraft;
import org.lwjgl.input.Keyboard;

/** Controls Vibe's Discord activity and optional server sharing. */
public final class DiscordRpcModule extends Module {

    private final BooleanSetting showServer = addSetting(new BooleanSetting("Show Server", false));

    public DiscordRpcModule() {
        super("Discord Rich Presence", "Show Vibe activity in Discord", Category.CLIENT, Keyboard.KEY_NONE);
        setEnabled(true);
    }

    public boolean showServer() { return showServer.getValue(); }

    public static void tick() {
        Vibe vibe = Vibe.getInstance();
        DiscordRpcModule module = vibe == null || vibe.getModuleManager() == null ? null
                : vibe.getModuleManager().getModule(DiscordRpcModule.class);
        if (module == null || !module.isEnabled()) {
            DiscordPresence.disable();
            return;
        }
        boolean show = module.showServer();
        DiscordPresence.tick(show, () -> currentDetails(Minecraft.getMinecraft(), show), () -> {
            int enabled = 0, total = 0;
            for (Module registered : vibe.getModuleManager().getModules()) {
                total++;
                if (registered.isEnabled()) enabled++;
            }
            return new int[]{enabled, total};
        });
    }

    private static String currentDetails(Minecraft minecraft, boolean show) {
        if (minecraft == null || minecraft.theWorld == null || minecraft.thePlayer == null) return "In the menus";
        String game;
        switch (dev.vibe.features.ServerGameMode.current()) {
            case BEDWARS: game = "Playing BedWars"; break;
            case SKYWARS:
            case SKYWARS_TEAMS: game = "Playing SkyWars"; break;
            default: game = "Playing Minecraft";
        }
        if (!show) return game;
        if (minecraft.isIntegratedServerRunning()) return game + " on Singleplayer";
        net.minecraft.client.multiplayer.ServerData data = minecraft.getCurrentServerData();
        String host = data == null || data.serverIP == null ? null : DiscordPresence.visibleHost(data.serverIP);
        return host == null ? game : game + " on " + host;
    }

    @Override protected void onDisable() { DiscordPresence.disable(); }
}
