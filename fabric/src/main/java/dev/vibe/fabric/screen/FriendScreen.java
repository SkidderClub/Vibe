package dev.vibe.fabric.screen;

import dev.vibe.fabric.FriendRoster.Friend;
import dev.vibe.fabric.VibeFabric;
import java.io.IOException;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.component.ResolvableProfile;

final class FriendScreen extends ToolScreen {
    private static final List<EquipmentSlot> ARMOR = List.of(
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);
    private List<Friend> friends = List.of();
    private Friend selected;
    private EditBox name, alias;
    private String status = "";
    private int fieldWidth, listWidth, previewX, room;

    FriendScreen(Screen parent) { super(parent, "Friend Editor"); }

    @Override void build() {
        String oldName = name == null ? "" : name.getValue(), oldAlias = alias == null ? "" : alias.getValue();
        fieldWidth = (w - 127) / 2;
        listWidth = w * 5 / 9 - 18;
        previewX = x + listWidth + 18;
        room = Math.max(1, (h - 81) / 20);
        friends = VibeFabric.FRIENDS.list();
        scroll = Math.clamp(scroll, 0, Math.max(0, friends.size() - room));
        name = input(x + 12, y + 34, fieldWidth, "Username", oldName, 16);
        alias = input(x + 16 + fieldWidth, y + 34, fieldWidth, "Alias", oldAlias, 16);
        button(x + w - 105, y + 34, 43, "Add", false, this::add);
        var save = button(x + w - 58, y + 34, 46, "Save", false, this::rename);
        save.active = selected != null;
        for (int i = scroll; i < Math.min(friends.size(), scroll + room); i++) {
            Friend friend = friends.get(i);
            int row = y + 58 + 20 * (i - scroll);
            button(x + 12, row, listWidth - 58, friend.name(), friend.equals(selected), () -> select(friend));
            button(x + listWidth - 42, row, 54, "Remove", false, () -> remove(friend));
        }
    }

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
            select(VibeFabric.FRIENDS.find(name.getValue().strip()));
            status = "Friend added";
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

    @Override void decorate(GuiGraphicsExtractor graphics) {
        Glass.field(graphics, THEME, x + 12, y + 34, fieldWidth, 18, name.isFocused());
        Glass.field(graphics, THEME, x + 16 + fieldWidth, y + 34, fieldWidth, 18, alias.isFocused());
        int panelWidth = x + w - 12 - previewX;
        Glass.field(graphics, THEME, previewX, y + 58, panelWidth, Math.max(20, h - 82), false);
        if (selected != null) {
            String username = selected.name();
            var connection = minecraft.getConnection();
            var info = connection == null ? null : connection.getPlayerInfo(username);
            int labelY = y + 70;
            if (info != null && h >= 154) {
                PlayerFaceExtractor.extractRenderState(graphics, info.getSkin(), previewX + 8, labelY, 24);
                labelY += 30;
            }
            graphics.text(font, Glass.fit(font, selected.alias(), panelWidth - 16), previewX + 8, labelY, Glass.TEXT, false);
            graphics.text(font, Glass.fit(font, username, panelWidth - 16), previewX + 8, labelY + 13, Glass.MUTED, false);
            if (selected.added() > 0 && h >= 173) {
                String date = Instant.ofEpochMilli(selected.added()).atZone(ZoneId.systemDefault()).toLocalDate().toString();
                Glass.text(graphics, font, "Added " + date, previewX + 8, labelY + 25, Glass.MUTED);
            }
            var player = minecraft.level == null ? null : minecraft.level.players().stream()
                    .filter(p -> p.getGameProfile().name().equalsIgnoreCase(username)).findFirst().orElse(null);
            if (player != null && h >= 183 && panelWidth >= 101) {
                graphics.item(player.getMainHandItem(), previewX + 7, labelY + 40);
                for (int i = 0; i < ARMOR.size(); i++)
                    graphics.item(player.getItemBySlot(ARMOR.get(i)), previewX + 25 + i * 18, labelY + 40);
            }
        } else {
            Glass.text(graphics, font, "Select a friend", previewX + 8, y + 70, Glass.MUTED);
        }
        if (status != null && !status.isEmpty())
            graphics.text(font, Glass.fit(font, status, w - 24), x + 12, y + h - 17, Glass.MUTED, false);
    }

    @Override public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        wheel(friends.size(), room, dy);
        return true;
    }
}
