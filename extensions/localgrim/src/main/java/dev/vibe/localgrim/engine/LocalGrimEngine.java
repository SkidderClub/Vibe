package dev.vibe.localgrim.engine;

import ac.grim.grimac.GrimAPI;
import ac.grim.grimac.api.config.ConfigManager;
import ac.grim.grimac.manager.init.load.LoadableInitable;
import com.github.retrooper.packetevents.protocol.player.ClientVersion;
import dev.vibe.localgrim.GrimEngine;
import io.netty.buffer.ByteBuf;
import io.netty.channel.Channel;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import net.minecraft.network.Connection;

/** Boots Grim's platform independent core. Created by reflection from the extension. */
public final class LocalGrimEngine implements GrimEngine {
    private static final String VIA_PINGS = "com.viaversion.handlePingsAsInvAcknowledgements";

    final Output output;
    final List<GrimSession> sessions = new CopyOnWriteArrayList<>();
    volatile boolean everyFlag = true;
    private volatile boolean experimentalChecks;
    private final ConfigManager config;

    public LocalGrimEngine(Path data, Output output) {
        this.output = output;
        var grim = GrimAPI.INSTANCE;
        var platform = new ClientPlatform(this, data);
        grim.getExtensionManager().registerResolver(context -> platform.getPlugin());
        ConfigManager[] files = new ConfigManager[1];
        grim.load(platform, (LoadableInitable) () -> {
            files[0] = clientConfig(grim.getExternalAPI().getConfigManager());
            grim.getExternalAPI().reload(files[0]);
        });
        if (files[0] == null) throw new IllegalStateException("Grim could not load its configuration");
        config = files[0];
        // Grim sets this for ViaVersion on a server. Here it would reach the client's own copy.
        String viaPings = System.getProperty(VIA_PINGS);
        grim.start();
        if (viaPings == null) System.clearProperty(VIA_PINGS);
        else System.setProperty(VIA_PINGS, viaPings);
    }

    /** Grim's own files stay editable. Only what makes no sense inside a client is fixed. */
    private ConfigManager clientConfig(ConfigManager files) {
        Map<String, Boolean> fixed = Map.of(
                "database.enabled", false,
                "check-for-updates", false,
                "alerts.print-to-console", false,
                "verbose.print-to-console", false,
                "debug-pipeline-on-join", false,
                "disable-default-resync-handler", true);
        return (ConfigManager) Proxy.newProxyInstance(ConfigManager.class.getClassLoader(), new Class<?>[] {ConfigManager.class},
                (proxy, method, arguments) -> {
                    if (arguments != null && arguments.length > 0 && arguments[0] instanceof String key
                            && (method.getReturnType() == boolean.class || method.getName().startsWith("get"))) {
                        if (key.equals("experimental-checks")) return experimentalChecks;
                        Boolean value = fixed.get(key);
                        if (value != null) return value;
                    }
                    try { return method.invoke(files, arguments); }
                    catch (InvocationTargetException error) { throw error.getCause(); }
                });
    }

    @Override public Session open(Connection connection, Channel channel, int clientProtocol, Consumer<ByteBuf> pings) {
        var version = ClientVersion.getById(clientProtocol);
        if (version == null || !version.isRelease())
            version = ClientPacketEvents.VERSION.toClientVersion();
        var session = new GrimSession(this, connection, channel, version, pings);
        sessions.add(session);
        return session;
    }

    @Override public void settings(boolean everyFlag, boolean experimentalChecks) {
        this.everyFlag = everyFlag;
        if (this.experimentalChecks == experimentalChecks) return;
        this.experimentalChecks = experimentalChecks;
        GrimAPI.INSTANCE.getScheduler().getAsyncScheduler().runNow(GrimAPI.INSTANCE.getGrimPlugin(),
                () -> GrimAPI.INSTANCE.getExternalAPI().reload(config));
    }

    @Override public void stop() {
        GrimAPI.INSTANCE.stop();
        ((ClientScheduler) GrimAPI.INSTANCE.getScheduler()).stop();
    }
}
