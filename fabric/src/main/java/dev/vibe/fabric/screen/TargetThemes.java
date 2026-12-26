package dev.vibe.fabric.screen;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.hud.TargetHudIconArt;
import dev.vibe.hud.TargetHudSettings;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.screens.social.EntityPortraitWidget;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;

/** Layouts and equipment placements from the corresponding Legacy Target HUD cards. */
final class TargetThemes {
    private static final Identifier THUNDER_ART = Identifier.fromNamespaceAndPath("vibe", "targethud/thunderhack/thud.png");
    private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private static final class SampleEquipment {
        static final ItemStack[] ARMOR = {new ItemStack(Items.DIAMOND_HELMET), new ItemStack(Items.DIAMOND_CHESTPLATE),
                new ItemStack(Items.DIAMOND_LEGGINGS), new ItemStack(Items.DIAMOND_BOOTS)};
        static final ItemStack WEAPON = new ItemStack(Items.DIAMOND_SWORD);
    }

    private static final LegacyMenuFont ADJUST = LegacyMenuFont.asset("adjust/tahoma.ttf", 6);
    private static final LegacyMenuFont ADJUST_SMALL = LegacyMenuFont.asset("adjust/tahoma.ttf", 5);
    private static final LegacyMenuFont DIABLO = LegacyMenuFont.asset("diablo/sfregular.ttf", 12);
    private static final LegacyMenuFont DIABLO_SMALL = LegacyMenuFont.asset("diablo/sfregular.ttf", 9);
    private static final LegacyMenuFont REGULAR = LegacyMenuFont.SMALL;
    private static final LegacyMenuFont BOLD = LegacyMenuFont.SMALL_BOLD;

    static int width(TargetHudSettings s, Data d, Font font) {
        return switch (s.mode.getValue()) {
            case "Novoline" -> 69 + font.width(pixel(d.name));
            case "Diablo" -> 150;
            case "Adjust" -> Math.max(80, (int)Math.ceil(ADJUST.width(d.name) + 21));
            case "Zeroday" -> Math.max(184, s.width.getInt());
            case "LiquidBounce" -> (int)Math.ceil(liquidWidth(d) * .5f * s.width.getFloat() / 154);
            case "NurikZapen", "NurikZapen Mini", "ThunderHack", "CelkaPasta" ->
                    (int)Math.ceil(upstreamWidth(s.mode.getValue()) * s.width.getFloat() / 154);
            default -> s.width.getInt();
        };
    }

    private static int upstreamWidth(String mode) {
        return switch (mode) {
            case "NurikZapen" -> 137;
            case "NurikZapen Mini" -> 95;
            case "CelkaPasta" -> 160;
            default -> 150;
        };
    }

    static int height(TargetHudSettings s) {
        float scale = s.width.getFloat() / 154;
        return switch (s.mode.getValue()) {
            case "Adjust" -> 24;
            case "Tenacity", XpTheme.NAME -> 42;
            case "Rise", "Lavalamp", "LiquidGlass", Metro.NAME, Wii.NAME -> 46;
            case "Zeroday" -> 76;
            case "Diablo" -> 45;
            case "ThunderHack" -> (int)Math.ceil(50 * scale);
            case "NurikZapen" -> (int)Math.ceil(47.5f * scale);
            case "NurikZapen Mini" -> (int)Math.ceil(35.5f * scale);
            case "CelkaPasta" -> (int)Math.ceil(47 * scale);
            case "LiquidBounce" -> (int)Math.ceil(39 * scale);
            default -> 40;
        };
    }

