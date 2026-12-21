package dev.vibe.fabric.render;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.HitmarkerSettings;
import java.awt.Color;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

final class HitmarkerEffects {
    private static final String CROSSHAIR = "2D (Crosshair)", WORLD = "3D (World)", TORUS = "Torus",
            HOLOGRAM = "Hologram", PARTICLE = "Particle", COMIC = "Comic", SOUNDS = "Sounds";
    static final String[] WORDS = {"POW!", "BAM!", "WHAM!", "KAPOW!", "BONK!"};
    private static final HitmarkerSettings S = VibeFabric.MODULES.visuals.hit;
    private static final long CONFIRM_WINDOW = 600;
    private final Map<Integer, Contact> pending = new HashMap<>();
    private final ArrayDeque<Marker> markers = new ArrayDeque<>();
    private final ArrayDeque<Marker> rings = new ArrayDeque<>();
    private final ArrayDeque<Ghost> ghosts = new ArrayDeque<>();
    private final ArrayDeque<Word> words = new ArrayDeque<>();
    private final ArrayDeque<Particle> particles = new ArrayDeque<>();
    private long crosshair, lastTorus, lastGhost, lastParticle;

    void clear() {
        pending.clear();
        markers.clear();
        rings.clear();
        ghosts.clear();
        words.clear();
        particles.clear();
        crosshair = lastTorus = lastGhost = lastParticle = 0;
    }

    void attack(LivingEntity target, long now) {
        var client = Minecraft.getInstance();
        if (client.player == null) return;
        Vec3 eyes = client.player.getEyePosition();
        Vec3 look = client.player.getViewVector(1);
        Vec3 impact = client.hitResult instanceof EntityHitResult hit && hit.getEntity() == target ? hit.getLocation()
                : target.getBoundingBox().clip(eyes, eyes.add(look.scale(12))).orElse(target.getBoundingBox().getCenter());
        pending.put(target.getId(), new Contact(target, impact, look, now));
    }

    void confirm(LivingEntity target, long now) {
        Contact contact = pending.remove(target.getId());
        if (contact == null || contact.target != target || now - contact.time > CONFIRM_WINDOW) return;
        crosshair = now;
        Vec3 origin = target.position().add(0, target.getBbHeight() * .75, 0);
        var marker = new Marker(contact.impact, contact.look, now);
        if (has(WORLD)) add(markers, marker, 24);
        if (has(TORUS) && now - lastTorus >= S.torusDelay.getInt()) {
            add(rings, marker, 18);
            lastTorus = now;
        }
        if (has(HOLOGRAM) && now - lastGhost >= S.hologramDelay.getInt() && target instanceof AbstractClientPlayer avatar) {
            var pose = SkeletalRenderer.pose(avatar, 1);
            if (pose != null) {
                add(ghosts, new Ghost(ImpactRenderer.freeze(pose), now), 16);
                lastGhost = now;
            }
        }
        var random = ThreadLocalRandom.current();
        if (has(COMIC)) {
            int first = random.nextInt(WORDS.length);
            for (int i = 0; i < S.comicCount.getInt(); i++) {
                double offset = (i - (S.comicCount.getInt() - 1) * .5) * .27;
                add(words, new Word((first + i) % WORDS.length, origin, offset, (float)Math.toRadians(random.nextFloat() * 26 - 13), now), 40);
            }
        }
        if (has(PARTICLE) && now - lastParticle >= S.particleSettings.delay.getInt()) {
            var p = S.particleSettings;
            lastParticle = now;
            for (int i = 0; i < p.count.getInt(); i++) {
                double angle = random.nextDouble() * Math.TAU, speed = p.speed.getDouble() * (.3 + random.nextDouble() * .7);
                double lift = p.lift.getDouble() * (.4 + random.nextDouble() * .6);
                Vec3 velocity = new Vec3(Math.cos(angle) * speed, lift, Math.sin(angle) * speed)
                        .subtract(contact.look.scale(p.speed.getDouble() * .25)).scale(.05);
                add(particles, new Particle(contact.impact.subtract(contact.look.scale(.035)), velocity,
                        p.size.getFloat() * (.75f + random.nextFloat() * .5f), now,
                        p.lifetime.getInt() * (.8 + random.nextDouble() * .35), random.nextFloat()), p.limit.getInt());
            }
        }
        if (has(SOUNDS) && S.soundVolume.getInt() > 0) {
            String cue = S.sound.getValue().toLowerCase(java.util.Locale.ROOT).replace(' ', '_');
            Minecraft.getInstance().getSoundManager().play(new SimpleSoundInstance(
                    Identifier.fromNamespaceAndPath("vibe", "hitmarker." + cue), SoundSource.PLAYERS,
                    S.soundVolume.getFloat() / 100, 1, RandomSource.create(), false, 0,
                    net.minecraft.client.resources.sounds.SoundInstance.Attenuation.NONE, 0, 0, 0, true));
        }
    }

