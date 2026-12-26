package dev.vibe.localgrim;

import io.netty.buffer.ByteBuf;
import io.netty.channel.Channel;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;

/** Boundary between the extension and Grim, which lives in its own class loader. */
public interface GrimEngine {
    /**
     * Starts checking one connection.
     *
     * @param pings receives the pings Grim sends to the client, encoded for Minecraft 26.4
     */
    Session open(Connection connection, Channel channel, int clientProtocol, Consumer<ByteBuf> pings);

    void settings(boolean everyFlag, boolean experimentalChecks);

    void stop();

    /** All packet methods run on the connection's network thread and leave the buffer's indices alone. */
    interface Session {
        void incoming(ByteBuf packet);

        /** Runs what Grim queued until after the last incoming packet was delivered. */
        void delivered();

        /** Returns true for the answer to one of Grim's own pings, which the server must not see. */
        boolean outgoing(ByteBuf packet);

        void tick(Minecraft client);

        void close();
    }

    interface Output {
        void alert(Component message);

        void note(String message);
    }
}
