package dev.vibe.fabric.command;

import dev.vibe.fabric.module.SettingKeys;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Parsing, validation, and tab suggestions for direct .<module> <setting> [value] commands. */
public final class FabricSettingCommands {
    private FabricSettingCommands() { }

    public record Result(boolean changed, String message) { }

    public static Result apply(Module module, String payload) {
        String text = payload == null ? "" : payload.trim();
        String id = compact(module.name());
        if (text.isEmpty()) {
            return error("Usage: §b." + id + " <setting> [value]§7. Omit the value to toggle a boolean. Settings: §b" + settingNames(module));
        }
        String[] words = text.split("\\s+");
        Match match = findSetting(module, words);
        if (match != null) {
            Option option = match.option;
            String value = join(words, match.words, words.length);
            if (option.ranged()) return range(option, value, module);
            if (option.multi()) return multi(option, value, module);
            String label = module.name() + " §8» §f" + option.label();
            if (isToggle(option)) {
                boolean current = option.on();
                Boolean next = value.isEmpty() ? !current : parseBoolean(value, current);
                if (next == null) return error("§cExpected true/false, on/off, or toggle for " + option.label() + ".");
                if (current == next) return unchanged(label, next ? "enabled" : "disabled");
                option.set(next ? "On" : "Off");
                return changed(label, option.on() ? "enabled" : "disabled");
            }
            if (value.isEmpty()) {
                return error("§cMissing value for " + option.label() + ". Usage: §b." + id + " " + option.label() + " <value>");
            }
            if (option.numeric()) {
                Double next = parseNumber(value);
                if (next == null) return error("§cExpected a finite number for " + option.label() + ".");
                if (next < option.minimum() || next > option.maximum()) {
                    return error("§c" + option.label() + " must be between " + format(option.minimum()) + " and " + format(option.maximum()) + ".");
                }
                String old = option.value();
                option.set(format(next));
                return old.equals(option.value()) ? unchanged(label, option.value()) : changed(label, option.value());
            }
            if (option.color()) {
                String old = option.value();
                String preset = findChoice(option.choices(), value);
                if (preset != null) {
                    option.set(preset);
                    return old.equals(option.value()) ? unchanged(label, option.value()) : changed(label, option.value());
                }
                String hex = value.startsWith("#") ? value : "#" + value;
                if (!(hex.matches("#[0-9A-Fa-f]{6}") || (option.hasOpacity() && hex.matches("#[0-9A-Fa-f]{8}")))) {
                    return error("§cExpected #RRGGBB" + (option.hasOpacity() ? " or #RRGGBBAA" : "") + " for " + option.label() + ".");
                }
                option.set(hex.toUpperCase(Locale.ROOT));
                return old.equals(option.value()) ? unchanged(label, option.value()) : changed(label, option.value());
            }
            if (!option.choices().isEmpty()) {
                String choice = findChoice(option.choices(), value);
                if (choice == null) {
                    return error("§cUnknown mode for " + option.label() + ". Choose: §b" + String.join(", ", option.choices()));
                }
                if (option.value().equals(choice)) return unchanged(label, choice);
                option.set(choice);
                return changed(label, option.value());
            }
            if (option.editableText() || option.text()) {
                String next = "\"\"".equals(value) ? "" : value;
                if (option.editableText() && next.length() > option.maxLength()) {
                    return error("§c" + option.label() + " is limited to " + option.maxLength() + " characters.");
                }
                if (next.equals(option.value())) return unchanged(label, next.isEmpty() ? "empty" : next);
                option.set(next);
                return changed(label, next.isEmpty() ? "empty" : next);
            }
            return error("§cThis setting cannot be changed with a chat command.");
        }
        if ("min".equalsIgnoreCase(words[0]) || "max".equalsIgnoreCase(words[0])) {
            Option only = null;
            for (Option option : module.options()) {
                if (option.ranged()) {
                    if (only != null) {
                        return error("§cSeveral ranges exist. Use §b." + id + " <range setting> <min|max> <value>§c.");
                    }
                    only = option;
                }
            }
            if (only != null) return range(only, text, module);
        }
        Option owner = null;
        String selected = null;
        for (Option option : module.options()) {
            if (!option.multi()) continue;
            String candidate = findChoice(option.choices(), text);
            if (candidate != null) {
                if (owner != null) {
                    return error("§cThat option belongs to multiple settings. Use §b." + id + " <setting> " + candidate + "§c.");
                }
                owner = option;
                selected = candidate;
            }
        }
        if (owner != null) return toggleOption(module, owner, selected, null);
        return error("§cUnknown setting or option for " + module.name() + ". Settings: §b" + settingNames(module));
    }

