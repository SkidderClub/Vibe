package dev.vibe.module.impl.world;

import dev.vibe.combat.RotationMath;
import dev.vibe.features.FeatureModule;
import dev.vibe.features.MovementForecast;
import dev.vibe.inventory.HotbarSwitches;
import dev.vibe.inventory.ItemSwitching;
import dev.vibe.inventory.PlayerInventorySession;
import dev.vibe.module.Category;
import dev.vibe.module.impl.combat.AutoBuffModule;
import dev.vibe.module.impl.movement.MoveFixModule;
import dev.vibe.movement.OrbitSteering;
import dev.vibe.setting.BooleanSetting;
import dev.vibe.setting.NumberSetting;
import net.minecraft.block.Block;
import net.minecraft.block.BlockFalling;
import net.minecraft.block.BlockGlass;
import net.minecraft.block.BlockStainedGlass;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovementInput;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

/** Builds four walls and a roof around one grounded position. */
public final class BlockInModule extends FeatureModule {
    public final NumberSetting rotationSpeed = addSetting(new NumberSetting("Rotation Speed", 60, 5, 180, 1));
    public final NumberSetting delay = addSetting(new NumberSetting("Delay (ms)", 100, 0, 1000, 10));
    public final BooleanSetting center = addSetting(new BooleanSetting("Center", true));
    public final ItemSwitching switching = new ItemSwitching(this::addSetting, "Basic");

    private EntityPlayerSP player;
    private WorldClient world;
    private BlockPos base;
    private BlockPos roof;
    private MovingObjectPosition placement;
    private int slot;
    private boolean jumpForRoof;
    private long nextPlacement = Long.MIN_VALUE;

    public BlockInModule() {
        super("Block In", "Build walls and a roof around yourself using hotbar blocks", Category.WORLD);
    }

    @Override public void applyRotation() {
        MoveFixModule fix = module(MoveFixModule.class);
        placement = null;
        jumpForRoof = false;
        if (world != mc.theWorld || player != mc.thePlayer) {
            base = roof = null;
            nextPlacement = Long.MIN_VALUE;
            world = mc.theWorld;
            player = mc.thePlayer;
        }
        if (fix == null) return;
        if (!available(fix)) {
            fix.releaseOwnedState(getId());
            return;
        }
        if (base != null && !insideColumn()) base = roof = null;
        if (player.onGround) {
            BlockPos feet = new BlockPos(player.posX, player.getEntityBoundingBox().minY + .001, player.posZ);
            BlockPos ceiling = new BlockPos(feet.getX(), MathHelper.ceiling_double_int(player.getEntityBoundingBox().maxY - .001), feet.getZ());
            if (!feet.equals(base) || !ceiling.equals(roof)) {
                base = feet;
                roof = ceiling;
            }
        }
        if (base == null) {
            fix.releaseOwnedState(getId());
            return;
        }
        slot = buildingSlot();
        if (now() >= nextPlacement) plan(slot < 0 ? null : player.inventory.mainInventory[slot]);
        if (!isEnabled()) return;
        if (placement == null) {
            fix.clearFakeRotation(getId());
            return;
        }

        Vec3 offset = placement.hitVec.subtract(player.getPositionEyes(1));
        float yaw = (float) Math.toDegrees(Math.atan2(offset.zCoord, offset.xCoord)) - 90;
        float pitch = (float) -Math.toDegrees(Math.atan2(offset.yCoord, Math.hypot(offset.xCoord, offset.zCoord)));
        float limit = rotationSpeed.getFloat();
        float currentYaw = fix.getRotationYaw(), currentPitch = fix.getRotationPitch();
        fix.setFakeRotation(getId(), currentYaw + RotationMath.clamp(RotationMath.difference(yaw, currentYaw), -limit, limit),
                currentPitch + RotationMath.clamp(pitch - currentPitch, -limit, limit));
    }

