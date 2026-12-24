package dev.vibe.fabric.module;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.mixin.DestroyProgressAccess;
import dev.vibe.fabric.mixin.LocalPlayerRotationAccess;
import dev.vibe.fabric.rotation.MoveFix;
import dev.vibe.fabric.render.VisualRoute;
import dev.vibe.inventory.ItemSwitching;
import dev.vibe.combat.RotationMath;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Builds an oriented blueprint with ordinary placement, mining and walking. */
public final class BuilderModule {
    private static final String OWNER = "builder";
    public final Option lockView = Option.toggle("Lockview", false);
    public final Option walk = Option.toggle("Pathfind", true);
    public final Option breakObstructions = Option.toggle("Break obstructions", true);
    public final Option refill = Option.toggle("Refill hotbar", true);
    public final Option refillSlot = Option.number("Refill slot", 9, 1, 9, 1).when(refill::on);
    public final Option placeDelay = Option.number("Place delay (ticks)", 2, 1, 20, 1);
    public final Option rotationSpeed = Option.number("Rotation speed", 90, 5, 180, 5);
    public final Option pathRange = Option.number("Pathfinding range", 48, 16, 96, 8).when(walk::on);
    public final Option preview = Option.toggle("World preview", true);
    public final Option opacity = Option.number("Preview opacity", 28, 5, 80, 1).when(preview::on);
    public final Option posX = Option.number("Position X", 0, -30000000, 30000000, 1);
    public final Option posY = Option.number("Position Y", 64, -2048, 2048, 1);
    public final Option posZ = Option.number("Position Z", 0, -30000000, 30000000, 1);
    public final Option positioned = Option.toggle("Position selected", false).when(() -> false);
    public final ItemSwitching switching;
    public final Module module;

    private Map<BlockPos, BlockState> design = Map.of();
    private List<Map.Entry<BlockPos, BlockState>> cells = List.of();
    private Map<BlockPos, List<Map.Entry<BlockPos, BlockState>>> sections = Map.of();
    private String name = "Untitled";
    private Path file;
    private String status = "Create or load a build";
    private boolean running;
    private ClientLevel world;
    private int cursor, checked, missing, missingSolids, nextPlace, nextRepath;
    private boolean allowFluids;
    private BlockPos mining, pathTarget;
    private HotbarSwitches.Lease tool;
    private Action pending;
    private Refill refillAction;
    private List<Vec3> route = List.of();
    private int waypoint;
    private final Map<BlockPos, Integer> failed = new java.util.HashMap<>();

    private record Action(BlockPos pos, BlockState wanted, BlockHitResult hit, int slot, boolean mining) { }
    private record Refill(Item item, InventoryScreen screen, int openedAt, int clickedAt) { }

    public BuilderModule() {
        var options = new ArrayList<>(List.of(lockView, walk, breakObstructions, refill, refillSlot, placeDelay,
                rotationSpeed, pathRange, preview, opacity, posX, posY, posZ, positioned));
        switching = new ItemSwitching(s -> options.add(Option.legacy(s)), "Silent");
        module = Modules.toggle("Builder", "SMP", "Build, edit and place Litematica schematics", false, options.toArray(Option[]::new));
        module.enabled().onChange(value -> { if (!module.active()) stop(); });
        for (Option coordinate : List.of(posX, posY, posZ)) coordinate.onChange(value -> {
            positioned.set("On");
            stop();
        });
    }

    public Map<BlockPos, BlockState> design() { return design; }
    public String name() { return name; }
    public Path file() { return file; }
    public String status() { return status; }
    public boolean running() { return running; }
    public BlockPos origin() { return new BlockPos(posX.number(), posY.number(), posZ.number()); }
    public Path folder() { return VibeFabric.configDirectory().resolve("builds"); }

