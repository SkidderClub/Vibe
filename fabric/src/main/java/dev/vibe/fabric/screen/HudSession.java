package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;

import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.hud.DashboardSettings;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;

/** Keeps confirmed system events separate from a death observed after our attack. */
final class HudSession {
    private static final String NAME = "([A-Za-z0-9_]{1,16})";
    private static final Pattern PLUGIN_KILL = Pattern.compile(NAME
            + " (?:was (?:slain|killed|eliminated|shot) by|was (?:knocked|thrown) into the void by) "
            + NAME + "[.!](?: +FINAL KILL!)?", Pattern.CASE_INSENSITIVE);
    private static final Pattern PIT_KILL = Pattern.compile("KILL! on (?:\\[[^\\]\\r\\n]{1,16}\\] +)?" + NAME
            + " +\\+[0-9][0-9,.]*XP +\\+[0-9][0-9,.]*g", Pattern.CASE_INSENSITIVE);
    enum Kind { JOIN, LEAVE, KILL, DEATH, BOOKMARK, PROFILE }
    record Event(Kind kind, String actor, String victim, UUID actorId, UUID victimId, ItemStack weapon, boolean confirmed, long time) {
        String description() {
            if (kind == Kind.KILL) return actor + (confirmed ? " → " : " ?→ ") + victim;
            if (kind == Kind.DEATH) return "You died";
            return actor;
        }
    }

    final HudLayout.Element killFeed = new HudLayout.Element("Kill Feed", -2, 9, 174, 76, false,
            "Vibe", "Vibe", "Skeet", "LiquidGlass", "Lavalamp", "Windows 8", "Wii", "CounterStrike", "Fortnite");
    final HudLayout.Element timeline = new HudLayout.Element("Session Timeline", 8, 132, 155, 70, false);
    final HudLayout.Element session = new HudLayout.Element("Session Info", 9, 96, 154, 56, false);
    final HudLayout.Element stalker = new HudLayout.Element("Stalker", 9, 192, 212, 50, false);

    private final DashboardSettings feed = new DashboardSettings(setting -> setting, killFeed.name);
    private final DashboardSettings history = new DashboardSettings(setting -> setting, timeline.name);
    private final List<Option> feedOptions = feed.all.stream().map(Option::legacy).toList();
    private final List<Option> historyOptions = history.all.stream().map(Option::legacy).toList();
    private final java.util.Map<UUID, Double> walkedByAccount = new java.util.HashMap<>();
    private net.minecraft.world.phys.Vec3 previousPosition;
    private Player previousPlayer;
    private final Deque<Event> events = new ArrayDeque<>();
    private boolean connected, wasDead;
    private long started;
    private int deaths, confirmedKills;
    private List<Player> nearby = List.of();
    private int sampleTicks;

    HudSession() {
        history.timelineActions(this::bookmark, () -> {
            var client = Minecraft.getInstance();
            if (client.gui.screen() instanceof HudEditor editor) client.gui.setScreen(new ToolScreen.Activity(editor, true));
        });
    }

    List<Option> options(HudLayout.Element element) {
        if (element == killFeed) return feedOptions;
        if (element == timeline) return historyOptions;
        return List.of();
    }

    void updateBounds() {
        measure(true);
    }

    void measure(boolean preview) {
        stalker.setSize(212, Math.max(0, 50 * Math.max(preview ? 1 : 0, nearby.size()) - 2));
        long time = now();
        int kills = 0, entries = 0;
        if (!preview && (killFeed.enabled() || timeline.enabled())) {
            for (Event event : events) {
                if (time - event.time <= history.lifetime.getDouble() * 1000) entries++;
                if ((event.kind == Kind.KILL || event.kind == Kind.DEATH) && time - event.time <= feed.lifetime.getDouble() * 1000) kills++;
            }
        }
        killFeed.setSize(feed.width.getInt(), 8 + Math.min(feed.rows.getInt(), preview ? 3 : kills) * stride());
        timeline.setSize(history.width.getInt(), 8 + Math.min(history.rows.getInt(), preview ? 3 : entries) * 24);
    }

    private int stride() { return killFeed.theme().equals("Fortnite") ? 17 : 24; }

