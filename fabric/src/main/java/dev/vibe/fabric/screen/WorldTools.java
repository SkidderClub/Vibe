package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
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
        return widget(width - 76, 8, 68, "Vibe Tools",
                () -> Minecraft.getInstance().gui.setScreen(new ToolScreen.Index(parent)));
    }

    public static AbstractWidget reconnect(int width) {
        var client = Minecraft.getInstance();
        var server = client.getCurrentServer();
        if (server == null || server.isRealm() || !ServerAddress.isValidAddress(server.ip)) return null;
        return widget(width - 76, 30, 68, "Reconnect", () -> {
            var previous = new VibeMultiplayer(new VibeHome());
            ConnectScreen.startConnecting(previous, client, ServerAddress.parseString(server.ip), server, false, null);
        });
    }

    public static AbstractWidget explore(Screen parent, int width) {
        var client = Minecraft.getInstance();
        return widget(width - 72, 8, 64, "Explore", () -> {
            if (client.player != null && client.player.isDeadOrDying()) client.gui.setScreen(new DeathReview(parent));
        });
    }

    private static Glass.Control widget(int x, int y, int width, String label, Runnable press) {
        return new Glass.Control(MenuBackdrops.theme(), x, y, width, 18, label, false, press);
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
            Glass.field(graphics, Glass.Theme.LAVALAMP, 8, height - 31, 228, 22, false);
            graphics.text(font, Glass.fit(font, "Movement keys to fly · Drag to look · Esc to return", 216),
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
