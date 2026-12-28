package dev.vibe.launcher.game;

import dev.vibe.launcher.core.ErrorCode;
import dev.vibe.launcher.core.FileUtil;
import dev.vibe.launcher.core.I18n;
import dev.vibe.launcher.core.Json;
import dev.vibe.launcher.core.LauncherException;
import dev.vibe.launcher.core.Platform;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Custom mods in a profile's {@code mods} folder. Disabled mods keep their file
 * with a {@code .disabled} suffix, which both Forge and Fabric ignore.
 */
public final class ModLibrary {
    public static final class Mod {
        public final Path file;
        public final String fileName, name, version, minecraftVersion, authors, description;
        public final String id, extensionId, requiredVibeVersion;
        public final boolean extension;
        public final boolean enabled;
        private final boolean fabric;
        public final long size;

        Mod(Path file, ModInfo info, boolean enabled, long size) {
            this.file = file;
            this.fileName = file.getFileName().toString();
            this.name = info.name.isEmpty() ? displayName(fileName) : info.name;
            this.id = info.id;
            this.version = info.version;
            this.minecraftVersion = info.minecraftVersion;
            this.authors = info.authors;
            this.description = info.description;
            this.extension = info.extension;
            this.extensionId = info.extensionId;
            this.requiredVibeVersion = info.requiredVibeVersion;
            this.enabled = enabled;
            this.size = size;
            this.fabric = info.fabric;
        }

        /** Whether the mod names a Minecraft version other than the one it is installed for. */
        public boolean wrongVersion() {
            // Fabric ranges such as ~26.4 or >=26.1 are checked by Fabric Loader itself.
            if (fabric) return minecraftVersion.matches("[~=]?\\d+(\\.\\d+)*(\\.x)?") && !minecraftVersion.replaceFirst("^[~=]", "").startsWith("26.4");
            return !minecraftVersion.isEmpty() && !minecraftVersion.contains("1.8.9") && !minecraftVersion.matches("\\[?1\\.8(\\.x)?\\]?");
        }
    }

    public static final class ImportResult {
        public int extensionsAdded;
        public final List<String> extensionIds = new ArrayList<String>();
        public final List<String> added = new ArrayList<String>();
        public final List<String> rejected = new ArrayList<String>();
        /** The error code of each entry in {@link #rejected}. */
        public final List<ErrorCode> rejectedCodes = new ArrayList<ErrorCode>();
    }

    static final class ModInfo {
        String id = "", name = "", version = "", minecraftVersion = "", authors = "", description = "";
        String extensionId = "", requiredVibeVersion = "";
        boolean optifine, fabric, modernForge, extension;
    }

    private static final long MAX_SIZE = 512L * 1024L * 1024L;
    private static final String DISABLED = ".disabled";

    private final Path folder;
    private final boolean fabricMode;

    public ModLibrary(Path folder) { this(folder, false); }

    public ModLibrary(Path folder, boolean fabricMode) {
        this.folder = folder;
        this.fabricMode = fabricMode;
    }

    public Path folder() { return folder; }

    /** True when the archive carries a Vibe extension descriptor; invalid files return false. */
    public static boolean isExtensionArchive(File file) {
        try { return inspect(file.toPath()).extension; } catch (IOException ignored) { return false; }
    }

    public List<Mod> list() {
        List<Mod> result = new ArrayList<Mod>();
        List<Path> files = new ArrayList<Path>(FileUtil.children(folder));
        if (!fabricMode) files.addAll(FileUtil.children(folder.resolve("1.8.9")));
        for (Path file : files) {
            String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
            boolean enabled = name.endsWith(".jar") || name.endsWith(".zip");
            boolean disabled = name.endsWith(".jar" + DISABLED) || name.endsWith(".zip" + DISABLED);
            if (!Files.isRegularFile(file) || (!enabled && !disabled)) continue;
            if (fabricMode && BundledMods.manages(file.getFileName().toString())) continue;
            // The launcher manages Vibe itself; it must not appear as a user mod.
            ModInfo info = read(file);
            if (info.id.equalsIgnoreCase("vibe") || name.startsWith("vibe-1.8.9-") || name.startsWith("vibe-fabric-26.4-")) continue;
            long size = file.toFile().length();
            result.add(new Mod(file, info, enabled, size));
        }
        result.sort((left, right) -> left.name.compareToIgnoreCase(right.name));
        return result;
    }

