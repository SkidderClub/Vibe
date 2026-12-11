package dev.vibe.fabric.miniblox;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.rotation.MoveFix;
import dev.vibe.miniblox.MinibloxRuntime;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.nio.file.Path;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Miniblox translation-layer runtime and 45-byte {@code miniblox:movepacket} bridge for Fabric 26.4.
 * Requires ViaFabricPlus (for 26.4 -> 1.8.9 protocol translation) once a 26.4 build is installed.
 */
public final class FabricMiniblox {
    public static final String ADDRESS = "miniblox.io";
    private static boolean registered;

    private final MinibloxRuntime runtime;

    public FabricMiniblox(Path gameDir) {
        this.runtime = new MinibloxRuntime(gameDir.resolve("vibe").resolve("miniblox"));
    }

    public MinibloxRuntime runtime() { return runtime; }

    public static boolean isViaFabricPlusLoaded() {
        return FabricLoader.getInstance().isModLoaded("viafabricplus");
    }

    public static boolean isMiniblox(ServerData data, ServerAddress address) {
        if (data != null && data.ip != null && ADDRESS.equalsIgnoreCase(data.ip.trim())) return true;
        return address != null && ADDRESS.equalsIgnoreCase(address.getHost().trim());
    }

    /** Appends the Miniblox entry once (matching Legacy MinibloxServer.ensure). Returns true if added. */
    public static boolean ensureServer(net.minecraft.client.multiplayer.ServerList list) {
        if (list == null) return false;
        for (int i = 0; i < list.size(); i++) {
            if (isMiniblox(list.get(i), null)) return false;
        }
        list.add(new ServerData("Miniblox", ADDRESS, ServerData.Type.OTHER), false);
        list.save();
        return true;
    }

    public static void registerPayload() {
        if (registered) return;
        registered = true;
        PayloadTypeRegistry.serverboundPlay().register(MovePayload.TYPE, MovePayload.CODEC);
    }

    /** Sends the 45-byte Miniblox movement payload while connected to our loopback bridge. */
    public void tick(Minecraft client) {
        if (client == null || client.player == null || client.getConnection() == null || !runtime.running()) return;
        SocketAddress remote = client.getConnection().getConnection().getRemoteAddress();
        if (!(remote instanceof InetSocketAddress inet)) return;
        if (!inet.getAddress().isLoopbackAddress() || !runtime.owns(inet.getPort())) return;
        if (!ClientPlayNetworking.canSend(MovePayload.TYPE)) return;

        LocalPlayer p = client.player;
        var keys = p.input.keyPresses;
        float forward = (keys.forward() ? 1f : 0f) - (keys.backward() ? 1f : 0f);
        float sideways = (keys.left() ? 1f : 0f) - (keys.right() ? 1f : 0f);
        MoveFix.Angles angles = MoveFix.angles(p);
        ClientPlayNetworking.send(new MovePayload(
                p.getX(), p.getY(), p.getZ(),
                angles.yaw(), angles.pitch(),
                forward, sideways,
                keys.jump(), keys.shift(), p.onGround(), p.isSprinting(), p.isUsingItem()));
    }

    public void close() {
        runtime.close();
    }

    /** Exact 45-byte wire layout of {@code MovePacket.java} / {@code entity.js}. */
    public record MovePayload(
            double x, double y, double z,
            float yaw, float pitch,
            float forward, float sideways,
            boolean jump, boolean sneak, boolean onGround, boolean sprint, boolean usingItem)
            implements CustomPacketPayload {
        public static final Type<MovePayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("miniblox", "movepacket"));
        public static final StreamCodec<RegistryFriendlyByteBuf, MovePayload> CODEC = StreamCodec.ofMember(
                MovePayload::write, MovePayload::read);

        @Override public Type<MovePayload> type() { return TYPE; }

        private void write(RegistryFriendlyByteBuf buf) {
            buf.writeDouble(x);
            buf.writeDouble(y);
            buf.writeDouble(z);
            buf.writeFloat(yaw);
            buf.writeFloat(pitch);
            buf.writeFloat(forward);
            buf.writeFloat(sideways);
            buf.writeBoolean(jump);
            buf.writeBoolean(sneak);
            buf.writeBoolean(onGround);
            buf.writeBoolean(sprint);
            buf.writeBoolean(usingItem);
        }

        private static MovePayload read(RegistryFriendlyByteBuf buf) {
            return new MovePayload(
                    buf.readDouble(), buf.readDouble(), buf.readDouble(),
                    buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(),
                    buf.readBoolean(), buf.readBoolean(), buf.readBoolean(), buf.readBoolean(), buf.readBoolean());
        }
    }
}
