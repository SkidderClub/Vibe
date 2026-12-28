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
    private static void reaches(ParkourWorld world, int x, int y, int z) {
        var result = solve(world, x, y, z);
        assertTrue(result.reason(), result.found());
        ParkourState state = new ParkourState(.5, 11, .5);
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
}
