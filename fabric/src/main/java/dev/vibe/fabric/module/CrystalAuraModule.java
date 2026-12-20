package dev.vibe.fabric.module;

import dev.vibe.combat.RotationMath;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.mixin.AttackInputAccess;
import dev.vibe.fabric.mixin.LocalPlayerRotationAccess;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.rotation.MoveFix;
import dev.vibe.inventory.ItemSwitching;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Targets players with end crystals using normal game interactions and Vibe's rotation owner. */
public final class CrystalAuraModule {
    private static final String OWNER = "crystal_aura";
    private static final int PRIORITY = 22;
    public final Option range = Option.decimal("Range", 4.5, 1, 6, .1);
    public final Option placeDelay = Option.number("Place Delay (ticks)", 1, 0, 10, 1);
    public final Option breakDelay = Option.number("Break Delay (ticks)", 1, 0, 10, 1);
    public final Option silentAim = Option.toggle("Silent Aim", true);
    public final Option smoothAim = Option.toggle("Smooth Aim", true);
    public final Option aimSpeed = Option.number("Aim Speed", 45, 1, 180, 1).when(smoothAim::on);
    public final Option antiSuicide = Option.toggle("Anti-Suicide", true);
    public final Option requireHeld = Option.toggle("Require Held", false);
    public final Option facePlace = Option.number("Face Place Threshold", 10, 1, 20, 1);
    public final ItemSwitching switching;
    public final Module module;

    private LocalPlayer actor;
    private ClientLevel world;
    private Plan pending;
    private int nextPlace, nextBreak;
    private EndCrystal lastAttacked;
    private int retryBreak;

    private sealed interface Plan permits Break, Place {
        Player target();
        Vec3 aim();
    }

    private record Break(Player target, Vec3 aim, EndCrystal crystal) implements Plan { }
    private record Place(Player target, Vec3 aim, BlockPos support, BlockPos base, Item item) implements Plan { }

    public CrystalAuraModule() {
        var options = new ArrayList<>(List.of(range, placeDelay, breakDelay, silentAim, smoothAim, aimSpeed,
                antiSuicide, requireHeld, facePlace));
        switching = new ItemSwitching(setting -> options.add(Option.legacy(setting)), "Silent");
        module = Modules.toggle("CrystalAura", "SMP", "Places and detonates crystals near eligible players", false,
                options.toArray(Option[]::new));
        module.enabled().onChange(value -> { if (!module.active()) reset(); });
    }

    public void prepare(Minecraft client) {
        pending = null;
        if (!canAct(client)) {
            reset();
            return;
        }
        LocalPlayer player = client.player;
        if (actor != player || world != client.level) {
            reset();
            actor = player;
            world = client.level;
        }
        if (MoveFix.hasOtherRotationOwner(OWNER)) return;

        Player target = findTarget(player);
        Plan plan = target == null ? null : plan(client, player, target);
        if (plan == null) {
            MoveFix.release(OWNER);
            return;
        }

        var angles = MoveFix.angles(player);
        var wanted = CombatSupport.rotationsTo(player.getEyePosition(), plan.aim());
        float speed = smoothAim.on() ? aimSpeed.number() : 180;
        float yaw = angles.yaw() + Math.clamp(RotationMath.difference(wanted[0], angles.yaw()), -speed, speed);
        float pitch = angles.pitch() + Math.clamp(wanted[1] - angles.pitch(), -speed, speed);
        if (!MoveFix.request(player, OWNER, PRIORITY, yaw, pitch)) return;
        if (!silentAim.on()) {
            player.setYRot(yaw);
            player.setXRot(pitch);
        }
        pending = plan;
    }

    /** Interact during input handling, using the rotation from the previous movement packet. */
    public void input(Minecraft client) {
        Plan action = pending;
        LocalPlayer player = client.player;
        if (action == null || actor != player) return;
        pending = null;
        if (!MoveFix.ownsRotation(OWNER) || !canAct(client) || !validTarget(player, action.target())) return;
        var eyes = player.getEyePosition();
        var sent = (LocalPlayerRotationAccess)player;
        var look = Vec3.directionFromRotation(sent.vibe$lastSentPitch(), sent.vibe$lastSentYaw());
        if (action instanceof Break attack) {
            breakCrystal(client, player, attack, eyes, look);
        } else if (action instanceof Place placement) {
            placeItem(client, player, placement, eyes, look);
        }
    }

