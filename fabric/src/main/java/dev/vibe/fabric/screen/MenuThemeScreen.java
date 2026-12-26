package dev.vibe.fabric.screen;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.GpuFence;
import dev.vibe.ui.menu.FabricMenuThemes;
import dev.vibe.ui.menu.MenuTheme;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Consumer;
import javax.swing.JFileChooser;
import javax.swing.SwingUtilities;
import javax.swing.filechooser.FileNameExtensionFilter;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Legacy's preset and custom theme browser, with shader cards and adjacent-row preloading. */
final class MenuThemeScreen extends Screen {
    private final Screen parent;
    private final Consumer<String> chooseShader;
    private final MenuTheme draft;
    private final List<ThemeCard> cards = new ArrayList<>();
    private final LinkedHashMap<String, TextureTarget> thumbnails = new LinkedHashMap<>(16, .75f, true);
    private final HashSet<String> unavailable = new HashSet<>();
    private List<MenuTheme> entries = List.of();
    private List<String> shaders = List.of();
    private boolean custom, choosingFile;
    private EditBox search;
    private String query = "", status = "";
    private int x, y, w, h, listY, columns, visibleRows, rowHeight, scroll;
    private long nextPreview;
    private long nextRefresh;
    private ColorSample pendingSample;

    MenuThemeScreen(Screen parent) { this(parent, null, null); }

    MenuThemeScreen(Screen parent, MenuTheme draft, Consumer<String> chooseShader) {
        super(Component.literal(chooseShader == null ? "Themes" : "Choose a shader"));
        this.parent = parent;
        this.chooseShader = chooseShader;
        this.draft = draft;
    }

    @Override protected void init() {
        w = Math.min(600, width - 24);
        h = Math.min(450, height - 20);
        x = (width - w) / 2;
        y = (height - h) / 2;
        listY = y + 78;
        columns = w < 380 ? 1 : 2;
        int room = Math.max(50, h - 136);
        visibleRows = Math.max(1, room / 104);
        rowHeight = room / visibleRows;
        int searchWidth = chooseShader == null ? Math.max(80, w - 202) : w - 28;
        search = new EditBox(font, x + 24, y + 44 + Glass.capTop(23), searchWidth - 20, font.lineHeight, Component.literal("Search themes"));
        search.setBordered(false);
        search.setMaxLength(64);
        search.setValue(query);
        search.setResponder(value -> { query = value; scroll = 0; filter(); });
        addRenderableWidget(search);
        var theme = MenuBackdrops.theme();
        button(theme, x + w - 66, y + 12, 52, "Back", false, this::onClose);
        if (chooseShader == null) {
            button(theme, x + w - 180, y + 44, 78, "Presets", !custom, () -> tab(false));
            button(theme, x + w - 96, y + 44, 82, "Custom", custom, () -> tab(true));
        }
        int footer = y + h - 35, buttonWidth = (w - 44) / 3;
        if (chooseShader == null) button(theme, x + 14, footer, buttonWidth, "New theme", false, this::newTheme);
        button(theme, x + 22 + buttonWidth, footer, buttonWidth, "Import shader", false, this::browse);
        button(theme, x + 30 + 2 * buttonWidth, footer, buttonWidth, "Folder", false, this::openFolder);
        shaders = LegacyShaderCatalog.names();
        cards.clear();
        filter();
    }

    private void tab(boolean custom) {
        this.custom = custom;
        query = "";
        scroll = 0;
        rebuildWidgets();
    }

    private void filter() {
        List<MenuTheme> all = new ArrayList<>();
        if (custom && chooseShader == null) all.addAll(FabricMenuThemes.custom());
        else {
            if (chooseShader == null) {
                all.add(MenuTheme.builtin("Minimalistic"));
                all.add(MenuTheme.builtin("Skeet"));
                all.add(MenuTheme.builtin(Metro.NAME));
                all.add(MenuTheme.builtin(Wii.NAME));
                all.add(MenuTheme.builtin(XpTheme.NAME));
            }
            for (String file : shaders) all.add(FabricMenuThemes.automatic(file));
        }
        String term = query.strip().toLowerCase(Locale.ROOT);
        entries = all.stream().filter(theme -> (theme.builtin() ? theme.name : theme.name + " " + theme.shader)
                .toLowerCase(Locale.ROOT).contains(term)).toList();
        refreshCards();
    }

