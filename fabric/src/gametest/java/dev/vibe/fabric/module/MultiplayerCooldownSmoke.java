package dev.vibe.fabric.module;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.mixin.AttackStrengthAccess;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.MinecraftServer.MultiplayerScope;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

/** Exercises cooldown attacks against a server-side player in a LAN-published world. */
public final class MultiplayerCooldownSmoke {
    private MultiplayerCooldownSmoke() { }

    private static void backtrackCombat(ClientGameTestContext context, TestServerContext server, ServerPlayer dummy) {
        var combat = VibeFabric.MODULES.combat;
        var backtrack = combat.backtrack;
        var left = combat.leftClicker;
        var aura = combat.killAura;
        server.runCommand("item replace entity @a weapon.mainhand with minecraft:diamond_sword");
        var pinged = new java.util.concurrent.atomic.AtomicReference<Double>(Double.NaN);
        try {
            for (boolean killAura : new boolean[]{false, true}) {
                server.runOnServer(s -> {
                    dummy.setPos(30.5, -60, 33.25);
                    dummy.setHealth(1000);
                    dummy.setInvulnerableTime(0);
                });
                context.waitFor(c -> c.hitResult instanceof EntityHitResult hit && hit.getEntity().getUUID().equals(dummy.getUUID()), 120);
                context.waitTicks(22);
                context.runOnClient(c -> {
                    backtrack.delay.set("900;900");
                    backtrack.lastAttackTime.set("5000");
                    backtrack.module.enabled().set("On");
                    backtrack.onAttack(c, ((EntityHitResult)c.hitResult).getEntity());
                });
                server.runOnServer(s -> dummy.setPos(31.55, -60, 33.25));
                context.waitFor(c -> backtrack.buffering(), 60);
                context.waitTicks(4);
                context.runOnClient(c -> {
                    var delayed = c.level.getEntity(dummy.getId());
                    if (Math.abs(delayed.getX() - 30.5) > .05) throw new AssertionError("Backtrack did not hold the past position");
                    // A ping may only be answered after everything the server sent before it.
                    pinged.set(Double.NaN);
                    if (!backtrack.enqueue(c, c.getConnection(), new net.minecraft.network.protocol.common.ClientboundPingPacket(7),
                            () -> pinged.set(c.level.getEntity(dummy.getId()).getPositionCodec().getBase().x)))
                        throw new AssertionError("Backtrack let a ping overtake held packets");
                    if (killAura) {
                        aura.clickingMode.set("Cooldown");
                        aura.module.enabled().set("On");
                    } else {
                        left.mode.set("Cooldown");
                        left.cooldownMode.set("Basic");
                        left.requireHold.set("Off");
                        left.triggerMode.set("On");
                        left.module.enabled().set("On");
                    }
                });
                server.waitFor(s -> dummy.getHealth() < 1000, 100);
                context.runOnClient(c -> {
                    if (Math.abs(c.level.getEntity(dummy.getId()).getX() - 30.5) > .05)
                        throw new AssertionError("Attack landed after the delayed position was released");
                    left.module.enabled().set("Off");
                    aura.module.enabled().set("Off");
                    backtrack.module.enabled().set("Off");
                });
                context.waitFor(c -> Math.abs(c.level.getEntity(dummy.getId()).getX() - 31.55) < .05, 120);
                if (!(Math.abs(pinged.get() - 31.55) < .05)) throw new AssertionError("The ping was answered at " + pinged.get());
                VibeFabric.LOGGER.info("{} attacked the held Backtrack position", killAura ? "Kill Aura" : "Left Clicker");
            }
        } finally {
            context.runOnClient(c -> {
                for (var option : java.util.List.of(backtrack.delay, backtrack.lastAttackTime, left.mode, left.cooldownMode,
                        left.requireHold, left.triggerMode, aura.clickingMode)) option.reset();
                backtrack.module.enabled().set("Off");
                aura.module.enabled().set("Off");
                left.module.enabled().set("Off");
            });
        }
        server.runOnServer(s -> {
            dummy.setPos(30.5, -60, 32.5);
            dummy.setHealth(1000);
        });
        server.runCommand("item replace entity @a weapon.mainhand with minecraft:air");
        context.waitFor(c -> Math.abs(c.level.getEntity(dummy.getId()).getZ() - 32.5) < .05, 120);
    }

