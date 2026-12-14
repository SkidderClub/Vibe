package dev.vibe.cosmetic;

import dev.vibe.fabric.screen.ToolScreen;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.entity.EntityTypes;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class OutfitScreen extends ToolScreen {
    private final CosmeticPresetManager presets;
    private final CosmeticaCatalogService catalog;
    private final OutfitRenderer renderer;
    private List<CosmeticaAccessory> results;
    private String query = "";
    private EditBox search;
    private int page, capacity, right;
    private boolean equipped, back;
    private CosmeticaAccessory editing;

    public OutfitScreen(Screen parent, CosmeticPresetManager presets, CosmeticaCatalogService catalog, OutfitRenderer renderer) {
        super(parent, "Cosmetics Editor");
        this.presets = presets;
        this.catalog = catalog;
        this.renderer = renderer;
    }

    private void update() { presets.save(); rebuildWidgets(); }

    @Override protected void build() {
        var preset = presets.getSelected();
        right = x + w - 136;
        int left = x + 12, size = right - left - 6;
        var name = input(left, y + 34, size - 76, "Preset", preset.getName(), 24);
        name.setResponder(value -> { preset.setName(value); presets.save(); });
        action(left + size - 75, y + 31, 31, "New", false, () -> {
            presets.create("Preset"); editing = null; rebuildWidgets();
        });
        action(left + size - 42, y + 31, 42, "Delete", false, () -> {
            minecraft.gui.setScreen(new net.minecraft.client.gui.screens.ConfirmScreen(ok -> {
                if (ok) { presets.delete(preset.getId()); editing = null; }
                minecraft.gui.setScreen(this);
            }, net.minecraft.network.chat.Component.literal("Delete preset?"),
                    net.minecraft.network.chat.Component.literal(preset.getName())));
        });
        action(right, y + 31, 60, "Next", false, () -> {
            var list = presets.getPresets();
            presets.select(list.get((list.indexOf(preset) + 1) % list.size()).getId());
            editing = null; rebuildWidgets();
        });
        action(right + 63, y + 31, 61, "Rotate", back, () -> { back = !back; rebuildWidgets(); });
        var skin = input(right, y + h - 47, 124, "Skin username", preset.getSkinName(), 16);
        skin.setResponder(value -> { preset.setSkinName(value); presets.save(); });
        action(right, y + h - 26, 124, "Third person only", preset.isOnlyThirdPerson(), () -> {
            preset.setOnlyThirdPerson(!preset.isOnlyThirdPerson()); update();
        });
        if (editing != null) {
            var a = editing;
            action(left, y + 54, size, a.getName() + "   /   Back", true, () -> { editing = null; rebuildWidgets(); });
            action(left, y + 75, size / 2, "Enabled", a.isEnabled(), () -> { a.setEnabled(!a.isEnabled()); update(); });
            action(left + size / 2, y + 75, size / 2, "Mirror", a.isMirrored(), () -> { a.setMirrored(!a.isMirrored()); update(); });
            int row = y + 96;
            if (a.isAdjustableX()) { offset(row, "X", a.getOffsetX(), a::setOffsetX); row += 20; }
            if (a.isAdjustableY()) { offset(row, "Y", a.getOffsetY(), a::setOffsetY); row += 20; }
            if (a.isAdjustableZ()) { offset(row, "Z", a.getOffsetZ(), a::setOffsetZ); row += 20; }
            if (!a.isCape()) {
                var labels = List.of("Helmet", "Chest", "Legs", "Boots", "Cape", "Elytra", "Parrot");
                for (int i = 0; i < labels.size(); i++) {
                    int flag = 1 << i;
                    action(left + i % 4 * (size / 4), row + i / 4 * 19, size / 4, labels.get(i), a.hasVisibilityFlag(flag),
                            () -> { a.setVisibilityFlag(flag, !a.hasVisibilityFlag(flag)); update(); });
                }
            }
            return;
        }
        search = input(left, y + 56, size - 68, "Search", query, 48);
        search.setResponder(value -> {
            query = value; page = 0; rebuildWidgets(); setFocused(search);
        });
        action(left + size - 66, y + 53, 66, equipped ? "All items" : "Equipped", equipped,
                () -> { equipped = !equipped; page = 0; query = ""; rebuildWidgets(); });
        String term = query.strip().toLowerCase(Locale.ROOT);
        results = (equipped ? preset.getAccessories() : catalog.items()).stream()
                .filter(a -> (a.getName() + " " + a.getAttachment() + " " + a.getId()).toLowerCase(Locale.ROOT).contains(term)).toList();
        capacity = Math.max(1, (h - 105) / 21);
        int last = Math.max(0, (results.size() - 1) / capacity);
        page = Math.clamp(page, 0, last);
        action(left, y + h - 26, 34, "<", false, () -> { page--; rebuildWidgets(); });
        action(left + size - 34, y + h - 26, 34, ">", false, () -> { page++; rebuildWidgets(); });
        for (int i = 0; i < capacity && page * capacity + i < results.size(); i++) {
            var a = results.get(page * capacity + i);
            int top = y + 76 + i * 21;
            boolean worn = preset.contains(a.getId());
            action(left + 22, top, size - 46, a.getName(), worn, () -> {
                if (!worn) { preset.equip(a); update(); return; }
                editing = preset.getAccessories().stream().filter(item -> item.getId().equals(a.getId())).findFirst().orElse(null);
                rebuildWidgets();
            });
            action(left + size - 22, top, 22, worn ? "−" : "+", worn, () -> {
                if (worn) preset.remove(a.getId()); else preset.equip(a);
                update();
            });
        }
    }

    private void offset(int top, String axis, float value, java.util.function.Consumer<Float> apply) {
        action(x + 12, top, 26, "−", false, () -> { apply.accept(value - .25f); update(); });
        action(x + 40, top, 84, axis + " " + value, false, () -> { apply.accept(0f); update(); });
        action(x + 126, top, 26, "+", false, () -> { apply.accept(value + .25f); update(); });
    }

    @Override protected void decorate(GuiGraphicsExtractor g) {
        g.fill(x + 11, y + 31, right - 82, y + 50, 0x66000000);
        g.fill(right, y + h - 49, right + 124, y + h - 30, 0x66000000);
        if (editing == null) {
            g.fill(x + 11, y + 53, right - 74, y + 72, 0x66000000);
            g.text(font, (page + 1) + " / " + Math.max(1, (results.size() + capacity - 1) / capacity),
                    (x + right) / 2 - 16, y + h - 21, -1, false);
            for (int i = 0; i < capacity && page * capacity + i < results.size(); i++) {
                var texture = catalog.texture(results.get(page * capacity + i), true, -1);
                if (texture != null) g.blit(GuiPipeline.TEXTURED, texture, x + 12, y + 76 + i * 21, 0, 0, 18, 18, 18, 18);
            }
        }
        var state = new AvatarRenderState();
        state.id = OutfitRenderer.PREVIEW;
        state.entityType = EntityTypes.PLAYER;
        state.skin = renderer.appearance(presets.getSelected(), DefaultPlayerSkin.getDefaultSkin(), false);
        state.boundingBoxHeight = 1.8f;
        state.boundingBoxWidth = .6f;
        state.eyeHeight = 1.62f;
        state.scale = state.ageScale = 1;
        state.bodyRot = back ? 0 : 180;
        state.showHat = state.showJacket = state.showLeftSleeve = state.showRightSleeve = true;
        state.showLeftPants = state.showRightPants = state.showCape = true;
        state.lightCoords = LightCoordsUtil.pack(15, 15);
        g.entity(state, (h - 108) * .42f, new Vector3f(0, .9f, 0), new Quaternionf().rotateZ((float)Math.PI),
                null, right, y + 51, right + 124, y + h - 51);
    }
}
