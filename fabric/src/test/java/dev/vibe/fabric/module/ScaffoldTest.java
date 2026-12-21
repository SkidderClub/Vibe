package dev.vibe.fabric.module;

import org.junit.Test;
import static org.junit.Assert.*;

public class ScaffoldTest {
    @Test public void choicesUseHotbarOrderAndDoNotSwitchMidStack() {
        var settings = new ScaffoldSettings();
        var blocks = new ScaffoldBlocks();
        int[] counts = {0, 4, 2, 64, 0, 0, 0, 0, 7};
        for (String mode : new String[]{"Left", "Right", "Highest", "Lowest"}) {
            settings.blockSelection.setValue(mode);
            blocks.reset();
            int chosen = blocks.select(settings, i -> counts[i]);
            assertEquals(switch (mode) {
                case "Left" -> 1;
                case "Right" -> 8;
                case "Highest" -> 3;
                default -> 2;
            }, chosen);
            assertEquals(chosen, blocks.select(settings, i -> i == chosen ? 12 : 1));
        }
    }

    @Test public void switchesAtReserveAndSpendsTheLastPartialStacks() {
        var settings = new ScaffoldSettings();
        settings.keepBlocks.setRange(3, 3);
        var blocks = new ScaffoldBlocks();
        int[] counts = {0, 4, 2, 64, 0, 0, 0, 0, 0};
        assertEquals(1, blocks.select(settings, i -> counts[i]));
        counts[1] = 3;
        assertFalse(blocks.canSpend(3));
        assertEquals(3, blocks.select(settings, i -> counts[i]));
        counts[3] = 0;
        assertEquals(2, blocks.select(settings, i -> counts[i]));
        assertTrue(blocks.canSpend(2));
        counts[2] = 0;
        assertEquals(1, blocks.select(settings, i -> counts[i]));
        counts[1] = 0;
        assertEquals(-1, blocks.select(settings, i -> counts[i]));
        assertFalse(blocks.canSpend(0));
    }

    @Test public void reserveIsRememberedPerSlotAndRestockingMakesTheSlotEligible() {
        var settings = new ScaffoldSettings();
        settings.keepBlocks.setRange(3, 3);
        var blocks = new ScaffoldBlocks();
        int[] counts = {4, 5, 6, 0, 0, 0, 0, 0, 0};
        assertEquals(0, blocks.select(settings, i -> counts[i]));
        counts[0] = 3;
        assertEquals(1, blocks.select(settings, i -> counts[i]));
        counts[1] = 3;
        settings.keepBlocks.setRange(1, 1);
        assertEquals(2, blocks.select(settings, i -> counts[i]));
        counts[0] = 4;
        counts[2] = 1;
        assertEquals(0, blocks.select(settings, i -> counts[i]));
    }

    @Test public void bridgeAndCornerHaveDifferentDiagonalTolerances() {
        for (int quadrant = -8; quadrant <= 8; quadrant++) {
            float axis = quadrant * 90f;
            assertFalse(ScaffoldBridge.diagonal(axis, 22.5f));
            assertTrue(ScaffoldBridge.diagonal(axis + 30, 22.5f));
            assertFalse(ScaffoldBridge.diagonal(axis + 30, 10));
            assertTrue(ScaffoldBridge.diagonal(axis + 45, 10));
            assertFalse(ScaffoldBridge.diagonal(axis + 55, 10));
        }
    }
}
