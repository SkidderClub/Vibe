package dev.vibe.fabric.screen;

import dev.vibe.feedback.ModuleNotifications;
import dev.vibe.feedback.NotificationSettings;
import dev.vibe.fabric.screen.HudLayout.Element;
import java.util.Locale;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;

final class HudNotifications {
    private static final LegacyMenuFont NOVOLINE_NOTICE = LegacyMenuFont.asset("novoline/stylesicons.ttf", 25);
    /** As long as the vanilla toast. */
    private static final long AWARD_MILLIS = 5000;
    private final ModuleNotifications queue = new ModuleNotifications();
    private static final String[] SAMPLES = {"Scaffold", "NoHurtCam", "Sprint", "ToggleSound"};
    private final ModuleNotifications samples = new ModuleNotifications();
    private java.util.List<ModuleNotifications.Entry> visible = java.util.List.of();
    private long frameTime;
    private int cardHeight, visibleCards = ModuleNotifications.LIMIT;

    void measure(Element element, NotificationSettings settings, int width, int height, boolean preview, long now) {
        cardHeight = element.xp() ? settings.height.getInt() + 6 : element.theme().equals("Novoline") ? 24 : settings.height.getInt();
        int gap = settings.gap.getInt();
        int capacity = Math.max(1, ((int)((height - 16) / element.scale()) + gap) / (cardHeight + gap));
        int count = Math.min(capacity, settings.limit.getInt());
        int cardWidth = Math.clamp((int)((width - 16) / element.scale()), 1, settings.width.getInt());
        if (!preview) visibleCards = count;
        ModuleNotifications source = preview ? samples : queue;
        frameTime = preview ? settings.durationMillis() / 3 : now;
        source.configure(settings.limit.getInt(), settings.durationMillis(), preview ? 0 : now);
        if (preview) {
            samples.clear();
            for (int i = 0; i < count; i++) {
                String name = SAMPLES[i % SAMPLES.length];
                if (i == count - 1 && settings.advancements.isEnabled()) {
                    samples.addAward("sample", "Diamonds!", "Acquire diamonds", AwardBadge.sample(), settings.durationMillis());
                    samples.admitAwards(count, 0);
                } else samples.add(name, name, i % 3 != 1, 0);
            }
        }
        var active = source.active(frameTime);
        visible = active.subList(Math.max(0, active.size() - count), active.size());
        element.setSize(cardWidth, Math.max(1, visible.size()) * (cardHeight + gap) - gap);
    }
    boolean hasContent() { return !visible.isEmpty(); }
    void clear() { queue.clear(); }
    void clearModules() { queue.clearModules(); }

    void add(NotificationSettings settings, String id, DisplayInfo display) {
        queue.addAward(id, display.title().getString(), display.description().getString(),
                AwardBadge.of(display), Math.max(AWARD_MILLIS, settings.durationMillis()));
    }

    /** The island shows one card at a time. The list keeps a card free for module toggles. */
    void admit(NotificationSettings settings, boolean island, long now) {
        queue.configure(settings.limit.getInt(), settings.durationMillis(), now);
        queue.admitAwards(island ? 1 : Math.max(1, Math.min(visibleCards, settings.limit.getInt()) - 1), now);
    }

    ModuleNotifications.Entry latest(long now) {
        var active = queue.active(now);
        return active.isEmpty() ? null : active.getLast();
    }

    void add(NotificationSettings settings, String id, String title, String detail, boolean enabled, long now) {
        queue.configure(settings.limit.getInt(), settings.durationMillis(), now);
        if (detail == null) queue.add(id, title, enabled, now);
        else queue.addMessage(id, title, detail, now);
    }

