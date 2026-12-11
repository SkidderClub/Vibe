package dev.vibe.fabric.module;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.rotation.MoveFix;
import dev.vibe.input.IdleActionSchedule;
import dev.vibe.inventory.ItemSwitching;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.item.component.SwingAnimation;

/** Port of Legacy's AntiAFKModule using shared IdleActionSchedule and HotbarSwitches. */
public final class AntiAFKModule {
    public final ItemSwitching switching;
    public final Option modes = Option.multi("Modes",
            List.of("Move", "Switch Items", "Jump", "Rotate", "Left Click"), List.of("Rotate"));
    public final Option idleDelay = Option.number("Idle Delay (s)", 30, 0, 600, 1);
    public final Option onlyWithFreecam = Option.toggle("Only With Freecam", false);
    public final Option actionDelay = Option.range("Action Delay (ms)", 2000, 5000, 250, 60000, 50);
    public final Option moveDuration = Option.number("Move Duration (ticks)", 2, 1, 6, 1)
            .when(() -> modes.selected("Move"));
    public final Option rotation = Option.number("Rotation Angle", 15, 1, 90, 1)
            .when(() -> modes.selected("Rotate"));
    public final Option rotationSpeed = Option.number("Rotation Speed", 60, 5, 180, 5)
            .when(() -> modes.selected("Rotate"));
    public final Module module;

    private final IdleActionSchedule schedule = new IdleActionSchedule();
    private final Random random = new Random();
    private ClientLevel world;
    private LocalPlayer player;
    private HotbarSwitches.Lease slotLease;
    private int switchTicks;
    private int moveTicks;
    private int jumpTicks;
    private int nextMode;
    private int direction;
    private int rotationTick;
    private int rotationTicks;
    private float rotationStart;
    private float rotationDelta;
    private double lastX, lastZ;
    private float lastYaw, lastPitch;

    public AntiAFKModule() {
        List<Option> options = new ArrayList<>();
        switching = new ItemSwitching(setting -> options.add(Option.legacy(setting)), "Basic");
        options.addAll(List.of(modes, idleDelay, onlyWithFreecam, actionDelay, moveDuration, rotation, rotationSpeed));
        module = Modules.toggle("AntiAFK", "Movement",
                "Perform normal player actions after you become idle", false, options.toArray(Option[]::new));
    }

    public void tick(Minecraft client) {
        long now = System.nanoTime() / 1_000_000L;
        if (slotLease != null && (--switchTicks <= 0 || !slotLease.valid())) {
            slotLease.close();
            slotLease = null;
        }
        if (!module.active() || client.level == null || client.player == null) {
            reset(now);
            world = null;
            player = null;
            return;
        }
        if (world != client.level || player != client.player) {
            reset(now);
            world = client.level;
            player = client.player;
            snapshot(player);
        }
        if (client.gui.screen() != null || client.isPaused() || !player.isAlive()
                || player.isPassenger() || player.isSleeping()) {
            reset(now);
            return;
        }
        boolean freecam = VibeFabric.CAMERA.flying();
        if (onlyWithFreecam.on() && !freecam) {
            reset(now);
            return;
        }
        if (userActive(client, player, freecam)) {
            reset(now);
            snapshot(player);
            return;
        }
        if (MoveFix.hasForcedMovement() || VibeFabric.MODULES.movement.autoWalk.isDriving()) {
            cancelActions();
            return;
        }
        if (rotationTicks > 0) {
            if (!modes.selected("Rotate")) {
                rotationTicks = rotationTick = 0;
            } else {
                advanceRotation(player);
                snapshot(player);
                if (rotationTicks == 0) {
                    schedule.acted(now, (long) actionDelay.lower(), (long) actionDelay.upper(), random);
                }
                return;
            }
        }
        if (moveTicks > 0) moveTicks--;
        if (jumpTicks > 0) jumpTicks--;
        if (!schedule.ready(now, idleDelay.number() * 1000L)) return;

        List<String> options = List.of("Move", "Switch Items", "Jump", "Rotate", "Left Click");
        for (int i = 0; i < options.size(); i++) {
            String action = options.get((nextMode + i) % options.size());
            if (!modes.selected(action)) continue;
            if ("Move".equals(action)) {
                if (!player.onGround() || MovementSupport.inLiquid(player)) continue;
                direction = direction == 1 ? -1 : 1;
                moveTicks = moveDuration.number();
            } else if ("Jump".equals(action)) {
                if (!player.onGround()) continue;
                jumpTicks = 1;
            } else if ("Switch Items".equals(action)) {
                if (player.isUsingItem() || slotLease != null) continue;
                int slot = (player.getInventory().getSelectedSlot() + 1) % 9;
                slotLease = HotbarSwitches.acquire(client, switching, slot);
                if (slotLease == null) continue;
                switchTicks = 2;
            } else if ("Rotate".equals(action)) {
                rotationStart = player.getYRot();
                rotationDelta = rotation.number() * (random.nextBoolean() ? 1f : -1f);
                rotationTicks = Math.max(2, (int) Math.ceil(Math.abs(rotationDelta) * 30.0 / rotationSpeed.number()));
                rotationTick = 0;
                advanceRotation(player);
                snapshot(player);
            } else if ("Left Click".equals(action)) {
                if (player.isUsingItem()) continue;
                player.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
            }
            nextMode = (nextMode + i + 1) % options.size();
            schedule.acted(now, (long) actionDelay.lower(), (long) actionDelay.upper(), random);
            return;
        }
    }

