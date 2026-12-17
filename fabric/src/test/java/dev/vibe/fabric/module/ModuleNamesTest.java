package dev.vibe.fabric.module;

import dev.vibe.fabric.ClientSettings;
import dev.vibe.fabric.screen.HudLayout;
import java.nio.file.Files;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class ModuleNamesTest {
    @Rule public final TemporaryFolder temp = new TemporaryFolder();

    @Test public void oldPropertiesAndJsonProfilesKeepTheirSettings() throws Exception {
        var path = temp.newFolder().toPath();
        Files.writeString(path.resolve("client.properties"), "bedesp.enabled=On\nbedaura.enabled=On\nautotool.enabled=On\n");
        var modules = new Modules();
        var settings = new ClientSettings(path, new HudLayout());
        settings.load(modules);
        assertTrue(modules.visuals.bedEsp.module.active());
        assertTrue(modules.world.bed.bedAura.active());
        assertTrue(modules.world.autoToolAndWater.autoTool.active());
        assertEquals("Bed ESP", modules.visuals.bedEsp.module.name());
        assertEquals("Bed Aura", modules.world.bed.bedAura.name());
        assertEquals("Bed Defender", modules.world.bed.bedDefender.name());
        assertEquals("bedesp", modules.visuals.bedEsp.module.key());
        assertEquals(dev.vibe.language.LanguageManager.translate("ItemESP", "Russian"),
                dev.vibe.language.LanguageManager.translate("Item ESP", "Russian"));
        assertEquals(dev.vibe.language.LanguageManager.translate("Killaura", "Chinese"),
                dev.vibe.language.LanguageManager.translate("Kill Aura", "Chinese"));
        settings.saveProfile(modules, "Old spelling");
        var restored = new Modules();
        assertTrue(settings.loadProfile(restored, "Old spelling"));
        assertTrue(restored.world.autoToolAndWater.autoTool.active());
        assertTrue(restored.world.bed.bedAura.active());
        assertTrue(restored.visuals.bedEsp.module.active());
    }

    @Test public void searchAcceptsAliasesTyposSpacesAndSettings() {
        var modules = new Modules();
        var aura = modules.combat.killAura.module;
        var clicker = modules.combat.leftClicker.module;
        var scaffold = modules.world.scaffoldAndBlockIn.scaffold;
        assertTrue(aura.matchesIdentity("Aura"));
        assertTrue(aura.matchesIdentity("KillAura"));
        assertTrue(aura.matchesIdentity("Kill Aura"));
        for (String alias : java.util.List.of("Autoclicker", "Clicker", "Triggerbot")) assertTrue(clicker.matchesIdentity(alias));
        assertTrue(scaffold.matchesIdentity("Blockfly"));
        assertTrue(ModuleNames.score(scaffold, "scafold") < Integer.MAX_VALUE);
        assertTrue(ModuleNames.score(modules.world.bed.bedAura, "bde aura") < Integer.MAX_VALUE);
        assertTrue(ModuleNames.score(modules.world.bed.bedDefender, "beddefender") < Integer.MAX_VALUE);
        assertEquals(Integer.MAX_VALUE, ModuleNames.score(scaffold, "xyz"));
        assertTrue(ModuleNames.score(scaffold, "blockfly") < ModuleNames.score(scaffold, "rotation speed"));
    }
}
