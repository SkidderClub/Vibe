package dev.vibe.fabric.command;

import dev.vibe.config.OnlineConfigService.DatedEntry;
import dev.vibe.fabric.screen.VibeChat;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;

/** Builds client-side load actions on a single chat entry per configuration. */
public final class OnlineConfigChat {
    // The local action identifier is generated once per client and never sent to servers.
    private static final Identifier ACTION = Identifier.fromNamespaceAndPath("vibe", "online_config/" + UUID.randomUUID());

    enum Mode {
        ALL("Load", "Load", "L", true, true),
        NO_VISUALS("Load no visuals", "No visuals", "NV", true, false),
        NO_KEYBINDS("Load no Keybinds", "No keys", "NK", false, true),
        SETTINGS("Load only settings", "Settings", "S", false, false);

        final String label, compact, abbreviated;
        final boolean keybinds, visuals;
        Mode(String label, String compact, String abbreviated, boolean keybinds, boolean visuals) {
            this.label = label;
            this.compact = compact;
            this.abbreviated = abbreviated;
            this.keybinds = keybinds;
            this.visuals = visuals;
        }
    }

    private OnlineConfigChat() {}

    static Component row(Font font, int width, DatedEntry entry) {
        String display = entry.name().replaceAll("\\p{Cntrl}", " ");
        MutableComponent full = begin(entry, display).append(actions(entry.name(), 0));
        if (font.width(full) <= width) return full;
        MutableComponent compact = begin(entry, display).append(actions(entry.name(), 1));
        if (font.width(compact) <= width) return compact;
        MutableComponent abbreviated = begin(entry, display).append(actions(entry.name(), 2));
        if (font.width(abbreviated) <= width) return abbreviated;

        // Keep the date and all four buttons visible if the config has a long file name.
        MutableComponent buttons = actions(entry.name(), 2);
        int available = width - font.width(begin(entry, "").append(buttons)) - font.width("...");
        String shortened = font.plainSubstrByWidth(display, Math.max(0, available)) + "...";
        return begin(entry, shortened).append(buttons);
    }

    private static MutableComponent begin(DatedEntry entry, String display) {
        String date = entry.uploadedAt() == null ? "Unknown date" : entry.uploadedAt().toString();
        return VibeChat.prefix()
                .append(Component.literal(display).withStyle(style -> style.withColor(ChatFormatting.AQUA)
                        .withHoverEvent(new HoverEvent.ShowText(Component.literal(entry.name())))))
                .append(Component.literal(" " + date + " ").withStyle(style -> style.withColor(ChatFormatting.GRAY)
                        .withHoverEvent(new HoverEvent.ShowText(Component.literal("Latest upload date (UTC)")))));
    }

    private static MutableComponent actions(String name, int compactness) {
        MutableComponent actions = Component.empty();
        for (Mode mode : Mode.values()) {
            if (!actions.getSiblings().isEmpty()) actions.append(" ");
            String label = switch (compactness) {
                case 1 -> mode.compact;
                case 2 -> mode.abbreviated;
                default -> mode.label;
            };
            CompoundTag payload = new CompoundTag();
            payload.putString("config", name);
            payload.putString("mode", mode.name());
            // Compact labels still read as complete actions, and underlining makes
            // them distinct from the name/date even without the surrounding brackets.
            String button = compactness == 1 ? label : "[" + label + "]";
            actions.append(Component.literal(button).setStyle(Style.EMPTY
                    .withColor(mode == Mode.ALL ? ChatFormatting.GREEN : ChatFormatting.AQUA)
                    .withUnderlined(true)
                    .withClickEvent(new ClickEvent.Custom(ACTION, Optional.of(payload)))
                    .withHoverEvent(new HoverEvent.ShowText(Component.literal(mode.label)))));
        }
        return actions;
    }

    public static boolean click(Minecraft client, Style style) {
        if (!(style.getClickEvent() instanceof ClickEvent.Custom event) || !ACTION.equals(event.id())) return false;
        if (event.payload().orElse(null) instanceof CompoundTag payload) {
            String name = payload.getStringOr("config", "");
            String action = payload.getStringOr("mode", "");
            for (Mode mode : Mode.values()) {
                if (mode.name().equals(action) && !name.isBlank()) {
                    FabricCommands.loadOnline(client, name, mode.keybinds, mode.visuals);
                    break;
                }
            }
        }
        return true;
    }
}
