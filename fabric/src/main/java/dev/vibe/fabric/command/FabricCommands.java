package dev.vibe.fabric.command;

import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.config.OnlineConfigService;
import dev.vibe.easter.HolidayTimeline;
import dev.vibe.fabric.FriendRoster;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.easter.FabricEasterEggs;
import dev.vibe.fabric.module.SettingKeys;
import dev.vibe.fabric.module.AreaMinerModule;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.render.FabricModels;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

/** Local dot-prefixed chat commands for Fabric 26.4. Never leaves the client as chat. */
public final class FabricCommands {
    private static final String REPOSITORY = "https://github.com/SkidderClub/Vibe";
    private static final List<String> ROOTS = List.of(
            ".toggle", ".t", ".bind", ".b", ".binds", ".config", ".c", ".onlineconfig",
            ".ign", ".waifu", ".friend", ".f", ".target", ".pos", ".pos1", ".pos2",
            ".vomit", ".clear", ".clearinv", ".clearinventory", ".notebot",
            ".models", ".model", ".build", ".area", ".extensions", ".source", ".help");
    private static final List<String> NOTEBOT_ACTIONS = List.of("play", "preview", "stop", "list", "openFolder");
    private static final Map<String, String> KEY_ALIASES = buildKeyAliases();

    private final FabricInventoryDropper dropper = new FabricInventoryDropper(FabricCommands::say);
    private final List<String> log = new ArrayList<>();
    private boolean openBuilder;

    public void tick(Minecraft client) {
        dropper.tick(client);
        if (openBuilder) {
            openBuilder = false;
            client.gui.setScreen(new dev.vibe.fabric.screen.BuildManagerScreen(null, VibeFabric.MODULES.builder));
        }
    }

    public boolean execute(String message) {
        if (message == null) return false;
        String trimmed = message.trim();
        if (!trimmed.startsWith(".")) return false;
        String[] parts = trimmed.split("\\s+");
        String command = parts[0].toLowerCase(Locale.ROOT);
        Minecraft client = Minecraft.getInstance();

        if (".vomit".equals(command) || ".clear".equals(command) || ".clearinv".equals(command) || ".clearinventory".equals(command)) {
            if (parts.length != 1) say("Usage: §b" + command + "§7 — drop all inventory items, including armor");
            else dropper.start(client);
        } else if (".pos".equals(command)) {
            walkPosition(client, parts);
        } else if (".pos1".equals(command) || ".pos2".equals(command)) {
            targetPosition(client, parts, ".pos1".equals(command) ? 1 : 2);
        } else if (".e".equals(command)) {
            String arg = trimmed.length() > 2 ? trimmed.substring(2).trim() : "";
            FabricEasterEggs.INSTANCE.command(client, arg);
        } else if (".toggle".equals(command) || ".t".equals(command)) {
            toggle(parts);
        } else if (".bind".equals(command) || ".b".equals(command)) {
            bind(parts);
        } else if (".binds".equals(command)) {
            binds();
        } else if (".config".equals(command) || ".c".equals(command)) {
            config(parts);
        } else if (".onlineconfig".equals(command)) {
            onlineConfig(client, parts);
        } else if (".ign".equals(command)) {
            copyIgn(client);
        } else if (".waifu".equals(command)) {
            if (parts.length > 1 && "openfolder".equalsIgnoreCase(parts[1])) {
                Path folder = VibeFabric.MODULES.waifu.folder();
                if (folder != null && VibeFabric.openFolder(folder)) say("Opened waifu folder.");
                else say("§cCould not open waifu folder.");
            } else {
                moduleSetting(VibeFabric.MODULES.waifu.module, parts, 1);
            }
        } else if (".friend".equals(command) || ".f".equals(command)) {
            friend(parts);
        } else if (".target".equals(command)) {
            target(parts);
        } else if (".notebot".equals(command)) {
            noteBot(trimmed.split("\\s+", 3), parts);
        } else if (".models".equals(command) || ".model".equals(command)) {
            models(parts);
        } else if (".build".equals(command)) {
            builder(client, parts, trimmed);
        } else if (".area".equals(command)) {
            area(client, parts);
        } else if (".extensions".equals(command)) {
            List<String> status = VibeFabric.extensionStatus();
            if (status.isEmpty()) say("No Vibe extensions loaded. Put extension JARs in vibe/extensions-jar and restart.");
            else for (String line : status) say(line);
        } else if (".source".equals(command)) {
            say("Vibe: GPLv3. Schizoid Fog, Torus and media HUD: AGPLv3. Open Licenses & credits in the main or pause menu.");
            say("Matching source archive is supplied beside this build by its distributor.");
            sendComponent(prefix().append(
                    Component.literal("Vibe source repository (local builds may differ)")
                            .setStyle(Style.EMPTY.withUnderlined(true)
                                    .withClickEvent(new ClickEvent.OpenUrl(URI.create(REPOSITORY))))));
        } else if (".help".equals(command)) {
            help();
        } else {
            Module module = findModule(command.substring(1));
            if (module == null) say("Unknown command or module. Use §b.help§7 for available commands.");
            else moduleSetting(module, parts, 1);
        }
        return true;
    }

