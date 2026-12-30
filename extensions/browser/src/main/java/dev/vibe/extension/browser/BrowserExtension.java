package dev.vibe.extension.browser;

import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.extension.ExtensionContext;
import dev.vibe.fabric.extension.VibeExtension;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

/** A real browser inside the game, and a HUD element for its videos. */
public final class BrowserExtension implements VibeExtension, Firefox.Listener {
    static final String HOME = "https://www.youtube.com/@heisthacksjp";
    final Option home = Option.edit("Home Page", HOME, 2048);
    final Option search = Option.choice("Search Engine", "Google", "Google", "DuckDuckGo", "Bing");
    final Option frames = Option.number("Frame Rate", 30, 10, 60, 5);
    final Option background = Option.toggle("Play In Background", true);
    final Option adjacent = Option.toggle("Open Links In New Tab", true);
    private final Option toggle = Option.action("Play Or Pause Key", InputConstants.UNKNOWN.getValue(), this::toggleVideo);
    private final Option mute = Option.action("Mute Key", InputConstants.UNKNOWN.getValue(), this::mute);
    private final Option showHud = Option.action("Show HUD Key", InputConstants.UNKNOWN.getValue(), this::toggleHud);
    final Module module = new Module("Browser", "Meme", "A web browser with uBlock Origin. Videos keep playing in the HUD", null,
            List.of(home, search, frames, adjacent, background, toggle, mute, showHud));
    BrowserHud hud;
    private Firefox firefox;
    private String waiting;
    private boolean muted;
    private boolean away;
    private BrowserScreen openScreen;
    private ClientLevel screenWorld;
    private boolean interrupted;
    private String capture = "", size = "";
    volatile Firefox.Menu menu;

    @Override public void initialize(ExtensionContext context) {
        firefox = new Firefox(context.getDataDirectory(), this);
        hud = new BrowserHud(this);
        context.registerModule(module, "rewound_pit");
        context.registerScreen(module, parent -> new BrowserScreen(parent, this));
        context.registerHud(hud);
        context.registerLinkOpener("Open in Vibe Browser", this::openLink);
        context.onTickEnd(this::tick);
        context.onShutdown(() -> firefox.stop(true));
    }

    Firefox firefox() { return firefox; }
    boolean muted() { return muted; }

    void openLink(URI link) {
        var client = Minecraft.getInstance();
        waiting = link.toString();
        client.gui.setScreen(new BrowserScreen(null, this));
        if (firefox.state().ready()) show();
    }

    /** Opens what was clicked while Firefox was still starting. */
    private void show() {
        String address = waiting;
        waiting = null;
        if (address != null) firefox.send("open", "url", address, "tab", adjacent.on() && blank() == null);
        else if (blank() != null) goHome();
    }

    /** The open tab if it is still empty. */
    private Firefox.Tab blank() {
        var tab = firefox.state().tab();
        return tab != null && tab.url().isEmpty() ? tab : null;
    }

    void goHome() { firefox.send("open", "url", address(home.value().isBlank() ? HOME : home.value()), "tab", false); }
    void newTab() { firefox.send("open", "url", address(home.value().isBlank() ? HOME : home.value()), "tab", true); }

    /** What was typed: an address, or words to search for. */
    String address(String typed) {
        String text = typed.strip(), lower = text.toLowerCase(Locale.ROOT);
        if (lower.matches("(https?://|about:|file://|moz-extension://|view-source:).+")) return text;
        boolean host = !text.contains(" ") && lower.matches("(localhost|\\[[0-9a-f:]+]|[^/?#:]+\\.[^/?#:.]{2,}|\\d{1,3}(\\.\\d{1,3}){3})(:\\d+)?([/?#].*)?");
        if (host) return (lower.matches("(localhost|\\[|\\d+(\\.\\d+){3}).*") ? "http://" : "https://") + text;
        return switch (search.value()) {
            case "DuckDuckGo" -> "https://duckduckgo.com/?q=";
            case "Bing" -> "https://www.bing.com/search?q=";
            default -> "https://www.google.com/search?q=";
        } + URLEncoder.encode(text, StandardCharsets.UTF_8);
    }

    void toggleVideo() { firefox.send("toggle"); }

    void mute() {
        muted = !muted;
        firefox.send("mute", "on", muted);
    }

    void toggleHud() { hud.element.shown.adjust(1); }

    void browserClosed(BrowserScreen screen) {
        if (screen != openScreen) return;
        openScreen = null;
        screenWorld = null;
        interrupted = false;
    }

    private void updateScreen(Minecraft client) {
        var screen = client.gui.screen();
        if (screen instanceof BrowserScreen browserScreen) {
            openScreen = browserScreen;
            screenWorld = client.level;
            interrupted = false;
        } else if (openScreen != null) {
            if (screenWorld == null || screenWorld != client.level) browserClosed(openScreen);
            else if (screen != null) interrupted = true;
            else if (interrupted) client.gui.setScreen(openScreen);
            else browserClosed(openScreen);
        }
    }

    private void tick(Minecraft client) {
        updateScreen(client);
        if (!firefox.running()) {
            capture = size = "";
            menu = null;
            return;
        }
        boolean open = client.gui.screen() instanceof BrowserScreen;
        boolean small = !open && client.player != null && hud.element.enabled();
        // Without a picture anywhere, a video may go on as music or wait.
        if (!open && !small && !background.on() && firefox.state().playing() && !away) {
            away = true;
            toggleVideo();
        } else if (away && (open || small)) {
            away = false;
            if (!firefox.state().playing()) toggleVideo();
        }
        if (open) {
            var screen = (BrowserScreen)client.gui.screen();
            capture(true, false, screen.pageWidth(), screen.pageHeight());
            String wanted = screen.pageWidth() + "x" + screen.pageHeight();
            if (!wanted.equals(size) && screen.pageWidth() > 1) {
                size = wanted;
                firefox.send("size", "width", screen.pageWidth(), "height", screen.pageHeight());
            }
        } else if (small && (!hud.videoOnly() || firefox.state().video())) {
            if (size.isEmpty()) {
                size = "1280x720";
                firefox.send("size", "width", 1280, "height", 720);
            }
            double pixels = client.getWindow().getGuiScale() * hud.element.scale();
            capture(true, hud.videoOnly(), Math.clamp((int)Math.round(hud.contentWidth() * pixels), 64, 1920), 1080);
        } else capture(false, false, 1, 1);
    }

    private void capture(boolean on, boolean video, int width, int height) {
        String wanted = on + " " + video + " " + width + " " + height + " " + frames.value();
        if (wanted.equals(capture)) return;
        capture = wanted;
        firefox.send("capture", "on", on, "video", video, "width", width, "height", height, "fps", frames.number());
    }

    // Called on Firefox's thread

    @Override public void menu(Firefox.Menu menu) { this.menu = menu; }
    @Override public void clipboard(String text) {
        var client = Minecraft.getInstance();
        client.execute(() -> client.keyboardHandler.setClipboard(text));
    }
    @Override public void notice(String title, String text) {
        Minecraft.getInstance().execute(() -> VibeFabric.HUD.notice("browser", title, text));
    }
    @Override public void ready() {
        Minecraft.getInstance().execute(() -> {
            if (muted) firefox.send("mute", "on", true);
            show();
        });
    }
}
