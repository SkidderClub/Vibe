package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Esp;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.module.EspProfile;
import dev.vibe.fabric.module.EspProfile.Appearance;
import dev.vibe.fabric.render.ShaderEsp;
import dev.vibe.fabric.render.EspImage;
import dev.vibe.module.impl.visual.Esp2DSettings;
import dev.vibe.module.impl.visual.Esp2DSettings.Element;
import dev.vibe.module.impl.visual.Esp2DSettings.Gradient;
import dev.vibe.ui.render.esp.EspGradient;
import dev.vibe.ui.render.esp.EspLayout;
import dev.vibe.ui.render.esp.EspLayout.Rect;
import dev.vibe.ui.ScrollbarDrag;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Legacy's Skeet ESP editor layout with Minecraft-rendered preview objects. */
public final class EspEditorScreen extends Screen {
    private static final int WIDTH = 920, HEIGHT = 560, LIST_TOP = 83, LIST_BOTTOM = 536;
    private static final int FIELD = 643, FIELD_WIDTH = 232, STRIP = 400, STRIP_WIDTH = 475;
    private static final int TEXT = SkeetToolPaint.TEXT, MUTED = SkeetToolPaint.MUTED;
    private static final List<String> TABS = List.of("Player ESP", "ChestESP", "ItemESP");
    private static final List<String> CHEST_TYPES = List.of("Normal", "Trapped", "Ender", "Shulker");
    private static final List<String> SAMPLE_ITEMS = List.of("Sword", "Block", "Pearl");
    private final Screen parent;
    private final List<Esp> groups = List.of(VibeFabric.MODULES.players, VibeFabric.MODULES.chests, VibeFabric.MODULES.items);
    private final List<SettingRow> rows = new ArrayList<>();
    private final java.util.Set<String> collapsed = new java.util.HashSet<>();
    private EspEditorRows panel;
    private String reveal;
    private Gradient dragGradient;
    private int dragStop;
    private double stopStart;
    private final boolean[] occluded = new boolean[3];
    private int tab, chest, item, scroll, scrollLimit, distance = 14;
    private float scale, yaw, chestYaw = 34, itemYaw = 24;
    private int left, top;
    private boolean hurt, armor, rotating, distanceDrag;
    private double mouseStart;
    private float yawStart;
    private ScrollbarDrag scrollDrag;
    private Option expanded;
    private HudColorPicker picker;
    private java.util.function.DoubleConsumer slider;
    private ModelSample cachedSample;
    private EntityRenderState shaderSample;
    private int shaderMask;
    private static final Rect PLAYER_BOX = new Rect(157, 250, 83, 163);
    private java.util.Map<String, Rect> tags = java.util.Map.of();
    private Element selectedTag, draggedTag;
    private boolean resizingTag;
    private double originalScale, grabDistance;

    public EspEditorScreen(Screen parent) {
        super(Component.literal("ESP Editor"));
        this.parent = parent;
        collapsed.add("Default text");
        for (var element : currentLayout().elements) collapsed.add(element.title);
        try { java.nio.file.Files.createDirectories(VibeFabric.DIRECTORY.resolve("esp-images")); }
        catch (java.io.IOException ignored) { /* The bundled ghost remains available. */ }
    }

    @Override protected void init() {
        scale = Math.min(1, Math.min((width - 4f) / WIDTH, (height - 4f) / HEIGHT));
        left = Math.round((width - WIDTH * scale) / 2);
        top = Math.round((height - HEIGHT * scale) / 2);
        Esp active = groups.get(tab);
        for (int i = 0; i < TABS.size(); i++) {
            int index = i;
            button(TABS.get(i), 18 + i * 113, 6, 106, 17, i == tab, () -> {
                tab = index;
                selectedTag = draggedTag = null;
                scroll = 0;
                expanded = null;
                rebuildWidgets();
            });
        }
        button("Back", 869, 6, 33, 17, false, this::onClose);
        if (active.profiles != null) for (int i = 0; i < EspProfile.NAMES.size(); i++) {
            String profile = EspProfile.NAMES.get(i);
            button(profile, 560 + 103 * i, 6, 96, 17, active.profiles.edit.selected(profile), () -> {
                active.profiles.edit.set(profile);
                selectedTag = draggedTag = null;
                scroll = 0;
                expanded = null;
                save();
            });
        }
        var boxes = active.modes.choices().stream().filter(mode -> !Esp.SHADER_MODES.contains(mode)).toList();
        for (int i = 0; i < boxes.size(); i++) {
            String mode = boxes.get(i);
            int step = Math.min(88, 356 / boxes.size());
            button(mode, 18 + step * i, 46, step - 6, 23, active.modes.selected(mode), () -> {
                active.modes.toggle(mode);
                selectedTag = draggedTag = null;
                scroll = 0;
                save();
            });
        }
        for (int i = 0; i < Esp.SHADER_MODES.size(); i++) {
            String mode = Esp.SHADER_MODES.get(i);
            button(mode.substring("Shader".length()), 384 + i * 105, 46, 99, 23, active.modes.selected(mode),
                    () -> { active.modes.toggle(mode); save(); });
        }
        button(active.module.active() ? "ESP on" : "ESP off", 812, 46, 90, 23, active.module.active(),
                () -> { active.module.enabled().adjust(1); save(); });
        if (tab == 0) {
            if (canEditTags()) {
                int i = 0;
                for (Element e : currentLayout().elements) {
                    button(e.title, 28 + i % 3 * 111, 117 + i / 3 * 27, 105, 23, e.enabled.isEnabled(), () -> {
                        active.profiles.control(e.enabled).adjust(1);
                        if (e.enabled.isEnabled()) selectTag(e);
                        else if (selectedTag == e) selectedTag = null;
                        expanded = null;
                        save();
                    });
                    i++;
                }
            }
            visibility(28, 504);
            button(hurt ? "Hurt" : "Healthy", 139, 504, 105, 23, hurt, () -> { hurt = !hurt; rebuildWidgets(); });
            button("Armor", 250, 504, 105, 23, armor, () -> { armor = !armor; rebuildWidgets(); });
        } else {
            List<String> samples = tab == 1 ? CHEST_TYPES : SAMPLE_ITEMS;
            int sampleWidth = (333 - (samples.size() - 1) * 6) / samples.size();
            for (int i = 0; i < samples.size(); i++) {
                int index = i;
                button(samples.get(i), 28 + i * (sampleWidth + 6), 117, sampleWidth, 23, i == (tab == 1 ? chest : item), () -> {
                    if (tab == 1) chest = index;
                    else item = index;
                    rebuildWidgets();
                });
            }
            if (active.hasShader() || active.modes.selected("2D") || active.modes.selected("3D"))
                visibility(tab == 1 ? 250 : 28, tab == 1 ? 450 : 504);
        }
        addSettings(active);
    }

