package dev.vibe.extension.legacyaiaura;

import dev.vibe.fabric.extension.AuraProvider;
import dev.vibe.fabric.module.CombatSupport;
import dev.vibe.fabric.module.Modules;
import dev.vibe.fabric.module.MovementSupport;
import dev.vibe.aiaura.MouseMath;
import dev.vibe.combat.AuraClickScheduler;
import dev.vibe.combat.RotationMath;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.rotation.MoveFix;
import dev.vibe.input.ClickStats;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Port of Legacy's AIAura and AIAura V2 modules using MouseMath quantized rotations and MoveFix. */
public final class AIAuraModules implements AuraProvider {
    private static final String OWNER_V1 = "aiaura";
    private static final String OWNER_V2 = "aiaura_v2";

    // AIAura
    public final Option v1Reach = Option.decimal("Reach", 3.0, 1.0, 6.5, 0.05);
    public final Option v1BoostClick = Option.decimal("Booster Clicking (x)", 1.0, 0.8, 4.0, 0.05);
    public final Option v1BoostAim = Option.decimal("Booster Aiming (x)", 1.0, 0.8, 4.0, 0.05);
    public final Option v1LockFov = Option.toggle("LockFOV", false);
    public final Module aiAura = Modules.toggle("AIAura", "Combat",
            "Personal neural combat policy trained from your own recorder sessions", false,
            v1Reach, v1BoostClick, v1BoostAim, v1LockFov);

    // AIAura V2
    public final Option v2AttackRange = Option.decimal("Attack Range", 3.0, 1.0, 6.0, 0.05);
    public final Option v2RotationRange = Option.decimal("Rotation Range", 6.0, 3.0, 15.0, 0.1);
    public final Option v2PreSwing = Option.decimal("Pre-Swing", 1.0, 0.0, 2.0, 0.1);
    public final Option v2Aim = Option.choice("Aim", "Yours", "Yours", "Hand");
    public final Option v2Rotation = Option.choice("Rotation", "Silent", "Silent", "Camera");
    public final Option v2Clicking = Option.choice("Clicking", "Learned", "Learned", "CPS");
    public final Option v2Cps = Option.range("CPS", 10.0, 14.0, 1.0, 20.0, 0.5);
    public final Option v2BlockHit = Option.toggle("Block Hit", false);
    public final Option v2HitTiming = Option.range("Hit Timing (%)", 0.0, 5.0, 0.0, 100.0, 1.0);
    public final Option v2Learn = Option.toggle("Learn", true);
    public final Option v2Reaction = Option.number("Reaction (ms)", 175, 0, 500, 5);
    public final Option v2TrackingDelay = Option.number("Tracking Delay (ms)", 50, 0, 400, 5);
    public final Option v2MissRate = Option.number("Miss Rate (%)", 25, 0, 50, 1);
    public final Option v2Fov = Option.number("Field Of View", 170, 30, 360, 5);
    public final Option v2RecordFights = Option.toggle("Record Fights", false);
    public final Module aiAuraV2 = Modules.toggle("AIAura V2", "Combat",
            "Adaptive human-like combat aim and clicking policy", false,
            v2AttackRange, v2RotationRange, v2PreSwing, v2Aim, v2Rotation, v2Clicking, v2Cps,
            v2BlockHit, v2HitTiming, v2Learn, v2Reaction, v2TrackingDelay, v2MissRate, v2Fov, v2RecordFights);

    private final Random random = new Random();
    private final AuraClickScheduler scheduler = new AuraClickScheduler(random);
    private final Map<Integer, Long> noticedAt = new HashMap<>();
    private LivingEntity target;
    private float currentYaw;
    private float currentPitch;
    private float strayX;
    private float strayY;
    private boolean engaged, secondLast;

    @Override public LivingEntity target() { return target; }
    @Override public boolean active() { return aiAura.active() || aiAuraV2.active(); }
    @Override public void disable() {
        aiAura.enabled().set("Off");
        aiAuraV2.enabled().set("Off");
    }

