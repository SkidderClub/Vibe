package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.miniblox.MinibloxRuntime;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;

/** Prepares the Miniblox loopback translation layer on Fabric 26.4. */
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
        if (attempt == null) {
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
            if (!ViaFabricProtocols.configureMiniblox(data)) {
                attempt.error = "ViaFabricPlus could not select Minecraft 1.8.9.";
                return;
            }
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
        boolean failed = attempt != null && attempt.error != null;
        String status = failed ? "Could not start Miniblox" : attempt == null ? "Preparing Miniblox…" : attempt.message;
        String detail = failed ? attempt.error : "Starting the local translation bridge…";
        LegacyMenuFont.BOLD.draw(graphics, LegacyMenuFont.BOLD.fit(status, maxText), tx, y + 44,
                failed ? 0xFFFF9095 : Glass.TEXT);
        var lines = LegacyMenuFont.BODY.wrap(detail, maxText);
        for (int i = 0; i < Math.min(3, lines.size()); i++) {
            String line = lines.get(i);
            if (i == 2 && lines.size() > 3) line += "…";
            LegacyMenuFont.BODY.draw(graphics, LegacyMenuFont.BODY.fit(line, maxText), tx, y + 63 + i * 16, Glass.MUTED);
        }
        super.extractRenderState(graphics);
    }
}
