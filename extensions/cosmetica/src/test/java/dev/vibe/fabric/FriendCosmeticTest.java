package dev.vibe.fabric;

import dev.vibe.cosmetic.CosmeticPresetManager;
import java.io.File;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class FriendCosmeticTest {
    @Rule public TemporaryFolder temporary = new TemporaryFolder();
    @Test public void eachFriendCyclesAllProfilesAndPersistsIndependently() throws Exception {
        File folder = temporary.newFolder();
        CosmeticPresetManager presets = new CosmeticPresetManager(folder);
        String first = presets.getSelectedId(), second = presets.create("Preset 2").getId();
        assertEquals(first,presets.cycleId("",false));
        assertEquals(second,presets.cycleId(first,false));
        assertEquals("",presets.cycleId(second,false));
        assertEquals(second,presets.cycleId("",true));
        FriendRoster friends = new FriendRoster(folder.toPath());
        friends.add("Alice","Ally"); friends.add("Bob","Buddy");
        friends.setCosmeticPreset("Alice",first); friends.setCosmeticPreset("Bob",second);
        friends = new FriendRoster(folder.toPath()); friends.load(); presets = new CosmeticPresetManager(folder);
        assertEquals(first,presets.findById(friends.find("ALICE").cosmeticPreset()).getId());
        assertEquals(second,presets.findById(friends.find("Bob").cosmeticPreset()).getId());
        assertNull(friends.find("Ally"));
        friends.setCosmeticPreset("Alice","");
        assertNull(presets.findById(friends.find("Alice").cosmeticPreset()));
        assertEquals(second,presets.findById(friends.find("Bob").cosmeticPreset()).getId());
        presets.delete(first);
        assertNull(presets.findById(first));
    }
}
