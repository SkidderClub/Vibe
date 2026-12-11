package dev.vibe.fabric.screen;

import dev.vibe.fabric.FriendRoster.Friend;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.extension.FriendProfileProvider;
import dev.vibe.language.LanguageManager;
import java.io.IOException;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;

/** The Legacy Skeet layout for managing the roster and inspecting live equipment. */
public final class FriendScreen extends Screen {
    private static final List<EquipmentSlot> ARMOR = List.of(
            EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD);
    private final Screen parent;
    private List<Friend> friends = List.of();
    private Friend selected;
    private EditBox name, alias;
    private String status = "";
    private int scroll;
    private float scale, left, top;

    public FriendScreen(Screen parent) {
        super(Component.literal("Friend editor"));
        this.parent = parent;
    }

    @Override protected void init() {
        scale = Math.min(1F, Math.min(width / 440F, height / 330F));
        left = (width - 420 * scale) / 2;
        top = Math.max(24 * scale, (height - 300 * scale) / 2);
        String oldName = name == null ? "" : name.getValue(), oldAlias = alias == null ? "" : alias.getValue();
        friends = VibeFabric.FRIENDS.list();
        scroll = Math.clamp(scroll, 0, Math.max(0, friends.size() - 5));
        name = field(13, "Name", oldName);
        alias = field(158, "Alias", oldAlias);
        control(304, 32, 40, 17, "Add", "Add", true, false, this::add);
        var save = control(350, 32, 40, 17, "Save", "Save", true, false, this::rename);
        save.active = selected != null;
        boolean cosmeticProfiles = hasCosmeticProfiles();
        for (int i = scroll; i < Math.min(friends.size(), scroll + 5); i++) {
            Friend friend = friends.get(i);
            int y = 80 + (i - scroll) * 40;
            if (cosmeticProfiles) {
                control(125, y + 17, 25, 16, "Previous cosmetic profile", "", false, true, () -> cycleProfile(friend, true));
                control(223, y + 17, 24, 16, "Next cosmetic profile", "", false, true, () -> cycleProfile(friend, false));
            }
            control(10, y, 240, 36, friend.name(), "", friend.equals(selected), true, () -> select(friend));
            var remove = control(250, y + 1, 21, 17, "Remove", "×", false, true, () -> remove(friend));
            remove.setTooltip(Tooltip.create(Component.literal(LanguageManager.translate("Remove"))));
        }
    }

    private EditBox field(int x, String label, String value) {
        var box = new EditBox(font, x(x), y(35), Math.round(134 * scale), Math.max(10, Math.round(15 * scale)),
                Component.literal(LanguageManager.translate(label)));
        box.setBordered(false);
        box.setMaxLength(16);
        box.setValue(value);
        return addRenderableWidget(box);
    }

    private Control control(int x, int y, int w, int h, String label, String text, boolean on, boolean hitOnly, Runnable action) {
        return addRenderableWidget(new Control(x(x), y(y), Math.round(w * scale), Math.round(h * scale),
                label, text, on, hitOnly, action));
    }

    private int x(int local) { return Math.round(left + local * scale); }
    private int y(int local) { return Math.round(top + local * scale); }

    private void select(Friend friend) {
        selected = friend;
        name.setValue(friend == null ? "" : friend.name());
        alias.setValue(friend == null ? "" : friend.alias());
        status = "";
        rebuildWidgets();
    }

    private void add() {
        try {
            VibeFabric.FRIENDS.add(name.getValue(), alias.getValue());
            name.setValue("");
            alias.setValue("");
            status = "Friend added";
            rebuildWidgets();
        } catch (IOException | IllegalArgumentException error) { status = error.getMessage(); }
    }

    private void rename() {
        if (selected == null) return;
        try {
            VibeFabric.FRIENDS.rename(selected, alias.getValue());
            select(VibeFabric.FRIENDS.find(selected.name()));
            status = "Alias saved";
        } catch (IOException | IllegalArgumentException error) { status = error.getMessage(); }
    }

    private void remove(Friend friend) {
        try {
            VibeFabric.FRIENDS.remove(friend);
            if (friend.equals(selected)) select(null);
            else rebuildWidgets();
            status = "Friend removed";
        } catch (IOException error) { status = error.getMessage(); }
    }

    private static boolean hasCosmeticProfiles() {
        return VibeFabric.EXTENSIONS.getService(FriendProfileProvider.class) != null;
    }

    private void cycleProfile(Friend friend, boolean backwards) {
        VibeFabric.EXTENSIONS.queryService(FriendProfileProvider.class, provider -> {
            provider.cycle(friend, backwards);
            return true;
        }, false);
        select(VibeFabric.FRIENDS.find(friend.name()));
    }

    private static String cosmeticName(Friend friend) {
        if (friend.cosmeticPreset() == null || friend.cosmeticPreset().isEmpty()) return LanguageManager.translate("None");
        return VibeFabric.EXTENSIONS.queryService(FriendProfileProvider.class, provider -> provider.name(friend), friend.cosmeticPreset());
    }

