package dev.vibe.fabric.screen;

import static dev.vibe.fabric.screen.XpTheme.*;

import dev.vibe.language.LanguageManager;
import java.awt.Font;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.component.ResolvableProfile;

/** The Windows XP title screen: desktop icons, a taskbar and a start menu that is open on arrival. */
final class XpDesktop {
    static final int TASKBAR = 22;
    private static final int WIDTH = 238, LEFT = 128, HEAD = 36, BODY = 116, FOOT = 24;
    private static final int CELL_W = 62, CELL_H = 50;
    private static final int WALL_W = 1600, WALL_H = 900;
    private static final LegacyMenuFont NAME = LegacyMenuFont.desktop("Trebuchet MS", Font.BOLD, 12);
    private static Identifier wallpaper;

    private interface Face { void draw(GuiGraphicsExtractor g, Tile tile, boolean hot); }

    private final VibeHome home;
    private final List<Tile> icons = new ArrayList<>(), tasks = new ArrayList<>(), menu = new ArrayList<>();
    private boolean open = true;
    private Tile flag, changelog;
    private int width, taskY, menuY;

    XpDesktop(VibeHome home) { this.home = home; }

    void init(int width, int height) {
        this.width = width;
        icons.clear();
        tasks.clear();
        menu.clear();
        taskY = height - TASKBAR;
        menuY = taskY - HEAD - BODY - FOOT;
        icons();
        tile(tasks, "Start", 0, taskY, START, TASKBAR, () -> show(!open), (g, t, hot) -> { });
        flag = tile(tasks, "Language", width - TRAY - 34, taskY + 1, 32, TASKBAR - 2, () -> home.act("Language"), (g, t, hot) -> {
            if (hot) g.fill(t.getX(), t.getY(), t.getX() + t.getWidth(), t.getY() + t.getHeight(), 0x40ffffff);
            LanguageFlagTextures.draw(g, LanguageManager.selectedLanguage(), t.getX() + 4, t.getY() + 2);
        });
        tile(menu, "Alt Manager", 2, menuY + 2, WIDTH - 4, HEAD - 4, () -> home.act("Alt Manager"), this::account);
        int y = menuY + HEAD + 3;
        big("Singleplayer", "Your worlds", XpIcon.GRASS, y);
        big("Multiplayer", "Find a server", XpIcon.INTERNET, y + 30);
        small("Themes", XpIcon.DISPLAY, 3, y + 67, LEFT - 4, 21);
        small("Mods", XpIcon.FOLDER, 3, y + 88, LEFT - 4, 21);
        String[] names = {"Options", "Click GUI", "HUD Editor", "Changelog", "Discord", "Licenses"};
        XpIcon[] images = {XpIcon.GEAR, XpIcon.BROWSER, XpIcon.CHART, XpIcon.PAGE, XpIcon.CHAT, XpIcon.SHIELD};
        for (int i = 0; i < names.length; i++) small(names[i], images[i], LEFT + 2, y + i * 18, WIDTH - LEFT - 4, 18);
        tile(menu, "Quit", WIDTH - 62, taskY - FOOT + 2, 58, FOOT - 4, () -> home.act("Quit"), (g, t, hot) -> {
            if (hot) g.fill(t.getX(), t.getY(), t.getX() + t.getWidth(), t.getY() + t.getHeight(), 0x38ffffff);
            XpIcon.POWER.draw(g, t.getX() + 5, t.getY() + 3, 14);
            TEXT.aligned(g, t.getMessage().getString(), t.getX() + 24, t.getY() + t.getHeight() / 2f, -1);
        });
        // Last, so the start menu entry of the same name comes first for the keyboard.
        changelog = tile(tasks, "Changelog", START + 4, taskY + 2, Math.max(1, Math.min(120, width - START - TRAY - 46)), TASKBAR - 4,
                action("Changelog"), (g, t, hot) -> {
            task(g, t.getX(), t.getY(), t.getWidth(), t.getHeight(), true, hot);
            XpIcon.PAGE.draw(g, t.getX() + 4, t.getY() + 3, 12);
            TEXT.aligned(g, TEXT.fit(t.getMessage().getString(), t.getWidth() - 24), t.getX() + 20, taskY + TASKBAR / 2f, -1);
        });
        show(open);
    }

    void changelogShown(boolean shown) { if (changelog != null) changelog.shown(shown); }

