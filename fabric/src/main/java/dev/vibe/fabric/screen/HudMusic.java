package dev.vibe.fabric.screen;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.media.AudioSpectrum;
import dev.vibe.media.MediaTrack;
import dev.vibe.media.RadioPlayer;
import dev.vibe.media.WindowsMediaBridge;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;

final class HudMusic {
    private static final Identifier COVER = Identifier.fromNamespaceAndPath("vibe", "hud/media_cover");
    final HudLayout.Element element = new HudLayout.Element("Music", -2, 174, 174, 47, false);
    private final Option source = Option.choice("Source", "System media", "System media", "Groove Salad", "Drone Zone", "Secret Agent");
    private final Option cover = Option.toggle("Cover art", true);
    private final Option progress = Option.toggle("Track progress", true);
    private final Option spectrum = Option.toggle("Audio spectrum", false);
    private final Option idle = Option.toggle("Hide when idle", false);
    private final Option volume = Option.number("Radio volume", 45, 0, 100, 5).when(() -> !source.value().equals("System media"));
    private final Option reconnect = Option.toggle("Radio reconnect", true).when(() -> !source.value().equals("System media"));

    private volatile MediaTrack media = MediaTrack.idle("Waiting for media");
    private final AudioSpectrum system = new AudioSpectrum();
    private WindowsMediaBridge bridge, loopback;
    private RadioPlayer radio;
    private String activeSource = "";
    private volatile int generation;
    private BufferedImage artwork;
    private boolean coverReady;

    List<Option> options() { return List.of(source, cover, progress, spectrum, idle, volume, reconnect); }

    void tick(Minecraft client) {
        String wanted = element.enabled() ? source.value() : "";
        if (!activeSource.equals(wanted)) {
            stop(client);
            activeSource = wanted;
            if (wanted.equals("System media")) {
                int token = generation;
                bridge = new WindowsMediaBridge(false, "Spotify,Chrome,Firefox", track -> publish(token, track), system,
                        status -> publish(token, MediaTrack.idle(status)));
            } else if (!wanted.isEmpty()) {
                String station = wanted.equals("Drone Zone") ? "dronezone" : wanted.equals("Secret Agent") ? "secretagent" : "groovesalad";
                radio = new RadioPlayer("https://somafm.com/" + station + ".pls", wanted, volume.number() / 100f, reconnect.on());
            }
        }
        if (radio != null) radio.settings(volume.number() / 100f, reconnect.on());
        boolean wantLoopback = spectrum.on() && bridge != null;
        if (wantLoopback && loopback == null)
            loopback = new WindowsMediaBridge(true, "", track -> { }, system, status -> { });
        else if (!wantLoopback && loopback != null) {
            loopback.close();
            loopback = null;
            system.clear();
        }
    }

    private void publish(int token, MediaTrack track) {
        if (generation == token) media = track;
    }

    void stop(Minecraft client) {
        generation++;
        if (bridge != null) bridge.close();
        if (loopback != null) loopback.close();
        if (radio != null) radio.close();
        bridge = null;
        loopback = null;
        radio = null;
        artwork = null;
        if (coverReady) client.getTextureManager().release(COVER);
        coverReady = false;
        system.clear();
        media = MediaTrack.idle("Waiting for media");
    }

    void draw(GuiGraphicsExtractor graphics, Minecraft client, boolean preview) {
        MediaTrack track = preview ? new MediaTrack("Now playing", "Vibe Radio", "", "", false, false, 72000, 185000, null)
                : radio == null ? media : radio.track();
        if (idle.on() && !track.playing && !preview) return;
        int w = element.baseWidth(), h = element.baseHeight();
        HudPrimitives.surface(graphics, element, 0, 0, w, h);
        if (cover.on() && !preview && track.artwork != artwork) upload(client, track.artwork);
        int x = 7;
        if (cover.on()) {
            if (coverReady && !preview) graphics.blit(GuiPipeline.TEXTURED, COVER, 6, 6, 0, 0, 34, 34, 96, 96, 96, 96);
            else {
                Glass.round(graphics, 6, 6, 34, 34, 5, 0x647489a9);
                graphics.centeredText(client.font, "♪", 23, 19, Glass.TEXT);
            }
            x = 47;
        }
        graphics.text(client.font, Glass.fit(client.font, track.title, w - x - 6), x, 7, Glass.TEXT, false);
        String subtitle = track.artist.isEmpty() ? track.status : track.artist;
        graphics.text(client.font, Glass.fit(client.font, subtitle, w - x - 6), x, 20, Glass.MUTED, false);
        if (progress.on() && track.durationMs > 0) {
            long position = track.position();
            String time = String.format(Locale.ROOT, "%d:%02d", position / 60000, position / 1000 % 60);
            graphics.text(client.font, time, x, 33, Glass.MUTED, false);
            int start = x + client.font.width(time) + 6, end = w - 7;
            graphics.fill(start, 36, end, 38, 0x64577583);
            if (end > start) graphics.fill(start, 36, start + (int)((end - start) * position / track.durationMs), 38, 0xff7de2ce);
        } else if (spectrum.on()) {
            var frame = radio == null ? system.frame() : radio.spectrum.frame();
            int n = (w - x - 6) / 4;
            for (int i = 0; i < n; i++) {
                int height = Math.min(12, Math.round(108 * frame.magnitudes[2 + i * 3]));
                if (height > 0) graphics.fill(x + i * 4, 40 - height, x + i * 4 + 2, 40, 0xff7de2ce);
            }
        }
    }

    private void upload(Minecraft client, BufferedImage image) {
        artwork = image;
        if (image == null) {
            if (coverReady) client.getTextureManager().release(COVER);
            coverReady = false;
            return;
        }
        try (NativeImage pixels = new NativeImage(96, 96, false)) {
            for (int y = 0; y < 96; y++) for (int x = 0; x < 96; x++) {
                pixels.setPixel(x, y, image.getRGB(x * image.getWidth() / 96, y * image.getHeight() / 96));
            }
            var texture = TextureResources.from2dImage(() -> COVER.toString(), pixels,
                    RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
            client.getTextureManager().registerProvider(COVER, new ExternalTextureProvider(texture));
        }
        coverReady = true;
    }
}
