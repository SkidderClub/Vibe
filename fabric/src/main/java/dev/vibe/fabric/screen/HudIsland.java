package dev.vibe.fabric.screen;

import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.feedback.ModuleNotifications;
import dev.vibe.hud.OverlaySettings;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.component.ResolvableProfile;

final class HudIsland {
    private static final Identifier GHOST = Identifier.fromNamespaceAndPath("vibe", "branding/ghost-static.png");
    private enum View { IDLE, TAB, NOTE, TARGET }
    private final OverlaySettings.DynamicIsland settings = new OverlaySettings.DynamicIsland(setting -> setting);
    final HudLayout.Element element = new HudLayout.Element("Dynamic Island", -1, 8, 108, 28, false,
            "Vibe", "Vibe", "Skeet", "LiquidGlass", "Lavalamp", "Windows 8", "Wii");
    private final List<Option> options = settings.all.stream().map(Option::legacy).toList();
    private final HudTween width = new HudTween(), height = new HudTween(), transition = new HudTween(), health = new HudTween();
    private boolean tabDown, tabLocked, wasPreview;
    private Object world;
    private Payload shown, previous;
    private float blend;

    List<Option> options() { return options; }
    boolean tab() { return owns("Tab"); }
    boolean notifications() { return owns("Notification"); }
    boolean target() { return owns("TargetHud"); }
    private boolean owns(String view) { return element.enabled() && settings.transforms.isSelected(view); }

    void measure(Minecraft client, HudExtras extras, HudTab tab, int viewportW, int viewportH, boolean preview) {
        long now = System.nanoTime() / 1_000_000;
        if (world != client.level || preview != wasPreview) {
            world = client.level;
            wasPreview = preview;
            tabDown = tabLocked = false;
            shown = previous = null;
        }
        boolean allowed = client.gui.screen() == null;
        boolean down = allowed && client.options.keyPlayerList.isDown();
        if (!preview) {
            boolean toggle = HudTab.keyToggle();
            if (toggle && down && !tabDown) tabLocked = !tabLocked;
            if (!toggle) tabLocked = false;
            tabDown = down;
        }
        var notification = !preview && notifications() ? extras.latestNotification(now) : null;
        var target = !preview && target() ? extras.latestTarget(client) : null;
        View next = tab() && allowed && (HudTab.keyToggle() ? tabLocked : down) ? View.TAB
                : notification != null ? View.NOTE : target != null ? View.TARGET : View.IDLE;
        if (preview) {
            next = switch (settings.preview.getValue()) {
                case "Tab" -> View.TAB;
                case "Notification" -> View.NOTE;
                case "TargetHud" -> View.TARGET;
                default -> View.IDLE;
            };
            if (next == View.TARGET) target = TargetThemes.Data.of(client, null, .8f, -1, true);
        }

        HudTab.Layout table = next == View.TAB ? tab.measure(client, viewportW, viewportH, element.scale(), preview) : null;
        int idleW = Math.max(settings.idleWidth.getInt(),
                client.font.width(settings.title.getValue()) + (settings.logo.isEnabled() ? 46 : 24));
        int idleH = settings.idleHeight.getInt();
        int targetW = switch (next) {
            case IDLE -> idleW;
            case NOTE -> Math.min(320, Math.max(180, client.font.width(notification == null ? "Scaffold" : notification.name) + 90));
            case TARGET -> Math.max(188, extras.target.baseWidth());
            case TAB -> table.width();
        };
        int targetH = switch (next) {
            case IDLE -> idleH;
            case NOTE -> 46;
            case TARGET -> 48;
            case TAB -> table.height();
        };
        targetW = Math.min(targetW, Math.max(60, Math.round(viewportW / element.scale()) - 12));
        Object key = switch (next) {
            case NOTE -> notification;
            case TARGET -> target.profile().id();
            default -> next;
        };
        if (shown == null || preview) {
            width.snap(preview ? targetW : idleW);
            height.snap(preview ? targetH : idleH);
            transition.snap(1);
        } else if (shown.view != next || !Objects.equals(shown.identity, key)) {
            transition.snap(0);
            previous = shown;
        }
        shown = new Payload(next, key, notification, target, table);
        float speed = !preview && settings.animate.isEnabled() ? settings.duration.getFloat() : 0;
        String ease = settings.easing.getValue();
        blend = transition.update(1, now, speed, ease);
        element.setSize(Math.round(width.update(targetW, now, speed, ease)), Math.round(height.update(targetH, now, speed, ease)));
    }

