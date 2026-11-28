package dev.vibe.core;

import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.lang.management.ManagementFactory;
import java.lang.reflect.Method;
import java.net.SocketAddress;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.Channels;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Discord Rich Presence for Vibe. Opens the local Discord IPC socket, reports
 * the current game (SkyWars / BedWars when the server sidebar says so), the
 * enabled module count and the client website. Every failure is non-fatal:
 * Minecraft keeps running without Discord.
 */
public final class DiscordPresence {
    public static final String CLIENT_ID = "1576211302928621670";
    public static final String WEBSITE = "https://skidderclub.xyz";
    private static final Logger LOG = LogManager.getLogger("Vibe");
    private static final int HANDSHAKE = 0;
    private static final int FRAME = 1;
    private static final int CLOSE = 2;
    private static final int PING = 3;
    private static final int PONG = 4;
    private static final Gson GSON = new Gson();
    private static final long SEND_INTERVAL = 15000L;
    private static final long RETRY_INTERVAL = 30000L;
    private static final long READY_TIMEOUT = 3000L;
    private static final long WRITE_TIMEOUT = 2000L;
    private static final DiscordPresence INSTANCE = new DiscordPresence();
    private final long started = System.currentTimeMillis() / 1000L;
    private volatile Object writeLock = new Object();
    private volatile InputStream input;
    private volatile OutputStream output;
    private volatile int generation;
    private volatile String details = "In the menus";
    private volatile String state = "0/0 modules enabled · skidderclub.xyz";
    private volatile boolean running;
    private volatile boolean stopping;
    private volatile boolean connected;
    private volatile boolean ready;
    private volatile boolean failureLogged;
    private volatile boolean dirty;
    private volatile long lastSend;
    private volatile long lastFrameAt;
    private volatile long lastGameCheck;
    private Thread worker;
    private Thread reader;

    private DiscordPresence() {
    }

    /** Starts connecting in the background; safe to call more than once. */
    public static synchronized void start() {
        if (INSTANCE.running) return;
        INSTANCE.running = true;
        INSTANCE.dirty = true;
        INSTANCE.worker = new Thread(INSTANCE::loop, "Vibe-DiscordRPC");
        INSTANCE.worker.setDaemon(true);
        INSTANCE.worker.start();
        Runtime.getRuntime().addShutdownHook(new Thread(INSTANCE::stop, "Vibe-DiscordRPC-Stop"));
    }

    /** Called once per client tick; throttled internally and never blocks. */
    public static void tick() {
        if (!INSTANCE.running) return;
        long now = System.currentTimeMillis();
        if (now - INSTANCE.lastGameCheck < 5000L) return;
        INSTANCE.lastGameCheck = now;
        String next = currentDetails(Minecraft.getMinecraft());
        int[] modules = moduleCounts();
        String nextState = modules[0] + "/" + modules[1] + " modules enabled · skidderclub.xyz";
        boolean changed = false;
        if (!next.equals(INSTANCE.details)) {
            INSTANCE.details = next;
            changed = true;
        }
        if (!nextState.equals(INSTANCE.state)) {
            INSTANCE.state = nextState;
            changed = true;
        }
        if (changed) INSTANCE.dirty = true;
    }

    private static int[] moduleCounts() {
        dev.vibe.Vibe vibe = dev.vibe.Vibe.getInstance();
        if (vibe == null || vibe.getModuleManager() == null) return new int[]{0, 0};
        int enabled = 0;
        int total = 0;
        for (dev.vibe.module.Module module : vibe.getModuleManager().getModules()) {
            total++;
            if (module.isEnabled()) enabled++;
        }
        return new int[]{enabled, total};
    }

    private static String currentDetails(Minecraft minecraft) {
        if (minecraft == null || minecraft.theWorld == null || minecraft.thePlayer == null) return "In the menus";
        String game;
        switch (dev.vibe.features.ServerGameMode.current()) {
            case BEDWARS:
                game = "Playing BedWars";
                break;
            case SKYWARS:
            case SKYWARS_TEAMS:
                game = "Playing SkyWars";
                break;
            default:
                game = "Playing Minecraft";
        }
        String server = visibleServer(minecraft);
        return server == null ? game : game + " on " + server;
    }

