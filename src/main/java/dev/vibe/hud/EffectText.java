package dev.vibe.hud;

import net.minecraft.client.resources.I18n;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;

/** Shared labels and colors for the Effects HUD and the ESP text tag. */
public final class EffectText {
    private static final String[] LEVELS = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};

    private EffectText() {}

    public static String name(PotionEffect effect, boolean showAmplifier) {
        String name = I18n.format(effect.getEffectName());
        if (!showAmplifier || effect.getAmplifier() < 1) return name;
        int level = effect.getAmplifier() + 1;
        return name + " " + (level < LEVELS.length ? LEVELS[level] : Integer.toString(level));
    }

    public static int color(Potion potion) {
        if (potion == Potion.damageBoost) return 0xFFFF5C61;
        if (potion == Potion.absorption) return 0xFFFFCB45;
        return 0xFF000000 | potion.getLiquidColor();
    }
}
