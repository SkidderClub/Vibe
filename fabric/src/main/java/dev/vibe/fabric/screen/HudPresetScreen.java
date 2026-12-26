package dev.vibe.fabric.screen;

import static dev.vibe.fabric.screen.ClickThemeDesign.left;
import static dev.vibe.fabric.screen.LegacyMenuFont.*;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.screen.HudLayout.Element;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/** Built-in and saved HUDs. Picking one shows it live, and only Apply keeps it. */
final class HudPresetScreen extends HudEditor {
    private static final Glass.Theme THEME = Glass.Theme.LAVALAMP;
    private static final int PAD = 14, HEADING = 18, GAP = 4;

    private record Entry(String name, boolean own, JsonObject profile) {
        String key() { return own + ":" + name; }
    }

    private final List<Entry> entries = new ArrayList<>();
    private final Map<String, MenuCompositor.Thumbnail> pictures = new HashMap<>();
    private EditBox nameBox;
    private String name = "", status = "", picked, applied, confirming;
    private boolean pickedOwn, appliedOwn, failed, previewing;
    private Area window, list, field, stage, footer;
    private int columns, cardW, cardH, pictureW, pictureH, pictureScale, savedTop, scroll, limit;
    private boolean gallery;

    HudPresetScreen(Screen parent) {
        super(parent);
        read();
    }

    @Override void choose(Element element) { }
    @Override Element activeSelection() { return null; }

    private void read() {
        entries.clear();
        for (var preset : HudPresets.values()) add(preset.title, false, preset.profile());
        try {
            for (String saved : VibeFabric.hudProfiles()) add(saved, true, VibeFabric.hudProfile(saved));
        } catch (IOException error) { say("Could not read the saved HUDs", true); }
    }

    private void add(String title, boolean own, JsonObject profile) {
        var entry = new Entry(title, own, profile);
        entries.add(entry);
        var picture = pictures.get(entry.key());
        if (picture != null && own) picture.refresh();
    }

    private Entry picked() {
        return entries.stream().filter(e -> e.own == pickedOwn && e.name.equals(picked)).findFirst().orElse(null);
    }

