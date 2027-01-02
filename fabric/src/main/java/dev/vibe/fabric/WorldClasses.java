package dev.vibe.fabric;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/**
 * The first world needs over a thousand classes that no menu uses. Reading and patching them froze its first frames,
 * so a background thread loads them while the menu is open. The list comes from -Xlog:class+load during a join,
 * and a name that no longer exists is skipped.
 */
final class WorldClasses {
    private WorldClasses() { }

    static void load() {
        var thread = new Thread(WorldClasses::run, "Vibe world classes");
        thread.setDaemon(true);
        thread.setPriority(Thread.MIN_PRIORITY);
        thread.start();
    }

    private static void run() {
        var loader = WorldClasses.class.getClassLoader();
        try (var stream = loader.getResourceAsStream("assets/vibe/world-classes.txt")) {
            if (stream == null) return;
            var names = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
            for (String name = names.readLine(); name != null; name = names.readLine()) try {
                // Without running static initializers, which may belong to the render thread.
                Class.forName(name, false, loader);
            } catch (ClassNotFoundException | LinkageError missing) {
                // A mod is disabled or renamed the class.
            }
        } catch (IOException unreadable) {
            VibeFabric.LOGGER.debug("Could not read the world classes", unreadable);
        }
    }
}
