package dev.vibe.module.impl.world;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.vibe.combat.RotationMath;
import dev.vibe.esp.BedWoolColors;
import dev.vibe.features.BedDefenseLayout;
import dev.vibe.features.BedDefenseLayout.Material;
import dev.vibe.features.FeatureModule;
import dev.vibe.features.MovementForecast;
import dev.vibe.inventory.HotbarSwitches;
import dev.vibe.inventory.ItemSwitching;
import dev.vibe.inventory.PlayerInventorySession;
import dev.vibe.module.Category;
import dev.vibe.module.impl.combat.AutoBuffModule;
import dev.vibe.module.impl.combat.TargetsModule;
import dev.vibe.module.impl.movement.MoveFixModule;
import dev.vibe.movement.OrbitSteering;
import dev.vibe.setting.BooleanSetting;
import dev.vibe.setting.JsonSetting;
import dev.vibe.setting.ModeSetting;
import dev.vibe.setting.NumberSetting;
import dev.vibe.setting.RangeSetting;
import dev.vibe.ui.menu.BedDefenseLayoutGui;
import dev.vibe.ui.render.BedDefensePreview;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.block.Block;
import net.minecraft.block.BlockBed;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.scoreboard.ScorePlayerTeam;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MovementInput;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

/** Places a bed-relative layout with the same hotbar and rotation ownership as Scaffold. */
public final class BedDefenderModule extends FeatureModule {
    private static final String[] PRESET_MODES = java.util.stream.Stream.concat(
            BedDefenseLayout.PRESETS.stream(), java.util.stream.Stream.of(BedDefenseLayout.CUSTOM)).toArray(String[]::new);
    public final BooleanSetting openLayoutManager = addSetting(new BooleanSetting("Open Layout Manager", false)
            .onEnable(this::openLayout));
    private final ModeSetting preset = addSetting(new ModeSetting("Preset", "Wool", () -> false, PRESET_MODES));
    public final BooleanSetting onlyOwnBed = addSetting(new BooleanSetting("Only Own Bed", true));
    public final BooleanSetting moveToIt = addSetting(new BooleanSetting("Move to It", false));
    public final RangeSetting rotationSpeed = addSetting(new RangeSetting("Rotation Speed", 45, 70, 5, 180, 1));
    public final NumberSetting placeDelay = addSetting(new NumberSetting("Place Delay (ms)", 125, 0, 1000, 5));
    public final BooleanSetting raycast = addSetting(new BooleanSetting("Raycast", true));
    public final BooleanSetting mirrorHorizontally = addSetting(new BooleanSetting("Mirror Horizontally", false, () -> false));
    public final BooleanSetting mirrorVertically = addSetting(new BooleanSetting("Mirror Vertically", false, () -> false));
    private final JsonSetting customLayout = addSetting(new JsonSetting("Custom Layout"));
    private final JsonSetting savedPresets = addSetting(new JsonSetting("Saved Presets"));
    public final ItemSwitching switching = new ItemSwitching(this::addSetting, "Basic");

    private WorldClient world;
    private EntityPlayerSP player;
    private Bed bed;
    private Plan plan, prepared;
    private float preparedYaw, preparedPitch;
    private Map<BlockPos, Material> layout;
    private String layoutPreset;
    private Object layoutData;
    private boolean ownBedRequired;
    private long nextBedScan, nextPlace;
    private long nextApproachScan;
    private Vec3 approach;
    private List<Placement> approachTargets;

    public BedDefenderModule() {
        super("Bed Defender", "Build your selected defense around a nearby bed", Category.WORLD);
    }

    private void openLayout() {
        openLayoutManager.setEnabled(false);
        if (!isConfigLoading()) mc.displayGuiScreen(new BedDefenseLayoutGui(this, mc.currentScreen));
    }

    public Map<BlockPos, Material> readLayout(String name) {
        return BedDefenseLayout.CUSTOM.equals(name) ? BedDefenseLayout.decode(customLayout.getValue()) : BedDefenseLayout.preset(name);
    }

    public String activePreset() { return preset.getValue(); }

    public void applyLayout(String name, Map<BlockPos, Material> blocks) {
        if (BedDefenseLayout.CUSTOM.equals(name)) customLayout.setValue(BedDefenseLayout.encode(blocks));
        preset.setValue(name);
    }

