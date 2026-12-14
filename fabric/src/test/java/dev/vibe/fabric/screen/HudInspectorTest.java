package dev.vibe.fabric.screen;

import dev.vibe.fabric.ClientSettings;
import dev.vibe.fabric.module.Modules;
import java.nio.file.Files;
import java.util.List;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import static org.junit.Assert.*;

public class HudInspectorTest {
    @Rule public final TemporaryFolder temporary = new TemporaryFolder();

    @Test public void glassControlsAreSharedAndConditional() {
        var client = new Modules().client;
        var hud = new HudLayout(client);
        var notice = hud.elements.stream().filter(e -> e.name.equals("Notifications")).findFirst().orElseThrow();
        for (String theme : List.of("LiquidGlass", "Lavalamp")) {
            notice.style.set(theme);
            var options = hud.inspectorOptions(notice, client);
            assertTrue(options.contains(client.glassTint));
            assertTrue(options.contains(client.glassBlurStrength));
            assertFalse(options.stream().anyMatch(o -> o.label().equals("Notifications Background Color")));
            assertFalse(hud.options(notice).contains(client.glassTint));
        }
        client.glassBlur.set("Off");
        assertFalse(hud.inspectorOptions(notice, client).contains(client.glassBlurStrength));
        notice.style.set("Skeet");
        var options = hud.inspectorOptions(notice, client);
        assertFalse(options.contains(client.glassTint));
        assertFalse(options.stream().anyMatch(o -> o.label().equals("Notifications Corners")));
        assertTrue(options.stream().anyMatch(o -> o.label().equals("Notifications Background Color")));
        hud.instruments.bar.style.set("Lavalamp");
        assertFalse(hud.inspectorOptions(hud.instruments.bar, client).contains(client.glassTint));
    }

    @Test public void lavalampIsDefaultWhenOffered() {
        var hud = new HudLayout(new Modules().client);
        for (var element : hud.elements) if (element.style.choices().contains("Lavalamp"))
            assertEquals(element.key(), "Lavalamp", element.theme());
    }

    @Test public void musicUsesModuleSettingsForBothEditorsAndPreservesLegacyScale() {
        var modules = new Modules();
        var client = modules.client;
        var hud = new HudLayout(client);
        var music = hud.music.element;
        assertFalse(music.enabled());
        hud.toggle(music);
        assertTrue(client.music.active());
        assertEquals("Lavalamp", music.theme());
        assertTrue(hud.inspectorOptions(music, client).contains(client.glassTint));
        music.style.set("Vibe");
        var controls = hud.inspectorOptions(music, client);
        assertEquals(List.of("HUD Width", "HUD Scale", "Cover Art", "Blurred Cover Background", "Track Progress",
                "Scroll Long Titles", "Hide When Idle"), controls.stream().map(Modules.Option::label).toList());
        assertTrue(client.music.options().containsAll(controls));
        controls.get(0).set("320");
        controls.get(1).set("1.5");
        controls.get(2).set("Off");
        hud.music.measure(960, 540);
        assertEquals(480, music.width());
        assertEquals(96, music.height());
        hud.music.measure(328, 200);
        assertEquals(320, music.width());
        assertFalse(client.musicSettings.cover.isEnabled());
        hud.toggle(music);
        assertFalse(music.enabled());
        assertTrue(client.music.active());
        client.glassTint.setArgb(0x5782b3aa);
        var dir = temporary.getRoot().toPath();
        new ClientSettings(dir, hud).save(modules);
        var restored = new Modules();
        var other = new HudLayout(restored.client);
        new ClientSettings(dir, other).load(restored);
        assertFalse(other.music.element.enabled());
        assertTrue(restored.client.music.active());
        assertEquals(320, restored.client.musicSettings.hudWidth.getInt());
        assertEquals(0x5782b3aa, restored.client.glassTint.argb());
    }

    @Test public void earlyFabricMusicSettingsMigrateOnlyOnce() throws Exception {
        var dir = temporary.getRoot().toPath();
        Files.createDirectories(dir.resolve("configs"));
        Files.writeString(dir.resolve("configs/early.json"), """
            {"hud":{"hud.music":{"shown":true,"options":{"Source":"Drone Zone","Cover art":"Off",
              "Track progress":"Off","Radio volume":"65","Audio spectrum":"On"}}},
              "modules":[{"id":"music","enabled":false,"settings":{"Cover Art":true,"Radio":false}}]}
            """);
        var modules = new Modules();
        var hud = new HudLayout(modules.client);
        var store = new ClientSettings(dir, hud);
        assertTrue(store.loadProfile(modules, "early"));
        assertTrue(hud.music.element.enabled());
        var m = modules.client.musicSettings;
        assertTrue(m.radio.isEnabled());
        assertTrue(m.station.is("Drone Zone"));
        assertEquals(65, m.volume.getInt());
        assertTrue(m.visualizer.isEnabled());
        assertFalse(m.cover.isEnabled());
        assertFalse(m.progress.isEnabled());
        hud.toggle(hud.music.element);
        store.saveProfile(modules, "early");
        assertTrue(store.loadProfile(modules, "early"));
        assertTrue(modules.client.music.active());
        assertFalse(m.hud.isEnabled());
    }
}
