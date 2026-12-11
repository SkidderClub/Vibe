package dev.vibe.fabric.module;

import dev.vibe.combat.RotationMath;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.rotation.MoveFix;
import dev.vibe.inventory.ItemSwitching;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.hurtingprojectile.LargeFireball;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEgg;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Port of Legacy's AntiFireball, BowAimbot, ProjectileAura, ProjectileDodge, and PearlCatcher. */
public final class ProjectileCombatModules {
    private static final String OWNER_FIREBALL = "antifireball";
    private static final String OWNER_BOW = "bowaimbot";
    private static final String OWNER_PROJ_AURA = "projectileaura";
    private static final String OWNER_PEARL = "pearlcatcher";

    // Anti Fireball
    public final Option fbRange = Option.decimal("Range", 3.0, 1.0, 3.0, 0.1);
    public final Option fbRotSpeed = Option.number("Rotation Speed", 90, 5, 180, 1);
    public final Option fbCooldown = Option.number("Attack Delay (ms)", 200, 100, 1000, 10);
    public final Module antiFireball = Modules.toggle("Anti Fireball", "Combat",
            "Deflect approaching fireballs with native attacks and MoveFix rotations", false,
            fbRange, fbRotSpeed, fbCooldown);

    // Bow Aimbot
    public final Option bowRange = Option.number("Range", 64, 8, 96, 2);
    public final Option bowFov = Option.number("FOV", 100, 10, 360, 5);
    public final Option bowYawSpeed = Option.number("Horizontal Rotation Speed", 35, 1, 180, 1);
    public final Option bowPitchSpeed = Option.number("Vertical Rotation Speed", 25, 1, 180, 1);
    public final Option bowPrediction = Option.toggle("Movement Prediction", true);
    public final Module bowAimbot = Modules.toggle("Bow Aimbot", "Combat",
            "Predict arrow drop and target movement; find an unobstructed body aimpoint", false,
            bowRange, bowFov, bowYawSpeed, bowPitchSpeed, bowPrediction);

    // Projectile Aura
    public final Option projActivation = Option.choice("Activation Mode", "Always",
            "Always", "Only While Killaura", "Only While AIAura");
    public final Option projModes = Option.multi("Modes",
            List.of("Snowball", "Eggs", "Rod"), List.of("Snowball", "Eggs", "Rod"));
    public final ItemSwitching projSwitching;
    public final Option projDistance = Option.range("Distance", 3.0, 10.0, 0.0, 24.0, 0.1);
    public final Option projFov = Option.number("FOV", 180, 0, 180, 1);
    public final Option projDelay = Option.number("Delay (ms)", 500, 0, 3000, 10);
    public final Option projRotSpeed = Option.number("Rotation Speed", 45, 1, 180, 1)
            .when(() -> projActivation.value().equals("Always"));
    public final Module projectileAura;

    // Projectile Dodge
    public final Option dodgeAssist = Option.toggle("Movement Assistance", true);
    public final Option dodgeRespect = Option.toggle("Respect Movement Input", false);
    public final Option dodgeRotate = Option.toggle("Allow Rotation Change", false);
    public final Option dodgeJump = Option.toggle("Allow Jump", true).when(dodgeRotate::on);
    public final Option dodgeTicks = Option.number("Prediction Ticks", 80, 5, 100, 1);
    public final Option dodgeRange = Option.number("Range", 32, 6, 96, 1);
    public final Option dodgePreview = Option.toggle("Preview", true);
    public final Module projectileDodge = Modules.toggle("Projectile Dodge", "Combat",
            "Evade incoming projectiles using trajectory danger zones and supported escape paths", false,
            dodgeAssist, dodgeRespect, dodgeRotate, dodgeJump, dodgeTicks, dodgeRange, dodgePreview);

    // Pearl Catcher
    public final Option pearlDelay = Option.number("Delay (ms)", 150, 0, 2000, 10);
    public final Option pearlRotSpeed = Option.number("Rotation Speed", 40, 1, 180, 1);
    public final Option pearlRange = Option.number("Range", 64, 8, 96, 1);
    public final ItemSwitching pearlSwitching;
    public final Option pearlPreview = Option.toggle("Landing Preview", true);
    public final Module pearlCatcher;

    private long nextFireballMs;
    private long nextProjectileMs;
    private int nextProjIndex;
    private final Set<Integer> seenPearls = new HashSet<>();
    private ClientLevel pearlWorld;
    private ThrownEnderpearl trackedPearl;
    private long pearlDetectedMs;
    private Vec3 pearlLanding;
    private Vec3 dodgeEscapeDir;
    private List<Vec3> dodgePath = List.of();

