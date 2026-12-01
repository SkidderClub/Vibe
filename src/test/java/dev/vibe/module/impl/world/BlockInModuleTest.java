package dev.vibe.module.impl.world;

import dev.vibe.combat.ProjectileFixture;
import dev.vibe.inventory.AutomationFixture;
import dev.vibe.module.impl.movement.MoveFixModule;
import dev.vibe.path.PathTestFixture;
import java.util.HashMap;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.multiplayer.PlayerControllerMP;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MovementInput;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderSurface;
import org.junit.Test;

import static org.junit.Assert.*;

public class BlockInModuleTest {
    @Test
    public void buildsWallsThenClosesRoofAfterLandingEvenWhenLastBlockIsUsed() throws Exception {
        try (AutomationFixture f = new AutomationFixture()) {
            Controller controller = prepare(f, 10);
            BlockInModule module = register(f);
            module.delay.setValue(0D);
            module.rotationSpeed.setValue(180D);
            for (int i = 0; i < 8; i++) {
                module.applyRotation();
                module.afterWalking();
            }
            BlockPos feet = new BlockPos(0, 64, 0);
            for (EnumFacing side : EnumFacing.Plane.HORIZONTAL) {
                assertSame(Blocks.wool, f.mc.theWorld.getBlockState(feet.offset(side)).getBlock());
                assertSame(Blocks.wool, f.mc.theWorld.getBlockState(feet.up().offset(side)).getBlock());
            }

            module.applyRotation();
            MovementInput jump = new MovementInput();
            module.input(jump);
            assertTrue("With no roof support, jump to extend a wall", jump.jump);
            position(f.player, .5, 64.8, .5);
            f.player.onGround = false;
            module.applyRotation();
            module.afterWalking();
            assertEquals(9, controller.placements);
            module.applyRotation();
            module.afterWalking();
            assertTrue(f.mc.theWorld.isAirBlock(feet.up(2)));

            position(f.player, .5, 64, .5);
            f.player.onGround = true;
            module.applyRotation();
            module.afterWalking();
            assertSame(Blocks.wool, f.mc.theWorld.getBlockState(feet.up(2)).getBlock());
            assertNull(f.player.inventory.mainInventory[7]);
            assertEquals(0, f.player.inventory.currentItem);
            module.applyRotation();
            assertFalse(module.isEnabled());
        }
    }

    @Test
    public void centerYieldsToManualInputAndDelayPreventsBackToBackPlacements() throws Exception {
        try (AutomationFixture f = new AutomationFixture()) {
            Controller controller = prepare(f, 12);
            BlockInModule module = register(f);
            MoveFixModule fix = f.base.modules.getModule(MoveFixModule.class);
            module.delay.setValue(1000D);
            module.rotationSpeed.setValue(180D);
            position(f.player, .25, 64, .5);
            module.applyRotation();
            assertTrue(fix.ownsRotation(module.getId()));
            module.input(new MovementInput());
            assertTrue(fix.ownsForcedMovement(module.getId()));
            MovementInput manual = new MovementInput();
            manual.moveForward = 1;
            module.input(manual);
            assertFalse(fix.hasForcedMovement());
            assertEquals(1, manual.moveForward, 0);
            module.center.setEnabled(false);
            module.input(new MovementInput());
            assertFalse(fix.hasForcedMovement());

            module.afterWalking();
            assertEquals(1, controller.placements);
            module.applyRotation();
            module.afterWalking();
            assertEquals(1, controller.placements);
            module.setEnabled(false);
            assertFalse(fix.ownsRotation(module.getId()));
        }
    }

    private static BlockInModule register(AutomationFixture f) {
        f.base.modules.registerDynamic(new MoveFixModule());
        BlockInModule module = new BlockInModule();
        f.base.modules.registerDynamic(module);
        module.setEnabled(true);
        return module;
    }

    private static Controller prepare(AutomationFixture f, int count) throws Exception {
        ProjectileFixture.TestWorld world = PathTestFixture.allocate(ProjectileFixture.TestWorld.class);
        world.blocks = new HashMap<>();
        world.loaded = true;
        PathTestFixture.set(World.class, world, "isRemote", true);
        PathTestFixture.set(World.class, world, "provider", new WorldProviderSurface());
        BlockPos floor = new BlockPos(0, 63, 0);
        world.blocks.put(floor, Blocks.stone.getDefaultState());
        for (EnumFacing side : EnumFacing.Plane.HORIZONTAL) world.blocks.put(floor.offset(side), Blocks.stone.getDefaultState());
        f.mc.theWorld = world;
        f.player.worldObj = world;
        // The shared inventory fixture allocates its player without a constructor.
        PathTestFixture.set(EntityPlayer.class, f.player, "eyeHeight", 1.62F);
        position(f.player, .5, 64, .5);
        f.player.inventory.mainInventory[0] = new ItemStack(Items.stone_sword);
        f.player.inventory.mainInventory[7] = new ItemStack(Blocks.wool, count);
        Controller controller = new Controller(f);
        f.mc.playerController = controller;
        return controller;
    }

    private static void position(EntityPlayerSP player, double x, double y, double z) {
        player.posX = player.prevPosX = x;
        player.posY = player.prevPosY = y;
        player.posZ = player.prevPosZ = z;
        player.setEntityBoundingBox(new AxisAlignedBB(x - .3, y, z - .3, x + .3, y + 1.8, z + .3));
    }

    private static final class Controller extends PlayerControllerMP {
        int placements;

        Controller(AutomationFixture f) { super(f.mc, f.queue); }

        @Override public boolean onPlayerRightClick(EntityPlayerSP player, WorldClient world, ItemStack stack,
                BlockPos pos, EnumFacing side, Vec3 hit) {
            assertEquals(7, player.inventory.currentItem);
            assertSame(stack, player.getHeldItem());
            IBlockState state = Blocks.wool.getDefaultState();
            ((ProjectileFixture.TestWorld) world).blocks.put(pos.offset(side), state);
            stack.stackSize--;
            placements++;
            return true;
        }
    }
}