    /** Killaura and Speed with the inventory open, only as far as GUI Move allows. */
    private static void inventoryCombat(ClientGameTestContext context, TestServerContext server, ServerPlayer dummy) {
        var aura = VibeFabric.MODULES.combat.killAura;
        var gui = VibeFabric.MODULES.guiMove;
        var speed = VibeFabric.MODULES.movement.speed;
        float before = server.computeOnServer(s -> dummy.getHealth());
        context.runOnClient(c -> {
            gui.module.enabled().set("On");
            gui.allowKillaura.set("Off");
            aura.module.enabled().set("On");
            c.gui.setScreen(new InventoryScreen(c.player));
        });
        context.waitTicks(30);
        if (server.computeOnServer(s -> dummy.getHealth()) < before) throw new AssertionError("Killaura ignored GUI Move's setting");
        for (String clicking : List.of("Normal", "Cooldown")) for (String lock : List.of("Off", "On")) {
            server.runOnServer(s -> dummy.setHealth(1000));
            float yaw = context.computeOnClient(c -> {
                aura.clickingMode.set(clicking);
                aura.lockView.set(lock);
                gui.allowKillaura.set("On");
                return c.player.getYRot();
            });
            server.waitFor(s -> dummy.getHealth() < 1000, 160);
            context.runOnClient(c -> {
                if (!(c.gui.screen() instanceof InventoryScreen)) throw new AssertionError("The inventory closed");
                if (c.player.getYRot() != yaw) throw new AssertionError("Killaura turned the view in the inventory");
            });
            VibeFabric.LOGGER.info("Killaura {} hit from the inventory, Lock View {}", clicking, lock);
        }
        context.runOnClient(c -> {
            aura.module.enabled().set("Off");
            aura.lockView.set("Off");
            speed.mode.set("Legit");
            speed.module.enabled().set("On");
        });
        context.getInput().holdKey(o -> o.keyDown);
        try {
            context.waitFor(c -> c.gui.screen() instanceof InventoryScreen && !c.player.onGround()
                    && c.player.getDeltaMovement().y > .1, 60);
        } finally {
            context.getInput().releaseKey(o -> o.keyDown);
            context.runOnClient(c -> {
                speed.module.enabled().set("Off");
                gui.module.enabled().set("Off");
                gui.allowKillaura.set("Off");
                c.gui.setScreen(null);
            });
        }
        VibeFabric.LOGGER.info("Speed hopped with the inventory open");
        server.runCommand("tp @a 30.5 -60 30.5 0 8");
        server.runOnServer(s -> dummy.setHealth(1000));
        context.waitFor(c -> c.hitResult instanceof EntityHitResult && c.player.onGround(), 120);
        context.waitTicks(12);
    }

