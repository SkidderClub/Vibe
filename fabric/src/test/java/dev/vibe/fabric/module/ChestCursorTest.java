package dev.vibe.fabric.module;

import java.util.List;
import net.minecraft.world.inventory.Slot;
import org.junit.Test;
import static org.junit.Assert.*;

public class ChestCursorTest {
    @Test public void advancedFollowsLastSlotAndBreaksTiesInContainerOrder() {
        var rng = new java.util.Random(1);
        var left = new Slot(null, 0, 62, 80, Slot.Section.CONTAINER);
        var right = new Slot(null, 1, 98, 80, Slot.Section.CONTAINER);
        var far = new Slot(null, 2, 44, 80, Slot.Section.CONTAINER);
        var items = List.of(left, right, far);
        assertEquals(List.of(left, far, right), InventoryAutomationModules.plan(items, 88, 88, 0, rng));
        assertEquals(3, items.size());
        var bottom = new Slot(null, 3, 80, 107, Slot.Section.CONTAINER);
        var path = InventoryAutomationModules.plan(List.of(left, right, far, bottom), 88, 115, 100, rng);
        assertSame(bottom, path.getFirst());
        assertEquals(4, new java.util.HashSet<>(path).size());
        assertEquals(4, path.size());
        assertNotSame(left, InventoryAutomationModules.plan(List.of(left, right), 88, 88, 100, rng).getFirst());
    }
}