    private void visibility(int x, int y) {
        button(occluded[tab] ? (tab == 0 ? "Occluded" : "Behind wall") : "Visible", x, y, 105, 23, occluded[tab],
                () -> { occluded[tab] = !occluded[tab]; rebuildWidgets(); });
    }

    private void selectTag(Element tag) {
        selectedTag = tag;
        collapsed.remove("2D / Layout");
        collapsed.remove(tag.title);
        reveal = tag.title;
        expanded = null;
    }

    private void addSettings(Esp active) {
        rows.clear();
        panel = new EspEditorRows(active, collapsed);
        if (expanded != null && panel.rows().stream().noneMatch(r -> r.option() == expanded)) expanded = null;
        int contentHeight = 0;
        for (var row : panel.rows()) {
            if (row.header() && row.title().equals(reveal)) scroll = contentHeight;
            contentHeight += row.height();
            if (expanded != null && row.option() == expanded) contentHeight += expanded.choices().size() * 23;
        }
        reveal = null;
        scrollLimit = Math.max(0, contentHeight - (LIST_BOTTOM - LIST_TOP));
        scroll = Math.clamp(scroll, 0, scrollLimit);
        int y = LIST_TOP - scroll;
        for (var row : panel.rows()) {
            Option option = row.option();
            if (y + row.height() > LIST_TOP && y < LIST_BOTTOM) {
                rows.add(new SettingRow(row, y));
                if (option != null && y + 5 >= LIST_TOP && y + 24 <= LIST_BOTTOM) {
                    if (option.hasOpacity()) {
                        button(option.label(), FIELD, y + 5, FIELD_WIDTH, 18, false, () -> openColor(option), option);
                    } else if (option.editableText()) {
                        int rowY = y;
                        var edit = new net.minecraft.client.gui.components.EditBox(font, sx(FIELD + 8), sy(y + 6),
                                sx(FIELD + FIELD_WIDTH - 8) - sx(FIELD + 8), Math.max(10, sy(y + 24) - sy(y + 5)), Component.literal(row.title())) {
                            @Override public void extractWidgetRenderState(GuiGraphicsExtractor graphics) {
                                graphics.fill(sx(FIELD), sy(rowY + 5), sx(FIELD + FIELD_WIDTH), sy(rowY + 24), 0xff202025);
                                if (isFocused()) {
                                    super.extractWidgetRenderState(graphics);
                                    return;
                                }
                                String caption = getValue().isBlank() ? "Vibe ghost" : getValue();
                                graphics.pose().pushMatrix().translate(left, top).scale(scale);
                                try {
                                    graphics.enableScissor(FIELD, rowY + 5, FIELD + FIELD_WIDTH, rowY + 24);
                                    EspEditorScreen.this.text(graphics, caption, FIELD + 8, rowY + 10, TEXT);
                                    graphics.disableScissor();
                                } finally { graphics.pose().popMatrix(); }
                            }
                        };
                        edit.setMaxLength(option.maxLength());
                        edit.setBordered(false);
                        edit.setValue(option.value());
                        edit.setResponder(option::set);
                        addRenderableWidget(edit);
                    } else if (!option.numeric()) {
                        boolean toggle = option.choices().equals(List.of("Off", "On"));
                        String title = toggle ? (option.on() ? "Enabled" : "Disabled") : option.display() + "  >";
                        button(title, FIELD, y + 5, FIELD_WIDTH, 19, toggle ? option.on() : expanded == option, () -> {
                            if (toggle) { option.adjust(1); save(); }
                            else { expanded = expanded == option ? null : option; rebuildWidgets(); }
                        });
                    }
                }
            }
            y += row.height();
            if (option != null && option == expanded) for (String value : option.choices()) {
                if (y >= LIST_TOP && y + 22 <= LIST_BOTTOM) button(value, FIELD, y, FIELD_WIDTH, 21, option.selected(value),
                        () -> { option.set(value); expanded = null; save(); });
                y += 23;
            }
        }
    }

