package dev.vibe.movement.parkour;

import java.util.Random;
import org.junit.Test;
import static org.junit.Assert.*;

public class ParkourSolverTest {
    private static ParkourWorld world(int... stones) {
        ParkourWorld world = new ParkourWorld(-20, 0, -10, 40, 40, 80);
        for (int i = 0; i < stones.length; i += 3) world.set(stones[i], stones[i + 1], stones[i + 2], ParkourCell.STONE);
        return world;
    }

    private static ParkourSolver.Result solve(ParkourWorld world, int x, int y, int z) {
        long end = System.nanoTime() + 30_000_000_000L;
        return ParkourSolver.solve(new ParkourPhysics(world), new ParkourState(.5, 11, .5), x, y, z, () -> System.nanoTime() > end);
    }

    /** The keys alone must lead to the goal, not only the states the search remembered. */
    private static void reaches(ParkourWorld world, int x, int y, int z) { reaches(world, new ParkourState(.5, 11, .5), x, y, z); }

    private static void reaches(ParkourWorld world, ParkourState state, int x, int y, int z) {
        long end = System.nanoTime() + 30_000_000_000L;
        var result = ParkourSolver.solve(new ParkourPhysics(world), state, x, y, z, () -> System.nanoTime() > end);
        assertTrue(result.reason(), result.found());
        ParkourPhysics physics = new ParkourPhysics(world);
        physics.settle(state);
        for (var step : result.steps()) {
            assertTrue(physics.tick(state, step.input()));
            assertEquals(0, state.distance(step.after().x, step.after().y, step.after().z), 0);
        }
        assertTrue(state.ground);
        assertEquals(y + world.get(x, y, z).top(), state.y, 1e-9);
        assertTrue(Math.abs(state.x - x - .5) < .81 && Math.abs(state.z - z - .5) < .81);
    }

    @Test public void aJumpRisesAsHighAsInMinecraft() {
        ParkourState state = new ParkourState(.5, 11, .5);
        ParkourPhysics physics = new ParkourPhysics(world(0, 10, 0));
        physics.settle(state);
        double highest = 0;
        for (int i = 0; i < 11; i++) {
            physics.tick(state, new ParkourInput(false, 0, i == 0));
            highest = Math.max(highest, state.y - 11);
        }
        assertEquals(1.2522, highest, 1e-4);
        physics.tick(state, new ParkourInput(false, 0, false));
        assertTrue(state.ground);
        assertEquals(11, state.y, 0);
    }

    @Test public void crossesGapsUpToFourBlocks() {
        for (int gap = 1; gap <= 4; gap++) reaches(world(0, 10, 0, 0, 10, 1, 0, 10, gap + 2), 0, 10, gap + 2);
    }

    @Test public void movesInFromTheLipAndBrakesOnThePlate() {
        var physics = new ParkourPhysics(world(0, 10, 0, 0, 10, 4));
        var plate = new ParkourGoal(0, 10, 4, false, false, true);
        for (var start : new ParkourState[]{new ParkourState(.5, 11, .5), new ParkourState(-.19, 11, 4.5)}) {
            var result = ParkourSolver.solve(physics, start, java.util.List.of(plate), () -> false);
            assertTrue(result.reason(), result.found());
            var state = result.end().copy();
            assertEquals(.5, state.x, .42);
            assertEquals(4.5, state.z, .42);
            for (var step : result.brake()) assertTrue(physics.tick(state, step.input()));
            assertEquals(.5, state.x, .42);
            assertEquals(4.5, state.z, .42);
        }
    }

    @Test public void saysWhenAJumpIsImpossible() {
        assertFalse(solve(world(0, 10, 0, 0, 10, 6), 0, 10, 6).found());
        assertFalse(solve(world(0, 10, 0, 0, 12, 2), 0, 12, 2).found());
    }

    @Test public void goesAroundAWallAndThroughAStrangeCourse() {
        reaches(world(0, 10, 0, 0, 10, 1, 0, 11, 1, 0, 12, 1, 0, 13, 1, 0, 10, 2), 0, 10, 2);
        Random random = new Random(4);
        ParkourWorld world = world(0, 10, 0);
        int x = 0, y = 10, z = 0;
        for (int i = 0; i < 12; i++) {
            int up = random.nextInt(3) - 1;
            x += random.nextInt(3) - 1;
            y += up;
            z += 2 + random.nextInt(up > 0 ? 2 : 3);
            world.set(x, y, z, i % 3 == 1 ? ParkourCell.solid(.375, 0, .375, .625, 1, .625) : ParkourCell.STONE);
        }
        reaches(world, x, y, z);
    }