    public List<String> savedPresetNames() {
        List<String> names = new ArrayList<>();
        for (Map.Entry<String, JsonElement> entry : savedPresets.getValue().entrySet()) {
            if (entry.getValue().isJsonObject()) names.add(entry.getKey());
        }
        return names;
    }

    public Map<BlockPos, Material> readSavedPreset(String name) {
        return BedDefenseLayout.decode(savedPresets.getValue().getAsJsonObject(name));
    }

    public boolean savePreset(String name, Map<BlockPos, Material> blocks) {
        String key = name.trim();
        if (key.isEmpty() || key.length() > 32) return false;
        JsonObject presets = savedPresets.getValue();
        for (String saved : savedPresetNames()) {
            if (saved.equalsIgnoreCase(key)) {
                key = saved;
                break;
            }
        }
        if (!presets.has(key) && presets.entrySet().size() >= 16) return false;
        JsonObject updated = new JsonObject();
        for (Map.Entry<String, JsonElement> entry : presets.entrySet()) updated.add(entry.getKey(), entry.getValue());
        updated.add(key, BedDefenseLayout.encode(blocks));
        savedPresets.setValue(updated);
        return true;
    }

    @Override public void applyRotation() {
        plan = null;
        approachTargets = null;
        if (world != mc.theWorld || player != mc.thePlayer || ownBedRequired != onlyOwnBed.isEnabled()) {
            bed = null;
            prepared = null;
            nextBedScan = nextPlace = 0;
            approach = null;
            nextApproachScan = 0;
            world = mc.theWorld;
            player = mc.thePlayer;
            ownBedRequired = onlyOwnBed.isEnabled();
        }
        MoveFixModule fix = module(MoveFixModule.class);
        if (fix == null) return;
        if (!allowed(fix)) {
            prepared = null;
            approach = null;
            fix.releaseOwnedState(getId());
            return;
        }
        refreshLayout();
        long now = now();
        Vec3 eyes = player.getPositionEyes(1);
        double range = mc.playerController.getBlockReachDistance() + BedDefenseLayout.RADIUS + 1;
        if (bed != null && (!valid(bed) || eyes.squareDistanceTo(center(bed.foot)) > range * range)) {
            bed = null;
            prepared = null;
            nextBedScan = 0;
            approach = null;
        }
        if (bed == null && now >= nextBedScan) {
            bed = findBed(eyes, range);
            nextBedScan = now + 350;
        }
        if (prepared != null) {
            approach = null;
            plan = prepared;
            fix.setFakeRotation(getId(), preparedYaw, preparedPitch);
            return;
        }
        if (bed != null && now >= nextPlace) {
            List<Placement> missing = missingBlocks();
            plan = plan(eyes, player.getEntityBoundingBox(), missing, false);
            if (moveToIt.isEnabled() && plan == null && !missing.isEmpty()) approachTargets = missing;
            else approach = null;
        } else approach = null;
        if (plan == null) {
            fix.clearFakeRotation(getId());
            return;
        }

        Vec3 offset = plan.hit.hitVec.subtract(eyes);
        float yaw = (float) Math.toDegrees(Math.atan2(offset.zCoord, offset.xCoord)) - 90;
        float pitch = (float) -Math.toDegrees(Math.atan2(offset.yCoord, Math.hypot(offset.xCoord, offset.zCoord)));
        float min = rotationSpeed.getMinFloat(), max = rotationSpeed.getMaxFloat();
        float speed = min == max ? min : min + ThreadLocalRandom.current().nextFloat() * (max - min);
        float currentYaw = fix.getRotationYaw(), currentPitch = fix.getRotationPitch();
        fix.setFakeRotation(getId(), currentYaw + RotationMath.clamp(RotationMath.difference(yaw, currentYaw), -speed, speed),
                currentPitch + RotationMath.clamp(pitch - currentPitch, -speed, speed));
    }

    @Override public void input(MovementInput input) {
        MoveFixModule fix = module(MoveFixModule.class);
        if (fix == null) return;
        fix.clearForcedMovement(getId());
        if (!allowed(fix)) return;
        if (plan != null && plan.sneak && !input.sneak && fix.ownsRotation(getId())) {
            input.sneak = true;
            input.moveForward *= .3F;
            input.moveStrafe *= .3F;
        } else if (moveToIt.isEnabled() && approachTargets != null && player.onGround
                && input.moveForward == 0 && input.moveStrafe == 0 && !input.sneak && !input.jump) {
            long now = now();
            if (now >= nextApproachScan) {
                approach = findApproach(player.getPositionEyes(1), approachTargets);
                nextApproachScan = now + 250;
            }
            if (approach != null) steerApproach(fix);
        }
    }

