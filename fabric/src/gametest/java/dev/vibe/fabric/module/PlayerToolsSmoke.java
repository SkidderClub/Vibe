package dev.vibe.fabric.module;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.InventoryEditor.Type;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;

/** Gear comparison, MCF, Particle Modifier, NameProtect, Freecam inside blocks and the radar head. */
public final class PlayerToolsSmoke {
    private static final int TARGET = 264100;
    private PlayerToolsSmoke() { }

    public static void verify(ClientGameTestContext context) {
        var m = VibeFabric.MODULES;
        context.runOnClient(c -> c.getWindow().setWindowed(1280, 720));
        try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
            var server = session.getServer();
            context.waitFor(c -> c.player != null && c.gui.screen() == null && c.player.onGround(), 300);
            server.runCommand("difficulty peaceful");
            server.runCommand("time set noon");
            context.runOnClient(PlayerToolsSmoke::gear);
            chatThread(context);

            // A friend two hundred blocks away, far beyond the reach of the player.
            context.runOnClient(c -> {
                c.player.setXRot(0);
                c.player.setYRot(0);
                var target = new RemotePlayer(c.level, new GameProfile(UUID.randomUUID(), "FarFriend"));
                target.setId(TARGET);
                target.setPos(c.player.getX(), c.player.getY(), c.player.getZ() + 200);
                c.level.addEntity(target);
                m.midClickFriends.module.enabled().set("On");
            });
            context.waitTicks(3);
            var wheel = InputConstants.Type.MOUSE.getOrCreate(InputConstants.MOUSE_BUTTON_MIDDLE);
            context.runOnClient(c -> {
                KeyMapping.click(wheel);
                expect(VibeFabric.FRIENDS.find("FarFriend") != null, "MCF did not add the player");
                expect(!c.options.keyPickItem.consumeClick(), "The click on a player also picked a block");
            });
            context.waitTicks(5);
            context.takeScreenshot("tools-mcf-added");
            context.runOnClient(c -> {
                KeyMapping.click(wheel);
                expect(VibeFabric.FRIENDS.find("FarFriend") == null, "MCF did not remove the friend");
                m.midClickFriends.module.options().stream().filter(option -> option.label().equals("Mouse Wheel")).findFirst().orElseThrow().set("Off");
            });
            context.waitTicks(5);
            context.runOnClient(c -> {
                KeyMapping.click(wheel);
                expect(VibeFabric.FRIENDS.find("FarFriend") == null, "The mouse wheel works although it is off");
                expect(c.options.keyPickItem.consumeClick(), "The mouse wheel no longer picks blocks");
                var key = m.midClickFriends.module.options().stream().filter(option -> option.label().equals("Friend Key")).findFirst().orElseThrow();
                SettingKeys.set(new SettingKeys.Target(key, null), InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_J));
                KeyMapping.click(InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_J));
            });
            context.waitTicks(2);
            context.runOnClient(c -> {
                expect(VibeFabric.FRIENDS.find("FarFriend") != null, "The extra key did not add the player");
            });
            context.waitTicks(5);
            context.runOnClient(c -> {
                KeyMapping.click(InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_J));
            });
            context.waitTicks(2);
            context.runOnClient(c -> {
                expect(VibeFabric.FRIENDS.find("FarFriend") == null, "The extra key did not remove the friend");
                c.player.setYRot(90);
            });
            context.waitTicks(3);
            context.runOnClient(c -> {
                KeyMapping.click(InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_J));
            });
            context.waitTicks(2);
            context.runOnClient(c -> {
                expect(VibeFabric.FRIENDS.find("FarFriend") == null, "MCF added a player beside the crosshair");
                c.level.removeEntity(TARGET, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
                m.midClickFriends.module.enabled().set("Off");
                c.player.setYRot(0);
            });

            // The account name in a sidebar, a title and a boss bar.
            String name = context.computeOnClient(c -> c.player.getGameProfile().name());
            server.runCommand("scoreboard objectives add side dummy {text:\"" + name + "'s island\"}");
            server.runCommand("scoreboard objectives setdisplay sidebar side");
            server.runCommand("scoreboard players set " + name + " side 7");
            server.runCommand("bossbar add test:bar \"Fight of " + name + "\"");
            server.runCommand("bossbar set test:bar players @a");
            server.runCommand("title @a times 0 200 0");
            server.runCommand("title @a subtitle \"for " + name + "\"");
            server.runCommand("title @a title \"Welcome " + name + "\"");
            server.runCommand("title @a actionbar \"" + name + " is ready\"");
            context.runOnClient(c -> {
                expect(m.nameProtect.module.active(), "NameProtect is off");
                m.nameProtect.module.options().getFirst().set("HiddenHero");
                String shown = NameProtect.shown(Component.literal("Welcome " + name + "!")).getString();
                expect(shown.equals("Welcome HiddenHero!"), "NameProtect shows " + shown);
            });
            context.waitTicks(8);
            context.takeScreenshot("tools-nameprotect-on");
            context.runOnClient(c -> m.nameProtect.module.enabled().set("Off"));
            context.waitTicks(3);
            context.takeScreenshot("tools-nameprotect-off");
            context.runOnClient(c -> m.nameProtect.module.enabled().set("On"));
            server.runCommand("title @a clear");
            server.runCommand("bossbar remove test:bar");
            server.runCommand("scoreboard objectives remove side");

            // Slow and glowing particles.
            particles(context, session, "off");
            context.runOnClient(c -> {
                m.visuals.particleModifier.module.enabled().set("On");
                option("Particle Speed").set("0.05");
            });
            particles(context, session, "slow");
            context.runOnClient(c -> {
                option("Particle Speed").set("1.5");
                option("N an o Glow").set("On");
            });
            particles(context, session, "fast-glow");
            // A resource reload frees the pixels of a sprite while particles still use it.
            context.runOnClient(c -> c.getAtlasManager().getAtlasOrThrow(net.minecraft.data.AtlasIds.PARTICLES)
                    .getSprite(net.minecraft.resources.Identifier.withDefaultNamespace("heart")).contents().close());
            server.runCommand("execute at @p run particle minecraft:heart ~ ~1.6 ~4 .6 .6 .6 0 20 force");
            context.waitTicks(10);
            VibeFabric.LOGGER.info("Probe glow with freed sprites passed");
            context.runOnClient(c -> m.visuals.particleModifier.module.enabled().set("Off"));

            // The own head in the middle of the radar.
            context.runOnClient(c -> {
                var props = new java.util.Properties();
                props.setProperty("hud.radar.shown", "On");
                props.setProperty("hud.radar.Radar Markers", "Head");
                props.setProperty("hud.radar.Radar Marker Size", "10");
                VibeFabric.HUD.load(props);
            });
            context.waitTicks(10);
            context.takeScreenshot("tools-radar-head");

            // The camera in the middle of solid stone.
            server.runCommand("execute at @p run fill ~-6 ~ ~4 ~6 ~8 ~14 minecraft:stone");
            server.runCommand("execute at @p run setblock ~3 ~1 ~22 minecraft:gold_block");
            context.waitTicks(20);
            context.runOnClient(c -> {
                m.visuals.flight.camera.setValue("Basic");
                m.visuals.freecam.enabled().set("On");
            });
            context.waitTicks(5);
            context.runOnClient(c -> camera(c.player.position().add(0, 2.5, 9)));
            context.waitTicks(10);
            context.runOnClient(c -> {
                var camera = c.gameRenderer.mainCamera();
                expect(c.level.getBlockState(camera.blockPosition()).isSolidRender(), "The camera is not inside a block but at " + camera.position());
            });
            context.takeScreenshot("tools-freecam-inside");
            context.runOnClient(c -> m.visuals.freecam.enabled().set("Off"));
            context.waitTicks(3);
        }
        VibeFabric.LOGGER.info("Probe player tools passed");
    }

    /** Simple Voice Chat writes to the chat from its microphone thread. The rare glyphs still have to be uploaded. */
    private static void chatThread(ClientGameTestContext context) {
        var chat = context.computeOnClient(c -> c.gui.hud.getChat());
        var failure = new java.util.concurrent.atomic.AtomicReference<Throwable>();
        var thread = new Thread(() -> {
            for (int i = 0; i < 12; i++) chat.addClientSystemMessage(Component.literal("Thread " + i + " " + Character.toString(0x0531 + i)));
        }, "Chat test");
        thread.setUncaughtExceptionHandler((ignored, error) -> failure.set(error));
        thread.start();
        context.waitFor(c -> !thread.isAlive(), 100);
        context.waitTicks(3);
        expect(failure.get() == null, "A chat message from another thread failed: " + failure.get());
        var lines = context.computeOnClient(c -> {
            try {
                var field = net.minecraft.client.gui.components.ChatComponent.class.getDeclaredField("allMessages");
                field.setAccessible(true);
                return ((java.util.List<?>)field.get(chat)).stream().map(message -> ((net.minecraft.client.multiplayer.chat.GuiMessage)message).content().getString())
                        .filter(line -> line.startsWith("Thread ")).map(line -> line.split(" ")[1]).toList();
            } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
        });
        expect(lines.equals(java.util.stream.IntStream.range(0, 12).mapToObj(i -> String.valueOf(11 - i)).toList()), "The chat kept " + lines);
        context.runOnClient(c -> chat.clearMessages(true));
        VibeFabric.LOGGER.info("Probe chat thread passed");
    }

    private static void particles(ClientGameTestContext context, net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext session, String name) {
        context.runOnClient(c -> c.particleEngine.clearParticles());
        session.getServer().runCommand("execute at @p run particle minecraft:totem_of_undying ~ ~1.6 ~4 .6 .6 .6 .3 160 force");
        session.getServer().runCommand("execute at @p run particle minecraft:flame ~-2 ~1.6 ~4 .4 .4 .4 .02 60 force");
        context.waitTicks(14);
        context.takeScreenshot("tools-particles-" + name);
    }

    private static Modules.Option option(String name) {
        return VibeFabric.MODULES.visuals.particleModifier.module.options().stream().filter(option -> option.label().equals(name)).findFirst().orElseThrow();
    }

    private static void gear(Minecraft c) {
        for (boolean legacy : new boolean[] {false, true}) {
            better(Type.HELMET, stack(c, Items.NETHERITE_HELMET, Enchantments.PROTECTION, 2), stack(c, Items.DIAMOND_HELMET, Enchantments.PROTECTION, 1), legacy);
            var loaded = stack(c, Items.DIAMOND_HELMET, Enchantments.PROTECTION, 1, Enchantments.UNBREAKING, 3, Enchantments.MENDING, 1,
                    Enchantments.RESPIRATION, 3, Enchantments.AQUA_AFFINITY, 1);
            better(Type.HELMET, stack(c, Items.NETHERITE_HELMET, Enchantments.PROTECTION, 2), loaded, legacy);
            better(Type.HELMET, loaded, stack(c, Items.DIAMOND_HELMET, Enchantments.PROTECTION, 1), legacy);
            better(Type.HELMET, stack(c, Items.DIAMOND_HELMET, Enchantments.PROTECTION, 4), stack(c, Items.DIAMOND_HELMET, Enchantments.PROTECTION, 3), legacy);
            better(Type.SWORD, stack(c, Items.NETHERITE_SWORD, Enchantments.SHARPNESS, 2),
                    stack(c, Items.DIAMOND_SWORD, Enchantments.SHARPNESS, 1, Enchantments.UNBREAKING, 3, Enchantments.LOOTING, 3), legacy);
            better(Type.SWORD, stack(c, Items.DIAMOND_SWORD, Enchantments.SHARPNESS, 5), stack(c, Items.NETHERITE_SWORD), legacy);
            better(Type.PICKAXE, stack(c, Items.NETHERITE_PICKAXE, Enchantments.EFFICIENCY, 2),
                    stack(c, Items.DIAMOND_PICKAXE, Enchantments.EFFICIENCY, 1, Enchantments.UNBREAKING, 3), legacy);
            better(Type.PICKAXE, stack(c, Items.DIAMOND_PICKAXE, Enchantments.EFFICIENCY, 5), stack(c, Items.DIAMOND_PICKAXE, Enchantments.FORTUNE, 3), legacy);
            better(Type.AXE, stack(c, Items.DIAMOND_AXE, Enchantments.EFFICIENCY, 4), stack(c, Items.NETHERITE_AXE, Enchantments.UNBREAKING, 3), legacy);
        }
    }

    private static void better(Type type, ItemStack first, ItemStack second, boolean legacy) {
        double a = InventoryAutomationModules.gearValue(type, first, legacy), b = InventoryAutomationModules.gearValue(type, second, legacy);
        VibeFabric.LOGGER.info("Probe {} {} {} over {} {}", legacy ? "1.8" : "modern", first.getItem(), a, second.getItem(), b);
        expect(a > b, first + " " + a + " is not better than " + second + " " + b);
    }

    @SuppressWarnings("unchecked")
    private static ItemStack stack(Minecraft c, Item item, Object... enchantments) {
        var stack = new ItemStack(item);
        var all = c.level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        for (int i = 0; i < enchantments.length; i += 2) stack.enchant(all.getOrThrow((ResourceKey<Enchantment>)enchantments[i]), (int)enchantments[i + 1]);
        return stack;
    }

    private static void camera(net.minecraft.world.phys.Vec3 position) {
        try {
            var field = VibeFabric.CAMERA.getClass().getDeclaredField("position");
            field.setAccessible(true);
            field.set(VibeFabric.CAMERA, position);
        } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }

    private static void expect(boolean passed, String message) { if (!passed) throw new AssertionError(message); }
}
