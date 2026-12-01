package dev.vibe.module.impl.movement;

import org.junit.Test;

import static org.junit.Assert.*;

public class TargetStrafeRadiusTest {
    @Test
    public void fadeReachesBothColorsAndBlendsOnBothSidesOfTheRing() {
        TargetStrafeModule module = new TargetStrafeModule();
        int first = 0x80F00000;
        int second = 0xE00000F0;
        module.color.setValue(first);
        module.radiusFadeColor.setValue(second);
        module.radiusColorMode.setValue("Fade");

        assertEquals(first, module.radiusColor(0));
        assertEquals(second, module.radiusColor(.5));
        assertEquals(0xB0780078, module.radiusColor(.25));
        assertEquals(module.radiusColor(.25), module.radiusColor(.75));
        assertEquals(module.radiusColor(-.125), module.radiusColor(.875));
        assertEquals(first, module.radiusColor(1));
    }

    @Test
    public void rainbowWrapsAndPreservesOpacityAndStaticKeepsTheSavedColor() {
        TargetStrafeModule module = new TargetStrafeModule();
        module.color.setValue(0x997ACFFF);
        assertEquals(0x997ACFFF, module.radiusColor(.3));
        assertFalse(module.radiusRotateSpeed.isVisible());

        module.radiusColorMode.setValue("Rainbow");
        assertEquals(module.radiusColor(0), module.radiusColor(1));
        assertEquals(module.radiusColor(-.25), module.radiusColor(.75));
        assertNotEquals(module.radiusColor(0), module.radiusColor(.5));
        assertEquals(0x99, module.radiusColor(.5) >>> 24);
        assertTrue(module.radiusRotateSpeed.isVisible());
        assertFalse(module.radiusFadeColor.isVisible());

        module.radiusColorMode.setValue("Fade");
        assertTrue(module.radiusFadeColor.isVisible());
        module.preview.setEnabled(false);
        assertFalse(module.radiusFadeColor.isVisible());
        assertFalse(module.radiusRotateSpeed.isVisible());
    }
}
