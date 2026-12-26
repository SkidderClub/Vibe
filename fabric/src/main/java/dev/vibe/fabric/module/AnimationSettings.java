package dev.vibe.fabric.module;

import dev.vibe.setting.*;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.*;

public final class AnimationSettings extends VisualSettings {
    public static final String COUNTER_STRIKE = "CounterStrike";
    private static final String[] STYLES = {
            "Vanilla", "Reverse", "Reverse Spin", "Spin", "Orbit", "Swank", "Swing", "Swang", "Swong", "Swaing", "Punch", "Stella", "Styles", "Slide", "Interia", "Ethereal", "1.7", "Sigma", "Exhibition", "Smooth", "Spinning", "Diablo", "ExihiDiablo", "Adjust None", "Adjust Vanilla", "Adjust Bounce", "Adjust Stasis", "Adjust Horizontal", "Adjust Dig", "Adjust Shove", "Adjust Tap", "Adjust Slide", "Adjust Attract", "Adjust Detract", "Adjust Swank", "Adjust Punch"};
    public final MultiSelectSetting itemTypes = addSetting(new MultiSelectSetting("Items",
            Arrays.asList("Swords", "Bow", "Crossbow", "Shield", "Trident", "Consumables", "Food", "Potions", "Tools", "Blocks", "Other"), Arrays.asList("Swords")));
    // Retained as a migration source for existing configs.
    public final ModeSetting blockingStyle = addSetting(new ModeSetting("Blocking Style", "Vanilla", () -> false, STYLES));
    public final Map<String, ModeSetting> itemStyles = createStyles();

    private Map<String, ModeSetting> createStyles() {
        Map<String, ModeSetting> styles = new LinkedHashMap<>();
        String[] swords = Arrays.copyOf(STYLES, STYLES.length + 1);
        System.arraycopy(STYLES, 1, swords, 2, STYLES.length - 1);
        swords[1] = COUNTER_STRIKE;
        for (String item : itemTypes.getOptions()) {
            styles.put(item, addSetting(new ModeSetting(item + " Animation", "Vanilla",
                    () -> itemTypes.isSelected(item), item.equals("Swords") ? swords : STYLES)));
        }
        return styles;
    }
    public final ModeSetting knife = addSetting(new ModeSetting("Knife", "Butterfly", this::knifeStyle, dev.vibe.fabric.render.KnifeType.labels()));
    public final ModeSetting knifeSkin = addSetting(new ModeSetting("Knife Skin", "Vanilla", this::knifeStyle, "Vanilla"));
    public final ModeSetting butterflyInspect = addSetting(new ModeSetting("Butterfly Inspect", "Both",
            () -> knifeStyle() && knife.is("Butterfly"), "Both", "Classic", "Flourish"));
    public final NumberSetting adjustEquip=addSetting(new NumberSetting("Adjust Equip Animation",.5,0,1,.05,() -> anyStyle(value -> value.startsWith("Adjust "))));
    public final NumberSetting itemScale = addSetting(new NumberSetting("Item Scale", 1, .1, 3, .05));
    public final NumberSetting animationSpeed = addSetting(new NumberSetting("Animation Speed", 1.0D, 0.1D, 4.0D, 0.1D,
            () -> anyStyle(value -> simpleStyle(value) || value.equals(COUNTER_STRIKE))));
    public final NumberSetting rotation = addSetting(new NumberSetting("Rotation", 35.0D, 0.0D, 180.0D, 1.0D,
            () -> anyStyle(AnimationSettings::simpleStyle)));
    public final NumberSetting offsetX = addSetting(new NumberSetting("X Offset", 0.0D, -1.0D, 1.0D, 0.01D,
            () -> anyStyle(value -> !value.equals("Vanilla"))));
    public final NumberSetting offsetY = addSetting(new NumberSetting("Y Offset", 0.0D, -1.0D, 1.0D, 0.01D,
            () -> anyStyle(value -> !value.equals("Vanilla"))));
    public final NumberSetting offsetZ = addSetting(new NumberSetting("Z Offset", 0.0D, -1.0D, 1.0D, 0.01D,
            () -> anyStyle(value -> !value.equals("Vanilla"))));

    /** Offers the skins won in the casino. Call before a config loads, or it cannot restore the chosen one. */
    public void offerSkins(java.util.Collection<String> won) {
        knifeSkin.replaceModes(dev.vibe.fabric.render.KnifeSkin.labels(won));
    }

    private boolean knifeStyle() { return anyStyle(COUNTER_STRIKE::equals); }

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
