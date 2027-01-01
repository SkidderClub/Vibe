package dev.vibe.fabric.companion;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.textures.FilterMode;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/** A model file as the companion: picks its clips from what the follower does and draws it. */
public final class RiggedCompanion {
    private static int serial;
    /** Strength of a clip, eased so that nothing snaps. */
    private static final class Fade {
        float now, before;
        void tick(boolean on, float step) { before = now; now = Math.clamp(now + (on ? step : -step), 0, 1); }
        float at(float partial) { float t = Mth.lerp(partial, before, now); return t * t * (3 - 2 * t); }
    }

    private final CompletableFuture<RiggedModel> loading;
    private final Fade air = new Fade(), talk = new Fade(), wave = new Fade(), seat = new Fade();
    private final Random random = new Random();
    private final List<Identifier> textures = new ArrayList<>();
    private final Print front = new Print(false), back = new Print(true);
    private Merch merch = Merch.NONE;
    private RiggedModel model;
    private RiggedModel.Clip idle, walk, run, jump, hurt, speak, greet, sit, strike;
    private String problem;
    private int age, hurtAt = -1000, waveAt = -1000, strikeAt = -1000, nextWave = 30, falling;

    private interface Source { RiggedModel load() throws IOException; }

    public RiggedCompanion(Path file) { this(() -> RiggedModel.load(file)); }

    /** A model that comes with the client. */
    public static RiggedCompanion bundled(String name) { return new RiggedCompanion(() -> RiggedModel.bundled(name)); }

    private RiggedCompanion(Source source) {
        loading = CompletableFuture.supplyAsync(() -> {
            try { return source.load(); }
            catch (IOException error) { throw new java.util.concurrent.CompletionException(error); }
        });
    }

    /** One side of the shirt: where the text goes and the picture of it. */
    private static final class Print {
        final boolean behind;
        RiggedModel.Print place;
        /** The picture in full, half, a quarter and an eighth of its size, so that thin letters survive a distance. */
        final Identifier[] textures = new Identifier[4];
        Merch requested;
        CompletableFuture<RiggedModel.Texture[]> pending;
        Print(boolean behind) { this.behind = behind; }

        void draw(RiggedModel model, Merch merch) {
            if (!merch.equals(requested)) {
                requested = merch;
                release();
                if ((behind ? merch.back() : merch.front()).isBlank()) return;
                if (place == null) place = model.print(behind);
                if (place == null) return;
                boolean side = behind;
                int levels = textures.length;
                pending = CompletableFuture.supplyAsync(() -> merch.textures(side, levels));
            }
            if (pending == null || !pending.isDone()) return;
            var ready = pending;
            pending = null;
            if (ready.isCompletedExceptionally()) {
                ready.exceptionally(error -> {
                    dev.vibe.fabric.VibeFabric.LOGGER.warn("Could not draw companion shirt", error);
                    return null;
                });
                return;
            }
            var images = ready.join();
            for (int i = 0; i < images.length; i++) textures[i] = upload(images[i]);
        }

        void release() {
            if (pending != null) pending.cancel(false);
            pending = null;
            for (int i = 0; i < textures.length; i++) {
                if (textures[i] != null) Minecraft.getInstance().getTextureManager().release(textures[i]);
                textures[i] = null;
            }
        }
    }

    public void merch(Merch next) { merch = next; }

    /** Why the file can't be shown, once. */
    public String problem() {
        String text = problem;
        problem = null;
        return text;
    }
    public boolean ready() { return model != null; }
    public boolean failed() { return loading.isCompletedExceptionally(); }
    public RiggedModel model() { return model; }
    public void hurt() { hurtAt = age; }
    public boolean fights() { return strike != null; }
    public void punch() { strikeAt = age; }
    public void wave() { if (greet != null) waveAt = age; }

    public void tick(CompanionFollower follower, boolean talking, boolean riding) {
        age++;
        if (model == null && loading.isDone()) {
            if (textures.isEmpty() && !loading.isCompletedExceptionally()) prepare(loading.join());
            else if (loading.isCompletedExceptionally() && nextWave >= 0) {
                nextWave = -1;
                try { loading.join(); }
                catch (java.util.concurrent.CompletionException error) { problem = error.getCause() instanceof IOException cause && cause.getMessage() != null ? cause.getMessage() : "it could not be read"; }
            }
        }
        if (model == null) return;
        falling = follower.onGround ? 0 : falling + 1;
        air.tick(falling > 2 && !riding, .25f);
        seat.tick(riding, .2f);
        talk.tick(talking && speak != null, .2f);
        if (follower.walkAmount > .1f) nextWave = Math.max(nextWave, age + 60);
        if (age >= nextWave) {
            wave();
            nextWave = age + 500 + random.nextInt(700);
        }
        wave.tick(greet != null && age - waveAt < greet.seconds() * 20 && follower.walkAmount < .3f && !talking, .2f);
    }

    private void prepare(RiggedModel loaded) {
        for (var part : loaded.parts) {
            // Parts may share a picture.
            Identifier known = null;
            for (int i = 0; i < textures.size() && known == null; i++) if (loaded.parts.get(i).texture() == part.texture()) known = textures.get(i);
            textures.add(known == null ? upload(part.texture()) : known);
        }
        idle = loaded.clip("idle", "stand", "breath");
        walk = loaded.clip("walk");
        run = loaded.clip("run", "sprint");
        jump = loaded.clip("air", "jump", "fall");
        hurt = loaded.clip("hurt", "hit", "damage");
        speak = loaded.clip("talk", "speak");
        greet = loaded.clip("wave", "greet");
        sit = loaded.clip("ride", "sit");
        strike = loaded.clip("punch", "attack");
        model = loaded;
    }

