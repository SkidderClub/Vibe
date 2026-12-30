package dev.vibe.gambling;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;

/**
 * Vibe's own weapon finishes, all computed here without any image files.
 * A texture spans the whole knife from the side: 100 units along the blade and 50 across, the guard near x = 0.
 */
public enum KnifeSkin {
    VANILLA("Vanilla", 1, 0),
    HEAT_TINT("Heat Tint", 1, 0),
    NEBULA("Nebula", .8f, 0xff2a2440),
    MAGMA("Magma", .35f, 0xff3a2a28),
    GLACIER("Glacier", .9f, 0xff8fb4c8),
    AURORA("Aurora", .8f, 0xff1e3a44),
    KINTSUGI("Kintsugi", .5f, 0xffc79a3e),
    KOI("Koi", .4f, 0xff2b2f38),
    MALACHITE("Malachite", .6f, 0xffb08d48),
    WAVES("Waves", .5f, 0xffc9d3dc),
    CIRCUIT("Circuit", .5f, 0xffb58a3a),
    REPTILE("Reptile", .4f, 0xff4c4a30),
    CONTOUR("Contour", .4f, 0xff39424c),
    CARBON("Carbon", .6f, 0xff2a2d32),
    OIL_SLICK("Oil Slick", 1, 0),
    DAMASCUS("Damascus", .85f, 0),
    BLUED("Blued Steel", .7f, 0),
    PIXEL_CAMO("Pixel Camo", .2f, 0xff5c5040),
    RUST("Rust", .2f, 0xff6e4a34),
    // The finishes of the VALORANT weapons.
    RECON("Recon", .25f, 0xff3d443f),
    SAKURA("Sakura", .45f, 0xffd8a7b4),
    MAGEPUNK("Magepunk", .7f, 0xffb98242),
    ION("Ion", .7f, 0xffd9e4ec),
    GLITCHPOP("Glitchpop", .5f, 0xff39e0d8),
    PRIME("Prime", .75f, 0xffd8a94e),
    ONI("Oni", .5f, 0xffc9a45c),
    REAVER("Reaver", .6f, 0xff4b3a66);

    public String label() { return label; }
    /** The color of bare metal next to the blade, or 0 for plain steel. */
    public int trim() { return trim; }

    static final int WIDTH = 1024, HEIGHT = 512;
    private final String label;
    /** How strongly the finish reflects, and the color for bare metal on the handle (0 keeps it as it is). */
    final float metal;
    final int trim;
    private CompletableFuture<int[]> pixels;
    private Identifier texture;

    KnifeSkin(String label, float metal, int trim) {
        this.label = label;
        this.metal = metal;
        this.trim = trim;
    }

    public static KnifeSkin of(String label) {
        for (var skin : values()) if (skin.label.equalsIgnoreCase(label)) return skin;
        return VANILLA;
    }

    static float u(float x) { return Math.clamp((x + 50) / 100, .001f, .999f); }
    static float v(float y) { return Math.clamp((y + 30) / 50, .001f, .999f); }

    /** The finished texture, or null while it is still being painted in the background. */
    Identifier texture() {
        if (this == VANILLA || texture != null) return texture;
        if (pixels == null) pixels = CompletableFuture.supplyAsync(this::paint);
        if (!pixels.isDone()) return null;
        int[] painted = pixels.join();
        var id = Identifier.fromNamespaceAndPath("vibe", "model/knife_skin_" + name().toLowerCase(java.util.Locale.ROOT));
        try (NativeImage image = new NativeImage(WIDTH, HEIGHT, false)) {
            for (int i = 0; i < painted.length; i++) image.setPixel(i % WIDTH, i / WIDTH, painted[i]);
            var sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
            Minecraft.getInstance().getTextureManager().registerProvider(id,
                    new ExternalTextureProvider(TextureResources.from2dImage(id::toString, image, sampler)));
        }
        pixels = null;
        return texture = id;
    }

    int[] paint() {
        int[] result = new int[WIDTH * HEIGHT];
        for (int row = 0; row < HEIGHT; row++) for (int column = 0; column < WIDTH; column++)
            result[row * WIDTH + column] = 0xff000000 | color((column + .5f) * 100 / WIDTH - 50, (row + .5f) * 50 / HEIGHT - 30);
        return result;
    }