    /** Icons fill the room above the start menu. On a short screen they stand beside it. */
    private void icons() {
        String[] names = {"Singleplayer", "Multiplayer", "Alt Manager", "Mods", "Themes", "Discord"};
        XpIcon[] images = {XpIcon.GRASS, XpIcon.INTERNET, XpIcon.USER, XpIcon.FOLDER, XpIcon.DISPLAY, XpIcon.CHAT};
        int rows = (menuY - 10) / CELL_H, left = 6;
        if (rows == 0) {
            rows = Math.max(1, (taskY - 8) / CELL_H);
            left = WIDTH + 6;
        }
        for (int i = 0; i < names.length; i++) {
            int x = left + i / rows * CELL_W;
            if (x + CELL_W > width) break;
            XpIcon image = images[i];
            tile(icons, names[i], x, 8 + i % rows * CELL_H, CELL_W - 2, CELL_H - 4, action(names[i]), (g, t, hot) -> {
                int middle = t.getX() + t.getWidth() / 2, textY = t.getY() + 32;
                image.draw(g, middle - 14, t.getY() + 1, 28, t.active ? -1 : 0x80ffffff);
                String label = TEXT.fit(t.getMessage().getString(), t.getWidth());
                int half = (int)Math.ceil(TEXT.width(label) / 2) + 2;
                if (hot) g.fill(middle - half, textY, middle + half, textY + 12, 0xff316ac5);
                else TEXT.centered(g, label, t.getX() + .5f, textY + .5f, t.getWidth(), 12, 0xd0000000);
                TEXT.centered(g, label, t.getX(), textY, t.getWidth(), 12, -1);
            }).active = available(names[i]);
        }
    }

    private boolean available(String name) { return !name.equals("Multiplayer") || Minecraft.getInstance().allowsMultiplayer(); }
    private Runnable action(String name) { return () -> home.act(name); }

    private Tile tile(List<Tile> group, String name, int x, int y, int w, int h, Runnable action, Face face) {
        var tile = new Tile(name, x, y, w, h, action, face);
        group.add(tile);
        home.place(tile);
        return tile;
    }

    private void big(String name, String detail, XpIcon icon, int y) {
        tile(menu, name, 3, y, LEFT - 4, 30, action(name), (g, t, hot) -> {
            int color = row(g, t, hot);
            icon.draw(g, t.getX() + 4, t.getY() + 4, 22, t.active ? -1 : 0x80ffffff);
            BOLD.aligned(g, BOLD.fit(t.getMessage().getString(), t.getWidth() - 34), t.getX() + 31, t.getY() + 10, color);
            TEXT.aligned(g, TEXT.fit(detail, t.getWidth() - 34), t.getX() + 31, t.getY() + 20.5f, hot ? -1 : 0xff6f6f6f);
        }).active = available(name);
    }

    private void small(String name, XpIcon icon, int x, int y, int w, int h) {
        tile(menu, name, x, y, w, h, action(name), (g, t, hot) -> {
            int color = row(g, t, hot), size = h > 18 ? 16 : 13;
            icon.draw(g, x + 4, y + (h - size) / 2, size);
            TEXT.aligned(g, TEXT.fit(t.getMessage().getString(), w - size - 11), x + size + 9, y + h / 2f, color);
        });
    }

    private static int row(GuiGraphicsExtractor g, Tile t, boolean hot) {
        if (hot) g.fill(t.getX(), t.getY(), t.getX() + t.getWidth(), t.getY() + t.getHeight(), 0xff2f71cd);
        return hot ? -1 : !t.active ? 0xff9a9a9a : t.getX() < LEFT ? INK : 0xff0a246a;
    }

    private void account(GuiGraphicsExtractor g, Tile t, boolean hot) {
        var client = Minecraft.getInstance();
        int x = t.getX() + 6, y = t.getY() + 3;
        XpSkin.draw(g, hot ? "account_hot" : "account", x - 2, y - 2, 30, 30, 30, -1, (pen, w, h) -> {
            pen.setColor(new java.awt.Color(hot ? 0xffd77a : 0xdfe9ff));
            pen.fillRoundRect(0, 0, w, h, 8, 8);
        });
        PlayerFaceExtractor.extractRenderState(g, ResolvableProfile.createResolved(client.getGameProfile()), x, y, 26);
        String name = NAME.fit(client.getUser().getName(), t.getWidth() - 48);
        NAME.aligned(g, name, x + 34.5f, y + 9.5f, 0xb0102c6c);
        NAME.aligned(g, name, x + 34, y + 9, -1);
        TEXT.aligned(g, t.getMessage().getString(), x + 34, y + 21, hot ? -1 : 0xffd6e4ff);
    }

    boolean open() { return open; }

    void show(boolean open) {
        this.open = open;
        menu.forEach(tile -> tile.shown(open));
    }

    boolean insideMenu(double x, double y) { return open && x < WIDTH && y >= menuY && y < taskY; }

