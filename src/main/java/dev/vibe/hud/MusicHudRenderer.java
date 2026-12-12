/* Copyright (c) 2024. Schizoid. All rights reserved.
 * SPDX-License-Identifier: AGPL-3.0-only
 * Media Player layout/scrolling/blurred-artwork port, modified for Vibe on 2026-09-09.
 * Visual refresh on 2026-09-12: smooth Vibe fonts, antialiased artwork and compact timeline.
 * Uses Vibe's own SMTC/radio snapshots and Minecraft 1.8.9 texture APIs.
 */
package dev.vibe.hud;

import dev.vibe.media.MediaTrack;
import dev.vibe.module.impl.client.MusicModule;
import dev.vibe.ui.GuiClip;
import dev.vibe.ui.MenuRoundedRenderer;
import dev.vibe.ui.NeverLoseFont;
import dev.vibe.ui.RenderUtils;
import java.awt.Font;
import java.awt.image.BufferedImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;

/** Schizoid-style album tile, soft artwork backdrop and a compact media timeline. */
public final class MusicHudRenderer {
    private static final int HEIGHT = MusicArtwork.HEIGHT;
    private static final NeverLoseFont TITLE = new NeverLoseFont(Font.BOLD, 24);
    private static final NeverLoseFont ARTIST = NeverLoseFont.REGULAR;
    private static final NeverLoseFont DETAIL = new NeverLoseFont(Font.PLAIN, 18);
    private final Minecraft mc = Minecraft.getMinecraft();
    private BufferedImage image;
    private ResourceLocation surface;
    private int cachedWidth, cachedBackground, cachedAccent;
    private boolean cachedCover, cachedBackdrop, cachedThumbnail;
    private boolean cachedCustomSurface;
    private String trackKey = "";
    private long changedAt;

    public void draw(MusicModule module, MediaTrack track, int left, int top, boolean preview) {
        ScaledResolution resolution = new ScaledResolution(mc);
        draw(module, track, left, top, preview,
                effectiveScale(module, resolution.getScaledWidth(), resolution.getScaledHeight()));
    }

    public void draw(MusicModule module, MediaTrack track, int left, int top, boolean preview, float scale) {
        draw(module, track, left, top, preview, scale, null);
    }