    static void draw(GuiGraphicsExtractor g, Font f, TargetHudSettings s, Data d, int w, Effects effects, long now, boolean preview) {
        String mode = s.mode.getValue();
        boolean tint = s.damageTint.isEnabled();
        int color = s.health.getArgb();
        effects.update(s, d, now, preview);
        switch (mode) {
            case "Diablo" -> diablo(g, d, s.diabloColor.getArgb());
            case "Adjust" -> adjust(g, d, w, s, effects);
            case "Novoline" -> novoline(g, f, d, w, color, effects);
            case "Tenacity", "Rise", "LiquidGlass", "Lavalamp" -> compact(g, f, s, d, w);
            case Metro.NAME -> metro(g, s, d, w, effects);
            case Wii.NAME -> wii(g, s, d, w);
            case XpTheme.NAME -> desktop(g, s, d, w);
            case "Zeroday" -> zeroday(g, f, d, w, s);
            case "LiquidBounce" -> liquidBounce(g, d, w, s);
            default -> {
                int base = upstreamWidth(mode);
                int accent = s.originalColours.isEnabled() ? MenuBackdrops.accent() : color;
                int end = s.originalColours.isEnabled() ? ClickThemeDesign.mix(accent, 0xffffffff, .35f)
                        : s.gradient.isEnabled() ? s.healthEnd.getArgb() : color;
                boolean percent = s.upstreamHealth.is("Percent");
                g.pose().pushMatrix().scale(w / (float)base);
                try {
                    switch (mode) {
                        case "ThunderHack" -> thunder(g, d, accent, end, s, percent, tint);
                        case "NurikZapen", "NurikZapen Mini" -> nurik(g, mode.endsWith(" Mini"), d, base, accent, end, percent, tint);
                        case "CelkaPasta" -> celka(g, d, accent, end, percent, tint);
                        default -> throw new IllegalArgumentException(mode);
                    }
                } finally { g.pose().popMatrix(); }
            }
        }
        if (s.supportsParticles()) effects.draw(g, s, now);
    }

    private static Component pixel(String value) {
        return Component.literal(value).withStyle(style -> style.withFont(HudExtras.NOVOLINE_FONT));
    }

    private static void novoline(GuiGraphicsExtractor g, Font f, Data d, int w, int c, Effects effects) {
        int track = w - 44;
        g.fill(0, 0, w, 40, 0xff1d1d1d);
        g.fill(1, 2, w - 1, 38, 0xff282828);
        face(g, d, 2, 2, 36, 1, false);
        g.fill(40, 18, 40 + track, 29, 0x32000000);
        int right = 40 + Math.round(track * effects.fraction);
        g.fill(40, 18, right, 29, c);
        if (effects.tail > 0) g.fill(right, 18, right + Math.round(track * effects.tail), 29, new java.awt.Color(c).darker().getRGB());
        var value = pixel(String.format(Locale.ROOT, "%.1f%%", effects.fraction * 100));
        g.text(f, value, 40 + (track - f.width(value)) / 2, 20, 0xffffffff, true);
        g.text(f, pixel(d.name), 40, 6, 0xffffffff, true);
    }

    private static void diablo(GuiGraphicsExtractor g, Data d, int c) {
        Glass.round(g, 0, 0, 150, 45, 2, 0x901c1c1c);
        face(g, d, 5, 5, 35, 1, false);
        DIABLO.draw(g, DIABLO.fit(d.name, 95), 50, 8, 0xffffffff);
        DIABLO_SMALL.draw(g, Math.floor(d.distance * 10) / 10 + " Blocks", 50, 19, 0xffbababa);
        g.fill(50, 30, 145, 40, 0xff292929);
        float fraction = Math.clamp(d.hp / d.max, 0, 1);
        g.fill(50, 30, 50 + Math.round(95 * fraction), 40, c);
        DIABLO_SMALL.centered(g, (int)(fraction * 100) + "%", 50, 30, 95, 10, 0xffffffff);
    }

    private static void adjust(GuiGraphicsExtractor g, Data d, int w, TargetHudSettings s, Effects effects) {
        g.fill(0, 0, w, 24, 0xaa131313);
        face(g, d, 2, 2, 16, 1, s.damageTint.isEnabled());
        ADJUST.draw(g, d.name, 19.5f, 3.5f, 0xdce6e6ec);
        float delta = d.ownHealth - d.hp - d.absorption;
        if (Math.abs(delta) > .05f) {
            String label = String.format(Locale.ROOT, "%+.1f", delta);
            ADJUST_SMALL.draw(g, label, w - 2 - ADJUST_SMALL.width(label), 15, 0xdce6e6ec);
        }
        int c = s.originalColours.isEnabled() ? MenuBackdrops.accent() : s.health.getArgb();
        g.fill(1, 19, w - 1, 23, 0x7f27272a);
        g.fill(2, 20, w - 2, 22, 0xaa131313);
        g.fill(2, 20, 2 + Math.round((w - 4) * effects.trail), 22, ClickThemeDesign.mix(c, 0xff000000, .37f));
        g.fill(2, 20, 2 + Math.round((w - 4) * effects.adjust), 22, c);
        if (d.absorption > 0) g.fill(2, 20, 2 + Math.round((w - 4) * Math.min(1, d.absorption / d.max)), 22,
                new java.awt.Color(c, true).brighter().brighter().getRGB());
        equipment(g, d, 20, 10, true, .5f, 8, 1);
    }