    public ProjectileCombatModules() {
        List<Option> projOpts = new ArrayList<>(List.of(projActivation, projModes));
        projSwitching = new ItemSwitching(s -> projOpts.add(Option.legacy(s)), "Basic");
        projOpts.addAll(List.of(projDistance, projFov, projDelay, projRotSpeed));
        projectileAura = Modules.toggle("Projectile Aura", "Combat",
                "Predict and throw snowballs, eggs and fishing hooks using MoveFix", false,
                projOpts.toArray(Option[]::new));

        List<Option> pearlOpts = new ArrayList<>(List.of(pearlDelay, pearlRotSpeed, pearlRange));
        pearlSwitching = new ItemSwitching(s -> pearlOpts.add(Option.legacy(s)), "Silent");
        pearlOpts.add(pearlPreview);
        pearlCatcher = Modules.toggle("Pearl Catcher", "Combat",
                "Predict another player's pearl landing and send your own pearl there", false,
                pearlOpts.toArray(Option[]::new));
    }

    public boolean dodging() { return dodgeEscapeDir != null; }

    public void tick(Minecraft client) {
        tickAntiFireball(client);
        tickBowAimbot(client);
        tickProjectileAura(client);
        tickPearlCatcher(client);
        tickProjectileDodge(client);
    }

    public void input(LocalPlayer player) {
        if (!projectileDodge.active() || !dodgeAssist.on() || dodgeEscapeDir == null) return;
        Input keys = player.input.keyPresses;
        if (dodgeRespect.on() && (keys.forward() || keys.backward() || keys.left() || keys.right())) return;
        double yaw = Math.toRadians(player.getYRot());
        double fwd = -Math.sin(yaw) * dodgeEscapeDir.x + Math.cos(yaw) * dodgeEscapeDir.z;
        double str = Math.cos(yaw) * dodgeEscapeDir.x + Math.sin(yaw) * dodgeEscapeDir.z;
        player.input.keyPresses = new Input(fwd > 0.25, fwd < -0.25, str > 0.25, str < -0.25,
                keys.jump() || dodgeJump.on() && dodgeRotate.on() && player.onGround(), keys.shift(), keys.sprint());
    }

    public void render() {
        if (pearlCatcher.active() && pearlPreview.on() && pearlLanding != null) {
            AABB box = new AABB(pearlLanding.x - 0.3, pearlLanding.y + 0.02, pearlLanding.z - 0.3,
                    pearlLanding.x + 0.3, pearlLanding.y + 0.06, pearlLanding.z + 0.3);
            Gizmos.cuboid(box, GizmoStyle.stroke(0xDD7DDFFF, 1.5f));
        }
        if (projectileDodge.active() && dodgePreview.on() && dodgePath.size() >= 2) {
            for (int i = 1; i < dodgePath.size(); i++) {
                Gizmos.line(dodgePath.get(i - 1), dodgePath.get(i), 0xDD40FF90, 2.0f);
            }
        }
    }

    private void tickAntiFireball(Minecraft client) {
        LocalPlayer p = client.player;
        if (!antiFireball.active() || !MovementSupport.controlling(client) || client.gameMode == null || p.isUsingItem()) {
            MoveFix.release(OWNER_FIREBALL);
            return;
        }
        double maxSq = fbRange.decimal() * fbRange.decimal();
        Vec3 eye = p.getEyePosition();
        LargeFireball threat = null;
        double nearest = maxSq;
        for (Entity e : client.level.entitiesForRendering()) {
            if (!(e instanceof LargeFireball fb) || !fb.isAlive()) continue;
            Vec3 r = fb.position().subtract(eye);
            Vec3 v = fb.getDeltaMovement().subtract(p.getDeltaMovement());
            double dSq = r.lengthSqr(), vv = v.lengthSqr();
            double t = vv < 1e-6 ? -1 : -r.dot(v) / vv;
            if (dSq > nearest || t < 0 || t > 20 || r.add(v.scale(t)).length() > 1.7) continue;
            if (!CombatSupport.hasLineOfSight(client.level, p, fb.position())) continue;
            nearest = dSq;
            threat = fb;
        }
        if (threat == null) {
            MoveFix.release(OWNER_FIREBALL);
            return;
        }
        float[] wanted = CombatSupport.rotationsTo(eye, threat.getBoundingBox().getCenter());
        MoveFix.Angles cur = MoveFix.angles(p);
        float speed = fbRotSpeed.number();
        float yaw = cur.yaw() + RotationMath.clamp(RotationMath.difference(wanted[0], cur.yaw()), -speed, speed);
        float pitch = cur.pitch() + RotationMath.clamp(wanted[1] - cur.pitch(), -speed, speed);
        MoveFix.request(p, OWNER_FIREBALL, 30, yaw, pitch);
        long now = System.nanoTime() / 1_000_000L;
        if (now >= nextFireballMs && CombatSupport.rayHitsEntity(p, threat, yaw, pitch, fbRange.decimal() + 0.5)) {
            client.gameMode.attack(p, threat);
            p.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
            nextFireballMs = now + fbCooldown.number();
        }
    }

