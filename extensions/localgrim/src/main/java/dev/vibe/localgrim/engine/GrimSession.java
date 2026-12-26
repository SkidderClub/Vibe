package dev.vibe.localgrim.engine;

import ac.grim.grimac.GrimAPI;
import ac.grim.grimac.manager.SetbackTeleportUtil;
import ac.grim.grimac.player.GrimPlayer;
import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.event.ProtocolPacketEvent;
import com.github.retrooper.packetevents.event.UserConnectEvent;
import com.github.retrooper.packetevents.event.UserLoginEvent;
import com.github.retrooper.packetevents.netty.buffer.ByteBufHelper;
import com.github.retrooper.packetevents.protocol.ConnectionState;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.player.ClientVersion;
import com.github.retrooper.packetevents.protocol.player.User;
import com.github.retrooper.packetevents.protocol.player.UserProfile;
import com.github.retrooper.packetevents.util.EventCreationUtil;
import com.github.retrooper.packetevents.util.PacketEventsImplHelper;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerFlying;
import dev.vibe.localgrim.GrimEngine;
import io.netty.buffer.ByteBuf;
import io.netty.channel.Channel;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.network.Connection;
import net.minecraft.network.VarInt;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** One real connection, seen by Grim as a player who joined its server. */
final class GrimSession implements GrimEngine.Session {
    private static final Logger LOG = LoggerFactory.getLogger("LocalGrim");
    /** Grim's ids fit in a short. Servers may run Grim too, so ours are moved far away from those. */
    private static final int PING_BASE = 0x56000000;

    final Channel channel;
    final Connection connection;
    final ClientPlayer player;
    private final LocalGrimEngine engine;
    private final Channel real;
    private final ClientVersion version;
    private final Consumer<ByteBuf> pings;
    private final User user;
    private final Map<Integer, Integer> sentPings = new HashMap<>();
    private final Set<String> reportedErrors = new HashSet<>();
    private List<Runnable> afterDelivery = List.of();
    private int pingCounter;
    private boolean inWorld;
    private boolean loggedIn;
    private volatile boolean closed;
    private Boolean everyFlag;

    GrimSession(LocalGrimEngine engine, Connection connection, Channel real, ClientVersion version, Consumer<ByteBuf> pings) {
        this.engine = engine;
        this.connection = connection;
        this.real = real;
        this.version = version;
        this.pings = pings;
        channel = (Channel) Proxy.newProxyInstance(Channel.class.getClassLoader(), new Class<?>[] {Channel.class}, (proxy, method, arguments) -> {
            switch (method.getName()) {
                case "equals": return proxy == arguments[0];
                case "hashCode": return System.identityHashCode(proxy);
                case "close", "disconnect", "deregister": return real.newSucceededFuture(); // Grim's kicks end here
                case "isOpen", "isActive": return !closed && real.isOpen();
                default:
            }
            try { return method.invoke(real, arguments); }
            catch (InvocationTargetException error) { throw error.getCause(); }
        });
        user = new User(channel, ConnectionState.HANDSHAKING, version, new UserProfile(null, null));
        player = new ClientPlayer(this, user);
        PacketEvents.getAPI().getProtocolManager().setUser(channel, user);
        PacketEvents.getAPI().getEventManager().callEvent(new UserConnectEvent(user));
    }

    private static int id(PacketType.Play.Server type) { return type.getId(ClientPacketEvents.VERSION.toClientVersion()); }

    @Override public void incoming(ByteBuf packet) {
        afterDelivery = clientbound(packet.duplicate());
    }

    @Override public void delivered() {
        var tasks = afterDelivery;
        afterDelivery = List.of();
        run(tasks);
    }

    private static void run(List<Runnable> tasks) { for (Runnable task : tasks) task.run(); }

    /** Lets Grim look at a packet to the client. Returns what has to run once the client got it. */
    private List<Runnable> clientbound(ByteBuf packet) {
        PacketSendEvent event;
        try {
            event = EventCreationUtil.createSendEvent(channel, user, player, packet, true);
        } catch (RuntimeException error) {
            report("incoming packet", error);
            return List.of();
        }
        // A proxy that moves the player to another server restarts the login on the same connection.
        if (event.getPacketType() == PacketType.Play.Server.JOIN_GAME) {
            if (inWorld) restart();
            inWorld = true;
        }
        call(event);
        if (event.getPacketType() == PacketType.Play.Server.CONFIGURATION_START && inWorld) {
            run(event.hasTasksAfterSend() ? event.getTasksAfterSend() : List.of());
            restart();
            return List.of();
        }
        return event.hasTasksAfterSend() ? event.getTasksAfterSend() : List.of();
    }

    private void restart() {
        inWorld = false;
        sentPings.replaceAll((ours, grim) -> null);
        var players = GrimAPI.INSTANCE.getPlayerDataManager();
        players.remove(user);
        players.addUser(user);
    }

