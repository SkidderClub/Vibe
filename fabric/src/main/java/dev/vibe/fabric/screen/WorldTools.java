package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

public final class WorldTools {
    private WorldTools() { }

    public static AbstractWidget tools(Screen parent, int width) {
        return widget(width < 480 ? 5 : width - 122, 7, width < 480 ? 86 : 114, "Vibe Tools",
                () -> Minecraft.getInstance().gui.setScreen(new ToolScreen.Index(parent)));
    }

    public static AbstractWidget randomAccount(int width) {
        return widget(width < 480 ? width - 121 : width - 122, width < 480 ? 7 : 53, width < 480 ? 116 : 114, "Random username", () -> {
            var client = Minecraft.getInstance();
            var server = client.getCurrentServer();
            if (server == null || server.isRealm() || !ServerAddress.isValidAddress(server.ip)) return;
            connect(new VibeMultiplayer(new VibeHome()), ServerAddress.parseString(server.ip), server, true);
        });
    }

    static void connect(Screen parent, ServerAddress address, net.minecraft.client.multiplayer.ServerData server, boolean randomUsername) {
        var client = Minecraft.getInstance();
        try {
            if (randomUsername) {
                String name = dev.vibe.account.RandomUsername.generate();
                var account = dev.vibe.account.Account.offline(name);
                var user = new net.minecraft.client.User(name, account.getUuid(), "0",
                        java.util.Optional.empty(), java.util.Optional.empty());
                var session = dev.vibe.account.LiveAccountSession.prepare(client, user);
                if (client.level != null || client.getConnection() != null) client.disconnect(parent, false);
                ((dev.vibe.account.LiveAccountSession)client).vibe$useSession(session);
            } else if (client.level != null || client.getConnection() != null) client.disconnect(parent, false);
            ConnectScreen.startConnecting(parent, client, address, server, false, null);
        } catch (java.io.IOException | RuntimeException error) {
            VibeFabric.LOGGER.warn("Could not reconnect to server", error);
            client.gui.setScreen(parent);
        }
    }

    public static void pause(GuiGraphicsExtractor g, Screen screen) {
        // Other mods add, move and hide buttons after the menu was built.
        centerPauseButtons(screen);
        var font = Minecraft.getInstance().font;
        int left = screen.width, top = screen.height, right = 0, bottom = 0;
        for (var child : screen.children()) {
            if (!(child instanceof AbstractButton button) || !isPauseButton(screen, button)) continue;
            left = Math.min(left, button.getX());
            right = Math.max(right, button.getRight());
            top = Math.min(top, button.getY());
            bottom = Math.max(bottom, button.getBottom());
        }
        g.fill(0, 0, screen.width, screen.height, 0x60070D17);
        if (right > left) {
            Glass.window(g, left - 14, top - 32, right - left + 28, bottom - top + 46, 12, 1, 181);
            LegacyMenuFont.TITLE.centered(g, "Game menu", left, top - 28, right - left, 24, Glass.TEXT);
        }
        for (var child : screen.children()) {
            if (!(child instanceof AbstractWidget button) || !button.isVisible()) continue;
            if (button instanceof StringWidget) continue;
            if (button instanceof net.minecraft.client.gui.components.Button && button.getWidth() > button.getHeight() + 6) {
                boolean hot = button.isMouseOver(g.mouseX(), g.mouseY()) || button.isFocused();
                Glass.buttonFace(g, font, MenuBackdrops.screenTheme(), button.getX(), button.getY(),
                        button.getWidth(), button.getHeight(), button.getMessage().getString(), "", 0,
                        hot ? 1 : 0, false, button.active);
            } else button.extractRenderState(g);
        }
    }

    public static void centerPauseButtons(Screen screen) {
        var buttons = screen.children().stream().filter(AbstractButton.class::isInstance)
                .map(AbstractButton.class::cast).filter(button -> isPauseButton(screen, button)).toList();
        if (buttons.isEmpty()) return;
        int top = buttons.stream().mapToInt(AbstractButton::getY).min().orElseThrow();
        int bottom = buttons.stream().mapToInt(AbstractButton::getBottom).max().orElseThrow();
        int offset = (screen.height - (bottom + top - 18)) / 2;
        offset = Math.max(34 - top, Math.min(offset, screen.height - bottom - 16));
        if (offset != 0) for (AbstractButton button : buttons) button.setY(button.getY() + offset);
    }