    void draw(GuiGraphicsExtractor graphics, Font font, Element element, NotificationSettings settings, boolean preview) {
        boolean animate = !preview && settings.animation.isEnabled();
        int stride = cardHeight + settings.gap.getInt();
        for (int i = 0; i < visible.size(); i++) {
            var entry = visible.get(i);
            float opacity = animate ? entry.visibility(frameTime) : 1;
            float slot = animate ? entry.slot(frameTime) : visible.size() - i - 1;
            int slide = Math.round((1 - opacity) * (Metro.on(element) ? element.baseWidth() * .4f : 12));
            int y = element.baseHeight() - cardHeight - Math.round(slot * stride);
            if (element.xp()) {
                // Nothing shows below the list, so new windows come up from its bottom edge.
                int bottom = element.baseHeight() - cardHeight, top = Math.min(y, bottom);
                drawWindow(graphics, element, settings, entry, top, cardHeight,
                        Math.max(y - top, Math.round((1 - opacity) * cardHeight)), frameTime);
                continue;
            }
            drawCard(graphics, font, element, settings, entry, slide, y, opacity, frameTime);
        }
    }

    /** A Windows XP message box for each entry. Like popups above the taskbar, it rises into view instead of fading. */
    private static void drawWindow(GuiGraphicsExtractor g, Element element, NotificationSettings s,
                                   ModuleNotifications.Entry entry, int y, int h, int rise, long now) {
        int w = element.baseWidth();
        if (rise >= h) return;
        if (rise > 0) g.enableScissor(0, y, w, y + h);
        try { drawWindow(g, s, entry, y + rise, w, h, now); }
        finally { if (rise > 0) g.disableScissor(); }
    }

    private static void drawWindow(GuiGraphicsExtractor g, NotificationSettings s, ModuleNotifications.Entry entry,
                                   int y, int w, int h, long now) {
        var award = entry.award instanceof AwardBadge earned ? earned : null;
        XpTheme.dialog(g, award != null ? award.header() : entry.name,
                award != null ? XpIcon.FAVORITES : entry.message ? XpIcon.CHAT : XpIcon.GEAR, 0, y, w, h);
        int top = y + XpTheme.TITLE, room = h - XpTheme.TITLE - XpTheme.BORDER, left = 10;
        if (s.icons.isEnabled()) {
            int size = Math.min(20, room - 6);
            if (award != null) award.item(g, left + size / 2f, top + room / 2f, 1);
            else (entry.message ? XpIcon.INFO : entry.enabled ? XpIcon.ENABLED : XpIcon.DISABLED)
                    .draw(g, left, top + (room - size) / 2, size);
            left += size + 8;
        }
        int width = w - 10 - left;
        String text = award != null ? entry.name : entry.message ? entry.detail
                : !s.status.isEnabled() ? entry.name : entry.enabled ? "Enabled" : "Disabled";
        var font = s.font.is("Regular") || entry.message ? XpTheme.TEXT : XpTheme.BOLD;
        boolean progress = s.progress.isEnabled(), description = award != null && room >= 38 && !entry.detail.isBlank();
        int lines = 10 + (description ? 10 : 0) + (progress ? 10 : 0);
        int line = top + (room - lines) / 2;
        // Long titles move from side to side instead of being cut off.
        font.scroll(g, text, left, line, width, 10, XpTheme.INK, false);
        if (description) XpTheme.TEXT.aligned(g, XpTheme.TEXT.fit(entry.detail, width), left, line + 15, 0xff4a4a42);
        if (progress) XpTheme.progress(g, left, line + lines - 8, width, 8, entry.remaining(now));
    }

