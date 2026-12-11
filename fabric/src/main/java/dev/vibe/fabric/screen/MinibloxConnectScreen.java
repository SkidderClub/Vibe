package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.miniblox.FabricMiniblox;
import dev.vibe.miniblox.MinibloxRuntime;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;

/** Prepares the Miniblox loopback translation layer and checks for ViaFabricPlus on Fabric 26.4. */
public final class MinibloxConnectScreen extends Screen {
    private static final Glass.Theme THEME = Glass.Theme.LAVALAMP;
    private final Screen parent;
    private MinibloxRuntime.Attempt attempt;
    private boolean connecting;

    public MinibloxConnectScreen(Screen parent) {
        super(Component.literal("Miniblox"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int w = Math.min(410, width - 24);
        int h = 152;
        int x = (width - w) / 2;
        int y = (height - h) / 2;
        addRenderableWidget(new Glass.Control(THEME, x + w - 86, y + h - 28, 72, 18, "Back", false, this::onClose));
        if (FabricMiniblox.isViaFabricPlusLoaded() && attempt == null) {
            attempt = VibeFabric.MINIBLOX.runtime().start();
        }
    }

    @Override
    public void tick() {
        if (attempt == null || connecting || attempt.cancelled()) return;
        if (attempt.port > 0) {
            connecting = true;
            String host = "127.0.0.1:" + attempt.port;
            ServerData data = new ServerData("Miniblox", host, ServerData.Type.OTHER);
            ConnectScreen.startConnecting(parent, minecraft, ServerAddress.parseString(host), data, false, null);
        }
    }

    @Override
    public void onClose() {
        if (attempt != null) attempt.cancel();
        minecraft.gui.setScreen(parent);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics) {
        MenuBackdrops.draw(graphics);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        int w = Math.min(410, width - 24);
        int h = 152;
        int x = (width - w) / 2;
        int y = (height - h) / 2;
        Glass.panel(graphics, THEME, x, y, w, h);
        LegacyMenuFont.TITLE.draw(graphics, "Miniblox", x + 14, y + 10, Glass.TEXT);
        Glass.round(graphics, x + 12, y + 34, w - 24, h - 70, 6, 0x9208101C);
        int tx = x + 20;
        int maxText = w - 40;
        if (!FabricMiniblox.isViaFabricPlusLoaded()) {
            graphics.text(font, Glass.fit(font, "ViaFabricPlus for Minecraft 26.4 isn't released yet.", maxText), tx, y + 44, 0xFFF8FAFC, false);
            graphics.text(font, Glass.fit(font, "Upstream ViaFabricPlus ver/26.4 (5.2.0) is still waiting on", maxText), tx, y + 62, 0xFFCBD5E1, false);
            graphics.text(font, Glass.fit(font, "ViaVersion 5.13.0 (26.4) — latest release is 5.1.4 for 26.3.", maxText), tx, y + 76, 0xFFCBD5E1, false);
            graphics.text(font, Glass.fit(font, "Once 5.2.0 ships, it will be bundled directly into Vibe.", maxText), tx, y + 94, 0xFF93C5FD, false);
        } else if (attempt != null && attempt.error != null) {
            graphics.text(font, "Could not start Miniblox:", tx, y + 46, 0xFFFF7E84, false);
            graphics.text(font, Glass.fit(font, attempt.error, maxText), tx, y + 64, 0xFFF8FAFC, false);
        } else {
            String msg = attempt == null ? "Preparing Miniblox..." : attempt.message;
            graphics.text(font, Glass.fit(font, msg, maxText), tx, y + 50, 0xFFF8FAFC, false);
            graphics.text(font, Glass.fit(font, "Starting local MinibloxTranslationLayer bridge...", maxText), tx, y + 70, 0xFFCBD5E1, false);
        }
        super.extractRenderState(graphics);
    }
}
