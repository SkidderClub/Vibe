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
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.StringDecomposer;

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
    private Set<String> onlineNames = Set.of();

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
        boolean levelChanged = world != client.level;
        if (levelChanged) reset(client.level);
        if (client.level == null) return;
        var options = new ArrayList<>(List.of(module.enabled().value(), ownAlias(), client.getUser().getName()));
        if (client.player != null) options.add(client.player.getGameProfile().name());
        for (Option option : module.options()) options.add(option.value());
        long roster = VibeFabric.FRIENDS.revision();
        Set<String> names = new HashSet<>();
        var connection = client.getConnection();
        if (hideOthers.on() && connection != null)
            for (var player : connection.getOnlinePlayers()) names.add(player.getProfile().name().toLowerCase(Locale.ROOT));
        if (!levelChanged && options.equals(lastOptions) && roster == rosterRevision && names.equals(onlineNames)) return;
        onlineNames = names;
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

    /** Text as it may appear on screen. */
    public static Component shown(Component text) {
        return text == null || VibeFabric.MODULES == null ? text : VibeFabric.MODULES.nameProtect.protect(Minecraft.getInstance(), text);
    }

    public static List<Component> shown(List<Component> lines) {
        if (VibeFabric.MODULES == null || !VibeFabric.MODULES.nameProtect.module.active()) return lines;
        var result = new ArrayList<Component>(lines.size());
        for (var line : lines) result.add(shown(line));
        return result;
    }

    public Component protect(Minecraft client, Component content) { return protect(client, content, false); }

    public Component protect(Minecraft client, Component content, boolean chat) {
        return protect(client, content, chat, chat);
    }

    private Component protect(Minecraft client, Component content, boolean chat, boolean tooltips) {
        if (!module.active() || content == null) return content;
        StringBuilder plainText = new StringBuilder();
        var parts = new ArrayList<Part>();
        boolean[] tooltipChanged = {false};
        content.visitWithoutResult((sourceStyle, part) -> {
            Style display = tooltips ? protectTooltip(client, sourceStyle) : sourceStyle;
            tooltipChanged[0] |= display != sourceStyle;
            if (part.indexOf('§') < 0) {
                parts.add(new Part(plainText.length(), plainText.length() + part.length(), display));
                plainText.append(part);
            } else {
                StringDecomposer.iterateFormatted(part, display, (index, ink, glyph) -> {
                    int start = plainText.length();
                    plainText.appendCodePoint(glyph);
                    parts.add(new Part(start, plainText.length(), ink));
                    return true;
                });
            }
            return Optional.empty();
        }, Style.EMPTY);
        String plain = plainText.toString();
        var matcher = USERNAME.matcher(plain);
        var replacements = new ArrayList<Replacement>();
        while (matcher.find()) {
            String username = matcher.group();
            if (username.length() > 16) continue;
            if (parts.stream().anyMatch(part -> part.start < matcher.end() && part.end > matcher.start()
                    && dev.vibe.fabric.screen.VibeChat.prefixGlyph(part.style))) continue;
            String alias = alias(client, username, false);
            if (alias != null) replacements.add(new Replacement(matcher.start(), matcher.end(), alias,
                    isSelf(client, username)));
        }
        if (replacements.isEmpty() && !tooltipChanged[0]) return content;

        MutableComponent result = Component.empty();
        long now = System.currentTimeMillis();
        int index = 0;
        for (Part part : parts) {
            int position = part.start, end = part.end;
            if (position == end) continue;
            while (index < replacements.size()) {
                Replacement replacement = replacements.get(index);
                if (replacement.start >= end) break;
                if (replacement.start >= position) {
                    if (replacement.start > position)
                        append(result, plain.substring(position, replacement.start), part.style);
                    drawReplacement(result, replacement, part.style, now, chat);
                }
                position = Math.max(position, replacement.end);
                if (replacement.end > end) break;
                index++;
            }
            if (position < end) append(result, plain.substring(position, end), part.style);
        }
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
            if (chat && replacement.self && overrideColor.on()) tint = dev.vibe.fabric.screen.VibeChat.aliasGlyph(tint, 0);
            append(out, replacement.alias, tint);
        }
    }

    private Style protectTooltip(Minecraft client, Style style) {
        if (style.getHoverEvent() instanceof HoverEvent.ShowText text) {
            Component protectedText = protect(client, text.value(), false, false);
            if (protectedText != text.value()) return style.withHoverEvent(new HoverEvent.ShowText(protectedText));
        } else if (style.getHoverEvent() instanceof HoverEvent.ShowEntity event) {
            var entity = event.entity();
            if (entity.name.isPresent()) {
                Component name = entity.name.get();
                Component protectedName = protect(client, name, false, false);
                if (protectedName != name)
                    return style.withHoverEvent(new HoverEvent.ShowEntity(new HoverEvent.EntityTooltipInfo(entity.type, entity.uuid, protectedName)));
            }
        }
        return style;
    }

    private static void append(MutableComponent out, String text, Style style) {
        out.append(Component.literal(text).setStyle(style));
    }

    private String alias(Minecraft client, String username, boolean knownPlayer) {
        if (isSelf(client, username)) {
            String alias = ownAlias();
            return alias.isEmpty() || alias.equals(username) && !overrideColor.on() ? null : alias;
        }
        var friend = VibeFabric.FRIENDS.find(username);
        if (friend != null) return friend.alias().equalsIgnoreCase(username) ? null : friend.alias();
        if (!hideOthers.on()) return null;
        String key = username.toLowerCase(Locale.ROOT);
        if (!knownPlayer && !onlineNames.contains(key) && !hiddenNames.containsKey(key)) {
            var connection = client.getConnection();
            if (connection == null || connection.getPlayerInfo(username) == null) return null;
        }
        return hiddenNames.computeIfAbsent(key, ignored -> {
            String name;
            do { name = RandomUsername.generate(); } while (!usedAliases.add(name));
            return name;
        });
    }

    private static boolean isSelf(Minecraft client, String name) {
        return name.equalsIgnoreCase(client.getUser().getName())
                || client.player != null && name.equalsIgnoreCase(client.player.getGameProfile().name());
    }

    private record Part(int start, int end, Style style) { }
    private record Replacement(int start, int end, String alias, boolean self) { }
}