    private void tickBowAimbot(Minecraft client) {
        LocalPlayer p = client.player;
        if (!bowAimbot.active() || !MovementSupport.controlling(client)
                || !(p.getMainHandItem().getItem() instanceof BowItem) || !p.isUsingItem()) {
            MoveFix.release(OWNER_BOW);
            return;
        }
        int used = p.getTicksUsingItem();
        double draw = used / 20.0;
        double pull = Math.min(1.0, (draw * draw + 2.0 * draw) / 3.0);
        double speed = pull * 3.0;
        if (speed < 0.3) return;
        LivingEntity best = null;
        double bestDist = bowRange.number() * bowRange.number();
        for (Entity e : client.level.entitiesForRendering()) {
            if (!(e instanceof LivingEntity living) || !VibeFabric.MODULES.targets.canTarget(living)) continue;
            double dSq = p.distanceToSqr(living);
            if (dSq > bestDist) continue;
            float yaw = CombatSupport.rotationsTo(p.getEyePosition(), living.getBoundingBox().getCenter())[0];
            if (Math.abs(RotationMath.difference(yaw, p.getYRot())) > bowFov.number() * 0.5f) continue;
            if (!CombatSupport.hasLineOfSight(client.level, p, living.getBoundingBox().getCenter())) continue;
            bestDist = dSq;
            best = living;
        }
        if (best == null) {
            MoveFix.release(OWNER_BOW);
            return;
        }
        Vec3 targetPos = best.getBoundingBox().getCenter();
        if (bowPrediction.on()) {
            double flightTicks = p.distanceTo(best) / Math.max(0.5, speed);
            targetPos = targetPos.add(best.getDeltaMovement().scale(flightTicks));
        }
        float[] shot = solveBallistic(p.getEyePosition(), targetPos, speed, 0.05);
        if (shot == null) return;
        float yaw = p.getYRot() + RotationMath.clamp(RotationMath.difference(shot[0], p.getYRot()), -bowYawSpeed.number(), bowYawSpeed.number());
        float pitch = RotationMath.clamp(p.getXRot() + RotationMath.clamp(shot[1] - p.getXRot(), -bowPitchSpeed.number(), bowPitchSpeed.number()), -90f, 90f);
        p.setYRot(yaw);
        p.setXRot(pitch);
        MoveFix.request(p, OWNER_BOW, 25, yaw, pitch);
    }

