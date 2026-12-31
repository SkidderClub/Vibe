package dev.vibe.fabric.module;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.companion.CompanionFollower;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.phys.Vec3;

/** Companions on difficult ground, two at once, on a pet, in a fight, and pets that take a hit. */
final class CompanionSmoke {
    private CompanionSmoke() { }

    static void verify(ClientGameTestContext context, TestServerContext server) {
        var girlfriend = VibeFabric.MODULES.girlfriend;
        var pets = VibeFabric.MODULES.pets;
        context.runOnClient(c -> {
            girlfriend.look.setValue(Set.of("Cedric", "Vibe"));
            pets.pet.setValue(Set.copyOf(pets.pet.getOptions()));
            pets.module.enabled().set("On");
            c.options.autoJump().set(true);
        });
        server.runCommand("gamemode survival @p");
        server.runCommand("effect give @p minecraft:resistance infinite 4 true");
        ground(context, server);
        around(context, server);
        context.runOnClient(c -> { pets.module.enabled().set("Off"); c.options.autoJump().set(false); });
        server.runCommand("tp @p 0.5 -60 0.5 0 0");
        context.waitTicks(60);
        look(context, girlfriend.get("Cedric").follower, 1.2);
        context.takeScreenshot("girlfriend-two");
        ride(context);
        fight(context, server);
        petHit(context, server);
        context.runOnClient(c -> { girlfriend.look.setValue(Set.of("Cedric")); girlfriend.mount.setValue("Never"); girlfriend.chinaHat.setValue(false); });
        server.runCommand("gamemode creative @p");
        server.runCommand("tp @p 0.5 -60 0.5 0 0");
        context.waitTicks(20);
    }

    private static List<CompanionFollower> everyone() {
        var all = new java.util.ArrayList<>(VibeFabric.MODULES.girlfriend.followers());
        VibeFabric.MODULES.pets.active().values().forEach(pet -> all.add(pet.follower));
        return all;
    }

    /** Runs over each kind of floor. Nobody may be brought back or be left behind. */
    private static void ground(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("tp @p 200.5 -60 -6.5 0 0");
        context.waitTicks(40);
        String[] floors = {"ice", "packed_ice", "blue_ice", "soul_sand", "honey_block", "mud", "dirt_path", "snow[layers=6]", "smooth_stone_slab", "chest", "red_bed"};
        for (String floor : floors) {
            server.runCommand("fill 196 -61 0 205 -61 34 minecraft:stone");
            boolean low = floor.startsWith("snow") || floor.contains("slab") || floor.equals("red_bed") || floor.equals("chest");
            server.runCommand("fill 196 -60 0 205 -60 34 minecraft:air");
            server.runCommand((low ? "fill 196 -60 2 205 -60 26 minecraft:" : "fill 196 -61 2 205 -61 26 minecraft:") + floor);
            server.runCommand("tp @p 200.5 -60 -4.5 0 10");
            context.waitFor(c -> c.player.getZ() < 0, 400);
            context.waitFor(c -> everyone().stream().allMatch(f -> f.active && f.position().distanceTo(c.player.position()) < 5), 400);
            context.waitTicks(20);
            int[] before = context.computeOnClient(c -> { c.player.setYRot(0); return everyone().stream().mapToInt(f -> f.teleports).toArray(); });
            context.getInput().holdKey(InputConstants.KEY_W);
            context.getInput().holdKey(InputConstants.KEY_LCONTROL);
            double farthest = 0;
            for (int i = 0; i < 100; i++) {
                context.waitTick();
                farthest = Math.max(farthest, context.computeOnClient(c -> everyone().stream().mapToDouble(f -> f.position().distanceTo(c.player.position())).max().orElse(99)));
                if (i == 40) { if (floor.equals("blue_ice") || floor.equals("soul_sand")) {
                    context.runOnClient(c -> c.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT));
                    context.waitTicks(3);
                    context.takeScreenshot("companions-" + floor);
                    context.runOnClient(c -> c.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
                } }
                if (context.computeOnClient(c -> c.player.getZ() > 23)) break;
            }
            context.getInput().releaseKey(InputConstants.KEY_LCONTROL);
            context.getInput().releaseKey(InputConstants.KEY_W);
            context.waitTicks(40);
            double worst = farthest;
            String where = context.computeOnClient(c -> everyone().stream().map(f -> String.format(java.util.Locale.ROOT, "%.1f", f.position().distanceTo(c.player.position()))).toList() + " player " + c.player.position());
            VibeFabric.LOGGER.info("Companions on {}: farthest {}, at rest {}", floor, worst, where);
            context.runOnClient(c -> {
                int[] after = everyone().stream().mapToInt(f -> f.teleports).toArray();
                for (int i = 0; i < after.length; i++) if (after[i] != before[i]) throw new AssertionError("Companion " + i + " was teleported on " + floor);
                for (var f : everyone()) if (!f.active || f.position().distanceTo(c.player.position()) > 5) throw new AssertionError("Left behind on " + floor + ": " + where);
                if (worst > 11) throw new AssertionError("Fell back " + worst + " blocks on " + floor);
            });
            // They part and then rest instead of trembling on the spot.
            for (int round = 0; ; round++) {
                var still = context.computeOnClient(c -> everyone().stream().map(CompanionFollower::position).toList());
                context.waitTicks(20);
                String restless = context.computeOnClient(c -> {
                    var now = everyone();
                    var moved = new StringBuilder();
                    for (int i = 0; i < now.size(); i++) if (now.get(i).position().distanceTo(still.get(i)) > .15) moved.append(' ').append(i).append(": ").append(still.get(i)).append(" -> ").append(now.get(i).position());
                    return moved.toString();
                });
                if (restless.isEmpty()) break;
                VibeFabric.LOGGER.info("Companions still moving on {}:{}", floor, restless);
                if (round == 3) throw new AssertionError("Companions do not rest on " + floor + ":" + restless);
            }
        }
    }

