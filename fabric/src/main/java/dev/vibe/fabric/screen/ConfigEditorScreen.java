package dev.vibe.fabric.screen;

import dev.vibe.config.OnlineConfigService;
import dev.vibe.fabric.ClientSettings;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.language.LanguageManager;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Legacy's searchable two-column configuration editor. */
public final class ConfigEditorScreen extends Screen {
    private static final int HEIGHT = 380, PAGE = 9, DETAILS = 270;
    private static boolean loadKeys, loadVisuals = true;
    private final Screen parent;
    private final List<Cell> rows = new ArrayList<>();
    private List<String> configs = List.of();
    private String selected, query = "", name = "", status = "Changes are saved only when you choose Save or New.";
    private boolean online, fetching;
    private int scroll, request, panelWidth;
    private float scale, left, top;
    private EditBox search, nameBox;
    private ClientSettings.ProfileInfo info;
    private Cell refresh, load, save, delete, rename, keys, visuals;

    ConfigEditorScreen(Screen parent) {
        super(Component.literal("Config editor"));
        this.parent = parent;
    }

    void showTab(boolean remote) { tab(remote); }

    @Override protected void init() {
        rows.clear();
        scale = Math.min(1, Math.min(width / 560f, height / 400f));
        panelWidth = Math.clamp(Math.round(width / scale) - 18, 540, 670);
        left = (width - panelWidth * scale) / 2;
        top = (height - HEIGHT * scale) / 2;
        nameBox = field(16, 329, 186, "Name", name);
        nameBox.setResponder(value -> name = value);
        search = field(16, 52, 222, "Search", query);
        search.setResponder(value -> { query = value; scroll = 0; refreshRows(); });
        button(16, 78, 62, "Local", () -> !online, () -> tab(false));
        button(82, 78, 62, "Online", () -> online, () -> tab(true));
        refresh = button(158, 77, 88, "Refresh", () -> false, () -> fetchOnline(true));
        load = button(DETAILS + 13, 198, 60, "Load", () -> false, this::loadSelected);
        save = button(DETAILS + 79, 198, 60, "Save", () -> false, () -> {
            String target = selected;
            confirm("Replace " + target + "?", () -> save(target));
        });
        delete = button(DETAILS + 145, 198, 64, "Delete", () -> false, this::deleteSelected);
        rename = button(DETAILS + 13, 223, 80, "Rename", () -> false, this::renameSelected);
        keys = button(DETAILS + 13, 249, panelWidth - DETAILS - 40, "Load with Keybinds", () -> loadKeys, () -> loadKeys = !loadKeys);
        visuals = button(DETAILS + 13, 277, panelWidth - DETAILS - 40, "Load with Visuals", () -> loadVisuals, () -> loadVisuals = !loadVisuals);
        button(212, 328, 56, "New", () -> false, this::newProfile);
        button(panelWidth - 105, 328, 91, "Open folder", () -> false, () ->
                status = VibeFabric.openConfigDirectory() ? "Opened profiles folder." : "Could not open profiles folder.");
        button(panelWidth - 225, 27, 105, "HUD Profiles", () -> false, () -> {
            ++request;
            fetching = false;
            minecraft.gui.setScreen(ToolScreen.hudProfilesScreen(this));
        });
        button(panelWidth - 71, 27, 57, "Back", () -> false, this::onClose);
        readConfigs();
    }

    private EditBox field(int x, int y, int w, String hint, String value) {
        var box = new EditBox(font, x, y, w, 16, Component.literal(hint));
        box.setBordered(false);
        box.setMaxLength(48);
        box.setValue(value);
        return addRenderableWidget(box);
    }

    private Cell button(int x, int y, int w, String label, BooleanSupplier checked, Runnable action) {
        return addRenderableWidget(new Cell(x, y, w, label, checked, true, action));
    }

    private void readConfigs() {
        try {
            configs = online ? VibeFabric.onlineConfigs().getEntries().stream().map(OnlineConfigService.Entry::getName).toList()
                    : VibeFabric.profiles();
        } catch (IOException error) { configs = List.of(); status = "Could not read the profiles folder."; }
        if (selected != null && !configs.contains(selected)) selected = null;
        refreshDetails();
        refreshRows();
    }

    private List<String> visibleConfigs() {
        String needle = query.strip().toLowerCase(Locale.ROOT);
        return configs.stream().filter(value -> value.toLowerCase(Locale.ROOT).contains(needle)).toList();
    }

    private void refreshRows() {
        rows.forEach(this::removeWidget);
        rows.clear();
        List<String> visible = visibleConfigs();
        scroll = Math.clamp(scroll, 0, Math.max(0, visible.size() - PAGE));
        int y = 100;
        for (String config : visible.stream().skip(scroll).limit(PAGE).toList()) {
            rows.add(addRenderableWidget(new Cell(16, y, 232, config + ".json", () -> config.equals(selected), false, () -> select(config))));
            y += 22;
        }
    }

    private void select(String config) {
        selected = config;
        if (!online) nameBox.setValue(config);
        refreshDetails();
    }

