/*
 * Adapted from LiquidBounce's ModuleBacktrack and TrackedEntityPosition.
 * https://github.com/CCBlueX/LiquidBounce
 * Copyright (c) 2015 - 2026 CCBlueX
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package dev.vibe.fabric.module;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.render.SkeletalRenderer;
import dev.vibe.setting.ColorSetting;
import java.util.ArrayDeque;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.protocol.BundlePacket;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundDisconnectPacket;
import net.minecraft.network.protocol.common.ClientboundKeepAlivePacket;
import net.minecraft.network.protocol.common.ClientboundPingPacket;
import net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket;
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerChatPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import net.minecraft.network.protocol.game.ClientboundSetHealthPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.network.protocol.game.ClientboundTeleportEntityPacket;
import net.minecraft.network.protocol.game.VecDeltaCodec;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.item.Items;

/** Replays incoming packets in order while vanilla continues to pick and attack the delayed entity. */
public final class BacktrackModule {
    public final Option range = Option.range("Range", 2, 3.5, 0, 10, .1);
    public final Option delay = Option.range("Delay", 150, 150, 0, 1000, 1);
    public final Option nextDelay = Option.range("Next Backtrack Delay", 0, 0, 0, 2000, 1);
    public final Option tracking = Option.number("Tracking Buffer", 150, 0, 2000, 1);
    public final Option chance = Option.number("Chance", 100, 0, 100, 1);
    public final Option requires = Option.multi("Requires",
            List.of("Click", "Mouse Movement", "Weapon", "Empty Hand", "Vanilla Name", "Not Breaking"), List.of());
    public final Option pauseOnHurt = Option.toggle("Pause On Hurt Time", false);
    public final Option hurtTime = Option.number("Hurt Time", 3, 0, 10, 1).when(pauseOnHurt::on);
    public final Option targetMode = Option.choice("Target Mode", "Range", "Range", "Attack");
    public final Option lastAttackTime = Option.number("Last Attack Time To Work", 1000, 0, 5000, 1);
    public final Option esp = Option.choice("ESP", "Model", "Model", "Box", "Wireframe", "None");
    public final Option outlineColor = Option.legacy(new ColorSetting("Outline Color", 0x00242093)).when(() -> esp.selected("Model"));
    public final Option light = Option.number("Light Percent", 60, 0, 100, 1).when(() -> esp.selected("Model"));
    private final Option fill = Option.legacy(new ColorSetting("Box Color", 0x57242093)).when(() -> esp.selected("Box"));
    private final Option line = Option.legacy(new ColorSetting("Edge Color", 0xff242093))
            .when(() -> esp.selected("Box") || esp.selected("Wireframe"));
    public final Modules.Module module = Modules.toggle("Backtrack", "Combat", "Delays incoming movement so combat can use past positions", false,
            range, delay, nextDelay, tracking, chance, requires, pauseOnHurt, hurtTime, targetMode, lastAttackTime, esp, outlineColor, light, fill, line);

    private record Queued(long time, Runnable handle) { }
    private final ArrayDeque<Queued> packets = new ArrayDeque<>();
    private final VecDeltaCodec position = new VecDeltaCodec();
    private ClientLevel world;
    private ClientPacketListener connection;
    private LivingEntity target;
    private long attackedAt = -1, inRangeAt = -1, readyAt, mouseAt = -1, clickedAt = -1;
    private int currentDelay;
    private double mouseX, mouseY;
    private boolean chancePassed;

    private static long now() { return System.nanoTime() / 1_000_000L; }

    private static int sample(Option option) {
        return ThreadLocalRandom.current().nextInt((int)option.lower(), (int)option.upper() + 1);
    }

    public boolean buffering() { return module.active() && !packets.isEmpty(); }

    private boolean updateSession(Minecraft client) {
        if (world != client.level || connection != client.getConnection()) {
            packets.clear();
            world = client.level;
            connection = client.getConnection();
            target = null;
            attackedAt = inRangeAt = mouseAt = clickedAt = -1;
            readyAt = 0;
        }
        return client.player != null && world != null && connection != null;
    }

