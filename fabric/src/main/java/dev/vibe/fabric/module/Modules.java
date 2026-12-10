package dev.vibe.fabric.module;

import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;
import dev.vibe.setting.NumberSetting;
import dev.vibe.setting.RangeSetting;
import dev.vibe.setting.MultiSelectSetting;

/** The first set of Vibe modules registered for the Fabric client. */
public final class Modules {
    public static final List<String> CATEGORIES = List.of("Combat", "Visual", "Movement", "World", "Meme", "Client", "Scripts");

    public final Option menuBackground = Option.choice("Background", "Prestige", "Prestige", "Blue Fog", "Galaxy",
            "Purple Water", "Retrowave", "Liquid Lava", "Bubbles", "Panorama");
    public final Option menuStyle = Option.choice("Style", "Lavalamp", "Lavalamp", "Minimalistic", "Skeet");
    public final Option menuColor = Option.choice("Accent", "Automatic", "Automatic", "Ozean", "Lavender", "Mint", "Rose", "Amber", "Graphite");
    public final Option menuColorMode = Option.choice("Color", "Solid", "Solid", "Fade", "Rainbow");
    public final List<Option> menu = List.of(menuBackground, menuStyle, menuColor, menuColorMode);

    public final Option theme = Option.choice("Theme", "Lavalamp", "Lavalamp", "Skeet", "Wurst",
            "Futuristic", "NeverLose", "Augustus", "Xanax", "PacketV3", "Novoline", "SuizideX", "Breeze", "Diablo", "Adjust", "Fan");
    public final Option moduleSorting = Option.choice("Module Sorting", "Normal", "Normal", "Alphabetic");
    public final Option breezePalette = Option.choice("Breeze Theme", "Default", "Default", "Fancy", "Silence",
            "Flarial", "Leaf", "Pink", "Quantum", "Hello Kitty").when(() -> theme.value().equals("Breeze"));
    public final Option novolineColor = Option.color("Novoline Color", "#8A76FA").when(() -> theme.value().equals("Novoline"));
    public final Option suizideDark = Option.toggle("SuizideX Dark Mode", false).when(() -> theme.value().equals("SuizideX"));
    public final Option suizideColor = Option.color("SuizideX Color", "#FF5038").when(() -> theme.value().equals("SuizideX"));
    public final Option suizideFade = Option.color("SuizideX Fade Color", "#E91476").when(() -> theme.value().equals("SuizideX"));
    public final Option packetMode = Option.choice("Packet Color Mode", "Fade", "Fade", "Static", "Rainbow").when(() -> theme.value().equals("PacketV3"));
    public final Option packetColor = Option.color("Packet Color", "#00B9DF").when(() -> packetMode.visible() && !packetMode.value().equals("Rainbow"));
    public final Option packetFade = Option.color("Packet Fade Color", "#4149CE").when(() -> packetMode.visible() && packetMode.value().equals("Fade"));
    public final Option hiddenArray = Option.text("Hidden Array List Modules", "").when(() -> false);
    public final Option interfaceLanguage = Option.choice("Language", "English",
            dev.vibe.language.LanguageManager.languages().toArray(String[]::new));
    public final Module language = new Module("Language", "Client", "Choose Vibe's interface language", null,
            List.of(interfaceLanguage));
    public final Module clickGui = new Module("ClickGUI", "Client", "Select the ClickGUI theme.", null,
            List.of(theme, moduleSorting, breezePalette, novolineColor, suizideDark, suizideColor, suizideFade,
                    packetMode, packetColor, packetFade, hiddenArray));

    public boolean arrayVisible(Module module) {
        return !List.of(hiddenArray.value().split(",")).contains(module.key());
    }

