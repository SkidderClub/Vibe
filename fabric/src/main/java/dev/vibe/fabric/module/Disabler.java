/*
 * CubeCraft modes adapted from LiquidBounce, copyright (c) 2015–2026 CCBlueX.
 * GPL-3.0-or-later. See LICENSES/LIQUIDBOUNCE-CUBECRAFT-FLY.md.
 */
package dev.vibe.fabric.module;

import java.util.concurrent.ConcurrentLinkedQueue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.minecraft.network.chat.Component;

public final class Disabler {
    public static final String CUBECRAFT = "CubeCraft-2026-06-13";
    public static final String CUBECRAFT_GUI = "CubeCraft-2026-06-18-GuiMove";
    private final Modules.Module module;
    private final Modules.Option modes;
    private final ConcurrentLinkedQueue<Delayed> incoming = new ConcurrentLinkedQueue<>();
    private ClientPacketListener clickConnection;
    private int clickTick = Integer.MIN_VALUE;

    private record Delayed(ClientPacketListener connection, net.minecraft.client.multiplayer.ClientLevel world,
                           long received, Runnable handle) { }

    Disabler(Modules.Module module, Modules.Option modes) {
        this.module = module;
        this.modes = modes;
    }

    private boolean selected(String mode) { return module.active() && modes.selected(mode); }

    public boolean delay(Minecraft client, Object listener, Runnable handle) {
        if (!(listener instanceof ClientPacketListener connection) || client.getConnection() != connection
                || client.player == null || client.level == null || client.hasSingleplayerServer() || !selected(CUBECRAFT)) return false;
        incoming.add(new Delayed(connection, client.level, System.nanoTime(), handle));
        return true;
    }

    public void tick(Minecraft client) {
        if (selected(CUBECRAFT) && client.hasSingleplayerServer()) {
            modes.set(String.join(",", modes.choices().stream().filter(mode -> modes.selected(mode) && !mode.equals(CUBECRAFT)).toList()));
            if (client.player != null) client.player.sendSystemMessage(Component.literal("§7[Vibe] §f" + CUBECRAFT + " requires a multiplayer connection."));
        }
        if (!selected(CUBECRAFT_GUI)) {
            clickConnection = null;
            clickTick = Integer.MIN_VALUE;
        }
        flush(client, !selected(CUBECRAFT));
    }

    public void flush(Minecraft client, boolean all) {
        long now = System.nanoTime();
        while (true) {
            Delayed next = incoming.peek();
            if (next == null) return;
            if (client.getConnection() != next.connection || client.level != next.world || !next.connection.getConnection().isConnected()) {
                incoming.poll();
                continue;
            }
            int age = client.player == null ? 0 : client.player.tickCount;
            if (!all && now - next.received < delayMillis(age) * 1_000_000L) return;
            incoming.poll();
            next.handle.run();
        }
    }

    static long delayMillis(int playerTicks) { return playerTicks < 150 ? 5_000 : playerTicks < 300 ? 10_000 : 20_000; }

    public boolean outgoing(Minecraft client, Object listener, Packet<?> packet) {
        if (!client.isSameThread() || client.player == null || client.getConnection() != listener || !selected(CUBECRAFT_GUI)) return true;
        if (packet instanceof ServerboundPlayerInputPacket) return false;
        if (packet instanceof ServerboundPlayerCommandPacket command && (command.getAction() == ServerboundPlayerCommandPacket.Action.START_SPRINTING
                || command.getAction() == ServerboundPlayerCommandPacket.Action.STOP_SPRINTING)) return false;
        if (packet instanceof ServerboundContainerClickPacket && (clickConnection != client.getConnection() || clickTick != client.player.tickCount)) {
            clickConnection = client.getConnection();
            clickTick = client.player.tickCount;
            clickConnection.send(new ServerboundMovePlayerPacket.StatusOnly(client.player.onGround(), client.player.horizontalCollision));
        }
        return true;
    }
}
