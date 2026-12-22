package dev.vibe.fabric.module;

import dev.vibe.fabric.module.ScaffoldPrediction.Cell;
import dev.vibe.fabric.module.ScaffoldPrediction.Motion;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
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

    private static Motion start(double yaw, boolean moving, double jump) {
        return new Motion(new Vec3(.5, 1, .5), Vec3.ZERO, yaw, moving, true, true, jump, .08);
    }

    private static Cell island(BlockPos pos) { return pos.equals(BlockPos.ZERO) ? Cell.SOLID : Cell.SPACE; }

    @Test public void previewCountsOnlyNewBlocksAndStopsAtWallsAndUnloadedCells() {
        var m = start(0, true, 0);
        assertTrue(ScaffoldPrediction.trace(m, 0, null, 20, 0, ScaffoldTest::island).isEmpty());
        assertEquals(List.of(new BlockPos(0, 0, 1), new BlockPos(0, 0, 3)),
                ScaffoldPrediction.trace(m, 0, null, 20, 2, pos ->
                        pos.equals(new BlockPos(0, 0, 2)) ? Cell.SOLID : island(pos)));
        assertEquals(2, ScaffoldPrediction.trace(m, 0, null, 20, 64, pos ->
                pos.equals(new BlockPos(0, 1, 3)) ? Cell.SOLID : island(pos)).size());
        assertEquals(3, ScaffoldPrediction.trace(m, 0, null, 20, 64, pos ->
                pos.getZ() >= 4 ? Cell.STOP : island(pos)).size());
        assertEquals(4, ScaffoldPrediction.trace(m, 0, null, 4, 64, ScaffoldTest::island).size());
    }

    @Test public void previewDiagonalsUseOneBlockPerFaceAndStopMidCorner() {
        for (int yaw : new int[]{45, 135, 225, 315}) {
            var path = ScaffoldPrediction.trace(start(yaw, true, 0), 0, null, 20, 7, ScaffoldTest::island);
            assertEquals(7, path.size());
            assertEquals(4, Math.abs(path.getLast().getX()));
            assertEquals(3, Math.abs(path.getLast().getZ()));
            var previous = BlockPos.ZERO;
            for (var pos : path) {
                assertEquals(1, pos.distManhattan(previous));
                previous = pos;
            }
        }
    }

    @Test public void previewAccountsForJumpClearanceTowersAndMissingSupports() {
        var tower = ScaffoldPrediction.trace(start(0, false, .42), 0, null, 20, 3, ScaffoldTest::island);
        assertEquals(List.of(BlockPos.ZERO.above(), BlockPos.ZERO.above(2), BlockPos.ZERO.above(3)), tower);
        var stairs = ScaffoldPrediction.trace(start(-45, true, .42), 0, null, 20, 16, ScaffoldTest::island);
        assertEquals(16, stairs.size());
        assertTrue(stairs.getLast().getY() > 1);
        for (int i = 1; i < stairs.size(); i++) assertEquals(1, stairs.get(i).distManhattan(stairs.get(i - 1)));
        var airborne = new Motion(new Vec3(.5, 2.2, 2.5), Vec3.ZERO, 0, true, true, false, 0, .08);
        assertEquals(List.of(BlockPos.ZERO.south(), BlockPos.ZERO.south(2)),
                ScaffoldPrediction.trace(airborne, 0, BlockPos.ZERO, 20, 2, ScaffoldTest::island));
        assertTrue(ScaffoldPrediction.trace(airborne, 0, null, 20, 64, pos -> Cell.SPACE).isEmpty());
    }

    @Test public void predictionSettingsFollowTheMasterAndKeepHeightUsesTheActiveJumpMode() {
        var settings = new ScaffoldSettings();
        assertTrue(settings.predictionGlow.isVisible());
        settings.prediction.setEnabled(false);
        assertFalse(settings.predictionPaths.isVisible());
        assertFalse(settings.predictionColor.isVisible());
        assertFalse(settings.predictionLength.isVisible());
        assertFalse(settings.predictionFill.isVisible());
        assertFalse(settings.predictionGlow.isVisible());
        assertTrue(settings.holdHeight(false));
        assertFalse(settings.holdHeight(true));
        settings.jump.setEnabled(true);
        assertFalse(settings.holdHeight(false));
        settings.mode.setValue("Telly");
        assertTrue(settings.autoJump());
        assertTrue(settings.holdHeight(false));
    }
}