    @Override public void extractBackground(GuiGraphicsExtractor graphics) {
        graphics.fill(0, 0, width, height, 0xd90a0a0d);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        var pose = g.pose();
        pose.pushMatrix().translate(left, top).scale(scale);
        try {
            SkeetToolPaint.window(g, font, 0, 0, 420, 300, "Friend editor", "");
            text(g, "Name", 13, 25, SkeetToolPaint.MUTED);
            text(g, "Alias", 158, 25, SkeetToolPaint.MUTED);
            fieldBackground(g, 11, name.isFocused());
            fieldBackground(g, 156, alias.isFocused());
            text(g, "Friends", 13, 64, SkeetToolPaint.MUTED);
            int mx = (int)((g.mouseX() - left) / scale), my = (int)((g.mouseY() - top) / scale);
            for (int i = scroll; i < Math.min(friends.size(), scroll + 5); i++) {
                Friend friend = friends.get(i);
                int y = 80 + (i - scroll) * 40;
                SkeetToolPaint.row(g, 10, y, 262, 36, friend.equals(selected), mx >= 10 && mx < 272 && my >= y && my < y + 36);
                g.text(font, Glass.fit(font, friend.name(), 86), 16, y + 4, SkeetToolPaint.TEXT, true);
                g.text(font, Glass.fit(font, friend.alias(), 77), 105, y + 4, SkeetToolPaint.MUTED, true);
                String date = Instant.ofEpochMilli(friend.added()).atZone(ZoneId.systemDefault()).toLocalDate().toString();
                g.text(font, date, 185, y + 4, SkeetToolPaint.MUTED, true);
                g.text(font, "×", 255, y + 4, 0xffff6a82, true);
                if (hasCosmeticProfiles()) {
                    boolean hasPreset = friend.cosmeticPreset() != null && !friend.cosmeticPreset().isEmpty();
                    SkeetToolPaint.row(g, 16, y + 17, 231, 15, hasPreset, false);
                    text(g, "Cosmetic profile", 20, y + 20, SkeetToolPaint.MUTED);
                    g.text(font, "‹", 130, y + 20, SkeetToolPaint.TEXT, true);
                    g.text(font, Glass.fit(font, cosmeticName(friend), 77), 144, y + 20, SkeetToolPaint.TEXT, true);
                    g.text(font, "›", 231, y + 20, SkeetToolPaint.TEXT, true);
                }
            }
            preview(g);
            if (status != null && !status.isEmpty()) text(g, status, 13, 287, SkeetToolPaint.MUTED);
        } finally { pose.popMatrix(); }
        super.extractRenderState(g);
    }

    private void preview(GuiGraphicsExtractor g) {
        SkeetToolPaint.panel(g, font, 288, 70, 120, 200, "Live preview");
        if (selected == null) {
            text(g, "Select a friend", 310, 150, SkeetToolPaint.MUTED);
            return;
        }
        if (hasCosmeticProfiles()) {
            g.text(font, Glass.fit(font, LanguageManager.format("Preset: %s", cosmeticName(selected)), 103),
                    296, 146, SkeetToolPaint.MUTED, true);
        }
        var player = minecraft.level == null ? null : minecraft.level.players().stream()
                .filter(p -> p.getGameProfile().name().equalsIgnoreCase(selected.name())).findFirst().orElse(null);
        if (player == null) {
            text(g, "Not in this world", 303, 150, SkeetToolPaint.MUTED);
            return;
        }
        PlayerFaceExtractor.extractRenderState(g, player.getSkin(), 333, 99, 28);
        g.text(font, Glass.fit(font, player.getGameProfile().name(), 106), 296, 131, SkeetToolPaint.TEXT, true);
        g.item(player.getMainHandItem(), 296, 160);
        for (int i = 0; i < ARMOR.size(); i++) g.item(player.getItemBySlot(ARMOR.get(i)), 296 + i * 25, 190);
    }

    private void text(GuiGraphicsExtractor graphics, String text, int x, int y, int color) {
        graphics.text(font, LanguageManager.translate(text), x, y, color, true);
    }

    private void fieldBackground(GuiGraphicsExtractor graphics, int x, boolean focused) {
        graphics.fill(x, 32, x + 139, 52, 0xff0c0c0d);
        SkeetToolPaint.border(graphics, x, 32, 139, 20, focused ? SkeetToolPaint.accent(.18f) : 0xff313239);
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (x < x(10) || x >= x(272) || y < y(64) || y >= y(288) || vertical == 0) return false;
        scroll -= (int)Math.signum(vertical);
        rebuildWidgets();
        return true;
    }

    @Override public void onClose() { minecraft.gui.setScreen(parent); }
    @Override public boolean isPauseScreen() { return false; }

    private final class Control extends AbstractButton {
        private final Runnable action;
        private final String text;
        private final boolean on, hitOnly;

        Control(int x, int y, int w, int h, String label, String text, boolean on, boolean hitOnly, Runnable action) {
            super(x, y, w, h, Component.literal(LanguageManager.translate(label)));
            this.text = text;
            this.on = on;
            this.hitOnly = hitOnly;
            this.action = action;
        }

        @Override public void onPress(InputWithModifiers input) { action.run(); }
        @Override protected void updateWidgetNarration(NarrationElementOutput output) { defaultButtonNarrationText(output); }

        @Override protected void extractContents(GuiGraphicsExtractor g) {
            if (hitOnly) return;
            int x = getX(), y = getY();
            g.fill(x, y, x + width, y + height, on ? 0xff253330 : 0xff202025);
            SkeetToolPaint.border(g, x, y, width, height, on ? 0xff4f7067 : 0xff35363c);
            if (on) g.fill(x + 2, y + 3, x + 3, y + height - 3, 0xff83cbb4);
            g.centeredText(font, LanguageManager.translate(text), x + width / 2,
                    y + (height - font.lineHeight) / 2, active ? SkeetToolPaint.TEXT : SkeetToolPaint.MUTED);
        }
    }
}
