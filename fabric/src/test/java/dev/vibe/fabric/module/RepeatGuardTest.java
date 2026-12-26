package dev.vibe.fabric.module;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class RepeatGuardTest {
    @Test
    public void countsRepeatsAndForgetsThem() {
        var guard = new RepeatGuard<String>();
        guard.record("a", 0);
        guard.record("a", 100);
        guard.record("b", 100);
        assertEquals(2, guard.count("a", 200));
        assertEquals(1, guard.count("b", 200));
        assertEquals(0, guard.count("a", 5200));
    }
}
