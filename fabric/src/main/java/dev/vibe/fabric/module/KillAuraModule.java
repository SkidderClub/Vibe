package dev.vibe.fabric.module;

import dev.vibe.combat.AuraClickScheduler;
import dev.vibe.combat.AuraRotation;
import dev.vibe.combat.RotationMath;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.mixin.AttackInputAccess;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.rotation.MoveFix;
import dev.vibe.input.ClickStats;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/** Port of Legacy's KillAuraModule using shared AuraRotation, AuraClickScheduler, and MoveFix. */
public final class KillAuraModule {
    private static final String OWNER = "killaura";

    public final Option reach = Option.range("Reach Extend", 0, 0, 0, 3.5, 0.05);
    public final Option targetAmount = Option.number("Target Amount", 1, 1, 20, 1);
    public final Option autoblock = Option.choice("Autoblock Mode", "None",
            "None", "Vanilla", "Fake", "Legit", "AAC330", "Hypixel", "Rewound");
    public final Option onlyRightClick = Option.toggle("Only When Rightclicking", false)
            .when(() -> !autoblock.value().equals("None") && !autoblock.value().equals("Fake"));
    public final Option blockingRange = Option.decimal("Blocking Range", 3.0, 1.0, 7.0, 0.1)
            .when(() -> !autoblock.value().equals("None") && !autoblock.value().equals("Hypixel"));
    public final Option yawAimpoint = Option.choice("Yaw Aimpoint", "Center", "Center", "Closest");
    public final Option pitchAimpoint = Option.choice("Pitch Aimpoint", "Center", "Center", "Closest");
    public final Option rotationMode = Option.choice("Rotation Mode", "Normal", "Normal", "Acceleration");
    public final Option lockView = Option.toggle("Lockview", false);
    public final Option rotationSpeed = Option.range("Rotation Speed", 25.0, 40.0, 1.0, 180.0, 0.5)
            .when(() -> rotationMode.value().equals("Normal"));
    public final Option rotationAcceleration = Option.range("Rotation Acceleration", 2.0, 5.0, 0.25, 40.0, 0.25)
            .when(() -> rotationMode.value().equals("Acceleration"));
    public final Option clickingRange = Option.decimal("Clicking Range", 3.0, 2.5, 7.0, 0.1);
    public final Option clickingMode = Option.choice("Clicking Mode", "Normal", "Normal", "Drag Clicking", "Butterfly", "Cooldown");
    public final Option cooldown = Option.range("Cooldown Min/Max", 1, 1, .6, 1.2, .01).when(this::cooldownMode);
    public final Option cooldownFirstHit = Option.toggle("Force First Hit In Cooldown Mode", false).when(this::cooldownMode);
    public final Option normalCps = Option.range("Normal CPS", 8.0, 12.0, 1.0, 20.0, 0.1)
            .when(() -> clickingMode.value().equals("Normal"));
    public final Option dragCps = Option.range("Drag CPS", 25.0, 40.0, 5.0, 60.0, 0.5)
            .when(() -> clickingMode.value().equals("Drag Clicking"));
    public final Option dragDuration = Option.range("Drag Duration (ms)", 120.0, 350.0, 50.0, 1000.0, 10.0)
            .when(() -> clickingMode.value().equals("Drag Clicking"));
    public final Option dragPause = Option.range("Drag Pause (ms)", 150.0, 400.0, 50.0, 1500.0, 10.0)
            .when(() -> clickingMode.value().equals("Drag Clicking"));
    public final Option butterflyCps = Option.range("Butterfly CPS", 12.0, 18.0, 1.0, 40.0, 0.1)
            .when(() -> clickingMode.value().equals("Butterfly"));
    public final Option notBlockBreaking = Option.toggle("Not When BlockBreaking", true);
    public final Option aimThroughWalls = Option.toggle("Aim Through Walls", false);
    public final Option piercing = Option.toggle("Piercing", false);
    public final Option targetMode = Option.choice("Target Mode", "Health", "Health", "Armor", "Yaw", "Distance");
    public final Option maxAngle = Option.number("Max Angle", 180, 0, 180, 1);

    public final Module module = Modules.toggle("Killaura", "Combat",
            "Automatically aims and clicks using CPS or attack cooldown timing.", false,
            reach, targetAmount, autoblock, onlyRightClick, blockingRange, yawAimpoint, pitchAimpoint,
            rotationMode, lockView, rotationSpeed, rotationAcceleration, clickingRange, clickingMode,
            normalCps, dragCps, dragDuration, dragPause, butterflyCps, cooldown, cooldownFirstHit, notBlockBreaking,
            aimThroughWalls, piercing, targetMode, maxAngle);

    private final Random random = new Random();
    private final AuraRotation rotation = new AuraRotation();
    private final AuraClickScheduler scheduler = new AuraClickScheduler(random);
    private LivingEntity target;
    private boolean initialized;
    private boolean blocking;
    private LivingEntity cooldownTarget;
    private double cooldownThreshold = Double.NaN;

