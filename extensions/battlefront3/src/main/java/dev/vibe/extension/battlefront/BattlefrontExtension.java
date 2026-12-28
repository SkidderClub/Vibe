package dev.vibe.extension.battlefront;

import dev.vibe.fabric.arcade.ArcadeScreen;
import dev.vibe.fabric.extension.ExtensionContext;
import dev.vibe.fabric.extension.VibeExtension;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.game.battlefront.Battlefront3Gui;
import java.util.List;

/** Battlefront 3, played in Vibe's arcade screen. */
public final class BattlefrontExtension implements VibeExtension {
    @Override public void initialize(ExtensionContext context) {
        var module = context.registerModule(new Module("Battlefront 3", "Meme",
                "Command a Star Wars army across Geonosis and Endor; earn credits and upgrade your forces", null, List.of()), "rewound_pit");
        context.registerScreen(module, parent -> new ArcadeScreen(module, Battlefront3Gui::new));
        ArcadeScreen.statistics().show("battlefrontKills", "Battlefront 3 kills");
    }
}
