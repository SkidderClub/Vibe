package dev.vibe.fabric.screen;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Built-in layouts use the same anchored coordinates and format as user HUD profiles. */
public enum HudPresets {
    /** Read from a saved profile, the others are described here. */
    VIBE("Vibe", null),
    MINIMAL("Minimal", "Vibe",
            at("Watermark", "LEFT", "TOP", 6, 6, 90).theme("Novoline").set("Watermark Details", "FPS"),
            at("Array List", "RIGHT", "TOP", 6, 6, 90).set("Array Font", "Smooth").set("Array Background Shape", "None")
                    .set("Array Accent Rail", "None").set("ArrayList Outline", "Off").set("Array Color Mode", "Static")
                    .set("ArrayList Primary Color", "#F0F3F9FF"),
            at("Coordinates", "LEFT", "BOTTOM", 6, 6, 80),
            at("Effects", "LEFT", "CENTER", 6, 0, 75),
            at("Voice Chat", "RIGHT", "BOTTOM", 6, 6, 80)),
    GLASS("Glass", "LiquidGlass",
            at("Dynamic Island", "CENTER", "TOP", 0, 8, 100),
            at("Clock", "LEFT", "TOP", 10, 10, 100),
            at("Array List", "RIGHT", "TOP", 10, 10, 95).set("Array Font", "Smooth Bold").set("Array Color Mode", "Gradient")
                    .set("ArrayList Primary Color", "#FFFFFFFF").set("ArrayList Secondary Color", "#8FD3FFFF")
                    .set("Array Accent Rail", "None"),
            at("Effects", "LEFT", "CENTER", 10, 0, 90),
            at("Scoreboard", "RIGHT", "CENTER", 10, 0, 100),
            at("Block Counter", "CENTER", "CENTER_TOP", 0, 36, 90),
            at("Custom Chat", "LEFT", "BOTTOM", 10, 10, 90).set("Chat Width", "260").set("Chat Height", "110"),
            at("Custom Health", "CENTER", "BOTTOM", 0, 46, 100),
            at("Custom Hotbar", "CENTER", "BOTTOM", 0, 6, 100).set("Hotbar Selection Style", "Fill"),
            at("Voice Chat", "LEFT", "BOTTOM", 10, 122, 90)),
    PVP("PvP", "Skeet",
            at("Watermark", "LEFT", "TOP", 8, 8, 95),
            at("Array List", "RIGHT", "TOP", 8, 8, 95).set("Array Color Mode", "Gradient")
                    .set("ArrayList Primary Color", "#FF4D6DFF").set("ArrayList Secondary Color", "#FFB347FF"),
            at("Keystrokes", "LEFT", "TOP", 8, 40, 90),
            at("CPS", "LEFT", "TOP", 8, 146, 90),
            at("Effects", "LEFT", "CENTER", 8, 0, 80),
            at("Scoreboard", "RIGHT", "CENTER", 8, 0, 95),
            at("Health", "CENTER", "CENTER_TOP", 0, 18, 100),
            at("Target HUD", "CENTER", "CENTER_TOP", 140, 24, 100).theme("Rise"),
            at("Armor", "CENTER", "BOTTOM", 146, 4, 90),
            at("Notifications", "RIGHT", "BOTTOM", 8, 8, 85),
            at("Voice Chat", "LEFT", "BOTTOM", 8, 8, 90)),
    SURVIVAL("Survival", "Vibe",
            at("Radar", "LEFT", "TOP", 8, 8, 85).set("Radar View", "Map"),
            at("Coordinates", "LEFT", "TOP", 8, 136, 95),
            at("Clock", "RIGHT", "TOP", 8, 8, 100),
            at("Array List", "RIGHT", "TOP", 8, 38, 90).set("Array Color Mode", "Gradient")
                    .set("ArrayList Primary Color", "#7BE495FF").set("ArrayList Secondary Color", "#3FB8AFFF"),
            at("Effects", "LEFT", "CENTER", 8, 0, 80),
            at("Scoreboard", "RIGHT", "CENTER", 8, 0, 95),
            at("Armor", "CENTER", "BOTTOM", 146, 4, 90),
            at("Inventory", "RIGHT", "BOTTOM", 8, 8, 90),
            at("Notifications", "RIGHT", "BOTTOM", 8, 74, 85),
            at("Voice Chat", "LEFT", "BOTTOM", 8, 8, 90)),
    WINDOWS("Windows 8", "Windows 8",
            at("Watermark", "LEFT", "TOP", 8, 8, 100),
            at("Radar", "LEFT", "TOP", 8, 38, 65),
            at("Coordinates", "LEFT", "TOP", 8, 136, 95),
            at("Clock", "CENTER", "TOP", 0, 8, 100),
            at("Array List", "RIGHT", "TOP", 8, 8, 90).set("Array Font", "Smooth"),
            at("Effects", "LEFT", "CENTER", 8, 24, 75),
            at("Scoreboard", "RIGHT", "CENTER", 8, 0, 95),
            at("Target HUD", "CENTER", "CENTER_TOP", 140, 24, 100),
            at("Custom Chat", "LEFT", "BOTTOM", 8, 8, 90).set("Chat Width", "260").set("Chat Height", "100"),
            at("Custom GUIs", "CENTER", "CENTER", 0, 0, 100),
            at("Custom Health", "CENTER", "BOTTOM", 0, 46, 100).theme("Windows 8"),
            at("Custom Hotbar", "CENTER", "BOTTOM", 0, 6, 100).set("Hotbar Selection Style", "Fill"),
            at("Notifications", "RIGHT", "BOTTOM", 8, 8, 90),
            at("Voice Chat", "LEFT", "BOTTOM", 8, 112, 90)),
    WII("Wii", "Wii",
            at("Watermark", "LEFT", "TOP", 8, 8, 100),
            at("Radar", "LEFT", "TOP", 8, 38, 65),
            at("Coordinates", "LEFT", "TOP", 8, 136, 95),
            at("Clock", "CENTER", "TOP", 0, 8, 100),
            at("Array List", "RIGHT", "TOP", 8, 8, 90).set("Array Font", "Smooth"),
            at("Effects", "LEFT", "CENTER", 8, 24, 75),
            at("Scoreboard", "RIGHT", "CENTER", 8, 0, 95),
            at("Target HUD", "CENTER", "CENTER_TOP", 140, 24, 100),
            at("Custom Chat", "LEFT", "BOTTOM", 8, 8, 90).set("Chat Width", "260").set("Chat Height", "100"),
            at("Custom GUIs", "CENTER", "CENTER", 0, 0, 100),
            at("Custom Health", "CENTER", "BOTTOM", 0, 46, 100).theme("Wii"),
            at("Custom Hotbar", "CENTER", "BOTTOM", 0, 6, 100).set("Hotbar Selection Style", "Fill"),
            at("Notifications", "RIGHT", "BOTTOM", 8, 8, 90),
            at("Voice Chat", "LEFT", "BOTTOM", 8, 112, 90)),
    /** A desktop: the taskbar has the clock, and the other windows stay above its experience bar and item name. */
    WINDOWS_XP(XpTheme.NAME, XpTheme.NAME,
            at("Custom Hotbar", "CENTER", "BOTTOM", 0, 0, 100),
            at("Watermark", "LEFT", "TOP", 8, 8, 100).set("Watermark Details", "Version,FPS"),
            at("Coordinates", "LEFT", "TOP", 8, 56, 100),
            at("Array List", "RIGHT", "TOP", 8, 8, 100),
            at("Effects", "LEFT", "CENTER", 8, 0, 90),
            at("Scoreboard", "RIGHT", "CENTER", 8, 0, 95),
            at("Target HUD", "CENTER", "CENTER_TOP", 150, 24, 100),
            at("Custom Chat", "LEFT", "BOTTOM", 8, 52, 90).set("Chat Width", "230").set("Chat Height", "110"),
            at("Custom Health", "CENTER", "BOTTOM", 0, 60, 100),
            at("Inventory", "LEFT", "TOP", 8, 102, 85),
            at("Notifications", "RIGHT", "BOTTOM", 8, 52, 85),
            at("Voice Chat", "LEFT", "BOTTOM", 8, 164, 90));

