package dev.vibe.fabric.easter;

import it.unimi.dsi.fastutil.ints.IntList;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Fireworks;

/** Client-owned firework rockets for New Year and Chinese New Year celebrations. */
public final class FabricFireworks {
    private static final int[] PALETTE = { 0xFF4848, 0xFFD15A, 0x65D8FF, 0xA87BFF, 0x6FFFA6, 0xFF88CE };
    private static final FireworkExplosion.Shape[] SHAPES = FireworkExplosion.Shape.values();

    private final List<Flight> flights = new ArrayList<>();
    private final Random random = new Random();
    private int nextId = -1_900_000_000;

    public void spawn(ClientLevel level, double x, double y, double z) {
        if (level == null || flights.size() >= 12) return;
        FireworkRocketEntity rocket = create(level, x, y, z, random);
        while (level.getEntity(nextId) != null) nextId--;
        rocket.setId(nextId--);
        level.addEntity(rocket);
        int lifetime = 20 + random.nextInt(14);
        flights.add(new Flight(rocket, level, lifetime));
    }

    public static FireworkRocketEntity create(ClientLevel level, double x, double y, double z, Random random) {
        ItemStack stack = new ItemStack(Items.FIREWORK_ROCKET);
        int count = 1 + random.nextInt(2);
        List<FireworkExplosion> explosions = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            FireworkExplosion.Shape shape = SHAPES[random.nextInt(SHAPES.length)];
            IntList colors = IntList.of(PALETTE[random.nextInt(PALETTE.length)], PALETTE[random.nextInt(PALETTE.length)]);
            IntList fades = IntList.of(0xFFF2CB);
            explosions.add(new FireworkExplosion(shape, colors, fades, true, random.nextBoolean()));
        }
        stack.set(DataComponents.FIREWORKS, new Fireworks(1, explosions));
        return new FireworkRocketEntity(level, x, y, z, stack);
    }

    public void tick(ClientLevel current) {
        for (Iterator<Flight> it = flights.iterator(); it.hasNext();) {
            Flight flight = it.next();
            if (flight.level != current || flight.rocket.isRemoved()) {
                remove(flight);
                it.remove();
            } else if (++flight.age > flight.lifetime) {
                flight.rocket.handleEntityEvent((byte) 17);
                remove(flight);
                it.remove();
            }
        }
    }

    public void clear() {
        for (Flight flight : flights) remove(flight);
        flights.clear();
    }

    public int count() { return flights.size(); }

    private static void remove(Flight flight) {
        if (flight.level != null && !flight.rocket.isRemoved()) {
            flight.level.removeEntity(flight.rocket.getId(), Entity.RemovalReason.DISCARDED);
        }
    }

    private static final class Flight {
        final FireworkRocketEntity rocket;
        final ClientLevel level;
        final int lifetime;
        int age;

        Flight(FireworkRocketEntity rocket, ClientLevel level, int lifetime) {
            this.rocket = rocket;
            this.level = level;
            this.lifetime = lifetime;
        }
    }
}
