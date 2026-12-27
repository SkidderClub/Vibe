package dev.vibe.fabric.module;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.command.FabricCommands;
import dev.vibe.fabric.rotation.MoveFix;
import dev.vibe.fabric.screen.ViaFabricProtocols;
import io.netty.buffer.Unpooled;
import java.util.ArrayDeque;
import java.util.Locale;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.*;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** AdjustFlight and AdjustFlightTracker from Legacy, using 26.4 movement and native item switching. */
public final class RewoundFlight {
    private enum State { DAMAGE, DROP, PEARL, FIREBALL, HOVER, DISABLER }
    private static final String OWNER = "rewound-fly";
    private final FlyModule module;
    private static Minecraft client() { return Minecraft.getInstance(); }
    private final BlinkPackets packets = new BlinkPackets();
    private final ArrayDeque<Long> sent = new ArrayDeque<>();
    private LocalPlayer owner, observedPlayer;
    private State state;
    private int stage, groundTicks, projectileSlot, projectileStage;
    private double lastDistance, lastX, lastZ, lastGroundY = Double.NEGATIVE_INFINITY, moveSpeed;
    private long started, hoverStarted, boostUntil, damageDeadline, activeUntil, pearlThrow, respawnUntil, gameStarted;
    private long explosionAt, motionAt;
    private boolean blinking, pearlSpawned, inGame, ended, allowFlying;
    private String game = "UNKNOWN_GAME";

    RewoundFlight(FlyModule module) { this.module = module; }

    public void registerPayloads() {
        for (String channel : new String[]{"hello", "location", "game_start", "game_rejoin", "game_finish"}) {
            var type = new CustomPacketPayload.Type<Payload>(Identifier.fromNamespaceAndPath("rewound", channel));
            StreamCodec<RegistryFriendlyByteBuf, Payload> codec = StreamCodec.of(
                    (buffer, payload) -> buffer.writeBytes(payload.data()),
                    buffer -> {
                        byte[] bytes = new byte[buffer.readableBytes()];
                        buffer.readBytes(bytes);
                        return new Payload(type, bytes);
                    });
            PayloadTypeRegistry.clientboundPlay().register(type, codec);
            ClientPlayNetworking.registerGlobalReceiver(type, (payload, context) -> payload(payload.type().id().getPath(), payload.data()));
        }
    }

    private record Payload(CustomPacketPayload.Type<Payload> type, byte[] data) implements CustomPacketPayload { }

    private boolean legacy() {
        return client().player != null && ViaFabricProtocols.isLegacyJavaConnection(client().player.connection.getConnection());
    }

    /** Fly is on, but nothing lets it fly yet. */
    private boolean needsGround, retrying;
    /** Gliding at walking speed, because fall damage is off or not possible yet. */
    private boolean gliding;
    private long retryAt;

    boolean flying() { return owner != null && state != null; }

    void enable(LocalPlayer player, boolean switchedOn) {
        disable(false);
        owner = player;
        needsGround = retrying = false;
        retryAt = 0;
        if (player == null) return;
        prepare(player, switchedOn);
        if (state == null && switchedOn) FabricCommands.say("Fly: Waiting until you can fly.");
    }

    /** Starts whichever flight is possible now. Only switching Fly on may use up a pearl or fireball. */
    private void prepare(LocalPlayer player, boolean useItems) {
        if (!legacy() || !player.isAlive()) return;
        if (player.onGround()) needsGround = false;
        boolean unlocked = module.rewoundDisabler.on() && active();
        if (!unlocked && (needsGround || System.currentTimeMillis() < retryAt)) return;
        lastX = player.getX();
        lastZ = player.getZ();
        observeGround();
        started = System.currentTimeMillis();
        if (module.rewoundDisabler.on()) {
            if (active()) { state = State.DISABLER; return; }
            if (!player.onGround() && module.rewoundPacket.on() && !MovementSupport.moving(player)
                    && (player.fallDistance < 4 || !module.rewoundDrop.on())) { state = State.HOVER; return; }
            if (useItems) for (int i = 0; i < 9; i++) {
                int slot = (player.getInventory().getSelectedSlot() + i) % 9;
                if (module.rewoundPearl.on() && player.getInventory().getItem(slot).is(Items.ENDER_PEARL)) {
                    state = State.PEARL;
                    projectileSlot = slot;
                    return;
                }
            }
            if (useItems && module.rewoundFireball.on() && game.equals("BEDWARS")) {
                for (int i = 0; i < 9; i++) if (player.getInventory().getItem(i).is(Items.FIRE_CHARGE)) {
                    state = State.FIREBALL;
                    projectileSlot = i;
                    return;
                }
            }
        }
        if (player.onGround()) state = State.DAMAGE;
        else if (module.rewoundDrop.on() && player.fallDistance > 4 && player.getHealth() >= 6) state = State.DROP;
    }

