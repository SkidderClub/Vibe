package dev.vibe.fabric.module;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.render.NanoGlow;
import dev.vibe.fabric.rotation.MoveFix;
import dev.vibe.movement.OrbitSteering;
import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Port of Legacy's TargetStrafeModule using shared OrbitSteering and MoveFix forced movement. */
public final class TargetStrafeModule {
    private static final String OWNER = "targetstrafe";

    public final Option targetMode = Option.choice("Target", "Combat Target", "Combat Target", "Nearest Target");
    public final Option radius = Option.decimal("Radius", 2.5, 1.0, 6.0, 0.1);
    public final Option range = Option.decimal("Target Range", 8.0, 3.0, 16.0, 0.5);
    public final Option direction = Option.choice("Direction", "Automatic", "Automatic", "Left", "Right");
    public final Option aggressive = Option.toggle("Aggressive", false);
    public final Option onlyKillaura = Option.toggle("Only While Killaura", false);
    public final Option onlySpeed = Option.toggle("Only While Speed", false);
    public final Option onlyFly = Option.toggle("Only While Fly", false);
    public final Option holdJump = Option.toggle("Only While Jump Key", false);
    public final Option autoJump = Option.toggle("Auto Jump", true);
    public final Option voidCheck = Option.toggle("Void Check", true);
    public final Option preview = Option.toggle("Draw Radius", true);
    public final Option glow = Option.toggle("Radius Glow", false).when(preview::on);
    public final Option radiusColorMode = Option.choice("Radius Color Mode", "Static", "Static", "Rainbow", "Fade")
            .when(preview::on);
    public final Option color = Option.color("Radius Color", "#7ACFFF").when(preview::on);
    public final Option radiusFadeColor = Option.color("Radius Fade Color", "#C078FF")
            .when(() -> preview.on() && radiusColorMode.value().equals("Fade"));
    public final Option radiusRotateSpeed = Option.decimal("Radius Rotate Speed", 0.25, 0.0, 2.0, 0.05)
            .when(() -> preview.on() && !radiusColorMode.value().equals("Static"));
    public final Option lineStyle = Option.choice("Radius Style", "Line", "Line", "Dots", "Dotted Line", "Hexagon")
            .when(preview::on);
    public final Option lineWidth = Option.decimal("Radius Line Width", 1.5, 0.5, 6.0, 0.5)
            .when(() -> preview.on() && !lineStyle.value().equals("Dots"));
    public final Option dotSize = Option.decimal("Radius Dot Size", 3.0, 1.0, 8.0, 0.5)
            .when(() -> preview.on() && lineStyle.value().equals("Dots"));
    public final Option marks = Option.number("Radius Marks", 28, 6, 72, 1)
            .when(() -> preview.on() && (lineStyle.value().equals("Dots") || lineStyle.value().equals("Dotted Line")));
    public final Option dashLength = Option.number("Radius Dash (%)", 50, 10, 90, 5)
            .when(() -> preview.on() && lineStyle.value().equals("Dotted Line"));

    public final Module module = Modules.toggle("Targetstrafe", "Movement",
            "Circle a filtered target using shared MoveFix movement ownership", false,
            targetMode, radius, range, direction, aggressive, onlyKillaura, onlySpeed, onlyFly,
            holdJump, autoJump, voidCheck, preview, glow, radiusColorMode, color, radiusFadeColor,
            radiusRotateSpeed, lineStyle, lineWidth, dotSize, marks, dashLength);

    private LivingEntity target;
    private int side = 1;
    private int lastManualSide;
    private boolean wallContact;
    private boolean approaching;
    private double[] steering;
    private long lastRadiusFrame;
    private double radiusPhase;

