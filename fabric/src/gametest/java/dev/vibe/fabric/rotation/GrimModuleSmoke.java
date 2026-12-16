package dev.vibe.fabric.rotation;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.BedDefenseLayout;
import dev.vibe.fabric.module.CombatSupport;
import dev.vibe.fabric.module.Modules;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.StreamSupport;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.phys.Vec3;

/** Dedicated loopback-server checks for the native attack, mining and placement entry points. */
public final class GrimModuleSmoke {
    private final ClientGameTestContext context;
    private final Properties server = new Properties();
    private final List<String> failures = new ArrayList<>();
    private final Set<String> selectedModules = Set.of(System.getProperty("vibe.grimModules",
            "LeftClicker,Killaura,BedAura,Bed Defender,Scaffold").split(","));
    private final String user;

    private GrimModuleSmoke(ClientGameTestContext context) {
        this.context = context;
        try (var input = Files.newInputStream(Path.of(System.getProperty("vibe.grimServerDirectory"), "server.properties"))) {
            server.load(input);
        } catch (IOException error) { throw new UncheckedIOException(error); }
        if (!"127.0.0.1".equals(server.getProperty("server-ip")))
            throw new IllegalArgumentException("The integration server must bind to loopback");
        user = context.computeOnClient(c -> c.getUser().getName());
    }

    public static void verify(ClientGameTestContext context) { new GrimModuleSmoke(context).run(); }

    private String command(String text) {
        return GrimMoveFixSmoke.rcon(Integer.parseInt(server.getProperty("rcon.port")),
                server.getProperty("rcon.password"), text);
    }

    private void run() {
        context.runOnClient(c -> {
            var data = new ServerData("Local Grim modules", "127.0.0.1:" + server.getProperty("server-port"), ServerData.Type.OTHER);
            ConnectScreen.startConnecting(c.gui.screen(), c, ServerAddress.parseString(data.ip), data, false, null);
        });
        context.waitFor(c -> c.level != null && c.player != null && c.gui.screen() == null, 1200);
        command("fill 20 100 20 80 100 80 stone");
        command("gamemode survival " + user);
        command("kill @e[type=!minecraft:player]");
        context.waitTicks(60);
        try {
            if (selectedModules.contains("LeftClicker"))
                for (String mode : List.of("CPS", "Cooldown Basic", "Cooldown Advanced")) attack("LeftClicker", mode, "Silent");
            for (String correction : List.of("Silent", "Strict")) {
                if (selectedModules.contains("Killaura"))
                    for (String mode : List.of("Cooldown", "Normal")) attack("Killaura", mode, correction);
                for (String switching : List.of("Basic", "Silent")) {
                    if (selectedModules.contains("BedAura")) mine(switching, correction);
                    if (selectedModules.contains("Bed Defender")) defend(switching, correction);
                    if (selectedModules.contains("Scaffold")) scaffold(switching, correction);
                }
            }
            command("say MODULE-TEST COMPLETE failures=" + failures.size());
            VibeFabric.LOGGER.info("Grim module results: {}", failures);
            context.takeScreenshot("vibe-grim-module-tests");
        } finally {
            context.runOnClient(c -> {
                reset(c);
                c.disconnect(new dev.vibe.fabric.screen.VibeHome(), false);
            });
        }
        if (!failures.isEmpty()) throw new AssertionError("Module behavior failures: " + failures);
    }

    private static void reset(Minecraft c) {
        var m = VibeFabric.MODULES;
        m.combat.leftClicker.module.enabled().set("Off");
        m.combat.killAura.module.enabled().set("Off");
        m.combat.killAura.clear();
        m.world.bed.bedAura.enabled().set("Off");
        m.world.bed.bedDefender.enabled().set("Off");
        m.world.scaffoldAndBlockIn.scaffold.enabled().set("Off");
        m.correction.set("Silent");
        m.returnSpeed.set("180;180");
        m.smoothReturn.set("Off");
        c.options.keyUp.setDown(false);
        c.options.keyDown.setDown(false);
        c.options.keyLeft.setDown(false);
        c.options.keyRight.setDown(false);
        c.options.keyJump.setDown(false);
        c.options.keySprint.setDown(false);
        c.options.keyAttack.setDown(false);
        c.options.keyUse.setDown(false);
        c.options.keyShift.setDown(false);
        if (c.gameMode != null) c.gameMode.stopDestroyBlock();
    }

