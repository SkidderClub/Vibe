package dev.vibe.fabric;

import java.util.List;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class TargetRosterTest {
    @Rule public final TemporaryFolder folder = new TemporaryFolder();

    @Test public void temporaryTargetsSharePriorityWithoutPersisting() {
        var directory = folder.getRoot().toPath();
        var roster = new TargetRoster(directory);
        assertTrue(roster.add("Manual"));
        roster.setTemporary(List.of("Temporary", "Manual"));
        assertTrue(roster.isPriority("temporary"));
        assertEquals(List.of("Manual"), roster.list());

        var reopened = new TargetRoster(directory);
        reopened.load();
        assertFalse(reopened.isPriority("Temporary"));
        roster.setTemporary(List.of());
        assertFalse(roster.isPriority("Temporary"));
        assertTrue(roster.isPriority("MANUAL"));
    }
}
