package dev.vibe.extension.cosmetica;

import dev.vibe.fabric.screen.Glass;
import dev.vibe.fabric.screen.HudPrimitives;
import dev.vibe.fabric.screen.LegacyMenuFont;
import dev.vibe.fabric.screen.SkeetToolPaint;
import dev.vibe.cosmetic.CosmeticPreset;
import dev.vibe.cosmetic.CosmeticPresetManager;
import dev.vibe.cosmetic.CosmeticaAccessory;
import dev.vibe.cosmetic.CosmeticaCatalogService;
import dev.vibe.cosmetic.OutfitRenderer;
import dev.vibe.fabric.extension.ParticleTarget;
import dev.vibe.language.LanguageManager;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityTypes;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Legacy's Skeet preset browser, preset editor and accessory settings. */
public final class CosmeticsEditorScreen extends CosmeticScreen {
    private static final int COLUMNS = 5, CARD_WIDTH = 165, CARD_HEIGHT = 270, GAP = 12;
    private EditBox rename;
    private int scroll;

    public CosmeticsEditorScreen(Screen parent, CosmeticPresetManager presets, CosmeticaCatalogService catalog, OutfitRenderer renderer) {
        super(parent, presets, catalog, renderer, 900, 490, "Cosmetics editor", "presets | local and friend looks");
    }

    @Override protected void controls() {
        rename = field(20, 50, 185, "Selected preset", presets.getSelected().getName(), 24);
        rename.setResponder(name -> {
            if (!name.isBlank()) {
                presets.getSelected().setName(name);
                presets.save();
            }
        });
    }

    @Override protected void paint(GuiGraphicsExtractor g, double mx, double my) {
        var selected = presets.getSelected();
        label(g, "Selected preset", 16, 28, SkeetToolPaint.MUTED);
        input(g, 14, 45, 193, 21);
        button(g, "EDIT", 220, 45, 72, 21);
        button(g, "SAVE", 300, 45, 72, 21);
        label(g, "Skin: " + selected.getSkinName(), 385, 51, SkeetToolPaint.MUTED);
        var list = presets.getPresets();
        g.enableScissor(12, 85, 888, 478);
        for (int i = 0; i <= list.size(); i++) {
            int x = cardX(i), y = cardY(i);
            if (y + CARD_HEIGHT <= 85 || y >= 478) continue;
            panel(g, x, y, CARD_WIDTH, CARD_HEIGHT, null);
            if (i == list.size()) {
                center(g, "+", x, y + 125, CARD_WIDTH, GREEN);
                center(g, "CREATE PRESET", x, y + 149, CARD_WIDTH, SkeetToolPaint.MUTED);
                continue;
            }
            var preset = list.get(i);
            if (preset == selected) {
                SkeetToolPaint.border(g, x, y, CARD_WIDTH, CARD_HEIGHT, GREEN);
                g.fill(x + 1, y + 1, x + CARD_WIDTH - 1, y + 3, GREEN);
            }
            fitted(g, preset.getName(), x + 10, y + 10, CARD_WIDTH - 36, SkeetToolPaint.TEXT);
            label(g, "✎", x + CARD_WIDTH - 20, y + 9, 0xff2baef5);
            panel(g, x + 10, y + 32, CARD_WIDTH - 20, 178, "Preview");
            preview(g, preset, x + 10, y + 48, CARD_WIDTH - 20, 149, 47);
            fitted(g, "Skin: " + preset.getSkinName(), x + 10, y + 220, CARD_WIDTH - 20, SkeetToolPaint.MUTED);
            int count = preset.getAccessories().size();
            label(g, count + (count == 1 ? " Cosmetica accessory" : " Cosmetica accessories"), x + 10, y + 236, SkeetToolPaint.MUTED);
            label(g, "⌫", x + CARD_WIDTH - 18, y + CARD_HEIGHT - 22, RED);
        }
        g.disableScissor();
    }

