package dev.vibe.fabric.extension;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

/** Metadata inspected from META-INF/vibe-extension.json without executing any extension code. */
public final class ExtensionDescriptor {
    public static final int API_VERSION = 1;
    public static final String PATH = "META-INF/vibe-extension.json";

    public final String id;
    public final String name;
    public final String version;
    public final String entrypoint;
    /** Whether the JAR brings textures, sounds or other resources. */
    public final boolean assets;

    private ExtensionDescriptor(String id, String name, String version, String entrypoint, boolean assets) {
        this.id = id;
        this.name = name;
        this.version = version;
        this.entrypoint = entrypoint;
        this.assets = assets;
    }

    public static ExtensionDescriptor read(JarFile jar, String runningVibeVersion) throws IOException {
        JarEntry entry = jar.getJarEntry(PATH);
        if (entry == null) return null;
        if (entry.getSize() < 0 || entry.getSize() > 16384) {
            throw new IOException("Extension descriptor exceeds 16 KiB");
        }
        try (InputStream in = jar.getInputStream(entry)) {
            JsonElement parsed = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            if (parsed == null || !parsed.isJsonObject()) {
                throw new IOException("Extension descriptor must be a JSON object");
            }
            JsonObject json = parsed.getAsJsonObject();
            if (!json.has("apiVersion") || !json.get("apiVersion").isJsonPrimitive()
                    || !json.getAsJsonPrimitive("apiVersion").isNumber()
                    || json.get("apiVersion").getAsInt() != API_VERSION) {
                throw new IOException("Unsupported extension API; this Vibe supports API " + API_VERSION);
            }
            if (json.has("platform") && json.get("platform").isJsonPrimitive()) {
                String platform = json.get("platform").getAsString().trim().toLowerCase(Locale.ROOT);
                if (!platform.isEmpty() && !platform.startsWith("fabric") && !"any".equals(platform)) {
                    throw new IOException("Extension targets '" + platform + "', not Fabric 26.4");
                }
            }
            String id = string(json, "id");
            String name = string(json, "name");
            String version = string(json, "version");
            String main = json.has("fabricEntrypoint") ? string(json, "fabricEntrypoint") : string(json, "entrypoint");
            if (!id.matches("[a-z][a-z0-9_-]{1,63}")) throw new IOException("Invalid extension id: " + id);
            if (!main.matches("[A-Za-z_$][A-Za-z0-9_$]*(\\.[A-Za-z_$][A-Za-z0-9_$]*)+")) {
                throw new IOException("Invalid extension entrypoint: " + main);
            }
            if (runningVibeVersion != null && !runningVibeVersion.isBlank() && json.has("vibeVersion")) {
                String req = string(json, "vibeVersion");
                if (!runningVibeVersion.equals(req)) {
                    throw new IOException("Requires Vibe " + req + "; running " + runningVibeVersion);
                }
            }
            if (jar.getJarEntry(main.replace('.', '/') + ".class") == null) {
                throw new IOException("Entrypoint class is missing from this JAR: " + main);
            }
            return new ExtensionDescriptor(id, name, version, main,
                    jar.stream().anyMatch(file -> !file.isDirectory() && file.getName().startsWith("assets/")));
        } catch (RuntimeException error) {
            throw new IOException("Invalid extension descriptor: " + error.getMessage(), error);
        }
    }

    private static String string(JsonObject object, String key) throws IOException {
        if (!object.has(key) || !object.get(key).isJsonPrimitive() || !object.getAsJsonPrimitive(key).isString()) {
            throw new IOException("Missing string field: " + key);
        }
        String value = object.get(key).getAsString().trim();
        if (value.isEmpty() || value.length() > 255) throw new IOException("Invalid field: " + key);
        return value;
    }
}
