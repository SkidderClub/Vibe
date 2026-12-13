package dev.vibe.fabric.rotation;

import dev.vibe.combat.RotationMath;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;
import org.junit.Test;
import static org.junit.Assert.*;

public class MoveFixTest {
    @Test public void silentKeysMatchLegacyGridAtReducedSpeed() {
        assertEquals(new Vec2(0, 1), MoveFix.closestKeys(new Vec2(0, .3f), 0, 25));
        assertEquals(new Vec2(1, 1), MoveFix.closestKeys(new Vec2(0, .3f), 0, 35));
        for (int yaw = -360; yaw <= 360; yaw++)
            assertNotEquals(Vec2.ZERO, MoveFix.closestKeys(new Vec2(.3f, .3f), 0, yaw));
    }

    @Test public void adjacentYawStaysContinuousAcrossBoundary() {
        assertEquals(181f, RotationMath.nearest(-179f, 179f), 0);
        assertEquals(721f, RotationMath.nearest(1f, 719f), 0);
    }

    @Test public void rebasePreservesMagnitudeAndConvertsTheYawFrame() {
        Vec2 input = new Vec2(0, .8f);
        Vec2 rotated = MoveFix.rebase(input, 90, 0);
        assertEquals(-.8f, rotated.x, .0001f);
        assertEquals(0, rotated.y, .0001f);
        Vec2 restored = MoveFix.rebase(rotated, 0, 90);
        assertEquals(input.x, restored.x, .0001f);
        assertEquals(input.y, restored.y, .0001f);
    }

    @Test public void silentCorrectionPreservesJumpSneakAndSprint() {
        var input = new Input(true, false, false, false, true, true, true);
        var right = MoveFix.correctedInput(input, 0, 90);
        assertEquals(new Input(false, false, true, false, true, true, true), right);
        assertSame(Input.EMPTY, MoveFix.correctedInput(Input.EMPTY, 0, 90));
    }
}