    @Override protected boolean click(double x, double y, boolean left, boolean right) {
        if (!left) return false;
        if (hit(x, y, 220, 45, 72, 21)) { edit(presets.getSelected()); return true; }
        if (hit(x, y, 300, 45, 72, 21)) { presets.save(); return true; }
        if (!hit(x, y, 12, 85, 876, 393)) return false;
        var list = presets.getPresets();
        for (int i = 0; i <= list.size(); i++) {
            int cx = cardX(i), cy = cardY(i);
            if (!hit(x, y, cx, cy, CARD_WIDTH, CARD_HEIGHT)) continue;
            if (i == list.size()) {
                edit(presets.create("New preset"));
                return true;
            }
            var preset = list.get(i);
            if (hit(x, y, cx + CARD_WIDTH - 28, cy + CARD_HEIGHT - 30, 26, 26)) {
                presets.delete(preset.getId());
                scroll = clampScroll(scroll, contentHeight(), 393);
                rename.setValue(presets.getSelected().getName());
                return true;
            }
            presets.select(preset.getId());
            rename.setValue(preset.getName());
            if (hit(x, y, cx + CARD_WIDTH - 32, cy + 3, 30, 28)) edit(preset);
            else rotating = hit(x, y, cx + 10, cy + 32, CARD_WIDTH - 20, 178);
            return true;
        }
        return false;
    }

    @Override protected boolean wheel(double x, double y, double delta) {
        if (!hit(x, y, 12, 85, 876, 393)) return false;
        scroll = clampScroll(scroll - (int)Math.signum(delta) * 28, contentHeight(), 393);
        return true;
    }

    private int contentHeight() { return ((presets.getPresets().size() + COLUMNS) / COLUMNS) * (CARD_HEIGHT + GAP) - GAP; }
    private int cardX(int i) { return 12 + i % COLUMNS * (CARD_WIDTH + GAP); }
    private int cardY(int i) { return 85 + i / COLUMNS * (CARD_HEIGHT + GAP) - scroll; }
    private void edit(CosmeticPreset preset) { minecraft.gui.setScreen(new PresetEditor(this, preset)); }

    private static final class PresetEditor extends CosmeticScreen {
        private final CosmeticPreset preset;
        private EditBox search;
        private String query = "";
        private int equippedScroll, catalogScroll;
        private List<CosmeticaAccessory> results;

        PresetEditor(CosmeticsEditorScreen parent, CosmeticPreset preset) {
            super(parent, parent.presets, parent.catalog, parent.renderer, 1010, 575,
                    "Edit cosmetic preset", "Cosmetica public catalog | authored JSON models and textures");
            this.preset = preset;
            results = catalog.items();
        }

        @Override protected void controls() {
            field(22, 71, 205, "Preset name", preset.getName(), 24).setResponder(name -> {
                if (!name.isBlank()) { preset.setName(name); presets.save(); }
            });
            field(22, 118, 205, "Skin", preset.getSkinName(), 16).setResponder(name -> {
                preset.setSkinName(name);
                presets.save();
            });
            search = field(480, 51, 245, "Search", query, 44);
        }

