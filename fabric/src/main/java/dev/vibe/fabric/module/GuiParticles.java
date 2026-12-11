package dev.vibe.fabric.module;

import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.setting.ColorSetting;
import java.util.List;

public final class GuiParticles {
    public final Option targets = Option.multi("Show In",
            List.of("ClickGUI", "Inventory", "Inventory Editor", "Friend Editor", "Config Editor", "Keybind Editor",
                    "ESP Editor", "NES Emulator", "Cosmetics Editor", "GTA7", "Meme Games", "Chest", "Escape",
                    "Anvil", "Dropper", "Thrower", "Other"), List.of("ClickGUI"));
    public final Option modes = Option.multi("Modes", List.of("Dots", "Stars", "Balls", "Hearts", "Cross", "Snowflake"),
            List.of("Dots"));
    public final Option count = Option.number("Count", 52, 8, 500, 1);
    public final Option speed = Option.decimal("Speed", 1.35, .1, 8, .05);
    public final Option force = Option.decimal("Mouse Force", 3, .1, 16, .05);
    public final Option primary = Option.legacy(new ColorSetting("Primary Color", 0xd82de2c2));
    public final Option secondary = Option.legacy(new ColorSetting("Secondary Color", 0xd8a855f7));
    public final Module module = Modules.toggle("Particles", "Client", "Interactive ambient particles in selected GUIs", false,
            targets, modes, count, speed, force, primary, secondary);
}
