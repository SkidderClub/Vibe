package dev.vibe.fabric.module;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;

/** Always-on shared friend policy for all Fabric combat modules. */
public final class FriendsModule {
    public final Option noFriends = Option.toggle("NoFriends", false);
    public final Option deathmatch = Option.toggle("Deathmatch", false).when(() -> !noFriends.on());
    public final Module module = new Module("Friends", "Client", "Keep saved friends out of combat",
            null, List.of(noFriends, deathmatch));

    public boolean isFriend(Player player) {
        return player != null && VibeFabric.FRIENDS.find(player.getGameProfile().name()) != null;
    }

    public boolean shouldAttack(Player player) {
        if (noFriends.on() || player == null || !isFriend(player)) return true;
        if (!deathmatch.on()) return false;
        var client = Minecraft.getInstance();
        if (client.level == null) return false;
        for (Player other : client.level.players()) {
            if (other == player || other == client.player || !other.isAlive()) continue;
            if (!isFriend(other)) return false;
        }
        return true;
    }
}
