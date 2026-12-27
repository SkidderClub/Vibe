package dev.vibe.fabric.screen;

import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.language.LanguageManager;
import dev.vibe.ui.menu.VibeChangelog;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.input.MouseButtonEvent;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.SafetyScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.component.ResolvableProfile;

/** Vibe's Legacy title layout over native 26.4 world and server selection. */
public final class VibeHome extends TitleScreen {
    private int startX, startY, startStep;
    private int x, y, w, h, totalSettings, headX, headY, headSize;
    private int drawerX, drawerWidth, drawerOffset, drawerHeight, dragOffset;
    private boolean drawerOpen, drawerOverlay, draggingDrawer;
    private boolean launcherRequestPending = true;
    private float drawerProgress;
    private long drawerFrame;
    private final List<Note> notes = new ArrayList<>();
    private Glass.Control drawerClose;
    private final XpDesktop desktop = new XpDesktop(this);
    private boolean xp;
    private int cardY, cardHeight;
    private AccountsScreen folding;
    private long foldStart;
    static final float FOLD = .26f;

    record Area(int x, int y, int width, int height) { }

    /** The main panel. Pages that open inside it use the same bounds. */
    static Area area(int width, int height) {
        int w = Math.min(360, width - 24), h = Math.min(height >= 300 ? 300 : 252, height - 20);
        return new Area((width - w) / 2, (height - h) / 2, w, h);
    }

    /** Whether the account manager opens in the main panel, where the account is shown. */
    static boolean hostsAccounts() {
        var theme = MenuBackdrops.theme();
        return theme != Glass.Theme.LUNA && theme != Glass.Theme.METRO && theme != Glass.Theme.WIIMENU;
    }

    @Override public Component getTitle() { return Component.literal("Vibe"); }

    @Override public void tick() {
        super.tick();
        if (!launcherRequestPending) return;
        launcherRequestPending = false;
        if (dev.vibe.launcher.LauncherBridge.consumeAccountsRequest(FabricLoader.getInstance().getGameDir().toFile())) {
            act("Alt Manager");
        }
    }

    /** What each menu entry does, shared by both layouts. */
    void act(String name) {
        switch (name) {
            case "Singleplayer" -> minecraft.gui.setScreen(new VibeWorlds(this));
            case "Multiplayer" -> minecraft.gui.setScreen(minecraft.options.skipMultiplayerWarning
                    ? new VibeMultiplayer(this) : new SafetyScreen(this));
            case "Alt Manager" -> {
                if (hostsAccounts()) MenuCompositor.stayOpen();
                minecraft.gui.setScreen(new AccountsScreen(this));
            }
            case "Gallery" -> minecraft.gui.setScreen(new BackgroundGallery(this));
            case "Font" -> minecraft.gui.setScreen(new TypefaceScreen(this));
            case "Discord" -> ConfirmLinkScreen.confirmLinkNow(this, URI.create("https://dsc.gg/vibe-skidder-club"));
            case "Themes" -> minecraft.gui.setScreen(new MenuThemeScreen(this));
            case "Mods" -> minecraft.gui.setScreen(new MenuDocumentScreen(this, "Mods", null));
            case "Options" -> minecraft.gui.setScreen(new OptionsScreen(this, minecraft.options));
            case "Licenses" -> minecraft.gui.setScreen(new MenuDocumentScreen(this, "Licences", "THIRD_PARTY_NOTICES.md"));
            case "Changelog" -> toggleDrawer(!drawerOpen);
            case "Language" -> minecraft.gui.setScreen(new VibeLanguages(this));
            case "Click GUI" -> minecraft.gui.setScreen(new ClickGui(this));
            case "Tools" -> minecraft.gui.setScreen(new ToolScreen.Index(this));
            case "HUD Editor" -> minecraft.gui.setScreen(HudEditor.create(this));
            case "Quit" -> minecraft.stop();
            default -> throw new IllegalArgumentException(name);
        }
    }

    void place(Glass.Control control) { addRenderableWidget(control); }

    private void initDesktop() {
        desktop.init(width, height);
        int room = height - XpDesktop.TASKBAR;
        drawerOverlay = false;
        drawerWidth = Math.min(300, width - 24);
        drawerX = width - drawerWidth - 10;
        h = Math.min(300, room - 16);
        y = Math.max(8, (room - h) / 3);
        drawerClose = new Glass.Control(MenuBackdrops.theme(), drawerX + drawerWidth - 13, y + 1, 12, 12, "Close", false,
                () -> toggleDrawer(false)) {
            @Override protected void extractContents(GuiGraphicsExtractor graphics) {
                XpTheme.caption(graphics, getX(), getY(), "Close", isHovered() || isFocused());
            }
        };
        place(drawerClose);
    }