    private void refreshDetails() {
        info = selected == null || online ? null : VibeFabric.profileInfo(selected);
        boolean chosen = selected != null;
        refresh.setVisible(online);
        refresh.active = !fetching;
        for (Cell cell : List.of(load, keys, visuals)) cell.setVisible(chosen);
        load.active = !fetching;
        for (Cell cell : List.of(save, delete, rename)) cell.setVisible(chosen && !online);
    }

    private void tab(boolean remote) {
        if (remote == online) return;
        ++request;
        fetching = false;
        selected = null;
        online = remote;
        scroll = 0;
        search.setValue("");
        status = "";
        readConfigs();
        if (remote) fetchOnline(false);
    }

    private void fetchOnline(boolean force) {
        int token = ++request;
        fetching = true;
        status = "Fetching online configs...";
        refreshDetails();
        VibeFabric.onlineConfigs().refresh(force).whenComplete((entries, error) -> minecraft.execute(() -> {
            if (token != request || minecraft.gui.screen() != this) return;
            fetching = false;
            status = error == null ? entries.size() + " online config(s) available." : OnlineConfigService.errorMessage(error);
            readConfigs();
        }));
    }

    private void loadSelected() {
        String target = selected;
        if (target == null || fetching) return;
        if (!online) {
            run("Loaded " + target, () -> { if (!VibeFabric.loadProfile(target, loadKeys, loadVisuals)) throw new IOException("Invalid config"); });
            return;
        }
        int token = ++request;
        boolean withKeys = loadKeys, withVisuals = loadVisuals;
        fetching = true;
        status = "Loading " + target + "...";
        refreshDetails();
        VibeFabric.onlineConfigs().fetch(target).whenComplete((root, error) -> minecraft.execute(() -> {
            if (token != request || minecraft.gui.screen() != this) return;
            fetching = false;
            if (error != null) status = OnlineConfigService.errorMessage(error);
            else {
                var result = VibeFabric.loadOnlineProfileWithReport(target, root, withKeys, withVisuals);
                status = !result.loaded() ? "Could not apply online config."
                        : result.skippedModules().isEmpty() ? "Loaded online/" + target + ". Use New to save locally."
                        : "Loaded supported settings. Unavailable modes in " + String.join(", ", result.skippedModules());
            }
            refreshDetails();
        }));
    }

    private void newProfile() {
        String target = name.strip();
        try {
            if (VibeFabric.profiles().stream().anyMatch(target::equalsIgnoreCase))
                confirm("Replace " + target + "?", () -> save(target));
            else save(target);
        } catch (IOException error) { status = "Could not read the profiles folder."; }
    }

    private void save(String target) {
        run("Saved " + target, () -> {
            VibeFabric.saveProfile(target);
            ++request;
            fetching = false;
            online = false;
            selected = target;
            search.setValue("");
            nameBox.setValue(target);
        });
    }

    private void deleteSelected() {
        String target = selected;
        confirm("Delete " + target + "?", () -> run("Deleted " + target, () -> { VibeFabric.deleteProfile(target); selected = null; }));
    }

    private void renameSelected() {
        String target = selected, next = name.strip();
        run("Renamed to " + next, () -> {
            if (!VibeFabric.renameProfile(target, next)) throw new IOException("Rename failed");
            selected = next;
        });
    }

    private void confirm(String message, Runnable action) {
        ++request;
        fetching = false;
        minecraft.gui.setScreen(new ConfirmScreen(approved -> {
            minecraft.gui.setScreen(this);
            if (approved) action.run();
        }, Component.literal(message), Component.literal("This changes the saved profile on this computer.")));
    }

    private interface FileAction { void run() throws IOException; }
    private void run(String success, FileAction action) {
        try { action.run(); status = success; }
        catch (IllegalArgumentException error) { status = error.getMessage(); }
        catch (IOException error) { status = "Could not update the profile."; }
        readConfigs();
    }

