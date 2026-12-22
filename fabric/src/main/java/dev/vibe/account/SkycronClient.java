package dev.vibe.account;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/** Skycron API v1. Pending requests and one-time deliveries stay in the local encrypted account directory. */
public final class SkycronClient {
    public enum Kind {
        TOKEN("Token", "token"), COOKIE("Cookie", "cookie");

        public final String label, id;
        Kind(String label, String id) { this.label = label; this.id = id; }
        public List<String> checks() {
            return this == TOKEN ? List.of("none", "hypixel", "cubecraft", "mmc", "gomme", "donutsmp", "mcpvp")
                    : List.of("cookie_none", "cookie_hypixel", "cookie_cubecraft", "cookie_mmc", "cookie_gomme", "cookie_donutsmp");
        }
    }

    public record Info(boolean eligible, String reason, int used, int limit, long cooldownSeconds, String activeJob) { }
    record Response(int status, JsonObject body, long retrySeconds) { }
    interface Transport {
        Response send(String path, String key, String body, String idempotency) throws IOException;
    }
    interface Pause { void sleep(long millis) throws InterruptedException; }

    public static final class ApiException extends IOException {
        ApiException(String message) { super(message); }
    }

    private final Path file;
    private final AccountStore store;
    private final Transport transport;
    private final Pause pause;
    private final JsonObject state;
    private volatile View view;
    private record View(String key, boolean pending, boolean delivered) { }

    public SkycronClient(Path accounts) throws IOException {
        this(accounts, new HttpTransport(), Thread::sleep);
    }

    SkycronClient(Path accounts, Transport transport, Pause pause) throws IOException {
        file = accounts.resolve("skycron.vault");
        store = new AccountStore(accounts);
        this.transport = transport;
        this.pause = pause;
        state = Files.exists(file) ? store.readPrivate(file) : new JsonObject();
        updateView();
    }

    public String key() { return view.key(); }
    public boolean pending() { return view.pending(); }
    public boolean delivered() { return view.delivered(); }

    public void key(String value) throws IOException {
        String key = value.strip().replaceFirst("(?i)^Bearer\\s+", "");
        if (!key.matches("sk_live_(?!fn_)[A-Za-z0-9_-]+") || key.length() > 512)
            throw new ApiException("Enter a Minecraft Skycron API key beginning with sk_live_.");
        state.addProperty("key", key);
        save();
    }

    public Info info() throws IOException {
        JsonObject body = checked(send("/v1/me", null, null));
        if (!text(body, "product").equals("minecraft")) throw new ApiException("Use a Minecraft Skycron API key.");
        return new Info(body.has("eligible") && body.get("eligible").getAsBoolean(),
                message(text(body, "eligible_reason")), (int)number(body, "daily_used", 0),
                (int)number(body, "daily_limit", 0), number(body, "cooldown_seconds", 0), text(body, "active_job_id"));
    }

    public void generate(Kind kind, String check, Consumer<String> progress) throws IOException {
        if (delivered()) return;
        // Also retries a previous local write before sending any persisted request.
        save();
        if (!kind.checks().contains(check)) throw new ApiException("Choose a supported server check.");
        if (!state.has("job")) {
            if (!state.has("request")) {
                Info info = info();
                String active = info.activeJob();
                if (!active.isEmpty()) {
                    state.addProperty("job", active);
                    save();
                } else {
                    if (!info.eligible()) throw new ApiException(info.reason());
                    JsonObject request = new JsonObject();
                    request.addProperty("type", kind.id);
                    request.addProperty("bancheck", check);
                    state.add("request", request);
                    state.addProperty("idempotency", UUID.randomUUID().toString());
                    save();
                }
            }
            if (!state.has("job")) {
                progress.accept("Requesting an account…");
                Response response = send("/v1/gen", state.getAsJsonObject("request").toString(), text(state, "idempotency"));
                if (response.status() == 409 && response.body().has("error")
                        && text(response.body().getAsJsonObject("error"), "code").equals("GEN_IN_PROGRESS")) {
                    String active = info().activeJob();
                    if (!active.isEmpty()) {
                        state.addProperty("job", active);
                        save();
                        poll(progress);
                        return;
                    }
                }
                if (response.status() >= 400 && response.status() < 500 && response.status() != 409) {
                    state.remove("request");
                    state.remove("idempotency");
                    save();
                }
                JsonObject body = checked(response);
                String job = text(body, "job_id");
                if (!job.matches("gj_[A-Za-z0-9_-]+")) throw new ApiException("Skycron returned an invalid job ID.");
                state.addProperty("job", job);
                save();
                waitFor(Math.max(2000, number(body, "poll_after_ms", 2000)));
            }
        }
        poll(progress);
    }