    public LivingEntity target() { return target; }
    public boolean blocking() { return blocking; }

    public boolean pauseInGui(Minecraft client) {
        boolean paused = !VibeFabric.MODULES.guiMove.permitsAura(client.gui.screen());
        if (paused) {
            MoveFix.discardOwnedState(OWNER);
            clear();
        }
        return paused;
    }

    public void tick(Minecraft client) {
        LocalPlayer p = client.player;
        if (pauseInGui(client)) return;
        if (!module.active() || !canOperate(client, p)) {
            clear();
            return;
        }
        boolean playing = client.gui.screen() == null;
        if (playing && cooldownMode() && (!client.isWindowActive() || !client.mouseHandler.isMouseGrabbed()
                || client.getCameraEntity() != p)) {
            clear();
            return;
        }
        // Use the synchronized attribute directly. The mouse-over Reach module
        // modifies entityInteractionRange() and must not add its offset twice.
        double base = p.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ENTITY_INTERACTION_RANGE);
        List<LivingEntity> targets = collectTargets(client, p, base);
        if (targets.isEmpty()) {
            clear();
            return;
        }
        target = targets.getFirst();
        if (!initialized) {
            MoveFix.Angles cur = MoveFix.angles(p);
            rotation.reset(cur.yaw(), cur.pitch());
            initialized = true;
        }
        Vec3 aim = CombatSupport.aimPoint(p, target,
                yawAimpoint.value().equals("Closest"), pitchAimpoint.value().equals("Closest"));
        float[] wanted = CombatSupport.rotationsTo(p.getEyePosition(), aim);
        boolean accel = rotationMode.value().equals("Acceleration");
        Option speedRange = accel ? rotationAcceleration : rotationSpeed;
        float speed = (float) (speedRange.lower() + random.nextDouble() * Math.max(0.0, speedRange.upper() - speedRange.lower()));
        float sensitivity = client.options.sensitivity().get().floatValue();
        rotation.advance(wanted[0], wanted[1], speed, accel, sensitivity);
        if (playing && lockView.on()) {
            MoveFix.discardOwnedState(OWNER);
            // Turn the actual camera before the native attack picks its target.
            p.setYRot(rotation.getYaw());
            p.setXRot(rotation.getPitch());
            ((AttackInputAccess)client).vibe$pick(1);
        } else if (!MoveFix.request(p, OWNER, 20, rotation.getYaw(), rotation.getPitch())) {
            resetCooldown();
            blocking = false;
            return;
        }

        double attackReach = base + reach.lower() + random.nextDouble() * Math.max(0.0, reach.upper() - reach.lower());
        double clickDist = Math.max(attackReach, clickingRange.decimal());
        double dist = CombatSupport.distanceToBox(p, target);
        long now = System.nanoTime() / 1_000_000L;

        blocking = playing && !autoblock.value().equals("None") && dist <= blockingRange.decimal()
                && (!onlyRightClick.on() || client.options.keyUse.isDown());