    private Plan plan(Minecraft client, LocalPlayer player, Player target) {
        if (player.tickCount >= nextBreak && weaponSlot(player) != -2) {
            Break crystal = findCrystal(client.level, player, target);
            if (crystal != null) return crystal;
        }
        if (player.tickCount < nextPlace || handFor(player, Items.END_CRYSTAL) == null
                && (requireHeld.on() || hotbarSlot(player, Items.END_CRYSTAL) < 0)) return null;
        Place existing = findPlacement(client.level, player, target, Items.END_CRYSTAL);
        if (existing != null || handFor(player, Items.OBSIDIAN) == null && hotbarSlot(player, Items.OBSIDIAN) < 0) {
            return existing;
        }
        return findPlacement(client.level, player, target, Items.OBSIDIAN);
    }

    private Player findTarget(LocalPlayer player) {
        Player nearest = null;
        double best = Double.POSITIVE_INFINITY;
        for (Player candidate : world.players()) {
            if (!validTarget(player, candidate)) continue;
            double distance = player.distanceToSqr(candidate);
            if (distance < best) {
                best = distance;
                nearest = candidate;
            }
        }
        return nearest;
    }

    private boolean validTarget(LocalPlayer player, Player target) {
        return !target.isCreative() && !target.isSpectator()
                && player.distanceToSqr(target) <= range.decimal() * range.decimal()
                && VibeFabric.MODULES.targets.canTarget(target);
    }

    private Break findCrystal(ClientLevel level, LocalPlayer player, Player target) {
        Vec3 eyes = player.getEyePosition();
        double reach = entityReach(player);
        Break best = null;
        double bestScore = 0;
        var search = new AABB(eyes, eyes).inflate(reach);
        for (EndCrystal crystal : level.getEntitiesOfClass(EndCrystal.class, search)) {
            if (!crystal.isAlive() || crystal == lastAttacked && player.tickCount < retryBreak) continue;
            if (CombatSupport.distanceToBox(player, crystal) > reach) continue;
            AABB box = crystal.getBoundingBox();
            Vec3 aim = new Vec3(Math.clamp(eyes.x, box.minX + .02, box.maxX - .02),
                    Math.clamp(eyes.y, box.minY + .02, box.maxY - .02),
                    Math.clamp(eyes.z, box.minZ + .02, box.maxZ - .02));
            if (!CombatSupport.hasLineOfSight(level, player, aim)) continue;
            double score = score(player, target, crystal.position());
            if (score > bestScore) {
                bestScore = score;
                best = new Break(target, aim, crystal);
            }
        }
        return best;
    }

    private Place findPlacement(ClientLevel level, LocalPlayer player, Player target, Item item) {
        var eyes = player.getEyePosition();
        double reach = blockReach(player);
        int radius = (int)Math.ceil(reach);
        var origin = BlockPos.containing(eyes);
        Place best = null;
        double bestScore = 0;
        for (var base : BlockPos.betweenClosed(origin.offset(-radius, -radius, -radius),
                origin.offset(radius, radius, radius))) {
            if (eyes.distanceToSqr(Vec3.atCenterOf(base)) > (reach + .9) * (reach + .9)
                    || !canPlaceOn(level, base, item)) continue;
            BlockPos support = item == Items.OBSIDIAN ? base.below() : base;
            var hit = visibleFace(level, player, support, reach, item == Items.OBSIDIAN);
            if (hit == null) continue;
            double score = score(player, target, Vec3.atBottomCenterOf(base.above()));
            if (score > bestScore) {
                bestScore = score;
                best = new Place(target, hit.getLocation(), support.immutable(), base.immutable(), item);
            }
        }
        return best;
    }