    @Test public void keepsOutOfDeadlyBlocks() {
        ParkourWorld world = world(0, 10, 0, 0, 10, 1, 0, 10, 2, 0, 10, 3, 0, 10, 4);
        world.set(0, 11, 2, ParkourCell.DEADLY);
        for (var step : solve(world, 0, 10, 4).steps())
            assertFalse(step.after().y < 12 && Math.abs(step.after().z - 2.5) < .79 && Math.abs(step.after().x - .5) < .79);
        reaches(world, 0, 10, 4);
    }

    /** Honey halves a jump. The way across must not depend on where the player happened to look. */
    @Test public void hopsOffHoneyFromEveryAngle() {
        ParkourWorld world = world(0, 10, 0, 0, 10, 7);
        ParkourCell honey = new ParkourCell(new double[]{.0625, 0, .0625, .9375, .9375, .9375}, .6f, .4f, .5f, 0, false, false, true, true, false, null);
        for (int z : new int[]{1, 2, 4, 5}) world.set(0, 10, z, honey);
        for (float yaw : new float[]{0, 27, 40, -90, 123.4f}) {
            ParkourState start = new ParkourState(.5, 11, .5);
            start.yaw = yaw;
            var result = ParkourSolver.solve(new ParkourPhysics(world, .1f, .42f, .08, 90), start, 0, 10, 7, () -> false);
            assertTrue(yaw + " " + result.reason(), result.found());
            assertTrue(yaw + " searched " + result.searched(), result.searched() < 200_000);
        }
    }

    /** Slime far below throws the player up onto something they could not jump to. */
    /** Too far for a jump: the player has to slide along the honey beside the way. */
    @Test public void slidesAlongHoney() {
        ParkourWorld world = world(0, 10, 0, 0, 10, 1, 0, 5, 12);
        assertFalse(solve(world, 0, 5, 12).found());
        ParkourCell honey = new ParkourCell(new double[]{.0625, 0, .0625, .9375, .9375, .9375}, .6f, .4f, .5f, 0, false, false, true, true, false, null);
        for (int z = 4; z <= 10; z++) for (int y = 4; y <= 12; y++) world.set(1, y, z, honey);
        reaches(world, 0, 5, 12);
    }

    @Test public void landsOnTheRimAroundACake() {
        ParkourWorld world = world(0, 10, 0, 0, 10, 1, 0, 11, 4, 0, 11, 8);
        world.set(0, 12, 4, ParkourCell.solid(.0625, 0, .0625, .9375, .5, .9375));
        reaches(world, 0, 11, 8);
    }

    /** A pane fills no place, but closes the short way. */
    @Test public void goesAroundPanes() {
        ParkourWorld world = world();
        for (int x = -6; x <= 6; x++) for (int z = 0; z <= 8; z++) world.set(x, 10, z, ParkourCell.STONE);
        for (int x = -6; x <= 5; x++) for (int y = 11; y <= 14; y++) world.set(x, y, 4, ParkourCell.solid(0, 0, .4375, 1, 1, .5625));
        reaches(world, 0, 10, 8);
    }

    @Test public void usesSlimeFarBelow() {
        ParkourWorld world = world(0, 23, 0, 0, 23, 1, 0, 17, 14);
        ParkourCell slime = new ParkourCell(new double[]{0, 0, 0, 1, 1, 1}, .8f, 1, 1, 1, false, false, false, true, false, null);
        for (int x = -1; x <= 1; x++) for (int z = 6; z <= 8; z++) world.set(x, 10, z, slime);
        reaches(world, new ParkourState(.5, 24, .5), 0, 17, 14);
    }

    @Test public void floatsUpThroughWater() {
        ParkourWorld world = world(0, 10, 0, 0, 10, 1, 0, 10, 2, 0, 10, 3, 0, 14, 5);
        for (int y = 11; y <= 14; y++) {
            world.set(0, y, 3, ParkourCell.AIR.with(new ParkourCell.Water(y == 14 ? 8 / 9. : 1, 0, 0, -1)));
            for (int[] side : new int[][]{{-1, 3}, {1, 3}, {0, 4}}) world.set(side[0], y, side[1], ParkourCell.STONE);
            if (y > 12) world.set(0, y, 2, ParkourCell.STONE);
        }
        reaches(world, 0, 14, 5);
    }