    private void finishInit() {
        drawerClose.shown(drawerOpen);
        desktop.changelogShown(drawerOpen);
        notes.clear();
        if (drawerOpen) toggleDrawer(true);
        totalSettings = 0;
        VibeFabric.MODULES.visitSettings(setting -> totalSettings++);
    }

    @Override protected void init() {
        xp = MenuBackdrops.theme() == Glass.Theme.LUNA;
        if (MenuBackdrops.theme() == Glass.Theme.WIIMENU) {
            channels();
            finishInit();
            return;
        }
        if (MenuBackdrops.theme() == Glass.Theme.METRO) {
            startScreen();
            finishInit();
            return;
        }
        if (xp) {
            initDesktop();
            finishInit();
            return;
        }
        var area = area(width, height);
        x = area.x();
        y = area.y();
        w = area.width();
        h = area.height();
        int left = x + 16, innerWidth = w - 32;
        boolean large = h >= 280;
        int gap = large ? 8 : 5, mainHeight = large ? 42 : 24;
        int smallHeight = large ? 30 : 22, accountHeight = large ? 40 : 30;
        int body = y + (large ? 64 : 42);
        int accountY = body + 2 * (mainHeight + gap);
        int footer = accountY + accountHeight + gap;
        int bottom = footer + smallHeight + gap;
        cardY = accountY;
        cardHeight = accountHeight;
        int quarter = (innerWidth - 3 * gap) / 4, third = (innerWidth - smallHeight - 3 * gap) / 3;
        var singleplayer = add("Singleplayer", left, body, innerWidth, mainHeight, true,
                () -> act("Singleplayer"));
        var multiplayer = add("Multiplayer", left, body + mainHeight + gap, innerWidth, mainHeight, true, () -> act("Multiplayer"));
        multiplayer.active = minecraft.allowsMultiplayer();
        if (large) {
            singleplayer.detail("Your worlds, ready to explore", 0);
            multiplayer.detail("Find your next server", 0);
        }
        headSize = large ? 30 : 24;
        headX = left + 7;
        headY = accountY + (accountHeight - headSize) / 2;
        add("Alt Manager", left, accountY, innerWidth, accountHeight, false,
                () -> act("Alt Manager"))
                .detail(minecraft.getUser().getName(), headSize + 5).title("Playing as");
        String[] row = {"Discord", "Themes", "Gallery", "Mods"};
        for (int i = 0; i < row.length; i++) {
            String name = row[i];
            add(name, left + i * (quarter + gap), footer, i == 3 ? innerWidth - 3 * (quarter + gap) : quarter, smallHeight, false, () -> act(name));
        }
        place(new MenuMode.Toggle(MenuBackdrops.theme(), left, bottom, smallHeight));
        int after = left + smallHeight + gap;
        add("Font", after, bottom, third, smallHeight, false, () -> act("Font"));
        add("Options", after + third + gap, bottom, third, smallHeight, false, () -> act("Options"));
        add("Quit", after + 2 * (third + gap), bottom, left + innerWidth - after - 2 * (third + gap), smallHeight, false, minecraft::stop);
        int headerWidth = Math.min(72, (w - 100) / 2);
        int licensesWidth = Math.min(84, (w - 100) / 2);
        add("Licenses", x + w - 24 - headerWidth - licensesWidth, y + 13, licensesWidth, 22, false,
                () -> act("Licenses"));
        add("Changelog", x + w - 16 - headerWidth, y + 13, headerWidth, 22, false,
                () -> act("Changelog"));
        int available = width - (x + w) - 24;
        drawerOverlay = available < 260;
        drawerWidth = drawerOverlay ? w : Math.min(300, available);
        drawerX = drawerOverlay ? x : x + w + 12;
        drawerClose = add("Close", drawerX + drawerWidth - 60, y + 12, 46, 24, false, () -> toggleDrawer(false));
        add("Language", 8, height - 32, 34, 24, false,
                () -> act("Language")).title("");
        finishInit();
    }