    /** A click on the bare desktop puts the start menu away. */
    void clickedDesktop(double y) { if (y < taskY) show(false); }

    void draw(GuiGraphicsExtractor g, String version, String counts) {
        shadowed(g, version, taskY - 25);
        shadowed(g, counts, taskY - 13);
        icons.forEach(tile -> tile.extractRenderState(g));
        taskbar(g, 0, taskY, width, TASKBAR, open || tasks.getFirst().isHovered());
        tasks.forEach(tile -> tile.extractRenderState(g));
        if (!open) return;
        g.fillGradient(WIDTH, menuY + 6, WIDTH + 4, taskY, 0x50000000, 0x50000000);
        XpSkin.draw(g, "start_menu", 0, menuY, WIDTH, HEAD + BODY + FOOT, 8, -1, (pen, w, h) -> {
            int head = 2 * HEAD, foot = h - 2 * FOOT;
            pen.setPaint(XpSkin.vertical(0, head, 0, 0x1e55c4, 6, 0x4f97f2, 12, 0x2f78e0, 45, 0x2468d6, 85, 0x3c84ea, 100, 0x4a90ee));
            pen.fillRoundRect(0, 0, w, h, 14, 14);
            pen.setPaint(XpSkin.vertical(foot, h, 0, 0x4a90ee, 10, 0x2a6fdc, 60, 0x2264d2, 100, 0x1a4fb4));
            pen.fillRect(0, foot, w, h - foot);
            pen.setColor(new java.awt.Color(0x1f56c0));
            pen.fillRect(0, head, w, foot - head);
        });
        int top = menuY + HEAD, bottom = taskY - FOOT;
        g.fill(2, top, LEFT, bottom, -1);
        g.fill(LEFT, top, WIDTH - 2, bottom, 0xffd3e5fa);
        g.fill(LEFT, top, LEFT + 1, bottom, 0xff95bdee);
        g.fillGradient(2, top - 1, WIDTH - 2, top + 1, 0xfff59b34, 0xffffd59b);
        g.fill(10, top + 66, LEFT - 8, top + 67, 0xffd0d0c8);
        menu.forEach(tile -> tile.extractRenderState(g));
    }

    void tooltip(GuiGraphicsExtractor g) {
        if (!flag.isHovered()) return;
        String name = TEXT.fit(LanguageManager.displayName(LanguageManager.selectedLanguage()), 150);
        int w = (int)Math.ceil(TEXT.width(name)) + 8, x = Math.min(flag.getX(), width - w - 2), y = taskY - 16;
        g.fill(x, y, x + w, y + 13, 0xff000000);
        g.fill(x + 1, y + 1, x + w - 1, y + 12, 0xffffffe1);
        TEXT.aligned(g, name, x + 4, y + 6.5f, INK);
    }

    private void shadowed(GuiGraphicsExtractor g, String value, int y) {
        float x = width - 6 - TEXT.width(value);
        TEXT.draw(g, value, x + .5f, y + .5f, 0xb0000000);
        TEXT.draw(g, value, x, y, -1);
    }

    /** Covers the area without stretching the picture. */
    static void wallpaper(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        if (w <= 0 || h <= 0) return;
        if (wallpaper == null) wallpaper = XpSkin.upload("wallpaper", landscape());
        double fit = Math.min(WALL_W / (double)w, WALL_H / (double)h);
        int cropW = Math.max(1, (int)(w * fit)), cropH = Math.max(1, (int)(h * fit));
        g.blit(GuiPipeline.TEXTURED, wallpaper, x, y, (WALL_W - cropW) / 2f, (WALL_H - cropH) * .6f, w, h, cropW, cropH, WALL_W, WALL_H, -1);
    }

    /** Green hills under a summer sky, painted here so the mod carries no picture of its own. */
    private static BufferedImage landscape() {
        int[] pixels = new int[WALL_W * WALL_H];
        IntStream.range(0, WALL_H).parallel().forEach(row -> {
            for (int column = 0; column < WALL_W; column++) pixels[row * WALL_W + column] = pixel(column / (double)WALL_H, row / (double)WALL_H);
        });
        var image = new BufferedImage(WALL_W, WALL_H, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0, 0, WALL_W, WALL_H, pixels, 0, WALL_W);
        return image;
    }

