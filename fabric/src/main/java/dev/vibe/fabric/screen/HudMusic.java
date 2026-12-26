/* Copyright (c) 2024. Schizoid. All rights reserved.
 * SPDX-License-Identifier: AGPL-3.0-only
 * Media Player layout/scrolling/blurred-artwork port, modified for Vibe on 2026-09-09.
 * Visual refresh on 2026-09-12: smooth Vibe fonts, antialiased artwork and compact timeline.
 * Uses Vibe's own SMTC/radio snapshots and Minecraft 1.8.9 layout, adapted to RenderPearl for 26.4.
 */
package dev.vibe.fabric.screen;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import dev.vibe.fabric.module.ClientModules;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.hud.MusicArtwork;
import dev.vibe.media.MediaTrack;
import dev.vibe.media.MusicService;
import dev.vibe.media.MusicSettings;
import java.awt.image.BufferedImage;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;

final class HudMusic {
    private static final Identifier COVER = Identifier.fromNamespaceAndPath("vibe", "hud/media_cover");
    private static final LegacyMenuFont DETAIL = LegacyMenuFont.COMPACT;
    private static final int HEIGHT = MusicArtwork.HEIGHT;
    private static final MediaTrack IDLE = MediaTrack.idle("Waiting for media");
    final HudLayout.Element element = new HudLayout.Element("Music", 12, 88, 270, HEIGHT, false);
    private final MusicSettings module;
    private final List<Option> controls;
    private final Option enabled, mediaHud;
    private final MusicSpectrum spectrum = new MusicSpectrum();
    private MusicService service;
    private CoverStyle cached;
    private float scale = 1;
    private String trackKey = "";
    private long changedAt;

    HudMusic(ClientModules modules) {
        module = modules == null ? new MusicSettings() : modules.musicSettings;
        var options = modules == null ? module.all.stream().map(Option::legacy).toList() : modules.music.options();
        enabled = modules == null ? element.shown : modules.music.enabled();
        mediaHud = options.get(module.all.indexOf(module.hud));
        controls = List.of(module.hudWidth, module.hudScale, module.cover, module.coverBackground, module.progress,
                module.scroll, module.hideIdle).stream().map(setting -> options.get(module.all.indexOf(setting))).toList();
        element.visibleWhen(() -> enabled.on() && mediaHud.on());
    }

    List<Option> options() { return controls; }

    List<Option> overlayOptions() {
        var options = new java.util.ArrayList<>(controls);
        options.add(mediaHud);
        return options;
    }

    void toggle() {
        boolean show = !element.enabled();
        mediaHud.set(show ? "On" : "Off");
        if (show) enabled.set("On");
    }

    void measure(int width, int height) {
        scale = Math.max(.1f, Math.min(module.hudScale.getFloat(),
                Math.min((width - 8f) / module.hudWidth.getFloat(), (height - 8f) / HEIGHT)));
        element.setSize(Math.round(module.hudWidth.getFloat() * scale), Math.round(HEIGHT * scale));
    }

    void tick(Minecraft client) {
        if (!enabled.on()) {
            if (service != null || cached != null) stop(client);
            return;
        }
        try {
            if (service == null) service = new MusicService();
            service.update(module);
        } catch (RuntimeException | LinkageError failure) {
            dev.vibe.fabric.VibeFabric.LOGGER.warn("Music unavailable", failure);
            enabled.set("Off");
            stop(client);
        }
        if (!module.visualizer.isEnabled()) spectrum.clear();
        if (!mediaHud.on() && cached != null) release(client);
    }

    void stop(Minecraft client) {
        if (service != null) service.close();
        service = null;
        spectrum.clear();
        release(client);
    }

    private void release(Minecraft client) {
        if (cached != null) client.getTextureManager().release(COVER);
        cached = null;
        trackKey = "";
    }

    void drawSpectrum(GuiGraphicsExtractor graphics) {
        if (enabled.on() && module.visualizer.isEnabled() && service != null)
            spectrum.draw(graphics, module, service.spectrum());
    }

    boolean hasContent() { return !module.hideIdle.isEnabled() || service != null && service.track().playing; }

    void draw(GuiGraphicsExtractor graphics, Minecraft client, boolean preview) {
        MediaTrack track = service == null ? IDLE : service.track();
        if (preview && track.durationMs == 0 && track.artwork == null)
            track = new MediaTrack("Your music, in Vibe", "Artist / Album", "Media preview", "Playing",
                    true, false, 42000, 180000, null);
        if (!preview && module.hideIdle.isEnabled() && !track.playing) return;
        String key = track.title + "\n" + track.artist;
        if (!trackKey.equals(key)) { trackKey = key; changedAt = System.currentTimeMillis(); }
        boolean metro = Metro.on(element), lava = element.theme().equals("Lavalamp") || metro;
        int width = module.hudWidth.getInt();
        graphics.pose().pushMatrix().scale(scale);
        try {
            if (metro) HudPrimitives.surface(graphics, element, 0, 0, width, HEIGHT);
            else if (lava) HudPrimitives.surface(graphics, element, 0, 4, width, HEIGHT - 8);
            boolean thumbnail = track.artwork != null && !module.radio.isEnabled();
            boolean cover = module.cover.isEnabled() || thumbnail;
            var style = new CoverStyle(track.artwork, width, module.background.getArgb(), module.accent.getArgb(),
                    cover, !lava && (module.coverBackground.isEnabled() || thumbnail), thumbnail, lava, metro && !Wii.on(element));
            if (!style.equals(cached)) upload(client, style);
            graphics.blit(GuiPipeline.TEXTURED, COVER, 0, 0, 0, 0, width, HEIGHT, width * 2, HEIGHT * 2, width * 2, HEIGHT * 2);
            int x = cover ? HEIGHT + 12 : 14, available = width - x - 14;
            int text = module.text.getArgb();
            marquee(graphics, LegacyMenuFont.BOLD, track.title.isEmpty() ? "Unknown title" : track.title,
                    x, 10, available, text, module.scroll.isEnabled());
            String artist = track.artist.isEmpty() ? track.owner : track.artist;
            marquee(graphics, LegacyMenuFont.BODY, artist.isEmpty() ? "Unknown artist" : artist,
                    x, 25, available, opacity(text, .68f), module.scroll.isEnabled());
            timeline(graphics, track, x, available);
        } finally { graphics.pose().popMatrix(); }
        if (preview && module.visualizer.isEnabled() && service != null)
            graphics.text(client.font, service.audioStatus(), 0, element.baseHeight() + 3, 0xFFD6DFEB);
    }