    /** The Windows 8 layout: three groups of tiles below a large heading, the account in the upper right corner. */
    private void startScreen() {
        x = y = 0;
        w = width;
        h = height;
        int gap = 4, between = 16, header = Math.clamp(height / 4, 44, 96);
        int unit = Math.clamp(Math.min((height - header - 34 - 2 * gap) / 3, (width - 32 - 2 * between - 3 * gap) / 6), 28, 86);
        int wide = 2 * unit + gap, total = 3 * wide + 2 * between;
        startX = Math.max(8, Math.min(width / 12, (width - total) / 2));
        startY = header + 14;
        startStep = wide + between;
        int row = unit + gap, second = startX + startStep, third = second + startStep;
        tile(startX, startY, wide, unit, "Singleplayer", "Your worlds, ready to explore", "play", Metro.GREEN,
                () -> act("Singleplayer"));
        tile(startX, startY + row, wide, unit, "Multiplayer", "Find your next server", "globe", Metro.BLUE, () -> act("Multiplayer")).active = minecraft.allowsMultiplayer();
        tile(startX, startY + 2 * row, unit, unit, "Options", "", "gear", Metro.INDIGO,
                () -> act("Options"));
        tile(startX + row, startY + 2 * row, unit, unit, "Quit", "", "power", Metro.CRIMSON, minecraft::stop);

        addRenderableWidget(new Metro.Tile(second, startY, wide, unit, "Vibe", "", "gear", Metro.PURPLE,
                () -> minecraft.gui.setScreen(new ClickGui(this))) {
            @Override void content(GuiGraphicsExtractor g, int x, int y) {
                int logo = Math.round(height * .72f), left = x + logo + 10, room = width - logo - 14;
                HudGhosts.logo(g, x + 5, y + (height - logo) / 2, logo);
                Metro.LARGE.aligned(g, "Vibe", left, y + height * .24f, Metro.TEXT);
                String version = "v" + FabricLoader.getInstance().getModContainer("vibe").orElseThrow().getMetadata().getVersion().getFriendlyString();
                var lines = height < 52 ? List.of(version, VibeFabric.MODULES.all.size() + " modules")
                        : List.of(version, VibeFabric.MODULES.all.size() + " modules", totalSettings + " settings");
                float step = height * .52f / lines.size();
                for (int i = 0; i < lines.size(); i++)
                    Metro.label(g, lines.get(i), left, Math.round(y + height * .42f + (i + .5f) * step) - 5, room);
            }
        });
        tile(second, startY + row, unit, unit, "HUD Editor", "", "hud", Metro.TEAL, () -> minecraft.gui.setScreen(HudEditor.create(this)));
        tile(second + row, startY + row, unit, unit, "Themes", "", "brush", Metro.ORANGE,
                () -> act("Themes"));
        tile(second, startY + 2 * row, wide, unit, "Changelog", "Latest & previous updates", "list", Metro.NAVY, () -> act("Changelog"));

        tile(third, startY, unit, unit, "Discord", "", "chat", Metro.INDIGO,
                () -> act("Discord"));
        tile(third + row, startY, unit, unit, "Mods", "", "puzzle", Metro.GREEN,
                () -> act("Mods"));
        tile(third, startY + row, wide, unit, "Alt Manager", "Switch between your accounts", "people", Metro.CRIMSON,
                () -> act("Alt Manager"));
        tile(third, startY + 2 * row, unit, unit, "Licenses", "", "page", Metro.TEAL,
                () -> act("Licenses"));
        addRenderableWidget(new Metro.Tile(third + row, startY + 2 * row, unit, unit, "Language", "", "globe", Metro.BLUE,
                () -> minecraft.gui.setScreen(new VibeLanguages(this))) {
            @Override void content(GuiGraphicsExtractor g, int x, int y) {
                LanguageFlagTextures.draw(g, LanguageManager.selectedLanguage(), x + width / 2 - 12, y + Math.round(height * .42f) - 8);
                Metro.label(g, LanguageManager.displayName(LanguageManager.selectedLanguage()), x + 5, y + height - 13, width - 9);
            }
        });

        headSize = Math.clamp(header * 2 / 5, 20, 32);
        headX = width - Math.max(12, startX) - headSize;
        headY = (header - headSize) / 2;
        String name = minecraft.getUser().getName();
        int nameWidth = (int)Math.ceil(Metro.LARGE.width(name));
        addRenderableWidget(new Metro.Tile(headX - nameWidth - 14, headY - 4, nameWidth + headSize + 18, headSize + 8, "Playing as " + name, "", "person", 0,
                () -> minecraft.gui.setScreen(new AccountsScreen(this))) {
            @Override protected void extractContents(GuiGraphicsExtractor g) {
                if (isHovered() || isFocused()) g.fill(getX(), getY(), getX() + width, getY() + height, 0x26ffffff);
                Metro.LARGE.aligned(g, name, getX() + 5, headY + headSize / 2f, Metro.TEXT);
            }
        });
        drawerOverlay = true;
        drawerWidth = Math.clamp(width * 2 / 5, 190, 320);
        drawerX = width - drawerWidth;
        drawerClose = add("Close", drawerX + drawerWidth - 60, y + 12, 46, 24, false, () -> toggleDrawer(false));
    }

