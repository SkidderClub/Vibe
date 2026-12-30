package dev.vibe.extension.browser;

import com.mojang.blaze3d.platform.InputConstants;
import com.sun.net.httpserver.HttpServer;
import dev.vibe.fabric.VibeFabric;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;

/** Downloads Firefox, uses pages of a small local server like a player would, and checks what is left after a restart. */
public final class BrowserSmoke {
    private static final String PAGE = """
            <!doctype html><meta charset=utf-8><title>start</title><style>body{margin:0;font:20px sans-serif;background:#fff}
            *{box-sizing:border-box}input,select,a,.cell{position:absolute;left:10vw;width:80vw;height:10vh;font:20px sans-serif}</style>
            <input style="top:5vh" oninput="document.title='typed '+value"><select style="top:20vh" onchange="document.title='chose '+value">
            <option>one<option>two<option>three</select><a style="top:35vh;background:#cde" target=_blank href="/second">second page</a>
            <div class=cell style="top:50vh;background:#dec" oncontextmenu="document.title='right'" onclick="document.title='left'">click</div>
            <script>document.cookie='vibe=kept;max-age=999999';
            // An advertising server is blocked, everything else loads.
            const load=url=>fetch(url,{mode:'no-cors'}).then(()=>1,()=>0),check=async()=>{
            if(await load('https://www.mozilla.org/robots.txt')&&!await load('https://ib.adnxs.com/ut/v3'))document.title='start blocked';
            else setTimeout(check,500)};check()</script>""";
    private static final String VIDEO = """
            <!doctype html><meta charset=utf-8><title>video</title><body style="margin:0;background:#111;color:#fff;font:24px sans-serif">
            <p style="margin:40px">text above the player</p><iframe src="/player" style="border:0;margin-left:80px;width:640px;height:400px"></iframe>""";
    private static final String PLAYER = """
            <!doctype html><body style="margin:0;background:#050"><canvas id=c width=640 height=360 hidden></canvas>
            <video id=v autoplay muted style="display:block;width:640px;height:400px;background:#000"></video><script>
            const x=c.getContext('2d');let i=0;setInterval(()=>{i++;x.fillStyle='#d02040';x.fillRect(0,0,640,360);x.fillStyle='#fff';
            x.fillRect(i*6%600,150,40,60);x.font='60px sans-serif';x.fillText(i,40,90)},20);v.srcObject=c.captureStream(50);</script>""";

    private BrowserSmoke() { }

