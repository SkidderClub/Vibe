package dev.vibe.ui.menu;

import java.io.IOException;
import java.io.StringWriter;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import net.fabricmc.loader.api.FabricLoader;

/** Uses the same active theme and custom theme files as Legacy. */
public final class FabricMenuThemes {
    private static final Path GAME = FabricLoader.getInstance().getGameDir();
    private static final Path PREFERENCES = GAME.resolve("vibe/menu.properties");
    private static final MenuThemeStore STORE = new MenuThemeStore(GAME);
    private static MenuTheme active = read();

    private FabricMenuThemes() { }

    public static MenuTheme active() { return active; }
    public static List<MenuTheme> custom() { return List.copyOf(STORE.custom); }

    public static MenuTheme automatic(String shader) {
        int color = STORE.shaderColors.getOrDefault(shader, ShaderThemeColors.fallback(shader));
        return MenuTheme.automatic(shader, color);
    }

    public static boolean hasSample(String shader) { return STORE.shaderColors.containsKey(shader); }

    public static int sample(String shader, ByteBuffer pixels) {
        int color = ShaderThemeColors.sample(pixels);
        if (STORE.shaderColors.putIfAbsent(shader, color) != null) return STORE.shaderColors.get(shader);
        try {
            STORE.save();
            if (active != null && active.automatic() && active.shader.equals(shader)) {
                MenuTheme adjusted = active.copy();
                adjusted.first = adjusted.second = color;
                activate(adjusted);
            }
        } catch (IOException ignored) { }
        return color;
    }

    public static void activate(MenuTheme theme) throws IOException {
        theme.validate();
        Properties properties = new Properties();
        if (Files.isRegularFile(PREFERENCES)) {
            try (var in = Files.newInputStream(PREFERENCES)) { properties.load(in); }
        }
        properties.setProperty("themeId", theme.id);
        properties.setProperty("shader", theme.shader);
        properties.setProperty("name", theme.name);
        properties.setProperty("background", Boolean.toString(theme.background));
        properties.setProperty("menuStyle", theme.menuStyle);
        properties.setProperty("colorMode", theme.colorMode);
        properties.setProperty("colorSpeed", Double.toString(theme.speed));
        properties.setProperty("color1", String.format("%08X", theme.first));
        properties.setProperty("color2", String.format("%08X", theme.second));
        StringWriter writer = new StringWriter();
        properties.store(writer, "Vibe menu theme");
        MenuThemeStore.write(PREFERENCES, writer.toString());
        active = theme.copy();
    }

    public static void save(MenuTheme theme) throws IOException {
        theme.validate();
        List<MenuTheme> previous = new ArrayList<>(STORE.custom);
        STORE.custom.removeIf(item -> item.id.equals(theme.id));
        if (STORE.custom.size() >= 64) throw new IllegalArgumentException("Keep up to 64 custom themes.");
        STORE.custom.add(theme.copy());
        try { STORE.save(); }
        catch (IOException error) {
            STORE.custom.clear();
            STORE.custom.addAll(previous);
            throw error;
        }
        activate(theme);
    }

    public static void delete(MenuTheme theme) throws IOException {
        List<MenuTheme> previous = new ArrayList<>(STORE.custom);
        STORE.custom.removeIf(item -> item.id.equals(theme.id));
        try { STORE.save(); }
        catch (IOException error) {
            STORE.custom.clear();
            STORE.custom.addAll(previous);
            throw error;
        }
        if (active != null && active.id.equals(theme.id)) activate(automatic("prestige.frag"));
    }

    private static MenuTheme read() {
        Properties values = new Properties();
        try (var in = Files.newInputStream(PREFERENCES)) {
            values.load(in);
            if (!values.containsKey("shader")) return null;
            MenuTheme theme = automatic(values.getProperty("shader"));
            theme.id = values.getProperty("themeId", theme.id);
            theme.name = values.getProperty("name", theme.name);
            theme.menuStyle = values.getProperty("menuStyle", "Lavalamp");
            theme.background = Boolean.parseBoolean(values.getProperty("background", "true"));
            theme.colorMode = values.getProperty("colorMode", "Solid");
            theme.first = MenuPalette.parse(values.getProperty("color1", Integer.toHexString(theme.first)));
            theme.second = MenuPalette.parse(values.getProperty("color2", Integer.toHexString(theme.second)));
            theme.speed = Double.parseDouble(values.getProperty("colorSpeed", "1"));
            theme.validate();
            return theme;
        } catch (IOException | RuntimeException error) { return null; }
    }
}