    /** Another round of fall damage must not finish off a weakened player. */
    private boolean mayDamage() {
        return !withoutDamage() && canDamage() && (!retrying || owner.getHealth() >= 6);
    }

    private boolean withoutDamage() { return module.rewoundDamage.value().equals("None"); }

    /** Ends this attempt and keeps Fly on for the next chance, once the player has landed. */
    private void waitAgain(String message) {
        LocalPlayer player = owner;
        disable(true);
        owner = player;
        needsGround = retrying = true;
        retryAt = System.currentTimeMillis() + (message.isEmpty() ? 1000 : 5000);
        if (!message.isEmpty()) FabricCommands.say(message);
    }

    private void observeGround() {
        if (observedPlayer != client().player) {
            observedPlayer = client().player;
            lastGroundY = Double.NEGATIVE_INFINITY;
        }
        if (observedPlayer != null && observedPlayer.onGround()) lastGroundY = observedPlayer.getY();
    }

    void tick() {
        observeGround();
        if (observedPlayer == null || !legacy()) {
            if (flying()) waitAgain("");
            resetTracker();
            return;
        }
        if (owner == null) return;
        // A new player object, after a respawn or world change, is picked up by FlyModule.
        if (owner != client().player || !owner.isAlive()) {
            if (flying()) waitAgain("");
            return;
        }
        if (state == null) prepare(owner, false);
        if (state == State.DAMAGE && damageDeadline != 0 && owner.hurtTime > 0) {
            damageDeadline = 0;
            if (stage == 0) stage = 1;
        }
        if (damageDeadline != 0 && state == State.DAMAGE && System.nanoTime() >= damageDeadline)
            waitAgain("Fly: The server did not confirm fall damage. Trying again soon.");
        long now = System.currentTimeMillis();
        if (state == State.HOVER && hoverStarted != 0 && now - hoverStarted > 8000)
            waitAgain("Fly: Failed to disable movement checks.");
        if ((state == State.PEARL || state == State.FIREBALL) && projectileStage == 2 && now - started > 5000) waitAgain("");
        if (state == State.PEARL || state == State.FIREBALL) {
            if (projectileStage < 2 && client().gui.screen() == null)
                MoveFix.request(owner, OWNER, 60, owner.getYRot(), 90);
        }
    }