        if (!cooldownMode()) resetCooldown();
        if (playing && dist <= clickDist && !VibeFabric.MODULES.combat.shieldBreaker.busy()) {
            Option cpsRange = switch (clickingMode.value()) {
                case "Drag Clicking" -> dragCps;
                case "Butterfly" -> butterflyCps;
                default -> normalCps;
            };
            if (cooldownMode() || client.hasSingleplayerServer()) {
                clickNative(client, p, now, cpsRange);
            } else {
                int clicks = scheduler.poll(now, clickingMode.value(), cpsRange.lower(), cpsRange.upper(),
                        dragDuration.lower(), dragDuration.upper(), dragPause.lower(), dragPause.upper());
                int limit = Math.min(targetAmount.number(), targets.size());
                for (int c = 0; c < clicks; c++) {
                    boolean swung = false;
                    for (int i = 0; i < limit; i++) {
                        LivingEntity candidate = targets.get(i);
                        double d = CombatSupport.distanceToBox(p, candidate);
                        if (d > attackReach || VibeFabric.MODULES.targets.waitForShield(candidate)) continue;
                        if (i == 0 && !piercing.on()
                                && !CombatSupport.rayHitsEntity(p, candidate, rotation.getYaw(), rotation.getPitch(), attackReach + 0.35)) {
                            continue;
                        }
                        if (p.isUsingItem() || p.isHandsBusy() || p.cannotAttackWithItem(p.getMainHandItem(), 0)) continue;
                        client.gameMode.attack(p, candidate);
                        finishClick(p);
                        swung = true;
                    }
                    if (swung || dist <= clickingRange.decimal() && !VibeFabric.MODULES.targets.waitForShield(targets.getFirst())) {
                        if (!swung) finishClick(p);
                        ClickStats.recordLeft();
                    }
                }
            }
        } else resetCooldown();
        if (blocking && !autoblock.value().equals("Fake") && !p.isUsingItem()
                && (p.getOffhandItem().is(Items.SHIELD) || p.getMainHandItem().is(Items.SHIELD))) {
            InteractionHand hand = p.getOffhandItem().is(Items.SHIELD) ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
            client.gameMode.useItem(p, hand);
        }
    }

    private boolean cooldownMode() { return clickingMode.value().equals("Cooldown"); }

    /** Complete the click as Minecraft.startAttack does, including 26.4's punch notification. */
    private static void finishClick(LocalPlayer player) {
        player.swing(InteractionHand.MAIN_HAND, player.getMainHandItem().getAttackAnimation(), true);
        player.connection.send(net.minecraft.network.protocol.game.ServerboundPunchPacket.INSTANCE);
    }

    private void resetCooldown() {
        cooldownThreshold = Double.NaN;
        cooldownTarget = null;
    }

    private void clickNative(Minecraft client, LocalPlayer player, long now, Option cpsRange) {
        boolean restoreView = !lockView.on();
        float yaw = player.getYRot(), pitch = player.getXRot();
        var previousHit = client.hitResult;
        var previousPick = client.crosshairPickEntity;
        try {
            if (restoreView) {
                player.setYRot(rotation.getYaw());
                player.setXRot(rotation.getPitch());
                ((AttackInputAccess)client).vibe$pick(1);
            }
            if (!client.isWindowActive() || client.missTime > 0 || player.isUsingItem() || player.isHandsBusy()
                    || VibeFabric.MODULES.targets.waitForShield(target)
                    || player.cannotAttackWithItem(player.getMainHandItem(), 0)
                    || !(client.hitResult instanceof EntityHitResult hit) || hit.getEntity() != target
                    || !CombatSupport.hasCurrentAttackTarget(client, target)) {
                cooldownTarget = null;
                return;
            }
            if (cooldownMode()) {
                if (Double.isNaN(cooldownThreshold))
                    cooldownThreshold = cooldown.lower() + random.nextDouble() * (cooldown.upper() - cooldown.lower());
                boolean entered = target != cooldownTarget;
                cooldownTarget = target;
                if (!CombatSupport.attackChargeReady(player, cooldownThreshold) && !(entered && cooldownFirstHit.on())) return;
                cooldownThreshold = Double.NaN;
            } else if (scheduler.poll(now, clickingMode.value(), cpsRange.lower(), cpsRange.upper(),
                    dragDuration.lower(), dragDuration.upper(), dragPause.lower(), dragPause.upper()) == 0) return;
            ((AttackInputAccess)client).vibe$startAttack();
            ClickStats.recordLeft();
        } finally {
            if (restoreView) {
                player.setYRot(yaw);
                player.setXRot(pitch);
                client.hitResult = previousHit;
                client.crosshairPickEntity = previousPick;
            }
        }
    }

    private boolean canOperate(Minecraft client, LocalPlayer p) {
        if (p == null || client.level == null || client.gameMode == null || !p.isAlive() || p.isSpectator()
                || VibeFabric.CAMERA.flying()) return false;
        return !notBlockBreaking.on() || !client.gameMode.isDestroying();
    }

    private List<LivingEntity> collectTargets(Minecraft client, LocalPlayer p, double base) {
        double maxDist = Math.max(base + reach.upper(), clickingRange.decimal()) + 0.5;
        List<LivingEntity> list = new ArrayList<>();
        for (Entity e : client.level.entitiesForRendering()) {
            if (!(e instanceof LivingEntity living) || !VibeFabric.MODULES.targets.canTarget(living)) continue;
            if (CombatSupport.distanceToBox(p, living) > maxDist) continue;
            Vec3 aim = CombatSupport.aimPoint(p, living,
                    yawAimpoint.value().equals("Closest"), pitchAimpoint.value().equals("Closest"));
            if (!aimThroughWalls.on() && !CombatSupport.hasLineOfSight(client.level, p, aim)) continue;
            float yawDiff = Math.abs(RotationMath.difference(CombatSupport.rotationsTo(p.getEyePosition(), aim)[0], p.getYRot()));
            if (yawDiff > maxAngle.number()) continue;
            list.add(living);
        }
        list.sort(Comparator.comparingDouble(candidate -> switch (targetMode.value()) {
            case "Armor" -> candidate.getArmorValue() * 100.0 + p.distanceTo(candidate);
            case "Yaw" -> Math.abs(RotationMath.difference(
                    CombatSupport.rotationsTo(p.getEyePosition(), candidate.getEyePosition())[0], p.getYRot()));
            case "Distance" -> p.distanceTo(candidate);
            default -> VibeFabric.MODULES.targets.health(candidate) * 100.0 + p.distanceTo(candidate);
        }));
        return list;
    }

    public void clear() {
        target = null;
        initialized = false;
        blocking = false;
        scheduler.reset();
        resetCooldown();
        MoveFix.release(OWNER);
    }
}
