package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.InventoryEditor;
import dev.vibe.fabric.module.InventoryEditor.Type;
import dev.vibe.inventory.InventorySlots;
import dev.vibe.language.LanguageManager;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Legacy's placeholder palette, inventory, armor toggles and expanding drop bin. */
public final class InventoryEditorScreen extends Screen {
    private static final int WIDTH = 510, HEIGHT = 344, SLOT = 20;
    /** Nine rows of placeholders fit in their panel. */
    private static final int PALETTE_TOP = 58, PALETTE_ROW = 30;
    private static final Type[] TYPES = Type.values();
    private static final Type[] ARMOR = {Type.HELMET, Type.CHESTPLATE, Type.LEGGINGS, Type.BOOTS};
    private static final String[] ARMOR_LABELS = {"H", "C", "L", "B"};
    private final Screen parent;
    private final InventoryEditor editor = VibeFabric.MODULES.inventoryEditor;
    private final Map<Type, ItemStack> icons = new EnumMap<>(Type.class);
    private InventorySlots<Type> layout;
    private Type dragging;
    private float scale, left, top;

    public InventoryEditorScreen(Screen parent) {
        super(Component.literal("Inventory editor"));
        this.parent = parent;
    }

    @Override protected void init() {
        if (layout == null) layout = editor.layout();
        scale = Math.min(1, Math.min((width - 16) / (float)WIDTH, (height - 28) / (float)HEIGHT));
        left = (width - WIDTH * scale) / 2;
        top = (height - HEIGHT * scale) / 2;
    }