    void tick(Minecraft client) {
        boolean inGame = client.player != null && client.level != null;
        if (inGame != connected) {
            connected = inGame;
            String address = inGame ? client.isLocalServer() ? "Singleplayer" : "Multiplayer" : "Left world";
            add(new Event(inGame ? Kind.JOIN : Kind.LEAVE, address, "", null, null, ItemStack.EMPTY, true, now()));
            if (inGame) {
                started = now();
                deaths = confirmedKills = 0;
            } else {
                nearby = List.of();
                previousPlayer = null;
                previousPosition = null;
            }
            wasDead = false;
        }
        if (!inGame) return;
        boolean dead = client.player.isDeadOrDying();
        if (dead && !wasDead) {
            deaths++;
            add(new Event(Kind.DEATH, "", client.player.getGameProfile().name(), null, client.player.getUUID(), ItemStack.EMPTY, true, now()));
        }
        wasDead = dead;
        if (previousPlayer == client.player && previousPosition != null) {
            var delta = client.player.position().subtract(previousPosition);
            double walked = delta.horizontalDistance();
            if (walked > 0 && walked <= 4 && Math.abs(delta.y) <= 6)
                walkedByAccount.merge(client.player.getUUID(), walked, Double::sum);
        }
        previousPlayer = client.player;
        previousPosition = client.player.position();
        if ((stalker.enabled() || client.gui.screen() instanceof HudEditor) && sampleTicks++ % 5 == 0) {
            nearby = client.level.players().stream().filter(p -> p != client.player &&
                            (VibeFabric.MODULES.friends.isFriend(p) || VibeFabric.TARGETS.isPriority(p.getGameProfile().name())))
                    .limit(8).map(Player.class::cast).toList();
        }
    }

    void bookmark() {
        if (connected) add(new Event(Kind.BOOKMARK, "Bookmark", "", null, null, ItemStack.EMPTY, true, now()));
    }

    void profile(String profile) {
        add(new Event(Kind.PROFILE, profile, "", null, null, ItemStack.EMPTY, true, now()));
    }

    List<Event> entries() { return List.copyOf(events); }
    int kills() { return confirmedKills; }
    int deaths() { return deaths; }
    String playTime() { return connected ? elapsed(now() - started) : "—"; }

    void observed(Minecraft client, Player target, ItemStack used) {
        if (client.player == null || !target.isDeadOrDying()) return;
        addKill(client, client.player.getGameProfile().name(), target.getGameProfile().name(), used, false);
    }

    void message(Minecraft client, Component message) {
        if (client.player == null || client.level == null) return;
        if (translated(client, message)) return;
        String raw = net.minecraft.ChatFormatting.stripFormatting(message.getString());
        if (raw == null || raw.length() > 200) return;
        var match = PLUGIN_KILL.matcher(raw.trim());
        if (match.matches()) addKill(client, match.group(2), match.group(1), ItemStack.EMPTY, true);
        else {
            var pit = PIT_KILL.matcher(raw.trim());
            if (pit.matches()) addKill(client, client.player.getGameProfile().name(), pit.group(1), ItemStack.EMPTY, true);
        }
    }

    private boolean translated(Minecraft client, Component message) {
        if (message.getContents() instanceof TranslatableContents contents && contents.getKey().startsWith("death.")) {
            Object[] args = contents.getArgs();
            if (args.length > 0) addKill(client, args.length > 1 ? plain(args[1]) : "", plain(args[0]), ItemStack.EMPTY, true);
            return true;
        }
        for (Component sibling : message.getSiblings()) if (translated(client, sibling)) return true;
        return false;
    }

    private void addKill(Minecraft client, String actor, String victim, ItemStack stack, boolean confirmed) {
        var connection = client.player.connection;
        var killed = connection.getPlayerInfoIgnoreCase(victim);
        if (killed == null) return;
        var killer = actor.isEmpty() ? null : connection.getPlayerInfoIgnoreCase(actor);
        UUID victimId = killed.getProfile().id(), actorId = killer == null ? null : killer.getProfile().id();
        long time = now();
        var iterator = events.iterator();
        while (iterator.hasNext()) {
            Event prior = iterator.next();
            if (time - prior.time > 2800) break;
            if (prior.kind != Kind.KILL || !victimId.equals(prior.victimId)) continue;
            if (prior.confirmed || !confirmed) return;
            if (stack.isEmpty() && actorId != null && actorId.equals(prior.actorId)) stack = prior.weapon;
            iterator.remove();
            break;
        }
        var own = client.player.getUUID();
        boolean localKill = !own.equals(victimId)
                && (actorId != null ? own.equals(actorId) : actor.equalsIgnoreCase(client.player.getGameProfile().name()));
        if (localKill) {
            if (confirmed) {
                confirmedKills++;
                VibeFabric.MODULES.meme.confirmedKill(client.player);
            }
            VibeFabric.MODULES.killsay.kill(client.player, victim, time);
        }
        add(new Event(Kind.KILL, actor, victim, actorId, victimId, stack, confirmed, time));
    }