    private void openColor(Option option) {
        picker = new HudColorPicker(option, 640, 165, 235);
    }
    private void save() {
        VibeFabric.saveSettings();
        rebuildWidgets();
    }

    @Override public void extractBackground(GuiGraphicsExtractor graphics) {
        graphics.fill(0, 0, width, height, 0xd90a0a0d);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        g.pose().pushMatrix().translate(left, top).scale(scale);
        try {
            SkeetToolPaint.window(g, font, 0, 6, WIDTH, HEIGHT, "", "");
            text(g, "Overlays", 18, 34, MUTED);
            text(g, "Shader ESP", 384, 34, MUTED);
            String preview = tab == 0 ? groups.getFirst().profiles.edit.value() : TABS.get(tab);
            SkeetToolPaint.panel(g, font, 18, 83, 350, 453, null);
            text(g, "Live preview / " + preview, 25, 88, MUTED);
            if (tab == 0 && groups.getFirst().profiles.inherits(preview)) {
                text(g, "Using Players appearance", 32, 125, TEXT);
                text(g, "Disable 'Use player defaults' to customize.", 32, 145, MUTED);
            }
            SkeetToolPaint.panel(g, font, 384, 83, 518, 453, null);
            drawSettings(g);
        } finally { g.pose().popMatrix(); }
        drawPreview(g);
        super.extractRenderState(g);
        if (picker != null) {
            g.nextStratum();
            g.pose().pushMatrix().translate(left, top).scale(scale);
            try { picker.draw(g, true); } finally { g.pose().popMatrix(); }
        }
    }

