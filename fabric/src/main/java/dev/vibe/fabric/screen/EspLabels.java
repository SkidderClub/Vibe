package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.ChestAppearance;
import dev.vibe.fabric.module.EspProfile;
import dev.vibe.module.impl.visual.Esp2DSettings;
import dev.vibe.module.impl.visual.Esp2DSettings.Element;
import dev.vibe.module.impl.visual.Esp2DSettings.Kind;
import dev.vibe.module.impl.visual.Esp2DSettings.Paint;
import dev.vibe.ui.render.esp.EspGradient;
import dev.vibe.ui.render.esp.EspLayout;
import dev.vibe.ui.render.esp.EspLayout.Rect;
import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.StringDecomposer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** A single layout and draw path for the live world and the editor's sample player. */
public final class EspLabels {
    private static final List<EquipmentSlot> ARMOR = List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);
    private record Label(String text, int color) { }
    private final GuiGraphicsExtractor g;
    private final Minecraft client = Minecraft.getInstance();
    private final Esp2DSettings settings;
    private final Rect box;
    private final int team, override;
    private final boolean hurt;
    private final float scale, blocks, health, maxHealth, armor, visibility;
    private final double time = System.nanoTime() / 1e9;
    private record TextRun(String text, int color) { }
    private final List<TextRun> name;
    private final List<List<TextRun>> stats;
    private final boolean statsOnly, vanillaName;
    private final String itemName;
    private final ItemStack held;
    private final List<ItemStack> equipment = new ArrayList<>(4);
    private final List<Label> effects = new ArrayList<>();
    private EspGradient gradient;

    public static void chest(GuiGraphicsExtractor g, ChestAppearance options, int type, float distance,
                             float x, float y, float w, float h, EspGradient gradient) {
        if (!options.enabled(type)) return;
        var style = options.resolve(type, distance, 0xffffffff);
        float radius = (float)options.rounding.decimal();
        float fraction = options.boxStyle.selected("Corners") ? (float)options.cornerLength.decimal() : 0;
        LegacyMenuPaint.espBox(g, x, y, w, h, radius, 0, 0, style.fill(), gradient, true);
        if (options.edge.on()) {
            float edge = (float)options.edgeWidth.decimal();
            LegacyMenuPaint.espBox(g, x, y, w, h, radius, style.width() + 2 * edge,
                    fraction > 0 ? fraction + edge / Math.max(1, Math.min(w, h)) : 0,
                    HudPrimitives.alpha(options.edgeColor.argb(), options.opacity(distance)));
        }
        LegacyMenuPaint.espBox(g, x, y, w, h, radius, style.width(), fraction, style.outline(), gradient, true);
    }

    public static Map<String, Rect> draw(GuiGraphicsExtractor g, EspProfile profile, Player player, Rect box,
                                         float blocks, boolean hurt) {
        return draw(g, profile, player, box, blocks, hurt, false);
    }

    public static Map<String, Rect> draw(GuiGraphicsExtractor g, EspProfile profile, Player player, Rect box,
                                         float blocks, boolean hurt, boolean statsOnly) {
        var labels = new EspLabels(g, profile, player, box, blocks, hurt, statsOnly);
        var placed = labels.render();
        var name = placed.get(labels.settings.name.title);
        if (player != null && name != null) VibeFabric.HUD.voice.nameTag(g, player.getUUID(), name, labels.visibility);
        return placed;
    }

    private EspLabels(GuiGraphicsExtractor g, EspProfile profile, Player player, Rect box, float blocks, boolean hurt, boolean statsOnly) {
        this.g = g;
        this.statsOnly = statsOnly;
        boolean preview = player == null;
        visibility = dev.vibe.fabric.module.QualityOfLife.opacity(player);
        String group = preview ? profile.edit.value() : profile.kind(player);
        settings = profile.layout(group);
        vanillaName = !preview && (statsOnly || !settings.name.enabled.isEnabled());
        stats = settings.stats.enabled.isEnabled() ? statsRuns(player) : List.of();
        override = profile.override(group);
        this.box = box;
        this.hurt = hurt;
        this.blocks = blocks;
        scale = EspLayout.scale(box.h, settings.distanceScaling.getFloat());
        health = preview ? 15 : VibeFabric.MODULES.targets.health(player);
        maxHealth = preview ? 20 : player.getMaxHealth();
        armor = preview ? 16 : player.getArmorValue();
        team = preview ? 0xff55aaff : player.getTeam() == null ? 0
                : player.getTeam().getColor().map(c -> c.rgb() | 0xff000000).orElse(0);
        Component display = preview ? Component.literal(client.getUser().getName()) : player.getDisplayName();
        name = statsOnly ? List.of() : nameRuns(VibeFabric.MODULES.nameProtect.protect(client, display));
        held = preview ? client.level == null ? ItemStack.EMPTY : new ItemStack(Items.DIAMOND_SWORD) : player.getMainHandItem();
        itemName = preview ? "Diamond Sword" : held.isEmpty() ? "" : held.getHoverName().getString();
        if (!statsOnly && settings.armor.enabled.isEnabled()) {
            if (preview && client.level != null) {
                for (var item : List.of(Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS))
                    equipment.add(new ItemStack(item));
            } else if (!preview) for (var slot : ARMOR) {
                var stack = player.getItemBySlot(slot);
                if (!stack.isEmpty()) equipment.add(stack);
            }
        }
        if (!statsOnly && settings.effects.enabled.isEnabled()) {
            if (preview) {
                effects.add(new Label("Strength II", 0xffff5c61));
                effects.add(new Label("Absorption", 0xffffcb45));
            } else for (var effect : player.getActiveEffects()) {
                int level = effect.getAmplifier() + 1;
                String suffix = level <= 1 ? "" : level <= 5 ? " " + List.of("I", "II", "III", "IV", "V").get(level - 1) : " " + level;
                effects.add(new Label(effect.getEffect().value().getDisplayName().getString() + suffix, HudEffects.color(effect.getEffect())));
            }
        }
    }

    private Map<String, Rect> render() {
        if (statsOnly && stats.isEmpty()) return Map.of();
        Element b = settings.box;
        float stroke = EspLayout.strokeScale(scale) * b.scale.getFloat();
        boolean showBox = !statsOnly && b.enabled.isEnabled();
        float pad = showBox ? (b.width.getFloat() * .5f + (b.outline.isEnabled() ? b.outlineWidth.getFloat() : 0)) * stroke : 0;
        Rect bounds = box.expand(pad);
        if (showBox) drawBox(b, stroke);
        var requests = new ArrayList<EspLayout.Request>();
        for (Element e : settings.elements) {
            if (statsOnly && e != settings.stats || !e.enabled.isEnabled() || e.kind == Kind.BOX
                    || e == settings.stats && stats.isEmpty() || e == settings.effects && effects.isEmpty()
                    || e == settings.itemName && itemName.isEmpty() || e == settings.itemIcon && held.isEmpty()
                    || e == settings.armor && equipment.isEmpty()) continue;
            float s = size(e), w, h;
            float offset = e.offset.getFloat() * box.h / 180;
            float margin = e.outline.isEnabled() ? e.outlineWidth.getFloat() * s : 0;
            if (e.kind == Kind.BAR) {
                float along = Math.max(0, (e.vertical() ? bounds.h : bounds.w) - 2 * margin);
                w = e.vertical() ? e.width.getFloat() * s : along;
                h = e.vertical() ? along : e.width.getFloat() * s;
                if (e.vertical()) offset += margin;
            } else if (e.kind == Kind.TEXT) {
                float zoom = e.resolvedText().size.getFloat() / 9 * s;
                if (e == settings.effects) {
                    w = 0;
                    for (Label effect : effects) w = Math.max(w, textWidth(e, effect.text) * zoom);
                    h = (effects.size() * 10 - 2) * zoom;
                } else if (e == settings.stats) {
                    w = 0;
                    for (var line : stats) w = Math.max(w, runsWidth(e, line) * zoom);
                    h = (stats.size() * 10 - 2) * zoom;
                    if (vanillaName && e.position.is("Top")) margin = Math.max(margin, .24f * box.h + 3 * zoom);
                } else {
                    w = (e == settings.name ? runsWidth(e, name) : textWidth(e, label(e))) * zoom;
                    h = 8 * zoom;
                }
                if (e.resolvedText().shadow.isEnabled()) margin = Math.max(margin, zoom);
            } else {
                w = 16 * s * (e.kind == Kind.ARMOR && !e.vertical() ? equipment.size() : 1);
                h = 16 * s * (e.kind == Kind.ARMOR && e.vertical() ? equipment.size() : 1);
            }
            if (e.kind != Kind.TEXT && e.backgroundEnabled.isEnabled()) margin = Math.max(margin, 2 * s);
            requests.add(new EspLayout.Request(e.title, e.position.getValue(), w, h, e.order.getFloat(), offset, margin, e == settings.effects));
        }
        var result = EspLayout.arrange(bounds, requests, settings.gap.getFloat() * scale);
        for (Element e : settings.elements) {
            Rect r = result.get(e.title);
            if (r != null) drawElement(e, r);
        }
        return result;
    }

    private void drawBox(Element e, float s) {
        float line = s * e.width.getFloat(), radius = s * e.rounding.getFloat();
        float blend = EspLayout.cornerBlend(blocks, e.cornerDistance.getFloat(), e.corners.isEnabled());
        float corner = blend == 0 ? 0 : e.cornerLength.getFloat();
        if (e.backgroundEnabled.isEnabled()) shape(box, radius, 0, 0, tint(e.background.resolve(team, hurt)));
        for (int pass = 0; pass < 2; pass++) {
            float opacity = pass == 0 ? 1 - blend : blend;
            if (opacity <= 0) continue;
            float length = pass == 0 ? 0 : corner;
            if (e.outline.isEnabled()) {
                float edge = s * e.outlineWidth.getFloat();
                shape(box, radius, line + 2 * edge, pass == 0 ? 0 : length + edge / Math.max(1, Math.min(box.w, box.h)),
                        HudPrimitives.alpha(tint(e.outlineColor.resolve(team, hurt)), opacity));
            }
            painted(box, radius, line, length, e.color, opacity);
        }
    }

    private void drawElement(Element e, Rect r) {
        float s = size(e);
        int outline = e.outlineColor.resolve(team, hurt);
        if (e.kind == Kind.TEXT) {
            float zoom = s * e.resolvedText().size.getFloat() / 9;
            if (e == settings.effects) {
                for (int i = 0; i < effects.size(); i++) {
                    var effect = effects.get(i);
                    drawText(e, r, effect.text, zoom, i * 10, effect.color);
                }
            } else if (e == settings.stats) {
                for (int i = 0; i < stats.size(); i++) drawRuns(e, r, zoom, i * 10, stats.get(i), true);
            } else if (e == settings.name) drawRuns(e, r, zoom, 0, name, false);
            else drawText(e, r, label(e), zoom, 0, 0);
            return;
        }
        if (e.outline.isEnabled()) {
            float edge = e.outlineWidth.getFloat() * s;
            shape(r.expand(edge * .5f), 0, edge, 0, tint(outline));
        }
        if (e.backgroundEnabled.isEnabled()) shape(r, 0, 0, 0, tint(e.background.resolve(team, hurt)));
        if (e.kind == Kind.BAR) {
            float ratio = Math.clamp(e == settings.healthBar ? health / Math.max(.001f, maxHealth) : armor / 20, 0f, 1f);
            Rect fill = e.vertical() ? new Rect(r.x, r.bottom() - r.h * ratio, r.w, r.h * ratio)
                    : new Rect(r.x, r.y, r.w * ratio, r.h);
            painted(fill, 0, 0, 0, e.color, 1);
        } else {
            g.pose().pushMatrix().translate(r.x, r.y).scale(s);
            if (e.kind == Kind.ICON) g.item(held, 0, 0);
            else for (int i = 0; i < equipment.size(); i++) g.item(equipment.get(i), e.vertical() ? 0 : 16 * i, e.vertical() ? 16 * i : 0);
            g.pose().popMatrix();
        }
    }

    private void shape(Rect r, float radius, float width, float corner, int color) {
        LegacyMenuPaint.espBox(g, r.x, r.y, r.w, r.h, radius, width, corner, color);
    }

    private void painted(Rect r, float radius, float width, float corner, Paint paint, float opacity) {
        boolean global = paint.mode.is("Global Gradient");
        if (global || paint.mode.is("Custom Gradient")) {
            if (global && gradient == null) gradient = new EspGradient(settings.global, time, team, hurt);
            EspGradient stops = global ? gradient : new EspGradient(paint.gradient, time, team, hurt);
            if (override == 0) {
                int alpha = HudPrimitives.alpha(paint.solid.resolve(team, hurt), opacity * visibility);
                LegacyMenuPaint.espBox(g, r.x, r.y, r.w, r.h, radius, width, corner, alpha, stops, global);
                return;
            }
        }
        shape(r, radius, width, corner, HudPrimitives.alpha(color(paint, r, 0), opacity));
    }

    private int color(Paint paint, Rect r, int effect) {
        int base = paint.solid.resolve(team, hurt);
        int rgb = switch (paint.mode.getValue()) {
            case "Effect Color" -> effect;
            case "Team" -> team == 0 ? base : team;
            case "Rainbow" -> Color.HSBtoRGB((float)((time * paint.rainbowSpeed.getDouble()) % 1), paint.rainbowSaturation.getFloat(), 1);
            case "Global Gradient" -> {
                if (gradient == null) gradient = new EspGradient(settings.global, time, team, hurt);
                yield gradient.sample(r.x + r.w / 2, r.y + r.h / 2, g.guiWidth(), g.guiHeight());
            }
            case "Custom Gradient" -> new EspGradient(paint.gradient, time, team, hurt)
                    .sample(r.w * .5f, r.h * .5f, r.w, r.h);
            default -> base;
        };
        return tint(ClickThemeDesign.alpha(rgb, Math.round((base >>> 24) * (rgb == base ? 1 : (rgb >>> 24) / 255f))));
    }

    private int tint(int c) {
        return HudPrimitives.alpha(override == 0 ? c : (c & 0xff000000) | (override & 0xffffff), visibility);
    }

    private String label(Element e) {
        if (e == settings.itemName) return itemName;
        if (e == settings.distance) return e.metric.is("Feet") ? Math.round(blocks * 3.28084f) + " ft" : Math.round(blocks) + " m";
        return String.format(Locale.ROOT, "%.0f HP", Math.max(0, health));
    }

    private float size(Element e) {
        return e.scale.getFloat() * switch (e.kind) {
            case BAR -> EspLayout.strokeScale(scale);
            case TEXT -> EspLayout.textScale(box.h, settings.distanceScaling.getFloat());
            default -> scale;
        };
    }

    private static LegacyMenuFont font(Element e) {
        return switch (e.resolvedText().font.getValue()) {
            case "Sans Bold" -> LegacyMenuFont.COMPACT_BOLD;
            case "Sans" -> LegacyMenuFont.COMPACT;
            default -> null;
        };
    }

    private float textWidth(Element e, String value) {
        var font = font(e);
        return font == null ? client.font.width(value) : font.width(value);
    }

    private float runsWidth(Element e, List<TextRun> runs) {
        float width = 0;
        for (var run : runs) width += textWidth(e, run.text);
        return width;
    }

    private static List<List<TextRun>> statsRuns(Player player) {
        var module = VibeFabric.MODULES.statsChecker;
        if (player == Minecraft.getInstance().player && player != null) return List.of();
        var rows = player == null ? module.preview() : module.rows(player.getGameProfile().name());
        if (rows.isEmpty()) return List.of();
        int accent = module.highlight.on() ? module.goodColor.argb() & 0xffffff : -1;
        var lines = new ArrayList<List<TextRun>>(rows.size());
        for (var row : rows) {
            if (row.allTime().isEmpty() && row.monthly().isEmpty()) {
                lines.add(List.of(new TextRun(row.label(), -1)));
                continue;
            }
            var line = new ArrayList<TextRun>(5);
            line.add(new TextRun(row.label() + ": ", -1));
            if (!row.allTime().isEmpty()) {
                line.add(new TextRun("A: ", -1));
                line.add(new TextRun(row.allTime(), row.goodAllTime() ? accent : -1));
            }
            if (!row.monthly().isEmpty()) {
                line.add(new TextRun(row.allTime().isEmpty() ? "M: " : " - M: ", -1));
                line.add(new TextRun(row.monthly(), row.goodMonthly() ? accent : -1));
            }
            lines.add(line);
        }
        return lines;
    }

    private static List<TextRun> nameRuns(Component name) {
        var runs = new ArrayList<TextRun>();
        var text = new StringBuilder();
        int[] previous = {-1};
        name.visitWithoutResult((style, part) -> {
            StringDecomposer.iterateFormatted(part, style, (index, ink, glyph) -> {
                int rgb = ink.getColor() == null ? -1 : ink.getColor().getValue();
                if (previous[0] != rgb && !text.isEmpty()) {
                    runs.add(new TextRun(text.toString(), previous[0]));
                    text.setLength(0);
                }
                previous[0] = rgb;
                text.appendCodePoint(glyph);
                return true;
            });
            return java.util.Optional.empty();
        }, Style.EMPTY);
        if (!text.isEmpty()) runs.add(new TextRun(text.toString(), previous[0]));
        return List.copyOf(runs);
    }

    private void drawRuns(Element e, Rect r, float zoom, int y, List<TextRun> runs, boolean highlightStats) {
        var style = e.resolvedText();
        int ink = color(style.color, r, 0);
        String plain = String.join("", runs.stream().map(TextRun::text).toList());
        var font = font(e);
        g.pose().pushMatrix().translate(r.x, r.y).scale(zoom).translate(0, y);
        try {
            outline(e, plain, font);
            float x = 0;
            for (TextRun run : runs) {
                int rgb = run.color < 0 || override != 0 && !highlightStats ? ink : (ink & 0xff000000) | run.color;
                g.pose().pushMatrix().translate(x, 0);
                paintText(font, run.text, rgb, style.shadow.isEnabled());
                g.pose().popMatrix();
                x += textWidth(e, run.text);
            }
        } finally { g.pose().popMatrix(); }
    }

    private void drawText(Element e, Rect r, String text, float zoom, int y, int effect) {
        var style = e.resolvedText();
        int ink = color(style.color, r, effect);
        var font = font(e);
        g.pose().pushMatrix().translate(r.x, r.y).scale(zoom).translate(0, y);
        try {
            outline(e, text, font);
            paintText(font, text, ink, style.shadow.isEnabled());
        } finally { g.pose().popMatrix(); }
    }

    private void outline(Element e, String text, LegacyMenuFont font) {
        if (!e.outline.isEnabled()) return;
        int edge = tint(e.outlineColor.resolve(team, hurt));
        float step = e.outlineWidth.getFloat();
        for (int i = 0; i < 4; i++) {
            g.pose().pushMatrix().translate(i == 0 ? -step : i == 1 ? step : 0, i == 2 ? -step : i == 3 ? step : 0);
            paintText(font, text, edge, false);
            g.pose().popMatrix();
        }
    }

    private void paintText(LegacyMenuFont font, String text, int ink, boolean shadow) {
        if (font == null) g.text(client.font, text, 0, 0, ink, shadow);
        else {
            if (shadow) font.draw(g, text, 1, 1, ink & 0xff000000);
            font.draw(g, text, 0, 0, ink);
        }
    }
}
