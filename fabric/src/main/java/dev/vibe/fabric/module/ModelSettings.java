package dev.vibe.fabric.module;

import dev.vibe.setting.*;
import java.util.Arrays;

public final class ModelSettings extends VisualSettings {
    public static final String SWORDS = "Swords";
    public static final String PLAYER_MODEL = "Player Model";
    private static final String DEFAULT_SWORD = "Karambit Knife Freehand";
    private static final String DEFAULT_PLAYER = "First order trooper Rigged and textured";

    public final dev.vibe.model.ModelCatalog catalog = new dev.vibe.model.ModelCatalog(null);
    public final MultiSelectSetting modes = addSetting(new MultiSelectSetting("Modes",
            Arrays.asList(SWORDS, PLAYER_MODEL), Arrays.asList(SWORDS, PLAYER_MODEL)));

    public final ModeSetting swordModel = addSetting(new ModeSetting("Sword Model", DEFAULT_SWORD,
            () -> modes.isSelected(SWORDS), choices(true)));
    public final BooleanSetting perSword = addSetting(new BooleanSetting("Per Sword Models", false, () -> modes.isSelected(SWORDS)));
    public final ModeSetting[] swordModels = {
        swordChoice("Wooden Sword"), swordChoice("Stone Sword"), swordChoice("Iron Sword"), swordChoice("Golden Sword"), swordChoice("Diamond Sword")
    };
    public final BooleanSetting inventorySwords = addSetting(new BooleanSetting("Inventory and Hotbar", false, () -> modes.isSelected(SWORDS)));
    public final NumberSetting swordScale = addSetting(new NumberSetting("Sword Scale", 1.0D, 0.2D, 3.0D, 0.05D,
            () -> modes.isSelected(SWORDS)));
    public final MultiSelectSetting swordViews = addSetting(new MultiSelectSetting("Sword Views",
            Arrays.asList("First Person", "Third Person", "Other Players"),
            Arrays.asList("First Person", "Third Person", "Other Players"), () -> modes.isSelected(SWORDS)));
    public final BooleanSetting enchantGlint = addSetting(new BooleanSetting("Enchant Glint", true,
            () -> modes.isSelected(SWORDS)));
    public final BooleanSetting reverseBlade = addSetting(new BooleanSetting("Reverse Blade", false,
            () -> modes.isSelected(SWORDS)));
    public final BooleanSetting flipBlade = addSetting(new BooleanSetting("Flip Blade", false,
            () -> modes.isSelected(SWORDS)));
    public final NumberSetting swordRotateX = addSetting(new NumberSetting("Sword Rotate X", 0.0D, -180.0D, 180.0D, 5.0D,
            () -> modes.isSelected(SWORDS)));
    public final NumberSetting swordRotateY = addSetting(new NumberSetting("Sword Rotate Y", 0.0D, -180.0D, 180.0D, 5.0D,
            () -> modes.isSelected(SWORDS)));
    public final NumberSetting swordRotateZ = addSetting(new NumberSetting("Sword Rotate Z", 0.0D, -180.0D, 180.0D, 5.0D,
            () -> modes.isSelected(SWORDS)));
    public final NumberSetting swordOffsetX = addSetting(new NumberSetting("Sword Offset X", 0.0D, -1.0D, 1.0D, 0.01D,
            () -> modes.isSelected(SWORDS)));
    public final NumberSetting swordOffsetY = addSetting(new NumberSetting("Sword Offset Y", 0.0D, -1.0D, 1.0D, 0.01D,
            () -> modes.isSelected(SWORDS)));
    public final NumberSetting swordOffsetZ = addSetting(new NumberSetting("Sword Offset Z", 0.0D, -1.0D, 1.0D, 0.01D,
            () -> modes.isSelected(SWORDS)));

    public final ModeSetting playerModel = addSetting(new ModeSetting("Character Model", DEFAULT_PLAYER,
            () -> modes.isSelected(PLAYER_MODEL), choices(false)));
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


    private String[] choices(boolean swords) {
        return catalog.entries(swords ? dev.vibe.model.ModelKind.SWORDS : dev.vibe.model.ModelKind.PLAYERS)
                .stream().filter(entry -> entry.downloadable).map(entry -> entry.name).toArray(String[]::new);
    }

    private ModeSetting swordChoice(String name) {
        return addSetting(new ModeSetting(name, "Global", () -> modes.isSelected(SWORDS) && perSword.isEnabled(),
                variants(java.util.List.of(choices(true))).toArray(String[]::new)));
    }

    private static java.util.List<String> variants(java.util.List<String> names) {
        var list = new java.util.ArrayList<>(java.util.List.of("Global", "Vanilla"));
        list.addAll(names);
        return list;
    }

    public void enable(boolean swords, boolean enabled) {
        String mode = swords ? SWORDS : PLAYER_MODEL;
        if (modes.isSelected(mode) != enabled) modes.toggle(mode);
    }

    public void refresh(boolean swords, java.util.List<String> files) {
        var names = new java.util.ArrayList<>(java.util.List.of(choices(swords)));
        for (String file : files) if (!names.contains(file)) names.add(file);
        (swords ? swordModel : playerModel).replaceModes(names);
        if (swords) for (var option : swordModels) option.replaceModes(variants(names));
    }
}
