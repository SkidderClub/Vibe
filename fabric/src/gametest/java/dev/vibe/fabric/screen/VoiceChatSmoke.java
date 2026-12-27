package dev.vibe.fabric.screen;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.platform.InputConstants;
import de.maxhenkel.voicechat.VoicechatClient;
import de.maxhenkel.voicechat.gui.CreateGroupScreen;
import de.maxhenkel.voicechat.gui.VoiceChatScreen;
import de.maxhenkel.voicechat.gui.VoiceChatSettingsScreen;
import de.maxhenkel.voicechat.gui.audiodevice.SelectSpeakerScreen;
import de.maxhenkel.voicechat.gui.group.JoinGroupScreen;
import de.maxhenkel.voicechat.gui.onboarding.IntroductionOnboardingScreen;
import de.maxhenkel.voicechat.gui.volume.AdjustVolumesScreen;
import de.maxhenkel.voicechat.voice.client.ClientManager;
import de.maxhenkel.voicechat.voice.client.ClientPlayerStateManager;
import de.maxhenkel.voicechat.voice.common.PlayerState;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.voice.VoiceChat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.server.IntegratedServer;

/** Simple Voice Chat in a LAN world: its keys, the Voice Chat HUD element, ESP name icons and its menus in every look. */
public final class VoiceChatSmoke {
    private static final UUID SPEAKER = UUID.nameUUIDFromBytes("speaker".getBytes()), MEMBER = UUID.nameUUIDFromBytes("member".getBytes()),
            GROUP = new UUID(1, 2);
    private static volatile boolean talking;

    private VoiceChatSmoke() { }