    public void draw(MusicModule module, MediaTrack track, int left, int top, boolean preview, float scale, Runnable backdrop) {
        if (preview && track.durationMs == 0 && track.artwork == null)
            track = new MediaTrack("Your music, in Vibe", "Artist / Album", "Media preview", "Playing",
                    true, false, 42000, 180000, null);
        String key = track.title + "\n" + track.artist;
        if (!key.equals(trackKey)) { trackKey = key; changedAt = System.currentTimeMillis(); }
        if (backdrop != null) backdrop.run();

        boolean depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST), mask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        boolean alpha = GL11.glIsEnabled(GL11.GL_ALPHA_TEST), blend = GL11.glIsEnabled(GL11.GL_BLEND);
        int sourceRgb = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB), destRgb = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
        int sourceAlpha = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA), destAlpha = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
        GL11.glPushMatrix();
        GL11.glTranslatef(left, top, 0);
        GL11.glScalef(scale, scale, 1);
        try {
            GlStateManager.disableDepth(); GlStateManager.depthMask(false);
            GlStateManager.disableAlpha(); GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
            updateSurface(module, track.artwork, backdrop != null);
            mc.getTextureManager().bindTexture(surface);
            GlStateManager.enableTexture2D(); GlStateManager.color(1, 1, 1, 1);
            int width = module.hudWidth.getInt();
            Gui.drawScaledCustomSizeModalRect(0, 0, 0, 0, width * 2, HEIGHT * 2, width, HEIGHT, width * 2, HEIGHT * 2);

            int textX = module.cover.isEnabled() ? HEIGHT + 12 : 14;
            int available = width - textX - 14;
            int text = module.text.getArgb();
            marquee(TITLE, track.title.isEmpty() ? "Unknown title" : track.title, textX, 10, available, text,
                    module.scroll.isEnabled());
            String artist = track.artist.isEmpty() ? track.owner : track.artist;
            marquee(ARTIST, artist.isEmpty() ? "Unknown artist" : artist, textX, 26, available, opacity(text, .68f),
                    module.scroll.isEnabled());
            timeline(module, track, textX, available);
        } finally {
            GL11.glPopMatrix();
            GlStateManager.enableTexture2D(); GlStateManager.resetColor(); GlStateManager.color(1, 1, 1, 1);
            GlStateManager.depthMask(mask);
            if (depth) GlStateManager.enableDepth(); else GlStateManager.disableDepth();
            if (alpha) GlStateManager.enableAlpha(); else GlStateManager.disableAlpha();
            GlStateManager.tryBlendFuncSeparate(sourceRgb, destRgb, sourceAlpha, destAlpha);
            if (blend) GlStateManager.enableBlend(); else GlStateManager.disableBlend();
        }
    }

    private void timeline(MusicModule module, MediaTrack track, int x, int width) {
        int muted = opacity(module.text.getArgb(), .68f);
        int accent = module.accent.getArgb();
        long position = track.position();
        String timing = track.live ? (track.playing ? "LIVE RADIO" : track.status)
                : track.durationMs > 0 ? time(position) + " / " + time(track.durationMs)
                : track.playing ? time(position) + " / --:--" : (track.status.isEmpty() ? "Ready" : track.status);
        // Keep unknown-duration and connection messages visible; never imply seekable live audio.
        String state = track.durationMs > 0 && !track.live ? (track.playing ? "PLAYING" : "PAUSED") : "";
        float statusWidth = state.isEmpty() ? 8 : DETAIL.width(state) + 13;
        boolean showLabel = !state.isEmpty() && DETAIL.width(timing) + statusWidth + 12 <= width;
        if (!showLabel) { state = ""; statusWidth = 8; }
        DETAIL.draw(DETAIL.fit(timing, width - statusWidth - 8), x, 40, muted);
        int iconX = x + width - (int) Math.ceil(statusWidth);
        int indicator = track.playing ? accent : opacity(module.text.getArgb(), .6f);
        if (track.playing) {
            for (int i = 0; i < 3; i++) {
                int height = i == 1 ? 7 : i == 0 ? 4 : 5;
                MenuRoundedRenderer.rect(iconX + i * 3, 48 - height, 1, height, 0, indicator);
            }
        } else {
            MenuRoundedRenderer.rect(iconX, 41, 2, 6, 1, indicator);
            MenuRoundedRenderer.rect(iconX + 4, 41, 2, 6, 1, indicator);
        }
        if (!state.isEmpty()) DETAIL.draw(state, iconX + 13, 40, muted);
        if (module.progress.isEnabled()) {
            MenuRoundedRenderer.rect(x, 53, width, 2, 1, opacity(module.text.getArgb(), .13f));
            float progress = track.live ? (track.playing ? 1 : 0)
                    : track.durationMs == 0 ? 0 : Math.min(1, position / (float) track.durationMs);
            if (progress > 0) {
                int filled = Math.max(1, Math.min(width, Math.round(width * progress)));
                MenuRoundedRenderer.rect(x, 53, filled, 2, 1, accent);
            }
        }
    }

    public static float effectiveScale(MusicModule module, int width, int height) {
        return Math.max(.1f, Math.min(module.hudScale.getFloat(),
                Math.min((width - 8f) / module.hudWidth.getFloat(), (height - 8f) / HEIGHT)));
    }

    private void marquee(NeverLoseFont font, String text, int x, int y, int width, int color, boolean scroll) {
        float overflow = font.width(text) - width;
        if (overflow <= 0 || !scroll) { font.draw(font.fit(text, width), x, y, color); return; }
        double duration = Math.max(4, overflow / 22.0), cycle = (System.currentTimeMillis() - changedAt) / 1000.0;
        double t = cycle % (duration * 2 + 2);
        double offset = t < 1 ? 0 : t < 1 + duration ? (t - 1) / duration
                : t < 2 + duration ? 1 : 1 - (t - 2 - duration) / duration;
        // Clip in the card's own space: the HUD editor draws this card inside its scaled preview.
        try (GuiClip ignored = GuiClip.local(x, y, width, 16)) {
            font.draw(text, x - (float) (Math.max(0, Math.min(1, offset)) * overflow), y, color);
        }
    }

    /** Bake only on artwork/style changes. The 2x mask avoids polygonal corners at HUD scale. */
    private void updateSurface(MusicModule module, BufferedImage next, boolean customSurface) {
        int width = module.hudWidth.getInt(), background = module.background.getArgb(), accent = module.accent.getArgb();
        // Windows exposes the active video's thumbnail as the session artwork.
        // Make that artwork automatic for system media: it becomes both the
        // card icon and backdrop without asking users to enable two unrelated
        // album-art switches first. Radio keeps its chosen visual settings.
        boolean thumbnail = next != null && !module.radio.isEnabled();
        boolean cover = module.cover.isEnabled() || thumbnail;
        boolean backdrop = !customSurface && (module.coverBackground.isEnabled() || thumbnail);
        if (surface != null && image == next && width == cachedWidth && background == cachedBackground
                && accent == cachedAccent && cover == cachedCover && backdrop == cachedBackdrop && thumbnail == cachedThumbnail
                && customSurface == cachedCustomSurface) return;
        BufferedImage canvas = MusicArtwork.bake(next, width, background, accent, cover, backdrop, thumbnail, customSurface);
        DynamicTexture texture = new DynamicTexture(canvas);
        texture.setBlurMipmap(true, false);
        if (surface != null) mc.getTextureManager().deleteTexture(surface);
        surface = mc.getTextureManager().getDynamicTextureLocation("vibe-media-surface", texture);
        image = next; cachedWidth = width; cachedBackground = background; cachedAccent = accent;
        cachedCover = cover; cachedBackdrop = backdrop; cachedThumbnail = thumbnail; cachedCustomSurface = customSurface;
    }

    public void close() {
        if (surface != null) mc.getTextureManager().deleteTexture(surface);
        surface = null; image = null; trackKey = "";
    }

    private static int opacity(int color, float amount) { return RenderUtils.alpha(color, Math.round((color >>> 24) * amount)); }
    private static String time(long ms) {
        long seconds = Math.max(0, ms / 1000);
        return seconds / 60 + ":" + (seconds % 60 < 10 ? "0" : "") + seconds % 60;
    }
}
