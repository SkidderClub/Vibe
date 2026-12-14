package dev.vibe.fabric.module;

import org.junit.Test;
import static org.junit.Assert.*;

public class HealthSimulationTest {
    @Test public void simulationIsOptIn() {
        var targets = new TargetsModule();
        assertFalse(targets.simulateHealth.on());
        assertTrue(targets.module.options().contains(targets.simulateHealth));
    }

    @Test public void absorptionIsSpentBeforeHeartsAndDoesNotRegenerate() {
        var state = new HealthSimulation.Estimate(24, 0, 60);
        state.grantHearts(4, 2400);
        state.hit(3);
        assertEquals(24, state.hp, 0);
        assertEquals(1, state.extra, 0);
        state.hit(6);
        assertEquals(19, state.hp, 0);
        state.regenerate(0, 2, 100);
        for (int i = 1; i <= 105; i++) state.advance(i);
        assertEquals(23, state.hp, 0);
        assertEquals(0, state.extra, 0);
        state.heal(8);
        assertEquals(24, state.hp, 0);
        state.grantHearts(16, 300);
        state.advance(300);
        assertEquals(0, state.extra, 0);
    }

    @Test public void cooldownCriticalAndMitigation() {
        assertEquals(2, HealthSimulation.melee(10, 0, 5, false), .001);
        assertEquals(18, HealthSimulation.melee(10, 1, 5, true), .001);
        assertEquals(4, HealthSimulation.mitigate(10, 20, 0, 0, 0, 0), .001);
        assertEquals(1.6f, HealthSimulation.mitigate(10, 0, 0, 0, 1, 30), .001);
        assertTrue(HealthSimulation.mitigate(10, 20, 8, 0, 0, 0) < 4);
        assertTrue(HealthSimulation.mitigate(10, 20, 0, 4, 0, 0) > 4);
    }
}