    Vec3 move(Vec3 original) {
        if (owner != client().player || !legacy()) return original;
        if (state == null) return original;
        if (active() && module.rewoundDisabler.on()) state = State.DISABLER;
        double base = .2873 * (1 + .2 * boost(false));
        if (state == State.DAMAGE) {
            boolean waiting = stage == 0 && damageDeadline != 0;
            double y = original.y;
            if (stage == 0) moveSpeed = waiting ? 0 : base;
            else if (stage == 1) { y = 0; moveSpeed = module.rewoundSpeed.decimal(); }
            else if (stage == 2) { y = (double).42f + (double)(.1f * boost(true)); moveSpeed *= 2.145; }
            else if (stage == 3) { y = 0; moveSpeed = lastDistance - (lastDistance - base) * .66; }
            else {
                moveSpeed = Math.max(Math.max(lastDistance - lastDistance / 160,
                        lastDistance - (lastDistance - base) / 33.3), lastDistance - (lastDistance - base) * .02) - .00001;
                y = 0;
                if (owner.onGround() && moveSpeed > base) {
                    if (!gliding) { waitAgain(""); return original; }
                    moveSpeed = base;
                }
            }
            if (owner.tickCount < 10) moveSpeed = waiting ? 0 : base;
            else if (!waiting) moveSpeed = Math.max(moveSpeed, base);
            module.setHorizontal(owner, moveSpeed, y);
            if (stage >= 1) {
                if (System.currentTimeMillis() < boostUntil) VibeFabric.MODULES.world.setTimerOverride(OWNER, module.rewoundTimerSpeed.decimal());
                else VibeFabric.MODULES.world.clearTimerOverride(OWNER);
                stage++;
            }
        } else if (state == State.DISABLER) {
            if (!active()) { waitAgain(""); return original; }
            double y = (client().options.keyJump.isDown() ? module.rewoundVertical.decimal() : 0)
                    - (client().options.keyShift.isDown() ? module.rewoundVertical.decimal() : 0);
            module.setHorizontal(owner, module.rewoundHorizontal.decimal(), y);
        } else if (state == State.DROP) {
            if (owner.onGround() || System.currentTimeMillis() - started >= 3000) { waitAgain(""); return original; }
            if (owner.getHealth() < 6) { waitAgain("Fly: Stopped due to low health."); return original; }
            module.setHorizontal(owner, module.rewoundDropSpeed.decimal(), 0);
            blinking = owner.level().noBlockCollision(owner, owner.getBoundingBox().move(owner.getDeltaMovement()));
            if (!blinking) packets.release(client(), true);
        } else if (state != State.PEARL || projectileStage != 2)
            owner.setDeltaMovement(0, state == State.HOVER ? 0 : original.y, 0);
        return owner.getDeltaMovement();
    }

    void beforeWalking() {
        if (owner != client().player || state == null || !legacy()) return;
        lastDistance = Math.hypot(owner.getX() - lastX, owner.getZ() - lastZ);
        lastX = owner.getX();
        lastZ = owner.getZ();
        observeGround();
        if (state == State.DAMAGE) {
            // The glide becomes a real flight once damage is possible and there is ground to take it on.
            if (gliding && mayDamage() && !owner.level().noBlockCollision(owner, owner.getBoundingBox().move(0, -.01, 0))) {
                gliding = false;
                stage = 0;
            }
            if (stage == 0 && owner.onGround() && lastDistance > 0 && damageDeadline == 0) {
                if (mayDamage() && damage()) {
                    damageDeadline = System.nanoTime() + 2_000_000_000L;
                    if (!module.rewoundDamage.value().equals("Wait")) stage = 1;
                } else { moveSpeed = 0; stage = 4; gliding = true; }
                if (module.rewoundTimer.on()) boostUntil = System.currentTimeMillis() + module.rewoundTimerTime.number();
            } else if (stage != 0 && (groundTicks++ & 1) == 0)
                owner.setPos(owner.getX(), owner.getY() + 1e-9 - Math.random() * 9.9999e-10, owner.getZ());
        } else if (state == State.HOVER && hoverStarted == 0) {
            if (owner.getY() - lastGroundY < .1) {
                sendPosition(owner.getY() + .2, false);
                sendPosition(owner.getY() + .1, false);
                owner.setPos(owner.getX(), owner.getY() + .1, owner.getZ());
            }
            hoverStarted = System.currentTimeMillis();
            FabricCommands.say("Fly: Getting ready to fly.");
        }
    }

    void afterWalking() {
        if (owner != client().player || state == null || projectileStage >= 2
                || !(state == State.PEARL || state == State.FIREBALL) || !MoveFix.ownsRotation(OWNER)) return;
        if (MoveFix.angles(owner).pitch() != 90 || client().gameMode == null || client().gui.screen() != null) return;
        try (var lease = HotbarSwitches.acquire(client(), module.rewoundSwitching, projectileSlot)) {
            if (lease == null || !lease.valid()) return;
            var item = owner.getInventory().getItem(projectileSlot);
            if (!item.is(state == State.PEARL ? Items.ENDER_PEARL : Items.FIRE_CHARGE)) return;
            float pitch = owner.getXRot();
            try {
                owner.setXRot(90);
                lease.perform(() -> client().gameMode.useItem(owner, InteractionHand.MAIN_HAND));
                projectileStage = 2;
                started = System.currentTimeMillis();
            } finally { owner.setXRot(pitch); }
        } finally { MoveFix.discardOwnedState(OWNER); }
    }

