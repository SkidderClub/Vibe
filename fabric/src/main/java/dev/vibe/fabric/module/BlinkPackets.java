package dev.vibe.fabric.module;

import java.util.ArrayDeque;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.protocol.Packet;

/** Keeps a blink's packets attached to the connection and world that produced them. */
final class BlinkPackets {
    private final ArrayDeque<Packet<?>> packets = new ArrayDeque<>();
    private ClientPacketListener connection;
    private ClientLevel world;
    private boolean replaying;

    boolean hold(Minecraft client, Packet<?> packet) {
        if (replaying || !client.isSameThread()) return false;
        if (connection != client.getConnection() || world != client.level) release(client, false);
        connection = client.getConnection();
        world = client.level;
        if (connection == null || world == null) return false;
        packets.addLast(packet);
        return true;
    }

    void release(Minecraft client, boolean send) {
        boolean valid = send && connection != null && connection == client.getConnection() && world == client.level
                && connection.getConnection().isConnected();
        replaying = true;
        try {
            if (valid) while (!packets.isEmpty()) connection.send(packets.removeFirst());
        } finally {
            packets.clear();
            connection = null;
            world = null;
            replaying = false;
        }
    }
}