    private static String visibleServer(Minecraft minecraft) {
        dev.vibe.module.impl.client.DiscordRpcModule module =
                dev.vibe.Vibe.getInstance() == null || dev.vibe.Vibe.getInstance().getModuleManager() == null ? null
                        : dev.vibe.Vibe.getInstance().getModuleManager().getModule(
                                dev.vibe.module.impl.client.DiscordRpcModule.class);
        if (module == null || !module.showServer()) return null;
        if (minecraft.isIntegratedServerRunning()) return "Singleplayer";
        net.minecraft.client.multiplayer.ServerData data = minecraft.getCurrentServerData();
        return data == null || data.serverIP == null ? null : visibleHost(data.serverIP);
    }

    /**
     * Proxy relays and raw addresses stay private. LiquidProxy hands out
     * {@code xxxx.<region>.liquidproxy.net} hostnames and fisproxy uses
     * {@code xxxx.fisx.uk}; the region segment changes per node, so only the
     * registrable suffix is matched.
     */
    static String visibleHost(String address) {
        String host = address.trim().toLowerCase(Locale.ROOT);
        if (host.startsWith("[")) {
            int end = host.indexOf(']');
            if (end < 0) return null;
            host = host.substring(1, end);
        } else {
            int colon = host.indexOf(':');
            if (colon > 0) host = host.substring(0, colon);
        }
        if (host.isEmpty() || host.indexOf(':') >= 0) return null;
        if (host.matches("[0-9.]+")) return null;
        if (isProxyHost(host)) return null;
        if (host.equals("localhost") || host.endsWith(".local")) return null;
        return host;
    }

    private static boolean isProxyHost(String host) {
        return host.equals("liquidproxy.net") || host.endsWith(".liquidproxy.net")
                || host.equals("fisx.uk") || host.endsWith(".fisx.uk");
    }

    private void loop() {
        while (running && !stopping) {
            try {
                if (!connected) {
                    connect();
                    int session = generation;
                    ready = false;
                    startReader(session);
                    send(HANDSHAKE, "{\"v\":1,\"client_id\":\"" + CLIENT_ID + "\"}");
                    long deadline = System.currentTimeMillis() + READY_TIMEOUT;
                    while (running && !stopping && connected && session == generation && !ready
                            && System.currentTimeMillis() < deadline) Thread.sleep(50L);
                    if (!ready) throw new IOException("Discord did not answer the handshake");
                    sendActivity();
                    LOG.info("Discord RPC connected");
                    failureLogged = false;
                } else if (dirty || System.currentTimeMillis() - lastSend >= SEND_INTERVAL) {
                    sendActivity();
                }
                Thread.sleep(1000L);
            } catch (InterruptedException interrupted) {
                return;
            } catch (Exception failure) {
                close();
                if (!failureLogged) {
                    LOG.warn("Discord RPC unavailable: {}", failure.toString());
                    failureLogged = true;
                }
                sleep(RETRY_INTERVAL);
            }
        }
    }

    private void sendActivity() throws IOException {
        if (stopping) return;
        Map<String, Object> activity = new LinkedHashMap<String, Object>();
        activity.put("details", details);
        activity.put("state", state);
        Map<String, Object> timestamps = new LinkedHashMap<String, Object>();
        timestamps.put("start", started);
        activity.put("timestamps", timestamps);
        Map<String, Object> button = new LinkedHashMap<String, Object>();
        button.put("label", "Website");
        button.put("url", WEBSITE);
        List<Object> buttons = new ArrayList<Object>();
        buttons.add(button);
        activity.put("buttons", buttons);
        activity.put("instance", false);
        Map<String, Object> args = new LinkedHashMap<String, Object>();
        args.put("pid", pid());
        args.put("activity", activity);
        Map<String, Object> payload = new LinkedHashMap<String, Object>();
        payload.put("cmd", "SET_ACTIVITY");
        payload.put("args", args);
        payload.put("nonce", UUID.randomUUID().toString());
        send(FRAME, GSON.toJson(payload));
        lastSend = System.currentTimeMillis();
        dirty = false;
    }