    private void prepare(String label, double x, double y, double z, int yaw) {
        context.runOnClient(GrimModuleSmoke::reset);
        context.waitTicks(6);
        command("say MODULE-CASE " + label);
        command("kill @e[tag=vibe_target]");
        command("clear " + user);
        command("fill 36 101 36 47 108 49 air");
        if (y == 104) command("fill 40 103 40 42 103 42 stone");
        command("tp " + user + " " + x + " " + y + " " + z + " " + yaw + " 0");
        context.waitFor(c -> c.player.onGround() && c.player.position().distanceTo(new Vec3(x, y, z)) < .03, 200);
        context.waitTicks(12);
        context.runOnClient(c -> c.player.getInventory().setSelectedSlot(0));
    }

    private static void option(Modules.Module module, String label, String value) {
        module.options().stream().filter(o -> o.label().equals(label)).findFirst().orElseThrow().set(value);
    }

    private void result(String label, boolean passed, String details) {
        if (!passed) failures.add(label + " " + details);
        VibeFabric.LOGGER.info("Grim module case {} {}: {}", label, passed ? "PASS" : "FAIL", details);
        command("say MODULE-RESULT " + label + " " + (passed ? "PASS" : "FAIL"));
    }

    private double health() {
        return number("data get entity @e[tag=vibe_target,limit=1] Health");
    }

    private double number(String text) {
        String data = command(text);
        var match = Pattern.compile(": ([0-9.E+-]+)[fFdD]?").matcher(data);
        if (!match.find()) throw new AssertionError("Could not read server data: " + data);
        return Double.parseDouble(match.group(1));
    }

    private void attack(String name, String mode, String correction) {
        String label = name + " " + mode + " MoveFix=" + correction;
        prepare(label, 40.5, 101, 40.5, 0);
        command("item replace entity " + user + " hotbar.0 with iron_sword");
        command("summon pig 42.5 101 40.5 {NoAI:1b,Silent:1b,PersistenceRequired:1b,Tags:[\"vibe_target\"]}");
        command("attribute @e[tag=vibe_target,limit=1] minecraft:max_health base set 1024");
        command("attribute @e[tag=vibe_target,limit=1] minecraft:knockback_resistance base set 1");
        command("data merge entity @e[tag=vibe_target,limit=1] {Health:1024f}");
        context.waitFor(c -> StreamSupport.stream(c.level.entitiesForRendering().spliterator(), false)
                .anyMatch(e -> e instanceof Pig), 120);
        double before = health();
        context.runOnClient(c -> {
            var m = VibeFabric.MODULES;
            m.targets.animals.set("On");
            m.targets.ignoreTeammates.set("Off");
            m.correction.set(correction);
            if (name.equals("LeftClicker")) {
                var target = StreamSupport.stream(c.level.entitiesForRendering().spliterator(), false)
                        .filter(e -> e instanceof Pig).findFirst().orElseThrow();
                float[] rotation = CombatSupport.rotationsTo(c.player.getEyePosition(), target.getBoundingBox().getCenter());
                c.player.setYRot(rotation[0]);
                c.player.setXRot(rotation[1]);
                var clicker = m.combat.leftClicker;
                clicker.mode.set(mode.equals("CPS") ? "CPS" : "Cooldown");
                clicker.cooldownMode.set(mode.endsWith("Advanced") ? "Advanced" : "Basic");
                clicker.reachMedian.set("3");
                clicker.reachVariance.set("0");
                clicker.cooldownMedian.set("1");
                clicker.cooldownVariance.set("0");
                clicker.cooldown.set("1;1");
                clicker.critical.set("None");
                clicker.cps.set("8;8");
                clicker.requireHold.set("Off");
                clicker.triggerMode.set("On");
                clicker.module.enabled().set("On");
            } else {
                var aura = m.combat.killAura;
                aura.reach.set("0;0");
                aura.clickingRange.set("3");
                aura.targetAmount.set("1");
                aura.autoblock.set("None");
                aura.aimThroughWalls.set("Off");
                aura.piercing.set("Off");
                aura.lockView.set("Off");
                aura.rotationSpeed.set("30;30");
                aura.normalCps.set("8;8");
                aura.cooldown.set("1;1");
                aura.clickingMode.set(mode);
                aura.module.enabled().set("On");
            }
        });
        context.waitTicks(100);
        double after = health();
        result(label, after < before - 1, "server health " + before + " -> " + after);
        command("fill 41 101 39 41 104 41 stone");
        context.waitTicks(15);
        double shielded = health();
        context.waitTicks(35);
        double end = health();
        result(label + " wall", end == shielded, "occluded health " + shielded + " -> " + end);
        context.runOnClient(GrimModuleSmoke::reset);
    }