    private static void wii(GuiGraphicsExtractor g, TargetHudSettings s, Data d, int w) {
        int h = height(s), left = h + 4, right = w - 9;
        Wii.paper(g, 0, 0, w, h, .97f);
        Glass.roundOutline(g, 0, 0, w, h, Wii.radius(w, h), 1.5f, Wii.CYAN);
        face(g, d, 7, 7, h - 14, 1, s.damageTint.isEnabled());
        Glass.roundOutline(g, 6, 6, h - 12, h - 12, 2, 1, Wii.RIM);
        String ping = s.ping.isEnabled() ? d.latency() : "";
        float pingWidth = ping.isEmpty() ? 0 : Wii.TINY.width(ping) + 6;
        Wii.BODY.aligned(g, Wii.BODY.fit(d.name, Math.max(1, right - left - Math.round(pingWidth))), left, 11, Wii.INK);
        if (!ping.isEmpty()) Wii.TINY.aligned(g, ping, right - pingWidth + 6, 11, Wii.SOFT);
        int picked = s.health.getArgb() | 0xff000000;
        Wii.bar(g, left, 20, right - left, 7, d.ratio, picked != 0xffec78dd ? picked : d.ratio > .5f ? Wii.GREEN : d.ratio > .25f ? Wii.ORANGE : Wii.RED);
        int extra = Math.min(right - left, Math.round((right - left) * d.absorption / d.max));
        if (extra > 0) Glass.round(g, left, 28, extra, 2, 1, 0xffe8b52e);
        Wii.SMALL.aligned(g, d.health(false) + " hp", left, 37, Wii.INK);
        String verdict = d.verdict();
        Wii.TINY.aligned(g, verdict, right - Wii.TINY.width(verdict), 37, verdict.equals("Losing") ? Wii.RED : verdict.equals("Winning") ? Wii.GREEN : Wii.SOFT);
    }

    /** The face fills the left end of the tile. The tile turns red once the opponent is ahead. */
    private static void metro(GuiGraphicsExtractor g, TargetHudSettings s, Data d, int w, Effects effects) {
        int h = height(s), left = h + 8, right = w - 8, text = s.text.getArgb();
        int picked = s.health.getArgb() | 0xff000000;
        int color = picked != 0xffec78dd ? picked : d.verdict().equals("Losing") ? Metro.CRIMSON : d.verdict().equals("Winning") ? Metro.GREEN : Metro.BLUE;
        Metro.tile(g, 0, 0, w, h, color, .94f);
        face(g, d, 0, 0, h, 1, s.damageTint.isEnabled());
        String ping = s.ping.isEnabled() ? d.latency() : "";
        float pingWidth = ping.isEmpty() ? 0 : LegacyMenuFont.COMPACT.width(ping) + 6;
        Metro.HEADING.aligned(g, Metro.HEADING.fit(d.name, Math.max(1, right - left - Math.round(pingWidth))), left, 11, text);
        if (!ping.isEmpty()) LegacyMenuFont.COMPACT.aligned(g, ping, right - pingWidth + 6, 11, 0xe0ffffff);
        g.fill(left, 21, right, 26, 0x50000000);
        g.fill(left, 21, left + Math.round((right - left) * d.ratio), 26, 0xffffffff);
        int filled = Math.round((right - left) * d.ratio);
        int extra = Math.min(right - left - filled, Math.round((right - left) * d.absorption / d.max));
        if (extra > 0) g.fill(left + filled, 21, left + filled + extra, 26, 0xffffe08a);
        REGULAR.aligned(g, d.health(false) + " hp", left, 36, text);
        String verdict = d.verdict();
        LegacyMenuFont.COMPACT.aligned(g, verdict, right - LegacyMenuFont.COMPACT.width(verdict), 36, 0xe0ffffff);
    }

