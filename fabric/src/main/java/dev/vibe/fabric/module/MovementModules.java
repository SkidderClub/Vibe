package dev.vibe.fabric.module;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.rotation.MoveFix;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class MovementModules {
    public final Option reverseMode = Option.choice("Mode", "Pull", "Instant", "Pull");
    public final Option voidCheck = Option.toggle("Void Check", true);
    public final Option maximumDrop = Option.decimal("Maximum Drop", 3, .5, 8, .1);
    public final Option pullSpeed = Option.decimal("Pull Speed", .5, .1, 2, .05).when(() -> reverseMode.value().equals("Pull"));
    public final Module reverseStep = Modules.toggle("Reverse Step", "Movement",
            "Descend supported ledges; Instant drops directly, Pull accelerates down", false,
            reverseMode, voidCheck, maximumDrop, pullSpeed);

    public final Option edgeDistance = Option.decimal("Edge Distance", 0, 0, .8, .01);
    public final Module parkour = Modules.toggle("Parkour", "Movement",
            "Jump at unsupported edges using Eagle's future-footprint collision check", false, edgeDistance);
    final Eagle eagle = new Eagle();
    public boolean eagleActive() { return eagle.module.active(); }
    public final StepModule step = new StepModule();
    public final NoFallModule noFall = new NoFallModule();
    public final AntiVoidModule antiVoid = new AntiVoidModule();
    public final JesusModule jesus = new JesusModule();
    public final PhaseModule phase = new PhaseModule();
    public final SpeedModule speed = new SpeedModule();
    public final FlyModule fly = new FlyModule();
    public final LongJumpModule longJump = new LongJumpModule();
    public final AntiAimModule antiAim = new AntiAimModule();
    public final TeleportModule teleport = new TeleportModule();
    public final AntiAFKModule antiAfk = new AntiAFKModule();
    public final AutoWalkModule autoWalk = new AutoWalkModule();
    public final JumpLeagueModule jumpLeague = new JumpLeagueModule();
    public final TargetStrafeModule targetStrafe = new TargetStrafeModule();
    public final ElytraSwapModule elytraSwap = new ElytraSwapModule();

    private LocalPlayer descentPlayer;
    private boolean grounded;
    private int sinceGround;

    public void tick(Minecraft client) {
        step.tick(client);
        noFall.tick(client);
        antiVoid.tick(client);
        jesus.tick(client);
        phase.tick(client);
        speed.tick(client);
        fly.tick(client);
        longJump.tick(client);
        antiAim.tick(client);
        teleport.tick(client);
        antiAfk.tick(client);
        autoWalk.tick(client);
        jumpLeague.tick(client);
        targetStrafe.tick(client);
    }

    public void render() {
        targetStrafe.render();
        teleport.render();
        autoWalk.render();
        jumpLeague.render();
    }

    public void input(LocalPlayer player) {
        var client = Minecraft.getInstance();
        boolean controlling = client.gui.screen() == null && client.mouseHandler.isMouseGrabbed()
                && player.isAlive() && !player.isPassenger() && !VibeFabric.CAMERA.flying();
        if (!controlling || !reverseStep.active() || descentPlayer != player) {
            descentPlayer = controlling && reverseStep.active() ? player : null;
            grounded = false;
            sinceGround = 20;
        } else {
            reverseStep(player);
        }
        if (controlling && parkour.active()) parkour(player);
        step.input(player, controlling);
        eagle.input(player, controlling);
        antiAfk.input(player);
        autoWalk.input(player);
        targetStrafe.input(player, controlling);
        VibeFabric.MODULES.autoFarm.moveInput(player);
        elytraSwap.input(player);
        // Last, because the plan only works with exactly its own keys.
        jumpLeague.input(player);
    }

    private void reverseStep(LocalPlayer player) {
        boolean now = player.onGround();
        sinceGround = now ? 0 : sinceGround + 1;
        Input keys = player.input.keyPresses;
        Vec3 motion = player.getDeltaMovement();
        if (!now && sinceGround <= 4 && grounded && !keys.jump() && !keys.shift()
                && !player.isInWater() && !player.isInLava() && !player.onClimbable() && motion.y <= .01) {
            AABB box = player.getBoundingBox();
            double distance = maximumDrop.decimal();
            AABB swept = box.expandTowards(0, -distance, 0);
            if (!loaded(player, swept)) return;
            boolean supported = false;
            for (var shape : player.level().getBlockCollisions(player, swept)) {
                for (AABB support : shape.toAabbs()) {
                    if (support.maxX <= box.minX || support.minX >= box.maxX
                            || support.maxZ <= box.minZ || support.minZ >= box.maxZ) continue;
                    double drop = box.minY - support.maxY;
                    if (drop > .02 && drop <= distance) { distance = drop; supported = true; }
                }
            }
            if (supported || !voidCheck.on()) {
                if (reverseMode.value().equals("Instant")) player.move(MoverType.SELF, new Vec3(0, -distance, 0));
                else player.setDeltaMovement(motion.x, Math.min(motion.y, -pullSpeed.decimal()), motion.z);
            }
        }
        grounded = now || sinceGround <= 3;
    }

    private void parkour(LocalPlayer player) {
        Input keys = player.input.keyPresses;
        if (keys.shift() || keys.jump() || !player.onGround() || player.isInWater() || player.onClimbable()) return;
        var movement = MoveFix.movement(player, player.input.getMoveVector());
        if (movement.x == 0 && movement.y == 0) return;
        double yaw = Math.toRadians(player.getYRot());
        double dx = -Math.sin(yaw) * movement.y + Math.cos(yaw) * movement.x;
        double dz = Math.cos(yaw) * movement.y + Math.sin(yaw) * movement.x;
        double probe = (Math.max(.12, player.getDeltaMovement().horizontalDistance()) + edgeDistance.decimal()) / Math.hypot(dx, dz);
        AABB box = player.getBoundingBox();
        AABB feet = new AABB(box.minX + .2, box.minY - .08, box.minZ + .2,
                box.maxX - .2, box.minY + .001, box.maxZ - .2).move(dx * probe, 0, dz * probe);
        AABB headroom = new AABB(box.minX, box.maxY, box.minZ, box.maxX, box.maxY + .5, box.maxZ);
        if (loaded(player, feet) && !player.level().getBlockCollisions(player, feet).iterator().hasNext()
                && !player.level().getBlockCollisions(player, headroom).iterator().hasNext()) {
            player.input.keyPresses = new Input(keys.forward(), keys.backward(), keys.left(), keys.right(), true, keys.shift(), keys.sprint());
        }
    }

    public static boolean loaded(LocalPlayer player, AABB bounds) {
        for (int x = Mth.floor(bounds.minX) >> 4; x <= Mth.floor(bounds.maxX) >> 4; x++) {
            for (int z = Mth.floor(bounds.minZ) >> 4; z <= Mth.floor(bounds.maxZ) >> 4; z++) {
                if (!player.level().getChunkSource().hasChunk(x, z)) return false;
            }
        }
        return true;
    }
}