    public void input(LocalPlayer p) {
        if (!module.active() || p != player) return;
        Input keys = p.input.keyPresses;
        boolean left = keys.left() || (moveTicks > 0 && modes.selected("Move") && direction > 0);
        boolean right = keys.right() || (moveTicks > 0 && modes.selected("Move") && direction < 0);
        boolean jump = keys.jump() || (jumpTicks > 0 && modes.selected("Jump"));
        if (left != keys.left() || right != keys.right() || jump != keys.jump()) {
            p.input.keyPresses = new Input(keys.forward(), keys.backward(), left, right, jump, keys.shift(), keys.sprint());
        }
    }

    private void advanceRotation(LocalPlayer p) {
        float progress = ++rotationTick / (float) rotationTicks;
        float eased = progress * progress * (3f - 2f * progress);
        float wanted = rotationStart + rotationDelta * eased;
        p.setYRot(wanted);
        if (rotationTick >= rotationTicks) rotationTicks = rotationTick = 0;
    }

    private boolean userActive(Minecraft client, LocalPlayer p, boolean freecam) {
        var opt = client.options;
        if (!freecam && (opt.keyUp.isDown() || opt.keyDown.isDown() || opt.keyLeft.isDown() || opt.keyRight.isDown()
                || opt.keyJump.isDown() || opt.keyShift.isDown())) return true;
        if (opt.keyAttack.isDown() || opt.keyUse.isDown()) return true;
        if (rotationTicks == 0 && !freecam && (Math.abs(p.getYRot() - lastYaw) > 0.25f || Math.abs(p.getXRot() - lastPitch) > 0.25f)) {
            return true;
        }
        return moveTicks == 0 && !freecam && Math.hypot(p.getX() - lastX, p.getZ() - lastZ) > 0.15;
    }

    private void snapshot(LocalPlayer p) {
        lastX = p.getX();
        lastZ = p.getZ();
        lastYaw = p.getYRot();
        lastPitch = p.getXRot();
    }

    private void reset(long now) {
        cancelActions();
        schedule.userInput(now);
    }

    private void cancelActions() {
        if (slotLease != null) {
            slotLease.close();
            slotLease = null;
        }
        switchTicks = 0;
        moveTicks = 0;
        jumpTicks = 0;
        rotationTicks = 0;
        rotationTick = 0;
    }
}
