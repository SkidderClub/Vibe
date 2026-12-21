package dev.vibe.fabric.command;

import dev.vibe.config.OnlineConfigService.DatedEntry;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.screen.ChatActions;
import dev.vibe.fabric.screen.VibeChat;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.InputType;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;

public final class OnlineConfigChatSmoke {
    private OnlineConfigChatSmoke() {}

    public static void verify(ClientGameTestContext context) {
        try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
            context.runOnClient(client -> {
                var config = new Properties();
                config.setProperty("hud.custom_chat.shown", "Off");
                VibeFabric.HUD.load(config);
                client.options.chatScale().set(1.0);
                client.options.chatWidth().set(1.0);
                client.gui.hud.getChat().clearMessages(false);
                var screen = new ChatScreen("", false);
                client.gui.setScreen(screen);
                screen.handleChatInput(".onlineconfig list", true);
            });
            context.waitFor(client -> {
                int count = VibeFabric.onlineConfigs().getEntries().size();
                return count > 0 && rows(client.gui.hud.getChat()).size() == count;
            }, 600);
            var before = new ArrayList<Integer>();
            context.runOnClient(client -> {
                var chat = client.gui.hud.getChat();
                for (GuiMessage row : rows(chat)) {
                    if (!row.content().getString().matches(".*\\d{4}-\\d{2}-\\d{2}.*"))
                        throw new AssertionError("Missing real upload date: " + row.content().getString());
                    long lines = displayed(chat).stream().filter(line -> line.parent().content().getString().equals(row.content().getString())).count();
                    if (lines != 1) throw new AssertionError("Expected one line for " + row.content().getString());
                    if (clicks(row.content()).size() != 4) throw new AssertionError("Missing config load actions");
                }
                before.addAll(prefixColors(displayed(chat).getFirst()));
                int bracket = net.minecraft.network.chat.Style.EMPTY.withColor(net.minecraft.ChatFormatting.DARK_GRAY).getColor().getValue();
                if (before.size() != 6 || before.getFirst() != bracket || before.getLast() != bracket
                        || before.subList(1, 5).stream().distinct().count() != 4)
                    throw new AssertionError("Only the four Vibe letters should be rainbow colored");
            });
            context.takeScreenshot("online-config-list-rainbow-a");
            context.waitTicks(22);
            context.runOnClient(client -> {
                var after = prefixColors(displayed(client.gui.hud.getChat()).getFirst());
                if (before.equals(after) || !before.getFirst().equals(after.getFirst()) || !before.getLast().equals(after.getLast()))
                    throw new AssertionError("Rainbow animation did not advance");
            });
            context.takeScreenshot("online-config-list-rainbow-b");

            context.runOnClient(client -> {
                var chat = client.gui.hud.getChat();
                chat.clearMessages(false);
                Component fixture = OnlineConfigChat.row(client.font, ChatActions.lineWidth(client),
                        new DatedEntry("vibe-smoke-missing-config", LocalDate.of(2026, 12, 21)));
                chat.addClientSystemMessage(fixture);
            });
            context.waitTicks(3);
            context.runOnClient(client -> {
                var line = displayed(client.gui.hud.getChat()).getFirst();
                StringBuilder preceding = new StringBuilder();
                var selected = new StringBuilder();
                line.content().accept((index, style, value) -> {
                    if (style.getClickEvent() instanceof ClickEvent.Custom click
                            && click.payload().orElse(null) instanceof net.minecraft.nbt.CompoundTag tag
                            && tag.getStringOr("mode", "").equals("SETTINGS")) selected.appendCodePoint(value);
                    else if (selected.isEmpty()) preceding.appendCodePoint(value);
                    return true;
                });
                if (selected.isEmpty()) throw new AssertionError("Missing settings-only click target");
                int x = 4 + client.font.width(preceding.toString()) + client.font.width(selected.toString()) / 2;
                int y = client.getWindow().getGuiScaledHeight() - 45;
                client.setLastInputType(InputType.MOUSE);
                client.gui.screen().mouseClicked(new MouseButtonEvent(x, y, new MouseButtonInfo(1, 0)), false);
            });
            context.waitFor(client -> messages(client.gui.hud.getChat()).stream()
                    .anyMatch(message -> message.content().getString().contains("Loading online config vibe-smoke-missing-config")), 100);
            context.waitFor(client -> messages(client.gui.hud.getChat()).stream()
                    .anyMatch(message -> message.content().getString().contains("Online config not found")), 200);
        }
    }

    private static List<GuiMessage> rows(ChatComponent chat) {
        return messages(chat).stream().filter(message -> clicks(message.content()).size() == 4).toList();
    }

    private static List<ClickEvent> clicks(Component content) {
        var actions = new java.util.LinkedHashSet<ClickEvent>();
        content.visitWithoutResult((style, text) -> {
            if (style.getClickEvent() instanceof ClickEvent.Custom click) actions.add(click);
            return java.util.Optional.empty();
        }, net.minecraft.network.chat.Style.EMPTY);
        return List.copyOf(actions);
    }

    private static List<Integer> prefixColors(GuiMessage.Line line) {
        var colors = new ArrayList<Integer>();
        VibeChat.animate(line.content()).accept((index, style, value) -> {
            if (colors.size() < 6) colors.add(style.getColor().getValue());
            return true;
        });
        return colors;
    }

    @SuppressWarnings("unchecked")
    private static List<GuiMessage> messages(ChatComponent chat) {
        return (List<GuiMessage>) field(chat, "allMessages");
    }

    @SuppressWarnings("unchecked")
    private static List<GuiMessage.Line> displayed(ChatComponent chat) {
        return (List<GuiMessage.Line>) field(chat, "trimmedMessages");
    }

    private static Object field(ChatComponent chat, String name) {
        try {
            var field = ChatComponent.class.getDeclaredField(name);
            field.setAccessible(true);
            return field.get(chat);
        } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }
}
