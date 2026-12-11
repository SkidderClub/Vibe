package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.module.BlockPalette;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** Vibe's shared tool panels and their native settings. */
public abstract class ToolScreen extends Screen {
    public static Screen profilesScreen(Screen parent) { return new Profiles(parent); }
    public static Screen statisticsScreen(Screen parent) { return new Activity(parent, false); }
    static final Glass.Theme THEME = Glass.Theme.LAVALAMP;
    final Screen parent;
    int x, y, w, h, scroll;

    ToolScreen(Screen parent, String title) {
        super(Component.literal(title));
        this.parent = parent;
    }

    @Override protected void init() {
        w = Math.min(425, width - 16);
        h = Math.min(288, height - 14);
        x = (width - w) / 2;
        y = (height - h) / 2;
        button(x + w - 61, y + 9, 51, "Back", false, this::onClose);
        build();
    }

    abstract void build();

    Glass.Control button(int x, int y, int width, String text, boolean selected, Runnable press) {
        var control = addRenderableWidget(new Glass.Control(THEME, x, y, width, 18, text, selected, press));
        if (font.width(Glass.label(text)) > width - 10)
            control.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(text)));
        return control;
    }

    EditBox input(int x, int y, int w, String hint, String value, int maxLength) {
        var box = new EditBox(font, x + 5, y + 3, w - 10, 14, Component.literal(hint));
        box.setBordered(false);
        box.setHint(Glass.label(hint));
        box.setMaxLength(maxLength);
        box.setValue(value);
        return addRenderableWidget(box);
    }

    void wheel(int size, int room, double delta) {
        int next = Math.clamp(scroll - (int)Math.signum(delta) * 2, 0, Math.max(0, size - room));
        if (scroll != next) {
            scroll = next;
            rebuildWidgets();
        }
    }

    @Override public void extractBackground(GuiGraphicsExtractor graphics) {
        if (minecraft.level == null) MenuBackdrops.draw(graphics);
        else graphics.fill(0, 0, width, height, 0x4c0a111b);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
        Glass.panel(graphics, THEME, x, y, w, h);
        LegacyMenuFont.TITLE.draw(graphics, getTitle().getString(), x + 12, y + 9, Glass.TEXT);
        decorate(graphics);
        super.extractRenderState(graphics);
    }

    void decorate(GuiGraphicsExtractor graphics) { }
    @Override public void onClose() { minecraft.gui.setScreen(parent); }
    @Override public boolean isPauseScreen() { return false; }

    static final class Index extends ToolScreen {
        Index(Screen parent) { super(parent, "Vibe tools"); }
        @Override void build() {
            int col = (w - 30) / 2;
            button(x + 12, y + 41, col, "ESP Editor", false, () -> minecraft.gui.setScreen(new Esp(this)));
            button(x + col + 18, y + 41, col, "Block ESP Editor", false, () -> minecraft.gui.setScreen(new Blocks(this)));
            button(x + 12, y + 65, col, "Config Profiles", false, () -> minecraft.gui.setScreen(new Profiles(this)));
            button(x + col + 18, y + 65, col, "Keybind Editor", false, () -> minecraft.gui.setScreen(new KeybindScreen(this)));
            button(x + 12, y + 89, col, "Statistics", false, () -> minecraft.gui.setScreen(new Activity(this, false)));
            button(x + col + 18, y + 89, col, "Session Timeline", false, () -> minecraft.gui.setScreen(new Activity(this, true)));
            button(x + 12, y + 113, col, "Custom Models", false, () -> minecraft.gui.setScreen(new Models(this)));
            button(x + col + 18, y + 113, col, "Camera Rig", false, () -> minecraft.gui.setScreen(new Rig(this)));
            button(x + 12, y + 137, col, "Friend Editor", false, () -> minecraft.gui.setScreen(new FriendScreen(this)));
            button(x + col + 18, y + 137, col, "Inventory Editor", false, () -> minecraft.gui.setScreen(new InventoryEditorScreen(this)));
        }
    }

    static final class Esp extends ToolScreen {
        private record Row(Option option, int y) { }
        private int group;
        private List<Option> options = List.of();
        private final List<Row> rows = new ArrayList<>();
        Esp(Screen parent) { super(parent, "ESP Editor"); }

        @Override void build() {
            rows.clear();
            var modules = VibeFabric.MODULES;
            var groups = List.of(modules.players, modules.chests, modules.items);
            var active = groups.get(group);
            var groupNames = List.of("Players", "Chests", "Items");
            int col = (w - 28) / 3;
            for (int i = 0; i < groups.size(); i++) {
                int index = i;
                button(x + 12 + i * (col + 2), y + 34, col, groupNames.get(i), i == group, () -> {
                    group = index;
                    scroll = 0;
                    rebuildWidgets();
                });
            }
            options = java.util.stream.Stream.concat(java.util.stream.Stream.of(active.module.enabled()),
                    active.module.options().stream().filter(Option::visible)).toList();
            int capacity = Math.max(1, (h - 68) / 21);
            scroll = Math.min(scroll, Math.max(0, options.size() - capacity));
            for (int i = scroll; i < Math.min(options.size(), scroll + capacity); i++) {
                int row = y + 57 + 21 * (i - scroll), right = x + w - 115;
                Option option = options.get(i);
                rows.add(new Row(option, row));
                if (option.numeric()) {
                    button(right, row, 19, "−", false, () -> adjust(option, -1));
                    button(right + 84, row, 19, "+", false, () -> adjust(option, 1));
                } else button(right, row, 103, option.value(), option.on(), () -> adjust(option, 1));
            }
        }

        private void adjust(Option option, int by) {
            option.adjust(by);
            VibeFabric.saveSettings();
            rebuildWidgets();
        }

        @Override void decorate(GuiGraphicsExtractor graphics) {
            int right = x + w - 118;
            for (Row row : rows) {
                graphics.text(font, Glass.fit(font, row.option.label(), right - x - 16), x + 13, row.y + 5, Glass.TEXT, false);
                if (row.option.numeric()) graphics.centeredText(font, row.option.value(), right + 54, row.y + 5, Glass.TEXT);
            }
        }

        @Override public boolean mouseScrolled(double mx, double my, double dx, double dy) {
            wheel(options.size(), Math.max(1, (h - 68) / 21), dy);
            return true;
        }
    }

    static final class Blocks extends ToolScreen {
        private EditBox search;
        private String query = "";
        private List<Identifier> matching = List.of();
        private final List<Glass.Control> rows = new ArrayList<>();
        private LinkedHashSet<String> selected;
        private Identifier editing;
        private final BlockPalette palette = new BlockPalette();
        Blocks(Screen parent) { super(parent, "Block ESP Editor"); }

        @Override void build() {
            rows.clear();
            selected = new LinkedHashSet<>();
            for (String id : VibeFabric.MODULES.visuals.blockList.value().split(",")) if (!id.isBlank()) selected.add(id);
            search = input(x + 12, y + 33, w - 24, "Search block names or IDs", query, 80);
            search.setResponder(value -> {
                query = value;
                scroll = 0;
                refresh();
            });
            boolean enabled = VibeFabric.MODULES.visuals.blocks.active();
            button(x + w - 103, y + h - 25, 91, enabled ? "ESP on" : "ESP off", enabled, () -> {
                VibeFabric.MODULES.visuals.blocks.enabled().adjust(1);
                VibeFabric.saveSettings();
                rebuildWidgets();
            });
            refresh();
        }

        private void refresh() {
            for (var row : rows) removeWidget(row);
            rows.clear();
            String term = query.strip().toLowerCase(Locale.ROOT);
            matching = BuiltInRegistries.BLOCK.keySet().stream().filter(id -> id.toString().contains(term)
                    || display(id).toLowerCase(Locale.ROOT).contains(term)).sorted().toList();
            int row = y + 55, listWidth = listWidth();
            for (int i = scroll; i < Math.min(matching.size(), scroll + capacity()); i++) {
                Identifier id = matching.get(i);
                boolean checked = selected.contains(id.toString());
                var entry = button(x + 12, row, listWidth, (checked ? "✓  " : "    ") + display(id), id.equals(editing), () -> select(id));
                if (editing != null) rows.add(button(x + 13 + listWidth, row, 17, checked ? "−" : "+", checked, () -> toggle(id)));
                entry.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(id.toString())));
                rows.add(entry);
                row += 20;
            }
            if (editing != null) buildRule();
        }

        private int listWidth() { return editing == null ? w - 24 : Math.max(50, w - 165); }

        private void select(Identifier id) {
            editing = id;
            refresh();
        }

        private void buildRule() {
            int left = x + w - 122;
            var rule = palette.rules(VibeFabric.MODULES.visuals.blockStyles.value()).getOrDefault(editing, BlockPalette.DEFAULT);
            rows.add(button(left, y + 71, 110, selected.contains(editing.toString()) ? "Remove block" : "Track block",
                    selected.contains(editing.toString()), () -> toggle(editing)));
            rows.add(button(left, y + 92, 110, "Fill · " + rule.fill(), false, () -> save(rule.nextColor(true))));
            rows.add(button(left, y + 113, 110, "Outline · " + rule.outline(), false, () -> save(rule.nextColor(false))));
            scalar(left, y + 134, "Fill " + rule.fillOpacity() + "%", () -> save(rule.nextOpacity(true, -10)), () -> save(rule.nextOpacity(true, 10)));
            scalar(left, y + 155, "Edge " + rule.outlineOpacity() + "%", () -> save(rule.nextOpacity(false, -10)), () -> save(rule.nextOpacity(false, 10)));
            if (h >= 224) scalar(left, y + 176, "Width " + rule.width(), () -> save(rule.nextWidth(-1)), () -> save(rule.nextWidth(1)));
        }

        private void scalar(int x, int y, String label, Runnable down, Runnable up) {
            rows.add(button(x, y, 18, "−", false, down));
            rows.add(button(x + 20, y, 70, label, false, up));
            rows.add(button(x + 92, y, 18, "+", false, up));
        }

        private void save(BlockPalette.Rule rule) {
            var setting = VibeFabric.MODULES.visuals.blockStyles;
            setting.set(palette.update(setting.value(), editing, rule));
            VibeFabric.saveSettings();
            refresh();
        }

        private void toggle(Identifier id) {
            if (!selected.remove(id.toString()) && selected.size() < 128) selected.add(id.toString());
            VibeFabric.MODULES.visuals.blockList.set(String.join(",", selected));
            VibeFabric.saveSettings();
            refresh();
        }

        private static String display(Identifier id) {
            return BuiltInRegistries.BLOCK.getOptional(id).map(block -> block.getName().getString()).orElse(id.toString());
        }

        private int capacity() { return Math.max(1, (h - 83) / 20); }

        @Override void decorate(GuiGraphicsExtractor graphics) {
            Glass.field(graphics, THEME, x + 12, y + 33, w - 24, 19, search.isFocused());
            Glass.text(graphics, font, selected.size() + " selected", x + 14, y + h - 20, Glass.MUTED);
            if (editing != null) graphics.text(font, Glass.fit(font, display(editing), 108), x + w - 121, y + 58, Glass.TEXT, false);
        }

        @Override public boolean mouseScrolled(double mx, double my, double dx, double dy) {
            scroll = Math.clamp(scroll - (int)Math.signum(dy) * 3, 0, Math.max(0, matching.size() - capacity()));
            refresh();
            return true;
        }
    }

    static final class Profiles extends ToolScreen {
        private EditBox nameBox;
        private String name = "", selected, status = "";
        private boolean onlineTab;
        private boolean loadKeybinds;
        private boolean loadVisuals = true;
        private List<String> profiles = List.of();
        private List<String> onlineEntries = List.of();
        private boolean fetchingOnline;

        Profiles(Screen parent) { super(parent, "Config Profiles"); }

        @Override void build() {
            button(x + 12, y + 32, 74, "Local", !onlineTab, () -> { onlineTab = false; scroll = 0; rebuildWidgets(); });
            button(x + 90, y + 32, 74, "Online", onlineTab, () -> {
                onlineTab = true;
                scroll = 0;
                if (onlineEntries.isEmpty() && !fetchingOnline) refreshOnline(false);
                rebuildWidgets();
            });
            button(x + 170, y + 32, 78, "Keys: " + (loadKeybinds ? "On" : "Off"), loadKeybinds, () -> {
                loadKeybinds = !loadKeybinds;
                rebuildWidgets();
            });
            button(x + 252, y + 32, 86, "Visuals: " + (loadVisuals ? "On" : "Off"), loadVisuals, () -> {
                loadVisuals = !loadVisuals;
                rebuildWidgets();
            });
            if (onlineTab) {
                button(x + w - 74, y + 32, 62, "Refresh", false, () -> refreshOnline(true));
                onlineEntries = VibeFabric.onlineConfigs().getEntries().stream()
                        .map(dev.vibe.config.OnlineConfigService.Entry::getName).toList();
                nameBox = null;
                scroll = Math.clamp(scroll, 0, Math.max(0, onlineEntries.size() - capacity()));
                int row = y + 58;
                for (String entry : onlineEntries.stream().skip(scroll).limit(capacity()).toList()) {
                    button(x + 12, row, w - 24, entry, entry.equals(selected), () -> {
                        selected = entry;
                        rebuildWidgets();
                    });
                    row += 20;
                }
                if (selected != null && onlineEntries.contains(selected)) {
                    button(x + 12, y + h - 45, 96, "Load online", true, () -> loadOnline(selected));
                }
                return;
            }
            try { profiles = VibeFabric.profiles(); }
            catch (IOException error) { status = "Could not read the profiles folder"; }
            nameBox = input(x + 12, y + 56, w - 125, "Profile name", name, 48);
            nameBox.setResponder(text -> name = text);
            button(x + w - 105, y + 56, 93, "Save current", true, this::save);
            scroll = Math.clamp(scroll, 0, Math.max(0, profiles.size() - localCapacity()));
            int row = y + 82;
            for (String profile : profiles.stream().skip(scroll).limit(localCapacity()).toList()) {
                String label = profile.equalsIgnoreCase(VibeFabric.activeProfile()) ? "●  " + profile : profile;
                button(x + 12, row, w - 24, label, profile.equals(selected), () -> {
                    selected = profile;
                    name = profile;
                    rebuildWidgets();
                });
                row += 20;
            }
            int bottomY = y + h - 45;
            int bx = x + 12;
            if (selected != null && profiles.contains(selected)) {
                button(bx, bottomY, 64, "Load", true, () -> run("Loaded " + selected, () -> VibeFabric.loadProfile(selected, loadKeybinds, loadVisuals)));
                bx += 69;
                button(bx, bottomY, 68, "Rename", false, () -> {
                    String next = name.strip();
                    if (next.isEmpty() || next.equals(selected)) { status = "Type a new name above to rename."; rebuildWidgets(); return; }
                    run("Renamed to " + next, () -> {
                        if (!VibeFabric.renameProfile(selected, next)) throw new IOException("Rename failed");
                        selected = next;
                    });
                });
                bx += 73;
                button(bx, bottomY, 64, "Delete", false, () -> confirm("Delete " + selected + "?",
                        () -> run("Deleted " + selected, () -> {
                            VibeFabric.deleteProfile(selected);
                            selected = null;
                        })));
                bx += 69;
            }
            button(bx, bottomY, 84, "Open folder", false, () -> {
                status = VibeFabric.openConfigDirectory() ? "Opened config folder." : "Could not open config folder.";
                rebuildWidgets();
            });
        }

        private void refreshOnline(boolean force) {
            fetchingOnline = true;
            status = "Fetching online configs...";
            VibeFabric.onlineConfigs().refresh(force).whenComplete((entries, error) -> minecraft.execute(() -> {
                fetchingOnline = false;
                if (error != null) status = dev.vibe.config.OnlineConfigService.errorMessage(error);
                else {
                    onlineEntries = entries.stream().map(dev.vibe.config.OnlineConfigService.Entry::getName).toList();
                    status = onlineEntries.isEmpty() ? "No online configs found." : "Loaded " + onlineEntries.size() + " online configs.";
                }
                if (minecraft.gui.screen() == this) rebuildWidgets();
            }));
        }

        private void loadOnline(String entry) {
            status = "Loading " + entry + "...";
            rebuildWidgets();
            VibeFabric.onlineConfigs().fetch(entry).whenComplete((root, error) -> minecraft.execute(() -> {
                if (error != null) status = dev.vibe.config.OnlineConfigService.errorMessage(error);
                else {
                    boolean ok = VibeFabric.loadOnlineProfile(entry, root, loadKeybinds, loadVisuals);
                    status = ok ? "Loaded online/" + entry + " (save locally to keep a copy)" : "Could not apply online config.";
                }
                if (minecraft.gui.screen() == this) rebuildWidgets();
            }));
        }

        private int capacity() { return Math.max(1, (h - 109) / 20); }
        private int localCapacity() { return Math.max(1, (h - 133) / 20); }

        private void save() {
            String entered = name.strip();
            Runnable action = () -> run("Saved " + entered, () -> {
                VibeFabric.saveProfile(entered);
                selected = entered;
            });
            if (profiles.stream().anyMatch(entered::equalsIgnoreCase)) confirm("Replace " + entered + "?", action);
            else action.run();
        }

        private void confirm(String message, Runnable ok) {
            minecraft.gui.setScreen(new ConfirmScreen(approved -> {
                minecraft.gui.setScreen(this);
                if (approved) ok.run();
            }, Component.literal(message), Component.literal("This changes the saved profile on this computer.")));
        }

        private void run(String success, FileAction action) {
            try { action.run(); status = success; }
            catch (IllegalArgumentException error) { status = error.getMessage(); }
            catch (IOException error) { status = "Could not update the profile"; }
            rebuildWidgets();
        }

        @Override void decorate(GuiGraphicsExtractor graphics) {
            if (!onlineTab && nameBox != null) {
                Glass.field(graphics, THEME, x + 12, y + 56, w - 125, 18, nameBox.isFocused());
            }
            String footer = status.isEmpty()
                    ? (onlineTab ? (fetchingOnline ? "Fetching online configs..." : "Active: " + VibeFabric.activeProfile())
                        : (profiles.isEmpty() ? "No saved profiles · Active: " + VibeFabric.activeProfile() : "Active: " + VibeFabric.activeProfile()))
                    : status;
            graphics.text(font, Glass.fit(font, footer, w - 24), x + 12, y + h - 20, Glass.MUTED, false);
        }

        @Override public boolean mouseScrolled(double mx, double my, double dx, double dy) {
            if (onlineTab) wheel(onlineEntries.size(), capacity(), dy);
            else wheel(profiles.size(), localCapacity(), dy);
            return true;
        }

        private interface FileAction { void run() throws IOException; }
    }

    static final class Rig extends ToolScreen {
        private List<dev.vibe.fabric.render.CameraRoute.Pose> points = List.of();
        private String status = "";

        Rig(Screen parent) { super(parent, "Camera Rig"); }

        @Override void build() {
            points = dev.vibe.fabric.render.CameraRoute.saved();
            button(x + 12, y + 34, 85, "Capture pose", false, () -> {
                if (minecraft.level == null) status = "Join a world to capture a camera pose.";
                else {
                    dev.vibe.fabric.render.CameraRoute.add(minecraft);
                    status = "Camera pose saved";
                }
                rebuildWidgets();
            });
            button(x + 103, y + 34, 66, "Play", true, () -> {
                if (points.size() >= 2 && VibeFabric.CAMERA.play(minecraft, points)) minecraft.gui.setScreen(null);
                else { status = "Capture two nearby poses in this dimension."; rebuildWidgets(); }
            });
            button(x + 175, y + 34, 68, "Stop", false, () -> {
                VibeFabric.CAMERA.stopPath();
                status = "Playback stopped";
                rebuildWidgets();
            });
            int row = y + 60;
            for (int i = scroll; i < Math.min(points.size(), scroll + capacity()); i++) {
                var point = points.get(i);
                int index = i;
                button(x + 12, row, w - 52, (i + 1) + "   " + point.description(), false, () -> {
                    if (VibeFabric.CAMERA.play(minecraft, List.of(point))) minecraft.gui.setScreen(null);
                    else { status = "This pose belongs to another area."; rebuildWidgets(); }
                });
                button(x + w - 36, row, 24, "×", false, () -> {
                    dev.vibe.fabric.render.CameraRoute.remove(index);
                    rebuildWidgets();
                });
                row += 20;
            }
        }

        @Override void decorate(GuiGraphicsExtractor graphics) {
            String message = status.isEmpty() ? "Capture camera poses and play them in order." : status;
            Glass.text(graphics, font, message, x + 12, y + h - 17, Glass.MUTED);
        }

        private int capacity() { return Math.max(1, (h - 85) / 20); }
        @Override public boolean mouseScrolled(double mx, double my, double dx, double dy) {
            wheel(points.size(), capacity(), dy);
            return true;
        }
    }

    static final class Models extends ToolScreen {
        private boolean swords = true;
        private List<String> files = List.of();
        private String fileStatus = "";
        Models(Screen parent) { super(parent, "Custom Models"); }

        @Override void build() {
            var settings = VibeFabric.MODULES.visuals;
            int tab = (w - 93) / 2;
            button(x + 12, y + 34, tab, "Swords", swords, () -> category(true));
            button(x + 17 + tab, y + 34, tab, "Players", !swords, () -> category(false));
            button(x + w - 65, y + 34, 53, "Refresh", false, this::rebuildWidgets);
            try {
                files = dev.vibe.fabric.render.FabricModels.files(swords);
                fileStatus = "";
            } catch (IOException error) { fileStatus = "Cannot read the models folder"; }
            scroll = Math.clamp(scroll, 0, Math.max(0, files.size() - capacity()));
            Option chosen = swords ? settings.swordFile : settings.avatarFile;
            int row = y + 60;
            for (String file : files.stream().skip(scroll).limit(capacity()).toList()) {
                button(x + 12, row, w - 24, file, file.equals(chosen.value()), () -> {
                    chosen.set(file);
                    settings.customModels.enabled().set("On");
                    (swords ? settings.customSwords : settings.customAvatar).set("On");
                    VibeFabric.saveSettings();
                    rebuildWidgets();
                });
                row += 20;
            }
            button(x + 12, y + h - 46, 80, "Use vanilla", false, () -> {
                chosen.set("");
                VibeFabric.saveSettings();
                rebuildWidgets();
            });
            button(x + 99, y + h - 46, 80, "Open folder", false, () -> {
                try {
                    var path = dev.vibe.fabric.render.FabricModels.folder(swords);
                    java.nio.file.Files.createDirectories(path);
                    java.awt.Desktop.getDesktop().open(path.toFile());
                } catch (IOException | UnsupportedOperationException error) { fileStatus = "Could not open the models folder"; }
            });
        }

        private void category(boolean next) {
            swords = next;
            scroll = 0;
            rebuildWidgets();
        }

        @Override void decorate(GuiGraphicsExtractor graphics) {
            String status = fileStatus.isEmpty() ? VibeFabric.MODELS.status(swords) : fileStatus;
            if (status.isEmpty() && files.isEmpty()) status = "Add an OBJ, glTF or GLB file to this folder.";
            graphics.text(font, Glass.fit(font, status, w - 24), x + 12, y + h - 18, Glass.MUTED, false);
        }

        private int capacity() { return Math.max(1, (h - 110) / 20); }
        @Override public boolean mouseScrolled(double mx, double my, double dx, double dy) {
            wheel(files.size(), capacity(), dy);
            return true;
        }
    }

    static final class Activity extends ToolScreen {
        private final boolean journal;
        Activity(Screen parent, boolean journal) { super(parent, journal ? "Session Timeline" : "Statistics"); this.journal = journal; }

        @Override void build() {
            button(x + 12, y + 34, 96, journal ? "Statistics" : "Session Timeline", false,
                    () -> minecraft.gui.setScreen(new Activity(parent, !journal)));
            if (minecraft.level != null) button(x + 115, y + 34, 101, "Add bookmark", false, VibeFabric.HUD::bookmark);
        }

        @Override void decorate(GuiGraphicsExtractor graphics) {
            if (!journal) {
                HudSession state = VibeFabric.HUD.dashboard;
                stats(graphics, "Time in world", state.playTime(), 62);
                stats(graphics, "Confirmed kills", Integer.toString(state.kills()), 88);
                stats(graphics, "Deaths", Integer.toString(state.deaths()), 114);
                return;
            }
            var entries = VibeFabric.HUD.dashboard.entries();
            if (entries.isEmpty()) Glass.text(graphics, font, "No activity recorded yet", x + 18, y + 65, Glass.MUTED);
            int row = y + 61;
            for (var event : entries.stream().skip(scroll).limit(capacity()).toList()) {
                Glass.field(graphics, THEME, x + 12, row, w - 24, 18, false);
                String kind = event.kind().name().toLowerCase(Locale.ROOT);
                Glass.text(graphics, font, Character.toUpperCase(kind.charAt(0)) + kind.substring(1), x + 18, row + 5, Glass.MUTED);
                graphics.text(font, Glass.fit(font, event.description(), w - 104), x + 80, row + 5, Glass.TEXT, false);
                row += 21;
            }
        }

        private void stats(GuiGraphicsExtractor graphics, String label, String value, int offset) {
            Glass.field(graphics, THEME, x + 12, y + offset, w - 24, 21, false);
            Glass.text(graphics, font, label, x + 18, y + offset + 6, Glass.MUTED);
            graphics.text(font, value, x + w - font.width(value) - 18, y + offset + 6, Glass.TEXT, false);
        }

        private int capacity() { return Math.max(1, (h - 70) / 21); }

        @Override public boolean mouseScrolled(double mx, double my, double dx, double dy) {
            if (!journal) return false;
            wheel(VibeFabric.HUD.dashboard.entries().size(), capacity(), dy);
            return true;
        }
    }
}
