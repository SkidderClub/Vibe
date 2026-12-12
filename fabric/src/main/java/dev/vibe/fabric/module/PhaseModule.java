package dev.vibe.fabric.module;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Port of Legacy's PhaseModule: Watchdog, NCP, Blink, Vertical, and Packetless phasing. */
public final class PhaseModule {
    public final Option mode = Option.choice("Mode", "Watchdog", "Watchdog", "NCP", "Blink", "Vertical", "Packetless");
    public final Option blinkPhaseAt = Option.decimal("Blink phase at", 1.25, 1.0, 2.0, 0.25)
            .when(() -> mode.value().equals("Blink"));
    public final Module module = Modules.toggle("Phase", "Movement",
            "Watchdog, NCP and Adjust Blink, Vertical and Packetless phasing", false, mode, blinkPhaseAt);

    private LocalPlayer owner;
    private ClientLevel world;
    private String activeMode;
    private boolean claimed;
    private boolean oldNoPhysics;
    private boolean shouldSpeed;
    private boolean cage;
    private boolean blinking;
    private long watchdogDeadline;

    public float blinkProgress() {
        long remaining = watchdogDeadline - System.nanoTime();
        return module.active() && mode.value().equals("Watchdog") && blinking && remaining > 0
                ? remaining / 3_000_000_000f : -1;
    }
    private int ticks;
    private long sinkAt;

    public void tick(Minecraft client) {
        if (!module.active() || !MovementSupport.playing(client)) {
            reset();
            return;
        }
        LocalPlayer player = client.player;
        if (owner != player || world != client.level || !mode.value().equals(activeMode)) {
            initialize(client);
        }
        if (owner == null) return;
        String m = mode.value();
        if ("Watchdog".equals(m)) {
            blinking = cage && owner.tickCount > 30;
            if (blinking && System.nanoTime() > watchdogDeadline) {
                cage = false;
                blinking = false;
            }
            return;
        }
        if ("Vertical".equals(m)) {
            if (client.options.keyShift.isDown() && owner.onGround() && owner.connection != null) {
                double targetY = owner.getY() - 3.0;
                owner.connection.send(new ServerboundMovePlayerPacket.Pos(owner.getX(), targetY, owner.getZ(), false, false));
                owner.setPos(owner.getX(), targetY, owner.getZ());
            }
            return;
        }
        if ("Packetless".equals(m)) {
            if (owner.horizontalCollision) {
                double[] step = horizontalStep(owner, 0.06, true);
                owner.setPos(owner.getX() + step[0], owner.getY(), owner.getZ() + step[1]);
            }
            return;
        }
        if ("Blink".equals(m)) {
            if (owner.horizontalCollision) {
                double[] step = horizontalStep(owner, blinkPhaseAt.decimal() * 0.05, true);
                owner.setPos(owner.getX() + step[0], owner.getY(), owner.getZ() + step[1]);
            }
            return;
        }
        // NCP mode
        boolean inBlock = isInsideBlock(owner);
        if (shouldSpeed || inBlock) {
            claim(owner);
            owner.setOnGround(false);
            MovementSupport.stopXZ(owner);
            if (client.options.keyJump.isDown() && owner.getY() == Math.floor(owner.getY())) {
                owner.jumpFromGround();
            }
        }
        ticks++;
        var move = owner.input.getMoveVector();
        if (client.options.keyShift.isDown() && move.x == 0f && move.y == 0f) {
            if (!owner.level().noBlockCollision(owner, owner.getBoundingBox().move(0, -0.001, 0)) && !inBlock) {
                owner.setPos(owner.getX(), owner.getY() - 1.0, owner.getZ());
                sinkAt = System.currentTimeMillis();
                Vec3 v = owner.getDeltaMovement();
                owner.setDeltaMovement(v.x, 0.0, v.z);
            } else if (System.currentTimeMillis() - sinkAt >= 100L && owner.getY() == Math.floor(owner.getY())) {
                owner.setPos(owner.getX(), owner.getY() - 0.3, owner.getZ());
            }
        }
        if (inBlock && ticks >= 3) {
            double[] step = horizontalStep(owner, shouldSpeed ? 0.617 : 0.031, true);
            owner.setPos(owner.getX() + step[0], owner.getY(), owner.getZ() + step[1]);
        }
    }

