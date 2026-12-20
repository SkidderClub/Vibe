package dev.vibe.fabric.screen;

import dev.vibe.fabric.module.Modules.Esp;
import dev.vibe.fabric.module.EspEffects.ShaderEffect;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.module.impl.visual.Esp2DSettings;
import dev.vibe.module.impl.visual.Esp2DSettings.Element;
import dev.vibe.module.impl.visual.Esp2DSettings.Gradient;
import dev.vibe.module.impl.visual.Esp2DSettings.Paint;
import dev.vibe.module.impl.visual.Esp2DSettings.TextStyle;
import dev.vibe.setting.ColorSetting;
import dev.vibe.setting.Setting;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Presentation order and section hierarchy from Legacy EspEditorGui. */
final class EspEditorRows {
    record Row(String title, Option option, Gradient gradient, int level, int height) {
        boolean header() { return option == null && gradient == null; }
    }

    private final List<Row> rows = new ArrayList<>();
    private final Set<String> collapsed;
    private final Esp esp;

    EspEditorRows(Esp esp, Set<String> collapsed) {
        this.esp = esp;
        this.collapsed = collapsed;
        if (esp.profiles != null) players();
        else {
            if (esp.chest != null) chests();
            else {
                var item = esp.item;
                setting(item.smart, "Smart filter");
                setting(item.fill, "Fill color");
                setting(item.outline, "Outline");
                setting(item.stroke, "Outline color");
                setting(item.width, "Line width");
            }
            shaders();
        }
    }

    List<Row> rows() { return rows; }

    Option control(Setting<?> key) {
        if (esp.effects.control(key) != null) return esp.effects.control(key);
        return esp.chest == null ? esp.profiles.control(key) : esp.chest.control(key);
    }

    private boolean section(String title, int level) {
        rows.add(new Row(title, null, null, level, 31));
        return !collapsed.contains(title);
    }

    private void setting(Option option, String title) {
        if (option.visible()) rows.add(new Row(title, option, null, 2, 27));
    }

    private void setting(Setting<?> key, String title) {
        if (!key.isVisible()) return;
        setting(control(key), title);
        if (key instanceof ColorSetting c && c.getEntityMode() != null) {
            setting(c.getEntityMode(), title + " source");
            if (c.getHurtOverride() != null) {
                setting(c.getHurtOverride(), title + " on damage");
                setting(c.getHurtColor(), "Damage color");
            }
        }
    }

    private void players() {
        var p = esp.profiles;
        var group = p.selectedGroup();
        if (group != null) {
            setting(group.defaults, "Use player defaults");
            setting(group.override, "Override colors");
            setting(group.overrideColor, p.edit.selected("Friends") ? "Friend color (RGB only)" : "Target color (RGB only)");
            if (group.defaults.on()) return;
        }
        Esp2DSettings layout = p.layout(p.edit.value());
        if ((esp.modes.selected("2D") && layout.usesGlobalGradient() || esp.effects.shaders(p.edit.value()).usesGradient()) && section("Global gradient", 0))
            gradient(layout.global);
        shaders();
        if (esp.modes.selected("2D") && section("2D / Layout", 0)) {
            setting(layout.distanceScaling, "Distance scaling");
            setting(layout.gap, "Element gap");
            if (layout.usesDefaultText() && section("Default text", 1)) text(layout.text);
            for (Element e : layout.elements)
                if (e.enabled.isEnabled() && section(e.title, 1)) element(e);
        }
        if (esp.modes.selected("3D") && section("3D / Boxes", 0)) {
            setting(p.outline, "Color");
            setting(p.fill, "Fill");
            setting(group == null ? p.lineWidth : group.width, "Line width");
            setting(group == null ? p.throughWalls : group.walls, "Through walls");
            setting(p.colorMode, "Player color mode");
            setting(p.colorFade, "Color fade");
            setting(p.fadeStart, "Fade start");
            setting(p.fadeEnd, "Fade end");
            setting(p.fadeSpeed, "Fade speed");
            if (group != null && section(p.edit.value(), 1)) {
                setting(group.colorMode, "Color mode");
                setting(group.outline, "Outline");
                setting(group.fill, "Fill");
            }
        }
        if (esp.modes.selected("Skeletal") && section("Skeletal", 0)) effectOptions("Skeletal");
        if (esp.modes.selected("Chams") && section("Chams", 0)) {
            if (section("Invisible", 1)) effectOptions("Invisible");
            if (section("Visible", 1)) effectOptions("Visible");
        }
        if (esp.modes.selected("Image") && section("Image", 0)) {
            var image = p.image(p.edit.value());
            setting(image.file, "Filename (esp-images folder)");
            setting(image.size, "Size");
            setting(image.offset, "Gap above entity");
            setting(image.opacity, "Opacity");
            setting(image.range, "Range");
            setting(image.throughWalls, "Through walls");
        }
    }

