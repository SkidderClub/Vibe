package dev.vibe.network;

import dev.vibe.Vibe;
import dev.vibe.features.FeatureModule;
import dev.vibe.module.impl.movement.FlyModule;
import dev.vibe.module.impl.combat.BacktrackModule;
import dev.vibe.module.impl.meme.GirlfriendModule;
import dev.vibe.module.impl.combat.LagRangeModule;
import dev.vibe.module.impl.movement.MoveFixModule;
import dev.vibe.module.impl.visual.CuteVisualsModule;
import dev.vibe.module.impl.combat.VelocityModule;
import dev.vibe.module.impl.movement.NoFallModule;
import dev.vibe.module.impl.combat.KillAuraModule;
import dev.vibe.script.ScriptRuntime;
import io.netty.channel.Channel;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C07PacketPlayerDigging;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;

/**
 * One ordered Netty interceptor shared by modules which deliberately delay a
 * packet.  Delaying through the original pipeline preserves packet ordering
 * and avoids reinjecting packets through Minecraft's receive queue.
 */
public final class PacketDelayService {

    public enum Owner { LAG_RANGE, BACKTRACK, REWOUND_FLIGHT, ADJUST_PHASE, CHATTER_PHASE }

    private static final String HANDLER = "vibe_packet_delay";
    private static final PacketDelayService INSTANCE = new PacketDelayService();

    private final Minecraft minecraft = Minecraft.getMinecraft();
    private final List<Entry> inbound = new CopyOnWriteArrayList<Entry>();
    private final List<Entry> outbound = new CopyOnWriteArrayList<Entry>();
    private volatile Channel installedChannel;
    private volatile ChannelHandlerContext context;
    private volatile long lastInboundRelease;
    private volatile long lastOutboundRelease;

    private PacketDelayService() {
    }

    public static PacketDelayService getInstance() {
        return INSTANCE;
    }

    /** Called from the client tick, after a connection has been established. */
    public void tick() {
        NetworkManager manager = minecraft.getNetHandler() == null ? null : minecraft.getNetHandler().getNetworkManager();
        Channel channel = manager == null ? null : manager.channel();
        if (channel == null || !channel.isOpen()) {
            flushAll();
            installedChannel = null;
            context = null;
            return;
        }
        if (channel != installedChannel) install(channel);
        releaseDue();
    }

    private void install(final Channel channel) {
        final Channel previous = installedChannel;
        installedChannel = channel;
        channel.eventLoop().execute(new Runnable() {
            @Override public void run() {
                if (previous != null && previous != channel && previous.pipeline().get(HANDLER) != null) {
                    previous.pipeline().remove(HANDLER);
                }
                if (channel.pipeline().get(HANDLER) == null) {
                    if (channel.pipeline().get("packet_handler") != null) {
                        channel.pipeline().addBefore("packet_handler", HANDLER, new DelayHandler());
                    } else {
                        channel.pipeline().addLast(HANDLER, new DelayHandler());
                    }
                }
            }
        });
    }

