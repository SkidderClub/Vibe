package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

public final class InventoryOverlay {
    private InventoryOverlay() {}

    public static void slot(GuiGraphicsExtractor g, SlotWidget widget) {
        var inventory = VibeFabric.MODULES.world.inventory;
        if (!inventory.inventoryManager.active() && !inventory.chestStealer.active()) return;
        if (!(Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?> screen)) return;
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
