package dev.vibe.gambling;

import dev.vibe.fabric.extension.ExtensionContext;
import dev.vibe.fabric.extension.VibeExtension;
import dev.vibe.fabric.extension.WeaponCollection;
import dev.vibe.fabric.module.Modules.Module;
import java.util.List;

/** The Slots casino and the weapons and gloves it pays out. CustomModelRenderer shows them in the game. */
public final class GamblingExtension implements VibeExtension {
    @Override public void initialize(ExtensionContext context) {
        CasinoRenderer.register();
        WeaponViewer.register();
        var slots = context.registerModule(new Module("Slots", "Meme", "Adult-only virtual arcade with local encrypted Vibe Tokens",
                null, List.of()), "rewound_pit");
        context.registerScreen(slots, SlotsScreen::new);

        var weapons = WeaponSettings.INSTANCE;
        weapons.offerSkins(SlotsScreen.wonSkins());
        context.registerService(WeaponCollection.class, weapons);
        context.onTickEnd(client -> {
            KnifeView.tick(client);
            GunView.tick(client);
        });
    }
}