    private int rows() { return (entries.size() + columns - 1) / columns; }

    private void refreshCards() {
        cards.forEach(this::removeWidget);
        cards.clear();
        scroll = Math.clamp(scroll, 0, Math.max(0, rows() - visibleRows));
        int cardWidth = (w - 34 - (columns - 1) * 8) / columns;
        int start = scroll * columns;
        for (int i = start; i < Math.min(entries.size(), start + visibleRows * columns); i++) {
            int slot = i - start;
            cards.add(addRenderableWidget(new ThemeCard(entries.get(i),
                    x + 14 + (slot % columns) * (cardWidth + 8), listY + slot / columns * rowHeight, cardWidth, rowHeight - 8)));
        }
    }

    private void newTheme() {
        var theme = MenuBackdrops.selected();
        theme.id = UUID.randomUUID().toString();
        theme.name = "My theme";
        theme.menuStyle = "Lavalamp";
        minecraft.gui.setScreen(new MenuThemeEditor(this, theme, false));
    }

    private void select(MenuTheme theme) {
        if (chooseShader != null) {
            chooseShader.accept(theme.shader);
            onClose();
        } else {
            try {
                FabricMenuThemes.activate(theme);
                status = "Selected " + theme.name + ".";
                rebuildWidgets();
            } catch (IOException | IllegalArgumentException error) { status = "Could not save this theme."; }
        }
    }

    private void openFolder() {
        try { MenuFolders.open(LegacyShaderCatalog.FOLDER); }
        catch (IOException | RuntimeException error) {
            minecraft.keyboardHandler.setClipboard(LegacyShaderCatalog.FOLDER.toAbsolutePath().toString());
            status = "Could not open the shader folder. Its path was copied.";
        }
    }