    private void drawPreview(GuiGraphicsExtractor g) {
        Esp active = groups.get(tab);
        int centerX = sx(193), centerY = sy(tab == 0 ? 333 : 312);
        int w = Math.round(180 * scale), h = Math.round((tab == 0 ? 187 : 174) * scale);
        int x0 = centerX - w / 2, y0 = centerY - h / 2;
        int x1 = x0 + w, y1 = y0 + h;
        boolean inRange = tab != 1 || distance <= active.chest.distance.number() && active.chest.enabled(chest);
        shaderSample = null;
        shaderMask = inRange ? ShaderEsp.appearance(active, occluded[tab], tab == 0 ? active.profiles.edit.value() : "Players", tab == 1 ? distance : 0) : 0;
        if (tab == 0) {
            var state = new AvatarRenderState();
            state.entityType = EntityTypes.PLAYER;
            state.skin = minecraft.player != null ? minecraft.player.getSkin() : DefaultPlayerSkin.getDefaultSkin();
            state.boundingBoxHeight = 1.8f;
            state.boundingBoxWidth = .6f;
            state.eyeHeight = 1.62f;
            state.scale = state.ageScale = 1;
            state.bodyRot = 180 + yaw;
            state.showHat = state.showJacket = state.showLeftSleeve = state.showRightSleeve = true;
            state.showLeftPants = state.showRightPants = true;
            state.hasRedOverlay = hurt;
            state.lightCoords = LightCoordsUtil.pack(15, 15);
            if (armor && minecraft.level != null && (!active.modes.selected("Chams")
                    || active.effects.chams(active.profiles.edit.value(), occluded[tab]).getArmor().isEnabled())) {
                state.headEquipment = new ItemStack(Items.DIAMOND_HELMET);
                state.chestEquipment = new ItemStack(Items.DIAMOND_CHESTPLATE);
                state.legsEquipment = new ItemStack(Items.DIAMOND_LEGGINGS);
                state.feetEquipment = new ItemStack(Items.DIAMOND_BOOTS);
            }
            shaderSample = state;
            g.entity(state, 83 * scale, new Vector3f(0, .9f, 0), new Quaternionf().rotateZ((float)Math.PI),
                    null, x0, y0, x1, y1);
        } else if (minecraft.level != null) {
            var sample = sample();
            shaderSample = sample;
            var rotation = new Quaternionf().rotateZ((float)Math.PI).rotateX(.24f)
                    .rotateY((float)Math.toRadians(tab == 1 ? chestYaw : itemYaw));
            float center = (float)(sample.item.getModelBoundingBox().getYsize() * .5 + .1625);
            g.entity(sample, 160 * scale, new Vector3f(0, center, 0), rotation, null, x0, y0, x1, y1);
        } else {
            drawMenuSample(g, centerX, centerY);
        }
        g.nextStratum();
        g.pose().pushMatrix().translate(left, top).scale(scale);
        try {
            if (occluded[tab]) g.fill(70, 234, 322, 421, 0xa227292d);
            EspGradient gradient = tab == 1 && active.chest.global.on()
                    ? new EspGradient(active.chest.gradient, System.nanoTime() / 1e9) : null;
            var appearance = tab == 1 ? active.chest.resolve(chest, distance, gradient == null ? 0 : gradient.sample(193, 312, WIDTH, HEIGHT))
                    : tab == 2 ? active.item.resolve(ItemStack.EMPTY) : active.profiles.resolve(active.profiles.edit.value(), 0xff55aaff);
            if (inRange && (!occluded[tab] || appearance.throughWalls())) {
                int x = tab == 0 ? 155 : 130, y = tab == 0 ? 249 : 254, bw = tab == 0 ? 78 : 126, bh = tab == 0 ? 165 : 116;
                if (active.modes.selected("3D")) previewWireframe(g, appearance, x, y, bw, bh);
                if (tab == 1 && active.modes.selected("2D"))
                    EspLabels.chest(g, active.chest, chest, distance, x, y, bw, bh, gradient);
            }
            tags = java.util.Map.of();
            if (tab == 0 && active.modes.selected("Skeletal")) {
                String kind = active.profiles.edit.value();
                var style = active.effects.skeletal(kind);
                if (!occluded[tab] || style.getThroughWalls().isEnabled()) {
                    int color = dev.vibe.fabric.render.SkeletalRenderer.color(style, active.profiles.override(kind), 0, 0xff55aaff, hurt);
                    var joints = dev.vibe.fabric.render.SkeletalRenderer.preview((AvatarRenderState)shaderSample);
                    for (int layer = style.getDepthBackplate().isEnabled() ? 1 : 0; layer >= 0; layer--) {
                        float line = (style.getLineWidth().getFloat() + 2 * layer)
                                / (scale * (float)minecraft.getWindow().getGuiScale());
                        int ink = layer == 0 ? color : 0xb8000000;
                        dev.vibe.fabric.render.SkeletalRenderer.segments((a, b) ->
                                HudPrimitives.line(g, 193 - (float)joints[a].x * 83, 333 + (.9f - (float)joints[a].y) * 83,
                                        193 - (float)joints[b].x * 83, 333 + (.9f - (float)joints[b].y) * 83, line, ink));
                        for (var joint : joints) {
                            float x = 193 - (float)joint.x * 83, y = 333 + (.9f - (float)joint.y) * 83;
                            LegacyMenuPaint.espBox(g, x - line / 2, y - line / 2, line, line, line / 2, 0, 0, ink);
                        }
                    }
                }
            }
            if (tab == 0 && active.modes.selected("Image")) {
                var image = active.profiles.image(active.profiles.edit.value());
                if (!occluded[tab] || image.throughWalls.on()) {
                    g.enableScissor(18, 207, 368, 472);
                    try {
                        EspImage.draw(g, image, PLAYER_BOX.x + PLAYER_BOX.w / 2, PLAYER_BOX.y + 13,
                                (float)Math.min(64, 51 / (image.size.decimal() + image.offset.decimal())));
                    } finally { g.disableScissor(); }
                }
            }
            if (tab == 0 && active.modes.selected("2D")) {
                g.enableScissor(18, 207, 368, 472);
                try {
                    tags = EspLabels.draw(g, active.profiles, null, PLAYER_BOX, 12, hurt);
                    Rect rect = canEditTags() ? tagRect(selectedTag) : null;
                    if (rect != null) {
                        g.outline(Math.round(rect.x) - 2, Math.round(rect.y) - 2,
                                Math.round(rect.w) + 4, Math.round(rect.h) + 4, SkeetToolPaint.accent(0));
                        int right = Math.round(rect.right()), bottom = Math.round(rect.bottom());
                        g.fill(right - 2, bottom - 2, right + 4, bottom + 4, TEXT);
                    }
                } finally { g.disableScissor(); }
                if (canEditTags()) text(g, selectedTag == null ? "Select an element to see its resize handle"
                        : selectedTag.title + "  " + String.format(java.util.Locale.ROOT, "%.2fx", selectedTag.scale.getDouble()), 32, 478, TEXT);
            }
            if (tab == 1) {
                if (!active.chest.enabled(chest)) text(g, "This chest type is disabled", 32, 458, MUTED);
                else if (!inRange) text(g, "Outside max distance", 32, 458, MUTED);
                text(g, "Preview distance", 32, 485, TEXT);
                String label = distance + " / " + active.chest.distance.number() + " blocks";
                text(g, label, 352 - font.width(label), 485, MUTED);
                track(g, 32, 352, 508, distance / 256.0);
                int limit = 32 + Math.round(320 * active.chest.distance.number() / 256f);
                g.fill(limit, 505, limit + 1, 512, MUTED);
            }
        } finally { g.pose().popMatrix(); }
    }

    public int previewShader(EntityRenderState entity) { return shaderSample == entity ? shaderMask : 0; }