    @Override public boolean outgoing(ByteBuf packet) {
        ByteBuf view = packet.duplicate();
        if (user.getDecoderState() == ConnectionState.PLAY && view.readableBytes() >= 5) {
            int id = VarInt.read(view);
            if (id == PacketType.Play.Client.PONG.getId(ClientPacketEvents.VERSION.toClientVersion()) && view.readableBytes() == 4) {
                int ping = view.readInt();
                if (sentPings.containsKey(ping)) {
                    Integer grim = sentPings.remove(ping);
                    if (grim != null) {
                        ByteBuf answer = real.alloc().buffer();
                        try {
                            VarInt.write(answer, id);
                            serverbound(answer.writeInt(grim));
                        } finally { answer.release(); }
                    }
                    return true;
                }
            }
        }
        ByteBuf copy = packet.copy();
        try { serverbound(copy); }
        finally { copy.release(); }
        return false;
    }

    private void serverbound(ByteBuf packet) {
        PacketReceiveEvent event;
        try {
            event = EventCreationUtil.createReceiveEvent(channel, user, player, packet, true);
        } catch (RuntimeException error) {
            report("outgoing packet", error);
            return;
        }
        if (version.isOlderThan(ClientVersion.V_1_21_2)) {
            // This client always sends 26.4 packets. A server's translation drops what the older version did not have.
            if (event.getPacketType() == PacketType.Play.Client.CLIENT_TICK_END) return;
            if (WrapperPlayClientPlayerFlying.isFlying(event.getPacketType())) {
                ByteBuf buffer = (ByteBuf) event.getByteBuf();
                int flags = buffer.writerIndex() - 1;
                buffer.setByte(flags, buffer.getByte(flags) & 1); // no horizontal collision
            }
        }
        call(event);
        // The handshake carries the version Minecraft claims, not the one ViaFabricPlus plays as.
        if (event.getPacketType() == PacketType.Handshaking.Client.HANDSHAKE) user.setClientVersion(version);
    }

    /** Listeners only observe. Changes and cancellations stay in the event and the original bytes go on. */
    private void call(ProtocolPacketEvent event) {
        ByteBuf buffer = (ByteBuf) event.getByteBuf();
        int start = buffer.readerIndex();
        PacketEvents.getAPI().getEventManager().callEvent(event, () -> ByteBufHelper.readerIndex(event.getByteBuf(), start));
        if (event.hasPostTasks()) run(event.getPostTasks());
    }

    private void report(String what, Exception error) {
        if (reportedErrors.size() < 20 && reportedErrors.add(what + error.getMessage())) LOG.warn("Grim could not read an {}", what, error);
    }

    /** Everything Grim sends. The client only gets the pings; the rest would change what the real server decided. */
    void send(ByteBuf packet) {
        if (!real.eventLoop().inEventLoop()) {
            real.eventLoop().execute(() -> send(packet));
            return;
        }
        try {
            if (closed || user.getEncoderState() != ConnectionState.PLAY) return;
            ByteBuf view = packet.duplicate();
            int id = VarInt.read(view);
            if (id == id(PacketType.Play.Server.PING)) {
                int grim = view.readInt();
                var after = clientbound(packet.duplicate());
                int ours = PING_BASE | (pingCounter++ & 0xFFFF);
                sentPings.put(ours, grim);
                ByteBuf ping = real.alloc().buffer();
                VarInt.write(ping, id);
                pings.accept(ping.writeInt(ours));
                run(after);
            } else if (id == id(PacketType.Play.Server.PLAYER_POSITION_AND_LOOK)) {
                real.eventLoop().execute(this::forgetSetback);
            }
        } finally { packet.release(); }
    }

    /** The client never sees Grim's teleport, so Grim must not wait for it to be accepted. */
    private void forgetSetback() {
        GrimPlayer grim = GrimAPI.INSTANCE.getPlayerDataManager().getPlayer(user);
        if (grim == null) return;
        SetbackTeleportUtil teleports = grim.getSetbackTeleportUtil();
        var setback = teleports.getRequiredSetBack();
        if (setback == null || setback.isPlugin()) return;
        int transaction = setback.getTeleportData().getTransaction();
        teleports.pendingTeleports.removeIf(teleport -> teleport.getTransaction() == transaction);
        setback.setComplete(true);
        teleports.blockOffsets = false;
    }

    @Override public void tick(Minecraft client) {
        if (closed || client.player == null || client.getConnection() == null
                || client.getConnection().getConnection() != connection || user.getUUID() == null) return;
        player.update(client);
        if (!loggedIn) {
            loggedIn = true;
            PacketEvents.getAPI().getEventManager().callEvent(new UserLoginEvent(user, player));
        }
        if (everyFlag == null || everyFlag != engine.everyFlag) {
            everyFlag = engine.everyFlag;
            var alerts = GrimAPI.INSTANCE.getAlertManager();
            alerts.setAlertsEnabled(player, true, true);
            alerts.setVerboseEnabled(player, everyFlag, true);
        }
    }

    boolean owns(java.util.UUID id) { return !closed && id.equals(user.getUUID()); }

    int transactionPing() {
        GrimPlayer grim = GrimAPI.INSTANCE.getPlayerDataManager().getPlayer(user);
        return grim == null ? 0 : grim.getTransactionPing();
    }

    GrimEngine.Output output() { return engine.output; }

    @Override public void close() {
        if (closed) return;
        PacketEventsImplHelper.handleDisconnection(channel, user.getUUID());
        GrimAPI.INSTANCE.getAlertManager().handlePlayerQuit(player);
        closed = true;
        engine.sessions.remove(this);
    }
}