    public void edit(Map<BlockPos, BlockState> blocks, String name) {
        stop();
        this.name = name.isBlank() ? "Untitled" : name;
        var entries = new java.util.LinkedHashMap<BlockPos, BlockState>();
        blocks.forEach((p, state) -> { if (!state.isAir()) entries.put(p.immutable(), state); });
        // Map.copyOf probes linearly, and neighboring positions hash so alike that large builds froze the game.
        design = java.util.Collections.unmodifiableMap(entries);
        cells = design.entrySet().stream().sorted(Comparator.comparingInt((Map.Entry<BlockPos, BlockState> e) -> e.getKey().getY())
                .thenComparingInt(e -> e.getKey().getX()).thenComparingInt(e -> e.getKey().getZ())).toList();
        var index = new java.util.HashMap<BlockPos, List<Map.Entry<BlockPos, BlockState>>>();
        for (var entry : cells) {
            BlockPos p = entry.getKey();
            index.computeIfAbsent(new BlockPos(p.getX() >> 4, p.getY() >> 4, p.getZ() >> 4), key -> new ArrayList<>()).add(entry);
        }
        sections = Map.copyOf(index);
        cursor = checked = missing = missingSolids = 0;
        failed.clear();
        status = design.size() + " blocks in " + this.name;
    }

    public void newDesign() { edit(Map.of(), "Untitled"); file = null; }

    /** Returns how many entity and block-entity records the schematic had, which are not loaded. */
    public int load(String path) throws IOException {
        Path target = resolve(path);
        var loaded = BuilderSchematic.load(target);
        edit(loaded.blocks(), loaded.name());
        file = target;
        if (loaded.auxiliaryEntries() > 0) status += ", " + loaded.auxiliaryEntries() + " entity/block-entity records omitted";
        return loaded.auxiliaryEntries();
    }

    public void save(String path) throws IOException {
        Path target = resolve(path);
        BuilderSchematic.save(target, design, name, Minecraft.getInstance().getUser().getName());
        file = target;
        status = "Saved " + target.getFileName();
    }

    private Path resolve(String path) {
        if (path == null || path.isBlank()) throw new IllegalArgumentException("Enter a schematic filename");
        String text = path.strip();
        if (text.startsWith("\"") && text.endsWith("\"")) text = text.substring(1, text.length() - 1);
        if (!text.toLowerCase(java.util.Locale.ROOT).endsWith(".litematic")) text += ".litematic";
        Path requested = Path.of(text);
        return (requested.isAbsolute() ? requested : folder().resolve(requested)).toAbsolutePath().normalize();
    }

    public void position(BlockPos pos) {
        stop();
        posX.set(Integer.toString(pos.getX())); posY.set(Integer.toString(pos.getY())); posZ.set(Integer.toString(pos.getZ()));
        positioned.set("On");
        module.enabled().set("On");
        status = "Position: " + origin().toShortString();
    }

    public void transform(String operation) {
        edit(BuilderSchematic.transform(design, operation), name);
        status = "Transformed " + name + " (" + operation + ")";
    }

    public boolean start(Minecraft client) {
        if (design.isEmpty() || !positioned.on() || client.player == null || client.level == null) {
            status = "Load or create a build and select its position in a world";
            return false;
        }
        stop();
        world = client.level;
        running = true;
        module.enabled().set("On");
        status = "Building " + name;
        return true;
    }

    public void stop() {
        running = false;
        pending = null;
        route = List.of();
        pathTarget = null;
        failed.clear();
        cursor = checked = missing = missingSolids = nextPlace = nextRepath = 0;
        allowFluids = cells.stream().allMatch(entry -> isSourceFluid(entry.getValue()));
        MoveFix.clearForcedMovement(OWNER);
        MoveFix.release(OWNER);
        var client = Minecraft.getInstance();
        closeRefill(client);
        releaseMining(client);
        status = "Stopped";
    }

    private void releaseMining(Minecraft client) {
        if (mining != null && client != null && client.gameMode != null && client.gameMode.isDestroying() && mining.equals(
                ((DestroyProgressAccess)client.gameMode).vibe$destroyBlockPos())) client.gameMode.stopDestroyBlock();
        mining = null;
        if (tool != null) { tool.close(); tool = null; }
    }