    private void plan(ItemStack stack) {
        Vec3 eyes = player.getPositionEyes(1);
        boolean wallsClosed = true;
        for (int y = base.getY(); y < roof.getY(); y++) {
            for (EnumFacing side : EnumFacing.Plane.HORIZONTAL) {
                BlockPos wall = new BlockPos(base.getX(), y, base.getZ()).offset(side);
                if (solid(wall)) continue;
                wallsClosed = false;
                placement = findPlacement(wall, eyes, stack);
                if (placement != null) return;
            }
        }
        if (!wallsClosed) return;
        if (solid(roof)) {
            setEnabled(false);
            return;
        }
        if (stack == null) return;
        placement = findPlacement(roof, eyes, stack);
        if (placement != null) return;

        // A two-block wall cannot support the roof directly. Extend one wall by one block.
        for (EnumFacing side : EnumFacing.Plane.HORIZONTAL) {
            if (supportBox(roof.offset(side)) != null) return;
        }
        for (EnumFacing side : EnumFacing.Plane.HORIZONTAL) {
            BlockPos rim = roof.offset(side);
            placement = findPlacement(rim, eyes, stack);
            if (placement != null) return;
        }
        double lift = Math.max(.15, roof.getY() - eyes.yCoord + .04);
        if (!player.onGround || lift > 1.25 || !world.getCollidingBoundingBoxes(player,
                player.getEntityBoundingBox().addCoord(0, lift, 0)).isEmpty()) return;
        for (EnumFacing side : EnumFacing.Plane.HORIZONTAL) {
            placement = findPlacement(roof.offset(side), eyes.addVector(0, lift, 0), stack);
            if (placement != null) {
                jumpForRoof = true;
                return;
            }
        }
    }

    @Override public void input(MovementInput input) {
        MoveFixModule fix = module(MoveFixModule.class);
        if (fix == null) return;
        fix.clearForcedMovement(getId());
        if (base == null || !available(fix) || !insideColumn() || !player.onGround || fix.hasForcedMovement()
                || input.moveForward != 0 || input.moveStrafe != 0 || input.sneak || input.jump || slot < 0) return;
        if (center.isEnabled()) {
            double dx = base.getX() + .5 - player.posX;
            double dz = base.getZ() + .5 - player.posZ;
            AxisAlignedBB centered = player.getEntityBoundingBox().offset(dx, 0, dz);
            if (Math.hypot(dx, dz) > .07 && MovementForecast.supported(centered, .08)
                    && world.getCollidingBoundingBoxes(player, centered).isEmpty()) {
                float[] keys = OrbitSteering.analogKeys(dx * 1.5 - player.motionX * 2, dz * 1.5 - player.motionZ * 2,
                        fix.getRotationYaw());
                fix.setForcedMovement(getId(), keys[0], keys[1], false);
                return;
            }
        }
        if (jumpForRoof && fix.ownsRotation(getId())) input.jump = true;
    }

    @Override public void afterWalking() {
        MoveFixModule fix = module(MoveFixModule.class);
        if (placement == null || fix == null || !fix.ownsRotation(getId()) || !available(fix)
                || !insideColumn() || now() < nextPlacement) return;
        ItemStack stack = player.inventory.mainInventory[slot];
        if (!buildingBlock(stack)) return;
        Vec3 eyes = player.getPositionEyes(1);
        Vec3 look = ScaffoldModule.lookVector(fix.getRotationYaw(), fix.getRotationPitch());
        double reach = mc.playerController.getBlockReachDistance();
        MovingObjectPosition hit = world.rayTraceBlocks(eyes, eyes.addVector(look.xCoord * reach,
                look.yCoord * reach, look.zCoord * reach), false, true, false);
        if (!matches(hit, placement.getBlockPos(), placement.sideHit)) return;
        BlockPos dest = hit.getBlockPos().offset(hit.sideHit);
        if (!canFill(dest) || supportBox(hit.getBlockPos()) == null
                || !RavenBlockAccess.canPlaceBlockOnSide(stack, hit.getBlockPos(), hit.sideHit)) return;

        nextPlacement = now() + delay.getInt();
        placement = null;
        try (HotbarSwitches.Lease lease = HotbarSwitches.acquire(this, switching, slot, HotbarSwitches.BED + 1)) {
            if (lease == null || !lease.active()) return;
            int token = HotbarSwitches.beginActionHook();
            try {
                if (!ForgeEventFactory.onPlayerInteract(player, PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK, world,
                        hit.getBlockPos(), hit.sideHit, hit.hitVec).isCanceled()
                        && mc.playerController.onPlayerRightClick(player, world, stack, hit.getBlockPos(), hit.sideHit, hit.hitVec)) {
                    player.swingItem();
                }
                if (stack.stackSize == 0 && player.inventory.mainInventory[slot] == stack) player.inventory.mainInventory[slot] = null;
            } finally {
                HotbarSwitches.endActionHook(token);
            }
        }
    }

