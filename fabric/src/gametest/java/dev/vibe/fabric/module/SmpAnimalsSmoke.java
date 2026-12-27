package dev.vibe.fabric.module;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.mixin.LocalPlayerRotationAccess;
import dev.vibe.fabric.screen.ItemCounterSmoke;
import java.util.function.BooleanSupplier;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.phys.AABB;

/** Auto Breeder, Auto Animal Harvester, Small Totems and the Item Counter. */
public final class SmpAnimalsSmoke {
    private static boolean moved, turned;
    private static int popTicks;
    private static float firstProgress, lastProgress;

    private SmpAnimalsSmoke() { }

    public static void verify(ClientGameTestContext context) {
        try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
            session.getConnection().waitForChunksRender();
            var server = session.getServer();
            context.waitFor(c -> c.player != null && c.gui.screen() == null, 120);
            server.runCommand("gamemode survival @a");
            server.runCommand("difficulty peaceful");
            context.runOnClient(c -> VibeFabric.MODULES.correction.set("Silent"));
            ClientTickEvents.END_CLIENT_TICK.register(SmpAnimalsSmoke::watch);
            if (runs("breeder")) {
                breeder(context, server, "cow", "Silent", true, 40);
                breeder(context, server, "sheep", "Basic", false, 70);
            }
            if (runs("harvester")) harvester(context, server, 100);
            if (runs("totems")) totems(context, server);
            if (runs("counter")) ItemCounterSmoke.verify(context, server);
        }
    }

    /** -PsmpAnimalsSmoke runs everything, -PsmpAnimalsSmoke=totems,counter only those parts. */
    private static boolean runs(String part) {
        String parts = System.getProperty("vibe.smpAnimalsSmoke");
        return parts.isEmpty() || java.util.List.of(parts.split(",")).contains(part);
    }

    private static void watch(Minecraft client) {
        if (client.player == null) return;
        moved |= client.player.getYRot() != 0 || client.player.getXRot() != 0;
        var sent = (LocalPlayerRotationAccess)client.player;
        turned |= Math.abs(sent.vibe$lastSentYaw()) > 1 || Math.abs(sent.vibe$lastSentPitch()) > 1;
        var pop = client.player.itemActivation();
        if (!pop.isActive()) return;
        lastProgress = VibeFabric.MODULES.visuals.totems.progress(pop.ticks(), 1);
        if (popTicks++ == 0) firstProgress = VibeFabric.MODULES.visuals.totems.progress(pop.ticks(), 0);
    }

    private static ServerPlayer self(MinecraftServer server) { return server.getPlayerList().getPlayers().getFirst(); }

    /** A glass pen with a stone floor, so sheep can't regrow their wool. The player stands inside. */
    private static void pen(ClientGameTestContext context, TestServerContext server, int x) {
        server.runCommand("kill @e[type=!player]");
        server.runCommand("clear @a");
        server.runCommand("tp @a " + (x + .5) + " -60 40.5 0 0");
        server.waitFor(s -> s.overworld().isLoaded(new BlockPos(x - 3, -61, 37)) && s.overworld().isLoaded(new BlockPos(x + 3, -61, 44)), 200);
        server.runCommand("fill " + (x - 3) + " -61 38 " + (x + 3) + " -57 44 minecraft:glass hollow");
        server.runCommand("fill " + (x - 2) + " -61 39 " + (x + 2) + " -61 43 minecraft:stone");
        context.waitFor(c -> Math.abs(c.player.getX() - x - .5) < .3 && c.player.getYRot() == 0, 200);
        context.runOnClient(c -> moved = turned = false);
    }

    private static int count(TestServerContext server, Item item) {
        return server.computeOnServer(s -> self(s).getInventory().countItem(item));
    }

    private static long animals(TestServerContext server, int x, boolean baby) {
        return server.computeOnServer(s -> s.overworld().getEntitiesOfClass(Animal.class, new AABB(x - 3, -61, 38, x + 4, -57, 45),
                animal -> animal.isBaby() == baby).stream().count());
    }

    private static void steady(ClientGameTestContext context, String name) {
        context.runOnClient(c -> {
            if (moved) throw new AssertionError(name + " moved the camera");
            if (c.player.getInventory().getSelectedSlot() != 0 || HotbarSwitches.selectedSlot(c) != 0)
                throw new AssertionError(name + " kept another slot");
        });
    }

    private static void waitFor(ClientGameTestContext context, int ticks, String failure, BooleanSupplier done) {
        for (int i = 0; i < ticks; i += 5) {
            if (done.getAsBoolean()) return;
            context.waitTicks(5);
        }
        context.takeScreenshot("smp-animals-stuck");
        throw new AssertionError(failure);
    }

    private static void breeder(ClientGameTestContext context, TestServerContext server, String animal, String mode, boolean rotate, int x) {
        var breeder = VibeFabric.MODULES.autoBreeder;
        String name = "Auto Breeder " + animal + " " + mode;
        pen(context, server, x);
        server.runCommand("item replace entity @a weapon.mainhand with minecraft:stick");
        server.runCommand("item replace entity @a hotbar.4 with minecraft:wheat 16");
        server.runCommand("summon minecraft:" + animal + " " + (x + 1.5) + " -60 42.5");
        server.runCommand("summon minecraft:" + animal + " " + (x + .5) + " -60 42.5 {Age:-20000}");
        context.waitFor(c -> c.player.getInventory().getItem(4).is(Items.WHEAT), 100);
        context.runOnClient(c -> {
            breeder.use.switching.mode.setValue(mode);
            breeder.use.rotate.set(rotate ? "On" : "Off");
            breeder.module.enabled().set("On");
        });
        // One adult and a baby must not cost any food.
        context.waitTicks(60);
        if (count(server, Items.WHEAT) != 16) throw new AssertionError(name + " fed an animal without a partner");
        server.runCommand("summon minecraft:" + animal + " " + (x - .5) + " -60 42.5");
        waitFor(context, 600, name + " bred nothing, wheat left " + count(server, Items.WHEAT), () -> animals(server, x, true) == 2);
        context.takeScreenshot("auto-breeder-" + animal);
        // A fourth adult is alone, because the pair is resting.
        server.runCommand("summon minecraft:" + animal + " " + (x + .5) + " -60 42.5");
        context.waitTicks(200);
        if (count(server, Items.WHEAT) != 14) throw new AssertionError(name + " used " + (16 - count(server, Items.WHEAT)) + " wheat for one pair");
        if (animals(server, x, true) != 2) throw new AssertionError(name + " bred again");
        steady(context, name);
        context.runOnClient(c -> {
            if (turned != rotate) throw new AssertionError(name + " sent rotations: " + turned);
            breeder.module.enabled().set("Off");
        });
        VibeFabric.LOGGER.info("{} fed one pair with two wheat, rotated {}", name, rotate);
    }

    private static int honey(TestServerContext server, BlockPos pos) {
        return server.computeOnServer(s -> s.overworld().getBlockState(pos).getValue(BeehiveBlock.HONEY_LEVEL));
    }

    private static void harvester(ClientGameTestContext context, TestServerContext server, int x) {
        var harvester = VibeFabric.MODULES.animalHarvester;
        BlockPos smoked = new BlockPos(x + 2, -58, 41), open = new BlockPos(x - 2, -58, 41);
        pen(context, server, x);
        server.runCommand("setblock " + (x + 2) + " -60 41 minecraft:campfire[lit=true]");
        for (BlockPos hive : new BlockPos[]{smoked, open})
            server.runCommand("setblock " + hive.getX() + " " + hive.getY() + " " + hive.getZ() + " minecraft:beehive[honey_level=5]");
        server.runCommand("summon minecraft:sheep " + (x + .5) + " -60 42.5");
        server.runCommand("item replace entity @a weapon.mainhand with minecraft:stick");
        // Eight uses left are below the reserve.
        server.runCommand("item replace entity @a hotbar.3 with minecraft:shears[damage=230]");
        context.waitFor(c -> c.player.getInventory().getItem(3).is(Items.SHEARS) && c.level.getBlockState(open).getBlock() instanceof BeehiveBlock, 100);
        context.runOnClient(c -> harvester.module.enabled().set("On"));
        context.waitTicks(60);
        if (honey(server, smoked) != 5) throw new AssertionError("Animal Harvester used shears that are about to break");
        server.runCommand("item replace entity @a hotbar.3 with minecraft:shears");
        waitFor(context, 300, "Animal Harvester left the sheep or the smoked hive", () -> honey(server, smoked) == 0
                && server.computeOnServer(s -> s.overworld().getEntitiesOfClass(Sheep.class, new AABB(x - 3, -61, 38, x + 4, -57, 45))
                .stream().allMatch(Sheep::isSheared)));
        context.waitTicks(40);
        context.takeScreenshot("animal-harvester");
        if (honey(server, open) != 5) throw new AssertionError("Animal Harvester opened a hive without smoke");
        int comb = server.computeOnServer(s -> self(s).getInventory().countItem(Items.HONEYCOMB) + s.overworld()
                .getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new AABB(x - 4, -62, 37, x + 5, -56, 46))
                .stream().filter(item -> item.getItem().is(Items.HONEYCOMB)).mapToInt(item -> item.getItem().getCount()).sum());
        if (comb != 3) throw new AssertionError("Animal Harvester got " + comb + " honeycomb");
        steady(context, "Animal Harvester");
        // Bottles and milk, and the hive without smoke once that is allowed.
        server.runCommand("clear @a minecraft:shears");
        server.runCommand("item replace entity @a hotbar.3 with minecraft:glass_bottle 2");
        server.runCommand("item replace entity @a hotbar.5 with minecraft:bucket 2");
        server.runCommand("summon minecraft:cow " + (x + .5) + " -60 42.5");
        context.runOnClient(c -> {
            harvester.harvest.set("Honey Bottles,Milk");
            harvester.smoked.set("Off");
        });
        waitFor(context, 300, "Animal Harvester filled no honey bottle or bucket", () -> count(server, Items.HONEY_BOTTLE) == 1
                && count(server, Items.MILK_BUCKET) == 2);
        if (honey(server, open) != 0) throw new AssertionError("The hive kept its honey");
        context.waitTicks(40);
        steady(context, "Animal Harvester");
        context.runOnClient(c -> harvester.module.enabled().set("Off"));
        VibeFabric.LOGGER.info("Animal Harvester sheared the sheep, collected {} honeycomb, one honey bottle and two milk buckets", comb);
    }

    private static void totems(ClientGameTestContext context, TestServerContext server) {
        var totems = VibeFabric.MODULES.visuals.totems;
        pen(context, server, 130);
        Object[][] runs = {{"vanilla", null, "1", 40}, {"small", "40", "1", 40}, {"tiny-slow", "10", "0.25", 160},
                {"fast", "40", "4", 10}, {"uneven", "60", "1.5", 27}};
        for (Object[] run : runs) {
            server.runCommand("effect clear @a");
            server.runCommand("item replace entity @a weapon.offhand with minecraft:totem_of_undying");
            context.waitFor(c -> c.player.getOffhandItem().is(Items.TOTEM_OF_UNDYING) && !c.player.itemActivation().isActive(), 200);
            int length = (int)run[3];
            context.runOnClient(c -> {
                totems.module.enabled().set(run[1] == null ? "Off" : "On");
                if (run[1] != null) totems.size.set((String)run[1]);
                totems.speed.set((String)run[2]);
                popTicks = 0;
            });
            context.waitTicks(25);
            server.runCommand("damage @p 1000 minecraft:generic");
            context.waitFor(c -> c.player.itemActivation().isActive(), 40);
            context.waitTicks(length * 3 / 8);
            if (length >= 27) context.takeScreenshot("small-totems-" + run[0]);
            context.waitFor(c -> !c.player.itemActivation().isActive(), 200);
            context.runOnClient(c -> {
                VibeFabric.LOGGER.info("Totem {} was visible for {} ticks, progress {} to {}", run[0], popTicks, firstProgress, lastProgress);
                if (Math.abs(popTicks - length) > 1 || firstProgress > 4f / length || lastProgress < .97f)
                    throw new AssertionError("Totem " + run[0] + " took " + popTicks + " ticks, progress " + firstProgress + " to " + lastProgress);
            });
        }
        context.runOnClient(c -> totems.module.enabled().set("Off"));
    }
}
