package dev.vibe.core;

import com.google.gson.Gson;
import com.sun.jna.Library;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.WString;
import com.sun.jna.ptr.IntByReference;
import dev.vibe.Vibe;
import dev.vibe.module.impl.client.DiscordRpcModule;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.management.ManagementFactory;
import java.lang.reflect.Method;
import java.net.IDN;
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
 * Discord Rich Presence for Vibe. Talks to the local Discord IPC endpoint,
 * reports the current game (SkyWars / BedWars when the server sidebar says
 * so), the enabled module count and where to grab the client and its configs.
 *
 * <p>Windows named pipes opened through java.io are synchronous handles: a
 * pending read blocks writes, which deadlocks the Discord handshake. The
 * Windows transport therefore uses JNA's CreateFileW/PeekNamedPipe and polls
 * with a single thread, so a read is never pending while a frame is written.
 * Unix sockets allow concurrent read/write, but the same poll loop is used.</p>
 */
public final class DiscordPresence {
    public static final String CLIENT_ID = "1576211302928621670";
    public static final String WEBSITE = "https://skidderclub.xyz";
    /** Shared configs are published outside the website, so the button links the repo directly. */
    public static final String CONFIG_REPOSITORY = "https://github.com/SkidderClub/VibeConfig";
    private static final Logger LOG = LogManager.getLogger("Vibe");
    private static final String HANDSHAKE_JSON = "{\"v\":1,\"client_id\":\"" + CLIENT_ID + "\"}";
    private static final int HANDSHAKE = 0;
    private static final int FRAME = 1;
    private static final int CLOSE = 2;
    private static final int PING = 3;
    private static final int PONG = 4;
    private static final Gson GSON = new Gson();
    private static final long SEND_INTERVAL = 15000L;
    private static final long RETRY_INTERVAL = 30000L;
    private static final long HANDSHAKE_RETRY = 3000L;
    private static final DiscordPresence INSTANCE = new DiscordPresence();
    private final long started = System.currentTimeMillis() / 1000L;
    private volatile Activity activity;
    private volatile boolean stopping;
    private boolean ready;
    private boolean failureLogged;
    private long lastGameCheck;
    private Thread worker;

    private DiscordPresence() {
    }

    /** Stops reporting immediately. The worker owns the IPC disconnect and clear message. */
    public static void disable() {
        INSTANCE.updateActivity(null);
    }

    /** Starts reporting after the profile has been restored and only while the module is enabled. */
    public static void tick() {
        Vibe vibe = Vibe.getInstance();
        DiscordRpcModule module = vibe == null || vibe.getModuleManager() == null ? null
                : vibe.getModuleManager().getModule(DiscordRpcModule.class);
        if (module == null || !module.isEnabled()) {
            disable();
            return;
        }
        boolean showServer = module.showServer();
        Activity previous = INSTANCE.activity;
        long now = System.currentTimeMillis();
        if (previous != null && previous.showServer == showServer && now - INSTANCE.lastGameCheck < 5000L) return;
        INSTANCE.lastGameCheck = now;
        String details = currentDetails(Minecraft.getMinecraft(), showServer);
        int[] modules = moduleCounts(vibe);
        String nextState = modules[0] + "/" + modules[1] + " modules enabled · skidderclub.xyz";
        if (previous == null || previous.showServer != showServer || !previous.details.equals(details)
                || !previous.state.equals(nextState)) {
            INSTANCE.updateActivity(new Activity(details, nextState, showServer));
        }
    }

    private synchronized void updateActivity(Activity next) {
        if (stopping || activity == next) return;
        boolean toggled = (activity == null) != (next == null);
        activity = next;
        if (next != null && worker == null) {
            worker = new Thread(this::loop, "Vibe-DiscordRPC");
            worker.setDaemon(true);
            Runtime.getRuntime().addShutdownHook(new Thread(this::stop, "Vibe-DiscordRPC-Stop"));
            worker.start();
        }
        if (toggled) notifyAll();
    }

