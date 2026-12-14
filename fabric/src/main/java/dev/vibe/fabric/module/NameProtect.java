package dev.vibe.fabric.module;

import dev.vibe.account.RandomUsername;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.hud.HudTextStyle;
import dev.vibe.setting.StringSetting;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

/** Legacy display aliases. The signed chat message and outbound input keep their original content. */
public final class NameProtect {
    private static final Pattern USERNAME = Pattern.compile("[A-Za-z0-9_]+");
    private final Option protectedName = Option.legacy(new StringSetting("Protected Name", "", 16, () -> true));
    public final Option overrideColor = Option.toggle("Override Color", false);
    public final HudTextStyle style = new HudTextStyle(setting -> setting, "Name", 0xff2de2c2, overrideColor::on);
    private final Option hideOthers = Option.toggle("Hide Others", false);
    private final Map<String, String> hiddenNames = new HashMap<>();
    private final Set<String> usedAliases = new HashSet<>();
    public final Modules.Module module;
    private ClientLevel world;
    private List<String> lastOptions = List.of();
    private long rosterRevision = -1;

    public NameProtect() {
        var options = new ArrayList<>(List.of(protectedName, overrideColor));
        style.all.stream().map(Option::legacy).forEach(options::add);
        options.add(hideOthers);
        module = Modules.toggle("NameProtect", "Client", "Show your Vibe gamertag instead of the account name",
                true, options.toArray(Option[]::new));
    }

    private void reset(ClientLevel level) {
        world = level;
        hiddenNames.clear();
        usedAliases.clear();
    }

    public void tick(Minecraft client) {
        if (world != client.level) reset(client.level);
        if (client.level == null) return;
        var options = new ArrayList<>(List.of(module.enabled().value(), ownAlias(), client.getUser().getName()));
        for (Option option : module.options()) options.add(option.value());
        long roster = VibeFabric.FRIENDS.revision();
        if (options.equals(lastOptions) && roster == rosterRevision) return;
        lastOptions = options;
        rosterRevision = roster;
        client.gui.hud.getChat().rescaleChat();
    }

    public String ownAlias() {
        String custom = protectedName.value().strip();
        return custom.isEmpty() ? VibeFabric.IDENTITY.getGamertag() : custom;
    }

    public String displayName(Minecraft client, String username) {
        if (!module.active() || username.isEmpty()) return username;
        String alias = alias(client, username, true);
        return alias == null ? username : alias;
    }

    public Component protect(Minecraft client, Component content) { return protect(client, content, false); }

    public Component protect(Minecraft client, Component content, boolean chat) {
        if (!module.active() || content == null) return content;
        String plain = content.getString();
        var matcher = USERNAME.matcher(plain);
        var replacements = new ArrayList<Replacement>();
        while (matcher.find()) {
            String username = matcher.group();
            if (username.length() > 16) continue;
            String alias = alias(client, username, false);
            if (alias != null) replacements.add(new Replacement(matcher.start(), matcher.end(), alias,
                    username.equalsIgnoreCase(client.getUser().getName())));
        }
        if (replacements.isEmpty()) return content;

        MutableComponent result = Component.empty();
        long now = System.currentTimeMillis();
        int[] cursor = {0, 0};
        content.visitWithoutResult((sourceStyle, part) -> {
            int start = cursor[0], end = start + part.length();
            cursor[0] = end;
            int index = cursor[1], position = start;
            while (index < replacements.size()) {
                Replacement replacement = replacements.get(index);
                if (replacement.start >= end) break;
                if (replacement.start >= position) {
                    if (replacement.start > position)
                        append(result, plain.substring(position, replacement.start), sourceStyle);
                    drawReplacement(result, replacement, sourceStyle, now, chat);
                }
                position = Math.max(position, replacement.end);
                if (replacement.end > end) break;
                index++;
            }
            if (position < end) append(result, plain.substring(position, end), sourceStyle);
            cursor[1] = index;
            return Optional.empty();
        }, Style.EMPTY);
        return result;
    }

    private void drawReplacement(MutableComponent out, Replacement replacement, Style original, long now, boolean chat) {
        if (replacement.self && overrideColor.on() && !style.mode.is("Static")) {
            int index = 0;
            for (int glyph : replacement.alias.codePoints().toArray()) {
                Style ink = original.withColor(style.colorAt(now, index) & 0xffffff);
                if (chat) ink = dev.vibe.fabric.screen.VibeChat.aliasGlyph(ink, index);
                append(out, Character.toString(glyph), ink);
                index++;
            }
        } else {
            Style tint = overrideColor.on() ? original.withColor(style.color.getArgb() & 0xffffff) : original;
            append(out, replacement.alias, tint);
        }
    }

    private static void append(MutableComponent out, String text, Style style) {
        out.append(Component.literal(text).setStyle(style));
    }

    private String alias(Minecraft client, String username, boolean knownPlayer) {
        var friend = VibeFabric.FRIENDS.find(username);
        if (friend != null) return friend.alias().equalsIgnoreCase(username) ? null : friend.alias();
        if (username.equalsIgnoreCase(client.getUser().getName())) {
            String alias = ownAlias();
            return alias.isEmpty() || alias.equals(username) && !overrideColor.on() ? null : alias;
        }
        if (!hideOthers.on()) return null;
        var connection = client.getConnection();
        if (!knownPlayer && (connection == null || connection.getPlayerInfo(username) == null)) return null;
        return hiddenNames.computeIfAbsent(username.toLowerCase(Locale.ROOT), ignored -> {
            String name;
            do { name = RandomUsername.generate(); } while (!usedAliases.add(name));
            return name;
        });
    }

    private record Replacement(int start, int end, String alias, boolean self) { }
}