    private static void desktop(GuiGraphicsExtractor g, TargetHudSettings s, Data d, int w) {
        XpTheme.bevel(g, 4, 4, 34, 34, true);
        face(g, d, 5, 5, 32, 1, s.damageTint.isEnabled());
        String health = d.health(false) + " HP";
        XpTheme.BOLD.aligned(g, XpTheme.BOLD.fit(d.name, w - 49), 43, 11, XpTheme.INK);
        XpTheme.TEXT.aligned(g, health, 43, 21, XpTheme.INK);
        if (s.ping.isEnabled()) {
            float latency = XpTheme.TEXT.width(d.latency());
            if (43 + XpTheme.TEXT.width(health) + 6 + latency <= w - 6) XpTheme.TEXT.aligned(g, d.latency(), w - 6 - latency, 21, XpTheme.LINK);
        }
        XpTheme.progress(g, 43, 28, w - 49, 9, d.ratio);
    }

    private static void compact(GuiGraphicsExtractor g, Font f, TargetHudSettings s, Data d, int w) {
        boolean rise = s.mode.is("Rise");
        boolean glass = s.mode.is("Lavalamp") || s.mode.is("LiquidGlass");
        int h = height(s), radius = s.radius.getInt(), text = s.text.getArgb();
        if (glass) LegacyMenuPaint.hudGlass(g, 0, 0, w, h, radius, MenuBackdrops.accent(), 1, s.mode.is("Lavalamp"), d.profile.id().hashCode());
        else Glass.round(g, 0, 0, w, h, radius, s.background.getArgb());
        face(g, d, glass || rise ? 7 : 5, rise ? 8 : glass ? 7 : 5, rise ? 30 : 32, 1, s.damageTint.isEnabled());
        if (rise) {
            REGULAR.draw(g, REGULAR.fit(d.verdict() + ": " + d.name, w - 51), 45, 8, text);
            String hp = d.health(false);
            int bw = Math.round(w - 58 - REGULAR.width(hp));
            healthBar(g, s, d, 45, 29, bw, 5, false);
            BOLD.aligned(g, hp, w - 8 - BOLD.width(hp), 31.5f, s.gradient.isEnabled() ? s.healthEnd.getArgb() : s.health.getArgb());
        } else if (glass) {
            int reserve = s.ping.isEnabled() ? Math.round(f.width(d.latency()) * .75f) + 6 : 0;
            BOLD.draw(g, BOLD.fit(d.name, Math.max(1, w - 55 - reserve)), 47, 8, text, "Ag");
            if (s.ping.isEnabled()) small(g, f, d.latency(), w - 8 - Math.round(f.width(d.latency()) * .75f), 9, 1);
            healthBar(g, s, d, 47, 21, w - 55, 5, true);
            REGULAR.draw(g, d.health(false) + " hp", 47, 31, text);
            small(g, f, d.verdict(), w - 8 - Math.round(f.width(d.verdict()) * .75f), 32, 1);
        } else {
            BOLD.draw(g, BOLD.fit(d.name, w - 49), 44, 7, text, "Ag");
            String percent = d.hp >= d.max ? "100%" : String.format(Locale.ROOT, "%.1f%%", d.hp * 100 / d.max);
            REGULAR.draw(g, percent, w - 9 - REGULAR.width(percent), 19, text);
            healthBar(g, s, d, 44, 31, w - 53, 4, false);
        }
    }

    private static void healthBar(GuiGraphicsExtractor g, TargetHudSettings s, Data d, int x, int y, int w, int h, boolean glass) {
        int color = s.health.getArgb(), end = s.gradient.isEnabled() ? s.healthEnd.getArgb() : color;
        int filled = Math.round(w * d.ratio);
        float glow = glass && s.barGlow.isEnabled() ? s.barGlowStrength.getFloat() : 0;
        Glass.round(g, x, y, w, h, h / 2, 0x66222732);
        if (filled > 0) {
            if (glow > 0) ClickThemeDesign.lavaHalo(g, x, y, filled, h, h / 2, ClickThemeDesign.mix(color, end, .5f), glow);
            roundedGradient(g, x, y, filled, h, color, end);
        }
        int extra = Math.min(w - filled, Math.round(w * d.absorption / d.max));
        if (extra > 0) {
            if (glow > 0) ClickThemeDesign.lavaHalo(g, x + filled, y, extra, h, h / 2, 0xfff0cd70, glow);
            Glass.round(g, x + filled, y, extra, h, h / 2, 0xfff0cd70);
        }
    }

