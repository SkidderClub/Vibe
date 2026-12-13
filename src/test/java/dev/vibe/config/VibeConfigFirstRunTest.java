package dev.vibe.config;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.vibe.Vibe;
import dev.vibe.hud.HudManager;
import dev.vibe.module.ModuleManager;
import dev.vibe.module.impl.client.ClickGuiModule;
import dev.vibe.module.impl.client.HudModule;
import dev.vibe.module.impl.combat.CriticalsModule;
import dev.vibe.module.impl.combat.KillAuraModule;
import dev.vibe.module.impl.movement.SpeedModule;
import dev.vibe.module.impl.movement.NoSlowModule;
import dev.vibe.module.impl.combat.VelocityModule;
import dev.vibe.setting.ModeSetting;
import dev.vibe.setting.MultiSelectSetting;
import dev.vibe.setting.Setting;
import java.io.File;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.GameSettings;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

/** Regression for the no-file first-run contract. */
public class VibeConfigFirstRunTest {
    @Rule public TemporaryFolder temporary = new TemporaryFolder();
    private Object previousMinecraft;
    private Object previousVibe;
    private Field minecraftField, vibeField;

    @Before public void prepareClient() throws Exception {
        dev.vibe.camera.DroneCollisionsTest.registerBlocks();
        minecraftField = field(Minecraft.class, "theMinecraft");
        vibeField = field(Vibe.class, "instance");
        previousMinecraft = minecraftField.get(null); previousVibe = vibeField.get(null);
        Minecraft minecraft = allocate(Minecraft.class);
        minecraft.gameSettings = allocate(GameSettings.class);
        field(Minecraft.class, "mcDataDir").set(minecraft, temporary.newFolder("minecraft"));
        minecraftField.set(null, minecraft);
    }

    @After public void restoreClient() throws Exception {
        minecraftField.set(null, previousMinecraft); vibeField.set(null, previousVibe);
    }

    @Test public void appliesCompiledDefaultsWithoutWritingTheSuppliedProfile() throws Exception {
        Vibe vibe = new Vibe(); vibeField.set(null, vibe);
        ModuleManager manager = new ModuleManager();
        File forgeConfig = temporary.newFolder("forge-config");
        VibeConfig config = new VibeConfig(forgeConfig);
        field(Vibe.class, "moduleManager").set(vibe, manager);
        field(Vibe.class, "config").set(vibe, config);

        config.load(manager);

        assertFalse(new File(config.getDirectory(), "default.json").exists());
        assertFalse(new File(new File(forgeConfig, "vibe"), "active-profile.txt").exists());
        assertTrue(manager.getModule("ESP").isEnabled());
        assertTrue(manager.getModule(HudModule.class).getHudElements().isSelected(HudManager.BAR));
    }

    @Test public void addsTheBarToOldProfilesAndRetainsAnExplicitOffChoice() throws Exception {
        Vibe vibe = new Vibe(); vibeField.set(null, vibe);
        ModuleManager manager = new ModuleManager();
        VibeConfig config = new VibeConfig(temporary.newFolder("bar-profile"));
        field(Vibe.class, "moduleManager").set(vibe, manager);
        field(Vibe.class, "config").set(vibe, config);
        Files.createDirectories(config.getDirectory().toPath());
        Files.write(new File(config.getDirectory(), "old.json").toPath(),
                "{\"format\":3,\"modules\":[{\"id\":\"hud\",\"settings\":{\"HUD Elements\":[\"watermark\"]}}]}"
                        .getBytes(StandardCharsets.UTF_8));
        MultiSelectSetting elements = manager.getModule(HudModule.class).getHudElements();
        assertTrue(config.load("old", manager));
        assertTrue(elements.isSelected(HudManager.BAR));
        elements.toggle(HudManager.BAR);
        assertTrue(config.save("new", manager));
        elements.toggle(HudManager.BAR);
        assertTrue(config.load("new", manager));
        assertFalse(elements.isSelected(HudManager.BAR));
    }