    public void toggleArrayVisibility(Module module) {
        var hidden = new java.util.LinkedHashSet<>(List.of(hiddenArray.value().split(",")));
        hidden.remove("");
        if (!hidden.remove(module.key())) hidden.add(module.key());
        hiddenArray.set(String.join(",", hidden));
    }
    public final Option correction = Option.choice("Correct Movement", "Silent", "Silent", "Direct", "Off");
    public final Option smoothReturn = Option.toggle("Smooth Back Rotate", true);
    public final Option returnSpeed = Option.number("Return Speed", 45, 5, 180, 5);
    public final Module moveFix = toggle("MoveFix", "Movement", "Keeps movement aligned with requested rotations.",
            true, correction, smoothReturn, returnSpeed);
    public final Esp players = new Esp("ESP", "Highlights nearby players.", "Cyan");
    public final Esp chests = new Esp("ChestESP", "Highlights nearby chests and ender chests.", "Gold");
    public final Esp items = new Esp("ItemESP", "Highlights nearby dropped items.", "Violet");
    public final Module noBob = toggle("NoBob", "Visual", "Disables walking camera bob.", false);
    public final Module noHurtCam = toggle("NoHurtCam", "Visual", "Disables hurt camera tilt.", false);
    public final Option lightStrength = Option.number("Strength", 100, 10, 100, 10);
    public final Module fullbright = toggle("FullBright", "Visual", "Brightens the world through the native lightmap.", false, lightStrength);
    public final VisualModules visuals = new VisualModules();
    public final Module espEditor = new Module("ESP Editor", "Visual", "Edit Player ESP, ChestESP and ItemESP.", null, List.of());
    public final List<Module> all = java.util.stream.Stream.concat(
            java.util.stream.Stream.of(espEditor, players.module, chests.module, items.module, noBob, noHurtCam, fullbright),
            java.util.stream.Stream.concat(visuals.all.stream(), java.util.stream.Stream.of(moveFix, language, clickGui))).toList();

    public void visitSettings(Consumer<SettingRef> visitor) {
        for (Option option : menu) visitor.accept(new SettingRef("menu." + key(option.label()), option));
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
        public final Option fire = Option.toggle("ShaderFire", false);
        public final Option glow = Option.toggle("ShaderGlow", false);
        public final Option waves = Option.toggle("ShaderWaves", false);
        public final Option glass = Option.toggle("ShaderGlass", false);
        public final Option shaderColors = Option.choice("Shader Color Mode", "Static", "Static", "Fade", "Rainbow", "Global Gradient").when(this::hasShader);
        public final Option occludedColor = Option.choice("Behind Wall Color", "Violet", "Cyan", "Gold", "Red", "Violet", "White").when(this::hasShader);
        public final Option shaderStrength = Option.number("Shader Strength", 70, 10, 100, 10).when(this::hasShader);
        public final Module module;

        private Esp(String name, String description, String defaultColor) {
            color = Option.choice("Color", defaultColor, "Cyan", "Gold", "Red", "Violet", "White", "Rainbow");
            module = toggle(name, "Visual", description, false, range, style, color, throughWalls,
                    fire, glow, waves, glass, shaderColors, occludedColor, shaderStrength);
        }

        public boolean hasShader() { return mask() != 0; }

        public int mask() {
            return (fire.on() ? 1 : 0) | (glow.on() ? 2 : 0) | (waves.on() ? 4 : 0) | (glass.on() ? 8 : 0);
        }
    }

    public static final class Option {
        private final String label;
        private final UnaryOperator<String> normalize;
        private final List<String> choices;
        private final double step;
        private double minimum, maximum;
        private boolean color;
        private RangeSetting range;
        private MultiSelectSetting multiple;
        private boolean editableText;
        private volatile String value;
        private java.util.function.Consumer<String> afterChange;
        private java.util.function.BooleanSupplier visible = () -> true;

