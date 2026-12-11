package dev.vibe.fabric.module;

import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.setting.ModeSetting;
import java.awt.Desktop;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Folder-backed image selection and settings from the Legacy Waifu module. */
public final class Waifu {
    private static final String ASSETS = "/assets/vibe/waifu/";
    private final ModeSetting choices = new ModeSetting("Waifu", "None", "None");
    private final Option selected = Option.legacy(choices);
    public final Option scale = Option.decimal("Scale", .35, .05, 1, .05);
    private final Option openFolder = Option.toggle("Open Folder", false);
    public final Option gravity = Option.toggle("Gravity", false);
    public final Option targets = Option.multi("Show In",
            List.of("ClickGUI", "Inventory", "Inventory Editor", "Friend Editor", "GTA7", "Meme Games", "Chest", "Escape",
                    "Anvil", "Dropper", "Thrower", "Other"),
            List.of("ClickGUI", "Inventory", "Chest", "Escape", "Anvil", "Dropper", "Thrower"));
    public final Module module = Modules.toggle("Waifu", "Client", "Show a custom image in the ClickGUI", false,
            scale, openFolder, gravity, targets, selected);

    private Path folder;
    private long nextScan;

    public void load(Path gameDirectory) {
        folder = gameDirectory.resolve("vibe/waifu");
        try {
            Files.createDirectories(folder);
            try (var manifest = Waifu.class.getResourceAsStream(ASSETS + "presets.txt")) {
                if (manifest != null) {
                    try (var lines = new BufferedReader(new InputStreamReader(manifest, StandardCharsets.UTF_8))) {
                        for (String line; (line = lines.readLine()) != null;) {
                            String name = line.strip();
                            if (name.isEmpty() || name.contains("/") || name.contains("\\")) continue;
                            Path destination = folder.resolve(name);
                            if (Files.exists(destination)) continue;
                            try (var asset = Waifu.class.getResourceAsStream(ASSETS + name)) {
                                if (asset != null) Files.copy(asset, destination);
                            }
                        }
                    }
                }
            }
        } catch (IOException ignored) { }
        scan();
    }

    public void tick() {
        if (openFolder.on()) {
            openFolder.set("Off");
            try {
                Files.createDirectories(folder);
                if (Desktop.isDesktopSupported()) Desktop.getDesktop().open(folder.toFile());
            } catch (IOException | UnsupportedOperationException ignored) { }
            scan();
        } else if (System.currentTimeMillis() >= nextScan) scan();
    }

    public Path folder() { return folder; }

    public Path selectedFile() {
        return folder == null || choices.is("None") ? null : folder.resolve(choices.getValue());
    }

    private void scan() {
        nextScan = System.currentTimeMillis() + 750;
        var images = new ArrayList<String>();
        images.add("None");
        try (var files = Files.list(folder)) {
            files.filter(Files::isRegularFile).map(path -> path.getFileName().toString()).filter(Waifu::image)
                    .sorted().forEach(images::add);
        } catch (IOException ignored) { }
        if (!choices.getModes().equals(images)) {
            choices.replaceModes(images);
            selected.set(choices.getValue());
        }
    }

    private static boolean image(String file) {
        String name = file.toLowerCase(Locale.ROOT);
        return name.endsWith(".png") || name.endsWith(".jpg") || name.endsWith(".jpeg") || name.endsWith(".webp")
                || name.endsWith(".gif") || name.endsWith(".bmp");
    }
}