    public void onAttack(Minecraft client, Entity entity) {
        if (!module.active() || !updateSession(client)) return;
        long time = now();
        attackedAt = time;
        chancePassed = ThreadLocalRandom.current().nextInt(100) < chance.number();
        if (targetMode.selected("Range")) findTarget(client, time);
        else if (time >= readyAt && chancePassed && entity instanceof LivingEntity living && inRange(client, living))
            select(living, time);
    }

    public void tick(Minecraft client) {
        if (!updateSession(client)) return;
        long time = now();
        if (!module.active()) {
            clear(time);
            attackedAt = -1;
            readyAt = 0;
            return;
        }
        if (client.options.keyAttack.isDown()) clickedAt = time;
        var window = client.getWindow();
        double x = client.mouseHandler.getScaledXPos(window), y = client.mouseHandler.getScaledYPos(window);
        if (x != mouseX || y != mouseY) mouseAt = time;
        mouseX = x;
        mouseY = y;
        if (targetMode.selected("Range") && recentlyAttacked(time)) findTarget(client, time);
        if (!eligible(client, time)) {
            if (target != null) clear(time);
            return;
        }
        while (!packets.isEmpty() && time - packets.peekFirst().time >= currentDelay) packets.removeFirst().handle.run();
    }

    private void findTarget(Minecraft client, long time) {
        if (time < readyAt || !chancePassed) return;
        if (target != null && eligible(client, time)) return;
        LivingEntity best = null;
        double distance = Double.POSITIVE_INFINITY;
        for (Entity entity : world.entitiesForRendering()) {
            if (!(entity instanceof LivingEntity living) || !VibeFabric.MODULES.targets.canTarget(living)) continue;
            double candidate = CombatSupport.distanceToBox(client.player, living);
            if (candidate < range.lower() || candidate > range.upper() || candidate >= distance) continue;
            best = living;
            distance = candidate;
        }
        if (best != null) select(best, time);
    }

    private void select(LivingEntity entity, long time) {
        if (entity != target) {
            flush();
            target = entity;
            position.setBase(entity.getPositionCodec().getBase());
        }
        inRangeAt = time;
    }

    private boolean inRange(Minecraft client, LivingEntity entity) {
        double distance = CombatSupport.distanceToBox(client.player, entity);
        return distance >= range.lower() && distance <= range.upper();
    }

    private boolean recentlyAttacked(long time) { return attackedAt >= 0 && time - attackedAt < lastAttackTime.number(); }

    private boolean eligible(Minecraft client, long time) {
        if (target == null || !target.isAlive() || target.isRemoved() || !client.player.isAlive()
                || client.player.tickCount <= 10 || !recentlyAttacked(time) || !chancePassed || time < readyAt
                || !VibeFabric.MODULES.targets.canTarget(target)
                || pauseOnHurt.on() && target.hurtTime >= hurtTime.number()) return false;
        if (inRange(client, target)) inRangeAt = time;
        if (time - inRangeAt > tracking.number()) return false;
        var hand = client.player.getMainHandItem();
        return (!requires.selected("Click") || client.options.keyAttack.isDown() || clickedAt >= 0 && time - clickedAt < 250)
                && (!requires.selected("Mouse Movement") || mouseAt >= 0 && time - mouseAt < 100)
                && (!requires.selected("Weapon") || hand.is(ItemTags.SWORDS) || hand.is(ItemTags.AXES) || hand.is(Items.MACE))
                && (!requires.selected("Empty Hand") || hand.isEmpty())
                && (!requires.selected("Vanilla Name") || !hand.has(DataComponents.CUSTOM_NAME))
                && (!requires.selected("Not Breaking") || client.gameMode != null && !client.gameMode.isDestroying());
    }

