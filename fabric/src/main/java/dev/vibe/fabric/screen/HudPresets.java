package dev.vibe.fabric.screen;

import com.google.gson.JsonObject;
import java.util.List;
import java.util.Locale;

/** Built-in layouts use the same anchored coordinates and format as user HUD profiles. */
public enum HudPresets {
    MINIMAL("Minimal", "Watermark and coordinates", "Novoline",
            topLeft("Watermark", 8, 8, 85), topRight("Coordinates", 8, 8, 85)),
    GLASS("Glasswork", "LiquidGlass panels and a themed hotbar", "LiquidGlass",
            topLeft("Watermark", 10, 10, 95), topRight("Array List", 10, 10, 90),
            topLeft("Clock", 10, 40, 90), bottom("Custom Hotbar", "CENTER", 0, 7, 95),
            bottom("Notifications", "RIGHT", 10, 42, 90)),
    EXPLORER("Explorer", "Map, coordinates and equipment", "Lavalamp",
            topLeft("Watermark", 10, 9, 90), topLeft("Coordinates", 10, 38, 90),
            topRight("Radar", 10, 9, 76), bottom("Armor", "RIGHT", 10, 10, 85),
            bottom("Notifications", "RIGHT", 10, 48, 80)),
    ARENA("Arena", "Skeet keystrokes, effects and target HUD", "Skeet",
            topLeft("Watermark", 9, 9, 90), topRight("Array List", 9, 9, 85),
            topLeft("Keystrokes", 9, 40, 80), bottom("Effects", "RIGHT", 9, 12, 72),
            new Widget("Target HUD", "CENTER", "CENTER_TOP", 0, 35, 83, "Skeet")),
    STUDIO("Studio", "A centered island, session panel and inventory tray", "Vibe",
            new Widget("Dynamic Island", "CENTER", "TOP", 0, 9, 95, "LiquidGlass"),
            topLeft("Session Info", 12, 14, 88), topRight("Clock", 12, 14, 87),
            bottom("Inventory", "RIGHT", 12, 48, 86), bottom("Custom Hotbar", "CENTER", 0, 7, 95));

    public final String title;
    public final String description;
    private final String theme;
    private final List<Widget> widgets;

    HudPresets(String title, String description, String theme, Widget... widgets) {
        this.title = title;
        this.description = description;
        this.theme = theme;
        this.widgets = List.of(widgets);
    }

    public JsonObject profile() {
        var defaults = new HudLayout();
        defaults.general.theme.set(theme);
        var layout = defaults.toJson();
        for (var element : defaults.elements) layout.getAsJsonObject(element.key()).addProperty("shown", false);
        for (Widget widget : widgets) {
            String key = "hud." + widget.element().toLowerCase(Locale.ROOT).replace(' ', '_');
            var item = layout.getAsJsonObject(key);
            item.addProperty("shown", true);
            item.addProperty("horizontalAnchor", widget.horizontal());
            item.addProperty("verticalAnchor", widget.vertical());
            item.addProperty("x", widget.x());
            item.addProperty("y", widget.y());
            item.addProperty("scale", widget.scale());
            String style = widget.theme() == null ? theme : widget.theme();
            var element = defaults.elements.stream().filter(e -> e.key().equals(key)).findFirst().orElseThrow();
            if (element.style.choices().contains(style)) item.addProperty("theme", style);
        }
        if (this == EXPLORER) layout.getAsJsonObject("hud.radar").getAsJsonObject("options").addProperty("Radar View", "Map");
        var root = new JsonObject();
        root.addProperty("hudProfileVersion", 1);
        root.addProperty("hudEnabled", true);
        root.add("hud", layout);
        return root;
    }

    private static Widget topLeft(String name, int x, int y, int scale) {
        return new Widget(name, "LEFT", "TOP", x, y, scale, null);
    }

    private static Widget topRight(String name, int x, int y, int scale) {
        return new Widget(name, "RIGHT", "TOP", x, y, scale, null);
    }

    private static Widget bottom(String name, String horizontal, int x, int y, int scale) {
        return new Widget(name, horizontal, "BOTTOM", x, y, scale, null);
    }

    private record Widget(String element, String horizontal, String vertical, int x, int y, int scale, String theme) { }
}
