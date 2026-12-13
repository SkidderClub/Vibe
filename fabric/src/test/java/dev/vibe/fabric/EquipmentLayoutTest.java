package dev.vibe.fabric;

import dev.vibe.inventory.InventorySlots;
import org.junit.Test;
import static org.junit.Assert.*;

public class EquipmentLayoutTest {
    private enum Rule { SHIELD, ROCKET, ELYTRA, DISC }

    @Test public void offhandSurvivesLegacyBinAndArmorRoundTrip() {
        var layout = InventorySlots.decode("music-rules=1;40=DISC;37=ELYTRA", Rule.class, t -> true);
        layout.set(InventorySlots.OFFHAND, Rule.ROCKET);
        layout.set(3, Rule.ROCKET);
        var restored = InventorySlots.decode(layout.encode(), Rule.class, t -> true);
        assertTrue(restored.hasRule(45, Rule.ROCKET));
        assertTrue(restored.hasRule(39, Rule.ROCKET));
        assertTrue(restored.hasRule(6, Rule.ELYTRA));
        assertFalse(restored.isDropType(Rule.ROCKET));
        assertTrue(restored.isDropType(Rule.DISC));
        assertEquals(2, restored.getDropBinSize());
    }

    @Test public void movingARuleFromBinToOffhandRemovesTheDropRule() {
        var layout = InventorySlots.decode("40=SHIELD;41=DISC", Rule.class, t -> true);
        layout.set(InventorySlots.OFFHAND, Rule.SHIELD);
        assertFalse(layout.isDropType(Rule.SHIELD));
        assertEquals(Rule.DISC, layout.get(40));
        assertEquals(Rule.SHIELD, layout.get(InventorySlots.OFFHAND));
    }
}