    private static void drawCard(GuiGraphicsExtractor g, Font font, Element element, NotificationSettings s,
                                 ModuleNotifications.Entry entry, int x, int y, float opacity, long now) {
        if (opacity <= 0) return;
        int w = element.baseWidth(), h = s.height.getInt();
        var theme = Glass.Theme.from(element.theme());
        if (theme == Glass.Theme.NOVOLINE) {
            drawNovoline(g, font, s, entry, x, y, w, opacity, now);
            return;
        }
        if (theme == Glass.Theme.WII) {
            drawWii(g, s, entry, x, y, w, h, opacity, now);
            return;
        }
        if (theme == Glass.Theme.METRO) {
            drawMetro(g, s, entry, x, y, w, h, opacity, now);
            return;
        }
        boolean square = theme == Glass.Theme.SKEET;
        boolean glass = theme == Glass.Theme.LAVALAMP || theme == Glass.Theme.LIQUIDGLASS;
        int radius = square ? 0 : Math.min(s.radius.getInt(), h / 2);
        float surfaceOpacity = opacity * s.opacity.getFloat();
        int background = s.background.getArgb();
        var award = entry.award instanceof AwardBadge earned ? earned : null;
        int accent = award != null ? award.color() : entry.enabled ? s.enabledColor.getArgb() : s.disabledColor.getArgb();
        if (s.shadow.isEnabled()) {
            Glass.round(g, x - 1, y + 1, w + 2, h + 2, radius + (square ? 0 : 1), tint(0x18000000, surfaceOpacity));
            Glass.round(g, x, y + 2, w, h, radius, tint(0x28000000, surfaceOpacity));
        }
        if (glass) {
            LegacyMenuPaint.hudGlass(g, x, y, w, h, radius, Glass.activeAccent(theme), surfaceOpacity,
                    theme == Glass.Theme.LAVALAMP, entry.id.hashCode() + (int)entry.started);
            if (s.border.isEnabled()) Glass.roundOutline(g, x, y, w, h, radius, 1, tint(0x55d9e9ff, surfaceOpacity));
        } else if (square) {
            int inset = s.border.isEnabled() ? 2 : 0;
            if (inset > 0) {
                g.fill(x, y, x + w, y + h, tint(0xff08090b, surfaceOpacity));
                g.fill(x + 1, y + 1, x + w - 1, y + h - 1, tint(0xff48494f, surfaceOpacity));
            }
            int fill = ClickThemeDesign.mix(background, 0xff070809, .35f);
            g.fill(x + inset, y + inset, x + w - inset, y + h - inset,
                    tint(fill & 0x00ffffff | background & 0xff000000, surfaceOpacity));
            g.fill(x + 3, y + 2, x + w - 3, y + 3, tint(accent, opacity));
        } else {
            int inset = s.border.isEnabled() ? 1 : 0;
            if (inset > 0) Glass.round(g, x, y, w, h, radius, tint(0x96515c6c, surfaceOpacity));
            Glass.round(g, x + inset, y + inset, w - inset * 2, h - inset * 2, Math.max(0, radius - inset),
                    tint(background, surfaceOpacity));
        }

        float center = y + (h - (s.progress.isEnabled() ? 2 : 0)) / 2f;
        if (award != null) {
            drawAward(g, s, entry, award, x, y, w, h, square ? 0 : radius, center, opacity, now, glass);
            return;
        }
        if (s.icons.isEnabled()) {
            int iconY = Math.round(center - 11);
            if (!square) {
                int fill = ClickThemeDesign.mix(background, accent, glass ? .08f : .12f);
                Glass.round(g, x + 10, iconY, 22, 22, 11, tint(fill & 0x00ffffff | (glass ? 145 : 235) << 24, opacity));
            }
            int icon = tint(accent, opacity);
            int left = x + 10;
            if (entry.message) {
                Glass.roundOutline(g, left + 5, iconY + 6, 12, 10, 1, 1.8f, icon);
                HudPrimitives.line(g, left + 5.5f, iconY + 7.5f, left + 11, iconY + 12, 1.8f, icon);
                HudPrimitives.line(g, left + 11, iconY + 12, left + 16.5f, iconY + 7.5f, 1.8f, icon);
            } else if (entry.enabled) {
                HudPrimitives.line(g, left + 6.5f, iconY + 11, left + 9.5f, iconY + 14, 1.8f, icon);
                HudPrimitives.line(g, left + 9.5f, iconY + 14, left + 15.5f, iconY + 8, 1.8f, icon);
            } else HudPrimitives.line(g, left + 7, iconY + 11, left + 15, iconY + 11, 1.8f, icon);
        }
        boolean regular = s.font.is("Regular");
        LegacyMenuFont title = regular ? LegacyMenuFont.SMALL : LegacyMenuFont.SMALL_BOLD;
        LegacyMenuFont state = regular ? LegacyMenuFont.TINY : LegacyMenuFont.TINY_BOLD;
        int textLeft = x + (s.icons.isEnabled() ? 42 : 12);
        int textRight = x + w - 12;
        if (s.status.isEnabled() && !entry.message) {
            String label = entry.enabled ? "On" : "Off";
            int pill = Math.round(state.width(label)) + (square ? 10 : 14);
            int pillX = x + w - pill - 10;
            int pillHeight = !square && !glass ? 16 : 14;
            int pillY = Math.round(center - pillHeight / 2f);
            int pillFill = !square && !glass ? ClickThemeDesign.mix(background, accent, .22f) : accent;
            int pillRadius = square ? 0 : glass ? 4 : 8;
            Glass.round(g, pillX, pillY, pill, pillHeight, pillRadius,
                    tint(pillFill & 0x00ffffff | (glass ? 20 : square ? 24 : 200) << 24, opacity));
            if (glass) Glass.roundOutline(g, pillX, pillY, pill, pillHeight, pillRadius, .5f,
                    tint(accent & 0x00ffffff | 0x46000000, opacity));
            state.centered(g, label, pillX, pillY, pill, pillHeight, tint(accent, opacity));
            textRight = pillX - 8;
        }
        String titleText = title.fit(entry.name, Math.max(0, textRight - textLeft));
        // Center the capitals, so names with and without descenders share a baseline.
        float titleY = center - (entry.message ? 6 : 0) - title.height("H") / 2;
        if (glass) title.draw(g, titleText, textLeft + .5f, titleY + .5f, tint(0x8c000000, opacity), "H");
        title.draw(g, titleText, textLeft, titleY, tint(s.text.getArgb(), opacity), "H");
        if (entry.message) {
            LegacyMenuFont.TINY.draw(g, LegacyMenuFont.TINY.fit(entry.detail, Math.max(0, textRight - textLeft)),
                    textLeft, center + 6 - LegacyMenuFont.TINY.height("H") / 2,
                    tint(ClickThemeDesign.mix(s.text.getArgb(), accent, .22f), opacity), "H");
        }
        if (s.progress.isEnabled()) drawProgress(g, entry, x, y, w, h, square ? 4 : 11, accent, opacity, now);
    }

