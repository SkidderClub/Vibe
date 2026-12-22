package dev.vibe.fabric.module;

import org.junit.Test;
import static org.junit.Assert.*;

public class LegacyPortTest {
    @Test public void scaffoldRangesShareTheirBackingSetting() {
        var settings = new ScaffoldSettings();
        assertEquals(48, settings.options.size());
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
        click.cooldownMedian.set("0.96");
        assertEquals(.96, click.cooldownMedian.decimal(), .0001);
        click.cooldownMedian.set("0.6");
        assertEquals(.75, click.cooldownMedian.decimal(), .0001);
        click.cooldownMode.set("Basic");
        click.cooldown.set("0.8;0.93");
        assertEquals("0.8;0.93", click.cooldown.value());
        click.cooldown.set("0.6;0.75");
        assertEquals("0.75;0.75", click.cooldown.value());
        assertEquals(1, click.normal(1, 0, .6, 1.2), 0);
        assertEquals(1.2, click.normal(2, 0, .6, 1.2), 0);
        assertEquals(0, click.normal(-1, 0, 0, 6), 0);
    }

    @Test public void auraCriticalModesAreVisibleInCooldownOnly() {
        var aura = new KillAuraModule();
        assertFalse(aura.critical.visible());
        aura.clickingMode.set("Cooldown");
        assertTrue(aura.critical.visible());
        assertEquals("Smart", aura.critical.value());
        aura.critical.set("Always");
        assertEquals("Always", aura.critical.value());
        aura.critical.set("None");
        assertEquals("None", aura.critical.value());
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