    private static int pixel(double x, double y) {
        double front = .70 - .13 * Math.exp(-Math.pow((x - 1.22) / .52, 2)) + .035 * Math.sin(x * 2.1 + .4);
        double back = .655 - .05 * Math.exp(-Math.pow((x - .22) / .34, 2)) + .012 * Math.sin(x * 5);
        double edge = 1.2 / WALL_H;
        int color = sky(x, y);
        if (y > back - edge) {
            double depth = Math.clamp((y - back) / .12, 0, 1);
            int hill = mix(0x5f9a3c, 0x3f7f2a, depth + .3 * (noise(x * 30, y * 90) - .5));
            color = mix(color, hill, Math.clamp((y - back) / edge + 1, 0, 1));
        }
        if (y > front - edge) {
            double depth = Math.clamp((y - front) / (1 - front), 0, 1);
            double shade = fractal(x * 2.4 + 3, (y - front) * 6 + x, 4);
            int hill = mix(mix(0x8cc63e, 0x4f9a22, Math.pow(depth, .7)), 0x2f7416, Math.clamp((shade - .42) * 1.9, 0, .75));
            double blades = noise(x * 420, y * 170) * .6 + noise(x * 160, y * 60) * .4 - .5;
            hill = blades > 0 ? mix(hill, 0xc3e36a, blades * (.25 + .35 * depth)) : mix(hill, 0x1f5a10, -blades * (.3 + .5 * depth));
            color = mix(color, hill, Math.clamp((y - front) / edge + 1, 0, 1));
        }
        return 0xff000000 | color;
    }

    private static int sky(double x, double y) {
        double height = Math.clamp(y / .68, 0, 1);
        int color = height < .55 ? mix(0x2360c4, 0x5b95e4, height / .55) : mix(0x5b95e4, 0xc4dcf6, (height - .55) / .45);
        // Clouds get flatter and closer together toward the horizon.
        double spread = 1 / (.32 + .9 * (1 - height));
        double cloud = fractal(x * 2.3 * spread + 7, y * 5.2 * spread + 2, 5);
        double cover = Math.clamp((cloud - .53) * 4.2, 0, 1);
        double lit = Math.clamp((cloud - .5) * 3, 0, 1);
        return mix(color, mix(0xdce8f8, 0xffffff, lit), cover * cover * (3 - 2 * cover) * .92);
    }

    private static double fractal(double x, double y, int octaves) {
        double sum = 0, size = .5, total = 0;
        for (int i = 0; i < octaves; i++) {
            sum += size * noise(x, y);
            total += size;
            size /= 2;
            x = x * 2.03 + 11.3;
            y = y * 2.03 + 5.7;
        }
        return sum / total;
    }

    private static double noise(double x, double y) {
        int column = (int)Math.floor(x), row = (int)Math.floor(y);
        double u = x - column, v = y - row;
        u = u * u * (3 - 2 * u);
        v = v * v * (3 - 2 * v);
        double top = hash(column, row) * (1 - u) + hash(column + 1, row) * u;
        double bottom = hash(column, row + 1) * (1 - u) + hash(column + 1, row + 1) * u;
        return top * (1 - v) + bottom * v;
    }

    private static double hash(int x, int y) {
        int value = x * 374761393 + y * 668265263;
        value = (value ^ value >>> 13) * 1274126177;
        return ((value ^ value >>> 16) & 0xffff) / 65535d;
    }

    private static int mix(int from, int to, double amount) {
        double t = Math.clamp(amount, 0, 1);
        int color = 0;
        for (int shift = 0; shift <= 16; shift += 8) {
            int a = from >> shift & 255, b = to >> shift & 255;
            color |= (int)Math.round(a + (b - a) * t) << shift;
        }
        return color;
    }

    /** Small desktop for a theme card. */
    static void thumbnail(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        int bar = Math.clamp(h / 7, 5, 12);
        wallpaper(g, x, y, w, h - bar);
        g.fillGradient(x, y + h - bar, x + w, y + h, 0xff3f8cf0, 0xff1c4fc0);
        g.fillGradient(x, y + h - bar, x + bar * 3, y + h, 0xff5fb556, 0xff2c7d2a);
        XpIcon.FLAG.draw(g, x + 2, y + h - bar, bar);
        int menuW = Math.min(46, w / 3), menuH = Math.min(38, h - bar - 6), top = y + h - bar - menuH;
        if (menuH < 14) return;
        g.fill(x, top, x + menuW, y + h - bar, 0xff2a6fdc);
        g.fill(x + 1, top + 6, x + menuW / 2, y + h - bar - 4, -1);
        g.fill(x + menuW / 2, top + 6, x + menuW - 1, y + h - bar - 4, 0xffd3e5fa);
    }

    private static final class Tile extends Glass.Control {
        private final Face face;

        Tile(String name, int x, int y, int w, int h, Runnable action, Face face) {
            super(Glass.Theme.LUNA, x, y, w, h, name, false, action);
            this.face = face;
        }

        @Override protected void extractContents(GuiGraphicsExtractor g) { face.draw(g, this, active && (isHovered() || isFocused())); }
    }
}