    public boolean ownsMining(Minecraft client) {
        return running && mining != null && client.level == world && !client.options.keyAttack.isDown();
    }

    public void prepare(Minecraft client) {
        pending = null;
        if (!running) return;
        if (world != client.level || client.player == null || client.gameMode == null || !client.player.isAlive()) {
            stop();
            return;
        }
        LocalPlayer p = client.player;
        MoveFix.clearForcedMovement(OWNER);
        if (refillAction != null) {
            tickRefill(client, p);
            return;
        }
        if (!MovementSupport.controlling(client) || p.isUsingItem() || p.isSpectator()
                || client.options.keyAttack.isDown() || client.options.keyUse.isDown()
                || MoveFix.hasOtherRotationOwner(OWNER) || MoveFix.hasForcedMovement()
                || VibeFabric.MODULES.world.bed.ownsMining(client)) {
            releaseMining(client);
            MoveFix.release(OWNER);
            return;
        }
        if (p.tickCount < nextPlace) { MoveFix.release(OWNER); return; }
        if (mining != null) {
            BlockState wanted = design.get(mining.subtract(origin()));
            if (wanted != null && needsBreak(client.level, mining, wanted)) {
                var action = miningAction(client, mining, wanted);
                if (action != null) { aim(p, action); return; }
            }
            releaseMining(client);
        }
        Action best = null;
        BlockPos approach = null, supply = null;
        double nearest = Double.POSITIVE_INFINITY, approachDistance = Double.POSITIVE_INFINITY;
        var hotbarSlots = new java.util.HashMap<Item, Integer>();
        var stocked = new java.util.HashMap<Item, Boolean>();
        int tested = Math.min(1500, cells.size());
        for (int i = 0; i < tested; i++) {
            var entry = cells.get(cursor);
            cursor = (cursor + 1) % cells.size();
            BlockPos pos = origin().offset(entry.getKey());
            BlockState wanted = entry.getValue();
            boolean loaded = world.hasChunkAt(pos) && !world.isOutsideBuildHeight(pos);
            if (loaded && matches(world.getBlockState(pos), wanted)) {
                checked++;
            } else {
                checked++; missing++;
                if (!isSourceFluid(wanted)) missingSolids++;
                if ((allowFluids || !isSourceFluid(wanted))
                        && failed.getOrDefault(pos, 0) <= p.tickCount && !world.isOutsideBuildHeight(pos)) {
                    Item material = material(wanted);
                    int slot = hotbarSlots.computeIfAbsent(material, item -> hotbar(p, item));
                    boolean obstacle = loaded && needsBreak(world, pos, wanted);
                    boolean available = slot >= 0;
                    boolean canRefill = !available && refill.on() && stocked.computeIfAbsent(material, item -> inventoryHas(p, item));
                    double distance = p.getEyePosition().distanceToSqr(Vec3.atCenterOf(pos));
                    if (loaded && distance <= Math.pow(p.blockInteractionRange() + 1, 2)) {
                        Action action = obstacle && breakObstructions.on() && available ? miningAction(client, pos, wanted)
                                : !obstacle && available ? placement(client, pos, wanted, slot) : null;
                        if (action != null && distance < nearest) { best = action; nearest = distance; }
                        if (canRefill) supply = pos;
                    }
                    if ((available || canRefill)
                            && (!obstacle || breakObstructions.on()) && distance < approachDistance) {
                        approach = pos;
                        approachDistance = distance;
                    }
                }
            }
            if (checked >= cells.size()) {
                if (missing == 0) { stop(); status = "Build complete"; return; }
                allowFluids = missingSolids == 0;
                checked = missing = missingSolids = 0;
            }
        }
        if (best != null) {
            route = List.of(); pathTarget = null;
            aim(p, best);
            return;
        }
        MoveFix.release(OWNER);
        if (supply != null) {
            beginRefill(client, material(design.get(supply.subtract(origin()))));
            return;
        }
        if (walk.on() && approach != null) navigate(client, approach);
        else status = "Waiting for reachable blocks or building materials";
    }