    private MovingObjectPosition findPlacement(BlockPos dest, Vec3 eyes, ItemStack stack) {
        if (stack == null || !canFill(dest)) return null;
        double reach = mc.playerController.getBlockReachDistance();
        for (EnumFacing face : EnumFacing.values()) {
            BlockPos anchor = dest.offset(face.getOpposite());
            AxisAlignedBB support = supportBox(anchor);
            if (support == null) continue;
            Vec3 faceCenter = new Vec3((support.minX + support.maxX) * .5 + face.getFrontOffsetX() * (support.maxX - support.minX) * .49,
                    (support.minY + support.maxY) * .5 + face.getFrontOffsetY() * (support.maxY - support.minY) * .49,
                    (support.minZ + support.maxZ) * .5 + face.getFrontOffsetZ() * (support.maxZ - support.minZ) * .49);
            if (eyes.squareDistanceTo(faceCenter) > reach * reach) continue;
            MovingObjectPosition hit = world.rayTraceBlocks(eyes, faceCenter, false, true, false);
            if (matches(hit, anchor, face) && RavenBlockAccess.canPlaceBlockOnSide(stack, anchor, face)) return hit;
        }
        return null;
    }

    private boolean canFill(BlockPos pos) {
        return pos.getY() >= 0 && pos.getY() < world.getHeight() && world.isBlockLoaded(pos)
                && world.getBlockState(pos).getBlock().isReplaceable(world, pos)
                && !player.getEntityBoundingBox().intersectsWith(new AxisAlignedBB(pos, pos.add(1, 1, 1)));
    }

    private boolean solid(BlockPos pos) {
        if (!world.isBlockLoaded(pos)) return false;
        IBlockState state = world.getBlockState(pos);
        return state.getBlock().getCollisionBoundingBox(world, pos, state) != null;
    }

    private AxisAlignedBB supportBox(BlockPos pos) {
        if (!world.isBlockLoaded(pos)) return null;
        IBlockState state = world.getBlockState(pos);
        Block block = state.getBlock();
        return block.isReplaceable(world, pos) || RavenBlockAccess.isInteractable(block)
                ? null : block.getCollisionBoundingBox(world, pos, state);
    }

    private boolean available(MoveFixModule fix) {
        return controlling() && player == mc.thePlayer && world == mc.theWorld && player.isEntityAlive()
                && !player.isSpectator() && !player.isInWater() && !player.isInLava() && !player.isOnLadder()
                && player.openContainer == player.inventoryContainer && !player.isUsingItem() && mc.playerController != null
                && !mc.playerController.getIsHittingBlock() && !PlayerInventorySession.isBusy()
                && !AutoBuffModule.ownsUseInput() && !ScaffoldModule.isActive() && !AutoWaterModule.reserving()
                && !fix.hasOtherRotationOwner(getId()) && !HotbarSwitches.busy(this, HotbarSwitches.BED + 1)
                && !RavenBlockAccess.isBindDown(mc.gameSettings.keyBindAttack) && !RavenBlockAccess.isBindDown(mc.gameSettings.keyBindUseItem)
                && MovementForecast.loaded(player.getEntityBoundingBox().expand(2, 0, 2));
    }

    private boolean insideColumn() {
        return MathHelper.floor_double(player.posX) == base.getX() && MathHelper.floor_double(player.posZ) == base.getZ();
    }

    private int buildingSlot() {
        int selected = player.inventory.currentItem;
        if (buildingBlock(player.inventory.mainInventory[selected])) return selected;
        for (int i = 0; i < 9; i++) if (buildingBlock(player.inventory.mainInventory[i])) return i;
        return -1;
    }

    private static boolean buildingBlock(ItemStack stack) {
        if (stack == null || stack.stackSize <= 0 || !(stack.getItem() instanceof ItemBlock)) return false;
        Block block = ((ItemBlock) stack.getItem()).getBlock();
        return (block.isFullCube() || block instanceof BlockGlass || block instanceof BlockStainedGlass)
                && !(block instanceof BlockFalling) && block != Blocks.tnt && !RavenBlockAccess.isInteractable(block);
    }

    private static boolean matches(MovingObjectPosition hit, BlockPos pos, EnumFacing face) {
        return hit != null && hit.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK
                && pos.equals(hit.getBlockPos()) && hit.sideHit == face;
    }

    private static long now() { return System.nanoTime() / 1000000; }

    @Override protected void onDisable() {
        player = null;
        world = null;
        base = roof = null;
        placement = null;
        jumpForRoof = false;
        nextPlacement = Long.MIN_VALUE;
    }
}
