package dev.vibe.fabric.screen;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

final class MenuFolders {
    private MenuFolders() { }

    static void open(Path path) throws IOException {
        Path directory = Files.createDirectories(path).toAbsolutePath().normalize();
        String program = switch (net.minecraft.util.Util.getPlatform()) {
            case WINDOWS -> "explorer.exe";
            case OSX -> "open";
            default -> "xdg-open";
        };
        new ProcessBuilder(program, directory.toString()).start();
    }
}
