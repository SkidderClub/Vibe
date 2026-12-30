package dev.vibe.extension.custommodels;

import dev.vibe.fabric.extension.WeaponCollection;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.module.VisualSettings;
import dev.vibe.model.CustomModelManager;
import dev.vibe.model.ModelKind;
import dev.vibe.setting.*;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class ModelSettings extends VisualSettings {
    public static final String SWORDS = "Swords";
    public static final String PLAYER_MODEL = "Player Model";
    static final String SLOTS = "Slots", CUSTOM = "Custom";
    private static final String DEFAULT_SWORD = "Karambit Knife Freehand";
    private static final String DEFAULT_PLAYER = "First order trooper Rigged and textured";

    private final CustomModelManager<?> manager;
    /** The collection of the Gambling extension, or null without it. Swords use own models then. */
    WeaponCollection weapons;

    public ModelSettings(CustomModelManager<?> manager) {
        this.manager = manager;
        super();
    }

    public final MultiSelectSetting modes = addSetting(new MultiSelectSetting("Modes",
            Arrays.asList(SWORDS, PLAYER_MODEL), Arrays.asList(SWORDS, PLAYER_MODEL)));

    /** Slots shows what was won in the casino, Custom a model of your own. */
    public final ModeSetting skins = addSetting(new ModeSetting("Weapon Skins", SLOTS, () -> weapons != null && modes.isSelected(SWORDS), SLOTS, CUSTOM));

    public final ModeSetting swordModel = addSetting(new ModeSetting("Sword Model", DEFAULT_SWORD,
            () -> custom(), choices(ModelKind.SWORDS)));
    public final BooleanSetting perSword = addSetting(new BooleanSetting("Per Sword Models", false, () -> custom()));
    public final ModeSetting[] swordModels = {
        swordChoice("Wooden Sword"), swordChoice("Stone Sword"), swordChoice("Iron Sword"), swordChoice("Golden Sword"), swordChoice("Diamond Sword")
    };
    public final BooleanSetting inventorySwords = addSetting(new BooleanSetting("Inventory and Hotbar", false, () -> custom()));
    public final NumberSetting swordScale = addSetting(new NumberSetting("Sword Scale", 1.0D, 0.2D, 3.0D, 0.05D,
            () -> custom()));
    public final MultiSelectSetting swordViews = addSetting(new MultiSelectSetting("Sword Views",
            Arrays.asList("First Person", "Third Person", "Other Players"),
            Arrays.asList("First Person", "Third Person", "Other Players"), () -> custom()));
    public final BooleanSetting enchantGlint = addSetting(new BooleanSetting("Enchant Glint", true,
            () -> custom()));
    public final BooleanSetting reverseBlade = addSetting(new BooleanSetting("Reverse Blade", false,
            () -> custom()));
    public final BooleanSetting flipBlade = addSetting(new BooleanSetting("Flip Blade", false,
            () -> custom()));
    public final NumberSetting swordRotateX = addSetting(new NumberSetting("Sword Rotate X", 0.0D, -180.0D, 180.0D, 5.0D,
            () -> custom()));
    public final NumberSetting swordRotateY = addSetting(new NumberSetting("Sword Rotate Y", 0.0D, -180.0D, 180.0D, 5.0D,
            () -> custom()));
    public final NumberSetting swordRotateZ = addSetting(new NumberSetting("Sword Rotate Z", 0.0D, -180.0D, 180.0D, 5.0D,
            () -> custom()));
    public final NumberSetting swordOffsetX = addSetting(new NumberSetting("Sword Offset X", 0.0D, -1.0D, 1.0D, 0.01D,
            () -> custom()));
    public final NumberSetting swordOffsetY = addSetting(new NumberSetting("Sword Offset Y", 0.0D, -1.0D, 1.0D, 0.01D,
            () -> custom()));
    public final NumberSetting swordOffsetZ = addSetting(new NumberSetting("Sword Offset Z", 0.0D, -1.0D, 1.0D, 0.01D,
            () -> custom()));

    public final ModeSetting playerModel = addSetting(new ModeSetting("Character Model", DEFAULT_PLAYER,
            () -> modes.isSelected(PLAYER_MODEL), choices(ModelKind.PLAYERS)));
    public final NumberSetting playerScale = addSetting(new NumberSetting("Player Scale", 1.0D, 0.25D, 3.0D, 0.05D,
            () -> modes.isSelected(PLAYER_MODEL)));
    public final MultiSelectSetting playerTargets = addSetting(new MultiSelectSetting("Player Targets",
            Arrays.asList("Self", "Friends", "Others"), Arrays.asList("Self"), () -> modes.isSelected(PLAYER_MODEL)));
    public final BooleanSetting animateLimbs = addSetting(new BooleanSetting("Animate Limbs", true,
            () -> modes.isSelected(PLAYER_MODEL)));
    public final BooleanSetting fixPose = addSetting(new BooleanSetting("Fix T-Pose", true,
            () -> modes.isSelected(PLAYER_MODEL)));
    public final BooleanSetting hideArmor = addSetting(new BooleanSetting("Hide Armor", true,
            () -> modes.isSelected(PLAYER_MODEL)));
    public final BooleanSetting hideCape = addSetting(new BooleanSetting("Hide Minecraft Cape", false));
    public final BooleanSetting modelDefaults = addSetting(new BooleanSetting("Tested Model Defaults", true, () -> modes.isSelected(PLAYER_MODEL)));
    public final NumberSetting playerRotation = addSetting(new NumberSetting("Player Rotation", 0.0D, -180.0D, 180.0D, 15.0D,
            () -> modes.isSelected(PLAYER_MODEL)));

    public final ModeSetting detailLimit = addSetting(new ModeSetting("Detail Limit", "60k",
            "10k", "25k", "60k", "120k", "250k"));
    public final ModeSetting textureSize = addSetting(new ModeSetting("Texture Size", "1024", "256", "512", "1024", "2048"));
    public final NumberSetting lodDistance = addSetting(new NumberSetting("LOD Distance", 24.0D, 4.0D, 128.0D, 4.0D,
            () -> modes.isSelected(PLAYER_MODEL)));
    public final BooleanSetting openFolder = addSetting(new BooleanSetting("Open Folder", false));
    public final BooleanSetting reloadModels = addSetting(new BooleanSetting("Reload Models", false));

    public final Module module = module("CustomModelRenderer", "Weapons and gloves won in Slots, or your own 3D models for swords and players");

    private String[] choices(ModelKind kind) { return manager.choices(kind).toArray(String[]::new); }

    private ModeSetting swordChoice(String name) {
        return addSetting(new ModeSetting(name, "Global", () -> custom() && perSword.isEnabled(),
                variants(manager.choices(ModelKind.SWORDS)).toArray(String[]::new)));
    }

    private static List<String> variants(List<String> names) {
        var list = new ArrayList<>(List.of("Global", "Vanilla"));
        list.addAll(names);
        return list;
    }

    public ModeSetting selection(ModelKind kind) { return kind == ModelKind.SWORDS ? swordModel : playerModel; }

    private boolean custom() { return modes.isSelected(SWORDS) && (weapons == null || skins.is(CUSTOM)); }
    private boolean slots() { return modes.isSelected(SWORDS) && weapons != null && skins.is(SLOTS); }

    /** Lists the settings of the collection behind the choice between Slots and Custom. */
    List<Option> connect(WeaponCollection collection) {
        weapons = collection;
        return collection.connect(new WeaponCollection.Host() {
            @Override public boolean selected() { return slots(); }
            @Override public boolean active() { return module.active() && slots(); }
            @Override public void show() {
                // Putting on a skin must not bring up a player model nobody asked for.
                if (!module.active()) modes.setValue(java.util.Set.of(SWORDS));
                else if (!modes.isSelected(SWORDS)) modes.toggle(SWORDS);
                skins.setValue(SLOTS);
                module.enabled().set("On");
            }
        });
    }
    Option skinsOption() { return module.options().stream().filter(option -> option.label().equals("Weapon Skins")).findFirst().orElseThrow(); }

    public void enable(ModelKind kind, boolean enabled) {
        if (kind == ModelKind.SWORDS) {
            if (!enabled && slots()) return;
            skins.setValue(CUSTOM);
        }
        String mode = mode(kind);
        if (modes.isSelected(mode) != enabled) modes.toggle(mode);
    }

    public boolean shows(ModelKind kind) { return module.active() && (kind == ModelKind.SWORDS ? custom() : modes.isSelected(PLAYER_MODEL)); }
    private static String mode(ModelKind kind) { return kind == ModelKind.SWORDS ? SWORDS : PLAYER_MODEL; }

    /** Offers what the folders and the catalogue hold now. */
    public void refresh() {
        for (ModelKind kind : ModelKind.values()) {
            var names = manager.choices(kind);
            if (!names.isEmpty() && !names.equals(selection(kind).getModes())) selection(kind).replaceModes(names);
        }
        var names = variants(manager.choices(ModelKind.SWORDS));
        for (var option : swordModels) if (!names.equals(option.getModes())) option.replaceModes(names);
    }

    int triangles() { return Integer.parseInt(detailLimit.getValue().replace("k", "000")); }
    int texture() { return Integer.parseInt(textureSize.getValue()); }
}
