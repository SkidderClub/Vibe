package dev.vibe.extension.browser;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.vibe.fabric.VibeFabric;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/** A Firefox without a window, and the connection to it. */
final class Firefox {
    enum Phase { MISSING, INSTALLING, STARTING, RUNNING, FAILED, STOPPED }

    record Tab(String title, String url, boolean loading, boolean sound, boolean muted) { }
    record State(boolean ready, String ublock, int selected, boolean back, boolean forward, List<Tab> tabs, boolean video, boolean playing, boolean fullscreen) {
        static final State NONE = new State(false, "", 0, false, false, List.of(), false, false, false);
        Tab tab() { return selected >= 0 && selected < tabs.size() ? tabs.get(selected) : null; }
    }
    record Item(String label, boolean enabled, boolean selected) { }
    record Menu(float x, float y, List<Item> items) { }

    interface Listener {
        void menu(Menu menu);
        void clipboard(String text);
        void notice(String title, String text);
        void ready();
    }

    private static final int JSON = 1, FRAME = 2, LARGEST = 1 << 27;
    final Picture picture = new Picture();
    private final FirefoxInstall install;
    private final Listener listener;
    private volatile Phase phase;
    private volatile State state = State.NONE;
    private volatile String step = "", error = "";
    private volatile float progress;
    private volatile Thread worker;
    private volatile Process process;
    private volatile Socket socket;
    private volatile LinkedBlockingQueue<String> outgoing = new LinkedBlockingQueue<>();

    Firefox(Path directory, Listener listener) {
        install = new FirefoxInstall(directory);
        this.listener = listener;
        phase = install.installed() == null ? Phase.MISSING : Phase.STOPPED;
    }

    Phase phase() { return phase; }
    State state() { return state; }
    String step() { return step; }
    String error() { return error; }
    float progress() { return progress; }
    boolean running() { return phase == Phase.RUNNING; }

    /** Starts Firefox, and downloads it first when {@code download} allows that. Does nothing while it already runs. */
    synchronized void start(boolean download) {
        if (phase == Phase.INSTALLING || phase == Phase.STARTING || phase == Phase.RUNNING) return;
        String version = install.installed();
        if (version == null && !download) {
            phase = Phase.MISSING;
            return;
        }
        phase = version == null ? Phase.INSTALLING : Phase.STARTING;
        error = "";
        state = State.NONE;
        progress = 0;
        outgoing = new LinkedBlockingQueue<>();
        var previous = worker;
        worker = Thread.ofPlatform().daemon().name("Vibe browser").start(() -> {
            // The last Firefox still holds the profile until it is gone.
            if (previous != null) try { previous.join(); } catch (InterruptedException stopped) { return; }
            run(version);
        });
    }

    private void run(String installed) {
        try {
            String version = installed;
            if (version == null) {
                version = install.newest();
                install.install(version, (label, part) -> {
                    step = label;
                    progress = part;
                });
                phase = Phase.STARTING;
            }
            install.clean(version);
            install.prepare(version);
            connect(version);
        } catch (InterruptedException stopped) {
            phase = Phase.STOPPED;
        } catch (Exception problem) {
            if (phase != Phase.STOPPED) {
                VibeFabric.LOGGER.warn("Vibe Browser failed", problem);
                error = problem.getMessage() == null ? problem.toString() : problem.getMessage();
                phase = Phase.FAILED;
            }
        } finally {
            state = State.NONE;
            close();
        }
    }

    private void connect(String version) throws IOException, InterruptedException {
        byte[] secret = new byte[24];
        new SecureRandom().nextBytes(secret);
        String token = HexFormat.of().formatHex(secret);
        try (var server = new ServerSocket(0, 4, InetAddress.getByAddress(new byte[] {127, 0, 0, 1}))) {
            var command = new ProcessBuilder(install.program(version).toString(), "--headless", "--no-remote", "--wait-for-browser",
                    "--profile", install.profile().toString());
            var environment = command.environment();
            environment.put("VIBE_BROWSER_PORT", Integer.toString(server.getLocalPort()));
            environment.put("VIBE_BROWSER_TOKEN", token);
            environment.put("MOZ_CRASHREPORTER_DISABLE", "1");
            environment.put("MOZ_HEADLESS_WIDTH", "1920");
            environment.put("MOZ_HEADLESS_HEIGHT", "1200");
            var log = install.profile().resolveSibling("firefox.log").toFile();
            process = command.redirectErrorStream(true).redirectOutput(log).start();
            server.setSoTimeout(500);
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(90);
            while (true) {
                if (Thread.interrupted() || phase == Phase.STOPPED) throw new InterruptedException();
                Socket client;
                try { client = server.accept(); }
                catch (java.net.SocketTimeoutException waiting) {
                    if (!process.isAlive() && FirefoxInstall.Os.current() != FirefoxInstall.Os.WINDOWS)
                        throw new IOException("Firefox closed right away. Is Vibe Browser open in another Minecraft?");
                    if (System.nanoTime() > deadline) throw new IOException("Firefox did not start. Is Vibe Browser open in another Minecraft?");
                    continue;
                }
                var input = new DataInputStream(new BufferedInputStream(client.getInputStream(), 1 << 18));
                client.setSoTimeout(5000);
                // Anything else on this computer may connect as well, but it does not know the token.
                if (input.readByte() != JSON || !token.equals(greeting(input))) {
                    client.close();
                    continue;
                }
                client.setSoTimeout(0);
                client.setTcpNoDelay(true);
                socket = client;
                break;
            }
            server.close();
            var queue = outgoing;
            var target = socket;
            Thread.ofVirtual().name("Vibe browser input").start(() -> write(target, queue));
            synchronized (this) {
                if (phase == Phase.STOPPED) return;
                phase = Phase.RUNNING;
            }
            Thread.ofVirtual().name("Vibe browser update").start(() -> update(version));
            read(new DataInputStream(new BufferedInputStream(socket.getInputStream(), 1 << 18)));
        }
    }