    public void tick(Minecraft client) {
        LocalPlayer p = client.player;
        if (!active() || !MovementSupport.controlling(client) || client.gameMode == null) {
            clear();
            return;
        }
        // The one that was switched on last wins.
        if (aiAura.active() && aiAuraV2.active()) (secondLast ? aiAuraV2 : aiAura).enabled().set("Off");
        boolean v2 = secondLast = aiAuraV2.active();
        String owner = v2 ? OWNER_V2 : OWNER_V1;
        MoveFix.release(v2 ? OWNER_V1 : OWNER_V2);

        double rotRange = v2 ? v2RotationRange.decimal() : Math.max(6.0, v1Reach.decimal() + 2.0);
        double hitRange = v2 ? v2AttackRange.decimal() : v1Reach.decimal();
        double fovLimit = v2 ? v2Fov.number() * 0.5 : 180.0;
        long now = System.nanoTime() / 1_000_000L;

        LivingEntity best = null;
        double bestDist = rotRange * rotRange;
        for (Entity e : client.level.entitiesForRendering()) {
            if (!(e instanceof LivingEntity living) || !VibeFabric.MODULES.targets.canTarget(living)) continue;
            double dSq = p.distanceToSqr(living);
            if (dSq > bestDist) continue;
            Vec3 aim = living.getBoundingBox().getCenter();
            if (!CombatSupport.hasLineOfSight(client.level, p, aim)) continue;
            float yawDiff = Math.abs(RotationMath.difference(CombatSupport.rotationsTo(p.getEyePosition(), aim)[0], p.getYRot()));
            if (yawDiff > fovLimit) continue;
            long firstSeen = noticedAt.computeIfAbsent(living.getId(), id -> now);
            if (v2 && now - firstSeen < v2Reaction.number()) continue;
            bestDist = dSq;
            best = living;
        }
        if (best == null) {
            clear();
            return;
        }
        if (!engaged || target != best) {
            MoveFix.Angles cur = MoveFix.angles(p);
            currentYaw = cur.yaw();
            currentPitch = cur.pitch();
            engaged = true;
            strayX = (random.nextFloat() - 0.5f) * 0.25f;
            strayY = (random.nextFloat() - 0.5f) * 0.2f;
        }
        target = best;
        AABB box = target.getBoundingBox();
        Vec3 point = new Vec3(
                (box.minX + box.maxX) * 0.5 + (box.maxX - box.minX) * strayX * 0.35,
                box.minY + (box.maxY - box.minY) * (0.62 + strayY * 0.25),
                (box.minZ + box.maxZ) * 0.5);
        float[] wanted = CombatSupport.rotationsTo(p.getEyePosition(), point);
        float sens = client.options.sensitivity().get().floatValue();
        float step = MouseMath.step(sens);
        float factor = (float) (v2 ? 0.32 : 0.30 * v1BoostAim.decimal());
        float maxTurn = (float) (v2 ? 26.0 : 24.0 * v1BoostAim.decimal());
        float dy = RotationMath.clamp(RotationMath.difference(wanted[0], currentYaw) * factor, -maxTurn, maxTurn);
        float dp = RotationMath.clamp((wanted[1] - currentPitch) * factor, -maxTurn * 0.7f, maxTurn * 0.7f);
        currentYaw = MouseMath.angle(currentYaw, Math.round(dy / step), sens);
        currentPitch = MouseMath.pitch(currentPitch, Math.round(dp / step), sens);

        if (v2 && v2Rotation.value().equals("Camera") || !v2 && v1LockFov.on()) {
            p.setYRot(currentYaw);
            p.setXRot(currentPitch);
            MoveFix.release(owner);
        } else {
            MoveFix.request(p, owner, 19, currentYaw, currentPitch);
        }

        double dist = CombatSupport.distanceToBox(p, target);
        double swingRange = hitRange + (v2 ? v2PreSwing.decimal() : 0.5);
        if (dist <= swingRange) {
            double minCps = v2 ? v2Cps.lower() : 9.0 * v1BoostClick.decimal();
            double maxCps = v2 ? v2Cps.upper() : 13.0 * v1BoostClick.decimal();
            int clicks = scheduler.poll(now, "Normal", minCps, maxCps, 0, 0, 0, 0);
            for (int i = 0; i < clicks; i++) {
                boolean miss = v2 && random.nextDouble() * 100.0 < v2MissRate.number();
                if (!miss && dist <= hitRange
                        && CombatSupport.rayHitsEntity(p, target, currentYaw, currentPitch, hitRange + 0.3)) {
                    client.gameMode.attack(p, target);
                    strayX = (random.nextFloat() - 0.5f) * 0.35f;
                    strayY = (random.nextFloat() - 0.5f) * 0.25f;
                }
                p.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
                ClickStats.recordLeft();
            }
        }
    }

    public void clear() {
        target = null;
        engaged = false;
        scheduler.reset();
        noticedAt.clear();
        MoveFix.release(OWNER_V1);
        MoveFix.release(OWNER_V2);
    }
}
