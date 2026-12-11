package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;

import dev.vibe.fabric.module.Modules.Option;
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
            "CounterStrike", "CounterStrike", "Fortnite", "Skeet", "Vibe", "LiquidGlass", "Lavalamp");
    final HudLayout.Element timeline = new HudLayout.Element("Session Timeline", 8, 132, 155, 70, false);
    final HudLayout.Element session = new HudLayout.Element("Session Info", 8, 71, 124, 54, false);
    final HudLayout.Element stalker = new HudLayout.Element("Stalker", -2, 98, 132, 78, false);

    private final Option rows = Option.number("Rows", 4, 1, 8, 1);
    private final Option seconds = Option.number("Lifetime seconds", 7, 2, 30, 1);
    private final Option faces = Option.toggle("Player faces", true);
    private final Option weapon = Option.toggle("Weapon icon", true);
    private final Option uncertain = Option.toggle("Uncertain kills", true);
    private final Option timelineRows = Option.number("Rows", 5, 1, 10, 1);
    private final Option stalkerRows = Option.number("Nearby players", 3, 1, 8, 1);
    private final Option stalkerRange = Option.number("Range", 40, 8, 96, 4);
    private final Deque<Event> events = new ArrayDeque<>();
    private boolean connected, wasDead;
    private long started;
    private int deaths, confirmedKills;
    private List<Player> nearby = List.of();
    private int sampleTicks;

    List<Option> options(HudLayout.Element element) {
        if (element == killFeed) return List.of(rows, seconds, faces, weapon, uncertain);
        if (element == timeline) return List.of(timelineRows);
        if (element == stalker) return List.of(stalkerRows, stalkerRange);
        return List.of();
    }

    void updateBounds() {
        killFeed.setSize(174, stride() * rows.number());
        timeline.setSize(155, 8 + timelineRows.number() * 12);
        stalker.setSize(132, stalkerRows.number() * 27);
    }

    private int stride() { return killFeed.theme().equals("Fortnite") ? 13 : 20; }

    void tick(Minecraft client) {
        boolean inGame = client.player != null && client.level != null;
        if (inGame != connected) {
            connected = inGame;
            String address = inGame ? client.isLocalServer() ? "Singleplayer" : "Multiplayer" : "Left world";
            add(new Event(inGame ? Kind.JOIN : Kind.LEAVE, address, "", null, null, ItemStack.EMPTY, true, now()));
            if (inGame) {
                started = now();
                deaths = confirmedKills = 0;
            } else nearby = List.of();
            wasDead = false;
        }
        if (!inGame) return;
        boolean dead = client.player.isDeadOrDying();
        if (dead && !wasDead) {
            deaths++;
            add(new Event(Kind.DEATH, "", client.player.getGameProfile().name(), null, client.player.getUUID(), ItemStack.EMPTY, true, now()));
        }
        wasDead = dead;
        if (stalker.enabled() && sampleTicks++ % 5 == 0) {
            double maximum = stalkerRange.number();
            nearby = client.level.players().stream().filter(p -> p != client.player && p.isAlive() && !p.isSpectator()
                    && p.distanceToSqr(client.player) <= maximum * maximum)
                    .sorted(java.util.Comparator.comparingDouble(p -> p.distanceToSqr(client.player)))
                    .limit(stalkerRows.number()).map(Player.class::cast).toList();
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
        long time = now(), lifetime = 1000L * seconds.number();
        List<Event> source = preview ? List.of(
                new Event(Kind.KILL, "You", "Opponent", null, null, client.level == null ? ItemStack.EMPTY : new ItemStack(Items.DIAMOND_SWORD), true, time),
                new Event(Kind.KILL, "Explorer", "Rival", null, null, ItemStack.EMPTY, true, time - 1500),
                new Event(Kind.KILL, "You", "Scout", null, null, ItemStack.EMPTY, false, time - 3200)) : entries();
        int slot = 0;
        for (Event event : source) {
            if (slot == rows.number()) break;
            if (event.kind != Kind.KILL || !event.confirmed && !uncertain.on() || time - event.time >= lifetime) continue;
            float a = Math.min(1f, (lifetime - (time - event.time)) / 500f);
            int y = slot++ * stride();
            switch (killFeed.theme()) {
                case "CounterStrike" -> counterStrike(graphics, client, event, y, a, preview);
                case "Fortnite" -> fortnite(graphics, client.font, event, y, a);
                default -> themedFeed(graphics, client, event, y, a);
            }
        }
    }

    private void counterStrike(GuiGraphicsExtractor graphics, Minecraft client, Event event, int y, float a, boolean preview) {
        var font = client.font;
        int w = killFeed.baseWidth(), advance = event.weapon.isEmpty() || !weapon.on() ? 12 : 29;
        var killer = Glass.fit(font, event.actor, (w - advance - 16) / 2);
        var victim = Glass.fit(font, event.victim, w - advance - 16 - font.width(killer));
        int left = w - (font.width(killer) + font.width(victim) + advance + 15);
        UUID local = client.player == null ? null : client.player.getUUID();
        boolean own = preview ? event.actor.equals("You") : local != null && (local.equals(event.actorId) || local.equals(event.victimId));
        graphics.fill(left, y, w, y + 18, HudPrimitives.alpha(own ? 0xffe33239 : 0xae080a0c, a));
        graphics.fill(left + 1, y + 1, w - 1, y + 17, HudPrimitives.alpha(0xef121419, a));
        int x = left + 6;
        graphics.text(font, killer, x, y + 5, HudPrimitives.alpha(0xffe5c479, a), false);
        x += font.width(killer) + 2;
        if (advance > 12) { if (a > .3f) graphics.item(event.weapon, x, y + 1); x += 17; }
        graphics.text(font, event.confirmed ? "→" : "?", x, y + 5, HudPrimitives.alpha(Glass.TEXT, a), false);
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
        int w = killFeed.baseWidth(), x = 6;
        if (a >= .9f) HudPrimitives.surface(graphics, killFeed, 0, y, w, 18);
        else Glass.round(graphics, 0, y, w, 18, 4, HudPrimitives.alpha(0xb51b2431, a));
        if (faces.on() && client.player != null && event.actorId != null && a > .3f) {
            var info = client.player.connection.getPlayerInfo(event.actorId);
            if (info != null) {
                PlayerFaceExtractor.extractRenderState(graphics, info.getSkin(), x, y + 3, 12);
                x += 16;
            }
        }
        int right = w - 5;
        if (weapon.on() && !event.weapon.isEmpty()) {
            right -= 16;
            if (a > .3f) graphics.item(event.weapon, right, y + 1);
        }
        HudTypography.fit(graphics, event.description(), x, y + 5, right - x, HudPrimitives.alpha(Glass.TEXT, a));
    }

    private void drawTimeline(GuiGraphicsExtractor graphics, Minecraft client, boolean preview) {
        if (!preview && events.isEmpty()) return;
        long time = now();
        List<Event> source = preview ? List.of(
                new Event(Kind.BOOKMARK, "Bookmark", "", null, null, ItemStack.EMPTY, true, time - 73000),
                new Event(Kind.KILL, "You", "Scout", null, null, ItemStack.EMPTY, true, time - 136000),
                new Event(Kind.JOIN, "Joined multiplayer", "", null, null, ItemStack.EMPTY, true, time - 624000)) : entries();
        int count = Math.min(source.size(), timelineRows.number()), w = timeline.baseWidth();
        HudPrimitives.surface(graphics, timeline, 0, 0, w, count * 12 + 8);
        for (int i = 0; i < count; i++) {
            Event event = source.get(i);
            String age = elapsed(time - event.time);
            int y = 5 + i * 12, right = w - HudTypography.width(age) - 5;
            int color = event.kind == Kind.KILL ? 0xff89ddb6 : event.kind == Kind.DEATH ? 0xffebadb3 : 0xff8ad9f8;
            graphics.fill(6, y + 2, 9, y + 6, color);
            HudTypography.fit(graphics, event.description(), 13, y, right - 16, Glass.TEXT);
            HudTypography.draw(graphics, age, right, y, Glass.MUTED);
        }
    }

    private void drawSession(GuiGraphicsExtractor graphics, Minecraft client, boolean preview) {
        if (!preview && !connected) return;
        int w = session.baseWidth();
        HudPrimitives.surface(graphics, session, 0, 0, w, session.baseHeight());
        HudTypography.draw(graphics, "Time", 6, 8, Glass.MUTED);
        HudTypography.draw(graphics, "Kills", 6, 23, Glass.MUTED);
        HudTypography.draw(graphics, "Deaths", 6, 38, Glass.MUTED);
        right(graphics, client.font, w, 8, preview ? "14:28" : elapsed(now() - started));
        right(graphics, client.font, w, 23, Integer.toString(preview ? 6 : confirmedKills));
        right(graphics, client.font, w, 38, Integer.toString(preview ? 2 : deaths));
    }

    private void drawStalker(GuiGraphicsExtractor graphics, Minecraft client, boolean preview) {
        if (preview) { stalkerRow(graphics, client, null, "Explorer", .77f, 16, 0); return; }
        int index = 0;
        for (Player p : nearby) {
            if (!p.isAlive() || p.isRemoved()) continue;
            var friend = VibeFabric.FRIENDS.find(p.getGameProfile().name());
            String name = friend == null ? p.getName().getString() : friend.alias();
            stalkerRow(graphics, client, p, name, p.getHealth() / Math.max(1f, p.getMaxHealth()),
                    Math.round(p.distanceTo(client.player)), 27 * index++);
        }
    }

    private void stalkerRow(GuiGraphicsExtractor graphics, Minecraft client, Player player, String name, float hp, int distance, int y) {
        int w = stalker.baseWidth();
        HudPrimitives.surface(graphics, stalker, 0, y, w, 24);
        var profile = player == null ? client.getGameProfile() : player.getGameProfile();
        PlayerFaceExtractor.extractRenderState(graphics, ResolvableProfile.createResolved(profile), 4, y + 3, 18);
        String meters = distance + "m";
        HudTypography.fit(graphics, name, 27, y + 4, w - HudTypography.width(meters) - 34, Glass.TEXT);
        right(graphics, client.font, w, y + 4, meters);
        graphics.fill(27, y + 17, w - 6, y + 19, 0x695a7283);
        int end = 27 + Math.round((w - 33) * Math.clamp(hp, 0f, 1f));
        if (end > 27) graphics.fill(27, y + 17, end, y + 19, 0xff89ddb6);
    }

    private static void right(GuiGraphicsExtractor graphics, Font font, int width, int y, String text) {
        HudTypography.draw(graphics, text, width - HudTypography.width(text) - 6, y, Glass.TEXT);
    }

    private static String elapsed(long ms) {
        long sec = Math.max(0, ms / 1000);
        return String.format(Locale.ROOT, "%d:%02d", sec / 60, sec % 60);
    }

    private static String plain(Object arg) { return arg instanceof Component text ? text.getString() : String.valueOf(arg); }
    private static long now() { return System.nanoTime() / 1_000_000; }
}
