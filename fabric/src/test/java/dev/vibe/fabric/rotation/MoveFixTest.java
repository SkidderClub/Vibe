package dev.vibe.fabric.rotation;

import dev.vibe.combat.RotationMath;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;
import org.junit.Test;
import static org.junit.Assert.*;

public class MoveFixTest {
    @Test public void silentKeysChooseTheNearestNormalizedHeading() {
        assertEquals(new Vec2(0, 1), MoveFix.closestKeys(new Vec2(0, .3f), 0, 20));
        assertEquals(new Vec2(1, 1), MoveFix.closestKeys(new Vec2(0, .3f), 0, 25));
        double minimumDotProduct = Math.cos(Math.toRadians(22.5)) - .00001;
        for (int forward = -1; forward <= 1; forward++) {
            for (int strafe = -1; strafe <= 1; strafe++) {
                if (forward == 0 && strafe == 0) continue;
                Vec2 direction = new Vec2(strafe, forward).normalized();
                for (int yaw = -360; yaw <= 360; yaw++) {
                    Vec2 keys = MoveFix.closestKeys(direction, 172, yaw).normalized();
                    Vec2 corrected = MoveFix.rebase(keys, yaw, 172);
                    assertTrue(direction.x * corrected.x + direction.y * corrected.y >= minimumDotProduct);
                }
            }
        }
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
        var left = MoveFix.correctedInput(input, 0, 90);
        assertEquals(new Input(false, false, true, false, true, true, true), left);
        assertSame(Input.EMPTY, MoveFix.correctedInput(Input.EMPTY, 0, 90));
        assertEquals(new Input(false, false, false, true, true, true, true),
                MoveFix.correctedInput(input, 0, -90));
    }

    @Test public void legacyDirectSettingLoadsAsStrict() {
        var correction = new dev.vibe.fabric.module.Modules().correction;
        correction.set("Direct");
        assertEquals("Strict", correction.value());
    }
}