    /** A white message card. Its picture is the channel of the module, unlit once the module is off. */
    private static void drawWii(GuiGraphicsExtractor g, NotificationSettings s, ModuleNotifications.Entry entry,
                                int x, int y, int w, int h, float opacity, long now) {
        var award = entry.award instanceof AwardBadge earned ? earned : null;
        float surface = opacity * s.opacity.getFloat(), center = y + h / 2f;
        if (s.shadow.isEnabled()) Glass.round(g, x + 1, y + 2, w, h, Wii.radius(w, h), tint(0x38202830, surface));
        if (award != null) {
            Wii.channel(g, x, y, w, h, Wii.VIOLET, surface);
            drawAward(g, s, entry, award, x, y, w, h, Wii.radius(w, h), center, opacity, now, false);
            return;
        }
        Wii.paper(g, x, y, w, h, surface);
        Glass.roundOutline(g, x, y, w, h, Wii.radius(w, h), 1.5f, tint(Wii.CYAN, opacity));
        int left = x + 12, pad = 5;
        if (s.icons.isEnabled()) {
            int iw = Math.round((h - 2 * pad) * 1.35f), ih = h - 2 * pad;
            boolean lit = entry.message || entry.enabled;
            if (lit) Wii.channel(g, x + pad + 1, y + pad, iw, ih, Wii.color(entry.message ? Metro.NAVY : Metro.color(entry.name)), opacity);
            else Wii.paper(g, x + pad + 1, y + pad, iw, ih, opacity);
            Metro.icon(g, entry.message ? "bell" : Metro.icon(entry.name, ""), x + pad + 1 + iw / 2f, center, Math.round(ih * .7f), tint(lit ? 0xffffffff : 0xffa9adb3, opacity));
            left = x + pad + iw + 9;
        }
        String detail = entry.message ? entry.detail
                : s.status.isEnabled() ? dev.vibe.language.LanguageManager.translate(entry.enabled ? "Enabled" : "Disabled") : "";
        int room = Math.max(0, x + w - 9 - left);
        Wii.BODY.aligned(g, Wii.BODY.fit(entry.name, room), left, center - (detail.isEmpty() ? 0 : 6), tint(Wii.INK, opacity));
        if (!detail.isEmpty())
            Wii.TINY.aligned(g, Wii.TINY.fit(detail, room), left, center + 5, tint(entry.enabled && !entry.message ? 0xff1f9fd2 : Wii.SOFT, opacity));
        if (s.progress.isEnabled()) {
            Glass.round(g, left, y + h - 6, room, 2, 1, tint(0xffd3d6da, opacity));
            Glass.round(g, left, y + h - 6, Math.round(room * entry.remaining(now)), 2, 1, tint(Wii.CYAN, opacity));
        }
    }

