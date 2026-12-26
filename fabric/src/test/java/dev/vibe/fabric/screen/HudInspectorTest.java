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
            assertTrue(hud.generalOptions(client).contains(client.glassTint));
            assertTrue(hud.generalOptions(client).contains(client.glassBlurStrength));
            assertFalse(hud.inspectorOptions(notice).stream().anyMatch(o -> o.label().equals("Notifications Background Color")));
            assertFalse(hud.options(notice).contains(client.glassTint));
        }
        client.glassBlur.set("Off");
        assertFalse(hud.generalOptions(client).contains(client.glassBlurStrength));
        notice.generalStyle.set("Off");
        notice.style.set("Skeet");
        var options = hud.inspectorOptions(notice);
        assertFalse(options.stream().anyMatch(o -> o.label().equals("Notifications Corners")));
        assertTrue(options.stream().anyMatch(o -> o.label().equals("Notifications Background Color")));
    }

    @Test public void generalLookAppliesUntilAnElementHasItsOwn() {
        var hud = new HudLayout(new Modules().client);
        var radar = hud.radar.element;
        var target = hud.elements.stream().filter(e -> e.name.equals("Target HUD")).findFirst().orElseThrow();
        String accent = value(hud, radar, "Radar Accent");
        String islandRadius = value(hud, hud.island.element, "Dynamic Island Corner Radius");
        hud.general.theme.set("Skeet");
        hud.general.scale.set("80");
        hud.general.accent.set("#FF0000FF");
        hud.general.radius.set("16");
        assertEquals("Skeet", radar.theme());
        assertEquals(.8f, radar.scale(), 0);
        assertEquals("#FF0000FF", value(hud, radar, "Radar Accent"));
        assertEquals("Array corners stop at their own maximum", 8, Double.parseDouble(value(hud, hud.array.element, "Array Corner Radius")), 0);
        assertEquals("A theme the element lacks must not leave it on lava", "LiquidGlass", target.theme());
        hud.general.keepDifferences();
        for (var element : hud.elements) assertTrue(element.name, element.generalStyle.on() && element.generalSize.on());

        radar.generalStyle.set("Off");
        radar.style.set("Vibe");
        hud.general.theme.set("LiquidGlass");
        assertEquals("Vibe", radar.theme());
        assertEquals("LiquidGlass", hud.chat.theme());
        var copy = new HudLayout(new Modules().client);
        copy.fromJson(hud.toJson());
        assertEquals(hud.toJson(), copy.toJson());
        var data = new java.util.Properties();
        hud.save(data);
        copy = new HudLayout(new Modules().client);
        copy.load(data);
        assertEquals(hud.toJson(), copy.toJson());
        assertFalse(copy.radar.element.generalStyle.on());

        radar.generalStyle.set("On");
        assertEquals("LiquidGlass", radar.theme());
        radar.generalStyle.set("Off");
        assertEquals("Switching back restores the element's own look", "Vibe", radar.theme());
        hud.general.followAll();
        hud.general.reset();
        assertEquals("Lavalamp", radar.theme());
        assertEquals(accent, value(hud, radar, "Radar Accent"));
        assertEquals(islandRadius, value(hud, hud.island.element, "Dynamic Island Corner Radius"));
    }

    @Test public void desktopThemeFollowsGeneralStyleAndSurvivesSaving() {
        var modules = new Modules();
        assertTrue(modules.theme.choices().contains("Windows XP"));
        var hud = new HudLayout(modules.client);
        var radar = hud.radar.element;
        int width = radar.width(), height = radar.height();
        int taskbarHeight = hud.hotbar.height();
        hud.general.theme.set("Windows XP");
        for (var element : hud.elements) assertTrue(element.name, element.xp());
        assertEquals(width + 2 * XpTheme.BORDER, radar.width());
        assertEquals(height + XpTheme.TITLE + XpTheme.BORDER, radar.height());
        assertEquals("Taskbar has no title bar", taskbarHeight, hud.hotbar.height());
        assertEquals("Windows XP", hud.hotbar.theme());
        radar.generalStyle.set("Off");
        radar.style.set("Skeet");
        assertFalse(radar.xp());
        assertEquals(width, radar.width());
        assertEquals(height, radar.height());
        var copy = new HudLayout(new Modules().client);
        copy.fromJson(hud.toJson());
        assertEquals(hud.toJson(), copy.toJson());
        var data = new java.util.Properties();
        hud.save(data);
        copy = new HudLayout(new Modules().client);
        copy.load(data);
        assertEquals(hud.toJson(), copy.toJson());
        assertTrue(copy.hotbar.xp());
        assertFalse(copy.radar.element.xp());
        copy.radar.element.generalStyle.set("On");
        assertTrue(copy.radar.element.xp());
    }

    @Test public void olderProfilesKeepTheirCustomLook() {
        var hud = new HudLayout(new Modules().client);
        hud.general.theme.set("Skeet");
        hud.fromJson(com.google.gson.JsonParser.parseString(
                "{\"hud.radar\":{\"theme\":\"Vibe\",\"scale\":\"70\"},\"hud.armor\":{\"theme\":\"Lavalamp\",\"scale\":\"100\"}}").getAsJsonObject());
        assertEquals("Vibe", hud.radar.element.theme());
        assertEquals(.7f, hud.radar.element.scale(), 0);
        assertFalse(hud.radar.element.generalStyle.on() || hud.radar.element.generalSize.on());
        hud.general.theme.set("LiquidGlass");
        hud.general.scale.set("120");
        assertEquals("Vibe", hud.radar.element.theme());
        assertEquals(.7f, hud.radar.element.scale(), 0);
        var armor = hud.elements.stream().filter(e -> e.name.equals("Armor")).findFirst().orElseThrow();
        assertEquals("LiquidGlass", armor.theme());
        assertEquals(1.2f, armor.scale(), 0);
    }

    private static String value(HudLayout hud, HudLayout.Element element, String label) {
        return hud.options(element).stream().filter(o -> o.label().equals(label)).findFirst().orElseThrow().value();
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
        music.style.set("Vibe");
        var controls = hud.inspectorOptions(music).stream().filter(client.music.options()::contains).toList();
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

    @Test public void presetsKeepTheirSettingsAndPreviewsLeaveNothingBehind() throws Exception {
        var modules = new Modules();
        var hud = new HudLayout(modules.client);
        var store = new ClientSettings(temporary.getRoot().toPath(), hud);
        modules.client.glassOpacity.set("0.9");
        String own = hud.toJson().toString();
        var hidden = modules.hiddenArray.value();
        for (var preset : HudPresets.values()) {
            var profile = preset.profile();
            store.previewHud(modules, profile);
            var wanted = profile.getAsJsonObject("hud");
            var shown = hud.toJson();
            for (var element : hud.elements) {
                if (element == hud.music.element) continue;
                var saved = wanted.getAsJsonObject(element.key());
                var used = shown.getAsJsonObject(element.key());
                for (String field : List.of("shown", "theme", "scale", "x", "y"))
                    assertEquals(preset + " " + element.name + " " + field, saved.get(field), used.get(field));
                assertEquals(preset + " " + element.name, saved.get("options"), used.get("options"));
            }
            assertFalse("A preview was saved", store.saveSession(modules));
        }
        store.saveHudProfile(modules, "Mine");
        store.endHudPreview(modules, false);
        assertEquals(own, hud.toJson().toString());
        assertEquals(.9, modules.client.glassOpacity.decimal(), .001);
        assertEquals(hidden, modules.hiddenArray.value());
        assertEquals("The saved HUD must be the player's own", own, store.readHudProfile("Mine").getAsJsonObject("hud").toString());
        store.previewHud(modules, HudPresets.VIBE.profile());
        store.endHudPreview(modules, true);
        assertEquals(.5, modules.client.glassOpacity.decimal(), .001);
        assertTrue(store.saveSession(modules));
    }
}