    /** Looks for a safer Firefox once a day. The next start uses it. */
    private void update(String version) {
        var checked = install.profile().resolveSibling("checked");
        try {
            if (Files.exists(checked) && Files.getLastModifiedTime(checked).toMillis() > System.currentTimeMillis() - TimeUnit.DAYS.toMillis(1)) return;
            Files.writeString(checked, version);
            String newest = install.newest();
            if (FirefoxInstall.compare(newest, version) > 0) install.install(newest, (label, part) -> { });
        } catch (IOException | InterruptedException problem) { VibeFabric.LOGGER.warn("Could not update Firefox for Vibe Browser", problem); }
    }

    private static String greeting(DataInputStream input) throws IOException {
        int length = input.readInt();
        if (length < 2 || length > 1024) return "";
        var message = JsonParser.parseString(new String(input.readNBytes(length), StandardCharsets.UTF_8)).getAsJsonObject();
        return message.has("token") ? message.get("token").getAsString() : "";
    }

    private void read(DataInputStream input) throws IOException {
        boolean ready = false;
        while (true) {
            int type = input.read();
            if (type < 0) {
                if (phase != Phase.STOPPED) throw new IOException("Firefox closed");
                return;
            }
            int length = input.readInt();
            if (length < 0 || length > LARGEST) throw new IOException("Firefox sent something unknown");
            if (type == FRAME) {
                picture.receive(input, length);
                continue;
            }
            byte[] data = input.readNBytes(length);
            if (type != JSON) continue;
            var message = JsonParser.parseString(new String(data, StandardCharsets.UTF_8)).getAsJsonObject();
            switch (message.get("type").getAsString()) {
                case "state" -> {
                    var tabs = new ArrayList<Tab>();
                    for (var entry : message.getAsJsonArray("tabs")) {
                        var tab = entry.getAsJsonObject();
                        tabs.add(new Tab(text(tab, "title"), text(tab, "url"), flag(tab, "loading"), flag(tab, "sound"), flag(tab, "muted")));
                    }
                    state = new State(flag(message, "ready"), text(message, "ublock"), message.get("selected").getAsInt(), flag(message, "back"),
                            flag(message, "forward"), List.copyOf(tabs), flag(message, "video"), flag(message, "playing"), flag(message, "fullscreen"));
                    if (!ready && state.ready()) {
                        ready = true;
                        listener.ready();
                    }
                }
                case "menu" -> {
                    var items = new ArrayList<Item>();
                    for (var entry : message.getAsJsonArray("items")) {
                        var item = entry.getAsJsonObject();
                        items.add(new Item(text(item, "label"), flag(item, "enabled"), flag(item, "selected")));
                    }
                    listener.menu(items.isEmpty() ? null : new Menu(message.get("x").getAsFloat(), message.get("y").getAsFloat(), items));
                }
                case "clipboard" -> listener.clipboard(text(message, "text"));
                case "notice" -> listener.notice(text(message, "title"), text(message, "text"));
                default -> { }
            }
        }
    }

    private static String text(JsonObject message, String key) { return message.has(key) ? message.get(key).getAsString() : ""; }
    private static boolean flag(JsonObject message, String key) { return message.has(key) && message.get(key).getAsBoolean(); }

    private static void write(Socket socket, LinkedBlockingQueue<String> queue) {
        try {
            var output = socket.getOutputStream();
            while (!socket.isClosed()) {
                String line = queue.poll(1, TimeUnit.SECONDS);
                if (line != null) output.write((line + "\n").getBytes(StandardCharsets.UTF_8));
            }
        } catch (IOException | InterruptedException closed) { /* The reader notices it too. */ }
    }

    /** Sends a command with pairs of names and values. */
    void send(String type, Object... values) {
        if (phase != Phase.RUNNING) return;
        var message = new JsonObject();
        message.addProperty("type", type);
        for (int i = 0; i < values.length; i += 2) {
            String key = (String)values[i];
            switch (values[i + 1]) {
                case Number number -> message.addProperty(key, number);
                case Boolean flag -> message.addProperty(key, flag);
                case Object other -> message.addProperty(key, other.toString());
            }
        }
        outgoing.add(message.toString());
    }

    /** Lets Firefox save its tabs and cookies, then ends it. */
    synchronized void stop(boolean wait) {
        send("quit");
        phase = phase == Phase.MISSING ? Phase.MISSING : Phase.STOPPED;
        var current = process;
        var thread = worker;
        if (thread != null && current == null) thread.interrupt();
        if (current != null && wait) {
            try {
                if (!current.waitFor(5, TimeUnit.SECONDS)) current.destroy();
            } catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
        }
    }

    private void close() {
        var client = socket;
        socket = null;
        // Firefox also ends itself as soon as this connection is gone.
        if (client != null) try { client.close(); } catch (IOException ignored) { }
        var current = process;
        process = null;
        if (current == null) return;
        try {
            if (!current.waitFor(8, TimeUnit.SECONDS)) current.destroy();
        } catch (InterruptedException interrupted) { current.destroy(); }
    }
}