    /** Behind a wall there is a way around it, and out of a closed room there is none. */
    private static void around(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("fill 194 -61 0 207 -61 34 minecraft:stone");
        server.runCommand("fill 194 -60 0 207 -60 34 minecraft:air");
        server.runCommand("tp @p 200.5 -60 5.5 0 0");
        context.waitFor(c -> Math.abs(c.player.getZ() - 5.5) < .3, 400);
        context.waitFor(c -> everyone().stream().allMatch(f -> f.active && f.position().distanceTo(c.player.position()) < 5), 400);
        context.waitTicks(20);
        server.runCommand("fill 197 -60 10 204 -58 10 minecraft:stone");
        int[] before = context.computeOnClient(c -> everyone().stream().mapToInt(f -> f.teleports).toArray());
        server.runCommand("tp @p 200.5 -60 13.5 0 0");
        context.waitFor(c -> c.player.getZ() > 12, 400);
        context.waitTicks(120);
        context.runOnClient(c -> {
            var all = everyone();
            for (int i = 0; i < all.size(); i++) {
                if (all.get(i).position().distanceTo(c.player.position()) > 5) throw new AssertionError("Companion " + i + " did not walk around the wall: " + all.get(i).position());
                if (all.get(i).teleports != before[i]) throw new AssertionError("Companion " + i + " was teleported instead of walking around the wall");
            }
        });
        server.runCommand("fill 197 -60 16 204 -56 24 minecraft:glass hollow");
        context.waitTicks(5);
        server.runCommand("tp @p 200.5 -59 20.5 0 0");
        context.waitFor(c -> c.player.getZ() > 19, 400);
        context.waitTicks(140);
        context.runOnClient(c -> { for (var f : everyone()) if (f.position().distanceTo(c.player.position()) > 5) throw new AssertionError("Nobody was brought into the closed room: " + f.position()); });
        VibeFabric.LOGGER.info("Companions walk around a wall and are brought into a closed room");
    }

    private static void ride(ClientGameTestContext context) {
        var girlfriend = VibeFabric.MODULES.girlfriend;
        for (String pet : List.of(PocketPetsModule.CARL, PocketPetsModule.ANTON)) {
            context.runOnClient(c -> {
                girlfriend.look.setValue(Set.of("Cedric"));
                girlfriend.mount.setValue(pet);
                girlfriend.chinaHat.setValue(true);
            });
            context.waitTicks(30);
            context.runOnClient(c -> { if (!girlfriend.rides(pet)) throw new AssertionError("Cedric does not ride " + pet); });
            var cedric = context.computeOnClient(c -> girlfriend.get("Cedric").follower);
            look(context, cedric, .9);
            context.takeScreenshot("girlfriend-ride-" + pet.substring(0, 4).toLowerCase(java.util.Locale.ROOT));
        }
        context.runOnClient(c -> girlfriend.mount.setValue("Never"));
        context.waitTicks(30);
        var cedric = context.computeOnClient(c -> girlfriend.get("Cedric").follower);
        look(context, cedric, 1.5);
        context.takeScreenshot("girlfriend-china-hat");
    }

