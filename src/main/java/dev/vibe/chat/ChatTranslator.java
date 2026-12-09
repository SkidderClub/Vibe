package dev.vibe.chat;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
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

/** Sends explicitly requested translations to the Google Translate web service. */
public final class ChatTranslator {
    public static final String DEFAULT_TARGET = "Chinese";
    private static final String ENDPOINT = "https://translate.googleapis.com/translate_a/single";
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
                : "Google Translate is unavailable. Try again in a moment.";
    }

    static String request(URL url, String text, String target) throws IOException {
        String form = "client=gtx&sl=auto&tl=" + URLEncoder.encode(target, "UTF-8")
                + "&dt=t&q=" + URLEncoder.encode(text, "UTF-8");
        byte[] body = form.getBytes(StandardCharsets.UTF_8);

        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        try {
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(3_500);
            connection.setReadTimeout(6_500);
            connection.setRequestMethod("POST");
            connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8");
            connection.setRequestProperty("Accept", "application/json");
            connection.setFixedLengthStreamingMode(body.length);
            connection.setDoOutput(true);
            try (OutputStream out = connection.getOutputStream()) {
                out.write(body);
            }
            int status = connection.getResponseCode();
            if (status == 429) throw new TranslationException("Google Translate is rate limiting requests. Try again later.");
            if (status != 200) throw new IOException("Unexpected translation response");
            try (InputStream in = connection.getInputStream();
                 ByteArrayOutputStream response = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[4096];
                for (int count; (count = in.read(buffer)) != -1; ) {
                    if (response.size() + count > MAX_RESPONSE_BYTES) throw new IOException("Translation response is too large");
                    response.write(buffer, 0, count);
                }
                return translatedText(new JsonParser().parse(response.toString("UTF-8")));
            }
        } finally {
            connection.disconnect();
        }
    }

    private static String translatedText(JsonElement body) throws IOException {
        if (!body.isJsonArray()) throw new IOException("Invalid Google Translate response");
        JsonArray response = body.getAsJsonArray();
        if (response.size() == 0 || !response.get(0).isJsonArray()) throw new IOException("Missing translation");
        StringBuilder text = new StringBuilder();
        for (JsonElement part : response.get(0).getAsJsonArray()) {
            if (!part.isJsonArray() || part.getAsJsonArray().size() == 0) continue;
            JsonElement value = part.getAsJsonArray().get(0);
            if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) text.append(value.getAsString());
        }
        String translated = text.toString().trim();
        if (translated.isEmpty()) throw new IOException("Empty translation");
        return translated;
    }

    private static CompletableFuture<String> failed(String message) {
        CompletableFuture<String> future = new CompletableFuture<>();
        future.completeExceptionally(new TranslationException(message));
        return future;
    }

    private static Map<String, String> targets() {
        Map<String, String> targets = new LinkedHashMap<>();
        targets.put("Afrikaans", "af");
        targets.put("Albanian", "sq");
        targets.put("Amharic", "am");
        targets.put("Armenian", "hy");
        targets.put("Azerbaijani", "az");
        targets.put("Basque", "eu");
        targets.put("Bengali", "bn");
        targets.put("Bulgarian", "bg");
        targets.put("Cantonese", "yue");
        targets.put("Catalan", "ca");
        targets.put("Chinese", "zh-CN");
        targets.put("Chinese (Traditional)", "zh-TW");
        targets.put("Croatian", "hr");
        targets.put("Czech", "cs");
        targets.put("Danish", "da");
        targets.put("Dutch", "nl");
        targets.put("English", "en");
        targets.put("Estonian", "et");
        targets.put("Finnish", "fi");
        targets.put("French", "fr");
        targets.put("Georgian", "ka");
        targets.put("German", "de");
        targets.put("Greek", "el");
        targets.put("Gujarati", "gu");
        targets.put("Hausa", "ha");
        targets.put("Hebrew", "iw");
        targets.put("Hindi", "hi");
        targets.put("Hungarian", "hu");
        targets.put("Icelandic", "is");
        targets.put("Indonesian", "id");
        targets.put("Iranian Persian", "fa");
        targets.put("Irish", "ga");
        targets.put("Italian", "it");
        targets.put("Japanese", "ja");
        targets.put("Javanese", "jw");
        targets.put("Kannada", "kn");
        targets.put("Kazakh", "kk");
        targets.put("Korean", "ko");
        targets.put("Latvian", "lv");
        targets.put("Lithuanian", "lt");
        targets.put("Malay", "ms");
        targets.put("Marathi", "mr");
        targets.put("Nepali", "ne");
        targets.put("Norwegian", "no");
        targets.put("Polish", "pl");
        targets.put("Portuguese", "pt");
        targets.put("Punjabi", "pa");
        targets.put("Romanian", "ro");
        targets.put("Russian", "ru");
        targets.put("Serbian", "sr");
        targets.put("Slovak", "sk");
        targets.put("Spanish", "es");
        targets.put("Standard Arabic", "ar");
        targets.put("Swahili", "sw");
        targets.put("Swedish", "sv");
        targets.put("Tagalog", "tl");
        targets.put("Tamil", "ta");
        targets.put("Telugu", "te");
        targets.put("Thai", "th");
        targets.put("Turkish", "tr");
        targets.put("Ukrainian", "uk");
        targets.put("Urdu", "ur");
        targets.put("Vietnamese", "vi");
        targets.put("Welsh", "cy");
        targets.put("Western Punjabi", "pa-Arab");
        targets.put("Zulu", "zu");
        return Collections.unmodifiableMap(targets);
    }

    private static final class TranslationException extends IOException {
        private TranslationException(String message) {
            super(message);
        }
    }
}
