package dev.vibe.fabric.module;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.setting.ColorSetting;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class ItemAppearance {
    public final Option smart = Option.toggle("Smart", false);
    public final Option fill, outline, stroke, width;
    final List<Option> options;

    ItemAppearance(Option modes) {
        BooleanSupplier boxes = () -> modes.selected("3D");
        fill = Option.legacy(new ColorSetting("Color", 0xff2de2c2, boxes));
        outline = Option.toggle("Outline", true).when(boxes);
        stroke = Option.legacy(new ColorSetting("Outline Color", 0xffffffff, () -> boxes.getAsBoolean() && outline.on()));
        width = Option.decimal("Line Width", 1.5, 1, 5, .5).when(boxes);
        options = List.of(smart, fill, outline, stroke, width);
    }

    public boolean visible(ItemStack stack) {
        return !smart.on() || resource(stack) != 0
                || !InventoryAutomationModules.isBinItem(VibeFabric.MODULES.inventoryEditor.layout(), stack);
    }

    public EspProfile.Appearance resolve(ItemStack stack) {
        int resource = resource(stack);
        return new EspProfile.Appearance(outline.on() ? tint(stroke.argb(), resource) : 0,
                tint(fill.argb(), resource), (float)width.decimal(), true);
    }

    private static int tint(int color, int resource) { return resource == 0 ? color : (color & 0xff000000) | resource; }

    private static int resource(ItemStack stack) {
        if (stack.is(Items.IRON_INGOT)) return 0xe8e8e8;
        if (stack.is(Items.GOLD_INGOT)) return 0xffd83d;
        if (stack.is(Items.DIAMOND)) return 0x55ffff;
        return stack.is(Items.EMERALD) ? 0x55ff55 : 0;
    }
}