    private static void fight(ClientGameTestContext context, TestServerContext server) {
        var girlfriend = VibeFabric.MODULES.girlfriend;
        server.runCommand("tp @p 0.5 -60 0.5 0 0");
        var dummy = server.computeOnServer(s -> {
            var profile = new GameProfile(UUID.randomUUID(), "Opponent");
            var player = new ServerPlayer(s, s.overworld(), profile, ClientInformation.createDefault());
            new ServerGamePacketListenerImpl(s, new Connection(PacketFlow.SERVERBOUND), player, CommonListenerCookie.createInitial(profile, false));
            player.setPos(.5, -60, 6.5);
            s.getPlayerList().broadcastAll(ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(List.of(player)));
            s.overworld().addNewPlayer(player);
            return player;
        });
        context.waitFor(c -> c.level.getEntity(dummy.getId()) != null, 120);
        float health = server.computeOnServer(s -> dummy.getHealth());
        context.runOnClient(c -> {
            c.player.lookAt(EntityAnchorArgument.Anchor.EYES, new Vec3(.5, -59, 6.5));
            girlfriend.onAttack(c, c.level.getEntity(dummy.getId()));
        });
        boolean reached = false;
        for (int i = 0; i < 70; i++) {
            context.waitTick();
            reached |= context.computeOnClient(c -> girlfriend.get("Cedric").follower.position().distanceTo(c.level.getEntity(dummy.getId()).position()) < 1.8);
            if (i % 6 == 0 && i > 29) context.takeScreenshot("girlfriend-fight-" + i);
        }
        if (!reached) throw new AssertionError("Cedric did not run to the opponent");
        if (server.computeOnServer(s -> dummy.getHealth()) != health) throw new AssertionError("Cedric really hurt somebody");
        context.waitTicks(120);
        context.runOnClient(c -> { if (girlfriend.get("Cedric").follower.position().distanceTo(c.player.position()) > 5) throw new AssertionError("Cedric did not come back"); });
        server.runOnServer(s -> dummy.discard());
        context.waitTicks(5);
    }

    private static void petHit(ClientGameTestContext context, TestServerContext server) {
        var pets = VibeFabric.MODULES.pets;
        var girlfriend = VibeFabric.MODULES.girlfriend;
        context.runOnClient(c -> { girlfriend.look.setValue(Set.of()); pets.module.enabled().set("On"); });
        for (String name : pets.pet.getOptions()) {
            context.runOnClient(c -> pets.pet.setValue(Set.of(name)));
            context.waitTicks(40);
            var follower = context.computeOnClient(c -> pets.active().get(name).follower);
            look(context, follower, .15);
            double before = context.computeOnClient(c -> follower.position().distanceTo(c.player.position()));
            context.runOnClient(c -> { if (!girlfriend.hit(c)) throw new AssertionError(name + " can't be hit from " + before + " blocks"); });
            context.waitTicks(3);
            context.takeScreenshot("pet-hit-" + name.substring(0, 4).toLowerCase(java.util.Locale.ROOT));
            context.waitTicks(3);
            double after = context.computeOnClient(c -> follower.position().distanceTo(c.player.position()));
            if (after < before + .4) throw new AssertionError(name + " was not knocked back: " + before + " to " + after);
        }
        context.runOnClient(c -> { pets.pet.resetToDefault(); pets.module.enabled().set("Off"); });
    }

    private static void look(ClientGameTestContext context, CompanionFollower follower, double up) {
        context.runOnClient(c -> c.player.lookAt(EntityAnchorArgument.Anchor.EYES, follower.position().add(0, up, 0)));
        context.waitTicks(12);
        context.runOnClient(c -> c.player.lookAt(EntityAnchorArgument.Anchor.EYES, follower.position().add(0, up, 0)));
        context.waitTicks(2);
    }
}
