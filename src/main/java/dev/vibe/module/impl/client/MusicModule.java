package dev.vibe.module.impl.client;

import dev.vibe.media.MusicService;
import dev.vibe.module.Category;
import dev.vibe.module.Module;
import dev.vibe.setting.*;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.input.Keyboard;

public final class MusicModule extends Module {
    private static final Logger LOGGER = LogManager.getLogger(MusicModule.class);
    private final dev.vibe.media.MusicSettings settings = new dev.vibe.media.MusicSettings();
    public final BooleanSetting hud = settings.hud;
    public final BooleanSetting systemMedia = settings.systemMedia;
    public final StringSetting owners = settings.owners;
    public final NumberSetting hudWidth = settings.hudWidth;
    public final NumberSetting hudScale = settings.hudScale;
    public final BooleanSetting cover = settings.cover;
    public final BooleanSetting coverBackground = settings.coverBackground;
    public final BooleanSetting progress = settings.progress;
    public final BooleanSetting scroll = settings.scroll;
    public final BooleanSetting hideIdle = settings.hideIdle;
    public final ColorSetting background = settings.background;
    public final ColorSetting text = settings.text;
    public final ColorSetting accent = settings.accent;
    public final BooleanSetting radio = settings.radio;
    public final ModeSetting station = settings.station;
    public final StringSetting radioUrl = settings.radioUrl;
    public final NumberSetting volume = settings.volume;
    public final BooleanSetting reconnect = settings.reconnect;
    public final BooleanSetting visualizer = settings.visualizer;
    public final ModeSetting audioSource = settings.audioSource;
    public final ModeSetting style = settings.style;
    public final NumberSetting bands = settings.bands;
    public final NumberSetting waveHeight = settings.waveHeight;
    public final NumberSetting waveWidth = settings.waveWidth;
    public final NumberSetting bottom = settings.bottom;
    public final NumberSetting gain = settings.gain;
    public final NumberSetting smoothing = settings.smoothing;
    public final NumberSetting minHz = settings.minHz;
    public final NumberSetting maxHz = settings.maxHz;
    public final NumberSetting waveOpacity = settings.waveOpacity;
    public final NumberSetting lineWidth = settings.lineWidth;
    public final NumberSetting gap = settings.gap;
    public final NumberSetting layers = settings.layers;
    public final BooleanSetting mirror = settings.mirror;
    public final BooleanSetting peaks = settings.peaks;
    public final ModeSetting waveColor = settings.waveColor;
    public final ColorSetting first = settings.first;
    public final ColorSetting second = settings.second;
    public final NumberSetting rainbowSpeed = settings.rainbowSpeed;
    private MusicService service;
    private boolean failed;

    public MusicModule() {
        super("Music", "Media cover and title, internet radio and audio-reactive waves", Category.CLIENT, Keyboard.KEY_NONE);
        settings.all.forEach(this::addSetting);
    }
    @Override protected void onEnable() {
        failed = false;
        // A HUD frame can arrive before the next client tick. Resolve the media
        // classes here, inside the failure boundary, before exposing that frame.
        tick();
    }
    public void tick() {
        if (!isEnabled()) return;
        try {
            if (service == null) service = new MusicService();
            service.update(settings);
        } catch (RuntimeException | LinkageError failure) {
            failed = true;
            LOGGER.error("[Vibe] Music disabled after a media service failure", failure);
            setEnabled(false);
        }
    }
    public MusicService service() { return service; }
    @Override public String getDescription() {
        return failed ? "Music is unavailable. Restart the client; details are in latest.log." : super.getDescription();
    }
    @Override protected void onDisable() {
        MusicService current = service;
        service = null;
        if (current != null) try {
            current.close();
        } catch (RuntimeException | LinkageError failure) {
            LOGGER.warn("[Vibe] Could not fully stop the music service", failure);
        }
    }
    public String stationUrl() { return settings.stationUrl(); }
}
