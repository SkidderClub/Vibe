package dev.vibe.fabric.module;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * Keys for single settings, next to the key of their module. A switch flips, a mode goes to its next value,
 * one choice of a list is picked directly and an action runs.
 */
public final class SettingKeys {
    /** A null choice means the setting itself. */
    public record Target(Option option, String choice) { }
    public record Bound(Module module, Target target, InputConstants.Key key) {
        public String name() {
            var option = target.option;
            return module.name() + " " + option.label() + (target.choice == null ? "" : " " + target.choice);
        }
    }

    private static final Map<Target, InputConstants.Key> KEYS = new LinkedHashMap<>();
    private static final ArrayDeque<InputConstants.Key> PRESSED = new ArrayDeque<>();
    private static Target capturing;

    private SettingKeys() { }

    /** Values that are typed or dragged have nothing a single press could do. */
    public static boolean bindable(Option option, String choice) {
        if (option.action()) return choice == null;
        if (option.numeric() || option.color() || option.editableText() || option.choices().isEmpty()) return false;
        return choice == null ? !option.multi() : option.choices().contains(choice);
    }

    public static InputConstants.Key key(Option option, String choice) {
        var key = KEYS.get(new Target(option, choice));
        return key != null ? key : option.action() ? option.initialKey() : InputConstants.UNKNOWN;
    }

    public static void set(Target target, InputConstants.Key key) {
        if (!bindable(target.option, target.choice)) return;
        if (key.equals(InputConstants.UNKNOWN) && !target.option.action()) KEYS.remove(target);
        else KEYS.put(target, key);
    }

    public static void clear(InputConstants.Key key, Modules modules) {
        for (var bound : bound(modules)) if (bound.key.equals(key)) set(bound.target, InputConstants.UNKNOWN);
    }

    /** The setting that takes the next key, or null. */
    public static Target capturing() { return capturing; }
    public static void capture(Target target) { capturing = target; }

    public static String label(Option option, String choice) {
        if (capturing != null && capturing.option == option && java.util.Objects.equals(capturing.choice, choice)) return "Press a key";
        var key = key(option, choice);
        return key.equals(InputConstants.UNKNOWN) ? "Unbound" : key.getDisplayName().getString();
    }

    /** What a menu writes behind the name of a setting or choice. Actions show their key as the value instead. */
    public static String tag(Option option, String choice) {
        if (option.action()) return "";
        String label = label(option, choice);
        return label.equals("Unbound") ? "" : "[" + label + "]";
    }

    /** Every action, and every other setting that has a key. */
    public static List<Bound> bound(Modules modules) {
        var result = new ArrayList<Bound>();
        for (Module module : modules.all) for (Option option : module.options()) {
            if (option.action()) result.add(new Bound(module, new Target(option, null), key(option, null)));
            else KEYS.forEach((target, key) -> { if (target.option == option) result.add(new Bound(module, target, key)); });
        }
        return result;
    }

    /** Called for every press that reaches the game and not a screen. */
    public static void press(InputConstants.Key key) { if (PRESSED.size() < 16) PRESSED.add(key); }

    /** Runs the presses since the last tick. The callback gets every setting that changed. */
    public static void tick(Modules modules, boolean playing, BiConsumer<Module, Target> changed) {
        if (!playing) PRESSED.clear();
        while (!PRESSED.isEmpty()) {
            var key = PRESSED.poll();
            for (var bound : bound(modules)) {
                var option = bound.target.option;
                if (!bound.key.equals(key) || !option.visible()) continue;
                if (option.action()) {
                    option.run();
                    continue;
                }
                String before = option.value();
                if (bound.target.choice == null) option.adjust(1);
                else option.toggle(bound.target.choice);
                if (!option.value().equals(before)) changed.accept(bound.module, bound.target);
            }
        }
    }

    /** Changes whenever a setting gets another key. */
    public static int stamp() { return KEYS.hashCode(); }

    /** @param previous the last saved keys, whose entries stay while the extension with their setting is missing */
    public static JsonArray save(Module module, JsonElement previous) {
        var result = new JsonArray();
        if (previous instanceof JsonArray entries) for (var element : entries) {
            if (!(element instanceof JsonObject data) || !data.has("setting")) continue;
            String setting = data.get("setting").getAsString();
            String choice = data.has("choice") ? data.get("choice").getAsString() : null;
            if (module.options().stream().noneMatch(option -> option.label().equals(setting) && bindable(option, choice))) result.add(data.deepCopy());
        }
        for (Option option : module.options()) {
            if (option.action()) result.add(entry(option, null, key(option, null)));
            else KEYS.forEach((target, key) -> { if (target.option == option) result.add(entry(option, target.choice, key)); });
        }
        return result;
    }

    private static JsonObject entry(Option option, String choice, InputConstants.Key key) {
        var data = new JsonObject();
        data.addProperty("setting", option.label());
        if (choice != null) data.addProperty("choice", choice);
        data.addProperty("key", key.equals(InputConstants.UNKNOWN) ? "none" : key.getName());
        return data;
    }

    /** Replaces the keys of a module. A profile from before setting keys leaves them alone. */
    public static void load(Module module, JsonElement saved, java.util.function.Function<String, InputConstants.Key> parse) {
        if (!(saved instanceof JsonArray entries)) return;
        for (Option option : module.options()) KEYS.keySet().removeIf(target -> target.option == option);
        for (var element : entries) {
            if (!(element instanceof JsonObject data) || !data.has("setting") || !data.has("key")) continue;
            String choice = data.has("choice") ? data.get("choice").getAsString() : null;
            var key = parse.apply(data.get("key").getAsString());
            if (key == null) continue;
            for (Option option : module.options())
                if (option.label().equals(data.get("setting").getAsString())) set(new Target(option, choice), key);
        }
    }
}
