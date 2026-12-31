package dev.vibe.fabric.module;

import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.screen.ClickGui;
import java.util.List;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

/** Runs courses between gold pressure plates on different supporting blocks. */
public final class JumpLeagueSmoke {
    private JumpLeagueSmoke() { }

    /** Each entry is a block and its place, seen from the start at 0 0 0. The last entry is the finish position. */
    private static final String[][] COURSES = {
            {"stairs and gaps", "stone 0 1 3", "stone 1 2 6", "stone 1 2 10", "oak_slab 0 3 13", "0 3 16"},
            {"thin blocks", "oak_fence 0 -1 3", "iron_bars 1 0 6", "end_rod 0 0 9", "chest 1 0 12", "0 1 15"},
            {"four blocks", "stone 0 0 -1", "stone 0 0 5", "stone 0 0 6", "0 0 11"},
            {"around a wall", "stone 0 0 3", "stone 0 0 4", "stone 0 1 5", "stone 0 2 5", "stone 0 3 5", "stone 0 4 5", "0 0 6"},
            {"ice and slime", "packed_ice 0 0 2", "packed_ice 0 0 3", "packed_ice 0 0 4", "slime_block 0 -4 8", "stone 0 -4 11", "0 -3 14"},
            {"low ceiling", "stone 0 0 3", "stone 0 3 2", "stone 0 3 3", "stone 0 3 4", "stone 0 3 5", "0 0 6"},
            {"ladder", "stone 0 1 4", "stone 0 2 4", "stone 0 3 4", "stone 0 4 4", "stone 0 5 4",
                    "ladder[facing=north] 0 1 3", "ladder[facing=north] 0 2 3", "ladder[facing=north] 0 3 3", "ladder[facing=north] 0 4 3",
                    "ladder[facing=north] 0 5 3", "0 6 7"},
            {"ender chest", "stone 0 0 3", "stone 3 0 5", "ender_chest 4 1 5", "stone 0 0 8", "0 0 11"},
            {"soul sand and honey", "soul_sand 0 0 1", "soul_sand 0 0 2", "honey_block 0 0 4", "honey_block 0 0 5", "0 0 7"},
            {"slime far below", "stone 0 0 1", "slime_block 0 -9 6", "slime_block 0 -9 7", "0 -3 12"},
            honey(),
            {"rim around a cake", "stone 0 0 1", "stone 0 1 4", "cake 0 2 4", "0 1 8"},
            {"up through water", "stone 0 0 1", "stone 0 0 3", "glass 0 3 2", "glass 0 4 2",
                    "glass -1 1 3", "glass -1 2 3", "glass -1 3 3", "glass -1 4 3", "glass 1 1 3", "glass 1 2 3", "glass 1 3 3", "glass 1 4 3",
                    "stone 0 1 4", "stone 0 2 4", "stone 0 3 4", "stone 0 4 4", "water 0 1 3", "water 0 2 3", "water 0 3 3", "water 0 4 3", "0 4 7"},
    };

    /** A wall of honey to slide along, down to a block too far for a jump. */
    private static String[] honey() {
        var parts = new java.util.ArrayList<>(java.util.List.of("along honey", "stone 0 0 1"));
        for (int y = -6; y <= 2; y++) for (int z = 4; z <= 10; z++) parts.add("honey_block 1 " + y + " " + z);
        parts.add("0 -5 12");
        return parts.toArray(String[]::new);
    }

    private static final String[] MODES = {"Silent", "Camera", "Freecam"};

