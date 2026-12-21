package dev.vibe.fabric.module;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ServerboundKeepAlivePacket;
import net.minecraft.network.protocol.common.ServerboundPongPacket;
import net.minecraft.network.protocol.game.ServerboundChatPacket;
import net.minecraft.network.protocol.game.ServerboundChatCommandPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** Legacy's timed selection of block collisions and connection-bound blink. */
public final class ChatterBlinkPhase {
    private final BlinkPackets packets = new BlinkPackets();
    private LocalPlayer player;
    private ClientLevel world;
    private Set<Block> blocks = Set.of();
    private long until;
    private int duration;

    public boolean start(List<String> ids, int time, long now) {
        tick(now);
        var client = Minecraft.getInstance();
        if (player != null || client.player == null || client.level == null || client.getConnection() == null
                || !client.player.isAlive() || time < 100 || time > 60_000 || ids == null || ids.isEmpty()) return false;
        var selected = new HashSet<Block>();
        for (String id : ids) {
            var key = Identifier.tryParse(id == null ? "" : id);
            if (key == null) return false;
            if (key.getNamespace().equals("minecraft") && (key.getPath().equals("stained_glass")
                    || key.getPath().equals("stained_glass_pane"))) {
                for (var entry : BuiltInRegistries.BLOCK.keySet())
                    if (entry.getPath().endsWith("_" + key.getPath())) selected.add(BuiltInRegistries.BLOCK.getValue(entry));
                continue;
            }
            if (!BuiltInRegistries.BLOCK.containsKey(key)) return false;
            var block = BuiltInRegistries.BLOCK.getValue(key);
            if (block == Blocks.AIR) return false;
            selected.add(block);
        }
        player = client.player;
        world = client.level;
        blocks = Set.copyOf(selected);
        until = now + time;
        duration = time;
        return true;
    }

    public void tick(long now) {
        if (player != null && (!valid() || now >= until)) stop(valid());
    }

    private boolean valid() {
        if (player == null) return false;
        var client = Minecraft.getInstance();
        return player != null && player == client.player && world == client.level && player.isAlive()
                && client.getConnection() == player.connection;
    }

    public boolean active() { return valid() && System.nanoTime() / 1_000_000 < until; }
    public boolean removes(Block block, Object entity) { return entity == player && active() && blocks.contains(block); }

    public boolean cancelPush(Object entity) {
        if (entity != player || !active()) return false;
        var body = player.getBoundingBox().inflate(.1, 0, .1);
        for (var pos : BlockPos.betweenClosed(BlockPos.containing(body.minX, body.minY, body.minZ),
                BlockPos.containing(body.maxX, body.maxY, body.maxZ)))
            if (blocks.contains(world.getBlockState(pos).getBlock())
                    && !world.getBlockState(pos).getCollisionShape(world, pos).isEmpty()) return true;
        return false;
    }

    public boolean allowOutgoing(Packet<?> packet) {
        tick(System.nanoTime() / 1_000_000);
        return !active() || packet instanceof ServerboundKeepAlivePacket || packet instanceof ServerboundPongPacket
                || packet instanceof ServerboundChatPacket || packet instanceof ServerboundChatCommandPacket
                || !packets.hold(Minecraft.getInstance(), packet);
    }

    public void stop(boolean send) {
        if (player == null) return;
        boolean valid = valid();
        player = null;
        world = null;
        blocks = Set.of();
        packets.release(Minecraft.getInstance(), send && valid);
    }

    public float progress() {
        return active() ? Math.min(1, (until - System.nanoTime() / 1_000_000) / (float)duration) : -1;
    }
}
