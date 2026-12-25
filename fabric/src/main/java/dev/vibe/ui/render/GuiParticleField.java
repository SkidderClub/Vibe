package dev.vibe.ui.render;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Legacy GUI particle motion. The screen decides how each look is drawn. */
public final class GuiParticleField {
    private static final List<String> DEFAULT_MODES = Collections.singletonList("Dots");
    private final Random random = new Random();
    private final List<Particle> particles = new ArrayList<>();
    private long lastFrame;

    /** Dots are single pixels. Every other look has a radius, a rotation in turns and an age in seconds. */
    public interface Sink {
        void dot(int x, int y, int color);
        void shape(String mode, float x, float y, float radius, float turn, float age, int color);
    }

    public void reset() { particles.clear(); lastFrame = 0; }

    public void draw(int width, int height, int wanted, float speed, float forceStrength, int primary, int secondary,
                     List<String> modes, float mouseX, float mouseY, boolean attract, boolean repel, long now, Sink sink) {
        if (width <= 11 || height <= 11) return;
        if (modes.isEmpty()) modes = DEFAULT_MODES;
        while (particles.size() < wanted) particles.add(newParticle(width, height, modes));
        while (particles.size() > wanted) particles.remove(particles.size() - 1);
        float delta = lastFrame == 0L ? 1F : Math.min(2F, (now - lastFrame) / 16.666F);
        lastFrame = now;
        float scale = speed * delta;
        for (int index = 0; index < particles.size(); index++) {
            Particle particle = particles.get(index);
            if (!modes.contains(particle.mode)) {
                particle.mode = selectMode(modes);
            }
            float dx = mouseX - particle.x;
            float dy = mouseY - particle.y;
            float distance = (float) Math.sqrt(dx * dx + dy * dy);
            if ((attract || repel) && distance > 2.0F && distance < 185.0F) {
                float force = (1.0F - distance / 185.0F) * forceStrength * 0.34F * delta;
                float direction = attract ? 1.0F : -1.0F;
                particle.vx += dx / distance * force * direction;
                particle.vy += dy / distance * force * direction;
            }
            for (int other = index + 1; other < particles.size(); other++) {
                Particle neighbour = particles.get(other);
                float ox = particle.x - neighbour.x;
                float oy = particle.y - neighbour.y;
                float separation = ox * ox + oy * oy;
                if (separation > 0.01F && separation < 900.0F) {
                    float force = (1.0F - separation / 900.0F) * 0.035F * delta;
                    float inverse = (float) (1.0D / Math.sqrt(separation));
                    particle.vx += ox * inverse * force;
                    particle.vy += oy * inverse * force;
                    neighbour.vx -= ox * inverse * force;
                    neighbour.vy -= oy * inverse * force;
                }
            }
            particle.x += particle.vx * scale;
            particle.y += particle.vy * scale;
            particle.vx *= 0.985F;
            particle.vy *= 0.985F;
            float phase = (particle.seed + (now % 7000L) / 7000.0F) % 1.0F;
            int color = blend(primary, secondary, phase);
            int radius = 5;
            // Keep the entire particle visible.  Reflection is applied after
            // integration, so mouse force cannot slowly leak particles out of
            // the frame at high GUI scales.
            if (particle.x < radius) {
                particle.x = radius;
                particle.vx = Math.abs(particle.vx);
            } else if (particle.x > width - radius - 1) {
                particle.x = width - radius - 1;
                particle.vx = -Math.abs(particle.vx);
            }
            if (particle.y < radius) {
                particle.y = radius;
                particle.vy = Math.abs(particle.vy);
            } else if (particle.y > height - radius - 1) {
                particle.y = height - radius - 1;
                particle.vy = -Math.abs(particle.vy);
            }
            if ("Dots".equals(particle.mode)) {
                // A dot is intentionally a single physical GUI pixel. This keeps
                // the high-count ambient mode inexpensive and visually crisp.
                sink.dot(Math.round(particle.x), Math.round(particle.y), color);
                continue;
            }
            float age = (now % 3600000L) / 1000.0F + particle.seed * 97.0F;
            // The seed also spreads the sizes, so a screen of one look does not repeat itself.
            float size = 3.4F + 2.6F * ((particle.seed * 7.31F) % 1.0F);
            sink.shape(particle.mode, particle.x, particle.y, size, turn(particle.mode, particle.seed, age), age, color);
        }
    }

    private Particle newParticle(int width, int height, List<String> modes) {
        float angle = random.nextFloat() * (float) Math.PI * 2.0F;
        float velocity = 0.25F + random.nextFloat() * 0.55F;
        return new Particle(random.nextFloat() * width, random.nextFloat() * height,
                (float) Math.cos(angle) * velocity, (float) Math.sin(angle) * velocity, random.nextFloat(), selectMode(modes));
    }

    /** Assign one selected look once per particle; mixed modes stay stable while moving. */
    private String selectMode(List<String> modes) { return modes.get(random.nextInt(modes.size())); }

    private static float turn(String mode, float seed, float age) {
        float direction = seed < 0.5F ? -1.0F : 1.0F;
        // Hearts and balls sway around upright, the symmetrical shapes keep turning.
        if ("Hearts".equals(mode) || "Balls".equals(mode)) return 0.045F * (float) Math.sin(age * 1.3F);
        return (seed + direction * age * (0.025F + 0.04F * seed)) % 1.0F;
    }

    private static int blend(int first, int second, float amount) {
        amount = Math.max(0.0F, Math.min(1.0F, amount));
        int alpha = (int) (((first >>> 24) & 255) + (((second >>> 24) & 255) - ((first >>> 24) & 255)) * amount);
        int red = (int) (((first >>> 16) & 255) + (((second >>> 16) & 255) - ((first >>> 16) & 255)) * amount);
        int green = (int) (((first >>> 8) & 255) + (((second >>> 8) & 255) - ((first >>> 8) & 255)) * amount);
        int blue = (int) ((first & 255) + ((second & 255) - (first & 255)) * amount);
        return (alpha << 24) | (red << 16) | (green << 8) | blue;
    }

    private static final class Particle {
        private float x;
        private float y;
        private float vx;
        private float vy;
        private final float seed;
        private String mode;
        private Particle(float x, float y, float vx, float vy, float seed, String mode) {
            this.x = x; this.y = y; this.vx = vx; this.vy = vy; this.seed = seed; this.mode = mode;
        }
    }
}