    public List<String> suggestions(String input) {
        if (input == null || !input.startsWith(".")) return List.of();
        String[] parts = input.split("\\s+", -1);
        List<String> results = new ArrayList<>();
        if (parts.length <= 1) {
            String needle = input.toLowerCase(Locale.ROOT);
            for (String root : ROOTS) {
                if (root.startsWith(needle)) results.add(root);
            }
            for (Module module : VibeFabric.MODULES.all) {
                String suggestion = "." + compact(module.name());
                if (suggestion.startsWith(needle) && !results.contains(suggestion)) results.add(suggestion);
                for (String alias : module.aliases()) {
                    String alternative = "." + compact(alias);
                    if (alternative.startsWith(needle) && !results.contains(alternative)) results.add(alternative);
                }
            }
            return results;
        }
        String root = parts[0].toLowerCase(Locale.ROOT);
        String needle = parts[parts.length - 1].toLowerCase(Locale.ROOT);
        if (".build".equals(root)) {
            if (parts.length == 2) addTokens(results, input, List.of("manager", "pos", "rotate", "start", "stop", "load", "save", "status"), needle);
            else if (parts.length == 3 && parts[1].equalsIgnoreCase("rotate"))
                addTokens(results, input, List.of("right", "left", "180", "flip", "mirrorx", "mirrory", "mirrorz"), needle);
            return results;
        }
        if (".area".equals(root)) {
            if (parts.length == 2) addTokens(results, input, List.of("pos1", "pos2", "clear"), needle);
            return results;
        }
        if (".pos".equals(root) || ".pos1".equals(root) || ".pos2".equals(root)) {
            Minecraft client = Minecraft.getInstance();
            if (client.player != null && parts.length <= 4) {
                BlockPos pos = client.player.blockPosition();
                int[] coords = { pos.getX(), pos.getY(), pos.getZ() };
                String value = Integer.toString(coords[parts.length - 2]);
                if (value.startsWith(needle)) results.add(replaceLastToken(input, value));
            }
        } else if (".e".equals(root)) {
            for (String event : HolidayTimeline.TEST_NAMES) {
                if (event.regionMatches(true, 0, needle, 0, needle.length())) results.add(".e " + event);
            }
        } else if (".toggle".equals(root) || ".t".equals(root)) {
            String payload = compact(input.substring(root.length()).trim());
            for (Module module : VibeFabric.MODULES.all) {
                if (module.enabled() == null) continue;
                String id = compact(module.name());
                if (payload.isEmpty() || id.startsWith(payload)) results.add(root + " " + id);
                for (String alias : module.aliases()) {
                    String alternative = compact(alias);
                    if (!payload.isEmpty() && alternative.startsWith(payload)) results.add(root + " " + alternative);
                }
            }
        } else if (".bind".equals(root) || ".b".equals(root)) {
            String payload = input.substring(root.length()).trim();
            int separator = payload.lastIndexOf(' ');
            String moduleText = separator < 0 ? payload : payload.substring(0, separator).trim();
            String keyNeedle = separator < 0 ? "" : payload.substring(separator + 1).toLowerCase(Locale.ROOT);
            Module exact = findModule(moduleText);
            if (exact != null && separator >= 0) {
                if ("none".startsWith(keyNeedle)) results.add(replaceLastToken(input, "none"));
                for (String alias : KEY_ALIASES.keySet()) {
                    if (alias.startsWith(keyNeedle)) results.add(replaceLastToken(input, alias));
                }
            } else {
                String c = compact(payload);
                for (Module module : VibeFabric.bindableModules()) {
                    String id = compact(module.name());
                    if (c.isEmpty() || id.startsWith(c)) results.add(root + " " + id);
                }
            }
        } else if (".config".equals(root) || ".c".equals(root)) {
            if (parts.length == 2) {
                addTokens(results, input, List.of("save", "load", "list", "delete", "rename", "openFolder"), needle);
            } else if (parts.length >= 3 && ("load".equalsIgnoreCase(parts[1])
                    || "delete".equalsIgnoreCase(parts[1]) || "rename".equalsIgnoreCase(parts[1]))) {
                try {
                    for (String profile : VibeFabric.profiles()) {
                        if (profile.toLowerCase(Locale.ROOT).startsWith(needle)) {
                            results.add(replaceLastToken(input, profile));
                        }
                    }
                } catch (IOException ignored) { }
            }
        } else if (".onlineconfig".equals(root)) {
            if (parts.length == 2) {
                addTokens(results, input, List.of("list", "load"), needle);
            } else if ("load".equalsIgnoreCase(parts[1])) {
                String prefix = joinParts(parts, 2, parts.length).toLowerCase(Locale.ROOT);
                for (OnlineConfigService.Entry entry : VibeFabric.onlineConfigs().getEntries()) {
                    if (entry.getName().toLowerCase(Locale.ROOT).startsWith(prefix)) {
                        results.add(root + " load " + entry.getName());
                    }
                }
            }
        } else if (".friend".equals(root) || ".f".equals(root)) {
            if (parts.length == 2) {
                addTokens(results, input, List.of("add", "remove", "rename", "list"), needle);
            } else if (parts.length >= 3 && ("remove".equalsIgnoreCase(parts[1]) || "rename".equalsIgnoreCase(parts[1]))) {
                for (FriendRoster.Friend friend : VibeFabric.FRIENDS.list()) {
                    if (friend.name().toLowerCase(Locale.ROOT).startsWith(needle)) {
                        results.add(replaceLastToken(input, friend.name()));
                    }
                }
            }
        } else if (".target".equals(root)) {
            if (parts.length == 2) {
                addTokens(results, input, List.of("add", "remove", "list"), needle);
            } else if (parts.length >= 3 && "remove".equalsIgnoreCase(parts[1])) {
                for (String t : VibeFabric.TARGETS.list()) {
                    if (t.toLowerCase(Locale.ROOT).startsWith(needle)) results.add(replaceLastToken(input, t));
                }
            }
        } else if (".notebot".equals(root)) {
            var noteBot = VibeFabric.MODULES.world.noteBot;
            if (parts.length == 2) addTokens(results, input, NOTEBOT_ACTIONS, needle);
            if (parts.length >= 3 && ("play".equalsIgnoreCase(parts[1]) || "preview".equalsIgnoreCase(parts[1]))) {
                String[] words = input.split("\\s+", 3);
                String prefix = words[2].toLowerCase(Locale.ROOT);
                for (String song : noteBot.songs()) {
                    if (song.toLowerCase(Locale.ROOT).startsWith(prefix)) {
                        results.add(root + " " + parts[1] + " " + song);
                    }
                }
            } else {
                results.addAll(FabricSettingCommands.suggestions(noteBot.module, input, input.substring(root.length() + 1)));
            }
        } else if (".models".equals(root) || ".model".equals(root)) {
            if (parts.length == 2) {
                addTokens(results, input, List.of("info", "list", "select", "openFolder"), needle);
            } else if (parts.length == 3 && List.of("list", "openfolder", "select").contains(parts[1].toLowerCase(Locale.ROOT))) {
                addTokens(results, input, List.of("swords", "players"), needle);
            } else if (parts.length >= 4 && "select".equalsIgnoreCase(parts[1])) {
                Boolean swords = parseModelKind(parts[2]);
                if (swords != null) {
                    String typed = joinParts(parts, 3, parts.length).toLowerCase(Locale.ROOT);
                    String prefix = input.substring(0, input.length() - joinParts(parts, 3, parts.length).length());
                    try {
                        if ("vanilla".startsWith(typed)) results.add(prefix + "vanilla");
                        for (String name : FabricModels.files(swords)) {
                            if (name.toLowerCase(Locale.ROOT).startsWith(typed)) results.add(prefix + name);
                        }
                    } catch (IOException ignored) { }
                }
            }
        } else {
            Module module = findModule(root.substring(1));
            if (module != null) {
                results.addAll(FabricSettingCommands.suggestions(module, input, input.substring(root.length() + 1)));
            }
        }
        return results;
    }