    void tick(ClientLevel level, long now) {
        pending.values().removeIf(contact -> now - contact.time > CONFIRM_WINDOW);
        markers.removeIf(m -> !has(WORLD) || now - m.time >= S.duration.getInt());
        rings.removeIf(m -> !has(TORUS) || now - m.time >= S.torusLifetime.getInt());
        ghosts.removeIf(g -> !has(HOLOGRAM) || now - g.time >= S.hologramLifetime.getInt());
        words.removeIf(w -> !has(COMIC) || now - w.time >= S.comicDuration.getInt());
        var settings = S.particleSettings;
        particles.removeIf(p -> !has(PARTICLE) || now - p.time >= p.life || !level.hasChunkAt(BlockPos.containing(p.at)));
        while (particles.size() > settings.limit.getInt()) particles.removeFirst();
        for (Particle p : particles) {
            Vec3 velocity = p.velocity.add(0, -settings.gravity.getDouble() / 400, 0);
            Vec3 delta = Entity.collideBoundingBox(CollisionContext.empty(), velocity,
                    AABB.ofSize(p.at, 2*p.size, 2*p.size, 2*p.size), level, java.util.List.of());
            p.previous = p.at;
            p.at = p.at.add(delta);
            double bounce = settings.bounce.getDouble();
            double friction = delta.y != velocity.y && velocity.y < 0 ? 1 - settings.friction.getDouble() : 1;
            p.velocity = new Vec3(velocity.x * friction * (delta.x == velocity.x ? 1 : -bounce),
                    delta.y == velocity.y ? velocity.y : Math.abs(velocity.y) < .035 ? 0 : -velocity.y * (velocity.y < 0 ? Math.min(.92, bounce * 1.25) : bounce),
                    velocity.z * friction * (delta.z == velocity.z ? 1 : -bounce))
                    .scale(Math.exp(-settings.drag.getDouble() * .05));
        }
    }

    void hud(GuiGraphicsExtractor graphics, long now) {
        if (!has(CROSSHAIR) || crosshair == 0) return;
        float age = progress(now, crosshair, S.duration.getInt());
        if (age >= 1) return;
        int color = VisualWorld.alpha(S.color.getArgb(), S.fade.isEnabled() ? 1 - age : 1);
        float size = S.size2d.getFloat() * (.72f + age * .28f), width = S.width2d.getFloat() / Minecraft.getInstance().getWindow().getGuiScale();
        var pose = graphics.pose();
        for (int i = 0; i < 4; i++) {
            float gap = Math.max(2, size * .38f);
            pose.pushMatrix().translate(graphics.guiWidth() / 2f, graphics.guiHeight() / 2f)
                    .rotate((float)(Math.PI * (.25 + i * .5))).translate(gap * 1.414f, -width / 2)
                    .scale((size - gap) * 1.414f, width);
            graphics.fill(0, 0, 1, 1, color);
            pose.popMatrix();
        }
    }

    private final ImpactRenderer materials = new ImpactRenderer();

    void close() { materials.close(); }

    boolean hasMaterials() { return !markers.isEmpty() || !rings.isEmpty() || !ghosts.isEmpty() || !words.isEmpty() || !particles.isEmpty(); }

    void materials(com.mojang.blaze3d.pipeline.RenderTarget main,
                   net.minecraft.client.renderer.state.level.CameraRenderState camera, long now) {
        if (!main.hasDepth() || !hasMaterials()) { close(); return; }
        materials.begin(main, !rings.isEmpty(), !ghosts.isEmpty() && S.hologramGlow.isEnabled());
        for (Marker hit : rings) {
            float age = progress(now, hit.time, S.torusLifetime.getInt());
            if (age < 1) materials.torus(main, camera, hit.at, hit.look, age);
        }
        for (Ghost ghost : ghosts) {
            float age = progress(now, ghost.time, S.hologramLifetime.getInt());
            if (age < 1) materials.ghost(main, camera, ghost.model, hologramColor(age), hologramOpacity(age));
        }
        materials.finish(main);
        sprites(main, camera, now);
        worldMarkers(now);
    }

    private static int hologramColor(float age) {
        return S.hologramColorFade.isEnabled() ? VisualWorld.blend(S.hologramColor.getArgb(), S.hologramEndColor.getArgb(), age)
                : S.hologramColor.getArgb();
    }

    private static float hologramOpacity(float age) {
        return fade(age, S.hologramFade.isEnabled(), S.hologramEasing.getValue())
                * (1 - S.hologramTransparency.getFloat() / 100) * (hologramColor(age) >>> 24) / 255f;
    }