    private void shaders() {
        if (!esp.hasShader() || !section("Shader ESP", 0)) return;
        if (esp.item != null && esp.effects.shaders("Players").usesGradient() && section("Global gradient", 1))
            gradient(esp.effects.itemGradient);
        for (var effect : ShaderEffect.MENU_ORDER) {
            if (esp.modes.selected(effect.label) && section(effect.title, 1)) effectOptions(effect.label);
        }
    }

    private void effectOptions(String group) {
        String kind = esp.profiles == null ? "Players" : esp.profiles.edit.value();
        String prefix = (kind.equals("Players") ? "" : kind + " ") + group + " ";
        for (Option o : esp.effects.options)
            if (o.label().startsWith(prefix)) setting(o, o.label().substring(prefix.length()));
    }

    private void chests() {
        var chest = esp.chest;
        if (section("Appearance", 0)) {
            setting(chest.boxStyle, "2D box style");
            setting(chest.cornerLength, "Corner length");
            setting(chest.rounding, "Corner radius");
            setting(chest.edge, "2D outline");
            setting(chest.edgeWidth, "Outline width");
            setting(chest.edgeColor, "Outline color");
            setting(chest.width, "Line width");
            setting(chest.distance, "Max distance");
            setting(chest.global, "Global gradient");
            if (chest.global.on() || esp.effects.shaders("Players").usesGradient()) gradient(chest.gradient);
            setting(chest.fade, "Distance color fade");
            setting(chest.near, "Near color");
            setting(chest.far, "Far color");
            setting(chest.fadeAlpha, "Fade alpha at max");
        }
        for (var style : chest.styles) {
            String name = style.enabled.label().replace(" Chests", " chests");
            if (!section(name, 0)) continue;
            setting(style.enabled, "Highlight " + name.toLowerCase(java.util.Locale.ROOT));
            setting(style.outline, "Outline color");
            setting(style.fill, "Fill color");
        }
    }

    private void element(Element e) {
        setting(e.scale, "Scale");
        setting(e.position, "Position");
        setting(e.order, "Stack order");
        setting(e.offset, "Along edge");
        setting(e.width, "Width");
        setting(e.backgroundEnabled, "Background");
        setting(e.background, "Background / opacity");
        setting(e.outline, "Outline");
        setting(e.outlineWidth, "Outline width");
        setting(e.outlineColor, "Outline color");
        setting(e.corners, "Corners only");
        setting(e.cornerLength, "Corner length");
        setting(e.cornerDistance, "Corners beyond (m)");
        setting(e.rounding, "Edge rounding");
        switch (e.kind) {
            case TEXT -> {
                setting(e.useDefaultText, "Use default text");
                if (!e.useDefaultText.isEnabled()) text(e.text);
                setting(e.metric, "Distance unit");
            }
            case BOX, BAR -> paint(e.color);
            default -> { }
        }
    }

    private void text(TextStyle t) {
        setting(t.font, "Font");
        setting(t.size, "Size");
        setting(t.shadow, "Shadow");
        paint(t.color);
    }

    private void paint(Paint paint) {
        setting(paint.mode, "Color mode");
        setting(paint.solid, "Color / opacity");
        if (paint.mode.is("Custom Gradient")) gradient(paint.gradient);
        setting(paint.rainbowSpeed, "Rainbow speed");
        setting(paint.rainbowSaturation, "Rainbow saturation");
    }

    private void gradient(Gradient gradient) {
        rows.add(new Row("", null, gradient, 2, 92));
        for (int i = 0; i < gradient.count.getInt(); i++) setting(gradient.colors.get(i), "Stop " + (i + 1) + " color");
        setting(gradient.direction, "Direction (degrees)");
        setting(gradient.speed, "Speed (cycles / sec)");
    }
}