    private void aim(LocalPlayer p, Action action) {
        var wanted = CombatSupport.rotationsTo(p.getEyePosition(), action.hit.getLocation());
        var angles = MoveFix.angles(p);
        float speed = rotationSpeed.number();
        float yaw = angles.yaw() + Math.clamp(RotationMath.difference(wanted[0], angles.yaw()), -speed, speed);
        float pitch = angles.pitch() + Math.clamp(wanted[1] - angles.pitch(), -speed, speed);
        if (!MoveFix.request(p, OWNER, 27, yaw, pitch)) return;
        if (lockView.on()) { p.setYRot(yaw); p.setXRot(pitch); }
        pending = action;
        status = (action.mining ? "Breaking " : "Placing ") + action.pos.toShortString();
    }

    public void input(Minecraft client) {
        Action action = pending;
        pending = null;
        if (action == null || !running || !MoveFix.ownsRotation(OWNER) || !MovementSupport.controlling(client)) return;
        LocalPlayer p = client.player;
        if (p.isUsingItem() || client.options.keyAttack.isDown() || client.options.keyUse.isDown()) return;
        var sent = (LocalPlayerRotationAccess)p;
        Vec3 eyes = p.getEyePosition();
        Vec3 end = eyes.add(Vec3.directionFromRotation(sent.vibe$lastSentPitch(), sent.vibe$lastSentYaw()).scale(p.blockInteractionRange()));
        var hit = world.clip(new ClipContext(eyes, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, p));
        if (hit.getType() != HitResult.Type.BLOCK || !hit.getBlockPos().equals(action.hit.getBlockPos())
                || hit.getDirection() != action.hit.getDirection()) return;
        if (action.mining) {
            if (!needsBreak(world, action.pos, action.wanted) || !breakObstructions.on()) { releaseMining(client); return; }
            mine(client, action, hit);
        } else {
            releaseMining(client);
            BlockState current = world.getBlockState(action.pos);
            if ((!current.canBeReplaced() && !mergeSlab(current, action.wanted)) || matches(current, action.wanted)
                    || !p.getInventory().getItem(action.slot).is(material(action.wanted))) return;
            try (var lease = HotbarSwitches.acquire(client, switching, action.slot)) {
                if (lease == null) return;
                float yaw = p.getYRot(), pitch = p.getXRot();
                try {
                    p.setYRot(sent.vibe$lastSentYaw()); p.setXRot(sent.vibe$lastSentPitch());
                    var stack = p.getInventory().getItem(action.slot);
                    if (!compatiblePlacement(p, stack, hit, action.wanted)) {
                        failed.put(action.pos, p.tickCount + 20);
                        return;
                    }
                    lease.perform(() -> {
                        var result = isSourceFluid(action.wanted)
                                ? client.gameMode.useItem(p, InteractionHand.MAIN_HAND)
                                : client.gameMode.useItemOn(p, InteractionHand.MAIN_HAND, hit);
                        if (result instanceof InteractionResult.Success success && success.swingSource() == InteractionResult.SwingSource.PREDICTED)
                            p.swing(InteractionHand.MAIN_HAND, p.getMainHandItem().getInteractAnimation(), false);
                        if (!result.consumesAction()) failed.put(action.pos, p.tickCount + 20);
                        return result;
                    });
                    nextPlace = p.tickCount + placeDelay.number();
                } finally { p.setYRot(yaw); p.setXRot(pitch); }
            }
        }
    }

