package dev.vibe.extension.custommodels;

import static dev.vibe.fabric.command.FabricCommands.say;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.extension.ChatCommand;
import dev.vibe.model.ModelCatalog;
import dev.vibe.model.ModelKind;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** .models, with the actions of Vibe Legacy. */
final class ModelCommand implements ChatCommand {
    private static final List<String> ACTIONS = List.of("info", "list", "token", "import", "download", "downloadAll", "select", "reload", "openFolder");
    private static final String USAGE = "§b.models <" + String.join("|", ACTIONS) + ">";
    private static final List<String> KINDS = List.of("swords", "players");
    private final FabricModels models;

    ModelCommand(FabricModels models) { this.models = models; }

    @Override public List<String> names() { return List.of(".models", ".model"); }
    @Override public String help() { return "<" + String.join("|", ACTIONS) + ">§7: custom models and Sketchfab downloads"; }

    @Override public void run(String[] parts, String message) {
        var manager = models.manager;
        var settings = models.settings;
        String action = parts.length < 2 ? "info" : parts[1].toLowerCase(Locale.ROOT);
        ModelKind kind = parts.length >= 3 ? ModelKind.byId(parts[2]) : null;
        switch (action) {
            case "info" -> {
                say("Custom Models is " + (settings.module.active() ? "§aenabled" : "§cdisabled") + "§7, Sketchfab token "
                        + (manager.getToken() == null ? "§cnot set" : "§aset") + "§7.");
                for (ModelKind shown : ModelKind.values()) info(shown);
                say(USAGE);
            }
            case "list" -> {
                for (ModelKind listed : ModelKind.values()) if (kind == null || kind == listed) list(listed, kind != null);
            }
            case "token" -> {
                if (parts.length < 3) {
                    say("Usage: §b.models token <Sketchfab API token|clear>§7. Find it at sketchfab.com under Settings, Password & API.");
                    return;
                }
                try {
                    manager.setToken("clear".equalsIgnoreCase(parts[2]) ? null : parts[2]);
                    say(manager.getToken() == null ? "Removed the Sketchfab token."
                            : "Saved the Sketchfab token outside your configs. Selected models download now.");
                } catch (IOException error) {
                    say("§cCould not save the token: " + error.getMessage());
                }
            }
            case "import" -> {
                if (parts.length < 3) say("Usage: §b.models import <Sketchfab model or collection link> [swords|players]");
                else manager.importUrl(parts[2], parts.length >= 4 ? ModelKind.byId(parts[3]) : null);
            }
            case "download" -> download(rest(parts, 2));
            case "downloadall" -> {
                if (kind == null) say("Usage: §b.models downloadAll <swords|players>");
                else if (manager.getToken() == null) say("§cSet a token first: §b.models token <token>");
                else say("Queued §b" + manager.downloadAll(kind) + " §7downloads.");
            }
            case "select" -> select(kind, parts);
            case "reload" -> models.reload();
            case "openfolder" -> models.openFolder(kind);
            default -> say("Usage: " + USAGE);
        }
    }

    private void info(ModelKind kind) {
        String name = models.settings.selection(kind).getValue(), credit = models.manager.attribution(kind, name);
        if (!models.settings.shows(kind)) say("§f" + kind.id + "§7: vanilla");
        else say("§f" + kind.id + "§7: §b" + name + " §7(" + models.manager.status(kind, name) + ")" + (credit == null ? "" : " §8" + credit));
    }

    private void list(ModelKind kind, boolean all) {
        var manager = models.manager;
        var local = manager.localModels(kind).keySet();
        var missing = manager.getCatalog().entries(kind).stream().filter(entry -> !manager.isLocal(kind, entry.name)).toList();
        long downloadable = missing.stream().filter(entry -> entry.downloadable).count();
        say("§f" + kind.id + "§7: " + (local.isEmpty() ? "no local models" : "§b" + String.join("§7, §b", local))
                + "§7, " + downloadable + " downloadable, " + (missing.size() - downloadable) + " not downloadable on Sketchfab");
        if (all) for (var entry : missing)
            say((entry.downloadable ? "§a[download] " : "§8[locked] ") + "§f" + entry.name + " §8(" + entry.license + ", " + entry.faces + " faces)");
    }

    private void download(String name) {
        var manager = models.manager;
        ModelCatalog.Entry entry = null;
        for (ModelKind kind : ModelKind.values()) if (entry == null) entry = manager.getCatalog().find(kind, name);
        if (entry == null) say("§cNo catalog model named §f" + name + "§c. See §b.models list swords|players");
        else if (manager.getToken() == null) say("§cSet a token first: §b.models token <token>");
        else {
            // Sketchfab still serves models the token's account bought, even when they are not public downloads.
            if (!entry.downloadable) say("§e" + entry.name + " §7is not a free download; trying with your account's purchases.");
            if (!manager.download(entry)) say(entry.name + " is already downloading.");
        }
    }

    private void select(ModelKind kind, String[] parts) {
        if (kind == null || parts.length < 4) {
            say("Usage: §b.models select <swords|players> <name|vanilla>");
            return;
        }
        var settings = models.settings;
        String name = rest(parts, 3);
        if (name.equalsIgnoreCase("vanilla") || name.equalsIgnoreCase("none")) {
            settings.enable(kind, false);
            VibeFabric.saveSettings();
            say("Reset §b" + kind.id + " §7to vanilla.");
            return;
        }
        models.manager.rescan();
        settings.refresh();
        var setting = settings.selection(kind);
        String match = null;
        for (String option : setting.getModes()) if (option.equalsIgnoreCase(name)) match = option;
        if (match == null) {
            say("§cUnknown model §f" + name);
            return;
        }
        setting.setValue(match);
        settings.enable(kind, true);
        VibeFabric.saveSettings();
        say("Selected §b" + match + (settings.module.active() ? "" : " §7(enable Custom Models to see it)"));
    }

    @Override public List<String> suggestions(String[] parts, String input) {
        String action = parts.length < 2 ? "" : parts[1].toLowerCase(Locale.ROOT);
        ModelKind kind = parts.length < 3 ? null : ModelKind.byId(parts[2]);
        var results = new ArrayList<String>();
        if (parts.length == 2) match(results, input, parts[1], ACTIONS);
        else if (action.equals("download")) {
            var names = new ArrayList<String>();
            for (ModelKind listed : ModelKind.values()) for (var entry : models.manager.getCatalog().entries(listed))
                if (!models.manager.isLocal(listed, entry.name)) names.add(entry.name);
            match(results, input, rest(parts, 2), names);
        } else if (action.equals("select") && kind != null && parts.length >= 4) {
            var names = new ArrayList<>(List.of("vanilla"));
            names.addAll(models.manager.choices(kind));
            match(results, input, rest(parts, 3), names);
        } else if (parts.length == 3 && List.of("list", "downloadall", "select", "openfolder").contains(action)
                || parts.length == 4 && action.equals("import")) match(results, input, parts[parts.length - 1], KINDS);
        else if (parts.length == 3 && action.equals("token")) match(results, input, parts[2], List.of("clear"));
        return results;
    }

    private static void match(List<String> results, String input, String typed, List<String> values) {
        String prefix = input.substring(0, input.length() - typed.length());
        for (String value : values) if (value.regionMatches(true, 0, typed, 0, typed.length())) results.add(prefix + value);
    }

    private static String rest(String[] parts, int from) {
        return from >= parts.length ? "" : String.join(" ", Arrays.copyOfRange(parts, from, parts.length));
    }
}
