package dev.vibe.fabric.screen;

import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;

/** Flat tiles, colours and lettering of the Windows 8 look, shared by the menus, the ClickGUI and the HUD. */
final class Metro {
    static final String NAME = "Windows 8";
    static final int TEAL = 0xff0097a9, BLUE = 0xff2d7fe0, GREEN = 0xff0a9a0a, PURPLE = 0xffa000a7, INDIGO = 0xff5f3fbc,
            ORANGE = 0xffd9532c, CRIMSON = 0xffb91d47, NAVY = 0xff0b57b8, DARK = 0xff1d1d1d;
    static final int TEXT = 0xffffffff, SOFT = 0xffd6d6d6, MUTED = 0xff9d9d9d;
    private static final int[] PALETTE = {TEAL, BLUE, GREEN, PURPLE, INDIGO, ORANGE, CRIMSON, NAVY};
    /** Accent every HUD element starts with. It would vanish on a blue tile. */
    static final int DEFAULT_ACCENT = 0xff79bfff;

    static final LegacyMenuFont HUGE = LegacyMenuFont.light(26), LARGE = LegacyMenuFont.light(16), HEADING = LegacyMenuFont.light(12);

    private static final Map<String, Integer> COLORS = Map.ofEntries(
            Map.entry("Watermark", PURPLE), Map.entry("Coordinates", TEAL), Map.entry("Clock", INDIGO),
            Map.entry("Radar", NAVY), Map.entry("Keystrokes", BLUE), Map.entry("Effects", GREEN),
            Map.entry("Armor", ORANGE), Map.entry("Inventory", NAVY), Map.entry("Session Info", TEAL),
            Map.entry("Motion Graph", INDIGO), Map.entry("Music", ORANGE), Map.entry("Kill Feed", CRIMSON),
            Map.entry("Block Counter", GREEN), Map.entry("Keybind List", PURPLE), Map.entry("Match Countdowns", ORANGE),
            Map.entry("Session Timeline", INDIGO), Map.entry("Network Graph", BLUE), Map.entry("Money Graph", GREEN),
            Map.entry("Candle", INDIGO), Map.entry("CPS", CRIMSON), Map.entry("Health", CRIMSON),
            Map.entry("Dynamic Island", NAVY), Map.entry("Voice Chat", GREEN),
            // Item grids and coloured server text need a neutral tile.
            Map.entry("Item Counter", DARK), Map.entry("Scoreboard", DARK), Map.entry("Custom Tab", DARK), Map.entry("Custom Chat", DARK),
            Map.entry("Custom GUIs", DARK), Map.entry("Custom Hotbar", DARK), Map.entry("Stalker", DARK));

