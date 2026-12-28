package dev.vibe.fabric.module;

import dev.vibe.fabric.VibeFabric;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

/** Runs real courses from the gold plate to the emerald block, each with another kind of jump. */
public final class JumpLeagueSmoke {
    private JumpLeagueSmoke() { }

    /** Each entry is a block and its place, seen from the start at 0 0 0. The last one is the emerald block. */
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
            {"soul sand and honey", "soul_sand 0 0 1", "soul_sand 0 0 2", "honey_block 0 0 4", "honey_block 0 0 5", "0 0 7"},
    };

    public static void verify(ClientGameTestContext context) {
        var league = VibeFabric.MODULES.movement.jumpLeague;
        StringBuilder failed = new StringBuilder();
        try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
            var server = session.getServer();
            context.waitFor(c -> c.player != null && c.gui.screen() == null && c.player.onGround(), 300);
            server.runCommand("gamemode adventure @p");
            for (int camera = 0; camera < 2; camera++) for (int i = 0; i < COURSES.length; i++) {
                String[] course = COURSES[i];
                boolean rotate = camera == 1;
                context.runOnClient(c -> {
                    league.module.enabled().set("Off");
                    league.rotateCamera.set(rotate ? "On" : "Off");
                });
                server.runCommand("fill -8 40 -8 8 66 30 minecraft:air");
                server.runCommand("setblock 0 50 0 minecraft:gold_block");
                server.runCommand("setblock 0 51 0 minecraft:light_weighted_pressure_plate");
                int[] end = null;
                for (int b = 1; b < course.length; b++) {
                    String[] part = course[b].split(" ");
                    boolean last = b == course.length - 1;
                    int o = last ? 0 : 1;
                    int x = Integer.parseInt(part[o]), y = 50 + Integer.parseInt(part[o + 1]), z = Integer.parseInt(part[o + 2]);
                    server.runCommand("setblock " + x + " " + y + " " + z + " minecraft:" + (last ? "emerald_block" : part[0]));
                    if (last) end = new int[]{x, y, z};
                }
                server.runCommand("tp @p 0.5 51 0.5 40 0");
                context.waitFor(c -> c.player.getY() == 51 && c.player.onGround(), 60);
                context.waitTicks(10);
                context.runOnClient(c -> league.module.enabled().set("On"));
                boolean began = false, stopped = false;
                double lowest = 60;
                int[] goal = end;
                for (int tick = 0; tick < 400 && !stopped; tick++) {
                    context.waitTicks(1);
                    boolean running = context.computeOnClient(c -> league.running());
                    lowest = Math.min(lowest, context.computeOnClient(c -> c.player.getY()));
                    began |= running;
                    stopped = began && !running;
                    if (i == 0 && camera == 0 && tick == 45) context.takeScreenshot("jump-league");
                }
                var at = context.computeOnClient(c -> c.player.position());
                boolean there = Math.abs(at.x - goal[0] - .5) < .81 && Math.abs(at.z - goal[2] - .5) < .81 && at.y == goal[1] + 1;
                System.out.println("Jump League " + course[0] + " camera=" + rotate + " reached=" + there + " at " + at);
                if (!there) failed.append(course[0]).append(" (camera ").append(rotate).append(") ended at ").append(at).append("; ");
            }
            context.runOnClient(c -> league.module.enabled().set("Off"));
        }
        if (!failed.isEmpty()) throw new AssertionError("Jump League did not finish: " + failed);
    }
}
