package dev.vibe.extension.custommodels;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.vibe.model.CustomModelManager;
import dev.vibe.model.ModelKind;
import dev.vibe.model.PreparedModel;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import static org.junit.Assert.*;

public class ModelSettingsTest {
    private static final String KNIFE = "v 0 0 0\nv .3 0 0\nv 0 2 0\nv 0 .4 .1\nf 1 2 4\nf 1 4 3\nf 4 2 3\nf 1 3 2\n";
    @Rule public final TemporaryFolder temporary = new TemporaryFolder();

    private record Model(PreparedModel prepared) implements CustomModelManager.Uploaded {
        @Override public void delete() { }
    }

    private CustomModelManager<Model> manager(File legacy) throws Exception {
        return new CustomModelManager<>(temporary.newFolder(), legacy, Model::new);
    }

    @Test public void filesOfVibeLegacyAndNewFilesLoad() throws Exception {
        File legacy = temporary.newFolder("legacy");
        var old = Files.createDirectories(legacy.toPath().resolve("swords/Old Knife"));
        Files.writeString(old.resolve("scene.obj"), KNIFE);
        var manager = manager(legacy);
        Files.writeString(manager.folder(ModelKind.SWORDS).toPath().resolve("New Knife.obj"), KNIFE);
        manager.rescan();
        assertTrue(manager.choices(ModelKind.SWORDS).containsAll(java.util.List.of("New Knife", "Old Knife", "Karambit Knife Freehand")));
        for (String name : new String[]{"New Knife", "Old Knife"}) {
            var request = new CustomModelManager.Request(ModelKind.SWORDS, name, 60000, 1024, 0, false);
            long end = System.currentTimeMillis() + 10_000;
            while (manager.get(request) == null && System.currentTimeMillis() < end) Thread.sleep(20);
            assertEquals(manager.status(ModelKind.SWORDS, name), 4, manager.get(request).prepared().lods[0].triangles);
        }
        manager.close();
    }

    @Test public void aNewFileCanBeChosenAndEachSwordHasItsOwnModel() throws Exception {
        var manager = manager(null);
        var settings = new ModelSettings(manager);
        assertEquals("Karambit Knife Freehand", settings.swordModel.getValue());
        Path file = manager.folder(ModelKind.SWORDS).toPath().resolve("Mine.obj");
        Files.writeString(file, KNIFE);
        manager.rescan();
        settings.refresh();
        settings.swordModel.setValue("Mine");
        assertEquals("Mine", settings.swordModel.getValue());
        assertFalse(settings.swordModels[0].isVisible());
        settings.perSword.setEnabled(true);
        assertTrue(settings.swordModels[0].isVisible());
        assertEquals("Global", settings.swordModels[0].getValue());
        settings.swordModels[4].setValue("Mine");
        assertEquals("Mine", settings.swordModels[4].getValue());
        assertFalse(settings.inventorySwords.isEnabled());
        assertFalse(settings.hideCape.isEnabled());
        manager.close();
    }

    @Test public void olderSettingsKeepTheirModels() {
        var fabric = migrate("{\"Swords\":true,\"Sword file\":\"knife.obj\",\"Player file\":\"\",\"Sword scale\":125}");
        assertEquals("knife", fabric.get("Sword Model").getAsString());
        assertEquals(1.25, fabric.get("Sword Scale").getAsDouble(), .0001);
        assertEquals("[\"Swords\"]", fabric.get("Modes").toString());
        var file = migrate("{\"Modes\":[\"Swords\"],\"Sword Model\":\"Knife v1.2.GLB\",\"Iron Sword\":\"Global\"}");
        assertEquals("Knife v1.2", file.get("Sword Model").getAsString());
        assertEquals("Global", file.get("Iron Sword").getAsString());
        var current = JsonParser.parseString("{\"Modes\":[],\"Sword Model\":\"Knife v1.2\"}").getAsJsonObject();
        assertSame(current, CustomModelsExtension.migrate(current));
    }

    private static JsonObject migrate(String json) { return CustomModelsExtension.migrate(JsonParser.parseString(json).getAsJsonObject()); }
}