    /** The Wii layout: twelve channels, and below them the silver bar with the clock and two round buttons. */
    private void channels() {
        int bar = Wii.barHeight(height), gap = Math.clamp(height / 70, 3, 8), top = Math.clamp(height / 14, 8, 40);
        int ch = (height - bar - top - 2 * gap - gap / 2) / 3, cw = Math.min(Math.round(ch * 1.86f), (width - 32 - 3 * gap) / 4);
        startX = (width - 4 * cw - 3 * gap) / 2;
        String[][] entries = {
                {"Singleplayer", "", "0"}, {"Multiplayer", "globe", "" + Wii.BLUE}, {"Alt Manager", "people", "" + Wii.ORANGE}, {"Click GUI", "", "0"},
                {"HUD Editor", "hud", "" + Wii.TEAL}, {"Themes", "brush", "" + Wii.PINK}, {"Mods", "puzzle", "" + Wii.GREEN}, {"Discord", "chat", "" + Wii.VIOLET},
                {"Tools", "wrench", "0"}, {"Language", "globe", "" + Wii.SKY}, {"Licenses", "page", "0"}, {"Quit", "power", "" + Wii.RED}};
        for (int i = 0; i < entries.length; i++) {
            String name = entries[i][0];
            var channel = addRenderableWidget(new Wii.Channel(startX + i % 4 * (cw + gap), top + i / 4 * (ch + gap), cw, ch, name,
                    entries[i][1], Integer.parseInt(entries[i][2]), () -> act(name)) {
                @Override void content(GuiGraphicsExtractor g, int x, int y) {
                    float cx = x + width / 2f, cy = y + height * .4f;
                    switch (name) {
                        case "Singleplayer" -> disc(g, cx, cy, height * .3f);
                        case "Alt Manager" -> { faces(g, x, y, width, height); return; }
                        case "Click GUI" -> HudGhosts.logo(g, Math.round(cx - height * .28f), Math.round(cy - height * .3f), Math.round(height * .56f));
                        case "Language" -> LanguageFlagTextures.draw(g, LanguageManager.selectedLanguage(), Math.round(cx) - 12, Math.round(cy) - 8);
                        default -> { super.content(g, x, y); return; }
                    }
                    name(g, x, y, color == 0 ? Wii.SKY : 0xffffffff);
                }
            });
            if (name.equals("Multiplayer")) channel.active = minecraft.allowsMultiplayer();
        }
        int size = Math.round(bar * .66f), orbY = height - bar + (bar - size) / 2 + 1, side = Math.max(10, width / 22);
        addRenderableWidget(new Wii.Orb(side, orbY, size, "Options", "", "Vibe", () -> act("Options")));
        addRenderableWidget(new Wii.Orb(width - side - size, orbY, size, "Changelog", "mail", VibeChangelog.entries().length + "", () -> act("Changelog")));
        y = 8;
        h = height - 16;
        drawerOverlay = true;
        drawerWidth = Math.clamp(width * 2 / 5, 190, 320);
        drawerX = width - drawerWidth - 8;
        drawerClose = add("Close", drawerX + drawerWidth - 62, y + 12, 48, 24, false, () -> toggleDrawer(false));
    }

    /** The turning disc of the disc channel. */
    private static void disc(GuiGraphicsExtractor g, float x, float y, float radius) {
        float turn = (float)Math.cos(System.nanoTime() % 6_000_000_000L / 6e9 * 2 * Math.PI);
        turn = Math.max(.16f, Math.abs(turn));
        g.pose().pushMatrix().translate(x, y).scale(turn, 1);
        LegacyMenuPaint.espBox(g, -radius, -radius, 2 * radius, 2 * radius, radius, 0, 0, ClickThemeDesign.mix(0xffaeb3bb, 0xffd4d8de, turn));
        LegacyMenuPaint.espBox(g, -radius * .93f, -radius * .93f, 1.86f * radius, 1.86f * radius, radius * .93f, radius * .1f, 0, 0x90ffffff);
        LegacyMenuPaint.espBox(g, -radius * .36f, -radius * .36f, .72f * radius, .72f * radius, radius * .36f, 0, 0, 0xffeef0f3);
        LegacyMenuPaint.espBox(g, -radius * .15f, -radius * .15f, .3f * radius, .3f * radius, radius * .15f, 0, 0, 0xffb4b9c1);
        g.pose().popMatrix();
    }

