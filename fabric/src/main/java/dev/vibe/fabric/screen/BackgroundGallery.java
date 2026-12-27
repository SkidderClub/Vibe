package dev.vibe.fabric.screen;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.ui.menu.FabricMenuThemes;
import dev.vibe.ui.menu.MenuTheme;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Shows each menu background at full size. Going back keeps the one on screen. */
final class BackgroundGallery extends Screen {
    private static final int THUMB_W = 76, THUMB_H = 43, STEP = THUMB_W + 8;
    private final Screen parent;
    private final List<MenuTheme> entries;
    private final LinkedHashMap<String, TextureTarget> thumbnails = new LinkedHashMap<>(16, .75f, true);
    private int index;
    private boolean touched;
    private float strip;
    private long lastFrame, nextPreview;
    private int x, y, w, h;

    BackgroundGallery(Screen parent) {
        super(Component.literal("Gallery"));
        this.parent = parent;
        entries = LegacyShaderCatalog.names().stream().map(FabricMenuThemes::automatic).toList();
        String current = MenuBackdrops.selected().shader;
        for (int i = 0; i < entries.size(); i++) if (entries.get(i).shader.equals(current)) index = i;
        strip = index;
    }

    @Override protected void init() {
        w = Math.min(620, width - 24);
        h = 88;
        x = (width - w) / 2;
        y = height - h - 12;
        var theme = Glass.Theme.LAVALAMP;
        addRenderableWidget(new Glass.Control(theme, 12, 12, 56, 24, "Back", false, this::onClose));
        addRenderableWidget(new Glass.Control(theme, x + w - 66, y + 7, 26, 20, "‹", false, () -> show(index - 1)));
        addRenderableWidget(new Glass.Control(theme, x + w - 36, y + 7, 26, 20, "›", false, () -> show(index + 1)));
    }

    private void show(int next) {
        if (entries.isEmpty()) return;
        int wanted = Math.floorMod(next, entries.size());
        if (wanted == index) return;
        index = wanted;
        touched = true;
    }

    @Override public void extractBackground(GuiGraphicsExtractor graphics) {
        // An untouched gallery still shows a background when the current look has none.
        if (entries.isEmpty()) MenuBackdrops.draw(graphics);
        else if (!touched && MenuBackdrops.shows()) MenuBackdrops.draw(graphics);
        else MenuBackdrops.draw(graphics, entries.get(index));
    }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
        long now = System.nanoTime();
        strip += (index - strip) * (float)(1 - Math.exp(-14 * Math.min(.05, (now - lastFrame) / 1e9)));
        lastFrame = now;
        prepare(now);
        Glass.panel(graphics, Glass.Theme.LAVALAMP, x, y, w, h);
        if (!entries.isEmpty()) {
            LegacyMenuFont.BOLD.aligned(graphics, LegacyMenuFont.BOLD.fit(entries.get(index).name, w - 160), x + 14, y + 17, Glass.TEXT);
            String position = index + 1 + " / " + entries.size();
            LegacyMenuFont.SMALL.aligned(graphics, position, x + w - 76 - LegacyMenuFont.SMALL.width(position), y + 17, Glass.MUTED);
            graphics.enableScissor(x + 10, y + 30, x + w - 10, y + h - 4);
            int reach = w / STEP / 2 + 2;
            for (int i = Math.max(0, index - reach); i <= Math.min(entries.size() - 1, index + reach); i++) {
                int left = thumbX(i), top = y + 36;
                var texture = thumbnails.get(entries.get(i).shader);
                if (texture != null) MenuBackdrops.thumbnail(graphics, texture, left, top, THUMB_W, THUMB_H);
                else graphics.fill(left, top, left + THUMB_W, top + THUMB_H, 0x50101823);
                if (i == index) Glass.roundOutline(graphics, left - 2, top - 2, THUMB_W + 4, THUMB_H + 4, 3, 1.5f, MenuBackdrops.accent());
            }
            graphics.disableScissor();
        }
        super.extractRenderState(graphics);
    }

    private int thumbX(int i) { return Math.round(x + w / 2f - THUMB_W / 2f + (i - strip) * STEP); }

    /** One picture at a time, nearest first. This also compiles the neighbours before they are shown. */
    private void prepare(long now) {
        if (now < nextPreview) return;
        int reach = w / STEP / 2 + 1;
        for (int distance = 0; distance <= reach; distance++) for (int side = -1; side <= 1; side += 2) {
            int i = index + side * distance;
            if (i < 0 || i >= entries.size()) continue;
            var item = entries.get(i);
            if (thumbnails.containsKey(item.shader) || MenuBackdrops.unavailable(item.shader)) continue;
            nextPreview = now + 90_000_000;
            var texture = MenuBackdrops.thumbnail(item);
            if (texture == null) continue;
            thumbnails.put(item.shader, texture);
            if (thumbnails.size() > 48) thumbnails.pollFirstEntry().getValue().destroyBuffers();
            return;
        }
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.buttonInfo().isLeftMouse() && event.y() >= y + 34 && event.y() < y + 38 + THUMB_H
                && event.x() >= x + 10 && event.x() < x + w - 10) {
            for (int i = 0; i < entries.size(); i++) {
                int left = thumbX(i);
                if (event.x() >= left && event.x() < left + THUMB_W) show(i);
            }
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (dy != 0) show(index - (int)Math.signum(dy));
        return true;
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_LEFT || event.key() == InputConstants.KEY_RIGHT) {
            show(index + (event.key() == InputConstants.KEY_LEFT ? -1 : 1));
            return true;
        }
        return super.keyPressed(event);
    }

    @Override public void removed() {
        // Every way out keeps the choice, not only the Back button.
        if (touched && !MenuBackdrops.unavailable(entries.get(index).shader)) {
            try { FabricMenuThemes.activate(entries.get(index)); }
            catch (IOException | IllegalArgumentException error) {
                VibeFabric.LOGGER.warn("Could not save the menu background", error);
            }
        }
        thumbnails.values().forEach(TextureTarget::destroyBuffers);
        thumbnails.clear();
        MenuBackdrops.clearPreview();
    }

    @Override public void onClose() { minecraft.gui.setScreen(parent); }
}
