package dev.vibe.fabric.module;

import dev.vibe.fabric.module.AimedUse.Job;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.FlowerBlock;

/** Feeds pairs of nearby adult animals. */
public final class AutoBreederModule {
    private static final Map<String, Supplier<EntityType<?>>> ANIMALS = new LinkedHashMap<>();
    static {
        // Tamed animals and pandas need more than food. The types only exist once the game has registered them.
        ANIMALS.put("Cows", () -> EntityTypes.COW);
        ANIMALS.put("Sheep", () -> EntityTypes.SHEEP);
        ANIMALS.put("Pigs", () -> EntityTypes.PIG);
        ANIMALS.put("Chickens", () -> EntityTypes.CHICKEN);
        ANIMALS.put("Goats", () -> EntityTypes.GOAT);
        ANIMALS.put("Rabbits", () -> EntityTypes.RABBIT);
        ANIMALS.put("Mooshrooms", () -> EntityTypes.MOOSHROOM);
        ANIMALS.put("Bees", () -> EntityTypes.BEE);
        ANIMALS.put("Turtles", () -> EntityTypes.TURTLE);
        ANIMALS.put("Foxes", () -> EntityTypes.FOX);
        ANIMALS.put("Frogs", () -> EntityTypes.FROG);
        ANIMALS.put("Axolotls", () -> EntityTypes.AXOLOTL);
        ANIMALS.put("Armadillos", () -> EntityTypes.ARMADILLO);
        ANIMALS.put("Sniffers", () -> EntityTypes.SNIFFER);
        ANIMALS.put("Striders", () -> EntityTypes.STRIDER);
    }
    /** Animals look for a partner up to eight blocks away, for thirty seconds. */
    private static final double PAIR_DISTANCE = 8;
    private static final long LOVE = 30_000_000_000L, REST = 300_000_000_000L, RETRY = 20_000_000_000L;

    public final Option animals = Option.multi("Animals", List.copyOf(ANIMALS.keySet()), List.copyOf(ANIMALS.keySet()));
    final AimedUse use = new AimedUse("auto_breeder", "Feed Delay (ms)", 3);
    public final Module module = Modules.toggle("Auto Breeder", "SMP", "Feeds nearby animals in pairs so they breed", false, use.options(animals));

    private static final class Note {
        final Animal animal;
        long restUntil, loveUntil;
        Note mate;

        Note(Animal animal) { this.animal = animal; }
    }

    /** Neither love nor the breeding cooldown is sent to the client. */
    private final Map<UUID, Note> notes = new HashMap<>();

    public void prepare(Minecraft client) { use.prepare(client, module, this::jobs); }

    /** The server answers a feed that worked with hearts. Until then the animal only waits a little. */
    public void input(Minecraft client) {
        use.input(client, module, job -> note((Animal)job.entity()).restUntil = System.nanoTime() + RETRY);
    }

    /** Hearts from the server: the animal was fed, or its pair just had a baby. */
    public void hearts(Animal animal) {
        long now = System.nanoTime();
        notes.values().removeIf(note -> note.restUntil <= now);
        Note note = note(animal);
        if (note.loveUntil > now) {
            if (note.mate != null) bred(note.mate, now);
            bred(note, now);
            return;
        }
        note.restUntil = now + REST;
        note.mate = single(animal, now);
        note.loveUntil = now + LOVE;
        if (note.mate != null) note.mate.mate = note;
    }

    private static void bred(Note note, long now) {
        note.restUntil = now + REST;
        note.loveUntil = 0;
        note.mate = null;
    }

    private Note note(Animal animal) {
        return notes.compute(animal.getUUID(), (id, old) -> {
            if (old != null && old.animal == animal) return old;
            // The same animal after its chunk was loaded again.
            var note = new Note(animal);
            if (old != null) note.restUntil = old.restUntil;
            return note;
        });
    }

    /** A fed animal nearby that still has no partner. */
    private Note single(Animal animal, long now) {
        for (Note note : notes.values())
            if (note.loveUntil > now && note.mate == null && note.animal.isAlive() && pairs(animal, note.animal)) return note;
        return null;
    }

    private static boolean pairs(Animal a, Animal b) {
        return a != b && a.getType() == b.getType() && a.level() == b.level() && a.distanceToSqr(b) < PAIR_DISTANCE * PAIR_DISTANCE;
    }

    private List<Job> jobs(LocalPlayer player) {
        long now = System.nanoTime();
        notes.values().removeIf(note -> note.restUntil <= now);
        double reach = use.reach(player, true) + 1;
        var ready = player.level().getEntitiesOfClass(Animal.class, player.getBoundingBox().inflate(reach, reach + 1, reach),
                animal -> selected(animal) && animal.isAlive() && !animal.isBaby() && animal.canFallInLove()
                        && !notes.containsKey(animal.getUUID()) && use.inReach(player, animal));
        // Finish a pair before starting the next one.
        var jobs = new ArrayList<Job>();
        for (Animal animal : ready) if (single(animal, now) != null) jobs.add(new Job(animal, null, food(animal)));
        if (!jobs.isEmpty()) return jobs;
        for (Animal animal : ready) {
            var food = food(animal);
            if (enough(player, food) && ready.stream().anyMatch(other -> pairs(animal, other))) jobs.add(new Job(animal, null, food));
        }
        return jobs;
    }

    private boolean selected(Animal animal) {
        for (var entry : ANIMALS.entrySet()) if (entry.getValue().get() == animal.getType()) return animals.selected(entry.getKey());
        return false;
    }

    private static Predicate<ItemStack> food(Animal animal) {
        return stack -> animal.isFood(stack) && !stack.is(Items.GOLDEN_CARROT)
                // Some flowers give a bee an effect instead of making it breed.
                && !(stack.getItem() instanceof BlockItem item && item.getBlock() instanceof FlowerBlock flower && flower.getBeeInteractionEffect() != null);
    }

    /** One animal alone can't breed, so its partner needs food too. */
    private static boolean enough(LocalPlayer player, Predicate<ItemStack> food) {
        if (player.hasInfiniteMaterials()) return true;
        int count = food.test(player.getOffhandItem()) ? player.getOffhandItem().getCount() : 0;
        for (int i = 0; i < 9; i++) {
            var stack = player.getInventory().getItem(i);
            if (food.test(stack)) count += stack.getCount();
        }
        return count >= 2;
    }
}
