package dev.vibe.fabric.screen;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.BuilderSchematic;
import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Owns the loopback-only process and save behind the Singleplayer practice entry. */
public final class PracticeServer {
    static final String NAME = "Vibe Practice World";
    static final String HOST = "127.0.0.1";
    private static final String WORLD = "practice-world";
    private static final int MAX_DOWNLOAD_BYTES = 24 * 1024 * 1024;
    private static final HttpClient HTTP = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(15)).build();
    private static final List<Download> DOWNLOADS = List.of(
            new Download("fabric-server.jar", "https://meta.fabricmc.net/v2/versions/loader/26.4/0.20.1/2.0.1/server/jar",
                    "0abccb63b8da78d517ab06010790988e6d95f5a2b1f22fbca6c91fd2337f09ab"),
            new Download("mods/fabric-api-0.169.3+26.4.jar", "https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/0.169.3%2B26.4/fabric-api-0.169.3%2B26.4.jar",
                    "53b9c4db99453483854381d6147f1ae4865aed50c348a38c3108765e04cdf926"),
            new Download("mods/grimac-fabric-2.3.75-5a12216.jar", "https://cdn.modrinth.com/data/LJNGWSvH/versions/Nc7YSdvC/grimac-fabric-2.3.75-5a12216.jar",
                    "558c022af28653e2e0699fba4b22b8d568ed3f42c901da66869793ebaf0cb44d"),
            new Download("mods/fabric-carpet-26.4+v261209.jar", "https://cdn.modrinth.com/data/TQTTVgYE/versions/njLz4gX0/fabric-carpet-26.4%2Bv261209.jar",
                    "fee2a4e4671e6eb259698990bb52aa86ff0c9add2416f842146c9b6b595a79ba"));

    private static volatile PracticeServer active;
    static {
        Runtime.getRuntime().addShutdownHook(Thread.ofPlatform().name("Vibe practice shutdown").unstarted(PracticeServer::shutdown));
    }
    final CompletableFuture<Integer> ready = new CompletableFuture<>();
    private final Path directory;
    private final String username;
    private final Thread worker;
    private volatile Process process;
    private volatile boolean stopping;
    volatile String status = "Preparing the practice world…";
    private Screen returnScreen;
    private volatile String address;
    private boolean joined;

    private PracticeServer(Path directory, String username) {
        this.directory = directory;
        this.username = username;
        worker = Thread.ofVirtual().name("Vibe practice server").unstarted(this::run);
    }

    static Path directory() { return VibeFabric.DIRECTORY.resolve("practice").toAbsolutePath(); }

    static boolean hasAcceptedEula(Path directory) {
        try (var input = Files.newInputStream(directory.resolve("eula.txt"))) {
            var eula = new Properties();
            eula.load(input);
            return Boolean.parseBoolean(eula.getProperty("eula"));
        } catch (IOException | IllegalArgumentException ignored) {
            return false;
        }
    }

    static synchronized PracticeServer start(Path directory, String username) throws IOException {
        if (active != null) throw new IOException("The previous practice session is still closing. Try again shortly.");
        if (!username.matches("[A-Za-z0-9_]{1,16}")) throw new IOException("Select a valid Minecraft profile before starting.");
        active = new PracticeServer(directory, username);
        active.worker.start();
        return active;
    }

    void connecting(Screen parent, ServerData server) {
        returnScreen = parent;
        address = server.ip;
    }

    public static void tick(Minecraft client) {
        var running = active;
        if (running == null || running.address == null) return;
        if (client.level != null && client.getCurrentServer() != null
                && running.address.equals(client.getCurrentServer().ip)) running.joined = true;
        if (client.level == null && (client.gui.screen() == running.returnScreen
                || running.joined && client.getConnection() == null)) running.stop();
    }

    public static void disconnected(ServerData server) {
        var running = active;
        if (running != null && server != null && server.ip.equals(running.address)) running.stop();
    }

    public static void shutdown() {
        var running = active;
        if (running == null) return;
        running.stop();
        try {
            if (!running.worker.join(Duration.ofSeconds(8)) && running.process != null) running.process.destroy();
        } catch (InterruptedException error) { Thread.currentThread().interrupt(); }
    }

    synchronized void stop() {
        if (stopping) return;
        stopping = true;
        ready.cancel(false);
        if (process == null) {
            worker.interrupt();
            return;
        }
        try {
            process.getOutputStream().write("stop\n".getBytes(StandardCharsets.UTF_8));
            process.getOutputStream().flush();
        } catch (IOException error) { process.destroy(); }
        var child = process;
        CompletableFuture.delayedExecutor(15, TimeUnit.SECONDS).execute(() -> {
            if (child.isAlive()) child.destroyForcibly();
        });
    }

    private void run() {
        try {
            Files.createDirectories(directory);
            // Hold the lock for the entire server lifetime, including startup and shutdown.
            try (var channel = FileChannel.open(directory.resolve("practice.lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                 var lock = channel.tryLock()) {
                if (lock == null) throw new IOException("This practice world is already open in another Vibe instance.");
                for (Download artifact : DOWNLOADS) {
                    status = "Checking " + Path.of(artifact.path()).getFileName() + "…";
                    install(artifact);
                }
                int port;
                try (var socket = new ServerSocket(0, 1, InetAddress.getByName(HOST))) { port = socket.getLocalPort(); }
                prepareWorld(port);
                startProcess(port);
            }
        } catch (IOException | InterruptedException | RuntimeException error) {
            if (!stopping) {
                ready.completeExceptionally(error);
                VibeFabric.LOGGER.warn("Could not start the Vibe practice world", error);
            }
            if (error instanceof InterruptedException) Thread.currentThread().interrupt();
        } finally {
            synchronized (PracticeServer.class) { active = null; }
        }
    }

    private void prepareWorld(int port) throws IOException {
        installPracticeSchematic();
        var packs = directory.resolve(WORLD).resolve("datapacks");
        Files.createDirectories(packs);
        try (var pack = PracticeServer.class.getResourceAsStream("/vibe-practice-world.zip")) {
            if (pack == null) throw new IOException("The bundled practice world data is missing.");
            Files.copy(pack, packs.resolve("vibe-practice-world.zip"), StandardCopyOption.REPLACE_EXISTING);
        }
        var settings = new Properties();
        settings.setProperty("server-ip", HOST);
        settings.setProperty("server-port", Integer.toString(port));
        settings.setProperty("online-mode", "false");
        settings.setProperty("enforce-secure-profile", "false");
        settings.setProperty("white-list", "true");
        settings.setProperty("enforce-whitelist", "true");
        settings.setProperty("enable-rcon", "false");
        settings.setProperty("enable-query", "false");
        settings.setProperty("management-server-enabled", "false");
        settings.setProperty("level-name", WORLD);
        settings.setProperty("level-type", "minecraft:flat");
        settings.setProperty("generator-settings", "{\"biome\":\"minecraft:plains\",\"layers\":[{\"height\":1,\"block\":\"minecraft:bedrock\"}]}");
        settings.setProperty("initial-enabled-packs", "vanilla,file/vibe-practice-world.zip");
        settings.setProperty("spawn-protection", "0");
        settings.setProperty("view-distance", "7");
        settings.setProperty("simulation-distance", "5");
        settings.setProperty("difficulty", "peaceful");
        settings.setProperty("motd", NAME);
        try (var output = Files.newOutputStream(directory.resolve("server.properties"))) { settings.store(output, NAME); }

        var player = new JsonObject();
        player.addProperty("name", username);
        player.addProperty("uuid", UUIDUtil.createOfflinePlayerUUID(username).toString());
        var whitelist = new JsonArray();
        whitelist.add(player);
        Files.writeString(directory.resolve("whitelist.json"), whitelist.toString());
        // The start button is gated on accepting the server EULA.
        Files.writeString(directory.resolve("eula.txt"), "eula=true\n");
    }

    private static void installPracticeSchematic() throws IOException {
        var target = VibeFabric.MODULES.builder.folder().resolve("practice-pavilion.litematic");
        if (Files.exists(target)) return;
        var blocks = new LinkedHashMap<BlockPos, BlockState>();
        for (int x = 0; x < 5; x++) {
            for (int z = 0; z < 5; z++) {
                blocks.put(new BlockPos(x, 0, z), Blocks.STONE_BRICKS.defaultBlockState());
                blocks.put(new BlockPos(x, 4, z), Blocks.OAK_PLANKS.defaultBlockState());
            }
        }
        for (int y = 1; y < 4; y++) {
            blocks.put(new BlockPos(0, y, 0), Blocks.OAK_PLANKS.defaultBlockState());
            blocks.put(new BlockPos(4, y, 0), Blocks.OAK_PLANKS.defaultBlockState());
            blocks.put(new BlockPos(0, y, 4), Blocks.OAK_PLANKS.defaultBlockState());
            blocks.put(new BlockPos(4, y, 4), Blocks.OAK_PLANKS.defaultBlockState());
            blocks.put(new BlockPos(0, y, 2), Blocks.GLASS.defaultBlockState());
            blocks.put(new BlockPos(4, y, 2), Blocks.GLASS.defaultBlockState());
        }
        BuilderSchematic.save(target, blocks, "Practice Pavilion", "Vibe");
    }

    private void startProcess(int port) throws IOException, InterruptedException {
        synchronized (this) {
            if (stopping) return;
            status = "Starting Minecraft and Grim…";
            boolean windows = System.getProperty("os.name").startsWith("Windows");
            String java = Path.of(System.getProperty("java.home"), "bin", windows ? "java.exe" : "java").toString();
            process = new ProcessBuilder(java, "-Xmx1024M", "-jar", "fabric-server.jar", "nogui")
                    .directory(directory.toFile()).redirectErrorStream(true).start();
        }
        CompletableFuture.delayedExecutor(180, TimeUnit.SECONDS).execute(() -> {
            if (ready.completeExceptionally(new IOException("The practice server startup timed out."))) stop();
        });
        try (var reader = process.inputReader(); var log = Files.newBufferedWriter(directory.resolve("server-console.log"))) {
            boolean started = false, stationsReady = false, grimReady = false;
            String line;
            while ((line = reader.readLine()) != null) {
                log.write(line);
                log.newLine();
                log.flush();
                started |= line.contains("Done (") && line.contains("For help");
                stationsReady |= line.contains("Vibe practice stations ready.");
                grimReady |= line.contains("Grim Version:");
                if (started && stationsReady && grimReady) ready.complete(port);
            }
            int code = process.waitFor();
            if (!stopping && !ready.isDone()) throw new IOException("Practice server exited before the world was ready (exit " + code + ").");
        } finally {
            if (process.isAlive()) {
                stop();
                if (!process.waitFor(15, TimeUnit.SECONDS)) process.destroyForcibly().waitFor();
            }
        }
    }

    private void install(Download download) throws IOException, InterruptedException {
        var file = directory.resolve(download.path());
        if (Files.isRegularFile(file) && digest(file).equalsIgnoreCase(download.sha256())) return;
        Files.createDirectories(file.getParent());
        var temporary = Files.createTempFile(file.getParent(), ".practice-", ".download");
        try {
            var request = HttpRequest.newBuilder(URI.create(download.url())).timeout(Duration.ofSeconds(75))
                    .header("User-Agent", "Vibe Practice World/1.0").build();
            var response = HTTP.send(request, HttpResponse.BodyHandlers.ofInputStream());
            try (var body = response.body(); var out = Files.newOutputStream(temporary)) {
                if (response.statusCode() != 200) throw new IOException("Could not download " + download.path() + " (HTTP " + response.statusCode() + ").");
                byte[] bytes = body.readNBytes(MAX_DOWNLOAD_BYTES + 1);
                if (bytes.length > MAX_DOWNLOAD_BYTES) throw new IOException("The download exceeded its size limit: " + download.path());
                out.write(bytes);
            }
            if (!digest(temporary).equalsIgnoreCase(download.sha256())) throw new IOException("Checksum failed for " + download.path());
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(temporary); }
    }

    private static String digest(Path file) throws IOException {
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            try (var input = new DigestInputStream(Files.newInputStream(file), digest)) {
                input.transferTo(java.io.OutputStream.nullOutputStream());
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException error) { throw new IllegalStateException(error); }
    }

    private record Download(String path, String url, String sha256) { }
}