    public static InputConstants.Key parseKey(String text) {
        if (text == null || text.isBlank()) return null;
        String lower = text.trim().toLowerCase(Locale.ROOT);
        if ("none".equals(lower) || "unbound".equals(lower) || "clear".equals(lower)) return InputConstants.UNKNOWN;
        String translation = KEY_ALIASES.get(lower);
        if (translation != null) {
            try { return InputConstants.getKey(translation); }
            catch (IllegalArgumentException ignored) { }
        }
        if (lower.startsWith("key.keyboard.") || lower.startsWith("key.mouse.")) {
            try { return InputConstants.getKey(lower); }
            catch (IllegalArgumentException ignored) { }
        }
        try { return InputConstants.getKey("key.keyboard." + lower.replace('_', '.')); }
        catch (IllegalArgumentException ignored) { return null; }
    }

    private void toggle(String[] parts) {
        if (parts.length < 2) {
            say("Usage: §b.toggle <module>");
            return;
        }
        String name = joinParts(parts, 1, parts.length);
        Module module = findModule(name);
        if (module == null || module.enabled() == null) {
            say("No toggleable module named §c" + name);
            return;
        }
        module.enabled().adjust(1);
        VibeFabric.saveSettings();
        say("§f" + module.name() + " §7is now " + (module.active() ? "§aenabled" : "§cdisabled"));
    }