    private void steerApproach(MoveFixModule fix) {
        double dx = approach.xCoord - player.posX, dz = approach.zCoord - player.posZ;
        double remaining = Math.hypot(dx, dz);
        if (remaining < .09 || Math.abs(approach.yCoord - player.posY) > .1) {
            approach = null;
            return;
        }
        double fraction = Math.min(1, .42 / remaining);
        AxisAlignedBB step = player.getEntityBoundingBox().offset(dx * fraction, 0, dz * fraction);
        if (!safeStand(step)) {
            approach = null;
            return;
        }
        float[] keys = OrbitSteering.analogKeys(dx * fraction * 1.8, dz * fraction * 1.8, fix.getRotationYaw());
        fix.setForcedMovement(getId(), keys[0], keys[1], false);
    }

    @Override public void afterWalking() {
        MoveFixModule fix = module(MoveFixModule.class);
        prepared = null;
        if (readyHit(plan, fix) == null) return;
        prepared = plan;
        preparedYaw = fix.getRotationYaw();
        preparedPitch = fix.getRotationPitch();
    }

    public static void prepareInputHook() {
        BedDefenderModule module = module(BedDefenderModule.class);
        if (module != null && module.isEnabled()) module.placePrepared();
    }

    private void placePrepared() {
        // The previous walking update established the rotation and sneak state.
        // Click during the next vanilla input pass, just like manual placement.
        MoveFixModule fix = module(MoveFixModule.class);
        Plan action = prepared;
        prepared = null;
        MovingObjectPosition hit = readyHit(action, fix);
        if (hit == null) return;
        ItemStack stack = player.inventory.mainInventory[action.slot];
        BlockPos anchor = hit.getBlockPos();
        try (HotbarSwitches.Lease lease = HotbarSwitches.acquire(this, switching, action.slot, HotbarSwitches.BED + 1)) {
            if (lease == null || !lease.active()) return;
            nextPlace = now() + placeDelay.getInt();
            plan = null;
            int token = HotbarSwitches.beginActionHook();
            try {
                if (action.material == Material.WATER) {
                    if (!cancelled(PlayerInteractEvent.Action.RIGHT_CLICK_AIR, hit)) {
                        fix.withActionRotation(getId(), () -> mc.playerController.sendUseItem(player, world, stack));
                    }
                } else if (!cancelled(PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK, hit)
                        && mc.playerController.onPlayerRightClick(player, world, stack, anchor, hit.sideHit, hit.hitVec)) {
                    player.swingItem();
                    if (stack.stackSize == 0 && player.inventory.mainInventory[action.slot] == stack) {
                        player.inventory.mainInventory[action.slot] = null;
                    }
                }
            } finally {
                HotbarSwitches.endActionHook(token);
            }
        }
    }

    private MovingObjectPosition readyHit(Plan action, MoveFixModule fix) {
        if (action == null || fix == null || !fix.ownsRotation(getId()) || !allowed(fix) || now() < nextPlace
                || !valid(bed) || action.sneak && !player.isSneaking() || !canFill(action.dest, action.material)) return null;
        ItemStack stack = player.inventory.mainInventory[action.slot];
        if (!action.material.matches(stack)) return null;
        Vec3 eye = player.getPositionEyes(1);
        Vec3 direction = ScaffoldModule.lookVector(fix.getRotationYaw(), fix.getRotationPitch());
        double reach = reach(action.material);
        Vec3 end = eye.addVector(direction.xCoord * reach, direction.yCoord * reach, direction.zCoord * reach);
        BlockPos anchor = action.hit.getBlockPos();
        MovingObjectPosition hit = trace(eye, end, anchor, action.material);
        return matches(hit, anchor, action.hit.sideHit) && canPlace(stack, anchor, hit.sideHit, action.material) ? hit : null;
    }

    private boolean cancelled(PlayerInteractEvent.Action action, MovingObjectPosition hit) {
        return ForgeEventFactory.onPlayerInteract(player, action, world,
                hit.getBlockPos(), hit.sideHit, hit.hitVec).isCanceled();
    }

