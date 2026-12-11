package dev.vibe.fabric;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.config.OnlineConfigService;
import dev.vibe.chatter.ChatterEngine;
import dev.vibe.fabric.command.FabricCommands;
import dev.vibe.fabric.command.FabricSettingCommands;
import dev.vibe.fabric.module.Modules;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.screen.HudLayout;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** JSON-backed profiles, automatic session recovery, online configs, and legacy .properties migration. */
public final class ClientSettings {
    public interface Keybinds {
        InputConstants.Key get(Module module);
        void set(Module module, InputConstants.Key key);
        Keybinds NONE = new Keybinds() {
            @Override public InputConstants.Key get(Module module) { return InputConstants.UNKNOWN; }
            @Override public void set(Module module, InputConstants.Key key) { }
        };
    }

    private static final Logger LOGGER = LoggerFactory.getLogger("Vibe");
    private static final int FORMAT_VERSION = 3;
    private static final String DEFAULT_PROFILE = "default";
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9][A-Za-z0-9 ._\\-]{0,47}");
    private static final Pattern DEVICE = Pattern.compile("(?i)(?:CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9])");
    private static final Gson PRETTY = new GsonBuilder().setPrettyPrinting().create();

    private final Path legacyPath;
    private final Path legacyProfiles;
    private final Path configsDir;
    private final Path sessionFile;
    private final Path activeProfileFile;
    private final HudLayout hud;
    private final Keybinds keybinds;
    private final java.util.function.Supplier<ChatterEngine> chatter;

    private String activeName = DEFAULT_PROFILE;
    private boolean loading;
    private volatile boolean sessionReady;
    private JsonObject previousSession = new JsonObject();
    private String lastSessionJson;
    private long nextSessionCheck;

    public ClientSettings(Path directory, HudLayout hud) {
        this(directory, hud, Keybinds.NONE);
    }

    public ClientSettings(Path directory, HudLayout hud, Keybinds keybinds) {
        this(directory, hud, keybinds, () -> null);
    }

    ClientSettings(Path directory, HudLayout hud, Keybinds keybinds, java.util.function.Supplier<ChatterEngine> chatter) {
        legacyPath = directory.resolve("client.properties");
        legacyProfiles = directory.resolve("profiles");
        configsDir = directory.resolve("configs");
        sessionFile = directory.resolve("session.json");
        activeProfileFile = directory.resolve("active-profile.txt");
        this.hud = hud;
        this.keybinds = keybinds == null ? Keybinds.NONE : keybinds;
        this.chatter = chatter;
        activeName = readActiveName();
    }

    public Path directory() { return configsDir; }
    public String activeName() { return activeName; }
    public boolean loading() { return loading; }

    /** Startup load: prefer session.json, else active JSON profile, else legacy client.properties. */
    public void load(Modules modules) {
        try {
            if (restoreSession(modules)) return;
            Path activeFile = jsonProfilePath(activeName);
            if (Files.isRegularFile(activeFile)) {
                JsonObject root = readObject(activeFile);
                if (applyJson(root, modules, true, true, true)) {
                    previousSession = root;
                    hud.profile(activeName);
                    saveSession(modules);
                    return;
                }
            }
            if (Files.isRegularFile(legacyPath)) {
                readProperties(modules, legacyPath);
                saveSession(modules);
            }
        } catch (IOException | RuntimeException error) {
            LOGGER.warn("Could not read the Vibe Fabric settings", error);
        } finally {
            sessionReady = true;
        }
    }

    public synchronized boolean restoreSession(Modules modules) {
        if (modules == null || !Files.isRegularFile(sessionFile)) return false;
        try {
            JsonObject root = readObject(sessionFile);
            if (getInt(root, "sessionVersion", 0) != 1 || !root.has("modules") || !root.get("modules").isJsonArray()) {
                return false;
            }
            if (!applyJson(root, modules, true, true, true)) return false;
            String savedProfile = getString(root, "profile", activeName);
            activeName = savedProfile.startsWith("online/") ? savedProfile
                    : validName(savedProfile) ? savedProfile : DEFAULT_PROFILE;
            hud.profile(activeName);
            previousSession = root;
            lastSessionJson = root.toString();
            return true;
        } catch (RuntimeException invalid) {
            return false;
        }
    }

    /** Called periodically from the client tick loop: checkpoints changed runtime state to session.json. */
    public void tickSession(Modules modules) {
        if (!sessionReady || loading) return;
        long now = System.nanoTime();
        if (now < nextSessionCheck) return;
        nextSessionCheck = now + 2_000_000_000L;
        saveSession(modules);
    }

    /** Saves current working state to session.json (and mirrors legacy client.properties for compatibility). */
    public void save(Modules modules) {
        saveSession(modules);
        try {
            writeProperties(modules, legacyPath);
        } catch (IOException error) {
            LOGGER.warn("Could not save legacy client.properties mirror", error);
        }
    }

    public synchronized boolean saveSession(Modules modules) {
        if (loading || modules == null) return false;
        JsonObject root = snapshot(modules, previousSession);
        root.addProperty("sessionVersion", 1);
        root.addProperty("profile", activeName);
        String json = root.toString();
        if (json.equals(lastSessionJson) && Files.isRegularFile(sessionFile)) return true;
        try {
            writeAtomic(sessionFile, json);
            previousSession = root;
            lastSessionJson = json;
            sessionReady = true;
            return true;
        } catch (IOException error) {
            LOGGER.warn("Could not save the Vibe Fabric session", error);
            return false;
        }
    }

    public List<String> profiles() throws IOException {
        Set<String> names = new LinkedHashSet<>();
        if (Files.isDirectory(configsDir)) {
            try (var files = Files.list(configsDir)) {
                files.filter(Files::isRegularFile)
                        .map(p -> p.getFileName().toString())
                        .filter(n -> n.toLowerCase(Locale.ROOT).endsWith(".json"))
                        .map(n -> n.substring(0, n.length() - 5))
                        .filter(ClientSettings::validName)
                        .forEach(names::add);
            }
        }
        if (Files.isDirectory(legacyProfiles)) {
            try (var files = Files.list(legacyProfiles)) {
                files.filter(Files::isRegularFile)
                        .map(p -> p.getFileName().toString())
                        .filter(n -> n.toLowerCase(Locale.ROOT).endsWith(".properties"))
                        .map(n -> n.substring(0, n.length() - 11))
                        .filter(ClientSettings::validName)
                        .forEach(names::add);
            }
        }
        return names.stream().sorted(String.CASE_INSENSITIVE_ORDER).toList();
    }

    public void saveProfile(Modules modules, String name) throws IOException {
        String safe = requireValidName(name);
        Path output = jsonProfilePath(safe);
        JsonObject previous = readObject(output);
        JsonObject root = snapshot(modules, Files.isRegularFile(output) ? previous : previousSession);
        root.addProperty("profile", safe);
        String now = formatDate(System.currentTimeMillis());
        String author = configAuthor();
        root.addProperty("creator", getString(previous, "creator", author));
        root.addProperty("createdAt", getString(previous, "createdAt", now));
        root.addProperty("savedAt", now);
        JsonArray authors = previous.has("authors") && previous.get("authors").isJsonArray()
                ? previous.getAsJsonArray("authors").deepCopy() : new JsonArray();
        boolean alreadyAuthor = false;
        for (JsonElement value : authors) {
            if (value.isJsonPrimitive() && author.equalsIgnoreCase(value.getAsString())) {
                alreadyAuthor = true;
                break;
            }
        }
        if (!alreadyAuthor) authors.add(new JsonPrimitive(author));
        root.add("authors", authors);
        writeAtomic(output, PRETTY.toJson(root));
        activeName = safe;
        rememberActiveName();
        hud.profile(safe);
        saveSession(modules);
    }

    public boolean loadProfile(Modules modules, String name) throws IOException {
        return loadProfile(modules, name, false, true);
    }

    public boolean loadProfile(Modules modules, String name, boolean withKeybinds, boolean withVisuals) throws IOException {
        String safe = requireValidName(name);
        Path jsonFile = jsonProfilePath(safe);
        if (Files.isRegularFile(jsonFile)) {
            JsonObject root = readObject(jsonFile);
            if (!root.has("modules") || !applyJson(root, modules, withKeybinds, withVisuals, true)) return false;
            previousSession = root;
            activeName = safe;
            rememberActiveName();
            hud.profile(safe);
            saveSession(modules);
            return true;
        }
        Path legacyFile = legacyProfiles.resolve(safe + ".properties");
        if (Files.isRegularFile(legacyFile)) {
            readProperties(modules, legacyFile);
            activeName = safe;
            rememberActiveName();
            hud.profile(safe);
            saveSession(modules);
            return true;
        }
        return false;
    }

    public boolean loadOnline(Modules modules, String name, JsonObject root, boolean withKeybinds, boolean withVisuals) {
        if (!OnlineConfigService.isProfile(root) || !applyJson(root, modules, withKeybinds, withVisuals, false)) return false;
        activeName = "online/" + name;
        hud.profile(activeName);
        saveSession(modules);
        return true;
    }

    public void deleteProfile(String name) throws IOException {
        String safe = requireValidName(name);
        boolean deleted = Files.deleteIfExists(jsonProfilePath(safe));
        deleted |= Files.deleteIfExists(legacyProfiles.resolve(safe + ".properties"));
        if (!deleted) throw new IOException("Profile not found: " + safe);
        if (safe.equalsIgnoreCase(activeName)) {
            activeName = DEFAULT_PROFILE;
            rememberActiveName();
            hud.profile(activeName);
        }
    }

    public boolean renameProfile(String from, String to) throws IOException {
        String safeFrom = requireValidName(from);
        String safeTo = requireValidName(to);
        Path sourceJson = jsonProfilePath(safeFrom);
        Path targetJson = jsonProfilePath(safeTo);
        if (Files.isRegularFile(sourceJson) && !Files.exists(targetJson)) {
            Files.createDirectories(configsDir);
            Files.move(sourceJson, targetJson);
            if (safeFrom.equalsIgnoreCase(activeName)) {
                activeName = safeTo;
                rememberActiveName();
                hud.profile(safeTo);
            }
            return true;
        }
        Path sourceLegacy = legacyProfiles.resolve(safeFrom + ".properties");
        Path targetLegacy = legacyProfiles.resolve(safeTo + ".properties");
        if (Files.isRegularFile(sourceLegacy) && !Files.exists(targetLegacy)) {
            Files.move(sourceLegacy, targetLegacy);
            if (safeFrom.equalsIgnoreCase(activeName)) {
                activeName = safeTo;
                rememberActiveName();
                hud.profile(safeTo);
            }
            return true;
        }
        return false;
    }

    public JsonObject snapshot(Modules modules, JsonObject previous) {
        JsonObject root = previous == null ? new JsonObject() : previous.deepCopy();
        root.remove("sessionVersion");
        root.remove("profile");
        root.addProperty("format", FORMAT_VERSION);
        JsonObject menu = root.has("menu") && root.get("menu").isJsonObject() ? root.getAsJsonObject("menu") : new JsonObject();
        for (Option option : modules.menu) menu.add(option.label(), writeOption(option));
        root.add("menu", menu);
        if (hud != null) {
            JsonElement layout = root.get("hud");
            root.add("hud", hud.toJson(layout instanceof JsonObject data ? data : null));
        }

        JsonArray moduleArray = new JsonArray();
        Set<String> written = new HashSet<>();
        var savedModules = new java.util.LinkedHashMap<String, JsonObject>();
        if (previous != null && previous.has("modules") && previous.get("modules").isJsonArray()) {
            for (JsonElement entry : previous.getAsJsonArray("modules")) {
                if (!entry.isJsonObject()) continue;
                JsonObject data = entry.getAsJsonObject();
                String name = getString(data, "id", "");
                Module match = findModule(modules, name);
                if (!name.isEmpty()) savedModules.putIfAbsent(match == null ? compact(name) : compact(match.name()), data);
            }
        }
        for (Module module : modules.all) {
            String id = compact(module.name());
            written.add(id);
            JsonObject old = savedModules.get(id);
            JsonObject data = old == null ? new JsonObject() : old.deepCopy();
            data.addProperty("id", id);
            data.addProperty("name", module.name());
            if (module.enabled() != null) data.addProperty("enabled", module.active());
            InputConstants.Key key = safeModuleKey(module);
            if (key != null) {
                data.addProperty("keyName", key.equals(InputConstants.UNKNOWN) ? "none" : key.getName());
            }
            JsonObject settings = data.has("settings") && data.get("settings").isJsonObject()
                    ? data.getAsJsonObject("settings") : new JsonObject();
            for (Option option : module.options()) {
                settings.add(option.label(), writeOption(option));
            }
            data.add("settings", settings);
            if (module == modules.client.chatter) saveChatterRules(data);
            moduleArray.add(data);
        }
        // Preserve modules belonging to optional/unloaded extensions.
        savedModules.forEach((id, data) -> { if (written.add(id)) moduleArray.add(data.deepCopy()); });
        root.add("modules", moduleArray);
        return root;
    }

    private boolean applyJson(JsonObject root, Modules modules, boolean withKeybinds, boolean withVisuals, boolean local) {
        if (root == null || modules == null) return false;
        loading = true;
        try {
            if (withVisuals && root.has("menu") && root.get("menu").isJsonObject()) {
                JsonObject menu = root.getAsJsonObject("menu");
                for (Option option : modules.menu) {
                    if (menu.has(option.label())) readOption(option, menu.get(option.label()));
                }
            }
            if (withVisuals && hud != null && root.has("hud") && root.get("hud").isJsonObject()) {
                hud.fromJson(root.getAsJsonObject("hud"));
            }
            if (root.has("modules") && root.get("modules").isJsonArray()) {
                for (JsonElement element : root.getAsJsonArray("modules")) {
                    if (!element.isJsonObject()) continue;
                    JsonObject data = element.getAsJsonObject();
                    String savedId = getString(data, "id", "");
                    Module module = findModule(modules, savedId);
                    if (module == null) continue;
                    if (withKeybinds) applyKeybind(module, data);
                    if (!withVisuals && isVisualModule(modules, module)) continue;
                    if (local && module == modules.client.chatter) restoreChatterRules(data);
                    if (data.has("settings") && data.get("settings").isJsonObject()) {
                        JsonObject settings = data.getAsJsonObject("settings");
                        if (module == modules.client.hud && hud != null) {
                            hud.applyLegacySettings(root.get("hud"), settings);
                        }
                        for (Option option : module.options()) {
                            JsonElement saved = settings.get(option.label());
                            if (saved == null && option.multi() && "Modes".equals(option.label())) {
                                saved = settings.get("Mode");
                            }
                            if (saved != null) readOption(option, saved);
                        }
                    }
                    if (module.enabled() != null && data.has("enabled") && data.get("enabled").isJsonPrimitive()) {
                        var prim = data.getAsJsonPrimitive("enabled");
                        boolean enabled = prim.isBoolean() ? prim.getAsBoolean()
                                : "on".equalsIgnoreCase(prim.getAsString()) || "true".equalsIgnoreCase(prim.getAsString());
                        module.enabled().set(enabled ? "On" : "Off");
                    }
                }
            }
            return true;
        } finally {
            loading = false;
        }
    }

    private static boolean isVisualModule(Modules modules, Module module) {
        return "Visual".equalsIgnoreCase(module.category())
                || module == modules.clickGui
                || module == modules.client.hud;
    }

    private static Module findModule(Modules modules, String savedId) {
        if (savedId == null || savedId.isBlank()) return null;
        String id = compact(savedId);
        if ("bhop".equals(id)) id = "speed";
        else if ("baveragenotification".equals(id)) id = "beveragenotification";
        else if ("autocrafter".equals(id)) id = "crafter";
        else if ("basicteleport".equals(id)) id = "teleport";
        for (Module module : modules.all) {
            if (compact(module.name()).equals(id) || module.name().equalsIgnoreCase(savedId)) return module;
        }
        return null;
    }

    private static JsonElement writeOption(Option option) {
        if (option.ranged()) {
            JsonObject range = new JsonObject();
            range.addProperty("min", option.lower());
            range.addProperty("max", option.upper());
            return range;
        }
        if (option.multi()) {
            JsonArray values = new JsonArray();
            for (String choice : option.choices()) {
                if (option.selected(choice)) values.add(new JsonPrimitive(choice));
            }
            return values;
        }
        if (FabricSettingCommands.isToggle(option)) {
            return new JsonPrimitive(option.on());
        }
        if (option.numeric()) {
            double val = option.decimal();
            if (Math.rint(val) == val && val >= Long.MIN_VALUE && val <= Long.MAX_VALUE) {
                return new JsonPrimitive((long) val);
            }
            return new JsonPrimitive(val);
        }
        return new JsonPrimitive(option.value());
    }

    public static void readOption(Option option, JsonElement element) {
        if (element == null || element.isJsonNull()) return;
        try {
            if (option.ranged() && element.isJsonObject()) {
                JsonObject obj = element.getAsJsonObject();
                if (obj.has("min") && obj.has("max")) {
                    option.set(obj.get("min").getAsDouble() + ";" + obj.get("max").getAsDouble());
                }
            } else if (option.multi()) {
                List<String> selected = new java.util.ArrayList<>();
                if (element.isJsonArray()) {
                    for (JsonElement item : element.getAsJsonArray()) {
                        if (item.isJsonPrimitive()) selected.add(item.getAsString());
                    }
                } else if (element.isJsonPrimitive()) {
                    selected.add(element.getAsString());
                }
                option.set(String.join(",", selected));
            } else if (FabricSettingCommands.isToggle(option) && element.isJsonPrimitive()) {
                var prim = element.getAsJsonPrimitive();
                boolean on = prim.isBoolean() ? prim.getAsBoolean()
                        : "on".equalsIgnoreCase(prim.getAsString()) || "true".equalsIgnoreCase(prim.getAsString());
                option.set(on ? "On" : "Off");
            } else if (option.color() && element.isJsonPrimitive()) {
                var prim = element.getAsJsonPrimitive();
                if (prim.isNumber()) option.setArgb(prim.getAsInt());
                else option.set(prim.getAsString());
            } else if (option.numeric() && element.isJsonPrimitive()) {
                double val = element.getAsDouble();
                if (Double.isFinite(val)) {
                    option.set(java.math.BigDecimal.valueOf(Math.round(val * 1_000_000d), 6)
                            .stripTrailingZeros().toPlainString());
                }
            } else if (element.isJsonPrimitive()) {
                option.set(element.getAsString());
            }
        } catch (RuntimeException ignored) { }
    }

    private InputConstants.Key safeModuleKey(Module module) {
        try { return keybinds.get(module); }
        catch (RuntimeException ignored) { return InputConstants.UNKNOWN; }
    }

    private void applyKeybind(Module module, JsonObject data) {
        try {
            String name = getString(data, "keyName", "");
            InputConstants.Key key = name.isEmpty() ? LegacyKeys.key(getInt(data, "key", Integer.MIN_VALUE))
                    : FabricCommands.parseKey(name);
            if (key != null) keybinds.set(module, key);
        } catch (RuntimeException ignored) { }
    }

    private void saveChatterRules(JsonObject data) {
        ChatterEngine engine = chatter.get();
        if (engine == null || !engine.available()) return;
        try {
            data.addProperty("localRules", engine.snapshotProfile());
        } catch (IOException error) {
            LOGGER.debug("Could not checkpoint local Chatter rules", error);
        }
    }

    private void restoreChatterRules(JsonObject data) {
        String rules = getString(data, "localRules", "");
        if (rules.isEmpty()) return;
        ChatterEngine engine = chatter.get();
        if (engine == null) return;
        try {
            engine.restoreProfile(rules);
        } catch (IOException error) {
            LOGGER.warn("Keeping the current Chatter rules because the profile's local rules could not be read.");
        }
    }

    private void writeProperties(Modules modules, Path destination) throws IOException {
        Files.createDirectories(destination.getParent());
        Path temp = Files.createTempFile(destination.getParent(), "client-", ".tmp");
        try {
            Properties data = new Properties();
            data.setProperty("settings.units", "legacy");
            modules.visitSettings(setting -> setting.write(data));
            if (hud != null) hud.save(data);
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

    private void readProperties(Modules modules, Path source) throws IOException {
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
            if (hud != null) hud.load(data);
        } finally {
            loading = false;
        }
    }

    private Path jsonProfilePath(String safeName) {
        return configsDir.resolve(safeName + ".json");
    }

    private static String requireValidName(String name) {
        String clean = name == null ? "" : name.strip();
        if (!validName(clean)) throw new IllegalArgumentException("Use 1–48 letters, numbers, spaces, dots, hyphens or underscores.");
        return clean;
    }

    public static boolean validName(String name) {
        return name != null && NAME.matcher(name).matches() && !DEVICE.matcher(name).matches()
                && !name.equals(".") && !name.equals("..") && name.equals(name.strip());
    }

    private String readActiveName() {
        if (!Files.isRegularFile(activeProfileFile)) return DEFAULT_PROFILE;
        try {
            String text = Files.readString(activeProfileFile, StandardCharsets.UTF_8).strip();
            return validName(text) ? text : DEFAULT_PROFILE;
        } catch (IOException ignored) {
            return DEFAULT_PROFILE;
        }
    }

    private void rememberActiveName() {
        try {
            writeAtomic(activeProfileFile, (activeName == null ? DEFAULT_PROFILE : activeName) + "\n");
        } catch (IOException ignored) { }
    }

    private static void writeAtomic(Path destination, String content) throws IOException {
        Files.createDirectories(destination.getParent());
        Path temp = Files.createTempFile(destination.getParent(), ".vibe-", ".tmp");
        try {
            Files.writeString(temp, content, StandardCharsets.UTF_8);
            try {
                Files.move(temp, destination, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temp, destination, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private static JsonObject readObject(Path file) {
        if (file == null || !Files.isRegularFile(file)) return new JsonObject();
        try (var reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            JsonElement element = JsonParser.parseReader(reader);
            return element != null && element.isJsonObject() ? element.getAsJsonObject() : new JsonObject();
        } catch (IOException | RuntimeException ignored) {
            return new JsonObject();
        }
    }

    private static String configAuthor() {
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.getUser() != null && mc.getUser().getName() != null) return mc.getUser().getName();
        } catch (RuntimeException ignored) { }
        return "Unknown";
    }

    private static String formatDate(long time) {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(new Date(time));
    }

    private static String getString(JsonObject object, String name, String fallback) {
        try { return object.has(name) && object.get(name).isJsonPrimitive() ? object.get(name).getAsString() : fallback; }
        catch (RuntimeException ignored) { return fallback; }
    }

    private static int getInt(JsonObject object, String name, int fallback) {
        try { return object.has(name) && object.get(name).isJsonPrimitive() ? object.get(name).getAsInt() : fallback; }
        catch (RuntimeException ignored) { return fallback; }
    }

    private static String compact(String text) {
        return text == null ? "" : text.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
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