    private void tickProjectileAura(Minecraft client) {
        LocalPlayer p = client.player;
        if (!projectileAura.active() || !MovementSupport.controlling(client) || client.gameMode == null || p.isUsingItem()) {
            MoveFix.release(OWNER_PROJ_AURA);
            return;
        }
        String act = projActivation.value();
        if ("Only While Killaura".equals(act) && !VibeFabric.MODULES.combat.killAura.module.active()) return;
        if ("Only While AIAura".equals(act) && !VibeFabric.MODULES.combat.aiAura.active()) return;
        long now = System.nanoTime() / 1_000_000L;
        if (now < nextProjectileMs) return;

        int slot = findProjectileSlot(p);
        if (slot < 0) {
            MoveFix.release(OWNER_PROJ_AURA);
            return;
        }
        LivingEntity target = null;
        double minSq = projDistance.lower() * projDistance.lower();
        double maxSq = projDistance.upper() * projDistance.upper();
        double best = maxSq;
        for (Entity e : client.level.entitiesForRendering()) {
            if (!(e instanceof LivingEntity living) || !VibeFabric.MODULES.targets.canTarget(living)) continue;
            double dSq = p.distanceToSqr(living);
            if (dSq < minSq || dSq > best) continue;
            float yaw = CombatSupport.rotationsTo(p.getEyePosition(), living.getBoundingBox().getCenter())[0];
            if (Math.abs(RotationMath.difference(yaw, p.getYRot())) > projFov.number() * 0.5f) continue;
            if (!CombatSupport.hasLineOfSight(client.level, p, living.getBoundingBox().getCenter())) continue;
            best = dSq;
            target = living;
        }
        if (target == null) {
            MoveFix.release(OWNER_PROJ_AURA);
            return;
        }
        double flightTicks = p.distanceTo(target) / 1.5;
        Vec3 aim = target.getBoundingBox().getCenter().add(target.getDeltaMovement().scale(flightTicks));
        float[] shot = solveBallistic(p.getEyePosition(), aim, 1.5, 0.03);
        if (shot == null) return;
        MoveFix.Angles cur = MoveFix.angles(p);
        float speed = projRotSpeed.number();
        float yaw = cur.yaw() + RotationMath.clamp(RotationMath.difference(shot[0], cur.yaw()), -speed, speed);
        float pitch = cur.pitch() + RotationMath.clamp(shot[1] - cur.pitch(), -speed, speed);
        MoveFix.request(p, OWNER_PROJ_AURA, 22, yaw, pitch);
        if (Math.abs(RotationMath.difference(shot[0], yaw)) <= 3f && Math.abs(shot[1] - pitch) <= 3f) {
            try (var lease = HotbarSwitches.acquire(client, projSwitching, slot)) {
                if (lease != null && lease.valid()) {
                    lease.perform(() -> client.gameMode.useItem(p, InteractionHand.MAIN_HAND));
                    nextProjectileMs = now + projDelay.number();
                    nextProjIndex = (nextProjIndex + 1) % 3;
                }
            }
            MoveFix.release(OWNER_PROJ_AURA);
        }
    }

    private int findProjectileSlot(LocalPlayer p) {
        Item[] items = {Items.SNOWBALL, Items.EGG, Items.FISHING_ROD};
        String[] labels = {"Snowball", "Eggs", "Rod"};
        for (int off = 0; off < 3; off++) {
            int idx = (nextProjIndex + off) % 3;
            if (!projModes.selected(labels[idx])) continue;
            for (int slot = 0; slot < 9; slot++) {
                ItemStack stack = p.getInventory().getItem(slot);
                if (!stack.isEmpty() && stack.is(items[idx])) return slot;
            }
        }
        return -1;
    }

    private void tickPearlCatcher(Minecraft client) {
        if (pearlWorld != client.level) {
            seenPearls.clear();
            trackedPearl = null;
            pearlLanding = null;
            pearlWorld = client.level;
        }
        LocalPlayer p = client.player;
        if (!pearlCatcher.active() || !MovementSupport.controlling(client) || client.gameMode == null || p.isUsingItem()) {
            pearlLanding = null;
            MoveFix.release(OWNER_PEARL);
            return;
        }
        long now = System.nanoTime() / 1_000_000L;
        if (trackedPearl != null && (!trackedPearl.isAlive() || now - pearlDetectedMs > 5000)) {
            trackedPearl = null;
            pearlLanding = null;
        }
        if (trackedPearl == null) {
            double maxSq = pearlRange.number() * pearlRange.number();
            for (Entity e : client.level.entitiesForRendering()) {
                if (!(e instanceof ThrownEnderpearl pearl) || !pearl.isAlive() || pearl.tickCount > 8) continue;
                if (seenPearls.contains(pearl.getId()) || p.distanceToSqr(pearl) > maxSq) continue;
                seenPearls.add(pearl.getId());
                if (pearl.getOwner() == p) continue;
                trackedPearl = pearl;
                pearlDetectedMs = now;
                break;
            }
        }
        if (trackedPearl == null) {
            MoveFix.release(OWNER_PEARL);
            return;
        }
        pearlLanding = simulateLanding(client.level, trackedPearl, 100);
        if (pearlLanding == null || now - pearlDetectedMs < pearlDelay.number()) return;
        int pearlSlot = -1;
        for (int s = 0; s < 9; s++) {
            if (p.getInventory().getItem(s).is(Items.ENDER_PEARL)) {
                pearlSlot = s;
                break;
            }
        }
        if (pearlSlot < 0) return;
        float[] shot = solveBallistic(p.getEyePosition(), pearlLanding, 1.5, 0.03);
        if (shot == null) return;
        MoveFix.Angles cur = MoveFix.angles(p);
        float speed = pearlRotSpeed.number();
        float yaw = cur.yaw() + RotationMath.clamp(RotationMath.difference(shot[0], cur.yaw()), -speed, speed);
        float pitch = cur.pitch() + RotationMath.clamp(shot[1] - cur.pitch(), -speed, speed);
        MoveFix.request(p, OWNER_PEARL, 28, yaw, pitch);
        if (Math.abs(RotationMath.difference(shot[0], yaw)) <= 2f && Math.abs(shot[1] - pitch) <= 2f) {
            try (var lease = HotbarSwitches.acquire(client, pearlSwitching, pearlSlot)) {
                if (lease != null && lease.valid()) {
                    lease.perform(() -> client.gameMode.useItem(p, InteractionHand.MAIN_HAND));
                }
            }
            trackedPearl = null;
            pearlLanding = null;
            MoveFix.release(OWNER_PEARL);
        }
    }

