package dev.vibe.fabric.module;

import dev.vibe.combat.RotationMath;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.rotation.MoveFix;
import dev.vibe.inventory.ItemSwitching;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Port of Legacy's AutoToolModule and AutoWaterModule using HotbarSwitches and MoveFix. */
public final class AutoToolAndWater {
    private static final String OWNER_WATER = "autowater";

    // AutoTool
    public final Option toolTypes = Option.multi("Types", List.of("Weapon", "Tools"), List.of("Weapon", "Tools"));
    public final ItemSwitching toolSwitching;
    public final Option durabilityReserve = Option.number("Durability Reserve", 0, 0, 500, 1);
    public final Option startDelay = Option.range("Start Delay (ms)", 40, 95, 0, 1000, 5);
    public final Option switchBack = Option.toggle("Switch Back", true);
    public final Option switchBackDelay = Option.range("Switch Back Delay (ms)", 80, 160, 0, 2000, 5);
    public final Module autoTool;

    // Auto Water
    public final ItemSwitching waterSwitching;
    public final Option waterRotSpeed = Option.number("Rotation Speed", 90, 5, 180, 1);
    public final Option waterDelay = Option.number("Delay (ms)", 500, 150, 2000, 25);
    public final Module autoWater;

    private HotbarSwitches.Lease toolLease;
    private int wantedSlot = -1;
    private long wantedSince;
    private long waitStart;
    private long lastAction;
    private long waitBack;

    private long nextWaterMs;
    private boolean waterAiming;

    public AutoToolAndWater() {
        List<Option> toolOpts = new ArrayList<>(List.of(toolTypes));
        toolSwitching = new ItemSwitching(s -> toolOpts.add(Option.legacy(s)), "Basic");
        toolOpts.addAll(List.of(durabilityReserve, startDelay, switchBack, switchBackDelay));
        autoTool = Modules.toggle("AutoTool", "World",
                "Select the best hotbar tool for the current vanilla action", false,
                toolOpts.toArray(Option[]::new));

        List<Option> waterOpts = new ArrayList<>();
        waterSwitching = new ItemSwitching(s -> waterOpts.add(Option.legacy(s)), "Silent");
        waterOpts.addAll(List.of(waterRotSpeed, waterDelay));
        autoWater = Modules.toggle("Auto Water", "World",
                "Place water below you to extinguish fire", false,
                waterOpts.toArray(Option[]::new));
    }

    public void tick(Minecraft client) {
        tickAutoWater(client);
    }

    public <T> T withTool(java.util.function.Supplier<T> action) {
        if (toolLease == null || !toolLease.valid()) return action.get();
        return toolLease.perform(action);
    }

    public void tickAutoTool(Minecraft client) {
        LocalPlayer p = client.player;
        if (toolLease != null && !toolLease.valid()) releaseTool();
        if (!autoTool.active() || VibeFabric.MODULES.combat.shieldBreaker.busy() || p == null || client.level == null || client.gui.screen() != null) {
            releaseTool();
            return;
        }
        long now = System.nanoTime() / 1_000_000L;
        int desired = desiredSlot(client, p);
        if (desired < 0 || desired == p.getInventory().getSelectedSlot() && toolLease == null) {
            wantedSince = 0;
            boolean mining = client.gameMode != null && client.gameMode.isDestroying();
            if (toolLease != null && !mining && !client.options.keyAttack.isDown()
                    && now - lastAction >= waitBack) {
                if (!toolSwitching.silent() && !switchBack.on()) toolLease.keepSelection();
                releaseTool();
            }
            return;
        }
        if (toolLease != null && toolLease.slot() == desired) {
            lastAction = now;
            return;
        }
        if (wantedSince == 0 || wantedSlot != desired) {
            wantedSlot = desired;
            wantedSince = now;
            waitStart = sampleRange(startDelay);
        }
        if (now - wantedSince < waitStart) return;
        releaseTool();
        toolLease = HotbarSwitches.acquire(client, toolSwitching, desired);
        lastAction = now;
        waitBack = sampleRange(switchBackDelay);
        wantedSince = 0;
    }

