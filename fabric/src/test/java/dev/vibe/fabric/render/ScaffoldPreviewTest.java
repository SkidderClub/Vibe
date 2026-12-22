package dev.vibe.fabric.render;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;
import static org.junit.Assert.*;

public class ScaffoldPreviewTest {
    @Test public void projectionClipsOnlyThePartInsideAnotherBlocksSilhouette() {
        var eye = new Vec3(.5, .5, 0);
        // The near cube spans x=[0,1] at z=2. At z=4 its shadow ends at x=1.5.
        var ray = new Vec3(1, 1, 4).subtract(eye);
        var clip = ScaffoldPreview.overlap(eye, ray, Axis.X, new BlockPos(0, 0, 2));
        assertTrue(clip.start() <= 0);
        assertEquals(.5, clip.end(), 1e-8);
        assertNull(ScaffoldPreview.overlap(eye, ray, Axis.X, new BlockPos(0, 0, -3)));
        assertNull(ScaffoldPreview.overlap(eye, ray, Axis.X, new BlockPos(0, 1, 2)));
    }

    @Test public void aGrazingRayKeepsTheOutsideEdgeWhenLookingStraightAhead() {
        var eye = new Vec3(0, 2, -3);
        var ray = new Vec3(0, 1, 0).subtract(eye);
        assertNull(ScaffoldPreview.overlap(eye, ray, Axis.Z, BlockPos.ZERO));
        assertNull(ScaffoldPreview.overlap(eye, ray, Axis.Y, BlockPos.ZERO));
    }
}
