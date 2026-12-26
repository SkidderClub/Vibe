package dev.vibe.fabric.module;

import java.util.List;
import java.util.Locale;

/** Display names and search terms are independent from persisted module/setting keys. */
public final class ModuleNames {
    private static final java.util.Map<String, String> DISPLAY = new java.util.concurrent.ConcurrentHashMap<>();
    private ModuleNames() { }

    public static String compact(String text) {
        var result = new StringBuilder();
        text.toLowerCase(Locale.ROOT).codePoints().filter(Character::isLetterOrDigit).forEach(result::appendCodePoint);
        return result.toString();
    }

    public static String display(String original) {
        if (original == null) return null;
        return DISPLAY.computeIfAbsent(original, ModuleNames::format);
    }

    private static String format(String original) {
        return switch (compact(original)) {
            case "killaura" -> "Kill Aura";
            case "aiaura" -> "AI Aura";
            case "aiaurav2" -> "AI Aura V2";
            case "leftclicker" -> "Left Clicker";
            case "fullbright" -> "Full Bright";
            case "killsay" -> "Kill Say";
            case "localgrim" -> "LocalGrim";
            default -> original.replaceAll("(?<=[a-z0-9])(?=[A-Z])", " ")
                    .replaceAll("(?<=[A-Z])(?=[A-Z][a-z])", " ");
        };
    }

    public static List<String> aliases(String name) {
        return switch (compact(name)) {
            case "killaura" -> List.of("Aura");
            case "leftclicker" -> List.of("Autoclicker", "Clicker", "Triggerbot");
            case "scaffold" -> List.of("Blockfly");
            default -> List.of();
        };
    }

    /** Lower scores rank first. Short queries require a real substring. */
    public static int match(String text, String query) {
        String haystack = compact(text), needle = compact(query);
        if (needle.isEmpty()) return 0;
        if (haystack.equals(needle)) return 0;
        if (haystack.startsWith(needle)) return 1;
        if (haystack.contains(needle)) return 2;
        if (needle.length() < 4) return Integer.MAX_VALUE;
        int allowed = needle.length() < 8 ? 1 : 2;
        int best = distance(haystack, needle);
        for (String word : text.split("\\s+")) best = Math.min(best, distance(compact(word), needle));
        return best <= allowed ? 5 + best : Integer.MAX_VALUE;
    }

    // Optimal-string-alignment distance also accepts an adjacent transposition.
    private static int distance(String a, String b) {
        if (Math.abs(a.length() - b.length()) > 2) return 3;
        int[][] d = new int[a.length() + 1][b.length() + 1];
        for (int i = 0; i <= a.length(); i++) d[i][0] = i;
        for (int j = 0; j <= b.length(); j++) d[0][j] = j;
        for (int i = 1; i <= a.length(); i++) for (int j = 1; j <= b.length(); j++) {
            d[i][j] = Math.min(Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1),
                    d[i - 1][j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
            if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1))
                d[i][j] = Math.min(d[i][j], d[i - 2][j - 2] + 1);
        }
        return d[a.length()][b.length()];
    }

    public static int nameScore(Modules.Module module, String query) {
        int score = match(module.name(), query);
        for (String alias : module.aliases()) score = Math.min(score, match(alias, query));
        return score;
    }

    public static int score(Modules.Module module, String query) {
        int score = nameScore(module, query);
        if (score != Integer.MAX_VALUE) return score;
        int setting = Integer.MAX_VALUE;
        for (var option : module.options()) {
            setting = Math.min(setting, match(option.label(), query));
            for (String choice : option.choices()) setting = Math.min(setting, match(choice, query));
        }
        return setting == Integer.MAX_VALUE ? setting : 20 + setting;
    }
}
