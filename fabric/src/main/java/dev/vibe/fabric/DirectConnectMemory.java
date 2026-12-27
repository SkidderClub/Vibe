package dev.vibe.fabric;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The last address typed into Direct Connect. Minecraft only writes it to options.txt when the screen closes,
 * so it is lost when the game stops first or something replaces that file. This copy is written while typing.
 */
public final class DirectConnectMemory {
    private static final Path FILE = VibeFabric.DIRECTORY.resolve("direct-connect.txt");
    private static String address;

    private DirectConnectMemory() { }

    public static synchronized String address() {
        if (address == null) {
            try { address = Files.isRegularFile(FILE) ? Files.readString(FILE).strip() : ""; }
            catch (IOException error) { address = ""; }
            if (address.length() > 128) address = "";
        }
        return address;
    }

    /** An emptied field does not replace the last address. */
    public static synchronized void remember(String value) {
        String next = value.strip();
        if (next.isEmpty() || next.equals(address())) return;
        address = next;
        try {
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, next);
        } catch (IOException error) { VibeFabric.LOGGER.warn("Could not save the Direct Connect address", error); }
    }

    static synchronized void reload() { address = null; }
}