    /** The first matching word decides, so narrower words come first. */
    private static final String[][] ICONS = {
            {"hud", "hud"}, {"click gui", "hud"}, {"clickgui", "hud"}, {"bed", "bed"}, {"chest", "chest"}, {"inventory", "chest"}, {"seller", "chest"},
            {"fish", "fish"}, {"crystal", "crystal"}, {"anchor", "crystal"}, {"surround", "shield"}, {"hole", "target"},
            {"armor", "shield"}, {"block hit", "shield"}, {"anti", "shield"}, {"totem", "heart"}, {"health", "heart"}, {"heal", "heart"},
            {"friend", "people"}, {"target", "target"}, {"aim", "target"}, {"reach", "target"}, {"hitbox", "target"}, {"trigger", "target"},
            {"aura", "sword"}, {"click", "sword"}, {"combat", "sword"}, {"critical", "sword"}, {"velocity", "wing"}, {"backtrack", "clock"},
            {"esp", "eye"}, {"xray", "eye"}, {"tracer", "eye"}, {"nametag", "eye"}, {"visual", "eye"}, {"invis", "eye"},
            {"bright", "sun"}, {"ambience", "sun"}, {"weather", "cloud"}, {"sky", "cloud"}, {"fog", "cloud"}, {"cloud", "cloud"},
            {"cam", "camera"}, {"zoom", "search"}, {"view", "camera"}, {"finder", "search"}, {"stalker", "search"},
            {"fly", "wing"}, {"elytra", "wing"}, {"glide", "wing"}, {"fall", "wing"}, {"jump", "wing"},
            {"sprint", "run"}, {"speed", "run"}, {"step", "run"}, {"move", "run"}, {"slow", "run"}, {"eagle", "run"}, {"walk", "run"},
            {"jesus", "drop"}, {"water", "drop"}, {"lava", "flame"}, {"fire", "flame"}, {"blink", "clock"}, {"lag", "clock"},
            {"delay", "clock"}, {"timer", "clock"}, {"ping", "clock"}, {"time", "clock"},
            {"scaffold", "box"}, {"block", "box"}, {"build", "box"}, {"tower", "box"}, {"place", "box"},
            {"mine", "pick"}, {"miner", "pick"}, {"tool", "pick"}, {"break", "pick"}, {"nuker", "pick"}, {"farm", "leaf"}, {"harvest", "leaf"}, {"breed", "heart"}, {"plant", "leaf"},
            {"music", "music"}, {"sound", "music"}, {"chat", "chat"}, {"say", "chat"}, {"spam", "chat"}, {"language", "globe"},
            {"key", "key"}, {"bind", "key"}, {"config", "gear"}, {"brand", "gear"}, {"statistic", "list"}, {"cosmetic", "brush"},
            {"color", "brush"}, {"model", "person"}, {"skin", "person"}, {"cape", "person"}, {"name", "person"}, {"pet", "smile"},
            {"arrow", "arrow"}, {"projectile", "arrow"}, {"trajector", "arrow"}, {"bow", "arrow"}, {"pearl", "arrow"},
            {"nes", "game"}, {"gta", "game"}, {"game", "game"}, {"slots", "game"}, {"chess", "game"}, {"battle", "game"},
            {"flag", "bell"}, {"notif", "bell"}, {"radar", "map"}, {"map", "map"}, {"chunk", "map"}, {"kill", "skull"}, {"death", "skull"},
            {"particle", "star"}, {"glow", "star"}, {"hat", "star"}, {"protect", "lock"}, {"swap", "wrench"}, {"auto", "wrench"}};

    private Metro() { }

    static int color(String name) {
        Integer own = COLORS.get(name);
        return own != null ? own : PALETTE[Math.floorMod(name.hashCode() * 31 >>> 3, PALETTE.length)];
    }

    /** Colour of the tile at a position in a group. Neighbours never share one. */
    static int color(String group, int index) {
        return PALETTE[Math.floorMod(group.hashCode() + index * 3 + index / PALETTE.length, PALETTE.length)];
    }

    static String icon(String name, String category) {
        String key = name.toLowerCase(java.util.Locale.ROOT);
        for (String[] entry : ICONS) if (key.contains(entry[0])) return entry[1];
        return switch (category) {
            case "Combat" -> "sword";
            case "Visual" -> "eye";
            case "Movement" -> "run";
            case "World" -> "globe";
            case "SMP" -> "leaf";
            case "Crystal PVP" -> "crystal";
            case "Meme" -> "smile";
            default -> "gear";
        };
    }

    static void icon(GuiGraphicsExtractor g, String name, float cx, float cy, int size, int tint) {
        SvgIconTextures.centered(g, "metro", name, cx, cy, size, tint);
    }

    /** Whether an element stands on a coloured tile, square or as a Wii channel. */
    static boolean on(HudLayout.Element element) { return NAME.equals(element.theme()) || Wii.on(element); }

    /** A changed accent recolours the whole tile. Dark tiles use it for their details instead. */
    static int color(HudLayout.Element element, int accent) {
        int own = color(element.name);
        if (own == DARK || (accent | 0xff000000) == DEFAULT_ACCENT) return own;
        int color = accent | 0xff000000;
        while (luminance(color) > .32f) color = ClickThemeDesign.mix(color, 0xff000000, .12f);
        return color;
    }