    public static void verify(ClientGameTestContext context) {
        context.runOnClient(c -> {
            c.getWindow().setWindowed(1280, 720);
            key(c.options.keyMappings, "key.voice_chat", InputConstants.KEY_B);
            key(c.options.keyMappings, "key.hide_icons", InputConstants.UNKNOWN.getValue());
            var used = java.util.Arrays.stream(c.options.keyMappings).filter(k -> k.getName().equals("key.voice_chat")).findFirst().orElseThrow();
            for (KeyMapping other : c.options.keyMappings)
                if (other != used && !other.getName().startsWith("key.debug.") && other.getDefaultKey().equals(used.getDefaultKey())) throw new AssertionError(other.getName() + " shares the voice chat key");
        });
        try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
            context.waitFor(c -> c.player != null && c.gui.screen() == null, 300);
            session.getServer().runCommand("time set 6000");
            context.runOnClient(c -> {
                if (!VoiceChat.available()) throw new AssertionError("Simple Voice Chat was not found");
                if (!VoiceChat.people(true, true).isEmpty()) throw new AssertionError("Voice chat must stay hidden in a closed world");
                c.gui.setScreen(new IntroductionOnboardingScreen(null));
            });
            shot(context, "voice-setup");
            context.runOnClient(c -> {
                VoicechatClient.CLIENT_CONFIG.onboardingFinished.set(true).save();
                c.gui.setScreen(null);
            });
            session.getServer().runOnServer(s -> {
                if (!((IntegratedServer)s).publishServer(net.minecraft.server.MinecraftServer.MultiplayerScope.LAN, false, 25599)) throw new AssertionError("No LAN world");
            });
            context.waitFor(c -> ClientManager.getClient() != null && ClientManager.getClient().getConnection() != null
                    && ClientManager.getClient().getConnection().isInitialized(), 400);
            context.runOnClient(c -> {
                states().put(SPEAKER, new PlayerState(SPEAKER, "Alex", false, false));
                var member = new PlayerState(MEMBER, "GroupMember", false, false);
                member.setGroup(GROUP);
                states().put(MEMBER, member);
                talking = true;
                net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(ignored -> {
                    if (!talking || ClientManager.getClient() == null) return;
                    ClientManager.getClient().getTalkCache().updateTalking(SPEAKER, false);
                });
            });
            context.waitTicks(5);
            context.runOnClient(c -> {
                var people = VoiceChat.people(false, true);
                if (people.size() != 1 || !people.getFirst().name().equals("Alex") || people.getFirst().icon() != VoiceChat.Icon.TALKING)
                    throw new AssertionError("Expected one speaker, got " + people);
                if (VoiceChat.nameTag(MEMBER) != VoiceChat.Icon.GROUP) throw new AssertionError("Another group has no icon");
                if (!HudVoice.replacesIcons()) throw new AssertionError("The element must replace the icons");
                set("group", GROUP);
                if (VoiceChat.people(false, true).size() != 2) throw new AssertionError("Silent group members are missing");
                if (VoiceChat.people(false, false).size() != 1) throw new AssertionError("Group members can't be hidden");
                VoicechatClient.CLIENT_CONFIG.hideIcons.set(true);
                if (!VoiceChat.people(true, true).isEmpty()) throw new AssertionError("Hidden icons must hide the element");
                VoicechatClient.CLIENT_CONFIG.hideIcons.set(false);

                var esp = VibeFabric.MODULES.players;
                esp.modes.set("2D");
                esp.module.enabled().set("On");
                var dummy = new RemotePlayer(c.level, new GameProfile(SPEAKER, "Alex"));
                dummy.setId(910_001);
                dummy.snapTo(c.player.getX(), c.player.getY(), c.player.getZ() + 4, 180, 0);
                c.level.addEntity(dummy);
                c.player.setYRot(0);
                c.player.setXRot(0);
            });
            for (String look : List.of("Lavalamp", "Vibe", "Skeet", "LiquidGlass", "Windows 8", "Windows XP", "Wii")) {
                String name = "voice-" + look.toLowerCase(java.util.Locale.ROOT).replace(" ", "");
                context.runOnClient(c -> {
                    VibeFabric.HUD.general.theme.set(look);
                    VibeFabric.MODULES.menuStyle.set(look);
                    c.gui.setScreen(null);
                });
                shot(context, name + "-hud");
                Map<String, Supplier<Screen>> screens = new LinkedHashMap<>();
                screens.put("menu", VoiceChatScreen::new);
                screens.put("settings", VoiceChatSettingsScreen::new);
                screens.put("volumes", AdjustVolumesScreen::new);
                screens.put("create", CreateGroupScreen::new);
                screens.put("speakers", () -> new SelectSpeakerScreen(null));
                screens.put("groups", JoinGroupScreen::new);
                screens.put("setup", () -> new IntroductionOnboardingScreen(null));
                screens.forEach((id, screen) -> {
                    context.runOnClient(c -> c.gui.setScreen(screen.get()));
                    shot(context, name + "-" + id);
                });
            }
            context.runOnClient(c -> c.gui.setScreen(HudEditor.create(null)));
            shot(context, "voice-editor");
            context.runOnClient(c -> {
                VibeFabric.HUD.voice.element.shown.set("Off");
                VibeFabric.HUD.voice.options.stream().filter(o -> o.label().equals("Voice Chat Themed Menus")).findFirst().orElseThrow().set("Off");
                c.gui.setScreen(null);
            });
            shot(context, "voice-off-hud");
            context.runOnClient(c -> c.gui.setScreen(new VoiceChatScreen()));
            shot(context, "voice-off-menu");
            talking = false;
            context.runOnClient(c -> c.gui.setScreen(null));
        }
    }

    private static void key(KeyMapping[] keys, String name, int expected) {
        for (KeyMapping key : keys) if (key.getName().equals(name)) {
            if (key.getDefaultKey().getValue() != expected) throw new AssertionError(name + " starts on " + key.getDefaultKey().getName());
            return;
        }
        throw new AssertionError("Missing key " + name);
    }

    @SuppressWarnings("unchecked")
    private static Map<UUID, PlayerState> states() {
        try {
            var field = ClientPlayerStateManager.class.getDeclaredField("states");
            field.setAccessible(true);
            return (Map<UUID, PlayerState>)field.get(ClientManager.getPlayerStateManager());
        } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }

    private static void set(String name, Object value) {
        try {
            var field = ClientPlayerStateManager.class.getDeclaredField(name);
            field.setAccessible(true);
            field.set(ClientManager.getPlayerStateManager(), value);
        } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }

    private static void shot(ClientGameTestContext context, String name) {
        context.waitTicks(12);
        context.takeScreenshot(name);
    }
}
