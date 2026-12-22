package dev.vibe.fabric.screen;

import java.io.IOException;
import java.net.URI;
import java.util.concurrent.CompletionException;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;

final class PracticeScreen extends Screen {
    private static final URI EULA = URI.create("https://www.minecraft.net/en-us/eula");
    private final Screen parent;
    private final boolean accepted = PracticeServer.hasAcceptedEula(PracticeServer.directory());
    private PracticeServer launch;
    private Glass.Control start;
    private boolean handedOff;
    private boolean autoStarted;
    private String error = "";
    private int x, y, panelWidth, panelHeight;

    PracticeScreen(Screen parent) {
        super(Component.literal(PracticeServer.NAME));
        this.parent = parent;
    }

    @Override protected void init() {
        panelWidth = Math.min(370, width - 18);
        panelHeight = 142;
        x = (width - panelWidth) / 2;
        y = (height - panelHeight) / 2;
        int bottom = y + panelHeight - 33;
        int left = x + 12;
        int available = panelWidth - 24;
        int startWidth = accepted ? available - 73 : available / 2;
        start = addRenderableWidget(new Glass.Control(MenuBackdrops.screenTheme(), left, bottom, startWidth, 22,
                accepted ? "Start Practice World" : "Accept EULA and start", true, this::start).font(LegacyMenuFont.SMALL));
        if (!accepted) {
            addRenderableWidget(new Glass.Control(MenuBackdrops.screenTheme(), left + startWidth + 5, bottom,
                    available - startWidth - 65, 22, "View EULA", false,
                    () -> ConfirmLinkScreen.confirmLinkNow(this, EULA)).font(LegacyMenuFont.SMALL));
        }
        addRenderableWidget(new Glass.Control(MenuBackdrops.screenTheme(), x + panelWidth - 67, bottom, 55, 22,
                "Back", false, this::onClose).font(LegacyMenuFont.SMALL));
        start.active = launch == null;
        if (accepted && !autoStarted) {
            autoStarted = true;
            start();
        }
    }

    private void start() {
        if (launch != null) return;
        try {
            launch = PracticeServer.start(PracticeServer.directory(), minecraft.getUser().getName());
            error = "";
            start.active = false;
        } catch (IOException failure) { error = failure.getMessage(); }
    }

    @Override public void tick() {
        if (launch == null || !launch.ready.isDone()) return;
        try {
            String address = PracticeServer.HOST + ":" + launch.ready.join();
            var server = new ServerData(PracticeServer.NAME, address, ServerData.Type.OTHER);
            if (!ViaFabricProtocols.configurePracticeWorld(server)) throw new IllegalStateException("Could not set the local server protocol.");
            launch.connecting(parent, server);
            handedOff = true;
            ConnectScreen.startConnecting(parent, minecraft, ServerAddress.parseString(address), server, false, null);
        } catch (RuntimeException failure) {
            handedOff = false;
            var cause = failure instanceof CompletionException && failure.getCause() != null ? failure.getCause() : failure;
            error = cause.getMessage() == null ? "The practice server stopped." : cause.getMessage();
            launch.stop();
            launch = null;
            start.active = true;
        }
    }

    @Override public void onClose() { minecraft.gui.setScreen(parent); }

    @Override public void removed() {
        if (!handedOff && launch != null) {
            launch.stop();
            launch = null;
        }
    }

    @Override public void extractBackground(GuiGraphicsExtractor graphics) {
        if (MenuBackdrops.panorama()) extractPanorama(graphics); else MenuBackdrops.draw(graphics);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
        Glass.panel(graphics, MenuBackdrops.screenTheme(), x, y, panelWidth, panelHeight);
        headline(graphics, LegacyMenuFont.TITLE, PracticeServer.NAME, 9, Glass.TEXT);
        headline(graphics, LegacyMenuFont.SMALL, "Private Minecraft 26.4 server with Grim and practice bots", 36, Glass.MUTED);
        String detail = !error.isEmpty() ? error : launch != null ? launch.status
                : accepted ? "Your stations and progress are saved on this computer."
                : "First launch downloads the server files and requires accepting the Minecraft EULA.";
        int top = y + 61;
        for (String line : LegacyMenuFont.SMALL.wrap(detail, panelWidth - 26).stream().limit(3).toList()) {
            LegacyMenuFont.SMALL.centered(graphics, line, x, top, panelWidth, 12,
                    error.isEmpty() ? Glass.TEXT : 0xffffa7a5);
            top += 12;
        }
        super.extractRenderState(graphics);
    }

    private void headline(GuiGraphicsExtractor graphics, LegacyMenuFont font, String text, int top, int color) {
        font.centered(graphics, font.fit(text, panelWidth - 20), x, y + top, panelWidth, 20, color);
    }
}