    private void add(Event event) {
        events.addFirst(event);
        while (events.size() > 64) events.removeLast();
    }

    void draw(GuiGraphicsExtractor graphics, Minecraft client, HudLayout.Element element, boolean preview) {
        if (element == killFeed) drawFeed(graphics, client, preview);
        else if (element == timeline) drawTimeline(graphics, client, preview);
        else if (element == session) drawSession(graphics, client, preview);
        else if (element == stalker) drawStalker(graphics, client, preview);
    }

    private void drawFeed(GuiGraphicsExtractor graphics, Minecraft client, boolean preview) {
        long time = now(), lifetime = Math.round(1000 * feed.lifetime.getDouble());
        if (killFeed.baseHeight() <= 8) return;
        if (!killFeed.theme().equals("CounterStrike") && !killFeed.theme().equals("Fortnite"))
            HudOverlays.panel(graphics, killFeed, feed, 0, 0, killFeed.baseWidth(), killFeed.baseHeight(), 1);
        List<Event> source = preview ? List.of(
                new Event(Kind.KILL, "You", "Opponent", null, null, client.level == null ? ItemStack.EMPTY : new ItemStack(Items.DIAMOND_SWORD), true, time),
                new Event(Kind.KILL, "Friend", "Opponent", null, null, ItemStack.EMPTY, false, time),
                new Event(Kind.KILL, "You", "Target", null, null, ItemStack.EMPTY, true, time)) : entries();
        int slot = 0;
        for (Event event : source) {
            if (slot == feed.rows.getInt()) break;
            if ((event.kind != Kind.KILL && event.kind != Kind.DEATH) || time - event.time >= lifetime) continue;
            float a = Math.min(1f, (lifetime - (time - event.time)) / 700f);
            int y = 4 + slot++ * stride();
            switch (killFeed.theme()) {
                case "CounterStrike" -> counterStrike(graphics, client, event, y, a, preview);
                case "Fortnite" -> fortnite(graphics, client.font, event, y, a);
                default -> themedFeed(graphics, client, event, y, a);
            }
        }
    }

    private void counterStrike(GuiGraphicsExtractor graphics, Minecraft client, Event event, int y, float a, boolean preview) {
        var font = client.font;
        int w = killFeed.baseWidth() - 4, advance = event.weapon.isEmpty() || !feed.weapons.isEnabled() ? 12 : 29;
        var killer = Glass.fit(font, event.actor, (w - advance - 16) / 2);
        var victim = Glass.fit(font, event.victim, w - advance - 16 - font.width(killer));
        int left = w - (font.width(killer) + font.width(victim) + advance + 13);
        UUID local = client.player == null ? null : client.player.getUUID();
        boolean own = preview ? event.actor.equals("You") : local != null && (local.equals(event.actorId) || local.equals(event.victimId));
        graphics.fill(left, y, w, y + 18, HudPrimitives.alpha(own ? 0xffe33239 : 0xae080a0c, a));
        graphics.fill(left + 1, y + 1, w - 1, y + 17, HudPrimitives.alpha(0xef121419, a));
        int x = left + 6;
        graphics.text(font, killer, x, y + 5, HudPrimitives.alpha(0xffe5c479, a), false);
        x += font.width(killer) + 2;
        if (advance > 12) { if (a > .3f) graphics.item(event.weapon, x, y + 1); x += 17; }
        String mark = event.confirmed ? "→" : "?";
        graphics.text(font, mark, x + (10 - font.width(mark)) / 2, y + 5, HudPrimitives.alpha(Glass.TEXT, a), false);
        graphics.text(font, victim, x + 12, y + 5, HudPrimitives.alpha(0xff98bdde, a), false);
    }

    private void fortnite(GuiGraphicsExtractor graphics, Font font, Event event, int y, float a) {
        String verb = event.actor.isEmpty() ? " was eliminated" : event.confirmed ? " eliminated " : " may have eliminated ";
        int budget = Math.max(12, killFeed.baseWidth() - font.width(verb) - 6);
        var killer = Glass.fit(font, event.actor, budget / 2);
        var victim = Glass.fit(font, event.victim, budget - font.width(killer));
        int x = 2;
        if (!event.actor.isEmpty()) {
            graphics.text(font, killer, x, y + 2, HudPrimitives.alpha(0xfff1d878, a), true);
            x += font.width(killer);
            graphics.text(font, verb, x, y + 2, HudPrimitives.alpha(Glass.TEXT, a), true);
            x += font.width(verb);
        }
        graphics.text(font, victim, x, y + 2, HudPrimitives.alpha(0xffff7379, a), true);
        if (event.actor.isEmpty()) graphics.text(font, verb, x + font.width(victim), y + 2, HudPrimitives.alpha(Glass.TEXT, a), true);
    }

