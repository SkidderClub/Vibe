package dev.vibe.config;

import java.io.IOException;
import java.time.LocalDate;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;
import static org.junit.Assert.*;

public class OnlineConfigServiceTest {
    @Test public void showsRepositoryDatesAndCachesTheSameRevision() throws Exception {
        String revision = "a".repeat(40);
        AtomicInteger historyRequests = new AtomicInteger();
        try (var service = new OnlineConfigService(url -> {
            if (url.contains("/git/trees/")) return """
                    {"sha":"%s","tree":[
                        {"type":"blob","path":"folder/second config.json"},
                        {"type":"blob","path":"first.json"}
                    ]}
                    """.formatted(revision);
            assertTrue(url.contains("sha=" + revision));
            assertTrue(url.contains("per_page=1"));
            historyRequests.incrementAndGet();
            if (url.contains("path=first.json")) return """
                    [{"commit":{"committer":{"date":"2026-10-28T15:40:00Z"}}}]
                    """;
            assertTrue(url.contains("path=folder%2Fsecond+config.json"));
            return """
                    [{"commit":{"committer":{"date":"2026-11-02T03:12:34Z"}}}]
                    """;
        })) {
            var entries = service.refreshWithDates(true).get(5, TimeUnit.SECONDS);
            assertEquals(2, entries.size());
            assertEquals("first", entries.getFirst().name());
            assertEquals(LocalDate.of(2026, 10, 28), entries.getFirst().uploadedAt());
            assertEquals(LocalDate.of(2026, 11, 2), entries.getLast().uploadedAt());
            assertEquals(entries, service.refreshWithDates(true).get(5, TimeUnit.SECONDS));
            assertEquals(2, historyRequests.get());
        }
    }

    @Test public void dateFailureStillListsEveryConfig() throws Exception {
        try (var service = new OnlineConfigService(url -> {
            if (url.contains("/git/trees/")) return """
                    {"sha":"%s","tree":[{"type":"blob","path":"first.json"},{"type":"blob","path":"second.json"}]}
                    """.formatted("b".repeat(40));
            throw new IOException("GitHub rate limit reached. Try again later.");
        })) {
            var entries = service.refreshWithDates(true).get(5, TimeUnit.SECONDS);
            assertEquals(2, entries.size());
            assertNull(entries.getFirst().uploadedAt());
            assertNull(entries.getLast().uploadedAt());
        }
    }
}
