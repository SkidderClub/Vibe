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

    @Override public Component getTitle() { return Component.literal("Vibe"); }

    @Override public void tick() {
        super.tick();
        if (!launcherRequestPending) return;
        launcherRequestPending = false;
        if (dev.vibe.launcher.LauncherBridge.consumeAccountsRequest(FabricLoader.getInstance().getGameDir().toFile())) {
            minecraft.gui.setScreen(new AccountsScreen(this));
        }
    }

    @Override protected void init() {
        if (MenuBackdrops.theme() == Glass.Theme.METRO) {
            startScreen();
            return;
        }
        w = Math.min(360, width - 24);
        h = Math.min(height >= 300 ? 300 : 252, height - 20);
        x = (width - w) / 2;
        y = (height - h) / 2;
        int left = x + 16, innerWidth = w - 32;
        boolean large = h >= 280;
        int gap = large ? 8 : 5, mainHeight = large ? 42 : 24;
        int smallHeight = large ? 30 : 22, accountHeight = large ? 40 : 30;
        int body = y + (large ? 64 : 42);
        int accountY = body + 2 * (mainHeight + gap);
        int footer = accountY + accountHeight + gap;
        int bottom = footer + smallHeight + gap;
        int third = (innerWidth - 2 * gap) / 3, half = (innerWidth - gap) / 2;
        var singleplayer = add("Singleplayer", left, body, innerWidth, mainHeight, true,
                () -> minecraft.gui.setScreen(new VibeWorlds(this)));
        var multiplayer = add("Multiplayer", left, body + mainHeight + gap, innerWidth, mainHeight, true, () ->
                minecraft.gui.setScreen(minecraft.options.skipMultiplayerWarning
                        ? new VibeMultiplayer(this) : new SafetyScreen(this)));
        multiplayer.active = minecraft.allowsMultiplayer();
        if (large) {
            singleplayer.detail("Your worlds, ready to explore", 0);
            multiplayer.detail("Find your next server", 0);
        }
        headSize = large ? 30 : 24;
        headX = left + 7;
        headY = accountY + (accountHeight - headSize) / 2;
        add("Alt Manager", left, accountY, innerWidth, accountHeight, false,
                () -> minecraft.gui.setScreen(new AccountsScreen(this)))
                .detail(minecraft.getUser().getName(), headSize + 5).title("Playing as");
        add("Discord", left, footer, third, smallHeight, false,
                () -> ConfirmLinkScreen.confirmLinkNow(this, URI.create("https://dsc.gg/vibe-skidder-club")));
        add("Themes", left + third + gap, footer, third, smallHeight, false,
                () -> minecraft.gui.setScreen(new MenuThemeScreen(this)));
        add("Mods", left + 2 * (third + gap), footer, innerWidth - 2 * (third + gap), smallHeight, false,
                () -> minecraft.gui.setScreen(new MenuDocumentScreen(this, "Mods", null)));
        add("Options", left, bottom, half, smallHeight, false,
                () -> minecraft.gui.setScreen(new OptionsScreen(this, minecraft.options)));
        add("Quit", left + half + gap, bottom, innerWidth - half - gap, smallHeight, false, minecraft::stop);
        int headerWidth = Math.min(72, (w - 100) / 2);
        int licensesWidth = Math.min(84, (w - 100) / 2);
        add("Licenses", x + w - 24 - headerWidth - licensesWidth, y + 13, licensesWidth, 22, false,
                () -> minecraft.gui.setScreen(new MenuDocumentScreen(this, "Licences", "THIRD_PARTY_NOTICES.md")));
        add("Changelog", x + w - 16 - headerWidth, y + 13, headerWidth, 22, false,
                () -> toggleDrawer(!drawerOpen));
        int available = width - (x + w) - 24;
        drawerOverlay = available < 260;
        drawerWidth = drawerOverlay ? w : Math.min(300, available);
        drawerX = drawerOverlay ? x : x + w + 12;
        drawerClose = add("Close", drawerX + drawerWidth - 60, y + 12, 46, 24, false, () -> toggleDrawer(false));
        drawerClose.shown(drawerOpen);
        notes.clear();
        if (drawerOpen) toggleDrawer(true);
        add("Language", 8, height - 32, 34, 24, false,
                () -> minecraft.gui.setScreen(new VibeLanguages(this))).title("");
        countSettings();
    }

    private void countSettings() {
        totalSettings = 0;
        VibeFabric.MODULES.visitSettings(setting -> totalSettings++);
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
                () -> minecraft.gui.setScreen(new VibeWorlds(this)));
        tile(startX, startY + row, wide, unit, "Multiplayer", "Find your next server", "globe", Metro.BLUE, () ->
                minecraft.gui.setScreen(minecraft.options.skipMultiplayerWarning
                        ? new VibeMultiplayer(this) : new SafetyScreen(this))).active = minecraft.allowsMultiplayer();
        tile(startX, startY + 2 * row, unit, unit, "Options", "", "gear", Metro.INDIGO,
                () -> minecraft.gui.setScreen(new OptionsScreen(this, minecraft.options)));
        tile(startX + row, startY + 2 * row, unit, unit, "Quit", "", "power", Metro.CRIMSON, minecraft::stop);

        countSettings();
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
                () -> minecraft.gui.setScreen(new MenuThemeScreen(this)));
        tile(second, startY + 2 * row, wide, unit, "Changelog", "Latest & previous updates", "list", Metro.NAVY, () -> toggleDrawer(!drawerOpen));

        tile(third, startY, unit, unit, "Discord", "", "chat", Metro.INDIGO,
                () -> ConfirmLinkScreen.confirmLinkNow(this, URI.create("https://dsc.gg/vibe-skidder-club")));
        tile(third + row, startY, unit, unit, "Mods", "", "puzzle", Metro.GREEN,
                () -> minecraft.gui.setScreen(new MenuDocumentScreen(this, "Mods", null)));
        tile(third, startY + row, wide, unit, "Alt Manager", "Switch between your accounts", "people", Metro.CRIMSON,
                () -> minecraft.gui.setScreen(new AccountsScreen(this)));
        tile(third, startY + 2 * row, unit, unit, "Licenses", "", "page", Metro.TEAL,
                () -> minecraft.gui.setScreen(new MenuDocumentScreen(this, "Licences", "THIRD_PARTY_NOTICES.md")));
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
        drawerClose.shown(drawerOpen);
        notes.clear();
        if (drawerOpen) toggleDrawer(true);
    }

    private Metro.Tile tile(int x, int y, int w, int h, String label, String detail, String icon, int color, Runnable action) {
        return addRenderableWidget(new Metro.Tile(x, y, w, h, label, detail, icon, color, action));
    }

    @Override public void extractBackground(GuiGraphicsExtractor graphics) {
        if (MenuBackdrops.panorama()) extractPanorama(graphics);
        else MenuBackdrops.draw(graphics);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
        Glass.Theme theme = MenuBackdrops.theme();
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
        int logo = h >= 280 ? 40 : 28, name = x + 16 + logo;
        HudGhosts.logo(graphics, x + 10, y + 23 - logo / 2, logo);
        LegacyMenuFont.TITLE.draw(graphics, "Vibe", name, y + 18, 0xb0000000);
        LegacyMenuFont.TITLE.draw(graphics, "Vibe", name, y + 17, 0x6e000000 | (MenuBackdrops.accent() & 0x00ffffff));
        LegacyMenuFont.TITLE.draw(graphics, "Vibe", name, y + 16, 0xfff2f3f5);
        String version = "v" + FabricLoader.getInstance().getModContainer("vibe").orElseThrow()
                .getMetadata().getVersion().getFriendlyString();
        LegacyMenuFont.BODY.draw(graphics, version, name + 52, y + 22, 0xa0000000);
        LegacyMenuFont.BODY.draw(graphics, version, name + 52, y + 21, Glass.TEXT);
        String counts = VibeFabric.MODULES.all.size() + " modules and " + totalSettings + " settings loaded";
        graphics.text(font, counts, width - font.width(counts) - 9, 6, 0xffffffff, true);
        for (var widget : children()) {
            if (widget != drawerClose && widget instanceof Renderable renderable) renderable.extractRenderState(graphics);
        }
        PlayerFaceExtractor.extractRenderState(graphics, ResolvableProfile.createResolved(minecraft.getGameProfile()),
                headX, headY, headSize);
        drawLanguage(graphics);
        drawDrawer(graphics);
    }

    private void toggleDrawer(boolean open) {
        drawerOpen = open;
        draggingDrawer = false;
        drawerClose.shown(open);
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
        Glass.panel(graphics, MenuBackdrops.theme(), drawerX, y, drawerWidth, h);
        LegacyMenuFont.TITLE.draw(graphics, "Changelog", drawerX + 14, y + 15, Glass.TEXT);
        LegacyMenuFont.SMALL.draw(graphics, "Latest & previous updates", drawerX + 14, y + 35, Glass.MUTED);
        drawerClose.extractRenderState(graphics);
        graphics.enableScissor(drawerX + 12, y + 54, drawerX + drawerWidth - 13, y + h - 26);
        for (Note note : notes) {
            int row = y + 61 + note.y - drawerOffset;
            if (row + 12 < y + 54 || row >= y + h - 26) continue;
            if (note.kind == 'V') {
                LegacyMenuFont.SMALL.draw(graphics, note.text, drawerX + 16, row, MenuBackdrops.accent());
                graphics.fill(drawerX + 16, row + 16, drawerX + drawerWidth - 22, row + 17, 0x555d8499);
            } else {
                if (note.kind != ' ') LegacyMenuFont.SMALL.draw(graphics, String.valueOf(note.kind), drawerX + 16, row,
                        note.kind == '+' ? 0xff7dddc3 : note.kind == '-' ? 0xffff969f : MenuBackdrops.accent());
                LegacyMenuFont.SMALL.draw(graphics, note.text, drawerX + 28, row, Glass.TEXT);
            }
        }
        graphics.disableScissor();
        if (drawerMaxScroll() > 0) {
            int trackX = drawerX + drawerWidth - 17, thumbY = thumbTop();
            Glass.round(graphics, trackX, y + 54, 3, drawerViewport(), 1, 0x69354252);
            Glass.round(graphics, trackX, thumbY, 3, thumbHeight(), 1, MenuBackdrops.accent());
        }
        LegacyMenuFont.SMALL.draw(graphics, LanguageManager.translate("Scroll for more"), drawerX + 16, y + h - 16, Glass.MUTED);
        graphics.disableScissor();
    }

    private int drawerViewport() { return Math.max(1, h - 80); }
    private int drawerMaxScroll() { return Math.max(0, drawerHeight + 10 - drawerViewport()); }
    private int thumbHeight() { return Math.min(drawerViewport(), Math.max(18, drawerViewport() * drawerViewport() / Math.max(1, drawerHeight + 10))); }
    private int thumbTop() {
        return y + 54 + Math.round((drawerViewport() - thumbHeight()) * drawerOffset / (float)Math.max(1, drawerMaxScroll()));
    }
    private void clampDrawerScroll() { drawerOffset = Math.clamp(drawerOffset, 0, drawerMaxScroll()); }
    private void dragDrawer(double mouseY) {
        drawerOffset = (int)Math.round((mouseY - y - 54 - dragOffset) * drawerMaxScroll()
                / Math.max(1, drawerViewport() - thumbHeight()));
        clampDrawerScroll();
    }

    @Override public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (!drawerOpen || mouseX < drawerX || mouseX >= drawerX + drawerWidth || mouseY < y || mouseY >= y + h) return false;
        if (mouseY >= y + 54 && mouseY < y + h - 26) {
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
                    && event.y() >= y + 54 && event.y() <= y + h - 26) {
                int thumbY = thumbTop();
                dragOffset = event.y() >= thumbY && event.y() <= thumbY + thumbHeight()
                        ? (int)event.y() - thumbY : thumbHeight() / 2;
                draggingDrawer = true;
                dragDrawer(event.y());
            }
            return true;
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
