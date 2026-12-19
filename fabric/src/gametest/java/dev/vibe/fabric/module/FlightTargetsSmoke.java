package dev.vibe.fabric.module;

import com.mojang.authlib.GameProfile;
import dev.vibe.fabric.VibeFabric;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundPingPacket;
import net.minecraft.network.protocol.common.ClientboundKeepAlivePacket;
import net.minecraft.network.protocol.common.ServerboundPongPacket;
import net.minecraft.network.protocol.common.ServerboundKeepAlivePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerAbilitiesPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec3;

public final class FlightTargetsSmoke {
    private FlightTargetsSmoke() { }

    public static void verify(ClientGameTestContext context) {
        try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
            context.waitFor(c -> c.player != null && c.level != null && c.gui.screen() == null, 300);
            session.getServer().runCommand("gamemode survival @p");
            context.waitTicks(8);
            context.runOnClient(c -> {
                var targets = VibeFabric.MODULES.targets;
                targets.invisibles.set("On");
                targets.antiBot.set("No Movement");
                var bot = new RemotePlayer(c.level, new GameProfile(UUID.randomUUID(), "BotFilterTest"));
                bot.setId(264098);
                bot.setPos(c.player.getX() + 2, c.player.getY(), c.player.getZ());
                c.level.addEntity(bot);
                targets.tick(c);
                if (!targets.isBot(bot) || targets.canTarget(bot) || targets.canVisualize(bot)) throw new AssertionError("Stationary bot was accepted");
                bot.setPos(bot.getX() + .2, bot.getY(), bot.getZ());
                targets.tick(c);
                if (targets.isBot(bot) || !targets.canTarget(bot)) throw new AssertionError("Movement was not observed");
                targets.tick(c);
                if (targets.isBot(bot)) throw new AssertionError("Stopping turned a moved player into a bot");
                targets.antiBot.set("Smaller Player Size");
                bot.setPose(Pose.CROUCHING);
                if (targets.isBot(bot)) throw new AssertionError("Crouching was treated as smaller player scale");
                bot.getAttribute(Attributes.SCALE).setBaseValue(.8);
                if (!targets.isBot(bot)) throw new AssertionError("Scaled-down player was accepted");
                bot.getAttribute(Attributes.SCALE).setBaseValue(1);
                targets.antiBot.set("Invalid Health,Invalid Position,Invalid Rotation");
                bot.setHealth(Float.NaN);
                if (!targets.isBot(bot)) throw new AssertionError("NaN health was accepted");
                bot.setHealth(20);
                var bounds = bot.getBoundingBox();
                bot.setBoundingBox(new net.minecraft.world.phys.AABB(Double.NaN, bounds.minY, bounds.minZ, bounds.maxX, bounds.maxY, bounds.maxZ));
                if (!targets.isBot(bot)) throw new AssertionError("Invalid bounds were accepted");
                bot.setBoundingBox(bounds);
                bot.setXRot(120);
                if (targets.isBot(bot)) throw new AssertionError("Minecraft's clamped pitch was treated as invalid");
                bot.setXRot(0);
                if (targets.isBot(bot)) throw new AssertionError("Valid player was rejected");
                bot.discard();

                var fly = VibeFabric.MODULES.movement.fly;
                fly.mode.set("Creative");
                fly.creativeBypass.set("Off");
                fly.module.enabled().set("On");
                c.mouseHandler.grabMouse();
            });
            context.waitTicks(2);
            context.runOnClient(c -> {
                if (!c.player.getAbilities().mayfly || c.player.getAbilities().flying) throw new AssertionError("Creative mode did not wait for double jump");
                c.options.keyJump.setDown(true);
            });
            context.waitTicks(1);
            context.runOnClient(c -> c.options.keyJump.setDown(false));
            context.waitTicks(1);
            context.runOnClient(c -> c.options.keyJump.setDown(true));
            context.waitTicks(1);
            context.runOnClient(c -> {
                c.options.keyJump.setDown(false);
                if (!c.player.getAbilities().flying) throw new AssertionError("Native double jump did not enable flight");
                var fly = VibeFabric.MODULES.movement.fly;
                fly.creativeBypass.set("On");
                int age = c.player.tickCount;
                c.player.tickCount = 40;
                var status = new ServerboundMovePlayerPacket.StatusOnly(false, false);
                if (fly.outgoing(c, status) != status) throw new AssertionError("Flight changed a status-only packet into a position packet");
                c.player.tickCount = age;
                fly.creativeBypass.set("Off");
                c.player.setDeltaMovement(10, 0, 0);
                VibeFabric.MODULES.movement.fly.tick(c);
                if (c.player.getDeltaMovement().length() > 4.001) throw new AssertionError("Creative velocity limit failed");
                c.player.setDeltaMovement(Vec3.ZERO);
                VibeFabric.MODULES.movement.fly.module.enabled().set("Off");
                VibeFabric.MODULES.movement.fly.beforeInput(c.player);
                if (c.player.getAbilities().mayfly || c.player.getAbilities().flying || Math.abs(c.player.getAbilities().getFlyingSpeed() - .05f) > 1e-6)
                    throw new AssertionError("Survival abilities were not restored");
                VibeFabric.MODULES.movement.fly.module.enabled().set("On");
                VibeFabric.MODULES.movement.fly.beforeInput(c.player);
                var abilities = new Abilities();
                abilities.mayfly = true;
                abilities.flying = true;
                abilities.setFlyingSpeed(.07f);
                c.getConnection().handlePlayerAbilities(new ClientboundPlayerAbilitiesPacket(abilities));
                VibeFabric.MODULES.movement.fly.module.enabled().set("Off");
                VibeFabric.MODULES.movement.fly.beforeInput(c.player);
                if (!c.player.getAbilities().mayfly || !c.player.getAbilities().flying || Math.abs(c.player.getAbilities().getFlyingSpeed() - .07f) > 1e-6)
                    throw new AssertionError("Flight mode discarded newer server abilities");
                c.getConnection().handlePlayerAbilities(new ClientboundPlayerAbilitiesPacket(new Abilities()));
            });
            verifyGuiPackets(context);
        }
    }

    private static void verifyGuiPackets(ClientGameTestContext context) {
        int probeId = 0x56494245;
        var sent = new CopyOnWriteArrayList<Packet<?>>();
        context.runOnClient(c -> {
            try {
                var field = net.minecraft.network.Connection.class.getDeclaredField("channel");
                field.setAccessible(true);
                var channel = (io.netty.channel.Channel)field.get(c.getConnection().getConnection());
                channel.pipeline().addLast("vibe_disabler_probe", new io.netty.channel.ChannelOutboundHandlerAdapter() {
                    @Override public void write(io.netty.channel.ChannelHandlerContext ctx, Object message, io.netty.channel.ChannelPromise promise) throws Exception {
                        if (message instanceof Packet<?> packet) sent.add(packet);
                        if (message instanceof ServerboundPongPacket pong && pong.getId() == probeId
                                || message instanceof ServerboundKeepAlivePacket keepAlive && keepAlive.getId() == probeId) {
                            promise.setSuccess();
                            return;
                        }
                        super.write(ctx, message, promise);
                    }
                });
                var settings = VibeFabric.MODULES.client;
                settings.disablerMode.set("Rewound," + Disabler.CUBECRAFT_GUI);
                settings.disabler.enabled().set("On");
                c.getConnection().send(new ServerboundPlayerInputPacket(Input.EMPTY));
                c.getConnection().send(new ServerboundPlayerCommandPacket(c.player, ServerboundPlayerCommandPacket.Action.START_SPRINTING));
                c.getConnection().send(new ServerboundPlayerCommandPacket(c.player, ServerboundPlayerCommandPacket.Action.STOP_SPRINTING));
                var click = new net.minecraft.network.protocol.game.ServerboundContainerClickPacket(c.player.inventoryMenu.containerId, 0,
                        (short)-999, (byte)0, net.minecraft.world.inventory.ContainerInput.PICKUP,
                        new it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap<>(), net.minecraft.network.HashedStack.EMPTY);
                c.getConnection().send(click);
                c.getConnection().send(click);
            } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
        });
        context.waitTicks(2);
        context.runOnClient(c -> {
            if (sent.stream().anyMatch(p -> p instanceof ServerboundPlayerInputPacket || p instanceof ServerboundPlayerCommandPacket cmd
                    && (cmd.getAction() == ServerboundPlayerCommandPacket.Action.START_SPRINTING || cmd.getAction() == ServerboundPlayerCommandPacket.Action.STOP_SPRINTING)))
                throw new AssertionError("CubeCraft GUI mode leaked filtered input");
            int first = -1;
            for (int i = 0; i < sent.size(); i++) if (sent.get(i) instanceof net.minecraft.network.protocol.game.ServerboundContainerClickPacket) { first = i; break; }
            if (first < 1 || !(sent.get(first - 1) instanceof ServerboundMovePlayerPacket.StatusOnly)
                    || !(sent.get(first + 1) instanceof net.minecraft.network.protocol.game.ServerboundContainerClickPacket))
                throw new AssertionError("Pre-click status packet ordering failed: " + sent);
            VibeFabric.MODULES.client.disabler.enabled().set("Off");
        });
        context.runOnClient(c -> {
            var settings = VibeFabric.MODULES.client;
            settings.disablerMode.set(Disabler.CUBECRAFT);
            settings.disabler.enabled().set("On");
            try {
                // Exercise the multiplayer handler path while retaining the isolated integrated test connection.
                var local = net.minecraft.client.Minecraft.class.getDeclaredField("isLocalServer");
                local.setAccessible(true);
                boolean previous = local.getBoolean(c);
                try {
                    local.setBoolean(c, false);
                    c.getConnection().handlePing(new ClientboundPingPacket(probeId));
                    c.getConnection().handleKeepAlive(new ClientboundKeepAlivePacket(probeId));
                    var field = Disabler.class.getDeclaredField("incoming");
                    field.setAccessible(true);
                    var queue = (java.util.Queue<?>)field.get(settings.disablerLogic);
                    if (queue.size() != 2) throw new AssertionError("Incoming ping and keepalive were not queued");
                    settings.disablerLogic.flush(c, false);
                    if (queue.size() != 2) throw new AssertionError("Incoming delay released packets prematurely");
                    settings.disabler.enabled().set("Off");
                    settings.disablerLogic.tick(c);
                    if (!queue.isEmpty()) throw new AssertionError("Disabling did not flush incoming packets");
                } finally { local.setBoolean(c, previous); }
            } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
        });
        context.waitTicks(4);
        context.runOnClient(c -> {
            if (sent.stream().filter(p -> p instanceof ServerboundPongPacket pong && pong.getId() == probeId).count() != 1
                    || sent.stream().filter(p -> p instanceof ServerboundKeepAlivePacket alive && alive.getId() == probeId).count() != 1)
                throw new AssertionError("Delayed responses were lost, duplicated, or requeued");
        });
    }
}
