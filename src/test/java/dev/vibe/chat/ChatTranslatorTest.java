package dev.vibe.chat;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletionException;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;
import static org.junit.Assert.*;

public class ChatTranslatorTest {
    @Test
    public void postsPlainTextWithAutomaticDetectionAndReadsUnicode() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        AtomicReference<JsonObject> request = new AtomicReference<>();
        AtomicReference<String> method = new AtomicReference<>();
        server.createContext("/translate", exchange -> {
            try (InputStream in = exchange.getRequestBody(); ByteArrayOutputStream body = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[256];
                for (int count; (count = in.read(buffer)) != -1; ) body.write(buffer, 0, count);
                request.set(new JsonParser().parse(body.toString("UTF-8")).getAsJsonObject());
                method.set(exchange.getRequestMethod());
                byte[] response = "{\"translatedText\":\"\u4f60\u597d\",\"detectedLanguage\":{\"language\":\"en\"}}"
                        .getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, response.length);
                exchange.getResponseBody().write(response);
            } finally {
                exchange.close();
            }
        });
        server.start();
        try {
            URL endpoint = new URL("http://127.0.0.1:" + server.getAddress().getPort() + "/translate");
            assertEquals("\u4f60\u597d", ChatTranslator.request(endpoint, "Hello & good morning!", "zh-Hans"));
            assertEquals("POST", method.get());
            assertEquals("auto", request.get().get("source").getAsString());
            assertEquals("zh-Hans", request.get().get("target").getAsString());
            assertEquals("text", request.get().get("format").getAsString());
            assertEquals("Hello & good morning!", request.get().get("q").getAsString());
        } finally {
            server.stop(0);
        }
    }

    @Test
    public void reportsUnsupportedLanguagesBeforeSubmittingAnyText() {
        try {
            ChatTranslator.translate("Hello", "Enchantment Table").join();
            fail("Unsupported target went through");
        } catch (CompletionException error) {
            assertEquals("This language is unavailable for chat translation.", ChatTranslator.failureMessage(error));
        }
    }
}