        @Override protected void paint(GuiGraphicsExtractor g, double mx, double my) {
            panel(g, 14, 30, 250, 531, "Preset preview");
            label(g, "Preset name", 22, 54, SkeetToolPaint.MUTED);
            input(g, 20, 67, 232, 22);
            label(g, "Skin (blank uses player skin)", 22, 101, SkeetToolPaint.MUTED);
            input(g, 20, 114, 232, 22);
            panel(g, 26, 154, 226, 218, "Skin preview");
            preview(g, preset, 26, 171, 226, 190, 66);
            label(g, "The real accessories are rendered in-game", 32, 381, SkeetToolPaint.MUTED);
            label(g, "Drag model to rotate", 78, 396, SkeetToolPaint.MUTED);
            toggle(g, 26, 421, 226, "Only third-person", preset.isOnlyThirdPerson());
            button(g, "SAVE & BACK", 26, 533, 226, 22);

            panel(g, 278, 30, 180, 531, "Equipped catalog accessories");
            g.enableScissor(283, 50, 453, 558);
            var equipped = preset.getAccessories();
            if (equipped.isEmpty()) label(g, "None selected", 286, 61, SkeetToolPaint.MUTED);
            for (int i = 0; i < equipped.size(); i++) {
                int y = 51 + i * 49 - equippedScroll;
                if (y + 46 < 50 || y >= 558) continue;
                var item = equipped.get(i);
                SkeetToolPaint.row(g, 283, y, 170, 46, false, hit(mx, my, 283, y, 170, 46));
                fitted(g, item.getName(), 288, y + 6, 126, SkeetToolPaint.TEXT);
                label(g, item.getAttachment(), 288, y + 20, SkeetToolPaint.MUTED);
                label(g, item.isEnabled() ? "EDIT" : "OFF", 416, y + 6, item.isEnabled() ? GREEN : RED);
                label(g, "RMB ×", 414, y + 28, RED);
            }
            g.disableScissor();

            panel(g, 474, 30, 522, 531, "Cosmetica catalog");
            input(g, 480, 47, 251, 22);
            button(g, "SEARCH", 738, 47, 69, 22);
            label(g, results.size() + " accessories  |  scroll to browse", 482, 79, SkeetToolPaint.MUTED);
            g.enableScissor(480, 98, 989, 558);
            int first = Math.max(0, catalogScroll / 57);
            for (int i = first; i < results.size(); i++) {
                int y = 98 + i * 57 - catalogScroll;
                if (y >= 558) break;
                var item = results.get(i);
                boolean worn = preset.contains(item.getId());
                SkeetToolPaint.row(g, 480, y, 509, 53, worn, hit(mx, my, 480, y, 509, 53));
                var texture = catalog.texture(item, true, -1);
                if (texture != null) g.blit(GuiPipeline.TEXTURED, texture, 484, y + 5, 0, 0, 34, 34, 34, 34);
                fitted(g, item.getName(), 523, y + 7, 412, SkeetToolPaint.TEXT);
                fitted(g, item.getAttachment() + " | " + item.getDescription(), 523, y + 21, 408, SkeetToolPaint.MUTED);
                label(g, worn ? "EQUIPPED" : "EQUIP", 926, y + 35, worn ? GREEN : SkeetToolPaint.accent(.35f));
            }
            g.disableScissor();
        }

        @Override protected boolean click(double x, double y, boolean left, boolean right) {
            if (left && hit(x, y, 26, 533, 226, 22)) { onClose(); return true; }
            if (left && hit(x, y, 26, 154, 226, 218)) { rotating = true; return true; }
            if (left && hit(x, y, 26, 421, 226, 20)) {
                preset.setOnlyThirdPerson(!preset.isOnlyThirdPerson());
                presets.save();
                return true;
            }
            if (hit(x, y, 283, 51, 170, 507)) {
                int pos = (int)y - 51 + equippedScroll;
                var equipped = preset.getAccessories();
                if (pos % 49 >= 46 || pos / 49 >= equipped.size()) return false;
                var item = equipped.get(pos / 49);
                if (right) {
                    preset.remove(item.getId());
                    equippedScroll = clampScroll(equippedScroll, preset.getAccessories().size() * 49, 507);
                    presets.save();
                } else if (left) minecraft.gui.setScreen(new AccessorySettings(this, preset, item));
                return left || right;
            }
            if (left && hit(x, y, 738, 47, 69, 22)) { applySearch(); return true; }
            if (left && hit(x, y, 480, 98, 509, 460)) {
                int pos = (int)y - 98 + catalogScroll;
                if (pos % 57 >= 53 || pos / 57 >= results.size()) return false;
                var item = results.get(pos / 57);
                if (preset.contains(item.getId())) preset.remove(item.getId());
                else preset.equip(item);
                equippedScroll = clampScroll(equippedScroll, preset.getAccessories().size() * 49, 507);
                presets.save();
                return true;
            }
            return false;
        }

        @Override protected boolean wheel(double x, double y, double delta) {
            int direction = (int)Math.signum(delta);
            if (hit(x, y, 278, 30, 180, 531)) {
                equippedScroll = clampScroll(equippedScroll - direction * 28, preset.getAccessories().size() * 49, 507);
                return true;
            }
            if (!hit(x, y, 480, 98, 509, 460)) return false;
            catalogScroll = clampScroll(catalogScroll - direction * 38, results.size() * 57, 460);
            return true;
        }