    @Test public void turnsNoFasterThanAllowed() {
        ParkourWorld world = world(0, 10, 0, 2, 10, 3, -1, 10, 5, 2, 10, 8);
        ParkourState start = new ParkourState(.5, 11, .5);
        start.yaw = 180;
        var result = ParkourSolver.solve(new ParkourPhysics(world, .1f, .42f, .08, 30), start, 2, 10, 8, () -> false);
        assertTrue(result.reason(), result.found());
        float yaw = 180;
        for (var step : result.steps()) {
            assertTrue(Math.abs(net.minecraft.util.Mth.wrapDegrees(step.after().yaw - yaw)) < 30.01);
            yaw = step.after().yaw;
        }
    }

    @Test public void stopsAtAChestOnTheWayAndLeavesOutOneOutOfReach() {
        ParkourWorld world = world(0, 10, 0, 0, 10, 3, 3, 10, 5, 4, 11, 5, 0, 10, 8, 15, 30, 5);
        var goals = java.util.List.of(new ParkourGoal(15, 30, 5, true), new ParkourGoal(4, 11, 5, true), new ParkourGoal(0, 10, 8, false));
        var result = ParkourSolver.solve(new ParkourPhysics(world), new ParkourState(.5, 11, .5), goals, () -> false);
        assertTrue(result.reason(), result.found());
        assertEquals(-1, result.ends()[0]);
        ParkourState stop = result.steps().get(result.ends()[1] - 1).after();
        assertTrue(stop.ground && stop.vx == 0 && stop.vz == 0);
        assertTrue(stop.distance(4.5, 11.5, 5.5) < 5);
        assertEquals(result.steps().size(), result.ends()[2]);
    }

    @Test public void survivesALongFallOntoTheCourse() {
        reaches(world(0, 33, 0, 0, 33, 1, 0, 10, 4, 0, 10, 8), new ParkourState(.5, 34, .5), 0, 10, 8);
        // Every speed a falling player can have.
        ParkourWorld world = world(0, 10, 0, 0, 10, 3, 0, 28, 0);
        for (double speed = -.1; speed > -3.9; speed -= .01) {
            ParkourState start = new ParkourState(.5, 30, .5);
            start.vy = speed;
            assertTrue(ParkourSolver.solve(new ParkourPhysics(world), start, 0, 10, 3, () -> false).reason().length() < 40);
        }
    }

    @Test public void standsBesideAFencePostAndJumpsFarSideways() {
        ParkourWorld world = world(0, 10, 0, 0, 10, 4, 0, 11, 4, 0, 10, 8);
        world.set(0, 11, 4, new ParkourCell(new double[]{.375, 0, .375, .625, 1.5, .625}, .6f, 1, 1, 0, false, true, false, false, false, null));
        reaches(world, 0, 10, 8);
        reaches(world(0, 10, 0, 0, 10, -1, -1, 10, -1, -1, 10, 0, 3, 10, 3), 3, 10, 3);
    }

    @Test public void goesAsFarAsItCanAndStandsStillThere() {
        long end = System.nanoTime() + 3_000_000_000L;
        var result = ParkourSolver.solve(new ParkourPhysics(world(0, 10, 0, 0, 10, 4, 0, 10, 8, 0, 10, 16)), new ParkourState(.5, 11, .5), 0, 10, 16, () -> System.nanoTime() > end);
        assertFalse(result.found());
        assertFalse(result.complete());
        assertTrue(result.end().ground && result.end().vx == 0 && result.end().vz == 0);
        assertEquals(8.5, result.end().z, .81);
    }

    @Test public void joinsTwoModulesAndCanAlwaysStop() {
        ParkourWorld world = world(0, 10, 0, 0, 10, 4, 0, 10, 8, 0, 10, 12, 1, 10, 16);
        ParkourPhysics physics = new ParkourPhysics(world);
        var first = solve(world, 0, 10, 8);
        ParkourState state = first.end().copy();
        for (var step : first.brake()) assertTrue(physics.tick(state, step.input()) && state.ground);
        assertTrue(state.vx == 0 && state.vz == 0);
        var next = ParkourSolver.solve(physics, first.end(), 1, 10, 16, () -> false);
        assertTrue(next.reason(), next.found());
        state = first.end().copy();
        for (var step : next.steps()) physics.tick(state, step.input());
        assertEquals(0, state.distance(next.end().x, next.end().y, next.end().z), 0);
    }
}
