package dev.vibe.fabric.module;

import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;

/** Port of Legacy's AntiVoidModule: void prediction and recovery packet. */
public final class AntiVoidModule {
    public final Option mode = Option.choice("Mode", "Rewound", "Rewound");
    public final Option fallDistance = Option.decimal("Fall distance", 6.0, 1.0, 10.0, 0.25);
    public final Module module = Modules.toggle("AntiVoid", "Movement",
            "Exire's void detection and recovery packet", false, mode, fallDistance);

    private LocalPlayer owner;
    private ClientLevel ownerWorld;
    private double lastGroundY;
    private double fallen;

    public void tick(Minecraft client) {
        if (!module.active() || !MovementSupport.playing(client)) {
            reset();
            return;
        }
        LocalPlayer player = client.player;
        if (owner != player || ownerWorld != client.level) {
            reset();
            owner = player;
            ownerWorld = client.level;
            lastGroundY = player.getY();
        }
        if (player.onGround()) {
            fallen = 0.0;
            lastGroundY = player.getY();
        } else {
            fallen = lastGroundY - player.getY();
        }
        if (fallen > fallDistance.decimal() && !player.getAbilities().mayfly && MovementSupport.isInVoid(player)) {
            fallen = 0.0;
            if (player.connection != null) {
                player.connection.send(new ServerboundMovePlayerPacket.Pos(
                        player.getX(), player.getY() + 100.0, player.getZ(), false, player.horizontalCollision));
            }
        }
    }

    public void reset() {
        owner = null;
        ownerWorld = null;
        lastGroundY = 0.0;
        fallen = 0.0;
    }
}