    private void startReader(final int session) {
        final InputStream stream = input;
        reader = new Thread(() -> {
            try {
                while (running && !stopping && connected && session == generation) {
                    int opcode = readInt(stream);
                    int length = readInt(stream);
                    if (length < 0 || length > 1 << 20) throw new IOException("Invalid RPC frame");
                    byte[] data = new byte[length];
                    readFully(stream, data);
                    lastFrameAt = System.currentTimeMillis();
                    String text = new String(data, StandardCharsets.UTF_8);
                    if (opcode == PING) send(PONG, text);
                    else if (text.contains("\"evt\":\"READY\"")) ready = true;
                    else if (text.contains("\"evt\":\"ERROR\"")) LOG.warn("Discord RPC error: {}", text);
                    if (opcode == CLOSE) break;
                }
            } catch (Exception ignored) {
                // Discord closed the pipe or was restarted.
            } finally {
                if (running && !stopping && session == generation) {
                    connected = false;
                    close();
                }
            }
        }, "Vibe-DiscordRPC-Reader");
        reader.setDaemon(true);
        reader.start();
    }

    private void connect() throws Exception {
        if (System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win")) {
            for (int index = 0; index < 10; index++) {
                try {
                    RandomAccessFile pipe = new RandomAccessFile("\\\\.\\pipe\\discord-ipc-" + index, "rw");
                    install(new PipeInput(pipe), new PipeOutput(pipe));
                    return;
                } catch (IOException ignored) {
                    // Try the next Discord client slot.
                }
            }
            throw new IOException("Discord IPC pipe not found");
        }
        Exception last = null;
        for (String directory : unixDirectories()) {
            for (int index = 0; index < 10; index++) {
                try {
                    SocketChannel channel = openUnix(directory + "/discord-ipc-" + index);
                    install(Channels.newInputStream(channel), Channels.newOutputStream(channel));
                    return;
                } catch (Exception failure) {
                    last = failure;
                }
            }
        }
        throw last == null ? new IOException("Discord IPC socket not found") : last;
    }

    private void install(InputStream in, OutputStream out) {
        input = in;
        output = out;
        writeLock = new Object();
        generation++;
        connected = true;
    }

    private static List<String> unixDirectories() {
        List<String> directories = new ArrayList<String>();
        String env = System.getenv("XDG_RUNTIME_DIR");
        if (env != null) directories.add(env);
        env = System.getenv("TMPDIR");
        if (env != null) directories.add(env.endsWith("/") ? env.substring(0, env.length() - 1) : env);
        directories.add(System.getProperty("java.io.tmpdir", "/tmp"));
        directories.addAll(Arrays.asList("/tmp", "/var/tmp"));
        return directories;
    }

    /** Java 8 has no Unix socket API; Java 16+ exposes one through reflection-free calls. */
    private static SocketChannel openUnix(String path) throws Exception {
        Class<?> addressType = Class.forName("java.net.UnixDomainSocketAddress");
        Method of = addressType.getMethod("of", String.class);
        Object address = of.invoke(null, path);
        return SocketChannel.open((SocketAddress) address);
    }

