package dev.vibe.fabric.module;

import dev.vibe.debuginfo.DebugInfoEntry;
import dev.vibe.debuginfo.DebugInfoSnapshot;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.hud.ServerTickRate;
import dev.vibe.input.ClickStats;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;

/** The original DebugInfo rows backed by the Minecraft 26.4 client. */
public final class DebugInfo implements DebugInfoSnapshot.DisplayOptions {
    private final Map<String, Option> metrics = new LinkedHashMap<>();
    private static final String TOP_LEFT = "Top Left";
    public final Option position = Option.choice("Position", TOP_LEFT, TOP_LEFT, "Top Right", "Bottom Left", "Bottom Right");
    public final Option offsetX = Option.number("Offset X", 8, 0, 400, 2);
    public final Option offsetY = Option.number("Offset Y", 42, 0, 400, 2);
    public final Option scale = Option.decimal("Scale", 1, .6, 1.5, .05);
    public final Option header = Option.toggle("Show Header", true);
    public final Option background = Option.toggle("Background", true);
    private final Option colored = Option.toggle("Color Values", true);
    public final Option hideInF3 = Option.toggle("Hide In F3", true);
    public final Option accent = Option.color("Accent Color", "#4CC9F0FF");
    public final Option backgroundAlpha = Option.number("Background Alpha", 170, 0, 255, 5).when(background::on);
    public final Modules.Module module;

    private LocalPlayer lastPlayer;
    private Vec3 lastPosition;
    private List<DebugInfoEntry> entries = List.of();
    private int ping = -1, jitter;
    private long nextPingSample;

    DebugInfo() {
        for (String name : List.of("Ping", "TPS", "CPS", "BPS", "FPS", "Coordinates", "Facing", "Timer", "Packets", "Memory"))
            metrics.put(name, Option.toggle(name, true));
        for (String name : List.of("Server", "Biome", "Entities", "Player State", "Chunk & Light", "Active Modules"))
            metrics.put(name, Option.toggle(name, false));
        var options = new ArrayList<>(metrics.values());
        options.addAll(List.of(position, offsetX, offsetY, scale, header, background, colored, hideInF3, accent, backgroundAlpha));
        module = Modules.toggle("DebugInfo", "Client", "Display live ping, TPS, CPS, BPS and client telemetry on screen",
                false, options.toArray(Option[]::new));
    }

    @Override public boolean showMetric(String metric) { return metrics.get(metric).on(); }
    @Override public boolean colorValues() { return colored.on(); }
    public List<DebugInfoEntry> entries() { return entries; }

    public void tick(Minecraft client) {
        var player = module.active() ? client.player : null;
        if (lastPlayer != player) {
            lastPlayer = player;
            lastPosition = null;
            nextPingSample = 0;
            ping = -1;
            jitter = 0;
            entries = List.of();
        }
        if (player == null || client.level == null) return;
        var world = client.level;
        var server = client.getCurrentServer();
        var listener = client.getConnection();
        var connection = listener == null ? null : listener.getConnection();
        var pos = player.blockPosition();
        long now = System.nanoTime() / 1_000_000L;
        boolean local = client.hasSingleplayerServer();
        if (now >= nextPingSample) {
            nextPingSample = now + 500;
            var info = listener == null ? null : listener.getPlayerInfo(player.getUUID());
            int currentPing = info == null ? -1 : info.getLatency();
            jitter = ping >= 0 && currentPing >= 0 ? Math.abs(currentPing - ping) : 0;
            ping = currentPing;
        }
        var timer = VibeFabric.MODULES.world;
        float speed = timer.timer.active() ? (float)timer.timerSpeed.decimal() : 1f;
        double bps = lastPosition == null ? 0 : player.position().subtract(lastPosition).horizontalDistance() * 20 * speed;
        lastPosition = player.position();
        Runtime runtime = Runtime.getRuntime();
        boolean loaded = world.hasChunkAt(pos);
        String biome = loaded && showMetric("Biome") ? world.getBiome(pos).unwrapKey().map(key -> key.identifier().getPath()).orElse("") : "";
        var modules = VibeFabric.MODULES.all;
        int enabled = showMetric("Active Modules") ? (int)modules.stream().filter(Modules.Module::active).count() : 0;
        entries = new DebugInfoSnapshot(local, ping, local ? 0 : jitter, local ? 20 : ServerTickRate.value(listener, now),
                ClickStats.leftCps(), ClickStats.rightCps(), bps, client.getFps(),
                player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot(), speed,
                connection == null ? 0 : Math.round(connection.getAverageSentPackets()),
                connection == null ? 0 : Math.round(connection.getAverageReceivedPackets()),
                (runtime.totalMemory() - runtime.freeMemory()) >> 20, runtime.maxMemory() >> 20,
                server == null ? "" : server.ip, biome, world.getEntityCount(), world.players().size(),
                player.onGround(), player.getDeltaMovement().y, player.hurtTime, pos.getX() >> 4, pos.getZ() >> 4,
                loaded ? world.getBrightness(LightLayer.BLOCK, pos) : 0, loaded ? world.getBrightness(LightLayer.SKY, pos) : 0,
                enabled, modules.size()).buildEntries(this);
    }
}
