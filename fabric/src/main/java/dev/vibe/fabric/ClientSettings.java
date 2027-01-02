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
import dev.vibe.fabric.module.SettingKeys;
import dev.vibe.fabric.module.Modules;
import dev.vibe.fabric.module.VisualModules;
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
    private final Path hudProfilesDir;
    private JsonObject beforePreview;
    private final Path sessionFile;
    private final Path activeProfileFile;
    private final HudLayout hud;
    private final Keybinds keybinds;
    private final java.util.function.Supplier<ChatterEngine> chatter;

    private String activeName = DEFAULT_PROFILE;
    private boolean loading;
    private volatile boolean sessionReady;
    private boolean protocolReady;
    private String pendingProtocol = "";
    private JsonObject previousSession = new JsonObject();
    private String lastSessionJson;
    private long nextSessionCheck;
    private long savedStamp;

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
        hudProfilesDir = directory.resolve("hud-profiles");
        sessionFile = directory.resolve("session.json");
        activeProfileFile = directory.resolve("active-profile.txt");
        this.hud = hud;
        this.keybinds = keybinds == null ? Keybinds.NONE : keybinds;
        this.chatter = chatter;
        activeName = readActiveName();
    }

    public Path directory() { return configsDir; }
    public Path hudProfilesDirectory() { return hudProfilesDir; }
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
        // Writing out every setting takes several frames, so only do it after a change.
        if (stamp(modules) == savedStamp && Files.isRegularFile(sessionFile)) return;
        saveSession(modules);
    }

    /** Changes with everything that snapshot writes. */
    long stamp(Modules modules) {
        long stamp = SettingKeys.stamp();
        for (Option option : modules.menu) stamp = stamp * 31 + option.stamp();
        stamp = stamp * 31 + (protocolReady ? dev.vibe.fabric.screen.ViaFabricProtocols.selectedName() : pendingProtocol).hashCode();
        if (hud != null) stamp = stamp * 31 + hud.stamp();
        for (Module module : modules.all) {
            stamp = stamp * 31 + module.name().hashCode();
            if (module.enabled() != null) stamp = stamp * 31 + (module.active() ? 1 : 0);
            InputConstants.Key key = safeModuleKey(module);
            stamp = stamp * 31 + (key == null ? 0 : key.hashCode());
            for (Option option : module.options()) if (option.persistent()) stamp = stamp * 31 + option.stamp();
        }
        ChatterEngine engine = chatter.get();
        if (engine != null && engine.available()) try {
            stamp = stamp * 31 + engine.snapshotProfile().hashCode();
        } catch (IOException unreadable) {
            // The save logs why the rules are missing.
        }
        return stamp * 31 + activeName.hashCode();
    }

    /** Saves current working state to session.json (and mirrors legacy client.properties for compatibility). */
    public void save(Modules modules) {
        if (beforePreview != null) return;
        saveSession(modules);
        try {
            writeProperties(modules, legacyPath);
        } catch (IOException error) {
            LOGGER.warn("Could not save legacy client.properties mirror", error);
        }
    }

    public synchronized boolean saveSession(Modules modules) {
        if (loading || modules == null || beforePreview != null) return false;
        long stamp = stamp(modules);
        JsonObject root = snapshot(modules, previousSession);
        root.addProperty("sessionVersion", 1);
        root.addProperty("profile", activeName);
        String json = root.toString();
        if (json.equals(lastSessionJson) && Files.isRegularFile(sessionFile)) {
            savedStamp = stamp;
            return true;
        }
        try {
            writeAtomic(sessionFile, json);
            previousSession = root;
            lastSessionJson = json;
            savedStamp = stamp;
            sessionReady = true;
            return true;
        } catch (IOException error) {
            LOGGER.warn("Could not save the Vibe Fabric session", error);
            return false;
        }
    }

    public List<String> profiles() throws IOException {
        Set<String> names = new LinkedHashSet<>();
        collectProfileNames(configsDir, ".json", names);
        collectProfileNames(legacyProfiles, ".properties", names);
        return names.stream().sorted(String.CASE_INSENSITIVE_ORDER).toList();
    }

    private static void collectProfileNames(Path directory, String suffix, Set<String> names) throws IOException {
        if (!Files.isDirectory(directory)) return;
        try (var files = Files.list(directory)) {
            files.filter(Files::isRegularFile)
                    .map(p -> p.getFileName().toString())
                    .filter(n -> n.toLowerCase(Locale.ROOT).endsWith(suffix))
                    .map(n -> n.substring(0, n.length() - suffix.length()))
                    .filter(ClientSettings::validName)
                    .forEach(names::add);
        }
    }

    public List<String> hudProfiles() throws IOException {
        Set<String> names = new LinkedHashSet<>();
        collectProfileNames(hudProfilesDir, ".json", names);
        return names.stream().sorted(String.CASE_INSENSITIVE_ORDER).toList();
    }

    /** While another HUD is previewed, this saves the one the player still uses. */
    public void saveHudProfile(Modules modules, String name) throws IOException {
        if (hud == null) throw new IOException("HUD is unavailable");
        writeAtomic(hudProfilePath(name), PRETTY.toJson(beforePreview != null ? beforePreview : hudProfile(modules)));
    }

    private JsonObject hudProfile(Modules modules) {
        var root = new JsonObject();
        root.addProperty("hudProfileVersion", 1);
        root.add("hud", hud.toJson());
        root.addProperty("hudEnabled", modules.client.hud.active());
        var appearance = new JsonObject();
        for (Option option : modules.client.hud.options()) appearance.add(option.label(), writeOption(option));
        root.add("hudOptions", appearance);
        root.add("hiddenArrayModules", writeOption(modules.hiddenArray));
        var music = new JsonObject();
        for (Option option : hud.musicOverlayOptions()) music.add(option.label(), writeOption(option));
        root.add("musicOverlay", music);
        return root;
    }

    public void loadHudProfile(Modules modules, String name) throws IOException {
        applyHudProfile(modules, readHudProfile(name));
        saveSession(modules);
    }

    public JsonObject readHudProfile(String name) throws IOException { return readObject(hudProfilePath(name)); }

    /** Shows a HUD without saving it. Every preview starts from the player's own HUD, so nothing of the previous one stays. */
    public synchronized void previewHud(Modules modules, JsonObject profile) throws IOException {
        if (beforePreview == null) beforePreview = hudProfile(modules);
        applyHudProfile(modules, beforePreview);
        applyHudProfile(modules, profile);
    }

    /** Shows a HUD only while the action runs. Neither the current HUD nor a running preview changes. */
    public synchronized void withHud(Modules modules, JsonObject profile, Runnable action) throws IOException {
        JsonObject current = hudProfile(modules);
        try {
            applyHudProfile(modules, beforePreview == null ? current : beforePreview);
            applyHudProfile(modules, profile);
            action.run();
        } finally { applyHudProfile(modules, current); }
    }

    public synchronized void endHudPreview(Modules modules, boolean keep) {
        if (beforePreview == null) return;
        try {
            if (!keep) applyHudProfile(modules, beforePreview);
        } catch (IOException error) {
            LOGGER.warn("Could not restore the HUD", error);
        }
        beforePreview = null;
        save(modules);
    }

    private void applyHudProfile(Modules modules, JsonObject root) throws IOException {
        if (hud == null || !(root.get("hud") instanceof JsonObject layout) || layout.isEmpty())
            throw new IOException("HUD profile is missing or invalid");
        boolean wasLoading = loading;
        loading = true;
        try {
            hud.fromJson(layout);
            if (root.get("hudOptions") instanceof JsonObject appearance)
                for (Option option : modules.client.hud.options()) readOption(option, appearance.get(option.label()));
            if (root.get("musicOverlay") instanceof JsonObject music)
                for (Option option : hud.musicOverlayOptions()) readOption(option, music.get(option.label()));
            readOption(modules.hiddenArray, root.get("hiddenArrayModules"));
            readOption(modules.client.hud.enabled(), root.get("hudEnabled"));
        } finally {
            loading = wasLoading;
        }
    }

    public void deleteHudProfile(String name) throws IOException {
        Files.delete(hudProfilePath(name));
    }

    public boolean renameHudProfile(String from, String to) throws IOException {
        Path source = hudProfilePath(from), destination = hudProfilePath(to);
        if (source.equals(destination) || !Files.isRegularFile(source) || Files.exists(destination)) return false;
        Files.move(source, destination);
        return true;
    }

    private Path hudProfilePath(String name) throws IOException {
        String safe = requireValidName(name);
        if (DEVICE.matcher(safe.split("\\.", 2)[0]).matches()) throw new IllegalArgumentException("Use a different profile name.");
        if (Files.isDirectory(hudProfilesDir)) {
            try (var files = Files.list(hudProfilesDir)) {
                var match = files.filter(Files::isRegularFile)
                        .filter(p -> p.getFileName().toString().equalsIgnoreCase(safe + ".json")).findFirst();
                if (match.isPresent()) return match.get();
            }
        }
        return hudProfilesDir.resolve(safe + ".json");
    }

    public record ProfileInfo(String creator, String authors, String created, String saved) {}

    public ProfileInfo profileInfo(String name) {
        JsonObject root = readObject(jsonProfilePath(requireValidName(name)));
        var authors = new java.util.ArrayList<String>();
        if (root.has("authors") && root.get("authors").isJsonArray()) {
            for (JsonElement value : root.getAsJsonArray("authors")) {
                if (value.isJsonPrimitive()) authors.add(value.getAsString());
            }
        }
        return new ProfileInfo(getString(root, "creator", "Unknown"),
                authors.isEmpty() ? "Unknown" : String.join(", ", authors),
                getString(root, "createdAt", "Unknown"), getString(root, "savedAt", "Unknown"));
    }

    public void saveProfile(Modules modules, String name) throws IOException {
        String safe = requireValidName(name);
        Path output = jsonProfilePath(safe);
        JsonObject previous = readObject(output);
        JsonObject root = snapshot(modules, Files.isRegularFile(output) ? previous : previousSession);
        root.addProperty("profile", safe);
        String now = formatDate(System.currentTimeMillis());
        String account = accountName(), author = authorName(clientName(), account);
        String creator = getString(previous, "creator", author);
        root.addProperty("creator", creator.equalsIgnoreCase(account) ? author : creator);
        root.addProperty("createdAt", getString(previous, "createdAt", now));
        root.addProperty("savedAt", now);
        root.add("authors", authors(previous.get("authors"), author, account));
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
        return loadOnlineWithReport(modules, name, root, withKeybinds, withVisuals).loaded();
    }

    public record OnlineLoadResult(boolean loaded, List<String> skippedModules) { }

    public OnlineLoadResult loadOnlineWithReport(Modules modules, String name, JsonObject root, boolean withKeybinds, boolean withVisuals) {
        var skipped = new LinkedHashSet<String>();
        if (!OnlineConfigService.isProfile(root) || !applyJson(root, modules, withKeybinds, withVisuals, false, skipped)) {
            return new OnlineLoadResult(false, List.of());
        }
        activeName = "online/" + name;
        hud.profile(activeName);
        saveSession(modules);
        return new OnlineLoadResult(true, List.copyOf(skipped));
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

    public void startProtocolProfiles() {
        protocolReady = true;
        if (!pendingProtocol.isEmpty()) {
            dev.vibe.fabric.screen.ViaFabricProtocols.restore(pendingProtocol, false);
            pendingProtocol = "";
        }
    }

    public JsonObject snapshot(Modules modules, JsonObject previous) {
        previous = moveCounterStrike(moveInspectKey(previous));
        JsonObject root = previous == null ? new JsonObject() : previous.deepCopy();
        root.remove("sessionVersion");
        root.remove("profile");
        root.addProperty("format", FORMAT_VERSION);
        JsonObject menu = root.has("menu") && root.get("menu").isJsonObject() ? root.getAsJsonObject("menu") : new JsonObject();
        for (Option option : modules.menu) menu.add(option.label(), writeOption(option));
        root.add("menu", menu);
        String protocol = protocolReady ? dev.vibe.fabric.screen.ViaFabricProtocols.selectedName() : pendingProtocol;
        if (!protocol.isEmpty()) root.addProperty("viaFabricPlusProtocol", protocol);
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
            data.add("settingKeys", SettingKeys.save(module, data.get("settingKeys")));
            for (Option option : module.options()) {
                if (!option.persistent()) continue;
                JsonElement value = writeOption(option);
                if (espModule(modules, module) != null && option.multi() && settings.get(option.label()) instanceof JsonArray oldModes
                        && value instanceof JsonArray savedModes) {
                    for (JsonElement entry : oldModes)
                        if (entry.isJsonPrimitive() && !option.choices().contains(entry.getAsString())) savedModes.add(entry.deepCopy());
                }
                settings.add(option.label(), value);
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
        return applyJson(root, modules, withKeybinds, withVisuals, local, null);
    }

    private boolean applyJson(JsonObject root, Modules modules, boolean withKeybinds, boolean withVisuals, boolean local,
                              Set<String> skippedModules) {
        if (root == null || modules == null) return false;
        loading = true;
        try {
            root = moveCounterStrike(moveInspectKey(root));
            if (withVisuals && root.has("menu") && root.get("menu").isJsonObject()) {
                JsonObject menu = root.getAsJsonObject("menu");
                for (Option option : modules.menu) {
                    if (menu.has(option.label())) readOption(option, menu.get(option.label()));
                }
            }
            if (withVisuals && hud != null && root.has("hud") && root.get("hud").isJsonObject()) {
                hud.fromJson(root.getAsJsonObject("hud"));
            }
            boolean modernMusic = false;
            if (root.has("modules") && root.get("modules").isJsonArray()) {
                for (JsonElement element : root.getAsJsonArray("modules")) {
                    if (!element.isJsonObject()) continue;
                    JsonObject data = element.getAsJsonObject();
                    String savedId = getString(data, "id", "");
                    Module module = findModule(modules, savedId);
                    if (module == null) continue;
                    boolean skipVisuals = !withVisuals && isVisualModule(modules, module);
                    if (skippedModules != null && !skipVisuals && data.get("settings") instanceof JsonObject settings
                            && hasUnavailableMode(module, settings)) {
                        skippedModules.add(module.name());
                        continue;
                    }
                    if (withKeybinds) applyKeybind(module, data);
                    if (skipVisuals) continue;
                    if (local && module == modules.client.chatter) restoreChatterRules(data);
                    if (data.has("settings") && data.get("settings").isJsonObject()) {
                        JsonObject settings = data.getAsJsonObject("settings");
                        if (module == modules.client.music) modernMusic = settings.has("HUD Width");
                        if (module == modules.client.hud && hud != null) {
                            hud.applyLegacySettings(root.get("hud"), settings);
                        }
                        if (module == modules.visuals.ambience && !settings.has("Effects") && settings.has("Time ticks")) {
                            settings = adaptOldAmbience(settings);
                        }
                        settings = adapt(modules, module, settings);
                        var esp = espModule(modules, module);
                        if (esp != null && !settings.has(esp.modes.label()))
                            settings = adaptEsp(settings, esp);
                        for (Option option : module.options()) {
                            JsonElement saved = settings.get(option.label());
                            if (module == modules.world.scaffoldAndBlockIn.scaffold && option.label().equals("Rotations")
                                    && saved instanceof JsonPrimitive rotation && rotation.isString()) {
                                // Names accepted by 1.8.9's ScaffoldConfigMigration.
                                saved = switch (rotation.getAsString().toLowerCase(Locale.ROOT)) {
                                    case "intave" -> new JsonPrimitive("Normal");
                                    case "polar", "god bridge" -> new JsonPrimitive("GodBridge");
                                    default -> saved;
                                };
                            }
                            if (saved == null && option == modules.combat.killAura.reach && settings.has("Reach")) {
                                migrateAuraReach(option, settings.get("Reach"));
                                continue;
                            }
                            if (saved == null && option == modules.chests.chest.distance) saved = settings.get("Range");
                            if (saved == null && option.multi() && "Modes".equals(option.label())) {
                                saved = settings.get("Mode");
                            }
                            if (saved == null && module == modules.visuals.chunkAnimation) {
                                saved = settings.get(switch (option.label()) {
                                    case "Animation" -> "Mode";
                                    case "Duration (ms)" -> "Duration ms";
                                    case "Distance" -> "Rise height";
                                    default -> option.label();
                                });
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
            if (local && withVisuals && !modernMusic && root.get("hud") instanceof JsonObject layout
                    && layout.get("hud.music") instanceof JsonObject card && card.get("options") instanceof JsonObject options) {
                importMusicCard(modules, options, card.get("shown"));
            }
            String protocol = getString(root, "viaFabricPlusProtocol", "");
            if (local && !protocol.isEmpty()) {
                if (protocolReady) dev.vibe.fabric.screen.ViaFabricProtocols.restore(protocol, true);
                else pendingProtocol = protocol;
            }
            return true;
        } finally {
            loading = false;
        }
    }

    private static boolean hasUnavailableMode(Module module, JsonObject settings) {
        if (!(settings.get("Mode") instanceof JsonPrimitive saved) || !saved.isString()) return false;
        for (Option option : module.options()) {
            if (option.label().equals("Mode") && !option.multi() && !option.choices().isEmpty()
                    && !FabricSettingCommands.isToggle(option)) {
                return option.choices().stream().noneMatch(saved.getAsString()::equalsIgnoreCase);
            }
        }
        return false;
    }

    // Early Fabric builds drove playback exclusively from the card, independent of the module.
    private static void importMusicCard(Modules modules, JsonObject card, JsonElement shown) {
        if (!card.has("Source")) return;
        var music = modules.client.music;
        String source = getString(card, "Source", "System media");
        boolean radio = List.of("Groove Salad", "Drone Zone", "Secret Agent").contains(source);
        for (Option option : music.options()) {
            switch (option.label()) {
                case "Media HUD" -> option.set("On");
                case "Radio" -> option.set(radio ? "On" : "Off");
                case "Radio Station" -> { if (radio) option.set(source); }
                case "System Media" -> option.set("On");
                case "Volume Display" -> readOption(option, card.get("Audio spectrum"));
                case "Cover Art" -> readOption(option, card.get("Cover art"));
                case "Track Progress" -> readOption(option, card.get("Track progress"));
                case "Hide When Idle" -> readOption(option, card.get("Hide when idle"));
                case "Radio Volume" -> readOption(option, card.get("Radio volume"));
                case "Radio Reconnect" -> readOption(option, card.get("Radio reconnect"));
            }
        }
        readOption(music.enabled(), shown);
    }

    private static boolean isVisualModule(Modules modules, Module module) {
        return "Visual".equalsIgnoreCase(module.category())
                || module == modules.clickGui
                || module == modules.client.hud;
    }

    private static Modules.Esp espModule(Modules modules, Module module) {
        if (module == modules.players.module) return modules.players;
        if (module == modules.chests.module) return modules.chests;
        if (module == modules.items.module) return modules.items;
        return null;
    }

    private static JsonObject adaptEsp(JsonObject old, Modules.Esp esp) {
        if (!old.has("Overlays") && Modules.Esp.SHADER_MODES.stream().noneMatch(old::has)) return old;
        var adapted = old.deepCopy();
        var modes = new JsonArray();
        var overlays = old.get("Overlays");
        if (overlays instanceof JsonArray entries) {
            for (var entry : entries) if (entry.isJsonPrimitive()) modes.add(entry.getAsString());
        } else if (overlays instanceof JsonPrimitive value) {
            for (String entry : value.getAsString().split(",")) modes.add(entry);
        } else if (Modules.Esp.SHADER_MODES.stream().noneMatch(mode -> getString(old, mode, "").matches("(?i)on|true"))) {
            modes.add("3D");
        }
        for (String mode : Modules.Esp.SHADER_MODES) {
            if (getString(old, mode, "").matches("(?i)on|true")) modes.add(mode);
        }
        adapted.add(esp.modes.label(), modes);
        return adapted;
    }

    private static JsonObject adapt(Modules modules, Module module, JsonObject settings) {
        settings = adaptVisuals(modules.visuals, module, settings);
        // Until two companions could follow at once, Model held one name and the shirt was blank by default.
        if (module == modules.girlfriend.module && settings.get("Model") instanceof JsonPrimitive) {
            settings = settings.deepCopy();
            for (String text : List.of("Front Text", "Back Text")) if (getString(settings, text, "").isEmpty()) settings.remove(text);
            if (!settings.has("Front Text") && !settings.has("Back Text")) settings.remove("Text Font");
        }
        for (var migration : modules.migrations) if (migration.module() == module) settings = migration.change().apply(settings);
        return settings;
    }

    // Session saves retain unknown keys. Check for the new fields first so old values
    // left in a profile cannot overwrite later edits to the Legacy controls.
    private static JsonObject adaptVisuals(VisualModules visuals, Module module, JsonObject old) {
        if (module == visuals.blockDebris && old.has("Count") && !old.has("Particle Count")) {
            var settings = old.deepCopy();
            settings.add("Particle Count", old.get("Count"));
            return settings;
        }
        if (module == visuals.animations) {
            var settings = old.deepCopy();
            if (old.has("Blocking style") && !old.has("Blocking Style")) {
                settings.add("Blocking Style", old.get("Blocking style"));
                if (!old.has("Items")) {
                    for (String axis : List.of("X", "Y", "Z"))
                        settings.addProperty(axis + " Offset", getInt(old, axis + " offset", 0) / 100.0);
                }
            }
            boolean legacyStyle = settings.has("Blocking Style") && visuals.animation.itemStyles.values().stream()
                    .noneMatch(style -> settings.has(style.getRawName()));
            if (legacyStyle) {
                for (var style : visuals.animation.itemStyles.values())
                    settings.addProperty(style.getRawName(), getString(settings, "Blocking Style", "Vanilla"));
                JsonElement items = settings.get("Items");
                var categories = new java.util.LinkedHashSet<String>();
                if (items instanceof JsonArray array) {
                    for (JsonElement value : array) if (value.isJsonPrimitive()) categories.add(value.getAsString());
                } else if (items instanceof JsonPrimitive primitive) categories.addAll(List.of(primitive.getAsString().split(",")));
                if (categories.contains("Other")) {
                    categories.addAll(List.of("Crossbow", "Shield", "Trident", "Tools", "Blocks"));
                    var expanded = new JsonArray();
                    categories.forEach(expanded::add);
                    settings.add("Items", expanded);
                }
            }
            return settings;
        }
        if (module == visuals.path && old.has("Range") && !old.has("Max Range")) {
            var settings = old.deepCopy();
            settings.add("Max Range", old.get("Range"));
            settings.addProperty("Through Walls", enabled(old, "Through walls", false));
            settings.addProperty("Show Partial Path", enabled(old, "Show partial path", true));
            settings.addProperty("Gradient", "Fade".equals(getString(old, "Color mode", "")));
            settings.addProperty("Line Width", getInt(old, "Line width", 2));
            settings.addProperty("Color", VisualModules.tint(getString(old, "Color", "Mint")));
            return settings;
        }
        if (module == visuals.freecam && !old.has("Flight Mode") && (old.has("Camera path") || old.has("Speed"))) {
            var settings = old.deepCopy();
            settings.addProperty("Collisions", enabled(old, "Camera collision", false));
            settings.addProperty("Drone Trail", enabled(old, "Drone trail", false));
            settings.addProperty("Color", VisualModules.tint(getString(old, "Color", "Cyan")));
            String path = getString(old, "Camera path", "");
            if (!path.isBlank()) {
                settings.addProperty("Camera Rig", true);
                settings.addProperty("Rig Poses", dev.vibe.fabric.render.CameraRoute.convert(path, getInt(old, "Seconds per pose", 3)));
            }
            return settings;
        }
        if (module == visuals.targetEsp && old.has("Marker") && !old.has("Modes")) {
            var settings = old.deepCopy();
            String mode = "Diablo".equals(getString(old, "Marker", "")) ? "Diablo" : "Circle";
            settings.addProperty("Modes", mode);
            if (old.has("Color")) settings.addProperty(mode + " Color 1", VisualModules.tint(getString(old, "Color", "Rose")));
            if (old.has("Line width")) settings.add("Line Width", old.get("Line width"));
            return settings;
        }
        if (module == visuals.hitmarker && old.has("2D crosshair") && !old.has("Modes")) {
            var settings = old.deepCopy();
            var modes = new JsonArray();
            if (enabled(old, "2D crosshair", true)) modes.add("2D (Crosshair)");
            if (enabled(old, "3D world", false)) modes.add("3D (World)");
            if (enabled(old, "Torus", false)) modes.add("Torus");
            if (enabled(old, "Hologram", false)) modes.add("Hologram");
            if (enabled(old, "Comic", false)) modes.add("Comic");
            if (enabled(old, "Particles", false)) modes.add("Particle");
            if (enabled(old, "Sounds", false)) modes.add("Sounds");
            settings.add("Modes", modes);
            settings.addProperty("Color", VisualModules.tint(getString(old, "Color", "White")));
            settings.addProperty("Duration", getInt(old, "Duration ms", 240));
            settings.addProperty("2D Size", getInt(old, "Size", 6));
            settings.addProperty("Sound Volume", getInt(old, "Volume", 45));
            return settings;
        }
        if (module == visuals.crosshair && old.has("Shape") && !old.has("Style")) {
            var settings = old.deepCopy();
            String shape = getString(old, "Shape", "Cross");
            boolean dynamic = enabled(old, "Movement gap", true);
            settings.addProperty("Style", switch (shape) {
                case "Dot", "Circle" -> shape;
                default -> dynamic ? "Dynamic" : "Cross";
            });
            settings.addProperty("Arm Length", getInt(old, "Length", 5));
            settings.addProperty("Circle Radius", getInt(old, "Length", 5));
            settings.addProperty("Movement Gap", dynamic);
            settings.addProperty("Break Circle", enabled(old, "Break circle", true));
            settings.addProperty("Color", VisualModules.tint(getString(old, "Color", "White")));
            return settings;
        }
        if (module == visuals.blockOverlay.module && old.has("Style") && !old.has("Outline Mode")) {
            var settings = old.deepCopy();
            String shape = getString(old, "Style", "Outline");
            String mode = getString(old, "Color mode", "Static");
            int color = VisualModules.tint(getString(old, "Color", "Cyan"));
            int alpha = Math.round(Math.clamp(getInt(old, "Fill opacity", 23), 0, 100) * 255f / 100) << 24;
            settings.addProperty("Outline", !shape.equals("Fill"));
            settings.addProperty("Fill", !shape.equals("Outline"));
            settings.addProperty("Outline Mode", mode);
            settings.addProperty("Fill Mode", mode);
            settings.addProperty("Outline Primary Color", color);
            settings.addProperty("Outline Secondary Color", 0xffb49aff);
            settings.addProperty("Fill Primary Color", alpha | color & 0xffffff);
            settings.addProperty("Fill Secondary Color", alpha | 0xb49aff);
            settings.addProperty("Through Walls", enabled(old, "Through walls", false));
            settings.addProperty("Outline Width", getInt(old, "Line width", 2));
            return settings;
        }
        if (module == visuals.cosmetics && !old.has("Cosmetics") && (old.has("China Hat") || old.has("Trail"))) {
            var settings = old.deepCopy();
            var effects = new JsonArray();
            if (enabled(old, "China Hat", true)) effects.add("China Hat");
            if (enabled(old, "Trail", false)) effects.add("Trail");
            if (enabled(old, "Jump circle", false)) effects.add("Jump Circle");
            if (enabled(old, "Target circle", false)) effects.add("Killaura Circle");
            if (enabled(old, "Footprints", false)) effects.add("Footprints");
            if (enabled(old, "Landing dust", false)) effects.add("Landing Dust");
            settings.add("Cosmetics", effects);
            settings.addProperty("Hat Follow Head Pitch", enabled(old, "Follow head pitch", true));
            settings.addProperty("Primary Color", VisualModules.tint(getString(old, "Color", "Rose")));
            return settings;
        }
        if (module == visuals.cute && !old.has("Color Preset") && (old.has("Heart trail") || old.has("Bed burst"))) {
            var settings = old.deepCopy();
            settings.addProperty("Hearts", enabled(old, "Heart trail", true));
            settings.addProperty("Bed Burst", enabled(old, "Bed burst", true));
            String color = getString(old, "Color", "Love");
            settings.addProperty("Color Preset", color.equals("Love") ? "Love" : "Custom");
            if (!color.equals("Love")) {
                settings.addProperty("Primary Color", VisualModules.tint(color));
                settings.addProperty("Secondary Color", VisualModules.tint(color));
            }
            return settings;
        }
        return old;
    }

    private static boolean enabled(JsonObject settings, String label, boolean fallback) {
        String value = getString(settings, label, Boolean.toString(fallback));
        return "On".equalsIgnoreCase(value) || Boolean.parseBoolean(value);
    }

    private static void migrateVisualProperties(Modules modules, Module module, Properties data, String... names) {
        String prefix = module.key() + ".";
        var old = new JsonObject();
        for (String name : names) {
            String value = data.getProperty(prefix + Modules.key(name));
            if (value != null) old.addProperty(name, value);
        }
        var migrated = adapt(modules, module, old);
        if (migrated == old) return;
        for (Option option : module.options()) {
            if (!migrated.has(option.label())) continue;
            readOption(option, migrated.get(option.label()));
            data.setProperty(prefix + Modules.key(option.label()), option.stored());
        }
    }

    private static JsonObject adaptOldAmbience(JsonObject old) {
        JsonObject settings = old.deepCopy();
        JsonArray effects = new JsonArray();
        for (String name : List.of("Time", "Weather", "Fog", "Fireflies", "Custom Moon", "Custom Sun", "Shooting Stars", "Polar Lights", "Shine")) {
            String former = old.keySet().stream().filter(key -> key.equalsIgnoreCase(name)).findFirst().orElse("");
            String value = getString(old, former, "");
            if (value.equalsIgnoreCase("On") || value.equalsIgnoreCase("true")) effects.add(name);
        }
        settings.add("Effects", effects);
        settings.addProperty("Time", Math.round(getInt(old, "Time ticks", 6000) / 1000f));
        String weather = getString(old, "Weather mode", "Clear");
        settings.addProperty("Weather Mode", weather.equals("Clear") ? "Sun" : weather);
        settings.addProperty("Weather Strength", .8);
        settings.addProperty("Firefly Count", getInt(old, "Firefly count", 16));
        settings.addProperty("End Distance", getInt(old, "Fog distance", 45));
        settings.addProperty("Start Distance", Math.round(getInt(old, "Fog distance", 45) * .36f));
        String palette = getString(old, "Fog color mode", "Love");
        settings.addProperty("Color Mode", palette.equals("Love") ? "Love" : "Custom");
        settings.addProperty("Color Opacity", getInt(old, "Fog tint", 55));
        int first = dev.vibe.fabric.module.VisualModules.tint(getString(old, "Fog color", "Cyan"));
        int second = palette.equals("Static") ? first : dev.vibe.fabric.module.VisualModules.tint(getString(old, "Fog fade color", "Violet"));
        settings.addProperty("Primary Color", first);
        settings.addProperty("Secondary Color", second);
        for (String body : List.of("Sun", "Moon")) {
            settings.addProperty(body + " Color",
                    dev.vibe.fabric.module.VisualModules.tint(getString(old, body + " color", body.equals("Sun") ? "Amber" : "Cyan")));
            settings.addProperty(body + " Size", getInt(old, body + " size", body.equals("Sun") ? 115 : 130) / 100.0);
        }
        return settings;
    }

    private static Module findModule(Modules modules, String savedId) {
        if (savedId == null || savedId.isBlank()) return null;
        String id = compact(savedId);
        if ("bhop".equals(id)) id = "speed";
        else if ("baveragenotification".equals(id)) id = "beveragenotification";
        else if ("autocrafter".equals(id)) id = "crafter";
        else if ("basicteleport".equals(id)) id = "teleport";
        for (Module module : modules.all) {
            if (module.matchesIdentity(id)) return module;
        }
        return null;
    }

    private static JsonElement writeOption(Option option) {
        if (option.json()) return com.google.gson.JsonParser.parseString(option.value());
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
        return new JsonPrimitive(option.stored());
    }

    static void migrateAuraReach(Option option, JsonElement old) {
        if (old == null || old.isJsonNull()) return;
        var absolute = Option.range("Reach", 3, 3, 3, 6.5, .05);
        if (old.isJsonPrimitive()) {
            String value = old.getAsString();
            absolute.set(value.contains(";") ? value : value + ";" + value);
        } else readOption(absolute, old);
        option.set((absolute.lower() - 3) + ";" + (absolute.upper() - 3));
    }

    public static void readOption(Option option, JsonElement element) {
        if (element == null || element.isJsonNull()) return;
        try {
            if (option.json() && element.isJsonObject()) option.set(element.toString());
            else if (option.ranged() && element.isJsonObject()) {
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

    /** Inspecting was a module of its own until 27 December 2026. Its key now belongs to a setting of Animations. */
    static JsonObject moveInspectKey(JsonObject root) {
        if (root == null || !(root.get("modules") instanceof JsonArray saved)) return root;
        JsonObject inspect = null;
        for (var element : saved) if (element instanceof JsonObject data && "knifeinspect".equals(getString(data, "id", ""))) inspect = data;
        if (inspect == null) return root;
        var moved = root.deepCopy();
        var entries = moved.getAsJsonArray("modules");
        entries.remove(inspect);
        String key = getString(inspect, "keyName", "");
        for (var element : entries) if (!key.isEmpty() && element instanceof JsonObject data
                && "animations".equals(getString(data, "id", "")) && !data.has("settingKeys")) {
            var entry = new JsonObject();
            entry.addProperty("setting", "Inspect Key");
            entry.addProperty("key", key);
            var keys = new JsonArray();
            keys.add(entry);
            data.add("settingKeys", keys);
        }
        return moved;
    }

    /**
     * Until 30 December 2026 the CounterStrike weapons were a style of Animations. They belong to CustomModelRenderer now.
     * A CustomModelRenderer in use without them keeps its own sword models.
     */
    static JsonObject moveCounterStrike(JsonObject root) {
        if (root == null || !(root.get("modules") instanceof JsonArray)) return root;
        var moved = root.deepCopy();
        var entries = moved.getAsJsonArray("modules");
        JsonObject animations = null, models = null;
        for (var element : entries) if (element instanceof JsonObject data) {
            String id = getString(data, "id", "");
            if ("animations".equalsIgnoreCase(id)) animations = data;
            else if ("custommodelrenderer".equalsIgnoreCase(id)) models = data;
        }
        boolean shown = models != null && isOn(models.get("enabled"));
        var old = animations != null && animations.get("settings") instanceof JsonObject data ? data : new JsonObject();
        boolean knife = old.get("Swords Animation") instanceof JsonPrimitive swords && "CounterStrike".equalsIgnoreCase(swords.getAsString());
        boolean gun = old.get("Bow Animation") instanceof JsonPrimitive bow && "CounterStrike".equalsIgnoreCase(bow.getAsString());
        if (!knife && !gun) {
            if (!shown || !(models.get("settings") instanceof JsonObject own) || own.has("Weapon Skins")) return root;
            own.addProperty("Weapon Skins", "Custom");
            return moved;
        }
        if (models == null) {
            models = new JsonObject();
            models.addProperty("id", "custommodelrenderer");
            entries.add(models);
        }
        if (!(models.get("settings") instanceof JsonObject)) models.add("settings", new JsonObject());
        var settings = models.getAsJsonObject("settings");
        for (var item : List.of("Swords", "Bow")) if (item.equals("Swords") ? knife : gun) old.addProperty(item + " Animation", "Vanilla");
        String items = old.has("Items") ? old.get("Items").toString() : "Swords";
        boolean knives = knife && items.contains("Swords"), guns = gun && items.contains("Bow");
        if (!settings.has("Weapon Skins")) {
            // The skin of the first builds counted for all knives.
            if (old.has("Knife Skin")) for (var name : List.of("Butterfly", "Karambit", "M9 Bayonet", "Flip Knife", "Huntsman", "Talon", "Skeleton"))
                if (!old.has(name + " Skin")) old.add(name + " Skin", old.get("Knife Skin"));
            for (var label : List.copyOf(old.keySet()))
                if (label.endsWith(" Skin") || label.equals("Butterfly Inspect")) settings.add(label, old.remove(label));
            JsonElement blade = old.remove("Knife"), pistol = old.remove("Bow Weapon");
            if (!knives) settings.addProperty("Knife", "Vanilla");
            else if (blade != null) settings.add("Knife", blade);
            settings.add("Bow Weapon", guns ? pistol != null ? pistol : new JsonPrimitive("Rifle") : new JsonPrimitive("Vanilla"));
            for (var pair : List.of("Animation Speed:Weapon Speed", "X Offset:Weapon X Offset", "Y Offset:Weapon Y Offset", "Z Offset:Weapon Z Offset")) {
                String[] names = pair.split(":");
                if (old.has(names[0])) settings.add(names[1], old.get(names[0]));
            }
            if (isOn(animations.get("enabled")) && (knives || guns)) {
                settings.addProperty("Weapon Skins", "Slots");
                var modes = settings.get("Modes") instanceof JsonArray list && shown ? list : new JsonArray();
                if (!modes.toString().contains("\"Swords\"")) modes.add("Swords");
                settings.add("Modes", modes);
                models.addProperty("enabled", true);
            } else settings.addProperty("Weapon Skins", shown ? "Custom" : "Slots");
        }
        if (animations.get("settingKeys") instanceof JsonArray keys) {
            var own = models.get("settingKeys") instanceof JsonArray list ? list : new JsonArray();
            for (var key : List.copyOf(keys.asList())) if (key instanceof JsonObject data && "Inspect Key".equals(getString(data, "setting", ""))) {
                keys.remove(key);
                if (!own.toString().contains("\"Inspect Key\"")) own.add(key);
            }
            if (!own.isEmpty()) models.add("settingKeys", own);
        }
        return moved;
    }

    private static boolean isOn(JsonElement value) {
        return value instanceof JsonPrimitive saved && (saved.isBoolean() ? saved.getAsBoolean() : saved.getAsString().matches("(?i)on|true"));
    }

    private void applyKeybind(Module module, JsonObject data) {
        try {
            String name = getString(data, "keyName", "");
            InputConstants.Key key = name.isEmpty() ? LegacyKeys.key(getInt(data, "key", Integer.MIN_VALUE))
                    : FabricCommands.parseKey(name);
            if (key != null) keybinds.set(module, key);
            SettingKeys.load(module, data.get("settingKeys"), FabricCommands::parseKey);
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
        if (!data.containsKey("killaura.reach_extend") && data.containsKey("killaura.reach"))
            migrateAuraReach(modules.combat.killAura.reach, new JsonPrimitive(data.getProperty("killaura.reach")));
        for (String key : List.of("color", "enabled")) {
            String former = data.getProperty("break_progress." + key);
            if (former != null) data.putIfAbsent("breakprogress." + key, former);
        }
        var visuals = modules.visuals;
        var animationProperties = new java.util.ArrayList<>(List.of("Blocking style", "Items", "X offset", "Y offset", "Z offset"));
        visuals.animation.itemStyles.values().forEach(style -> animationProperties.add(style.getRawName()));
        migrateVisualProperties(modules, visuals.animations, data, animationProperties.toArray(String[]::new));
        migrateVisualProperties(modules, visuals.blockDebris, data, "Count", "Particle Count");
        migrateVisualProperties(modules, visuals.path, data, "Range", "Max Range", "Through walls", "Show partial path", "Color mode", "Color", "Line width");
        migrateVisualProperties(modules, visuals.freecam, data, "Flight Mode", "Camera path", "Speed", "Camera collision",
                "Drone trail", "Color", "Seconds per pose");
        for (var migration : modules.migrations)
            migrateVisualProperties(modules, migration.module(), data, migration.oldLabels().toArray(String[]::new));
        migrateVisualProperties(modules, visuals.targetEsp, data, "Marker", "Modes", "Color", "Line width");
        migrateVisualProperties(modules, visuals.hitmarker, data, "Modes", "2D crosshair", "3D world", "Torus", "Hologram",
                "Comic", "Particles", "Sounds", "Sound", "Color", "Duration ms", "Size", "Volume");
        migrateVisualProperties(modules, visuals.crosshair, data, "Shape", "Style", "Color", "Length", "Movement gap", "Break circle");
        migrateVisualProperties(modules, visuals.blockOverlay.module, data, "Style", "Outline Mode", "Color",
                "Color mode", "Line width", "Fill opacity", "Through walls");
        migrateVisualProperties(modules, visuals.cosmetics, data, "Cosmetics", "China Hat", "Trail", "Jump circle",
                "Landing dust", "Footprints", "Target circle", "Follow head pitch", "Color");
        migrateVisualProperties(modules, visuals.cute, data, "Color Preset", "Heart trail", "Bed burst", "Color");
        if (!data.containsKey("ambience.effects") && data.containsKey("ambience.time_ticks")) {
            JsonObject old = new JsonObject();
            for (String label : List.of("Time", "Time ticks", "Weather", "Weather mode", "Fog", "Fog color mode", "Fog color", "Fog fade color",
                    "Fog tint", "Fog distance", "Custom sun", "Sun color", "Sun size", "Custom moon", "Moon color", "Moon size", "Fireflies",
                    "Firefly count", "Shooting stars", "Polar lights", "Shine")) {
                String value = data.getProperty("ambience." + Modules.key(label));
                if (value != null) old.addProperty(label, value);
            }
            JsonObject migrated = adaptOldAmbience(old);
            for (Option option : modules.visuals.ambience.options()) {
                String key = "ambience." + Modules.key(option.label());
                if (!migrated.has(option.label())) continue;
                readOption(option, migrated.get(option.label()));
                data.setProperty(key, option.value());
            }
        }
        if (!data.containsKey("settings.units")) {
            convertPercent(data, "aspect_ratio.ratio_×_100", "aspect_ratio.custom_ratio");
            convertPercent(data, "saturation.saturation", "saturation.saturation");
            convertPercent(data, "motionblur.strength", "motionblur.strength");
        }
        for (String[] keys : List.of(new String[]{"mode", "animation"}, new String[]{"duration_ms", "duration_(ms)"},
                new String[]{"rise_height", "distance"})) {
            String former = data.getProperty("chunkanimation." + keys[0]);
            if (former != null) data.putIfAbsent("chunkanimation." + keys[1], former);
        }
        for (var esp : List.of(modules.players, modules.chests, modules.items)) {
            String prefix = esp.module.key() + ".";
            String newKey = prefix + Modules.key(esp.modes.label());
            if (data.containsKey(newKey)) continue;
            var old = new JsonObject();
            for (String label : java.util.stream.Stream.concat(java.util.stream.Stream.of("Overlays"), Modules.Esp.SHADER_MODES.stream()).toList()) {
                String value = data.getProperty(prefix + Modules.key(label));
                if (value != null) old.addProperty(label, value);
            }
            var migrated = adaptEsp(old, esp);
            if (migrated.has(esp.modes.label())) {
                readOption(esp.modes, migrated.get(esp.modes.label()));
                data.setProperty(newKey, esp.modes.value());
            }
        }
        loading = true;
        try {
            modules.visitSettings(setting -> setting.read(data));
            if (hud != null) hud.load(data);
            if (!data.containsKey("music.hud_width") && data.containsKey("hud.music.Source")) {
                JsonObject card = new JsonObject();
                for (String key : data.stringPropertyNames()) {
                    if (key.startsWith("hud.music.")) card.addProperty(key.substring("hud.music.".length()), data.getProperty(key));
                }
                importMusicCard(modules, card, card.get("shown"));
            }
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

    /** Adds the author once. Older versions saved the Minecraft name, so that entry becomes the Vibe name. */
    static JsonArray authors(JsonElement previous, String author, String account) {
        var result = new JsonArray();
        boolean listed = false;
        if (previous != null && previous.isJsonArray()) for (JsonElement value : previous.getAsJsonArray()) {
            boolean own = value.isJsonPrimitive() && (value.getAsString().equalsIgnoreCase(author)
                    || value.getAsString().equalsIgnoreCase(account));
            if (!own) result.add(value.deepCopy());
            else if (!listed) {
                result.add(new JsonPrimitive(author));
                listed = true;
            }
        }
        if (!listed) result.add(new JsonPrimitive(author));
        return result;
    }

    /** The Vibe username, or the Minecraft name until one has been chosen. */
    static String authorName(String client, String account) {
        if (!client.isEmpty()) return client;
        return account.isEmpty() ? "Unknown" : account;
    }

    private static String clientName() {
        return Minecraft.getInstance() == null || !VibeFabric.IDENTITY.isConfigured() ? "" : VibeFabric.IDENTITY.getGamertag();
    }

    private static String accountName() {
        Minecraft mc = Minecraft.getInstance();
        return mc == null || mc.getUser() == null || mc.getUser().getName() == null ? "" : mc.getUser().getName();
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