    public static List<String> suggestions(Module module, String input, String payload) {
        List<String> result = new ArrayList<>();
        String trimmed = payload.trim();
        String prefix = input.substring(0, input.length() - payload.length());
        String[] words = trimmed.isEmpty() ? new String[0] : trimmed.split("\\s+");
        boolean afterSpace = !payload.isEmpty() && Character.isWhitespace(payload.charAt(payload.length() - 1));
        Match match = findSetting(module, words);
        if (match != null && (match.words < words.length || afterSpace)) {
            Option option = match.option;
            String valuePrefix = join(words, match.words, words.length);
            String base = prefix + option.label() + " ";
            if (option.ranged()) {
                String[] rangeWords = valuePrefix.isEmpty() ? new String[0] : valuePrefix.split("\\s+");
                if (rangeWords.length == 0 || (rangeWords.length == 1 && !afterSpace)) {
                    addOptions(result, base, valuePrefix, List.of("min", "max"));
                } else {
                    addOptions(result, base + rangeWords[0] + " ", rangeWords.length > 1 ? rangeWords[1] : "",
                            List.of(format(option.minimum()), format(option.maximum())));
                }
            } else if (option.multi()) {
                addOptions(result, base, valuePrefix, option.choices());
            } else if (isToggle(option)) {
                addOptions(result, base, valuePrefix, List.of("true", "false", "toggle"));
            } else if (option.numeric()) {
                addOptions(result, base, valuePrefix, List.of(format(option.minimum()), format(option.maximum())));
            } else if (option.color()) {
                if (!option.choices().isEmpty()) addOptions(result, base, valuePrefix, option.choices());
                if (result.isEmpty()) result.add(base + option.value());
            } else if (!option.choices().isEmpty()) {
                addOptions(result, base, valuePrefix, option.choices());
            }
            return result;
        }
        for (Option option : module.options()) {
            if (option.widget() == null && compact(option.label()).startsWith(compact(trimmed))) result.add(prefix + option.label());
        }
        int ranges = 0;
        Option onlyRange = null;
        for (Option option : module.options()) {
            if (option.ranged()) {
                ranges++;
                onlyRange = option;
            }
        }
        if (ranges == 1) addOptions(result, prefix, trimmed, List.of("min", "max"));
        if (ranges == 1 && words.length >= 1 && ("min".equalsIgnoreCase(words[0]) || "max".equalsIgnoreCase(words[0]))
                && (afterSpace || words.length > 1)) {
            addOptions(result, prefix + words[0] + " ", words.length > 1 ? words[1] : "",
                    List.of(format(onlyRange.minimum()), format(onlyRange.maximum())));
        }
        for (Option option : module.options()) {
            if (option.multi()) addOptions(result, prefix, trimmed, option.choices());
        }
        return result;
    }

    public static boolean isToggle(Option option) {
        var choices = option.choices();
        return !option.numeric() && !option.multi() && !option.color()
                && choices.size() == 2 && "Off".equals(choices.get(0)) && "On".equals(choices.get(1));
    }

    private static Result range(Option range, String text, Module module) {
        String[] parts = text.trim().split("\\s+");
        if (parts.length != 2 || !("min".equalsIgnoreCase(parts[0]) || "max".equalsIgnoreCase(parts[0]))) {
            return error("Usage: §b." + compact(module.name()) + " " + range.label() + " <min|max> <value>");
        }
        Double next = parseNumber(parts[1]);
        if (next == null) return error("§cExpected a finite number for " + range.label() + ".");
        if (next < range.minimum() || next > range.maximum()) {
            return error("§c" + range.label() + " must be between " + format(range.minimum()) + " and " + format(range.maximum()) + ".");
        }
        double oldMin = range.lower(), oldMax = range.upper();
        double newMin = "min".equalsIgnoreCase(parts[0]) ? next : oldMin;
        double newMax = "max".equalsIgnoreCase(parts[0]) ? next : oldMax;
        if (newMin > newMax) {
            if ("min".equalsIgnoreCase(parts[0])) newMax = newMin;
            else newMin = newMax;
        }
        range.set(format(newMin) + ";" + format(newMax));
        String label = module.name() + " §8» §f" + range.label();
        String current = format(range.lower()) + "–" + format(range.upper());
        return oldMin == range.lower() && oldMax == range.upper() ? unchanged(label, current) : changed(label, current);
    }

