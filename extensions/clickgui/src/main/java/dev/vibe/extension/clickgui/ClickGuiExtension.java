package dev.vibe.extension.clickgui;

import dev.vibe.fabric.extension.ExtensionContext;
import dev.vibe.fabric.extension.VibeExtension;

/** Nine more ClickGUI themes. */
public final class ClickGuiExtension implements VibeExtension {
    @Override public void initialize(ExtensionContext context) {
        var modules = context.getModules();
        var settings = new ThemeSettings(modules.theme);
        context.registerOptions(modules.clickGui, modules.augustusAlpha, settings.packet());
        context.registerOptions(modules.clickGui, modules.novolineGlow, settings.suizide());
        context.registerClickTheme("Futuristic", "Skeet", FuturisticDesign::new);
        context.registerClickTheme("NeverLose", "Futuristic", NeverloseDesign::new);
        context.registerClickTheme("Xanax", "Augustus Latest", XanaxDesign::new);
        context.registerClickTheme("PacketV3", "Xanax", () -> new PacketDesign(settings));
        context.registerClickTheme("SuizideX", "Novoline", () -> new SuizideDesign(settings));
        context.registerClickTheme("Wurst", "Lavalamp", WurstDesign::new);
        context.registerClickTheme("Diablo", "Wurst", DiabloDesign::new);
        context.registerClickTheme("Fan", "Adjust", FanDesign::new);
        context.registerClickTheme("Codex", "Fan", CodexDesign::new);
    }
}
