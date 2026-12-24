package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.module.BlockPalette;
import dev.vibe.fabric.module.BaseFinderModule;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.VisualModules;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** Vibe's shared tool panels and their native settings. */
public abstract class ToolScreen extends Screen {
    public static Screen profilesScreen(Screen parent) { return new ConfigEditorScreen(parent); }
    public static Screen hudProfilesScreen(Screen parent) { return new Profiles(parent, true); }
    public static Screen statisticsScreen(Screen parent) { return new Activity(parent, false); }
    protected final Screen parent;
    protected int x, y, w, h, scroll;

    protected ToolScreen(Screen parent, String title) {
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

    protected abstract void build();

    protected void action(int x, int y, int width, String label, boolean selected, Runnable press) {
        button(x, y, width, label, selected, press);
    }

    Glass.Control button(int x, int y, int width, String text, boolean selected, Runnable press) {
        var control = addRenderableWidget(new Glass.Control(MenuBackdrops.screenTheme(), x, y, width, 18, text, selected, press));
        if (font.width(Glass.label(text)) > width - 10)
            control.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(text)));
        return control;
    }

    protected EditBox input(int x, int y, int w, String hint, String value, int maxLength) {
        var box = new EditBox(font, x + 5, y + Glass.capTop(18), w - 10, 12, Component.literal(hint));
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
        Glass.panel(graphics, MenuBackdrops.screenTheme(), x, y, w, h);
        titleFont().draw(graphics, getTitle().getString(), x + 12, y + 9, Glass.TEXT);
        decorate(graphics);
        super.extractRenderState(graphics);
    }

    protected void decorate(GuiGraphicsExtractor graphics) { }
    protected LegacyMenuFont titleFont() { return LegacyMenuFont.TITLE; }
    @Override public void onClose() { minecraft.gui.setScreen(parent); }
    @Override public boolean isPauseScreen() { return false; }

    static final class Index extends ToolScreen {
        Index(Screen parent) { super(parent, "Vibe tools"); }
        @Override protected void build() {
            int col = (w - 30) / 2;
            button(x + 12, y + 41, col, "ESP Editor", false, () -> minecraft.gui.setScreen(new EspEditorScreen(this)));
            button(x + col + 18, y + 41, col, "Block ESP Editor", false, () -> minecraft.gui.setScreen(new Blocks(this)));
            button(x + 12, y + 65, col, "Config Profiles", false, () -> minecraft.gui.setScreen(profilesScreen(this)));
            button(x + col + 18, y + 65, col, "Keybind Editor", false, () -> minecraft.gui.setScreen(new KeybindScreen(this)));
            button(x + 12, y + 89, col, "Statistics", false, () -> minecraft.gui.setScreen(new Activity(this, false)));
            button(x + col + 18, y + 89, col, "Session Timeline", false, () -> minecraft.gui.setScreen(new Activity(this, true)));
            button(x + 12, y + 113, col, "Custom Models", false, () -> minecraft.gui.setScreen(new Models(this)));
            button(x + col + 18, y + 113, col, "Camera Rig", false, () -> minecraft.gui.setScreen(new Rig(this)));
            button(x + 12, y + 137, col, "Friend Editor", false, () -> minecraft.gui.setScreen(new FriendScreen(this)));
            button(x + col + 18, y + 137, col, "Inventory Editor", false, () -> minecraft.gui.setScreen(new InventoryEditorScreen(this)));
        }
    }

    static final class Blocks extends ToolScreen {
        private EditBox search;
        private String query = "";
        private List<Identifier> matching = List.of();
        private final List<Glass.Control> rows = new ArrayList<>();
        private LinkedHashSet<String> selected;
        private Identifier editing;
        private HudColorPicker picker;
        private final java.util.Map<Identifier, java.util.Optional<Identifier>> iconTextures = new java.util.HashMap<>();
        private int channel;
        private static final String[] LABELS = {"Outline", "Fill", "Tracer"};
        private final BlockPalette palette = new BlockPalette();
        private final Module module;
        private final Option selection, styles, naturalColors, exposed;
        private final VisualModules.Paint paint;
        private final java.util.function.IntSupplier defaultColor;

        Blocks(Screen parent) {
            this(parent, "Block ESP Editor", VibeFabric.MODULES.visuals.blocks,
                    VibeFabric.MODULES.visuals.blockList, VibeFabric.MODULES.visuals.blockStyles,
                    VibeFabric.MODULES.visuals.blockNatural, VibeFabric.MODULES.visuals.blockExposed,
                    VibeFabric.MODULES.visuals.blockEsp, () -> VibeFabric.MODULES.visuals.blockEsp.color(0));
        }

        Blocks(Screen parent, BaseFinderModule finder) {
            this(parent, "BaseFinder Block Editor", finder.module, finder.customBlocks, finder.blockStyles,
                    finder.natural, finder.exposedOnly, finder.paint, () -> finder.color(BaseFinderModule.Indicator.CUSTOM));
        }

        private Blocks(Screen parent, String title, Module module, Option selection, Option styles,
                       Option naturalColors, Option exposed, VisualModules.Paint paint, java.util.function.IntSupplier defaultColor) {
            super(parent, title);
            this.module = module;
            this.selection = selection;
            this.styles = styles;
            this.naturalColors = naturalColors;
            this.exposed = exposed;
            this.paint = paint;
            this.defaultColor = defaultColor;
        }

        @Override protected void build() {
            rows.clear();
            picker = null;
            selected = new LinkedHashSet<>();
            for (String id : selection.value().split(",")) if (!id.isBlank()) selected.add(id);
            search = input(x + 12, y + 33, w - 24, "Search block names or IDs", query, 80);
            search.setResponder(value -> {
                query = value;
                scroll = 0;
                refresh();
            });
            boolean enabled = module.active();
            button(x + w - 208, y + h - 25, 99, "Exposed Only", exposed.on(), () -> {
                exposed.adjust(1);
                VibeFabric.saveSettings();
                rebuildWidgets();
            });
            String name = module == VibeFabric.MODULES.visuals.blocks ? "ESP" : "Finder";
            button(x + w - 103, y + h - 25, 91, name + (enabled ? " on" : " off"), enabled, () -> {
                module.enabled().adjust(1);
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
            if (editing == null && !matching.isEmpty()) editing = matching.stream()
                    .filter(id -> selected.contains(id.toString())).findFirst().orElse(matching.getFirst());
            int row = y + 55, listWidth = listWidth();
            for (int i = scroll; i < Math.min(matching.size(), scroll + capacity()); i++) {
                Identifier id = matching.get(i);
                boolean checked = selected.contains(id.toString());
                var entry = button(x + 32, row, listWidth - 20, display(id), id.equals(editing), () -> select(id));
                if (editing != null) rows.add(button(x + 13 + listWidth, row, 17, checked ? "−" : "+", checked, () -> toggle(id)));
                entry.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(id.toString())));
                rows.add(entry);
                row += 20;
            }
            if (editing != null) buildRule();
        }

        private int listWidth() { return editing == null ? w - 24 : Math.max(55, w - 194); }

        private void select(Identifier id) {
            editing = id;
            refresh();
        }

        private BlockPalette.Rule rule() {
            return palette.rules(styles.value()).getOrDefault(editing, BlockPalette.defaults(paint));
        }

        private int natural() {
            if (!naturalColors.on()) return defaultColor.getAsInt();
            var state = BuiltInRegistries.BLOCK.getValue(editing).defaultBlockState();
            return BlockPalette.natural(editing, state.getMapColor(net.minecraft.world.level.EmptyBlockGetter.INSTANCE,
                    net.minecraft.core.BlockPos.ZERO).col);
        }

        private void buildRule() {
            int left = x + w - 150;
            var rule = rule();
            boolean tracked = selected.contains(editing.toString());
            rows.add(button(left + 45, y + 73, 93, tracked ? "Remove" : "Track", tracked, () -> toggle(editing)));
            for (int i = 0; i < 3; i++) {
                int index = i, top = y + 97 + i * 21;
                var layer = rule.layer(i);
                rows.add(button(left, top, 67, LABELS[i], layer.enabled(), () -> save(rule.with(index, layer.toggle()))));
                rows.add(button(left + 82, top, 56, "Color", false, () -> {
                    channel = index;
                    picker = new HudColorPicker(Option.legacy(new dev.vibe.setting.ColorSetting(LABELS[index],
                            layer.argb(natural()))), left, y + 83, 138);
                }));
            }
            rows.add(button(left, y + 161, 18, "−", false, () -> save(rule.nextWidth(-1))));
            rows.add(button(left + 20, y + 161, 55, "Width " + rule.width(), false, () -> save(rule.nextWidth(1))));
            rows.add(button(left + 77, y + 161, 18, "+", false, () -> save(rule.nextWidth(1))));
            rows.add(button(left + 97, y + 161, 41, "Reset", false, () -> save(null)));
        }

        @Override public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
            if (picker == null) return super.mouseClicked(event, twice);
            if (!picker.click(event.x(), event.y())) finishColor();
            return true;
        }

        private void finishColor() {
            var current = rule();
            var value = current.layer(channel).colored(picker.option.argb());
            picker = null;
            save(current.with(channel, value));
        }

        @Override public void onClose() {
            if (picker != null) finishColor();
            else super.onClose();
        }

        @Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
            if (picker == null) return super.mouseDragged(event, dx, dy);
            picker.drag(event.x(), event.y());
            return true;
        }

        @Override public boolean mouseReleased(MouseButtonEvent event) {
            if (picker == null) return super.mouseReleased(event);
            picker.release();
            return true;
        }

        @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
            super.extractRenderState(graphics);
            if (picker != null) {
                picker.draw(graphics);
                Glass.round(graphics, x + w - 35, y + 63, 20, 12, 3, picker.option.argb());
            }
        }

        private void save(BlockPalette.Rule rule) {
            styles.set(palette.update(styles.value(), editing, rule));
            VibeFabric.saveSettings();
            refresh();
        }

        private void toggle(Identifier id) {
            if (!selected.remove(id.toString())) selected.add(id.toString());
            selection.set(String.join(",", selected));
            VibeFabric.saveSettings();
            refresh();
        }

        private static String display(Identifier id) {
            return BuiltInRegistries.BLOCK.getOptional(id).map(block -> block.getName().getString()).orElse(id.toString());
        }

        private int capacity() { return Math.max(1, (h - 83) / 20); }

        @Override protected void decorate(GuiGraphicsExtractor graphics) {
            Glass.field(graphics, MenuBackdrops.screenTheme(), x + 12, y + 33, w - 24, 19, search.isFocused());
            Glass.text(graphics, selected.size() + " selected", x + 14, y + h - 20, Glass.MUTED);
            for (int i = scroll; i < Math.min(matching.size(), scroll + capacity()); i++)
                icon(graphics, matching.get(i), x + 12, y + 56 + 20 * (i - scroll));
            if (editing == null) return;
            int left = x + w - 150, top = y + 56;
            var rule = rule();
            int base = natural();
            graphics.text(font, Glass.fit(font, display(editing), 93), left + 45, top + 3, Glass.TEXT, false);
            Glass.round(graphics, left, top, 36, 36, 6, 0x99101823);
            graphics.pose().pushMatrix().translate(left + 6, top + 6).scale(1.5f);
            icon(graphics, editing, 0, 0);
            graphics.pose().popMatrix();
            if (rule.fill().enabled()) graphics.fill(left, top, left + 36, top + 36, rule.fill().argb(base));
            if (rule.outline().enabled()) Glass.roundOutline(graphics, left, top, 36, 36, 4, rule.width(), rule.outline().argb(base));
            if (rule.tracer().enabled()) HudPrimitives.line(graphics, left - 6, top + 41, left + 18, top + 18,
                    rule.width(), rule.tracer().argb(base));
            for (int i = 0; i < 3; i++)
                Glass.round(graphics, left + 70, y + 100 + 21 * i, 10, 12, 3, rule.layer(i).argb(base));
        }

        private void icon(GuiGraphicsExtractor g, Identifier id, int x, int y) {
            var item = BuiltInRegistries.BLOCK.getValue(id).asItem();
            if (id.getPath().equals("lava")) item = net.minecraft.world.item.Items.LAVA_BUCKET;
            if (id.getPath().equals("water")) item = net.minecraft.world.item.Items.WATER_BUCKET;
            // Item components are bound only after connecting to a level in 26.4.
            if (minecraft.level == null) {
                var itemId = BuiltInRegistries.ITEM.getKey(item);
                var texture = iconTextures.computeIfAbsent(id, key -> {
                    for (String path : List.of("item/" + itemId.getPath(), "block/" + key.getPath(),
                            "block/" + key.getPath() + "_side", "block/" + key.getPath() + "_top")) {
                        var resource = Identifier.fromNamespaceAndPath(key.getNamespace(), "textures/" + path + ".png");
                        if (minecraft.getResourceManager().getResource(resource).isPresent()) return java.util.Optional.of(resource);
                    }
                    return java.util.Optional.empty();
                });
                if (texture.isPresent()) {
                    g.blit(net.minecraft.client.gui.GuiPipeline.TEXTURED, texture.get(), x, y, 0, 0, 16, 16, 16, 16);
                    return;
                }
            } else if (item != net.minecraft.world.item.Items.AIR) {
                g.item(item.getDefaultInstance(), x, y);
                return;
            }
            Glass.round(g, x + 2, y + 2, 12, 12, 3, 0xff000000 | BlockPalette.natural(id, 0));
        }

        @Override public boolean mouseScrolled(double mx, double my, double dx, double dy) {
            if (picker != null) return true;
            scroll = Math.clamp(scroll - (int)Math.signum(dy) * 3, 0, Math.max(0, matching.size() - capacity()));
            refresh();
            return true;
        }
    }

    static final class Profiles extends ToolScreen {
        private EditBox nameBox;
        private String name = "", selected, status = "";
        private boolean onlineTab;
        private boolean hudTab;
        private boolean defaultsTab;
        private HudPresets selectedPreset;
        private boolean loadKeybinds;
        private boolean loadVisuals = true;
        private List<String> profiles = List.of();
        private List<String> onlineEntries = List.of();
        private boolean fetchingOnline;

        Profiles(Screen parent) { this(parent, false); }

        Profiles(Screen parent, boolean hudTab) {
            super(parent, "Config Profiles");
            this.hudTab = hudTab;
        }

        @Override protected void build() {
            int tabWidth = Math.min(92, (w - 32) / 3);
            button(x + 12, y + 32, tabWidth, "Local", !onlineTab && !hudTab, () -> changeTab(false, false));
            button(x + 16 + tabWidth, y + 32, tabWidth, "Online", onlineTab, () -> changeTab(true, false));
            button(x + 20 + tabWidth * 2, y + 32, tabWidth, "HUD Profiles", hudTab, () -> changeTab(false, true));
            if (!hudTab) {
                button(x + 12, y + 56, tabWidth, "Keys: " + (loadKeybinds ? "On" : "Off"), loadKeybinds, () -> {
                    loadKeybinds = !loadKeybinds;
                    rebuildWidgets();
                });
                button(x + 16 + tabWidth, y + 56, tabWidth, "Visuals: " + (loadVisuals ? "On" : "Off"), loadVisuals, () -> {
                    loadVisuals = !loadVisuals;
                    rebuildWidgets();
                });
            }
            if (onlineTab) {
                button(x + 20 + tabWidth * 2, y + 56, tabWidth, "Refresh", false, () -> refreshOnline(true));
                onlineEntries = VibeFabric.onlineConfigs().getEntries().stream()
                        .map(dev.vibe.config.OnlineConfigService.Entry::getName).toList();
                nameBox = null;
                scroll = Math.clamp(scroll, 0, Math.max(0, onlineEntries.size() - capacity()));
                int row = y + 82;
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
            if (defaultsTab) {
                buildHudDefaults();
                return;
            }
            try { profiles = hudTab ? VibeFabric.hudProfiles() : VibeFabric.profiles(); }
            catch (IOException error) { status = "Could not read the profiles folder"; }
            int field = y + nameFieldTop();
            nameBox = input(x + 12, field, w - (hudTab ? 203 : 125), hudTab ? "HUD profile name" : "Profile name", name, 48);
            nameBox.setResponder(text -> name = text);
            button(x + w - 105, field, 93, hudTab ? "Save HUD" : "Save current", true, this::save);
            if (hudTab) button(x + w - 183, field, 74, "Defaults", false, () -> {
                defaultsTab = true;
                selectedPreset = null;
                scroll = 0;
                status = "";
                rebuildWidgets();
            });
            scroll = Math.clamp(scroll, 0, Math.max(0, profiles.size() - localCapacity()));
            int row = field + 26;
            for (String profile : profiles.stream().skip(scroll).limit(localCapacity()).toList()) {
                String label = !hudTab && profile.equalsIgnoreCase(VibeFabric.activeProfile()) ? "●  " + profile : profile;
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
                boolean wideHudButton = hudTab && w >= 320;
                int loadWidth = wideHudButton ? 82 : 64;
                button(bx, bottomY, loadWidth, wideHudButton ? "Load HUD" : "Load", true, () -> run("Loaded " + selected, () -> {
                    if (hudTab) VibeFabric.loadHudProfile(selected);
                    else if (!VibeFabric.loadProfile(selected, loadKeybinds, loadVisuals)) throw new IOException("Invalid config");
                }));
                bx += loadWidth + 5;
                button(bx, bottomY, 68, "Rename", false, () -> {
                    String next = name.strip();
                    if (next.isEmpty() || next.equals(selected)) { status = "Type a new name above to rename."; rebuildWidgets(); return; }
                    run("Renamed to " + next, () -> {
                        if (!(hudTab ? VibeFabric.renameHudProfile(selected, next) : VibeFabric.renameProfile(selected, next)))
                            throw new IOException("Rename failed");
                        selected = next;
                    });
                });
                bx += 73;
                button(bx, bottomY, 64, "Delete", false, () -> confirm("Delete " + selected + "?",
                        () -> run("Deleted " + selected, () -> {
                            if (hudTab) VibeFabric.deleteHudProfile(selected);
                            else VibeFabric.deleteProfile(selected);
                            selected = null;
                        })));
                bx += 69;
            }
            button(bx, bottomY, 84, "Open folder", false, () -> {
                boolean opened = hudTab ? VibeFabric.openHudProfilesDirectory() : VibeFabric.openConfigDirectory();
                status = opened ? "Opened profiles folder." : "Could not open profiles folder.";
                rebuildWidgets();
            });
        }

        private void buildHudDefaults() {
            nameBox = null;
            button(x + 12, y + 56, 90, "My HUDs", false, () -> changeTab(false, true));
            var presets = List.of(HudPresets.values());
            scroll = Math.clamp(scroll, 0, Math.max(0, presets.size() - defaultsCapacity()));
            int row = y + nameFieldTop() + 26;
            for (var preset : presets.stream().skip(scroll).limit(defaultsCapacity()).toList()) {
                button(x + 12, row, w - 24, preset.title, preset == selectedPreset, () -> {
                    selectedPreset = preset;
                    status = preset.description;
                    rebuildWidgets();
                });
                row += 20;
            }
            if (selectedPreset != null)
                button(x + 12, y + h - 45, 98, "Load HUD", true, () ->
                        run("Loaded " + selectedPreset.title, () -> VibeFabric.loadHudPreset(selectedPreset)));
        }

        private void changeTab(boolean online, boolean hud) {
            if (!hud) {
                ConfigEditorScreen screen = parent instanceof ConfigEditorScreen editor ? editor : new ConfigEditorScreen(parent);
                minecraft.gui.setScreen(screen);
                screen.showTab(online);
                return;
            }
            onlineTab = online;
            hudTab = hud;
            defaultsTab = false;
            scroll = 0;
            selected = null;
            name = "";
            status = "";
            if (online && onlineEntries.isEmpty() && !fetchingOnline) refreshOnline(false);
            rebuildWidgets();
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
                    var result = VibeFabric.loadOnlineProfileWithReport(entry, root, loadKeybinds, loadVisuals);
                    if (!result.loaded()) status = "Could not apply online config.";
                    else if (result.skippedModules().isEmpty()) status = "Loaded online/" + entry + " (save locally to keep a copy)";
                    else status = "Loaded supported settings. Unavailable modes in " + String.join(", ", result.skippedModules());
                }
                if (minecraft.gui.screen() == this) rebuildWidgets();
            }));
        }

        private int capacity() { return Math.max(1, (h - 130) / 20); }
        private int nameFieldTop() { return hudTab ? 56 : 80; }
        private int localCapacity() { return Math.max(1, (h - nameFieldTop() - 77) / 20); }
        private int defaultsCapacity() { return Math.max(1, (h - 126) / 20); }

        private void save() {
            String entered = name.strip();
            Runnable action = () -> run("Saved " + entered, () -> {
                if (hudTab) VibeFabric.saveHudProfile(entered);
                else VibeFabric.saveProfile(entered);
                selected = profiles.stream().filter(entered::equalsIgnoreCase).findFirst().orElse(entered);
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

        @Override protected void decorate(GuiGraphicsExtractor graphics) {
            if (!onlineTab && nameBox != null) {
                Glass.field(graphics, MenuBackdrops.screenTheme(), x + 12, y + nameFieldTop(), w - (hudTab ? 203 : 125), 18, nameBox.isFocused());
            }
            String footer = status.isEmpty()
                    ? (defaultsTab ? "Choose a built-in HUD layout"
                        : hudTab ? (profiles.isEmpty() ? "No HUD profiles saved" : "Loads HUD settings into the current session")
                        : onlineTab ? (fetchingOnline ? "Fetching online configs..." : "Active: " + VibeFabric.activeProfile())
                        : (profiles.isEmpty() ? "No saved profiles · Active: " + VibeFabric.activeProfile() : "Active: " + VibeFabric.activeProfile()))
                    : status;
            graphics.text(font, Glass.fit(font, footer, w - 24), x + 12, y + h - 20, Glass.MUTED, false);
        }

        @Override public boolean mouseScrolled(double mx, double my, double dx, double dy) {
            if (onlineTab) wheel(onlineEntries.size(), capacity(), dy);
            else if (defaultsTab) wheel(HudPresets.values().length, defaultsCapacity(), dy);
            else wheel(profiles.size(), localCapacity(), dy);
            return true;
        }

        private interface FileAction { void run() throws IOException; }
    }

    public static final class Rig extends ToolScreen {
        private List<dev.vibe.fabric.render.CameraRoute.Pose> points = List.of();
        private String status = "";

        private int editing = -1;
        public Rig(Screen parent) { super(parent, "Camera Rig"); }

        @Override protected void build() {
            points = dev.vibe.fabric.render.CameraRoute.saved();
            if (editing >= 0 && editing < points.size()) {
                var point = points.get(editing);
                var v = point.point();
                var field = input(x + 12, y + 64, w - 24, "Pose", v.x + ", " + v.y + ", " + v.z + ", " +
                        point.yaw() + ", " + point.pitch() + ", " + point.roll() + ", " + point.seconds(), 220);
                status = "X, Y, Z, yaw, pitch, roll, seconds (0.1–120)";
                button(x + 12, y + 92, 80, "Save", true, () -> {
                    if (!dev.vibe.fabric.render.CameraRoute.edit(editing, field.getValue())) {
                        status = "Check coordinates, angles and duration.";
                        return;
                    }
                    editing = -1;
                    status = "Pose saved";
                    rebuildWidgets();
                });
                button(x + 98, y + 92, 80, "Cancel", false, () -> { editing = -1; status = ""; rebuildWidgets(); });
                return;
            }
            button(x + 12, y + 34, 85, "Capture pose", false, () -> {
                if (minecraft.level == null) status = "Join a world to capture a camera pose.";
                else if (points.size() >= 32) status = "The rig holds 32 poses.";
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
                button(x + 12, row, w - 140, (i + 1) + "   " + point.description(), false, () -> {
                    if (VibeFabric.CAMERA.play(minecraft, List.of(point))) minecraft.gui.setScreen(null);
                    else { status = "This pose belongs to another area."; rebuildWidgets(); }
                });
                button(x + w - 123, row, 36, "Edit", false, () -> { editing = index; rebuildWidgets(); });
                button(x + w - 85, row, 22, "↑", false, () -> { dev.vibe.fabric.render.CameraRoute.move(index, -1); rebuildWidgets(); });
                button(x + w - 61, row, 22, "↓", false, () -> { dev.vibe.fabric.render.CameraRoute.move(index, 1); rebuildWidgets(); });
                button(x + w - 36, row, 24, "×", false, () -> {
                    dev.vibe.fabric.render.CameraRoute.remove(index);
                    rebuildWidgets();
                });
                row += 20;
            }
        }

        @Override protected void decorate(GuiGraphicsExtractor graphics) {
            String message = status.isEmpty() ? "Capture camera poses and play them in order." : status;
            Glass.text(graphics, message, x + 12, y + h - 17, Glass.MUTED);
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

        @Override protected void build() {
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
            Option chosen = swords ? Option.legacy(settings.models.swordModel) : Option.legacy(settings.models.playerModel);
            int row = y + 60;
            for (String file : files.stream().skip(scroll).limit(capacity()).toList()) {
                button(x + 12, row, w - 24, file, file.equals(chosen.value()), () -> {
                    settings.models.refresh(swords, files);
                    chosen.set(file);
                    settings.customModels.enabled().set("On");
                    settings.models.enable(swords, true);
                    VibeFabric.saveSettings();
                    rebuildWidgets();
                });
                row += 20;
            }
            button(x + 12, y + h - 46, 80, "Use vanilla", false, () -> {
                settings.models.enable(swords, false);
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

        @Override protected void decorate(GuiGraphicsExtractor graphics) {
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

        @Override protected void build() {
            button(x + 12, y + 34, 96, journal ? "Statistics" : "Session Timeline", false,
                    () -> minecraft.gui.setScreen(new Activity(parent, !journal)));
            if (minecraft.level != null) button(x + 115, y + 34, 101, "Add bookmark", false, VibeFabric.HUD::bookmark);
        }

        @Override protected void decorate(GuiGraphicsExtractor graphics) {
            if (!journal) {
                HudSession state = VibeFabric.HUD.dashboard;
                stats(graphics, "Time in world", state.playTime(), 62);
                stats(graphics, "Confirmed kills", Integer.toString(state.kills()), 88);
                stats(graphics, "Deaths", Integer.toString(state.deaths()), 114);
                var arcade = dev.vibe.fabric.arcade.ArcadeScreen.statistics();
                stats(graphics, "GTA7 kills", Long.toString(arcade.gtaKills()), 140);
                stats(graphics, "Battlefront 3 kills", Long.toString(arcade.battlefrontKills()), 166);
                return;
            }
            var entries = VibeFabric.HUD.dashboard.entries();
            if (entries.isEmpty()) Glass.text(graphics, "No activity recorded yet", x + 18, y + 65, Glass.MUTED);
            int row = y + 61;
            for (var event : entries.stream().skip(scroll).limit(capacity()).toList()) {
                Glass.field(graphics, MenuBackdrops.screenTheme(), x + 12, row, w - 24, 18, false);
                String kind = event.kind().name().toLowerCase(Locale.ROOT);
                Glass.text(graphics, Character.toUpperCase(kind.charAt(0)) + kind.substring(1), x + 18, row + 5, Glass.MUTED);
                graphics.text(font, Glass.fit(font, event.description(), w - 104), x + 80, row + 5, Glass.TEXT, false);
                row += 21;
            }
        }

        private void stats(GuiGraphicsExtractor graphics, String label, String value, int offset) {
            Glass.field(graphics, MenuBackdrops.screenTheme(), x + 12, y + offset, w - 24, 21, false);
            Glass.text(graphics, label, x + 18, y + offset + 6, Glass.MUTED);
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