        @Override public boolean keyPressed(KeyEvent event) {
            if (getFocused() == search && event.isConfirmation()) { applySearch(); return true; }
            return super.keyPressed(event);
        }

        private void applySearch() {
            query = search.getValue();
            String text = query.strip().toLowerCase(Locale.ROOT);
            results = catalog.items().stream().filter(item -> (item.getName() + " " + item.getAttachment() + " "
                    + item.getDescription() + " " + item.getId()).toLowerCase(Locale.ROOT).contains(text)).toList();
            catalogScroll = 0;
        }
    }

    private static final class AccessorySettings extends CosmeticScreen {
        private static final String[] FLAGS = {"Hide with helmet", "Hide with chestplate", "Hide with leggings",
                "Hide with boots", "Hide with cape"};
        private static final int[] MASKS = {CosmeticaAccessory.HIDE_WITH_HELMET, CosmeticaAccessory.HIDE_WITH_CHESTPLATE,
                CosmeticaAccessory.HIDE_WITH_LEGGINGS, CosmeticaAccessory.HIDE_WITH_BOOTS, CosmeticaAccessory.HIDE_WITH_CLOAK};
        private final CosmeticPreset preset;
        private final CosmeticaAccessory accessory;
        private int axis = -1;

        AccessorySettings(PresetEditor parent, CosmeticPreset preset, CosmeticaAccessory accessory) {
            super(parent, parent.presets, parent.catalog, parent.renderer, 680, 430, "Accessory settings",
                    accessory.getName() + " | " + accessory.getAttachment());
            this.preset = preset;
            this.accessory = accessory;
        }

        @Override protected void paint(GuiGraphicsExtractor g, double mx, double my) {
            panel(g, 14, 30, 234, 386, "Preview");
            panel(g, 262, 30, 404, 386, "Cosmetica controls");
            preview(g, preset, 26, 48, 210, 238, 82);
            label(g, "Drag preview to rotate", 59, 310, SkeetToolPaint.MUTED);
            toggle(g, 28, 340, 208, "Enabled", accessory.isEnabled());
            if (accessory.isCape()) label(g, "Uses Minecraft's cape movement and skin settings.", 278, 60, SkeetToolPaint.MUTED);
            else {
                toggle(g, 28, 366, 208, "Mirrored", accessory.isMirrored());
                for (int i = 0; i < 3; i++) {
                    int y = 60 + i * 46;
                    float min = min(i), max = max(i), value = value(i);
                    label(g, "XYZ".charAt(i) + " offset", 278, y, SkeetToolPaint.TEXT);
                    String text = min == max ? "fixed " + number(value) : number(value) + "  [" + number(min) + " .. " + number(max) + "]";
                    label(g, text, 278, y + 12, SkeetToolPaint.MUTED);
                    input(g, 404, y + 8, 244, 11);
                    if (min == max) continue;
                    int offset = (int)(242 * (value - min) / (max - min));
                    g.fill(405, y + 9, 405 + offset, y + 18, SkeetToolPaint.accent(i * .23f));
                    g.fill(403 + offset, y + 6, 406 + offset, y + 21, SkeetToolPaint.TEXT);
                }
                label(g, "Visibility overrides", 278, 207, SkeetToolPaint.MUTED);
                for (int i = 0; i < FLAGS.length; i++) toggle(g, 278, 224 + i * 24, 208, FLAGS[i], accessory.hasVisibilityFlag(MASKS[i]));
            }
            button(g, "SAVE & BACK", 278, 388, 374, 22);
        }

        @Override protected boolean click(double x, double y, boolean left, boolean right) {
            if (!left) return false;
            if (hit(x, y, 278, 388, 374, 22)) { onClose(); return true; }
            if (hit(x, y, 26, 48, 210, 250)) { rotating = true; return true; }
            if (hit(x, y, 28, 340, 208, 20)) {
                accessory.setEnabled(!accessory.isEnabled());
                presets.save();
                return true;
            }
            if (accessory.isCape()) return false;
            if (hit(x, y, 28, 366, 208, 20)) {
                accessory.setMirrored(!accessory.isMirrored());
                presets.save();
                return true;
            }
            for (int i = 0; i < 3; i++) if (min(i) < max(i) && hit(x, y, 404, 66 + i * 46, 244, 16)) {
                axis = i;
                setOffset(x);
                return true;
            }
            for (int i = 0; i < FLAGS.length; i++) if (hit(x, y, 278, 224 + i * 24, 208, 20)) {
                accessory.setVisibilityFlag(MASKS[i], !accessory.hasVisibilityFlag(MASKS[i]));
                presets.save();
                return true;
            }
            return false;
        }