    /** White lettering has to stay readable on a colour the user picked. */
    private static float luminance(int color) {
        return (.2126f * channel(color >> 16) + .7152f * channel(color >> 8) + .0722f * channel(color));
    }

    private static float channel(int value) { return (float)Math.pow((value & 255) / 255f, 2.2); }

    /** Accented details are white on a coloured tile. */
    static int accent(HudLayout.Element element, int color) {
        return on(element) && color(element.name) != DARK ? color | 0x00ffffff : color;
    }

    /** Secondary grey text is a softened white on a coloured tile. */
    static int soft(HudLayout.Element element, int color) {
        return on(element) && color(element.name) != DARK ? ((color >>> 24) * 7 / 8) << 24 | 0x00ffffff : color;
    }

    static int light(int color, float amount) { return ClickThemeDesign.mix(color, color & 0xff000000 | 0xffffff, amount); }

    /** A tile is a little brighter towards its top edge. */
    static void tile(GuiGraphicsExtractor g, int x, int y, int w, int h, int color, float opacity) {
        if (w <= 0 || h <= 0 || opacity <= 0) return;
        int base = HudPrimitives.alpha(color, opacity);
        g.fillGradient(x, y, x + w, y + h, light(base, .07f), base);
        int edge = HudPrimitives.alpha(0x26ffffff, opacity);
        g.fill(x, y, x + w, y + 1, edge);
        if (h > 2) g.fill(x, y + 1, x + 1, y + h, edge);
    }

    static void hud(GuiGraphicsExtractor g, HudLayout.Element element, int accent, int x, int y, int w, int h, float opacity) {
        if (Wii.on(element)) Wii.hud(g, element, accent, x, y, w, h, opacity);
        else tile(g, x, y, w, h, color(element, accent), opacity * .94f);
    }

    /** Letters on a flat tile carry no shadow, which would also pull them off its centre. */
    static boolean flat(HudLayout.Element element) { return NAME.equals(element.theme()); }

    /** Selection frame around a hovered tile. */
    static void frame(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        g.fill(x - 1, y - 1, x + w + 1, y, color);
        g.fill(x - 1, y + h, x + w + 1, y + h + 1, color);
        g.fill(x - 1, y, x, y + h, color);
        g.fill(x + w, y, x + w + 1, y + h, color);
    }

    /** Folded corner with a check mark, as on a selected tile. */
    static void check(GuiGraphicsExtractor g, int right, int top, int size, int color) {
        for (int i = 0; i < size; i++) g.fill(right - size + i, top + i, right, top + i + 1, color);
        icon(g, "check", right - size * .32f, top + size * .32f, Math.max(5, Math.round(size * .5f)), TEXT);
    }

    static void button(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean primary, float hover, boolean active) {
        int accent = Glass.Theme.METRO.accent;
        g.fill(x, y, x + w, y + h, !active ? 0x18ffffff : primary ? light(accent, hover * .18f)
                : ClickThemeDesign.mix(0xff2b2b2b, 0xff505050, hover));
        if (!primary || hover > .5f) border(g, x, y, w, h, active ? hover > .5f ? 0xffffffff : 0x70ffffff : 0x28ffffff);
    }

    static void border(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        g.fill(x, y, x + w, y + 1, color);
        g.fill(x, y + h - 1, x + w, y + h, color);
        g.fill(x, y + 1, x + 1, y + h - 1, color);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
    }

    static void toggle(GuiGraphicsExtractor g, int x, int y, int w, int h, float on) {
        border(g, x, y, w, h, 0xffa6a6a6);
        g.fill(x + 2, y + 2, x + w - 2, y + h - 2, ClickThemeDesign.mix(0xff4a4a4a, Glass.Theme.METRO.accent, on));
        int thumb = Math.max(4, w / 5), left = x + Math.round((w - thumb) * on);
        g.fill(left, y - 1, left + thumb, y + h + 1, TEXT);
    }

