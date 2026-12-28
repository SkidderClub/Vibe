package dev.vibe.gambling;

import com.google.gson.JsonObject;
import dev.vibe.fabric.extension.ExtensionContext;
import dev.vibe.fabric.extension.VibeExtension;
import dev.vibe.fabric.module.Modules.Module;
import java.util.List;

/** The Slots casino and the CounterStrike weapons whose skins it pays out. */
public final class GamblingExtension implements VibeExtension {
    @Override public void initialize(ExtensionContext context) {
        CasinoRenderer.register();
        var slots = context.registerModule(new Module("Slots", "Meme", "Adult-only virtual arcade with local encrypted Vibe Tokens",
                null, List.of()), "rewound_pit");
        context.registerScreen(slots, SlotsScreen::new);

        var weapons = WeaponSettings.INSTANCE;
        var visuals = context.getModules().visuals;
        context.registerHeldStyle(weapons);
        context.registerOptions(visuals.animations, visuals.animation.styleOption("Other"), weapons.options);
        context.registerMigration(visuals.animations, GamblingExtension::migrate, "Knife Skin");
        weapons.offerSkins(SlotsScreen.wonSkins());
        context.onTickEnd(client -> {
            KnifeView.tick(client);
            GunView.tick(client);
        });
    }

    /** One skin used to count for all knives. */
    static JsonObject migrate(JsonObject old) {
        if (!old.has("Knife Skin")) return old;
        var settings = old.deepCopy();
        for (var knife : KnifeType.values()) {
            String own = knife.label() + " Skin";
            if (!settings.has(own)) settings.add(own, old.get("Knife Skin"));
        }
        return settings;
    }
}