    /** Called on the client thread, before the play packet is applied. */
    public boolean enqueue(Minecraft client, ClientPacketListener listener, Packet<?> packet, Runnable handle) {
        if ((!module.active() && packets.isEmpty()) || listener != client.getConnection() || !updateSession(client)) return false;
        long time = now();
        if (!module.active() || !eligible(client, time) || barrier(packet)) {
            clear(time);
            return false;
        }
        if (packet instanceof ClientboundSystemChatPacket || packet instanceof ClientboundPlayerChatPacket
                || packet instanceof ClientboundPingPacket || packet instanceof ClientboundKeepAlivePacket
                || packet instanceof ClientboundSoundPacket sound && sound.getSound().value() == SoundEvents.PLAYER_HURT) return false;
        boolean moved = track(packet);
        if (moved && CombatSupport.distanceToBoxFrom(client.player.getEyePosition(),
                target.getBoundingBox().move(position.getBase().subtract(target.position()))) < CombatSupport.distanceToBox(client.player, target)) {
            clear(time);
            return false;
        }
        if (packets.isEmpty()) currentDelay = sample(delay);
        if (currentDelay == 0) return false;
        packets.addLast(new Queued(time, handle));
        return true;
    }

    private boolean barrier(Packet<?> packet) {
        if (packet instanceof BundlePacket<?> bundle) {
            for (Packet<?> child : bundle.subPackets()) if (barrier(child)) return true;
        }
        return packet instanceof ClientboundPlayerPositionPacket || packet instanceof ClientboundDisconnectPacket
                || packet instanceof ClientboundRespawnPacket || packet instanceof ClientboundSetHealthPacket health && health.getHealth() <= 0
                || packet instanceof ClientboundRemoveEntitiesPacket removed && removed.entityIds().contains(target.getId());
    }

    private boolean track(Packet<?> packet) {
        if (packet instanceof BundlePacket<?> bundle) {
            boolean moved = false;
            for (Packet<?> child : bundle.subPackets()) moved |= track(child);
            return moved;
        }
        if (packet instanceof ClientboundMoveEntityPacket move && move.hasPosition() && move.getEntity(world) == target)
            position.setBase(move.getPositionDelta().decode(position).endPosition());
        else if (packet instanceof ClientboundEntityPositionSyncPacket sync && sync.id() == target.getId())
            position.setBase(sync.position().endPosition());
        else if (packet instanceof ClientboundTeleportEntityPacket teleport && teleport.id() == target.getId()) {
            var base = new PositionMoveRotation(position.getBase(), target.getDeltaMovement(), target.getYRot(), target.getXRot());
            position.setBase(PositionMoveRotation.calculateAbsolute(base, teleport.change(), teleport.relatives()).position());
        } else return false;
        return true;
    }

    private void clear(long time) {
        flush();
        if (target != null) readyAt = time + sample(nextDelay);
        target = null;
    }

    private void flush() {
        while (!packets.isEmpty()) packets.removeFirst().handle.run();
    }

    public void submit(LevelSubmitContext context) {
        if (!buffering() || target == null || esp.selected("None")) return;
        var delta = position.getBase().subtract(target.position());
        if (delta.lengthSqr() < .0001) return;
        var client = Minecraft.getInstance();
        if (!esp.selected("Model")) {
            if (esp.selected("Wireframe") && target instanceof net.minecraft.client.player.AbstractClientPlayer player
                    && SkeletalRenderer.drawWireframe(player, context.levelState().worldPartialTicks, delta, line.argb())) return;
            var box = target.getBoundingBox().move(delta);
            Gizmos.cuboid(box, esp.selected("Box") ? GizmoStyle.strokeAndFill(line.argb(), 1.5f, fill.argb())
                    : GizmoStyle.stroke(line.argb(), 1.5f));
            return;
        }
        int color = outlineColor.argb();
        var camera = context.levelState().cameraRenderState;
        var dispatcher = client.getEntityRenderDispatcher();
        var state = dispatcher.extractEntity(target, context.levelState().worldPartialTicks);
        state.nameTag = null;
        state.scoreText = null;
        state.shadowPieces.clear();
        state.leashStates = null;
        state.outlineColor = color >>> 24 == 0 ? net.minecraft.client.renderer.entity.state.EntityRenderState.NO_OUTLINE : color;
        double scale = light.decimal() / 100;
        state.lightCoords = LightCoordsUtil.pack((int)Math.round(LightCoordsUtil.block(state.lightCoords) * scale),
                (int)Math.round(LightCoordsUtil.sky(state.lightCoords) * scale));
        var relative = position.getBase().subtract(camera.pos);
        dispatcher.submit(state, camera, relative.x, relative.y, relative.z, context.poseStack(), context.submitNodeCollector());
    }
}