    /** A crowd of default faces with the player's own in the middle, like the Mii channel. */
    private void faces(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        int size = Math.max(8, Math.round(h * .3f)), own = Math.round(size * 1.3f), step = size + 2;
        g.enableScissor(x + 2, y + 2, x + w - 2, y + h - 2);
        try {
            int columns = Math.ceilDiv(w, step) + 1;
            for (int row = 0; row < 3; row++) for (int i = 0; i < columns; i++) {
                var skin = net.minecraft.client.resources.DefaultPlayerSkin.get(new java.util.UUID(0, row * 7L + i * 5L + 1));
                PlayerFaceExtractor.extractRenderState(g, skin, x + i * step - (row % 2 == 0 ? step / 2 : 0) + 3, y + 4 + row * (size + 1), size);
            }
        } finally { g.disableScissor(); }
        int cx = x + (w - own) / 2, cy = y + Math.round(h * .16f);
        g.fill(cx - 2, cy - 2, cx + own + 2, cy + own + 2, 0xffffffff);
        PlayerFaceExtractor.extractRenderState(g, ResolvableProfile.createResolved(minecraft.getGameProfile()), cx, cy, own);
        String name = Wii.BODY.fit(minecraft.getUser().getName(), w - 20);
        int label = (int)Math.ceil(Wii.BODY.width(name)) + 14, top = y + h - 18;
        Glass.round(g, x + (w - label) / 2, top, label, 13, 6, 0xf0ffffff);
        Wii.BODY.centered(g, name, x + (w - label) / 2f, top, label, 13, Wii.INK);
    }

    private Metro.Tile tile(int x, int y, int w, int h, String label, String detail, String icon, int color, Runnable action) {
        return addRenderableWidget(new Metro.Tile(x, y, w, h, label, detail, icon, color, action));
    }

    @Override public void extractBackground(GuiGraphicsExtractor graphics) {
        if (MenuBackdrops.panorama()) extractPanorama(graphics);
        else MenuBackdrops.draw(graphics);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
        String version = "v" + FabricLoader.getInstance().getModContainer("vibe").orElseThrow()
                .getMetadata().getVersion().getFriendlyString();
        String counts = VibeFabric.MODULES.all.size() + " modules and " + totalSettings + " settings loaded";
        if (xp) {
            desktop.draw(graphics, "Vibe " + version, counts);
            drawDrawer(graphics);
            desktop.tooltip(graphics);
            return;
        }
        Glass.Theme theme = MenuBackdrops.theme();
        if (theme == Glass.Theme.WIIMENU) {
            int bar = Wii.barHeight(height);
            Wii.bar(graphics, "home_bar", width, height, bar);
            Wii.clock(graphics, width / 2f, height - bar * .79f, bar * .27f, 0xff9a9ca1);
            (bar > 90 ? Wii.TITLE : Wii.LARGE).centered(graphics, Wii.date(), 0, height - bar * .5f, width, bar * .34f, 0xff85878d);
            for (var widget : children())
                if (widget != drawerClose && widget instanceof Renderable renderable) renderable.extractRenderState(graphics);
            for (var widget : children())
                if (widget instanceof Wii.Orb orb && orb.isHovered())
                    Wii.bubble(graphics, orb.getMessage().getString(), orb.getX() + orb.getWidth() / 2f, orb.getY() - 21, width);
            drawDrawer(graphics);
            return;
        }
        if (theme == Glass.Theme.METRO) {
            Metro.HUGE.aligned(graphics, "Start", startX, headY + headSize / 2f, Metro.TEXT);
            String[] groups = {"Play", "Vibe", "More"};
            for (int i = 0; i < groups.length; i++) Metro.HEADING.aligned(graphics, groups[i], startX + i * startStep, startY - 10, Metro.SOFT);
            for (var widget : children())
                if (widget != drawerClose && widget instanceof Renderable renderable) renderable.extractRenderState(graphics);
            PlayerFaceExtractor.extractRenderState(graphics, ResolvableProfile.createResolved(minecraft.getGameProfile()),
                    headX, headY, headSize);
            drawDrawer(graphics);
            return;
        }
        Glass.panel(graphics, theme, x, y, w, h);
        Wii.plain(() -> graphics.text(font, counts, width - font.width(counts) - 9, 6, 0xffffffff, true));
        float progress = folding == null ? 0 : 1 - (System.nanoTime() - foldStart) / 1e9f / FOLD;
        if (progress <= 0) folding = null;
        if (folding == null) drawMain(graphics);
        else fold(graphics, folding, progress);
        drawLanguage(graphics);
        drawDrawer(graphics);
    }

