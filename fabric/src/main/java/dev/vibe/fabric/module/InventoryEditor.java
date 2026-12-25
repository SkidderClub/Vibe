package dev.vibe.fabric.module;

import static dev.vibe.inventory.InventorySlots.MUSIC_RULE_VERSION;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.inventory.InventorySlots;
import dev.vibe.setting.ColorSetting;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;

public final class InventoryEditor {
    public enum Type {
        SWORD("Sword", Items.DIAMOND_SWORD, false),
        PICKAXE("Pickaxe", Items.DIAMOND_PICKAXE, false),
        AXE("Axe", Items.DIAMOND_AXE, false),
        SHOVEL("Shovel", Items.DIAMOND_SHOVEL, false),
        HOE("Hoe", Items.DIAMOND_HOE, false),
        ROD("Rod", Items.FISHING_ROD, false),
        BOW("Bow", Items.BOW, false),
        CROSSBOW("Crossbow", Items.CROSSBOW, false),
        DISK("Music Discs / Music Blocks", Items.MUSIC_DISC_13),
        BLOCK("Blocks", Items.OAK_PLANKS),
        STAIRS("Stairs", Items.OAK_STAIRS),
        SLAB("Slabs", Items.OAK_SLAB),
        FLOWER("Flowers", Items.POPPY),
        SAND("Falling Blocks", Items.SAND),
        BARRIER("Keep Free", Items.BARRIER),
        IGNORE("Ignore Slot", Items.PAPER),
        ARROW("Arrow", Items.ARROW),
        FIREBALL("Fireball", Items.FIRE_CHARGE),
        TNT("TNT", Items.TNT),
        SOUP("Soup", Items.MUSHROOM_STEW),
        HEAD("Head", Items.PLAYER_HEAD),
        GOLDEN_APPLE("Golden Apple", Items.GOLDEN_APPLE),
        FOOD("Food", Items.CARROT),
        HEALING_POTION("Healing Potion", Items.SPLASH_POTION),
        POTION("Buff Potion", Items.SPLASH_POTION),
        COMPASS("Compass", Items.COMPASS),
        ENDER_PEARL("Ender Pearl", Items.ENDER_PEARL),
        SNOWBALL("Snowballs/Eggs", Items.SNOWBALL),
        FLINT_STEEL("Flint & Steel", Items.FLINT_AND_STEEL),
        WATER_BUCKET("Water Bucket", Items.WATER_BUCKET),
        LAVA_BUCKET("Lava Bucket", Items.LAVA_BUCKET),
        SHIELD("Shield", Items.SHIELD),
        TOTEM("Totem of Undying", Items.TOTEM_OF_UNDYING),
        ROCKET("Firework Rocket", Items.FIREWORK_ROCKET),
        TORCH("Torch", Items.TORCH),
        COBWEB("Cobweb", Items.COBWEB),
        END_CRYSTAL("End Crystal", Items.END_CRYSTAL),
        OBSIDIAN("Obsidian", Items.OBSIDIAN),
        RESPAWN_ANCHOR("Respawn Anchor", Items.RESPAWN_ANCHOR),
        GLOWSTONE("Glowstone", Items.GLOWSTONE),
        ENDER_CHEST("Ender Chest", Items.ENDER_CHEST),
        EXPERIENCE_BOTTLE("Bottle o' Enchanting", Items.EXPERIENCE_BOTTLE),
        HELMET("Helmet", Items.DIAMOND_HELMET, false),
        CHESTPLATE("Chestplate", Items.DIAMOND_CHESTPLATE, false),
        LEGGINGS("Leggings", Items.DIAMOND_LEGGINGS, false),
        BOOTS("Boots", Items.DIAMOND_BOOTS, false),
        ELYTRA("Elytra", Items.ELYTRA, false);

        private final String label;
        private final Item item;
        private final boolean repeatable;

        Type(String label, Item item) { this(label, item, true); }
        Type(String label, Item item, boolean repeatable) { this.label = label; this.item = item; this.repeatable = repeatable; }
        public String label() { return label; }
        public boolean repeatable() { return repeatable; }
        public boolean hasStack() { return item.builtInRegistryHolder().areComponentsBound(); }

        public Identifier iconTexture() {
            String texture = switch (this) {
                case BLOCK, STAIRS, SLAB -> "block/oak_planks";
                case FLOWER -> "block/poppy";
                case COBWEB -> "block/cobweb";
                case SAND -> "block/sand";
                case TNT -> "block/tnt_side";
                case OBSIDIAN, ENDER_CHEST -> "block/obsidian";
                case RESPAWN_ANCHOR -> "block/respawn_anchor_side0";
                case GLOWSTONE -> "block/glowstone";
                case TORCH -> "block/torch";
                case SHIELD -> "gui/sprites/container/slot/shield";
                case BARRIER -> "item/barrier";
                case COMPASS -> "item/compass_16";
                case CROSSBOW -> "item/crossbow_standby";
                case HEALING_POTION, POTION -> "item/splash_potion";
                default -> "item/" + BuiltInRegistries.ITEM.getKey(item).getPath();
            };
            return Identifier.withDefaultNamespace("textures/" + texture + ".png");
        }

        public ItemStack stack() {
            return switch (this) {
                case HEALING_POTION -> PotionContents.createItemStack(item, Potions.HEALING);
                case POTION -> PotionContents.createItemStack(item, Potions.SWIFTNESS);
                default -> new ItemStack(item);
            };
        }
    }

    private final Option layout = Option.text("Layout Data", MUSIC_RULE_VERSION + "40=DISK").when(() -> false);
    final Option drawPosition = Option.toggle("Draw Position", true);
    final Option positionColor = Option.legacy(new ColorSetting("Position Color", 0xff2de2c2, drawPosition::on));
    public final Option emergencyTotem = Option.toggle("Offhand Totem Override", false);
    public final Option totemHealth = Option.decimal("Totem Health (HP)", 8, 1, 20, .5).when(emergencyTotem::on);
    public final Module module = new Module("Inventory Editor", "Client", "Arrange preferred inventory slots and the drop bin",
            null, List.of(layout, drawPosition, positionColor, emergencyTotem, totemHealth));

    private final BooleanSupplier autoTotem;

    InventoryEditor(BooleanSupplier autoTotem) { this.autoTotem = autoTotem; }

    public boolean offhandLocked() { return autoTotem.getAsBoolean(); }

    public InventorySlots<Type> effectiveLayout(net.minecraft.client.player.LocalPlayer player) {
        var result = layout();
        if (offhandLocked() || emergencyTotem.on() && player != null && player.getHealth() < totemHealth.decimal())
            result.set(InventorySlots.OFFHAND, Type.TOTEM);
        return result;
    }

    public InventorySlots<Type> layout() {
        String encoded = layout.value();
        var slots = InventorySlots.decode(encoded, Type.class, Type::repeatable);
        if (!encoded.startsWith(MUSIC_RULE_VERSION) && !slots.isAssigned(Type.DISK)) {
            for (int slot = 40; slot < 64; slot++) {
                if (slots.get(slot) != null) continue;
                slots.set(slot, Type.DISK);
                break;
            }
        }
        return slots;
    }

    public void save(InventorySlots<Type> slots) {
        layout.set(MUSIC_RULE_VERSION + slots.encode());
        VibeFabric.saveSettings();
    }
}