    @Override protected void init() {
        int w = Math.min(1200, width - 16), h = Math.min(700, height - 16);
        boolean compact = w < 600 || h < 330;
        window = new Area((width - w) / 2, (height - h) / 2, w, h);
        int top = window.y + (compact ? 38 : 48), bottom = window.bottom() - PAD;
        int listWidth = compact ? Math.clamp(Math.round(w * .3f), 128, 190) : Math.clamp(Math.round(w * .32f), 190, 300);
        field = new Area(window.x + PAD, bottom - 52, listWidth, 24);
        list = new Area(window.x + PAD, top, listWidth, Math.max(0, field.y - 10 - top));
        // Roomy windows show a gallery with the names below. Small ones keep a list with the names beside.
        gallery = !compact;
        columns = gallery ? 2 : 1;
        cardW = (listWidth - 6 - (columns - 1) * GAP) / columns;
        // The picture has the shape of the screen.
        float aspect = hudWidth() / (float)hudHeight();
        int oldW = pictureW, oldH = pictureH, oldScale = pictureScale;
        pictureScale = (int)minecraft.getWindow().getGuiScale();
        pictureW = gallery ? cardW - 8 : Math.min(Math.round(38 * aspect), cardW / 2);
        pictureH = Math.max(1, Math.round(pictureW / aspect));
        cardH = gallery ? pictureH + 20 : Math.max(24, pictureH + 8);
        if (oldW != pictureW || oldH != pictureH || oldScale != pictureScale) pictures.values().forEach(MenuCompositor.Thumbnail::refresh);
        footer = new Area(list.right() + 12, bottom - 24, window.right() - PAD - list.right() - 12, 24);
        stage = new Area(footer.x, top, footer.w, Math.max(12, footer.y - 10 - top));
        previewScale = Math.max(.02f, Math.min(Math.max(8, stage.w - 12) / (float)hudWidth(), Math.max(8, stage.h - 12) / (float)hudHeight()));
        int canvasW = Math.round(hudWidth() * previewScale), canvasH = Math.round(hudHeight() * previewScale);
        canvas = new Area(stage.x + (stage.w - canvasW) / 2, stage.y + (stage.h - canvasH) / 2, canvasW, canvasH);

        // Coming back from another screen shows the picked HUD again.
        if (!previewing && picked() != null) preview(picked());
        button(window.right() - PAD - 52, window.y + 11, 52, "Close", false, this::onClose);
        button(window.right() - PAD - 142, window.y + 11, 84, "Open folder", false, () -> {
            if (!VibeFabric.openHudProfilesDirectory()) say("Could not open the folder", true);
        });
        int builtIn = HudPresets.values().length;
        savedTop = HEADING + Math.ceilDiv(builtIn, columns) * (cardH + GAP);
        int saved = Math.ceilDiv(entries.size() - builtIn, columns);
        limit = Math.max(0, savedTop + (saved == 0 ? 0 : HEADING + saved * (cardH + GAP)) - GAP - list.h);
        scroll = Math.clamp(scroll, 0, limit);
        for (int i = 0; i < entries.size(); i++) {
            int y = list.y + cardTop(i) - scroll;
            if (y + cardH > list.y && y < list.bottom()) addRenderableWidget(new Card(entries.get(i), list.x + column(i) * (cardW + GAP), y));
        }

        nameBox = new EditBox(font, field.x + 8, field.y + Glass.capTop(field.h), field.w - 16, font.lineHeight, Component.literal("HUD name"));
        nameBox.setBordered(false);
        nameBox.setTextShadow(false);
        nameBox.setMaxLength(48);
        nameBox.setHint(Component.literal("HUD name").withColor(Glass.MUTED));
        nameBox.setValue(name);
        nameBox.setResponder(text -> {
            name = text;
            confirming = null;
        });
        addRenderableWidget(nameBox);
        button(field.x, field.bottom() + 4, field.w, "save".equals(confirming) ? "Replace it?" : "Save current HUD", false, this::save);

        Entry entry = picked();
        if (entry == null) return;
        int x = footer.right();
        if (previewing) x = button(x - 70, footer.y, 70, "Apply", true, this::applyPicked) - GAP;
        if (entry.own) {
            x = button(x - 62, footer.y, 62, "delete".equals(confirming) ? "Delete it?" : "Delete", false, this::delete) - GAP;
            button(x - 62, footer.y, 62, "Rename", false, this::rename);
        }
    }

    private int column(int index) {
        int builtIn = HudPresets.values().length;
        return (index < builtIn ? index : index - builtIn) % columns;
    }

    /** Where a card starts below the top of the list. */
    private int cardTop(int index) {
        int builtIn = HudPresets.values().length;
        return index < builtIn ? HEADING + index / columns * (cardH + GAP)
                : savedTop + HEADING + (index - builtIn) / columns * (cardH + GAP);
    }

    private int button(int x, int y, int w, String label, boolean active, Runnable action) {
        addRenderableWidget(new Glass.Control(THEME, x, y, w, 24, label, active, action)).font(SMALL);
        return x;
    }

    private void say(String text, boolean error) {
        status = text;
        failed = error;
    }

    private void pick(Entry entry) {
        picked = entry.name;
        pickedOwn = entry.own;
        confirming = null;
        name = entry.own ? entry.name : "";
        say("", false);
        reveal(entry);
        preview(entry);
        rebuildWidgets();
    }

    private void reveal(Entry entry) {
        int top = cardTop(entries.indexOf(entry));
        int lowest = Math.max(0, top + cardH - list.h);
        scroll = Math.clamp(scroll, lowest, Math.max(lowest, top - HEADING));
    }

    private void preview(Entry entry) {
        try {
            VibeFabric.previewHud(entry.profile);
            previewing = true;
        } catch (IOException error) { say("This HUD could not be read", true); }
    }

    private void applyPicked() {
        if (!previewing) return;
        VibeFabric.endHudPreview(true);
        previewing = false;
        applied = picked;
        appliedOwn = pickedOwn;
        say("Applied " + picked, false);
        // The picked HUD is now the current one, so its preview changes nothing.
        rebuildWidgets();
    }