    private static void roundedGradient(GuiGraphicsExtractor g, int x, int y, int w, int h, int color, int end) {
        HudPrimitives.roundedGradient(g, x, y, w, h, h / 2, color, end);
    }

    private static void zeroday(GuiGraphicsExtractor g, Font f, Data d, int w, TargetHudSettings s) {
        g.fill(0, 0, w, 76, s.background.getArgb());
        if (d.player != null) EntityPortraitWidget.extractEntityInInventoryFollowsMouse(g, 2, 4, 41, 69, 31, .0625f, d.player);
        else face(g, d, 6, 21, 29, 1, s.damageTint.isEnabled());
        REGULAR.draw(g, REGULAR.fit(d.name, w - 90), 47, 5, s.text.getArgb());
        if (s.ping.isEnabled()) small(g, f, d.latency(), w - 7 - Math.round(f.width(d.latency()) * .75f), 8, 1);
        gauge(g, f, 59, 34, d.hp / d.max, Integer.toString(Math.round(d.hp + d.absorption)), s.health.getArgb(), 1);
        gauge(g, f, 84, 34, d.hurt / 10f, String.format(Locale.ROOT, "%.1f", (float)d.hurt), 0xffec777e, 1);
        gauge(g, f, 109, 34, d.angle / 360f, Math.round(d.angle) + "°", 0xff9acfe5, 1);
        REGULAR.draw(g, d.verdict(), 47, 53, s.text.getArgb());
        g.fill(0, 74, Math.round(w * d.ratio), 76, s.health.getArgb());
    }

    private static void thunder(GuiGraphicsExtractor g, Data d, int color, int end, TargetHudSettings s, boolean percent, boolean tint) {
        Glass.round(g, 0, 0, 70, 50, 6, 0x8b000000);
        Glass.round(g, 50, 0, 100, 50, 6, 0xff000000);
        if (s.thunderImage.isEnabled()) g.blit(GuiPipeline.TEXTURED, THUNDER_ART, 50, 0, 0, 0, 100, 50,
                100, 50, 100, 50, 0xff4d4d4d);
        face(g, d, 3, 3, 44, 1, tint);
        LegacyMenuFont.COMPACT_BOLD.draw(g, LegacyMenuFont.COMPACT_BOLD.fit(d.name, 90), 55, 5, s.text.getArgb());
        ClickThemeDesign.lavaHalo(g, 55, 21, 90, 10, 2, color, .8f);
        Glass.round(g, 55, 21, 90, 10, 2, 0xaa09131e);
        roundedGradient(g, 55, 21, Math.max(8, Math.round(90 * d.ratio)), 10, color, end);
        LegacyMenuFont.COMPACT.centered(g, d.health(percent), 55, 21, 90, 10, 0xffffffff);
        equipment(g, d, 55, 34, false, .75f, 13, 1);
    }

    private static void nurik(GuiGraphicsExtractor g, boolean mini, Data d, int w, int c, int end, boolean percent, boolean tint) {
        int h = mini ? 36 : 48, radius = mini ? 7 : 9;
        Glass.round(g, 0, 0, w, h, radius, 0xdc000000);
        Glass.roundOutline(g, 0, 0, w, h, radius, .7f, ClickThemeDesign.alpha(c, 90));
        face(g, d, mini ? 3 : 4, mini ? 3 : 4, mini ? 30 : 40, 1, tint);
        int start = mini ? 38 : 48;
        var font = mini ? LegacyMenuFont.TINY : LegacyMenuFont.COMPACT_BOLD;
        font.draw(g, font.fit(d.name, w - start - 4), start, mini ? 5 : 7, 0xffffffff);
        equipment(g, d, start, mini ? 12 : 16, true, mini ? .5f : .75f, mini ? 9 : 13, 1);
        int barY = mini ? 25 : 32, bw = mini ? 53 : 85, bh = mini ? 7 : 11;
        Glass.round(g, start, barY, bw, bh, 4, 0xff111921);
        roundedGradient(g, start, barY, Math.max(8, Math.round(bw * d.ratio)), bh, c, end);
        font.centered(g, d.health(percent), start, barY, bw, bh, 0xffffffff);
    }