    public static void verify(ClientGameTestContext context) {
        int port;
        try (var socket = new ServerSocket(0, 0, InetAddress.getLoopbackAddress())) {
            port = socket.getLocalPort();
        } catch (java.io.IOException error) {
            throw new java.io.UncheckedIOException(error);
        }
        try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
            var server = session.getServer();
            session.getConnection().waitForChunksRender();
            server.runOnServer(s -> {
                if (!((IntegratedServer)s).publishServer(MultiplayerScope.LAN, false, port))
                    throw new AssertionError("Could not publish the cooldown test world to LAN");
            });
            context.runOnClient(c -> {
                if (!c.getSingleplayerServer().isPublished())
                    throw new AssertionError("Cooldown regression requires a LAN-published world");
                VibeFabric.MODULES.targets.players.set("On");
                VibeFabric.MODULES.targets.mobs.set("Off");
                VibeFabric.MODULES.combat.leftClicker.localHitLogging.set("On");
            });
            server.runCommand("gamemode survival @a");
            server.runCommand("tp @a 30.5 -60 30.5 0 8");
            context.waitFor(c -> c.player != null && c.player.getX() > 30 && c.gui.screen() == null, 120);
            var dummy = server.computeOnServer(s -> {
                var profile = new GameProfile(UUID.randomUUID(), "CooldownTarget");
                var player = new ServerPlayer(s, s.overworld(), profile, ClientInformation.createDefault());
                var connection = new ServerGamePacketListenerImpl(s, new Connection(PacketFlow.SERVERBOUND), player,
                        CommonListenerCookie.createInitial(profile, false));
                new ServerboundPlayerLoadedPacket().handle(connection);
                player.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
                player.setPos(30.5, -60, 32.5);
                player.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
                player.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
                player.setHealth(1000);
                s.getPlayerList().broadcastAll(ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(List.of(player)));
                s.overworld().addNewPlayer(player);
                return player;
            });
            context.waitFor(c -> c.hitResult instanceof EntityHitResult hit && hit.getEntity().getUUID().equals(dummy.getUUID()), 120);
            backtrackCombat(context, server, dummy);
            inventoryCombat(context, server, dummy);
            for (String mode : List.of("Basic", "Advanced")) {
                float before = server.computeOnServer(s -> dummy.getHealth());
                context.runOnClient(c -> {
                    var left = VibeFabric.MODULES.combat.leftClicker;
                    left.mode.set("Cooldown");
                    left.cooldownMode.set(mode);
                    left.cooldown.set("1.2;1.2");
                    left.reachMedian.set("3");
                    left.reachVariance.set("0.01");
                    left.cooldownMedian.set("0.89");
                    left.cooldownVariance.set("0.016");
                    left.delayMedian.set("6");
                    left.critical.set("Smart");
                    left.requireHold.set("Off");
                    left.triggerMode.set("On");
                    left.module.enabled().set("On");
                });
                server.waitFor(s -> dummy.getHealth() < before, 160);
                context.runOnClient(c -> VibeFabric.MODULES.combat.leftClicker.module.enabled().set("Off"));
                VibeFabric.LOGGER.info("Multiplayer LeftClicker {} cooldown reduced the target's server-side health", mode);
                context.waitTicks(12);
            }
            server.runCommand("item replace entity @a weapon.mainhand with minecraft:diamond_sword");
            server.runCommand("tp @a 30.5 -60 27.1 0 0");
            context.waitFor(c -> c.player.getZ() < 28 && c.player.getMainHandItem().is(Items.DIAMOND_SWORD)
                    && c.hitResult != null && c.hitResult.getType() == HitResult.Type.MISS
                    && c.player.getAttackStrengthScale(0) >= 1, 120);
            float beforeMiss = server.computeOnServer(s -> dummy.getHealth());
            context.runOnClient(c -> {
                var left = VibeFabric.MODULES.combat.leftClicker;
                left.cooldownMode.set("Advanced");
                left.cooldownMedian.set("1");
                left.cooldownVariance.set("0");
                left.reachVariance.set("0");
                left.delayMedian.set("0");
                left.delayVariance.set("0");
                left.critical.set("None");
                left.smartFail.set("On");
                left.cooldownFirstHit.set("On");
                left.module.enabled().set("On");
            });
            context.waitFor(c -> ((AttackStrengthAccess)c.player).vibe$attackTicks() < 4, 120);
            server.runCommand("tp @a 30.5 -60 30.5 0 8");
            server.waitFor(s -> dummy.getHealth() < beforeMiss, 120);
            context.runOnClient(c -> VibeFabric.MODULES.combat.leftClicker.module.enabled().set("Off"));
            float damage = beforeMiss - server.computeOnServer(s -> dummy.getHealth());
            if (Math.abs(damage - 7) > .01)
                throw new AssertionError("Expected 7 damage after the SmartFail swing and Force First Hit, got " + damage);
            VibeFabric.LOGGER.info("LeftClicker dealt full sword damage after SmartFail with Force First Hit enabled");

            server.runCommand("tp @a 30.5 -60 30.5 0 30");
            context.waitTicks(22);
            float beforeJump = server.computeOnServer(s -> dummy.getHealth());
            try {
                context.runOnClient(c -> {
                    var left = VibeFabric.MODULES.combat.leftClicker;
                    left.critical.set("Smart");
                    left.smartFail.set("Off");
                    c.options.keyJump.setDown(true);
                    left.module.enabled().set("On");
                });
                server.waitFor(s -> dummy.getHealth() < beforeJump, 120);
            } finally {
                context.runOnClient(c -> {
                    c.options.keyJump.setDown(false);
                    VibeFabric.MODULES.combat.leftClicker.module.enabled().set("Off");
                });
            }
            float criticalDamage = beforeJump - server.computeOnServer(s -> dummy.getHealth());
            if (Math.abs(criticalDamage - 10.5) > .01)
                throw new AssertionError("Expected a falling diamond sword critical for 10.5 damage, got " + criticalDamage);
            VibeFabric.LOGGER.info("LeftClicker Smart waited for a vanilla critical");

            server.runCommand("tp @a 30.5 -60 30.5 0 8");
            context.waitTicks(22);
            float beforeManual = server.computeOnServer(s -> dummy.getHealth());
            context.runOnClient(MultiplayerCooldownSmoke::clickMouse);
            server.waitFor(s -> dummy.getHealth() < beforeManual, 120);
            float manualDamage = beforeManual - server.computeOnServer(s -> dummy.getHealth());
            if (Math.abs(manualDamage - 7) > .01)
                throw new AssertionError("Expected 7 damage from a full-charge manual sword hit, got " + manualDamage);

            server.runCommand("tp @a 30.5 -60 27.1 0 0");
            context.waitFor(c -> c.player.getZ() < 28 && c.hitResult != null
                    && c.hitResult.getType() == HitResult.Type.MISS && c.player.getAttackStrengthScale(0) >= 1, 120);
            context.runOnClient(MultiplayerCooldownSmoke::clickMouse);
            context.waitFor(c -> ((AttackStrengthAccess)c.player).vibe$attackTicks() < 4, 120);
            verifyHitDebug(context.computeOnClient(c -> c.gameDirectory.toPath().resolve("logs/latest.log")));
            context.runOnClient(c -> VibeFabric.MODULES.combat.leftClicker.localHitLogging.set("Off"));

            for (String mode : List.of("Cooldown", "Normal", "Drag Clicking", "Butterfly")) {
                for (boolean lock : new boolean[]{false, true}) {
                    server.runCommand("tp @a 29.2 -60 30.5 0 0");
                    context.waitFor(c -> c.player.getX() < 30 && Math.abs(c.player.getYRot()) < .01, 120);
                    context.waitTicks(12);
                    float before = server.computeOnServer(s -> dummy.getHealth());
                    context.runOnClient(c -> {
                        var aura = VibeFabric.MODULES.combat.killAura;
                        aura.clickingMode.set(mode);
                        aura.lockView.set(lock ? "On" : "Off");
                        aura.cooldown.set("1;1");
                        aura.module.enabled().set("On");
                    });
                    server.waitFor(s -> dummy.getHealth() < before, 160);
                    context.runOnClient(c -> {
                        var aura = VibeFabric.MODULES.combat.killAura;
                        if (aura.target() == null || !aura.target().getUUID().equals(dummy.getUUID()))
                            throw new AssertionError("Killaura did not target the server player");
                        boolean cameraTurned = Math.abs(c.player.getYRot()) > 10;
                        if (cameraTurned != lock) throw new AssertionError("Lockview did not control the camera in " + mode);
                        aura.module.enabled().set("Off");
                        aura.clear();
                    });
                    VibeFabric.LOGGER.info("Multiplayer Killaura {} hit the player with Lockview {}", mode, lock);
                }
            }
            context.takeScreenshot("vibe-multiplayer-cooldown");
            server.runOnServer(s -> dummy.discard());
        }
    }

    private static void clickMouse(Minecraft client) {
        var left = new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0);
        long window = client.getWindow().handle();
        client.mouseHandler.onButton(window, left, InputConstants.PRESS);
        client.mouseHandler.onButton(window, left, InputConstants.RELEASE);
    }

    private static void verifyHitDebug(Path path) {
        try {
            var log = Files.readString(path);
            requireLog(log, "scope=local input=MANUAL", "manual hit");
            requireLog(log, "scope=local input=LEFT_CLICKER", "LeftClicker hit");
            requireLog(log, "input=MANUAL event=press device=mouse raycast=ENTITY", "manual mouse press");
            requireLog(log, "input=MANUAL event=no_living_target_attack raycast=MISS", "manual miss");
        } catch (java.io.IOException error) {
            throw new java.io.UncheckedIOException(error);
        }
        VibeFabric.LOGGER.info("HitDebug verified manual mouse presses, manual hits and misses, and LeftClicker hits");
    }

    private static void requireLog(String log, String entry, String description) {
        if (!log.contains(entry)) throw new AssertionError("HitDebug did not log the " + description);
    }
}
