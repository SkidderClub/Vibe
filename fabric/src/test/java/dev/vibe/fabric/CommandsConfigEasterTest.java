package dev.vibe.fabric;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.chatter.ChatterData;
import dev.vibe.chatter.ChatterEngine;
import dev.vibe.chatter.ChatterStore;
import dev.vibe.easter.HolidayCalendar;
import dev.vibe.easter.HolidayCalendar.Holiday;
import dev.vibe.fabric.command.FabricCommands;
import dev.vibe.fabric.command.FabricSettingCommands;
import dev.vibe.fabric.module.Modules;
import dev.vibe.fabric.screen.HudLayout;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public final class CommandsConfigEasterTest {
    @Rule public final TemporaryFolder temp = new TemporaryFolder();

    @Test
    public void legacyHudControlsAndOldFabricAliasesRoundTrip() {
        var hud = new HudLayout();
        var json = JsonParser.parseString("""
            {
              "hud.radar":{"x":-2,"y":72,"theme":"None","options":{"Mode":"Map","Range":64,"Search sweep":false}},
              "hud.candle":{"options":{"Camera response":150,"Flame":"Mint"}},
              "hud.bar":{"options":{"Width":175,"Show percentage":false,"Bar Sources":["ChestStealer","BedAura"]}},
              "hud.target_hud":{"theme":"Diablo","options":{"Target HUD Mode":"Novoline","Card width":162}},
              "hud.session_timeline":{"options":{"Rows":6,"Session Timeline Add Bookmark":true}}
            }
            """).getAsJsonObject();
        hud.fromJson(json);
        var saved = hud.toJson(json);
        var radar = saved.getAsJsonObject("hud.radar");
        assertEquals(12, radar.get("x").getAsInt());
        assertEquals(60, radar.get("y").getAsInt());
        assertEquals("Transparent", radar.get("theme").getAsString());
        assertEquals("Map", radar.getAsJsonObject("options").get("Radar View").getAsString());
        assertEquals(64, radar.getAsJsonObject("options").get("Radar Range").getAsInt());
        assertEquals("Off", radar.getAsJsonObject("options").get("Radar Sweep").getAsString());
        var candle = saved.getAsJsonObject("hud.candle").getAsJsonObject("options");
        assertEquals(1.5, candle.get("Candle Flame Motion").getAsDouble(), .001);
        var bar = saved.getAsJsonObject("hud.bar").getAsJsonObject("options");
        assertEquals(175, bar.get("Bar Width").getAsInt());
        assertEquals("Off", bar.get("Bar ChestStealer Percentage").getAsString());
        assertTrue(bar.get("Bar Sources").getAsString().contains("BedAura"));
        assertFalse(bar.get("Bar Sources").getAsString().contains("Phase"));
        var target = saved.getAsJsonObject("hud.target_hud");
        assertEquals("Diablo", target.get("theme").getAsString());
        assertFalse(target.getAsJsonObject("options").has("Target HUD Mode"));
        assertEquals(162, target.getAsJsonObject("options").get("Target HUD Width").getAsInt());
        var timeline = saved.getAsJsonObject("hud.session_timeline");
        assertEquals("BOTTOM", timeline.get("verticalAnchor").getAsString());
        assertFalse(timeline.getAsJsonObject("options").has("Session Timeline Add Bookmark"));
        var copy = new HudLayout();
        copy.fromJson(saved);
        assertEquals(hud.toJson(), copy.toJson());
    }

    @Test
    public void jsonProfilesRoundTripAndSelectiveVisuals() throws Exception {
        Path dir = temp.newFolder("vibe-config").toPath();
        Modules modules = new Modules();
        HudLayout hud = new HudLayout();
        ClientSettings settings = new ClientSettings(dir, hud);

        modules.sprint.enabled().set("On");
        modules.fullbright.enabled().set("On");
        modules.movement.step.height.set("2.0");
        modules.combat.reachAndVelocity.reachExtension.set("0.2;0.6");

        settings.saveProfile(modules, "legit");
        assertTrue(Files.isRegularFile(dir.resolve("configs/legit.json")));
        assertTrue(settings.profiles().contains("legit"));
        assertEquals("legit", settings.activeName());

        // Mutate state and reload WITHOUT visuals -> Sprint/Step/Reach restore, FullBright stays Off
        modules.sprint.enabled().set("Off");
        modules.fullbright.enabled().set("Off");
        modules.movement.step.height.set("1.0");
        assertTrue(settings.loadProfile(modules, "legit", false, false));
        assertTrue(modules.sprint.active());
        assertFalse(modules.fullbright.active());
        assertEquals(2.0, modules.movement.step.height.decimal(), 1e-6);

        // Reload WITH visuals -> FullBright restores too
        assertTrue(settings.loadProfile(modules, "legit", false, true));
        assertTrue(modules.fullbright.active());

        // Rename & delete
        assertTrue(settings.renameProfile("legit", "ranked"));
        assertTrue(settings.profiles().contains("ranked"));
        assertFalse(settings.profiles().contains("legit"));
        assertEquals("ranked", settings.activeName());

        settings.deleteProfile("ranked");
        assertFalse(settings.profiles().contains("ranked"));
    }

    @Test
    public void sessionRecoveryAndOnlineProfileApply() throws Exception {
        Path dir = temp.newFolder("vibe-session").toPath();
        Modules first = new Modules();
        ClientSettings firstStore = new ClientSettings(dir, new HudLayout());
        first.sprint.enabled().set("On");
        first.movement.autoWalk.posX.set("123");
        assertTrue(firstStore.saveSession(first));
        assertTrue(Files.isRegularFile(dir.resolve("session.json")));

        Modules restored = new Modules();
        ClientSettings secondStore = new ClientSettings(dir, new HudLayout());
        assertTrue(secondStore.restoreSession(restored));
        assertTrue(restored.sprint.active());
        assertEquals(123, restored.movement.autoWalk.posX.number());

        JsonObject online = new JsonObject();
        JsonArray arr = new JsonArray();
        JsonObject mod = new JsonObject();
        mod.addProperty("id", "bhop"); // legacy alias -> Speed
        mod.addProperty("enabled", true);
        arr.add(mod);
        online.add("modules", arr);
        assertTrue(secondStore.loadOnline(restored, "community-pack", online, false, true));
        assertTrue(restored.movement.speed.module.active());
        assertEquals("online/community-pack", secondStore.activeName());
    }

    @Test
    public void onlineProfileSkipsModulesWithUnavailableModesWithoutTurningOnDefaults() throws Exception {
        var settings = new ClientSettings(temp.newFolder("online-mode-profile").toPath(), new HudLayout());
        var modules = new Modules();
        modules.combat.critAndReset.critMode.set("Jump");
        JsonObject profile = JsonParser.parseString("""
                {"modules":[
                  {"id":"criticals","enabled":true,"settings":{"Mode":"RewoundAdjust"}},
                  {"id":"noslow","enabled":true,"settings":{"Mode":"Rewound"}},
                  {"id":"sprint","enabled":true}
                ]}
                """).getAsJsonObject();

        var result = settings.loadOnlineWithReport(modules, "legacy", profile, false, true);

        assertTrue(result.loaded());
        assertEquals(java.util.List.of("Criticals", "No Slow"), result.skippedModules());
        assertFalse(modules.combat.critAndReset.criticals.active());
        assertEquals("Jump", modules.combat.critAndReset.critMode.value());
        assertFalse(modules.noSlow.module.active());
        assertTrue(modules.sprint.active());
    }

    @Test
    public void espPreservesLegacyModesAndProfileAlpha() throws Exception {
        Path dir = temp.newFolder("esp-profile").toPath();
        Files.createDirectory(dir.resolve("configs"));
        Files.writeString(dir.resolve("configs/esp.json"), """
                {"modules":[
                    {"id":"esp","enabled":true,"settings":{"ESP Modes":["2D","3D","Image","Skeletal","ShaderGlow"],
                     "Image Filename":"normal.png","Friends Image Filename":"buddy.png","Image Size":1.25,
                     "Outline Color":-2147483393,"Targets Override Color":-65536,
                     "2D Name Position":"Bottom","Friends/Teams Use Player Defaults":false,"Friends 2D Effects Enabled":true}},
                    {"id":"chestesp","enabled":true,"settings":{"Overlays":"2D","ShaderFire":true,"ShaderWaves":true,
                     "Range":80,"Redstone Chests":false,"Ender Fill":-2147483393}}
                ]}
                """);
        Modules modules = new Modules();
        ClientSettings settings = new ClientSettings(dir, new HudLayout());
        assertTrue(settings.loadProfile(modules, "esp", true, true));
        assertTrue(modules.players.modes.selected("2D"));
        assertTrue(modules.players.modes.selected("3D"));
        assertTrue(modules.players.modes.selected("Image"));
        assertEquals("normal.png", modules.players.profiles.image("Targets").file.value());
        assertEquals(1.25, modules.players.profiles.image("Targets").size.decimal(), 1e-5);
        assertEquals("buddy.png", modules.players.profiles.image("Friends").file.value());
        assertEquals(2, modules.players.mask());
        assertEquals(0x80ff0000, modules.players.profiles.resolve("Targets", 0).outline());
        assertTrue(modules.players.profiles.layout("Targets").name.position.is("Bottom"));
        assertTrue(modules.players.profiles.layout("Friends").effects.enabled.isEnabled());
        assertFalse(modules.players.profiles.layout("Players").effects.enabled.isEnabled());
        assertEquals(80, modules.chests.chest.distance.number());
        assertFalse(modules.chests.chest.enabled(1));
        assertEquals(0x400000ff, modules.chests.chest.resolve(2, 40, 0).fill());
        assertEquals(0xffffd166, modules.chests.chest.resolve(0, 0, 0).outline());
        assertEquals(5, modules.chests.mask());
        assertTrue(modules.chests.modes.selected("2D"));
        assertFalse(modules.chests.modes.selected("3D"));
        settings.saveProfile(modules, "esp-copy");
        var saved = JsonParser.parseString(Files.readString(dir.resolve("configs/esp-copy.json"))).getAsJsonObject();
        assertTrue(module(saved, "esp").getAsJsonObject("settings").getAsJsonArray("ESP Modes").toString().contains("Skeletal"));
    }

    @Test
    public void legacyProfileKeepsUnknownSettingsAndRestoresNumericBindings() throws Exception {
        Path dir = temp.newFolder("legacy-profile").toPath();
        Files.createDirectory(dir.resolve("configs"));
        Files.writeString(dir.resolve("configs/imported.json"), """
                {"hud":{"customchat":{"x":14,"y":48,"theme":"Skeet","scale":1.25,"legacyData":true}},"modules":[
                    {"id":"sprint","key":54,"enabled":true,"settings":{"Unported setting":"retain"}},
                    {"id":"hud","settings":{"HUD Elements":["customchat"]}},
                    {"id":"extension-demo","enabled":true,"settings":{"Extra":42}}
                ]}
                """);
        Modules modules = new Modules();
        var binding = new AtomicReference<>(InputConstants.UNKNOWN);
        ClientSettings.Keybinds keybinds = new ClientSettings.Keybinds() {
            @Override public InputConstants.Key get(Modules.Module module) {
                return module == modules.sprint ? binding.get() : InputConstants.UNKNOWN;
            }

            @Override public void set(Modules.Module module, InputConstants.Key key) {
                if (module == modules.sprint) binding.set(key);
            }
        };
        var hud = new HudLayout();
        var settings = new ClientSettings(dir, hud, keybinds);
        assertTrue(settings.loadProfile(modules, "imported", false, true));
        assertTrue(modules.sprint.active());
        assertEquals(InputConstants.UNKNOWN, binding.get());
        assertTrue(settings.loadProfile(modules, "imported", true, true));
        assertEquals("key.keyboard.right.shift", binding.get().getName());
        assertTrue(hud.chat.enabled());
        assertEquals(1.25, hud.chat.scale(), 1e-6);
        assertEquals(14, hud.chat.x(640));
        assertEquals(244, hud.chat.y(480));
        assertEquals("Skeet", hud.chat.theme());

        binding.set(InputConstants.UNKNOWN);
        settings.saveProfile(modules, "cloned");
        var cloned = JsonParser.parseString(Files.readString(dir.resolve("configs/cloned.json"))).getAsJsonObject();
        assertEquals("retain", module(cloned, "sprint").getAsJsonObject("settings").get("Unported setting").getAsString());
        assertEquals(42, module(cloned, "extension-demo").getAsJsonObject("settings").get("Extra").getAsInt());
        assertEquals("none", module(cloned, "sprint").get("keyName").getAsString());
        assertTrue(cloned.getAsJsonObject("hud").getAsJsonObject("customchat").get("legacyData").getAsBoolean());

        assertTrue(settings.loadProfile(modules, "imported", true, true));
        assertTrue(settings.loadProfile(modules, "cloned", true, true));
        assertEquals(InputConstants.UNKNOWN, binding.get());
        assertEquals(244, hud.chat.y(480));
    }

    @Test
    public void localProfilesRestoreSealedChatterRulesWhileOnlineProfilesLeaveThemAlone() throws Exception {
        Path dir = temp.newFolder("chatter-profile").toPath();
        var engine = new ChatterEngine(new ChatterStore(dir.resolve("chatter")));
        var settings = new ClientSettings(dir, new HudLayout(), ClientSettings.Keybinds.NONE, () -> engine);
        Modules modules = new Modules();
        engine.data().rules.clear();
        engine.data().rules.add(new ChatterData.Rule("local-demo-trigger", ChatterData.Action.MESSAGE, "demo", 0, 0, false));
        settings.saveProfile(modules, "private");
        String contents = Files.readString(dir.resolve("configs/private.json"));
        assertFalse(contents.contains("local-demo-trigger"));
        JsonObject saved = JsonParser.parseString(contents).getAsJsonObject();
        assertTrue(module(saved, "chatter").has("localRules"));

        engine.data().rules.clear();
        assertTrue(settings.loadOnline(modules, "shared", saved, false, true));
        assertTrue(engine.data().rules.isEmpty());
        assertTrue(settings.loadProfile(modules, "private"));
        assertEquals("local-demo-trigger", engine.data().rules.getFirst().trigger);
    }

    private static JsonObject module(JsonObject config, String id) {
        for (var entry : config.getAsJsonArray("modules")) {
            var candidate = entry.getAsJsonObject();
            if (id.equals(candidate.get("id").getAsString())) return candidate;
        }
        throw new AssertionError("Missing module " + id);
    }

    @Test
    public void directModuleSettingCommandsAndSuggestions() {
        Modules modules = new Modules();
        var step = modules.movement.step;
        var res = FabricSettingCommands.apply(step.module, "Height 1.5");
        assertTrue(res.changed());
        assertEquals(1.5, step.height.decimal(), 1e-6);

        var rangeRes = FabricSettingCommands.apply(modules.combat.reachAndVelocity.reach, "Reach Extension min 0.4");
        assertTrue(rangeRes.changed());
        assertEquals(0.4, modules.combat.reachAndVelocity.reachExtension.lower(), 1e-6);

        var shortRange = FabricSettingCommands.apply(modules.moveFix, "min 10");
        assertTrue(shortRange.changed());
        assertEquals(10.0, modules.returnSpeed.lower(), 1e-6);

        var toggleRes = FabricSettingCommands.apply(modules.targets.module, "Mobs");
        assertTrue(toggleRes.changed());
        assertTrue(modules.targets.mobs.on());

        var suggestions = FabricSettingCommands.suggestions(step.module, ".step He", "He");
        assertTrue(suggestions.contains(".step Height"));

        assertNotNull(FabricCommands.parseKey("rshift"));
        assertNotNull(FabricCommands.parseKey("none"));
        assertNull(FabricCommands.parseKey("definitely_not_a_key_xyz"));
    }

    @Test
    public void holidayCalendarAndChineseNewYearResourceLoaded() {
        HolidayCalendar calendar = new HolidayCalendar();
        assertEquals(Holiday.HALLOWEEN, calendar.at(LocalDate.of(2026, 10, 31)));
        assertEquals(Holiday.CHRISTMAS, calendar.at(LocalDate.of(2026, 12, 24)));
        assertEquals(Holiday.CHRISTMAS, calendar.at(LocalDate.of(2026, 12, 25)));
        assertEquals(Holiday.NEWYEAR, calendar.at(LocalDate.of(2026, 1, 1)));
        assertEquals(Holiday.NEWYEAR, calendar.at(LocalDate.of(2026, 2, 17))); // 2026 Chinese New Year
        assertEquals(Holiday.APRIL, calendar.at(LocalDate.of(2026, 4, 1)));
        assertEquals(Holiday.NONE, calendar.at(LocalDate.of(2026, 7, 15)));
    }
}