    private static BlockHitResult visibleFace(ClientLevel level, LocalPlayer player, BlockPos support, double reach,
            boolean topOnly) {
        Vec3 eyes = player.getEyePosition();
        for (Direction side : Direction.values()) {
            if (topOnly && side != Direction.UP) continue;
            Vec3 face = Vec3.atCenterOf(support).add(Vec3.atLowerCornerOf(side.getUnitVec3i()).scale(.499));
            if (eyes.distanceToSqr(face) > reach * reach) continue;
            var hit = level.clip(new ClipContext(eyes, face, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
            if (hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(support)
                    && (!topOnly || hit.getDirection() == Direction.UP)) return hit;
        }
        return null;
    }

    private static boolean canPlaceOn(ClientLevel level, BlockPos base, Item item) {
        var state = level.getBlockState(base);
        if (item == Items.END_CRYSTAL) {
            if (!state.is(Blocks.OBSIDIAN) && !state.is(Blocks.BEDROCK)) return false;
        } else {
            if (!state.isAir()) return false;
            var support = level.getBlockState(base.below());
            if (support.hasBlockEntity() || !support.isFaceSturdy(level, base.below(), Direction.UP)
                    || !level.getEntities(null, new AABB(base)).isEmpty()) return false;
        }
        var above = base.above();
        return level.isEmptyBlock(above) && level.getEntities(null, new AABB(above).expandTowards(0, 1, 0)).isEmpty();
    }

    private void breakCrystal(Minecraft client, LocalPlayer player, Break action, Vec3 eyes, Vec3 look) {
        var crystal = action.crystal();
        if (!crystal.isAlive() || score(player, action.target(), crystal.position()) <= 0) return;
        double reach = entityReach(player);
        Vec3 end = eyes.add(look.scale(reach));
        var block = world.clip(new ClipContext(eyes, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        var hit = ProjectileUtil.getEntityHitResult(player, eyes, end, new AABB(eyes, end).inflate(1),
                entity -> entity.isPickable() && !entity.isSpectator(), eyes.distanceToSqr(block.getLocation()));
        if (hit == null || hit.getEntity() != crystal) return;
        int slot = weaponSlot(player);
        if (slot == -2) return;
        boolean attacked;
        if (slot == -1) {
            if (HotbarSwitches.selectedSlot(client) != player.getInventory().getSelectedSlot()) return;
            attacked = hit(client, player, hit);
        } else {
            try (var lease = HotbarSwitches.acquire(client, switching, slot)) {
                if (lease == null) return;
                attacked = lease.perform(() -> hit(client, player, hit));
            }
        }
        if (!attacked) return;
        nextBreak = player.tickCount + Math.max(1, breakDelay.number());
        lastAttacked = crystal;
        retryBreak = player.tickCount + 4;
    }

    private void placeItem(Minecraft client, LocalPlayer player, Place action, Vec3 eyes, Vec3 look) {
        if (requireHeld.on() && handFor(player, Items.END_CRYSTAL) == null
                || !canPlaceOn(world, action.base(), action.item())
                || score(player, action.target(), Vec3.atBottomCenterOf(action.base().above())) <= 0) return;
        var hit = world.clip(new ClipContext(eyes, eyes.add(look.scale(blockReach(player))),
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        if (hit.getType() != HitResult.Type.BLOCK || !hit.getBlockPos().equals(action.support())
                || action.item() == Items.OBSIDIAN && hit.getDirection() != Direction.UP) return;
        var hand = handFor(player, action.item());
        boolean used;
        if (hand != null) {
            if (hand == InteractionHand.MAIN_HAND && HotbarSwitches.selectedSlot(client) != player.getInventory().getSelectedSlot()) return;
            used = use(client, player, hand, hit);
        } else {
            try (var lease = HotbarSwitches.acquire(client, switching, hotbarSlot(player, action.item()))) {
                if (lease == null) return;
                used = lease.perform(() -> use(client, player, InteractionHand.MAIN_HAND, hit));
            }
        }
        if (used) nextPlace = player.tickCount + Math.max(1, placeDelay.number());
    }

    private static boolean hit(Minecraft client, LocalPlayer player, EntityHitResult hit) {
        if (client.missTime > 0 || player.isHandsBusy()
                || player.cannotAttackWithItem(player.getMainHandItem(), 0)
                || !player.getMainHandItem().isItemEnabled(client.level.enabledFeatures())) return false;
        var previousHit = client.hitResult;
        var previousPick = client.crosshairPickEntity;
        try {
            client.hitResult = hit;
            client.crosshairPickEntity = hit.getEntity();
            // startAttack includes the 26.4 punch packet and the item's native swing animation.
            ((AttackInputAccess)client).vibe$startAttack();
            return true;
        } finally {
            client.hitResult = previousHit;
            client.crosshairPickEntity = previousPick;
        }
    }

    private static boolean use(Minecraft client, LocalPlayer player, InteractionHand hand, BlockHitResult hit) {
        var stack = player.getItemInHand(hand);
        if (player.isHandsBusy() || player.getCooldowns().isOnCooldown(stack)
                || !stack.isItemEnabled(client.level.enabledFeatures())) return false;
        var animation = stack.getInteractAnimation();
        int count = stack.getCount();
        var result = client.gameMode.useItemOn(player, hand, hit);
        if (result instanceof InteractionResult.Success success
                && success.swingSource() == InteractionResult.SwingSource.PREDICTED) {
            player.swing(hand, animation, false);
            if (!stack.isEmpty() && (stack.getCount() != count || player.hasInfiniteMaterials())) player.itemUsed(hand);
        }
        return result.consumesAction();
    }

    private double score(LocalPlayer player, Player target, Vec3 blast) {
        double damage = CrystalBlast.damage(target, blast);
        if (damage < (target.getHealth() <= facePlace.number() ? 1 : 4)) return 0;
        double self = CrystalBlast.damage(player, blast);
        if (antiSuicide.on() && self >= player.getHealth() + player.getAbsorptionAmount()) return 0;
        return Math.max(.01, Math.min(damage, target.getHealth() + target.getAbsorptionAmount()) - self * .5);
    }

    /** -1 means the held item can attack. -2 means weakness can't be overcome with the hotbar. */
    private static int weaponSlot(LocalPlayer player) {
        if (!player.hasEffect(MobEffects.WEAKNESS) || player.getAttributeValue(Attributes.ATTACK_DAMAGE) > 0) return -1;
        for (int i = 0; i < 9; i++) {
            var stack = player.getInventory().getItem(i);
            if (stack.is(ItemTags.SWORDS) || stack.is(ItemTags.AXES)) return i;
        }
        return -2;
    }

    private static int hotbarSlot(LocalPlayer player, Item item) {
        for (int i = 0; i < 9; i++) if (player.getInventory().getItem(i).is(item)) return i;
        return -1;
    }

    private static InteractionHand handFor(LocalPlayer player, Item item) {
        if (player.getMainHandItem().is(item)) return InteractionHand.MAIN_HAND;
        return player.getOffhandItem().is(item) ? InteractionHand.OFF_HAND : null;
    }

    private double entityReach(LocalPlayer player) {
        return Math.min(range.decimal(), player.getAttributeValue(Attributes.ENTITY_INTERACTION_RANGE));
    }

    private double blockReach(LocalPlayer player) {
        return Math.min(range.decimal(), player.getAttributeValue(Attributes.BLOCK_INTERACTION_RANGE));
    }

    private boolean canAct(Minecraft client) {
        return module.active() && client.level != null && client.gameMode != null && MovementSupport.controlling(client)
                && !client.player.isSpectator() && !client.player.isUsingItem() && client.getCameraEntity() == client.player
                && !client.gameMode.isDestroying() && !VibeFabric.MODULES.combat.shieldBreaker.busy()
                && !VibeFabric.MODULES.combat.auraHasTarget();
    }

    private void reset() {
        MoveFix.release(OWNER);
        actor = null;
        world = null;
        pending = null;
        lastAttacked = null;
        nextPlace = nextBreak = retryBreak = 0;
    }
}