    private void refreshLayout() {
        String currentPreset = preset.getValue();
        Object currentData = customLayout.getValue();
        if (!currentPreset.equals(layoutPreset) || currentData != layoutData) {
            prepared = null;
            approach = null;
            nextApproachScan = 0;
            layout = readLayout(currentPreset);
            layoutPreset = currentPreset;
            layoutData = currentData;
        }
    }

    private List<Placement> missingBlocks() {
        int[] slots = new int[Material.values().length];
        Arrays.fill(slots, -1);
        for (Material material : Material.values()) slots[material.ordinal()] = buildingSlot(material);
        List<Placement> missing = new ArrayList<>();
        for (Map.Entry<BlockPos, Material> entry : layout.entrySet()) {
            BlockPos cell = entry.getKey();
            Material material = entry.getValue();
            int slot = slots[material.ordinal()];
            if (slot < 0) continue;
            BlockPos dest = BedDefenseLayout.toWorld(bed.foot, bed.facing, cell);
            if (fillable(dest, material)) missing.add(new Placement(dest, cell, material, slot));
        }
        return missing;
    }

    private Plan plan(Vec3 eyes, AxisAlignedBB body, List<Placement> missing, boolean first) {
        Plan best = null;
        double bestCost = Double.MAX_VALUE;
        for (Placement block : missing) {
            if (block.material != Material.WATER && intersects(body, block.dest)) continue;
            Plan candidate = findPlacement(block.dest, block.cell, eyes, block.material, block.slot);
            if (candidate == null) continue;
            if (first) return candidate;
            double cost = eyes.squareDistanceTo(candidate.hit.hitVec) + block.cell.getY() * 32
                    + (block.material == Material.WATER ? 64 : 0);
            if (cost < bestCost) {
                bestCost = cost;
                best = candidate;
            }
        }
        return best;
    }

    private Vec3 findApproach(Vec3 eye, List<Placement> missing) {
        AxisAlignedBB body = player.getEntityBoundingBox();
        Vec3 best = null;
        double closest = 8.5;
        double angle = Math.atan2(bed.foot.getZ() + .5 - player.posZ, bed.foot.getX() + .5 - player.posX);
        // Check a few short, level approaches toward and around the bed. Never cross an unsupported step.
        for (int direction = 0; direction < 12; direction++) {
            double heading = angle + direction * Math.PI / 6;
            double x = Math.cos(heading), z = Math.sin(heading);
            for (double distance = .25; distance < closest; distance += .25) {
                double dx = x * distance, dz = z * distance;
                AxisAlignedBB candidate = body.offset(dx, 0, dz);
                if (!safeStand(candidate)) break;
                if (distance % .5 != 0 || plan(eye.addVector(dx, 0, dz), candidate, missing, true) == null) continue;
                closest = distance;
                best = new Vec3(player.posX + dx, player.posY, player.posZ + dz);
                break;
            }
        }
        return best;
    }

    private boolean safeStand(AxisAlignedBB body) {
        return MovementForecast.supported(body, .10) && world.getCollidingBoundingBoxes(player, body).isEmpty()
                && !world.isAnyLiquid(body);
    }

    private Plan findPlacement(BlockPos dest, BlockPos cell, Vec3 eye, Material material, int slot) {
        ItemStack stack = player.inventory.mainInventory[slot];
        double reach = reach(material);
        MovingObjectPosition best = null;
        double nearest = reach * reach;
        for (EnumFacing face : EnumFacing.values()) {
            BlockPos anchor = dest.offset(face.getOpposite());
            if (!world.isBlockLoaded(anchor)) continue;
            IBlockState state = world.getBlockState(anchor);
            Block block = state.getBlock();
            if (block.isReplaceable(world, anchor) || RavenBlockAccess.isInteractable(block)
                    && (block != Blocks.bed || face != EnumFacing.UP || !BedDefenseLayout.roof(cell))) continue;
            AxisAlignedBB box = block.getCollisionBoundingBox(world, anchor, state);
            if (box == null) continue;
            Vec3 point = new Vec3((box.minX + box.maxX) * .5 + face.getFrontOffsetX() * (box.maxX - box.minX) * .49,
                    (box.minY + box.maxY) * .5 + face.getFrontOffsetY() * (box.maxY - box.minY) * .49,
                    (box.minZ + box.maxZ) * .5 + face.getFrontOffsetZ() * (box.maxZ - box.minZ) * .49);
            double distance = eye.squareDistanceTo(point);
            if (distance > nearest || !canPlace(stack, anchor, face, material)) continue;
            MovingObjectPosition hit = trace(eye, point, anchor, material);
            if (matches(hit, anchor, face)) {
                nearest = distance;
                best = hit;
            }
        }
        return best == null ? null : new Plan(dest, best, material, slot, BedDefenseLayout.roof(cell));
    }

