package dev.vibe.fabric.screen;

import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.ui.server.ServerAddressDisplay;
import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.nio.file.Path;
import java.util.Optional;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.ServerSelectionList;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.chat.Component;

public final class ServerUiSmoke {
    private ServerUiSmoke() { }

    public static void verify(ClientGameTestContext context) {
        String address = "PrivateExample.eu-fra.liquidproxy.net";
        if (!"****.eu-fra.liquidproxy.net".equals(ServerAddressDisplay.mask(address))
                || !"****.EU-FRA.LIQUIDPROXY.NET:25566".equals(ServerAddressDisplay.mask("PrivateExample.EU-FRA.LIQUIDPROXY.NET:25566"))
                || !"private.liquidproxy.net.example.com".equals(ServerAddressDisplay.mask("private.liquidproxy.net.example.com"))
                || !"liquidproxy.net".equals(ServerAddressDisplay.mask("liquidproxy.net")))
            throw new AssertionError("LiquidProxy address display redaction failed");
        context.runOnClient(client -> {
            var screen = new VibeMultiplayer(client.gui.screen());
            client.gui.setScreen(screen);
            var server = new ServerData("Color preview", address, ServerData.Type.OTHER);
            server.motd = Component.literal("Green server text").withStyle(ChatFormatting.GREEN)
                    .append(Component.literal(" · Gold").withStyle(ChatFormatting.GOLD))
                    .append(Component.literal("\nBlue second line").withStyle(ChatFormatting.AQUA));
            server.ping = 28;
            server.setState(ServerData.State.SUCCESSFUL);
            screen.getServers().add(server, false);
            screen.getServers().swap(0, screen.getServers().size() - 1);
            var list = screen.children().stream().filter(ServerSelectionList.class::isInstance)
                    .map(ServerSelectionList.class::cast).findFirst().orElseThrow();
            list.updateOnlineServers(screen.getServers());
            if (!address.equals(server.ip)) throw new AssertionError("Saved address was changed");
        });
        context.waitTicks(10);
        context.takeScreenshot("vibe-server-colors-proxy");
        int port = closedLoopbackPort();
        context.runOnClient(client -> {
            Screen parent = client.gui.screen();
            var server = new ServerData("Local preview", "127.0.0.1:" + port, ServerData.Type.OTHER);
            VibeFabric.SERVER_HISTORY.begin(client, ServerAddress.parseString(server.ip), server);
            Component reason = Component.literal("You have been disconnected").withStyle(ChatFormatting.RED, ChatFormatting.BOLD)
                    .append(Component.literal("\nReason: Example server message").withStyle(ChatFormatting.GOLD))
                    .append(Component.literal("\nContact server support for more information.").withStyle(ChatFormatting.AQUA));
            var details = new DisconnectionDetails(reason, Optional.of(Path.of("report.txt")),
                    Optional.of(URI.create("https://example.invalid/report")));
            client.gui.setScreen(new DisconnectedScreen(parent, Component.literal("Disconnected"), details));
        });
        context.waitTicks(6);
        context.takeScreenshot("vibe-disconnect-lavalamp");
        context.runOnClient(client -> {
            Screen screen = client.gui.screen();
            if (!button(screen, "Reconnect").active || !button(screen, "Random username").active)
                throw new AssertionError("Disconnected screen lost the connection destination");
            click(button(screen, "Alt Manager"));
            if (!(client.gui.screen() instanceof AccountsScreen)) throw new AssertionError("Alt Manager did not open");
            escape(client.gui.screen());
            if (client.gui.screen() != screen) throw new AssertionError("Closing Alt Manager lost the disconnect screen");
            var copy = button(screen, "Copy text");
            String saved = client.keyboardHandler.getClipboard();
            try {
                if (!copy.mouseClicked(new MouseButtonEvent(copy.getX() + copy.getWidth() / 2.0,
                        copy.getY() + copy.getHeight() / 2.0, new MouseButtonInfo(1, 0)), false))
                    throw new AssertionError("Copy text button was not clickable");
                String copied = client.keyboardHandler.getClipboard().replace("\r\n", "\n").replace('\r', '\n');
                if (!copied.equals("You have been disconnected\nReason: Example server message\nContact server support for more information."))
                    throw new AssertionError("Disconnect reason was not copied in full (" + copied.length() + " characters)");
            } finally { client.keyboardHandler.setClipboard(saved); }
            verifyLayout(screen, 320, 180);
            verifyLayout(screen, 220, 160);
            click(button(screen, "Reconnect"));
        });
        context.waitForScreen(DisconnectedScreen.class);
        context.runOnClient(client -> {
            var screen = client.gui.screen();
            if (!button(screen, "Reconnect").active || !button(screen, "Random username").active)
                throw new AssertionError("A failed reconnect lost its destination");
            String username = client.getUser().getName();
            click(button(screen, "Random username"));
            if (username.equals(client.getUser().getName())) throw new AssertionError("Random username did not replace the test session");
        });
        context.waitForScreen(DisconnectedScreen.class);
        context.runOnClient(client -> escape(client.gui.screen()));
        context.waitForScreen(VibeMultiplayer.class);
        context.runOnClient(client -> client.gui.screen().onClose());
        context.waitForScreen(VibeHome.class);
    }

    private static void escape(Screen screen) {
        if (!screen.keyPressed(new KeyEvent(InputConstants.KEY_ESCAPE, 0, 0, false)))
            throw new AssertionError("Escape did not close " + screen.getTitle().getString());
    }

    private static void verifyLayout(Screen screen, int width, int height) {
        screen.resize(width, height);
        var buttons = screen.children().stream().filter(AbstractButton.class::isInstance)
                .map(AbstractButton.class::cast).toList();
        if (buttons.size() != 7) throw new AssertionError("Disconnect actions or native buttons were lost or duplicated");
        for (int i = 0; i < buttons.size(); i++) {
            var button = buttons.get(i);
            if (button.getX() < 0 || button.getRight() > width || button.getY() < 0 || button.getBottom() > height)
                throw new AssertionError("Button outside resized screen: " + button.getMessage().getString());
            for (var other : buttons.subList(0, i)) {
                if (button.getX() < other.getRight() && other.getX() < button.getRight()
                        && button.getY() < other.getBottom() && other.getY() < button.getBottom()) {
                    throw new AssertionError("Overlapping disconnect buttons");
                }
            }
        }
    }

    private static int closedLoopbackPort() {
        try (var socket = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
            return socket.getLocalPort();
        } catch (IOException error) { throw new AssertionError("Could not allocate a local test port", error); }
    }

    private static void click(AbstractButton button) {
        if (!button.mouseClicked(new MouseButtonEvent(button.getX() + button.getWidth() / 2.0,
                button.getY() + button.getHeight() / 2.0, new MouseButtonInfo(1, 0)), false))
            throw new AssertionError("Could not click " + button.getMessage().getString());
    }

    private static AbstractButton button(Screen screen, String label) {
        return screen.children().stream().filter(AbstractButton.class::isInstance).map(AbstractButton.class::cast)
                .filter(button -> button.getMessage().getString().equals(label)).findFirst().orElseThrow();
    }
}
