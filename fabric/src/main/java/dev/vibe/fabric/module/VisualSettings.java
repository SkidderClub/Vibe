package dev.vibe.fabric.module;

import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.setting.Setting;
import java.util.ArrayList;
import java.util.List;

/** Keep the Legacy settings, including their ranges and visibility rules, live in Fabric. */
public abstract class VisualSettings {
    private final List<Option> options = new ArrayList<>();

    protected final <T extends Setting<?>> T addSetting(T setting) {
        options.add(Option.legacy(setting));
        return setting;
    }

    protected final Option addOption(Option option) {
        options.add(option);
        return option;
    }

    protected final Module module(String name, String description, Option... extra) {
        options.addAll(List.of(extra));
        return new Module(name, "Visual", description, Option.toggle("Enabled", false), new java.util.concurrent.CopyOnWriteArrayList<>(options));
    }
}
