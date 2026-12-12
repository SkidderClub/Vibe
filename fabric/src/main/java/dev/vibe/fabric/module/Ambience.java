package dev.vibe.fabric.module;

import dev.vibe.ambience.AmbienceSettings;
import dev.vibe.fabric.module.Modules.Option;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.multiplayer.ClientLevel;

/** Client-only Ambience controls, in the order used by the Legacy module. */
public final class Ambience {
    public static final String TIME = "Time", WEATHER = "Weather", FOG = "Fog", FIREFLIES = "Fireflies",
            MOON = "Custom Moon", SUN = "Custom Sun", STARS = "Shooting Stars", AURORA = "Polar Lights", SHINE = "Shine";

    public final Option effects = Option.multi("Effects", List.of(TIME, WEATHER, FOG, FIREFLIES, MOON, SUN, STARS, AURORA, SHINE), List.of(TIME));
    public final Option timeMode = Option.choice("Time Mode", "Custom", "None", "Normal", "Custom", "Dawn",
            "Day", "Noon", "Dusk", "Night", "Midnight", "Dynamic").when(() -> has(TIME));
    public final Option time = Option.number("Time", 6, 0, 24, 1).when(() -> has(TIME) && mode("Custom"));
    public final Option timeSpeed = Option.number("Time Speed", 150, 10, 500, 1).when(() -> has(TIME) && mode("Normal"));
    public final Option dynamicSpeed = Option.number("Dynamic Speed", 20, 1, 50, 1).when(() -> has(TIME) && mode("Dynamic"));
    public final Option weather = Option.choice("Weather Mode", "Sun", "Sun", "Rain", "Snow", "Thunder").when(() -> has(WEATHER));
    public final Option weatherStrength = Option.decimal("Weather Strength", 1, 0, 1, .01).when(() -> has(WEATHER) && !weather.value().equals("Sun"));
    public final dev.vibe.ambience.FogSettings fog;
    public final AmbienceSettings.Fireflies fireflies;
    public final AmbienceSettings.Celestial moon, sun;
    public final AmbienceSettings.ShootingStars stars;
    public final AmbienceSettings.Aurora aurora;
    public final AmbienceSettings.Shine shine;
    private final List<Option> options;
    private long animatedTime;
    private ClientLevel lastLevel;

    public Ambience() {
        var controls = new ArrayList<>(List.of(effects, timeMode, time, timeSpeed, dynamicSpeed, weather, weatherStrength));
        Consumer<dev.vibe.setting.Setting<?>> register = setting -> controls.add(Option.legacy(setting));
        fog = new dev.vibe.ambience.FogSettings(register, () -> has(FOG));
        fireflies = new AmbienceSettings.Fireflies(register, () -> has(FIREFLIES));
        moon = new AmbienceSettings.Celestial(register, () -> has(MOON), true);
        sun = new AmbienceSettings.Celestial(register, () -> has(SUN), false);
        stars = new AmbienceSettings.ShootingStars(register, () -> has(STARS));
        aurora = new AmbienceSettings.Aurora(register, () -> has(AURORA));
        shine = new AmbienceSettings.Shine(register, () -> has(SHINE));
        options = List.copyOf(controls);
    }

    public List<Option> options() { return options; }
    public boolean has(String effect) { return effects.selected(effect); }
    public boolean mode(String mode) { return timeMode.value().equals(mode); }
    public boolean timeActive() { return has(TIME) && !mode("None"); }
    public float rainStrength() { return weather.value().equals("Sun") ? 0f : (float)weatherStrength.decimal(); }

    public void tick(ClientLevel level, boolean active) {
        if (level == null || !active || !timeActive()) {
            lastLevel = null;
            return;
        }
        if (lastLevel != level) {
            animatedTime = Math.floorMod(level.getDefaultClockTime(), 24000L);
            lastLevel = level;
        }
        if (mode("Normal") || mode("Dynamic")) {
            int step = mode("Normal") ? timeSpeed.number() : dynamicSpeed.number();
            animatedTime = Math.floorMod(animatedTime + step, 24000L);
        } else animatedTime = ticks();
    }

    public long ticks() {
        return switch (timeMode.value()) {
            case "Dawn" -> 23041;
            case "Day" -> 2000;
            case "Noon" -> 6000;
            case "Dusk" -> 13050;
            case "Night" -> 16000;
            case "Midnight" -> 18000;
            case "Custom" -> time.number() * 1000L;
            default -> animatedTime;
        };
    }
}