    private void timeline(GuiGraphicsExtractor graphics, MediaTrack track, int x, int width) {
        int muted = opacity(module.text.getArgb(), .68f);
        int accent = Metro.accent(element, module.accent.getArgb());
        long position = track.position();
        String timing = track.live ? (track.playing ? "LIVE RADIO" : track.status)
                : track.durationMs > 0 ? time(position) + " / " + time(track.durationMs)
                : track.playing ? time(position) + " / --:--" : (track.status.isEmpty() ? "Ready" : track.status);
        // Keep unknown-duration and connection messages visible; never imply seekable live audio.
        String state = track.durationMs > 0 && !track.live ? (track.playing ? "PLAYING" : "PAUSED") : "";
        float statusWidth = state.isEmpty() ? 8 : DETAIL.width(state) + 13;
        boolean showLabel = !state.isEmpty() && DETAIL.width(timing) + statusWidth + 12 <= width;
        if (!showLabel) { state = ""; statusWidth = 8; }
        DETAIL.draw(graphics, DETAIL.fit(timing, (int)(width - statusWidth - 8)), x, 40, muted, "Ag");
        int iconX = x + width - (int) Math.ceil(statusWidth);
        int indicator = track.playing ? accent : opacity(module.text.getArgb(), .6f);
        if (track.playing) {
            for (int i = 0; i < 3; i++) {
                int height = i == 1 ? 7 : i == 0 ? 4 : 5;
                Glass.round(graphics, iconX + i * 3, 47 - height, 1, height, 0, indicator);
            }
        } else {
            Glass.round(graphics, iconX, 40, 2, 6, 1, indicator);
            Glass.round(graphics, iconX + 4, 40, 2, 6, 1, indicator);
        }
        if (!state.isEmpty()) DETAIL.draw(graphics, state, iconX + 13, 40, muted, "Ag");
        if (module.progress.isEnabled()) {
            Glass.round(graphics, x, 53, width, 2, 1, opacity(module.text.getArgb(), .13f));
            float progress = track.live ? (track.playing ? 1 : 0)
                    : track.durationMs == 0 ? 0 : Math.min(1, position / (float) track.durationMs);
            if (progress > 0) {
                int filled = Math.max(1, Math.min(width, Math.round(width * progress)));
                Glass.round(graphics, x, 53, filled, 2, 1, accent);
            }
        }
    }

    private void marquee(GuiGraphicsExtractor graphics, LegacyMenuFont font, String text, int x, int y, int width, int color, boolean scroll) {
        float overflow = font.width(text) - width;
        if (overflow <= 0 || !scroll) { font.draw(graphics, font.fit(text, width), x, y, color, "Ag"); return; }
        double duration = Math.max(4, overflow / 22.0), cycle = (System.currentTimeMillis() - changedAt) / 1000.0;
        double t = cycle % (duration * 2 + 2);
        double offset = t < 1 ? 0 : t < 1 + duration ? (t - 1) / duration
                : t < 2 + duration ? 1 : 1 - (t - 2 - duration) / duration;
        graphics.enableScissor(x, y, x + width, y + 16);
        try { font.draw(graphics, text, x - (float)(Math.clamp(offset, 0, 1) * overflow), y, color, "Ag"); }
        finally { graphics.disableScissor(); }
    }

    private record CoverStyle(BufferedImage image, int width, int background, int accent, boolean cover,
                              boolean backdrop, boolean thumbnail, boolean lava, boolean square) { }

    private void upload(Minecraft client, CoverStyle style) {
        BufferedImage image = MusicArtwork.bake(style.image, style.width, style.background, style.accent,
                style.cover, style.backdrop, style.thumbnail, style.lava, style.square);
        try (NativeImage pixels = new NativeImage(image.getWidth(), image.getHeight(), false)) {
            for (int y = 0; y < image.getHeight(); y++) for (int x = 0; x < image.getWidth(); x++)
                pixels.setPixel(x, y, image.getRGB(x, y));
            var texture = TextureResources.from2dImage(() -> COVER.toString(), pixels,
                    RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
            client.getTextureManager().registerProvider(COVER, new ExternalTextureProvider(texture));
            cached = style;
        }
    }

    private static int opacity(int color, float amount) { return ClickThemeDesign.alpha(color, Math.round((color >>> 24) * amount)); }
    private static String time(long ms) {
        long seconds = Math.max(0, ms / 1000);
        return seconds / 60 + ":" + (seconds % 60 < 10 ? "0" : "") + seconds % 60;
    }
}