    private int desiredSlot(Minecraft client, LocalPlayer p) {
        if (!client.options.keyAttack.isDown() || client.hitResult == null) return -1;
        if (client.hitResult instanceof BlockHitResult bhr && bhr.getType() == HitResult.Type.BLOCK && toolTypes.selected("Tools")) {
            BlockState state = client.level.getBlockState(bhr.getBlockPos());
            return bestToolForBlock(p, state);
        }
        if (client.hitResult instanceof EntityHitResult && toolTypes.selected("Weapon")) {
            return bestWeapon(p);
        }
        return -1;
    }

    public int bestToolForBlock(LocalPlayer p, BlockState state) {
        int current = p.getInventory().getSelectedSlot();
        int best = current;
        float bestSpeed = usableDurability(p.getInventory().getItem(current))
                ? p.getInventory().getItem(current).getDestroySpeed(state) : 0f;
        for (int i = 0; i < 9; i++) {
            ItemStack stack = p.getInventory().getItem(i);
            if (stack.isEmpty() || !usableDurability(stack)) continue;
            float speed = stack.getDestroySpeed(state);
            if (speed > bestSpeed + 0.1f) {
                bestSpeed = speed;
                best = i;
            }
        }
        return best;
    }

    private int bestWeapon(LocalPlayer p) {
        int best = -1;
        int bestScore = 0;
        for (int i = 0; i < 9; i++) {
            ItemStack stack = p.getInventory().getItem(i);
            if (stack.isEmpty() || !usableDurability(stack)) continue;
            int score = stack.is(ItemTags.SWORDS) ? 10 : stack.is(ItemTags.AXES) ? 8 : 0;
            if (score > bestScore) {
                bestScore = score;
                best = i;
            }
        }
        return best;
    }

    private boolean usableDurability(ItemStack stack) {
        if (!stack.isDamageableItem()) return true;
        int remaining = stack.getMaxDamage() - stack.getDamageValue();
        return remaining > durabilityReserve.number();
    }

    private void releaseTool() {
        if (toolLease != null) {
            toolLease.close();
            toolLease = null;
        }
        wantedSlot = -1;
        wantedSince = 0;
    }

    private void tickAutoWater(Minecraft client) {
        LocalPlayer p = client.player;
        if (!autoWater.active() || !MovementSupport.controlling(client) || client.gameMode == null
                || !p.isOnFire() || p.isInWater() || p.isUsingItem() || client.gameMode.isDestroying()) {
            if (waterAiming) {
                waterAiming = false;
                MoveFix.release(OWNER_WATER);
            }
            return;
        }
        long now = System.nanoTime() / 1_000_000L;
        if (now < nextWaterMs) {
            if (waterAiming) {
                waterAiming = false;
                MoveFix.release(OWNER_WATER);
            }
            return;
        }
        int bucketSlot = -1;
        for (int i = 0; i < 9; i++) {
            if (p.getInventory().getItem(i).is(Items.WATER_BUCKET)) {
                bucketSlot = i;
                break;
            }
        }
        if (bucketSlot < 0) return;
        Vec3 eyes = p.getEyePosition();
        HitResult hit = client.level.clip(new ClipContext(eyes, eyes.add(0, -4.5, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        if (!(hit instanceof BlockHitResult bhr) || bhr.getType() != HitResult.Type.BLOCK || bhr.getDirection() != Direction.UP) {
            return;
        }
        BlockPos dest = bhr.getBlockPos().above();
        if (!client.level.getBlockState(dest).getFluidState().isEmpty()) return;

        MoveFix.Angles cur = MoveFix.angles(p);
        float speed = waterRotSpeed.number();
        float nextPitch = cur.pitch() + RotationMath.clamp(90f - cur.pitch(), -speed, speed);
        MoveFix.request(p, OWNER_WATER, 29, cur.yaw(), nextPitch);
        waterAiming = true;
        if (nextPitch >= 89.0f) {
            try (var lease = HotbarSwitches.acquire(client, waterSwitching, bucketSlot)) {
                if (lease != null && lease.valid()) {
                    lease.perform(() -> client.gameMode.useItem(p, InteractionHand.MAIN_HAND));
                    nextWaterMs = now + waterDelay.number();
                }
            }
            waterAiming = false;
            MoveFix.release(OWNER_WATER);
        }
    }

    private static long sampleRange(Option range) {
        long lo = Math.round(range.lower()), hi = Math.round(range.upper());
        return hi <= lo ? lo : ThreadLocalRandom.current().nextLong(lo, hi + 1);
    }
}
