package dev.vibe.fabric.module;

import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.setting.Setting;
import java.util.ArrayList;
import java.util.List;

/** Keep the Legacy settings, including their ranges and visibility rules, live in Fabric. */
abstract class VisualSettings {
    private final List<Option> options = new ArrayList<>();

    protected final <T extends Setting<?>> T addSetting(T setting) {
        options.add(Option.legacy(setting));
        return setting;
    }

    protected final void addOption(Option option) { options.add(option); }

    final Module module(String name, String description, Option... extra) {
        options.addAll(List.of(extra));
        return VisualModules.visual(name, description, options.toArray(Option[]::new));
    }
}
