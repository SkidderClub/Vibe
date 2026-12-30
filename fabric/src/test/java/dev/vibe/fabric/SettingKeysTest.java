package dev.vibe.fabric;

import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.command.FabricCommands;
import dev.vibe.fabric.module.Modules;
import dev.vibe.fabric.module.SettingKeys;
import dev.vibe.fabric.module.SettingKeys.Target;
import org.junit.Test;
import static org.junit.Assert.*;

public class SettingKeysTest {
    private static InputConstants.Key key(int code) { return InputConstants.Type.KEYBOARD.getOrCreate(code); }

    @Test public void keysFollowTheirSettingThroughAProfile() {
        var modules = new Modules();
        var animations = modules.visuals.animations;
        var items = animations.options().stream().filter(option -> option.label().equals("Items")).findFirst().orElseThrow();
        var style = animations.options().stream().filter(option -> option.label().equals("Swords Animation")).findFirst().orElseThrow();
        var speed = animations.options().stream().filter(option -> option.label().equals("Animation Speed")).findFirst().orElseThrow();
        assertTrue(SettingKeys.bindable(items, "Bow"));
        assertFalse(SettingKeys.bindable(items, null));
        assertTrue(SettingKeys.bindable(style, null));
        assertFalse(SettingKeys.bindable(speed, null));
        SettingKeys.set(new Target(items, "Bow"), key(InputConstants.KEY_B));
        SettingKeys.set(new Target(style, null), key(InputConstants.KEY_N));
        SettingKeys.set(new Target(speed, null), key(InputConstants.KEY_M));
        var saved = SettingKeys.save(animations, null);
        assertEquals(2, saved.size());
        var changed = new java.util.ArrayList<String>();
        SettingKeys.press(key(InputConstants.KEY_B));
        SettingKeys.press(key(InputConstants.KEY_M));
        SettingKeys.tick(modules, true, (module, target) -> changed.add(target.option().label() + target.choice()));
        assertEquals(java.util.List.of("ItemsBow"), changed);
        assertTrue(items.selected("Bow"));
        SettingKeys.press(key(InputConstants.KEY_B));
        SettingKeys.tick(modules, false, (module, target) -> fail("A key worked inside a menu"));
        SettingKeys.clear(key(InputConstants.KEY_N), modules);
        assertEquals(InputConstants.UNKNOWN, SettingKeys.key(style, null));

        var other = new Modules();
        SettingKeys.load(other.visuals.animations, saved, FabricCommands::parseKey);
        var restored = other.visuals.animations.options().stream().filter(option -> option.label().equals("Swords Animation")).findFirst().orElseThrow();
        assertEquals(key(InputConstants.KEY_N), SettingKeys.key(restored, null));
    }

    @Test public void theOldInspectModuleHandsItsKeyToTheSetting() {
        String module = "{\"id\":\"knifeinspect\",\"enabled\":false,\"keyName\":\"key.keyboard.j\"}";
        var old = JsonParser.parseString("{\"modules\":[{\"id\":\"animations\",\"enabled\":true}," + module + "]}").getAsJsonObject();
        var moved = ClientSettings.moveInspectKey(old);
        assertEquals(2, old.getAsJsonArray("modules").size());
        assertEquals(1, moved.getAsJsonArray("modules").size());
        var modules = new Modules();
        var inspect = Modules.Option.action("Inspect Key", InputConstants.KEY_V, () -> { });
        modules.visuals.animations.options().add(inspect);
        SettingKeys.load(modules.visuals.animations, moved.getAsJsonArray("modules").get(0).getAsJsonObject().get("settingKeys"), FabricCommands::parseKey);
        assertEquals(key(InputConstants.KEY_J), SettingKeys.key(inspect, null));
        assertSame(moved, ClientSettings.moveInspectKey(moved));
    }

    private static com.google.gson.JsonObject saved(com.google.gson.JsonObject root, String id) {
        for (var element : root.getAsJsonArray("modules")) if (element.getAsJsonObject().get("id").getAsString().equals(id)) return element.getAsJsonObject();
        return null;
    }

    @Test public void counterStrikeMovesFromAnimationsToTheModelRenderer() {
        var old = JsonParser.parseString("""
                {"modules":[{"id":"animations","enabled":true,"settings":{"Items":["Swords"],"Swords Animation":"CounterStrike","Bow Animation":"Vanilla",
                 "Knife":"Karambit","Karambit Skin":"Magma","Knife Skin":"Rust","Bow Weapon":"SMG","Animation Speed":1.5},
                 "settingKeys":[{"setting":"Inspect Key","key":"key.keyboard.j"}]},
                 {"id":"custommodelrenderer","enabled":false,"settings":{"Modes":["Swords","Player Model"]}}]}""").getAsJsonObject();
        var moved = ClientSettings.moveCounterStrike(old);
        var animations = saved(moved, "animations");
        var models = saved(moved, "custommodelrenderer");
        var settings = models.getAsJsonObject("settings");
        assertEquals("Vanilla", animations.getAsJsonObject("settings").get("Swords Animation").getAsString());
        assertTrue(animations.getAsJsonArray("settingKeys").isEmpty());
        assertTrue(models.toString().contains("key.keyboard.j"));
        assertTrue(models.get("enabled").getAsBoolean());
        assertEquals("Slots", settings.get("Weapon Skins").getAsString());
        // The player model was never on screen, so it stays off.
        assertEquals("[\"Swords\"]", settings.get("Modes").toString());
        assertEquals("Karambit", settings.get("Knife").getAsString());
        assertEquals("Magma", settings.get("Karambit Skin").getAsString());
        assertEquals("Rust", settings.get("Talon Skin").getAsString());
        assertEquals("Vanilla", settings.get("Bow Weapon").getAsString());
        assertEquals(1.5, settings.get("Weapon Speed").getAsDouble(), 0);
        assertSame(moved, ClientSettings.moveCounterStrike(moved));
    }

    @Test public void aModelRendererInUseKeepsItsOwnSwords() {
        var used = JsonParser.parseString("{\"modules\":[{\"id\":\"custommodelrenderer\",\"enabled\":true,\"settings\":{\"Modes\":[\"Swords\"]}}]}").getAsJsonObject();
        assertEquals("Custom", saved(ClientSettings.moveCounterStrike(used), "custommodelrenderer").getAsJsonObject("settings").get("Weapon Skins").getAsString());
        var idle = JsonParser.parseString("{\"modules\":[{\"id\":\"custommodelrenderer\",\"enabled\":false,\"settings\":{\"Modes\":[\"Swords\"]}}]}").getAsJsonObject();
        assertSame(idle, ClientSettings.moveCounterStrike(idle));
    }
}
