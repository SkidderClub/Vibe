package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.voice.VoiceChat;
import dev.vibe.fabric.voice.VoiceChat.Icon;
import dev.vibe.fabric.voice.VoiceChat.Person;
import dev.vibe.hud.OverlaySettings;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;

/** Your microphone and whoever is speaking in Simple Voice Chat, one row each. Hidden while nobody talks. */
public final class HudVoice {
    private static final int PADDING = 6, ROW = 14, FACE = 10;
    private record Row(Person person, String name) { }

    final HudLayout.Element element = new HudLayout.Element("Voice Chat", 9, -1, 92, 24, true);
    final OverlaySettings.VoiceChat style = new OverlaySettings.VoiceChat(setting -> setting);
    final List<Option> options = style.all.stream().map(Option::legacy).toList();
    private List<Row> rows = List.of();

    /** Simple Voice Chat draws its own icons when this element is off. */
    public static boolean replacesIcons() { return VoiceChat.available() && VibeFabric.HUD.voice.element.enabled(); }

    void measure(Minecraft client, boolean preview) {
        if (!preview && !element.enabled()) return;
        var people = preview ? sample(client) : VoiceChat.people(style.self.isEnabled(), style.group.isEnabled());
        rows = people.stream().limit(style.rows.getInt()).map(person -> new Row(person,
                VibeFabric.MODULES.nameProtect.protect(client, Component.literal(person.name())).getString())).toList();
        int text = 0;
        for (Row row : rows) text = Math.max(text, client.font.width(row.name));
        element.setSize(Math.max(70, 2 * PADDING + text + (style.heads.isEnabled() ? FACE + 4 : 0) + 8 + FACE),
                rows.isEmpty() ? 0 : 2 * PADDING - (ROW - FACE) + rows.size() * ROW);
    }

    private List<Person> sample(Minecraft client) {
        var other = new Person(new UUID(0, 1), "Alex", Icon.TALKING, false);
        return style.self.isEnabled() ? List.of(new Person(client.getUser().getProfileId(), client.getUser().getName(), Icon.TALKING, true), other)
                : List.of(other);
    }

    void draw(GuiGraphicsExtractor graphics, Minecraft client) {
        if (rows.isEmpty()) return;
        int width = element.baseWidth();
        HudOverlays.panel(graphics, element, style, 0, 0, width, element.baseHeight(), 1);
        int y = PADDING;
        for (Row row : rows) {
            var person = row.person;
            boolean idle = person.icon() == Icon.NONE || person.icon() == Icon.DISABLED && !person.self();
            int x = PADDING;
            if (style.heads.isEnabled()) {
                var info = client.getConnection() == null ? null : client.getConnection().getPlayerInfo(person.id());
                PlayerFaceExtractor.extractRenderState(graphics, info == null ? DefaultPlayerSkin.get(person.id()) : info.getSkin(), x, y, FACE,
                        idle ? 0x99ffffff : 0xffffffff);
                x += FACE + 4;
            }
            graphics.text(client.font, row.name, x, y + 1, HudPrimitives.alpha(style.text.getArgb(), idle ? .6f : 1), style.shadow.isEnabled());
            icon(graphics, person.icon(), person.self(), width - PADDING - FACE, y, FACE, Metro.accent(element, tint(person.icon())));
            y += ROW;
        }
    }

    private int tint(Icon icon) {
        return switch (icon) {
            case MUTED, DISABLED, DISCONNECTED -> style.silent.getArgb();
            default -> style.accent.getArgb();
        };
    }

    private static void icon(GuiGraphicsExtractor graphics, Icon icon, boolean microphone, int x, int y, int size, int tint) {
        String name = switch (icon) {
            case NONE -> null;
            case TALKING -> microphone ? "mic" : "speaker";
            case WHISPERING -> microphone ? "mic_low" : "speaker_low";
            case MUTED -> "mic_off";
            case DISABLED -> "speaker_off";
            case DISCONNECTED -> "disconnected";
            case GROUP -> "group";
        };
        if (name != null) SvgIconTextures.draw(graphics, "voice", name, x, y, size, tint);
    }

    /** Next to a name the ESP draws. Simple Voice Chat only knows the vanilla name tag, which is hidden then. */
    void nameTag(GuiGraphicsExtractor graphics, UUID player, dev.vibe.ui.render.esp.EspLayout.Rect name, float opacity) {
        if (!style.nameTags.isEnabled()) return;
        var icon = VoiceChat.nameTag(player);
        if (icon == Icon.NONE) return;
        float size = name.h * 1.4f;
        graphics.pose().pushMatrix().translate(name.right() + name.h * .4f, name.y + (name.h - size) / 2).scale(size / 16);
        try { icon(graphics, icon, false, 0, 0, 16, HudPrimitives.alpha(tint(icon), opacity)); }
        finally { graphics.pose().popMatrix(); }
    }
}