    /**
     * Writes on a helper thread so a Discord pipe that stopped reading can
     * never wedge the RPC worker forever; a timeout closes and reconnects.
     */
    private void send(final int opcode, final String json) throws IOException {
        final OutputStream stream = output;
        final Object lock = writeLock;
        if (stream == null) throw new IOException("Discord IPC is closed");
        byte[] data = json.getBytes(StandardCharsets.UTF_8);
        ByteBuffer header = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN);
        header.putInt(opcode).putInt(data.length);
        final byte[] frame = new byte[8 + data.length];
        System.arraycopy(header.array(), 0, frame, 0, 8);
        System.arraycopy(data, 0, frame, 8, data.length);
        Thread sender = new Thread(() -> {
            try {
                synchronized (lock) {
                    stream.write(frame);
                    stream.flush();
                }
            } catch (IOException ignored) {
            }
        }, "Vibe-DiscordRPC-Send");
        sender.setDaemon(true);
        sender.start();
        try {
            sender.join(WRITE_TIMEOUT);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IOException("Discord IPC write interrupted");
        }
        if (sender.isAlive()) throw new IOException("Discord IPC write timed out");
    }

    private static int readInt(InputStream stream) throws IOException {
        byte[] bytes = new byte[4];
        readFully(stream, bytes);
        return ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getInt();
    }

    private static void readFully(InputStream stream, byte[] target) throws IOException {
        int offset = 0;
        while (offset < target.length) {
            int read = stream.read(target, offset, target.length - offset);
            if (read < 0) throw new IOException("Discord IPC closed");
            offset += read;
        }
    }

    private void close() {
        connected = false;
        ready = false;
        OutputStream out = output;
        InputStream in = input;
        output = null;
        input = null;
        try {
            if (out != null) out.close();
        } catch (IOException ignored) {
        }
        try {
            if (in != null) in.close();
        } catch (IOException ignored) {
        }
    }

    private void stop() {
        if (stopping) return;
        stopping = true;
        running = false;
        if (connected) {
            // Clear the card before the pipe disappears; otherwise Discord can
            // keep showing the last "Playing ..." activity after the game closed.
            clearActivity();
            try {
                send(CLOSE, "{\"code\":1000,\"message\":\"Vibe shutting down\"}");
                Thread.sleep(150L);
            } catch (Exception ignored) {
            }
        }
        close();
        Thread reading = reader;
        if (reading != null) reading.interrupt();
        Thread working = worker;
        if (working != null) working.interrupt();
    }

    /** Sends SET_ACTIVITY with a null activity, which removes Vibe's card. */
    private void clearActivity() {
        try {
            send(FRAME, "{\"cmd\":\"SET_ACTIVITY\",\"args\":{\"pid\":" + pid()
                    + ",\"activity\":null},\"nonce\":\"" + UUID.randomUUID() + "\"}");
        } catch (Exception ignored) {
        }
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    private static long pid() {
        try {
            Method pid = Class.forName("java.lang.ProcessHandle").getMethod("pid");
            Object handle = Class.forName("java.lang.ProcessHandle").getMethod("current").invoke(null);
            return ((Number) pid.invoke(handle)).longValue();
        } catch (Exception ignored) {
            String name = ManagementFactory.getRuntimeMXBean().getName();
            int at = name.indexOf('@');
            try {
                return Long.parseLong(at < 0 ? name : name.substring(0, at));
            } catch (NumberFormatException invalid) {
                return 0L;
            }
        }
    }

    /** RandomAccessFile-backed streams for the Windows Discord named pipe. */
    private static final class PipeInput extends InputStream {
        private final RandomAccessFile file;

        private PipeInput(RandomAccessFile file) {
            this.file = file;
        }

        @Override
        public int read() throws IOException {
            return file.read();
        }

        @Override
        public int read(byte[] buffer, int offset, int length) throws IOException {
            return file.read(buffer, offset, length);
        }

        @Override
        public void close() throws IOException {
            file.close();
        }
    }

    private static final class PipeOutput extends OutputStream {
        private final RandomAccessFile file;

        private PipeOutput(RandomAccessFile file) {
            this.file = file;
        }

        @Override
        public void write(int value) throws IOException {
            file.write(value);
        }

        @Override
        public void write(byte[] buffer, int offset, int length) throws IOException {
            file.write(buffer, offset, length);
        }

        @Override
        public void close() throws IOException {
            file.close();
        }
    }
}
