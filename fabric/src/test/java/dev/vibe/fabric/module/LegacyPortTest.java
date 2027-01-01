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

    @Test public void auraHasTheAdvancedCooldownOfLeftClicker() {
        var aura = new KillAuraModule();
        assertFalse(aura.cooldownStyle.visible());
        assertFalse(aura.criticalChance.visible());
        aura.clickingMode.set("Cooldown");
        assertTrue(aura.cooldown.visible());
        assertFalse(aura.reachMedian.visible());
        aura.cooldownStyle.set("Advanced");
        assertFalse(aura.cooldown.visible());
        var click = new LeftClickerModule();
        for (var option : java.util.List.of(click.reachVariance, click.cooldownMedian, click.cooldownVariance,
                click.delayMedian, click.delayVariance, click.smartFail, click.criticalChance)) {
            var copy = aura.module.options().stream().filter(o -> o.label().equals(option.label())).findFirst().orElseThrow();
            assertTrue(copy.label(), copy.visible());
            assertEquals(option.value(), copy.value());
            assertEquals(option.maximum(), copy.maximum(), 0);
        }
        aura.criticalChance.set("35");
        assertEquals("Smart", aura.criticalModeFor(34));
        assertEquals("None", aura.criticalModeFor(35));
    }

    @Test public void customRotationsFoldWithoutLosingSettings() {
        var aura = new KillAuraModule();
        assertFalse(aura.hand.best.visible());
        assertTrue(aura.yawAimpoint.visible());
        aura.rotationMode.set("Custom");
        assertFalse(aura.yawAimpoint.visible());
        assertTrue(aura.hand.best.shown());
        assertTrue(aura.hand.magnet.visible());
        assertFalse(aura.hand.magnet.shown());
        var heading = aura.hand.magnet.parent();
        heading.widget().press(null, 0, 0);
        assertTrue(aura.hand.magnet.shown());
        assertFalse(heading.persistent());
        assertFalse(heading.text());
        aura.clickingMode.set("Cooldown");
        assertFalse(aura.hand.earlyClick.visible());
        var labels = aura.module.options().stream().map(o -> Modules.key(o.label())).toList();
        assertEquals(labels.size(), new java.util.HashSet<>(labels).size());
        for (var option : aura.hand.options)
            if (option.widget() == null && !option.text()) assertFalse(option.label(), option.hint().isEmpty());
        aura.hand.curves.set("2");
        assertEquals(2, aura.hand.profile().shape().curves().size());
    }

    @Test public void leftClickerCriticalWaitChanceUsesTheSelectedModeAndRoll() {
        var click = new LeftClickerModule();
        assertFalse(click.criticalChance.visible());
        click.mode.set("Cooldown");
        assertFalse(click.criticalChance.visible());
        click.critical.set("Smart");
        assertTrue(click.criticalChance.visible());
        assertEquals(100, click.criticalChance.number());
        assertEquals("Smart", click.criticalModeFor(99));

        click.criticalChance.set("35");
        assertEquals("Smart", click.criticalModeFor(34));
        assertEquals("None", click.criticalModeFor(35));
        click.critical.set("Always");
        assertEquals("Always", click.criticalModeFor(34));
        click.criticalChance.set("0");
        assertEquals("None", click.criticalModeFor(0));
        click.mode.set("CPS");
        assertFalse(click.criticalChance.visible());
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