    private void drawMain(GuiGraphicsExtractor graphics) {
        String version = "v" + FabricLoader.getInstance().getModContainer("vibe").orElseThrow()
                .getMetadata().getVersion().getFriendlyString();
        int logo = h >= 280 ? 40 : 28, name = x + 16 + logo;
        HudGhosts.logo(graphics, x + 10, y + 23 - logo / 2, logo);
        LegacyMenuFont.TITLE.draw(graphics, "Vibe", name, y + 18, MenuMode.shadow(0xb0000000));
        LegacyMenuFont.TITLE.draw(graphics, "Vibe", name, y + 17, MenuMode.shadow(0x6e000000 | (MenuBackdrops.accent() & 0x00ffffff)));
        LegacyMenuFont.TITLE.draw(graphics, "Vibe", name, y + 16, 0xfff2f3f5);
        LegacyMenuFont.BODY.draw(graphics, version, name + 52, y + 22, MenuMode.shadow(0xa0000000));
        LegacyMenuFont.BODY.draw(graphics, version, name + 52, y + 21, Glass.TEXT);
        for (var widget : children()) {
            if (widget != drawerClose && widget instanceof Renderable renderable) renderable.extractRenderState(graphics);
        }
        PlayerFaceExtractor.extractRenderState(graphics, ResolvableProfile.createResolved(minecraft.getGameProfile()),
                headX, headY, headSize);
    }

    /** Opens the account card into the whole panel and pushes the other rows out of it. */
    void fold(GuiGraphicsExtractor graphics, AccountsScreen accounts, float progress) {
        float t = Math.clamp(progress, 0f, 1f);
        t = t * t * (3 - 2 * t);
        int top = Math.round(cardY + (y - cardY) * t), bottom = Math.round(cardY + cardHeight + (y + h - cardY - cardHeight) * t);
        if (top > y) part(graphics, y, top, top - cardY, () -> drawMain(graphics));
        if (bottom < y + h) part(graphics, bottom, y + h, bottom - cardY - cardHeight, () -> drawMain(graphics));
        part(graphics, top, bottom, top - y, () -> accounts.drawContent(graphics));
    }

    private void part(GuiGraphicsExtractor graphics, int top, int bottom, int shift, Runnable draw) {
        graphics.enableScissor(x, top, x + w, bottom);
        graphics.pose().pushMatrix().translate(0, shift);
        try { draw.run(); } finally {
            graphics.pose().popMatrix();
            graphics.disableScissor();
        }
    }

    /** Called when the account manager closes, so it folds back into the card. */
    void folding(AccountsScreen accounts) {
        folding = accounts;
        foldStart = System.nanoTime();
        MenuCompositor.stayOpen();
    }

    private void toggleDrawer(boolean open) {
        drawerOpen = open;
        draggingDrawer = false;
        drawerClose.shown(open);
        desktop.changelogShown(open);
        drawerFrame = System.nanoTime();
        if (!open || !notes.isEmpty()) return;
        drawerHeight = 0;
        for (var entry : VibeChangelog.entries()) {
            notes.add(new Note(drawerHeight, entry.version, 'V'));
            drawerHeight += 26;
            for (String line : entry.lines) {
                boolean first = true;
                for (String value : wrap(line.substring(1).strip(), drawerWidth - 48)) {
                    notes.add(new Note(drawerHeight, value, first ? line.charAt(0) : ' '));
                    drawerHeight += 12;
                    first = false;
                }
                drawerHeight += 8;
            }
            drawerHeight += 12;
        }
        clampDrawerScroll();
    }

    private static List<String> wrap(String text, int width) {
        var result = new ArrayList<String>();
        String current = "";
        for (String word : text.split(" ")) {
            String next = current.isEmpty() ? word : current + " " + word;
            if (!current.isEmpty() && LegacyMenuFont.SMALL.width(next) > width) {
                result.add(current);
                current = word;
            } else current = next;
        }
        if (!current.isEmpty()) result.add(current);
        return result;
    }

