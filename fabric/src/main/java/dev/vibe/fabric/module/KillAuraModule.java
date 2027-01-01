package dev.vibe.fabric.module;

import dev.vibe.aiaura.MouseMath;
import dev.vibe.combat.AuraClickScheduler;
import dev.vibe.combat.AuraRotation;
import dev.vibe.combat.HandAim;
import dev.vibe.combat.RotationMath;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.mixin.AttackInputAccess;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.rotation.MoveFix;
import dev.vibe.fabric.screen.ViaFabricProtocols;
import dev.vibe.input.ClickStats;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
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
    public final Option yawAimpoint = Option.choice("Yaw Aimpoint", "Center", "Center", "Closest").when(() -> !customRotation());
    public final Option pitchAimpoint = Option.choice("Pitch Aimpoint", "Center", "Center", "Closest").when(() -> !customRotation());
    public final Option rotationMode = Option.choice("Rotation Mode", "Normal", "Normal", "Acceleration", "Custom");
    public final Option lockView = Option.toggle("Lockview", false);
    public final Option rotationSpeed = Option.range("Rotation Speed", 25.0, 40.0, 1.0, 180.0, 0.5)
            .when(() -> rotationMode.value().equals("Normal"));
    public final Option rotationAcceleration = Option.range("Rotation Acceleration", 2.0, 5.0, 0.25, 40.0, 0.25)
            .when(() -> rotationMode.value().equals("Acceleration"));
    public final Option clickingRange = Option.decimal("Clicking Range", 3.0, 2.5, 7.0, 0.1);
    public final Option clickingMode = Option.choice("Clicking Mode", "Normal", "Normal", "Drag Clicking", "Butterfly", "Cooldown");
    public final Option cooldownStyle = Option.choice("Cooldown Mode", "Basic", "Basic", "Advanced").when(this::cooldownMode);
    public final Option cooldown = Option.range("Cooldown Min/Max", 1, 1, .6, 1.2, .01).when(() -> cooldownMode() && !advanced());
    public final Option reachMedian = Option.decimal("HitReach Median", 3, 0, 6.5, .01).when(this::advanced);
    public final Option reachVariance = Option.decimal("HitReach Variance", .01, 0, 2, .001).when(this::advanced);
    public final Option cooldownMedian = Option.decimal("Cooldown Median", 1, .75, 1.2, .01).when(this::advanced);
    public final Option cooldownVariance = Option.decimal("Cooldown Variance", .001, 0, .1, .001).when(this::advanced);
    public final Option delayMedian = Option.number("Delay Median (ms)", 30, 0, 1500, 1).when(this::advanced);
    public final Option delayVariance = Option.number("Delay Variance (ms²)", 100, 0, 40000, 1).when(this::advanced);
    public final Option smartFail = Option.toggle("SmartFail", false).when(this::advanced);
    public final Option critical = Option.choice("Wait For Critical", "Smart", "Smart", "None", "Always").when(this::cooldownMode);
    public final Option criticalChance = Option.number("Wait For Critical Chance (%)", 100, 0, 100, 1)
            .when(() -> cooldownMode() && !critical.selected("None"));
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

    public final HandOptions hand = new HandOptions(this::customRotation, () -> !cooldownMode());

    public final Module module = Modules.toggle("Killaura", "Combat",
            "Automatically aims and clicks using CPS or attack cooldown timing.", false, options(
            reach, targetAmount, autoblock, onlyRightClick, blockingRange, yawAimpoint, pitchAimpoint,
            rotationMode, lockView, rotationSpeed, rotationAcceleration, clickingRange, clickingMode,
            normalCps, dragCps, dragDuration, dragPause, butterflyCps, cooldownStyle, cooldown, reachMedian, reachVariance,
            cooldownMedian, cooldownVariance, delayMedian, delayVariance, smartFail, critical, criticalChance, cooldownFirstHit,
            notBlockBreaking, aimThroughWalls, piercing, targetMode, maxAngle));

    private Option[] options(Option... own) {
        var all = new ArrayList<>(List.of(own));
        all.addAll(all.indexOf(rotationAcceleration) + 1, hand.options);
        return all.toArray(Option[]::new);
    }

    private final Random random = new Random();
    private final AuraRotation rotation = new AuraRotation();
    private final HandAim handAim = new HandAim(random);
    private final AuraClickScheduler scheduler = new AuraClickScheduler(random);
    private LivingEntity target;
    private boolean initialized;
    private boolean blocking;
    private LocalPlayer blockPlayer;
    private ItemStack blockStack;
    private boolean useInputOwned;
    private boolean rewoundOwned;
    private int rewoundSlot = -1;
    private LivingEntity cooldownTarget;
    private double cooldownThreshold = Double.NaN;
    private double clickRange;
    private long reachRetryAt, readyAt;
    private int criticalRoll;
    private boolean sampledAdvanced, missed, handReady;
    private LocalPlayer lastAttacker;
    private float viewYaw, viewPitch;
    private boolean viewTurns;
    private int lastAttackTick = Integer.MIN_VALUE;

    public LivingEntity target() { return target; }
    public boolean blocking() { return blocking; }

    public boolean pauseInGui(Minecraft client) {
        boolean paused = !VibeFabric.MODULES.guiMove.permitsAura(client.gui.screen());
        if (paused) {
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
        if (cooldownMode() && (!client.isWindowActive() || playing && !client.mouseHandler.isMouseGrabbed()
                || client.getCameraEntity() != p)) {
            clear();
            return;
        }
        // Use the synchronized attribute directly. The mouse-over Reach module
        // modifies entityInteractionRange() and must not add its offset twice.
        double base = p.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ENTITY_INTERACTION_RANGE);
        List<LivingEntity> targets = collectTargets(client, p, base);
        if (targets.isEmpty()) {
            if (advanced() && smartFail.on() && !missed && playing) missEarly(client, p, base + reach.lower());
            clear();
            return;
        }
        missed = false;
        target = targets.getFirst();
        if (!initialized) {
            MoveFix.Angles cur = MoveFix.angles(p);
            rotation.reset(cur.yaw(), cur.pitch());
            initialized = true;
            handReady = false;
        }
        float sensitivity = client.options.sensitivity().get().floatValue();
        if (customRotation()) turnByHand(client, p, sensitivity);
        else {
            handReady = false;
            float[] wanted = CombatSupport.rotationsTo(p.getEyePosition(), aimPoint(p, target));
            boolean accel = rotationMode.value().equals("Acceleration");
            Option speedRange = accel ? rotationAcceleration : rotationSpeed;
            float speed = (float) (speedRange.lower() + random.nextDouble() * Math.max(0.0, speedRange.upper() - speedRange.lower()));
            rotation.advance(wanted[0], wanted[1], speed, accel, sensitivity);
        }
        // In a GUI the view stays still, so Lock View aims silently there.
        boolean lockedView = playing && lockView.on();
        viewTurns = false;
        if (lockedView) {
            MoveFix.discardOwnedState(OWNER);
            // Turn the actual camera before the native attack picks its target.
            viewYaw = p.getYRot();
            viewPitch = p.getXRot();
            p.setYRot(rotation.getYaw());
            p.setXRot(rotation.getPitch());
            viewTurns = true;
            ((AttackInputAccess)client).vibe$pick(1);
        } else if (!MoveFix.request(p, OWNER, 20, rotation.getYaw(), rotation.getPitch())) {
            resetCooldown();
            releaseBlock(true);
            blocking = false;
            return;
        }

        double attackReach = base + reach.lower() + random.nextDouble() * Math.max(0.0, reach.upper() - reach.lower());
        double clickDist = Math.max(attackReach, clickingRange.decimal());
        double dist = CombatSupport.distanceToBox(p, target);
        long now = System.nanoTime() / 1_000_000L;

        boolean legacy = ViaFabricProtocols.isLegacyJavaConnection(p.connection.getConnection());
        boolean rewoundBlock = legacy && autoblock.value().equals("Rewound");
        InteractionHand guardHand = blockHand(p, legacy);
        // The user's held shield takes priority. Let ordinary item use handle its start and release.
        // In particular, never clear the physical right-click or issue an attack during a manual block.
        // In a GUI the right button moves items instead.
        boolean manualShield = playing && !legacy && guardHand != null && (GuiMove.isPhysicallyDown(client.options.keyUse)
                || !useInputOwned && client.options.keyUse.isDown());
        if (manualShield) {
            if (blockPlayer == p && !rewoundOwned) {
                blockPlayer = null;
                blockStack = null;
                useInputOwned = false;
            }
            blocking = p.isUsingItem() && p.getUseItem().is(Items.SHIELD);
            return;
        }
        blocking = playing && !autoblock.value().equals("None") && dist <= blockingRange.decimal()
                && guardHand != null && (!onlyRightClick.on() || GuiMove.isPhysicallyDown(client.options.keyUse));
        boolean realBlock = blocking && !autoblock.value().equals("Fake");
        if (!realBlock || blockPlayer != p || rewoundOwned != rewoundBlock
                || rewoundBlock && rewoundSlot != p.getInventory().getSelectedSlot()
                || !rewoundBlock && blockStack != null && blockStack != p.getUseItem())
            releaseBlock(true);
        if (!rewoundBlock && blockPlayer == p && p.isUsingItem()) {
            boolean clickDue = dist <= clickDist && (cooldownMode()
                    ? cooldownReady(client, p)
                    : scheduler.isDue(now));
            if (clickDue && !VibeFabric.MODULES.targets.waitForShield(target)
                    && !VibeFabric.MODULES.combat.shieldBreaker.busy()
                    && (!legacy || canReachWhileBlocking(client, p))) releaseBlock(false);
            return;
        }

        if (!cooldownMode()) resetCooldown();
        if (dist <= clickDist && (rewoundBlock || !p.isUsingItem())
                && !VibeFabric.MODULES.combat.shieldBreaker.busy()) {
            Option cpsRange = switch (clickingMode.value()) {
                case "Drag Clicking" -> dragCps;
                case "Butterfly" -> butterflyCps;
                default -> normalCps;
            };
            if (!cooldownMode() && handReady && handAim.takeEarlyClick() && !p.isUsingItem() && !attackedThisTick(p)
                    && !CombatSupport.rayHitsEntity(p, target, rotation.getYaw(), rotation.getPitch(), attackReach)) {
                finishClick(p);
                ClickStats.recordLeft();
            }
            if (cooldownMode() || client.hasSingleplayerServer()) {
                clickNative(client, p, now, cpsRange, attackReach, !lockedView);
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
                        if ((!rewoundBlock && p.isUsingItem()) || p.isHandsBusy() || p.cannotAttackWithItem(p.getMainHandItem(), 0)) continue;
                        client.gameMode.attack(p, candidate);
                        markAttack(p);
                        finishClick(p);
                        if (rewoundBlock && blocking) sendRewoundBlock(p);
                        swung = true;
                    }
                    if (swung || !rewoundBlock && dist <= clickingRange.decimal()
                            && !VibeFabric.MODULES.targets.waitForShield(targets.getFirst())) {
                        if (!swung) finishClick(p);
                        ClickStats.recordLeft();
                    }
                }
            }
        } else resetCooldown();
        if (realBlock && rewoundBlock && blockPlayer != p) {
            client.options.keyUse.setDown(true);
            useInputOwned = true;
            client.gameMode.useItem(p, InteractionHand.MAIN_HAND);
            if (!p.isUsingItem()) sendRewoundBlock(p);
            blockPlayer = p;
            blockStack = p.getMainHandItem();
            rewoundOwned = true;
            rewoundSlot = p.getInventory().getSelectedSlot();
        } else if (realBlock && rewoundBlock) {
            client.options.keyUse.setDown(true);
            useInputOwned = true;
        } else if (realBlock && !rewoundBlock && !p.isUsingItem() && !attackedThisTick(p)) {
            client.options.keyUse.setDown(true);
            useInputOwned = true;
            client.gameMode.useItem(p, guardHand);
            if (p.isUsingItem()) {
                blockPlayer = p;
                blockStack = p.getUseItem();
            }
        }
    }

    private static InteractionHand blockHand(LocalPlayer player, boolean legacy) {
        if (legacy)
            return player.getMainHandItem().is(ItemTags.SWORDS) ? InteractionHand.MAIN_HAND : null;
        if (player.getOffhandItem().is(Items.SHIELD)) return InteractionHand.OFF_HAND;
        return player.getMainHandItem().is(Items.SHIELD) ? InteractionHand.MAIN_HAND : null;
    }

    private boolean canReachWhileBlocking(Minecraft client, LocalPlayer player) {
        // A scheduled swing can miss when the target is beyond vanilla reach or the view is
        // still turning. Keep the sword held until a vanilla raycast can actually hit.
        if (lockView.on()) return CombatSupport.hasCurrentAttackTarget(client, target);
        float yaw = player.getYRot(), pitch = player.getXRot();
        try {
            player.setYRot(rotation.getYaw());
            player.setXRot(rotation.getPitch());
            return CombatSupport.hasCurrentAttackTarget(client, target);
        } finally {
            player.setYRot(yaw);
            player.setXRot(pitch);
        }
    }

    private void releaseBlock(boolean restoreInput) {
        var client = Minecraft.getInstance();
        if (useInputOwned) client.options.keyUse.setDown(restoreInput && GuiMove.isPhysicallyDown(client.options.keyUse));
        if (rewoundOwned && client.player == blockPlayer && blockPlayer != null) {
            if (blockPlayer.isUsingItem() && client.gameMode != null) client.gameMode.releaseUsingItem(blockPlayer);
            else blockPlayer.connection.send(new ServerboundPlayerActionPacket(
                    ServerboundPlayerActionPacket.Action.RELEASE_USE_ITEM, BlockPos.ZERO, Direction.DOWN));
        }
        else if (client.player == blockPlayer && blockPlayer != null && blockPlayer.isUsingItem()
                && blockPlayer.getUseItem() == blockStack && client.gameMode != null)
            client.gameMode.releaseUsingItem(blockPlayer);
        blockPlayer = null;
        blockStack = null;
        rewoundOwned = false;
        rewoundSlot = -1;
        if (restoreInput) useInputOwned = false;
    }

    private static void sendRewoundBlock(LocalPlayer player) {
        player.connection.send(new ServerboundUseItemPacket(InteractionHand.MAIN_HAND, 0,
                player.getYRot(), player.getXRot()));
    }

    private boolean cooldownMode() { return clickingMode.value().equals("Cooldown"); }

    /** Complete the click as Minecraft.startAttack does, including 26.4's punch notification. */
    private static void finishClick(LocalPlayer player) {
        player.swing(InteractionHand.MAIN_HAND, player.getMainHandItem().getAttackAnimation(), true);
        player.connection.send(net.minecraft.network.protocol.game.ServerboundPunchPacket.INSTANCE);
    }

    private boolean advanced() { return cooldownMode() && cooldownStyle.value().equals("Advanced"); }
    private boolean customRotation() { return rotationMode.value().equals("Custom"); }

    /** The point that decides whether a target can be seen. Custom rotations pick their own while aiming. */
    private Vec3 aimPoint(LocalPlayer player, LivingEntity entity) {
        boolean custom = customRotation();
        return CombatSupport.aimPoint(player, entity, !custom && yawAimpoint.value().equals("Closest"),
                !custom && pitchAimpoint.value().equals("Closest"));
    }

    private void turnByHand(Minecraft client, LocalPlayer p, float sensitivity) {
        if (!handReady) handAim.reset(rotation.getYaw(), rotation.getPitch());
        handReady = true;
        var eyes = p.getEyePosition();
        var box = target.getBoundingBox();
        boolean hitSoon = cooldownMode() ? p.getAttackStrengthScale(2) >= .9 : scheduler.isDue(System.nanoTime() / 1_000_000L + 75);
        handAim.advance(hand.profile(), target, new HandAim.Scene(eyes.x, eyes.y, eyes.z, box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ,
                        target.getX() - target.xo, target.getY() - target.yo, target.getZ() - target.zo, !target.onGround()),
                (x, y, z) -> aimThroughWalls.on() || CombatSupport.hasLineOfSight(client.level, p, new Vec3(x, y, z)),
                MouseMath.step(sensitivity), 50, hitSoon);
        String axis = hand.axis.value();
        rotation.turnTo(axis.equals("Only Pitch") ? p.getYRot() : handAim.yaw(), axis.equals("Only Yaw") ? p.getXRot() : handAim.pitch(), sensitivity);
    }

    private void resetCooldown() {
        cooldownThreshold = Double.NaN;
        cooldownTarget = null;
    }

    private double normal(Option median, Option variance) {
        return Math.clamp(median.decimal() + random.nextGaussian() * Math.sqrt(variance.decimal()), median.minimum(), median.maximum());
    }

    private void sampleReach(long now) {
        clickRange = normal(reachMedian, reachVariance);
        reachRetryAt = now + 250;
    }

    private void sampleClick(long now) {
        sampledAdvanced = advanced();
        if (sampledAdvanced) sampleReach(now);
        cooldownThreshold = sampledAdvanced ? normal(cooldownMedian, cooldownVariance)
                : cooldown.lower() + random.nextDouble() * (cooldown.upper() - cooldown.lower());
        // Keep the roll for this attack through all cooldown and critical waiting ticks.
        criticalRoll = random.nextInt(100);
    }

    String criticalModeFor(int roll) { return roll < criticalChance.number() ? critical.value() : "None"; }

    private boolean cooldownReady(Minecraft client, LocalPlayer player) {
        long now = System.nanoTime() / 1_000_000L;
        if (Double.isNaN(cooldownThreshold) || sampledAdvanced != advanced()) sampleClick(now);
        var clicker = VibeFabric.MODULES.combat.leftClicker;
        boolean first = target != cooldownTarget && cooldownFirstHit.on();
        double charge = player.getAttackStrengthScale(.5f), wait = 0;
        if (advanced()) {
            if (now < readyAt) return false;
            double distance = CombatSupport.distanceToBox(player, target);
            // A short random roll must not hold the next attempt indefinitely.
            if (distance > clickRange && reachVariance.decimal() > 0 && now >= reachRetryAt) sampleReach(now);
            if (distance > clickRange) return false;
            var server = clicker.charge(client, now, cooldownThreshold);
            if (server == null || !server.ready() && !first) return false;
            charge = server.progress();
            wait = first ? 0 : server.remaining();
        } else if (!CombatSupport.attackChargeReady(player, cooldownThreshold) && !first) return false;
        String mode = criticalModeFor(criticalRoll);
        return !clicker.endSprint(client, mode, wait) && !ClickerCriticals.waiting(client, mode, charge, wait);
    }

    /** SmartFail swings once at a target that is still coming closer, like a player who clicked too early. */
    private void missEarly(Minecraft client, LocalPlayer player, double attackReach) {
        long now = System.nanoTime() / 1_000_000L;
        if (now < readyAt || client.missTime > 0 || player.isUsingItem() || player.isHandsBusy() || client.hitResult == null
                || client.hitResult.getType() != HitResult.Type.MISS || VibeFabric.MODULES.combat.shieldBreaker.busy()) return;
        var charge = VibeFabric.MODULES.combat.leftClicker.charge(client, now, cooldownMedian.decimal());
        if (charge == null || !charge.ready()) return;
        for (Entity entity : client.level.entitiesForRendering()) {
            if (!(entity instanceof LivingEntity living) || CombatSupport.distanceToBox(player, living) > 6
                    || !withinAngle(player, living) || !LeftClickerModule.closing(player, living, attackReach)) continue;
            ((AttackInputAccess)client).vibe$startAttack();
            ClickStats.recordLeft();
            missed = true;
            return;
        }
    }

    private boolean withinAngle(LocalPlayer player, LivingEntity entity) {
        return Math.abs(RotationMath.difference(CombatSupport.rotationsTo(player.getEyePosition(), aimPoint(player, entity))[0],
                player.getYRot())) <= maxAngle.number();
    }

    private boolean attackedThisTick(LocalPlayer player) {
        return lastAttacker == player && lastAttackTick == player.tickCount;
    }

    private void markAttack(LocalPlayer player) {
        lastAttacker = player;
        lastAttackTick = player.tickCount;
    }

    private void clickNative(Minecraft client, LocalPlayer player, long now, Option cpsRange, double attackReach, boolean restoreView) {
        float yaw = player.getYRot(), pitch = player.getXRot();
        var previousHit = client.hitResult;
        var previousPick = client.crosshairPickEntity;
        int missTime = client.missTime;
        boolean inGui = client.gui.screen() != null;
        try {
            // Minecraft blocks clicks for as long as a screen is open. GUI Move has already allowed this one.
            if (inGui) client.missTime = 0;
            if (restoreView) {
                player.setYRot(rotation.getYaw());
                player.setXRot(rotation.getPitch());
                ((AttackInputAccess)client).vibe$pick(1);
            }
            boolean extendedHit = CombatSupport.distanceToBox(player, target) <= attackReach
                    && CombatSupport.rayHitsEntity(player, target, rotation.getYaw(), rotation.getPitch(), attackReach + .35)
                    && (aimThroughWalls.on() || CombatSupport.hasLineOfSight(client.level, player, aimPoint(player, target)));
            boolean nativeHit = client.hitResult instanceof EntityHitResult hit && hit.getEntity() == target
                    && CombatSupport.hasCurrentAttackTarget(client, target);
            if (!client.isWindowActive() || client.missTime > 0 || player.isUsingItem() && !rewoundOwned || player.isHandsBusy()
                    || VibeFabric.MODULES.targets.waitForShield(target)
                    || player.cannotAttackWithItem(player.getMainHandItem(), 0)
                    || !(nativeHit || extendedHit)) {
                cooldownTarget = null;
                return;
            }
            if (cooldownMode()) {
                if (attackedThisTick(player) || !cooldownReady(client, player)) return;
                cooldownTarget = target;
                cooldownThreshold = Double.NaN;
                if (advanced()) readyAt = System.nanoTime() / 1_000_000L + Math.round(normal(delayMedian, delayVariance));
            } else if (scheduler.poll(now, clickingMode.value(), cpsRange.lower(), cpsRange.upper(),
                    dragDuration.lower(), dragDuration.upper(), dragPause.lower(), dragPause.upper()) == 0) return;
            if (nativeHit) ((AttackInputAccess)client).vibe$startAttack();
            else {
                client.gameMode.attack(player, target);
                finishClick(player);
            }
            markAttack(player);
            if (rewoundOwned) sendRewoundBlock(player);
            ClickStats.recordLeft();
        } finally {
            if (inGui) client.missTime = missTime;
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
        double selectionRange = Math.max(base + reach.upper(), clickingRange.decimal());
        if (!autoblock.value().equals("None") && !autoblock.value().equals("Hypixel")
                && ViaFabricProtocols.isLegacyJavaConnection(p.connection.getConnection()) && p.getMainHandItem().is(ItemTags.SWORDS))
            selectionRange = Math.max(selectionRange, blockingRange.decimal());
        double maxDist = selectionRange + 0.5;
        List<LivingEntity> list = new ArrayList<>();
        for (Entity e : client.level.entitiesForRendering()) {
            if (!(e instanceof LivingEntity living) || !VibeFabric.MODULES.targets.canTarget(living)) continue;
            if (CombatSupport.distanceToBox(p, living) > maxDist) continue;
            if (!aimThroughWalls.on() && !CombatSupport.hasLineOfSight(client.level, p, aimPoint(p, living))) continue;
            if (!withinAngle(p, living)) continue;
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

    /** Lock View turns the player once per tick. The camera covers the same way in every frame, and the mouse still counts.
     *  @param shown where the player looks, which includes what the mouse did since the tick */
    public float viewYaw(float shown, float partial) {
        return viewTurns ? shown - RotationMath.difference(rotation.getYaw(), viewYaw) * (1 - partial) : shown;
    }
    public float viewPitch(float shown, float partial) {
        return viewTurns ? Math.clamp(shown - (rotation.getPitch() - viewPitch) * (1 - partial), -90, 90) : shown;
    }

    public void clear() {
        viewTurns = false;
        releaseBlock(true);
        target = null;
        initialized = false;
        blocking = false;
        scheduler.reset();
        resetCooldown();
        if (customRotation()) MoveFix.release(OWNER, hand.returnSpeed.number());
        else MoveFix.release(OWNER);
    }
}
