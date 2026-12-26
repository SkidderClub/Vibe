package dev.vibe.localgrim.engine;

import ac.grim.grimac.GrimAPI;
import ac.grim.grimac.api.GrimAPIProvider;
import ac.grim.grimac.api.plugin.BasicGrimPlugin;
import ac.grim.grimac.api.plugin.GrimPlugin;
import ac.grim.grimac.platform.api.PlatformLoader;
import ac.grim.grimac.platform.api.PlatformPlugin;
import ac.grim.grimac.platform.api.PlatformServer;
import ac.grim.grimac.platform.api.command.CommandService;
import ac.grim.grimac.platform.api.manager.ItemResetHandler;
import ac.grim.grimac.platform.api.manager.MessagePlaceHolderManager;
import ac.grim.grimac.platform.api.manager.PermissionRegistrationManager;
import ac.grim.grimac.platform.api.manager.PlatformPluginManager;
import ac.grim.grimac.platform.api.player.OfflinePlatformPlayer;
import ac.grim.grimac.platform.api.player.PlatformPlayer;
import ac.grim.grimac.platform.api.player.PlatformPlayerFactory;
import ac.grim.grimac.platform.api.scheduler.PlatformScheduler;
import ac.grim.grimac.platform.api.sender.Sender;
import ac.grim.grimac.platform.api.sender.SenderFactory;
import com.github.retrooper.packetevents.PacketEventsAPI;
import com.github.retrooper.packetevents.protocol.player.InteractionHand;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import net.kyori.adventure.text.Component;
import org.slf4j.LoggerFactory;

/** What Grim expects from a server platform, reduced to one local player. */
final class ClientPlatform implements PlatformLoader {
    static final Senders SENDERS = new Senders();
    private static final Object CONSOLE = new Object();

    private final LocalGrimEngine engine;
    private final GrimPlugin plugin;
    private final PacketEventsAPI<?> packets;
    private final ClientScheduler scheduler = new ClientScheduler();
    private final Players players = new Players();
    private final Server server = new Server();

    ClientPlatform(LocalGrimEngine engine, Path data) {
        this.engine = engine;
        packets = new ClientPacketEvents(engine);
        plugin = new BasicGrimPlugin(logger(), data.toFile(), "LocalGrim", "Grim inside Vibe", List.of("GrimAC"));
    }

    private static Logger logger() {
        var target = LoggerFactory.getLogger("LocalGrim");
        var logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        logger.setLevel(Level.INFO);
        logger.addHandler(new Handler() {
            @Override public void publish(LogRecord record) {
                int level = record.getLevel().intValue();
                if (level >= Level.SEVERE.intValue()) target.error(record.getMessage(), record.getThrown());
                else if (level >= Level.WARNING.intValue()) target.warn(record.getMessage(), record.getThrown());
                else target.info(record.getMessage(), record.getThrown());
            }
            @Override public void flush() { }
            @Override public void close() { }
        });
        return logger;
    }

    @Override public PlatformScheduler getScheduler() { return scheduler; }
    @Override public PlatformPlayerFactory getPlatformPlayerFactory() { return players; }
    @Override public PacketEventsAPI<?> getPacketEvents() { return packets; }
    @Override public CommandService getCommandService() { return () -> { }; }
    @Override public SenderFactory<?> getSenderFactory() { return SENDERS; }
    @Override public GrimPlugin getPlugin() { return plugin; }
    @Override public PlatformServer getPlatformServer() { return server; }
    @Override public void registerAPIService() { GrimAPIProvider.init(GrimAPI.INSTANCE.getExternalAPI()); }
    @Override public MessagePlaceHolderManager getMessagePlaceHolderManager() { return (player, text) -> text; }
    @Override public PermissionRegistrationManager getPermissionManager() { return (name, value) -> { }; }

    @Override public ItemResetHandler getItemResetHandler() {
        return new ItemResetHandler() {
            @Override public void resetItemUsage(PlatformPlayer player) { }
            @Override public InteractionHand getItemUsageHand(PlatformPlayer player) { return null; }
            @Override public boolean isUsingItem(PlatformPlayer player) { return false; }
        };
    }

    @Override public PlatformPluginManager getPluginManager() {
        return new PlatformPluginManager() {
            @Override public PlatformPlugin[] getPlugins() { return new PlatformPlugin[0]; }
            @Override public PlatformPlugin getPlugin(String name) { return null; }
        };
    }

    private final class Server implements PlatformServer {
        private final Sender console = SENDERS.wrap(CONSOLE);
        @Override public String getPlatformImplementationString() { return "Vibe"; }
        @Override public void dispatchCommand(Sender sender, String command) { engine.output.note("Grim would have run: " + command); }
        @Override public Sender getConsoleSender() { return console; }
        @Override public void registerOutgoingPluginChannel(String name) { }
        @Override public double getTPS() { return 20; }
    }

    private final class Players implements PlatformPlayerFactory {
        @Override public PlatformPlayer getFromUUID(UUID id) {
            for (GrimSession session : engine.sessions) if (session.owns(id) && session.player.ready()) return session.player;
            return null;
        }
        @Override public PlatformPlayer getFromName(String name) {
            for (GrimSession session : engine.sessions) if (session.player.ready() && name.equals(session.player.getName())) return session.player;
            return null;
        }
        @Override public PlatformPlayer getFromNativePlayerType(Object player) { return (ClientPlayer) player; }
        @Override public Collection<PlatformPlayer> getOnlinePlayers() {
            var online = new ArrayList<PlatformPlayer>();
            for (GrimSession session : engine.sessions) if (session.player.ready()) online.add(session.player);
            return online;
        }
        @Override public OfflinePlatformPlayer getOfflineFromUUID(UUID id) { return getFromUUID(id); }
        @Override public OfflinePlatformPlayer getOfflineFromName(String name) { return getFromName(name); }
        @Override public Collection<OfflinePlatformPlayer> getOfflinePlayers() { return List.of(); }
        @Override public void invalidatePlayer(UUID id) { }
    }

    /** The native sender is either the local player or the console. */
    static final class Senders extends SenderFactory<Object> {
        @Override protected UUID getUniqueId(Object sender) { return sender instanceof ClientPlayer player ? player.getUniqueId() : Sender.CONSOLE_UUID; }
        @Override protected String getName(Object sender) { return sender instanceof ClientPlayer player ? player.getName() : Sender.CONSOLE_NAME; }
        @Override protected void sendMessage(Object sender, String message) {
            if (sender instanceof ClientPlayer player) player.sendMessage(message);
            else LoggerFactory.getLogger("LocalGrim").info(message);
        }
        @Override protected void sendMessage(Object sender, Component message) {
            if (sender instanceof ClientPlayer player) player.sendMessage(message);
        }
        @Override protected boolean hasPermission(Object sender, String node) { return !(sender instanceof ClientPlayer player) || player.hasPermission(node); }
        @Override protected boolean hasPermission(Object sender, String node, boolean fallback) { return hasPermission(sender, node); }
        @Override protected void performCommand(Object sender, String command) { }
        @Override protected boolean isConsole(Object sender) { return sender == CONSOLE; }
        @Override protected boolean isPlayer(Object sender) { return sender instanceof ClientPlayer; }
    }
}
