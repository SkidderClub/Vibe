package dev.vibe.fabric.module;

import dev.vibe.fabric.render.GunType;
import dev.vibe.fabric.render.KnifeSkin;
import dev.vibe.fabric.render.KnifeType;
import dev.vibe.fabric.render.Weapon;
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
        String[] weapons = Arrays.copyOf(STYLES, STYLES.length + 1);
        System.arraycopy(STYLES, 1, weapons, 2, STYLES.length - 1);
        weapons[1] = COUNTER_STRIKE;
        for (String item : itemTypes.getOptions()) {
            styles.put(item, addSetting(new ModeSetting(item + " Animation", "Vanilla",
                    () -> itemTypes.isSelected(item), item.equals("Swords") || item.equals("Bow") ? weapons : STYLES)));
        }
        return styles;
    }
    public final ModeSetting knife = addSetting(new ModeSetting("Knife", "Butterfly", this::knifeStyle, KnifeType.labels()));
    private final Map<Weapon, ModeSetting> skins = new LinkedHashMap<>();
    { addSkins(KnifeType.values()); }
    public final ModeSetting butterflyInspect = addSetting(new ModeSetting("Butterfly Inspect", "Both",
            () -> knifeStyle() && knife.is("Butterfly"), "Both", "Classic", "Flourish"));
    public final ModeSetting gun = addSetting(new ModeSetting("Bow Weapon", "Rifle", this::gunStyle, GunType.labels()));
    { addSkins(GunType.values()); }
    public final Modules.Option inspect = Modules.Option.action("Inspect Key", com.mojang.blaze3d.platform.InputConstants.KEY_V, () -> {
        dev.vibe.fabric.render.KnifeView.inspect();
        dev.vibe.fabric.render.GunView.inspect();
    }).when(() -> knifeStyle() || gunStyle());
    { addOption(inspect); }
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
        skins.forEach((weapon, setting) -> setting.replaceModes(weapon.skins(won)));
    }

    /** Every weapon wears its own skin. Only the one in use is shown. */
    private void addSkins(Weapon... weapons) {
        for (var weapon : weapons) skins.put(weapon, addSetting(new ModeSetting(weapon.label() + " Skin", "Vanilla", () -> uses(weapon), "Vanilla")));
    }

    public ModeSetting skinSetting(Weapon weapon) { return skins.get(weapon); }
    public KnifeSkin skin(Weapon weapon) { return KnifeSkin.of(skins.get(weapon).getValue()); }

    /** Whether this weapon is the one shown for its item. */
    public boolean uses(Weapon weapon) {
        return weapon instanceof KnifeType ? knifeStyle() && knife.is(weapon.label()) : gunStyle() && gun.is(weapon.label());
    }

    public void use(Weapon weapon) { (weapon instanceof KnifeType ? knife : gun).setValue(weapon.label()); }

    public boolean knifeStyle() { return style("Swords"); }
    public boolean gunStyle() { return style("Bow"); }
    private boolean style(String item) { return itemTypes.isSelected(item) && itemStyles.get(item).is(COUNTER_STRIKE); }

    public boolean knifeFor(ItemStack stack) { return stack.is(ItemTags.SWORDS) && knifeStyle(); }
    public boolean gunFor(ItemStack stack) { return stack.is(Items.BOW) && gunStyle(); }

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
