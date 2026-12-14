package dev.vibe.fabric.render;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.core.NonNullList;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

/** Native tooltip layout handles screen edges and the title of the hovered stack. */
public record ShulkerPreview(ItemContainerContents contents) implements TooltipComponent, ClientTooltipComponent {
    @Override public int getWidth(Font font) { return 172; }
    @Override public int getHeight(Font font) { return 64; }

    @Override public void extractImage(Font font, int x, int y, int width, int height, GuiGraphicsExtractor g) {
        dev.vibe.fabric.screen.LegacyMenuPaint.shulker(g, x, y, getWidth(font), getHeight(font));
        var slots = NonNullList.withSize(27, ItemStack.EMPTY);
        contents.copyInto(slots);
        for (int i = 0; i < slots.size(); i++) {
            int left = x + 5 + i % 9 * 18, top = y + 5 + i / 9 * 18;
            ItemStack stack = slots.get(i);
            if (stack.isEmpty()) continue;
            g.item(stack, left + 1, top + 1);
            g.itemDecorations(font, stack, left + 1, top + 1);
        }
    }
}
