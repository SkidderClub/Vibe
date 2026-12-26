package dev.vibe.fabric.module;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Port of Legacy's JesusModule: Rewound, RewoundNovoline, and RewoundAdjust. */
public final class JesusModule {
    public final Option mode = Option.choice("Mode", "Rewound", "Rewound", "RewoundNovoline", "RewoundAdjust");
    public final Module module = Modules.toggle("Jesus", "Movement",
            "Maintain the Rewound water movement vector", false, mode);

    private static final double RISE = 0.12;

    private int adjustTicks;

    public void tick(Minecraft client) {
        if (!module.active() || !MovementSupport.playing(client)) {
            adjustTicks = 0;
            return;
        }
        LocalPlayer player = client.player;
        if (player.isPassenger() || player.isShiftKeyDown()) return;
        String m = mode.value();
        if ("RewoundNovoline".equals(m) && (touchesWater(player) || player.isInLava())) {
            BlockState state = player.level().getBlockState(player.blockPosition());
            if (state.getBlock() instanceof LiquidBlock) {
                int level = state.getValue(LiquidBlock.LEVEL);
                int maxLevel = VibeFabric.MODULES.movement.speed.module.active() ? 2 : 4;
                if (level < maxLevel) {
                    Vec3 v = player.getDeltaMovement();
                    player.setDeltaMovement(v.x, 0.12, v.z);
                    player.resetFallDistance();
                }
            }
        } else if ("RewoundAdjust".equals(m)) {
            if (supportsFeet(player)) {
                adjustTicks++;
                if (player.onGround() && adjustTicks % 2 == 0) {
                    Vec3 v = player.getDeltaMovement();
                    player.setDeltaMovement(v.x, 0.005, v.z);
                }
            } else {
                adjustTicks = 0;
            }
        }
    }

    public Vec3 move(LocalPlayer player, Vec3 movement) {
        if (!module.active() || player == null || !player.isAlive() || player.isSpectator() || player.isPassenger()) return movement;
        if (mode.value().equals("RewoundAdjust")) return riseOntoLiquid(player, movement);
        if (!mode.value().equals("Rewound") || !touchesWater(player)) return movement;
        double rise = Math.min(RISE, liquidTop(player, false) - player.getY());
        // Legacy only holds the current height, so a player who starts below the surface would stay there.
        if (player.onGround() && rise <= 0) return movement;
        var client = Minecraft.getInstance();
        if (client.options.keyJump.isDown() || client.options.keyShift.isDown()) return movement;
        double speed = 0.12 * MovementSupport.speedPotionMultiplier(player);
        double[] orbit = VibeFabric.MODULES.movement.targetStrafe.speedDirection();
        double x, z;
        if (orbit != null) {
            x = orbit[0] * speed;
            z = orbit[1] * speed;
        } else {
            var move = player.input.getMoveVector();
            double forward = move.y;
            double strafe = move.x;
            float yaw = player.getYRot();
            if (forward != 0.0) {
                if (strafe > 0.0) yaw += forward > 0.0 ? -45.0f : 45.0f;
                else if (strafe < 0.0) yaw += forward > 0.0 ? 45.0f : -45.0f;
                strafe = 0.0;
                forward = Math.signum(forward);
            }
            strafe = Math.signum(strafe);
            double cos = Math.cos(Math.toRadians(yaw + 90.0));
            double sin = Math.sin(Math.toRadians(yaw + 90.0));
            x = forward * speed * cos + strafe * speed * sin;
            z = forward * speed * sin - strafe * speed * cos;
        }
        double y = Math.max(1.0E-5, rise);
        player.setDeltaMovement(x, y, z);
        // The game does this itself wherever it reports water.
        player.resetFallDistance();
        return new Vec3(x, y, z);
    }

    /** The collision surface only carries a player above it, so one who starts in the liquid is lifted on top first. */
    private static Vec3 riseOntoLiquid(LocalPlayer player, Vec3 movement) {
        if (player.isShiftKeyDown() || player.getAbilities().flying || !touchesWater(player) && !player.isInLava()) return movement;
        double rise = Math.min(RISE, liquidTop(player, true) - player.getY());
        if (rise <= 0) return movement;
        Vec3 v = player.getDeltaMovement();
        player.setDeltaMovement(v.x, rise, v.z);
        player.resetFallDistance();
        return new Vec3(movement.x, rise, movement.z);
    }

    /**
     * The height to rise to: the top of the liquid block, or just below the visible surface.
     * Ends one block above the feet while there is more liquid overhead.
     */
    private static double liquidTop(LocalPlayer player, boolean block) {
        var box = player.getBoundingBox().deflate(.001);
        var level = player.level();
        double top = Double.NEGATIVE_INFINITY;
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY, box.minZ),
                BlockPos.containing(box.maxX, box.minY, box.maxZ))) {
            var fluid = level.getFluidState(pos);
            if (fluid.isEmpty()) continue;
            boolean covered = !level.getFluidState(pos.above()).isEmpty();
            top = Math.max(top, pos.getY() + (covered ? 1.1 : block ? 1 : fluid.getHeight(level, pos) - .07));
        }
        return top;
    }

    /**
     * ViaFabricPlus applies the 1.12.2 rule on older versions, where the game reports water only once the feet are
     * 0.4 blocks below it. The player then sank before Jesus took over, so the surface is checked here as well.
     */
    private static boolean touchesWater(LocalPlayer player) {
        if (player.isInWater()) return true;
        var box = player.getBoundingBox().deflate(.001);
        var level = player.level();
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY, box.minZ),
                BlockPos.containing(box.maxX, box.minY, box.maxZ))) {
            var fluid = level.getFluidState(pos);
            if (fluid.is(FluidTags.WATER) && pos.getY() + fluid.getHeight(level, pos) > box.minY) return true;
        }
        return false;
    }

    public VoxelShape liquidCollision(BlockPos pos, VoxelShape vanilla) {
        if (!module.active() || !mode.value().equals("RewoundAdjust")) return vanilla;
        var client = Minecraft.getInstance();
        LocalPlayer player = client.player;
        if (player == null || player.isShiftKeyDown() || player.isInWater() || player.isInLava() || player.fallDistance > 3.0) {
            return vanilla;
        }
        if (player.getY() >= pos.getY() + 0.99) {
            return Shapes.block();
        }
        return vanilla;
    }

    public boolean supportsFeet(LocalPlayer player) {
        if (!module.active() || !mode.value().equals("RewoundAdjust") || player == null || player.level() == null) {
            return false;
        }
        BlockPos below = BlockPos.containing(player.getX(), player.getY() - 0.1, player.getZ());
        return !player.level().getBlockState(below).getFluidState().isEmpty() && !player.isInWater() && !player.isInLava();
    }
}
