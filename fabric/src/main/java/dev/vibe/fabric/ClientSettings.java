package dev.vibe.fabric;

import dev.vibe.fabric.module.Modules;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Properties;

final class ClientSettings {
    private final Path path;

    ClientSettings(Path directory) { path = directory.resolve("client.properties"); }

    void load(Modules modules) {
        if (!Files.isRegularFile(path)) return;
        try (var input = Files.newInputStream(path)) {
            Properties data = new Properties();
            data.load(input);
            modules.visitSettings(setting -> setting.read(data));
        } catch (IOException | IllegalArgumentException error) {
            VibeFabric.LOGGER.warn("Could not read the Vibe Fabric settings", error);
        }
    }

    void save(Modules modules) {
        try {
            Files.createDirectories(path.getParent());
            Path temp = Files.createTempFile(path.getParent(), "client-", ".tmp");
            try {
                Properties data = new Properties();
                modules.visitSettings(setting -> setting.write(data));
                try (var output = Files.newOutputStream(temp)) {
                    data.store(output, "Vibe Fabric settings");
                }
                try {
                    Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException ignored) {
                    Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(temp);
            }
        } catch (IOException error) {
            VibeFabric.LOGGER.warn("Could not save the Vibe Fabric settings", error);
        }
    }
}
