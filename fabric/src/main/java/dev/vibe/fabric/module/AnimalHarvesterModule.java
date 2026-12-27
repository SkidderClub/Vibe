package dev.vibe.fabric.module;

import dev.vibe.fabric.module.AimedUse.Job;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.cow.AbstractCow;
import net.minecraft.world.entity.animal.goat.Goat;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.CampfireBlock;

/** Shears sheep, empties full hives and milks cows. */
public final class AnimalHarvesterModule {
    public final Option harvest = Option.multi("Harvest", List.of("Sheep", "Honeycomb", "Honey Bottles", "Milk"),
            List.of("Sheep", "Honeycomb", "Honey Bottles"));
    public final Option smoked = Option.toggle("Only Smoked Hives", true)
            .when(() -> harvest.selected("Honeycomb") || harvest.selected("Honey Bottles"));
    public final Option reserve = Option.number("Durability Reserve", 10, 1, 200, 1)
            .when(() -> harvest.selected("Sheep") || harvest.selected("Honeycomb"));
    final AimedUse use = new AimedUse("animal_harvester", "Harvest Delay (ms)", 4.5);
    public final Module module = Modules.toggle("Auto Animal Harvester", "SMP", "Shears sheep and collects honeycomb, honey and milk", false,
            use.options(harvest, smoked, reserve));

    private final Map<Object, Long> recent = new HashMap<>();

    public void prepare(Minecraft client) { use.prepare(client, module, this::jobs); }

    /** Give the server time to confirm. A refused target is retried after nearby work. */
    public void input(Minecraft client) {
        use.input(client, module, job -> recent.put(job.entity() == null ? job.block() : job.entity().getUUID(),
                System.nanoTime() + 1_000_000_000L));
    }

    private List<Job> jobs(LocalPlayer player) {
        long now = System.nanoTime();
        recent.values().removeIf(until -> until <= now);
        var jobs = new ArrayList<Job>();
        Predicate<ItemStack> bucket = stack -> stack.is(Items.BUCKET) && hasRoom(player, stack);
        boolean shear = harvest.selected("Sheep") && use.has(player, this::shears);
        boolean milk = harvest.selected("Milk") && use.has(player, bucket);
        if (shear || milk) for (Animal animal : player.level().getEntitiesOfClass(Animal.class, player.getBoundingBox().inflate(4))) {
            if (!animal.isAlive() || recent.containsKey(animal.getUUID()) || !use.inReach(player, animal)) continue;
            if (shear && animal instanceof Sheep sheep && sheep.readyForShearing()) jobs.add(new Job(animal, null, this::shears));
            else if (milk && !animal.isBaby() && (animal instanceof AbstractCow || animal instanceof Goat)) jobs.add(new Job(animal, null, bucket));
        }
        Predicate<ItemStack> tool = stack -> harvest.selected("Honeycomb") && shears(stack)
                || harvest.selected("Honey Bottles") && stack.is(Items.GLASS_BOTTLE) && hasRoom(player, stack);
        if (!use.has(player, tool)) return jobs;
        BlockPos eyes = BlockPos.containing(player.getEyePosition());
        int radius = (int)Math.ceil(use.reach(player, false));
        for (BlockPos pos : BlockPos.betweenClosed(eyes.offset(-radius, -radius, -radius), eyes.offset(radius, radius, radius)))
            if (!recent.containsKey(pos) && full(player.level(), pos)) jobs.add(new Job(null, pos.immutable(), tool));
        return jobs;
    }

    private boolean full(Level level, BlockPos pos) {
        var state = level.getBlockState(pos);
        return state.getBlock() instanceof BeehiveBlock && state.getValue(BeehiveBlock.HONEY_LEVEL) >= BeehiveBlock.MAX_HONEY_LEVELS
                && (!smoked.on() || CampfireBlock.isSmokeyPos(level, pos));
    }

    private boolean shears(ItemStack stack) {
        return stack.is(Items.SHEARS) && (!stack.isDamageableItem() || stack.getMaxDamage() - stack.getDamageValue() > reserve.number());
    }

    /** The filled item would be dropped without a free slot. */
    private static boolean hasRoom(LocalPlayer player, ItemStack stack) {
        return stack.getCount() == 1 || player.getInventory().getFreeSlot() >= 0;
    }
}
