package dev.vibe.fabric.voice;

import com.mojang.authlib.GameProfile;
import de.maxhenkel.voicechat.VoicechatClient;
import de.maxhenkel.voicechat.gui.onboarding.OnboardingManager;
import de.maxhenkel.voicechat.plugins.ClientPluginManager;
import de.maxhenkel.voicechat.voice.client.ClientManager;
import de.maxhenkel.voicechat.voice.client.MicrophoneActivationType;
import dev.vibe.fabric.VibeFabric;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;

/** Reads the state of Simple Voice Chat, which is a separate mod and may be missing or replaced by another version. */
public final class VoiceChat {
    public enum Icon { NONE, TALKING, WHISPERING, MUTED, DISABLED, DISCONNECTED, GROUP }
    public record Person(UUID id, String name, Icon icon, boolean self) { }

    private static boolean available = FabricLoader.getInstance().isModLoaded("voicechat");

    private VoiceChat() { }

    public static boolean available() { return available; }

    /** Yourself first, when there is something to show, then your group and everyone else who is speaking. */
    public static List<Person> people(boolean self, boolean group) {
        if (!available) return List.of();
        try { return State.people(Minecraft.getInstance(), self, group); }
        catch (LinkageError error) { return unsupported(error, List.of()); }
    }

    /** The icon Simple Voice Chat would draw next to this player's name tag. */
    public static Icon nameTag(UUID player) {
        if (!available) return Icon.NONE;
        try { return State.nameTag(Minecraft.getInstance(), player); }
        catch (LinkageError error) { return unsupported(error, Icon.NONE); }
    }

    private static <T> T unsupported(LinkageError error, T fallback) {
        available = false;
        VibeFabric.LOGGER.warn("This version of Simple Voice Chat does not work with the Voice Chat HUD", error);
        return fallback;
    }

    /** Kept apart, so its classes are only looked up while the mod is installed. */
    private static final class State {
        private static ClientPacketListener connected;

        /** A server without voice chat would otherwise show as disconnected all the time. */
        private static boolean visible(Minecraft client) {
            if (client.getConnection() == null || VoicechatClient.CLIENT_CONFIG.hideIcons.get() || OnboardingManager.isOnboarding()) return false;
            var voice = ClientManager.getClient();
            if (voice != null && voice.getConnection() != null && voice.getConnection().isInitialized()) connected = client.getConnection();
            return connected == client.getConnection() || ClientPluginManager.instance().shouldForceShowIcons();
        }

        static List<Person> people(Minecraft client, boolean self, boolean group) {
            if (client.player == null || !visible(client) || !ClientPluginManager.instance().shouldRenderHudIcons()) return List.of();
            var people = new ArrayList<Person>();
            GameProfile own = client.getGameProfile();
            Icon status = own(self);
            if (status != Icon.NONE) people.add(new Person(client.player.getUUID(), own.name(), status, true));
            var states = ClientManager.getPlayerStateManager();
            UUID room = group ? states.getGroupID() : null;
            var others = new ArrayList<Person>();
            for (var state : states.getPlayerStates(false)) {
                UUID id = state.getUuid();
                if (id.equals(client.player.getUUID())) continue;
                Icon icon = speaking(id);
                boolean member = room != null && room.equals(state.getGroup());
                if (icon == Icon.NONE && !member) continue;
                if (icon == Icon.NONE && state.isDisabled()) icon = Icon.DISABLED;
                (member ? people : others).add(new Person(id, state.getName(), icon, false));
            }
            people.addAll(others);
            return people;
        }

        private static Icon own(boolean shown) {
            if (!shown) return Icon.NONE;
            var states = ClientManager.getPlayerStateManager();
            if (states.isDisconnected()) return Icon.DISCONNECTED;
            if (states.isDisabled()) return Icon.DISABLED;
            if (states.isMuted() && VoicechatClient.CLIENT_CONFIG.microphoneActivationType.get() == MicrophoneActivationType.VOICE) return Icon.MUTED;
            var voice = ClientManager.getClient();
            var microphone = voice == null ? null : voice.getMicThread();
            if (microphone == null) return Icon.NONE;
            return microphone.isWhispering() ? Icon.WHISPERING : microphone.isTalking() ? Icon.TALKING : Icon.NONE;
        }

        private static Icon speaking(UUID player) {
            var voice = ClientManager.getClient();
            if (voice == null) return Icon.NONE;
            return voice.getTalkCache().isWhispering(player) ? Icon.WHISPERING : voice.getTalkCache().isTalking(player) ? Icon.TALKING : Icon.NONE;
        }

        static Icon nameTag(Minecraft client, UUID player) {
            if (client.player == null || player.equals(client.player.getUUID()) || !visible(client)
                    || !VoicechatClient.CLIENT_CONFIG.showNametagIcons.get()) return Icon.NONE;
            Icon icon = speaking(player);
            if (icon != Icon.NONE) return icon;
            var states = ClientManager.getPlayerStateManager();
            if (states.isPlayerDisconnected(player)) return Icon.DISCONNECTED;
            UUID group = states.getGroup(player);
            if (group != null && !group.equals(states.getGroupID())) return Icon.GROUP;
            return states.isPlayerDisabled(player) ? Icon.DISABLED : Icon.NONE;
        }
    }
}