        @Override protected boolean drag(double x) {
            if (axis < 0) return false;
            setOffset(x);
            return true;
        }

        @Override protected void release() {
            if (axis >= 0) presets.save();
            axis = -1;
        }

        private float min(int i) { return switch (i) { case 0 -> accessory.getMinOffsetX(); case 1 -> accessory.getMinOffsetY(); default -> accessory.getMinOffsetZ(); }; }
        private float max(int i) { return switch (i) { case 0 -> accessory.getMaxOffsetX(); case 1 -> accessory.getMaxOffsetY(); default -> accessory.getMaxOffsetZ(); }; }
        private float value(int i) { return switch (i) { case 0 -> accessory.getOffsetX(); case 1 -> accessory.getOffsetY(); default -> accessory.getOffsetZ(); }; }
        private String number(float value) { return String.format(Locale.ROOT, "%.2f", value); }

        private void setOffset(double x) {
            float value = min(axis) + (max(axis) - min(axis)) * (float)Math.clamp((x - 404) / 244, 0, 1);
            switch (axis) {
                case 0 -> accessory.setOffsetX(value);
                case 1 -> accessory.setOffsetY(value);
                default -> accessory.setOffsetZ(value);
            }
        }
    }
}

abstract class CosmeticScreen extends Screen implements ParticleTarget {
    @Override public String particleTarget() { return "Cosmetics Editor"; }
    static final int GREEN = 0xff38d996, RED = 0xffff6078;
    final CosmeticPresetManager presets;
    final CosmeticaCatalogService catalog;
    final OutfitRenderer renderer;
    final Screen parent;
    private final String detail;
    private final int canvasWidth, canvasHeight;
    private float scale, left, top, yaw;
    boolean rotating;

    CosmeticScreen(Screen parent, CosmeticPresetManager presets, CosmeticaCatalogService catalog, OutfitRenderer renderer,
                   int canvasWidth, int canvasHeight, String title, String detail) {
        super(Component.literal(title));
        this.parent = parent;
        this.presets = presets;
        this.catalog = catalog;
        this.renderer = renderer;
        this.canvasWidth = canvasWidth;
        this.canvasHeight = canvasHeight;
        this.detail = detail;
    }

    @Override protected void init() {
        scale = Math.min(1, Math.min((width - 16f) / canvasWidth, (height - 20f) / canvasHeight));
        left = (width - canvasWidth * scale) / 2;
        top = (height - canvasHeight * scale) / 2;
        controls();
    }

    protected void controls() { }
    protected abstract void paint(GuiGraphicsExtractor g, double x, double y);
    protected abstract boolean click(double x, double y, boolean left, boolean right);
    protected boolean wheel(double x, double y, double delta) { return false; }
    protected boolean drag(double x) { return false; }
    protected void release() { }

