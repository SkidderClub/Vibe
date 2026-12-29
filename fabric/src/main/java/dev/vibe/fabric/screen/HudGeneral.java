package dev.vibe.fabric.screen;

import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.screen.HudLayout.Element;
import dev.vibe.setting.ColorSetting;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Look shared by the whole HUD. An element follows it until its "General style" or "General size" is switched off.
 * A general value that was never changed leaves each element at its own default.
 */
final class HudGeneral {
    static final String KEY = "hud.general";
    final Option theme = Option.choice("Theme", "Lavalamp", "Lavalamp", "LiquidGlass", "Vibe", "Skeet", XpTheme.NAME, Metro.NAME, Wii.NAME);
    final Option scale = Option.number("Scale", 100, 50, 200, 1);
    final Option accent = Option.legacy(new ColorSetting("Accent", 0xFF79BFFF));
    final Option background = Option.legacy(new ColorSetting("Background", 0xC4141B27));
    final Option text = Option.legacy(new ColorSetting("Text", 0xFFF0F3F9));
    final Option radius = Option.decimal("Corner Radius", 6, 0, 16, 1);
    final Option shadow = Option.toggle("Text Shadow", true);
    final Option border = Option.toggle("Border", true);
    final List<Option> options = List.of(theme, scale, accent, background, text, radius, shadow, border);
    private final Map<Option, String> initial = new HashMap<>();
    private final List<Link> links = new ArrayList<>();
    private final Map<Link, String> kept = new HashMap<>();

    HudGeneral(List<Element> elements, Function<Element, List<Option>> settings) {
        for (Option option : options) {
            initial.put(option, option.value());
            option.onChange(ignored -> links.stream().filter(l -> l.general == option && l.follow().on()).forEach(this::apply));
        }
        for (Element element : elements) add(element, settings);
    }

    void add(Element element, Function<Element, List<Option>> settings) {
        // Some elements use the style field for a rendering mode instead of a theme.
        if (!element.style.choices().contains("Lavalamp")) element.frameTheme = theme;
        links.add(new Link(element, element.scale, scale, element.scale.value()));
        if (element.style.choices().contains("Lavalamp")) links.add(new Link(element, element.style, theme, element.style.value()));
        for (Option option : settings.apply(element)) {
            Option general = option == element.style ? null : counterpart(option);
            if (general != null) links.add(new Link(element, option, general, option.value()));
        }
        for (Option follow : List.of(element.generalSize, element.generalStyle)) follow.onChange(value -> {
            for (Link link : links) if (link.follow() == follow) {
                if (value.equals("On")) {
                    kept.put(link, link.option.value());
                    apply(link);
                } else if (kept.containsKey(link)) link.option.set(kept.get(link));
            }
        });
    }

    private Option counterpart(Option option) {
        String label = option.label();
        if (label.contains("Slot") || label.contains("Pressed") || label.contains("Map ") || label.contains("Diablo")) return null;
        if (option.color()) {
            if (label.endsWith(" Accent") || label.equals("ArrayList Primary Color") || label.equals("Watermark Client Name Color")
                    || label.equals("Target HUD Health Color") || label.equals("Bar Fill Color")) return accent;
            if (label.endsWith(" Background") || label.equals("Notifications Background Color")) return background;
            return label.endsWith(" Text") || label.endsWith(" Text Color") ? text : null;
        }
        if (option.numeric()) return label.endsWith(" Corner Radius") || label.endsWith(" Corners") && !label.contains("Selection") ? radius : null;
        if (label.endsWith(" Text Shadow")) return shadow;
        return label.endsWith(" Border") || label.equals("Watermark Outline") || label.equals("Coordinates Outline")
                || label.equals("ArrayList Outline") ? border : null;
    }

    private boolean changed(Option option) { return !option.value().equals(initial.get(option)); }

    private String target(Link link) {
        if (!changed(link.general)) return link.initial;
        // Every element that offers the lava theme also offers glass, which stands in for a theme it lacks.
        if (link.general == theme && !link.option.choices().contains(theme.value())) return "LiquidGlass";
        return link.general == radius ? Double.toString(Math.min(radius.decimal(), link.option.maximum())) : link.general.value();
    }

    private void apply(Link link) { link.option.set(target(link)); }

    private boolean matches(Link link) {
        String target = target(link);
        return link.option.numeric() ? Math.abs(link.option.decimal() - Double.parseDouble(target)) < .001 : link.option.value().equals(target);
    }

    /** Values set elsewhere, such as older profiles and Array List presets, become the element's own. */
    void keepDifferences() {
        for (Link link : links) if (link.follow().on() && !matches(link)) {
            var own = links.stream().filter(l -> l.follow() == link.follow()).toList();
            var values = own.stream().map(l -> l.option.value()).toList();
            link.follow().set("Off");
            for (int i = 0; i < own.size(); i++) own.get(i).option.set(values.get(i));
        }
    }

    void loaded() {
        kept.clear();
        keepDifferences();
    }

    void reset() { for (Option option : options) option.set(initial.get(option)); }

    void followAll() {
        for (Link link : links) link.follow().set("On");
    }

    boolean styles(Element element) { return element.frameTheme != null || links.stream().anyMatch(l -> l.element == element && l.option != element.scale); }
    boolean styles(Element element, Option option) {
        return links.stream().anyMatch(l -> l.element == element && l.option == option && l.option != element.scale);
    }

    /** Looks for the simple widgets that have no colour settings of their own. */
    int accent(Element element, int fallback) { return use(element, accent) ? accent.argb() : fallback; }
    int background(Element element, int fallback) { return use(element, background) ? background.argb() : fallback; }
    int text(Element element, int fallback) { return use(element, text) ? text.argb() : fallback; }
    int radius(Element element, int fallback) { return use(element, radius) ? radius.number() : fallback; }
    boolean border(Element element) { return !use(element, border); }
    private boolean use(Element element, Option option) { return element.generalStyle.on() && changed(option); }

    private record Link(Element element, Option option, Option general, String initial) {
        Option follow() { return option == element.scale ? element.generalSize : element.generalStyle; }
    }
}
