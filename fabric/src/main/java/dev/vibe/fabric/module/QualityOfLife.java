package dev.vibe.fabric.module;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.pit.PitStatus;
import dev.vibe.fabric.render.VisualFeedback;
import java.util.Collection;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.scores.PlayerTeam;

public final class QualityOfLife {
    private static String lastTitle = "", lastMode = "";

    private QualityOfLife() { }

    public static boolean hideBackground(Screen screen) {
        var settings = VibeFabric.MODULES.client;
        if (!settings.qolActive("Hide Black Background") || Minecraft.getInstance().level == null
                || screen instanceof ChatScreen || screen instanceof DisconnectedScreen) return false;
        if (screen instanceof InventoryScreen) return settings.qolGuiTargets.selected("Inventory");
        if (screen instanceof PauseScreen) return settings.qolGuiTargets.selected("ESC");
        return settings.qolGuiTargets.selected("Other Vanilla GUIs")
                && screen.getClass().getName().startsWith("net.minecraft.client.gui.");
    }

    static String mode(String title) {
        String text = PitStatus.plain(title).toUpperCase(Locale.ROOT);
        if (text.matches(".*\\bBED\\s*WARS\\b.*")) return "Bedwars";
        if (text.matches(".*\\bSKY\\s*WARS\\b.*")) return "Skywars";
        if (text.matches(".*\\bPIT\\b.*")) return "Pit";
        if (text.matches(".*\\b(?:BLITZ\\s*SG|SURVIVAL\\s*GAMES)\\b.*")) return "Survivalgames";
        return "";
    }

    private static boolean filtering(String view) {
        var settings = VibeFabric.MODULES.client;
        if (!settings.qolActive("RealRewoundPlayers") || !settings.qolViews.selected(view)) return false;
        var client = Minecraft.getInstance();
        if (client.level == null || client.player == null) return false;
        var sidebar = PitStatus.sidebar(client);
        if (sidebar == null) return false;
        // All players share the same sidebar. Only parse the title when it changes.
        String title = sidebar.getDisplayName().getString();
        if (!title.equals(lastTitle)) {
            lastMode = mode(title);
            lastTitle = title;
        }
        return !lastMode.isEmpty() && settings.qolModes.selected(lastMode);
    }

    public static float opacity(Player player) {
        var client = VibeFabric.MODULES.client;
        return player != null && player.isInvisible() && client.qolActive("AntiInvisibility")
                ? client.qolInvisibleAlpha.number() / 255f : 1f;
    }

    public static int tint(int argb, float opacity) {
        return (argb & 0x00ffffff) | Math.round((argb >>> 24) * opacity) << 24;
    }

    private static boolean starred(PlayerInfo info) {
        if (info == null) return false;
        var name = info.getTabListDisplayName();
        if (name == null) name = PlayerTeam.formatNameForTeam(info.getTeam(), Component.literal(info.getProfile().name()));
        return PitStatus.plain(name.getString()).startsWith("*");
    }

    public static boolean showEsp(Player player) {
        if (!filtering("ESP") || VisualFeedback.isDummy(player)) return true;
        var connection = Minecraft.getInstance().getConnection();
        return connection != null && starred(connection.getPlayerInfo(player.getUUID()));
    }

    public static Collection<PlayerInfo> tab(Collection<PlayerInfo> all) {
        return filtering("Tab") ? all.stream().filter(QualityOfLife::starred).toList() : all;
    }

    public static boolean valid(PositionMoveRotation change) {
        return change.position().isFinite() && change.deltaMovement().isFinite()
                && Float.isFinite(change.xRot()) && Float.isFinite(change.yRot());
    }

    public static boolean valid(ClientboundLevelParticlesPacket packet) {
        return packet.count() >= 0 && packet.count() <= 10000
                && Double.isFinite(packet.x()) && Double.isFinite(packet.y()) && Double.isFinite(packet.z())
                && Float.isFinite(packet.xDist()) && Float.isFinite(packet.yDist()) && Float.isFinite(packet.zDist())
                && Float.isFinite(packet.xMaxSpeed()) && Float.isFinite(packet.yMaxSpeed()) && Float.isFinite(packet.zMaxSpeed());
    }
}
