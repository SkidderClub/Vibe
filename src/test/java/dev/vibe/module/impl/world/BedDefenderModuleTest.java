package dev.vibe.module.impl.world;

import com.mojang.authlib.GameProfile;
import dev.vibe.combat.ProjectileFixture;
import dev.vibe.features.BedDefenseLayout;
import dev.vibe.features.BedDefenseLayout.Material;
import dev.vibe.inventory.AutomationFixture;
import dev.vibe.module.impl.movement.MoveFixModule;
import dev.vibe.path.PathTestFixture;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.block.BlockBed;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.multiplayer.PlayerControllerMP;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MovementInput;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderSurface;
import org.junit.Test;
import static org.junit.Assert.*;

public class BedDefenderModuleTest {
    private static final BlockPos FOOT = new BlockPos(0, 64, 0);

    @Test public void mirrorsAcrossBothBedAxesAndRoundTripsOnlyValidCells() {
        Map<BlockPos, Material> layout = new LinkedHashMap<>();
        BlockPos side = new BlockPos(1, 0, 0);
        BedDefenseLayout.edit(layout, side, Material.WOOD, true, true);
        assertEquals(4, layout.size());
        assertTrue(layout.containsKey(new BlockPos(-1, 0, 1)));
        BedDefenseLayout.edit(layout, BedDefenseLayout.FOOT.up(), Material.WATER, true, true);
        BedDefenseLayout.edit(layout, new BlockPos(1, -1, 0), Material.OBSIDIAN, true, true);
        assertEquals(6, layout.size());
        assertEquals(layout, BedDefenseLayout.decode(BedDefenseLayout.encode(layout)));
        assertEquals(FOOT.west(), BedDefenseLayout.toWorld(FOOT, EnumFacing.WEST, BedDefenseLayout.HEAD));
        assertEquals(FOOT.south(), BedDefenseLayout.toWorld(FOOT, EnumFacing.WEST, side));
        assertTrue(BedDefenseLayout.waterFlow(layout).size() > 2);
        BedDefenseLayout.edit(layout, side, null, true, true);
        assertEquals(2, layout.size());
    }

    @Test public void roofSneaksAndWaitsForTheNextInputPassBeforeClicking() throws Exception {
        try (AutomationFixture f = new AutomationFixture()) {
            Fixture world = prepare(f);
            Controller controller = new Controller(f);
            f.mc.playerController = controller;
            f.player.inventory.mainInventory[7] = new ItemStack(Blocks.wool, 1, 14);
            BedDefenderModule module = register(f, BedDefenseLayout.FOOT.up(), Material.WOOL);
            module.applyRotation();
            module.input(f.player.movementInput);
            assertTrue(f.player.isSneaking());
            module.afterWalking();
            assertEquals(0, controller.placements);
            module.applyRotation();
            BedDefenderModule.prepareInputHook();
            BedDefenderModule.prepareInputHook();
            assertEquals(1, controller.placements);
            assertSame(Blocks.wool, world.getBlockState(FOOT.up()).getBlock());
            assertNull(f.player.inventory.mainInventory[7]);
            assertEquals(0, f.player.inventory.currentItem);
            f.player.movementInput.sneak = false;
            module.applyRotation();
            module.input(f.player.movementInput);
            assertFalse(f.player.isSneaking());
        }
    }

    @Test public void presetsContainStackedLayersAndStoreIndependentCopies() {
        BedDefenderModule module = new BedDefenderModule();
        Map<BlockPos, Material> butterfly = module.readLayout("Butterfly");
        assertEquals(12L, butterfly.values().stream().filter(material -> material == Material.ENDSTONE).count());
        assertEquals(16L, butterfly.values().stream().filter(material -> material == Material.GLASS).count());
        assertSame(Material.WOOL, module.readLayout("ThirtyVirus").get(BedDefenseLayout.HEAD.up(2)));
        assertFalse(module.getSettings().stream().anyMatch(setting -> setting.getRawName().equals("Preset") && setting.isVisible()));
        assertTrue(module.savePreset("My Butterfly", butterfly));
        butterfly.clear();
        assertEquals(28, module.readSavedPreset("My Butterfly").size());
        assertEquals(28, module.readLayout("Butterfly").size());
    }