    private void poll(Consumer<String> progress) throws IOException {
        String job = text(state, "job");
        if (!job.matches("gj_[A-Za-z0-9_-]+")) throw new ApiException("The saved Skycron job ID is invalid.");
        long deadline = System.currentTimeMillis() + Duration.ofMinutes(15).toMillis();
        while (System.currentTimeMillis() < deadline) {
            progress.accept("Waiting for Skycron generation and server check…");
            Response response = send("/v1/gen/jobs/" + job, null, null);
            if (response.status() == 429) {
                waitFor(Math.max(2000, response.retrySeconds() * 1000));
                continue;
            }
            if (response.status() == 404 || response.status() == 410) {
                clearPending();
                throw new ApiException("This Skycron job expired or was already collected.");
            }
            JsonObject body = checked(response);
            if (response.status() == 202) {
                waitFor(Math.max(2000, number(body, "poll_after_ms", 2000)));
                continue;
            }
            if (text(body, "status").equals("failed")) {
                clearPending();
                throw error(body, response.status());
            }
            if (!text(body, "status").equals("done")) throw new ApiException("Skycron returned an unexpected job status.");
            // Save before sign-in. A failed Microsoft request must never lose a one-time delivery.
            state.add("delivery", body);
            save();
            return;
        }
        throw new ApiException("Skycron generation timed out. Resume to check the saved job.");
    }

    public MicrosoftLogin.Result login(MicrosoftLogin login, Consumer<String> progress) throws IOException {
        if (!delivered()) throw new ApiException("Generate an account first.");
        save();
        JsonObject delivery = state.getAsJsonObject("delivery");
        if (text(delivery, "type").equals("cookie")) {
            return login.fromCookieText(text(delivery, "account"), progress);
        }
        if (!text(delivery, "type").equals("token"))
            throw new ApiException("This job contains an unsupported account type. The delivery remains saved.");
        MinecraftToken token = token(text(delivery, "account"));
        if (token == null) token = token(text(delivery, "combo"));
        if (token == null) throw new ApiException("Skycron returned an unreadable token. The delivery remains saved.");
        return login.fromAccessToken(token, progress);
    }

    static MinecraftToken token(String value) {
        MinecraftToken token = MinecraftToken.parse(value);
        if (token != null) return token;
        for (String line : value.split("\\r?\\n")) {
            int colon = line.lastIndexOf(':');
            if (colon >= 0 && (token = MinecraftToken.parse(line.substring(colon + 1))) != null) return token;
        }
        return null;
    }

    /** Call only after the verified account is saved successfully. */
    public void imported() throws IOException { clearPending(); }

    public void discard() throws IOException { clearPending(); }

    private void clearPending() throws IOException {
        JsonObject previous = state.deepCopy();
        state.remove("request");
        state.remove("idempotency");
        state.remove("job");
        state.remove("delivery");
        try { save(); }
        catch (IOException error) {
            previous.entrySet().forEach(entry -> state.add(entry.getKey(), entry.getValue()));
            updateView();
            throw error;
        }
    }

    private void save() throws IOException {
        updateView();
        store.writePrivate(file, state);
    }

    private void updateView() {
        boolean delivered = state.has("delivery");
        view = new View(text(state, "key"), state.has("request") || state.has("job") || delivered, delivered);
    }

    private Response send(String path, String body, String idempotency) throws IOException {
        if (key().isEmpty()) throw new ApiException("Enter your Skycron API key.");
        return transport.send(path, key(), body, idempotency);
    }

    private static JsonObject checked(Response response) throws ApiException {
        if (response.status() < 200 || response.status() >= 300) throw error(response.body(), response.status());
        return response.body();
    }