    private MovingObjectPosition trace(Vec3 eye, Vec3 end, BlockPos anchor, Material material) {
        if (!world.isBlockLoaded(anchor)) return null;
        if (raycast.isEnabled() || material == Material.WATER) return world.rayTraceBlocks(eye, end, false, true, false);
        return world.getBlockState(anchor).getBlock().collisionRayTrace(world, anchor, eye, end);
    }

    private boolean canFill(BlockPos pos, Material material) {
        return fillable(pos, material) && (material == Material.WATER || !intersects(player.getEntityBoundingBox(), pos));
    }

    private static boolean intersects(AxisAlignedBB body, BlockPos pos) {
        return body.intersectsWith(new AxisAlignedBB(pos, pos.add(1, 1, 1)));
    }

    private boolean fillable(BlockPos pos, Material material) {
        if (pos.getY() < 0 || pos.getY() >= world.getHeight() || !world.isBlockLoaded(pos)) return false;
        IBlockState state = world.getBlockState(pos);
        if (material == Material.WATER) {
            return world.provider != null && !world.provider.doesWaterVaporize() && !state.getBlock().getMaterial().blocksMovement()
                    && (!material.matches(state.getBlock()) || state.getValue(BlockLiquid.LEVEL) != 0);
        }
        return state.getBlock().isReplaceable(world, pos);
    }

    private double reach(Material material) {
        double reach = mc.playerController.getBlockReachDistance();
        return material == Material.WATER ? Math.min(5, reach) : reach;
    }

    private boolean canPlace(ItemStack stack, BlockPos anchor, EnumFacing side, Material material) {
        return material == Material.WATER ? player.canPlayerEdit(anchor.offset(side), side, stack)
                : RavenBlockAccess.canPlaceBlockOnSide(stack, anchor, side);
    }

    private int buildingSlot(Material material) {
        int selected = player.inventory.currentItem;
        if (material.matches(player.inventory.mainInventory[selected])) return selected;
        for (int slot = 0; slot < 9; slot++) if (material.matches(player.inventory.mainInventory[slot])) return slot;
        return -1;
    }

    private Bed findBed(Vec3 eye, double range) {
        BlockPos origin = new BlockPos(eye);
        int radius = (int)Math.ceil(range);
        int vertical = (int)Math.ceil(mc.playerController.getBlockReachDistance()) + 2;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        Bed best = null;
        double nearest = range * range;
        int teamWool = ownBedRequired && !mc.isSingleplayer() ? teamWool() : -1;
        if (ownBedRequired && !mc.isSingleplayer() && teamWool < 0) return null;
        BlockPos respawn = ownBedRequired && mc.isSingleplayer() ? player.getBedLocation(player.dimension) : null;
        for (int y = -vertical; y <= vertical; y++) for (int x = -radius; x <= radius; x++) for (int z = -radius; z <= radius; z++) {
            cursor.set(origin.getX() + x, origin.getY() + y, origin.getZ() + z);
            if (!world.isBlockLoaded(cursor)) continue;
            IBlockState state = world.getBlockState(cursor);
            if (state.getBlock() != Blocks.bed || state.getValue(BlockBed.PART) != BlockBed.EnumPartType.FOOT) continue;
            Bed candidate = new Bed(new BlockPos(cursor), state.getValue(BlockBed.FACING));
            double distance = eye.squareDistanceTo(center(candidate.foot));
            if (distance >= nearest || !valid(candidate)) continue;
            if (respawn != null && !respawn.equals(candidate.foot) && !respawn.equals(candidate.head())) continue;
            if (teamWool >= 0 && BedWoolColors.nearest(world, candidate.foot) != teamWool) continue;
            nearest = distance;
            best = candidate;
        }
        return best;
    }

