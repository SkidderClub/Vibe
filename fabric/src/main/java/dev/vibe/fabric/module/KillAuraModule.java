package dev.vibe.fabric.module;

import dev.vibe.combat.AuraClickScheduler;
import dev.vibe.combat.AuraRotation;
import dev.vibe.combat.RotationMath;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.rotation.MoveFix;
import dev.vibe.input.ClickStats;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.SwingAnimation;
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
    public final Option rotationSpeed = Option.range("Rotation Speed", 25.0, 40.0, 1.0, 180.0, 0.5)
            .when(() -> rotationMode.value().equals("Normal"));
    public final Option rotationAcceleration = Option.range("Rotation Acceleration", 2.0, 5.0, 0.25, 40.0, 0.25)
            .when(() -> rotationMode.value().equals("Acceleration"));
    public final Option clickingRange = Option.decimal("Clicking Range", 3.0, 2.5, 7.0, 0.1);
    public final Option clickingMode = Option.choice("Clicking Mode", "Normal", "Normal", "Drag Clicking", "Butterfly");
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
    public final Option notInInv = Option.toggle("Not In Inv", true);
    public final Option targetMode = Option.choice("Target Mode", "Health", "Health", "Armor", "Yaw", "Distance");
    public final Option maxAngle = Option.number("Max Angle", 180, 0, 180, 1);

    public final Module module = Modules.toggle("Killaura", "Combat",
            "Automatically aims, clicks and sword-blocks using vanilla input", false,
            reach, targetAmount, autoblock, onlyRightClick, blockingRange, yawAimpoint, pitchAimpoint,
            rotationMode, rotationSpeed, rotationAcceleration, clickingRange, clickingMode,
            normalCps, dragCps, dragDuration, dragPause, butterflyCps, notBlockBreaking,
            aimThroughWalls, piercing, notInInv, targetMode, maxAngle);

    private final Random random = new Random();
    private final AuraRotation rotation = new AuraRotation();
    private final AuraClickScheduler scheduler = new AuraClickScheduler(random);
    private LivingEntity target;
    private boolean initialized;
    private boolean blocking;

    public LivingEntity target() { return target; }
    public boolean blocking() { return blocking; }

    public void tick(Minecraft client) {
        LocalPlayer p = client.player;
        if (!module.active() || !canOperate(client, p)) {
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
        MoveFix.request(p, OWNER, 20, rotation.getYaw(), rotation.getPitch());

        double attackReach = base + reach.lower() + random.nextDouble() * Math.max(0.0, reach.upper() - reach.lower());
        double clickDist = Math.max(attackReach, clickingRange.decimal());
        double dist = CombatSupport.distanceToBox(p, target);
        long now = System.nanoTime() / 1_000_000L;

        blocking = !autoblock.value().equals("None") && dist <= blockingRange.decimal()
                && (!onlyRightClick.on() || client.options.keyUse.isDown());

        if (dist <= clickDist && !VibeFabric.MODULES.combat.shieldBreaker.busy()) {
            Option cpsRange = switch (clickingMode.value()) {
                case "Drag Clicking" -> dragCps;
                case "Butterfly" -> butterflyCps;
                default -> normalCps;
            };
            int clicks = scheduler.poll(now, clickingMode.value(),
                    cpsRange.lower(), cpsRange.upper(),
                    dragDuration.lower(), dragDuration.upper(),
                    dragPause.lower(), dragPause.upper());
            if (clicks > 0) {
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
                        client.gameMode.attack(p, candidate);
                        swung = true;
                    }
                    if (swung || dist <= clickingRange.decimal() && !VibeFabric.MODULES.targets.waitForShield(targets.getFirst())) {
                        p.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
                        ClickStats.recordLeft();
                    }
                }
            }
        }
        if (blocking && !autoblock.value().equals("Fake") && !p.isUsingItem()
                && (p.getOffhandItem().is(Items.SHIELD) || p.getMainHandItem().is(Items.SHIELD))) {
            InteractionHand hand = p.getOffhandItem().is(Items.SHIELD) ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
            client.gameMode.useItem(p, hand);
        }
    }

    private boolean canOperate(Minecraft client, LocalPlayer p) {
        if (p == null || client.level == null || client.gameMode == null || !p.isAlive()
                || VibeFabric.CAMERA.flying()) return false;
        if (notBlockBreaking.on() && client.gameMode.isDestroying()) return false;
        var screen = client.gui.screen();
        if (screen != null) {
            if (screen instanceof ChatScreen) {
                if (!VibeFabric.MODULES.guiMove.module.active() || !VibeFabric.MODULES.guiMove.allowCombatInChat.on()) return false;
            } else if (screen instanceof AbstractContainerScreen<?>) {
                if (notInInv.on() && !(VibeFabric.MODULES.guiMove.module.active() && VibeFabric.MODULES.guiMove.allowKillaura.on())) return false;
            } else if (!(VibeFabric.MODULES.guiMove.module.active() && VibeFabric.MODULES.guiMove.allowKillaura.on())) {
                return false;
            }
        }
        return true;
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
        MoveFix.release(OWNER);
    }
}
