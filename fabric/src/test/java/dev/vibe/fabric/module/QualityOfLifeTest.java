package dev.vibe.fabric.module;

import static org.junit.Assert.*;

import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

public class QualityOfLifeTest {
    @Test public void recognizesLegacySidebarTitlesOnly() {
        assertEquals("Skywars", QualityOfLife.mode("§6Sky Wars §7Doubles"));
        assertEquals("Bedwars", QualityOfLife.mode("BEDWARS"));
        assertEquals("Survivalgames", QualityOfLife.mode("Blitz SG"));
        assertEquals("Survivalgames", QualityOfLife.mode("Survival Games"));
        assertEquals("Pit", QualityOfLife.mode("THE PIT"));
        assertEquals("", QualityOfLife.mode("Capital City"));
        assertEquals("", QualityOfLife.mode(null));
    }

    @Test public void opacityMultipliesExistingAlpha() {
        assertEquals(0x40123456, QualityOfLife.tint(0x80123456, .5f));
        assertEquals(0x00123456, QualityOfLife.tint(0xff123456, 0));
        assertEquals(0x4f000000, QualityOfLife.tint(0x4f000000, 1));
    }

    @Test public void invalidMovementIsRejectedBeforeRendering() {
        var invalid = new Vec3(0, Double.NaN, 0);
        assertTrue(QualityOfLife.valid(new PositionMoveRotation(Vec3.ZERO, Vec3.ZERO, 180, -45)));
        assertFalse(QualityOfLife.valid(new PositionMoveRotation(invalid, Vec3.ZERO, 0, 0)));
        assertFalse(QualityOfLife.valid(new PositionMoveRotation(Vec3.ZERO, invalid, 0, 0)));
        assertFalse(QualityOfLife.valid(new PositionMoveRotation(Vec3.ZERO, Vec3.ZERO, 0, Float.POSITIVE_INFINITY)));
    }
}
