package dev.vibe.launcher.game;

import dev.vibe.launcher.core.FileUtil;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Properties;
import java.util.Set;

/**
 * The mods Vibe 26.4 starts with and whether each one is switched on.
 *
 * <p>Some are downloaded by the launcher into {@code mods/}; switching one off renames its file.
 * The others are packed inside the Vibe JAR, so Fabric Loader is told to skip their IDs instead.</p>
 */
public final class BundledMods {
    public enum Mod {
        SODIUM("sodium", "Sodium", "0.9.4", "Faster rendering and more video settings.", "sodium-0.9.4+mc26.4.jar"),
        IRIS("iris", "Iris", "1.12.4", "Shader packs.", "iris-1.12.4+mc26.4.jar", "sodium"),
        SODIUM_EXTRA("sodium-extra", "Sodium Extra", "0.9.9", "More switches for particles, fog and animations.", "", "sodium"),
        REESES("reeses-sodium-options", "Reese's Sodium Options", "2.2.9", "A clearer video settings screen for Sodium.", "", "sodium"),
        LITHIUM("lithium", "Lithium", "0.27.0", "Faster game logic.", ""),
        FERRITE_CORE("ferritecore", "FerriteCore", "9.0.0", "Lower memory use.", ""),
        IMMEDIATELY_FAST("immediatelyfast", "ImmediatelyFast", "1.18.0", "Faster text, menus and entities.", ""),
        KRYPTON("krypton", "Krypton", "0.3.3", "Lighter network handling.", ""),
        VIA_FABRIC_PLUS("viafabricplus", "ViaFabricPlus", "5.2.0", "Joins servers of other Minecraft versions.", ""),
        VOICE_CHAT("voicechat", "Simple Voice Chat", "2.6.28", "Voice chat on servers that support it.", "voicechat-fabric-2.6.28+26.4.jar"),
        WORLD_DOWNLOADER("swd", "World Downloader", "1.6.2", "Saves the world of a server as a single-player world. Start it from the Esc menu.",
                "simple-world-downloader-fabric-1.6.2+26.4.1.jar");

        public final String id, label, version, description, fileName;
        private final List<String> needs;

        Mod(String id, String label, String version, String description, String fileName, String... needs) {
            this.id = id;
            this.label = label;
            this.version = version;
            this.description = description;
            this.fileName = fileName;
            this.needs = Collections.unmodifiableList(Arrays.asList(needs));
        }

        /** Whether the mod is packed inside the Vibe JAR. */
        public boolean nested() { return fileName.isEmpty(); }
    }

    static final String DISABLED = ".disabled";

    private final Path mods, choices;

    public BundledMods(Path mods, Path choices) {
        this.mods = mods;
        this.choices = choices;
    }

    public boolean enabled(Mod mod) { return enabled(mod, FileUtil.readProperties(choices)); }

    private static boolean enabled(Mod mod, Properties values) {
        if ("false".equals(values.getProperty(mod.id))) return false;
        for (Mod other : Mod.values()) if (mod.needs.contains(other.id) && !enabled(other, values)) return false;
        return true;
    }

    /** Switching a mod on also switches on what it needs; without Sodium its add-ons stay off. */
    public void setEnabled(Mod mod, boolean enabled) throws IOException {
        Properties values = FileUtil.readProperties(choices);
        values.setProperty(mod.id, Boolean.toString(enabled));
        for (Mod other : Mod.values()) {
            if (enabled ? mod.needs.contains(other.id) : other.needs.contains(mod.id)) values.setProperty(other.id, Boolean.toString(enabled));
        }
        FileUtil.writeProperties(choices, values, "Mods that Vibe starts with - applied on next launch");
    }

    public void setAll(boolean enabled) throws IOException {
        Properties values = new Properties();
        for (Mod mod : Mod.values()) values.setProperty(mod.id, Boolean.toString(enabled));
        FileUtil.writeProperties(choices, values, "Mods that Vibe starts with - applied on next launch");
    }

    /** Moves the launcher's own files in or out of Fabric's sight. Only call it while Minecraft is closed. */
    public void applyFiles() throws IOException {
        for (Mod mod : Mod.values()) {
            if (mod.nested()) continue;
            Path on = mods.resolve(mod.fileName), off = mods.resolve(mod.fileName + DISABLED);
            boolean enabled = enabled(mod);
            Path from = enabled ? off : on, to = enabled ? on : off;
            if (!Files.isRegularFile(from)) continue;
            if (Files.exists(to)) Files.delete(from);
            else FileUtil.move(from, to);
        }
    }

    /** IDs inside the Vibe JAR that Fabric Loader must skip. A copy the user added keeps working. */
    public Set<String> skippedIds(List<ModLibrary.Mod> own) {
        Set<String> result = new LinkedHashSet<String>();
        for (Mod mod : Mod.values()) if (mod.nested() && !enabled(mod)) result.add(mod.id);
        for (ModLibrary.Mod mod : own) if (mod.enabled) result.remove(mod.id);
        return result;
    }

    /** Whether {@code fileName} is one of the launcher's own files, switched on or off. */
    static boolean manages(String fileName) {
        String name = fileName.endsWith(DISABLED) ? fileName.substring(0, fileName.length() - DISABLED.length()) : fileName;
        if (name.startsWith("fabric-api-")) return true;
        for (Mod mod : Mod.values()) if (!mod.nested() && mod.fileName.equals(name)) return true;
        return false;
    }

    public List<Mod> list() { return new ArrayList<Mod>(Arrays.asList(Mod.values())); }
}
