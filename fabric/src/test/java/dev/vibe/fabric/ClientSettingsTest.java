package dev.vibe.fabric;

import dev.vibe.fabric.module.Modules;
import java.nio.file.Files;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class ClientSettingsTest {
    @Test public void auraReachUsesOffsetsAndMigratesOldProfiles() {
        var option = new Modules().combat.killAura.reach;
        assertEquals("Reach Extend", option.label());
        assertEquals(0, option.upper(), .0001);
        ClientSettings.migrateAuraReach(option, com.google.gson.JsonParser.parseString("{\"min\":3.15,\"max\":4.5}"));
        assertEquals(.15, option.lower(), .0001);
        assertEquals(1.5, option.upper(), .0001);
        ClientSettings.migrateAuraReach(option, new com.google.gson.JsonPrimitive("3;6.5"));
        assertEquals(0, option.lower(), .0001);
        assertEquals(3.5, option.upper(), .0001);
    }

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

    @Test public void keepsFabricVisualPreferencesAcrossLegacyPortAndResave() throws Exception {
        var directory = temporary.getRoot().toPath();
        Files.writeString(directory.resolve("session.json"), """
                {"sessionVersion":1,"modules":[
                  {"id":"CustomCrosshair","settings":{"Shape":"Cross","Movement gap":true,
                    "Length":11,"Color":"#aa1122","Cooldown Indicator":false}},
                  {"id":"BlockOverlay","settings":{"Style":"Both","Color":"Mint","Color mode":"Fade",
                    "Through walls":true,"Fill opacity":50,"Line width":3}},
                  {"id":"CustomCosmetics","settings":{"China Hat":false,"Trail":true,"Target circle":true}},
                  {"id":"Cute Visuals","settings":{"Heart trail":false,"Bed burst":true,"Color":"Violet"}}
                ]}
                """);
        var store = new ClientSettings(directory, new dev.vibe.fabric.screen.HudLayout());
        var modules = new Modules();
        store.load(modules);
        var visual = modules.visuals;
        assertTrue(visual.hair.style.is("Dynamic"));
        assertEquals(11, visual.hair.length.getInt());
        assertEquals(0xffaa1122, visual.hair.color.getArgb());
        assertFalse(visual.crosshairCooldown.on());
        assertTrue(visual.blockOverlay.outline.isEnabled());
        assertTrue(visual.blockOverlay.fill.isEnabled());
        assertTrue(visual.blockOverlay.throughWalls.isEnabled());
        assertEquals(0x8074eec7, visual.blockOverlay.fillPrimary.getArgb());
        assertEquals(3, visual.blockOverlay.outlineWidth.getInt());
        assertFalse(visual.effects.active("China Hat"));
        assertTrue(visual.effects.active("Trail"));
        assertTrue(visual.effects.active("Killaura Circle"));
        assertFalse(visual.particles.hearts.isEnabled());
        assertTrue(visual.particles.bedBurst.isEnabled());
        assertTrue(visual.particles.colorPreset.is("Custom"));
        visual.hair.style.setValue("Circle");
        visual.hair.color.setValue(0xa0113344);
        visual.effects.effects.toggle("Trail");
        store.save(modules);
        var restored = new Modules();
        store.load(restored);
        assertTrue(restored.visuals.hair.style.is("Circle"));
        assertEquals(0xa0113344, restored.visuals.hair.color.getArgb());
        assertFalse(restored.visuals.effects.active("Trail"));
        assertFalse(restored.visuals.crosshairCooldown.on());
    }

    @Test public void mapsOldPropertiesAndUpdatesHiddenList() throws Exception {
        var directory = temporary.getRoot().toPath();
        Files.writeString(directory.resolve("client.properties"), """
                customcrosshair.shape=Dot
                customcrosshair.color=Amber
                customcosmetics.china_hat=Off
                customcosmetics.jump_circle=On
                cute_visuals.heart_trail=Off
                """);
        var modules = new Modules();
        new ClientSettings(directory, new dev.vibe.fabric.screen.HudLayout()).load(modules);
        var visual = modules.visuals;
        assertTrue(visual.hair.style.is("Dot"));
        assertEquals(0xffffce72, visual.hair.color.getArgb());
        assertFalse(visual.effects.active("China Hat"));
        assertTrue(visual.effects.active("Jump Circle"));
        assertFalse(visual.particles.hearts.isEnabled());
        modules.toggleArrayVisibility(visual.crosshair);
        assertFalse(modules.arrayVisible(visual.crosshair));
        modules.toggleArrayVisibility(visual.crosshair);
        assertTrue(modules.arrayVisible(visual.crosshair));
    }
}
