package dev.vibe.fabric.module;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.resources.Identifier;
import net.minecraft.core.registries.BuiltInRegistries;

/** Knife signatures use registry IDs; @damage distinguishes creative item variants. */
public final class MurderWeapons {
    public static final String LEGACY_DEFAULTS = "iron_sword,stone_sword,golden_sword,diamond_sword,wooden_sword,shears";
    // All 47 skins in the supplied inventory screenshots, in screenshot order.
    public static final String DEFAULTS = String.join(",", Arrays.asList(
            "iron_sword", "chest", "ender_chest", "stone_sword", "iron_shovel", "stick", "wooden_axe",
            "wooden_sword", "deadbush", "reeds", "stone_shovel", "blaze_rod", "diamond_shovel", "quartz",
            "pumpkin_pie", "golden_pickaxe", "leather", "name_tag", "coal@0", "flint", "bone",
            "carrot", "golden_carrot", "cookie", "diamond_axe", "double_plant@4", "prismarine_shard", "cooked_beef",
            "netherbrick", "cooked_chicken", "record_blocks", "golden_hoe", "dye@4", "golden_sword", "diamond_sword",
            "diamond_hoe", "shears", "fish@1", "dye@1", "bread", "boat", "speckled_melon",
            "book", "sapling@3", "golden_axe", "diamond_pickaxe", "golden_shovel"));

    private MurderWeapons() { }

    public static Set<String> parse(String csv) {
        Set<String> result = new LinkedHashSet<String>();
        if (csv != null) for (String entry : csv.split(",")) {
            String key = normalize(entry);
            if (!key.isEmpty()) result.add(key);
        }
        return result;
    }

    public static String normalize(String value) {
        String key = value == null ? "" : value.trim().toLowerCase(Locale.ROOT).replace(' ', '_');
        if (key.startsWith("minecraft:")) key=key.substring(10);
        return switch(key) {
            case "deadbush" -> "dead_bush";
            case "reeds" -> "sugar_cane";
            case "coal@0" -> "coal";
            case "double_plant@4" -> "rose_bush";
            case "netherbrick" -> "nether_brick";
            case "record_blocks" -> "music_disc_blocks";
            case "dye@4" -> "lapis_lazuli";
            case "dye@1" -> "red_dye";
            case "fish@1" -> "salmon";
            case "boat" -> "oak_boat";
            case "speckled_melon" -> "glistering_melon_slice";
            case "sapling@3" -> "jungle_sapling";
            default -> key;
        };
    }

    public static boolean isLegacyDefault(String csv) { return parse(LEGACY_DEFAULTS).equals(parse(csv)); }

    public static String itemId(ItemStack stack) {
        return stack==null||stack.isEmpty()?"":normalize(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
    }
    public static boolean matches(Set<String> signatures,ItemStack stack) {
        return stack!=null&&!stack.isEmpty()&&signatures.contains(itemId(stack));
    }
    public static Set<String> defaults() { return Collections.unmodifiableSet(parse(DEFAULTS)); }
}
