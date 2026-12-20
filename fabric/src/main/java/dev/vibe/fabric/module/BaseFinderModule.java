package dev.vibe.fabric.module;

import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;

/** Settings and block classifications for BaseFinder's loaded-chunk survey. */
public final class BaseFinderModule {
    public enum Indicator {
        STORAGE("Storage", "#FFCA73"),
        WORKSTATIONS("Workstations", "#56D6EA"),
        REDSTONE("Redstone", "#FF6376"),
        LIGHTING("Lighting", "#FFF191"),
        CONSTRUCTION("Construction", "#88B7FF"),
        FARMS("Farms", "#7CE5A1"),
        TRANSPORT("Transport & portals", "#A9A1FF"),
        VALUABLES("Valuables", "#FF9FDF"),
        ENTITIES("Utility entities", "#F8B77E"),
        ACTIVITY("Recent block changes", "#FF8D69"),
        GEODES("Mature geodes", "#C486FF"),
        CUSTOM("Custom blocks", "#FFFFFF");

        public final String label, color;
        Indicator(String label, String color) {
            this.label = label;
            this.color = color;
        }

        boolean matches(String path) {
            return switch (this) {
                case STORAGE -> path.equals("chest") || path.endsWith("_chest") || path.equals("barrel")
                        || path.equals("shulker_box") || path.endsWith("_shulker_box") || path.equals("hopper")
                        || path.equals("chiseled_bookshelf") || path.equals("decorated_pot");
                case WORKSTATIONS -> Set.of("crafting_table", "furnace", "blast_furnace", "smoker", "brewing_stand",
                        "enchanting_table", "anvil", "chipped_anvil", "damaged_anvil", "smithing_table", "grindstone",
                        "stonecutter", "cartography_table", "loom", "fletching_table", "cauldron", "lectern").contains(path);
                case REDSTONE -> Set.of("redstone_wire", "repeater", "comparator", "observer", "piston", "sticky_piston",
                        "dispenser", "dropper", "crafter", "lever", "daylight_detector", "target", "tripwire_hook",
                        "note_block", "jukebox", "redstone_lamp", "redstone_torch", "redstone_wall_torch").contains(path);
                case LIGHTING -> Set.of("torch", "wall_torch", "soul_torch", "soul_wall_torch", "lantern",
                        "soul_lantern", "sea_lantern", "jack_o_lantern", "shroomlight", "candle").contains(path)
                        || path.endsWith("_candle");
                case CONSTRUCTION -> path.endsWith("_planks") || path.endsWith("_glass") || path.endsWith("_glass_pane")
                        || path.equals("glass") || path.equals("glass_pane") || path.endsWith("_concrete")
                        || path.endsWith("_bricks") || path.equals("bricks") || path.endsWith("_glazed_terracotta")
                        || path.endsWith("_door") || path.endsWith("_trapdoor") || path.endsWith("_bed")
                        || path.endsWith("_fence") || path.endsWith("_fence_gate") || path.endsWith("_carpet");
                case FARMS -> Set.of("farmland", "wheat", "carrots", "potatoes", "beetroots", "melon_stem",
                        "pumpkin_stem", "attached_melon_stem", "attached_pumpkin_stem", "nether_wart",
                        "cocoa", "sweet_berry_bush", "beehive", "composter").contains(path);
                case TRANSPORT -> path.equals("rail") || path.endsWith("_rail") || path.equals("ladder")
                        || path.equals("scaffolding") || path.equals("nether_portal") || path.equals("end_portal")
                        || path.endsWith("_sign");
                case VALUABLES -> Set.of("beacon", "conduit", "respawn_anchor", "lodestone", "diamond_block",
                        "emerald_block", "netherite_block", "gold_block", "iron_block", "heavy_core").contains(path);
                default -> false;
            };
        }
    }

