package dev.vibe.account;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class SkycronClientTest {
    @Rule public final TemporaryFolder temp = new TemporaryFolder();
    private static final String KEY = "sk_live_synthetic_test_key";
    private static final String JOB = "gj_synthetic";
    private static final String TOKEN = MinecraftTokenTest.jwt("{\"exp\":4102444800}");

    @Test public void tokenGenerationPersistsDeliveryThenImportsWithoutPollingAgain() throws Exception {
        Path directory = temp.newFolder().toPath();
        Fake api = new Fake();
        api.responses.add(info(true, null));
        api.responses.add(response(202, "{'job_id':'" + JOB + "','poll_after_ms':1500}"));
        api.responses.add(response(202, "{'status':'running'}"));
        api.responses.add(delivery("token", "EmailPass: synthetic@example.invalid:unused\nUsername: Example\nToken: " + TOKEN));
        var client = client(directory, api);
        client.generate(SkycronClient.Kind.TOKEN, "none", ignored -> { });
        assertEquals(List.of(2000L, 2000L), api.pauses);
        assertTrue(client.delivered());
        var payload = JsonParser.parseString(api.bodies.get(1)).getAsJsonObject();
        assertEquals("token", payload.get("type").getAsString());
        assertEquals("none", payload.get("bancheck").getAsString());

        var restarted = new SkycronClient(directory, (p, k, b, i) -> { throw new AssertionError("Unexpected API call"); }, millis -> {});
        restarted.generate(SkycronClient.Kind.TOKEN, "none", ignored -> { });
        var result = restarted.login(profileLogin(), ignored -> { });
        new FabricAccounts(directory).save(result.account);
        restarted.imported();
        assertFalse(restarted.pending());
        assertEquals("Example", new FabricAccounts(directory).accounts().getFirst().getName());
        var saved = new SkycronClient(directory, api, api.pauses::add);
        assertEquals(KEY, saved.key());
        assertFalse(saved.pending());
        String encrypted = new String(Files.readAllBytes(directory.resolve("skycron.vault")), StandardCharsets.ISO_8859_1);
        assertFalse(encrypted.contains(KEY));
        assertFalse(encrypted.contains(TOKEN));
        assertFalse(encrypted.contains("synthetic@example"));
    }

    @Test public void documentedTokenFormatsAndFallbackComboAreAccepted() throws Exception {
        for (String value : List.of(TOKEN, "email:password:" + TOKEN, "Token: " + TOKEN, "AccessToken: " + TOKEN)) {
            assertEquals(TOKEN, SkycronClient.token(value).value());
        }
        assertNull(SkycronClient.token("EmailPass: email:password"));
        Path directory = temp.newFolder().toPath();
        var delivered = delivery("token", "details only");
        delivered.body().addProperty("combo", "email:password:" + TOKEN);
        Fake api = ready(delivered);
        var client = client(directory, api);
        client.generate(SkycronClient.Kind.TOKEN, "hypixel", ignored -> {});
        assertEquals("Example", client.login(profileLogin(), ignored -> {}).account.getName());
    }

    @Test public void uncertainPostReusesIdempotencyAndOriginalSelectionAfterRestart() throws Exception {
        Path directory = temp.newFolder().toPath();
        List<String> ids = new ArrayList<>();
        var first = new SkycronClient(directory, (path, key, body, id) -> {
            if (path.equals("/v1/me")) return info(true, null);
            ids.add(id);
            throw new IOException("Synthetic network loss");
        }, millis -> {});
        first.key(KEY);
        assertThrows(IOException.class, () -> first.generate(SkycronClient.Kind.COOKIE, "cookie_none", ignored -> {}));
        Fake api = new Fake();
        api.responses.add(response(202, "{'job_id':'" + JOB + "'}"));
        api.responses.add(delivery("cookie", "unused"));
        var restarted = client(directory, api);
        restarted.generate(SkycronClient.Kind.TOKEN, "none", ignored -> {});
        assertEquals(ids.getFirst(), api.ids.getFirst());
        assertTrue(api.bodies.getFirst().contains("cookie_none"));
        assertEquals(List.of("/v1/gen", "/v1/gen/jobs/" + JOB), api.paths);
    }

    @Test public void pollingRateLimitIsRespectedAndPendingJobCanResume() throws Exception {
        Path directory = temp.newFolder().toPath();
        Fake api = ready(response(202, "{'status':'running'}"));
        api.responses.add(new SkycronClient.Response(429, new JsonObject(), 65));
        api.responses.add(delivery("token", TOKEN));
        var client = client(directory, api);
        client.generate(SkycronClient.Kind.TOKEN, "none", ignored -> {});
        assertEquals(List.of(2000L, 2000L, 60000L, 5000L), api.pauses);
        assertTrue(client.delivered());
    }

    @Test public void microsoftFailureKeepsTheOneTimeDeliveryForRetry() throws Exception {
        Path directory = temp.newFolder().toPath();
        Fake api = ready(delivery("token", TOKEN));
        var client = client(directory, api);
        client.generate(SkycronClient.Kind.TOKEN, "none", ignored -> {});
        var failedLogin = new MicrosoftLogin((url, type, body, bearer) -> new MicrosoftLogin.Response(503, new JsonObject()));
        assertThrows(IOException.class, () -> client.login(failedLogin, ignored -> {}));
        var resumed = client(directory, api);
        assertTrue(resumed.delivered());
        assertEquals("Example", resumed.login(profileLogin(), ignored -> {}).account.getName());
    }

    @Test public void cookieDeliveryUsesTheExistingMicrosoftOAuthFlowWithoutWritingPlaintext() throws Exception {
        Path directory = temp.newFolder().toPath();
        String jar = "#HttpOnly_.login.live.com\tTRUE\t/\tTRUE\t4102444800\tMSPAuth\tsynthetic-cookie\n";
        Fake api = ready(delivery("cookie", jar));
        var client = client(directory, api);
        client.generate(SkycronClient.Kind.COOKIE, "cookie_none", ignored -> {});
        var cookies = new MicrosoftCookieLogin((uri, header) -> {
            assertTrue(header.contains("MSPAuth=synthetic-cookie"));
            String state = List.of(uri.getRawQuery().split("&")).stream()
                    .filter(part -> part.startsWith("state=")).findFirst().orElseThrow().substring(6);
            return new MicrosoftCookieLogin.Page(302, MicrosoftCookieLogin.REDIRECT + "?code=synthetic&state=" + state, List.of());
        });
        Queue<MicrosoftLogin.Response> responses = new ArrayDeque<>();
        for (String json : List.of("{'access_token':'ms','refresh_token':'rotated'}",
                "{'Token':'xbl','DisplayClaims':{'xui':[{'uhs':'123'}]}}",
                "{'Token':'xsts','DisplayClaims':{'xui':[{'uhs':'123'}]}}",
                "{'access_token':'minecraft'}", "{'id':'12345678123412341234123456789abc','name':'Example'}")) {
            responses.add(new MicrosoftLogin.Response(200, JsonParser.parseString(json.replace('\'', '"')).getAsJsonObject()));
        }
        var login = new MicrosoftLogin((url, type, body, bearer) -> responses.remove(), cookies);
        var result = client.login(login, ignored -> {});
        assertTrue(result.account.isMicrosoft());
        assertEquals("rotated", result.account.refreshToken());
        assertTrue(responses.isEmpty());
        try (var files = Files.list(directory)) {
            assertTrue(files.allMatch(path -> path.getFileName().toString().endsWith(".vault")
                    || path.getFileName().toString().endsWith(".key")));
        }
    }

    @Test public void existingServerJobIsResumedAndFailedJobDoesNotExposeServerText() throws Exception {
        Path directory = temp.newFolder().toPath();
        Fake api = new Fake();
        api.responses.add(info(false, JOB));
        api.responses.add(response(200, "{'status':'failed','error':{'code':'STOCK_EMPTY','message':'secret-token'}}"));
        var client = client(directory, api);
        IOException error = assertThrows(IOException.class, () -> client.generate(SkycronClient.Kind.TOKEN, "none", ignored -> {}));
        assertTrue(error.getMessage().contains("No accounts"));
        assertFalse(error.getMessage().contains("secret-token"));
        assertFalse(client.pending());
        assertEquals(List.of("/v1/me", "/v1/gen/jobs/" + JOB), api.paths);
    }

    private SkycronClient client(Path directory, Fake api) throws IOException {
        var client = new SkycronClient(directory, api, api.pauses::add);
        client.key(KEY);
        return client;
    }

    private static Fake ready(SkycronClient.Response result) {
        Fake api = new Fake();
        api.responses.add(info(true, null));
        api.responses.add(response(202, "{'job_id':'" + JOB + "'}"));
        api.responses.add(result);
        return api;
    }

    private static MicrosoftLogin profileLogin() {
        return new MicrosoftLogin((url, type, body, bearer) -> {
            assertEquals(MicrosoftLogin.PROFILE, url);
            assertEquals(TOKEN, bearer);
            return new MicrosoftLogin.Response(200, JsonParser.parseString(
                    "{'id':'12345678123412341234123456789abc','name':'Example'}".replace('\'', '"')).getAsJsonObject());
        });
    }

    private static SkycronClient.Response info(boolean eligible, String job) {
        JsonObject info = new JsonObject();
        info.addProperty("product", "minecraft");
        info.addProperty("eligible", eligible);
        if (job != null) info.addProperty("active_job_id", job);
        info.addProperty("daily_limit", 50);
        info.addProperty("daily_used", 7);
        return new SkycronClient.Response(200, info, 0);
    }

    private static SkycronClient.Response delivery(String type, String value) {
        JsonObject body = new JsonObject();
        body.addProperty("status", "done");
        body.addProperty("type", type);
        body.addProperty("account", value);
        return new SkycronClient.Response(200, body, 0);
    }

    private static SkycronClient.Response response(int status, String json) {
        return new SkycronClient.Response(status, JsonParser.parseString(json.replace('\'', '"')).getAsJsonObject(), 0);
    }

    private static final class Fake implements SkycronClient.Transport {
        final Queue<SkycronClient.Response> responses = new ArrayDeque<>();
        final List<String> paths = new ArrayList<>(), bodies = new ArrayList<>(), ids = new ArrayList<>();
        final List<Long> pauses = new ArrayList<>();
        @Override public SkycronClient.Response send(String path, String key, String body, String id) {
            assertEquals(KEY, key);
            paths.add(path);
            bodies.add(body);
            ids.add(id);
            return responses.remove();
        }
    }
}