    private boolean delayOutbound(Packet<?> packet, ChannelHandlerContext ctx, ChannelPromise promise) {
        if (UNMODIFIED.remove(packet) != null) return false;
        final FlyModule fly = FeatureModule.module(FlyModule.class);
        if (fly != null) fly.observeOutbound(packet);
        MoveFixModule moveFix = Vibe.getInstance() == null ? null
                : Vibe.getInstance().getModuleManager().getModule(MoveFixModule.class);
        if (moveFix != null) moveFix.applyToOutgoing(packet);
        KillAuraModule aura = Vibe.getInstance() == null ? null
                : KillAuraModule.activeController();
        if (aura != null && (aura.novolineVeto(packet) || aura.deferAacRelease(packet))) {
            promise.trySuccess();
            return true;
        }
        // These modules receive the exact client-to-server dig lifecycle.
        // They queue it for their next main-thread tick, so this Netty path
        // never reads or mutates the Minecraft world directly.
        if (packet instanceof C07PacketPlayerDigging && Vibe.getInstance() != null) {
            // Statistics consumes dig lifecycle requests on its next client
            // tick; actual destruction is captured by the native controller hook.
            if (Vibe.getInstance().getStatistics() != null) Vibe.getInstance().getStatistics().recordDigging((C07PacketPlayerDigging) packet);
            GirlfriendModule girlfriend = Vibe.getInstance().getModuleManager().getModule(GirlfriendModule.class);
            if (girlfriend != null) girlfriend.onDigging((C07PacketPlayerDigging) packet);
            CuteVisualsModule cuteVisuals = Vibe.getInstance().getModuleManager().getModule(CuteVisualsModule.class);
            if (cuteVisuals != null) cuteVisuals.onDigging((C07PacketPlayerDigging) packet);
        }
        dev.vibe.module.impl.combat.CriticalsModule criticals=dev.vibe.features.FeatureModule.module(dev.vibe.module.impl.combat.CriticalsModule.class);
        boolean criticalsGround = dev.vibe.movement.RewoundHooks.takeCriticalsGround(packet);
        if (criticals != null && criticals.outbound(packet)) criticalsGround = true;
        dev.vibe.module.impl.world.ScaffoldModule scaffold=dev.vibe.features.FeatureModule.module(dev.vibe.module.impl.world.ScaffoldModule.class);
        if(scaffold!=null&&scaffold.novolineOutbound(packet,ctx,promise))return true;
        // NoFall applies its policy only when Criticals did not claim this movement update.
        NoFallModule noFall = Vibe.getInstance() == null ? null
                : Vibe.getInstance().getModuleManager().getModule(NoFallModule.class);
        if (noFall != null) noFall.handleOutbound(packet, criticalsGround);
        ScriptRuntime scripts = Vibe.getInstance() == null ? null : Vibe.getInstance().getScriptRuntime();
        if (scripts != null && !scripts.outbound(packet)) {
            // Cancelling at the Netty boundary must also complete the promise;
            // otherwise a script veto would leave the channel write pending.
            promise.trySuccess();
            return true;
        }
        if (scripts != null) scripts.dispatched(packet);
        dev.vibe.module.impl.movement.PhaseModule phase=dev.vibe.features.FeatureModule.module(dev.vibe.module.impl.movement.PhaseModule.class);
        if(phase!=null)phase.mutate(packet);
        dev.vibe.module.impl.client.DisablerModule disabler=dev.vibe.features.FeatureModule.module(dev.vibe.module.impl.client.DisablerModule.class);
        if(disabler!=null&&disabler.outbound(packet,ctx,promise))return true;
        dev.vibe.module.impl.client.ChatterModule chatter=FeatureModule.module(dev.vibe.module.impl.client.ChatterModule.class);
        if(chatter!=null&&chatter.blinkPhase().hold(packet)){
            queue(outbound,new Entry(Owner.CHATTER_PHASE,packet,ctx,promise,Long.MAX_VALUE));
            return true;
        }
        if (phase != null && phase.holdAdjust(packet)) {
            queue(outbound, new Entry(Owner.ADJUST_PHASE, packet, ctx, promise, Long.MAX_VALUE));
            return true;
        }
        if(phase!=null&&phase.outbound(packet,ctx,promise))return true;
        if (fly != null && fly.rewoundBlinking()) {
            queue(outbound, new Entry(Owner.REWOUND_FLIGHT, packet, ctx, promise, Long.MAX_VALUE));
            return true;
        }
        LagRangeModule lagRange = Vibe.getInstance() == null ? null
                : Vibe.getInstance().getModuleManager().getModule(LagRangeModule.class);
        if (lagRange == null || !lagRange.shouldBlink(packet)) return false;
        // Gothaj's BlinkComponent retains movement until LagRange releases a
        // selected packet. It never assigns an automatic outbound deadline.
        queue(outbound, new Entry(Owner.LAG_RANGE, packet, ctx, promise, Long.MAX_VALUE));
        return true;
    }