    private void worldMarkers(long now) {
        for (Marker hit : markers) {
            float age = progress(now, hit.time, S.duration.getInt());
            if (age >= 1) continue;
            float amount = !S.fade.isEnabled() || S.fadeEasing.is("Linear") ? 1 - age
                    : S.fadeEasing.is("Ease In") ? (1 - age) * (1 - age) : 1 - age * age;
            float opacity = S.fade.isEnabled() ? amount : 1;
            double size = S.size3d.getDouble() * (S.worldAnimation.is("Expand") ? .62 + (1 - amount) * 1.35 : 1);
            Vec3 right = right(hit.look);
            Vec3 up = right.cross(hit.look).normalize();
            var points = new Vec3[8];
            double gap = Math.min(size * .86, Math.max(.005, S.gap3d.getDouble()));
            for (int i = 0; i < 4; i++) {
                Vec3 axis = right.scale(i < 2 ? -1 : 1).add(up.scale(i % 2 == 0 ? -1 : 1));
                points[i * 2] = hit.at.add(axis.scale(gap));
                points[i * 2 + 1] = hit.at.add(axis.scale(size));
            }
            if (S.outline3d.isEnabled()) markerLines(points, S.outlineColor3d.getArgb(), opacity, S.width3d.getFloat() + 1.5f);
            markerLines(points, S.color.getArgb(), opacity, S.width3d.getFloat());
        }
    }

    private static void markerLines(Vec3[] points, int color, float opacity, float width) {
        int[] colors = new int[points.length];
        java.util.Arrays.fill(colors, VisualWorld.alpha(color, opacity));
        NanoGlow.lines(points, colors, width, !S.throughWalls.isEnabled());
    }

    private void sprites(com.mojang.blaze3d.pipeline.RenderTarget main,
                         net.minecraft.client.renderer.state.level.CameraRenderState camera, long now) {
        for (Word word : words) {
            float age = progress(now, word.time, S.comicDuration.getInt());
            float pop = Math.min(1, age * 8);
            float scale = (.55f + .65f * (1 - (1 - pop) * (1 - pop)) - .2f * age) * .033f * S.comicSize.getFloat();
            int color = VisualWorld.alpha(S.comicColor.getArgb(), Math.min(1, (1 - age) * 2));
            Vec3 offset = new Vec3(word.offset * (1 + age), .2 + age * .55 + Math.abs(word.offset) * .45, 0);
            var relative = camera.orientation.transform(offset.toVector3f());
            materials.sprite(word.at.add(relative.x, relative.y, relative.z), 40 * scale, 10 * scale,
                    word.angle, word.glyph, S.comicWalls.isEnabled(), color);
        }
        materials.flush(main, camera, false);
        var p = S.particleSettings;
        for (int pass = p.glow.isEnabled() ? 0 : 1; pass <= 1; pass++) {
            boolean glow = pass == 0;
            for (Particle part : particles) {
                float age = progress(now, part.time, part.life);
                int color = switch (p.colorMode.getValue()) {
                    case "Fade" -> VisualWorld.blend(p.color.getArgb(), p.endColor.getArgb(), age);
                    case "Rainbow" -> (p.color.getArgb() & 0xff000000) | (Color.HSBtoRGB((part.seed + age * .3f) % 1, .65f, 1) & 0xffffff);
                    default -> p.color.getArgb();
                };
                float remaining = Math.min(1, (1 - age) / .4f);
                float opacity = fade(1 - remaining, p.fade.isEnabled(), p.easing.getValue());
                Vec3 at = part.previous.lerp(part.at, camera.cameraEntityPartialTicks);
                float radius = part.size * (glow ? p.glowRadius.getFloat() : 1);
                if (glow) opacity *= p.glowStrength.getFloat() * .35f;
                else color = VisualWorld.blend(color, color | 0xffffff, .55f);
                materials.sprite(at, radius, radius, 0, -1, p.throughWalls.isEnabled(), VisualWorld.alpha(color, opacity));
            }
            materials.flush(main, camera, glow);
        }
    }

    private static Vec3 right(Vec3 direction) {
        Vec3 right = direction.cross(new Vec3(0, 1, 0)).normalize();
        return right.lengthSqr() == 0 ? new Vec3(1, 0, 0) : right;
    }

    private static float progress(long now, long start, double lifetime) {
        return (float)Math.clamp((now - start) / lifetime, 0, 1);
    }

    private static float fade(float t, boolean on, String easing) {
        if (!on) return 1;
        return switch (easing) {
            case "Ease In" -> 1 - t * t;
            case "Ease Out" -> (1 - t) * (1 - t);
            case "Smooth" -> 1 - t * t * (3 - 2 * t);
            default -> 1 - t;
        };
    }

    private static boolean has(String mode) { return S.modes.isSelected(mode); }

    private static <T> void add(ArrayDeque<T> queue, T value, int capacity) {
        queue.addLast(value);
        while (queue.size() > capacity) queue.removeFirst();
    }

    private record Contact(LivingEntity target, Vec3 impact, Vec3 look, long time) {}
    private record Marker(Vec3 at, Vec3 look, long time) {}
    private record Word(int glyph, Vec3 at, double offset, float angle, long time) {}
    private record Ghost(ImpactRenderer.Frozen model, long time) {}

    private static final class Particle {
        Vec3 at, previous, velocity;
        final float size, seed;
        final long time;
        final double life;

        Particle(Vec3 at, Vec3 velocity, float size, long time, double life, float seed) {
            this.at = this.previous = at;
            this.velocity = velocity;
            this.size = size;
            this.time = time;
            this.life = life;
            this.seed = seed;
        }
    }
}
