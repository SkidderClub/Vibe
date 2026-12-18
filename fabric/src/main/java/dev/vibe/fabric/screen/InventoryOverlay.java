package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.InventoryAutomationModules;
import java.util.HashMap;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.inventory.SlotGroup;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.ChestMenu;

public final class InventoryOverlay {
    private static final int DROP = 0xffff697b, MOVE = 0xff79adff, KEEP = 0xff50e6a3;
    private static GuiGraphicsExtractor paintedBackgrounds;
    private static GuiGraphicsExtractor carriedGraphics;
    private static int carriedColor;

    private InventoryOverlay() {}

    public static boolean hasBackgrounds(GuiGraphicsExtractor graphics) { return paintedBackgrounds == graphics; }

    public static void extractSlots(GuiGraphicsExtractor g, AbstractContainerScreen<?> screen, List<SlotGroup> groups,
                                    Runnable drawSlots) {
        carriedGraphics = null;
        var player = Minecraft.getInstance().player;
        if (player == null || !ThemedContainers.inventoryHighlight(screen)) {
            drawSlots.run();
            return;
        }

        var plan = VibeFabric.MODULES.world.inventory.inventoryPlan(player, screen.getMenu().getCarried());
        var widgets = new HashMap<Integer, SlotWidget>();
        var playerSlots = new HashMap<Integer, Integer>();
        for (var slot : player.inventoryMenu.slots) {
            if (slot.container == player.getInventory()) playerSlots.put(slot.getContainerSlot(), slot.index);
        }
        for (SlotGroup group : groups) {
            if (!group.isVisible()) continue;
            for (SlotWidget widget : group.children()) {
                var slot = widget.slot();
                if (!widget.isVisible() || !slot.isActive()) continue;
                ThemedContainers.slot(g, widget.getX(), widget.getY());
                if (slot.container == player.getInventory()) {
                    Integer index = playerSlots.get(slot.getContainerSlot());
                    if (index != null) widgets.put(index, widget);
                }
            }
        }
        g.nextStratum();
        for (int slot : plan.correct()) tint(g, widgets.get(slot), KEEP, .22f);
        boolean mouseCarried = !screen.getMenu().getCarried().isEmpty() && !Minecraft.getInstance().getLastInputType().isKeyboard();
        int cursorColor = 0;
        for (int slot : plan.drops()) {
            if (slot == InventoryAutomationModules.CURSOR_SLOT && mouseCarried) cursorColor = DROP;
            else tint(g, widgets.get(slot), DROP, .29f);
        }
        for (var move : plan.moves()) {
            SlotWidget from = widgets.get(move.source()), to = widgets.get(move.destination());
            boolean carried = move.source() == InventoryAutomationModules.CURSOR_SLOT;
            if (carried && mouseCarried) cursorColor = MOVE;
            else tint(g, from, MOVE, .28f);
            tint(g, to, MOVE, carried || move.swap() ? .28f : .12f);
        }
        if (cursorColor != 0) {
            carriedGraphics = g;
            carriedColor = cursorColor;
        }
        for (var move : plan.moves()) {
            SlotWidget from = widgets.get(move.source()), to = widgets.get(move.destination());
            if (to == null) continue;
            if (from != null) connection(g, from.getX() + 9, from.getY() + 9, to, move.reverse(), from.isHovered());
            else if (move.source() == InventoryAutomationModules.CURSOR_SLOT && mouseCarried)
                connection(g, g.mouseX(), g.mouseY(), to, false, true);
        }

        g.nextStratum();
        var previous = paintedBackgrounds;
        paintedBackgrounds = g;
        try {
            drawSlots.run();
        } finally {
            paintedBackgrounds = previous;
        }
    }

    public static void carried(GuiGraphicsExtractor g) {
        if (carriedGraphics != g) return;
        carriedGraphics = null;
        g.nextStratum();
        tint(g, g.mouseX() - 8.5f, g.mouseY() - 8.5f, carriedColor, .29f);
    }

    private static void tint(GuiGraphicsExtractor g, SlotWidget widget, int color, float opacity) {
        if (widget == null) return;
        tint(g, widget.getX() + .5f, widget.getY() + .5f, color, opacity);
    }

