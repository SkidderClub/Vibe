package dev.vibe.fabric.module;

import org.junit.Test;
import static org.junit.Assert.*;

public class LegacyPortTest {
    @Test public void scaffoldRangesShareTheirBackingSetting() {
        var settings = new ScaffoldSettings();
        assertEquals(42, settings.options.size());
        var range = settings.options.stream().filter(o -> o.label().equals("Telly Ticks")).findFirst().orElseThrow();
        assertFalse(range.visible());
        settings.mode.setValue("Telly");
        assertTrue(range.visible());
        range.set("1;7");
        assertEquals(1, settings.tellyTicks.getMinInt());
        settings.tellyTicks.setRange(3, 5);
        assertEquals("3;5", range.value());
    }

    @Test public void advancedSamplingAndControls() {
        var click = new LeftClickerModule();
        assertFalse(click.cooldown.visible());
        click.mode.set("Cooldown");
        assertTrue(click.cooldown.visible());
        assertFalse(click.breakBlocks.visible());
        click.cooldownMode.set("Advanced");
        assertFalse(click.cooldown.visible());
        assertTrue(click.reachVariance.visible());
        assertFalse(click.criticalChance.visible());
        click.critical.set("Smart");
        assertTrue(click.criticalChance.visible());
        assertTrue(click.stationaryCritical.visible());
        assertTrue(click.stationaryCritical.on());
        click.criticalChance.set("0");
        assertTrue(click.criticalWaitSelected(false));
        assertFalse(click.criticalWaitSelected(true));
        click.stationaryCritical.set("Off");
        assertFalse(click.criticalWaitSelected(false));
        click.stationaryCritical.set("On");
        click.critical.set("Always");
        assertFalse(click.stationaryCritical.visible());
        assertFalse(click.criticalWaitSelected(false));
        click.critical.set("Smart");
        click.cooldownMode.set("Basic");
        assertFalse(click.stationaryCritical.visible());
        assertEquals(1, click.normal(1, 0, .6, 1.2), 0);
        assertEquals(1.2, click.normal(2, 0, .6, 1.2), 0);
        assertEquals(0, click.normal(-1, 0, 0, 6), 0);
    }

    @Test public void boostUsesTheSameAimPointOptions() {
        var aim = new AimAssistModule();
        aim.modes.set("Boost");
        assertFalse(aim.mode.visible());
        assertTrue(aim.boostTowards.visible());
        assertTrue(aim.targetArea.visible());
        aim.modes.set("Aim,Boost");
        assertTrue(aim.mode.visible());
        assertTrue(aim.boostTowards.visible());
        assertTrue(aim.targetArea.visible());
    }
}