    /** The color at a point of the knife. The blade runs from the guard at 0 to its tip around -45. */
    public int color(float x, float y) {
        float along = Math.clamp(-x / 45, 0, 1);
        return switch (this) {
            case VANILLA -> 0xffffff;
            case HEAT_TINT -> ramp(along + y * .02f + .22f * (fbm(x * .1f, y * .14f, 1) - .5f),
                    0xaeb4ba, 0xd9b76a, 0xb8763f, 0x7d3f78, 0x3a4fa8, 0x3f93b8, 0x9fc6c4);
            case NEBULA -> {
                float wx = fbm(x * .06f, y * .09f, 11), wy = fbm(x * .06f + 5, y * .09f, 12);
                float cloud = stretch(fbm(x * .07f + wx * 2, y * .11f + wy * 2, 13));
                int sky = ramp(cloud, 0x0c0a1c, 0x1d1740, 0x57307e, 0x2f8f94, 0xd9c7a0);
                float[] star = cells(x * .8f, y * .8f, 14);
                yield mix(sky, 0xffffff, (1 - step(.05f, .13f, star[0])) * step(.45f, .55f, star[2]));
            }
            case MAGMA -> {
                float[] crust = cells(x * .3f + fbm(x * .3f, y * .3f, 21), y * .36f, 22);
                float heat = 1 - step(0, .2f, crust[1] - crust[0]);
                int rock = mix(0x17120f, 0x3b2e28, fbm(x * .6f, y * .6f, 23));
                yield mix(rock, ramp(heat, 0x6e1a08, 0xe0520f, 0xffc64a), step(.02f, .4f, heat));
            }
            case GLACIER -> {
                float[] facet = cells(x * .17f, y * .24f, 31);
                int ice = ramp(facet[2] * .7f + facet[0] * .3f, 0x4f8fb4, 0x86bfd6, 0xbfe2ea, 0xeef8fa);
                yield mix(ice, 0xffffff, (1 - step(.01f, .07f, facet[1] - facet[0])) * .8f);
            }
            case AURORA -> {
                float curtain = y * .16f + 1.5f * fbm(x * .07f, 3, 41) + .4f * (float)Math.sin(x * .16f);
                float glow = .5f + .5f * (float)Math.sin(curtain * 3.4f);
                float ray = .65f + .35f * noise(x * 1.3f, y * .05f, 42);
                int light = mix(0x35d68c, 0x4a7fe0, fbm(x * .05f, y * .1f, 43) * 1.4f - .2f);
                yield mix(0x0a1626, light, glow * glow * ray);
            }
            case KINTSUGI -> {
                float[] shard = cells(x * .15f + fbm(x * .2f, y * .2f, 51) * .5f, y * .19f, 52);
                int glaze = mix(0x232a36, 0x35404f, fbm(x * .25f, y * .25f, 53));
                yield mix(mix(0xe0b04c, 0xf5d88a, noise(x, y, 54)), glaze, step(.03f, .08f, shard[1] - shard[0]));
            }
            case KOI -> {
                int color = mix(0xe9e4d8, 0xf8f5ec, noise(x * .4f, y * .4f, 61));
                float patch = fbm(x * .1f, y * .15f, 62);
                color = mix(color, mix(0xd8501c, 0xef7a2c, noise(x * .3f, y * .3f, 63)), step(.5f, .53f, patch));
                yield mix(color, 0x1f2126, step(.62f, .64f, fbm(x * .17f + 30, y * .22f, 64)));
            }
            case MALACHITE -> {
                float[] eye = cells(x * .075f + fbm(x * .09f, y * .12f, 71) * .9f, y * .1f, 72);
                float band = .5f + .5f * (float)Math.sin(eye[0] * 34 + fbm(x * .2f, y * .2f, 73) * 5);
                yield ramp(band, 0x07392c, 0x0f6a4c, 0x2fa377, 0x8fd9b0);
            }
            case WAVES -> waves(x, y);
            case CIRCUIT -> circuit(x, y);
            case REPTILE -> {
                float row = y / 1.5f;
                float shift = Math.floorMod((int)Math.floor(row), 2) * .5f;
                float dx = fraction(x / 2.4f + shift) - .5f, dy = fraction(row) - .5f;
                float rim = Math.abs(dx) + Math.abs(dy) * .8f;
                int scale = mix(0x5d6b2c, 0xb59a4a, stretch(fbm(x * .09f, y * .16f, 91)));
                yield mix(mix(scale, 0xe3d58c, (.35f - rim) * .9f), 0x1c2010, step(.42f, .56f, rim));
            }
            case CONTOUR -> {
                float height = fbm(x * .055f, y * .08f, 101) * 15;
                float line = Math.abs(fraction(height) - .5f);
                int ground = ramp(height / 15, 0x1c2a33, 0x24404a, 0x35605f);
                yield mix(ground, 0xe8955a, step(.41f, .47f, line));
            }
            case CARBON -> {
                int cx = (int)Math.floor(x / .8f), cy = (int)Math.floor(y / .8f);
                boolean over = Math.floorMod(cx + cy, 4) < 2;
                float thread = over ? fraction(y / .8f) : fraction(x / .8f);
                yield mix(over ? 0x1b1d21 : 0x33373d, 0x5b626b, (1 - Math.abs(thread - .5f) * 2) * .5f);
            }
            case OIL_SLICK -> {
                float film = fbm(x * .06f + fbm(x * .08f, y * .1f, 111) * 2, y * .1f, 112) * 3.4f + along * .6f;
                yield mix(ramp(fraction(film), 0x2f7f86, 0x5a4fa0, 0xa8487c, 0xc09a48, 0x4f9a62, 0x2f7f86), 0x15161c, .25f);
            }
            case DAMASCUS -> {
                float layers = fbm(x * .055f, y * .12f, 67) * 16 + y * .22f;
                float line = .5f + .5f * (float)Math.sin(layers * Math.PI);
                yield mix(0x4c525c, 0xc9ced6, step(.25f, .75f, line) * .85f + .15f * noise(x, y * 3, 68));
            }
            case BLUED -> {
                int steel = ramp(stretch(fbm(x * .16f, y * .2f, 121)), 0x182136, 0x263756, 0x3b527c);
                yield mix(steel, 0x9aa1a8, step(.72f, .84f, fbm(x * .4f, y * .5f, 122)) * .5f);
            }
            case PIXEL_CAMO -> {
                float px = (float)Math.floor(x / 1.1f), py = (float)Math.floor(y / 1.1f);
                float value = fbm(px * .15f, py * .2f, 131) + (noise(px * 3.1f, py * 3.1f, 132) - .5f) * .14f;
                yield value < .43f ? 0x3f342a : value < .51f ? 0x8a6f4c : value < .59f ? 0xc7ab7c : 0x5f8a86;
            }
            case RUST -> {
                int coat = ramp(stretch(fbm(x * .2f, y * .22f, 83)), 0x4a2414, 0x7d3f1e, 0xa65a2a, 0x8d6a4c, 0x8b8780);
                yield mix(coat, 0x2b1710, noise(x * 1.7f, y * 1.7f, 84) * .4f);
            }
            case RECON -> {
                float value = fbm(x * .09f, y * .13f, 141) + .1f * noise(x * .5f, y * .5f, 142);
                int cloth = value < .47f ? 0x2c332e : value < .56f ? 0x59614f : value < .64f ? 0x8b8a6f : 0x3d463f;
                boolean stripe = Math.floorMod((int)Math.floor((x + y * .6f) / 1.4f), 14) == 0;
                yield stripe ? 0xd8793a : cloth;
            }
            case SAKURA -> {
                int ground = ramp(along + .3f * fbm(x * .06f, y * .1f, 151), 0xf6dfe4, 0xe9a9bb, 0x8f4d74);
                float[] petal = cells(x * .34f, y * .42f, 152);
                ground = mix(ground, 0xfff4f6, (1 - step(.16f, .22f, petal[0])) * step(.4f, .45f, petal[2]));
                yield mix(ground, 0xd45f80, 1 - step(.03f, .07f, petal[0]));
            }
            case MAGEPUNK -> {
                int brass = ramp(stretch(fbm(x * .2f, y * .3f, 161)), 0x5a3a20, 0x9a6733, 0xd2a058);
                float arc = Math.abs(y * .22f + 1.6f * (fbm(x * .22f, 2, 162) - .5f) + .6f);
                float arc2 = Math.abs(y * .22f + 2 * (fbm(x * .3f, 9, 163) - .5f) - .5f);
                float glow = 1 - step(.03f, .3f, Math.min(arc, arc2));
                yield mix(mix(0x2a1d2c, brass, step(.42f, .46f, fbm(x * .1f, y * .16f, 164))), ramp(glow, 0x7a3fd0, 0xb98aff, 0xf4eaff), glow * glow);
            }
            case ION -> {
                int shell = ramp(fbm(x * .1f, y * .1f, 171), 0xdfe5ea, 0xf6f8fa, 0xcdd6de);
                float seam = Math.abs(fraction((x + (y > -2 ? 5 : 0)) / 11) - .5f);
                shell = mix(shell, 0x6b7785, step(.485f, .495f, seam));
                float core = Math.abs(y + 2 + .8f * (float)Math.sin(x * .12f));
                yield mix(mix(0xeafcff, 0x2fb4ee, step(.2f, 1, core)), shell, step(1, 1.4f, core));
            }
            case GLITCHPOP -> {
                int row = (int)Math.floor(y / 1.6f);
                float shift = (hash(row, 3, 181) - .5f) * 14;
                float block = hash((int)Math.floor((x + shift) / 5), row, 182);
                int color = block < .3f ? 0x1b1637 : block < .5f ? 0xf23d8f : block < .68f ? 0x25d9d2 : block < .84f ? 0xf7d13a : 0x5a34d6;
                yield fraction(y / .8f) < .16f ? mix(color, 0x0e0b20, .45f) : color;
            }
            case PRIME -> {
                float facet = Math.abs(fraction((x * .8f + Math.abs(y + 1) * 1.4f) / 17) - .5f) * 2;
                int body = ramp(facet, 0x1d1b2c, 0x34304c, 0x4b4470);
                float line = Math.abs(facet - .5f);
                body = mix(0xf0c46a, body, step(.03f, .06f, line));
                yield mix(body, 0x9a7bff, (1 - step(.02f, .3f, Math.abs(facet - .95f))) * .7f);
            }
            case ONI -> {
                int lacquer = ramp(stretch(fbm(x * .08f, y * .12f, 191)), 0x12090c, 0x3a0d14, 0x8e1420);
                float smoke = stretch(fbm(x * .1f + 2 * fbm(x * .06f, y * .09f, 192), y * .17f, 193));
                lacquer = mix(lacquer, 0xff5a3c, step(.78f, .95f, smoke));
                yield mix(lacquer, 0xf2ead8, step(.9f, 1, fbm(x * .28f, y * .3f, 194) + .28f));
            }
            case REAVER -> {
                float[] shard = cells(x * .13f + fbm(x * .15f, y * .15f, 201) * .6f, y * .2f, 202);
                float crack = 1 - step(0, .16f, shard[1] - shard[0]);
                int stone = mix(0x121019, 0x2c2838, fbm(x * .4f, y * .4f, 203));
                yield mix(stone, ramp(crack, 0x3d1a78, 0x9a4dff, 0xeed8ff), step(.05f, .5f, crack));
            }
        };
    }