    @Override public void extractBackground(GuiGraphicsExtractor graphics) {
        graphics.fill(0, 0, width, height, 0xd90a0a0d);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
        int mouseX = graphics.mouseX(), mouseY = graphics.mouseY();
        int mx = localX(mouseX), my = localY(mouseY);
        var pose = graphics.pose();
        pose.pushMatrix().translate(left, top).scale(scale);
        try {
            SkeetToolPaint.window(graphics, font, 0, 0, WIDTH - 4, HEIGHT - 4, "Inventory editor", "drag category - right click clears");
            text(graphics, "Drag a category into a slot | right click clears | barrier keeps it free", 10, 27, SkeetToolPaint.MUTED);
            SkeetToolPaint.panel(graphics, font, 7, 38, 156, HEIGHT - 48, "Placeholders");
            SkeetToolPaint.panel(graphics, font, 166, 38, 188, 120, "Inventory");
            SkeetToolPaint.panel(graphics, font, 360, 38, WIDTH - 372, HEIGHT - 48, "Armor / autoarmor");
            int visible = 0;
            for (Type type : TYPES) {
                if (!available(type)) continue;
                int x = 10 + visible % 5 * 30, y = PALETTE_TOP + visible / 5 * PALETTE_ROW;
                boolean hot = inside(mx, my, x, y, 26, 29);
                SkeetToolPaint.row(graphics, x, y, 26, 29, false, hot);
                icon(graphics, type, x + 5, y + 3);
                graphics.centeredText(font, type.label().substring(0, 3), x + 13, y + 19, SkeetToolPaint.MUTED);
                if (hot && dragging == null)
                    graphics.setTooltipForNextFrame(Component.literal(type.label()), mouseX, mouseY);
                visible++;
            }
            for (int i = 0; i < 27; i++) slot(graphics, 170 + i % 9 * SLOT, 60 + i / 9 * SLOT, 9 + i, mx, my);
            text(graphics, "HOTBAR", 170, 123, SkeetToolPaint.MUTED);
            for (int i = 0; i < 9; i++) slot(graphics, 170 + i * SLOT, 135, i, mx, my);
            SkeetToolPaint.panel(graphics, font, 166, 164, 188, 46, "Offhand");
            slot(graphics, 170, 184, InventorySlots.OFFHAND, mx, my);
            Type hand = shownType(InventorySlots.OFFHAND);
            text(graphics, editor.offhandLocked() ? "Totem (AutoTotem)"
                    : hand == null ? "Drag an item here" : hand.label(), 194, 189, SkeetToolPaint.MUTED);
            SkeetToolPaint.panel(graphics, font, 166, 216, 188, 58, "Emergency offhand");
            SkeetToolPaint.row(graphics, 170, 234, 176, 16, editor.emergencyTotem.on(), inside(mx, my, 170, 234, 176, 16));
            text(graphics, "Totem override", 175, 238, SkeetToolPaint.TEXT);
            text(graphics, editor.emergencyTotem.on() ? "On" : "Off", 325, 238, SkeetToolPaint.MUTED);
            if (editor.emergencyTotem.on()) {
                text(graphics, "Below " + editor.totemHealth.display() + " HP", 174, 253, SkeetToolPaint.TEXT);
                graphics.fill(174, 265, 346, 267, 0xff32343c);
                int knob = 174 + (int)Math.round((editor.totemHealth.decimal() - 1) / 19 * 172);
                graphics.fill(174, 265, knob, 267, 0xff79adff);
                graphics.fill(knob - 2, 263, knob + 2, 269, 0xffe6ecff);
            }
            for (int index = 0; index < ARMOR.length; index++) {
                int x = 364 + index * 30;
                Type worn = layout.get(36 + index);
                boolean active = worn != null;
                SkeetToolPaint.row(graphics, x, 60, 18, 18, active, inside(mx, my, x, 60, 18, 18));
                if (active) icon(graphics, worn, x + 1, 61);
                text(graphics, worn == Type.ELYTRA ? "E" : ARMOR_LABELS[index], x + 7, 82, SkeetToolPaint.MUTED);
                if (inside(mx, my, x, 60, 18, 18))
                    graphics.setTooltipForNextFrame(Component.literal((active ? worn.label() : "None") +
                            " → " + (nextArmor(index) == null ? "None" : nextArmor(index).label())), mouseX, mouseY);
            }
            text(graphics, "DROP BIN", 364, 101, 0xffff8799);
            int bin = layout.getDropBinSize();
            for (int i = 0; i < bin; i++) slot(graphics, 364 + i % 5 * 27, 113 + i / 5 * 27, 40 + i, mx, my);
            int note = 117 + ((bin + 4) / 5) * 27;
            text(graphics, "Drop-bin items", 364, note, SkeetToolPaint.MUTED);
            text(graphics, "are discarded.", 364, note + 11, SkeetToolPaint.MUTED);
            text(graphics, "Ignore protects its slot.", 364, note + 22, SkeetToolPaint.MUTED);
            if (dragging != null) {
                icon(graphics, dragging, mx - 8, my - 8);
                text(graphics, dragging.label(), mx + 8, my + 7, SkeetToolPaint.TEXT);
            }
        } finally { pose.popMatrix(); }
        super.extractRenderState(graphics);
    }

    private void text(GuiGraphicsExtractor graphics, String text, int x, int y, int color) {
        graphics.text(font, LanguageManager.translate(text), x, y, color, true);
    }

    private void icon(GuiGraphicsExtractor graphics, Type type, int x, int y) {
        if (type.hasStack()) {
            graphics.item(icons.computeIfAbsent(type, Type::stack), x, y);
        } else if (type == Type.HEAD) {
            PlayerFaceExtractor.extractRenderState(graphics,
                    net.minecraft.client.resources.DefaultPlayerSkin.getDefaultSkin(), x, y, 16);
        } else {
            graphics.blit(GuiPipeline.TEXTURED, type.iconTexture(), x, y, 0, 0, 16, 16, 16, 16);
        }
    }

    private void slot(GuiGraphicsExtractor graphics, int x, int y, int slot, int mx, int my) {
        Type type = shownType(slot);
        SkeetToolPaint.row(graphics, x, y, 18, 18, type == Type.BARRIER, inside(mx, my, x, y, 18, 18));
        if (type != null) icon(graphics, type, x + 1, y + 1);
    }