    private int teamWool() {
        String name = player.getName();
        if (player.getTeam() instanceof ScorePlayerTeam) {
            int scoreboard = BedWoolColors.fromName(((ScorePlayerTeam)player.getTeam()).getColorPrefix() + name, name);
            if (scoreboard >= 0) return scoreboard;
        }
        TargetsModule targets = module(TargetsModule.class);
        int rgb = targets == null ? 0 : targets.teamColor(player);
        if (rgb == 0) return BedWoolColors.fromName(player.getDisplayName().getFormattedText(), name);
        int closest = 0, distance = Integer.MAX_VALUE;
        for (int dye = 0; dye < BedWoolColors.COLORS.length; dye++) {
            int color = BedWoolColors.COLORS[dye];
            int dr = (rgb >> 16 & 255) - (color >> 16 & 255);
            int dg = (rgb >> 8 & 255) - (color >> 8 & 255);
            int db = (rgb & 255) - (color & 255);
            int error = dr * dr + dg * dg + db * db;
            if (error < distance) {
                distance = error;
                closest = dye;
            }
        }
        return closest;
    }

    private boolean valid(Bed bed) {
        if (bed == null || !world.isBlockLoaded(bed.foot) || !world.isBlockLoaded(bed.head())) return false;
        IBlockState foot = world.getBlockState(bed.foot), head = world.getBlockState(bed.head());
        return foot.getBlock() == Blocks.bed && foot.getValue(BlockBed.PART) == BlockBed.EnumPartType.FOOT
                && foot.getValue(BlockBed.FACING) == bed.facing && head.getBlock() == Blocks.bed
                && head.getValue(BlockBed.PART) == BlockBed.EnumPartType.HEAD && head.getValue(BlockBed.FACING) == bed.facing;
    }

    private boolean allowed(MoveFixModule fix) {
        return controlling() && player == mc.thePlayer && world == mc.theWorld && player.isEntityAlive() && !player.isSpectator()
                && !player.isPlayerSleeping() && player.openContainer == player.inventoryContainer && !player.isUsingItem()
                && mc.playerController != null && !mc.playerController.getIsHittingBlock() && !PlayerInventorySession.isBusy()
                && !AutoBuffModule.ownsUseInput() && !ScaffoldModule.isActive() && !AutoWaterModule.reserving()
                && (!fix.hasForcedMovement() || fix.ownsForcedMovement(getId()))
                && !fix.hasOtherRotationOwner(getId()) && !HotbarSwitches.busy(this, HotbarSwitches.BED + 1)
                && !RavenBlockAccess.isBindDown(mc.gameSettings.keyBindAttack) && !RavenBlockAccess.isBindDown(mc.gameSettings.keyBindUseItem);
    }

    @Override public void render(float partial) {
        if (world == mc.theWorld && world != null && bed != null && layout != null && valid(bed)) {
            BedDefensePreview.world(mc, world, bed.foot, bed.facing, layout);
        }
    }

    @Override protected void onDisable() {
        plan = prepared = null;
        approach = null;
        approachTargets = null;
        bed = null;
        world = null;
        player = null;
        HotbarSwitches.releaseOwner(this);
    }

    private static Vec3 center(BlockPos pos) { return new Vec3(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5); }
    private static long now() { return System.nanoTime() / 1_000_000; }
    private static boolean matches(MovingObjectPosition hit, BlockPos anchor, EnumFacing side) {
        return hit != null && hit.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK
                && anchor.equals(hit.getBlockPos()) && hit.sideHit == side;
    }

    private static final class Bed {
        final BlockPos foot;
        final EnumFacing facing;
        Bed(BlockPos foot, EnumFacing facing) { this.foot = foot; this.facing = facing; }
        BlockPos head() { return foot.offset(facing); }
    }

    private static final class Plan {
        final BlockPos dest;
        final MovingObjectPosition hit;
        final Material material;
        final int slot;
        final boolean sneak;
        Plan(BlockPos dest, MovingObjectPosition hit, Material material, int slot, boolean sneak) {
            this.dest = dest; this.hit = hit; this.material = material; this.slot = slot; this.sneak = sneak;
        }
    }

    private static final class Placement {
        final BlockPos dest, cell;
        final Material material;
        final int slot;

        Placement(BlockPos dest, BlockPos cell, Material material, int slot) {
            this.dest = dest;
            this.cell = cell;
            this.material = material;
            this.slot = slot;
        }
    }
}
