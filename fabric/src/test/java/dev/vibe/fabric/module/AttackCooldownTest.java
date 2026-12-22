package dev.vibe.fabric.module;

import org.junit.Test;
import static org.junit.Assert.*;

public class AttackCooldownTest {
    @Test public void fullSwordChargeTakesLongerOnASlowServer() {
        var clock = new AttackCooldown();
        clock.reset(1_000);
        assertTrue(clock.ready(1_600, 20, 12.5, 1));
        assertFalse(clock.ready(1_600, 10, 12.5, 1));
        assertFalse(clock.ready(2_199, 10, 12.5, 1));
        assertTrue(clock.ready(2_200, 10, 12.5, 1));
    }

    @Test public void resetInvalidatesExistingChargeAndPartialChargeHasAMinimum() {
        var clock = new AttackCooldown();
        assertTrue(clock.ready(2_000, 20, 12.5, 1));
        clock.reset(2_000);
        assertFalse(clock.ready(2_400, 20, 12.5, .75));
        assertTrue(clock.ready(2_450, 20, 12.5, .75));
        assertFalse(clock.ready(2_400, 20, 12.5, .6));
        assertEquals(50, clock.millisUntilReady(2_400, 20, 12.5, .75), .01);
        assertFalse(clock.ready(2_600, 20, 12.5, 1.2));
    }
}