    public static void verify(ClientGameTestContext context) {
        var league = VibeFabric.MODULES.movement.jumpLeague;
        StringBuilder failed = new StringBuilder();
        try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
            var server = session.getServer();
            context.waitFor(c -> c.player != null && c.gui.screen() == null && c.player.onGround(), 300);
            server.runCommand("gamemode adventure @p");
            // Damage makes the server send a velocity of its own.
            server.runCommand("gamerule minecraft:fall_damage false");
            verifyNoFov(context, server::runCommand);
            selectedBlocks(context, server::runCommand, failed);
            server.runCommand("setblock 0 51 0 minecraft:light_weighted_pressure_plate");
            server.runCommand("tp @p -0.19 51 0.5");
            context.waitFor(c -> c.player.onGround() && Math.abs(c.player.getX() + .19) < .001, 60);
            context.waitTicks(4);
            context.runOnClient(c -> league.module.enabled().set("On"));
            context.waitFor(c -> !league.running() && c.player.getX() > .07 && c.player.getX() < .93
                    && c.level.getBlockState(new BlockPos(0, 51, 0)).getValue(BlockStateProperties.POWER) > 0, 200);
            context.runOnClient(c -> league.module.enabled().set("Off"));
            context.waitTicks(2);
            for (int mode = 0; mode < MODES.length; mode++) for (int i = 0; i < COURSES.length; i++) {
                String[] course = COURSES[i];
                String how = MODES[mode];
                context.runOnClient(c -> {
                    league.module.enabled().set("Off");
                    league.rotateCamera.set(how.equals("Camera") ? "On" : "Off");
                    league.rotationSpeed.set(how.equals("Freecam") ? "45" : "90");
                    league.enderChests.set("On");
                    c.player.getInventory().clearContent();
                });
                server.runCommand("clear @p");
                server.runCommand("item replace entity @p enderchest.0 with minecraft:diamond 3");
                server.runCommand("item replace entity @p enderchest.20 with minecraft:stick 5");
                server.runCommand("fill -8 40 -8 8 66 30 minecraft:air");
                server.runCommand("setblock 0 50 0 minecraft:smooth_stone");
                server.runCommand("setblock 0 51 0 minecraft:light_weighted_pressure_plate");
                int[] end = null;
                for (int b = 1; b < course.length; b++) {
                    String[] part = course[b].split(" ");
                    boolean last = b == course.length - 1;
                    int o = last ? 0 : 1;
                    int x = Integer.parseInt(part[o]), y = 50 + Integer.parseInt(part[o + 1]), z = Integer.parseInt(part[o + 2]);
                    server.runCommand("setblock " + x + " " + y + " " + z + " minecraft:" + (last ? "polished_andesite" : part[0]));
                    if (last) {
                        server.runCommand("setblock " + x + " " + (y + 1) + " " + z + " minecraft:light_weighted_pressure_plate");
                        end = new int[]{x, y, z};
                    }
                }
                server.runCommand("tp @p 0.5 51 0.5 40 0");
                context.waitFor(c -> c.player.getY() == 51 && c.player.onGround(), 60);
                // Water needs a moment until it flows.
                context.waitTicks(course[0].contains("water") ? 100 : 10);
                if (how.equals("Freecam")) context.runOnClient(c -> VibeFabric.MODULES.visuals.freecam.enabled().set("On"));
                context.runOnClient(c -> league.module.enabled().set("On"));
                boolean began = false, stopped = false, there = false;
                double lowest = 60;
                int[] goal = end;
                // Ticks can pass faster than real time here, so the search gets its own limit in seconds.
                long searchEnd = System.nanoTime() + 20_000_000_000L;
                for (int tick = 0; tick < 400 && !stopped && System.nanoTime() < (began ? Long.MAX_VALUE : searchEnd); tick += began ? 1 : 0) {
                    context.waitTicks(1);
                    boolean running = context.computeOnClient(c -> league.running());
                    lowest = Math.min(lowest, context.computeOnClient(c -> c.player.getY()));
                    there |= context.computeOnClient(c -> c.player.onGround() && Math.abs(c.player.getX() - goal[0] - .5) <= .42
                            && Math.abs(c.player.getZ() - goal[2] - .5) <= .42 && c.player.getY() == goal[1] + 1);
                    began |= running;
                    stopped = began && !running;
                    if (i == 0 && mode == 0 && tick == 45) context.takeScreenshot("jump-league");
                }
                var at = context.computeOnClient(c -> c.player.position());
                context.runOnClient(c -> VibeFabric.MODULES.visuals.freecam.enabled().set("Off"));
                boolean looted = !course[0].equals("ender chest") || context.computeOnClient(c -> c.player.getInventory().countItem(net.minecraft.world.item.Items.DIAMOND) == 3
                        && c.player.getInventory().countItem(net.minecraft.world.item.Items.STICK) == 5 && c.gui.screen() == null);
                var plate = new BlockPos(goal[0], goal[1] + 1, goal[2]);
                context.waitTicks(2);
                boolean pressed = server.computeOnServer(s -> s.overworld().getBlockState(plate).getValue(BlockStateProperties.POWER) > 0);
                there &= looted && pressed;
                System.out.println("Jump League " + course[0] + " " + how + " reached=" + there + " pressed=" + pressed + " at " + at);
                if (!there) failed.append(course[0]).append(" (").append(how).append(") ended at ").append(at).append("; ");
            }
            context.runOnClient(c -> league.module.enabled().set("Off"));
            build(server::runCommand);
            onward(context, server::runCommand, failed);
            held(context, server::runCommand, failed);
            round(context, server::runCommand, failed);
        }
        if (!failed.isEmpty()) throw new AssertionError("Jump League did not finish: " + failed);
    }

    private static void verifyNoFov(ClientGameTestContext context, Consumer<String> server) {
        var noFov = VibeFabric.MODULES.noFov;
        server.accept("effect give @p minecraft:speed 10 5 true");
        try {
            context.waitFor(c -> c.gameRenderer.mainCamera().getFov() > c.options.fov().get() + 1, 100);
            context.runOnClient(c -> noFov.enabled().set("On"));
            context.waitFor(c -> Math.abs(c.gameRenderer.mainCamera().getFov() - c.options.fov().get()) < .01, 100);
        } finally {
            context.runOnClient(c -> noFov.enabled().set("Off"));
            server.accept("effect clear @p minecraft:speed");
        }
    }

    private static void clickButton(Screen screen, String name) {
        var button = screen.children().stream().filter(AbstractButton.class::isInstance).map(AbstractButton.class::cast)
                .filter(b -> name.equals(b.getMessage().getString())).findFirst().orElseThrow();
        click(screen, button.getX() + 5, button.getY() + 5);
    }

    private static void click(Screen screen, int x, int y) {
        var event = new MouseButtonEvent(x, y, new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0));
        if (!screen.mouseClicked(event, false)) throw new AssertionError("Block picker missed click at " + x + ", " + y);
        screen.mouseReleased(event);
    }

    private static void pickCheckpoints(ClientGameTestContext context) {
        var league = VibeFabric.MODULES.movement.jumpLeague;
        context.runOnClient(c -> {
            var menu = new ClickGui(null);
            c.gui.setScreen(menu);
            menu.openModule(league.module);
        });
        context.waitTicks(12);
        context.takeScreenshot("jump-league-blocks");
        context.runOnClient(c -> {
            var screen = c.gui.screen();
            var search = screen.children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).findFirst().orElseThrow();
            clickButton(screen, "Clear");
            var blocks = List.of("minecraft:gold_block", "minecraft:emerald_block");
            for (String id : blocks) {
                search.setValue(id);
                click(screen, search.getX(), search.getY() + 46);
            }
            clickButton(screen, "Selected");
            clickButton(screen, "Apply");
            if (!league.checkpointBlockIds().equals(blocks)) throw new AssertionError("Block picker saved " + league.checkpointBlockIds());
            c.gui.setScreen(null);
        });
    }

    private static void selectedBlocks(ClientGameTestContext context, Consumer<String> server, StringBuilder failed) {
        var league = VibeFabric.MODULES.movement.jumpLeague;
        var bind = new SettingKeys.Target(league.parkourKey, null);
        var key = InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_K);
        var previousKey = SettingKeys.key(league.parkourKey, null);
        context.runOnClient(c -> {
            league.module.enabled().set("Off");
            SettingKeys.set(bind, key);
        });
        pickCheckpoints(context);
        server.accept("fill -8 40 -8 8 66 30 minecraft:air");
        server.accept("setblock 0 50 0 minecraft:smooth_stone");
        server.accept("setblock 0 50 3 minecraft:gold_block");
        server.accept("setblock 0 50 7 minecraft:emerald_block");
        server.accept("setblock -4 50 0 minecraft:stone");
        try {
            for (String mode : new String[]{"automatic", "aimed key", "miss"}) {
                boolean aimed = mode.equals("aimed key");
                server.accept("tp @p 0.5 51 0.5 " + (aimed ? "90 23" : "0 -45"));
                context.waitFor(c -> c.player.onGround() && c.player.position().distanceToSqr(new Vec3(.5, 51, .5)) < .01, 60);
                context.waitTicks(10);
                Vec3 target = aimed ? new Vec3(-3.5, 51, .5) : new Vec3(.5, 51, 7.5);
                if (mode.equals("automatic")) context.runOnClient(c -> league.module.enabled().set("On"));
                else context.getInput().pressKey(InputConstants.KEY_K);
                if (mode.equals("miss")) {
                    context.waitTicks(60);
                    if (context.computeOnClient(c -> league.running() || c.player.position().distanceToSqr(new Vec3(.5, 51, .5)) > .01))
                        failed.append("aiming at the sky started a route; ");
                    continue;
                }
                long end = System.nanoTime() + 25_000_000_000L;
                boolean there = false;
                while (!there && System.nanoTime() < end) {
                    context.waitTicks(1);
                    there = context.computeOnClient(c -> c.player.onGround() && !league.running() && c.player.position().distanceToSqr(target) < .6);
                }
                var at = context.computeOnClient(c -> c.player.position());
                System.out.println("Jump League selected blocks " + mode + " reached=" + there + " at " + at);
                if (!there) failed.append("selected blocks ").append(mode).append(" ended at ").append(at).append("; ");
                context.runOnClient(c -> league.module.enabled().set("Off"));
                context.waitTicks(3);
            }
            server.accept("fill -1 50 0 1 50 75 minecraft:smooth_stone");
            server.accept("setblock 0 51 74 minecraft:stone");
            server.accept("tp @p 0.5 51 0.5 0 0.5");
            context.waitFor(c -> c.player.onGround() && c.level.hasChunkAt(new BlockPos(0, 51, 74)), 100);
            context.waitTicks(10);
            context.getInput().pressKey(InputConstants.KEY_K);
            long end = System.nanoTime() + 55_000_000_000L;
            boolean reached = false;
            while (!reached && System.nanoTime() < end) {
                context.waitTicks(1);
                reached = context.computeOnClient(c -> !league.running() && c.player.onGround() && c.player.getY() == 52
                        && Math.abs(c.player.getZ() - 74.5) <= .7);
            }
            var at = context.computeOnClient(c -> c.player.position());
            System.out.println("Jump League aimed 74 blocks away reached=" + reached + " at " + at);
            if (!reached) failed.append("74-block aimed jump ended at ").append(at).append("; ");
            server.accept("fill -1 50 0 1 51 75 minecraft:air");
            server.accept("setblock 0 50 0 minecraft:smooth_stone");
        } finally {
            context.runOnClient(c -> {
                league.module.enabled().set("Off");
                league.checkpointBlocks.reset();
                SettingKeys.set(bind, previousKey);
            });
        }
    }

    /** Four checkpoints in a row. The last part has a gap no player can jump. */
    private static void build(java.util.function.Consumer<String> server) {
        server.accept("fill -8 40 -8 8 66 40 minecraft:air");
        for (String block : new String[]{"smooth_stone 0 50 0", "stone 0 50 4", "polished_andesite 0 50 8", "stone 1 50 11", "smooth_stone 0 51 15",
                "stone 0 51 19", "stone 0 51 26", "polished_andesite 0 51 30"}) server.accept("setblock " + block.substring(block.indexOf(' ') + 1) + " minecraft:" + block.substring(0, block.indexOf(' ')));
        for (String plate : new String[]{"0 51 0", "0 51 8", "0 52 15", "0 52 30"}) server.accept("setblock " + plate + " minecraft:light_weighted_pressure_plate");
    }

    /** Switched on between two checkpoints, or put back there by a fall it knows nothing about, it goes on and never back. */
    private static void onward(ClientGameTestContext context, java.util.function.Consumer<String> server, StringBuilder failed) {
        var league = VibeFabric.MODULES.movement.jumpLeague;
        context.runOnClient(c -> { league.enderChests.set("Off"); league.rotateCamera.set("Off"); league.rotationSpeed.set("90"); });
        for (boolean again : new boolean[]{true, false}) {
            if (again) context.runOnClient(c -> league.module.enabled().set("Off"));
            server.accept("tp @p 1.5 51 11.5 180 0");
            context.waitFor(c -> Math.abs(c.player.getZ() - 11.5) < .01 && c.player.onGround(), 60);
            context.waitTicks(3);
            context.runOnClient(c -> league.module.enabled().set("On"));
            double lowest = 20, z = 0;
            for (long end = System.nanoTime() + 20_000_000_000L; z < 14.8 && System.nanoTime() < end; ) {
                context.waitTicks(1);
                z = context.computeOnClient(c -> c.player.getZ());
                lowest = Math.min(lowest, z);
            }
            System.out.println("Jump League from the middle got to " + z + ", lowest " + lowest);
            if (z < 14.8 || lowest < 10.6) failed.append("from the middle it went to ").append(lowest).append(" and ended at ").append(z).append("; ");
        }
        context.runOnClient(c -> league.module.enabled().set("Off"));
    }

    /** Before a round the server puts everyone back all the time. The module keeps trying and is off as soon as that ends. */
    private static void held(ClientGameTestContext context, java.util.function.Consumer<String> server, StringBuilder failed) {
        var league = VibeFabric.MODULES.movement.jumpLeague;
        server.accept("tp @p 1.5 51 11.5 0 0");
        context.waitFor(c -> Math.abs(c.player.getZ() - 11.5) < .01 && c.player.onGround(), 60);
        context.waitTicks(3);
        context.runOnClient(c -> league.module.enabled().set("On"));
        int tries = 0;
        for (int i = 0; i < 160; i++) {
            context.waitTicks(1);
            if (context.computeOnClient(c -> c.player.position().distanceTo(new net.minecraft.world.phys.Vec3(1.5, 51, 11.5))) > .4) {
                server.accept("tp @p 1.5 51 11.5");
                context.waitFor(c -> Math.abs(c.player.getZ() - 11.5) < .01, 20);
                tries++;
            }
        }
        int ticks = 0;
        for (; ticks < 60 && context.computeOnClient(c -> c.player.getZ()) < 14.8; ticks++) context.waitTicks(1);
        System.out.println("Jump League was held " + tries + " times and took " + ticks + " ticks afterwards");
        if (tries < 6 || ticks == 60) failed.append("held at the start it tried ").append(tries).append(" times and then took ").append(ticks).append(" ticks; ");
        context.runOnClient(c -> league.module.enabled().set("Off"));
    }

    /** At the gap no one can jump the module has to wait. */
    private static void round(ClientGameTestContext context, java.util.function.Consumer<String> server, StringBuilder failed) {
        var league = VibeFabric.MODULES.movement.jumpLeague;
        server.accept("tp @p 0.5 51 0.5 0 0");
        context.waitFor(c -> c.player.getY() == 51 && c.player.onGround(), 60);
        context.waitTicks(10);
        context.runOnClient(c -> { league.enderChests.set("Off"); league.rotateCamera.set("Off"); league.rotationSpeed.set("90"); league.module.enabled().set("On"); });
        long end = System.nanoTime() + 60_000_000_000L;
        int idle = 0, moving = 0;
        while (!context.computeOnClient(c -> league.waiting()) && System.nanoTime() < end) {
            context.waitTicks(1);
            double z = context.computeOnClient(c -> c.player.getZ()), speed = context.computeOnClient(c -> c.player.getDeltaMovement().horizontalDistance());
            if (z > 1 && z < 18) { moving++; if (speed < .01) idle++; }
        }
        double z = context.computeOnClient(c -> c.player.getZ());
        System.out.println("Jump League round waits at " + z + ", stood still " + idle + " of " + moving + " ticks before");
        if (!context.computeOnClient(c -> league.waiting()) || z < 18.6 || z > 20.4) failed.append("round did not wait before the gap but at ").append(z).append("; ");
        // While the solver waits, point it to a new unmarked stepping stone and let it resume the course.
        context.waitTicks(40);
        if (!context.computeOnClient(c -> league.waiting())) failed.append("round took the controls back; ");
        server.accept("setblock 0 51 23 minecraft:stone");
        var bind = new SettingKeys.Target(league.parkourKey, null);
        var previousKey = SettingKeys.key(league.parkourKey, null);
        context.runOnClient(c -> {
            SettingKeys.set(bind, InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_K));
            Vec3 to = new Vec3(.5, 52, 23.5).subtract(c.player.getEyePosition());
            c.player.setYRot((float)Math.toDegrees(Math.atan2(-to.x, to.z)));
            c.player.setXRot((float)Math.toDegrees(Math.atan2(-to.y, to.horizontalDistance())));
        });
        context.waitTicks(6);
        context.getInput().pressKey(InputConstants.KEY_K);
        context.waitTicks(2);
        context.runOnClient(c -> SettingKeys.set(bind, previousKey));
        while (context.computeOnClient(c -> c.player.getZ()) < 29.7 && System.nanoTime() < end) context.waitTicks(1);
        context.waitTicks(20);
        var at = context.computeOnClient(c -> c.player.position());
        System.out.println("Jump League round ended at " + at);
        if (at.y != 52 || Math.abs(at.z - 30.5) > .85) failed.append("round ended at ").append(at).append("; ");
        context.runOnClient(c -> league.module.enabled().set("Off"));
    }
}