    private void drawMenuSample(GuiGraphicsExtractor g, int x, int y) {
        int size = Math.round(100 * scale);
        if (tab == 1) {
            if (chest == dev.vibe.fabric.module.ChestAppearance.SHULKER) {
                var id = Identifier.withDefaultNamespace("textures/entity/shulker/shulker_purple.png");
                g.blit(GuiPipeline.TEXTURED, id, x - size / 2, y - size / 2, 16, 0, size, size, 16, 16, 64, 64);
                return;
            }
            String texture = List.of("normal", "trapped", "ender").get(chest);
            var id = Identifier.withDefaultNamespace("textures/entity/chest/" + texture + ".png");
            int lid = size * 5 / 14, lower = size * 10 / 14;
            g.blit(GuiPipeline.TEXTURED, id, x - size / 2, y - (lid + lower) / 2, 14, 14, size, lid, 14, 5, 64, 64);
            g.blit(GuiPipeline.TEXTURED, id, x - size / 2, y - (lid + lower) / 2 + lid, 14, 33, size, lower, 14, 10, 64, 64);
            return;
        }
        String texture = List.of("item/diamond_sword", "block/stone", "item/ender_pearl").get(item);
        var id = Identifier.withDefaultNamespace("textures/" + texture + ".png");
        g.blit(GuiPipeline.TEXTURED, id, x - size / 2, y - size / 2, 0, 0, size, size, 16, 16, 16, 16);
    }

    private ItemEntityRenderState sample() {
        int index = tab == 1 ? chest : item;
        if (cachedSample != null && cachedSample.tab == tab && cachedSample.index == index) return cachedSample.state;
        var type = tab == 1 ? List.of(Items.CHEST, Items.TRAPPED_CHEST, Items.ENDER_CHEST, Items.DYED_SHULKER_BOX.purple()).get(index)
                : List.of(Items.DIAMOND_SWORD, Items.STONE, Items.ENDER_PEARL).get(index);
        var state = new ItemEntityRenderState();
        state.entityType = EntityTypes.ITEM;
        state.lightCoords = LightCoordsUtil.pack(15, 15);
        state.boundingBoxHeight = state.boundingBoxWidth = .5f;
        state.count = 1;
        var stack = new ItemStack(type);
        minecraft.getItemModelResolver().updateForTopItem(state.item, stack, ItemDisplayContext.FIXED, minecraft.level, null, 0);
        cachedSample = new ModelSample(tab, index, state);
        return state;
    }

    private void previewWireframe(GuiGraphicsExtractor g, Appearance appearance, int x, int y, int w, int h) {
        double yaw = Math.toRadians(currentYaw()), pitch = tab == 0 ? .12 : .24;
        float[] px = new float[8], py = new float[8];
        float radius = w * (tab == 0 ? .39f : .45f);
        for (int i = 0; i < 8; i++) {
            double dx = (i & 1) == 0 ? -radius : radius, dz = (i & 2) == 0 ? -radius : radius;
            double depth = dz * Math.cos(yaw) - dx * Math.sin(yaw);
            px[i] = x + w * .5f + (float)(dx * Math.cos(yaw) + dz * Math.sin(yaw));
            py[i] = y + ((i & 4) == 0 ? 0 : h) + (float)(depth * Math.sin(pitch));
        }
        // Fill each vertical face using its projected edge, then draw all twelve edges.
        for (int i = 0; i < 8; i++) for (int bit = 1; bit <= 4; bit <<= 1) {
            if ((i & bit) != 0) continue;
            int j = i | bit;
            if (j < 4 && appearance.fill() >>> 24 != 0) {
                for (int col = (int)Math.ceil(Math.min(px[i], px[j])); col < Math.max(px[i], px[j]); col++) {
                    int top = Math.round(py[i] + (col - px[i]) / (px[j] - px[i]) * (py[j] - py[i]));
                    g.fill(col, top, col + 1, top + h, appearance.fill());
                }
            }
        }
        if (appearance.outline() >>> 24 == 0) return;
        for (int i = 0; i < 8; i++) for (int bit = 1; bit <= 4; bit <<= 1) {
            if ((i & bit) == 0) HudPrimitives.line(g, px[i], py[i], px[i | bit], py[i | bit],
                    appearance.width(), appearance.outline());
        }
    }

    private void drawSettings(GuiGraphicsExtractor g) {
        g.enableScissor(384, LIST_TOP, 902, LIST_BOTTOM);
        try {
            for (var row : rows) {
                var content = row.content;
                Option option = content.option();
                int y = row.y;
                if (content.header()) {
                    g.fill(389, y + 3, 891, y + 28, content.level() == 0 ? 0xff202023 : 0xff171719);
                    text(g, (collapsed.contains(content.title()) ? "+  " : "-  ") + content.title(), 398, y + 11, TEXT);
                } else if (content.gradient() != null) {
                    drawGradient(g, content.gradient(), y);
                } else {
                    text(g, content.title(), 400, y + 9, TEXT);
                    if (option.numeric()) {
                        double ratio = (option.decimal() - option.minimum()) / (option.maximum() - option.minimum());
                        g.fill(FIELD, y + 21, FIELD + FIELD_WIDTH, y + 23, 0xff292a31);
                        g.fill(FIELD, y + 21, FIELD + (int)Math.round(FIELD_WIDTH * ratio), y + 23, SkeetToolPaint.accent(0));
                        text(g, String.format(java.util.Locale.ROOT, "%.2f", option.decimal()), FIELD + 8, y + 8, TEXT);
                    }
                }
            }
        } finally { g.disableScissor(); }
        if (scrollLimit > 0) {
            int h = LIST_BOTTOM - LIST_TOP, thumb = ScrollbarDrag.thumb(h, scrollLimit, 25);
            int y = LIST_TOP + (h - thumb) * scroll / scrollLimit;
            g.fill(897, y, 900, y + thumb, SkeetToolPaint.accent(.2f));
        }
    }

