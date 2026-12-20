package dev.vibe.fabric.module;

import dev.vibe.fabric.VibeFabric;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/** Read-only melee diagnostics from vanilla client state and, when available, the integrated server. */
public final class LocalHitDebug {
    public enum Input { MANUAL, LEFT_CLICKER, UNATTRIBUTED }

    private static final long RESPONSE_NANOS = 1_000_000_000L;
    private final Map<LivingEntity, Float> reportedHealth = new IdentityHashMap<>();
    private final Map<LivingEntity, RemoteHit> pending = new IdentityHashMap<>();
    private volatile IntegratedServer server;
    private ClientLevel level;
    private InputAttempt input;
    private ServerHit serverHit;
    private long nextHit;

    void update(Minecraft client, boolean enabled) {
        var current = enabled ? client.level : null;
        if (level != current) {
            pending.values().forEach(hit -> logResponse(hit, "world_changed"));
            pending.clear();
            reportedHealth.clear();
            level = current;
        }
        server = current == null ? null : client.getSingleplayerServer();
        if (level == null || server != null) return;
        reportedHealth.keySet().removeIf(Entity::isRemoved);
        long now = System.nanoTime();
        pending.values().removeIf(hit -> {
            if (now - hit.started < RESPONSE_NANOS) return false;
            logResponse(hit, "window_ended");
            return true;
        });
    }

    public boolean withInput(Minecraft client, Input origin, BooleanSupplier action) {
        if (!tracingClientHit(client)) return action.getAsBoolean();
        var previous = input;
        var attempt = new InputAttempt(origin);
        input = attempt;
        String hitType = hitType(client);
        int missTime = client.missTime;
        try {
            return action.getAsBoolean();
        } finally {
            input = previous;
            if (origin == Input.MANUAL && !attempt.recordedHit) {
                VibeFabric.LOGGER.info("[HitDebug] input=MANUAL event=no_living_target_attack raycast={} missTime={}",
                        hitType, missTime);
            }
        }
    }

    boolean tracingClientHit(Minecraft client) {
        return level != null && level == client.level;
    }

    public void manualPress(Minecraft client, String device) {
        if (!tracingClientHit(client) || client.player == null || client.gui.screen() != null
                || !client.mouseHandler.isMouseGrabbed()) return;
        VibeFabric.LOGGER.info("[HitDebug] input=MANUAL event=press device={} raycast={} missTime={} usingItem={}",
                device, hitType(client), client.missTime, client.player.isUsingItem());
    }

    private static String hitType(Minecraft client) {
        return client.hitResult == null ? "NONE" : client.hitResult.getType().name();
    }

    void clientAttack(LocalPlayer player, LivingEntity target, double estimate, double tps, int missTime) {
        Input source = input == null ? Input.UNATTRIBUTED : input.origin;
        if (input != null) input.recordedHit = true;
        long hitId = ++nextHit;
        Float hp = server == null ? reportedHealth.get(target) : Float.valueOf(target.getHealth());
        if (server == null) {
            var old = pending.put(target, new RemoteHit(hitId, target.getId(), hp));
            if (old != null) logResponse(old, "next_attempt");
        }
        double charge = player.getAttackStrengthScale(.5f);
        VibeFabric.LOGGER.info(String.format(Locale.ROOT,
                "[HitDebug] attempt=%d scope=%s input=%s target=%d weapon=%s charge=%.3f estimatedCharge=%.3f estimatedTps=%.2f "
                        + "criticalEligible=%s onGround=%s sprinting=%s fallDistance=%.3f missTime=%d "
                        + "targetHpBefore=%s",
                hitId, server == null ? "remote" : "local", source, target.getId(),
                BuiltInRegistries.ITEM.getKey(player.getMainHandItem().getItem()),
                charge, estimate, tps, ClickerCriticals.criticalNow(player, charge), player.onGround(),
                player.isSprinting(), player.fallDistance, missTime, health(hp)));
    }

    private static final class InputAttempt {
        final Input origin;
        boolean recordedHit;

