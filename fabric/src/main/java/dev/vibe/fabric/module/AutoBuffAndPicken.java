package dev.vibe.fabric.module;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.rotation.MoveFix;
import dev.vibe.inventory.ItemSwitching;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;

/** Port of Legacy's AutoBuffModule and PickenSwitchModule using HotbarSwitches. */
public final class AutoBuffAndPicken {
    private static final String OWNER_POT = "autobuff";

    // AutoBuff
    public final ItemSwitching buffSwitching;
    public final Option buffModes = Option.multi("Modes",
            List.of("Auto Pot", "Auto Soup", "Auto Head", "Auto Eat", "Auto Gapple"),
            List.of("Auto Pot", "Auto Soup", "Auto Head", "Auto Eat", "Auto Gapple"));
    public final Option potHealth = Option.decimal("Auto Pot Health", 14.0, 1.0, 20.0, 0.5).when(() -> buffModes.selected("Auto Pot"));
    public final Option potDelay = Option.range("Auto Pot Delay (ms)", 250, 450, 0, 5000, 10).when(() -> buffModes.selected("Auto Pot"));
    public final Option soupHealth = Option.decimal("Auto Soup Health", 14.0, 1.0, 20.0, 0.5).when(() -> buffModes.selected("Auto Soup"));
    public final Option soupDelay = Option.range("Auto Soup Delay (ms)", 250, 450, 0, 5000, 10).when(() -> buffModes.selected("Auto Soup"));
    public final Option headHealth = Option.decimal("Auto Head Health", 12.0, 1.0, 20.0, 0.5).when(() -> buffModes.selected("Auto Head"));
    public final Option headDelay = Option.range("Auto Head Delay (ms)", 250, 450, 0, 5000, 10).when(() -> buffModes.selected("Auto Head"));
    public final Option eatHealth = Option.decimal("Auto Eat Health", 20.0, 1.0, 20.0, 0.5).when(() -> buffModes.selected("Auto Eat"));
    public final Option eatHunger = Option.number("Eat Below Hunger", 16, 1, 20, 1).when(() -> buffModes.selected("Auto Eat"));
    public final Option gappleHealth = Option.decimal("Auto Gapple Health", 14.0, 1.0, 20.0, 0.5).when(() -> buffModes.selected("Auto Gapple"));
    public final Option countAbsorption = Option.toggle("Count Absorption", false);
    public final Option groundPots = Option.toggle("Grounded Splash Potions", true).when(() -> buffModes.selected("Auto Pot"));
    public final Option timeout = Option.number("Use Timeout (ms)", 4000, 1000, 15000, 100);
    public final Module autoBuff;

    // Picken Switch
    public final ItemSwitching pickenSwitching;
    public final Option pickenPriority = Option.choice("Enchantment Priority", "Both", "Both", "Knockback", "Fire Aspect");
    public final Option pickenSelection = Option.choice("Enchanted Item", "Automatic", "Automatic", "Hotbar Slot");
    public final Option pickenSlot = Option.number("Item Slot", 9, 1, 9, 1).when(() -> pickenSelection.value().equals("Hotbar Slot"));
    public final Option autoWeapon = Option.toggle("Auto Equip Damage Weapon", true);
    public final Option warmup = Option.number("Weapon Warmup (ticks)", 2, 1, 10, 1);
    public final Option cooldown = Option.number("Cooldown (ticks)", 0, 0, 20, 1);
    public final Option playersOnly = Option.toggle("Players Only", true);
    public final Option respectTargets = Option.toggle("Respect Targets", true);
    public final Option skipBurning = Option.toggle("Skip Fire On Burning Targets", true);
    public final Option requireGround = Option.toggle("On Ground Only", false);
    public final Module pickenSwitch;

    private long nextBuffMs;
    private HotbarSwitches.Lease activeEatLease;
    private long eatStartMs;
    private int stableSlot = -1;
    private int stableTicks;
    private int tickCount;
    private int lastPickenTick = -1000;
    private HotbarSwitches.Lease pickenLease;

