package dev.vibe.chat;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Sends only explicitly requested translations to the configured public service. */
public final class ChatTranslator {
    public static final String DEFAULT_TARGET = "Chinese";
    private static final String ENDPOINT = "https://translate.adminforge.de/translate";
    private static final int MAX_INPUT_LENGTH = 10_000;
    private static final int MAX_RESPONSE_BYTES = 65_536;
    private static final Map<String, String> TARGETS = targets();
    private static final ThreadPoolExecutor WORKER = new ThreadPoolExecutor(1, 2, 30, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(4), work -> {
                Thread thread = new Thread(work, "Vibe chat translation");
                thread.setDaemon(true);
                return thread;
            });

    static {
        WORKER.allowCoreThreadTimeOut(true);
    }

    private ChatTranslator() { }

    public static Set<String> languages() {
        return TARGETS.keySet();
    }

    public static boolean supports(String language) {
        return TARGETS.containsKey(language);
    }

    public static CompletableFuture<String> translate(String text, String language) {
        String target = TARGETS.get(language);
        if (target == null) return failed("This language is unavailable for chat translation.");
        if (text == null || text.trim().isEmpty()) return failed("This message has no text to translate.");
        if (text.length() > MAX_INPUT_LENGTH) return failed("This message is too long to translate.");
        try {
            return CompletableFuture.supplyAsync(() -> {
                try {
                    return request(new URL(ENDPOINT), text, target);
                } catch (IOException | RuntimeException error) {
                    throw new CompletionException(error);
                }
            }, WORKER);
        } catch (RejectedExecutionException error) {
            return failed("Translation is busy. Try again in a moment.");
        }
    }

    public static String failureMessage(Throwable error) {
        Throwable cause = error instanceof CompletionException ? error.getCause() : error;
        return cause instanceof TranslationException ? cause.getMessage()
                : "Translation is unavailable. Try again in a moment.";
    }

    static String request(URL url, String text, String target) throws IOException {
        JsonObject request = new JsonObject();
        request.addProperty("q", text);
        request.addProperty("source", "auto");
        request.addProperty("target", target);
        request.addProperty("format", "text");
        byte[] body = request.toString().getBytes(StandardCharsets.UTF_8);

        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        try {
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(3_500);
            connection.setReadTimeout(6_500);
            connection.setRequestMethod("POST");
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            connection.setRequestProperty("Accept", "application/json");
            connection.setFixedLengthStreamingMode(body.length);
            connection.setDoOutput(true);
            try (OutputStream out = connection.getOutputStream()) {
                out.write(body);
            }
            int status = connection.getResponseCode();
            if (status == 429) throw new TranslationException("Translation is busy. Try again in a moment.");
            if (status != 200) throw new IOException("Unexpected translation response");
            try (InputStream in = connection.getInputStream();
                 ByteArrayOutputStream response = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[4096];
                for (int count; (count = in.read(buffer)) != -1; ) {
                    if (response.size() + count > MAX_RESPONSE_BYTES) throw new IOException("Translation response is too large");
                    response.write(buffer, 0, count);
                }
                JsonElement result = new JsonParser().parse(response.toString("UTF-8")).getAsJsonObject().get("translatedText");
                if (result == null || !result.isJsonPrimitive() || !result.getAsJsonPrimitive().isString()
                        || result.getAsString().trim().isEmpty()) throw new IOException("Empty translation");
                return result.getAsString();
            }
        } finally {
            connection.disconnect();
        }
    }

    private static CompletableFuture<String> failed(String message) {
        CompletableFuture<String> future = new CompletableFuture<>();
        future.completeExceptionally(new TranslationException(message));
        return future;
    }

    private static Map<String, String> targets() {
        Map<String, String> targets = new LinkedHashMap<>();
        targets.put("Bengali", "bn");
        targets.put("Chinese", "zh-Hans");
        targets.put("Czech", "cs");
        targets.put("Dutch", "nl");
        targets.put("English", "en");
        targets.put("Finnish", "fi");
        targets.put("French", "fr");
        targets.put("German", "de");
        targets.put("Greek", "el");
        targets.put("Hindi", "hi");
        targets.put("Indonesian", "id");
        targets.put("Iranian Persian", "fa");
        targets.put("Italian", "it");
        targets.put("Japanese", "ja");
        targets.put("Korean", "ko");
        targets.put("Polish", "pl");
        targets.put("Portuguese", "pt");
        targets.put("Romanian", "ro");
        targets.put("Russian", "ru");
        targets.put("Spanish", "es");
        targets.put("Standard Arabic", "ar");
        targets.put("Swahili", "sw");
        targets.put("Swedish", "sv");
        targets.put("Tagalog", "tl");
        targets.put("Thai", "th");
        targets.put("Turkish", "tr");
        targets.put("Ukrainian", "uk");
        targets.put("Urdu", "ur");
        targets.put("Vietnamese", "vi");
        return Collections.unmodifiableMap(targets);
    }

    private static final class TranslationException extends IOException {
        private TranslationException(String message) {
            super(message);
        }
    }
}