    private static void celka(GuiGraphicsExtractor g, Data d, int c, int end, boolean percent, boolean tint) {
        ClickThemeDesign.gradient(g, 0, 0, 160, 47, ClickThemeDesign.alpha(c, 190), ClickThemeDesign.alpha(end, 190));
        face(g, d, 4, 4, 39, 1, tint);
        LegacyMenuFont.COMPACT.draw(g, LegacyMenuFont.COMPACT.fit(d.name, 62), 50, 7, 0xffffffff);
        item(g, d.held(), 50, 14, .75f, 1);
        for (int i = 0; i < ARMOR.length; i++) {
            int x = 117 + i / 2 * 20, y = 4 + i % 2 * 21;
            g.fill(x, y, x + 18, y + 18, 0x4d000000);
            item(g, d.armor(i), x + 1, y + 1, 1, 1);
        }
        ClickThemeDesign.lavaHalo(g, 50, 30, 60, 10, 0, c, .8f);
        g.fill(50, 30, 110, 40, 0x9e000000);
        g.fill(50, 30, 50 + Math.round(60 * d.ratio), 40, ClickThemeDesign.mix(c, 0xffffffff, .35f));
        LegacyMenuFont.COMPACT.centered(g, d.health(percent), 50, 30, 60, 10, 0xffffffff);
    }

    private static final Map<String, Identifier> ICONS = new HashMap<>();

    private static Identifier icon(String name) {
        var image = TargetHudIconArt.load(name);
        var id = Identifier.fromNamespaceAndPath("vibe", "targethud/liquidbounce/" + name);
        var sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        try (NativeImage pixels = new NativeImage(image.getWidth(), image.getHeight(), false)) {
            for (int y = 0; y < image.getHeight(); y++)
                for (int x = 0; x < image.getWidth(); x++) pixels.setPixel(x, y, image.getRGB(x, y));
            var resource = TextureResources.from2dImage(id::toString, pixels, sampler);
            Minecraft.getInstance().getTextureManager().registerProvider(id, new ExternalTextureProvider(resource));
        }
        return id;
    }

    private static int equipmentWidth(Data d) {
        int equipped = 0;
        for (int i = 0; i < ARMOR.length; i++) if (d.player == null || !d.armor(i).isEmpty()) equipped++;
        return 5 + (equipped == 0 ? 0 : equipped * 50 - 10);
    }

    private static int statWidth(int value) {
        return Math.max(18, Math.round(LegacyMenuFont.SMALL.width(Integer.toString(value)) * 1.4f)) + 12;
    }

    private static int liquidWidth(Data d) {
        int stats = statWidth((int)d.hp) + 10 + statWidth(d.armorValue());
        if (d.absorption > 0) stats += 10 + statWidth((int)d.absorption);
        return 100 + Math.max(stats, Math.min(240, Math.round(LegacyMenuFont.TINY.width(d.name) * 2))) + equipmentWidth(d);
    }

    private static void liquidBounce(GuiGraphicsExtractor g, Data d, int width, TargetHudSettings s) {
        int w = liquidWidth(d);
        boolean original = s.originalColours.isEnabled();
        int background = original ? 0xad000000 : s.background.getArgb();
        int accent = original ? 0xff4677ff : s.healthEnd.getArgb();
        int hpColor = original ? 0xfffc4130 : s.health.getArgb();
        g.pose().pushMatrix().scale(width / (float)w);
        try {
            Glass.round(g, 0, 0, w, 78, 5, background);
            face(g, d, 15, 10, 50, 1, s.damageTint.isEnabled());
            int equip = equipmentWidth(d);
            g.pose().pushMatrix().translate(75, 18).scale(2);
            LegacyMenuFont.TINY.draw(g, LegacyMenuFont.TINY.fit(d.name, (w - 100 - equip) / 2), 0, 0, s.text.getArgb());
            g.pose().popMatrix();
            int x = stat(g, 75, "icon-health", (int)d.hp);
            if (d.absorption > 0) x = stat(g, x, "icon-absorption", (int)d.absorption);
            stat(g, x, "icon-armor", d.armorValue());
            int at = w - 10 - equip;
            for (int i = 0; i < 4; i++) {
                ItemStack stack = d.armor(i);
                if (stack.isEmpty()) continue;
                item(g, stack, at, 20, 30 / 16f, 1);
                float durability = stack.isDamageableItem() ? 1f - stack.getDamageValue() / (float)stack.getMaxDamage() : 1f;
                int fill = (int)Math.ceil(durability * 10);
                for (int j = 0; j < 10; j++)
                    Glass.round(g, at + 35, 16 + j * 4, 5, 3, 1, j >= 10 - fill ? accent : 0x4d000000);
                at += 50;
            }
            float ratio = (d.ratio * d.max + d.absorption) / (d.max + d.absorption);
            g.fill(0, 70, Math.round(w * Math.min(1, ratio)), 78, hpColor);
        } finally { g.pose().popMatrix(); }
    }

