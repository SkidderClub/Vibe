package dev.vibe.chat;

import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.URL;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletionException;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;
import static org.junit.Assert.*;

public class ChatTranslatorTest {
    @Test
    public void postsPlainTextWithAutomaticDetectionAndReadsUnicode() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        AtomicReference<Map<String, String>> request = new AtomicReference<>();
        AtomicReference<String> method = new AtomicReference<>();
        server.createContext("/translate", exchange -> {
            try (InputStream in = exchange.getRequestBody(); ByteArrayOutputStream body = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[256];
                for (int count; (count = in.read(buffer)) != -1; ) body.write(buffer, 0, count);
                Map<String, String> form = new HashMap<>();
                for (String pair : body.toString("UTF-8").split("&")) {
                    String[] entry = pair.split("=", 2);
                    form.put(entry[0], URLDecoder.decode(entry[1], "UTF-8"));
                }
                request.set(form);
                method.set(exchange.getRequestMethod());
                byte[] response = "[[[\"\u4f60\u597d\",\"Hello\"],[\"\u3002\",\".\"]],null,\"en\"]"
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
            assertEquals("\u4f60\u597d\u3002", ChatTranslator.request(endpoint, "Hello & good morning!", "zh-CN"));
            assertEquals("POST", method.get());
            assertEquals("auto", request.get().get("sl"));
            assertEquals("zh-CN", request.get().get("tl"));
            assertEquals("t", request.get().get("dt"));
            assertEquals("Hello & good morning!", request.get().get("q"));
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