    public AutoBuffAndPicken() {
        List<Option> buffOpts = new ArrayList<>();
        buffSwitching = new ItemSwitching(s -> buffOpts.add(Option.legacy(s)), "Basic");
        buffOpts.addAll(List.of(buffModes, potHealth, potDelay, soupHealth, soupDelay,
                headHealth, headDelay, eatHealth, eatHunger, gappleHealth, countAbsorption, groundPots, timeout));
        autoBuff = Modules.toggle("AutoBuff", "Combat",
                "Use healing items and food with delayed hotbar selection", false,
                buffOpts.toArray(Option[]::new));

        List<Option> pickenOpts = new ArrayList<>();
        pickenSwitching = new ItemSwitching(s -> pickenOpts.add(Option.legacy(s)), "Basic");
        pickenOpts.addAll(List.of(pickenPriority, pickenSelection, pickenSlot, autoWeapon,
                warmup, cooldown, playersOnly, respectTargets, skipBurning, requireGround));
        pickenSwitch = Modules.toggle("Picken Switch", "Combat",
                "Combine cached weapon damage with an enchanted hotbar item's effects", false,
                pickenOpts.toArray(Option[]::new));
    }

    public boolean ownsUseInput() {
        return activeEatLease != null;
    }

    public void tick(Minecraft client) {
        tickCount++;
        tickAutoBuff(client);
        tickPicken(client);
    }

    private void tickAutoBuff(Minecraft client) {
        LocalPlayer p = client.player;
        long now = System.nanoTime() / 1_000_000L;
        if (!autoBuff.active() || !MovementSupport.controlling(client) || client.gameMode == null) {
            releaseEat();
            MoveFix.release(OWNER_POT);
            return;
        }
        if (activeEatLease != null) {
            if (!activeEatLease.valid() || !p.isUsingItem() || now - eatStartMs > timeout.number()) {
                releaseEat();
            }
            return;
        }
        MoveFix.release(OWNER_POT);
        if (now < nextBuffMs || p.isUsingItem()) return;
        float hp = p.getHealth() + (countAbsorption.on() ? p.getAbsorptionAmount() : 0f);

        // Priority: Soup -> Pot -> Head -> Gapple -> Eat
        if (buffModes.selected("Auto Soup") && hp <= soupHealth.decimal()) {
            int slot = findHotbar(p, stack -> stack.is(Items.MUSHROOM_STEW));
            if (slot >= 0) {
                useInstant(client, p, slot);
                nextBuffMs = now + (long) soupDelay.lower();
                return;
            }
        }
        if (buffModes.selected("Auto Pot") && hp <= potHealth.decimal() && (!groundPots.on() || p.onGround())) {
            int slot = findHotbar(p, AutoBuffAndPicken::isHealingSplash);
            if (slot >= 0) {
                MoveFix.request(p, OWNER_POT, 26, p.getYRot(), 89f);
                useInstant(client, p, slot);
                nextBuffMs = now + (long) potDelay.lower();
                return;
            }
        }
        if (buffModes.selected("Auto Head") && hp <= headHealth.decimal()) {
            int slot = findHotbar(p, stack -> stack.is(Items.PLAYER_HEAD));
            if (slot >= 0) {
                useInstant(client, p, slot);
                nextBuffMs = now + (long) headDelay.lower();
                return;
            }
        }
        if (buffModes.selected("Auto Gapple") && hp <= gappleHealth.decimal()) {
            int slot = findHotbar(p, stack -> stack.is(Items.GOLDEN_APPLE) || stack.is(Items.ENCHANTED_GOLDEN_APPLE));
            if (slot >= 0) {
                startConsumable(client, p, slot, now);
                return;
            }
        }
        if (buffModes.selected("Auto Eat") && (p.getFoodData().getFoodLevel() <= eatHunger.number() || hp <= eatHealth.decimal() && p.getFoodData().getFoodLevel() < 20)) {
            int slot = findHotbar(p, stack -> stack.has(DataComponents.FOOD) && !stack.is(Items.ROTTEN_FLESH) && !stack.is(Items.SPIDER_EYE));
            if (slot >= 0) {
                startConsumable(client, p, slot, now);
            }
        }
    }

    private void useInstant(Minecraft client, LocalPlayer p, int slot) {
        try (var lease = HotbarSwitches.acquire(client, buffSwitching, slot)) {
            if (lease != null && lease.valid()) {
                lease.perform(() -> client.gameMode.useItem(p, InteractionHand.MAIN_HAND));
            }
        }
    }