    private static int stat(GuiGraphicsExtractor g, int x, String symbol, int number) {
        g.pose().pushMatrix().translate(x, 44).scale(1.4f);
        LegacyMenuFont.SMALL.draw(g, Integer.toString(number), 0, 0, 0xffd3d3d3);
        g.pose().popMatrix();
        int width = statWidth(number);
        g.blit(GuiPipeline.TEXTURED, ICONS.computeIfAbsent(symbol, TargetThemes::icon), x + width - 9, 47,
                0, 0, 9, 9, 72, 72, 72, 72, 0xffffffff);
        return x + width + 10;
    }
    private static void small(GuiGraphicsExtractor g, Font f, String label, float x, float y, float a) {
        g.pose().pushMatrix().translate(x, y).scale(.75f);
        g.text(f, label, 0, 0, ink(0xffd0d5df, a), false);
        g.pose().popMatrix();
    }

    private static void gauge(GuiGraphicsExtractor g, Font f, int x, int y, float value, String text, int color, float a) {
        for (int i = 0; i < 26; i++) {
            double theta = 2 * Math.PI * i / 26 - Math.PI / 2;
            int px = x + (int)Math.round(9 * Math.cos(theta)), py = y + (int)Math.round(9 * Math.sin(theta));
            g.fill(px, py, px + 1, py + 1, ink(i / 26f < value ? color : 0x90384656, a));
        }
        small(g, f, text, x + .5f - (f.width(text) - 1) * .375f, y - 2.125f, a);
    }

    private static void equipment(GuiGraphicsExtractor g, Data d, int x, int y, boolean hand, float scale, int stride, float a) {
        if (hand) {
            item(g, d.held(), x, y, scale, a);
            x += stride;
        }
        for (int i = 0; i < ARMOR.length; i++) item(g, d.armor(i), x + stride * i, y, scale, a);
    }

    private static void item(GuiGraphicsExtractor g, ItemStack stack, int x, int y, float scale, float a) {
        if (a <= .35f || stack.isEmpty()) return;
        g.pose().pushMatrix().translate(x, y).scale(scale);
        g.item(stack, 0, 0);
        g.pose().popMatrix();
    }

    private static void face(GuiGraphicsExtractor g, Data d, int x, int y, int size, float a, boolean tint) {
        if (a > .28f) PlayerFaceExtractor.extractRenderState(g, ResolvableProfile.createResolved(d.profile), x, y, size);
        if (tint && d.hurt > 0) g.fill(x, y, x + size, y + size, ink(0xaaff3c51, Math.min(1, d.hurt / 10f) * a));
    }

    private static int ink(int color, float a) {
        return Math.round((color >>> 24) * Math.clamp(a, 0f, 1f)) << 24 | color & 0x00ffffff;
    }

    static final class Effects {
        private final ArrayList<Spark> sparks = new ArrayList<>();
        private float hp = -1, fraction, tail, trail, adjust, previousTrail, previousAdjust, goal;
        private int hurt;
        private long demo = -1, changed;
        private java.util.UUID owner;

