package dev.vibe.fabric;

import dev.vibe.fabric.module.Modules;
import dev.vibe.fabric.screen.HudLayout;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Properties;
import java.util.regex.Pattern;

final class ClientSettings {
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9][A-Za-z0-9 _-]{0,31}");
    private static final Pattern DEVICE = Pattern.compile("(?i)(?:CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9])");
    private static final String EXT = ".properties";
    private final Path path, profiles;
    private final HudLayout hud;
    private boolean loading;

    ClientSettings(Path directory, HudLayout hud) {
        path = directory.resolve("client.properties");
        profiles = directory.resolve("profiles");
        this.hud = hud;
    }

    void load(Modules modules) {
        if (!Files.isRegularFile(path)) return;
        try {
            read(modules, path);
        } catch (IOException | IllegalArgumentException error) {
            VibeFabric.LOGGER.warn("Could not read the Vibe Fabric settings", error);
        }
    }

    void save(Modules modules) {
        try {
            write(modules, path);
        } catch (IOException error) {
            VibeFabric.LOGGER.warn("Could not save the Vibe Fabric settings", error);
        }
    }

    boolean loading() { return loading; }

    List<String> profiles() throws IOException {
        if (!Files.isDirectory(profiles)) return List.of();
        try (var files = Files.list(profiles)) {
            return files.filter(Files::isRegularFile).map(p -> p.getFileName().toString()).filter(n -> n.endsWith(EXT))
                    .map(n -> n.substring(0, n.length() - EXT.length())).filter(ClientSettings::validName)
                    .sorted(String.CASE_INSENSITIVE_ORDER).toList();
        }
    }

    void saveProfile(Modules modules, String name) throws IOException { write(modules, profile(name)); }

    void loadProfile(Modules modules, String name) throws IOException {
        read(modules, profile(name));
        write(modules, path);
        hud.profile(name);
    }

    void deleteProfile(String name) throws IOException { Files.delete(profile(name)); }

    private Path profile(String name) {
        if (!validName(name)) throw new IllegalArgumentException("Use 1–32 letters, numbers, spaces, hyphens or underscores.");
        return profiles.resolve(name + EXT);
    }

    private static boolean validName(String name) {
        return NAME.matcher(name).matches() && !DEVICE.matcher(name).matches() && name.equals(name.strip());
    }

    private void read(Modules modules, Path source) throws IOException {
        Properties data = new Properties();
        try (var input = Files.newInputStream(source)) { data.load(input); }
        for (String key : List.of("color", "enabled")) {
            String former = data.getProperty("break_progress." + key);
            if (former != null) data.putIfAbsent("breakprogress." + key, former);
        }
        if (!data.containsKey("settings.units")) {
            convertPercent(data, "aspect_ratio.ratio_×_100", "aspect_ratio.custom_ratio");
            convertPercent(data, "saturation.saturation", "saturation.saturation");
            convertPercent(data, "motionblur.strength", "motionblur.strength");
        }
        loading = true;
        try {
            modules.visitSettings(setting -> setting.read(data));
            hud.load(data);
        } finally {
            loading = false;
        }
    }

    private void write(Modules modules, Path destination) throws IOException {
        Files.createDirectories(destination.getParent());
        Path temp = Files.createTempFile(destination.getParent(), "client-", ".tmp");
        try {
            Properties data = new Properties();
            data.setProperty("settings.units", "legacy");
            modules.visitSettings(setting -> setting.write(data));
            hud.save(data);
            try (var output = Files.newOutputStream(temp)) { data.store(output, "Vibe Fabric settings"); }
            try {
                Files.move(temp, destination, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temp, destination, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private static void convertPercent(Properties data, String source, String destination) {
        String old = data.getProperty(source);
        if (old == null || !source.equals(destination) && data.containsKey(destination)) return;
        try {
            data.setProperty(destination, Double.toString(Integer.parseInt(old) / 100d));
        } catch (NumberFormatException ignored) {
            data.remove(source);
        }
    }
}