    private void startConsumable(Minecraft client, LocalPlayer p, int slot, long now) {
        var lease = HotbarSwitches.acquire(client, buffSwitching, slot);
        if (lease == null || !lease.valid()) return;
        lease.perform(() -> client.gameMode.useItem(p, InteractionHand.MAIN_HAND));
        activeEatLease = lease;
        eatStartMs = now;
    }

    private void releaseEat() {
        if (activeEatLease != null) {
            activeEatLease.close();
            activeEatLease = null;
        }
    }

    private void tickPicken(Minecraft client) {
        finishPicken();
        LocalPlayer p = client.player;
        if (!pickenSwitch.active() || p == null || client.level == null) {
            stableSlot = -1;
            stableTicks = 0;
            return;
        }
        int cur = p.getInventory().getSelectedSlot();
        if (cur == stableSlot) stableTicks++;
        else {
            stableSlot = cur;
            stableTicks = 0;
        }
    }

    public void beforeAttack(Minecraft client, Entity target) {
        LocalPlayer p = client.player;
        if (!pickenSwitch.active() || p == null || client.gameMode == null || !(target instanceof LivingEntity living)) return;
        if (pickenLease != null || stableTicks < warmup.number() || tickCount - lastPickenTick < cooldown.number()) return;
        if (playersOnly.on() && !(living instanceof Player)) return;
        if (respectTargets.on() && !VibeFabric.MODULES.targets.canTarget(living)) return;
        if (requireGround.on() && !p.onGround()) return;
        if (p.isUsingItem() || client.gameMode.isDestroying()) return;

        int slot = selectEnchantedSlot(p, living);
        if (slot < 0 || slot == p.getInventory().getSelectedSlot()) return;
        pickenLease = HotbarSwitches.acquire(client, pickenSwitching, slot);
        if (pickenLease != null) lastPickenTick = tickCount;
    }

    public void finishPicken() {
        if (pickenLease != null) {
            pickenLease.close();
            pickenLease = null;
        }
    }

    private int selectEnchantedSlot(LocalPlayer p, LivingEntity target) {
        if (pickenSelection.value().equals("Hotbar Slot")) {
            return Math.max(0, Math.min(8, pickenSlot.number() - 1));
        }
        int bestSlot = -1;
        int bestScore = 0;
        String prio = pickenPriority.value();
        for (int i = 0; i < 9; i++) {
            ItemStack stack = p.getInventory().getItem(i);
            if (stack.isEmpty()) continue;
            int kb = enchantLevel(stack, Enchantments.KNOCKBACK);
            int fire = skipBurning.on() && target.isOnFire() ? 0 : enchantLevel(stack, Enchantments.FIRE_ASPECT);
            int score = switch (prio) {
                case "Knockback" -> kb * 10;
                case "Fire Aspect" -> fire * 10;
                default -> kb * 10 + fire * 8;
            };
            if (score > bestScore) {
                bestScore = score;
                bestSlot = i;
            }
        }
        return bestSlot;
    }

    private static int enchantLevel(ItemStack stack, net.minecraft.resources.ResourceKey<net.minecraft.world.item.enchantment.Enchantment> key) {
        var enchants = stack.get(DataComponents.ENCHANTMENTS);
        if (enchants == null) return 0;
        for (var entry : enchants.entrySet()) {
            if (entry.getKey().is(key)) return entry.getIntValue();
        }
        return 0;
    }

    private static boolean isHealingSplash(ItemStack stack) {
        if (!stack.is(Items.SPLASH_POTION)) return false;
        var contents = stack.get(DataComponents.POTION_CONTENTS);
        if (contents == null) return false;
        for (var effect : contents.getAllEffects()) {
            if (effect.getEffect().equals(MobEffects.INSTANT_HEALTH) || effect.getEffect().equals(MobEffects.REGENERATION)) {
                return true;
            }
        }
        return false;
    }

    private static int findHotbar(LocalPlayer p, java.util.function.Predicate<ItemStack> test) {
        for (int i = 0; i < 9; i++) {
            ItemStack stack = p.getInventory().getItem(i);
            if (!stack.isEmpty() && test.test(stack)) return i;
        }
        return -1;
    }
}
