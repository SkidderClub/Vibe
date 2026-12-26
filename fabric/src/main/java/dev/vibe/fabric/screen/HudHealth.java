package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.render.ShaderManager;
import dev.vibe.hud.OverlaySettings;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;

/** Custom Health's Legacy layout. Only its own sprites, bars and text are graded. */
public final class HudHealth {
    private static final int[] HEART = {0x36, 0x7f, 0x7f, 0x7f, 0x3e, 0x1c, 0x08};
    private static final GuiPipeline ICON_GRADE = ShaderManager.fragment("menu/health_grade", "menu/health_grade");

    private final OverlaySettings.Health settings = new OverlaySettings.Health(setting -> setting);
    final Option mode = Option.legacy(settings.mode);
    final List<Option> options = settings.all.stream().map(setting -> setting == settings.mode ? mode : Option.legacy(setting)).toList();
    final HudLayout.Element element = new HudLayout.Element("Custom Health", -1, -1, 182, 20, false, mode);
    private Player owner;
    private float healthFraction, absorptionFraction;
    private long lastFrame;

    public static boolean active() { return HudOverlays.active(VibeFabric.HUD.health); }

    public static void render(GuiGraphicsExtractor graphics, Player player) {
        HudHealth hud = VibeFabric.HUD.customHealth;
        var stats = hud.measure(player);
        graphics.pose().pushMatrix().translate(hud.element.x(graphics.guiWidth()), hud.element.y(graphics.guiHeight())).scale(hud.element.scale());
        try {
            hud.element.beginWindow(graphics);
            hud.draw(graphics, Minecraft.getInstance(), stats, player, false);
        }
        finally { graphics.pose().popMatrix(); }
    }

    void measurePreview() { measure(null); }
    void preview(GuiGraphicsExtractor graphics, Minecraft client) { draw(graphics, client, measure(null), null, true); }

    private Stats measure(Player player) {
        float hp = player == null ? 16 : Math.max(0, player.getHealth());
        float max = player == null ? 20 : Math.max(1, player.getMaxHealth());
        float absorption = settings.absorption.isEnabled() ? player == null ? 4 : Math.max(0, player.getAbsorptionAmount()) : 0;
        int armor = settings.armor.isEnabled() ? player == null ? 15 : player.getArmorValue() : 0;
        int food = player == null ? 17 : player.getFoodData().getFoodLevel();
        int hearts = Math.min(100, (int)Math.ceil(max / 2)), extra = Math.min(20, (int)Math.ceil(absorption / 2));
        int armorHeight = armor > 0 ? 11 : 0;
        boolean fortnite = settings.mode.is("Fortnite") || metro() || wii();
        int width = fortnite ? settings.width.getInt() : 182;
        int height = fortnite ? settings.height.getInt() * 2 + 17 + armorHeight
                : ((hearts + extra + 9) / 10) * 10 + (armorHeight > 0 ? 10 : 0);
        element.setSize(width, height);
        return new Stats(hp, max, absorption, armor, food, hearts, extra, armorHeight, width, height);
    }

