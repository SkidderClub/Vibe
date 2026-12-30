package dev.vibe.extension.custommodels;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.vibe.fabric.extension.CustomModelRenderer;
import dev.vibe.fabric.extension.ExtensionContext;
import dev.vibe.fabric.extension.VibeExtension;
import dev.vibe.fabric.extension.WeaponCollection;
import dev.vibe.model.ModelFiles;
import java.util.List;
import java.util.Locale;

/** Shows the weapons won in Slots, or replaces swords and player models with models from disk or from Sketchfab. */
public final class CustomModelsExtension implements VibeExtension {
    static final List<String> SELECTIONS = List.of("Sword Model", "Character Model",
            "Wooden Sword", "Stone Sword", "Iron Sword", "Golden Sword", "Diamond Sword");

    @Override public void initialize(ExtensionContext context) {
        var models = new FabricModels(context.getGameDirectory().resolve("config").resolve("vibe").resolve("models"), context.getGameDirectory().resolve("vibe").resolve("models"));
        context.onShutdown(models::close);
        var module = context.registerModule(models.settings.module, "customcosmetics");
        context.registerScreen(module, parent -> new ModelsScreen(parent, models));
        context.registerService(CustomModelRenderer.class, models);
        context.registerCommand(new ModelCommand(models));
        context.registerMigration(module, CustomModelsExtension::migrate, "Modes", "Swords", "Sword file", "Player file",
                "Player model", "Sword scale", "Inventory and dropped items", "Other players",
                "Sword Model", "Character Model", "Wooden Sword", "Stone Sword", "Iron Sword", "Golden Sword", "Diamond Sword");
        context.whenService(WeaponCollection.class, weapons -> {
            context.registerOptions(module, models.settings.skinsOption(), models.settings.connect(weapons));
        });
        context.onTickEnd(models::tick);
    }

    static JsonObject migrate(JsonObject old) {
        var settings = old;
        if (!old.has("Modes") && (old.has("Swords") || old.has("Sword file"))) {
            settings = old.deepCopy();
            var modes = new JsonArray();
            String sword = text(old, "Sword file", ""), avatar = text(old, "Player file", "");
            if (on(old, "Swords", true) && !sword.isBlank()) modes.add("Swords");
            if (on(old, "Player model", true) && !avatar.isBlank()) modes.add("Player Model");
            settings.add("Modes", modes);
            if (!sword.isBlank()) settings.addProperty("Sword Model", sword);
            if (!avatar.isBlank()) settings.addProperty("Character Model", avatar);
            double scale;
            try { scale = Double.parseDouble(text(old, "Sword scale", "100")) / 100; }
            catch (NumberFormatException damaged) { scale = 1; }
            settings.addProperty("Sword Scale", scale);
            settings.addProperty("Inventory and Hotbar", on(old, "Inventory and dropped items", false));
            settings.addProperty("Player Targets", on(old, "Other players", false) ? "Self,Friends,Others" : "Self");
        }
        // Until 28 December 2026 a file was selected with its extension.
        for (String label : SELECTIONS) {
            String saved = text(settings, label, ""), lower = saved.toLowerCase(Locale.ROOT);
            if (!lower.endsWith(ModelFiles.ARCHIVE_EXTENSION) && ModelFiles.MODEL_EXTENSIONS.stream().noneMatch(lower::endsWith)) continue;
            if (settings == old) settings = old.deepCopy();
            settings.addProperty(label, saved.substring(0, saved.lastIndexOf('.')));
        }
        return settings;
    }

    private static String text(JsonObject settings, String key, String fallback) {
        JsonElement value = settings.get(key);
        return value instanceof JsonPrimitive ? value.getAsString() : fallback;
    }

    private static boolean on(JsonObject settings, String key, boolean fallback) {
        String value = text(settings, key, Boolean.toString(fallback));
        return "On".equalsIgnoreCase(value) || Boolean.parseBoolean(value);
    }
}