    /** Rows of overlapping arcs, each row in front of the one above. */
    private static int waves(float x, float y) {
        float size = 3.2f;
        int row = (int)Math.floor(y / (size / 2));
        for (int r = row + 2; r >= row - 1; r--) {
            float shift = Math.floorMod(r, 2) * size, cy = r * size / 2;
            float dx = fraction((x + shift) / (2 * size)) * 2 * size - size;
            float d = (float)Math.hypot(dx, y - cy) / size;
            if (d > 1 || y > cy) continue;
            float ring = fraction(d * 3);
            return mix(0x1b4d74, 0xe6eef2, step(.55f, .68f, ring) * step(1, .92f, ring));
        }
        return 0x1b4d74;
    }

    /** Straight traces between solder points on a dark board. */
    private static int circuit(float x, float y) {
        float size = 2.2f;
        int cx = (int)Math.floor(x / size), cy = (int)Math.floor(y / size);
        float fx = x / size - cx - .5f, fy = y / size - cy - .5f, line = 1;
        if (hash(cx, cy, 81) < .6f && fx > 0 || hash(cx - 1, cy, 81) < .6f && fx < 0) line = Math.min(line, Math.abs(fy));
        if (hash(cx, cy, 82) < .4f && fy > 0 || hash(cx, cy - 1, 82) < .4f && fy < 0) line = Math.min(line, Math.abs(fx));
        float point = hash(cx, cy, 83) < .3f ? (float)Math.hypot(fx, fy) : 1;
        int board = mix(0x10242c, 0x17343a, noise(x * .3f, y * .3f, 84));
        int color = mix(0x55e0c0, board, step(.06f, .12f, line));
        return point < .26f ? mix(0x10242c, 0xe2b45a, step(.08f, .12f, point)) : color;
    }