    public static void verify(ClientGameTestContext context) {
        var cookies = ConcurrentHashMap.<String>newKeySet();
        HttpServer server;
        try {
            server = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
        } catch (java.io.IOException error) { throw new AssertionError(error); }
        server.createContext("/", exchange -> {
            String cookie = exchange.getRequestHeaders().getFirst("Cookie");
            if (cookie != null) cookies.add(exchange.getRequestURI().getPath() + " " + cookie);
            byte[] body = (switch (exchange.getRequestURI().getPath()) {
                case "/start" -> PAGE;
                case "/video" -> VIDEO;
                case "/player" -> PLAYER;
                case "/second" -> "<!doctype html><title>second</title><h1>Second page</h1>";
                default -> "";
            }).getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
            exchange.sendResponseHeaders(body.length == 0 ? 404 : 200, body.length == 0 ? -1 : body.length);
            if (body.length > 0) exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        String base = "http://127.0.0.1:" + server.getAddress().getPort();
        try { run(context, base, cookies); }
        finally { server.stop(0); }
    }

    private static void run(ClientGameTestContext context, String base, java.util.Set<String> cookies) {
        context.runOnClient(c -> c.getWindow().setWindowed(1280, 720));
        var module = VibeFabric.MODULES.all.stream().filter(m -> m.name().equals("Browser")).findFirst().orElseThrow();
        expect(module.category().equals("Meme"), "Browser is in " + module.category());
        var home = module.options().getFirst();
        expect(home.value().equals("https://www.youtube.com/@heisthacksjp"), "The home page is " + home.value());
        context.runOnClient(c -> {
            home.set(base + "/start");
            VibeFabric.openModuleScreen(module, null);
        });
        context.waitTicks(5);
        var screen = context.computeOnClient(c -> (BrowserScreen)c.gui.screen());
        var browser = context.computeOnClient(c -> (BrowserExtension)field(screen, "browser"));
        var firefox = browser.firefox();
        if (firefox.phase() == Firefox.Phase.MISSING) {
            context.takeScreenshot("browser-missing");
            context.runOnClient(c -> firefox.start(true));
            context.waitFor(c -> firefox.phase() != Firefox.Phase.INSTALLING || firefox.progress() > .3f, 6000);
            context.takeScreenshot("browser-download");
        }
        context.waitFor(c -> firefox.state().ready() || firefox.phase() == Firefox.Phase.FAILED, 8000);
        expect(firefox.running(), "Firefox did not start: " + firefox.error());
        VibeFabric.LOGGER.info("Probe browser uBlock {}", firefox.state().ublock());
        expect(!firefox.state().ublock().isEmpty(), "uBlock Origin is missing");
        title(context, firefox, title -> title.startsWith("start"));
        context.waitFor(c -> firefox.picture.width() == screen.pageWidth(), 200);
        title(context, firefox, "start blocked"::equals);
        context.waitTicks(20);
        context.takeScreenshot("browser-page");

        // Typing, umlauts and the clipboard
        click(context, screen, .5, .1, 0);
        for (String letter : "Hallo grün".split("")) context.runOnClient(c -> screen.charTyped(new CharacterEvent(letter.codePointAt(0))));
        title(context, firefox, "typed Hallo grün"::equals);
        key(context, screen, InputConstants.KEY_BACKSPACE, 8, 0);
        title(context, firefox, "typed Hallo grü"::equals);
        key(context, screen, InputConstants.KEY_A, 'a', 64);
        key(context, screen, InputConstants.KEY_C, 'c', 64);
        context.waitFor(c -> c.keyboardHandler.getClipboard().equals("Hallo grü"), 100);
        context.runOnClient(c -> c.keyboardHandler.setClipboard("pasted"));
        key(context, screen, InputConstants.KEY_V, 'v', 64);
        title(context, firefox, "typed pasted"::equals);

        // A list and the menu of the right mouse button
        click(context, screen, .5, .25, 0);
        context.waitFor(c -> browser.menu != null, 100);
        context.waitTicks(3);
        context.takeScreenshot("browser-list");
        expect(browser.menu.items().size() == 3 && browser.menu.items().getFirst().selected(), "The list is " + browser.menu);
        context.runOnClient(c -> {
            browser.menu = null;
            firefox.send("choose", "index", 2);
        });
        title(context, firefox, "chose three"::equals);
        click(context, screen, .5, .55, 0);
        title(context, firefox, "left"::equals);
        click(context, screen, .5, .55, 2);
        title(context, firefox, "right"::equals);
        context.waitFor(c -> browser.menu != null, 100);
        context.waitTicks(3);
        context.takeScreenshot("browser-context");
        expect(browser.menu.items().stream().anyMatch(item -> item.label().equals("Reload")), "The menu is " + browser.menu);
        context.runOnClient(c -> screen.keyPressed(new KeyEvent(InputConstants.KEY_ESCAPE, 27, 0, false)));
        context.waitTicks(3);
        click(context, screen, .5, .4, 0);
        title(context, firefox, "second"::equals);
        expect(firefox.state().tabs().size() == 2, "The link made " + firefox.state().tabs().size() + " tabs");
        context.takeScreenshot("browser-tabs");

        try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
            context.waitFor(c -> c.player != null && c.gui.screen() == null && c.player.onGround(), 300);
            session.getServer().runCommand("time set noon");
            // Opened from chat
            context.runOnClient(c -> {
                c.gui.hud.getChat().addClientSystemMessage(Component.literal(base + "/video")
                        .withStyle(style -> style.withUnderlined(true).withClickEvent(new ClickEvent.OpenUrl(URI.create(base + "/video")))));
                ConfirmLinkScreen.confirmLinkNow(null, URI.create(base + "/video"), false);
            });
            context.waitTicks(5);
            context.takeScreenshot("browser-chat-link");
            context.runOnClient(c -> {
                var button = c.gui.screen().children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                        .filter(b -> b.getMessage().getString().equals("Open in Vibe Browser")).findFirst().orElseThrow();
                button.onPress(new MouseButtonEvent(0, 0, new MouseButtonInfo(1, 0)));
                expect(c.gui.screen() instanceof BrowserScreen, "The link did not open the browser");
            });
            title(context, firefox, "video"::equals);
            context.waitFor(c -> firefox.state().video(), 200);
            context.waitTicks(10);
            context.takeScreenshot("browser-video-page");
            var videoScreen = context.computeOnClient(c -> c.gui.screen());
            context.runOnClient(c -> c.gui.setScreen(new InventoryScreen(c.player)));
            context.waitFor(c -> firefox.picture.video() && browser.hud.hasContent(c), 200);
            int inventoryFrame = firefox.picture.received();
            context.waitFor(c -> firefox.picture.received() > inventoryFrame, 100);
            context.takeScreenshot("browser-inventory");
            context.runOnClient(c -> c.gui.screen().onClose());
            context.waitFor(c -> c.gui.screen() == videoScreen && !firefox.picture.video(), 200);
            expect(firefox.state().tab().title().equals("video"), "The inventory changed the open tab");
            context.runOnClient(c -> c.gui.screen().onClose());
            context.waitFor(c -> firefox.picture.video(), 200);
            context.waitTicks(10);
            int before = firefox.picture.received();
            long time = System.nanoTime();
            context.waitTicks(60);
            double rate = (firefox.picture.received() - before) / ((System.nanoTime() - time) / 1e9);
            context.takeScreenshot("browser-hud");
            int w = firefox.picture.width(), h = firefox.picture.height(), corner = firefox.picture.color(w - 3, 2);
            VibeFabric.LOGGER.info("Probe browser video {}x{} at {} per second, corner {}", w, h, rate, Integer.toHexString(corner));
            expect(Math.abs(w / (double)h - 16 / 9.) < .06, "The video is " + w + "x" + h);
            int red = corner >>> 24, green = corner >>> 16 & 255;
            expect(red > 180 && green < 80, "The video is cut wrong or has other colors: " + Integer.toHexString(corner));
            expect(rate > 8, "The video runs at " + rate);
            context.runOnClient(c -> browser.toggleVideo());
            context.waitFor(c -> !firefox.state().playing(), 100);
            context.runOnClient(c -> browser.toggleVideo());
            context.waitFor(c -> firefox.state().playing(), 100);
            context.runOnClient(c -> c.gui.setScreen(dev.vibe.fabric.screen.HudEditor.create(null)));
            context.waitTicks(5);
            context.takeScreenshot("browser-hud-editor");
            context.runOnClient(c -> {
                c.gui.setScreen(null);
                browser.hud.options().getFirst().set("Whole Page");
            });
            context.waitFor(c -> !firefox.picture.video(), 100);
            context.waitTicks(20);
            context.takeScreenshot("browser-hud-page");
            context.runOnClient(c -> browser.hud.options().getFirst().set("Video"));
            if (Boolean.getBoolean("vibe.browserOnline")) online(context, browser);
        }

        // Everything is back after a restart
        int tabs = firefox.state().tabs().size();
        context.runOnClient(c -> firefox.stop(true));
        cookies.clear();
        context.runOnClient(c -> VibeFabric.openModuleScreen(module, null));
        context.waitFor(c -> firefox.state().ready() && firefox.state().tabs().size() == tabs, 2400);
        context.runOnClient(c -> firefox.send("open", "url", base + "/second", "tab", true));
        title(context, firefox, "second"::equals);
        expect(cookies.stream().anyMatch(line -> line.contains("vibe=kept")), "The cookie is gone: " + cookies);
        context.waitTicks(20);
        context.takeScreenshot("browser-restored");
        context.runOnClient(c -> {
            firefox.stop(true);
            c.gui.setScreen(null);
        });
        VibeFabric.LOGGER.info("Probe browser passed");
    }

    private static void online(ClientGameTestContext context, BrowserExtension browser) {
        var firefox = browser.firefox();
        String[][] sites = {{"youtube", BrowserExtension.HOME}, {"watch", "https://www.youtube.com/watch?v=aqz-KE-bpKQ"},
                {"twitch", "https://www.twitch.tv/directory"}, {"netflix", "https://www.netflix.com/login"}};
        for (String[] site : sites) {
            context.runOnClient(c -> browser.openLink(URI.create(site[1])));
            context.waitTicks(260);
            context.takeScreenshot("browser-online-" + site[0]);
            VibeFabric.LOGGER.info("Probe browser online {}: {}", site[0], firefox.state());
        }
    }

    private static Object field(Object owner, String name) {
        try {
            var field = owner.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return field.get(owner);
        } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }

    private static void click(ClientGameTestContext context, BrowserScreen screen, double x, double y, int button) {
        context.waitTicks(2);
        context.runOnClient(c -> {
            double px = (float)field(screen, "pageX") + x * (float)field(screen, "pageW"), py = (float)field(screen, "pageY") + y * (float)field(screen, "pageH");
            var event = new MouseButtonEvent(px, py, new MouseButtonInfo(button == 2 ? 3 : 1, 0));
            expect(screen.mouseClicked(event, false), "The page took no click");
            screen.mouseReleased(event);
        });
    }

    private static void key(ClientGameTestContext context, BrowserScreen screen, int key, int code, int modifiers) {
        context.runOnClient(c -> screen.keyPressed(new KeyEvent(key, code, modifiers, false)));
        context.waitTicks(2);
    }

    private static void title(ClientGameTestContext context, Firefox firefox, Predicate<String> wanted) {
        try {
            context.waitFor(c -> firefox.state().tab() != null && wanted.test(firefox.state().tab().title()), 400);
        } catch (AssertionError error) {
            context.takeScreenshot("browser-failed");
            throw new AssertionError("The page is " + firefox.state(), error);
        }
    }

    private static void expect(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
