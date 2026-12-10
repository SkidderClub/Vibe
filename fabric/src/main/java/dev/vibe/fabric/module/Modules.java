package dev.vibe.fabric.module;

import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

/** The first set of Vibe modules registered for the Fabric client. */
public final class Modules {
    public static final List<String> CATEGORIES = List.of("Combat", "Visual", "Movement", "World", "Meme", "Client", "Scripts");

    public final Option theme = Option.choice("Theme", "Lavalamp", "Lavalamp", "Vibe", "Skeet", "Wurst");
    public final Module clickGui = new Module("ClickGUI", "Client", "Select the ClickGUI theme.", null, List.of(theme));
    public final Option correction = Option.choice("Correct Movement", "Silent", "Silent", "Direct", "Off");
    public final Option smoothReturn = Option.toggle("Smooth Back Rotate", true);
    public final Option returnSpeed = Option.number("Return Speed", 45, 5, 180, 5);
    public final Module moveFix = toggle("MoveFix", "Movement", "Keeps movement aligned with requested rotations.",
            true, correction, smoothReturn, returnSpeed);
    public final Esp players = new Esp("ESP", "Highlights nearby players.", "Cyan");
    public final Esp chests = new Esp("ChestESP", "Highlights nearby chests and ender chests.", "Gold");
    public final Module noBob = toggle("NoBob", "Visual", "Disables walking camera bob.", false);
    public final Module noHurtCam = toggle("NoHurtCam", "Visual", "Disables hurt camera tilt.", false);
    public final Option lightStrength = Option.number("Strength", 100, 10, 100, 10);
    public final Module fullbright = toggle("FullBright", "Visual", "Brightens the world through the native lightmap.", false, lightStrength);
    public final List<Module> all = List.of(players.module, chests.module, noBob, noHurtCam, fullbright, moveFix, clickGui);

    public void visitSettings(Consumer<SettingRef> visitor) {
        for (Module module : all) {
            if (module.enabled() != null) visitor.accept(new SettingRef(module.key() + ".enabled", module.enabled()));
            for (Option option : module.options()) {
                visitor.accept(new SettingRef(module.key() + "." + key(option.label()), option));
            }
        }
    }

    private static Module toggle(String name, String category, String description, boolean enabled, Option... options) {
        return new Module(name, category, description, Option.toggle("Enabled", enabled), List.of(options));
    }

    private static String key(String label) {
        return label.toLowerCase(Locale.ROOT).replace(' ', '_');
    }

    public record SettingRef(String key, Option option) {
        public void read(Properties data) { option.set(data.getProperty(key, option.value())); }
        public void write(Properties data) { data.setProperty(key, option.value()); }
    }

    public record Module(String name, String category, String description, Option enabled, List<Option> options) {
        public String key() { return Modules.key(name); }
        public boolean active() { return enabled != null && enabled.on(); }
    }

    public static final class Esp {
        public final Option range = Option.number("Range", 48, 8, 96, 4);
        public final Option style = Option.choice("Style", "Outline", "Outline", "Fill", "Both");
        public final Option color;
        public final Option throughWalls = Option.toggle("Through Walls", false);
        public final Module module;

        private Esp(String name, String description, String defaultColor) {
            color = Option.choice("Color", defaultColor, "Cyan", "Gold", "Red", "Violet", "White", "Rainbow");
            module = toggle(name, "Visual", description, false, range, style, color, throughWalls);
        }
    }

    public static final class Option {
        private final String label;
        private final UnaryOperator<String> normalize;
        private final List<String> choices;
        private final int step;
        private volatile String value;

        private Option(String label, String value, UnaryOperator<String> normalize, List<String> choices, int step) {
            this.label = label;
            this.value = value;
            this.normalize = normalize;
            this.choices = choices;
            this.step = step;
        }

        public static Option choice(String label, String initial, String... values) {
            List<String> choices = List.of(values);
            return new Option(label, initial, value -> choices.contains(value) ? value : initial, choices, 0);
        }

        public static Option toggle(String label, boolean initial) {
            return choice(label, initial ? "On" : "Off", "Off", "On");
        }

        public static Option number(String label, int initial, int min, int max, int step) {
            return new Option(label, Integer.toString(initial), value -> {
                try { return Integer.toString(Math.clamp(Integer.parseInt(value), min, max)); }
                catch (NumberFormatException ignored) { return Integer.toString(initial); }
            }, List.of(), step);
        }

        public String label() { return label; }
        public String value() { return value; }
        public boolean on() { return "On".equals(value); }
        public int number() { return Integer.parseInt(value); }
        public boolean numeric() { return step != 0; }
        public void set(String value) { this.value = normalize.apply(value); }

        public void adjust(int direction) {
            if (numeric()) set(Integer.toString(number() + step * direction));
            else set(choices.get(Math.floorMod(choices.indexOf(value) + direction, choices.size())));
        }
    }
}