    /** Distance to the nearest and second nearest scattered point, and a random value for the nearest. */
    private static float[] cells(float x, float y, int seed) {
        int ix = (int)Math.floor(x), iy = (int)Math.floor(y);
        float best = 9, second = 9, value = 0;
        for (int cy = iy - 1; cy <= iy + 1; cy++) for (int cx = ix - 1; cx <= ix + 1; cx++) {
            float d = (float)Math.hypot(cx + hash(cx, cy, seed) - x, cy + hash(cx, cy, seed + 500) - y);
            if (d < best) { second = best; best = d; value = hash(cx, cy, seed + 900); }
            else if (d < second) second = d;
        }
        return new float[]{best, second, value};
    }

    private static float fraction(float value) { return value - (float)Math.floor(value); }

    /** A smooth step that also works with the edges swapped. */
    private static float step(float from, float to, float value) {
        float t = Math.clamp((value - from) / (to - from), 0, 1);
        return t * t * (3 - 2 * t);
    }

    /** Layered noise gathers around one half. Spread it over the full range. */
    private static float stretch(float value) { return Math.clamp((value - .5f) * 2.1f + .5f, 0, 1); }

    private static int ramp(float t, int... colors) {
        t = Math.clamp(t, 0, 1) * (colors.length - 1);
        int i = Math.min(colors.length - 2, (int)t);
        return mix(colors[i], colors[i + 1], t - i);
    }