    private void save() {
        String entered = name.strip();
        var old = entries.stream().filter(e -> e.own && e.name.equalsIgnoreCase(entered)).findFirst().orElse(null);
        if (old != null && !"save".equals(confirming)) {
            confirming = "save";
            rebuildWidgets();
            return;
        }
        run(() -> {
            VibeFabric.saveHudProfile(entered);
            picked = old == null ? entered : old.name;
            pickedOwn = true;
            say("Saved " + picked, false);
        });
    }

    private void rename() {
        String next = name.strip();
        if (next.isEmpty() || next.equals(picked)) {
            say("Type the new name on the left first", true);
            return;
        }
        run(() -> {
            if (!VibeFabric.renameHudProfile(picked, next)) throw new IOException("Rename failed");
            if (appliedOwn && picked.equals(applied)) applied = next;
            picked = next;
            say("Renamed to " + next, false);
        });
    }

    private void delete() {
        if (!"delete".equals(confirming)) {
            confirming = "delete";
            rebuildWidgets();
            return;
        }
        run(() -> {
            VibeFabric.deleteHudProfile(picked);
            say("Deleted " + picked, false);
            cancelPreview();
            picked = null;
            name = "";
        });
    }

    private void run(FileAction action) {
        confirming = null;
        try {
            action.run();
            read();
            if (picked() != null) {
                reveal(picked());
                preview(picked());
            }
        }
        catch (IllegalArgumentException error) { say(error.getMessage(), true); }
        catch (IOException error) { say("Could not change the saved HUD", true); }
        rebuildWidgets();
    }

    private void cancelPreview() {
        if (!previewing) return;
        previewing = false;
        VibeFabric.endHudPreview(false);
    }

    @Override public void removed() {
        cancelPreview();
        pictures.values().forEach(MenuCompositor.Thumbnail::close);
        pictures.clear();
        super.removed();
    }

    /** Takes one missing picture per frame: the game screen with the real elements of that HUD on it. */
    private void takePicture(GuiGraphicsExtractor g) {
        for (Entry entry : entries) {
            var picture = pictures.computeIfAbsent(entry.key(), key -> new MenuCompositor.Thumbnail());
            if (picture.fresh()) continue;
            MenuCompositor.beginThumbnail(g, picture, canvas.x, canvas.y, canvas.w, canvas.h, pictureW * pictureScale, pictureH * pictureScale);
            g.enableScissor(canvas.x, canvas.y, canvas.right(), canvas.bottom());
            try { VibeFabric.withHud(entry.profile, () -> {
                drawGameHud(g);
                drawElements(g, MenuBackdrops.accent(), false);
            }); }
            catch (IOException error) { VibeFabric.LOGGER.warn("Could not draw the HUD {}", entry.name, error); }
            finally {
                g.disableScissor();
                MenuCompositor.endThumbnail(g);
            }
            return;
        }
    }

    /** Minecraft's own hotbar and hearts, as far as the HUD being drawn leaves them on. */
    private void drawGameHud(GuiGraphicsExtractor g) {
        if (minecraft.level == null) return;
        g.pose().pushMatrix().translate(canvas.x, canvas.y).scale(canvas.w / (float)width, canvas.h / (float)height);
        try { MenuScale.extractHud(g, () -> minecraft.gui.hud.extractRenderState(g)); }
        finally { g.pose().popMatrix(); }
        g.nextStratum();
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        takePicture(g);
        Glass.panel(g, THEME, window.x, window.y, window.w, window.h);
        TITLE.draw(g, "HUD presets", list.x, window.y + 14, Glass.TEXT);
        g.enableScissor(list.x, list.y, list.right(), list.bottom());
        try {
            int y = list.y - scroll;
            left(g, SMALL, "Built in", list.x + 1, y, list.w - 2, HEADING - 4, Glass.MUTED);
            int builtIn = HudPresets.values().length;
            if (entries.size() > builtIn)
                left(g, SMALL, "Your HUDs", list.x + 1, y + savedTop, list.w - 2, HEADING - 4, Glass.MUTED);
        } finally { g.disableScissor(); }
        if (limit > 0) {
            int thumb = Math.max(12, list.h * list.h / (list.h + limit));
            PanelStyle.box(g, list.right() - 2, list.y + (list.h - thumb) * scroll / (float)limit, 2, thumb, 1, MenuBackdrops.accent());
        }
        Glass.field(g, THEME, field.x, field.y, field.w, field.h, nameBox.isFocused());

        Glass.field(g, THEME, stage.x, stage.y, stage.w, stage.h, false);
        Glass.round(g, canvas.x - 1, canvas.y - 1, canvas.w + 2, canvas.h + 2, 4, 0x95607989);
        Glass.round(g, canvas.x, canvas.y, canvas.w, canvas.h, 3, 0xe50a131d);
        g.enableScissor(canvas.x, canvas.y, canvas.right(), canvas.bottom());
        try {
            if (minecraft.level != null) MenuCompositor.hudPreview(g, canvas.x, canvas.y, canvas.w, canvas.h);
            drawElements(g, MenuBackdrops.accent(), false);
        } finally { g.disableScissor(); }

        g.nextStratum();
        int buttons = picked() == null ? 0 : pickedOwn ? 210 : 78;
        String text = status.isEmpty() ? picked == null ? "Current HUD" : picked : status;
        left(g, BODY, text, footer.x + 2, footer.y, footer.w - buttons - 4, footer.h, failed ? 0xffff8a94 : Glass.TEXT);
        super.extractRenderState(g);
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (!list.has(x, y) || limit == 0) return super.mouseScrolled(x, y, horizontal, vertical);
        scroll = Math.clamp(scroll - (int)Math.signum(vertical) * (cardH + GAP), 0, limit);
        rebuildWidgets();
        return true;
    }

