package dev.vibe.fabric.render;

import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static dev.vibe.fabric.render.TrajectoryOverlay.Flight.*;
import static org.junit.Assert.assertEquals;

public class TrajectoryOverlayTest {
    @Test public void snowballFallsBeforeItsFirstMovementStep() {
        Vec3 launched = new Vec3(0, 0, 1.5);
        Vec3 firstStep = THROWABLE.beforeMove(launched, false);
        assertEquals(-.03 * .99f, firstStep.y, 1e-8);
        assertEquals(1.5 * .99f, firstStep.z, 1e-8);
        assertEquals(firstStep, THROWABLE.afterMove(firstStep, false));
    }

    @Test public void arrowAppliesGravityAfterItsFirstMovementStep() {
        Vec3 launched = new Vec3(0, 0, 3);
        Vec3 firstStep = ARROW.beforeMove(launched, false);
        assertEquals(launched, firstStep);
        assertEquals(-.05, ARROW.afterMove(firstStep, false).y, 1e-8);
    }

    @Test public void fireChargeFollowsTheAimWithoutGravity() {
        Vec3 horizontal = FIREBALL.launchVelocity(0, 0, 1.5f);
        assertEquals(0, horizontal.y, 0);
        Vec3 aimedUp = FIREBALL.launchVelocity(-20, 45, 1.5f);
        Vec3 step = aimedUp;
        for (int tick = 0; tick < 40; tick++) {
            step = FIREBALL.beforeMove(step, tick < 10);
            assertEquals(aimedUp, step);
            step = FIREBALL.afterMove(step, tick < 10);
        }
        assertEquals(aimedUp, step);
    }

    @Test public void bottleAndPotionUseTheirOwnPitch() {
        double launchRise = Math.sin(Math.toRadians(20));
        double directionY = launchRise / Math.sqrt(1 + launchRise * launchRise);
        assertEquals(directionY * .7f, EXPERIENCE.launchVelocity(0, 0, .7f).y, 1e-4);
        assertEquals(directionY * .5f, POTION.launchVelocity(0, 0, .5f).y, 1e-4);
        assertEquals(0, THROWABLE.launchVelocity(0, 0, 1.5f).y, 1e-8);
    }
}
