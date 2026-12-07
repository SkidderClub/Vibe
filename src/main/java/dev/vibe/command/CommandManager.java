package dev.vibe.command;

import dev.vibe.Vibe;
import dev.vibe.config.VibeConfig;
import dev.vibe.module.Module;
import dev.vibe.module.impl.world.NoteBotModule;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.util.ChatComponentText;
import org.lwjgl.input.Keyboard;

/** Local dot-prefixed commands. They never leave the client as chat messages. */
public final class CommandManager {

    private static final List<String> ROOTS = Arrays.asList(".toggle", ".t", ".bind", ".b", ".binds", ".config", ".c", ".onlineconfig", ".ign", ".waifu", ".friend", ".f", ".target", ".pos", ".pos1", ".pos2", ".vomit", ".clear", ".clearinv", ".clearinventory", ".notebot", ".script", ".scripts", ".models", ".model", ".extensions", ".source", ".help");
    private static final List<String> NOTEBOT_ACTIONS = Arrays.asList("play", "preview", "stop", "list", "openFolder");
    private final dev.vibe.inventory.InventoryDropper inventoryDropper = new dev.vibe.inventory.InventoryDropper(this::say);

    public void tick() { inventoryDropper.tick(); }

    public boolean execute(String message) {
        if (message == null || !message.trim().startsWith(".")) {
            return false;
        }
        String[] parts = message.trim().split("\\s+");
        String command = parts[0].toLowerCase(java.util.Locale.ROOT);
        if (".vomit".equals(command) || ".clear".equals(command) || ".clearinv".equals(command) || ".clearinventory".equals(command)) {
            if (parts.length != 1) say("Usage: §b" + command + "§7 — drop all inventory items, including armor");
            else inventoryDropper.start();
        } else if (".pos".equals(command)) {
            walkPosition(parts);
        } else if (".pos1".equals(command) || ".pos2".equals(command)) {
            position(parts, command.equals(".pos1") ? 1 : 2);
        } else if (".e".equals(command)) {
            dev.vibe.easter.EasterEggs.INSTANCE.command(message.trim().substring(2).trim());
        } else if (".toggle".equals(command) || ".t".equals(command)) {
            toggle(parts);
        } else if (".bind".equals(command) || ".b".equals(command)) {
            bind(parts);
        } else if (".binds".equals(command)) {
            binds();
        } else if (".config".equals(command) || ".c".equals(command)) {
            config(parts);
        } else if (".onlineconfig".equals(command)) {
            onlineConfig(parts);
        } else if (".ign".equals(command)) {
            copyIgn();
        } else if (".waifu".equals(command)) {
            if (parts.length > 1 && "openfolder".equalsIgnoreCase(parts[1])) {
                dev.vibe.module.impl.client.WaifuModule waifu = Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.client.WaifuModule.class);
                waifu.getFolder().mkdirs();
                try {
                    if (java.awt.Desktop.isDesktopSupported()) {
                        java.awt.Desktop.getDesktop().open(waifu.getFolder());
                    }
                } catch (Exception ignored) {
                }
            } else moduleSetting(Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.client.WaifuModule.class), parts, 1);
        } else if (".friend".equals(command) || ".f".equals(command)) {
            friend(parts);
        } else if (".target".equals(command)) {
            target(parts);
        } else if (".notebot".equals(command)) {
            noteBotCommand(message.trim().split("\\s+", 3), parts);
        } else if (".script".equals(command) || ".scripts".equals(command)) {
            script(parts);
        } else if (".models".equals(command) || ".model".equals(command)) {
            models(parts);
        } else if (".extensions".equals(command)) {
            dev.vibe.extension.ExtensionManager extensions = Vibe.getInstance().getExtensions();
            if (extensions == null || extensions.getStatus().isEmpty()) say("No Vibe extensions loaded. Put extension JARs in vibe/extensions-jar and restart.");
            else for (String status : extensions.getStatus()) say(status);
        } else if (".source".equals(command)) {
            say("Vibe: GPLv3. Schizoid Fog, Torus and media HUD: AGPLv3. Open Licenses & credits in the main or pause menu.");
            say("Matching source: " + dev.vibe.ui.menu.LicenseDocuments.sourceArchive() + ", supplied beside this build by its distributor.");
            ChatComponentText link = new ChatComponentText("Vibe source repository (local builds may differ)");
            link.getChatStyle().setUnderlined(true).setChatClickEvent(new net.minecraft.event.ClickEvent(
                    net.minecraft.event.ClickEvent.Action.OPEN_URL, dev.vibe.ui.menu.LicenseDocuments.REPOSITORY));
            dev.vibe.chat.ClientChat.send(link);
        } else if (".help".equals(command)) {
            help();
        } else {
            Module module = findModule(command.substring(1));
            if (module == null) say("Unknown command or module. Use §b.help§7 for available commands.");
            else moduleSetting(module, parts, 1);
        }
        return true;
    }

    public List<String> getSuggestions(String input) {
        if (input == null || !input.startsWith(".")) {
            return Collections.emptyList();
        }
        String[] parts = input.split("\\s+", -1);
        List<String> results = new ArrayList<String>();
        if (parts.length <= 1) {
            addMatching(results, ROOTS, input.toLowerCase());
            for (Module module : Vibe.getInstance().getModuleManager().getModules()) {
                String suggestion = "." + module.getId();
                if (suggestion.startsWith(input.toLowerCase(java.util.Locale.ROOT)) && !results.contains(suggestion)) results.add(suggestion);
            }
            return results;
        }
        String root = parts[0].toLowerCase();
        String needle = parts[parts.length - 1].toLowerCase();
        if (".pos".equals(root)) {
            Minecraft mc=Minecraft.getMinecraft();
            if(mc.thePlayer!=null&&parts.length<=4){net.minecraft.util.BlockPos pos=mc.thePlayer.getPosition();int[] coordinates={pos.getX(),pos.getY(),pos.getZ()};String value=Integer.toString(coordinates[parts.length-2]);if(value.startsWith(needle))results.add(replaceLastToken(input,value));}
        } else if (".e".equals(root)) {
            for (String event : dev.vibe.easter.HolidayTimeline.TEST_NAMES)
                if (event.regionMatches(true, 0, needle, 0, needle.length())) results.add(".e " + event);
        } else if (".toggle".equals(root) || ".t".equals(root)) {
            String payload = input.substring(root.length()).trim();
            String compact = compact(payload);
            for (Module module : Vibe.getInstance().getModuleManager().getModules()) {
                if (compact.isEmpty() || module.getId().startsWith(compact)) results.add(root + " " + module.getId());
            }
        } else if (".bind".equals(root) || ".b".equals(root)) {
            String payload = input.substring(root.length()).trim();
            int separator = payload.lastIndexOf(' ');
            String moduleText = separator < 0 ? payload : payload.substring(0, separator).trim();
            String keyNeedle = separator < 0 ? "" : payload.substring(separator + 1).toLowerCase();
            Module exact = findModule(moduleText);
            if (exact != null && separator >= 0) {
                for (int index = 0; index < Keyboard.KEYBOARD_SIZE; index++) {
                    String name = Keyboard.getKeyName(index);
                    if (name != null && name.toLowerCase().startsWith(keyNeedle)) {
                        results.add(replaceLastToken(input, name.toLowerCase()));
                    }
                }
                if ("none".startsWith(keyNeedle)) results.add(replaceLastToken(input, "none"));
            } else {
                String compact = compact(payload);
                for (Module module : Vibe.getInstance().getModuleManager().getModules()) {
                    if (compact.isEmpty() || module.getId().startsWith(compact)) results.add(root + " " + module.getId());
                }
            }
        } else if (".config".equals(root) || ".c".equals(root)) {
            if (parts.length == 2) {
                addMatchingTokens(results, input, Arrays.asList("save", "load", "list", "delete", "rename", "openFolder"), needle);
            } else if (parts.length >= 3 && ("load".equalsIgnoreCase(parts[1]) || "delete".equalsIgnoreCase(parts[1]))) {
                for (String profile : Vibe.getInstance().getConfig().list()) {
                    if (profile.toLowerCase().startsWith(needle)) {
                        results.add(replaceLastToken(input, profile));
                    }
                }
            }
        } else if (".onlineconfig".equals(root)) {
            if (parts.length == 2) addMatchingTokens(results, input, Arrays.asList("list", "load"), needle);
            else if ("load".equalsIgnoreCase(parts[1])) {
                String prefix = joinParts(parts, 2, parts.length).toLowerCase(java.util.Locale.ROOT);
                for (dev.vibe.config.OnlineConfigService.Entry entry : Vibe.getInstance().getOnlineConfigs().getEntries())
                    if (entry.getName().toLowerCase(java.util.Locale.ROOT).startsWith(prefix)) results.add(root + " load " + entry.getName());
            }
        } else if (".friend".equals(root) || ".f".equals(root)) {
            if (parts.length == 2) addMatchingTokens(results, input, Arrays.asList("add", "remove", "rename", "list"), needle);
            else if (parts.length >= 3 && ("remove".equalsIgnoreCase(parts[1]) || "rename".equalsIgnoreCase(parts[1]))) {
                for (dev.vibe.friend.FriendManager.Friend friend : Vibe.getInstance().getFriendManager().getFriends()) {
                    if (friend.getName().toLowerCase().startsWith(needle)) results.add(replaceLastToken(input, friend.getName()));
                }
            }
        } else if (".target".equals(root)) {
            if (parts.length == 2) addMatchingTokens(results, input, Arrays.asList("add", "remove", "list"), needle);
            else if (parts.length >= 3 && "remove".equalsIgnoreCase(parts[1])) for (String target : Vibe.getInstance().getTargetManager().getTargets()) {
                if (target.toLowerCase().startsWith(needle)) results.add(replaceLastToken(input, target));
            }
        } else if (".notebot".equals(root)) {
            NoteBotModule noteBot = Vibe.getInstance().getModuleManager().getModule(NoteBotModule.class);
            if (noteBot == null) return results;
            if (parts.length == 2) addMatchingTokens(results, input, NOTEBOT_ACTIONS, needle);
            if (parts.length >= 3 && ("play".equalsIgnoreCase(parts[1]) || "preview".equalsIgnoreCase(parts[1]))) {
                String[] words = input.split("\\s+", 3);
                String prefix = words[2].toLowerCase(java.util.Locale.ROOT);
                for (String song : noteBot.songs()) {
                    if (song.toLowerCase(java.util.Locale.ROOT).startsWith(prefix)) results.add(root + " " + parts[1] + " " + song);
                }
            } else {
                results.addAll(ModuleSettingCommands.suggestions(noteBot, input, input.substring(root.length() + 1)));
            }
        } else if (".script".equals(root) || ".scripts".equals(root)) {
            if (parts.length == 2) addMatchingTokens(results, input, Arrays.asList("list", "create", "reload", "load", "errors", "delete", "rename", "enable", "disable", "openFolder"), needle);
            else if (parts.length >= 3 && !"create".equalsIgnoreCase(parts[1])) {
                for (dev.vibe.script.ScriptRuntime.ScriptInfo info : Vibe.getInstance().getScriptRuntime().getScripts()) {
                    if (info.getName().toLowerCase().startsWith(needle)) results.add(replaceLastToken(input, info.getName()));
                }
            }
        } else if (".models".equals(root) || ".model".equals(root)) {
            if (parts.length == 2) {
                addMatchingTokens(results, input, Arrays.asList("list", "info", "token", "import", "download", "downloadAll",
                        "select", "reload", "openFolder"), needle);
            } else if (parts.length == 3 && Arrays.asList("list", "downloadall", "openfolder", "select")
                    .contains(parts[1].toLowerCase(java.util.Locale.ROOT))) {
                addMatchingTokens(results, input, Arrays.asList("swords", "players"), needle);
            } else if (parts.length >= 4 && "select".equalsIgnoreCase(parts[1])) {
                dev.vibe.model.ModelKind kind = dev.vibe.model.ModelKind.byId(parts[2]);
                dev.vibe.module.impl.visual.CustomModelRendererModule models = customModels();
                if (kind != null && models != null) {
                    String typed = joinParts(parts, 3, parts.length).toLowerCase(java.util.Locale.ROOT);
                    String prefix = input.substring(0, input.length() - joinParts(parts, 3, parts.length).length());
                    for (String name : models.getManager().choices(kind)) {
                        if (name.toLowerCase(java.util.Locale.ROOT).startsWith(typed)) results.add(prefix + name);
                    }
                }
            }
        } else {
            Module module = findModule(root.substring(1));
            if (module != null) results.addAll(ModuleSettingCommands.suggestions(module, input, input.substring(root.length() + 1)));
        }
        return results;
    }

    public String firstSuggestion(String input) {
        List<String> suggestions = getSuggestions(input);
        return suggestions.isEmpty() ? null : suggestions.get(0);
    }

    private void toggle(String[] parts) {
        if (parts.length < 2) {
            say("Usage: §b.toggle <module>");
            return;
        }
        String moduleName = joinParts(parts, 1, parts.length);
        Module module = findModule(moduleName);
        if (module == null) {
            say("No module named §c" + moduleName);
            return;
        }
        module.toggle();
        say("§f" + module.getName() + " §7is now " + (module.isEnabled() ? "§aenabled" : "§cdisabled"));
    }

    private void bind(String[] parts) {
        if (parts.length < 3) {
            say("Usage: §b.bind <module> <key|none>");
            return;
        }
        String keyText = parts[parts.length - 1];
        String moduleName = joinParts(parts, 1, parts.length - 1);
        Module module = findModule(moduleName);
        if (module == null) {
            say("No module named §c" + moduleName);
            return;
        }
        int key = "none".equalsIgnoreCase(keyText) ? Keyboard.KEY_NONE : Keyboard.getKeyIndex(keyText.toUpperCase());
        if (key == Keyboard.KEY_NONE && !"none".equalsIgnoreCase(keyText)) {
            say("Unknown key §c" + keyText);
            return;
        }
        module.setKey(key);
        say("§f" + module.getName() + " §7bound to §b" + Keyboard.getKeyName(key));
    }

    private void binds() {
        boolean found = false;
        for (Module module : Vibe.getInstance().getModuleManager().getModules()) {
            if (module.getKey() != Keyboard.KEY_NONE) {
                say("§b" + Keyboard.getKeyName(module.getKey()) + " §8» §f" + module.getName());
                found = true;
            }
        }
        if (!found) {
            say("No module keybinds are set.");
        }
    }

    private void config(String[] parts) {
        VibeConfig config = Vibe.getInstance().getConfig();
        if (parts.length < 2 || "list".equalsIgnoreCase(parts[1])) {
            List<String> profiles = config.list();
            say("Profiles: §b" + (profiles.isEmpty() ? "none" : join(profiles)) + " §7(active: " + config.getActiveName() + ")");
            return;
        }
        String action = parts[1].toLowerCase();
        if ("save".equals(action) && parts.length >= 3) {
            say(config.save(parts[2], Vibe.getInstance().getModuleManager()) ? "Saved §b" + parts[2] : "§cCould not save profile.");
        } else if ("load".equals(action) && parts.length >= 3) {
            say(config.load(parts[2], Vibe.getInstance().getModuleManager()) ? "Loaded §b" + parts[2] : "§cProfile not found or invalid.");
        } else if ("delete".equals(action) && parts.length >= 3) {
            say(config.delete(parts[2]) ? "Deleted §b" + parts[2] : "§cCould not delete profile.");
        } else if ("rename".equals(action) && parts.length >= 4) {
            say(config.rename(parts[2], parts[3]) ? "Renamed profile to §b" + parts[3] : "§cCould not rename profile.");
        } else if ("openfolder".equals(action)) {
            say(config.openDirectory() ? "Opened config folder." : "§cCould not open folder: " + config.getDirectory().getAbsolutePath());
        } else {
            say("Usage: §b.config <save|load|list|delete|rename|openFolder> [name]");
        }
    }

    private void onlineConfig(String[] parts) {
        dev.vibe.config.OnlineConfigService online = Vibe.getInstance().getOnlineConfigs();
        Minecraft mc = Minecraft.getMinecraft();
        if (parts.length == 1 || (parts.length == 2 && "list".equalsIgnoreCase(parts[1]))) {
            say("Fetching online configs...");
            online.refresh(true).whenComplete((entries, error) -> mc.addScheduledTask(() -> {
                if (error != null) { say("§c" + dev.vibe.config.OnlineConfigService.errorMessage(error)); return; }
                List<String> names = new ArrayList<String>();
                for (dev.vibe.config.OnlineConfigService.Entry entry : entries) names.add(entry.getName());
                say("Online configs: §b" + (names.isEmpty() ? "none" : join(names)));
            }));
        } else if (parts.length >= 3 && "load".equalsIgnoreCase(parts[1])) {
            String name = joinParts(parts, 2, parts.length);
            say("Loading online config §b" + name + "§7...");
            online.fetch(name).whenComplete((root, error) -> mc.addScheduledTask(() -> {
                if (error != null) { say("§c" + dev.vibe.config.OnlineConfigService.errorMessage(error)); return; }
                boolean loaded = Vibe.getInstance().getConfig().loadOnline(name, root, Vibe.getInstance().getModuleManager(), false, true);
                say(loaded ? "Loaded online config §b" + name + "§7. Use .config save <name> to save a local copy." : "§cCould not apply online config.");
            }));
        } else say("Usage: §b.onlineconfig <list|load <name>>");
    }

    private void walkPosition(String[] parts){
        Minecraft mc=Minecraft.getMinecraft();
        if(parts.length!=1&&parts.length!=4){say("Usage: .pos [x y z]");return;}
        dev.vibe.module.impl.movement.AutoWalkModule walk=Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.movement.AutoWalkModule.class);
        if(walk==null){say("AutoWalk is unavailable.");return;}
        net.minecraft.util.BlockPos pos;
        if(parts.length==1){if(mc.thePlayer==null||mc.theWorld==null){say("Join a world or provide coordinates: .pos x y z");return;}pos=mc.thePlayer.getPosition();}
        else try{
            int x=Integer.parseInt(parts[1]),y=Integer.parseInt(parts[2]),z=Integer.parseInt(parts[3]);
            if(Math.abs((long)x)>30000000||Math.abs((long)y)>30000000||Math.abs((long)z)>30000000)throw new IllegalArgumentException();
            pos=new net.minecraft.util.BlockPos(x,y,z);
        }catch(IllegalArgumentException invalid){say("Coordinates must be whole numbers between -30000000 and 30000000.");return;}
        walk.setPosition(pos);
        if(Vibe.getInstance().getConfig()!=null)Vibe.getInstance().getConfig().save(Vibe.getInstance().getModuleManager());
        say("AutoWalk position: "+pos.getX()+", "+pos.getY()+", "+pos.getZ()+". Use AutoWalk's Path mode with Path Mode set to Position.");
    }

    private void position(String[] parts, int corner) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null || mc.theWorld == null) { say("Join a world to set a target area."); return; }
        if (parts.length != 1 && parts.length != 4) { say("Usage: .pos" + corner + " [x y z]"); return; }
        net.minecraft.util.BlockPos pos = mc.thePlayer.getPosition();
        try {
            if (parts.length == 4) pos = new net.minecraft.util.BlockPos(Integer.parseInt(parts[1]), Integer.parseInt(parts[2]), Integer.parseInt(parts[3]));
            if (Math.abs((long)pos.getX()) > 30000000 || Math.abs((long)pos.getY()) > 30000000 || Math.abs((long)pos.getZ()) > 30000000) throw new IllegalArgumentException();
        } catch (IllegalArgumentException e) { say("Coordinates must be whole numbers between -30000000 and 30000000."); return; }
        dev.vibe.module.impl.combat.TargetsModule targets = Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.combat.TargetsModule.class);
        targets.setCorner(corner, pos);
        if (Vibe.getInstance().getConfig() != null) Vibe.getInstance().getConfig().save(Vibe.getInstance().getModuleManager());
        say("Target area position " + corner + ": " + pos.getX() + ", " + pos.getY() + ", " + pos.getZ()
                + (targets.targetArea.isEnabled() ? "." : ". Enable Target Area in Targets to use it."));
    }

    private void help() {
        say("§b.vomit§7 — drop all inventory items, including armor; aliases: §b.clear§7, §b.clearinv§7, §b.clearinventory");
        say("§b.pos [x y z]§7 — set AutoWalk’s destination or patrol center; without coordinates, use your current block");
        say("§b.pos1 / .pos2 [x y z]§7 — set the block corners of Targets' 3D area");
        say("§b.extensions§7 — list loaded extensions and load errors");
        say(".source - source archive, repository and GPLv3/AGPLv3 licenses");
        say("§b.t <module>§7 — toggle a module");
        say("§b.b <module> <key|none>§7 — set a module keybind");
        say("§b.binds§7 — display all active keybinds");
        say("§b.c <save|load|list|delete|rename|openFolder>§7 — manage JSON profiles");
        say("§b.onlineconfig <list|load <name>>§7 — browse or load community configs");
        say("§b.ign§7 — copy your in-game name to the clipboard");
        say("§b.f <add|remove|rename|list>§7 — manage friends and aliases");
        say("§b.target <add|remove|list>§7 — manage priority targets");
        say("§b.notebot <play|preview|stop|list|openFolder>§7 — play and preview local .nbs songs");
        say("§b.script <create|reload|load|list|errors|enable|disable|rename|delete|openFolder>§7 — manage local Raven scripts");
        say("§b.models <info|list|token|import|download|downloadAll|select|reload|openFolder>§7 — CustomModelRenderer models and Sketchfab downloads");
        say("§b.<module> <setting> [value]§7 — change a setting. Omit the value to toggle a boolean.");
        say("§b.<module> <min|max> <value>§7 — set the only range, or name the range first");
        say("§b.<module> <multi-select option>§7 — toggle an option; name its setting if ambiguous");
        say("§8Press Tab in chat for completion.");
    }

    private void noteBotCommand(String[] command, String[] parts) {
        NoteBotModule noteBot = Vibe.getInstance().getModuleManager().getModule(NoteBotModule.class);
        if (noteBot == null) return;
        if (command.length == 1) {
            say("§b.notebot play <song>§7 or §b.notebot preview <song>§7. Put .nbs files in vibe/notebot.");
            return;
        }
        switch (command[1].toLowerCase(java.util.Locale.ROOT)) {
            case "play":
            case "preview":
                if (command.length < 3) say("Usage: §b.notebot " + command[1] + " <song>");
                else noteBot.start(command[2], command[1].equalsIgnoreCase("preview"));
                return;
            case "stop":
                noteBot.stop();
                return;
            case "list":
                List<String> songs = noteBot.songs();
                say(songs.isEmpty() ? "No .nbs songs in vibe/notebot." : String.join(", ", songs));
                return;
            case "openfolder":
                try {
                    java.nio.file.Files.createDirectories(noteBot.folder().toPath());
                    java.awt.Desktop.getDesktop().open(noteBot.folder());
                } catch (Exception error) {
                    say("Song folder: " + noteBot.folder().getAbsolutePath());
                }
                return;
            default:
                moduleSetting(noteBot, parts, 1);
        }
    }

    private void moduleSetting(Module module, String[] parts, int from) {
        if (module == null) { say("§cModule is unavailable."); return; }
        ModuleSettingCommands.Result result = ModuleSettingCommands.apply(module, joinParts(parts, from, parts.length));
        say(result.message);
    }

    private void friend(String[] parts) {
        dev.vibe.friend.FriendManager friends = Vibe.getInstance().getFriendManager();
        if (parts.length < 2 || "list".equalsIgnoreCase(parts[1])) {
            List<dev.vibe.friend.FriendManager.Friend> list = friends.getFriends();
            if (list.isEmpty()) { say("No friends saved."); return; }
            for (dev.vibe.friend.FriendManager.Friend friend : list) say("§a" + friend.getName() + " §7(" + friend.getAlias() + ") §8added " + friend.getAddedDate());
            return;
        }
        String action = parts[1].toLowerCase();
        if ("add".equals(action) && parts.length >= 3) {
            String alias = parts.length >= 4 ? parts[3] : parts[2];
            say(friends.add(parts[2], alias) ? "Added friend §a" + parts[2] : "§cFriend is invalid or already saved.");
        } else if ("remove".equals(action) && parts.length >= 3) {
            say(friends.remove(parts[2]) ? "Removed friend §c" + parts[2] : "§cFriend not found.");
        } else if ("rename".equals(action) && parts.length >= 4) {
            say(friends.rename(parts[2], parts[3]) ? "Renamed friend alias to §b" + parts[3] : "§cFriend or alias is invalid.");
        } else say("Usage: §b.friend <add <ign> [alias]|remove <ign>|rename <ign> <alias>|list>");
    }

    private void target(String[] parts) {
        dev.vibe.target.TargetManager targets = Vibe.getInstance().getTargetManager();
        if (parts.length < 2 || "list".equalsIgnoreCase(parts[1])) { say("Priority targets: §c" + (targets.getTargets().isEmpty() ? "none" : join(new ArrayList<String>(targets.getTargets())))); return; }
        if ("add".equalsIgnoreCase(parts[1]) && parts.length >= 3) say(targets.add(parts[2]) ? "Added priority target §c" + parts[2] : "§cTarget is invalid or already saved.");
        else if ("remove".equalsIgnoreCase(parts[1]) && parts.length >= 3) say(targets.remove(parts[2]) ? "Removed priority target §7" + parts[2] : "§cTarget not found.");
        else say("Usage: §b.target <add|remove|list> [ign]");
    }

    private void script(String[] parts) {
        dev.vibe.script.ScriptRuntime runtime = Vibe.getInstance().getScriptRuntime();
        if (runtime == null) { say("§cScript runtime is not available yet."); return; }
        if (parts.length < 2 || "list".equalsIgnoreCase(parts[1])) {
            List<dev.vibe.script.ScriptRuntime.ScriptInfo> scripts = runtime.getScripts();
            if (scripts.isEmpty()) say("No scripts loaded. §b.script create <name>");
            else for (dev.vibe.script.ScriptRuntime.ScriptInfo info : scripts) say("§b" + info.getName() + " §7— " + (info.isEnabled() ? "§aenabled" : info.isLoaded() ? "§7disabled" : "§cerror"));
            return;
        }
        String action = parts[1].toLowerCase(java.util.Locale.ROOT);
        if ("reload".equals(action) || "load".equals(action)) { runtime.reload(); say("Reloaded §b" + runtime.getScripts().size() + " §7script(s)."); return; }
        if ("errors".equals(action)) { List<String> diagnostics=runtime.getDiagnostics(); if(diagnostics.isEmpty())say("§aNo script diagnostics."); else for(String message:diagnostics)say("§c"+message); return; }
        if ("openfolder".equals(action)) { say(runtime.openDirectory() ? "Opened scripts folder." : "§cCould not open scripts folder: " + runtime.getDirectory().getAbsolutePath()); return; }
        if ("create".equals(action) && parts.length >= 3) { String name=joinParts(parts,2,parts.length); String made=runtime.create(name); say(made==null?"§cCould not create script.":"Created §b"+made+".java §7in the scripts folder."); return; }
        if ("delete".equals(action) && parts.length >= 3) { String name=joinParts(parts,2,parts.length); say(runtime.delete(name)?"Deleted §b"+name:"§cScript not found."); return; }
        if (("enable".equals(action)||"disable".equals(action)) && parts.length >= 3) { String name=joinParts(parts,2,parts.length); dev.vibe.script.ScriptModule module=runtime.getModule(name); if(module==null){say("§cScript not found.");return;} module.setEnabled("enable".equals(action));say("§b"+module.getRawName()+" §7is now "+(module.isEnabled()?"§aenabled":"§cdisabled"));return; }
        if ("rename".equals(action) && parts.length >= 4) { String old=parts[2]; String next=joinParts(parts,3,parts.length); say(runtime.rename(old,next)?"Renamed §b"+old+" §7to §b"+next:"§cCould not rename script."); return; }
        say("Usage: §b.script <create|reload|load|list|errors|enable|disable|rename|delete|openFolder> [name]");
    }

    private dev.vibe.module.impl.visual.CustomModelRendererModule customModels() {
        return Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.visual.CustomModelRendererModule.class);
    }

    private void models(String[] parts) {
        dev.vibe.module.impl.visual.CustomModelRendererModule module = customModels();
        if (module == null) { say("§cCustomModelRenderer is unavailable."); return; }
        dev.vibe.model.CustomModelManager manager = module.getManager();
        String action = parts.length < 2 ? "info" : parts[1].toLowerCase(java.util.Locale.ROOT);
        dev.vibe.model.ModelKind kind = parts.length >= 3 ? dev.vibe.model.ModelKind.byId(parts[2]) : null;
        if ("info".equals(action)) {
            say("CustomModelRenderer is " + (module.isEnabled() ? "§aenabled" : "§cdisabled") + "§7, Sketchfab token "
                    + (manager.getToken() == null ? "§cnot set" : "§aset") + "§7.");
            modelInfo(module, dev.vibe.model.ModelKind.SWORDS, module.getSwordModel().getValue());
            modelInfo(module, dev.vibe.model.ModelKind.PLAYERS, module.getPlayerModel().getValue());
            say("§b.models <list|token|import|download|downloadAll|select|reload|openFolder>");
        } else if ("list".equals(action)) {
            for (dev.vibe.model.ModelKind listed : dev.vibe.model.ModelKind.values()) {
                if (kind != null && listed != kind) continue;
                List<String> local = new ArrayList<String>(manager.localModels(listed).keySet());
                int downloadable = 0, locked = 0;
                for (dev.vibe.model.ModelCatalog.Entry entry : manager.getCatalog().entries(listed)) {
                    if (manager.isLocal(listed, entry.name)) continue;
                    if (entry.downloadable) downloadable++; else locked++;
                }
                say("§f" + listed.id + "§7: " + (local.isEmpty() ? "no local models" : "§b" + join(local))
                        + " §7| " + downloadable + " downloadable, " + locked + " not downloadable on Sketchfab");
                if (kind != null) {
                    for (dev.vibe.model.ModelCatalog.Entry entry : manager.getCatalog().entries(listed)) {
                        if (manager.isLocal(listed, entry.name)) continue;
                        say((entry.downloadable ? "§a[download] " : "§8[locked] ") + "§f" + entry.name + " §8(" + entry.license + ", " + entry.faces + " faces)");
                    }
                }
            }
        } else if ("token".equals(action)) {
            if (parts.length < 3) { say("Usage: §b.models token <Sketchfab API token|clear>§7 — find it at sketchfab.com → Settings → Password & API."); return; }
            try {
                manager.setToken("clear".equalsIgnoreCase(parts[2]) ? null : parts[2]);
                say(manager.getToken() == null ? "Removed the Sketchfab token." : "Saved the Sketchfab token (outside config profiles). Selected models download now.");
            } catch (java.io.IOException error) {
                say("§cCould not save the token: " + error.getMessage());
            }
        } else if ("import".equals(action)) {
            if (parts.length < 3) { say("Usage: §b.models import <Sketchfab model or collection link> [swords|players]"); return; }
            manager.importUrl(parts[2], parts.length >= 4 ? dev.vibe.model.ModelKind.byId(parts[3]) : null);
        } else if ("download".equals(action)) {
            String name = joinParts(parts, 2, parts.length);
            dev.vibe.model.ModelCatalog.Entry entry = null;
            for (dev.vibe.model.ModelKind candidate : dev.vibe.model.ModelKind.values()) {
                if (entry == null) entry = manager.getCatalog().find(candidate, name);
            }
            if (entry == null) { say("§cNo catalog model named §f" + name + "§c. See §b.models list swords|players"); return; }
            if (manager.getToken() == null) { say("§cSet a token first: §b.models token <token>"); return; }
            // Sketchfab still serves models the token's account bought, even when they are not public downloads.
            if (!entry.downloadable) say("§e" + entry.name + " §7is not a free download; trying with your account's purchases.");
            if (!manager.download(entry)) say(entry.name + " is already downloading.");
        } else if ("downloadall".equals(action)) {
            if (kind == null) { say("Usage: §b.models downloadAll <swords|players>"); return; }
            if (manager.getToken() == null) { say("§cSet a token first: §b.models token <token>"); return; }
            say("Queued §b" + manager.downloadAll(kind) + " §7downloads.");
        } else if ("select".equals(action)) {
            if (kind == null || parts.length < 4) { say("Usage: §b.models select <swords|players> <name>"); return; }
            String name = joinParts(parts, 3, parts.length);
            dev.vibe.setting.ModeSetting setting = kind == dev.vibe.model.ModelKind.SWORDS ? module.getSwordModel() : module.getPlayerModel();
            module.refreshChoices();
            String match = null;
            for (String option : setting.getModes()) if (option.equalsIgnoreCase(name)) match = option;
            if (match == null) { say("§cUnknown model §f" + name); return; }
            setting.setValue(match);
            say("Selected §b" + match + (module.isEnabled() ? "" : " §7(enable CustomModelRenderer to see it)"));
        } else if ("reload".equals(action)) {
            manager.reload();
            module.refreshChoices();
            say("Reloaded custom models.");
        } else if ("openfolder".equals(action)) {
            if (module.openFolder(kind)) say("Opened the model folder.");
        } else {
            say("Usage: §b.models <info|list|token|import|download|downloadAll|select|reload|openFolder>");
        }
    }

    private void modelInfo(dev.vibe.module.impl.visual.CustomModelRendererModule module, dev.vibe.model.ModelKind kind, String name) {
        dev.vibe.model.CustomModelManager manager = module.getManager();
        String credit = manager.attribution(kind, name);
        say("§f" + kind.id + "§7: §b" + name + " §7(" + manager.status(kind, name) + ")" + (credit == null ? "" : " §8" + credit));
    }

    private void copyIgn() {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft.getSession() == null || minecraft.getSession().getUsername() == null
                || minecraft.getSession().getUsername().trim().isEmpty()) {
            say("§cNo in-game name is available.");
            return;
        }
        try {
            String name = minecraft.getSession().getUsername();
            Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(name), null);
            say("Copied §b" + name + " §7to the clipboard.");
        } catch (Exception ignored) {
            say("§cCould not access the system clipboard.");
        }
    }

    private void say(String text) {
        dev.vibe.chat.ClientChat.send(text);
    }

    private void addMatching(List<String> output, List<String> options, String needle) {
        for (String option : options) {
            if (option.toLowerCase().startsWith(needle.toLowerCase())) {
                output.add(option);
            }
        }
    }

    private void addMatchingTokens(List<String> output, String input, List<String> options, String needle) {
        for (String option : options) {
            if (option.toLowerCase().startsWith(needle.toLowerCase())) output.add(replaceLastToken(input, option));
        }
    }

    private Module findModule(String text) {
        if (text == null) return null;
        String trimmed = text.trim();
        Module exact = Vibe.getInstance().getModuleManager().getModule(trimmed);
        if (exact != null) return exact;
        String id = compact(trimmed);
        for (Module module : Vibe.getInstance().getModuleManager().getModules()) {
            if (module.getId().equalsIgnoreCase(id)) return module;
        }
        return null;
    }

    private String compact(String text) {
        return text == null ? "" : text.toLowerCase().replaceAll("[^a-z0-9]", "");
    }

    private String joinParts(String[] parts, int from, int to) {
        StringBuilder value = new StringBuilder();
        for (int i = from; i < to && i < parts.length; i++) {
            if (value.length() > 0) value.append(' ');
            value.append(parts[i]);
        }
        return value.toString();
    }

    private String replaceLastToken(String input, String replacement) {
        int end = input.length();
        int start = input.lastIndexOf(' ') + 1;
        return input.substring(0, start) + replacement;
    }

    private String join(List<String> values) {
        StringBuilder builder = new StringBuilder();
        for (String value : values) {
            if (builder.length() > 0) {
                builder.append("§7, §b");
            }
            builder.append(value);
        }
        return builder.toString();
    }
}