    /** Toast: one coloured tile per module with its icon, grey once the module is off. */
    private static void drawMetro(GuiGraphicsExtractor g, NotificationSettings s, ModuleNotifications.Entry entry,
                                  int x, int y, int w, int h, float opacity, long now) {
        var award = entry.award instanceof AwardBadge earned ? earned : null;
        float surface = opacity * s.opacity.getFloat();
        if (s.shadow.isEnabled()) g.fill(x + 2, y + 2, x + w + 2, y + h + 2, tint(0x40000000, surface));
        int color = award != null ? Metro.INDIGO : entry.enabled ? Metro.color(entry.name) : 0xff464646;
        Metro.tile(g, x, y, w, h, color, surface);
        float center = y + h / 2f;
        if (award != null) {
            drawAward(g, s, entry, award, x, y, w, h, 0, center, opacity, now, false);
            return;
        }
        int left = x + 12;
        if (s.icons.isEnabled()) {
            g.fill(x, y, x + h, y + h, tint(0x26000000, surface));
            Metro.icon(g, entry.message ? "bell" : Metro.icon(entry.name, ""), x + h / 2f, center, Math.round(h * .56f), tint(0xffffffff, opacity));
            left = x + h + 9;
        }
        String detail = entry.message ? entry.detail
                : s.status.isEnabled() ? dev.vibe.language.LanguageManager.translate(entry.enabled ? "Enabled" : "Disabled") : "";
        var title = s.font.is("Regular") ? LegacyMenuFont.SMALL : LegacyMenuFont.SMALL_BOLD;
        int room = Math.max(0, x + w - 8 - left);
        title.aligned(g, title.fit(entry.name, room), left, center - (detail.isEmpty() ? 0 : 5.5f), tint(s.text.getArgb(), opacity));
        if (!detail.isEmpty())
            LegacyMenuFont.COMPACT.aligned(g, LegacyMenuFont.COMPACT.fit(detail, room), left, center + 6, tint(0xe0ffffff, opacity));
        if (s.progress.isEnabled()) g.fill(x, y + h - 2, x + Math.round(w * entry.remaining(now)), y + h, tint(0xb0ffffff, opacity));
    }

    private static void drawProgress(GuiGraphicsExtractor g, ModuleNotifications.Entry entry, int x, int y, int w, int h,
                                     int inset, int accent, float opacity, long now) {
        int progress = Math.round((w - inset * 2) * entry.remaining(now));
        g.fill(x + inset, y + h - 5, x + w - inset, y + h - 4, tint(0x12ffffff, opacity));
        if (progress > 0) g.fill(x + inset, y + h - 5, x + inset + progress, y + h - 4, tint(accent, .65f * opacity));
    }