    // Like Exire PacketUtil.sendNoEvent: bypass mutation, scripts and packet
    // delays for this exact packet only. Weak keys also cover closed queues.
    private static final java.util.Map<Packet<?>, Boolean> UNMODIFIED =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<Packet<?>, Boolean>());
    public static void sendUnmodified(net.minecraft.client.network.NetHandlerPlayClient connection, Packet<?> packet) {
        if (connection == null) return;
        UNMODIFIED.put(packet, Boolean.TRUE);
        try { connection.addToSendQueue(packet); }
        catch (RuntimeException | Error failure) { UNMODIFIED.remove(packet); throw failure; }
    }
    public static boolean isUnmodified(Object packet) { return UNMODIFIED.containsKey(packet); }

    private boolean delayInbound(Packet<?> packet, ChannelHandlerContext ctx) {
        dev.vibe.module.impl.client.ChatterModule chatter=FeatureModule.module(dev.vibe.module.impl.client.ChatterModule.class);
        if(chatter!=null)chatter.blinkPhase().receive(packet);
        final FlyModule fly = FeatureModule.module(FlyModule.class);
        if (fly != null) fly.observeInbound(packet);
        dev.vibe.module.impl.movement.PhaseModule phase=dev.vibe.features.FeatureModule.module(dev.vibe.module.impl.movement.PhaseModule.class);if(phase!=null)phase.receive(packet);
        if (phase != null && phase.holdAdjust(packet)) {
            queue(inbound, new Entry(Owner.ADJUST_PHASE, packet, ctx, null, Long.MAX_VALUE));
            return true;
        }
        VelocityModule velocity = Vibe.getInstance() == null ? null
                : Vibe.getInstance().getModuleManager().getModule(VelocityModule.class);
        if (velocity != null && velocity.handleInbound(packet)) return true;
        ScriptRuntime scripts = Vibe.getInstance() == null ? null : Vibe.getInstance().getScriptRuntime();
        if (scripts != null && !scripts.inbound(packet)) return true;
        BacktrackModule backtrack = Vibe.getInstance() == null ? null
                : Vibe.getInstance().getModuleManager().getModule(BacktrackModule.class);
        if (backtrack == null || !backtrack.isEnabled()) return false;
        BacktrackModule.PacketAction action = backtrack.classify(packet);
        if (action == BacktrackModule.PacketAction.FLUSH) {
            // This runs on the channel's event loop. Replaying the buffered
            // stream first preserves the original receive order before the
            // boundary packet (teleport, velocity, death, disconnect) passes.
            release(inbound, Long.MAX_VALUE, false, Owner.BACKTRACK);
            return false;
        }
        if (action != BacktrackModule.PacketAction.QUEUE) return false;
        backtrack.observeDelayedPacket(packet);
        queue(inbound, new Entry(Owner.BACKTRACK, packet, ctx, null, nextRelease(true, backtrack.getRandomLatency())));
        return true;
    }

    private synchronized long nextRelease(boolean incoming, int delay) {
        long now = System.currentTimeMillis();
        long release = now + Math.max(1, delay);
        if (incoming) {
            release = Math.max(release, lastInboundRelease + 1L);
            lastInboundRelease = release;
        } else {
            release = Math.max(release, lastOutboundRelease + 1L);
            lastOutboundRelease = release;
        }
        return release;
    }

    private void queue(List<Entry> entries, Entry entry) {
        entries.add(entry);
    }

    private void releaseDue() {
        final long now = System.currentTimeMillis();
        final Channel channel = installedChannel;
        if (channel == null || !channel.isOpen()) return;
        channel.eventLoop().execute(new Runnable() {
            @Override public void run() {
                release(inbound, now, false, null);
                release(outbound, now, true, null);
            }
        });
    }

    public void flush(Owner owner) {
        Channel channel = installedChannel;
        if (channel == null || !channel.isOpen()) {
            removeOwner(inbound, owner);
            removeOwner(outbound, owner);
            return;
        }
        final Runnable release = () -> {
            release(inbound, Long.MAX_VALUE, false, owner);
            release(outbound, Long.MAX_VALUE, true, owner);
        };
        if (channel.eventLoop().inEventLoop()) release.run();
        else channel.eventLoop().execute(release);
    }

    public void flushAll() {
        flush(Owner.LAG_RANGE);
        flush(Owner.BACKTRACK);
        flush(Owner.REWOUND_FLIGHT);
        flush(Owner.ADJUST_PHASE);
        discard(Owner.CHATTER_PHASE);
    }

    /** Forget packets belonging to a superseded world without replaying them into the next world. */
    public void discard(final Owner owner){
        final Channel channel=installedChannel;
        Runnable discard=()->{discardEntries(inbound,owner);discardEntries(outbound,owner);};
        if(channel==null||!channel.isOpen()||channel.eventLoop().inEventLoop())discard.run();
        else channel.eventLoop().execute(discard);
    }
    private void discardEntries(List<Entry> entries,Owner owner){
        for(Entry entry:entries)if(entry.owner==owner&&entries.remove(entry)&&entry.promise!=null)entry.promise.trySuccess();
    }

    /** Snapshot of the retained outbound stream in original send order. */
    public List<Packet<?>> queuedOutbound(Owner owner) {
        List<Packet<?>> packets = new java.util.ArrayList<Packet<?>>();
        for (Entry entry : outbound) if (entry.owner == owner) packets.add(entry.packet);
        return packets;
    }

    /** Gothaj BlinkComponent's one-packet smart release. */
    public void releaseNextOutbound(final Owner owner) {
        Channel channel = installedChannel;
        if (channel == null || !channel.isOpen()) return;
        channel.eventLoop().execute(new Runnable() {
            @Override public void run() {
                Entry selected = null;
                for (Entry entry : outbound) {
                    if (entry.owner == owner) { selected = entry; break; }
                }
                if (selected == null) return;
                outbound.remove(selected);
                try {
                    selected.context.write(selected.packet, selected.promise);
                    if (context != null) context.flush();
                } catch (Throwable ignored) {
                    // A disconnect can race the selected release.
                }
            }
        });
    }

    /** Gothaj BlinkComponent's releasePacketsToMS: dispatch retained packets
     * once they have aged past the requested lag interval. */
    public void releaseOutboundOlderThan(final Owner owner, final long milliseconds) {
        final Channel channel = installedChannel;
        if (channel == null || !channel.isOpen()) return;
        final long cutoff = System.currentTimeMillis() - Math.max(0L, milliseconds);
        channel.eventLoop().execute(new Runnable() {
            @Override public void run() {
                java.util.ArrayList<Entry> ready = new java.util.ArrayList<Entry>();
                for (Entry entry : outbound) {
                    if (entry.owner == owner && entry.createdAt <= cutoff) ready.add(entry);
                }
                for (Entry entry : ready) {
                    outbound.remove(entry);
                    try { entry.context.write(entry.packet, entry.promise); } catch (Throwable ignored) { }
                }
                if (!ready.isEmpty() && context != null) context.flush();
            }
        });
    }

    private void removeOwner(List<Entry> entries, Owner owner) {
        for (Entry entry : entries) if (entry.owner == owner) entries.remove(entry);
    }

    private void release(List<Entry> entries, long timestamp, boolean writing, Owner only) {
        java.util.ArrayList<Entry> ready = new java.util.ArrayList<Entry>();
        for (Entry entry : entries) {
            if ((only == null || entry.owner == only) && entry.releaseAt <= timestamp) ready.add(entry);
        }
        java.util.Collections.sort(ready, new Comparator<Entry>() {
            @Override public int compare(Entry first, Entry second) {
                return first.releaseAt < second.releaseAt ? -1 : first.releaseAt == second.releaseAt ? 0 : 1;
            }
        });
        for (Entry entry : ready) {
            entries.remove(entry);
            try {
                if (writing) entry.context.write(entry.packet, entry.promise);
                else entry.context.fireChannelRead(entry.packet);
            } catch (Throwable ignored) {
                // A closed channel can race a world disconnect. Dropping the
                // stale entry is safer than reviving it against a new world.
            }
        }
        if (writing && !ready.isEmpty() && context != null) context.flush();
    }

    private final class DelayHandler extends ChannelDuplexHandler {
        @Override public void handlerAdded(ChannelHandlerContext ctx) throws Exception {
            context = ctx;
            super.handlerAdded(ctx);
        }

        @Override public void handlerRemoved(ChannelHandlerContext ctx) throws Exception {
            if (context == ctx) context = null;
            super.handlerRemoved(ctx);
        }

        @Override public void channelRead(ChannelHandlerContext ctx, Object message) throws Exception {
            long nowMs = System.nanoTime() / 1000000L;
            if (message instanceof Packet) dev.vibe.debuginfo.PacketTrafficTracker.observeInbound(ctx.channel(), nowMs);
            if(message instanceof net.minecraft.network.play.server.S03PacketTimeUpdate)
                dev.vibe.hud.ServerTickRate.observe(ctx.channel(),((net.minecraft.network.play.server.S03PacketTimeUpdate)message).getTotalWorldTime(),nowMs);
            if (message instanceof Packet && delayInbound((Packet<?>) message, ctx)) return;
            super.channelRead(ctx, message);
        }

        @Override public void write(ChannelHandlerContext ctx, Object message, ChannelPromise promise) throws Exception {
            if (message instanceof Packet) dev.vibe.debuginfo.PacketTrafficTracker.observeOutbound(ctx.channel(), System.nanoTime() / 1000000L);
            if (message instanceof Packet && delayOutbound((Packet<?>) message, ctx, promise)) return;
            super.write(ctx, message, promise);
        }
    }

    private static final class Entry {
        private final Owner owner;
        private final Packet<?> packet;
        private final ChannelHandlerContext context;
        private final ChannelPromise promise;
        private final long releaseAt;
        private final long createdAt;

        private Entry(Owner owner, Packet<?> packet, ChannelHandlerContext context, ChannelPromise promise, long releaseAt) {
            this.owner = owner;
            this.packet = packet;
            this.context = context;
            this.promise = promise;
            this.releaseAt = releaseAt;
            this.createdAt = System.currentTimeMillis();
        }
    }
}