    @Override public boolean keyPressed(KeyEvent event) {
        int step = switch (event.key()) {
            case InputConstants.KEY_DOWN -> columns;
            case InputConstants.KEY_UP -> -columns;
            case InputConstants.KEY_RIGHT -> columns - 1;
            case InputConstants.KEY_LEFT -> 1 - columns;
            default -> 0;
        };
        if (step == 0 || nameBox.isFocused()) return super.keyPressed(event);
        int index = entries.indexOf(picked());
        index = index < 0 ? step > 0 ? 0 : entries.size() - 1 : Math.clamp(index + step, 0, entries.size() - 1);
        pick(entries.get(index));
        return true;
    }

    private interface FileAction { void run() throws IOException; }

    private final class Card extends EditorButton {
        private final Entry entry;

        Card(Entry entry, int x, int y) {
            super(entry.name, x, y, cardW, cardH);
            this.entry = entry;
        }

        @Override public boolean isMouseOver(double x, double y) { return list.has(x, y) && super.isMouseOver(x, y); }

        @Override public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
            if (!isMouseOver(event.x(), event.y()) || !super.mouseClicked(event, doubleClick)) return false;
            if (doubleClick) applyPicked();
            return true;
        }

        @Override public void onPress(InputWithModifiers input) { pick(entry); }

        @Override protected void extractContents(GuiGraphicsExtractor g) {
            g.enableScissor(list.x, list.y, list.right(), list.bottom());
            try {
                boolean on = entry.own == pickedOwn && entry.name.equals(picked);
                boolean used = entry.own == appliedOwn && entry.name.equals(applied);
                LegacyMenuPaint.glass(g, getX(), getY(), width, height, MenuBackdrops.accent(), false, on ? .52f : isHovered() ? .24f : 0f);
                int x = getX() + 4, y = getY() + (gallery ? 4 : (height - pictureH) / 2);
                g.fill(x - 1, y - 1, x + pictureW + 1, y + pictureH + 1,
                        on ? MenuBackdrops.accent() : ClickThemeDesign.alpha(0x0a131d, isHovered() ? 255 : 170));
                var picture = pictures.get(entry.key());
                if (picture != null) picture.draw(g, x, y, pictureW, pictureH);
                int text = gallery ? x + 2 : x + pictureW + 8, top = gallery ? y + pictureH + 1 : getY();
                int room = getY() + height - top;
                left(g, gallery ? SMALL : BODY, entry.name, text, top, getX() + width - text - (used ? 18 : 6), room,
                        on || isHovered() ? Glass.TEXT : Glass.MUTED);
                if (used) PanelStyle.box(g, getX() + width - 13, top + room / 2f - 2.5f, 5, 5, 2.5f, 0xff70edab);
            } finally { g.disableScissor(); }
        }
    }
}