    public final String title;
    private final String theme;
    private final List<Widget> widgets;

    HudPresets(String title, String theme, Widget... widgets) {
        this.title = title;
        this.theme = theme;
        this.widgets = List.of(widgets);
    }

    public JsonObject profile() {
        if (this == VIBE) return read("vibe.json");
        var hud = new HudLayout();
        hud.general.theme.set(theme);
        for (var element : hud.elements) element.shown.set("Off");
        for (Widget widget : widgets) {
            var element = widget.element(hud);
            element.shown.set("On");
            element.scale.set(Integer.toString(widget.scale));
            widget.options.forEach((label, value) -> hud.options(element).stream()
                    .filter(option -> option.label().equals(label)).findFirst().orElseThrow().set(value));
            if (widget.theme != null) element.style.set(widget.theme);
        }
        hud.general.keepDifferences();
        var layout = hud.toJson();
        for (Widget widget : widgets) {
            var item = layout.getAsJsonObject(widget.element(hud).key());
            item.addProperty("horizontalAnchor", widget.horizontal);
            item.addProperty("verticalAnchor", widget.vertical);
            item.addProperty("x", widget.x);
            item.addProperty("y", widget.y);
        }
        var root = new JsonObject();
        root.addProperty("hudProfileVersion", 1);
        root.addProperty("hudEnabled", true);
        root.add("hud", layout);
        return root;
    }

    private static JsonObject read(String file) {
        try (var stream = HudPresets.class.getResourceAsStream("/assets/vibe/hud-presets/" + file);
             var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    private static Widget at(String name, String horizontal, String vertical, int x, int y, int scale) {
        return new Widget(name, horizontal, vertical, x, y, scale, null, Map.of());
    }

    private record Widget(String name, String horizontal, String vertical, int x, int y, int scale, String theme,
                          Map<String, String> options) {
        Widget theme(String value) { return new Widget(name, horizontal, vertical, x, y, scale, value, options); }

        Widget set(String label, String value) {
            var next = new java.util.LinkedHashMap<>(options);
            next.put(label, value);
            return new Widget(name, horizontal, vertical, x, y, scale, theme, next);
        }

        HudLayout.Element element(HudLayout hud) {
            String key = "hud." + name.toLowerCase(Locale.ROOT).replace(' ', '_');
            return hud.elements.stream().filter(e -> e.key().equals(key)).findFirst().orElseThrow();
        }
    }
}
