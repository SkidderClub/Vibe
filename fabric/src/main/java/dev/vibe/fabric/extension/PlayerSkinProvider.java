package dev.vibe.fabric.extension;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.player.PlayerSkin;

/** Optional local skin replacement service supplied by a Vibe extension. */
@FunctionalInterface
public interface PlayerSkinProvider {
    PlayerSkin skin(AbstractClientPlayer player, PlayerSkin original);
}