    private void drawLanguage(GuiGraphicsExtractor graphics) {
        String language = LanguageManager.selectedLanguage();
        LanguageFlagTextures.draw(graphics, language, 13, height - 28);
        if (graphics.mouseX() < 8 || graphics.mouseX() >= 42 || graphics.mouseY() < height - 32 || graphics.mouseY() >= height - 8)
            return;
        String name = LegacyMenuFont.SMALL.fit(LanguageManager.displayName(language), 150);
        int labelWidth = Math.max(64, (int)Math.ceil(LegacyMenuFont.SMALL.width(name)) + 16);
        Glass.field(graphics, MenuBackdrops.theme(), 48, height - 32, labelWidth, 24, false);
        LegacyMenuFont.SMALL.aligned(graphics, name, 56, height - 20, Glass.TEXT);
    }

    private void drawDrawer(GuiGraphicsExtractor graphics) {
        long now = System.nanoTime();
        float elapsed = Math.min(.05f, (now - drawerFrame) / 1e9f);
        drawerFrame = now;
        drawerProgress = Math.clamp(drawerProgress + (drawerOpen ? 1 : -1) * elapsed / .18f, 0, 1);
        if (drawerProgress <= 0) return;
        float eased = 1 - (float)Math.pow(1 - drawerProgress, 3);
        if (drawerOverlay) graphics.fill(0, 0, width, height, (int)(105 * eased) << 24);
        graphics.enableScissor(drawerX, y, drawerX + drawerWidth, y + Math.max(1, Math.round(h * eased)));
        if (xp) {
            // The only caption button is the one that works.
            XpTheme.title(graphics, "Changelog", drawerX, y, drawerWidth, XpIcon.PAGE, true, false);
            XpTheme.border(graphics, drawerX, y + XpTheme.TITLE, drawerWidth, h - XpTheme.TITLE);
            graphics.fill(drawerX + XpTheme.BORDER, y + XpTheme.TITLE, drawerX + drawerWidth - XpTheme.BORDER,
                    y + h - XpTheme.BORDER, XpTheme.PAPER);
        } else {
            Glass.panel(graphics, MenuBackdrops.theme(), drawerX, y, drawerWidth, h);
            LegacyMenuFont.TITLE.draw(graphics, "Changelog", drawerX + 14, y + 15, Glass.TEXT);
            LegacyMenuFont.SMALL.draw(graphics, "Latest & previous updates", drawerX + 14, y + 35, Glass.MUTED);
        }
        int heading = xp ? XpTheme.LINK : MenuBackdrops.accent(), text = xp ? XpTheme.INK : Glass.TEXT;
        drawerClose.extractRenderState(graphics);
        graphics.enableScissor(drawerX + 12, drawerTop(), drawerX + drawerWidth - 13, drawerBottom());
        for (Note note : notes) {
            int row = drawerTop() + 7 + note.y - drawerOffset;
            if (row + 12 < drawerTop() || row >= drawerBottom()) continue;
            if (note.kind == 'V') {
                LegacyMenuFont.SMALL.draw(graphics, note.text, drawerX + 16, row, heading);
                graphics.fill(drawerX + 16, row + 16, drawerX + drawerWidth - 22, row + 17, 0x555d8499);
            } else {
                if (note.kind != ' ') LegacyMenuFont.SMALL.draw(graphics, String.valueOf(note.kind), drawerX + 16, row,
                        note.kind == '+' ? xp ? 0xff1f7a1f : 0xff7dddc3 : note.kind == '-' ? xp ? 0xffb3261e : 0xffff969f : heading);
                LegacyMenuFont.SMALL.draw(graphics, note.text, drawerX + 28, row, text);
            }
        }
        graphics.disableScissor();
        if (drawerMaxScroll() > 0) {
            int trackX = drawerX + drawerWidth - 17, thumbY = thumbTop();
            if (xp) XpTheme.scrollbar(graphics, drawerX + drawerWidth - 11, drawerTop(), 8, drawerViewport(), thumbY, thumbHeight());
            else {
                Glass.round(graphics, trackX, drawerTop(), 3, drawerViewport(), 1, 0x69354252);
                Glass.round(graphics, trackX, thumbY, 3, thumbHeight(), 1, MenuBackdrops.accent());
            }
        }
        if (!xp) LegacyMenuFont.SMALL.draw(graphics, LanguageManager.translate("Scroll for more"), drawerX + 16, y + h - 16, Glass.MUTED);
        graphics.disableScissor();
    }

