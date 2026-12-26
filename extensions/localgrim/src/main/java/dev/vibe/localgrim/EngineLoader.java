package dev.vibe.localgrim;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.Enumeration;

/** Keeps the bundled Grim, PacketEvents and Adventure apart from copies that other mods bring along. */
final class EngineLoader extends URLClassLoader {
    // Grim changes its behaviour when it finds these server plugins. The client's own copies must not count.
    private static final String[] HIDDEN = {"com.viaversion.", "org.geysermc.", "org.bukkit.", "io.papermc.", "net.luckperms."};

    EngineLoader(URL jar, ClassLoader parent) { super(new URL[] {jar}, parent); }

    @Override protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
        for (String hidden : HIDDEN) if (name.startsWith(hidden)) throw new ClassNotFoundException(name);
        synchronized (getClassLoadingLock(name)) {
            Class<?> type = findLoadedClass(name);
            if (type == null && isolated(name) && super.findResource(name.replace('.', '/') + ".class") != null) type = findClass(name);
            if (type == null) return super.loadClass(name, resolve);
            if (resolve) resolveClass(type);
            return type;
        }
    }

    private static boolean isolated(String name) {
        return !name.startsWith("java.") && !name.startsWith("net.minecraft.")
                && (!name.startsWith("dev.vibe.") || name.startsWith("dev.vibe.localgrim.engine."));
    }

    @Override public URL getResource(String name) {
        URL own = findResource(name);
        return own != null ? own : super.getResource(name);
    }

    @Override public Enumeration<URL> getResources(String name) throws IOException {
        Enumeration<URL> own = findResources(name);
        return own.hasMoreElements() ? own : super.getResources(name);
    }
}
