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
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.TextGizmo;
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
    private static final String[] WORDS = {"POW!", "BAM!", "WHAM!", "KAPOW!", "BONK!"};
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

    boolean isEmpty() { return markers.isEmpty() && rings.isEmpty() && ghosts.isEmpty() && words.isEmpty() && particles.isEmpty(); }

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
            add(rings, marker, 16);
            lastTorus = now;
        }
        if (has(HOLOGRAM) && now - lastGhost >= S.hologramDelay.getInt() && target instanceof AbstractClientPlayer avatar) {
            var pose = SkeletalRenderer.pose(avatar, 1);
            if (pose != null) {
                add(ghosts, new Ghost(pose, pose.joints(), now), 16);
                lastGhost = now;
            }
        }
        var random = ThreadLocalRandom.current();
        if (has(COMIC)) {
            int first = random.nextInt(WORDS.length);
            for (int i = 0; i < S.comicCount.getInt(); i++) {
                double offset = (i - (S.comicCount.getInt() - 1) * .5) * .27;
                add(words, new Word(WORDS[(first + i) % WORDS.length], origin, contact.look, offset, now), 40);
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
                    AABB.ofSize(p.at, p.size, p.size, p.size), level, java.util.List.of());
            p.previous = p.at;
            p.at = p.at.add(delta);
            double bounce = settings.bounce.getDouble();
            double friction = delta.y != velocity.y && velocity.y < 0 ? 1 - settings.friction.getDouble() : 1;
            p.velocity = new Vec3(velocity.x * friction * (delta.x == velocity.x ? 1 : -bounce),
                    velocity.y * (delta.y == velocity.y ? 1 : -bounce),
                    velocity.z * friction * (delta.z == velocity.z ? 1 : -bounce))
                    .scale(Math.exp(-settings.drag.getDouble() * .05));
        }
    }

    void hud(GuiGraphicsExtractor graphics, long now) {
        if (!has(CROSSHAIR) || crosshair == 0) return;
        float age = progress(now, crosshair, S.duration.getInt());
        if (age >= 1) return;
        int color = VisualWorld.alpha(S.color.getArgb(), fade(age, S.fade.isEnabled(), S.fadeEasing.getValue()));
        float size = S.size2d.getFloat(), width = S.width2d.getFloat();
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

    void submitModels(net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext context, long now) {
        if (!has(HOLOGRAM)) return;
        for (Ghost ghost : ghosts) {
            float age = progress(now, ghost.time, S.hologramLifetime.getInt());
            if (age >= 1) continue;
            var frozen = ghost.model;
            boolean skin = S.hologramSkin.isEnabled();
            float ink = hologramOpacity(age) * (skin ? S.hologramSkinOpacity.getFloat() / 100 : 1);
            int tint = hologramColor(age);
            if (skin && S.hologramBrightness.isEnabled()) {
                int luminance = Math.max(tint >>> 16 & 255, Math.max(tint >>> 8 & 255, tint & 255));
                tint = tint & 0xff000000 | luminance * 0x010101;
            }
            var texture = skin ? frozen.state().skin.body().texturePath() : Identifier.fromNamespaceAndPath("vibe", "textures/effect/solid.png");
            var type = net.minecraft.client.renderer.rendertype.RenderTypes.entityTranslucentEmissive(texture);
            var transform = context.poseStack();
            transform.pushPose();
            try {
                transform.translate(frozen.origin().subtract(context.levelState().cameraRenderState.pos));
                transform.mulPose(frozen.transform().last().pose());
                context.submitNodeCollector().submitModel(frozen.model(), frozen.state(), transform, type,
                        0xf000f0, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY,
                        VisualWorld.alpha(tint, ink));
            } finally { transform.popPose(); }
        }
    }

    private static int hologramColor(float age) {
        return S.hologramColorFade.isEnabled() ? VisualWorld.blend(S.hologramColor.getArgb(), S.hologramEndColor.getArgb(), age)
                : S.hologramColor.getArgb();
    }

    private static float hologramOpacity(float age) {
        return fade(age, S.hologramFade.isEnabled(), S.hologramEasing.getValue())
                * (1 - S.hologramTransparency.getFloat() / 100);
    }

    void draw(long now, float partial) {
        for (Marker hit : markers) {
            float age = progress(now, hit.time, S.duration.getInt());
            if (age >= 1) continue;
            float opacity = fade(age, S.fade.isEnabled(), S.fadeEasing.getValue());
            double size = S.size3d.getDouble() * (S.worldAnimation.is("Expand") ? .7 + age * .8 : 1);
            Vec3 right = right(hit.look);
            Vec3 up = right.cross(hit.look).normalize();
            var g = Gizmos.addGizmo((out, alpha) -> {
                for (int side : new int[]{-1, 1}) for (int vertical : new int[]{-1, 1}) {
                    Vec3 axis = right.scale(side).add(up.scale(vertical));
                    Vec3 a = hit.at.add(axis.scale(S.gap3d.getDouble())), b = hit.at.add(axis.scale(size + S.gap3d.getDouble()));
                    if (S.outline3d.isEnabled()) out.addLine(a, b, VisualWorld.alpha(S.outlineColor3d.getArgb(), opacity), S.width3d.getFloat() + 2);
                    out.addLine(a, b, VisualWorld.alpha(S.color.getArgb(), opacity), S.width3d.getFloat());
                }
            });
            if (S.throughWalls.isEnabled()) g.setAlwaysOnTop();
        }
        for (Marker hit : rings) {
            float age = progress(now, hit.time, S.torusLifetime.getInt());
            if (age >= 1) continue;
            var g = Gizmos.addGizmo((out, alpha) -> {
                int tint = VisualWorld.alpha(S.color.getArgb(), (1 - age) * .68f);
                double radius = (.15 + age * .60) * S.torusScale.getDouble(), minor = .07 * S.torusScale.getDouble();
                Vec3 right = right(hit.look), up = right.cross(hit.look).normalize();
                for (int j = 0; j < 8; j++) {
                    double theta = Math.TAU * j / 8;
                    Vec3 center = hit.at.add(hit.look.scale(minor * Math.sin(theta)));
                    double ring = radius + minor * Math.cos(theta);
                    Vec3 last = center.add(right.scale(ring));
                    for (int i = 1; i <= 36; i++) {
                        double angle = Math.TAU * i / 36;
                        double r = ring + Math.sin(angle * 5 + theta * 2 + age * 9) * S.torusNoise.getDouble() * .00035;
                        Vec3 next = center.add(right.scale(Math.cos(angle) * r)).add(up.scale(Math.sin(angle) * r));
                        out.addLine(last, next, tint, 1.5f);
                        last = next;
                    }
                }
            });
            if (!S.torusDepth.isEnabled()) g.setAlwaysOnTop();
        }
        for (Ghost ghost : ghosts) {
            float age = progress(now, ghost.time, S.hologramLifetime.getInt());
            if (age >= 1) continue;
            int color = hologramColor(age);
            float opacity = hologramOpacity(age);
            if (S.hologramGlow.isEnabled()) SkeletalRenderer.ghost(ghost.pose, VisualWorld.alpha(color, opacity * .24f),
                    4 + S.hologramGlowStrength.getFloat() * 3, S.hologramThroughWalls.isEnabled());
            if (S.hologramThroughWalls.isEnabled())
                SkeletalRenderer.ghost(ghost.pose, VisualWorld.alpha(color, opacity), 3, true);
        }
        for (Word word : words) {
            float age = progress(now, word.time, S.comicDuration.getInt());
            int color = VisualWorld.alpha(S.comicColor.getArgb(), 1 - age * age);
            var style = TextGizmo.Style.forColorAndCentered(color);
            style = style.withScale(style.scale() * S.comicSize.getFloat());
            var glyph = Gizmos.billboardText(word.word, word.at.add(right(word.look).scale(word.offset * (1 + age)))
                    .add(0, .35 * age, 0), style);
            if (S.comicWalls.isEnabled()) glyph.setAlwaysOnTop();
        }
        var p = S.particleSettings;
        if (particles.isEmpty()) return;
        var layer = Gizmos.addGizmo((out, alpha) -> {
            for (Particle part : particles) {
                float age = progress(now, part.time, part.life);
                int color = switch (p.colorMode.getValue()) {
                    case "Fade" -> VisualWorld.blend(p.color.getArgb(), p.endColor.getArgb(), age);
                    case "Rainbow" -> Color.HSBtoRGB((part.seed + age * .3f) % 1, .65f, 1);
                    default -> p.color.getArgb();
                };
                float remaining = Math.min(1, (1 - age) / .4f);
                float opacity = fade(1 - remaining, p.fade.isEnabled(), p.easing.getValue());
                Vec3 at = part.previous.lerp(part.at, partial);
                if (p.glow.isEnabled()) out.addPoint(at, VisualWorld.alpha(color, opacity * p.glowStrength.getFloat() * .19f),
                        part.size * 70 * p.glowRadius.getFloat());
                out.addPoint(at, VisualWorld.alpha(color, opacity), part.size * 70);
            }
        });
        if (p.throughWalls.isEnabled()) layer.setAlwaysOnTop();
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
    private record Word(String word, Vec3 at, Vec3 look, double offset, long time) {}
    private record Ghost(SkeletalRenderer.AvatarPose model, Vec3[] pose, long time) {}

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