    @Test public void migratesRemovedModesAndRoundTripsRenamedCriticalsMode() throws Exception {
        Vibe vibe = new Vibe(); vibeField.set(null, vibe);
        ModuleManager manager = new ModuleManager();
        VibeConfig config = new VibeConfig(temporary.newFolder("mode-profiles"));
        field(Vibe.class, "moduleManager").set(vibe, manager);
        field(Vibe.class, "config").set(vibe, config);
        ModeSetting criticals = manager.getModule(CriticalsModule.class).mode;
        ModeSetting block = setting(manager.getModule(KillAuraModule.class), "Autoblock Mode", ModeSetting.class);
        ModeSetting noSlow = manager.getModule(NoSlowModule.class).getMode();
        assertEquals(java.util.Arrays.asList("NoGround", "Jump", "Rewound"), criticals.getModes());
        assertEquals(java.util.Collections.singletonList("Vanilla"), noSlow.getModes());
        assertTrue(block.getModes().contains("Rewound"));
        assertFalse(block.getModes().contains("RewoundNovoline"));

        Files.createDirectories(config.getDirectory().toPath());
        for (String former : new String[]{"Rewound", "RewoundDiablo", "RewoundAdjust"}) {
            JsonObject root = new JsonObject();
            JsonArray modules = new JsonArray();
            modules.add(module("criticals", "Mode", former));
            modules.add(module("killaura", "Autoblock Mode", "RewoundNovoline"));
            modules.add(module("noslow", "Mode", "Rewound"));
            root.add("modules", modules);
            Files.write(new File(config.getDirectory(), former + ".json").toPath(),
                    root.toString().getBytes(StandardCharsets.UTF_8));
            assertTrue(config.load(former, manager));
            assertEquals("RewoundAdjust".equals(former) ? "Rewound" : "NoGround", criticals.getValue());
            assertEquals("None", block.getValue());
            assertEquals("Vanilla", noSlow.getValue());
        }
        assertTrue(config.save("renamed", manager));
        criticals.setValue("Jump");
        assertTrue(config.load("renamed", manager));
        assertEquals("Rewound", criticals.getValue());
    }

    @Test public void migratesLegacyModeSelections() throws Exception {
        Vibe vibe = new Vibe(); vibeField.set(null, vibe);
        ModuleManager manager = new ModuleManager();
        File forgeConfig = temporary.newFolder("forge-config");
        VibeConfig config = new VibeConfig(forgeConfig);
        field(Vibe.class, "moduleManager").set(vibe, manager);
        field(Vibe.class, "config").set(vibe, config);

        JsonObject root = new JsonObject();
        JsonArray modules = new JsonArray();
        modules.add(module("velocity", "Mode", "AACReverse"));
        modules.add(module("bhop", "Mode", "Custom"));
        modules.add(module("clickgui", "Theme", "Adjust"));
        root.add("modules", modules);
        Files.createDirectories(config.getDirectory().toPath());
        Files.write(new File(config.getDirectory(), "legacy.json").toPath(),
                root.toString().getBytes(StandardCharsets.UTF_8));

        assertTrue(config.load("legacy", manager));
        ClickGuiModule clickGui = manager.getModule(ClickGuiModule.class);
        assertEquals(ClickGuiModule.ADJUST_SEPARATED, clickGui.getTheme().getValue());
        clickGui.getTheme().setValue(ClickGuiModule.ADJUST_COMPACT);
        assertTrue(config.save("compact", manager));
        clickGui.getTheme().resetToDefault();
        assertTrue(config.load("compact", manager));
        assertEquals(ClickGuiModule.ADJUST_COMPACT, clickGui.getTheme().getValue());
        MultiSelectSetting modes = setting(manager.getModule(VelocityModule.class), "Modes", MultiSelectSetting.class);
        assertTrue(modes.isSelected("AACReverse"));
        assertEquals(1, modes.getValue().size());
        ModeSetting speedMode = setting(manager.getModule(SpeedModule.class), "Mode", ModeSetting.class);
        assertEquals("Custom", speedMode.getValue());

        assertTrue(config.save("legacy", manager));
        JsonObject migrated = new JsonParser().parse(new String(Files.readAllBytes(
                new File(config.getDirectory(), "legacy.json").toPath()), StandardCharsets.UTF_8)).getAsJsonObject();
        for (com.google.gson.JsonElement element : migrated.getAsJsonArray("modules"))
            assertFalse("A migrated alias must not be retained as an absent extension",
                    "bhop".equalsIgnoreCase(element.getAsJsonObject().get("id").getAsString()));

        assertTrue(config.save("round-trip", manager));
        JsonObject saved = new JsonParser().parse(new String(Files.readAllBytes(
                new File(config.getDirectory(), "round-trip.json").toPath()), StandardCharsets.UTF_8)).getAsJsonObject();
        JsonArray savedModules = saved.getAsJsonArray("modules");
        for (com.google.gson.JsonElement element : savedModules) {
            JsonObject data = element.getAsJsonObject();
            if (!"velocity".equals(data.get("id").getAsString())) continue;
            assertTrue(data.getAsJsonObject("settings").get("Modes").isJsonArray());
            return;
        }
        fail("Velocity was not persisted");
    }