    void draw(GuiGraphicsExtractor graphics, Minecraft client, HudTab tab) {
        if (shown == null) return;
        int w = element.baseWidth(), h = element.baseHeight();
        HudOverlays.panel(graphics, element, settings, 0, 0, w, h, 1);
        graphics.enableScissor(3, 3, w - 3, h - 3);
        try {
            if (previous != null && blend < .5f) contents(graphics, client, tab, previous, w, h, 1 - blend * 2);
            float opacity = Math.clamp((blend - .28f) / .72f, 0, 1);
            if (opacity > .015f) contents(graphics, client, tab, shown, w, h, opacity);
        } finally { graphics.disableScissor(); }
        if (blend >= 1) previous = null;
    }

    private void contents(GuiGraphicsExtractor graphics, Minecraft client, HudTab tab, Payload view, int w, int h, float a) {
        switch (view.view) {
            case IDLE -> idle(graphics, client, w, h, a);
            case TAB -> tab.contents(graphics, client, view.table, (w - view.table.width()) / 2, 0, a);
            case NOTE -> note(graphics, client, view.notification, w, h, a);
            case TARGET -> target(graphics, client, view.target, w, a);
        }
    }

    private void idle(GuiGraphicsExtractor g, Minecraft client, int w, int h, float a) {
        String title = settings.title.getValue();
        int logoWidth = settings.logo.isEnabled() ? 23 : 0;
        int left = (w - client.font.width(title) - logoWidth) / 2;
        if (settings.logo.isEnabled())
            g.blit(GuiPipeline.TEXTURED, GHOST, left, (h - 18) / 2, 0, 0, 18, 18, 18, 18, 18, 18, HudPrimitives.alpha(0xffffffff, a));
        g.text(client.font, title, left + logoWidth, Glass.capTop(h), HudPrimitives.alpha(settings.text.getArgb(), a), settings.shadow.isEnabled());
    }

    private void note(GuiGraphicsExtractor g, Minecraft client, ModuleNotifications.Entry entry, int w, int h, float a) {
        boolean on = entry == null || entry.enabled;
        var award = entry != null && entry.award instanceof AwardBadge earned ? earned : null;
        int color = award != null ? award.color() : Metro.accent(element, on ? 0xff89ddb6 : 0xffebadb3);
        if (award != null) award.draw(g, 21, h / 2f, 24, a, System.nanoTime() / 1_000_000 - entry.started);
        else {
            Glass.round(g, 10, (h - 22) / 2, 22, 22, 7, HudPrimitives.alpha(color, a * .16f));
            g.centeredText(client.font, on ? "+" : "−", 21, Glass.capTop(h), HudPrimitives.alpha(color, a));
        }
        g.text(client.font, client.font.plainSubstrByWidth(entry == null ? "Scaffold" : entry.name, Math.max(0, w - 56)),
                42, 11, HudPrimitives.alpha(settings.text.getArgb(), a), settings.shadow.isEnabled());
        String detail = award != null ? award.header() : entry != null && entry.message ? entry.detail : on ? "Enabled" : "Disabled";
        g.text(client.font, client.font.plainSubstrByWidth(detail, Math.max(0, w - 56)), 42, 26, HudPrimitives.alpha(award == null ? Metro.soft(element, 0xff9dafc1) : color, a), false);
        float remaining = entry == null ? .85f : entry.remaining(System.nanoTime() / 1_000_000);
        int end = 12 + Math.round((w - 24) * remaining);
        if (end > 12) g.fill(12, h - 4, end, h - 3, HudPrimitives.alpha(color, a * .65f));
    }

    private void target(GuiGraphicsExtractor g, Minecraft client, TargetThemes.Data target, int w, float a) {
        if (a > .3f) PlayerFaceExtractor.extractRenderState(g, ResolvableProfile.createResolved(target.profile()), 9, 8, 32);
        g.text(client.font, client.font.plainSubstrByWidth(target.name(), Math.max(0, w - 63)), 51, 8,
                HudPrimitives.alpha(settings.text.getArgb(), a), settings.shadow.isEnabled());
        int end = Math.max(51, w - 12);
        Glass.round(g, 51, 22, end - 51, 4, 2, HudPrimitives.alpha(Metro.on(element) ? 0x55000000 : 0xff354153, a));
        float fraction = health.update(target.ratio(), System.nanoTime() / 1_000_000, wasPreview ? 0 : 180, "Cubic");
        int fill = Math.round((end - 51) * fraction);
        if (fill > 0) Glass.round(g, 51, 22, fill, 4, 2, HudPrimitives.alpha(Metro.accent(element, settings.accent.getArgb()), a));
        String hp = String.format(Locale.ROOT, "%.1f", target.hp() + target.absorption());
        g.text(client.font, hp, 51, 32, HudPrimitives.alpha(Metro.soft(element, 0xffacbdce), a), false);
    }

    private record Payload(View view, Object identity, ModuleNotifications.Entry notification, TargetThemes.Data target, HudTab.Layout table) { }
}
