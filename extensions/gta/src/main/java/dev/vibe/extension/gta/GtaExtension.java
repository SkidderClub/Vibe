package dev.vibe.extension.gta;

import dev.vibe.fabric.arcade.ArcadeScreen;
import dev.vibe.fabric.extension.ExtensionContext;
import dev.vibe.fabric.extension.VibeExtension;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.game.gta.Gta7Gui;
import dev.vibe.game.gta8.Gta8Gui;
import dev.vibe.game.gta8.Gta8Settings;
import java.util.List;

/** GTA7 and GTA8, played in Vibe's arcade screen. */
public final class GtaExtension implements VibeExtension {
    @Override public void initialize(ExtensionContext context) {
        var gta7 = context.registerModule(new Module("GTA7", "Meme",
                "A 3D first-person city with police, traffic and permanent upgrades", null, List.of()), "rewound_pit");
        context.registerScreen(gta7, parent -> new ArcadeScreen(gta7, Gta7Gui::new));
        ArcadeScreen.statistics().show("gtaKills", "GTA7 kills");
        var settings = new Gta8Settings();
        context.registerModule(settings.module, gta7.key());
        context.registerScreen(settings.module, parent -> new ArcadeScreen(settings.module, () -> new Gta8Gui(settings)));
    }
}