    private void drawGradient(GuiGraphicsExtractor g, Gradient gradient, int y) {
        var colors = new EspGradient(gradient, 0);
        for (int i = 0; i < STRIP_WIDTH; i++)
            g.fill(STRIP + i, y + 9, STRIP + i + 1, y + 25, colors.at(i / (float)(STRIP_WIDTH - 1)));
        for (int i = 0; i < gradient.count.getInt(); i++) {
            int x = STRIP + Math.round(gradient.positions.get(i).getFloat() * STRIP_WIDTH);
            g.fill(x - 5, y + 29, x + 5, y + 42, dragGradient == gradient && dragStop == i ? TEXT : 0xff292a31);
            g.fill(x - 3, y + 31, x + 3, y + 40, gradient.colors.get(i).getArgb());
        }
        text(g, "Click a stop to edit color. Drag to position.", STRIP, y + 51, MUTED);
        text(g, gradient.count.getInt() + " color stops", STRIP, y + 74, TEXT);
        for (int i = 0; i < 2; i++) {
            int x = STRIP + STRIP_WIDTH - 60 + i * 32;
            g.fill(x, y + 66, x + 25, y + 86, 0xff202025);
            text(g, i == 0 ? "-" : "+", x + 9, y + 72, TEXT);
        }
    }

