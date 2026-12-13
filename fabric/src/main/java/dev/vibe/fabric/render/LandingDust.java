package dev.vibe.fabric.render;

import dev.vibe.hitmarker.HitParticleSettings;
import java.awt.Color;
import java.util.List;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.TerrainParticle;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoPrimitives;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/** Terrain atlas fragments with Legacy's fixed-step bounce, friction and fade. */
final class LandingDust extends TerrainParticle {
    private final HitParticleSettings settings;
    private final int highlight;
    private final float seed;

    LandingDust(ClientLevel level, Vec3 pos, BlockPos block, BlockState state, double strength, HitParticleSettings settings) {
        super(level, pos.x, pos.y, pos.z, 0, 0, 0, state, block);
        this.settings = settings;
        highlight = 0xff000000 | state.getMapColor(level, block).col;
        quadSize = settings.size.getFloat() * (.75f + random.nextFloat() * .5f);
        double scatter = quadSize * .3;
        setPos(pos.x + (random.nextDouble() - .5) * scatter, pos.y + (random.nextDouble() - .5) * scatter,
                pos.z + (random.nextDouble() - .5) * scatter);
        xo = x;
        yo = y;
        zo = z;
        seed = random.nextFloat();
        lifetime = Math.max(1, (int)Math.ceil(settings.lifetime.getInt() * (.8 + random.nextDouble() * .35) / 50));
        double angle = random.nextDouble() * Math.TAU;
        double speed = settings.speed.getDouble() * (.3 + random.nextDouble() * .7) * strength / 20;
        xd = Math.cos(angle) * speed;
        zd = Math.sin(angle) * speed;
        yd = settings.lift.getDouble() * (.4 + random.nextDouble() * .6) * strength / 20;
    }

    @Override public Layer getLayer() { return Layer.TRANSLUCENT_TERRAIN; }

    AABB bounds() {
        return new AABB(x - quadSize, y - quadSize, z - quadSize, x + quadSize, y + quadSize, z + quadSize);
    }

    @Override public void tick() {
        if (++age >= lifetime || !level.hasChunkAt(BlockPos.containing(x, y, z))) {
            remove();
            return;
        }
        xo = x;
        yo = y;
        zo = z;
        yd = Math.max(-.6, yd - settings.gravity.getDouble() / 400);
        Vec3 delta = Entity.collideBoundingBox(CollisionContext.empty(), new Vec3(xd, yd, zd), bounds(), level, List.of());
        setPos(x + delta.x, y + delta.y, z + delta.z);
        double bounce = settings.bounce.getDouble();
        if (delta.x != xd) xd *= -bounce;
        if (delta.z != zd) zd *= -bounce;
        if (delta.y != yd) {
            if (yd < 0) {
                double friction = 1 - settings.friction.getDouble();
                xd *= friction;
                zd *= friction;
                bounce = Math.min(.92, bounce * 1.25);
            }
            yd = Math.abs(yd) < .035 ? 0 : -yd * bounce;
        }
        double drag = Math.exp(-settings.drag.getDouble() / 20);
        xd *= drag;
        yd *= drag;
        zd *= drag;
        setAlpha(opacity(0));
    }

    private float opacity(float partial) {
        if (!settings.fade.isEnabled()) return 1;
        float t = Math.clamp((1 - (age + partial) / lifetime) / .4f, 0, 1);
        return switch (settings.easing.getValue()) {
            case "Smooth" -> t * t * (3 - 2 * t);
            case "Ease Out" -> t * t;
            default -> t;
        };
    }

    void drawGlow(GizmoPrimitives out, float partial) {
        if (!isAlive()) return;
        float t = Math.clamp((age + partial) / lifetime, 0, 1);
        int tint = switch (settings.colorMode.getValue()) {
            case "Rainbow" -> Color.HSBtoRGB((seed + t * .3f) % 1, .65f, 1);
            case "Fade" -> VisualWorld.blend(settings.color.getArgb(), settings.endColor.getArgb(), t);
            default -> settings.color.getArgb();
        };
        Vec3 at = new Vec3(xo, yo, zo).lerp(new Vec3(x, y, z), partial);
        float size = quadSize * 70;
        float alpha = opacity(partial);
        if (settings.glow.isEnabled()) out.addPoint(at, VisualWorld.alpha(tint, alpha * .16f * settings.glowStrength.getFloat()),
                size * settings.glowRadius.getFloat());
        if (settings.throughWalls.isEnabled()) out.addPoint(at, VisualWorld.alpha(highlight, alpha), size);
    }
}