    public ImportResult importFiles(List<File> files) throws IOException {
        ImportResult result = new ImportResult();
        Files.createDirectories(folder);
        for (File source : files) {
            if (source == null) continue;
            String name = source.getName();
            String lower = name.toLowerCase(Locale.ROOT);
            if (!source.isFile() || !(lower.endsWith(".jar") || lower.endsWith(".zip"))) {
                reject(result, ErrorCode.MOD_NOT_JAR, I18n.t("{0}: not a .jar mod file", name));
                continue;
            }
            if (source.length() > MAX_SIZE) {
                reject(result, ErrorCode.MOD_TOO_LARGE, I18n.t("{0}: file is too large", name));
                continue;
            }
            ModInfo info;
            try { info = inspect(source.toPath()); }
            catch (IOException error) {
                reject(result, ErrorCode.MOD_INVALID, I18n.t("{0}: not a valid mod archive", name));
                continue;
            }
            if (info.optifine && !fabricMode) { reject(result, ErrorCode.MOD_OPTIFINE, I18n.t("{0}: OptiFine is already included with Vibe", name)); continue; }
            if ("vibe".equalsIgnoreCase(info.id)) { reject(result, ErrorCode.MOD_VIBE, I18n.t("{0}: Vibe is loaded automatically", name)); continue; }
            if (!fabricMode && info.fabric) { reject(result, ErrorCode.MOD_FABRIC, I18n.t("{0}: Fabric mods do not work with Forge 1.8.9", name)); continue; }
            if (fabricMode && !info.fabric && !info.extension) { reject(result, ErrorCode.MOD_NOT_FABRIC, I18n.t("{0}: not a Fabric mod for Minecraft 26.4", name)); continue; }
            if (!fabricMode && info.modernForge) { reject(result, ErrorCode.MOD_NEWER_FORGE, I18n.t("{0}: made for a newer Minecraft version", name)); continue; }
            if (info.extension && !lower.endsWith(".jar")) {
                reject(result, ErrorCode.MOD_NOT_JAR, I18n.t("{0}: Vibe extensions must be .jar files", name)); continue;
            }
            boolean duplicate = false;
            if (info.extension) for (Mod installed : list()) {
                if (info.extensionId.equals(installed.extensionId)) { duplicate = true; break; }
            }
            if (duplicate) {
                reject(result, ErrorCode.MOD_DUPLICATE, I18n.t("{0}: already installed", info.name)); continue;
            }
            Path target = uniqueTarget(name);
            if (target == null) {
                reject(result, ErrorCode.MOD_DUPLICATE, I18n.t("{0}: already installed", name));
                continue;
            }
            Files.copy(source.toPath(), target, StandardCopyOption.COPY_ATTRIBUTES);
            result.added.add(info.name.isEmpty() ? displayName(name) : info.name);
            if (info.extension) { result.extensionsAdded++; result.extensionIds.add(info.extensionId); }
        }
        return result;
    }

    /** "Name.jar: reason (VL-806)": the code points to the fix in the error guide. */
    private static void reject(ImportResult result, ErrorCode code, String reason) {
        result.rejected.add(reason + " (" + code.id() + ")");
        result.rejectedCodes.add(code);
    }

    public void setEnabled(Mod mod, boolean enabled) throws IOException {
        if (mod.enabled == enabled) return;
        String name = mod.fileName;
        String next = enabled ? name.substring(0, name.length() - DISABLED.length()) : name + DISABLED;
        Path target = mod.file.resolveSibling(next);
        if (Files.exists(target)) throw new LauncherException(ErrorCode.MOD_NAME_TAKEN, I18n.t("{0} already exists in that folder.", next));
        Files.move(mod.file, target);
    }

    public void delete(Mod mod) throws IOException { Platform.trashOrDelete(mod.file); }

    /** Returns {@code null} when an identical file is already present. */
    private Path uniqueTarget(String fileName) {
        String safe = fileName.replaceAll("[^A-Za-z0-9._ ()+-]", "_");
        Path target = folder.resolve(safe);
        if (Files.exists(target) || Files.exists(target.resolveSibling(safe + DISABLED))) {
            // Same name: treat as a duplicate rather than piling up copies.
            return null;
        }
        return target;
    }

    private static ModInfo read(Path file) {
        try { return inspect(file); } catch (IOException ignored) { return new ModInfo(); }
    }

