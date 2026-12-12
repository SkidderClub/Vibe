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
        var glow=dev.vibe.fabric.module.EspEffects.ShaderEffect.GLOW;
        modules.players.effects.shaders("Players").get(glow).range.setValue(900d);
        modules.players.modes.set("3D,ShaderGlow,Chams");
        modules.players.effects.chams("Players",true).getArmor().setEnabled(false);
        modules.hypixel.getPitTarget().setValue("TestPlayer");
        modules.rewoundPit.perk2.setValue("Vampire");
        modules.gta8.graphics.setValue("Low");
        store.save(modules);
        Files.writeString(directory.resolve("client.properties"), "\nchestesp.2d_box_style=unknown\n", java.nio.file.StandardOpenOption.APPEND);

        var restored = new Modules();
        store.load(restored);
        assertEquals("Skeet", restored.theme.value());
        assertTrue(restored.players.module.active());
        assertEquals(128, restored.players.effects.shaders("Players").get(glow).range.getInt());
        assertTrue(restored.players.modes.selected("ShaderGlow"));
        assertTrue(restored.players.modes.selected("Chams"));
        org.junit.Assert.assertFalse(restored.players.effects.chams("Players",true).getArmor().isEnabled());
        assertEquals("TestPlayer",restored.hypixel.getPitTarget().getValue());
        assertEquals("Vampire",restored.rewoundPit.perk2.getValue());
        assertEquals("Low",restored.gta8.graphics.getValue());
        assertEquals("Corners", restored.chests.chest.boxStyle.value());
    }
}