    @Test public void oldAutoCrafterProfileKeepsEnabledStateKeySettingsAndHudSelection() throws Exception {
        Vibe vibe = new Vibe(); vibeField.set(null, vibe);
        ModuleManager manager = new ModuleManager(); VibeConfig config = new VibeConfig(temporary.newFolder("crafter"));
        field(Vibe.class, "moduleManager").set(vibe, manager); field(Vibe.class, "config").set(vibe, config);
        JsonObject root = new JsonParser().parse("{\"format\":3,\"modules\":[{\"id\":\"autocrafter\",\"enabled\":true,\"key\":35,\"settings\":{\"Material\":\"Diamond\",\"Click Delay (ms)\":{\"min\":300,\"max\":450}}},{\"id\":\"hud\",\"settings\":{\"ArrayList Modules\":[\"AutoCrafter\",\"AutoBuff\"]}}]}").getAsJsonObject();
        Files.createDirectories(config.getDirectory().toPath());
        File profile=new File(config.getDirectory(),"legacy-crafter.json");Files.write(profile.toPath(),root.toString().getBytes(StandardCharsets.UTF_8));
        assertTrue(config.load("legacy-crafter", manager, true, true));
        dev.vibe.module.impl.world.AutoCrafterModule crafter=manager.getModule(dev.vibe.module.impl.world.AutoCrafterModule.class);
        assertEquals("Crafter",crafter.getRawName());assertEquals("crafter",crafter.getId());
        assertSame(crafter,manager.getModule("AutoCrafter"));assertSame(crafter,manager.getModule("Crafter"));
        assertTrue(crafter.isEnabled());assertEquals(35,crafter.getKey());assertEquals("Diamond",crafter.material.getValue());
        assertEquals(300,crafter.clickDelay.getMinInt());assertEquals(450,crafter.clickDelay.getMaxInt());
        MultiSelectSetting hud=setting(manager.getModule("hud"),"ArrayList Modules",MultiSelectSetting.class);
        assertTrue(hud.isSelected("Crafter"));assertFalse(hud.isSelected("AutoCrafter"));assertTrue(hud.isSelected("AutoBuff"));
        assertTrue(config.save("legacy-crafter",manager));
        JsonArray saved=new JsonParser().parse(new String(Files.readAllBytes(profile.toPath()),StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonArray("modules");
        int copies=0;for(com.google.gson.JsonElement entry:saved) {
            String id=entry.getAsJsonObject().get("id").getAsString();assertFalse("autocrafter".equalsIgnoreCase(id));if("crafter".equals(id))copies++;
        }
        assertEquals(1,copies);
    }

    @Test public void editsCommandsAndLegacyAutosavesNeverRewriteProfilesUntilExplicitSave() throws Exception {
        Vibe vibe = new Vibe(); vibeField.set(null, vibe);
        ModuleManager manager = new ModuleManager(); VibeConfig config = new VibeConfig(temporary.newFolder("manual"));
        field(Vibe.class, "moduleManager").set(vibe, manager); field(Vibe.class, "config").set(vibe, config);
        config.load(manager);
        dev.vibe.module.Module speed = manager.getModule(SpeedModule.class);
        speed.setKey(23); config.save(manager);
        assertFalse(config.getDirectory().exists());
        assertTrue(config.save("manual", manager));
        File saved = new File(config.getDirectory(), "manual.json");
        byte[] before = Files.readAllBytes(saved.toPath()); long modified = saved.lastModified();
        speed.setEnabled(true); speed.setEnabled(false); speed.setKey(24);
        new dev.vibe.command.CommandManager().execute(".speed Mode Custom");
        config.save(manager);
        assertArrayEquals(before, Files.readAllBytes(saved.toPath())); assertEquals(modified, saved.lastModified());
        assertTrue(config.load("manual", manager, true, true)); assertEquals(23, speed.getKey());
        speed.setKey(25);
        assertTrue(config.save("manual", manager));
        assertFalse(java.util.Arrays.equals(before, Files.readAllBytes(saved.toPath())));
        speed.setKey(26); assertTrue(config.load("manual", manager, true, true)); assertEquals(25, speed.getKey());
    }

    @Test public void onlineLoadsAreInMemoryAndRespectKeybindAndVisualChoices() throws Exception {
        Vibe vibe = new Vibe(); vibeField.set(null, vibe);
        ModuleManager manager = new ModuleManager(); VibeConfig config = new VibeConfig(temporary.newFolder("online"));
        field(Vibe.class, "moduleManager").set(vibe, manager); field(Vibe.class, "config").set(vibe, config);
        assertTrue(config.save("local", manager));
        File saved = new File(config.getDirectory(), "local.json"); byte[] before = Files.readAllBytes(saved.toPath());
        File marker = new File(config.getDirectory().getParentFile(), "active-profile.txt"); byte[] remembered = Files.readAllBytes(marker.toPath());
        JsonObject root = OnlineConfigService.parseProfile("{\"modules\":[{\"id\":\"speed\",\"key\":45,\"settings\":{\"Mode\":\"Custom\"}},{\"id\":\"esp\",\"enabled\":true}]}");
        dev.vibe.module.Module speed = manager.getModule(SpeedModule.class), esp = manager.getModule("esp");
        esp.setEnabled(false); int key = speed.getKey();
        assertTrue(config.loadOnline("hypixel", root, manager, false, false));
        assertEquals(key, speed.getKey()); assertFalse(esp.isEnabled());
        assertEquals("Custom", setting(speed, "Mode", ModeSetting.class).getValue());
        assertEquals("online/hypixel", config.getActiveName());
        assertTrue(config.loadOnline("hypixel", root, manager, true, true)); assertEquals(45, speed.getKey()); assertTrue(esp.isEnabled());
        config.save(manager);
        assertArrayEquals(before, Files.readAllBytes(saved.toPath())); assertArrayEquals(remembered, Files.readAllBytes(marker.toPath()));
        assertEquals(java.util.Collections.singletonList("local"), config.list());
        assertFalse(config.loadOnline("invalid", new JsonObject(), manager, true, true)); assertFalse(config.isLoading());
        assertTrue(config.save("online-copy", manager)); assertEquals(2, config.list().size());
    }

    @Test public void malformedLocalProfileDoesNotLeaveConfigLoadingFlagSet() throws Exception {
        VibeConfig config = new VibeConfig(temporary.newFolder("invalid"));
        Files.createDirectories(config.getDirectory().toPath());
        Files.write(new File(config.getDirectory(), "bad.json").toPath(), "{bad json".getBytes(StandardCharsets.UTF_8));
        assertFalse(config.load("bad", new ModuleManager())); assertFalse(config.isLoading());
    }

    private static JsonObject module(String id, String setting, String value) {
        JsonObject data = new JsonObject();
        data.addProperty("id", id);
        data.addProperty("enabled", false);
        JsonObject settings = new JsonObject();
        settings.addProperty(setting, value);
        data.add("settings", settings);
        return data;
    }

    @SuppressWarnings("unchecked")
    private static <T extends Setting<?>> T setting(dev.vibe.module.Module module, String name, Class<T> type) {
        for (Setting<?> setting : module.getSettings()) {
            if (name.equals(setting.getRawName())) return (T) setting;
        }
        throw new AssertionError("Missing setting: " + name);
    }

    private static Field field(Class<?> type, String name) throws Exception { Field value = type.getDeclaredField(name); value.setAccessible(true); return value; }
    @SuppressWarnings("unchecked") private static <T> T allocate(Class<T> type) throws Exception {
        Class<?> unsafe = Class.forName("sun.misc.Unsafe"); Object value = field(unsafe, "theUnsafe").get(null);
        return (T) unsafe.getMethod("allocateInstance", Class.class).invoke(value, type);
    }
}