    static ModInfo inspect(Path file) throws IOException {
        ModInfo info = new ModInfo();
        ZipFile zip = new ZipFile(file.toFile());
        try {
            info.optifine = zip.getEntry("optifine/OptiFineTweaker.class") != null || zip.getEntry("optifine/Installer.class") != null;
            info.fabric = zip.getEntry("fabric.mod.json") != null;
            info.modernForge = zip.getEntry("META-INF/mods.toml") != null;
            ZipEntry fabricEntry = zip.getEntry("fabric.mod.json");
            if (fabricEntry != null && fabricEntry.getSize() < 256 * 1024) {
                InputStream input = zip.getInputStream(fabricEntry);
                byte[] data;
                try { data = readAll(input, 256 * 1024); } finally { input.close(); }
                parseFabricModJson(new String(data, StandardCharsets.UTF_8), info);
            }
            ZipEntry entry = zip.getEntry("mcmod.info");
            if (entry != null && entry.getSize() < 256 * 1024) {
                InputStream input = zip.getInputStream(entry);
                byte[] data;
                try { data = readAll(input, 256 * 1024); } finally { input.close(); }
                parseMcmodInfo(new String(data, StandardCharsets.UTF_8), info);
            }
            ZipEntry extension = zip.getEntry("META-INF/vibe-extension.json");
            if (extension != null) {
                InputStream input = zip.getInputStream(extension);
                byte[] data;
                try { data = readAll(input, 16384); } finally { input.close(); }
                Map<String, Object> json = Json.object(Json.parse(new String(data, StandardCharsets.UTF_8)));
                Object api = json.get("apiVersion");
                String id = requiredString(json, "id"), main = requiredString(json, "entrypoint");
                if (!(api instanceof Double) || ((Double) api).doubleValue() != 1.0 ||
                        !id.matches("[a-z][a-z0-9_-]{1,63}") ||
                        !main.matches("[A-Za-z_$][A-Za-z0-9_$]*(\\.[A-Za-z_$][A-Za-z0-9_$]*)+") ||
                        zip.getEntry(main.replace('.', '/') + ".class") == null)
                    throw new IOException("Unsupported or incomplete Vibe extension descriptor.");
                info.name = clean(requiredString(json, "name"));
                info.version = clean(requiredString(json, "version"));
                info.extensionId = id;
                info.extension = true;
                info.requiredVibeVersion = json.containsKey("vibeVersion") ? requiredString(json, "vibeVersion") : "";
                info.description = clean(Json.string(json, "description"));
            }
        } finally {
            zip.close();
        }
        return info;
    }

    private static String requiredString(Map<String, Object> json, String key) throws IOException {
        Object value = json.get(key);
        if (!(value instanceof String) || ((String) value).trim().isEmpty() || ((String) value).length() > 255)
            throw new IOException("Invalid extension field: " + key);
        return ((String) value).trim();
    }

    static void parseFabricModJson(String text, ModInfo info) {
        try {
            Map<String, Object> mod = Json.object(Json.parse(text.trim()));
            if (mod.isEmpty()) return;
            info.id = Json.string(mod, "id");
            info.name = clean(Json.string(mod, "name"));
            info.version = clean(Json.string(mod, "version"));
            info.description = clean(Json.string(mod, "description"));
            Map<String, Object> depends = Json.object(mod, "depends");
            String mc = Json.string(depends, "minecraft");
            if (!mc.isEmpty()) info.minecraftVersion = clean(mc);
        } catch (IOException ignored) { }
    }

    /** Accepts both the plain array format and version 2's {@code {"modList": [...]}}. */
    static void parseMcmodInfo(String text, ModInfo info) {
        try {
            Object root = Json.parse(text.trim());
            List<Object> list = root instanceof List ? Json.array(root) : Json.array(Json.object(root), "modList");
            if (list.isEmpty()) return;
            Map<String, Object> mod = Json.object(list.get(0));
            info.id = Json.string(mod, "modid");
            info.name = clean(Json.string(mod, "name"));
            info.version = clean(Json.string(mod, "version"));
            info.minecraftVersion = clean(Json.string(mod, "mcversion"));
            info.description = clean(Json.string(mod, "description"));
            StringBuilder authors = new StringBuilder();
            for (Object author : Json.array(mod, "authorList")) {
                if (!(author instanceof String)) continue;
                if (authors.length() > 0) authors.append(", ");
                authors.append(author);
            }
            if (authors.length() == 0) authors.append(Json.string(mod, "authors"));
            info.authors = clean(authors.toString());
            // Unexpanded Gradle placeholders say nothing useful.
            if (info.version.contains("${")) info.version = "";
            if (info.minecraftVersion.contains("${")) info.minecraftVersion = "";
        } catch (IOException ignored) {
            // Many mods ship a slightly broken mcmod.info; the file name is enough.
        }
    }

    private static String clean(String value) {
        return value.replaceAll("§.", "").replaceAll("\\s+", " ").trim();
    }

    private static String displayName(String fileName) {
        String name = fileName.replaceFirst("(?i)\\.(jar|zip)(\\.disabled)?$", "");
        return name.replace('_', ' ');
    }

    private static byte[] readAll(InputStream input, int limit) throws IOException {
        java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int count;
        while ((count = input.read(buffer)) != -1) {
            if (output.size() + count > limit) throw new IOException("Archive metadata is too large.");
            output.write(buffer, 0, count);
        }
        return output.toByteArray();
    }
}
