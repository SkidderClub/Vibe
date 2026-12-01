package dev.vibe.combat;

import dev.vibe.module.impl.movement.MoveFixModule;
import dev.vibe.path.PathTestFixture;
import net.minecraft.client.multiplayer.PlayerControllerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public class ManualBlockClickTest {
    @Test public void validClicksProceedAndStaleBlockHitsStayLocal() throws Exception {
        try (PathTestFixture fixture = new PathTestFixture()) {
            fixture.mc.playerController = new PlayerControllerMP(fixture.mc, null) {
                @Override public float getBlockReachDistance() { return 4.5F; }
            };
            fixture.player.inventory = new InventoryPlayer(fixture.player);
            fixture.player.inventory.mainInventory[0] = new ItemStack(Blocks.stone);
            fixture.block(0, 65, 2, Blocks.stone.getDefaultState());
            BlockPos target = new BlockPos(0, 65, 2);
            Vec3 point = new Vec3(.5, 65.62, 2);
            fixture.mc.objectMouseOver = new MovingObjectPosition(point, EnumFacing.NORTH, target);
            assertFalse(MoveFixModule.cancelStaleBlockClick());

            fixture.mc.objectMouseOver = new MovingObjectPosition(point, EnumFacing.UP, target);
            assertTrue("A cached hit on another face must not be sent", MoveFixModule.cancelStaleBlockClick());
            fixture.mc.objectMouseOver = new MovingObjectPosition(point, EnumFacing.NORTH, target);
            fixture.player.rotationYaw = 90;
            assertTrue("A cached hit behind the current view must not be sent", MoveFixModule.cancelStaleBlockClick());

            fixture.player.rotationYaw = 0;
            MoveFixModule moveFix = new MoveFixModule();
            fixture.modules.registerDynamic(moveFix);
            moveFix.setFakeRotation("fixture", 90, 0);
            assertTrue("A manual click must not become a placement under an unrelated rotation", MoveFixModule.cancelStaleBlockClick());

            fixture.player.inventory.mainInventory[0] = new ItemStack(Items.carrot);
            assertFalse("Item use remains on the vanilla path", MoveFixModule.cancelStaleBlockClick());
        }
    }
}