    /** Dark start screen with the pale arcs behind the tiles. */
    static void background(GuiGraphicsExtractor g, int width, int height, int color) {
        g.fill(0, 0, width, height, color);
        int line = light(color, .045f) & 0x00ffffff | (color >>> 24) * 2 / 3 << 24;
        for (int i = 0; i < 5; i++) {
            float radius = height * (.34f + i * .13f);
            float x = width * (.12f + i * .23f), y = height * (i % 2 == 0 ? 1.08f : 1.2f);
            LegacyMenuPaint.espBox(g, x - radius, y - radius, 2 * radius, 2 * radius, radius, height * .012f, 0, line);
        }
    }

    /** Small caption that shrinks a step before it scrolls. */
    static void label(GuiGraphicsExtractor g, String text, int x, int y, int w) {
        (LegacyMenuFont.COMPACT.width(text) <= w ? LegacyMenuFont.COMPACT : LegacyMenuFont.TINY).scroll(g, text, x, y, w, 11, TEXT, false);
    }

    /** Largest light face the text fits in. */
    static LegacyMenuFont title(String text, int room) {
        return LARGE.width(text) <= room ? LARGE : HEADING.width(text) <= room ? HEADING : LegacyMenuFont.COMPACT;
    }

    /** A pressable tile with an icon in the middle and its name in the lower left corner. */
    static class Tile extends AbstractButton {
        final String icon;
        final int color;
        private final Runnable action;
        private final String detail;
        private float hover;
        private long frame = System.nanoTime();

        Tile(int x, int y, int w, int h, String label, String detail, String icon, int color, Runnable action) {
            super(x, y, w, h, Component.literal(label));
            this.icon = icon;
            this.color = color;
            this.detail = detail;
            this.action = action;
        }

        @Override public void onPress(InputWithModifiers input) { action.run(); }
        @Override protected void updateWidgetNarration(NarrationElementOutput output) { defaultButtonNarrationText(output); }

        @Override protected void extractContents(GuiGraphicsExtractor g) {
            long now = System.nanoTime();
            hover += ((active && (isHovered() || isFocused()) ? 1 : 0) - hover) * (float)(1 - Math.exp(-(now - frame) / 1e9 * 20));
            frame = now;
            int x = getX(), y = getY();
            tile(g, x, y, width, height, active ? light(color, hover * .1f) : ClickThemeDesign.mix(color, DARK, .6f), 1);
            if (hover > .02f) frame(g, x, y, width, height, HudPrimitives.alpha(0xffffffff, hover * .8f));
            content(g, x, y);
        }

        void content(GuiGraphicsExtractor g, int x, int y) {
            boolean wide = width > height * 3 / 2;
            int size = Math.round(height * (detail.isEmpty() ? .46f : .42f));
            if (wide && !detail.isEmpty()) {
                icon(g, icon, x + height * .42f, y + height * .4f, size, TEXT);
                int left = x + Math.round(height * .78f), room = x + width - left - 5;
                var face = title(getMessage().getString(), room);
                face.aligned(g, face.fit(getMessage().getString(), room), left, y + height * .32f, TEXT);
                var small = LegacyMenuFont.COMPACT;
                var lines = small.wrap(detail, room);
                if (lines.size() > 2) lines = (small = LegacyMenuFont.TINY).wrap(detail, room);
                for (int i = 0; i < Math.min(2, lines.size()); i++)
                    small.aligned(g, small.fit(i == 1 && lines.size() > 2 ? lines.get(i) + " …" : lines.get(i), room),
                            left, y + height * .58f + i * 10, 0xe6ffffff);
                return;
            }
            icon(g, icon, x + width / 2f, y + height * .42f, size, TEXT);
            label(g, getMessage().getString(), x + 5, y + height - 13, width - 9);
        }
    }
}
