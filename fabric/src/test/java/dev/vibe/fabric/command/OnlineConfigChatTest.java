package dev.vibe.fabric.command;

import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.ClientSettings;
import dev.vibe.fabric.module.Modules;
import dev.vibe.fabric.screen.HudLayout;
import java.util.HashMap;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class OnlineConfigChatTest {
    @Rule public final TemporaryFolder temporary = new TemporaryFolder();

    @Test public void fourLoadButtonsUseTheExpectedVisualAndKeybindFlags() throws Exception {
        var profile = JsonParser.parseString("""
                {"modules":[
                  {"id":"Sprint","enabled":true,"keyName":"rshift"},
                  {"id":"FullBright","enabled":true}
                ]}
                """).getAsJsonObject();
        var loadedKey = FabricCommands.parseKey("rshift");
        for (OnlineConfigChat.Mode mode : OnlineConfigChat.Mode.values()) {
            var modules = new Modules();
            modules.sprint.enabled().set("Off");
            modules.fullbright.enabled().set("Off");
            var bound = new HashMap<Modules.Module, InputConstants.Key>();
            var settings = new ClientSettings(temporary.newFolder(mode.name()).toPath(), new HudLayout(), new ClientSettings.Keybinds() {
                @Override public InputConstants.Key get(Modules.Module module) { return bound.getOrDefault(module, InputConstants.UNKNOWN); }
                @Override public void set(Modules.Module module, InputConstants.Key key) { bound.put(module, key); }
            });
            assertTrue(settings.loadOnline(modules, "fixture", profile, mode.keybinds, mode.visuals));
            assertTrue(modules.sprint.active());
            boolean expectedKeys = mode == OnlineConfigChat.Mode.ALL || mode == OnlineConfigChat.Mode.NO_VISUALS;
            boolean expectedVisuals = mode == OnlineConfigChat.Mode.ALL || mode == OnlineConfigChat.Mode.NO_KEYBINDS;
            assertEquals(expectedKeys ? loadedKey : InputConstants.UNKNOWN,
                    bound.getOrDefault(modules.sprint, InputConstants.UNKNOWN));
            assertEquals(expectedVisuals, modules.fullbright.active());
        }
    }
}
