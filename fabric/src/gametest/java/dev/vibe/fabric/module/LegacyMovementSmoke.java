package dev.vibe.fabric.module;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.rotation.MoveFix;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.player.ClientInput;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.item.Items;

public final class LegacyMovementSmoke {
    private LegacyMovementSmoke() { }

    public static void rewoundSpeed(ClientGameTestContext context) {
        Vec3 start = context.computeOnClient(client -> client.player.position());
        context.runOnClient(client -> {
            var speed = VibeFabric.MODULES.movement.speed;
            speed.mode.set("Rewound");
            speed.rewoundTimer.set("On");
            client.options.keyUp.setDown(true);
            speed.module.enabled().set("On");
        });
        context.waitTicks(4);
        context.runOnClient(client -> {
            var speed = VibeFabric.MODULES.movement.speed;
            double distance = client.player.position().subtract(start).horizontalDistance();
            speed.module.enabled().set("Off");
            speed.reset();
            client.options.keyUp.setDown(false);
            if (distance < .45) throw new AssertionError("Rewound Speed did not accelerate before collision: " + distance);
        });
    }

    public static void groundDamage(ClientGameTestContext context) {
        float health = context.computeOnClient(client -> client.player.getHealth());
        // Outside a game it cannot take damage, so it glides from the ground and over the platform edge.
        Vec3 start = context.computeOnClient(client -> {
            var fly = VibeFabric.MODULES.movement.fly;
            fly.mode.set("Rewound");
            fly.rewoundDisabler.set("Off");
            fly.rewoundDamage.set("Normal");
            fly.rewoundTimer.set("Off");
            client.options.keyUp.setDown(true);
            fly.module.enabled().set("On");
            return client.player.position();
        });
        context.waitTicks(16);
        context.runOnClient(client -> {
            var fly = VibeFabric.MODULES.movement.fly;
            client.options.keyUp.setDown(false);
            var moved = client.player.position().subtract(start);
            if (!fly.module.active() || !fly.flying()) throw new AssertionError("Rewound Fly did not start on the ground");
            if (moved.horizontalDistance() < 3.2 || Math.abs(moved.y) > .01)
                throw new AssertionError("Rewound Fly did not glide off the platform: " + moved);
        });
        context.runOnClient(client -> {
            var fly = VibeFabric.MODULES.movement.fly;
            try {
                var flight = fly.rewound;
                var inGame = flight.getClass().getDeclaredField("inGame");
                var started = flight.getClass().getDeclaredField("gameStarted");
                var game = flight.getClass().getDeclaredField("game");
                inGame.setAccessible(true);
                started.setAccessible(true);
                game.setAccessible(true);
                inGame.setBoolean(flight, true);
                started.setLong(flight, System.currentTimeMillis() - 10_000);
                game.set(flight, "SKYWARS");
            } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
            client.options.keyDown.setDown(true);
        });
        // Back over the platform, the glide turns into the damage flight without switching Fly on again.
        context.waitFor(client -> client.player.getHealth() < health, 60);
        context.waitFor(client -> VibeFabric.MODULES.movement.fly.flying() && !client.player.onGround(), 40);
        context.runOnClient(client -> client.options.keyDown.setDown(false));
        context.waitTicks(20);
        context.runOnClient(client -> {
            var fly = VibeFabric.MODULES.movement.fly;
            boolean on = fly.module.active();
            fly.module.enabled().set("Off");
            if (!on) throw new AssertionError("Rewound Fly turned itself off after a flight");
        });
    }

    public static void directions(ClientGameTestContext context) {
        context.runOnClient(client -> {
            var player = client.player;
            var originalInput = player.input;
            var velocity = player.getDeltaMovement();
            float yaw = player.getYRot();
            var correction = VibeFabric.MODULES.correction;
            String previous = correction.value();
            try {
                player.setYRot(0);
                for (String mode : new String[]{"None", "Silent", "Strict"}) {
                    correction.set(mode);
                    MoveFix.tick(client);
                    MoveFix.request(player, "flight-test", 100, 90, 0);
                    player.input = new ClientInput() {
                        @Override public Vec2 getMoveVector() { return new Vec2(0, 1); }
                    };
                    var forward = new Input(true, false, false, false, false, false, false);
                    player.input.keyPresses = forward;
                    MoveFix.applyMovement(player, forward);
                    VibeFabric.MODULES.movement.fly.setHorizontal(player, .8, .25);
                    Vec3 actual = player.getDeltaMovement();
                    if (Math.abs(actual.x) > .001 || Math.abs(actual.z - .8) > .001 || actual.y != .25)
                        throw new AssertionError("Fly followed server yaw in " + mode + ": " + actual);
                    MoveFix.discardOwnedState("flight-test");
                }
            } finally {
                player.input = originalInput;
                player.setYRot(yaw);
                player.setDeltaMovement(velocity);
                correction.set(previous);
                MoveFix.discardOwnedState("flight-test");
            }
        });
    }