    private static void tint(GuiGraphicsExtractor g, float x, float y, int color, float opacity) {
        LegacyMenuPaint.espBox(g, x, y, 17, 17, 2.5f, 0, 0, HudPrimitives.alpha(color, opacity));
        LegacyMenuPaint.espBox(g, x, y, 17, 17, 2.5f, .75f, 0, HudPrimitives.alpha(color, .82f));
    }

    private static void connection(GuiGraphicsExtractor g, float x, float y, SlotWidget to, boolean reverse, boolean hovered) {
        float endX = to.getX() + 9, endY = to.getY() + 9;
        float length = (float)Math.hypot(endX - x, endY - y);
        if (length <= 0) return;
        float dx = (endX - x) / length, dy = (endY - y) / length;
        boolean hover = hovered || to.isHovered();
        int ink = HudPrimitives.alpha(MOVE, hover ? 1f : .8f);
        float inset = Math.min(7f, length * .25f);
        x += dx * inset;
        y += dy * inset;
        endX -= dx * inset;
        endY -= dy * inset;
        smoothLine(g, x, y, endX, endY, 3f, HudPrimitives.alpha(MOVE, .19f));
        smoothLine(g, x, y, endX, endY, 1.15f, ink);
        arrow(g, endX, endY, dx, dy, ink);
        if (reverse) arrow(g, x, y, -dx, -dy, ink);
    }

    private static void arrow(GuiGraphicsExtractor g, float x, float y, float dx, float dy, int ink) {
        float backX = x - dx * 3.5f, backY = y - dy * 3.5f;
        smoothLine(g, x, y, backX - dy * 2f, backY + dx * 2f, 1.15f, ink);
        smoothLine(g, x, y, backX + dy * 2f, backY - dx * 2f, 1.15f, ink);
    }

    private static void smoothLine(GuiGraphicsExtractor g, float x, float y, float toX, float toY, float width, int color) {
        float dx = toX - x, dy = toY - y;
        float half = width * .5f;
        g.pose().pushMatrix().translate(x, y).rotate((float)Math.atan2(dy, dx));
        try {
            LegacyMenuPaint.rotatedBox(g, -half, -half, (float)Math.hypot(dx, dy) + width, width, half, color);
        } finally {
            g.pose().popMatrix();
        }
    }

    public static void slot(GuiGraphicsExtractor g, SlotWidget widget) {
        var inventory = VibeFabric.MODULES.world.inventory;
        if (!inventory.inventoryManager.active() && !inventory.chestStealer.active()) return;
        if (!(Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?> screen)) return;
        if (hasBackgrounds(g) && !(screen.getMenu() instanceof ChestMenu)) return;
        long now = System.nanoTime() / 1_000_000L;
        var slot = widget.slot();
        int x = widget.getX(), y = widget.getY();
        int color = inventory.highlight(screen.getMenu(), slot, now);
        if (color >>> 24 != 0) {
            Glass.round(g, x, y, 18, 18, 3, HudPrimitives.alpha(color, .28f));
            Glass.roundOutline(g, x, y, 18, 18, 3, 1, color);
        }
        var path = inventory.path(screen.getMenu(), now);
        if (path == null || slot.getSection() != net.minecraft.world.inventory.Slot.Section.CONTAINER) return;
        // Draw only the portion inside this slot, after its themed background and before its item.
        int ox = x + 1 - slot.x, oy = y + 1 - slot.y;
        float px = ox + path.x(), py = oy + path.y();
        g.enableScissor(x, y, x + 18, y + 18);
        try {
            int index = 0;
            for (var next : path.slots()) {
                float nx = ox + next.x + 8, ny = oy + next.y + 8;
                if (Math.max(px, nx) >= x - 1 && Math.min(px, nx) <= x + 19 &&
                        Math.max(py, ny) >= y - 1 && Math.min(py, ny) <= y + 19) {
                    HudPrimitives.line(g, px, py, nx, ny, index == 0 ? 2f : 1.25f,
                            HudPrimitives.alpha(path.color(), index == 0 ? 1 : .55f));
                }
                px = nx;
                py = ny;
                index++;
            }
            LegacyMenuPaint.espBox(g, ox + path.x() - 2.5f, oy + path.y() - 2.5f, 5, 5, 2.5f, 0, 0, path.color());
        } finally { g.disableScissor(); }
    }
}
