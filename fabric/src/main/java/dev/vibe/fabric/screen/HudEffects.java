package dev.vibe.fabric.screen;

import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.hud.OverlaySettings;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;

/** Legacy Effects layout and timer baselines, using the current potion sprite atlas. */
final class HudEffects {
    private static final String[] LEVELS = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
    private final OverlaySettings.Effects settings = new OverlaySettings.Effects(setting -> setting);
    final List<Option> options = settings.all.stream().map(Option::legacy).toList();
    final HudLayout.Element element = new HudLayout.Element("Effects", -2, 60, 154, 98, false,
            "Vibe", "Vibe", "Skeet", "LiquidGlass", "Lavalamp", "Windows 8", "Wii");
    private final Map<Holder<MobEffect>, Integer> durations = new HashMap<>();
    private Player player;

    void tick(Player current) {
        if (current != player) {
            player = current;
            durations.clear();
        }
        if (current == null || !element.enabled()) return;
        var active = new HashSet<Holder<MobEffect>>();
        for (var effect : current.getActiveEffects()) {
            active.add(effect.getEffect());
            if (!effect.isInfiniteDuration()) durations.merge(effect.getEffect(), Math.max(1, effect.getDuration()), Math::max);
        }
        durations.keySet().retainAll(active);
    }

    private int body() { return settings.names.isEnabled() && settings.timers.isEnabled() ? 17 : 8; }
    private int barSpace() { return settings.bar.isEnabled() ? (int)Math.ceil(settings.barHeight.getDouble()) + 5 : 0; }
    private int rowHeight() {
        return Math.max(settings.rowHeight.getInt(), Math.max(settings.icons.isEnabled() ? 24 : 0, body() + barSpace() + 6));
    }

    void measure(Minecraft client, int viewportHeight, boolean preview) {
        int stride = rowHeight() + settings.gap.getInt();
        int count = preview ? 3 : client.player == null ? 0 : client.player.getActiveEffects().size();
        count = Math.min(count, Math.max(1, (int)((viewportHeight - 16) / element.scale()) / stride));
        element.setSize(settings.width.getInt(), Math.max(1, count * stride - settings.gap.getInt()));
    }

    void draw(GuiGraphicsExtractor graphics, Minecraft client, boolean preview) {
        List<MobEffectInstance> effects = new ArrayList<>();
        if (preview) {
            effects.add(new MobEffectInstance(MobEffects.SPEED, 1240, 1));
            effects.add(new MobEffectInstance(MobEffects.STRENGTH, 830));
            effects.add(new MobEffectInstance(MobEffects.REGENERATION, 240));
        } else if (client.player != null) effects.addAll(client.player.getActiveEffects());
        if (settings.sort.is("Time")) effects.sort(Comparator.comparingInt(e -> e.isInfiniteDuration() ? Integer.MAX_VALUE : e.getDuration()));
        else if (settings.sort.is("Name")) effects.sort(Comparator.comparing(e -> e.getEffect().value().getDisplayName().getString()));
        int row = rowHeight(), gap = settings.gap.getInt(), w = settings.width.getInt();
        int count = Math.min(effects.size(), (element.baseHeight() + gap) / (row + gap));
        boolean upwards = element.effectsOpenUp(MenuScale.hudHeight());
        // Icon and text share the space above the duration bar.
        int body = row - (settings.bar.isEnabled() ? Math.max(1, settings.barHeight.getInt()) + 2 : 0);
        for (int i = 0; i < count; i++) {
            var effect = effects.get(i);
            int y = (upwards ? count - 1 - i : i) * (row + gap);
            HudOverlays.panel(graphics, element, settings, 0, y, w, row, 1);
            int textX = 7, color = settings.potionColors.isEnabled() ? color(effect.getEffect()) : settings.accent.getArgb();
            color = Metro.accent(element, color);
            if (settings.icons.isEnabled()) {
                var key = BuiltInRegistries.MOB_EFFECT.getKey(effect.getEffect().value());
                if (key != null) graphics.blitSprite(GuiPipeline.TEXTURED, key.withPrefix("mob_effect/"),
                        7, y + (body - 18) / 2, 18, 18);
                textX += 25;
            }
            int textY = y + (body - body()) / 2;
            if (settings.names.isEnabled()) {
                String name = name(effect);
                graphics.text(client.font, client.font.plainSubstrByWidth(name, w - textX - 7), textX, textY,
                        settings.text.getArgb(), settings.shadow.isEnabled());
            }
            if (settings.timers.isEnabled()) {
                int seconds = Math.max(0, effect.getDuration() / 20);
                String timer = effect.isInfiniteDuration() ? "∞" : String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
                graphics.text(client.font, timer, textX, textY + (settings.names.isEnabled() ? 10 : 0), color, settings.shadow.isEnabled());
            }
            if (!settings.bar.isEnabled()) continue;
            float fraction = effect.isInfiniteDuration() ? 1f
                    : Math.clamp(effect.getDuration() / (float)(preview ? 1600 : durations.getOrDefault(effect.getEffect(), 1)), 0, 1);
            int size = Math.max(1, settings.barHeight.getInt()), lineY = y + row - size - 2;
            int fill = Math.round((w - 10) * fraction);
            Glass.round(graphics, 5, lineY, w - 10, size, size / 2, Metro.on(element) ? 0x40000000 : 0x483b4758);
            if (fill <= 0) continue;
            String theme = element.theme();
            if (settings.barGlow.isEnabled() && (theme.equals("Lavalamp") || theme.equals("LiquidGlass")))
                ClickThemeDesign.lavaHalo(graphics, 5, lineY, fill, size, size / 2, color, settings.barGlowStrength.getFloat());
            Glass.round(graphics, 5, lineY, fill, size, size / 2, color);
        }
    }

    private String name(MobEffectInstance effect) {
        String text = effect.getEffect().value().getDisplayName().getString();
        int level = effect.getAmplifier() + 1;
        return !settings.amplifier.isEnabled() || level <= 1 ? text : text + " " + (level < LEVELS.length ? LEVELS[level] : level);
    }

    static int color(Holder<MobEffect> effect) {
        if (effect.is(MobEffects.STRENGTH)) return 0xffff5c61;
        if (effect.is(MobEffects.ABSORPTION)) return 0xffffcb45;
        return 0xff000000 | effect.value().getColor();
    }
}
