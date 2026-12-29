package dev.vibe.launcher.game;

/** The extensions published with every Vibe build for Fabric 26.4 and downloaded while they are switched on. */
public enum PublishedExtension {
    GAMBLING("gambling", "Gambling-Extension", "Gambling", true, "The casino with its slots, and the CounterStrike hand animations with knives, guns and skins."),
    GTA("gta", "Gta-Extension", "Gta", true, "GTA7 and GTA8: Los Vibes."),
    BATTLEFRONT("battlefront3", "Battlefront 3-Extension", "Battlefront3", true, "Battlefront 3 with its heroes, vehicles and maps."),
    BROWSER("browser", "Browser-Extension", "Browser", true, "A web browser with uBlock Origin that also plays videos in the HUD. It downloads Firefox when you first use it."),
    COSMETIC("cosmetica", "Cosmetic-Extension", "Cosmetic", true, "Cosmetica accessories and the Cosmetic Editor. CustomCosmetics is included in Vibe."),
    CLICKGUI("clickgui", "ClickGUI-Extension", "ClickGUI", true, "The ClickGUI themes Futuristic, NeverLose, Xanax, PacketV3, SuizideX, Wurst, Diablo, Fan and Codex."),
    CUSTOM_MODELS("custommodels", "Custommodelrender-Extension", "Custommodelrender", true, "Your own player and item models. Put them into config/vibe/models."),
    LEGACY_AI_AURA("legacyaiaura", "LegacyAIAuraTesting-Extension", "LegacyAIAuraTesting", false, "The older AIAura and AIAuraV2 modules for testing."),
    LOCAL_GRIM("localgrim", "LocalGrim", "LocalGrim", false, "Runs the Grim anticheat on your own packets and shows its flags in chat."),
    EXAMPLE("example", "Example extension", "Example", false, "The Test module for extension developers.");

    public final String id, label, description;
    /** Whether a new profile has it switched on. */
    public final boolean standard;
    private final String assetName;

    PublishedExtension(String id, String label, String assetName, boolean standard, String description) {
        this.id = id;
        this.label = label;
        this.assetName = assetName;
        this.standard = standard;
        this.description = description;
    }

    /** Start of the published file name, for example {@code Vibe-Gta-Fabric-26.4-}. */
    public String jarPrefix() { return "Vibe-" + assetName + "-Fabric-26.4-"; }

    /** The launcher's own copy in {@code extensions-jar}. A JAR the user added under another name stays theirs. */
    public String managedJar() { return jarPrefix() + "Launcher.jar"; }

    public boolean matches(String fileName) { return fileName.startsWith(jarPrefix()) && fileName.endsWith(".jar"); }

    public static PublishedExtension byId(String id) {
        for (PublishedExtension extension : values()) if (extension.id.equals(id)) return extension;
        return null;
    }

    public static PublishedExtension byJar(String fileName) {
        for (PublishedExtension extension : values()) if (extension.matches(fileName)) return extension;
        return null;
    }
}