    /** The menu's own column. Buttons that a mod keeps at an edge of the screen stay there. */
    private static boolean isPauseButton(Screen screen, AbstractButton button) {
        return button.isVisible() && !(button instanceof Glass.Control)
                && button.getX() >= screen.width / 2 - 130 && button.getRight() <= screen.width / 2 + 130;
    }

    public static AbstractWidget reconnect(int width) {
        var client = Minecraft.getInstance();
        var server = client.getCurrentServer();
        if (server == null || server.isRealm() || !ServerAddress.isValidAddress(server.ip)) return null;
        return widget(width < 480 ? 96 : width - 122, width < 480 ? 7 : 30, width < 480 ? 86 : 114, "Reconnect", () -> {
            connect(new VibeMultiplayer(new VibeHome()), ServerAddress.parseString(server.ip), server, false);
        });
    }

    /** Start or stop saving the server's world, and the settings of the download. */
    public static java.util.List<AbstractWidget> download(Screen screen, int width, int height) {
        if (!WorldDownload.available()) return java.util.List.of();
        boolean narrow = width < 480;
        var client = Minecraft.getInstance();
        return java.util.List.of(
                widget(narrow ? 5 : width - 122, narrow ? height - 23 : 76, 114, WorldDownload.running() ? "Stop download" : "Download world", () -> {
                    WorldDownload.toggle();
                    client.gui.setScreen(new net.minecraft.client.gui.screens.PauseScreen(true));
                }),
                widget(narrow ? 124 : width - 122, narrow ? height - 23 : 99, 114, "Download settings",
                        () -> client.gui.setScreen(WorldDownload.settings(screen))));
    }

    public static AbstractWidget explore(Screen parent, int width) {
        var client = Minecraft.getInstance();
        return widget(width - 72, 8, 64, "Explore", () -> {
            if (client.player != null && client.player.isDeadOrDying()) client.gui.setScreen(new DeathReview(parent));
        });
    }

    private static Glass.Control widget(int x, int y, int width, String label, Runnable press) {
        return new Glass.Control(MenuBackdrops.screenTheme(), x, y, width, 18, label, false, press);
    }

    /** Local camera review displayed until the player returns to the vanilla death screen. */
    public static final class DeathReview extends Screen {
        private final Screen parent;
        private final boolean[] pressed = new boolean[6];
        DeathReview(Screen parent) {
            super(Component.literal("Explore after death"));
            this.parent = parent;
        }

        @Override protected void init() {
            addRenderableWidget(widget(width - 119, 8, 111, "Back to death screen", this::onClose));
        }

        @Override public void tick() {
            if (minecraft.level == null || minecraft.player == null) minecraft.gui.setScreen(null);
            else if (!minecraft.player.isDeadOrDying()) minecraft.gui.setScreen(null);
        }

        @Override public boolean isPauseScreen() { return false; }
        @Override public void onClose() { minecraft.gui.setScreen(parent); }
        @Override public void extractBackground(GuiGraphicsExtractor graphics) { }

        @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
            Glass.field(graphics, MenuBackdrops.screenTheme(), 8, height - 31, 228, 22, false);
            graphics.text(font, Glass.fit(font, "Movement keys to fly, drag to look, Esc to return", 216),
                    14, height - 24, Glass.TEXT, false);
            super.extractRenderState(graphics);
        }

        public Vec3 movement() {
            return new Vec3((pressed[2] ? 1 : 0) - (pressed[3] ? 1 : 0),
                    (pressed[4] ? 1 : 0) - (pressed[5] ? 1 : 0), (pressed[0] ? 1 : 0) - (pressed[1] ? 1 : 0));
        }

        @Override public boolean keyPressed(KeyEvent event) { return adjust(event, true) || super.keyPressed(event); }
        @Override public boolean keyReleased(KeyEvent event) { return adjust(event, false) || super.keyReleased(event); }

        private boolean adjust(KeyEvent event, boolean down) {
            var options = minecraft.options;
            var bindings = java.util.List.of(options.keyUp, options.keyDown, options.keyLeft, options.keyRight, options.keyJump, options.keyShift);
            for (int i = 0; i < bindings.size(); i++) if (bindings.get(i).matches(event)) {
                pressed[i] = down;
                return true;
            }
            return false;
        }

        @Override public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
            return event.buttonInfo().isLeftMouse() && VibeFabric.CAMERA.turn(deltaX * 4, deltaY * 4)
                    || super.mouseDragged(event, deltaX, deltaY);
        }
    }
}