    private int drawerTop() { return y + (xp ? XpTheme.TITLE + 2 : 54); }
    private int drawerBottom() { return y + h - (xp ? 4 : 26); }
    private int drawerViewport() { return Math.max(1, drawerBottom() - drawerTop()); }
    private int drawerMaxScroll() { return Math.max(0, drawerHeight + 10 - drawerViewport()); }
    private int thumbHeight() { return Math.min(drawerViewport(), Math.max(18, drawerViewport() * drawerViewport() / Math.max(1, drawerHeight + 10))); }
    private int thumbTop() {
        return drawerTop() + Math.round((drawerViewport() - thumbHeight()) * drawerOffset / (float)Math.max(1, drawerMaxScroll()));
    }
    private void clampDrawerScroll() { drawerOffset = Math.clamp(drawerOffset, 0, drawerMaxScroll()); }
    private void dragDrawer(double mouseY) {
        drawerOffset = (int)Math.round((mouseY - drawerTop() - dragOffset) * drawerMaxScroll()
                / Math.max(1, drawerViewport() - thumbHeight()));
        clampDrawerScroll();
    }

    @Override public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (!drawerOpen || mouseX < drawerX || mouseX >= drawerX + drawerWidth || mouseY < y || mouseY >= y + h) return false;
        if (mouseY >= drawerTop() && mouseY < drawerBottom()) {
            drawerOffset -= (int)Math.signum(vertical) * 36;
            clampDrawerScroll();
        }
        return true;
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (drawerOpen && event.x() >= drawerX && event.x() < drawerX + drawerWidth
                && event.y() >= y && event.y() < y + h) {
            if (drawerClose.mouseClicked(event, doubleClick)) return true;
            if (event.buttonInfo().isLeftMouse() && drawerMaxScroll() > 0 && event.x() >= drawerX + drawerWidth - 23
                    && event.y() >= drawerTop() && event.y() <= drawerBottom()) {
                int thumbY = thumbTop();
                dragOffset = event.y() >= thumbY && event.y() <= thumbY + thumbHeight()
                        ? (int)event.y() - thumbY : thumbHeight() / 2;
                draggingDrawer = true;
                dragDrawer(event.y());
            }
            return true;
        }
        if (xp && !desktop.insideMenu(event.x(), event.y())) {
            boolean used = super.mouseClicked(event, doubleClick);
            if (!used) desktop.clickedDesktop(event.y());
            return used;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        if (!draggingDrawer) return super.mouseDragged(event, deltaX, deltaY);
        dragDrawer(event.y());
        return true;
    }

    @Override public boolean mouseReleased(MouseButtonEvent event) {
        if (!draggingDrawer) return super.mouseReleased(event);
        draggingDrawer = false;
        return true;
    }

    private Glass.Control add(String label, int x, int y, int w, int h, boolean primary, Runnable action) {
        return addRenderableWidget(new Glass.Control(MenuBackdrops.theme(), x, y, w, h, label, primary, action));
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (drawerOpen) {
            switch (event.key()) {
                case InputConstants.KEY_ESCAPE -> toggleDrawer(false);
                case InputConstants.KEY_UP -> drawerOffset -= 24;
                case InputConstants.KEY_DOWN -> drawerOffset += 24;
                case InputConstants.KEY_PAGEUP -> drawerOffset -= Math.max(24, drawerViewport() - 24);
                case InputConstants.KEY_PAGEDOWN -> drawerOffset += Math.max(24, drawerViewport() - 24);
                case InputConstants.KEY_HOME -> drawerOffset = 0;
                case InputConstants.KEY_END -> drawerOffset = drawerMaxScroll();
            }
            clampDrawerScroll();
            return true;
        }
        if (xp && desktop.open() && event.key() == InputConstants.KEY_ESCAPE) {
            desktop.show(false);
            return true;
        }
        if (event.key() == InputConstants.KEY_RSHIFT) {
            minecraft.gui.setScreen(new ClickGui(this));
            return true;
        }
        if (event.key() == InputConstants.KEY_H) {
            minecraft.gui.setScreen(HudEditor.create(this));
            return true;
        }
        return super.keyPressed(event);
    }

    @Override public boolean shouldCloseOnEsc() { return false; }
    @Override public boolean isPauseScreen() { return false; }

    private record Note(int y, String text, char kind) { }
}
