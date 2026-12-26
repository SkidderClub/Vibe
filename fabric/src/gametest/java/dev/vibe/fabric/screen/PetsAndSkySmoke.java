package dev.vibe.fabric.screen;

import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules;
import dev.vibe.fabric.module.PocketPetsModule;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.world.phys.Vec3;

/** Pocket Pets, the polar lights, blocking poses, the chest shader fade, menu particles, corner buttons and Jesus. */
public final class PetsAndSkySmoke {
    private static final String NATIVE = "Auto detect";

    private PetsAndSkySmoke() { }

    /** @param parts "all", or a comma-separated selection */
    public static void verify(ClientGameTestContext context, String parts) {
        var wanted = Set.of(parts.split(","));
        try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
            var server = session.getServer();
            server.runCommand("difficulty peaceful");
            server.runCommand("gamerule minecraft:advance_time false");
            server.runCommand("gamemode survival @p");
            context.waitTicks(20);
            context.runOnClient(c -> {
                var hud = new java.util.Properties();
                hud.setProperty("hud.notifications.shown", "Off");
                VibeFabric.HUD.load(hud);
            });
            if (wants(wanted, "jesus")) jesus(context, server);
            if (wants(wanted, "pets")) pets(context, server);
            if (wants(wanted, "hands")) hands(context, server);
            if (wants(wanted, "chests")) chests(context, server);
            if (wants(wanted, "aurora")) aurora(context, server);
            if (wants(wanted, "particles")) particles(context);
            if (wants(wanted, "buttons")) buttons(context);
            if (wants(wanted, "hat")) hat(context, server);
            if (wants(wanted, "search")) search(context);
        }
    }

    private static boolean wants(Set<String> wanted, String part) { return wanted.contains("all") || wanted.contains(part); }

    private static void jesus(ClientGameTestContext context, TestServerContext server) {
        var jesus = VibeFabric.MODULES.movement.jesus;
        server.runCommand("tp @p 103.5 -59 -3.5 0 0");
        // Blocks can only be filled into loaded chunks.
        context.waitTicks(40);
        server.runCommand("fill 100 -63 0 106 -61 60 minecraft:water");
        context.waitFor(c -> c.player.getBlockX() == 103 && c.level.getBlockState(new net.minecraft.core.BlockPos(103, -61, 20))
                .is(net.minecraft.world.level.block.Blocks.WATER), 200);
        var expected = new java.util.HashMap<String, double[]>();
        try {
            for (String protocol : List.of(NATIVE, "1.8.x", "1.12.2", "1.15.2"))
                for (String mode : jesus.mode.choices()) {
                    context.runOnClient(c -> {
                        jesus.module.enabled().set("Off");
                        jesus.mode.set(mode);
                    });
                    server.runCommand("tp @p 103.5 -59 3.5 0 0");
                    context.runOnClient(c -> {
                        c.player.setDeltaMovement(Vec3.ZERO);
                        jesus.module.enabled().set("On");
                    });
                    context.waitTicks(3);
                    context.getInput().holdKey(options -> options.keyUp);
                    context.waitTicks(2);
                    var trace = new StringBuilder();
                    double[] result = context.computeOnClient(c -> {
                        // The integrated server cannot speak an old protocol, so only the player's own tick sees it.
                        double lowest = 99, start = 0;
                        c.player.resetFallDistance();
                        for (int i = 0; i < 60; i++) {
                            ViaFabricProtocols.restore(protocol, false);
                            try {
                                jesus.tick(c);
                                c.player.tick();
                            }
                            finally { ViaFabricProtocols.restore(NATIVE, false); }
                            if (i == 20) start = c.player.getZ();
                            if (i >= 20) lowest = Math.min(lowest, c.player.getY());
                            if (i % 4 == 0) trace.append(String.format(java.util.Locale.ROOT, " %.2f/%.2f%s%s", c.player.getY(), c.player.getZ(),
                                    c.player.isInWater() ? "w" : "", c.player.onGround() ? "g" : ""));
                        }
                        return new double[]{lowest, (c.player.getZ() - start) / 39};
                    });
                    context.getInput().releaseKey(options -> options.keyUp);
                    VibeFabric.LOGGER.info("Jesus {} {}: lowest {} speed {} trace{}", protocol, mode, result[0], result[1], trace);
                    var first = expected.putIfAbsent(mode, result);
                    if (result[0] < -61 || result[1] < .1 || first != null && Math.abs(first[0] - result[0]) > .25)
                        throw new AssertionError("Jesus " + mode + " differs on " + protocol);
                }
        } finally {
            context.runOnClient(c -> {
                jesus.module.enabled().set("Off");
                ViaFabricProtocols.restore(NATIVE, false);
            });
        }
    }

    private static void pets(ClientGameTestContext context, TestServerContext server) {
        var pets = VibeFabric.MODULES.pets;
        server.runCommand("time set noon");
        server.runCommand("tp @p 0.5 -60 0.5 0 12");
        context.runOnClient(c -> {
            pets.pet.setValue(Set.copyOf(pets.pet.getOptions()));
            pets.module.enabled().set("On");
            c.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        });
        context.waitTicks(10);
        context.getInput().holdKey(options -> options.keyUp);
        double closest = 99;
        for (int i = 0; i < 50; i++) {
            context.waitTick();
            closest = Math.min(closest, context.computeOnClient(c -> gap(pets)));
        }
        context.takeScreenshot("pets-walking");
        for (int i = 0; i < 20; i++) context.waitTick();
        context.getInput().releaseKey(options -> options.keyUp);
        context.waitTicks(80);
        double resting = context.computeOnClient(c -> gap(pets));
        VibeFabric.LOGGER.info("Pets: closest while walking {}, at rest {}", closest, resting);
        context.takeScreenshot("pets-resting");
        context.runOnClient(c -> {
            c.options.setCameraType(CameraType.FIRST_PERSON);
            var dog = pets.active().get(PocketPetsModule.ANTON).follower;
            c.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, new Vec3(dog.x, dog.y + .3, dog.z));
        });
        context.waitTicks(20);
        context.takeScreenshot("pets-leash-first-person");
        if (context.computeOnClient(c -> pets.active().size()) != 4) throw new AssertionError("Not every selected pet follows");
        if (closest < .35 || resting < .7) throw new AssertionError("Pets share a spot: " + closest + " / " + resting);
        context.runOnClient(c -> pets.module.enabled().set("Off"));
    }

    private static double gap(PocketPetsModule pets) {
        double result = 99;
        var all = pets.active().values().stream().map(pet -> pet.follower).filter(follower -> follower.active).toList();
        for (var a : all) for (var b : all) if (a != b) result = Math.min(result, Math.hypot(a.x - b.x, a.z - b.z));
        return result;
    }

    private static void hands(ClientGameTestContext context, TestServerContext server) {
        var visuals = VibeFabric.MODULES.visuals;
        server.runCommand("time set noon");
        server.runCommand("tp @p 0.5 -60 0.5 0 0");
        server.runCommand("item replace entity @p hotbar.0 with minecraft:diamond_sword");
        context.runOnClient(c -> {
            c.options.setCameraType(CameraType.FIRST_PERSON);
            c.player.getInventory().setSelectedSlot(0);
            visuals.animations.enabled().set("On");
        });
        context.getInput().holdKey(options -> options.keyUse);
        for (String style : List.of("Vanilla", "1.7", "Exhibition", "Sigma", "Stella", "Spinning", "Diablo", "Adjust Vanilla", "Adjust Tap", "Adjust Slide")) {
            context.runOnClient(c -> visuals.animation.itemStyles.values().forEach(option -> option.setValue(style)));
            context.waitTicks(4);
            context.takeScreenshot("hand-" + style.toLowerCase(java.util.Locale.ROOT).replace(' ', '-').replace('.', '_'));
        }
        context.getInput().releaseKey(options -> options.keyUse);
        context.runOnClient(c -> visuals.animations.enabled().set("Off"));
    }

    private static void chests(ClientGameTestContext context, TestServerContext server) {
        var esp = VibeFabric.MODULES.chests;
        server.runCommand("time set noon");
        server.runCommand("tp @p 0.5 -58 -10.5 0 6");
        server.runCommand("setblock 0 -59 -11 minecraft:stone");
        for (int i = 0; i < 5; i++) server.runCommand("setblock " + (i * 3 - 6) + " -60 " + (-4 + i * 9) + " minecraft:chest");
        context.runOnClient(c -> {
            c.options.setCameraType(CameraType.FIRST_PERSON);
            esp.modes.set("N an o");
            esp.module.enabled().set("On");
        });
        for (String fade : List.of("On", "Off")) {
            context.runOnClient(c -> esp.chest.fadeAlpha.set(fade));
            context.waitTicks(10);
            context.takeScreenshot("chest-shader-fade-" + fade.toLowerCase(java.util.Locale.ROOT));
        }
        context.runOnClient(c -> { esp.chest.fadeAlpha.set("On"); esp.module.enabled().set("Off"); });
    }

    private static void aurora(ClientGameTestContext context, TestServerContext server) {
        var visuals = VibeFabric.MODULES.visuals;
        server.runCommand("time set 18000");
        server.runCommand("tp @p 0.5 -60 -20.5 0 0");
        context.runOnClient(c -> {
            visuals.atmosphere.effects.set("Polar Lights");
            visuals.ambience.enabled().set("On");
            c.options.setCameraType(CameraType.FIRST_PERSON);
        });
        for (int yaw : new int[]{0, 90, 180, 270}) {
            server.runCommand("tp @p 0.5 -60 -20.5 " + yaw + " -28");
            context.waitTicks(8);
            context.takeScreenshot("aurora-" + yaw);
        }
        server.runCommand("tp @p 0.5 -60 -20.5 0 -88");
        context.waitTicks(8);
        context.takeScreenshot("aurora-zenith");
        server.runCommand("time set noon");
        context.waitTicks(20);
        context.takeScreenshot("aurora-noon");
        context.runOnClient(c -> visuals.ambience.enabled().set("Off"));
    }

    private static void hat(ClientGameTestContext context, TestServerContext server) {
        var visuals = VibeFabric.MODULES.visuals;
        server.runCommand("time set noon");
        server.runCommand("tp @p 0.5 -60 0.5 0 0");
        context.runOnClient(c -> {
            c.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            visuals.effects.effects.setValue(Set.of("China Hat"));
            visuals.cosmetics.enabled().set("On");
        });
        for (float pitch : new float[]{0, 55}) {
            for (int i = 0; i < 12; i++) {
                context.runOnClient(c -> dev.vibe.fabric.rotation.MoveFix.request(c.player, "Smoke", 100, pitch == 0 ? 0 : 60, pitch));
                context.waitTick();
            }
            context.takeScreenshot("hat-" + (int)pitch);
        }
        context.runOnClient(c -> {
            dev.vibe.fabric.rotation.MoveFix.release("Smoke");
            visuals.cosmetics.enabled().set("Off");
            c.options.setCameraType(CameraType.FIRST_PERSON);
        });
    }

    private static void search(ClientGameTestContext context) {
        var modules = VibeFabric.MODULES;
        context.runOnClient(c -> {
            String theme = modules.theme.value();
            modules.theme.set("N an o");
            var gui = new ClickGui(null);
            c.gui.setScreen(gui);
            for (var query : java.util.Map.of("polar lights", "Ambience", "carl", "Pocket Pets", "jesus", "Jesus").entrySet()) {
                var found = Modules.CATEGORIES.stream().flatMap(category -> gui.modules(category, query.getKey()).stream()).map(module -> module.name()).toList();
                VibeFabric.LOGGER.info("N an o search {}: {}", query.getKey(), found);
                if (!found.contains(query.getValue())) throw new AssertionError(query.getKey() + " did not find " + query.getValue());
            }
            gui.onClose();
            modules.theme.set(theme);
        });
    }

    private static void particles(ClientGameTestContext context) {
        var settings = VibeFabric.MODULES.guiParticles;
        context.runOnClient(c -> {
            settings.targets.set("Inventory");
            settings.modes.set("Stars,Balls,Hearts,Cross,Snowflake");
            settings.count.set("260");
            settings.module.enabled().set("On");
            c.gui.setScreen(new InventoryScreen(c.player));
        });
        context.waitTicks(20);
        context.takeScreenshot("particles");
        context.runOnClient(c -> { settings.module.enabled().set("Off"); c.player.closeContainer(); });
    }

    private static void buttons(ClientGameTestContext context) {
        int original = context.computeOnClient(c -> c.options.guiScale().get());
        int[] expected = null;
        // GUI scale, then the inventory's own scale in percent. A test window has no room for more than twice the size.
        for (int[] scales : new int[][]{{1, 100}, {2, 100}, {1, 150}, {1, 200}, {2, 130}}) {
            context.runOnClient(c -> {
                c.options.guiScale().set(scales[0]);
                var hud = new java.util.Properties();
                hud.setProperty("hud.notifications.shown", "Off");
                hud.setProperty("hud.custom_guis.shown", scales[1] == 100 ? "Off" : "On");
                VibeFabric.HUD.load(hud);
                VibeFabric.HUD.containers.options().stream().filter(option -> option.label().endsWith("Inventory Scale"))
                        .findFirst().orElseThrow().set(Integer.toString(scales[1]));
                c.resizeGui();
                c.gui.setScreen(new InventoryScreen(c.player));
            });
            context.waitTicks(4);
            context.takeScreenshot("corner-buttons-" + scales[0] + "-" + scales[1]);
            int[] size = context.computeOnClient(c -> {
                var screen = c.gui.screen();
                AbstractWidget button = screen.children().stream().filter(CornerButton.class::isInstance).map(CornerButton.class::cast)
                        .filter(widget -> widget.getMessage().getString().equals("Copy Inventory NBT")).findFirst().orElseThrow();
                double unit = c.getWindow().getGuiScale() * ContainerScale.current(screen);
                c.keyboardHandler.setClipboard("");
                screen.mouseClicked(new MouseButtonEvent(button.getX() + button.getWidth() / 2., button.getY() + button.getHeight() / 2.,
                        new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0)), false);
                if (!c.keyboardHandler.getClipboard().contains("SelectedItemSlot")) throw new AssertionError("The button ignored a click");
                return new int[]{(int)Math.round(button.getWidth() * unit), (int)Math.round(button.getHeight() * unit)};
            });
            VibeFabric.LOGGER.info("Corner button at GUI scale {}, inventory zoom {}: {}x{} px", scales[0],
                    context.computeOnClient(c -> ContainerScale.current(c.gui.screen())), size[0], size[1]);
            if (expected == null) expected = size;
            else if (Math.abs(size[0] - expected[0]) > 4 || Math.abs(size[1] - expected[1]) > 4)
                throw new AssertionError("The button changes size with the GUI scale");
            context.runOnClient(c -> c.player.closeContainer());
        }
        context.runOnClient(c -> { c.options.guiScale().set(original); c.resizeGui(); });
    }
}