    private static int[] moduleCounts(Vibe vibe) {
        int enabled = 0;
        int total = 0;
        for (dev.vibe.module.Module module : vibe.getModuleManager().getModules()) {
            total++;
            if (module.isEnabled()) enabled++;
        }
        return new int[]{enabled, total};
    }

    private static String currentDetails(Minecraft minecraft, boolean showServer) {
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
        String server = showServer ? visibleServer(minecraft) : null;
        return server == null ? game : game + " on " + server;
    }

    private static String visibleServer(Minecraft minecraft) {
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
        String host = address.trim();
        if (host.startsWith("[")) return null;
        int colon = host.indexOf(':');
        if (colon >= 0) {
            if (!host.substring(colon + 1).matches("[0-9]{1,5}")) return null;
            host = host.substring(0, colon);
        }
        try {
            host = IDN.toASCII(host, IDN.USE_STD3_ASCII_RULES).toLowerCase(Locale.ROOT);
        } catch (IllegalArgumentException invalid) {
            return null;
        }
        if (host.endsWith(".")) host = host.substring(0, host.length() - 1);
        if (host.indexOf('.') < 0 || host.length() > 253 || host.matches("[0-9.]+")) return null;
        if (isProxyHost(host)) return null;
        if (host.endsWith(".localhost") || host.endsWith(".local")) return null;
        return host;
    }

    private static boolean isProxyHost(String host) {
        return host.equals("liquidproxy.net") || host.endsWith(".liquidproxy.net")
                || host.equals("fisx.uk") || host.endsWith(".fisx.uk");
    }

