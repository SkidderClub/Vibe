package dev.vibe.fabric.module;

import dev.vibe.chat.KillsayMessages;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.ChatFormatting;
import net.minecraft.client.player.LocalPlayer;

public final class Killsay {
    private final Option mode = Option.choice("Mode", "Vibe", "Vibe", "Diablo");
    final Module module = Modules.toggle("Killsay", "Client", "Send a message after one of your observed kills", false, mode);
    private final Map<String, Long> sent = new HashMap<>();
    private LocalPlayer session;

    public void reset() { sent.clear(); session = null; }

    public void kill(LocalPlayer player, String victim, long time) {
        if (!module.active()) return;
        if (session != player) { reset(); session = player; }
        String name = ChatFormatting.stripFormatting(victim);
        if (name == null || name.isBlank()) return;
        sent.entrySet().removeIf(entry -> time - entry.getValue() >= 3500);
        if (sent.putIfAbsent(name.toLowerCase(Locale.ROOT), time) != null) return;
        String chosen = mode.value();
        int index = ThreadLocalRandom.current().nextInt(KillsayMessages.count(chosen));
        player.connection.sendChat(KillsayMessages.message(chosen, index, name));
    }
}
