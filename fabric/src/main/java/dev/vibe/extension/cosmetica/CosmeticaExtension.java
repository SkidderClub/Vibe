package dev.vibe.extension.cosmetica;

import dev.vibe.cosmetic.*;
import dev.vibe.fabric.FriendRoster;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.extension.*;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;

public final class CosmeticaExtension implements VibeExtension {
    @Override public void initialize(ExtensionContext context) {
        var presets = context.registerService(CosmeticPresetManager.class,
                new CosmeticPresetManager(context.getGameDirectory().resolve("config").toFile()));
        var catalog = context.registerService(CosmeticaCatalogService.class, new CosmeticaCatalogService());
        var cosmetics = context.registerModule(new Module("Cosmetics", "Visual", "Render local and friend presets",
                Option.toggle("Enabled", false), List.of()));
        var editor = context.registerModule(new Module("Cosmetics Editor", "Client", "Browse accessories and capes",
                Option.toggle("Enabled", false), List.of()));
        var renderer = new OutfitRenderer(presets, catalog, cosmetics);
        context.registerService(AvatarLayer.class, renderer);
        context.registerService(PlayerSkinProvider.class, renderer);
        context.registerService(FriendProfileProvider.class, new FriendProfileProvider() {
            public String name(FriendRoster.Friend friend) {
                var preset = presets.findById(friend.cosmeticPreset());
                return preset == null ? "None" : preset.getName();
            }
            public void cycle(FriendRoster.Friend friend, boolean backwards) {
                try {
                    VibeFabric.FRIENDS.setCosmeticPreset(friend.name(), presets.cycleId(friend.cosmeticPreset(), backwards));
                } catch (IOException e) { throw new UncheckedIOException(e); }
            }
        });
        context.onTickEnd(client -> {
            if (!editor.active()) return;
            editor.enabled().set("Off");
            client.gui.setScreen(new dev.vibe.fabric.screen.CosmeticsEditorScreen(client.gui.screen(), presets, catalog, renderer));
        });
        context.onShutdown(catalog::close);
    }
}
