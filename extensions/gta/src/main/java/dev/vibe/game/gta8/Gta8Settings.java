package dev.vibe.game.gta8;

import dev.vibe.fabric.module.Modules;
import dev.vibe.setting.BooleanSetting;
import dev.vibe.setting.ModeSetting;
import dev.vibe.setting.NumberSetting;
import dev.vibe.setting.Setting;
import java.util.ArrayList;
import java.util.List;

public final class Gta8Settings {
    private final List<Modules.Option> options = new ArrayList<>();
    private <T extends Setting<?>> T addSetting(T setting) {
        options.add(Modules.Option.legacy(setting));
        return setting;
    }

    public final ModeSetting graphics = addSetting(new ModeSetting("Graphics", "High", "Low", "Medium", "High", "Ultra"));
    public final NumberSetting renderScale = addSetting(new NumberSetting("Render Scale", 100, 50, 200, 5));
    public final ModeSetting density = addSetting(new ModeSetting("Traffic Density", "Medium", "Low", "Medium", "High", "Very High"));
    public final BooleanSetting bloom = addSetting(new BooleanSetting("Bloom", true));
    public final BooleanSetting antialiasing = addSetting(new BooleanSetting("FXAA", true));
    public final BooleanSetting sound = addSetting(new BooleanSetting("Game Audio", true));
    public final Modules.Module module = new Modules.Module("GTA8","Meme","Los Vibes: a realistic open city with driving physics, traffic, police, weather and a shader renderer",null,List.copyOf(options));
    public int qualityLevel() {
        String g = graphics.getValue();
        return "Low".equals(g) ? 0 : "Medium".equals(g) ? 1 : "Ultra".equals(g) ? 3 : 2;
    }
    public int densityLevel() {
        String d = density.getValue();
        return "Low".equals(d) ? 0 : "High".equals(d) ? 2 : "Very High".equals(d) ? 3 : 1;
    }
}