    private boolean damage() {
        int count = (int)Math.ceil((3.1 + boost(true)) / .06249);
        long cutoff = System.currentTimeMillis() - 1000;
        while (!sent.isEmpty() && sent.getFirst() < cutoff) sent.removeFirst();
        if (sent.size() >= 795 - (count * 2 + 1)) return false;
        for (int i = 0; i < count; i++) {
            sendPosition(owner.getY() + .06249, false);
            sendPosition(owner.getY(), false);
        }
        sendPosition(owner.getY(), true);
        ((dev.vibe.fabric.mixin.LocalMovementAccess)owner).vibe$resetPositionReminder(0);
        float slowdown = (count * 2 + 1) * .001f;
        VibeFabric.MODULES.world.setTimerOverride(OWNER, slowdown > .2f ? .8 : 1 - slowdown);
        return true;
    }

    public void incoming(Packet<?> packet) {
        if (!client().isSameThread() || client().player == null || !legacy()) return;
        long now = System.currentTimeMillis();
        if (packet instanceof ClientboundLoginPacket || packet instanceof ClientboundRespawnPacket) { resetTracker(); return; }
        if (packet instanceof ClientboundPlayerPositionPacket) {
            var info = client().getConnection().getPlayerInfo(client().player.getUUID());
            int ping = info == null ? 0 : info.getLatency();
            if (pearlThrow != 0 && now - pearlThrow < ping + 500 && pearlSpawned || inGame && now < respawnUntil) activeUntil = now + 3000;
            pearlSpawned = false;
            respawnUntil = 0;
            if (owner != null && state == State.HOVER && hoverStarted != 0) {
                if (now - hoverStarted < 3920) waitAgain("Fly: Failed to disable movement checks.");
                else { activeUntil = now + 3000; state = State.DISABLER; FabricCommands.say("Fly: You can fly for 3 seconds."); }
            } else if (owner != null && state == State.DAMAGE) waitAgain("");
            blinking = false;
            packets.release(client(), false);
        } else if (packet instanceof ClientboundAddEntityPacket add && add.getType() == net.minecraft.world.entity.EntityTypes.ENDER_PEARL) {
            var info = client().getConnection().getPlayerInfo(client().player.getUUID());
            if (pearlThrow != 0 && now - pearlThrow < (info == null ? 0 : info.getLatency()) + 70) pearlSpawned = true;
        } else if (packet instanceof ClientboundExplodePacket) {
            explosionAt = now;
            if (now - motionAt < 200) activeUntil = now + 3000;
        } else if (packet instanceof ClientboundSetEntityMotionPacket motion
                && motion.id() == client().player.getId() && motion.movement().length() > .05) {
            motionAt = now;
            if (now - explosionAt < 200) activeUntil = now + 3000;
        }
        else if (packet instanceof ClientboundPlayerAbilitiesPacket abilities) {
            if (inGame && allowFlying && !abilities.canFly()) respawnUntil = now + 70;
            allowFlying = abilities.canFly();
        } else if ((packet instanceof ClientboundHurtAnimationPacket hurt && hurt.id() == client().player.getId()
                || packet instanceof ClientboundDamageEventPacket damage && damage.entityId() == client().player.getId()
                || packet instanceof ClientboundEntityEventPacket event && event.getEventId() == 2
                    && event.getEntity(client().level) == client().player)
                && state == State.DAMAGE && damageDeadline != 0) {
            damageDeadline = 0;
            if (stage == 0) stage = 1;
        }
    }