    public final Option modes = Option.multi("Detection modes",
            Arrays.stream(Indicator.values()).map(i -> i.label).toList(),
            List.of(Indicator.STORAGE.label, Indicator.WORKSTATIONS.label, Indicator.REDSTONE.label,
                    Indicator.VALUABLES.label, Indicator.GEODES.label, Indicator.CUSTOM.label));
    public final Option range = Option.number("Horizontal range", 64, 16, 128, 16);
    public final Option height = Option.number("Vertical range", 96, 16, 192, 16);
    public final Option scanBudget = Option.number("Sections per tick", 12, 4, 32, 4);
    public final Option maxHighlights = Option.number("Max block highlights", 180, 20, 500, 20);
    public final Option exposedOnly = Option.toggle("Exposed only", false);
    public final Option labels = Option.toggle("Labels", true);
    public final Option maxLabels = Option.number("Max block labels", 24, 4, 80, 4).when(labels::on);
    public final Option tracers = Option.toggle("Tracers", false);
    public final Option utilityEntities = Option.multi("Entity types",
            List.of("Villagers", "Armor stands", "Item frames", "Minecarts", "Tamed animals"),
            List.of("Villagers", "Armor stands", "Item frames", "Minecarts", "Tamed animals"))
            .when(() -> enabled(Indicator.ENTITIES));
    public final Option activityLifetime = Option.number("Change lifetime (seconds)", 30, 5, 120, 5)
            .when(() -> enabled(Indicator.ACTIVITY));
    public final Option customBlocks = Option.text("Custom blocks", "", 262144).when(() -> false);
    public final Option blockStyles = Option.text("Block styles", "", 1048576).when(() -> false);
    public final Option exclusions = Option.edit("Excluded block IDs", "", 8192);
    public final Option natural = Option.toggle("Custom block colors", true).when(() -> enabled(Indicator.CUSTOM));
    public final Option geodeRadius = Option.number("Geode radius", 9, 4, 16, 1).when(() -> enabled(Indicator.GEODES));
    public final Option geodeMature = Option.number("Min mature crystals", 8, 1, 50, 1).when(() -> enabled(Indicator.GEODES));
    public final Option geodeRatio = Option.number("Min mature percent", 60, 10, 100, 5).when(() -> enabled(Indicator.GEODES));
    public final VisualModules.Paint paint = new VisualModules.Paint("BaseFinder",
            "Highlights possible base activity and mature amethyst geodes in loaded chunks.", "Cyan", true, "SMP");
    private final Map<Indicator, Option> colors = new EnumMap<>(Indicator.class);
    public final Module module;

    public BaseFinderModule() {
        var options = new ArrayList<>(List.of(modes, range, height, scanBudget, maxHighlights, exposedOnly,
                labels, maxLabels, tracers, exclusions, utilityEntities, activityLifetime, geodeRadius, geodeMature,
                geodeRatio, natural, customBlocks, blockStyles));
        options.addAll(List.of(paint.style, paint.throughWalls, paint.width, paint.opacity));
        for (Indicator indicator : Indicator.values()) {
            var color = Option.color(indicator.label + " color", indicator.color).when(() -> enabled(indicator));
            colors.put(indicator, color);
            options.add(color);
        }
        module = new Module(paint.module.legacyName(), "SMP", paint.module.description(), paint.module.enabled(),
                List.copyOf(options));
    }

    public boolean enabled(Indicator indicator) { return modes.selected(indicator.label); }
    public int color(Indicator indicator) { return colors.get(indicator).argb(); }

    public String selectionKey() { return modes.value() + "\n" + customBlocks.value() + "\n" + exclusions.value(); }

    public Map<Block, Indicator> selectedBlocks() {
        Set<Identifier> custom = identifiers(customBlocks.value());
        Set<Identifier> excluded = identifiers(exclusions.value());
        var selected = new HashMap<Block, Indicator>();
        for (Identifier id : BuiltInRegistries.BLOCK.keySet()) {
            Block block = BuiltInRegistries.BLOCK.getValue(id);
            if (excluded.contains(id) || block.defaultBlockState().isAir()) continue;
            if (enabled(Indicator.CUSTOM) && custom.contains(id)) {
                selected.put(block, Indicator.CUSTOM);
                continue;
            }
            if (!id.getNamespace().equals("minecraft")) continue;
            for (Indicator indicator : Indicator.values()) {
                if (enabled(indicator) && indicator.matches(id.getPath())) {
                    selected.put(block, indicator);
                    break;
                }
            }
        }
        return Map.copyOf(selected);
    }

    private static Set<Identifier> identifiers(String value) {
        var result = new HashSet<Identifier>();
        for (String token : value.split("[,;\\s]+")) {
            Identifier id = Identifier.tryParse(token.strip());
            if (id != null && !token.isBlank()) result.add(id);
        }
        return result;
    }
}