    private void tickProjectileDodge(Minecraft client) {
        dodgeEscapeDir = null;
        dodgePath = List.of();
        LocalPlayer p = client.player;
        if (!projectileDodge.active() || !MovementSupport.controlling(client)
                || p.onClimbable() || MovementSupport.inLiquid(p) || p.isUsingItem()) return;
        double maxSq = dodgeRange.number() * dodgeRange.number();
        int maxTicks = dodgeTicks.number();
        AABB dangerBox = p.getBoundingBox().inflate(0.85);
        for (Entity e : client.level.entitiesForRendering()) {
            if (!(e instanceof AbstractArrow || e instanceof Snowball || e instanceof ThrownEgg)) continue;
            if (!e.isAlive() || p.distanceToSqr(e) > maxSq) continue;
            if (e instanceof Projectile proj && proj.getOwner() == p) continue;
            Vec3 vel = e.getDeltaMovement();
            if (vel.lengthSqr() < 0.02) continue;
            Vec3 pos = e.position();
            double gravity = e instanceof AbstractArrow ? 0.05 : 0.03;
            for (int t = 0; t < maxTicks; t++) {
                Vec3 next = pos.add(vel);
                if (dangerBox.contains(next) || dangerBox.clip(pos, next).isPresent()) {
                    Vec3 perp = new Vec3(-vel.z, 0, vel.x);
                    if (perp.lengthSqr() < 1e-4) perp = new Vec3(1, 0, 0);
                    else perp = perp.normalize();
                    Vec3 alt = perp.scale(-1);
                    Vec3 chosen = isEscapeClear(client.level, p, perp) ? perp
                            : isEscapeClear(client.level, p, alt) ? alt : null;
                    if (chosen != null) {
                        dodgeEscapeDir = chosen;
                        dodgePath = List.of(p.position().add(0, 0.1, 0), p.position().add(chosen.scale(2.0)).add(0, 0.1, 0));
                    }
                    return;
                }
                pos = next;
                vel = new Vec3(vel.x * 0.99, vel.y * 0.99 - gravity, vel.z * 0.99);
            }
        }
    }

    private static boolean isEscapeClear(ClientLevel level, LocalPlayer p, Vec3 dir) {
        AABB dest = p.getBoundingBox().move(dir.x * 1.4, 0, dir.z * 1.4);
        return level.noBlockCollision(p, dest) && !level.noBlockCollision(p, dest.expandTowards(0, -1.5, 0));
    }

    private static Vec3 simulateLanding(ClientLevel level, Entity projectile, int maxTicks) {
        Vec3 pos = projectile.position();
        Vec3 vel = projectile.getDeltaMovement();
        for (int i = 0; i < maxTicks; i++) {
            Vec3 next = pos.add(vel);
            HitResult hit = level.clip(new ClipContext(pos, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, projectile));
            if (hit.getType() == HitResult.Type.BLOCK) return hit.getLocation();
            pos = next;
            vel = new Vec3(vel.x * 0.99, vel.y * 0.99 - 0.03, vel.z * 0.99);
        }
        return null;
    }

    private static float[] solveBallistic(Vec3 origin, Vec3 target, double speed, double gravity) {
        double dx = target.x - origin.x;
        double dy = target.y - origin.y;
        double dz = target.z - origin.z;
        double horiz = Math.hypot(dx, dz);
        if (horiz < 1e-4) return null;
        double v2 = speed * speed;
        double disc = v2 * v2 - gravity * (gravity * horiz * horiz + 2.0 * dy * v2);
        if (disc < 0) return CombatSupport.rotationsTo(origin, target);
        double pitchRad = -Math.atan((v2 - Math.sqrt(disc)) / (gravity * horiz));
        float yaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90f;
        float pitch = RotationMath.clamp((float) Math.toDegrees(pitchRad), -90f, 90f);
        return new float[]{yaw, pitch};
    }
}