    private void loop() {
        try {
            while (awaitActivity()) {
                boolean failed = false;
                try (Transport connection = openTransport()) {
                    runConnection(connection);
                } catch (InterruptedException interrupted) {
                    throw interrupted;
                } catch (Exception | LinkageError failure) {
                    failed = true;
                    if (activity != null && !stopping && !failureLogged) {
                        LOG.warn("Discord RPC unavailable: {}", failure.toString());
                        failureLogged = true;
                    }
                }
                if (failed) awaitRetry();
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    private synchronized boolean awaitActivity() throws InterruptedException {
        while (activity == null && !stopping) wait();
        return !stopping;
    }

    private synchronized void awaitRetry() throws InterruptedException {
        if (activity != null && !stopping) wait(RETRY_INTERVAL);
    }

    private void runConnection(Transport connection) throws IOException, InterruptedException {
        ready = false;
        Activity sent = null;
        ByteArrayOutputStream inbox = new ByteArrayOutputStream();
        long handshakeAt = 0L, lastSend = 0L;
        Activity next;
        while (!stopping && (next = activity) != null) {
            int available = connection.available();
            if (available < 0) throw new IOException("Discord IPC closed");
            if (available > 0) {
                byte[] chunk = new byte[Math.min(available, 8192)];
                int read = connection.read(chunk);
                if (read <= 0) throw new IOException("Discord IPC closed");
                inbox.write(chunk, 0, read);
            }
            drain(connection, inbox);
            long now = System.currentTimeMillis();
            if (!ready) {
                if (now - handshakeAt >= HANDSHAKE_RETRY) {
                    connection.write(frame(HANDSHAKE, HANDSHAKE_JSON));
                    handshakeAt = now;
                }
            } else if (next == activity && (next != sent || now - lastSend >= SEND_INTERVAL)) {
                connection.write(frame(FRAME, activityJson(next)));
                lastSend = now;
                sent = next;
            }
            Thread.sleep(50L);
        }
        if (sent != null) {
            connection.write(frame(FRAME, "{\"cmd\":\"SET_ACTIVITY\",\"args\":{\"pid\":" + pid()
                    + ",\"activity\":null},\"nonce\":\"" + UUID.randomUUID() + "\"}"));
            connection.write(frame(CLOSE, "{\"code\":1000,\"message\":\"Vibe Discord Rich Presence stopped\"}"));
        }
    }

    /** Reads every complete frame buffered so far and answers Discord pings. */
    private void drain(Transport connection, ByteArrayOutputStream inbox) throws IOException {
        while (true) {
            byte[] data = inbox.toByteArray();
            if (data.length < 8) return;
            ByteBuffer header = ByteBuffer.wrap(data, 0, 8).order(ByteOrder.LITTLE_ENDIAN);
            int opcode = header.getInt();
            int length = header.getInt();
            if (length < 0 || length > 1 << 20) throw new IOException("Invalid Discord frame");
            if (data.length < 8 + length) return;
            String text = new String(data, 8, length, StandardCharsets.UTF_8);
            byte[] rest = Arrays.copyOfRange(data, 8 + length, data.length);
            inbox.reset();
            inbox.write(rest, 0, rest.length);
            if (opcode == PING) {
                connection.write(frame(PONG, text));
            } else if (opcode == CLOSE) {
                throw new IOException("Discord closed the IPC connection");
            } else if (text.contains("\"evt\":\"READY\"")) {
                if (!ready) LOG.info("Discord RPC connected");
                ready = true;
                failureLogged = false;
            } else if (text.contains("\"evt\":\"ERROR\"")) {
                LOG.warn("Discord RPC error: {}", text);
            }
        }
    }

    private String activityJson(Activity snapshot) {
        Map<String, Object> activity = new LinkedHashMap<String, Object>();
        activity.put("details", snapshot.details);
        activity.put("state", snapshot.state);
        Map<String, Object> timestamps = new LinkedHashMap<String, Object>();
        timestamps.put("start", started);
        activity.put("timestamps", timestamps);
        // Discord renders at most two buttons. A plain website link says nothing the client
        // download does not already say, so the first slot points at the config repository and
        // the second keeps the client download.
        Map<String, Object> config = new LinkedHashMap<String, Object>();
        config.put("label", "Download Config");
        config.put("url", CONFIG_REPOSITORY);
        Map<String, Object> download = new LinkedHashMap<String, Object>();
        download.put("label", "Download");
        download.put("url", WEBSITE + "/#download");
        List<Object> buttons = new ArrayList<Object>();
        buttons.add(config);
        buttons.add(download);
        activity.put("buttons", buttons);
        activity.put("instance", false);
        Map<String, Object> args = new LinkedHashMap<String, Object>();
        args.put("pid", pid());
        args.put("activity", activity);
        Map<String, Object> payload = new LinkedHashMap<String, Object>();
        payload.put("cmd", "SET_ACTIVITY");
        payload.put("args", args);
        payload.put("nonce", UUID.randomUUID().toString());
        return GSON.toJson(payload);
    }

    private static byte[] frame(int opcode, String json) {
        byte[] data = json.getBytes(StandardCharsets.UTF_8);
        ByteBuffer buffer = ByteBuffer.allocate(8 + data.length).order(ByteOrder.LITTLE_ENDIAN);
        buffer.putInt(opcode).putInt(data.length).put(data);
        return buffer.array();
    }

    private static Transport openTransport() throws Exception {
        if (System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win")) {
            for (int index = 0; index < 10; index++) {
                Pointer handle = WinPipe.open("\\\\.\\pipe\\discord-ipc-" + index);
                if (handle != null) return new WinPipe(handle);
            }
            throw new IOException("Discord IPC pipe not found");
        }
        Exception last = null;
        for (String directory : unixDirectories()) {
            for (int index = 0; index < 10; index++) {
                try {
                    SocketChannel channel = openUnix(directory + "/discord-ipc-" + index);
                    return new StreamPipe(Channels.newInputStream(channel), Channels.newOutputStream(channel));
                } catch (Exception failure) {
                    last = failure;
                }
            }
        }
        throw last == null ? new IOException("Discord IPC socket not found") : last;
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

    private void stop() {
        Thread current;
        synchronized (this) {
            stopping = true;
            current = worker;
            notifyAll();
        }
        try {
            if (current != null) current.join(350L);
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

    private static final class Activity {
        final String details, state;
        final boolean showServer;

        Activity(String details, String state, boolean showServer) {
            this.details = details;
            this.state = state;
            this.showServer = showServer;
        }
    }

    /** One Discord IPC endpoint, polled by the worker thread only. */
    private interface Transport extends AutoCloseable {
        /** Available bytes without blocking, or -1 when the peer closed. */
        int available() throws IOException;

        int read(byte[] buffer) throws IOException;

        void write(byte[] frame) throws IOException;

        void close();
    }

    /** Unix socket transport. */
    private static final class StreamPipe implements Transport {
        private final InputStream in;
        private final OutputStream out;

        private StreamPipe(InputStream in, OutputStream out) {
            this.in = in;
            this.out = out;
        }

        @Override
        public int available() throws IOException {
            return in.available();
        }

        @Override
        public int read(byte[] buffer) throws IOException {
            return in.read(buffer, 0, buffer.length);
        }

        @Override
        public void write(byte[] frame) throws IOException {
            out.write(frame);
            out.flush();
        }

        @Override
        public void close() {
            try {
                out.close();
            } catch (IOException ignored) {
            }
            try {
                in.close();
            } catch (IOException ignored) {
            }
        }
    }

    /** Windows named pipe transport through JNA, avoiding synchronous-read deadlocks. */
    private static final class WinPipe implements Transport {
        private static final int GENERIC_READ = 0x80000000;
        private static final int GENERIC_WRITE = 0x40000000;
        private static final int OPEN_EXISTING = 3;
        private static final int FILE_ATTRIBUTE_NORMAL = 0x80;
        private final Pointer handle;

        private WinPipe(Pointer handle) {
            this.handle = handle;
        }

        static Pointer open(String name) {
            try {
                Pointer handle = Kernel32.INSTANCE.CreateFileW(new WString(name), GENERIC_READ | GENERIC_WRITE, 0,
                        Pointer.NULL, OPEN_EXISTING, FILE_ATTRIBUTE_NORMAL, Pointer.NULL);
                long value = Pointer.nativeValue(handle);
                if (value == -1L || value == 0L) return null;
                return handle;
            } catch (Throwable unavailable) {
                // JNA is shipped with Minecraft; when it is missing the caller
                // logs one warning and the client keeps working without RPC.
                return null;
            }
        }

        @Override
        public int available() throws IOException {
            IntByReference available = new IntByReference();
            if (!Kernel32.INSTANCE.PeekNamedPipe(handle, Pointer.NULL, 0, null, available, null)) {
                return -1;
            }
            return available.getValue();
        }

        @Override
        public int read(byte[] buffer) throws IOException {
            IntByReference read = new IntByReference();
            if (!Kernel32.INSTANCE.ReadFile(handle, buffer, buffer.length, read, Pointer.NULL)) {
                throw new IOException("ReadFile failed: " + Kernel32.INSTANCE.GetLastError());
            }
            return read.getValue();
        }

        @Override
        public void write(byte[] frame) throws IOException {
            IntByReference written = new IntByReference();
            if (!Kernel32.INSTANCE.WriteFile(handle, frame, frame.length, written, Pointer.NULL)
                    || written.getValue() != frame.length) {
                throw new IOException("WriteFile failed: " + Kernel32.INSTANCE.GetLastError());
            }
        }

        @Override
        public void close() {
            Kernel32.INSTANCE.CloseHandle(handle);
        }

        private interface Kernel32 extends Library {
            Kernel32 INSTANCE = (Kernel32) Native.loadLibrary("kernel32", Kernel32.class);

            Pointer CreateFileW(WString name, int access, int share, Pointer security, int creation,
                                int attributes, Pointer template);

            boolean PeekNamedPipe(Pointer pipe, Pointer buffer, int length, IntByReference read,
                                  IntByReference available, IntByReference left);

            boolean ReadFile(Pointer pipe, byte[] buffer, int length, IntByReference read, Pointer overlapped);

            boolean WriteFile(Pointer pipe, byte[] buffer, int length, IntByReference written, Pointer overlapped);

            boolean CloseHandle(Pointer handle);

            int GetLastError();
        }
    }
}