    private void bind(String[] parts) {
        if (parts.length < 3) {
            say("Usage: §b.bind <module> [setting] [choice] <key|none>");
            return;
        }
        String keyText = parts[parts.length - 1];
        String moduleName = joinParts(parts, 1, parts.length - 1);
        Module module = findModule(moduleName);
        if (module == null && bindSetting(parts, keyText)) return;
        if (module == null || !VibeFabric.bindableModules().contains(module)) {
            say("No bindable module or setting named §c" + moduleName);
            return;
        }
        InputConstants.Key key = parseKey(keyText);
        if (key == null) {
            say("Unknown key §c" + keyText);
            return;
        }
        VibeFabric.setModuleKey(module, key);
        VibeFabric.saveSettings();
        say("§f" + module.name() + " §7bound to §b" + VibeFabric.moduleKeyLabel(module));
    }

    private boolean bindSetting(String[] parts, String keyText) {
        for (int split = parts.length - 2; split > 1; split--) {
            Module module = findModule(joinParts(parts, 1, split));
            var target = module == null ? null : FabricSettingCommands.keyTarget(module, joinParts(parts, split, parts.length - 1));
            if (target == null) continue;
            InputConstants.Key key = parseKey(keyText);
            if (key == null) say("Unknown key §c" + keyText);
            else {
                SettingKeys.set(target, key);
                VibeFabric.saveSettings();
                say("§f" + new SettingKeys.Bound(module, target, key).name() + " §7bound to §b"
                        + SettingKeys.label(target.option(), target.choice()));
            }
            return true;
        }
        return false;
    }

    private void binds() {
        boolean found = false;
        for (Module module : VibeFabric.bindableModules()) {
            InputConstants.Key key = VibeFabric.moduleKey(module);
            if (!key.equals(InputConstants.UNKNOWN)) {
                say("§b" + VibeFabric.moduleKeyLabel(module) + " §8» §f" + module.name());
                found = true;
            }
        }
        for (var bound : SettingKeys.bound(VibeFabric.MODULES)) if (!bound.key().equals(InputConstants.UNKNOWN)) {
            say("§b" + SettingKeys.label(bound.target().option(), bound.target().choice()) + " §8» §f" + bound.name());
            found = true;
        }
        if (!found) say("No module keybinds are set.");
    }

    private void config(String[] parts) {
        if (parts.length < 2 || "list".equalsIgnoreCase(parts[1])) {
            try {
                List<String> profiles = VibeFabric.profiles();
                say("Profiles: §b" + (profiles.isEmpty() ? "none" : joinStyled(profiles))
                        + " §7(active: " + VibeFabric.activeProfile() + ")");
            } catch (IOException error) {
                say("§cCould not list profiles.");
            }
            return;
        }
        String action = parts[1].toLowerCase(Locale.ROOT);
        try {
            if ("save".equals(action) && parts.length >= 3) {
                String name = joinParts(parts, 2, parts.length);
                VibeFabric.saveProfile(name);
                say("Saved §b" + name);
            } else if ("load".equals(action) && parts.length >= 3) {
                String name = joinParts(parts, 2, parts.length);
                boolean ok = VibeFabric.loadProfile(name, false, true);
                say(ok ? "Loaded §b" + name : "§cProfile not found or invalid.");
            } else if ("delete".equals(action) && parts.length >= 3) {
                String name = joinParts(parts, 2, parts.length);
                VibeFabric.deleteProfile(name);
                say("Deleted §b" + name);
            } else if ("rename".equals(action) && parts.length >= 4) {
                boolean ok = VibeFabric.renameProfile(parts[2], parts[3]);
                say(ok ? "Renamed profile to §b" + parts[3] : "§cCould not rename profile.");
            } else if ("openfolder".equals(action)) {
                say(VibeFabric.openConfigDirectory() ? "Opened config folder."
                        : "§cCould not open folder: " + VibeFabric.configDirectory().toAbsolutePath());
            } else {
                say("Usage: §b.config <save|load|list|delete|rename|openFolder> [name]");
            }
        } catch (IllegalArgumentException error) {
            say("§c" + error.getMessage());
        } catch (IOException error) {
            say("§cCould not update config profile.");
        }
    }

    private void onlineConfig(Minecraft client, String[] parts) {
        OnlineConfigService online = VibeFabric.onlineConfigs();
        if (parts.length == 1 || (parts.length == 2 && "list".equalsIgnoreCase(parts[1]))) {
            say("Fetching online configs...");
            online.refreshWithDates(true).whenComplete((entries, error) -> client.execute(() -> {
                if (error != null) {
                    say("§c" + OnlineConfigService.errorMessage(error));
                    return;
                }
                say("Online configs: §b" + (entries.isEmpty() ? "none" : entries.size()));
                int width = dev.vibe.fabric.screen.ChatActions.lineWidth(client);
                for (var entry : entries) sendComponent(OnlineConfigChat.row(client.font, width, entry));
            }));
        } else if (parts.length >= 3 && "load".equalsIgnoreCase(parts[1])) {
            String name = joinParts(parts, 2, parts.length);
            loadOnline(client, name, false, true);
        } else {
            say("Usage: §b.onlineconfig <list|load <name>>");
        }
    }