    @Test public void movesOnlyAcrossSupportedGroundAndReleasesInputWhenWithinReach() throws Exception {
        try (AutomationFixture f = new AutomationFixture()) {
            Fixture world = prepare(f);
            Controller controller = new Controller(f);
            f.mc.playerController = controller;
            f.player.inventory.mainInventory[7] = new ItemStack(Blocks.wool, 1);
            BedDefenderModule module = register(f, BedDefenseLayout.FOOT.up(), Material.WOOL);
            MoveFixModule fix = f.base.modules.getModule(MoveFixModule.class);
            movePlayer(f, -6.5);
            module.moveToIt.setEnabled(true);
            module.applyRotation();
            module.input(f.player.movementInput);
            assertFalse("No route over the void", fix.hasForcedMovement());

            for (int z = -8; z <= 2; z++) for (int x = -2; x <= 2; x++) {
                world.blocks.put(new BlockPos(x, 63, z), Blocks.stone.getDefaultState());
            }
            PathTestFixture.set(BedDefenderModule.class, module, "nextApproachScan", 0L);
            module.applyRotation();
            module.input(f.player.movementInput);
            assertTrue(fix.ownsForcedMovement(module.getId()));
            f.player.movementInput.moveStrafe = 1;
            module.input(f.player.movementInput);
            assertFalse("Manual movement takes priority", fix.hasForcedMovement());
            f.player.movementInput.moveStrafe = 0;

            movePlayer(f, -2.25);
            tick(f, module);
            assertFalse(fix.hasForcedMovement());
            assertEquals(1, controller.placements);
        }
    }

    private static void movePlayer(AutomationFixture f, double z) {
        f.player.posZ = f.player.prevPosZ = z;
        f.player.setEntityBoundingBox(new AxisAlignedBB(.2, 64, z - .3, .8, 65.8, z + .3));
    }

    @Test public void waterPlacesOnlyTheSourceThroughTheBucketAction() throws Exception {
        try (AutomationFixture f = new AutomationFixture()) {
            Fixture world = prepare(f);
            Controller controller = new Controller(f);
            f.mc.playerController = controller;
            f.player.inventory.mainInventory[7] = new ItemStack(Items.water_bucket);
            BedDefenderModule module = register(f, BedDefenseLayout.FOOT.up(), Material.WATER);
            tick(f, module);
            assertEquals(1, controller.waterUses);
            assertEquals(0, controller.placements);
            assertSame(Blocks.water, world.getBlockState(FOOT.up()).getBlock());
            assertTrue(world.isAirBlock(FOOT.east()));
            assertEquals(0, f.player.inventory.currentItem);
        }
    }

    @Test public void raycastRejectsAnObstructionAndOwnBedRequiresMatchingWool() throws Exception {
        try (AutomationFixture f = new AutomationFixture()) {
            Fixture world = prepare(f);
            Controller controller = new Controller(f);
            f.mc.playerController = controller;
            f.player.inventory.mainInventory[7] = new ItemStack(Blocks.wool, 2, 11);
            PathTestFixture.set(EntityPlayer.class, f.player, "gameProfile", new GameProfile(UUID.randomUUID(), "Builder"));
            world.teamData.createTeam("red").setNamePrefix("§c");
            world.teamData.addPlayerToTeam("Builder", "red");
            world.blocks.put(FOOT.east(), Blocks.wool.getStateFromMeta(11));
            BedDefenderModule module = register(f, BedDefenseLayout.FOOT.up(), Material.WOOL);
            module.onlyOwnBed.setEnabled(true);
            module.raycast.setEnabled(false);
            tick(f, module);
            assertEquals(0, controller.placements);

            world.blocks.put(FOOT.east(), Blocks.wool.getStateFromMeta(14));
            world.blocks.put(FOOT.north().up(), Blocks.stone.getDefaultState());
            PathTestFixture.set(BedDefenderModule.class, module, "nextBedScan", 0L);
            module.raycast.setEnabled(true);
            tick(f, module);
            assertEquals(0, controller.placements);
            module.raycast.setEnabled(false);
            tick(f, module);
            assertEquals(1, controller.placements);
        }
    }

