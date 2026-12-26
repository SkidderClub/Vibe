package dev.vibe.fabric.module;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

public final class IqZellen {
    public final Modules.Module module = Modules.toggle("IQ zellen", "Meme", "Plays every sound five times at half volume", false);

    public void enabled(Minecraft client) {
        if (client.player != null)
            client.gui.hud.getChat().addClientSystemMessage(Component.literal("mehr sounds als IQ zellen"));
    }
}