    boolean allowOutgoing(Packet<?> packet) {
        if (!client().isSameThread() || !legacy()) return true;
        sent.addLast(System.currentTimeMillis());
        while (!sent.isEmpty() && sent.getFirst() < System.currentTimeMillis() - 1000) sent.removeFirst();
        if (packet instanceof ServerboundUseItemPacket && client().player.getMainHandItem().is(Items.ENDER_PEARL))
            pearlThrow = System.currentTimeMillis();
        return !blinking || !packets.hold(client(), packet);
    }

    private void payload(String channel, byte[] data) {
        if (channel.equals("hello")) { resetTracker(); return; }
        var buffer = new FriendlyByteBuf(Unpooled.wrappedBuffer(data));
        try {
            if (!buffer.readBoolean() || buffer.readVarInt() != 1) return;
            if (channel.equals("location")) {
                buffer.readUtf(32767);
                String type = optional(buffer), lobby = optional(buffer), mode = optional(buffer);
                optional(buffer);
                String next = type == null ? "UNKNOWN_GAME" : type.replace(" ", "_").toUpperCase(Locale.ROOT);
                if (!game.equals(next)) { ended = false; if (next.equals("PIT")) inGame = true; }
                game = next;
                if (mode != null) inGame = true;
                else if (lobby != null) inGame = false;
            } else {
                for (int i = 0; i < 4; i++) buffer.readUtf(32767);
                if (channel.equals("game_finish")) { buffer.readVarInt(); buffer.readVarInt(); ended = true; }
                else if (gameStarted == 0) gameStarted = System.currentTimeMillis();
            }
        } catch (RuntimeException malformed) { inGame = false; }
        finally { buffer.release(); }
    }

    private static String optional(FriendlyByteBuf buffer) { return buffer.readBoolean() ? buffer.readUtf(32767) : null; }
    private boolean canDamage() {
        return inGame && !ended && gameStarted != 0 && !game.equals("PIT") && !game.equals("REPLAY")
                && (!game.equals("BEDWARS") || System.currentTimeMillis() - gameStarted >= 5000);
    }
    private boolean active() { return System.currentTimeMillis() < activeUntil; }
    private int boost(boolean jump) {
        var effect = client().player.getEffect(jump ? MobEffects.JUMP_BOOST : MobEffects.SPEED);
        return effect == null ? 0 : effect.getAmplifier() + 1;
    }
    private void sendPosition(double y, boolean ground) {
        client().player.connection.send(new ServerboundMovePlayerPacket.Pos(client().player.getX(), y, client().player.getZ(), ground, false));
    }
    void disable(boolean send) {
        if (owner != null && owner == client().player) {
            double base = .2873 * (1 + .2 * boost(false));
            if (owner.getDeltaMovement().horizontalDistance() > base)
                owner.setDeltaMovement(0, state == State.DISABLER ? 0 : owner.getDeltaMovement().y, 0);
        }
        blinking = false;
        packets.release(client(), send);
        MoveFix.discardOwnedState(OWNER);
        VibeFabric.MODULES.world.clearTimerOverride(OWNER);
        state = null;
        owner = null;
        stage = groundTicks = projectileStage = 0;
        gliding = false;
        damageDeadline = hoverStarted = boostUntil = 0;
        moveSpeed = lastDistance = 0;
    }
    private void resetTracker() {
        sent.clear();
        activeUntil = pearlThrow = respawnUntil = gameStarted = explosionAt = motionAt = 0;
        pearlSpawned = inGame = ended = allowFlying = false;
        game = "UNKNOWN_GAME";
    }
    float progress() {
        if (!module.module.active() || owner != client().player) return -1;
        if (state == State.HOVER && hoverStarted != 0) return Math.min(1, (System.currentTimeMillis() - hoverStarted) / 4250f);
        return state == State.DISABLER && active() && module.rewoundProgress.on()
                ? 1 - Math.max(0, activeUntil - System.currentTimeMillis()) / 3000f : -1;
    }

    public float bob(float original) {
        return module.module.active() && owner == client().player
                && (module.rewoundBobbing.value().equals("Always")
                    || state == State.DAMAGE && module.rewoundBobbing.value().equals("Normal only")) ? .1f : original;
    }
}
