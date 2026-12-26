package dev.vibe.fabric;

import dev.vibe.feedback.ModuleNotifications;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class ModuleNotificationsTest {
    @Test public void advancementsWaitForFreeCardsAndOutlastModuleToggles() {
        var queue = new ModuleNotifications();
        queue.configure(4, 3200, 0);
        for (int i = 0; i < 5; i++) queue.addAward("a" + i, "A" + i, "", "award", 5000);
        queue.admitAwards(3, 0);
        assertEquals(List.of("a0", "a1", "a2"), ids(queue, 0));
        queue.add("Sprint", "Sprint", true, 10);
        queue.add("Fly", "Fly", true, 20);
        assertEquals("The newer toggle replaces the older one", List.of("a0", "a1", "a2", "Fly"), ids(queue, 20));
        queue.clearModules();
        assertEquals("A new dimension keeps advancements", List.of("a0", "a1", "a2"), ids(queue, 30));
        queue.admitAwards(3, 4999);
        assertEquals(3, ids(queue, 4999).size());
        queue.admitAwards(3, 5000);
        assertEquals(List.of("a3", "a4"), ids(queue, 5000));
        queue.addAward("a5", "A5", "", "award", 5000);
        queue.clear();
        queue.admitAwards(3, 5001);
        assertTrue(ids(queue, 5001).isEmpty());
    }

    private static List<String> ids(ModuleNotifications queue, long now) {
        return queue.active(now).stream().map(entry -> entry.id).toList();
    }
}
