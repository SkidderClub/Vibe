package dev.vibe.fabric.module;

import dev.vibe.fabric.extension.HeldStyle;
import dev.vibe.setting.*;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.*;

public final class AnimationSettings extends VisualSettings {
    private static final String[] STYLES = {
            "Vanilla", "Reverse", "Reverse Spin", "Spin", "Orbit", "Swank", "Swing", "Swang", "Swong", "Swaing", "Punch", "Stella", "Styles", "Slide", "Interia", "Ethereal", "1.7", "Sigma", "Exhibition", "Smooth", "Spinning", "Diablo", "ExihiDiablo", "Adjust None", "Adjust Vanilla", "Adjust Bounce", "Adjust Stasis", "Adjust Horizontal", "Adjust Dig", "Adjust Shove", "Adjust Tap", "Adjust Slide", "Adjust Attract", "Adjust Detract", "Adjust Swank", "Adjust Punch"};
    public final MultiSelectSetting itemTypes = addSetting(new MultiSelectSetting("Items",
            Arrays.asList("Swords", "Bow", "Crossbow", "Shield", "Trident", "Consumables", "Food", "Potions", "Tools", "Blocks", "Other"), Arrays.asList("Swords")));
    // Retained as a migration source for existing configs.
    public final ModeSetting blockingStyle = addSetting(new ModeSetting("Blocking Style", "Vanilla", () -> false, STYLES));
    private final Map<String, Modules.Option> styleOptions = new LinkedHashMap<>();
    public final Map<String, ModeSetting> itemStyles = createStyles();

    private Map<String, ModeSetting> createStyles() {
        Map<String, ModeSetting> styles = new LinkedHashMap<>();
        for (String item : itemTypes.getOptions()) {
            var style = new ModeSetting(item + " Animation", "Vanilla", () -> itemTypes.isSelected(item), STYLES);
            styles.put(item, style);
            // The Gambling extension offers this one for swords and the bow.
            styleOptions.put(item, addOption(Modules.Option.legacy(style).keep("CounterStrike")));
        }
        return styles;
    }
    /** Styles of extensions that draw the hand themselves. */
    public final List<HeldStyle> heldStyles = new CopyOnWriteArrayList<>();
    public Modules.Option styleOption(String item) { return styleOptions.get(item); }
    public boolean uses(String item, String style) { return itemTypes.isSelected(item) && itemStyles.get(item).is(style); }

    /** The extension's style with this name, or null. */
    public HeldStyle held(String style) {
        for (var held : heldStyles) if (held.name().equals(style)) return held;
        return null;
    }
    public final NumberSetting adjustEquip=addSetting(new NumberSetting("Adjust Equip Animation",.5,0,1,.05,() -> anyStyle(value -> value.startsWith("Adjust "))));
    public final NumberSetting itemScale = addSetting(new NumberSetting("Item Scale", 1, .1, 3, .05));
    public final NumberSetting animationSpeed = addSetting(new NumberSetting("Animation Speed", 1.0D, 0.1D, 4.0D, 0.1D,
            () -> anyStyle(value -> simpleStyle(value) || held(value) != null)));
    public final NumberSetting rotation = addSetting(new NumberSetting("Rotation", 35.0D, 0.0D, 180.0D, 1.0D,
            () -> anyStyle(AnimationSettings::simpleStyle)));
    public final NumberSetting offsetX = addSetting(new NumberSetting("X Offset", 0.0D, -1.0D, 1.0D, 0.01D,
            () -> anyStyle(value -> !value.equals("Vanilla"))));
    public final NumberSetting offsetY = addSetting(new NumberSetting("Y Offset", 0.0D, -1.0D, 1.0D, 0.01D,
            () -> anyStyle(value -> !value.equals("Vanilla"))));
    public final NumberSetting offsetZ = addSetting(new NumberSetting("Z Offset", 0.0D, -1.0D, 1.0D, 0.01D,
            () -> anyStyle(value -> !value.equals("Vanilla"))));

    private boolean anyStyle(java.util.function.Predicate<String> filter) {
        return itemStyles.entrySet().stream().anyMatch(entry -> itemTypes.isSelected(entry.getKey()) && filter.test(entry.getValue().getValue()));
    }

    public String styleFor(ItemStack stack) {
        if (stack.isEmpty()) return "Vanilla";
        String type;
        if (stack.is(ItemTags.SWORDS)) type = "Swords";
        else if (stack.is(Items.BOW)) type = "Bow";
        else if (stack.is(Items.CROSSBOW)) type = "Crossbow";
        else if (stack.is(Items.SHIELD)) type = "Shield";
        else if (stack.is(Items.TRIDENT)) type = "Trident";
        else if (stack.is(Items.POTION) || stack.is(Items.SPLASH_POTION) || stack.is(Items.LINGERING_POTION)) type = "Potions";
        else if (stack.has(DataComponents.FOOD)) type = "Food";
        else if (stack.has(DataComponents.TOOL)) type = "Tools";
        else if (stack.getItem() instanceof BlockItem) type = "Blocks";
        else if (stack.has(DataComponents.CONSUMABLE)) type = "Consumables";
        else type = "Other";
        if (itemTypes.isSelected(type)) return itemStyles.get(type).getValue();
        if ((type.equals("Food") || type.equals("Potions")) && itemTypes.isSelected("Consumables"))
            return itemStyles.get("Consumables").getValue();
        return "Vanilla";
    }

    public static boolean simpleStyle(String style) {
        return switch (style) {
            case "Reverse", "Reverse Spin", "Spin", "Orbit" -> true;
            default -> false;
        };
    }
}