    @Override public void extractBackground(GuiGraphicsExtractor graphics) {
        graphics.fill(0, 0, width, height, 0xd90a0a0d);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        g.pose().pushMatrix().translate(left, top).scale(scale);
        try {
            SkeetToolPaint.window(g, font, 0, 0, panelWidth, HEIGHT, "Config editor", "Local / online / manual saving");
            label(g, "Search", 14, 39, 226, SkeetToolPaint.MUTED);
            SkeetToolPaint.row(g, 12, 50, 230, 20, search.isFocused(), false);
            SkeetToolPaint.panel(g, font, 12, 75, 240, 231, null);
            SkeetToolPaint.panel(g, font, DETAILS, 49, panelWidth - DETAILS - 14, 257, "Details");
            if (rows.isEmpty()) label(g, fetching ? "Loading..." : "No matching configs", 24, 102, 216, SkeetToolPaint.MUTED);
            if (selected == null) label(g, "Select a configuration to inspect it.", DETAILS + 13, 70, panelWidth - DETAILS - 39, SkeetToolPaint.MUTED);
            else {
                label(g, selected + ".json", DETAILS + 13, 70, panelWidth - DETAILS - 39, SkeetToolPaint.accent(.1f));
                if (online) {
                    metadata(g, "Repository", "SkidderClub/VibeConfig", 91);
                    label(g, "Loads into the current session.", DETAILS + 13, 127, panelWidth - DETAILS - 38, SkeetToolPaint.TEXT);
                } else if (info != null) {
                    metadata(g, "Creator", info.creator(), 91);
                    metadata(g, "Authors", info.authors(), 117);
                    metadata(g, "Created", info.created(), 143);
                    metadata(g, "Latest save", info.saved(), 169);
                }
            }
            label(g, "Name (new / rename)", 14, 315, 194, SkeetToolPaint.MUTED);
            SkeetToolPaint.row(g, 12, 326, 194, 22, nameBox.isFocused(), false);
            label(g, status.isEmpty() ? "Active: " + VibeFabric.activeProfile() : status, 14, 361, panelWidth - 28, SkeetToolPaint.MUTED);
            super.extractRenderState(g);
        } finally { g.pose().popMatrix(); }
    }

    private void metadata(GuiGraphicsExtractor g, String title, String value, int y) {
        label(g, title, DETAILS + 13, y, panelWidth - DETAILS - 38, SkeetToolPaint.MUTED);
        label(g, value, DETAILS + 13, y + 11, panelWidth - DETAILS - 38, SkeetToolPaint.TEXT);
    }

    private void label(GuiGraphicsExtractor g, String text, int x, int y, int w, int color) {
        g.text(font, font.plainSubstrByWidth(LanguageManager.translate(text), w), x, y, color, true);
    }

    private double localX(double x) { return (x - left) / scale; }
    private double localY(double y) { return (y - top) / scale; }
    private MouseButtonEvent local(MouseButtonEvent e) { return new MouseButtonEvent(localX(e.x()), localY(e.y()), e.buttonInfo()); }
    @Override public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) { return super.mouseClicked(local(e), doubleClick); }
    @Override public boolean mouseReleased(MouseButtonEvent e) { return super.mouseReleased(local(e)); }
    @Override public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) { return super.mouseDragged(local(e), dx / scale, dy / scale); }
    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (localX(x) < 12 || localX(x) > 252 || localY(y) < 75 || localY(y) > 306) return false;
        scroll = Math.clamp(scroll - (int)Math.signum(vertical) * 2, 0, Math.max(0, visibleConfigs().size() - PAGE));
        refreshRows();
        return true;
    }
    @Override public void onClose() { ++request; fetching = false; minecraft.gui.setScreen(parent); }
    @Override public boolean isPauseScreen() { return false; }

    private final class Cell extends AbstractButton {
        private final BooleanSupplier checked;
        private final boolean center;
        private final Runnable action;
        Cell(int x, int y, int w, String label, BooleanSupplier checked, boolean center, Runnable action) {
            super(x, y, w, 19, Component.literal(label));
            this.checked = checked;
            this.center = center;
            this.action = action;
        }
        @Override public void onPress(InputWithModifiers input) { action.run(); }
        @Override protected void updateWidgetNarration(NarrationElementOutput narration) { defaultButtonNarrationText(narration); }
        @Override protected void extractContents(GuiGraphicsExtractor g) {
            double mx = localX(g.mouseX()), my = localY(g.mouseY());
            boolean hot = mx >= getX() && mx < getX() + width && my >= getY() && my < getY() + height;
            boolean selected = checked.getAsBoolean();
            String message = getMessage().getString();
            if (message.startsWith("Load with ")) {
                SkeetToolPaint.row(g, getX(), getY() + 2, 14, 14, selected, hot);
                if (selected) g.text(font, "x", getX() + 4, getY() + 5, SkeetToolPaint.accent(0), false);
                label(g, message, getX() + 21, getY() + 5, width - 21, SkeetToolPaint.TEXT);
                return;
            }
            int accent = switch (message) {
                case "Load", "New" -> 0xff2de2c2;
                case "Save" -> 0xffa855f7;
                case "Delete" -> 0xffff6a82;
                case "Rename", "Refresh" -> 0xff60d5ff;
                case "Open folder" -> 0xff5be8a6;
                default -> 0;
            };
            if (accent != 0) {
                Glass.round(g, getX(), getY(), width, height, 4, hot ? 0xff34323b : 0xff252329);
                Glass.roundOutline(g, getX(), getY(), width, height, 4, 1, accent);
            } else SkeetToolPaint.row(g, getX(), getY(), width, height, selected, active && (hot || isFocused()));
            String text = font.plainSubstrByWidth(LanguageManager.translate(message), width - 12);
            int x = center ? getX() + (width - font.width(text)) / 2 : getX() + 6;
            g.text(font, text, x, getY() + (height - font.lineHeight) / 2, selected ? SkeetToolPaint.accent(.1f)
                    : active ? SkeetToolPaint.TEXT : SkeetToolPaint.MUTED, true);
        }
    }
}