    private static Result multi(Option option, String value, Module module) {
        String optionText = value;
        Boolean desired = null;
        int last = value.lastIndexOf(' ');
        if (last > 0) {
            String state = value.substring(last + 1);
            if ("true".equalsIgnoreCase(state) || "false".equalsIgnoreCase(state)
                    || "on".equalsIgnoreCase(state) || "off".equalsIgnoreCase(state)) {
                desired = parseBoolean(state, false);
                optionText = value.substring(0, last);
            }
        }
        String choice = findChoice(option.choices(), optionText);
        if (choice == null) {
            return error("§cUnknown option for " + option.label() + ". Choose: §b" + String.join(", ", option.choices()));
        }
        return toggleOption(module, option, choice, desired);
    }

    private static Result toggleOption(Module module, Option option, String choice, Boolean desired) {
        boolean current = option.selected(choice);
        String label = module.name() + " §8» §f" + option.label() + " / " + choice;
        if (desired != null && current == desired) return unchanged(label, current ? "enabled" : "disabled");
        option.toggle(choice);
        return changed(label, option.selected(choice) ? "enabled" : "disabled");
    }

    /** The setting or single choice that a bind command names. */
    static SettingKeys.Target keyTarget(Module module, String text) {
        for (Option option : module.options()) {
            if (compact(option.label()).equals(compact(text)) && SettingKeys.bindable(option, null)) return new SettingKeys.Target(option, null);
            for (String choice : option.choices())
                if (compact(option.label() + choice).equals(compact(text)) && SettingKeys.bindable(option, choice)) return new SettingKeys.Target(option, choice);
        }
        for (Option option : module.options()) {
            String choice = option.multi() ? findChoice(option.choices(), text) : null;
            if (choice != null) return new SettingKeys.Target(option, choice);
        }
        return null;
    }

    private static Match findSetting(Module module, String[] words) {
        Match best = null;
        for (Option option : module.options()) {
            if (option.widget() != null) continue;
            for (int count = 1; count <= words.length; count++) {
                if (compact(join(words, 0, count)).equals(compact(option.label()))
                        && (best == null || count > best.words)) {
                    best = new Match(option, count);
                }
            }
        }
        return best;
    }

    private record Match(Option option, int words) { }

    private static Double parseNumber(String text) {
        try {
            double value = Double.parseDouble(text);
            return Double.isFinite(value) ? value : null;
        } catch (NumberFormatException ignored) { return null; }
    }

    private static Boolean parseBoolean(String value, boolean current) {
        if ("toggle".equalsIgnoreCase(value)) return !current;
        if ("true".equalsIgnoreCase(value) || "on".equalsIgnoreCase(value) || "yes".equalsIgnoreCase(value) || "1".equals(value)) return true;
        if ("false".equalsIgnoreCase(value) || "off".equalsIgnoreCase(value) || "no".equalsIgnoreCase(value) || "0".equals(value)) return false;
        return null;
    }

    private static String findChoice(List<String> choices, String text) {
        for (String choice : choices) {
            if (choice.equalsIgnoreCase(text) || compact(choice).equals(compact(text))) return choice;
        }
        return null;
    }

    static String compact(String text) {
        return text == null ? "" : text.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    private static String format(double number) {
        return java.math.BigDecimal.valueOf(Math.round(number * 1_000_000d), 6).stripTrailingZeros().toPlainString();
    }

    private static String join(String[] words, int from, int to) {
        StringBuilder result = new StringBuilder();
        for (int i = from; i < to && i < words.length; i++) {
            if (!result.isEmpty()) result.append(' ');
            result.append(words[i]);
        }
        return result.toString();
    }

    private static String settingNames(Module module) {
        List<String> names = new ArrayList<>();
        for (Option option : module.options()) if (option.widget() == null) names.add(option.label());
        return names.isEmpty() ? "none" : String.join(", ", names);
    }

    private static void addOptions(List<String> output, String prefix, String needle, List<String> choices) {
        for (String choice : choices) {
            if (compact(choice).startsWith(compact(needle))) output.add(prefix + choice);
        }
    }

    private static Result error(String message) { return new Result(false, message); }
    private static Result changed(String label, String value) { return new Result(true, "§aChanged §f" + label + " §7to §b" + value + "§7."); }
    private static Result unchanged(String label, String value) { return new Result(false, "§eNo change: §f" + label + " §7is already §b" + value + "§7."); }
}