        InputAttempt(Input origin) { this.origin = origin; }
    }

    public void reportedHealth(Minecraft client, int entityId, float hp) {
        if (!observingRemote(client) || !Float.isFinite(hp)
                || !(level.getEntity(entityId) instanceof LivingEntity entity)) return;
        reportedHealth.put(entity, hp);
        var hit = pending.get(entity);
        if (hit != null) hit.after = hp;
    }

    public void remoteDamage(Minecraft client, int entityId, int causeId, int directId) {
        var hit = remoteHit(client, entityId);
        if (hit == null || client.player == null) return;
        int playerId = client.player.getId();
        if (causeId == playerId && directId == playerId) hit.ourMeleeEvent = true;
        else hit.otherDamageEvent = true;
    }

    public void remoteCritical(Minecraft client, int entityId) {
        var hit = remoteHit(client, entityId);
        if (hit != null) hit.criticalAnimation = true;
    }

    private boolean observingRemote(Minecraft client) {
        return server == null && level != null && level == client.level;
    }

    private RemoteHit remoteHit(Minecraft client, int entityId) {
        if (!observingRemote(client) || !(level.getEntity(entityId) instanceof LivingEntity entity)) return null;
        return pending.get(entity);
    }

    private static String health(Float hp) {
        return hp == null ? "unavailable" : String.format(Locale.ROOT, "%.2f", hp);
    }

    private static void logResponse(RemoteHit hit, String reason) {
        VibeFabric.LOGGER.info("[HitDebug] observedFor={} target={} reason={} reportedHpBefore={} reportedHpAfter={} "
                        + "ourMeleeEvent={} otherDamageEvent={} criticalAnimationObserved={}",
                hit.id, hit.target, reason, health(hit.before), health(hit.after),
                hit.ourMeleeEvent, hit.otherDamageEvent, hit.criticalAnimation);
    }

    private static final class RemoteHit {
        final long id;
        final int target;
        final Float before;
        final long started = System.nanoTime();
        Float after;
        boolean ourMeleeEvent;
        boolean otherDamageEvent;
        boolean criticalAnimation;

        RemoteHit(long id, int target, Float before) {
            this.id = id;
            this.target = target;
            this.before = before;
        }
    }

    public void serverAttack(ServerPlayer player, Entity target, Runnable attack) {
        IntegratedServer local = server;
        if (local == null || local != player.level().getServer() || !local.isSingleplayerOwner(player.nameAndId())
                || !(target instanceof LivingEntity living)) {
            attack.run();
            return;
        }
        ServerHit previous = serverHit;
        ServerHit hit = new ServerHit(player, living);
        serverHit = hit;
        float hpBefore = living.getHealth();
        float absorptionBefore = living.getAbsorptionAmount();
        double charge = player.getAttackStrengthScale(.5f);
        boolean onGround = player.onGround(), sprinting = player.isSprinting();
        double fallDistance = player.fallDistance;
        try {
            attack.run();
        } finally {
            serverHit = previous;
        }
        VibeFabric.LOGGER.info(String.format(Locale.ROOT,
                "[HitDebug] server target=%d charge=%.3f critical=%s onGround=%s sprinting=%s fallDistance=%.3f "
                        + "hpBefore=%.2f hpAfter=%.2f hpLost=%.2f absorptionBefore=%.2f absorptionAfter=%.2f",
                living.getId(), charge, hit.critical, onGround, sprinting, fallDistance,
                hpBefore, living.getHealth(), hpBefore - living.getHealth(), absorptionBefore, living.getAbsorptionAmount()));
    }

    public void critical(ServerPlayer player, Entity target) {
        ServerHit hit = serverHit;
        if (hit != null && hit.player == player && hit.target == target) hit.critical = true;
    }

    private static final class ServerHit {
        final ServerPlayer player;
        final LivingEntity target;
        boolean critical;

        ServerHit(ServerPlayer player, LivingEntity target) {
            this.player = player;
            this.target = target;
        }
    }
}