    public void input(LocalPlayer player, boolean controlling) {
        MoveFix.clearForcedMovement(OWNER);
        LivingEntity previous = target;
        target = null;
        steering = null;
        var client = Minecraft.getInstance();
        if (!module.active() || !controlling || !dependenciesActive() || MoveFix.hasForcedMovement()
                || player.input.keyPresses.shift() || player.input.getMoveVector().y < 0f
                || MovementSupport.inLiquid(player) || player.isPassenger() || player.onClimbable()
                || holdJump.on() && !client.options.keyJump.isDown()) {
            return;
        }
        LivingEntity selected = select(player);
        if (selected == null) return;
        double activation = radius.decimal() + (selected == previous ? 0.35 : 0.0);
        double horizontal = Math.hypot(player.getX() - selected.getX(), player.getZ() - selected.getZ());
        boolean flying = VibeFabric.MODULES.movement.fly.module.active();
        if (!aggressive.on() && (flying ? horizontal * horizontal : player.distanceToSqr(selected)) > activation * activation) {
            return;
        }
        if (selected != previous) {
            wallContact = false;
            approaching = aggressive.on() && horizontal > radius.decimal();
        }
        if (!aggressive.on()) approaching = false;
        else if (approaching) approaching = horizontal > radius.decimal();
        else if (horizontal > radius.decimal() + 0.35) approaching = true;

        target = selected;
        if (direction.value().equals("Left")) side = 1;
        else if (direction.value().equals("Right")) side = -1;
        boolean automatic = direction.value().equals("Automatic");
        int manual = (int) Math.signum(player.input.getMoveVector().x);
        if (automatic && manual != 0 && manual != lastManualSide) side = manual;
        lastManualSide = manual;
        int preferred = side;
        boolean contact = player.horizontalCollision;
        if (!approaching && automatic && contact && !wallContact) preferred = -side;
        wallContact = contact;

        double[] vec = directionVector(player, selected, preferred);
        if (!safeStep(player, vec, flying)) {
            if (approaching || !automatic) return;
            preferred = -preferred;
            vec = directionVector(player, selected, preferred);
            if (!safeStep(player, vec, flying)) return;
        }
        side = preferred;
        steering = vec;
        float yaw = MoveFix.angles(player).yaw();
        float[] keys = OrbitSteering.analogKeys(vec[0], vec[1], yaw);
        boolean jump = player.input.keyPresses.jump() || shouldAutoJump(player, vec, flying);
        MoveFix.setForcedMovement(OWNER, keys[0], keys[1], jump);
    }

    public void tick(Minecraft client) {
        if (!module.active() || !MovementSupport.controlling(client) || !dependenciesActive()) {
            release();
        }
    }

    public double[] speedDirection() {
        if (!module.active() || steering == null || !dependenciesActive()) return null;
        return MoveFix.ownsForcedMovement(OWNER) ? steering : null;
    }

    public void render() {
        if (!module.active() || target == null || !target.isAlive() || !preview.on()) {
            lastRadiusFrame = 0;
            return;
        }
        float partial = Minecraft.getInstance().gameRenderer.gameRenderState().levelRenderState.cameraRenderState.cameraEntityPartialTicks;
        Vec3 center = target.getPosition(partial);
        double x = center.x, y = center.y + target.getBoundingBox().minY - target.getY() + .03, z = center.z;
        boolean dots = lineStyle.value().equals("Dots");
        boolean dashed = lineStyle.value().equals("Dotted Line");
        boolean hexagon = lineStyle.value().equals("Hexagon");
        boolean gradient = !radiusColorMode.value().equals("Static");
        long now = gradient ? System.nanoTime() : 0;
        if (lastRadiusFrame != 0 && gradient) {
            radiusPhase = (radiusPhase + (now - lastRadiusFrame) * 1E-9 * radiusRotateSpeed.decimal()) % 1.0;
        }
        lastRadiusFrame = now;

        int count = hexagon ? (gradient ? 72 : 6) : (dots || dashed ? marks.number() : 64);
        int vertices = dashed ? count * 2 : count;
        List<Vec3> ring = new ArrayList<>(vertices);
        double dash = dashLength.number() / 100.0;
        double outerRadius = radius.decimal();
        double hexHalf = Math.PI / 6.0;
        for (int i = 0; i < vertices; i++) {
            double turn = dashed ? (i / 2 + (i % 2) * dash) / count : (double) i / count;
            double angle = turn * 2.0 * Math.PI;
            double dist = outerRadius;
            if (hexagon && gradient) {
                dist *= Math.cos(hexHalf) / Math.cos(angle % (2.0 * hexHalf) - hexHalf);
            }
            ring.add(new Vec3(x + Math.cos(angle) * dist, y, z + Math.sin(angle) * dist));
        }
        float width = (float) (dots ? dotSize.decimal() : lineWidth.decimal());
        if (glow.on()) {
            Vec3[] points = ring.toArray(Vec3[]::new);
            int[] colors = new int[vertices];
            for (int i = 0; i < vertices; i++) {
                double turn = dashed ? (i / 2 + (i % 2) * dash) / count : (double)i / count;
                colors[i] = radiusColor(turn - radiusPhase);
            }
            if (dashed) NanoGlow.dashed(points, colors, width);
            else NanoGlow.path(points, colors, !dots, dots, width);
            return;
        }
        if (dots) {
            for (int i = 0; i < ring.size(); i++) {
                Gizmos.point(ring.get(i), radiusColor((double) i / count - radiusPhase), width);
            }
        } else if (dashed) {
            for (int i = 0; i + 1 < ring.size(); i += 2) {
                Gizmos.line(ring.get(i), ring.get(i + 1), radiusColor((double) (i / 2) / count - radiusPhase), width);
            }
        } else {
            for (int i = 0; i < ring.size(); i++) {
                Vec3 a = ring.get(i);
                Vec3 b = ring.get((i + 1) % ring.size());
                Gizmos.line(a, b, radiusColor((double) i / count - radiusPhase), width);
            }
        }
    }