    private void draw(GuiGraphicsExtractor g, Minecraft client, Stats stats, Player player, boolean preview) {
        boolean graded = settings.grading.enabled.isEnabled() && (!preview || !settings.grading.preview.is("Original"));
        int tint = graded ? gradeUniform() : -1;
        float hpRatio = Math.clamp(stats.hp / stats.max, 0, 1), absRatio = Math.clamp(stats.absorption / Math.max(20, stats.max), 0, 1);
        long now = System.nanoTime();
        if (!preview) {
            double elapsed = Math.clamp((now - lastFrame) / 1e9, 0, .15);
            float amount = owner != player || lastFrame == 0 || !settings.smooth.isEnabled()
                    ? 1 : (float)(1 - Math.exp(-elapsed * settings.speed.getDouble()));
            healthFraction += (hpRatio - healthFraction) * amount;
            absorptionFraction += (absRatio - absorptionFraction) * amount;
            owner = player;
            lastFrame = now;
        }
        int color = ClickThemeDesign.mix(settings.low.getArgb(), settings.high.getArgb(), hpRatio);
        int empty = grade(settings.empty.getArgb(), graded), shield = grade(settings.shield.getArgb(), graded);
        int textColor = grade(settings.text.getArgb(), graded);
        int base = stats.height - 9;
        if (wii()) {
            int y = stats.armorHeight, bar = settings.height.getInt();
            float hp = preview ? hpRatio : healthFraction;
            Wii.bar(g, 0, y, stats.width, bar, preview ? absRatio : absorptionFraction, Wii.CYAN);
            Wii.bar(g, 0, y + bar + 3, stats.width, bar, hp, hpRatio > .5f ? Wii.GREEN : hpRatio > .25f ? Wii.ORANGE : Wii.RED);
            if (settings.numbers.isEnabled()) text(g, client, stats.hp, 6, y + bar + 3 + (bar - 7) / 2, textColor);
        } else if (metro()) {
            int y = stats.armorHeight, bar = settings.height.getInt();
            metroBar(g, y, stats.width, bar, preview ? absRatio : absorptionFraction, Metro.BLUE);
            metroBar(g, y + bar + 3, stats.width, bar, preview ? hpRatio : healthFraction, hpRatio > .5f ? Metro.GREEN : hpRatio > .25f ? Metro.ORANGE : Metro.CRIMSON);
            if (settings.numbers.isEnabled()) text(g, client, stats.hp, 4, y + bar + 3 + (bar - 7) / 2, textColor);
        } else if (settings.mode.is("Fortnite")) {
            int y = stats.armorHeight, bar = settings.height.getInt();
            int shieldWidth = Math.round(stats.width * (preview ? absRatio : absorptionFraction));
            int healthWidth = Math.round(stats.width * (preview ? hpRatio : healthFraction));
            if (settings.barGlow.isEnabled()) {
                float glow = settings.barGlowStrength.getFloat();
                if (shieldWidth > 0) ClickThemeDesign.lavaHalo(g, 0, y, shieldWidth, bar, 2, shield, glow);
                if (healthWidth > 0) ClickThemeDesign.lavaHalo(g, 0, y + bar + 3, healthWidth, bar, 2, grade(color, graded), glow);
            }
            Glass.round(g, 0, y, stats.width, bar, 2, empty);
            Glass.round(g, 0, y + bar + 3, stats.width, bar, 2, empty);
            if (shieldWidth > 0) Glass.round(g, 0, y, shieldWidth, bar, 2, shield);
            if (healthWidth > 0) Glass.round(g, 0, y + bar + 3, healthWidth, bar, 2, grade(color, graded));
            if (settings.numbers.isEnabled()) text(g, client, stats.hp, 4, y + bar + 3 + (bar - 7) / 2, textColor);
        } else {
            boolean fancy = settings.mode.is("Fancy");
            for (int i = 0; i < stats.hearts + stats.extra; i++) {
                int x = i % 10 * 8, y = base - i / 10 * 10;
                boolean extra = i >= stats.hearts;
                float value = Math.clamp((extra ? stats.absorption : stats.hp) / 2 - (extra ? i - stats.hearts : i), 0, 1);
                if (fancy) {
                    icon(g, "heart/container", x, y, tint);
                    if (value > 0) icon(g, "heart/" + (extra ? "absorbing_" : "") + (value < 1 ? "half" : "full"), x, y, tint);
                } else {
                    heart(g, x + 1, y + 1, value, extra ? shield : grade(color, graded), empty);
                }
            }
            if (settings.numbers.isEnabled()) text(g, client, stats.hp, 92 - client.font.width(number(stats.hp)) / 2, base, textColor);
        }
        for (int i = 0; i < 10; i++) {
            int food = stats.food - i * 2, x = stats.width - 9 - i * 8;
            icon(g, food >= 2 ? "food_full" : food == 1 ? "food_half" : "food_empty", x, base, tint);
            if (stats.armor <= 0) continue;
            int armor = stats.armor - i * 2;
            icon(g, armor >= 2 ? "armor_full" : armor == 1 ? "armor_half" : "armor_empty", i * 8, 0, tint);
        }
    }