        private Option(String label, String value, UnaryOperator<String> normalize, List<String> choices, double step) {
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

        public static Option text(String label, String initial) {
            return new Option(label, initial, value -> value.length() > 8192 ? initial : value, List.of(), 0);
        }

        public static Option edit(String label, String initial, int maxLength) {
            var option = new Option(label, initial, value -> value.length() > maxLength ? value.substring(0, maxLength) : value,
                    List.of(), 0);
            option.editableText = true;
            return option;
        }

        public static Option decimal(String label, double initial, double min, double max, double step) {
            var setting = new NumberSetting(label, initial, min, max, step);
            var option = new Option(label, scalar(setting.getDouble()), value -> {
                double parsed = parse(value, initial);
                setting.setValue(parsed);
                return scalar(setting.getDouble());
            }, List.of(), step);
            option.minimum = setting.getMinimum();
            option.maximum = setting.getMaximum();
            return option;
        }

        public static Option range(String label, double start, double end, double min, double max, double step) {
            var setting = new RangeSetting(label, start, end, min, max, step);
            String initial = encodeRange(setting);
            var option = new Option(label, initial, value -> {
                String[] parts = value.split(";", -1);
                if (parts.length != 2) return encodeRange(setting);
                setting.setRange(parse(parts[0], start), parse(parts[1], end));
                return encodeRange(setting);
            }, List.of(), step);
            option.range = setting;
            option.minimum = setting.getMinimum();
            option.maximum = setting.getMaximum();
            return option;
        }

        public static Option multi(String label, List<String> options, List<String> selected) {
            var setting = new MultiSelectSetting(label, options, selected);
            var option = new Option(label, String.join(",", selected), value -> {
                var requested = java.util.Set.copyOf(List.of(value.split(",")));
                var ordered = new java.util.LinkedHashSet<String>();
                for (String choice : options) if (requested.contains(choice)) ordered.add(choice);
                setting.setValue(ordered);
                return String.join(",", ordered);
            }, List.copyOf(options), 0);
            option.multiple = setting;
            return option;
        }

        public static Option color(String label, String initial, String... presets) {
            var choices = List.of(presets);
            var option = new Option(label, initial, value -> choices.contains(value) || value.matches("#[0-9A-Fa-f]{6}")
                    ? value : initial, choices, 0);
            option.color = true;
            return option;
        }

        public static Option toggle(String label, boolean initial) {
            return choice(label, initial ? "On" : "Off", "Off", "On");
        }

        public static Option number(String label, int initial, int min, int max, int step) {
            var option = new Option(label, Integer.toString(initial), value -> {
                try { return Integer.toString(Math.clamp(Integer.parseInt(value), min, max)); }
                catch (NumberFormatException ignored) { return Integer.toString(initial); }
            }, List.of(), step);
            option.minimum = min;
            option.maximum = max;
            return option;
        }

        public String label() { return label; }
        public String value() { return value; }
        public List<String> choices() { return choices; }
        public boolean visible() { return visible.getAsBoolean(); }
        public Option when(java.util.function.BooleanSupplier condition) { visible = condition; return this; }
        public boolean on() { return "On".equals(value); }
        public int number() { return (int)Math.round(decimal()); }
        public double decimal() { return Double.parseDouble(value); }
        public boolean numeric() { return step != 0; }
        public boolean text() { return step == 0 && choices.isEmpty() && !color && !editableText; }
        public boolean editableText() { return editableText; }
        public boolean color() { return color; }
        public boolean ranged() { return range != null; }
        public boolean multi() { return multiple != null; }
        public double minimum() { return minimum; }
        public double maximum() { return maximum; }
        public double lower() { return ranged() ? range.getMin() : decimal(); }
        public double upper() { return ranged() ? range.getMax() : decimal(); }
        public boolean selected(String choice) { return multiple != null ? multiple.isSelected(choice) : value.equals(choice); }

        public String display() {
            if (ranged()) return scalar(lower()) + " – " + scalar(upper());
            if (multi()) return multiple.getValue().size() + " selected";
            return value;
        }

        public void toggle(String choice) {
            if (multiple == null) { set(choice); return; }
            if (!multiple.hasOption(choice)) return;
            multiple.toggle(choice);
            set(String.join(",", multiple.getValue()));
        }

        public java.util.function.DoubleConsumer beginSlide(double ratio) {
            if (!ranged()) return this::slide;
            RangeSetting.Drag drag = range.beginDrag(minimum + Math.clamp(ratio, 0, 1) * (maximum - minimum));
            return next -> {
                drag.move(minimum + Math.clamp(next, 0, 1) * (maximum - minimum));
                set(encodeRange(range));
            };
        }

        public void slide(double ratio) {
            if (!numeric() || ranged()) return;
            double value = Math.clamp(ratio, 0, 1) * (maximum - minimum);
            set(scalar(minimum + Math.round(value / step) * step));
        }
        public void onChange(java.util.function.Consumer<String> listener) { afterChange = listener; }

        public void set(String value) {
            String next = normalize.apply(value);
            if (next.equals(this.value)) return;
            this.value = next;
            if (afterChange != null) afterChange.accept(next);
        }

        public void adjust(int direction) {
            if (ranged()) set(scalar(lower() + step * direction) + ";" + scalar(upper() + step * direction));
            else if (numeric()) set(scalar(decimal() + step * direction));
            else if (multi()) return;
            else if (!choices.isEmpty()) set(choices.get(Math.floorMod(choices.indexOf(value) + direction, choices.size())));
        }

        private static double parse(String value, double fallback) {
            try {
                double number = Double.parseDouble(value);
                return Double.isFinite(number) ? number : fallback;
            } catch (NumberFormatException ignored) { return fallback; }
        }

        private static String encodeRange(RangeSetting setting) { return scalar(setting.getMin()) + ";" + scalar(setting.getMax()); }

        private static String scalar(double value) {
            return java.math.BigDecimal.valueOf(Math.round(value * 1_000_000d), 6).stripTrailingZeros().toPlainString();
        }
    }
}