    static void loadOnline(Minecraft client, String name, boolean keybinds, boolean visuals) {
        say("Loading online config §b" + name + "§7...");
        VibeFabric.onlineConfigs().fetch(name).whenComplete((root, error) -> client.execute(() -> {
            if (error != null) {
                say("§c" + OnlineConfigService.errorMessage(error));
                return;
            }
            var result = VibeFabric.loadOnlineProfileWithReport(name, root, keybinds, visuals);
            say(result.loaded() ? "Loaded online config §b" + name + "§7. Use .config save <name> to save a local copy."
                    : "§cCould not apply online config.");
            if (!result.skippedModules().isEmpty()) {
                say("§eSkipped unavailable modes in " + String.join(", ", result.skippedModules()) + ".");
            }
        }));
    }

    private void walkPosition(Minecraft client, String[] parts) {
        if (parts.length != 1 && parts.length != 4) {
            say("Usage: .pos [x y z]");
            return;
        }
        BlockPos pos;
        if (parts.length == 1) {
            if (client.player == null || client.level == null) {
                say("Join a world or provide coordinates: .pos x y z");
                return;
            }
            pos = client.player.blockPosition();
        } else {
            pos = parseCoords(parts);
            if (pos == null) return;
        }
        VibeFabric.MODULES.movement.autoWalk.setPosition(pos);
        VibeFabric.saveSettings();
        say("AutoWalk position: " + pos.getX() + ", " + pos.getY() + ", " + pos.getZ()
                + ". Use AutoWalk's Path mode with Path Mode set to Position.");
    }

    private void targetPosition(Minecraft client, String[] parts, int corner) {
        if (parts.length != 1 && parts.length != 4) {
            say("Usage: .pos" + corner + " [x y z]");
            return;
        }
        BlockPos pos;
        if (parts.length == 1) {
            if (client.player == null || client.level == null) {
                say("Join a world to set a target area.");
                return;
            }
            pos = client.player.blockPosition();
        } else {
            pos = parseCoords(parts);
            if (pos == null) return;
        }
        var targets = VibeFabric.MODULES.targets;
        targets.setCorner(corner, pos);
        VibeFabric.saveSettings();
        say("Target area position " + corner + ": " + pos.getX() + ", " + pos.getY() + ", " + pos.getZ()
                + (targets.targetArea.on() ? "." : ". Enable Target Area in Targets to use it."));
    }

    private void area(Minecraft client, String[] parts) {
        var miner = VibeFabric.MODULES.areaMiner;
        String action = parts.length < 2 ? "" : parts[1].toLowerCase(Locale.ROOT);
        boolean first = action.equals("pos1");
        if (action.equals("clear") && parts.length == 2) {
            miner.clear();
            say("Area cleared.");
        } else if ((first || action.equals("pos2")) && (parts.length == 2 || parts.length == 5)) {
            if (client.player == null || client.level == null) {
                say("Join a world to mark an area.");
                return;
            }
            BlockPos pos = parts.length == 2 ? AreaMinerModule.lookedAt(client)
                    : parseCoords(java.util.Arrays.copyOfRange(parts, 1, 5));
            if (pos != null) miner.setCorner(client, first, pos);
            else if (parts.length == 2) say("Look at a block first.");
        } else say("Usage: .area <pos1|pos2|clear> [x y z]");
    }

    private BlockPos parseCoords(String[] parts) {
        try {
            int x = Integer.parseInt(parts[1]);
            int y = Integer.parseInt(parts[2]);
            int z = Integer.parseInt(parts[3]);
            if (Math.abs((long) x) > 30_000_000 || Math.abs((long) y) > 30_000_000 || Math.abs((long) z) > 30_000_000) {
                throw new IllegalArgumentException();
            }
            return new BlockPos(x, y, z);
        } catch (IllegalArgumentException ignored) {
            say("Coordinates must be whole numbers between -30000000 and 30000000.");
            return null;
        }
    }