    @Override public void extractBackground(GuiGraphicsExtractor g) { g.fill(0, 0, width, height, 0xd90a0a0d); }

    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        g.pose().pushMatrix().translate(left, top).scale(scale);
        try {
            SkeetToolPaint.window(g, font, 0, 0, canvasWidth, canvasHeight, getTitle().getString(), detail);
            paint(g, localX(g.mouseX()), localY(g.mouseY()));
            super.extractRenderState(g);
        } finally { g.pose().popMatrix(); }
    }

    EditBox field(int x, int y, int width, String hint, String value, int limit) {
        var box = new EditBox(font, x, y, width, 16, Component.literal(hint));
        box.setBordered(false);
        box.setMaxLength(limit);
        box.setValue(value);
        return addRenderableWidget(box);
    }

    void label(GuiGraphicsExtractor g, String text, int x, int y, int color) {
        g.text(font, LanguageManager.translate(text), x, y, color, true);
    }

    void fitted(GuiGraphicsExtractor g, String text, int x, int y, int width, int color) {
        g.text(font, font.plainSubstrByWidth(text, width), x, y, color, true);
    }

    void center(GuiGraphicsExtractor g, String text, int x, int y, int width, int color) {
        String localized = LanguageManager.translate(text);
        g.text(font, localized, x + (width - font.width(localized)) / 2, y, color, true);
    }

    void panel(GuiGraphicsExtractor g, int x, int y, int w, int h, String title) { SkeetToolPaint.panel(g, font, x, y, w, h, title); }

    void input(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, 0xff0c0c0d);
        SkeetToolPaint.border(g, x, y, w, h, 0xff313239);
    }

    void button(GuiGraphicsExtractor g, String text, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, 0xff253330);
        SkeetToolPaint.border(g, x, y, w, h, 0xff4f7067);
        g.fill(x + 3, y + 4, x + 5, y + h - 4, 0xff83cbb4);
        center(g, text, x, y + Glass.capTop(h), w, 0xfff2f7f5);
    }

    void toggle(GuiGraphicsExtractor g, int x, int y, int w, String text, boolean enabled) {
        SkeetToolPaint.row(g, x, y, w, 20, enabled, false);
        label(g, text, x + 7, y + 6, SkeetToolPaint.TEXT);
        label(g, enabled ? "ON" : "OFF", x + w - 34, y + 6, enabled ? GREEN : RED);
    }

    void preview(GuiGraphicsExtractor g, CosmeticPreset preset, int x, int y, int w, int h, int zoom) {
        var state = new OutfitRenderer.Preview(preset);
        state.entityType = EntityTypes.PLAYER;
        var local = minecraft.player;
        var connection = minecraft.getConnection();
        var info = local == null || connection == null ? null : connection.getPlayerInfo(local.getUUID());
        state.skin = renderer.appearance(preset, info == null ? DefaultPlayerSkin.getDefaultSkin() : info.getSkin(), false);
        state.boundingBoxHeight = 1.8f;
        state.boundingBoxWidth = .6f;
        state.eyeHeight = 1.62f;
        state.scale = state.ageScale = 1;
        state.bodyRot = 180 + yaw;
        state.showHat = state.showJacket = state.showLeftSleeve = state.showRightSleeve = true;
        state.showLeftPants = state.showRightPants = state.showCape = true;
        g.entity(state, zoom * scale, new Vector3f(0, h / (2f * zoom), 0), new Quaternionf().rotateZ((float)Math.PI),
                null, Math.round(left + x * scale), Math.round(top + y * scale),
                Math.round(left + (x + w) * scale), Math.round(top + (y + h) * scale));
    }

    private double localX(double x) { return (x - left) / scale; }
    private double localY(double y) { return (y - top) / scale; }
    private MouseButtonEvent local(MouseButtonEvent event) {
        return new MouseButtonEvent(localX(event.x()), localY(event.y()), event.buttonInfo());
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (click(localX(event.x()), localY(event.y()), event.isLeftMouse(), event.isRightMouse())) {
            setFocused(null);
            return true;
        }
        return super.mouseClicked(local(event), doubleClick);
    }

    @Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (rotating) { yaw += (float)(dx / scale); return true; }
        if (drag(localX(event.x()))) return true;
        return super.mouseDragged(local(event), dx / scale, dy / scale);
    }

    @Override public boolean mouseReleased(MouseButtonEvent event) {
        rotating = false;
        release();
        return super.mouseReleased(local(event));
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        return wheel(localX(x), localY(y), vertical) || super.mouseScrolled(localX(x), localY(y), horizontal, vertical);
    }

    @Override public void onClose() { presets.save(); minecraft.gui.setScreen(parent); }
    @Override public boolean isPauseScreen() { return false; }

    static int clampScroll(int scroll, int content, int page) { return Math.clamp(scroll, 0, Math.max(0, content - page)); }
    static boolean hit(double x, double y, int left, int top, int width, int height) {
        return x >= left && x < left + width && y >= top && y < top + height;
    }
}
