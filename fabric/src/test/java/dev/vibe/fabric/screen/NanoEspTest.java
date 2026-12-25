package dev.vibe.fabric.screen;

import dev.vibe.fabric.ClientSettings;
import dev.vibe.fabric.module.EspEffects.NanoSettings;
import dev.vibe.fabric.module.EspEffects.ShaderEffect;
import dev.vibe.fabric.module.Modules;
import dev.vibe.fabric.render.ShaderEsp;
import java.util.List;
import java.util.Set;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import static org.junit.Assert.*;

public class NanoEspTest {
    @Rule public final TemporaryFolder temporary = new TemporaryFolder();

    @Test public void torusAndCosmeticsKeepTheirOwnGlowSettings() {
        var settings = new ClientSettings(temporary.getRoot().toPath(), new HudLayout());
        var modules = new Modules();
        var hit = modules.visuals.hit;
        var effects = modules.visuals.effects;
        assertFalse(hit.torusMode.isVisible());
        assertFalse(hit.torusColor.isVisible());
        hit.modes.setValue(Set.of("Torus"));
        assertTrue(hit.torusMode.is("Shizoid"));
        assertTrue(hit.torusMode.isVisible());
        assertTrue(hit.torusNoise.isVisible());
        hit.torusMode.setValue("N an o");
        assertTrue(hit.torusColor.isVisible());
        assertFalse(hit.torusNoise.isVisible());
        hit.torusColor.setValue(0xaaee3862);
        hit.torusWidth.setValue(2.75);
        hit.torusGlowRadius.setValue(24d);
        hit.torusGlowStrength.setValue(.65);
        assertFalse(effects.hatGlow.isEnabled());
        assertFalse(effects.trailGlow.isEnabled());
        assertFalse(effects.trailGlow.isVisible());
        assertFalse(effects.jumpGlow.isVisible());
        effects.effects.setValue(Set.of("China Hat", "Trail", "Jump Circle"));
        effects.hatGlow.setEnabled(true);
        assertTrue(effects.trailGlow.isVisible());
        assertFalse(effects.trailGlow.isEnabled());
        effects.trailGlow.setEnabled(true);
        assertTrue(effects.jumpGlow.isVisible());
        assertFalse(effects.jumpGlow.isEnabled());
        effects.jumpGlow.setEnabled(true);
        settings.save(modules);
        var restored = new Modules();
        settings.load(restored);
        var saved = restored.visuals.hit;
        assertTrue(saved.nanoTorus());
        assertEquals(0xaaee3862, saved.torusColor.getArgb());
        assertEquals(2.75, saved.torusWidth.getDouble(), .0001);
        assertEquals(24, saved.torusGlowRadius.getInt());
        assertEquals(.65, saved.torusGlowStrength.getDouble(), .0001);
        assertTrue(restored.visuals.effects.hatGlow.isEnabled());
        assertTrue(restored.visuals.effects.trailGlow.isEnabled());
        assertTrue(restored.visuals.effects.jumpGlow.isVisible());
        assertTrue(restored.visuals.effects.jumpGlow.isEnabled());
    }

    @Test public void independentFromChamsArmorAndOtherShaders() {
        var players = new Modules().players;
        var nano = (NanoSettings)players.effects.shaders("Players").get(ShaderEffect.NANO);
        assertFalse(nano.outlineWidth.isVisible());
        players.modes.set("N an o");
        nano.range.setValue(16d);
        assertEquals(0xffc0e700, ShaderEsp.appearance(players, false, "Players", 16));
        assertEquals(0, ShaderEsp.appearance(players, false, "Players", 17));
        assertEquals(0xffc0e700, ShaderEsp.armorMask(0xffc0e700));
        players.modes.set("Chams,ShaderFire,ShaderGlow,ShaderGlass,ShaderWaves,N an o");
        assertEquals(0xffffe701, ShaderEsp.appearance(players, true, "Friends", 12));
        assertEquals(0xffdfe802, ShaderEsp.armorMask(ShaderEsp.appearance(players, false, "Targets", 12)));
        assertEquals(0xff9fe700, ShaderEsp.appearance(players, false, "Players", 20));
        players.profiles.edit.set("Friends");
        players.profiles.selectedGroup().defaults.set("Off");
        assertNotSame(nano, players.effects.shaders("Friends").get(ShaderEffect.NANO));
        assertEquals(0xffdfe701, ShaderEsp.appearance(players, false, "Friends", 20));
    }

    @Test public void chestMasksCarryTheirDistanceFade() {
        var chests = new Modules().chests;
        chests.modes.set("N an o");
        int mask = ShaderEsp.appearance(chests, false, "Players", 10);
        assertEquals(0xffc0e703, mask);
        assertEquals(mask, ShaderEsp.faded(mask, 1));
        assertEquals(0xffc0d803, ShaderEsp.faded(mask, .5));
        assertEquals(0, ShaderEsp.faded(mask, 0));
    }

    @Test public void editorAndSavedProfilesShareTheThreeGradients() throws Exception {
        var settings = new ClientSettings(temporary.getRoot().toPath(), new HudLayout());
        var modules = new Modules();
        int radius = 11;
        for (var esp : List.of(modules.players, modules.chests, modules.items)) {
            esp.modes.set("N an o");
            var nano = (NanoSettings)esp.effects.shaders("Players").get(ShaderEffect.NANO);
            assertTrue(nano.color.isVisible());
            assertFalse(nano.behindWallsColor.isVisible());
            nano.separateWallColor.setEnabled(true);
            assertTrue(nano.behindWallsColor.isVisible());
            nano.colorMode.setValue("Global Gradient");
            nano.glowRadius.setValue((double)radius++);
            assertFalse(nano.color.isVisible());
            var gradient = esp.shaderGradient("Players");
            gradient.colors.getFirst().setValue(0xff24babe);
            var rows = new EspEditorRows(esp, Set.of()).rows();
            assertTrue(rows.stream().anyMatch(row -> row.header() && row.title().equals("N an o")));
            assertTrue(rows.stream().anyMatch(row -> row.gradient() == gradient));
            assertTrue(rows.stream().anyMatch(row -> row.option() == esp.effects.control(nano.glowRadius)));
        }
        settings.save(modules);
        var restored = new Modules();
        settings.load(restored);
        radius = 11;
        for (var esp : List.of(restored.players, restored.chests, restored.items)) {
            assertEquals(64, esp.mask());
            assertTrue(esp.effects.shaders("Players").usesGradient());
            var nano = (NanoSettings)esp.effects.shaders("Players").get(ShaderEffect.NANO);
            assertEquals(radius++, nano.glowRadius.getInt());
            assertTrue(nano.separateWallColor.isEnabled());
            assertEquals(0xff24babe, esp.shaderGradient("Players").colors.getFirst().getArgb());
        }
    }
}