    private void themedFeed(GuiGraphicsExtractor graphics, Minecraft client, Event event, int y, float a) {
        int w = killFeed.baseWidth(), x = 7;
        if (feed.avatars.isEnabled()) {
            var info = client.player == null || event.actorId == null ? null : client.player.connection.getPlayerInfo(event.actorId);
            if (a > .3f) {
                if (info != null) PlayerFaceExtractor.extractRenderState(graphics, info.getSkin(), x, y + 5, 14);
                else PlayerFaceExtractor.extractRenderState(graphics, ResolvableProfile.createResolved(client.getGameProfile()), x, y + 5, 14);
            }
            x += 18;
        }
        int right = w - 7;
        if (feed.weapons.isEnabled() && !event.weapon.isEmpty()) {
            right -= 20;
            if (a > .3f) graphics.item(event.weapon, right + 4, y + 4);
        }
        String label = event.confirmed ? event.description() : "~ " + event.actor + " → " + event.victim;
        graphics.text(client.font, client.font.plainSubstrByWidth(label, Math.max(10, right - x)), x, y + 8,
                HudPrimitives.alpha(feed.text.getArgb(), a), feed.shadow.isEnabled());
        if (!event.confirmed) graphics.fill(4, y + 22, w - 4, y + 23, 0x285e6a79);
    }

    private void drawTimeline(GuiGraphicsExtractor graphics, Minecraft client, boolean preview) {
        if (timeline.baseHeight() <= 8) return;
        long time = now();
        List<Event> source = preview ? List.of(
                new Event(Kind.KILL, "You", "Opponent", null, null, ItemStack.EMPTY, true, time),
                new Event(Kind.BOOKMARK, "Bookmark", "", null, null, ItemStack.EMPTY, true, time),
                new Event(Kind.PROFILE, "Profile: Default", "", null, null, ItemStack.EMPTY, true, time)) : entries();
        int count = Math.min(source.size(), history.rows.getInt()), w = timeline.baseWidth();
        HudOverlays.panel(graphics, timeline, history, 0, 0, w, timeline.baseHeight(), 1);
        for (int i = 0; i < count; i++) {
            Event event = source.get(i);
            float a = Math.clamp((history.lifetime.getFloat() * 1000 - (time - event.time)) / 700, 0, 1);
            if (a <= 0) break;
            String name = event.kind.name().toLowerCase(Locale.ROOT);
            name = Character.toUpperCase(name.charAt(0)) + name.substring(1);
            String label = event.description();
            if (!label.startsWith(name)) label = name + ": " + label;
            graphics.text(client.font, client.font.plainSubstrByWidth(label, w - 14), 7, 12 + i * 24,
                    HudPrimitives.alpha(history.text.getArgb(), a), history.shadow.isEnabled());
        }
    }
    void measureSession(Minecraft client) {
        String walked = walked(client);
        session.setSize(Math.max(154, walkedX(client.font) + client.font.width(dev.vibe.language.LanguageManager.translate("Walked")) + client.font.width(walked) + 14), 56);
    }

    private String walked(Minecraft client) {
        return Long.toString(client.player == null ? 0 : walkedByAccount.getOrDefault(client.player.getUUID(), 0d).longValue());
    }

    // Translated labels can be wider than the English columns.
    private static int killsX(Font font) {
        return Math.max(51, 14 + font.width(dev.vibe.language.LanguageManager.translate("Kills")));
    }

    private int walkedX(Font font) {
        return Math.max(79, killsX(font) + font.width(Integer.toString(confirmedKills)) + 8);
    }