    private static void tick(AutomationFixture f, BedDefenderModule module) {
        module.applyRotation();
        BedDefenderModule.prepareInputHook();
        f.player.movementInput.sneak = false;
        module.input(f.player.movementInput);
        module.afterWalking();
        BedDefenderModule.prepareInputHook();
    }

    private static BedDefenderModule register(AutomationFixture f, BlockPos cell, Material material) {
        f.base.modules.registerDynamic(new MoveFixModule());
        BedDefenderModule module = new BedDefenderModule();
        f.base.modules.registerDynamic(module);
        Map<BlockPos, Material> layout = new LinkedHashMap<>();
        layout.put(cell, material);
        module.applyLayout(BedDefenseLayout.CUSTOM, layout);
        module.onlyOwnBed.setEnabled(false);
        module.rotationSpeed.setRange(180, 180);
        module.setEnabled(true);
        return module;
    }

    private static Fixture prepare(AutomationFixture f) throws Exception {
        Fixture world = PathTestFixture.allocate(Fixture.class);
        world.blocks = new HashMap<>();
        world.teamData = new Scoreboard();
        world.loaded = true;
        PathTestFixture.set(World.class, world, "isRemote", true);
        PathTestFixture.set(World.class, world, "provider", new WorldProviderSurface());
        f.mc.theWorld = world;
        f.player.worldObj = world;
        f.player.movementInput = new MovementInput();
        PathTestFixture.set(EntityPlayer.class, f.player, "eyeHeight", 1.62F);
        f.player.posX = f.player.prevPosX = .5;
        f.player.posY = f.player.prevPosY = 64;
        f.player.posZ = f.player.prevPosZ = -2.25;
        f.player.setEntityBoundingBox(new AxisAlignedBB(.2, 64, -2.55, .8, 65.8, -1.95));
        IBlockState bed = Blocks.bed.getDefaultState().withProperty(BlockBed.FACING, EnumFacing.SOUTH);
        world.blocks.put(FOOT, bed.withProperty(BlockBed.PART, BlockBed.EnumPartType.FOOT));
        world.blocks.put(FOOT.south(), bed.withProperty(BlockBed.PART, BlockBed.EnumPartType.HEAD));
        f.player.inventory.mainInventory[0] = new ItemStack(Items.stone_sword);
        return world;
    }

    private static final class Fixture extends ProjectileFixture.TestWorld {
        Scoreboard teamData;
        @Override public Scoreboard getScoreboard() { return teamData; }
    }

    private static final class Controller extends PlayerControllerMP {
        int placements, waterUses;
        Controller(AutomationFixture f) { super(f.mc, f.queue); }

        @Override public boolean onPlayerRightClick(EntityPlayerSP player, WorldClient world, ItemStack stack,
                BlockPos anchor, EnumFacing face, Vec3 point) {
            assertTrue(player.isSneaking());
            assertEquals(7, player.inventory.currentItem);
            assertSame(stack, player.getHeldItem());
            ((Fixture)world).blocks.put(anchor.offset(face), Blocks.wool.getStateFromMeta(stack.getMetadata()));
            stack.stackSize--;
            placements++;
            return true;
        }

        @Override public boolean sendUseItem(EntityPlayer player, World world, ItemStack stack) {
            assertSame(Items.water_bucket, stack.getItem());
            assertEquals(7, player.inventory.currentItem);
            Vec3 eye = player.getPositionEyes(1), facing = player.getLook(1);
            net.minecraft.util.MovingObjectPosition hit = world.rayTraceBlocks(eye,
                    eye.addVector(facing.xCoord * 5, facing.yCoord * 5, facing.zCoord * 5), false, true, false);
            assertNotNull(hit);
            assertEquals(FOOT, hit.getBlockPos());
            assertEquals(EnumFacing.UP, hit.sideHit);
            ((Fixture)world).blocks.put(hit.getBlockPos().up(), Blocks.water.getDefaultState());
            player.inventory.mainInventory[7] = new ItemStack(Items.bucket);
            waterUses++;
            return true;
        }
    }
}