    public static void step(ClientGameTestContext context) {
        context.runOnClient(client -> {
            var step = VibeFabric.MODULES.movement.step;
            step.mode.set("AdjustRewound");
            step.adjustHeight.set("2");
            step.module.enabled().set("On");
        });
        context.waitTicks(4);
        context.runOnClient(client -> {
            var player = client.player;
            player.setDeltaMovement(0, -.0784, .4);
            player.move(net.minecraft.world.entity.MoverType.SELF, new Vec3(0, -.0784, .4));
            if (player.getY() < 100.99 || player.getY() > 101.01)
                throw new AssertionError("Adjust Step did not climb the full block: " + player.position());
            if (Math.abs(VibeFabric.MODULES.world.effectiveTimerSpeed() - .7) > .0001)
                throw new AssertionError("Adjust Step did not apply the Legacy timer");
            VibeFabric.MODULES.movement.step.module.enabled().set("Off");
            VibeFabric.MODULES.movement.step.reset();
        });
        context.runOnClient(client -> {
            if (VibeFabric.MODULES.world.effectiveTimerSpeed() != 1)
                throw new AssertionError("Step timer remained active after disabling");
        });
    }

    public static void chatter(ClientGameTestContext context) {
        context.runOnClient(client -> {
            var chatter = VibeFabric.MODULES.client;
            chatter.chatter.enabled().set("On");
            var engine = chatter.chatterEngine();
            var saved = engine.data().rules;
            try {
                var rule = new dev.vibe.chatter.ChatterData.Rule();
                rule.action = dev.vibe.chatter.ChatterData.Action.BLINK_PHASE;
                rule.source = dev.vibe.chatter.ChatterData.Source.SUBTITLE;
                rule.trigger = "phase-test";
                rule.phaseBlocks = java.util.List.of("minecraft:stained_glass");
                engine.data().rules = new java.util.ArrayList<>(java.util.List.of(rule));
                chatter.onSubtitleMessage(client, "phase-test");
                var redGlass = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getValue(
                        net.minecraft.resources.Identifier.parse("minecraft:red_stained_glass"));
                if (!chatter.chatterPhase.active() || !chatter.chatterPhase.removes(redGlass, client.player)
                        || chatter.chatterPhase.removes(net.minecraft.world.level.block.Blocks.STONE, client.player))
                    throw new AssertionError("Subtitle BlinkPhase or Legacy coloured block selection failed");
                chatter.chatterPhase.stop(true);
                engine.cancel();
                rule.source = dev.vibe.chatter.ChatterData.Source.HOTKEY;
                rule.hotkey = 59;
                chatter.chatterHotkey(client, 59);
                if (!chatter.chatterPhase.active()) throw new AssertionError("Chatter hotkey was not forwarded");
                chatter.chatterPhase.tick(System.nanoTime() / 1_000_000 + rule.phaseDuration + 1);
                if (chatter.chatterPhase.active()) throw new AssertionError("BlinkPhase did not restore block collision after expiry");
            } finally {
                chatter.chatterPhase.stop(false);
                engine.data().rules = saved;
                engine.cancel();
                chatter.chatter.enabled().set("Off");
            }
        });
    }

    public static void pearlFlight(ClientGameTestContext context) {
        int selected = context.computeOnClient(client -> client.player.getInventory().getSelectedSlot());
        context.runOnClient(client -> {
            var fly = VibeFabric.MODULES.movement.fly;
            fly.mode.set("Rewound");
            fly.rewoundDamage.set("None");
            fly.rewoundTimer.set("Off");
            fly.rewoundSwitching.mode.setValue("Silent");
            fly.module.enabled().set("On");
        });
        context.waitFor(client -> VibeFabric.MODULES.movement.fly.rewoundTimerProgress(client.player) >= 0, 160);
        context.runOnClient(client -> {
            if (client.player.getInventory().getSelectedSlot() != selected)
                throw new AssertionError("Rewound pearl use did not restore the held slot");
            if (client.player.getInventory().getItem(1).is(Items.ENDER_PEARL))
                throw new AssertionError("Rewound flight did not use the pearl");
        });
        context.takeScreenshot("legacy-rewound-pearl-flight");
        context.waitFor(client -> VibeFabric.MODULES.movement.fly.rewoundTimerProgress(client.player) < 0, 160);
        context.runOnClient(client -> {
            var fly = VibeFabric.MODULES.movement.fly;
            boolean on = fly.module.active();
            fly.module.enabled().set("Off");
            if (!on) throw new AssertionError("Rewound Fly turned itself off after its three second window");
            if (VibeFabric.MODULES.world.effectiveTimerSpeed() != 1)
                throw new AssertionError("Rewound flight retained a timer after its three second window");
        });
    }
}
