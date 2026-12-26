package dev.vibe.localgrim;

import io.netty.buffer.ByteBuf;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.ChannelPromise;
import java.util.ArrayDeque;
import java.util.function.Function;
import java.util.function.Consumer;
import net.minecraft.network.VarInt;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Reads the 26.4 packet bytes next to Minecraft's own codec, after decompression and any protocol translation. */
final class ConnectionTap {
    private static final Logger LOG = LoggerFactory.getLogger("LocalGrim");
    private static final String IN = "vibe_localgrim_in", OUT = "vibe_localgrim_out";
    private static final int STATUS_INTENT = 1;

    private final Channel channel;
    private final Function<Consumer<ByteBuf>, GrimEngine.Session> opener;
    private final ArrayDeque<ByteBuf> waiting = new ArrayDeque<>();
    private ChannelHandlerContext input;
    private volatile GrimEngine.Session session;
    private boolean handshaken;
    private boolean failed;

    ConnectionTap(Channel channel, Function<Consumer<ByteBuf>, GrimEngine.Session> opener) {
        this.channel = channel;
        this.opener = opener;
    }

    void install() {
        ChannelPipeline pipeline = channel.pipeline();
        pipeline.addBefore(pipeline.get("decoder") != null ? "decoder" : "inbound_config", IN, new Input());
        pipeline.addBefore(pipeline.get("encoder") != null ? "encoder" : "outbound_config", OUT, new Output());
    }

    GrimEngine.Session session() { return session; }
    boolean open() { return channel.isOpen(); }

    private void remove() {
        for (String name : new String[] {IN, OUT})
            if (channel.pipeline().get(name) != null) channel.pipeline().remove(name);
    }

    /** Checking stops on an unexpected error. The game's own connection carries on. */
    private void guard(Runnable action) {
        if (failed) return;
        try {
            action.run();
        } catch (Exception | LinkageError | AssertionError error) {
            failed = true;
            LOG.error("LocalGrim stopped checking this connection", error);
        }
    }

    private void ping(ByteBuf packet) {
        // The client has no packet decoder while it switches protocols. It gets the ping before the next packet.
        if (input == null || input.isRemoved()) packet.release();
        else if (channel.pipeline().get("decoder") == null) waiting.add(packet);
        else input.fireChannelRead(packet);
    }

    private final class Input extends ChannelInboundHandlerAdapter {
        @Override public void handlerAdded(ChannelHandlerContext context) { input = context; }

        @Override public void channelRead(ChannelHandlerContext context, Object message) {
            GrimEngine.Session active = session;
            if (active == null || !(message instanceof ByteBuf packet)) {
                context.fireChannelRead(message);
                return;
            }
            for (ByteBuf held; (held = waiting.poll()) != null; ) context.fireChannelRead(held);
            guard(() -> active.incoming(packet));
            context.fireChannelRead(message);
            guard(active::delivered);
        }

        @Override public void channelInactive(ChannelHandlerContext context) {
            end();
            context.fireChannelInactive();
        }

        @Override public void handlerRemoved(ChannelHandlerContext context) { end(); }

        private void end() {
            for (ByteBuf held; (held = waiting.poll()) != null; ) held.release();
            GrimEngine.Session active = session;
            session = null;
            if (active == null) return;
            try { active.close(); }
            catch (Exception | LinkageError error) { LOG.warn("Could not close a LocalGrim session", error); }
        }
    }

    private final class Output extends ChannelOutboundHandlerAdapter {
        private boolean answer;

        @Override public void write(ChannelHandlerContext context, Object message, ChannelPromise promise) {
            if (!(message instanceof ByteBuf packet)) {
                context.write(message, promise);
                return;
            }
            if (!handshaken) {
                handshaken = true;
                if (intent(packet.duplicate()) == STATUS_INTENT) {
                    context.write(message, promise);
                    remove();
                    return;
                }
                guard(() -> session = opener.apply(ConnectionTap.this::ping));
            }
            GrimEngine.Session active = session;
            answer = false;
            // Answers to pings Grim sent before a failure still have to stay on this side.
            if (active != null) {
                if (failed) answer = answered(active, packet);
                else guard(() -> answer = active.outgoing(packet));
            }
            if (answer) {
                packet.release();
                promise.trySuccess();
            } else {
                context.write(message, promise);
            }
        }

        private boolean answered(GrimEngine.Session active, ByteBuf packet) {
            try { return active.outgoing(packet); }
            catch (Exception | LinkageError | AssertionError ignored) { return false; }
        }
    }

    private static int intent(ByteBuf handshake) {
        try {
            VarInt.read(handshake); // packet id
            VarInt.read(handshake); // protocol
            handshake.skipBytes(VarInt.read(handshake)); // address
            handshake.skipBytes(2); // port
            return VarInt.read(handshake);
        } catch (RuntimeException malformed) {
            return STATUS_INTENT;
        }
    }
}