        void update(TargetHudSettings s, Data d, long now, boolean preview) {
            boolean fresh = !d.profile.id().equals(owner);
            if (fresh) {
                owner = d.profile.id();
                sparks.clear();
                tail = 0;
                adjust = trail = previousTrail = previousAdjust = goal = Math.clamp(d.hp / d.max, 0, 1);
            }
            float next = Math.clamp(Math.round((d.hp + d.absorption) * 100) / 100f / Math.max(.001f, d.max + d.absorption - .05f), 0, 1);
            if (!fresh && next < fraction) tail = fraction - next;
            tail = Math.clamp(tail * .95f, 0, 1 - next);
            fraction = next;
            float ratio = Math.clamp(d.hp / d.max, 0, 1);
            if (ratio != goal) {
                previousAdjust = adjust;
                previousTrail = trail;
                goal = ratio;
                changed = now;
            }
            adjust = eased(previousAdjust, now - changed, 220, s.smoothing.isEnabled());
            trail = eased(previousTrail, now - changed, 1660, s.smoothing.isEnabled());
            boolean damage = fresh ? s.mode.is("LiquidGlass") : d.hp < hp - .01f || d.hurt > hurt;
            hp = d.hp;
            hurt = d.hurt;
            if (!s.supportsParticles() || !s.particles.isEnabled()) {
                sparks.clear();
                return;
            }
            if (preview && now / 1800 != demo) {
                damage = true;
                demo = now / 1800;
            }
            if (!damage) return;
            Random random = new Random(now ^ owner.getLeastSignificantBits());
            if (sparks.size() > 160) sparks.subList(0, sparks.size() - 160).clear();
            for (int i = 0; i < s.particleCount.getInt(); i++) {
                double angle = random.nextDouble() * Math.PI * 2;
                float speed = 17 + random.nextFloat() * 38;
                sparks.add(new Spark(now, (float)Math.cos(angle) * speed, (float)Math.sin(angle) * speed,
                        s.particleSize.getFloat() * (.65f + random.nextFloat() * .65f)));
            }
        }

        private float eased(float start, long elapsed, int duration, boolean smooth) {
            if (!smooth || elapsed >= duration) return goal;
            return goal + (start - goal) * (float)Math.pow(2, -10f * elapsed / duration);
        }

        void draw(GuiGraphicsExtractor g, TargetHudSettings s, long now) {
            int x = s.mode.is("Rise") ? 22 : s.mode.is("ThunderHack") ? 25 : 23;
            int y = s.mode.is("ThunderHack") ? 25 : 23;
            var iterator = sparks.iterator();
            while (iterator.hasNext()) {
                var p = iterator.next();
                float life = (now - p.born) / s.particleLifetime.getFloat();
                if (life >= 1 || life < 0) { iterator.remove(); continue; }
                float age = (now - p.born) / 1000f;
                float size = p.size * (1 - life * .5f);
                g.pose().pushMatrix().translate(x + p.vx * age, y + p.vy * age + 9 * age * age).scale(size / 8);
                Glass.round(g, -4, -4, 8, 8, 4, HudPrimitives.alpha(s.particleColor.getArgb(), (1 - life) * (1 - life)));
                g.pose().popMatrix();
            }
        }

        private record Spark(long born, float vx, float vy, float size) { }
    }

    record Data(Player player, GameProfile profile, String name, float hp, float max, float absorption, int hurt,
                int ping, float ratio, float ownHealth, float angle, double distance) {
        ItemStack armor(int i) { return player == null ? Minecraft.getInstance().level == null ? ItemStack.EMPTY : SampleEquipment.ARMOR[i] : player.getItemBySlot(ARMOR[i]); }
        ItemStack held() { return player == null ? Minecraft.getInstance().level == null ? ItemStack.EMPTY : SampleEquipment.WEAPON : player.getMainHandItem(); }
        int armorValue() { return player == null ? 20 : player.getArmorValue(); }
        String latency() { return ping < 0 ? "— ms" : ping + " ms"; }
        String verdict() {
            float difference = ownHealth - hp - absorption;
            return Math.abs(difference) < .05f ? "Draw" : difference > 0 ? "Winning" : "Losing";
        }
        String health(boolean percent) {
            return percent ? Math.round(hp * 100 / Math.max(1f, max)) + "%" : String.format(Locale.ROOT, "%.1f", hp + absorption);
        }

        static Data of(Minecraft client, Player player, float ratio, int ping, boolean absorption) {
            if (player == null) return new Data(null, client.getGameProfile(), "Alex", 13.2f, 20,
                    0, 4, 28, .66f, 16, 354, 3.4);
            var toward = player.position().subtract(client.player.position());
            float angle = (player.getYRot() - client.player.getYRot()) % 360;
            if (angle < 0) angle += 360;
            var name = dev.vibe.fabric.VibeFabric.MODULES.nameProtect.displayName(client, player.getGameProfile().name());
            return new Data(player, player.getGameProfile(), name, VibeFabric.MODULES.targets.health(player),
                    player.getMaxHealth(), absorption ? VibeFabric.MODULES.targets.absorption(player) : 0, player.hurtTime, ping, ratio,
                    client.player.getHealth() + client.player.getAbsorptionAmount(), angle, toward.length());
        }
    }
}
