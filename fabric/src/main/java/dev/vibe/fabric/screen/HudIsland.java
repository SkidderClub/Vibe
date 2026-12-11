package dev.vibe.fabric.screen;

import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.feedback.ModuleNotifications;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.component.ResolvableProfile;

final class HudIsland {
    private static final Identifier GHOST = Identifier.fromNamespaceAndPath("vibe", "branding/ghost-static.png");
    private enum View { IDLE, TAB, NOTE, TARGET }

    final HudLayout.Element element = new HudLayout.Element("Dynamic Island", -1, 8, 110, 22, false);
    private final Option tab = Option.toggle("Tab", true);
    private final Option alerts = Option.toggle("Notifications", true);
    private final Option targets = Option.toggle("Target HUD", true);
    private final Option logo = Option.toggle("Show logo", true);
    private final Option animate = Option.toggle("Animate", true);
    private final Option previewView = Option.choice("Preview", "Idle", "Idle", "Tab", "Notification", "Target HUD");

    private View last = View.IDLE;
    private long lastFrame, switched;
    private float width = 110, height = 22;
    private boolean tabDown, tabLocked;
    private Object world;

    List<Option> options() { return List.of(tab, alerts, targets, logo, animate, previewView); }
    boolean tab() { return element.enabled() && tab.on(); }
    boolean notifications() { return element.enabled() && alerts.on(); }
    boolean target() { return element.enabled() && targets.on(); }

    void draw(GuiGraphicsExtractor graphics, Minecraft client, HudExtras extras, HudLayout layout, boolean preview) {
        long now = System.nanoTime();
        if (world != client.level) {
            world = client.level;
            tabDown = tabLocked = false;
            last = View.IDLE;
            width = 110;
            height = 22;
        }
        boolean down = client.gui.screen() == null && client.options.keyPlayerList.isDown();
        if (!preview) {
            if (layout.tabToggle.on() && down && !tabDown) tabLocked = !tabLocked;
            if (!layout.tabToggle.on()) tabLocked = false;
            tabDown = down;
        }
        var notification = !preview && notifications() ? extras.latestNotification(now / 1_000_000L) : null;
        var target = !preview && target() ? extras.latestTarget(client) : null;
        View next = preview ? switch (previewView.value()) {
            case "Tab" -> View.TAB;
            case "Notification" -> View.NOTE;
            case "Target HUD" -> View.TARGET;
            default -> View.IDLE;
        } : tab() && (layout.tabToggle.on() ? tabLocked : down) ? View.TAB
                : notification != null ? View.NOTE : target != null ? View.TARGET : View.IDLE;
        if (next != last) {
            switched = now;
            last = next;
        }
        List<PlayerInfo> list = next == View.TAB && !preview && client.player != null
                ? client.player.connection.getListedOnlinePlayers().stream()
                        .sorted(Comparator.comparing(info -> info.getProfile().name(), String.CASE_INSENSITIVE_ORDER))
                        .limit(12).toList() : List.of();
        int columns = next == View.TAB && list.size() > 6 ? 2 : 1;
        int rows = preview ? 3 : Math.max(1, (list.size() + columns - 1) / columns);
        float destWidth = switch (next) {
            case IDLE -> 110;
            case NOTE, TARGET -> 158;
            case TAB -> 146 * columns;
        };
        destWidth = Math.min(destWidth, Math.max(80, (graphics.guiWidth() - 12) / element.scale()));
        float destHeight = switch (next) {
            case IDLE -> 22;
            case NOTE, TARGET -> 36;
            case TAB -> 10 + 14 * rows;
        };
        float a = 1f;
        int w = Math.round(destWidth), h = Math.round(destHeight);
        if (!preview && animate.on()) {
            double elapsed = Math.min(.09, Math.max(0, now - lastFrame) / 1e9);
            float step = (float)(1 - Math.exp(-elapsed * 17));
            width += (destWidth - width) * step;
            height += (destHeight - height) * step;
            w = Math.round(width);
            h = Math.round(height);
            a = MenuCompositor.smooth((now - switched - 60_000_000L) / 135_000_000f);
        } else if (!preview) {
            width = destWidth;
            height = destHeight;
        }
        if (!preview) lastFrame = now;
        int x = (element.baseWidth() - w) / 2;
        if (preview) x = 0;
        HudPrimitives.surface(graphics, element, x, 0, w, h);
        if (a <= .03f) return;
        graphics.enableScissor(x + 2, 1, x + w - 2, h - 1);
        try {
            switch (next) {
                case IDLE -> idle(graphics, client, x, w, h, a);
                case NOTE -> note(graphics, client, notification, x, w, a);
                case TARGET -> target(graphics, client, target, x, w, a);
                case TAB -> tab(graphics, client, list, x, w, rows, columns, a, preview);
            }
        } finally { graphics.disableScissor(); }
    }

