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

    @Test public void configsCarryTheVibeUsername() {
        assertEquals("VibeName", ClientSettings.authorName("VibeName", "MinecraftName"));
        assertEquals("MinecraftName", ClientSettings.authorName("", "MinecraftName"));
        assertEquals("Unknown", ClientSettings.authorName("", ""));
        var old = com.google.gson.JsonParser.parseString("[\"Friend\",\"minecraftname\",\"VibeName\"]");
        assertEquals("[\"Friend\",\"VibeName\"]", ClientSettings.authors(old, "VibeName", "MinecraftName").toString());
        assertEquals("[\"VibeName\"]", ClientSettings.authors(null, "VibeName", "MinecraftName").toString());
    }

    @Rule public final TemporaryFolder temporary = new TemporaryFolder();

    @Test public void oldScaffoldProfilesResolveRenamedRotationsAndRanges() throws Exception {
        var modules = new Modules();
        var store = new ClientSettings(temporary.getRoot().toPath(), new dev.vibe.fabric.screen.HudLayout(modules.client));
        var options = modules.world.scaffoldAndBlockIn.scaffold.options();
        var rotations = options.stream().filter(o -> o.label().equals("Rotations")).findFirst().orElseThrow();
        var keep = options.stream().filter(o -> o.label().equals("Keep Blocks")).findFirst().orElseThrow();
        Files.createDirectories(store.directory());
        for (String name : java.util.List.of("Intave", "Polar", "God Bridge", "Normal")) {
            rotations.set("Hypixel");
            Files.writeString(store.directory().resolve("Bridge.json"), """
                {"modules":[{"id":"scaffold","settings":{"Rotations":"%s","Keep Blocks":{"min":1,"max":4}}}]}
                """.formatted(name));
            assertTrue(store.loadProfile(modules, "Bridge"));
            assertEquals(name.equals("Intave") || name.equals("Normal") ? "Normal" : "GodBridge", rotations.value());
            assertEquals("1;4", keep.value());
        }
    }

    /** The autosave skips a session whose stamp is unchanged, so a change it misses would only be saved on exit. */
    @Test public void everyChangedSettingIsNoticedByTheAutosave() {
        var modules = new Modules();
        var hud = new dev.vibe.fabric.screen.HudLayout(modules.client);
        var store = new ClientSettings(temporary.getRoot().toPath(), hud);
        assertEquals(store.stamp(modules), store.stamp(modules));
        int changed = 0;
        for (var module : modules.all) for (var option : module.options()) {
            // Buttons are toggles that run something and switch back off.
            if (!option.persistent() || option.label().startsWith("Open ") || option.label().startsWith("Reset ")) continue;
            String before = option.stored();
            int stamp = option.stamp();
            if (option.multi()) option.set(option.value().isEmpty() ? option.choices().getFirst() : "");
            else if (option.editableText()) option.set("changed");
            else option.adjust(1);
            if (option.stored().equals(before)) continue;
            assertNotEquals(module.name() + " " + option.label(), stamp, option.stamp());
            changed++;
        }
        assertTrue("Only " + changed + " settings changed", changed > 1000);

        long saved = store.stamp(modules);
        modules.pets.module.enabled().adjust(1);
        assertNotEquals(saved, store.stamp(modules));
        saved = store.stamp(modules);
        var layout = hud.toJson();
        var moved = layout.entrySet().stream().map(java.util.Map.Entry::getValue).filter(item -> item.getAsJsonObject().has("x"))
                .findFirst().orElseThrow().getAsJsonObject();
        moved.addProperty("x", moved.get("x").getAsInt() + 7);
        hud.fromJson(layout);
        assertNotEquals(saved, store.stamp(modules));
    }

    @Test public void singlePetFromOldProfilesStaysSelected() throws Exception {
        var modules = new Modules();
        var store = new ClientSettings(temporary.getRoot().toPath(), new dev.vibe.fabric.screen.HudLayout(modules.client));
        Files.createDirectories(store.directory());
        Files.writeString(store.directory().resolve("Pets.json"), """
            {"modules":[{"id":"%s","settings":{"Pet":"Rubber Duck"}}]}
            """.formatted(modules.pets.module.key()));
        assertTrue(store.loadProfile(modules, "Pets"));
        assertEquals(java.util.Set.of("Rubber Duck"), modules.pets.pet.getValue());
        modules.pets.pet.toggle("Anton the Dog");
        store.save(modules);
        var restored = new Modules();
        store.load(restored);
        assertEquals(java.util.Set.of("Rubber Duck", "Anton the Dog"), restored.pets.pet.getValue());
    }

    @Test public void oldGirlfriendGetsTheNewShirtAndCanBeTwo() throws Exception {
        var modules = new Modules();
        var store = new ClientSettings(temporary.getRoot().toPath(), new dev.vibe.fabric.screen.HudLayout(modules.client));
        Files.createDirectories(store.directory());
        Files.writeString(store.directory().resolve("Blank.json"), """
            {"modules":[{"id":"%s","settings":{"Model":"Cedric","Front Text":"","Back Text":"","Text Font":"Bold","Stay Within":6}}]}
            """.formatted(modules.girlfriend.module.key()));
        assertTrue(store.loadProfile(modules, "Blank"));
        assertEquals(java.util.Set.of("Cedric"), modules.girlfriend.look.getValue());
        assertEquals("N an o", modules.girlfriend.shirtFront.getValue());
        assertEquals("joxo.cc", modules.girlfriend.shirtBack.getValue());
        assertEquals("Comic Sans", modules.girlfriend.textFont.getValue());
        // From now on a shirt without a text is what somebody wanted.
        modules.girlfriend.look.toggle("Vibe");
        modules.girlfriend.shirtFront.setValue("");
        store.save(modules);
        var restored = new Modules();
        store.load(restored);
        assertEquals(java.util.Set.of("Cedric", "Vibe"), restored.girlfriend.look.getValue());
        assertEquals("", restored.girlfriend.shirtFront.getValue());
        assertEquals("joxo.cc", restored.girlfriend.shirtBack.getValue());
    }

    @Test public void hudProfileRestoresOnlyHudAndArrayVisibility() throws Exception {
        var directory = temporary.getRoot().toPath();
        var modules = new Modules();
        var hud = new dev.vibe.fabric.screen.HudLayout(modules.client);
        var store = new ClientSettings(directory, hud);
        var layout = new java.util.Properties();
        layout.setProperty("hud.custom_chat.shown", "On");
        layout.setProperty("hud.custom_chat.x", "36");
        layout.setProperty("hud.custom_chat.scale", "115");
        hud.load(layout);
        modules.toggleArrayVisibility(modules.sprint);
        modules.client.glassOpacity.set("0.8");
        store.saveProfile(modules, "Survival");
        store.saveHudProfile(modules, "Mining");

        layout.setProperty("hud.custom_chat.shown", "Off");
        layout.setProperty("hud.custom_chat.x", "12");
        layout.setProperty("hud.custom_chat.scale", "80");
        hud.load(layout);
        modules.toggleArrayVisibility(modules.sprint);
        modules.sprint.enabled().set("On");
        modules.client.glassOpacity.set("0.4");
        modules.theme.set("Phantom");
        store.loadHudProfile(modules, "mining");

        assertTrue(hud.chat.enabled());
        assertEquals(36, hud.toJson().getAsJsonObject("hud.custom_chat").get("x").getAsInt());
        assertEquals(1.15, hud.chat.scale(), .001);
        assertFalse(modules.arrayVisible(modules.sprint));
        assertEquals(.8, modules.client.glassOpacity.decimal(), .001);
        assertEquals("Phantom", modules.theme.value());
        assertTrue(modules.sprint.active());
        assertEquals("Survival", store.activeName());
        assertEquals(java.util.List.of("Survival"), store.profiles());
        assertTrue(store.renameHudProfile("Mining", "Builder"));
        assertEquals(java.util.List.of("Builder"), store.hudProfiles());
        store.deleteHudProfile("Builder");
        assertTrue(store.hudProfiles().isEmpty());
    }

    @Test public void leftClickerReachSupportsHundredthBlockSteps() {
        var clicker = new Modules().combat.leftClicker;
        var result = dev.vibe.fabric.command.FabricSettingCommands.apply(clicker.module, "HitReach Median 2.98");
        assertTrue(result.changed());
        assertEquals(2.98, clicker.reachMedian.decimal(), .0001);
        clicker.reachMedian.adjust(-1);
        assertEquals(2.97, clicker.reachMedian.decimal(), .0001);
    }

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
        assertEquals("Corners", restored.chests.chest.boxStyle.value());
    }

    @Test public void migratesFlightSettingsOnlyOnce() throws Exception {
        var directory = temporary.getRoot().toPath();
        Files.writeString(directory.resolve("session.json"), """
                {"sessionVersion":1,"modules":[
                  {"id":"Freecam","settings":{"Camera collision":true,"Camera path":"minecraft:overworld,1,2,3,4,5","Seconds per pose":4}},
                  {"id":"Path","settings":{"Range":40,"Line width":3}},
                  {"id":"Animations","settings":{"Blocking style":"Orbit","X offset":30}},
                  {"id":"Block Debris","settings":{"Count":18}}
                ]}
                """);
        var store = new ClientSettings(directory, new dev.vibe.fabric.screen.HudLayout());
        var modules = new Modules();
        var visual = modules.visuals;
        store.load(modules);
        assertTrue(visual.flight.collisions.isEnabled());
        assertTrue(visual.flight.rigData.getValue().contains("\"seconds\":4"));
        assertEquals(40, visual.navigation.range.getInt());
        assertTrue(visual.animation.blockingStyle.is("Orbit"));
        assertTrue(visual.animation.itemStyles.get("Swords").is("Orbit"));
        assertEquals(.3, visual.animation.offsetX.getDouble(), .0001);
        assertEquals(18, visual.debris.particles.count.getInt());
        visual.animation.offsetX.setValue(.65);
        visual.animation.itemTypes.toggle("Food");
        visual.animation.itemStyles.get("Swords").setValue("Swing");
        visual.animation.itemStyles.get("Food").setValue("Reverse");
        store.save(modules);
        var restored = new Modules();
        store.load(restored);
        assertEquals(.65, restored.visuals.animation.offsetX.getDouble(), .0001);
        assertTrue(restored.visuals.animation.itemTypes.isSelected("Food"));
        assertTrue(restored.visuals.animation.itemStyles.get("Swords").is("Swing"));
        assertTrue(restored.visuals.animation.itemStyles.get("Food").is("Reverse"));
        Files.delete(directory.resolve("session.json"));
        var properties = new Modules();
        store.load(properties);
        assertTrue(properties.visuals.animation.itemStyles.get("Swords").is("Swing"));
        assertTrue(properties.visuals.animation.itemStyles.get("Food").is("Reverse"));
        assertEquals(.65, properties.visuals.animation.offsetX.getDouble(), .0001);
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