    /** Item badge, coloured headline and title over a wash in the colour of the advancement's type. */
    private static void drawAward(GuiGraphicsExtractor g, NotificationSettings s, ModuleNotifications.Entry entry, AwardBadge award,
                                  int x, int y, int w, int h, int radius, float center, float opacity, long now, boolean glass) {
        int accent = award.color(), edge = radius == 0 ? 3 : 1;
        // Glass can sit in front of a bright sky, where the headline needs a darker wash.
        int wash = glass ? ClickThemeDesign.alpha(ClickThemeDesign.mix(0xff0b0e14, accent, .25f), 165) : ClickThemeDesign.alpha(accent, 62);
        int end = glass ? ClickThemeDesign.alpha(wash, 70) : ClickThemeDesign.alpha(accent, 4);
        LegacyMenuPaint.roundedGradient(g, x + edge, y + edge, w - edge * 2, h - edge * 2, Math.max(0, radius - edge),
                tint(wash, opacity), tint(end, opacity));
        long age = now - entry.started;
        int size = Math.min(26, h - 10);
        if (s.icons.isEnabled()) award.draw(g, x + 22, center, size, opacity, s.animation.isEnabled() ? age : 10_000);
        int left = x + (s.icons.isEnabled() ? 42 : 12), width = x + w - 10 - left;
        boolean description = h >= 50 && !entry.detail.isBlank();
        float middle = description ? center - 6 : center;
        LegacyMenuFont.TINY_BOLD.draw(g, LegacyMenuFont.TINY_BOLD.fit(award.header(), width), left,
                middle - 6 - LegacyMenuFont.TINY_BOLD.height("H") / 2, tint(accent, opacity), "H");
        LegacyMenuFont title = s.font.is("Regular") ? LegacyMenuFont.SMALL : LegacyMenuFont.SMALL_BOLD;
        // Long titles move from side to side instead of being cut off.
        int row = Math.round(middle + 5.5f) - 6;
        if (glass) title.scroll(g, entry.name, left + 1, row + 1, width, 12, tint(0x8c000000, opacity), false);
        title.scroll(g, entry.name, left, row, width, 12, tint(s.text.getArgb(), opacity), false);
        if (description) LegacyMenuFont.TINY.draw(g, LegacyMenuFont.TINY.fit(entry.detail, width), left,
                middle + 17 - LegacyMenuFont.TINY.height("H") / 2,
                tint(ClickThemeDesign.mix(s.text.getArgb(), accent, .22f), opacity), "H");
        if (s.progress.isEnabled()) drawProgress(g, entry, x, y, w, h, radius == 0 ? 4 : 11, accent, opacity, now);
    }

    private static void drawNovoline(GuiGraphicsExtractor g, Font font, NotificationSettings s, ModuleNotifications.Entry entry,
                                     int x, int y, int w, float opacity, long now) {
        var award = entry.award instanceof AwardBadge earned ? earned : null;
        int accent = award != null ? award.color() : entry.message ? 0xffffffff : entry.enabled ? 0xff87e331 : 0xffff5050;
        g.fill(x, y, x + w, y + 24, tint(0x6e000000, opacity * s.opacity.getFloat()));
        if (award != null) {
            LegacyMenuPaint.roundedGradient(g, x, y, w, 24, 0, tint(ClickThemeDesign.alpha(accent, 70), opacity), 0);
            if (s.icons.isEnabled()) award.item(g, x + 12, y + 12, opacity);
        } else if (s.icons.isEnabled()) {
            float offset = entry.message ? 0 : entry.enabled ? -1 : 1.5f;
            NOVOLINE_NOTICE.aligned(g, entry.message ? "K" : entry.enabled ? "H" : "I", x + offset, y + 12, tint(accent, opacity));
        }
        int left = x + (s.icons.isEnabled() ? 25 : 3), available = x + w - left - 3;
        var title = Component.literal(entry.name).withStyle(style -> style.withFont(HudExtras.NOVOLINE_FONT));
        g.text(font, Language.getInstance().getVisualOrder(font.substrByWidth(title, available)), left, y + 2, tint(0xffffffff, opacity), true);
        String detail = award != null ? award.header() : entry.message ? entry.detail : entry.enabled ? "Enabled" : "Disabled";
        String timer = String.format(Locale.ROOT, " (%.1fs)", entry.remaining(now) * entry.duration / 1000f);
        var body = Component.literal(detail).withStyle(style -> style.withFont(HudExtras.NOVOLINE_FONT));
        var countdown = Component.literal(timer).withStyle(style -> style.withFont(HudExtras.NOVOLINE_FONT));
        var line = font.substrByWidth(body, Math.max(0, available - font.width(countdown)));
        g.text(font, Language.getInstance().getVisualOrder(line), left, y + 13, tint(0xffc8c8c8, opacity), true);
        g.text(font, countdown, left + font.width(line), y + 13, tint(0xffc8c8c8, opacity), true);
        if (s.progress.isEnabled()) g.fill(x, y + 23, x + Math.round(w * (1 - entry.remaining(now))), y + 24, tint(accent, opacity));
    }

    private static int tint(int color, float opacity) {
        return ClickThemeDesign.alpha(color, Math.round((color >>> 24) * opacity));
    }
}
