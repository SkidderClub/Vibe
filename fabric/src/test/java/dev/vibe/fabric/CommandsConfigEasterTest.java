package dev.vibe.fabric;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.vibe.easter.HolidayCalendar;
import dev.vibe.easter.HolidayCalendar.Holiday;
import dev.vibe.fabric.command.FabricCommands;
import dev.vibe.fabric.command.FabricSettingCommands;
import dev.vibe.fabric.module.Modules;
import dev.vibe.fabric.screen.HudLayout;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public final class CommandsConfigEasterTest {
    @Rule public final TemporaryFolder temp = new TemporaryFolder();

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
