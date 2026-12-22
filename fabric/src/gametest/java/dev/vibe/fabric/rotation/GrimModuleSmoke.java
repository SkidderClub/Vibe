package dev.vibe.fabric.rotation;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.BedDefenseLayout;
import dev.vibe.fabric.module.CombatSupport;
import dev.vibe.fabric.module.BuilderSchematic;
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
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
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
        if (selectedModules.contains("Builder")) command("difficulty peaceful");
        context.runOnClient(c -> {
            var data = new ServerData("Local Grim modules", "127.0.0.1:" + server.getProperty("server-port"), ServerData.Type.OTHER);
            ConnectScreen.startConnecting(c.gui.screen(), c, ServerAddress.parseString(data.ip), data, false, null);
        });
        context.waitFor(c -> {
            if (c.player != null && c.player.isDeadOrDying() && c.gui.screen() instanceof net.minecraft.client.gui.screens.DeathScreen) {
                c.player.respawn();
                c.gui.setScreen(null);
                return false;
            }
            return c.level != null && c.player != null && c.player.isAlive() && c.gui.screen() == null;
        }, 1200);
        command("fill 20 100 20 80 100 80 stone");
        command("gamemode survival " + user);
        command("kill @e[type=!minecraft:player]");
        context.waitTicks(60);
        try {
            runMarlowCases();
            if (selectedModules.contains("Builder")) {
                for (String switching : List.of("Silent", "Basic"))
                    for (boolean lockView : List.of(false, true)) builder(switching, lockView);
            }
            if (selectedModules.contains("LeftClicker"))
                for (String mode : List.of("CPS", "Cooldown Basic", "Cooldown Advanced")) attack("LeftClicker", mode, "Silent");
            if (selectedModules.contains("Killaura Shield")) {
                for (String block : List.of("None", "Vanilla")) manualShield(block);
            }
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
        m.combat.autoTotem.module.enabled().set("Off");
        m.combat.crystalAura.module.enabled().set("Off");
        m.builder.module.enabled().set("Off");
        m.world.autoToolAndWater.autoTool.enabled().set("Off");
        m.movement.autoWalk.module.enabled().set("Off");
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

    private void runMarlowCases() {
        if (selectedModules.contains("AutoTotem")) {
            for (String mode : List.of("Silent", "Basic", "Inventory", "Pop")) {
                marlowCase("AutoTotem " + mode, () -> autoTotem(mode));
            }
        }
        if (selectedModules.contains("PearlBind")) {
            for (String mode : List.of("Silent", "Basic")) {
                marlowCase("PearlBind " + mode, () -> pearlBind(mode));
            }
        }
        if (selectedModules.contains("CrystalAura")) {
            for (String mode : List.of("Silent", "Basic")) {
                marlowCase("CrystalAura " + mode, () -> crystalAura(mode));
            }
        }
    }

    private void marlowCase(String label, Runnable action) {
        try {
            action.run();
        } catch (AssertionError | RuntimeException error) {
            result(label, false, error.toString());
        } finally {
            context.runOnClient(GrimModuleSmoke::reset);
            command("say MARLOW-END " + label);
        }
    }

    private void builder(String switching, boolean lockView) {
        String label = "Builder " + switching + " Lockview=" + (lockView ? "On" : "Off") + " MoveFix=Silent";
        try {
            context.runOnClient(GrimModuleSmoke::reset);
            command("fill 20 101 20 80 106 80 air");
            prepare(label, 40.5, 101, 40.5, 0);
            command("fill 36 101 36 54 108 49 air");
            command("effect clear " + user);
            command("effect give " + user + " instant_health 1 10 true");
            command("effect give " + user + " saturation 1 10 true");
            command("item replace entity " + user + " hotbar.0 with stick");
            command("item replace entity " + user + " hotbar.2 with diamond_pickaxe");
            command("item replace entity " + user + " hotbar.5 with stone 16");
            command("item replace entity " + user + " inventory.0 with oak_planks 16");
            command("setblock 47 101 40 cobblestone");
            context.waitFor(c -> c.player.getInventory().getItem(5).is(Items.STONE)
                    && c.player.getInventory().getItem(9).is(Items.OAK_PLANKS)
                    && c.level.getBlockState(new BlockPos(47, 101, 40)).is(Blocks.COBBLESTONE), 100);
            context.runOnClient(c -> {
                var m = VibeFabric.MODULES;
                var b = m.builder;
                m.correction.set("Silent");
                m.world.autoToolAndWater.autoTool.enabled().set("On");
                m.world.autoToolAndWater.toolSwitching.mode.setValue(switching);
                b.switching.mode.setValue(switching);
                b.lockView.set(lockView ? "On" : "Off");
                b.walk.set("On");
                b.breakObstructions.set("On");
                b.refill.set("On");
                b.placeDelay.set("2");
                b.rotationSpeed.set("90");
                b.edit(Map.of(BlockPos.ZERO, Blocks.OAK_PLANKS.defaultBlockState(),
                        new BlockPos(0, 0, 1), Blocks.STONE.defaultBlockState(),
                        new BlockPos(0, 1, 1), Blocks.STONE.defaultBlockState()), "Local Grim test");
                VibeFabric.COMMANDS.execute(".build pos 47 101 40");
                VibeFabric.COMMANDS.execute(".build start");
                VibeFabric.COMMANDS.execute(".build stop");
            });
            context.waitTicks(8);
            if (!block(47, 101, 40, "cobblestone") || !block(47, 101, 41, "air"))
                throw new AssertionError("Builder continued after .build stop");
            command("say BUILDER-ACTION " + label);
            context.runOnClient(c -> VibeFabric.COMMANDS.execute(".build start"));
            try {
                context.waitFor(c -> !VibeFabric.MODULES.builder.running(), 300);
            } catch (AssertionError timeout) {
                VibeFabric.LOGGER.error("{} stalled: {}", label, context.computeOnClient(GrimModuleSmoke::builderState));
            }
            context.waitTicks(20);
            boolean built = block(47, 101, 40, "oak_planks") && block(47, 101, 41, "stone")
                    && block(47, 102, 41, "stone");
            boolean restored = number("data get entity " + user + " SelectedItemSlot") == 0
                    && context.computeOnClient(c -> c.player.getInventory().getSelectedSlot() == 0 && c.player.getMainHandItem().is(Items.STICK))
                    && hasServerItem("weapon.mainhand", "stick");
            boolean walked = context.computeOnClient(c -> c.player.position().distanceToSqr(new Vec3(40.5, 101, 40.5)) > 1);
            boolean camera = context.computeOnClient(c -> {
                double turn = Math.abs(dev.vibe.combat.RotationMath.difference(c.player.getYRot(), 0)) + Math.abs(c.player.getXRot());
                return lockView ? turn > 1 : turn < .01;
            });
            double stone = number("data get entity " + user + " Inventory[{Slot:5b}].count");
            result(label + " construction", built && restored && walked && camera && stone == 14,
                    "server blocks=" + built + ", slot restored=" + restored + ", walked=" + walked
                            + ", camera=" + camera + ", stone remaining=" + stone
                            + ", " + context.computeOnClient(GrimModuleSmoke::builderState));
            context.takeScreenshot("builder-grim-" + switching.toLowerCase(java.util.Locale.ROOT) + "-lockview-" + lockView);
            context.runOnClient(c -> VibeFabric.MODULES.builder.stop());
            command("tp " + user + " 40.5 101 40.5 0 0");
            context.waitFor(c -> c.player.position().distanceTo(new Vec3(40.5, 101, 40.5)) < .03 && c.player.onGround(), 160);
            context.waitTicks(12);
            command("setblock 43 101 42 stone");
            command("setblock 45 101 42 stone");
            command("setblock 44 101 41 stone");
            command("setblock 44 101 43 stone");
            command("item replace entity " + user + " hotbar.5 with stone_slab 4");
            command("item replace entity " + user + " hotbar.6 with water_bucket");
            command("item replace entity " + user + " hotbar.7 with oak_stairs 4");
            context.waitFor(c -> c.player.getInventory().getItem(5).is(Items.STONE_SLAB)
                    && c.player.getInventory().getItem(6).is(Items.WATER_BUCKET)
                    && c.player.getInventory().getItem(7).is(Items.OAK_STAIRS), 100);
            command("say BUILDER-SPECIAL-ACTION " + label);
            context.runOnClient(c -> {
                var b = VibeFabric.MODULES.builder;
                b.edit(Map.of(BlockPos.ZERO, BuilderSchematic.parseState("minecraft:stone_slab[type=double]"),
                        new BlockPos(0, 0, -2), Blocks.WATER.defaultBlockState(),
                        new BlockPos(1, 0, 0), BuilderSchematic.parseState("minecraft:oak_stairs[facing=east]")), "Special blocks");
                b.position(new BlockPos(44, 101, 44));
                b.start(c);
            });
            context.waitFor(c -> !VibeFabric.MODULES.builder.running(), 480);
            context.waitTicks(20);
            boolean special = block(44, 101, 44, "stone_slab[type=double]")
                    && block(45, 101, 44, "oak_stairs[facing=east]")
                    && block(44, 101, 42, "water[level=0]");
            boolean slot = number("data get entity " + user + " SelectedItemSlot") == 0
                    && context.computeOnClient(c -> c.player.getInventory().getSelectedSlot() == 0);
            result(label + " special blocks", special && slot, "double slab, stairs, water=" + special + ", slot restored=" + slot);
        } catch (AssertionError | RuntimeException error) {
            String state = context.computeOnClient(c -> VibeFabric.MODULES.builder.status() + ", position=" + c.player.position());
            result(label, false, error + ", " + state);
        } finally {
            context.runOnClient(GrimModuleSmoke::reset);
            context.waitTicks(20);
            command("say BUILDER-END " + label);
        }
    }

    private static String builderState(Minecraft client) {
        String selection;
        try {
            var field = dev.vibe.fabric.module.HotbarSwitches.class.getDeclaredField("active");
            field.setAccessible(true);
            var lease = (dev.vibe.fabric.module.HotbarSwitches.Lease)field.get(null);
            selection = lease == null ? "none" : "slot=" + lease.slot() + ", valid=" + lease.valid();
        } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
        var player = client.player;
        var stacks = new ArrayList<String>();
        for (int i = 0; i < 36; i++) {
            var stack = player.getInventory().getItem(i);
            if (!stack.isEmpty()) stacks.add(i + "=" + stack);
        }
        return "status=" + VibeFabric.MODULES.builder.status() + ", selected=" + player.getInventory().getSelectedSlot()
                + ", synchronized=" + dev.vibe.fabric.module.HotbarSwitches.selectedSlot(client)
                + ", lease=" + selection + ", inventoryMenu=" + (player.containerMenu == player.inventoryMenu)
                + ", carried=" + player.inventoryMenu.getCarried() + ", sprintModule=" + VibeFabric.MODULES.sprint.active()
                + ", inventory=" + stacks;
    }

    private void autoTotem(String mode) {
        String label = "AutoTotem " + mode;
        prepare(label, 40.5, 101, 40.5, 0);
        boolean pop = mode.equals("Pop");
        int source = mode.equals("Inventory") ? 11 : 5;
        command("item replace entity " + user + " hotbar.0 with stick");
        command("item replace entity " + user + " weapon.offhand with " + (pop ? "totem_of_undying" : "shield"));
        command("item replace entity " + user + (source == 11 ? " inventory.2" : " hotbar.5") + " with totem_of_undying");
        context.waitFor(c -> c.player.getInventory().getItem(source).is(Items.TOTEM_OF_UNDYING)
                && c.player.getOffhandItem().is(pop ? Items.TOTEM_OF_UNDYING : Items.SHIELD), 100);
        command("say MARLOW-ACTION " + label);
        context.runOnClient(c -> {
            var m = VibeFabric.MODULES;
            m.combat.autoTotem.switching.mode.setValue(mode.equals("Basic") ? "Basic" : "Silent");
            m.combat.autoTotem.module.enabled().set("On");
        });
        if (pop) command("damage " + user + " 40 minecraft:generic");
        context.waitFor(c -> c.player.isAlive() && c.player.getOffhandItem().is(Items.TOTEM_OF_UNDYING)
                && (pop ? c.player.getInventory().getItem(source).isEmpty()
                        : c.player.getInventory().getItem(source).is(Items.SHIELD)), 120);
        context.waitTicks(12);
        boolean equipped = hasServerItem("weapon.offhand", "totem_of_undying");
        boolean restored = number("data get entity " + user + " SelectedItemSlot") == 0;
        result(label, equipped && restored, "server offhand=" + equipped + ", slot restored=" + restored);
    }

    private void pearlBind(String mode) {
        String label = "PearlBind " + mode;
        prepare(label, 40.5, 101, 40.5, 0);
        command("kill @e[type=minecraft:ender_pearl]");
        command("item replace entity " + user + " hotbar.0 with stick");
        command("item replace entity " + user + " hotbar.5 with ender_pearl 2");
        context.waitFor(c -> c.player.getInventory().getItem(5).is(Items.ENDER_PEARL)
                && c.player.getInventory().getItem(5).getCount() == 2, 100);
        command("say MARLOW-ACTION " + label);
        context.runOnClient(c -> {
            var bind = VibeFabric.MODULES.combat.pearlBind;
            bind.switching.mode.setValue(mode);
            bind.module.enabled().set("On");
            if (bind.module.active()) throw new AssertionError("PearlBind stayed enabled");
        });
        context.waitTicks(28);
        double remaining = number("data get entity " + user + " Inventory[{Slot:5b}].count");
        boolean restored = number("data get entity " + user + " SelectedItemSlot") == 0;
        result(label, remaining == 1 && restored, "server stack=" + remaining + ", slot restored=" + restored);
        command("kill @e[type=minecraft:ender_pearl]");
    }

    private void crystalAura(String mode) {
        String label = "CrystalAura " + mode;
        command("kill @e[type=minecraft:end_crystal]");
        command("fill 36 100 36 47 100 49 obsidian");
        prepare(label, 40.5, 101, 40.5, -90);
        command("player CrystalTarget kill");
        command("setblock 40 101 42 obsidian");
        command("player CrystalTarget spawn at 40.5 101 44.5");
        context.waitFor(c -> c.level.players().stream().anyMatch(p -> p.getGameProfile().name().equals("CrystalTarget")), 200);
        command("gamemode survival CrystalTarget");
        command("attribute CrystalTarget minecraft:max_health base set 200");
        command("effect give CrystalTarget instant_health 1 10 true");
        command("attribute CrystalTarget minecraft:explosion_knockback_resistance base set 1");
        context.waitTicks(70);
        double readyHealth = number("data get entity CrystalTarget Health");
        command("damage CrystalTarget 1 minecraft:player_explosion by " + user);
        if (number("data get entity CrystalTarget Health") >= readyHealth)
            throw new AssertionError("The test target did not take the server's control damage");
        command("effect give CrystalTarget instant_health 1 10 true");
        context.waitTicks(22);
        command("effect give " + user + " resistance 30 3 true");
        command("attribute " + user + " minecraft:explosion_knockback_resistance base set 1");
        command("item replace entity " + user + " hotbar.0 with stick");
        command("item replace entity " + user + " hotbar.5 with end_crystal");
        context.waitFor(c -> c.player.getInventory().getItem(5).is(Items.END_CRYSTAL)
                && c.player.hasEffect(net.minecraft.world.effect.MobEffects.RESISTANCE), 100);
        double before = number("data get entity CrystalTarget Health");
        command("say MARLOW-ACTION " + label);
        context.runOnClient(c -> {
            var m = VibeFabric.MODULES;
            m.targets.players.set("On");
            m.targets.antiBot.set("");
            m.combat.crystalAura.range.set("4.5");
            m.combat.crystalAura.placeDelay.set("1");
            m.combat.crystalAura.breakDelay.set("1");
            m.combat.crystalAura.silentAim.set("On");
            m.combat.crystalAura.smoothAim.set("On");
            m.combat.crystalAura.aimSpeed.set("45");
            m.combat.crystalAura.antiSuicide.set("On");
            m.combat.crystalAura.requireHeld.set("Off");
            m.combat.crystalAura.switching.mode.setValue(mode);
            m.combat.crystalAura.module.enabled().set("On");
        });
        context.waitTicks(60);
        double after = number("data get entity CrystalTarget Health");
        boolean placed = !hasServerItem("hotbar.5", "end_crystal");
        boolean crystalGone = !command("execute if entity @e[type=minecraft:end_crystal]").contains("Test passed");
        boolean fixedCamera = context.computeOnClient(c -> Math.abs(c.player.getYRot() + 90) < .01);
        boolean restored = number("data get entity " + user + " SelectedItemSlot") == 0;
        result(label, placed && crystalGone && after < before && fixedCamera && restored,
                "target health=" + before + " -> " + after + ", crystal used=" + placed + ", crystal gone=" + crystalGone
                        + ", camera fixed=" + fixedCamera + ", slot restored=" + restored);
        command("effect clear " + user + " resistance");
        command("attribute " + user + " minecraft:explosion_knockback_resistance base set 0");
    }

    private boolean hasServerItem(String slot, String item) {
        return command("execute if items entity " + user + " " + slot + " minecraft:" + item).contains("Test passed");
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

    private void manualShield(String autoblock) {
        String label = "Killaura manual shield " + autoblock;
        prepare(label, 40.5, 101, 40.5, 0);
        command("item replace entity " + user + " hotbar.0 with iron_sword");
        command("item replace entity " + user + " weapon.offhand with shield");
        command("summon pig 40.5 101 42.5 {NoAI:1b,Silent:1b,PersistenceRequired:1b,Tags:[\"vibe_target\"]}");
        command("attribute @e[tag=vibe_target,limit=1] minecraft:max_health base set 1024");
        command("attribute @e[tag=vibe_target,limit=1] minecraft:knockback_resistance base set 1");
        command("data merge entity @e[tag=vibe_target,limit=1] {Health:1024f}");
        context.waitFor(c -> c.player.getOffhandItem().is(Items.SHIELD)
                && c.player.getMainHandItem().is(Items.IRON_SWORD), 120);
        context.runOnClient(c -> {
            var m = VibeFabric.MODULES;
            m.targets.animals.set("On");
            m.correction.set("Off");
            var aura = m.combat.killAura;
            aura.autoblock.set(autoblock);
            aura.onlyRightClick.set("Off");
            aura.lockView.set("On");
            aura.reach.set("0;0");
            aura.clickingRange.set("3");
            aura.cooldown.set("1;1");
            aura.clickingMode.set("Cooldown");
            aura.critical.set("Smart");
            c.mouseHandler.onButton(c.getWindow().handle(), new net.minecraft.client.input.MouseButtonInfo(
                    com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT, 0), com.mojang.blaze3d.platform.InputConstants.PRESS);
        });
        context.waitFor(c -> c.player.isUsingItem() && c.player.getUseItem().is(Items.SHIELD), 100);
        double before = health();
        context.runOnClient(c -> VibeFabric.MODULES.combat.killAura.module.enabled().set("On"));
        context.waitTicks(45);
        double blockedHealth = health();
        boolean held = context.computeOnClient(c -> c.player.isUsingItem() && c.player.getUseItem().is(Items.SHIELD)
                && c.options.keyUse.isDown());
        result(label + " held", blockedHealth == before && held, "health " + before + " -> " + blockedHealth + ", shield held " + held);
        context.runOnClient(c -> c.mouseHandler.onButton(c.getWindow().handle(), new net.minecraft.client.input.MouseButtonInfo(
                com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT, 0), com.mojang.blaze3d.platform.InputConstants.RELEASE));
        context.waitTicks(65);
        double releasedHealth = health();
        result(label + " released", releasedHealth < blockedHealth, "health " + blockedHealth + " -> " + releasedHealth);
        if (autoblock.equals("None")) {
            context.runOnClient(c -> VibeFabric.MODULES.combat.killAura.critical.set("Always"));
            context.waitTicks(35);
            double grounded = health();
            result(label + " Always grounded", grounded == releasedHealth, "health " + releasedHealth + " -> " + grounded);
            context.runOnClient(c -> c.options.keyJump.setDown(true));
            context.waitTicks(45);
            context.runOnClient(c -> c.options.keyJump.setDown(false));
            double jumping = health();
            result(label + " Always jumping", jumping < grounded, "health " + grounded + " -> " + jumping);
        }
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
