package dev.vibe.fabric.extension;

import net.minecraft.client.player.AbstractClientPlayer;

/** Allows an extension's cape layer to replace the player's vanilla cape. */
@FunctionalInterface
public interface PlayerCapeProvider {
    boolean replacesVanillaCape(AbstractClientPlayer player);
}
