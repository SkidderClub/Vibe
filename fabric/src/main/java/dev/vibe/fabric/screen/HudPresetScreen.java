package dev.vibe.fabric.screen;

import static dev.vibe.fabric.screen.ClickThemeDesign.left;
import static dev.vibe.fabric.screen.LegacyMenuFont.*;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.screen.HudLayout.Element;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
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

    /** The layout is only used for the small map on the row. */
    private record Entry(String name, boolean own, JsonObject profile, HudLayout layout) { }

    private final List<Entry> entries = new ArrayList<>();
    private EditBox nameBox;
    private String name = "", status = "", picked, applied, confirming;
    private boolean pickedOwn, appliedOwn, failed, previewing;
    private Area window, list, field, stage, footer;
    private int rowHeight, scroll, limit;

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
        var layout = new HudLayout();
        if (profile.get("hud") instanceof JsonObject saved) layout.fromJson(saved);
        entries.add(new Entry(title, own, profile, layout));
    }

    private Entry picked() {
        return entries.stream().filter(e -> e.own == pickedOwn && e.name.equals(picked)).findFirst().orElse(null);
    }

    @Override protected void init() {
        int w = Math.min(1200, width - 16), h = Math.min(700, height - 16);
        boolean compact = w < 600 || h < 330;
        window = new Area((width - w) / 2, (height - h) / 2, w, h);
        int top = window.y + (compact ? 38 : 48), bottom = window.bottom() - PAD;
        int listWidth = Math.clamp(Math.round(w * .24f), 128, 220);
        rowHeight = compact ? 30 : 46;
        field = new Area(window.x + PAD, bottom - 52, listWidth, 24);
        list = new Area(window.x + PAD, top, listWidth, Math.max(0, field.y - 10 - top));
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
        boolean own = entries.stream().anyMatch(Entry::own);
        limit = Math.max(0, HEADING * (own ? 2 : 1) + entries.size() * (rowHeight + GAP) - GAP - list.h);
        scroll = Math.clamp(scroll, 0, limit);
        int y = list.y + HEADING - scroll;
        boolean saved = false;
        for (Entry entry : entries) {
            if (entry.own && !saved) {
                saved = true;
                y += HEADING;
            }
            if (y + rowHeight > list.y && y < list.bottom()) addRenderableWidget(new Row(entry, y));
            y += rowHeight + GAP;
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
        int top = entries.indexOf(entry) * (rowHeight + GAP) + (entry.own ? 2 : 1) * HEADING;
        int lowest = Math.max(0, top + rowHeight - list.h);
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
        super.removed();
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        Glass.panel(g, THEME, window.x, window.y, window.w, window.h);
        TITLE.draw(g, "HUD presets", list.x, window.y + 14, Glass.TEXT);
        g.enableScissor(list.x, list.y, list.right(), list.bottom());
        try {
            int y = list.y - scroll;
            left(g, SMALL, "Built in", list.x + 1, y, list.w - 2, HEADING - 4, Glass.MUTED);
            int builtIn = HudPresets.values().length;
            if (entries.size() > builtIn)
                left(g, SMALL, "Your HUDs", list.x + 1, y + HEADING + builtIn * (rowHeight + GAP), list.w - 2, HEADING - 4, Glass.MUTED);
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
        scroll = Math.clamp(scroll - (int)Math.signum(vertical) * (rowHeight + GAP), 0, limit);
        rebuildWidgets();
        return true;
    }

    @Override public boolean keyPressed(KeyEvent event) {
        int step = event.key() == InputConstants.KEY_DOWN ? 1 : event.key() == InputConstants.KEY_UP ? -1 : 0;
        if (step == 0 || nameBox.isFocused()) return super.keyPressed(event);
        int index = entries.indexOf(picked());
        index = index < 0 ? step > 0 ? 0 : entries.size() - 1 : Math.clamp(index + step, 0, entries.size() - 1);
        pick(entries.get(index));
        return true;
    }

    private interface FileAction { void run() throws IOException; }

    private final class Row extends EditorButton {
        private final Entry entry;

        Row(Entry entry, int y) {
            super(entry.name, list.x, y, list.w - (limit > 0 ? 6 : 0), rowHeight);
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
                int mapH = height - 8, mapW = mapH * 16 / 9;
                map(g, getX() + 4, getY() + 4, mapW, mapH, on);
                int text = getX() + mapW + 13;
                left(g, BODY, entry.name, text, getY(), getX() + width - text - (used ? 18 : 6), height, on || isHovered() ? Glass.TEXT : Glass.MUTED);
                if (used) PanelStyle.box(g, getX() + width - 13, getY() + height / 2f - 2.5f, 5, 5, 2.5f, 0xff70edab);
            } finally { g.disableScissor(); }
        }

        /** Where the elements of this HUD sit on the screen. */
        private void map(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean on) {
            Glass.round(g, x, y, w, h, 3, 0xd0060d15);
            float sx = w / (float)hudWidth(), sy = h / (float)hudHeight();
            int color = ClickThemeDesign.alpha(MenuBackdrops.accent(), on ? 230 : 150);
            for (Element element : entry.layout.elements) {
                if (!element.enabled() || element == entry.layout.containers.element) continue;
                PanelStyle.box(g, x + element.x(hudWidth()) * sx, y + element.y(hudHeight()) * sy,
                        Math.max(1, element.width() * sx), Math.max(1, element.height() * sy), .5f, color);
            }
        }
    }
}