    private void mine(Minecraft client, Action action, BlockHitResult hit) {
        LocalPlayer player = client.player;
        var auto = VibeFabric.MODULES.world.autoToolAndWater;
        if (mining != null && !mining.equals(action.pos)) releaseMining(client);
        if (tool == null || !tool.valid() || tool.slot() != action.slot) {
            releaseMining(client);
            tool = HotbarSwitches.acquire(client, auto.autoTool.active() ? auto.toolSwitching : switching, action.slot);
        }
        if (tool == null) return;
        mining = action.pos;
        tool.perform(() -> {
            boolean actionResult = client.gameMode.isDestroying()
                    ? client.gameMode.continueDestroyBlock(action.pos, hit.getDirection())
                    : client.gameMode.startDestroyBlock(action.pos, hit.getDirection());
            if (actionResult) player.swing(InteractionHand.MAIN_HAND, player.getMainHandItem().getAttackAnimation(), false);
            return actionResult;
        });
        if (!needsBreak(world, action.pos, action.wanted)) releaseMining(client);
    }

    private Action miningAction(Minecraft client, BlockPos pos, BlockState wanted) {
        var state = world.getBlockState(pos);
        if (state.getDestroySpeed(world, pos) < 0 || state.isAir()) return null;
        Vec3 eyes = client.player.getEyePosition();
        var hit = world.clip(new ClipContext(eyes, Vec3.atCenterOf(pos), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, client.player));
        if (hit.getType() != HitResult.Type.BLOCK || !hit.getBlockPos().equals(pos)
                || hit.getLocation().distanceToSqr(eyes) > Math.pow(client.player.blockInteractionRange(), 2)) return null;
        int slot = VibeFabric.MODULES.world.autoToolAndWater.bestToolForBlock(client.player, state);
        return new Action(pos, wanted, hit, slot, true);
    }

    private Action placement(Minecraft client, BlockPos pos, BlockState wanted, int slot) {
        return placementAt(client, pos, wanted, slot, client.player.getEyePosition(), client.player.getBoundingBox());
    }