    private void bed() {
        command("setblock 40 101 42 red_bed[facing=south,part=foot]");
        command("setblock 40 101 43 red_bed[facing=south,part=head]");
        context.waitFor(c -> c.level.getBlockState(new BlockPos(40,101,42)).getBlock()
                instanceof net.minecraft.world.level.block.BedBlock, 100);
    }

    private boolean block(int x, int y, int z, String id) {
        return command("execute if block " + x + " " + y + " " + z + " " + id).contains("Test passed");
    }

    private void mine(String switching, String correction) {
        String label = "BedAura " + switching + " MoveFix=" + correction;
        prepare(label, 40.5, 101, 40.5, 0);
        bed();
        command("item replace entity " + user + " hotbar.0 with stick");
        command("item replace entity " + user + " hotbar.3 with diamond_axe");
        context.runOnClient(c -> {
            var b = VibeFabric.MODULES.world.bed;
            b.baMode.set("Raycast");
            b.baRange.set("3");
            b.baOwnBed.set("Off");
            b.bedAuraSwitching.mode.setValue(switching);
            VibeFabric.MODULES.correction.set(correction);
            b.bedAura.enabled().set("On");
        });
        context.waitTicks(80);
        result(label, block(40,101,42,"air"), "server bed removed");
        context.runOnClient(GrimModuleSmoke::reset);
    }

    private void defend(String switching, String correction) {
        String label = "Bed Defender " + switching + " MoveFix=" + correction;
        prepare(label, 40.5, 101, 40.5, 0);
        bed();
        command("item replace entity " + user + " hotbar.0 with stick");
        command("item replace entity " + user + " hotbar.3 with white_wool 32");
        context.runOnClient(c -> {
            var b = VibeFabric.MODULES.world.bed;
            b.applyLayout(BedDefenseLayout.CUSTOM, Map.of(new BlockPos(1,0,0), BedDefenseLayout.Material.WOOL,
                    new BlockPos(0,1,0), BedDefenseLayout.Material.WOOL));
            b.bdOnlyOwnBed.set("Off");
            b.bdMoveToIt.set("Off");
            b.bdRaycast.set("On");
            b.bdRotSpeed.set("30;30");
            b.bdPlaceDelay.set("150");
            b.bdSwitching.mode.setValue(switching);
            VibeFabric.MODULES.correction.set(correction);
            b.bedDefender.enabled().set("On");
        });
        context.waitTicks(120);
        boolean side = block(41,101,42,"white_wool"), roof = block(40,102,42,"white_wool");
        result(label, side && roof, "server side=" + side + ", roof=" + roof);
        double remaining = number("data get entity " + user + " Inventory[{Slot:3b}].count");
        double selected = number("data get entity " + user + " SelectedItemSlot");
        result(label + " inventory", remaining == 30 && selected == 0,
                "server block stack=" + remaining + ", selected=" + selected);
        result(label + " sleep", context.computeOnClient(c -> !c.player.isSleeping()), "roof placement did not open the bed");
        context.runOnClient(GrimModuleSmoke::reset);
    }

    private void scaffold(String switching, String correction) {
        String label = "Scaffold " + switching + " MoveFix=" + correction;
        prepare(label, 41.5, 104, 42.6, 180);
        command("item replace entity " + user + " hotbar.0 with stick");
        command("item replace entity " + user + " hotbar.3 with white_wool 64");
        context.runOnClient(c -> {
            var scaffold = VibeFabric.MODULES.world.scaffoldAndBlockIn.scaffold;
            option(scaffold,"Mode","Normal");
            option(scaffold,"Rotations","Normal");
            option(scaffold,"Rotation Speed","30;30");
            option(scaffold,"Sprint","Off");
            option(scaffold,"Tower","None");
            option(scaffold,"Keep Y","On");
            option(scaffold,"Move Fix","On");
            option(scaffold,"Swing","On");
            option(scaffold,"Item Switching",switching);
            VibeFabric.MODULES.correction.set(correction);
            scaffold.enabled().set("On");
            c.options.keyDown.setDown(true);
        });
        context.waitTicks(22);
        context.runOnClient(c -> c.options.keyDown.setDown(false));
        context.waitTicks(12);
        result(label, block(41,103,43,"white_wool"), "server bridge start");
        double remaining = number("data get entity " + user + " Inventory[{Slot:3b}].count");
        double selected = number("data get entity " + user + " SelectedItemSlot");
        result(label + " inventory", remaining < 64 && selected == 0,
                "server block stack=" + remaining + ", selected=" + selected);
        context.runOnClient(GrimModuleSmoke::reset);
    }
}