    private Type shownType(int slot) {
        return slot == InventorySlots.OFFHAND && editor.offhandLocked() ? Type.TOTEM : layout.get(slot);
    }

    private boolean available(Type type) {
        return type.ordinal() < Type.HELMET.ordinal() && (type.repeatable() || !layout.isAssigned(type));
    }

    private Type nextArmor(int index) {
        Type current = layout.get(36 + index);
        if (current == null) return ARMOR[index];
        return current == Type.CHESTPLATE ? Type.ELYTRA : null;
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        int mx = localX(event.x()), my = localY(event.y());
        if (event.buttonInfo().isLeftMouse()) {
            if (inside(mx, my, 170, 234, 176, 16)) {
                editor.emergencyTotem.set(editor.emergencyTotem.on() ? "Off" : "On");
                VibeFabric.saveSettings();
                return true;
            }
            if (editor.emergencyTotem.on() && inside(mx, my, 170, 259, 180, 13)) {
                double health = 1 + Math.clamp((mx - 174) / 172.0, 0, 1) * 19;
                editor.totemHealth.set(Double.toString(Math.round(health * 2) / 2.0));
                VibeFabric.saveSettings();
                return true;
            }
            int visible = 0;
            for (Type type : TYPES) {
                if (!available(type)) continue;
                int x = 10 + visible % 5 * 30, y = PALETTE_TOP + visible++ / 5 * PALETTE_ROW;
                if (inside(mx, my, x, y, 26, 29)) { dragging = type; return true; }
            }
            for (int i = 0; i < ARMOR.length; i++) {
                if (!inside(mx, my, 364 + i * 30, 60, 18, 18)) continue;
                set(36 + i, nextArmor(i));
                return true;
            }
        }
        int slot = slotAt(mx, my);
        if (slot < 0) return super.mouseClicked(event, doubleClick);
        if (slot == InventorySlots.OFFHAND && editor.offhandLocked()) return true;
        if (event.buttonInfo().isRightMouse()) set(slot, null);
        else if (event.buttonInfo().isLeftMouse()) dragging = layout.get(slot);
        return true;
    }

    @Override public boolean mouseReleased(MouseButtonEvent event) {
        if (!event.buttonInfo().isLeftMouse() || dragging == null) return super.mouseReleased(event);
        int slot = slotAt(localX(event.x()), localY(event.y()));
        if (slot >= 0) set(slot, dragging);
        dragging = null;
        return true;
    }

    private void set(int slot, Type type) {
        if (slot == InventorySlots.OFFHAND && editor.offhandLocked()) return;
        layout.set(slot, type);
        editor.save(layout);
    }

    private int slotAt(int x, int y) {
        if (inside(x, y, 170, 184, 18, 18)) return InventorySlots.OFFHAND;
        for (int i = 0; i < 27; i++) if (inside(x, y, 170 + i % 9 * SLOT, 60 + i / 9 * SLOT, 18, 18)) return 9 + i;
        for (int i = 0; i < 9; i++) if (inside(x, y, 170 + i * SLOT, 135, 18, 18)) return i;
        for (int i = 0; i < layout.getDropBinSize(); i++)
            if (inside(x, y, 364 + i % 5 * 27, 113 + i / 5 * 27, 18, 18)) return 40 + i;
        return -1;
    }

    private int localX(double x) { return (int)Math.floor((x - left) / scale); }
    private int localY(double y) { return (int)Math.floor((y - top) / scale); }
    private static boolean inside(int x, int y, int left, int top, int w, int h) {
        return x >= left && x < left + w && y >= top && y < top + h;
    }

    @Override public void onClose() { minecraft.gui.setScreen(parent); }
    @Override public boolean isPauseScreen() { return false; }
}