    private static Identifier upload(RiggedModel.Texture image) {
        var id = Identifier.fromNamespaceAndPath("vibe", "companion/model_" + serial++);
        try (var pixels = new NativeImage(image == null ? 1 : image.width(), image == null ? 1 : image.height(), false)) {
            if (image == null) pixels.setPixel(0, 0, -1);
            else pixels.getPixelBytes().put(image.rgba());
            var texture = TextureResources.from2dImage(id::toString, pixels, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
            Minecraft.getInstance().getTextureManager().registerProvider(id, new ExternalTextureProvider(texture));
        }
        return id;
    }

    /** The pose stack stands at the feet and faces where the companion looks. */
    public void submit(PoseStack pose, SubmitNodeCollector out, CompanionFollower follower, float partial, float headYaw, float headPitch,
                       float size, Proportions proportions, int light, int overlay) {
        float time = (age + partial) / 20;
        float amount = Mth.lerp(partial, follower.previousWalkAmount, follower.walkAmount);
        // The same rhythm as the legs of Minecraft's own players.
        float step = (follower.limbSwing - follower.walkAmount * .75f * (1 - partial)) * .6662f / (2 * (float)Math.PI);
        float[] shape = model.sample(idle, time, true);
        if (walk != null) model.blend(shape, model.sample(walk, step * walk.seconds(), true), Math.clamp(amount * 1.8f, 0, 1), false);
        if (run != null) model.blend(shape, model.sample(run, step * run.seconds(), true), Math.clamp((amount - .88f) / .1f, 0, 1), false);
        if (jump != null) model.blend(shape, model.sample(jump, time, true), air.at(partial), false);
        if (sit != null && seat.at(partial) > 0) model.blend(shape, model.sample(sit, step * sit.seconds() + time * .25f, true), seat.at(partial), false);
        if (greet != null && wave.at(partial) > 0) model.blend(shape, model.sample(greet, (age + partial - waveAt) / 20, false), wave.at(partial), true);
        if (speak != null) model.blend(shape, model.sample(speak, time, true), talk.at(partial) * .9f, true);
        float since = (age + partial - hurtAt) / 20;
        if (hurt != null && since < hurt.seconds()) {
            float edge = Math.min(since, hurt.seconds() - since) / .08f;
            model.blend(shape, model.sample(hurt, since, false), Math.clamp(edge, 0, 1), false);
        }
        float swung = (age + partial - strikeAt) / 20;
        if (strike != null && swung < strike.seconds()) {
            float edge = Math.min(swung, strike.seconds() - swung) / .06f;
            model.blend(shape, model.sample(strike, swung, false), Math.clamp(edge, 0, 1), true);
        }
        model.apply(shape, headYaw, headPitch, proportions);
        pose.pushPose();
        float scale = size / model.height;
        pose.scale(scale, scale, scale);
        pose.translate(0, -model.floor, 0);
        // The buffer is read after this method, so the next frame must not write into it.
        float[] points = model.skinned.clone();
        for (int i = 0; i < model.parts.size(); i++) {
            var part = model.parts.get(i);
            int color = part.shirt() ? multiply(part.color(), merch.shirt()) : part.color();
            out.submitCustomGeometry(pose, RenderTypes.entityCutout(textures.get(i), false), (matrix, vertices) -> {
                for (int c = 0; c < part.corners().length; c += 3) for (int k = 0; k < 4; k++) {
                    // Entities are drawn as quads. The last corner twice leaves a triangle.
                    int v = part.corners()[c + Math.min(k, 2)], at = v * 6;
                    vertices.addVertex(matrix, points[at], points[at + 1], points[at + 2]).setColor(multiply(model.colors[v], color))
                            .setUv(model.uv[v * 2], model.uv[v * 2 + 1]).setOverlay(overlay).setLight(light)
                            .setNormal(matrix, points[at + 3], points[at + 4], points[at + 5]);
                }
            });
        }
        for (var print : new Print[]{front, back}) {
            print.draw(model, merch);
            if (print.textures[0] == null) continue;
            var place = print.place;
            float distance = Math.max(.1f, pose.last().pose().getTranslation(new org.joml.Vector3f()).length());
            float pixels = Minecraft.getInstance().getWindow().getHeight() * .75f * place.size() * scale / distance;
            int level = 0;
            while (level < 3 && Merch.PIXELS >> level + 1 >= pixels * .8f) level++;
            // Just over the cloth, or both would fight for the same depth.
            float over = .0016f * model.height;
            out.submitCustomGeometry(pose, RenderTypes.entityTranslucent(print.textures[level], false), (matrix, vertices) -> {
                for (int c = 0; c < place.corners().length; c += 3) for (int k = 0; k < 4; k++) {
                    int i = c + Math.min(k, 2), at = place.corners()[i] * 6;
                    vertices.addVertex(matrix, points[at] + points[at + 3] * over, points[at + 1] + points[at + 4] * over, points[at + 2] + points[at + 5] * over)
                            .setColor(-1).setUv(place.uv()[i * 2], place.uv()[i * 2 + 1]).setOverlay(overlay).setLight(light)
                            .setNormal(matrix, points[at + 3], points[at + 4], points[at + 5]);
                }
            });
        }
        pose.popPose();
    }

    private static int multiply(int a, int b) {
        if (b == -1) return a;
        return 0xff000000 | (a >> 16 & 255) * (b >> 16 & 255) / 255 << 16 | (a >> 8 & 255) * (b >> 8 & 255) / 255 << 8 | (a & 255) * (b & 255) / 255;
    }

    public void close() {
        loading.cancel(false);
        front.release();
        back.release();
        for (var id : new java.util.HashSet<>(textures)) Minecraft.getInstance().getTextureManager().release(id);
        textures.clear();
        model = null;
    }
}