    private static ApiException error(JsonObject body, int status) {
        JsonObject error = body.has("error") && body.get("error").isJsonObject() ? body.getAsJsonObject("error") : body;
        long retry = number(error, "retry_after_seconds", 0);
        String code = text(error, "code");
        String message = code.isEmpty() ? "Skycron request failed (HTTP " + status + ")." : message(code);
        if (retry > 0) message += " Retry in " + retry + " seconds.";
        return new ApiException(message);
    }

    private static String message(String code) {
        return switch (code) {
            case "INVALID_KEY" -> "Skycron rejected the API key. Check or rotate it.";
            case "SUBSCRIPTION_REQUIRED" -> "An active Minecraft Skycron subscription is required.";
            case "SUBSCRIPTION_FROZEN" -> "Your Skycron subscription is frozen.";
            case "ROLE_REQUIRED" -> "Your Skycron Discord membership or role is missing.";
            case "BLACKLISTED", "FORBIDDEN" -> "Skycron denied access. Check your account with its support.";
            case "DAILY_LIMIT" -> "Today's generation limit is reached.";
            case "COOLDOWN", "RATE_LIMITED" -> "Skycron requires a wait before the next request.";
            case "STOCK_EMPTY" -> "No accounts are available for this selection.";
            case "GEN_IN_PROGRESS" -> "Another generation is in progress. Check the key to resume it.";
            case "IDEMPOTENCY_CONFLICT" -> "Skycron rejected the saved generation request. Contact its support.";
            case "BUSY", "BACKEND_UNAVAILABLE", "INTERNAL" -> "Skycron is temporarily unavailable.";
            case "PRODUCT_MISMATCH" -> "Use a Minecraft Skycron API key.";
            default -> "Skycron could not complete this request.";
        };
    }

    private void waitFor(long millis) throws IOException {
        try {
            long remaining = Math.clamp(millis, 2000, Duration.ofMinutes(15).toMillis());
            while (remaining > 0) {
                long interval = Math.min(60_000, remaining);
                pause.sleep(interval);
                remaining -= interval;
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new ApiException("Generation paused. Resume to continue the saved job.");
        }
    }

    private static String text(JsonObject object, String name) {
        var value = object.get(name);
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString() ? value.getAsString() : "";
    }

    private static long number(JsonObject object, String name, long fallback) {
        try { return object.has(name) && !object.get(name).isJsonNull() ? Math.max(0, object.get(name).getAsLong()) : fallback; }
        catch (RuntimeException invalid) { return fallback; }
    }

    private static final class HttpTransport implements Transport {
        private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15))
                .followRedirects(HttpClient.Redirect.NEVER).build();

        @Override public Response send(String path, String key, String body, String idempotency) throws IOException {
            HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("https://api.skyhax.site" + path))
                    .timeout(Duration.ofSeconds(30)).header("Authorization", "Bearer " + key)
                    .header("Accept", "application/json").header("User-Agent", "Vibe-Account-Manager/1.0");
            if (body != null) request.header("Content-Type", "application/json")
                    .header("Idempotency-Key", idempotency).POST(HttpRequest.BodyPublishers.ofString(body));
            try {
                HttpResponse<InputStream> response = client.send(request.build(), HttpResponse.BodyHandlers.ofInputStream());
                try (InputStream input = response.body()) {
                    byte[] data = input.readNBytes(1024 * 1024 + 1);
                    if (data.length > 1024 * 1024) throw new ApiException("Skycron's response is too large.");
                    JsonObject json;
                    try { json = JsonParser.parseString(new String(data, StandardCharsets.UTF_8)).getAsJsonObject(); }
                    catch (RuntimeException invalid) { throw new ApiException("Skycron returned an unreadable response. Retry later."); }
                    JsonObject error = json.has("error") && json.get("error").isJsonObject() ? json.getAsJsonObject("error") : json;
                    long retry = number(error, "retry_after_seconds", 2);
                    return new Response(response.statusCode(), json, retry);
                }
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new ApiException("Skycron request interrupted. The pending job remains saved.");
            } catch (ApiException known) {
                throw known;
            } catch (IOException unavailable) {
                throw new ApiException("Cannot reach Skycron. Retry to resume the saved request.");
            }
        }
    }
}