    private void browse() {
        if (choosingFile) return;
        choosingFile = true;
        status = "Choose a fragment shader or drop it here.";
        SwingUtilities.invokeLater(() -> {
            Path file = null;
            try {
                var chooser = new JFileChooser();
                chooser.setDialogTitle("Import fragment shader");
                chooser.setFileFilter(new FileNameExtensionFilter("Fragment shaders", "frag", "glsl", "fsh"));
                if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) file = chooser.getSelectedFile().toPath();
            } catch (RuntimeException ignored) { }
            Path selected = file;
            minecraft.execute(() -> {
                choosingFile = false;
                if (selected != null && minecraft.gui.screen() == this) importShader(selected);
            });
        });
    }

    @Override public void onFilesDrop(List<Path> files) {
        if (files.size() == 1) importShader(files.getFirst());
        else status = "Drop one fragment shader at a time.";
    }

    private void importShader(Path file) {
        try {
            String name = LegacyShaderCatalog.importFile(file);
            custom = false;
            query = name.substring(0, name.length() - 5);
            scroll = 0;
            status = "Imported " + name + ".";
            rebuildWidgets();
        } catch (IOException error) { status = error.getMessage(); }
    }

    private void button(Glass.Theme theme, int left, int top, int width, String label, boolean primary, Runnable press) {
        addRenderableWidget(new Glass.Control(theme, left, top, width, 24, label, primary, press));
    }

    @Override public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (mx >= x && mx < x + w && my >= listY && my < listY + visibleRows * rowHeight && dy != 0) {
            scroll -= (int)Math.signum(dy);
            refreshCards();
            return true;
        }
        return super.mouseScrolled(mx, my, dx, dy);
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.buttonInfo().isRightMouse() && chooseShader == null) {
            for (ThemeCard card : cards) {
                if (card.isMouseOver(event.x(), event.y()) && !card.theme.automatic() && !card.theme.builtin()) {
                    minecraft.gui.setScreen(new MenuThemeEditor(this, card.theme.copy(), true));
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override public void extractBackground(GuiGraphicsExtractor graphics) { MenuBackdrops.draw(graphics, draft); }

    @Override public void tick() {
        long now = System.nanoTime();
        if (now < nextRefresh) return;
        nextRefresh = now + 2_000_000_000L;
        var files = LegacyShaderCatalog.names();
        if (!files.equals(shaders)) {
            shaders = files;
            filter();
        }
    }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
        updatePreview();
        var theme = MenuBackdrops.theme();
        Glass.panel(graphics, theme, x, y, w, h);
        LegacyMenuFont.TITLE.draw(graphics, getTitle().getString(), x + 14, y + 14, Glass.TEXT);
        Glass.field(graphics, theme, x + 14, y + 44, search.getWidth() + 20, 23, search.isFocused());
        if (query.isBlank() && !search.isFocused()) LegacyMenuFont.SMALL.aligned(graphics, "Search themes", x + 24, y + 55.5f, Glass.MUTED);
        if (entries.isEmpty()) LegacyMenuFont.BODY.centered(graphics,
                custom && query.isBlank() ? "Create your first custom theme." : "No matching themes.",
                x + 14, listY, w - 28, visibleRows * rowHeight, Glass.MUTED);
        if (rows() > visibleRows) {
            int track = visibleRows * rowHeight - 8, thumb = Math.max(12, track * visibleRows / rows());
            Glass.round(graphics, x + w - 9, listY, 3, track, 2, 0x50758698);
            Glass.round(graphics, x + w - 9, listY + (track - thumb) * scroll / (rows() - visibleRows),
                    3, thumb, 2, Glass.activeAccent(theme));
        }
        String hint = status.isEmpty() && custom ? "Right-click a custom theme to edit it." : status;
        LegacyMenuFont.SMALL.draw(graphics, LegacyMenuFont.SMALL.fit(hint, w - 32), x + 16, y + h - 52, Glass.MUTED);
        super.extractRenderState(graphics);
    }

    private void updatePreview() {
        finishSample();
        long now = System.nanoTime();
        if (now < nextPreview) return;
        var queue = new LinkedHashSet<MenuTheme>();
        int start = scroll * columns, end = Math.min(entries.size(), start + visibleRows * columns);
        queue.addAll(entries.subList(start, end));
        queue.addAll(entries.subList(Math.max(0, start - columns), start));
        queue.addAll(entries.subList(end, Math.min(entries.size(), end + columns)));
        for (var item : queue) {
            if (item.builtin() || !item.background || thumbnails.containsKey(item.shader)
                    || unavailable.contains(item.shader)) continue;
            nextPreview = now + 120_000_000;
            TextureTarget texture = MenuBackdrops.thumbnail(item);
            if (texture == null) unavailable.add(item.shader);
            else {
                thumbnails.put(item.shader, texture);
                if (thumbnails.size() > 48) thumbnails.pollFirstEntry().getValue().destroyBuffers();
                if (pendingSample == null && !FabricMenuThemes.hasSample(item.shader)) startSample(texture, item.shader);
            }
            break;
        }
    }

    @Override public void removed() {
        if (pendingSample != null) {
            pendingSample.close();
            pendingSample = null;
        }
        thumbnails.values().forEach(TextureTarget::destroyBuffers);
        thumbnails.clear();
        MenuBackdrops.clearPreview();
    }

    @Override public void onClose() { minecraft.gui.setScreen(parent); }

    private void finishSample() {
        var sample = pendingSample;
        if (sample == null) return;
        try {
            if (!sample.fence().awaitCompletion(0)) return;
            try (var mapped = sample.pixels().map(true, false)) {
                int color = FabricMenuThemes.sample(sample.shader(), mapped.data());
                for (var item : entries) if (item.automatic() && item.shader.equals(sample.shader())) item.first = item.second = color;
            }
        } catch (RuntimeException error) {
            // The thumbnail remains usable on devices that cannot map the readback buffer.
        }
        pendingSample = null;
        sample.close();
    }

    private void startSample(TextureTarget texture, String name) {
        var device = RenderSystem.getDevice();
        GpuBuffer buffer = device.createBuffer(() -> "Vibe preview colour readback",
                GpuBuffer.USAGE_COPY_DST | GpuBuffer.USAGE_MAP_READ, texture.width * texture.height * 4L);
        try {
            var encoder = device.createCommandEncoder();
            encoder.copyTextureToBuffer(texture.getColorTexture(), buffer, 0, 0);
            pendingSample = new ColorSample(name, buffer, encoder.createFence());
        } catch (RuntimeException error) {
            buffer.close();
        }
    }

    private record ColorSample(String shader, GpuBuffer pixels, GpuFence fence) implements AutoCloseable {
        @Override public void close() {
            fence.close();
            pixels.close();
        }
    }

    private final class ThemeCard extends AbstractButton {
        private final MenuTheme theme;

        ThemeCard(MenuTheme theme, int x, int y, int w, int h) {
            super(x, y, w, h, Component.literal(theme.name));
            this.theme = theme;
        }

        @Override public void onPress(InputWithModifiers input) { select(theme); }
        @Override protected void updateWidgetNarration(NarrationElementOutput output) { defaultButtonNarrationText(output); }

        @Override protected void extractContents(GuiGraphicsExtractor graphics) {
            int x = getX(), y = getY();
            boolean selected = theme.id.equals(MenuBackdrops.selected().id);
            Glass.field(graphics, MenuBackdrops.theme(), x, y, width, height, selected || isHovered());
            var title = LegacyMenuFont.BOLD;
            title.draw(graphics, title.fit(theme.name, width - 34), x + 9, y + 8, Glass.TEXT);
            int accent = theme.palette().sample(System.currentTimeMillis()).accent;
            Glass.round(graphics, x + width - 20, y + 8, 10, 10, 6, accent);
            int px = x + 7, py = y + 25, pw = width - 14, ph = height - 32;
            if (ph <= 2) return;
            TextureTarget texture = thumbnails.get(theme.shader);
            if (theme.menuStyle.equals(XpTheme.NAME)) XpDesktop.thumbnail(graphics, px, py, pw, ph);
            else if (theme.menuStyle.equals(Wii.NAME)) Wii.thumbnail(graphics, px, py, pw, ph);
            else if (theme.menuStyle.equals(Metro.NAME)) {
                graphics.fill(px, py, px + pw, py + ph, Metro.DARK);
                int size = Math.max(2, (ph - 14) / 2), columns = Math.max(1, (pw - 8) / (size + 2));
                for (int i = 0; i < 2 * columns; i++)
                    Metro.tile(graphics, px + 5 + i % columns * (size + 2), py + 6 + i / columns * (size + 2), size, size, Metro.color("Preview", i + i / columns), 1);
            } else if (!theme.background) {
                Glass.round(graphics, px, py, pw, ph, 4, theme.menuStyle.equals("Skeet") ? 0xff181818 : 0xff171c24);
                graphics.fill(px + 8, py + 7, px + pw - 8, py + 8, accent);
                for (int column = 0; column < 3; column++)
                    Glass.round(graphics, px + 8 + column * (pw - 16) / 3, py + ph / 3, Math.max(1, (pw - 24) / 3),
                            Math.max(4, ph / 3), 3, 0xff30363e);
            } else if (texture != null) {
                MenuBackdrops.thumbnail(graphics, texture, px, py, pw, ph);
            } else {
                LegacyMenuFont.SMALL.centered(graphics, unavailable.contains(theme.shader) ? "Preview unavailable" : "Preparing preview",
                        px, py, pw, ph, Glass.MUTED);
            }
        }
    }
}
