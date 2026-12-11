package dev.vibe.fabric.module;

import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;

/** Port of Legacy's NoFallModule: No Ground, Always On Ground, AAC, LAAC, AAC3.3.11, AAC3.3.15, Rewound, RewoundAdjust. */
public final class NoFallModule {
    public final Option mode = Option.choice("Mode", "No Ground",
            "No Ground", "Always On Ground", "AAC", "LAAC", "AAC3.3.11", "AAC3.3.15", "Rewound", "RewoundAdjust");
    public final Module module = Modules.toggle("NoFall", "Movement",
            "Controls ground-spoof, AAC and Rewound fall-damage modes", false, mode);

    private int currentState;
    private boolean jumped;
    private boolean serverOnGround;
    private LocalPlayer adjustPlayer;
    private double adjustLastFall;
    private boolean rewoundGround;

    public void tick(Minecraft client) {
        if (!module.active() || client.player == null || client.gui.screen() != null) {
            if (!module.active()) reset();
            return;
        }
        LocalPlayer p = client.player;
        if (MovementSupport.inLiquid(p)) return;
        String m = mode.value();
        if ("No Ground".equals(m) || "Always On Ground".equals(m) || "Rewound".equals(m) || "RewoundAdjust".equals(m)) return;
        if ("AAC".equals(m)) {
            if (p.fallDistance > 2.0) {
                send(p, new ServerboundMovePlayerPacket.StatusOnly(true, p.horizontalCollision));
                currentState = 2;
            } else if (currentState == 2 && p.fallDistance < 2.0) {
                Vec3 v = p.getDeltaMovement();
                p.setDeltaMovement(v.x, 0.1, v.z);
                currentState = 3;
                return;
            }
            if (currentState >= 3 && currentState <= 5) {
                Vec3 v = p.getDeltaMovement();
                p.setDeltaMovement(v.x, 0.1, v.z);
                currentState = currentState == 5 ? 1 : currentState + 1;
            }
        } else if ("AAC3.3.11".equals(m)) {
            if (p.fallDistance > 2.0) {
                MovementSupport.stopXZ(p);
                send(p, new ServerboundMovePlayerPacket.StatusOnly(true, p.horizontalCollision));
            }
        } else if ("AAC3.3.15".equals(m)) {
            if (!client.hasSingleplayerServer() && p.fallDistance > 2.0) {
                send(p, new ServerboundMovePlayerPacket.StatusOnly(true, p.horizontalCollision));
                p.fallDistance = 0.0;
            }
        } else if ("LAAC".equals(m)) {
            if (p.onGround()) jumped = false;
            if (p.getDeltaMovement().y > 0.0) jumped = true;
            if (!jumped && p.onGround() && !p.onClimbable() && !MovementSupport.inWeb(p)) {
                Vec3 v = p.getDeltaMovement();
                p.setDeltaMovement(v.x, -6.0, v.z);
            }
            if (!jumped && !p.onGround() && !p.onClimbable() && !MovementSupport.inWeb(p) && p.getDeltaMovement().y < 0.0) {
                MovementSupport.stopXZ(p);
            }
        }
    }

    public void beforeSendPosition(LocalPlayer player) {
        rewoundGround = false;
        if (adjustPlayer != player) {
            adjustPlayer = player;
            adjustLastFall = 0.0;
        }
        if (!module.active() || player == null) return;
        String m = mode.value();
        if ("RewoundAdjust".equals(m)) {
            if (player.getAbilities().mayfly || player.onClimbable() || player.isPassenger()) {
                adjustLastFall = player.fallDistance;
            } else if (player.fallDistance == 0.0) {
                adjustLastFall = 0.0;
            }
            var jumpBoost = player.getEffect(MobEffects.JUMP_BOOST);
            int safe = jumpBoost != null ? jumpBoost.getAmplifier() + 4 : 3;
            if (!player.getAbilities().mayfly && player.fallDistance - adjustLastFall >= safe + player.getDeltaMovement().y) {
                rewoundGround = true;
                adjustLastFall = player.fallDistance;
            }
        } else if ("Rewound".equals(m)) {
            rewoundGround = player.fallDistance > 2.0;
            if (rewoundGround) player.fallDistance = 0.0;
        }
    }

    public boolean packetOnGround(LocalPlayer player, boolean vanilla) {
        serverOnGround = vanilla;
        if (player == null) return vanilla;
        return spoofGround(vanilla);
    }

    public boolean spoofGround(boolean vanilla) {
        if (!module.active()) return vanilla;
        String m = mode.value();
        if ("No Ground".equals(m)) return false;
        if ("Always On Ground".equals(m)) return true;
        if (("Rewound".equals(m) || "RewoundAdjust".equals(m)) && rewoundGround) return true;
        return vanilla;
    }

    public void afterSendPosition() {
        rewoundGround = false;
    }

    public void reset() {
        currentState = 0;
        jumped = false;
        serverOnGround = false;
        adjustPlayer = null;
        adjustLastFall = 0.0;
        rewoundGround = false;
    }

    private static void send(LocalPlayer p, ServerboundMovePlayerPacket packet) {
        if (p.connection != null) p.connection.send(packet);
    }
}