    private void gradientClick(Gradient gradient, double x, double y, boolean rightClick) {
        int n = gradient.count.getInt();
        if (y >= 66 && y <= 86) {
            double fromEnd = STRIP + STRIP_WIDTH - x;
            if (fromEnd >= 3 && fromEnd <= 28 && n < gradient.positions.size()) {
                var positions = new EspGradient(gradient, 0).positions;
                float largest = -1, position = .5f;
                for (int j = 1; j < positions.length; j++) {
                    float gap = positions[j] - positions[j - 1];
                    if (gap > largest) {
                        largest = gap;
                        position = (positions[j] + positions[j - 1]) / 2;
                    }
                }
                panel.control(gradient.positions.get(n)).set(Float.toString(position));
                panel.control(gradient.count).adjust(1);
            } else if (fromEnd >= 35 && fromEnd <= 60 && n > 2) panel.control(gradient.count).adjust(-1);
            save();
        } else if (y >= 7 && y <= 44 && x >= STRIP - 5 && x <= STRIP + STRIP_WIDTH + 5) {
            double nearest = Double.MAX_VALUE;
            for (int i = 0; i < n; i++) {
                double d = Math.abs(x - STRIP - gradient.positions.get(i).getDouble() * STRIP_WIDTH);
                if (d < nearest) { nearest = d; dragStop = i; }
            }
            if (rightClick) openColor(panel.control(gradient.colors.get(dragStop)));
            else { dragGradient = gradient; stopStart = x; }
        }
    }
    private static void track(GuiGraphicsExtractor g, int x, int end, int y, double value) {
        int knob = x + (int)Math.round((end - x) * Math.clamp(value, 0, 1));
        g.fill(x, y - 1, end, y + 1, 0xff292a31);
        if (knob > x) g.fill(x, y - 1, knob, y + 1, SkeetToolPaint.accent(0));
        g.fill(knob - 2, y - 4, knob + 2, y + 4, TEXT);
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (picker != null || dragGradient != null) return true;
        if (canEditTags() && vertical != 0 && inside(x, y, 18, 207, 350, 265)) {
            for (Element tag : currentLayout().elements.reversed()) {
                var rect = tagRect(tag);
                if (rect == null || !rect.contains((float)localX(x), (float)localY(y))) continue;
                groups.getFirst().profiles.control(tag.scale).adjust(vertical > 0 ? 1 : -1);
                selectTag(tag);
                save();
                return true;
            }
        }
        if (!inside(x, y, 384, 83, 518, 453)) return super.mouseScrolled(x, y, horizontal, vertical);
        scroll = Math.clamp(scroll - (int)Math.signum(vertical) * 54, 0, scrollLimit);
        rebuildWidgets();
        return true;
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (picker != null && !event.buttonInfo().isLeftMouse()) return true;
        if (inside(event.x(), event.y(), 384, LIST_TOP, 508, LIST_BOTTOM - LIST_TOP) && picker == null) {
            for (var row : rows) {
                var content = row.content;
                double y = localY(event.y()) - row.y;
                if (y < 0 || y >= content.height()) continue;
                if (content.gradient() != null) {
                    gradientClick(content.gradient(), localX(event.x()), y, event.buttonInfo().isRightMouse());
                    return true;
                }
                if (!event.buttonInfo().isLeftMouse()) break;
                if (content.header()) {
                    if (!collapsed.remove(content.title())) collapsed.add(content.title());
                    expanded = null;
                    rebuildWidgets();
                    return true;
                }
                if (content.option().numeric() && inside(event.x(), event.y(), FIELD, row.y, FIELD_WIDTH, content.height())) {
                    double progress = (localX(event.x()) - FIELD) / FIELD_WIDTH;
                    slider = content.option().beginSlide(progress);
                    slider.accept(progress);
                    return true;
                }
                break;
            }
        }
        if (event.buttonInfo().isLeftMouse()) {
            double x = event.x(), y = event.y();
            if (picker != null) {
                if (!picker.click(localX(x), localY(y))) { picker = null; save(); }
                return true;
            }
            if (scrollLimit > 0 && inside(x, y, 892, LIST_TOP, 10, LIST_BOTTOM - LIST_TOP)) {
                int pointer = (int)localY(y);
                scrollDrag = new ScrollbarDrag(LIST_TOP, LIST_BOTTOM, scroll, scrollLimit, 25, pointer);
                scroll = scrollDrag.at(pointer);
                rebuildWidgets();
                return true;
            }
            if (tab == 1 && inside(x, y, 28, 499, 328, 18)) {
                distanceDrag = true;
                setDistance(x);
                return true;
            }
            if (inside(x, y, 19, tab == 0 ? 207 : 144, 348, 266)) {
                if (canEditTags() && beginTagDrag((float)localX(x), (float)localY(y))) return true;
                rotating = true;
                mouseStart = localX(x);
                yawStart = currentYaw();
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (dragGradient != null) {
            double x = localX(event.x());
            if (Math.abs(x - stopStart) > 2)
                panel.control(dragGradient.positions.get(dragStop)).set(Double.toString((x - STRIP) / STRIP_WIDTH));
            return true;
        }
        if (draggedTag != null) {
            dragTag((float)localX(event.x()), (float)localY(event.y()));
            return true;
        }
        if (picker != null) { picker.drag(localX(event.x()), localY(event.y())); return true; }
        if (scrollDrag != null) {
            scroll = scrollDrag.at((int)localY(event.y()));
            rebuildWidgets();
            return true;
        }
        if (distanceDrag) { setDistance(event.x()); return true; }
        if (slider != null) { slider.accept((localX(event.x()) - FIELD) / FIELD_WIDTH); return true; }
        if (rotating) {
            float angle = (yawStart + (float)(localX(event.x()) - mouseStart)) % 360;
            switch (tab) { case 0 -> yaw = angle; case 1 -> chestYaw = angle; default -> itemYaw = angle; }
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override public boolean mouseReleased(MouseButtonEvent event) {
        if (dragGradient != null) {
            if (Math.abs(localX(event.x()) - stopStart) <= 2) openColor(panel.control(dragGradient.colors.get(dragStop)));
            else VibeFabric.saveSettings();
            dragGradient = null;
            return true;
        }
        if (draggedTag != null) {
            draggedTag = null;
            save();
            return true;
        }
        if (picker != null) { picker.release(); VibeFabric.saveSettings(); return true; }
        if (slider != null) {
            slider = null;
            save();
            return true;
        }
        if (rotating || distanceDrag || scrollDrag != null) {
            rotating = distanceDrag = false;
            scrollDrag = null;
            return true;
        }
        return super.mouseReleased(event);
    }

    private boolean canEditTags() {
        var player = groups.getFirst();
        return tab == 0 && player.modes.selected("2D") && !player.profiles.inherits(player.profiles.edit.value());
    }

    private Esp2DSettings currentLayout() {
        var profiles = groups.getFirst().profiles;
        return profiles.layout(profiles.edit.value());
    }

    private Rect tagRect(Element e) {
        if (e == null || !e.enabled.isEnabled()) return null;
        return e == currentLayout().box ? PLAYER_BOX : tags.get(e.title);
    }

    private boolean beginTagDrag(float x, float y) {
        Rect rect = tagRect(selectedTag);
        resizingTag = rect != null && Math.abs(x - rect.right()) <= 5 && Math.abs(y - rect.bottom()) <= 5;
        if (resizingTag) {
            draggedTag = selectedTag;
            originalScale = selectedTag.scale.getDouble();
            grabDistance = Math.max(8, Math.hypot(x - rect.x, y - rect.y));
            return true;
        }
        selectedTag = null;
        for (var e : currentLayout().elements.reversed()) {
            rect = tagRect(e);
            if (rect == null || !rect.expand(2).contains(x, y)) continue;
            if (e == currentLayout().box) {
                if (Math.min(Math.min(x - rect.x, rect.right() - x), Math.min(y - rect.y, rect.bottom() - y)) > 4) return false;
                selectedTag = e;
            } else draggedTag = e;
            selectTag(e);
            rebuildWidgets();
            return true;
        }
        return false;
    }

    private void dragTag(float x, float y) {
        var profiles = groups.getFirst().profiles;
        var e = draggedTag;
        Rect r = tagRect(e);
        if (r == null) return;
        if (resizingTag) {
            profiles.control(e.scale).set(Double.toString(originalScale * Math.max(8, Math.hypot(x - r.x, y - r.y)) / grabDistance));
            return;
        }
        if (x < 18 || x > 368 || y < 207 || y > 472) return;
        String side = EspLayout.snap(PLAYER_BOX, x, y, e.kind == Esp2DSettings.Kind.BAR || e.kind == Esp2DSettings.Kind.ARMOR);
        profiles.control(e.position).set(side);
        float offset = e.vertical() ? y - PLAYER_BOX.y - r.h / 2 : x - PLAYER_BOX.x - PLAYER_BOX.w / 2;
        if (side.endsWith("Down")) offset = y - PLAYER_BOX.bottom() + r.h / 2;
        profiles.control(e.offset).set(Float.toString(e.kind == Esp2DSettings.Kind.BAR ? 0 : offset * 180 / PLAYER_BOX.h));
        var stack = new ArrayList<Element>();
        for (var other : currentLayout().elements) {
            if (other != e && other.enabled.isEnabled() && other.position.is(side) && other.kind != Esp2DSettings.Kind.BOX) stack.add(other);
        }
        stack.sort(java.util.Comparator.comparingDouble(other -> other.order.getDouble()));
        int index = 0;
        for (var other : stack) {
            var pos = tags.get(other.title);
            if (pos != null && outward(side, x, y) > outward(side, pos.x + pos.w / 2, pos.y + pos.h / 2)) index++;
        }
        stack.add(index, e);
        for (int i = 0; i < stack.size(); i++) profiles.control(stack.get(i).order).set(Integer.toString(i));
    }

    private static float outward(String side, float x, float y) {
        if (side.endsWith("Up")) return y - PLAYER_BOX.y;
        if (side.endsWith("Down")) return PLAYER_BOX.bottom() - y;
        return switch (side) {
            case "Left" -> PLAYER_BOX.x - x;
            case "Right" -> x - PLAYER_BOX.right();
            case "Top" -> PLAYER_BOX.y - y;
            default -> y - PLAYER_BOX.bottom();
        };
    }

    private void setDistance(double x) { distance = (int)Math.round(Math.clamp((localX(x) - 32) / 320, 0, 1) * 256); }
    private float currentYaw() { return tab == 0 ? yaw : tab == 1 ? chestYaw : itemYaw; }
    private int sx(int x) { return left + Math.round(x * scale); }
    private int sy(int y) { return top + Math.round(y * scale); }
    private double localX(double x) { return (x - left) / scale; }
    private double localY(double y) { return (y - top) / scale; }
    private boolean inside(double x, double y, int a, int b, int w, int h) {
        return x >= sx(a) && x < sx(a + w) && y >= sy(b) && y < sy(b + h);
    }

    private void text(GuiGraphicsExtractor graphics, String text, int x, int y, int color) {
        drawText(graphics, text, x, y, 0, 0, color);
    }

    // Keep the 1.8.9 bitmap lettering on physical pixels even when the editor has to shrink.
    private void drawText(GuiGraphicsExtractor g, String value, int x, int y, int w, int h, int color) {
        String label = dev.vibe.language.LanguageManager.translate(value);
        float physical = (float)minecraft.getWindow().getGuiScale() * scale;
        int step = Math.max(1, Math.round(physical));
        if (w > 0) {
            int space = Math.max(1, (int)((w - 4) * physical / step));
            if (font.width(label) > space) label = font.plainSubstrByWidth(label, space);
            x += Math.round((w - font.width(label) * step / physical) / 2);
            y += Math.round((h - 8 * step / physical) / 2);
        }
        float px = Math.round(x * physical) / physical, py = Math.round(y * physical) / physical;
        g.pose().pushMatrix().translate(px, py).scale(step / physical);
        g.text(font, label, 0, 0, color, false);
        g.pose().popMatrix();
    }

    private void button(String text, int x, int y, int w, int h, boolean selected, Runnable press) {
        button(text, x, y, w, h, selected, press, null);
    }

    private void button(String text, int x, int y, int w, int h, boolean selected, Runnable press, Option swatch) {
        addRenderableWidget(new AbstractButton(sx(x), sy(y), sx(x + w) - sx(x), sy(y + h) - sy(y), Component.literal(text)) {
            @Override public void onPress(InputWithModifiers input) { press.run(); }
            @Override protected void updateWidgetNarration(NarrationElementOutput output) { defaultButtonNarrationText(output); }
            @Override protected void extractContents(GuiGraphicsExtractor g) {
                g.pose().pushMatrix().translate(left, top).scale(scale);
                try {
                    int fill = selected ? 0xff253330 : isHovered() ? 0xff2a2a31 : 0xff202025;
                    g.fill(x, y, x + w, y + h, fill);
                    SkeetToolPaint.border(g, x, y, w, h, selected ? 0xff4f7067 : 0xff35363c);
                    if (selected) g.fill(x + 3, y + 4, x + 5, y + h - 4, 0xff83cbb4);
                    if (swatch == null) drawText(g, text, x, y, w, h, selected ? 0xfff2f7f5 : TEXT);
                    else {
                        g.fill(x, y, x + w, y + h, 0xff9aa4ac);
                        for (int j = 0; j < h; j += 4) for (int i = j % 8; i < w; i += 8)
                            g.fill(x + i, y + j, x + Math.min(w, i + 4), y + Math.min(h, j + 4), 0xff46515d);
                        g.fill(x, y, x + w, y + h, swatch.argb());
                    }
                } finally { g.pose().popMatrix(); }
            }
        });
    }

    @Override public void onClose() {
        VibeFabric.saveSettings();
        if (picker != null) { picker = null; return; }
        minecraft.gui.setScreen(parent);
    }
    @Override public boolean isPauseScreen() { return false; }

    private record SettingRow(EspEditorRows.Row content, int y) { }
    private record ModelSample(int tab, int index, ItemEntityRenderState state) { }
}
