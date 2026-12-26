package dev.vibe.localgrim.engine;

import com.github.retrooper.packetevents.PacketEventsAPI;
import com.github.retrooper.packetevents.injector.ChannelInjector;
import com.github.retrooper.packetevents.manager.player.PlayerManager;
import com.github.retrooper.packetevents.manager.protocol.ProtocolManager;
import com.github.retrooper.packetevents.manager.server.ServerManager;
import com.github.retrooper.packetevents.manager.server.ServerVersion;
import com.github.retrooper.packetevents.netty.NettyManager;
import com.github.retrooper.packetevents.protocol.ProtocolVersion;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.player.User;
import io.github.retrooper.packetevents.impl.netty.NettyManagerImpl;
import io.github.retrooper.packetevents.impl.netty.manager.player.PlayerManagerAbstract;
import io.github.retrooper.packetevents.impl.netty.manager.protocol.ProtocolManagerAbstract;
import io.github.retrooper.packetevents.impl.netty.manager.server.ServerManagerAbstract;
import io.netty.buffer.ByteBuf;

/** PacketEvents as a 26.4 server would see it, except that nothing it sends leaves {@link GrimSession}. */
final class ClientPacketEvents extends PacketEventsAPI<Object> {
    /** The tap sits next to Minecraft's own codec, so the bytes are 26.4 whatever the real server speaks. */
    static final ServerVersion VERSION = ServerVersion.V_26_4;

    private final LocalGrimEngine engine;
    private final NettyManager netty = new NettyManagerImpl();
    private final ProtocolManager protocol = new Protocol();
    private final ServerManager server = new ServerManagerAbstract() {
        @Override public ServerVersion getVersion() { return VERSION; }
    };
    private final PlayerManager players = new PlayerManagerAbstract() {
        @Override public int getPing(Object player) { return ((ClientPlayer) player).ping(); }
        @Override public Object getChannel(Object player) { return ((ClientPlayer) player).session.channel; }
    };
    private final ChannelInjector injector = new ChannelInjector() {
        @Override public void inject() { }
        @Override public void uninject() { }
        @Override public void updateUser(Object channel, User user) { }
        @Override public void setPlayer(Object channel, Object player) { }
        @Override public boolean isPlayerSet(Object channel) { return true; }
        @Override public boolean isProxy() { return false; }
    };
    private boolean loaded, initialized, terminated;

    ClientPacketEvents(LocalGrimEngine engine) { this.engine = engine; }

    @Override public void load() {
        if (loaded) return;
        super.load();
        loaded = true;
    }

    @Override public void init() {
        load();
        if (initialized) return;
        PacketType.Play.Client.load();
        PacketType.Play.Server.load();
        initialized = true;
    }

    @Override public void terminate() {
        if (!initialized) return;
        super.terminate();
        initialized = false;
        terminated = true;
    }

    @Override public boolean isLoaded() { return loaded; }
    @Override public boolean isInitialized() { return initialized; }
    @Override public boolean isTerminated() { return terminated; }
    @Override public Object getPlugin() { return engine; }
    @Override public ServerManager getServerManager() { return server; }
    @Override public ProtocolManager getProtocolManager() { return protocol; }
    @Override public PlayerManager getPlayerManager() { return players; }
    @Override public NettyManager getNettyManager() { return netty; }
    @Override public ChannelInjector getInjector() { return injector; }

    private final class Protocol extends ProtocolManagerAbstract {
        @Override public ProtocolVersion getPlatformVersion() { return ProtocolVersion.UNKNOWN; }
        @Override public void sendPacket(Object channel, Object packet) { send(channel, packet); }
        @Override public void sendPacketSilently(Object channel, Object packet) { send(channel, packet); }
        @Override public void writePacket(Object channel, Object packet) { send(channel, packet); }
        @Override public void writePacketSilently(Object channel, Object packet) { send(channel, packet); }
        // Grim forges packets to the server only while it moves a player back.
        @Override public void receivePacket(Object channel, Object packet) { ((ByteBuf) packet).release(); }
        @Override public void receivePacketSilently(Object channel, Object packet) { ((ByteBuf) packet).release(); }

        private void send(Object channel, Object packet) {
            for (GrimSession session : engine.sessions) {
                if (session.channel != channel) continue;
                session.send((ByteBuf) packet);
                return;
            }
            ((ByteBuf) packet).release();
        }
    }
}