    private Action placementAt(Minecraft client, BlockPos pos, BlockState wanted, int slot, Vec3 eyes, AABB body) {
        var current = world.getBlockState(pos);
        boolean merge = mergeSlab(current, wanted);
        if (slot < 0 || !current.canBeReplaced() && !merge || body.intersects(new AABB(pos))) return null;
        if (wanted.is(net.minecraft.world.level.block.Blocks.WATER)
                && world.environmentAttributes().getValue(net.minecraft.world.attribute.EnvironmentAttributes.WATER_EVAPORATES, pos)) return null;
        var player = client.player;
        ItemStack stack = player.getInventory().getItem(slot);
        for (Direction side : Direction.values()) {
            BlockPos anchor = merge ? pos : pos.relative(side.getOpposite());
            if (!world.hasChunkAt(anchor)) continue;
            var state = world.getBlockState(anchor);
            if (state.canBeReplaced() || state.getMenuProvider(world, anchor) != null) continue;
            var shape = state.getShape(world, anchor);
            if (shape.isEmpty()) continue;
            AABB box = shape.bounds().move(anchor);
            for (double offset : new double[]{0, -.3, .3}) {
                Vec3 point = box.getCenter().add(side.getStepX() * box.getXsize() * .499,
                        side.getStepY() * box.getYsize() * .499, side.getStepZ() * box.getZsize() * .499);
                if (side.getAxis().isHorizontal()) point = point.add(0, offset * box.getYsize(), 0);
                else point = point.add(offset * box.getXsize(), 0, offset * box.getZsize());
                if (point.distanceToSqr(eyes) > Math.pow(player.blockInteractionRange(), 2)) continue;
                var hit = world.clip(new ClipContext(eyes, point, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
                if (hit.getType() != HitResult.Type.BLOCK || !anchor.equals(hit.getBlockPos()) || side != hit.getDirection()) continue;
                var rotations = CombatSupport.rotationsTo(eyes, hit.getLocation());
                float yaw = player.getYRot(), pitch = player.getXRot();
                try {
                    player.setYRot(rotations[0]); player.setXRot(rotations[1]);
                    if (compatiblePlacement(player, stack, hit, wanted)) return new Action(pos, wanted, hit, slot, false);
                } finally { player.setYRot(yaw); player.setXRot(pitch); }
            }
        }
        return null;
    }

    private static BlockState predict(LocalPlayer player, ItemStack stack, BlockHitResult hit) {
        return stack.getItem() instanceof net.minecraft.world.item.BlockItem item
                ? item.getBlock().getStateForPlacement(new BlockPlaceContext(player, InteractionHand.MAIN_HAND, stack, hit)) : null;
    }

    private static boolean compatiblePlacement(LocalPlayer player, ItemStack stack, BlockHitResult hit, BlockState wanted) {
        if (isSourceFluid(wanted)) return stack.is(material(wanted));
        var predicted = predict(player, stack, hit);
        return predicted != null && (matches(predicted, wanted) || mergeSlab(predicted, wanted));
    }

    private static boolean mergeSlab(BlockState actual, BlockState wanted) {
        var type = net.minecraft.world.level.block.state.properties.BlockStateProperties.SLAB_TYPE;
        return actual.getBlock() == wanted.getBlock() && wanted.hasProperty(type)
                && wanted.getValue(type) == net.minecraft.world.level.block.state.properties.SlabType.DOUBLE
                && actual.getValue(type) != net.minecraft.world.level.block.state.properties.SlabType.DOUBLE;
    }

    private static boolean isSourceFluid(BlockState state) {
        return (state.is(net.minecraft.world.level.block.Blocks.WATER) || state.is(net.minecraft.world.level.block.Blocks.LAVA))
                && state.getFluidState().isSource();
    }

    private static Item material(BlockState state) {
        if (isSourceFluid(state)) return state.is(net.minecraft.world.level.block.Blocks.WATER) ? Items.WATER_BUCKET : Items.LAVA_BUCKET;
        return state.getBlock().asItem();
    }

    private static boolean needsBreak(ClientLevel level, BlockPos pos, BlockState wanted) {
        var current = level.getBlockState(pos);
        return !matches(current, wanted) && !current.canBeReplaced() && !mergeSlab(current, wanted);
    }

    /** Compare placement properties, ignoring state changes caused by weather, power or neighboring blocks. */
    public static boolean matches(BlockState actual, BlockState wanted) {
        if (actual.getBlock() != wanted.getBlock()) return false;
        if (isSourceFluid(wanted)) return actual.getFluidState().isSource();
        for (Property<?> property : wanted.getProperties()) {
            String name = property.getName();
            if (name.equals("facing") || name.equals("axis") || name.equals("half") || name.equals("rotation")
                    || name.equals("type") && wanted.getBlock() instanceof net.minecraft.world.level.block.SlabBlock
                    || name.equals("part") || name.equals("hinge") || name.equals("face")) {
                if (!actual.getValue(property).equals(wanted.getValue(property))) return false;
            }
        }
        return true;
    }

    private static int hotbar(LocalPlayer player, Item item) {
        if (item == Items.AIR) return -1;
        int held = player.getInventory().getSelectedSlot();
        if (player.getInventory().getItem(held).is(item)) return held;
        for (int i = 0; i < 9; i++) if (player.getInventory().getItem(i).is(item)) return i;
        return -1;
    }
    private static boolean inventoryHas(LocalPlayer p, Item item) {
        if (item == Items.AIR) return false;
        for (int i = InventoryMenu.INV_SLOT_START; i < InventoryMenu.INV_SLOT_END; i++)
            if (p.inventoryMenu.getSlot(i).getItem().is(item)) return true;
        return false;
    }
    private void beginRefill(Minecraft client, Item item) {
        LocalPlayer player = client.player;
        if (player.containerMenu != player.inventoryMenu || !player.inventoryMenu.getCarried().isEmpty()) return;
        var screen = new InventoryScreen(player);
        refillAction = new Refill(item, screen, player.tickCount, -1);
        route = List.of();
        pathTarget = null;
        status = "Refilling " + item.getName(item.getDefaultInstance()).getString();
        client.gui.setScreen(screen);
    }

    private void tickRefill(Minecraft client, LocalPlayer player) {
        var action = refillAction;
        if (!refill.on()) {
            closeRefill(client);
            return;
        }
        if (client.gui.screen() != action.screen || player.containerMenu != player.inventoryMenu) {
            stop();
            status = "Refill cancelled";
            return;
        }
        if (action.clickedAt >= 0) {
            if (player.tickCount - action.clickedAt < 4) return;
            if (hotbar(player, action.item) >= 0) closeRefill(client);
            else failRefill(action.item);
            return;
        }
        if (hotbar(player, action.item) >= 0 || !inventoryHas(player, action.item)) {
            closeRefill(client);
            return;
        }
        // Let ordinary movement come to rest before interacting with the inventory.
        if (player.tickCount <= action.openedAt || player.isSprinting()
                || player.getDeltaMovement().horizontalDistanceSqr() > .0004 || !player.inventoryMenu.getCarried().isEmpty()) return;
        if (swapRefillSlot(client, player, action.item)) {
            refillAction = new Refill(action.item, action.screen, action.openedAt, player.tickCount);
        } else {
            failRefill(action.item);
        }
    }

    private void failRefill(Item item) {
        stop();
        status = "Refill failed. Move " + item.getName(item.getDefaultInstance()).getString() + " to the hotbar and restart";
        dev.vibe.fabric.command.FabricCommands.say(status);
    }

    private void closeRefill(Minecraft client) {
        var action = refillAction;
        refillAction = null;
        if (action != null && client != null && client.gui.screen() == action.screen) action.screen.onClose();
    }

    private boolean swapRefillSlot(Minecraft client, LocalPlayer p, Item item) {
        int selected = p.getInventory().getSelectedSlot();
        int slot = refillSlot.number() - 1;
        if (slot == selected) slot = (slot + 8) % 9;
        for (int i = 0; i < 9; i++) if (i != selected && p.getInventory().getItem(i).isEmpty()) { slot = i; break; }
        for (int i = InventoryMenu.INV_SLOT_START; i < InventoryMenu.INV_SLOT_END; i++) {
            var source = p.inventoryMenu.getSlot(i);
            if (!source.getItem().is(item) || !source.mayPickup(p)
                    || !source.mayPlace(p.getInventory().getItem(slot))) continue;
            client.gameMode.handleContainerInput(p.inventoryMenu.containerId, i, slot, ContainerInput.SWAP, p);
            return true;
        }
        return false;
    }

    private void navigate(Minecraft client, BlockPos target) {
        LocalPlayer p = client.player;
        if (client.options.keyUp.isDown() || client.options.keyDown.isDown() || client.options.keyLeft.isDown()
                || client.options.keyRight.isDown() || client.options.keyJump.isDown()) return;
        if (!target.equals(pathTarget) || p.tickCount >= nextRepath || route.isEmpty()) {
            pathTarget = target;
            BlockPos goal = target;
            boolean exact = false;
            double best = Double.POSITIVE_INFINITY;
            BlockState wanted = design.get(target.subtract(origin()));
            int slot = wanted == null ? -1 : hotbar(p, material(wanted));
            boolean loaded = world.hasChunkAt(target);
            boolean obstacle = loaded && wanted != null && needsBreak(world, target, wanted);
            double reach = p.blockInteractionRange();
            for (int y = -3; y <= 2; y++) for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
                BlockPos candidate = target.offset(x, y, z);
                if (!world.hasChunkAt(candidate) || !world.getBlockState(candidate).getCollisionShape(world, candidate).isEmpty()
                        || !world.getBlockState(candidate.above()).getCollisionShape(world, candidate.above()).isEmpty()
                        || world.getBlockState(candidate.below()).getCollisionShape(world, candidate.below()).isEmpty()) continue;
                Vec3 feet = Vec3.atBottomCenterOf(candidate);
                Vec3 shift = feet.subtract(p.position());
                AABB body = p.getBoundingBox().move(shift);
                if (world.containsAnyLiquid(body) || !world.noBlockCollision(p, body)) continue;
                Vec3 eyes = p.getEyePosition().add(shift);
                boolean suitable = false;
                if (loaded && wanted != null && eyes.distanceToSqr(Vec3.atCenterOf(target)) <= (reach + .6) * (reach + .6)) {
                    if (obstacle) {
                        var hit = world.clip(new ClipContext(eyes, Vec3.atCenterOf(target), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, p));
                        suitable = hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(target)
                                && hit.getLocation().distanceToSqr(eyes) <= reach * reach;
                    } else if (slot >= 0) suitable = placementAt(client, target, wanted, slot, eyes, body) != null;
                }
                if (!suitable && exact) continue;
                double cost = candidate.distSqr(p.blockPosition()) + candidate.distSqr(target) * .5;
                if (candidate.distSqr(p.blockPosition()) > 0 && (suitable && !exact || cost < best)) {
                    best = cost; goal = candidate; exact = suitable;
                }
            }
            route = VisualRoute.find(world, p, goal, pathRange.number(), true, exact);
            waypoint = Math.min(1, route.size() - 1);
            nextRepath = p.tickCount + 12;
        }
        if (route.isEmpty()) {
            failed.put(target, p.tickCount + 40);
            status = "No path to " + target.toShortString();
            return;
        }
        while (waypoint < route.size() - 1 && route.get(waypoint).distanceToSqr(p.position()) < .8) waypoint++;
        Vec3 next = route.get(waypoint);
        Vec3 delta = next.subtract(p.position());
        if (delta.horizontalDistanceSqr() < .12) { route = List.of(); return; }
        float yaw = (float)(Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90);
        if (!MoveFix.request(p, OWNER, 27, yaw, 0)) return;
        if (lockView.on()) { p.setYRot(yaw); p.setXRot(0); }
        MoveFix.setForcedMovement(OWNER, 1, 0, p.onGround() && delta.y > .45);
        status = "Walking to " + target.toShortString();
    }

    public void render(Minecraft client) {
        if (!module.active() || !preview.on() || !positioned.on() || client.level == null || client.player == null) return;
        BlockPos center = client.player.blockPosition();
        int count = 0;
        BlockPos buildOrigin = origin();
        BlockPos local = center.subtract(buildOrigin);
        scan: for (int sy = (local.getY() - 96) >> 4; sy <= (local.getY() + 96) >> 4; sy++) {
            for (int sz = (local.getZ() - 96) >> 4; sz <= (local.getZ() + 96) >> 4; sz++) {
                for (int sx = (local.getX() - 96) >> 4; sx <= (local.getX() + 96) >> 4; sx++) {
                    for (var entry : sections.getOrDefault(new BlockPos(sx, sy, sz), List.of())) {
                        BlockPos pos = buildOrigin.offset(entry.getKey());
                        if (pos.distSqr(center) > 96 * 96 || !client.level.hasChunkAt(pos)) continue;
                        if (matches(client.level.getBlockState(pos), entry.getValue())) continue;
                        int color = needsBreak(client.level, pos, entry.getValue()) ? 0xfffc725d
                                : 0xff000000 | BlockPalette.natural(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(entry.getValue().getBlock()),
                                        entry.getValue().getMapColor(client.level, pos).col);
                        int fill = (Math.round(opacity.number() * 2.55f) << 24) | color & 0xffffff;
                        var shape = entry.getValue().getShape(client.level, pos);
                        var style = GizmoStyle.strokeAndFill(color, 1, fill);
                        if (shape.isEmpty()) Gizmos.cuboid(pos, style).setAlwaysOnTop();
                        else for (AABB box : shape.toAabbs()) Gizmos.cuboid(box.move(pos), style).setAlwaysOnTop();
                        if (++count >= 1600) break scan;
                    }
                }
            }
        }
        if (running) for (int i = 1; i < route.size(); i++) Gizmos.line(route.get(i - 1), route.get(i), 0xff79ecc5, 1.5f);
    }
}