    public void onTitleText(String plain) {
        if (!module.active() || !mode.value().equals("Watchdog")) return;
        if ("3".equals(plain == null ? "" : plain.trim())) {
            if (!cage) watchdogDeadline = System.nanoTime() + 3_000_000_000L;
            cage = true;
        }
    }

    public void onSystemChat(String plain) {
        if (!module.active() || !mode.value().equals("Watchdog")) return;
        if (plain != null && plain.startsWith("▬▬▬▬▬▬▬▬▬▬▬")) {
            cage = false;
            blinking = false;
        }
    }

    public void onServerCorrection() {
        if (module.active() && mode.value().equals("NCP")) shouldSpeed = true;
    }

    public VoxelShape filterCollision(BlockPos pos, BlockState state, VoxelShape vanilla) {
        if (!module.active() || vanilla.isEmpty()) return vanilla;
        var client = Minecraft.getInstance();
        LocalPlayer player = client.player;
        if (player == null) return vanilla;
        String m = mode.value();
        if ("NCP".equals(m) && pos.getY() + vanilla.max(net.minecraft.core.Direction.Axis.Y) > player.getBoundingBox().minY) {
            return Shapes.empty();
        }
        if ("Watchdog".equals(m) && cage && player.tickCount > 30 && isGlass(state)) {
            return Shapes.empty();
        }
        return vanilla;
    }

    public boolean cancelPush(LocalPlayer player) {
        return module.active() && mode.value().equals("NCP") && player == owner;
    }

    private void initialize(Minecraft client) {
        reset();
        owner = client.player;
        world = client.level;
        activeMode = mode.value();
        sinkAt = System.currentTimeMillis();
        if (owner == null || !mode.value().equals("NCP")) return;
        shouldSpeed = isInsideBlock(owner);
        if (shouldSpeed || owner.horizontalCollision) {
            claim(owner);
            owner.setOnGround(false);
            MovementSupport.stopXZ(owner);
            double[] step = horizontalStep(owner, 0.006000000238415, true);
            owner.setPos(owner.getX() + step[0], owner.getY(), owner.getZ() + step[1]);
        }
    }

    private void claim(LocalPlayer player) {
        if (!claimed) {
            oldNoPhysics = player.noPhysics;
            claimed = true;
        }
        player.noPhysics = true;
    }

    public void reset() {
        if (claimed && owner != null && !VibeFabric.CAMERA.flying()) {
            owner.noPhysics = oldNoPhysics;
        }
        claimed = false;
        owner = null;
        world = null;
        activeMode = null;
        shouldSpeed = false;
        cage = false;
        blinking = false;
        ticks = 0;
    }

    private static boolean isInsideBlock(LocalPlayer player) {
        AABB box = player.getBoundingBox();
        return !player.level().noBlockCollision(player, box.deflate(0.001));
    }

    private static boolean isGlass(BlockState state) {
        return state.is(Blocks.GLASS) || state.is(Blocks.TINTED_GLASS)
                || state.getBlock().getDescriptionId().contains("stained_glass");
    }

    private static double[] horizontalStep(LocalPlayer player, double length, boolean normalize) {
        var move = player.input.getMoveVector();
        double f = move.y, s = move.x;
        float yaw = player.getYRot();
        if (normalize && f != 0.0) {
            if (s > 0.0) yaw += f > 0.0 ? -45.0f : 45.0f;
            else if (s < 0.0) yaw += f > 0.0 ? 45.0f : -45.0f;
            s = 0.0;
            f = Math.signum(f);
        }
        double cos = Math.cos(Math.toRadians(yaw + 90.0));
        double sin = Math.sin(Math.toRadians(yaw + 90.0));
        return new double[]{f * length * cos + s * length * sin, f * length * sin - s * length * cos};
    }
}