    private void friend(String[] parts) {
        if (parts.length < 2 || "list".equalsIgnoreCase(parts[1])) {
            var list = VibeFabric.FRIENDS.list();
            if (list.isEmpty()) { say("No friends saved."); return; }
            var fmt = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT);
            for (FriendRoster.Friend f : list) {
                String added = f.added() > 0 ? fmt.format(new Date(f.added())) : "unknown";
                say("§a" + f.name() + " §7(" + f.alias() + ") §8added " + added);
            }
            return;
        }
        String action = parts[1].toLowerCase(Locale.ROOT);
        try {
            if ("add".equals(action) && parts.length >= 3) {
                String alias = parts.length >= 4 ? parts[3] : parts[2];
                VibeFabric.FRIENDS.add(parts[2], alias);
                say("Added friend §a" + parts[2]);
            } else if ("remove".equals(action) && parts.length >= 3) {
                var existing = VibeFabric.FRIENDS.find(parts[2]);
                if (existing == null) say("§cFriend not found.");
                else {
                    VibeFabric.FRIENDS.remove(existing);
                    say("Removed friend §c" + existing.name());
                }
            } else if ("rename".equals(action) && parts.length >= 4) {
                var existing = VibeFabric.FRIENDS.find(parts[2]);
                if (existing == null) say("§cFriend not found.");
                else {
                    VibeFabric.FRIENDS.rename(existing, parts[3]);
                    say("Renamed friend alias to §b" + parts[3]);
                }
            } else {
                say("Usage: §b.friend <add <ign> [alias]|remove <ign>|rename <ign> <alias>|list>");
            }
        } catch (IllegalArgumentException error) {
            say("§c" + error.getMessage());
        } catch (IOException error) {
            say("§cCould not save friends list.");
        }
    }

    private void target(String[] parts) {
        if (parts.length < 2 || "list".equalsIgnoreCase(parts[1])) {
            var list = VibeFabric.TARGETS.list();
            say("Priority targets: §c" + (list.isEmpty() ? "none" : joinStyled(list)));
            return;
        }
        if ("add".equalsIgnoreCase(parts[1]) && parts.length >= 3) {
            say(VibeFabric.TARGETS.add(parts[2]) ? "Added priority target §c" + parts[2] : "§cTarget is invalid or already saved.");
        } else if ("remove".equalsIgnoreCase(parts[1]) && parts.length >= 3) {
            say(VibeFabric.TARGETS.remove(parts[2]) ? "Removed priority target §7" + parts[2] : "§cTarget not found.");
        } else {
            say("Usage: §b.target <add|remove|list> [ign]");
        }
    }

    private void noteBot(String[] command, String[] parts) {
        var noteBot = VibeFabric.MODULES.world.noteBot;
        if (command.length == 1) {
            say("§b.notebot play <song>§7 or §b.notebot preview <song>§7. Put .nbs files in config/vibe/notebot.");
            return;
        }
        switch (command[1].toLowerCase(Locale.ROOT)) {
            case "play", "preview" -> {
                if (command.length < 3) say("Usage: §b.notebot " + command[1] + " <song>");
                else {
                    boolean preview = "preview".equalsIgnoreCase(command[1]);
                    boolean ok = noteBot.start(command[2], preview);
                    if (ok) {
                        VibeFabric.saveSettings();
                        say((preview ? "Previewing" : "Playing") + " §b" + command[2]);
                    } else {
                        say("§cSong not found or unreadable: §f" + command[2]);
                    }
                }
            }
            case "stop" -> {
                noteBot.stop();
                VibeFabric.saveSettings();
                say("Stopped NoteBot.");
            }
            case "list" -> {
                List<String> songs = noteBot.songs();
                say(songs.isEmpty() ? "No .nbs songs in " + noteBot.folder().toAbsolutePath() : String.join(", ", songs));
            }
            case "openfolder" -> {
                try { Files.createDirectories(noteBot.folder()); } catch (IOException ignored) { }
                say(VibeFabric.openFolder(noteBot.folder()) ? "Opened NoteBot song folder."
                        : "Song folder: " + noteBot.folder().toAbsolutePath());
            }
            default -> moduleSetting(noteBot.module, parts, 1);
        }
    }

    private void models(String[] parts) {
        var visual = VibeFabric.MODULES.visuals;
        String action = parts.length < 2 ? "info" : parts[1].toLowerCase(Locale.ROOT);
        Boolean kind = parts.length >= 3 ? parseModelKind(parts[2]) : null;
        if ("info".equals(action)) {
            say("CustomModels is " + (visual.customModels.active() ? "§aenabled" : "§cdisabled"));
            say("§fswords§7: §b" + displayModel(visual.models.swordModel.getValue()) + " §7" + VibeFabric.MODELS.status(true));
            say("§fplayers§7: §b" + displayModel(visual.models.playerModel.getValue()) + " §7" + VibeFabric.MODELS.status(false));
            say("§b.models <info|list|select|openFolder>");
        } else if ("list".equals(action)) {
            for (boolean swords : new boolean[] { true, false }) {
                if (kind != null && kind != swords) continue;
                try {
                    List<String> files = FabricModels.files(swords);
                    say("§f" + (swords ? "swords" : "players") + "§7: "
                            + (files.isEmpty() ? "no local models" : "§b" + joinStyled(files)));
                } catch (IOException error) {
                    say("§cCould not read models folder.");
                }
            }
        } else if ("select".equals(action)) {
            if (kind == null || parts.length < 4) {
                say("Usage: §b.models select <swords|players> <name|vanilla>");
                return;
            }
            String wanted = joinParts(parts, 3, parts.length);
            Option targetOption = kind ? Option.legacy(visual.models.swordModel) : Option.legacy(visual.models.playerModel);
            if ("vanilla".equalsIgnoreCase(wanted) || "none".equalsIgnoreCase(wanted)) {
                visual.models.enable(kind, false);
                VibeFabric.saveSettings();
                say("Reset §b" + (kind ? "swords" : "players") + " §7to vanilla.");
                return;
            }
            try {
                String match = FabricModels.files(kind).stream().filter(f -> f.equalsIgnoreCase(wanted)).findFirst().orElse(null);
                if (match == null) { say("§cUnknown model §f" + wanted); return; }
                visual.models.refresh(kind, FabricModels.files(kind));
                targetOption.set(match);
                visual.models.enable(kind, true);
                VibeFabric.saveSettings();
                say("Selected §b" + match + (visual.customModels.active() ? "" : " §7(enable Custom Models to see it)"));
            } catch (IOException error) {
                say("§cCould not read models folder.");
            }
        } else if ("openfolder".equals(action)) {
            Path folder = FabricModels.folder(kind == null || kind);
            try { Files.createDirectories(folder); } catch (IOException ignored) { }
            say(VibeFabric.openFolder(folder) ? "Opened the model folder." : "Model folder: " + folder.toAbsolutePath());
        } else {
            say("Usage: §b.models <info|list|select|openFolder>");
        }
    }

    private void copyIgn(Minecraft client) {
        String name = client.getUser() == null ? null : client.getUser().getName();
        if (name == null || name.isBlank()) {
            say("§cNo in-game name is available.");
            return;
        }
        client.keyboardHandler.setClipboard(name);
        say("Copied §b" + name + " §7to the clipboard.");
    }

    private void moduleSetting(Module module, String[] parts, int from) {
        if (module == null) { say("§cModule is unavailable."); return; }
        var result = FabricSettingCommands.apply(module, joinParts(parts, from, parts.length));
        if (result.changed()) VibeFabric.saveSettings();
        say(result.message());
    }

    private void help() {
        say("§b.build <manager|pos|rotate|start|stop|load|save|status>§7 — Builder and Litematica schematics");
        say("§b.vomit§7 — drop all inventory items, including armor; aliases: §b.clear§7, §b.clearinv§7, §b.clearinventory");
        say("§b.pos [x y z]§7 — set AutoWalk's destination or patrol center; without coordinates, use your current block");
        say("§b.pos1 / .pos2 [x y z]§7 — set the block corners of Targets' 3D area");
        say("§b.area <pos1|pos2|clear> [x y z]§7 — mark the corners for Area Miner; without coordinates, use the block you look at");
        say("§b.extensions§7 — list loaded extensions and load errors");
        say("§b.source§7 — source archive, repository and GPLv3/AGPLv3 licenses");
        say("§b.t <module>§7 — toggle a module");
        say("§b.b <module> <key|none>§7 — set a module keybind");
        say("§b.binds§7 — display all active keybinds");
        say("§b.c <save|load|list|delete|rename|openFolder>§7 — manage JSON profiles");
        say("§b.onlineconfig <list|load <name>>§7 — browse or load community configs");
        say("§b.ign§7 — copy your in-game name to the clipboard");
        say("§b.f <add|remove|rename|list>§7 — manage friends and aliases");
        say("§b.target <add|remove|list>§7 — manage priority targets");
        say("§b.notebot <play|preview|stop|list|openFolder>§7 — play and preview local .nbs songs");
        say("§b.models <info|list|select|openFolder>§7 — Custom Models management");
        say("§b.<module> <setting> [value]§7 — change a setting. Omit the value to toggle a boolean.");
        say("§b.<module> <min|max> <value>§7 — set the only range, or name the range first");
        say("§b.<module> <multi-select option>§7 — toggle an option; name its setting if ambiguous");
        say("§8Press Tab in chat for completion.");
    }

    private void builder(Minecraft client, String[] parts, String message) {
        var builder = VibeFabric.MODULES.builder;
        try {
            String action = parts.length < 2 ? "manager" : parts[1].toLowerCase(Locale.ROOT);
            switch (action) {
                case "manager" -> openBuilder = true;
                case "pos" -> {
                    if (parts.length == 5) builder.position(new BlockPos(Integer.parseInt(parts[2]),
                            Integer.parseInt(parts[3]), Integer.parseInt(parts[4])));
                    else if (parts.length == 2 && client.player != null) {
                        var pos = client.hitResult instanceof net.minecraft.world.phys.BlockHitResult hit
                                && hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK
                                ? hit.getBlockPos().relative(hit.getDirection()) : client.player.blockPosition();
                        builder.position(pos);
                    } else { say("Usage: .build pos [x y z]"); return; }
                    VibeFabric.saveSettings();
                }
                case "rotate" -> builder.transform(parts.length > 2 ? parts[2].toLowerCase(Locale.ROOT) : "right");
                case "start" -> builder.start(client);
                case "stop" -> builder.stop();
                case "load", "save" -> {
                    String[] path = message.split("\\s+", 3);
                    if (path.length < 3) { say("Usage: .build " + action + " <file.litematic>"); return; }
                    if (action.equals("load")) builder.load(path[2]); else builder.save(path[2]);
                }
                case "status" -> { }
                default -> { say("Usage: .build manager|pos|rotate|start|stop|load|save|status"); return; }
            }
            if (!action.equals("manager")) say(builder.status());
        } catch (IOException | RuntimeException e) { say("§cBuilder: " + e.getMessage()); }
    }

    public static Module findModule(String text) {
        if (text == null) return null;
        String trimmed = text.trim();
        for (Module module : VibeFabric.MODULES.all) {
            if (module.matchesIdentity(trimmed)) return module;
        }
        return null;
    }

    public static void say(String text) {
        MutableComponent message = prefix();
        Style base = Style.EMPTY.withColor(ChatFormatting.GRAY), style = base;
        int start = 0;
        for (int i = 0; i + 1 < text.length(); i++) {
            if (text.charAt(i) != '§') continue;
            ChatFormatting format = ChatFormatting.getByCode(text.charAt(i + 1));
            if (format == null) continue;
            if (start < i) message.append(Component.literal(text.substring(start, i)).setStyle(style));
            style = format == ChatFormatting.RESET ? base : style.applyLegacyFormat(format);
            start = i + 2;
            i++;
        }
        if (start < text.length()) message.append(Component.literal(text.substring(start)).setStyle(style));
        sendComponent(message);
    }

    private static MutableComponent prefix() {
        return dev.vibe.fabric.screen.VibeChat.prefix();
    }

    private static void sendComponent(Component component) {
        Minecraft client = Minecraft.getInstance();
        if (client != null && client.gui != null && client.gui.hud != null) {
            client.gui.hud.getChat().addClientSystemMessage(component);
        }
    }

    private static Boolean parseModelKind(String text) {
        if ("swords".equalsIgnoreCase(text) || "sword".equalsIgnoreCase(text)) return true;
        if ("players".equalsIgnoreCase(text) || "player".equalsIgnoreCase(text)) return false;
        return null;
    }

    private static String displayModel(String value) {
        return value == null || value.isBlank() ? "vanilla" : value;
    }

    private static void addTokens(List<String> output, String input, List<String> options, String needle) {
        for (String option : options) {
            if (option.toLowerCase(Locale.ROOT).startsWith(needle)) output.add(replaceLastToken(input, option));
        }
    }

    private static String replaceLastToken(String input, String replacement) {
        int start = input.lastIndexOf(' ') + 1;
        return input.substring(0, start) + replacement;
    }

    private static String joinParts(String[] parts, int from, int to) {
        StringBuilder value = new StringBuilder();
        for (int i = from; i < to && i < parts.length; i++) {
            if (!value.isEmpty()) value.append(' ');
            value.append(parts[i]);
        }
        return value.toString();
    }

    private static String joinStyled(List<String> values) {
        return String.join("§7, §b", values);
    }

    private static String compact(String text) {
        return FabricSettingCommands.compact(text);
    }

    private static Map<String, String> buildKeyAliases() {
        Map<String, String> map = new LinkedHashMap<>();
        for (char c = 'a'; c <= 'z'; c++) map.put(String.valueOf(c), "key.keyboard." + c);
        for (char c = '0'; c <= '9'; c++) map.put(String.valueOf(c), "key.keyboard." + c);
        for (int f = 1; f <= 25; f++) map.put("f" + f, "key.keyboard.f" + f);
        map.put("rshift", "key.keyboard.right.shift");
        map.put("lshift", "key.keyboard.left.shift");
        map.put("rctrl", "key.keyboard.right.control");
        map.put("lctrl", "key.keyboard.left.control");
        map.put("rcontrol", "key.keyboard.right.control");
        map.put("lcontrol", "key.keyboard.left.control");
        map.put("ralt", "key.keyboard.right.alt");
        map.put("lalt", "key.keyboard.left.alt");
        map.put("space", "key.keyboard.space");
        map.put("tab", "key.keyboard.tab");
        map.put("enter", "key.keyboard.enter");
        map.put("return", "key.keyboard.enter");
        map.put("escape", "key.keyboard.escape");
        map.put("esc", "key.keyboard.escape");
        map.put("backspace", "key.keyboard.backspace");
        map.put("delete", "key.keyboard.delete");
        map.put("insert", "key.keyboard.insert");
        map.put("home", "key.keyboard.home");
        map.put("end", "key.keyboard.end");
        map.put("pageup", "key.keyboard.page.up");
        map.put("pagedown", "key.keyboard.page.down");
        map.put("up", "key.keyboard.up");
        map.put("down", "key.keyboard.down");
        map.put("left", "key.keyboard.left");
        map.put("right", "key.keyboard.right");
        map.put("capslock", "key.keyboard.caps.lock");
        map.put("grave", "key.keyboard.grave.accent");
        map.put("minus", "key.keyboard.minus");
        map.put("equals", "key.keyboard.equal");
        map.put("lbracket", "key.keyboard.left.bracket");
        map.put("rbracket", "key.keyboard.right.bracket");
        map.put("backslash", "key.keyboard.backslash");
        map.put("semicolon", "key.keyboard.semicolon");
        map.put("apostrophe", "key.keyboard.apostrophe");
        map.put("comma", "key.keyboard.comma");
        map.put("period", "key.keyboard.period");
        map.put("slash", "key.keyboard.slash");
        for (int m = 0; m < 8; m++) map.put("mouse" + m, "key.mouse." + m);
        return map;
    }
}