    /** The plain look also stands in for the vanilla hearts while the whole HUD uses the same theme. */
    private boolean metro() { return look(Metro.NAME); }
    private boolean wii() { return look(Wii.NAME); }

    private boolean look(String name) {
        return settings.mode.is(name) || settings.mode.is("Fancy") && element.generalStyle.on()
                && VibeFabric.HUD.general.theme.value().equals(name);
    }

    private static void metroBar(GuiGraphicsExtractor g, int y, int width, int height, float amount, int color) {
        g.fill(0, y, width, y + height, 0xd01d1d1d);
        Metro.tile(g, 0, y, Math.round(width * amount), height, color, 1);
    }

    private void text(GuiGraphicsExtractor graphics, Minecraft client, float health, int x, int y, int color) {
        graphics.text(client.font, number(health), x, y, color, settings.shadow.isEnabled());
    }

    private static String number(float health) {
        return health == Math.round(health) ? Integer.toString(Math.round(health)) : String.format(Locale.ROOT, "%.1f", health);
    }

    private static void icon(GuiGraphicsExtractor graphics, String sprite, int x, int y, int tint) {
        graphics.blitSprite(tint == -1 ? GuiPipeline.TEXTURED : ICON_GRADE, Identifier.withDefaultNamespace("hud/" + sprite),
                x, y, 9, 9, tint);
    }

    private static void heart(GuiGraphicsExtractor graphics, int x, int y, float amount, int filled, int empty) {
        for (int row = 0; row < HEART.length; row++) for (int col = 0; col < 7; col++) {
            if ((HEART[row] & 1 << col) != 0)
                graphics.fill(x + col, y + row, x + col + 1, y + row + 1, col < Math.round(7 * amount) ? filled : empty);
        }
    }

    private int gradeUniform() {
        var s = settings.grading;
        return (224 | s.visionIndex()) << 24
                | Math.round((s.exposure.getFloat() + 2) * 63.75f) << 16
                | Math.round((s.contrast.getFloat() - .25f) * (255 / 1.75f)) << 8
                | Math.round((s.temperature.getFloat() + 1) * 127.5f);
    }

    private int grade(int argb, boolean enabled) {
        if (!enabled) return argb;
        var grade = settings.grading;
        double exposure = Math.pow(2, grade.exposure.getDouble()), contrast = grade.contrast.getDouble(), temp = grade.temperature.getDouble() * .12;
        double r = ((argb >>> 16 & 255) / 255.0 * exposure - .5) * contrast + .5 + temp;
        double g = ((argb >>> 8 & 255) / 255.0 * exposure - .5) * contrast + .5;
        double b = ((argb & 255) / 255.0 * exposure - .5) * contrast + .5 - temp;
        return (argb & 0xff000000) | switch (grade.vision.getValue()) {
            case "Deuteranopia" -> rgb(r * .625 + g * .375, r * .7 + g * .3, g * .3 + b * .7);
            case "Protanopia" -> rgb(r * .567 + g * .433, r * .558 + g * .442, g * .242 + b * .758);
            case "Tritanopia" -> rgb(r * .95 + g * .05, g * .433 + b * .567, g * .475 + b * .525);
            case "Monochrome" -> {
                double luminance = r * .2126 + g * .7152 + b * .0722;
                yield rgb(luminance, luminance, luminance);
            }
            default -> rgb(r, g, b);
        };
    }

    private static int rgb(double r, double g, double b) {
        return channel(r) << 16 | channel(g) << 8 | channel(b);
    }

    private static int channel(double value) { return (int)Math.round(Math.clamp(value, 0, 1) * 255); }

    private record Stats(float hp, float max, float absorption, int armor, int food,
                         int hearts, int extra, int armorHeight, int width, int height) { }
}