    private void idle(GuiGraphicsExtractor g, Minecraft client, int x, int w, int h, float a) {
        if (logo.on()) {
            int left = x + w / 2 - 20;
            g.blit(GuiPipeline.TEXTURED, GHOST, left, h / 2 - 8, 0, 0, 16, 16, 16, 16, 16, 16, HudPrimitives.alpha(0xffffffff, a));
            g.text(client.font, "Vibe", left + 21, (h - 8) / 2, HudPrimitives.alpha(Glass.TEXT, a), false);
        } else g.centeredText(client.font, "Vibe", x + w / 2, (h - 8) / 2, HudPrimitives.alpha(Glass.TEXT, a));
    }

    private void note(GuiGraphicsExtractor g, Minecraft client, ModuleNotifications.Entry entry, int x, int w, float a) {
        boolean on = entry == null || entry.enabled;
        int c = on ? 0xff89ddb6 : 0xffebadb3;
        Glass.round(g, x + 7, 7, 21, 21, 8, HudPrimitives.alpha(c, a * .25f));
        g.centeredText(client.font, on ? "+" : "−", x + 17, 13, HudPrimitives.alpha(c, a));
        g.text(client.font, Glass.fit(client.font, entry == null ? "FullBright" : entry.name, w - 44), x + 34, 8,
                HudPrimitives.alpha(Glass.TEXT, a), false);
        String detail = entry != null && entry.message ? entry.detail : on ? "Enabled" : "Disabled";
        g.text(client.font, Glass.fit(client.font, detail, w - 42), x + 34, 20, HudPrimitives.alpha(Glass.MUTED, a), false);
    }

    private void target(GuiGraphicsExtractor g, Minecraft client, TargetThemes.Data target, int x, int w, float a) {
        if (target == null) target = TargetThemes.Data.of(client, null, .8f, -1, true);
        if (a > .3f) PlayerFaceExtractor.extractRenderState(g, ResolvableProfile.createResolved(target.profile()), x + 6, 5, 25);
        g.text(client.font, Glass.fit(client.font, target.name(), w - 46), x + 37, 7, HudPrimitives.alpha(Glass.TEXT, a), false);
        int start = x + 37, end = x + w - 8;
        g.fill(start, 23, end, 26, HudPrimitives.alpha(0xaa344957, a));
        g.fill(start, 23, start + Math.round((end - start) * target.ratio()), 26,
                HudPrimitives.alpha(Glass.activeAccent(Glass.Theme.LAVALAMP), a));
    }

    private void tab(GuiGraphicsExtractor g, Minecraft client, List<PlayerInfo> players, int x, int w, int rows,
                     int columns, float a, boolean preview) {
        if (preview) {
            var samples = List.of("Explorer", "Builder", "Rival");
            for (int i = 0; i < samples.size(); i++)
                g.text(client.font, samples.get(i), x + 7, 5 + i * 14, HudPrimitives.alpha(Glass.TEXT, a), false);
            return;
        }
        int cell = w / columns;
        for (int i = 0; i < players.size(); i++) {
            var info = players.get(i);
            int left = x + 5 + i / rows * cell, top = 5 + i % rows * 14;
            if (a > .35f) PlayerFaceExtractor.extractRenderState(g, info.getSkin(), left, top - 1, 10);
            String latency = info.getLatency() + "ms";
            int right = left + cell - client.font.width(latency) - 13;
            var display = info.getTabListDisplayName();
            var protect = dev.vibe.fabric.VibeFabric.MODULES.nameProtect;
            String name = display == null ? protect.displayName(client, info.getProfile().name())
                    : protect.protect(client, display).getString();
            g.text(client.font, Glass.fit(client.font, name, right - left - 17), left + 14, top, HudPrimitives.alpha(Glass.TEXT, a), false);
            g.text(client.font, latency, right, top, HudPrimitives.alpha(Glass.MUTED, a), false);
        }
    }
}