    public boolean hasRadiusGlow() {
        return module.active() && target != null && target.isAlive() && preview.on() && glow.on();
    }

    private int radiusColor(double turn) {
        int primary = color.argb();
        double phase = turn - Math.floor(turn);
        if (radiusColorMode.value().equals("Rainbow")) {
            return (primary & 0xFF000000) | (Color.HSBtoRGB((float) phase, 0.65f, 1.0f) & 0xFFFFFF);
        }
        if (radiusColorMode.value().equals("Fade")) {
            float blend = (float) (0.5 - 0.5 * Math.cos(phase * 2.0 * Math.PI));
            return blend(primary, radiusFadeColor.argb(), blend);
        }
        return primary;
    }

    private static int blend(int a, int b, float t) {
        int aa = (a >>> 24) & 0xFF, ar = (a >>> 16) & 0xFF, ag = (a >>> 8) & 0xFF, ab = a & 0xFF;
        int ba = (b >>> 24) & 0xFF, br = (b >>> 16) & 0xFF, bg = (b >>> 8) & 0xFF, bb = b & 0xFF;
        return (Math.round(aa + (ba - aa) * t) << 24)
                | (Math.round(ar + (br - ar) * t) << 16)
                | (Math.round(ag + (bg - ag) * t) << 8)
                | Math.round(ab + (bb - ab) * t);
    }

    private double[] directionVector(LocalPlayer player, LivingEntity selected, int sign) {
        if (approaching) {
            double dx = selected.getX() - player.getX();
            double dz = selected.getZ() - player.getZ();
            double len = Math.max(1e-4, Math.hypot(dx, dz));
            return new double[]{dx / len, dz / len};
        }
        return OrbitSteering.direction(player.getX() - selected.getX(), player.getZ() - selected.getZ(),
                radius.decimal(), sign, player.getYRot());
    }

    private boolean safeStep(LocalPlayer player, double[] vec, boolean flying) {
        if (!(player.level() instanceof ClientLevel level)) return false;
        AABB ahead = player.getBoundingBox().move(vec[0] * 0.6, 0, vec[1] * 0.6);
        if (!MovementSupport.loaded(level, ahead)) return false;
        if (flying) return level.noBlockCollision(player, ahead);
        if (!voidCheck.on()) return true;
        return !level.noBlockCollision(player, ahead.expandTowards(0, -1.6, 0));
    }

    private boolean shouldAutoJump(LocalPlayer player, double[] vec, boolean flying) {
        if (flying || !autoJump.on() || !player.onGround()) return false;
        AABB ahead = player.getBoundingBox().move(vec[0] * 0.6, 0, vec[1] * 0.6);
        return !player.level().noBlockCollision(player, ahead)
                && player.level().noBlockCollision(player, ahead.move(0, 1.25, 0));
    }

    private boolean dependenciesActive() {
        boolean speedActive = VibeFabric.MODULES.movement.speed.module.active();
        boolean flyActive = VibeFabric.MODULES.movement.fly.module.active();
        boolean killauraActive = VibeFabric.MODULES.combat != null && VibeFabric.MODULES.combat.killauraActive();
        return (!onlyKillaura.on() || killauraActive)
                && (!onlySpeed.on() && !onlyFly.on()
                || onlySpeed.on() && !flyActive && speedActive
                || onlyFly.on() && flyActive);
    }

    private LivingEntity select(LocalPlayer player) {
        LivingEntity combatTarget = VibeFabric.MODULES.combat != null ? VibeFabric.MODULES.combat.currentTarget() : null;
        if (valid(player, combatTarget)) return combatTarget;
        if (!targetMode.value().equals("Nearest Target")) return null;
        if (!(player.level() instanceof ClientLevel level)) return null;
        double best = range.decimal() * range.decimal();
        LivingEntity picked = null;
        for (Entity entity : level.entitiesForRendering()) {
            if (entity instanceof LivingEntity living && valid(player, living)) {
                double d = player.distanceToSqr(living);
                if (d < best) {
                    best = d;
                    picked = living;
                }
            }
        }
        return picked;
    }

    private boolean valid(LocalPlayer player, LivingEntity entity) {
        return entity != null && entity != player && entity.isAlive()
                && player.distanceToSqr(entity) <= range.decimal() * range.decimal()
                && VibeFabric.MODULES.targets.canTarget(entity);
    }

    public void release() {
        target = null;
        steering = null;
        wallContact = false;
        approaching = false;
        lastManualSide = 0;
        lastRadiusFrame = 0;
        MoveFix.clearForcedMovement(OWNER);
    }
}
