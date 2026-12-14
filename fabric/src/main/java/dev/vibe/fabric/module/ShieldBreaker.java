package dev.vibe.fabric.module;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.mixin.AttackInputAccess;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.inventory.ItemSwitching;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;

/** Limit each sequence to the same player and the same raised shield. */
public final class ShieldBreaker {
    private final Option equip = delay("Switch Delay (ms)", 30, 60);
    private final Option first = delay("First Hit Delay (ms)", 50, 100);
    private final Option between = delay("Click Delay (ms)", 80, 120);
    private final Option restore = delay("Switch Back Delay (ms)", 50, 100);
    private final Option clicks = Option.range("Clicks", 1, 1, 1, 4, 1);
    public final Modules.Module module;
    public final ItemSwitching switching;

    public ShieldBreaker() {
        var settings = new java.util.ArrayList<Option>();
        switching = new ItemSwitching(s -> settings.add(Option.legacy(s)), "Basic");
        settings.addAll(java.util.List.of(equip, first, clicks, between, restore));
        module = Modules.toggle("ShieldBreaker", "Combat", "Use a hotbar axe against a raised shield under the crosshair",
                false, settings.toArray(Option[]::new));
    }

    public boolean handles(net.minecraft.world.entity.Entity entity) {
        return !usingAttackInput && target == entity && TargetsModule.facingShield(entity);
    }

    private HotbarSwitches.Lease axe;
    private Player target;
    private long due;
    private int remaining;
    private boolean done;
    private boolean usingAttackInput;

    private static Option delay(String name, int min, int max) {
        return Option.range(name, min, max, 0, 1000, 1);
    }

    private static int sample(Option range) {
        return ThreadLocalRandom.current().nextInt((int)range.lower(), (int)range.upper() + 1);
    }

    private static int findAxe(net.minecraft.world.entity.player.Inventory inventory) {
        for (int i = 0; i < 9; i++) if (inventory.getItem(i).is(ItemTags.AXES)) return i;
        return -1;
    }

    public boolean busy() { return target != null && !done; }

    private void reset() {
        if (axe != null) axe.close();
        axe = null;
        target = null;
        done = false;
    }

    public void tick(Minecraft client) {
        var player = client.player;
        if (!module.active() || player == null || !player.isAlive() || player.isSpectator()
                || client.gameMode == null || client.gui.screen() != null || player.isUsingItem()) {
            reset();
            return;
        }
        long now = System.nanoTime() / 1_000_000;
        if (axe != null && remaining == 0) {
            if (now >= due || !axe.valid()) {
                axe.close();
                axe = null;
                done = true;
            }
            return;
        }
        if (!(client.hitResult instanceof EntityHitResult hit) || !(hit.getEntity() instanceof Player other)
                || !TargetsModule.facingShield(other) || !VibeFabric.MODULES.targets.canTarget(other)
                || !CombatSupport.hasCurrentAttackTarget(client, other)) {
            reset();
            return;
        }
        var inventory = player.getInventory();
        if (other != target) {
            reset();
            if (findAxe(inventory) < 0) return;
            target = other;
            due = now + sample(equip);
            remaining = sample(clicks);
        }
        if (done || now < due) return;
        if (axe == null) {
            int slot = findAxe(inventory);
            if (slot < 0 || (axe = HotbarSwitches.acquire(client, switching, slot)) == null) {
                reset();
                return;
            }
            due = now + sample(first);
            return;
        }
        if (!axe.valid() || !inventory.getItem(axe.slot()).is(ItemTags.AXES)) { reset(); return; }
        if (client.missTime > 0) return;
        usingAttackInput = true;
        try {
            axe.perform(((AttackInputAccess)client)::vibe$startAttack);
        } finally {
            usingAttackInput = false;
        }
        due = now + sample(--remaining == 0 ? restore : between);
    }
}
