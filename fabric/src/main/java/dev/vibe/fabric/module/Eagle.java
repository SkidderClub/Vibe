package dev.vibe.fabric.module;

import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.phys.Vec3;

/** The Legacy footprint check, applied to the current native input sample. */
final class Eagle {
    private final Option safeWalk = Option.toggle("GodBridge SafeWalk", false);
    private final Option distance = Option.decimal("Block End Distance", .18, .02, .8, .01);
    private final Option blocks = Option.toggle("Holding Blocks", true);
    private final Option backwards = Option.toggle("Walking Backwards", true);
    private final Option pitch = Option.number("Look Down Pitch", 0, 0, 90, 1);
    private final Option onlyNotSneaking = Option.toggle("Only When Not Sneaking", true);
    private final Option requireSneak = Option.toggle("Require Sneak", false);
    private final Option randomized = Option.toggle("Randomize Unsneak", true).when(() -> !safeWalk.on());
    private final Option range = Option.range("Unsneak Range", 100, 200, 0, 500, 5)
            .when(() -> !safeWalk.on() && randomized.on());
    private final Option delay = Option.number("Unsneak Delay", 100, 0, 500, 5)
            .when(() -> !safeWalk.on() && !randomized.on());
    final Module module = Modules.toggle("Eagle", "Movement", "Sneak at unsupported block edges", false,
            safeWalk, distance, blocks, backwards, pitch, onlyNotSneaking, requireSneak, randomized, range, delay);

    private LocalPlayer assisted;
    private long releaseAt;

    void input(LocalPlayer player, boolean controlling) {
        if (assisted != player) reset();
        if (!module.active() || !controlling || !allowed(player)) {
            reset();
            return;
        }
        boolean atEdge = atEdge(player);
        if (safeWalk.on()) {
            reset();
            if (atEdge) player.setDeltaMovement(0, player.getDeltaMovement().y, 0);
            return;
        }
        if (atEdge) {
            assisted = player;
            releaseAt = 0;
        } else if (assisted != null) {
            long now = System.nanoTime() / 1_000_000L;
            if (releaseAt == 0) releaseAt = now + (randomized.on()
                    ? ThreadLocalRandom.current().nextInt((int)range.lower(), (int)range.upper() + 1) : delay.number());
            if (now >= releaseAt) reset();
        }
        if (assisted == player) {
            Input keys = player.input.keyPresses;
            player.input.keyPresses = new Input(keys.forward(), keys.backward(), keys.left(), keys.right(),
                    keys.jump(), true, keys.sprint());
        }
    }

    private boolean allowed(LocalPlayer player) {
        var binding = InputConstants.getKey(Minecraft.getInstance().options.keyShift.saveString());
        boolean sneaking = binding.getType() == InputConstants.Type.KEYBOARD
                && !binding.equals(InputConstants.UNKNOWN) && InputConstants.isKeyDown(binding.getValue());
        return player.getXRot() >= pitch.number() && (!requireSneak.on() || sneaking)
                && (!onlyNotSneaking.on() || !sneaking)
                && (!blocks.on() || player.getMainHandItem().getItem() instanceof BlockItem)
                && (backwards.on() || player.input.getMoveVector().y >= 0);
    }

    private boolean atEdge(LocalPlayer player) {
        if (!player.onGround()) return false;
        Vec3 motion = player.getDeltaMovement();
        double x = motion.x, z = motion.z;
        if (Math.abs(x) + Math.abs(z) < .001) {
            var input = player.input.getMoveVector();
            double yaw = Math.toRadians(player.getYRot());
            x = -Math.sin(yaw) * input.y + Math.cos(yaw) * input.x;
            z = Math.cos(yaw) * input.y + Math.sin(yaw) * input.x;
            double length = Math.hypot(x, z);
            if (length < .001) return false;
            double probe = (.10 + distance.decimal() * .25) / length;
            x *= probe;
            z *= probe;
        }
        var feet = player.getBoundingBox().deflate(.2, 0, .2).move(x, -1, z);
        return MovementModules.loaded(player, feet) && !player.level().getBlockCollisions(player, feet).iterator().hasNext();
    }

    private void reset() { assisted = null; releaseAt = 0; }
}
