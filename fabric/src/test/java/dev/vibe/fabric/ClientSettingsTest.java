package dev.vibe.fabric;

import dev.vibe.fabric.module.Modules;
import java.nio.file.Files;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class ClientSettingsTest {
    @Rule public final TemporaryFolder temporary = new TemporaryFolder();

    @Test public void restoresOnlyRegisteredSettingsWithValidatedValues() throws Exception {
        var directory = temporary.getRoot().toPath();
        var store = new ClientSettings(directory, new dev.vibe.fabric.screen.HudLayout());
        var modules = new Modules();
        modules.theme.set("Skeet");
        modules.players.module.enabled().set("On");
        modules.players.range.set("900");
        store.save(modules);
        Files.writeString(directory.resolve("client.properties"), "\nchestesp.style=unknown\n", java.nio.file.StandardOpenOption.APPEND);

        var restored = new Modules();
        store.load(restored);
        assertEquals("Skeet", restored.theme.value());
        assertTrue(restored.players.module.active());
        assertEquals(96, restored.players.range.number());
        assertEquals("Outline", restored.chests.style.value());
    }
}