    private void drawSession(GuiGraphicsExtractor graphics, Minecraft client, boolean preview) {
        if (!preview && !connected) return;
        var font = client.font;
        int w = session.baseWidth();
        String time = connected ? elapsed(now() - started) : "00:00:00";
        String walked = walked(client);
        HudPrimitives.surface(graphics, session, 0, 0, w, session.baseHeight());
        graphics.text(font, dev.vibe.language.LanguageManager.translate("Statistics"), 8, 8, dev.vibe.fabric.VibeFabric.HUD.general.text(session, Glass.TEXT), true);
        graphics.text(font, dev.vibe.language.LanguageManager.translate("Session"), 8, 24, Metro.soft(session, 0xff9ba8b9), true);
        graphics.text(font, time, w - 8 - font.width(time), 24, 0xffe7eff9, true);
        graphics.text(font, dev.vibe.language.LanguageManager.translate("Kills"), 8, 40, Metro.soft(session, 0xff9ba8b9), true);
        graphics.text(font, Integer.toString(confirmedKills), killsX(font), 40, Metro.accent(session, 0xff79d8ff), true);
        graphics.text(font, dev.vibe.language.LanguageManager.translate("Walked"), walkedX(font), 40, Metro.soft(session, 0xff9ba8b9), true);
        graphics.text(font, walked, w - 8 - font.width(walked), 40, Metro.accent(session, 0xff79d8ff), true);
    }

    private void drawStalker(GuiGraphicsExtractor graphics, Minecraft client, boolean preview) {
        if (preview && nearby.isEmpty()) { stalkerRow(graphics, client, null, "Player", 12, 0, false); return; }
        int index = 0;
        for (Player p : nearby) {
            if (p.isRemoved() || client.player == null || p.level() != client.level) continue;
            String username = p.getGameProfile().name();
            var friend = VibeFabric.FRIENDS.find(username);
            boolean target = VibeFabric.TARGETS.isPriority(username);
            if (!target && friend == null) continue;
            String name = friend == null ? VibeFabric.MODULES.nameProtect.displayName(client, username) : friend.alias();
            stalkerRow(graphics, client, p, name, Math.round(p.distanceTo(client.player)), 50 * index++, target);
        }
    }

    private void stalkerRow(GuiGraphicsExtractor g, Minecraft client, Player player, String name, int meters, int y, boolean target) {
        int w = stalker.baseWidth(), accent = target ? 0xffff5b6e : 0xff5be8a6;
        float hp = player == null ? 20 : VibeFabric.MODULES.targets.health(player);
        float ratio = player == null ? 1 : Math.clamp(hp / Math.max(1f, player.getMaxHealth()), 0f, 1f);
        if (stalker.theme().equals("LiquidGlass") || stalker.theme().equals("Lavalamp") || Metro.on(stalker))
            HudPrimitives.surface(g, stalker, 0, y, w, 48);
        else g.fill(0, y, w, y + 48, 0xbc141b27);
        if (!Metro.on(stalker)) g.outline(0, y, w, 48, accent);
        else g.fill(0, y, 2, y + 48, accent);
        var profile = player == null ? client.getGameProfile() : player.getGameProfile();
        PlayerFaceExtractor.extractRenderState(g, ResolvableProfile.createResolved(profile), 4, y + 8, 32);
        g.text(client.font, client.font.plainSubstrByWidth(name, w - 70) + (target ? " [T]" : " [F]"), 41, y + 5, accent, true);
        g.text(client.font, String.format(Locale.ROOT, "%.1f HP", hp), 41, y + 17, Glass.TEXT, true);
        g.fill(41, y + 30, 109, y + 34, 0xaa18283d);
        if (ratio > 0) g.fill(41, y + 30, 41 + Math.round(68 * ratio), y + 34, ClickThemeDesign.mix(0xffff5b6e, 0xff5be8a6, ratio));
        g.text(client.font, meters + "m", 41, y + 36, 0xffb8c9df, true);
        if (player == null) return;
        int itemX = 112;
        for (var slot : List.of(net.minecraft.world.entity.EquipmentSlot.MAINHAND, net.minecraft.world.entity.EquipmentSlot.HEAD,
                net.minecraft.world.entity.EquipmentSlot.CHEST, net.minecraft.world.entity.EquipmentSlot.LEGS,
                net.minecraft.world.entity.EquipmentSlot.FEET)) {
            var stack = player.getItemBySlot(slot);
            if (!stack.isEmpty()) {
                g.item(stack, itemX, y + 16);
                g.itemDecorations(client.font, stack, itemX, y + 16);
                itemX += 18;
            }
        }
    }

    private static String elapsed(long ms) {
        long sec = Math.max(0, ms / 1000);
        return String.format(Locale.ROOT, "%02d:%02d:%02d", sec / 3600, sec / 60 % 60, sec % 60);
    }
    private static String plain(Object arg) { return arg instanceof Component text ? text.getString() : String.valueOf(arg); }
    private static long now() { return System.nanoTime() / 1_000_000; }
}