    static int mix(int a, int b, float t) {
        t = Math.clamp(t, 0, 1);
        int r = Math.round((a >> 16 & 255) + ((b >> 16 & 255) - (a >> 16 & 255)) * t);
        int g = Math.round((a >> 8 & 255) + ((b >> 8 & 255) - (a >> 8 & 255)) * t);
        return r << 16 | g << 8 | Math.round((a & 255) + ((b & 255) - (a & 255)) * t);
    }

    private static float fbm(float x, float y, int seed) {
        return (noise(x, y, seed) * 8 + noise(x * 2.03f, y * 2.03f, seed + 1000) * 4
                + noise(x * 4.1f, y * 4.1f, seed + 2000) * 2 + noise(x * 8.3f, y * 8.3f, seed + 3000)) / 15;
    }

    private static float noise(float x, float y, int seed) {
        int ix = (int)Math.floor(x), iy = (int)Math.floor(y);
        float fx = x - ix, fy = y - iy;
        fx = fx * fx * (3 - 2 * fx);
        fy = fy * fy * (3 - 2 * fy);
        float top = hash(ix, iy, seed) + (hash(ix + 1, iy, seed) - hash(ix, iy, seed)) * fx;
        float low = hash(ix, iy + 1, seed) + (hash(ix + 1, iy + 1, seed) - hash(ix, iy + 1, seed)) * fx;
        return top + (low - top) * fy;
    }

    private static float hash(int x, int y, int seed) {
        int h = x * 374761393 + y * 668265263 + seed * 1274126177;
        h = (h ^ h >>> 13) * 1103515245;
        return ((h ^ h >>> 16) & 0xffffff) / (float)0x1000000;
    }
}
